package com.nothinglauncher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.nothinglauncher.core.data.CachedWeatherDto
import com.nothinglauncher.core.data.GeocodingResponseDto
import com.nothinglauncher.core.data.HttpClients
import com.nothinglauncher.core.data.IpLocationResponseDto
import com.nothinglauncher.core.data.NtJson
import com.nothinglauncher.core.data.OpenMeteoResponseDto
import kotlinx.serialization.encodeToString
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Live weather + 12-hour forecast sparkline backed by **OkHttp 4.12**, **kotlinx.serialization**,
 * and OS-doze-aware **WorkManager** (replacing raw `HttpURLConnection` loops and manual JSON parsing).
 * Uses coarse `0.01°` (~1.1 km) rounding and Open-Meteo (no API key); never falls back silently to
 * a hardcoded city.
 */
object WeatherRepository {

    data class Weather(
        val city: String,
        val temperature: Int,
        val condition: String,
        val high: Int,
        val low: Int,
        val isDay: Boolean,
        val updatedAt: Long,
        val hourlyTemps: List<Int> = emptyList(),
        val hourlyRainProbs: List<Int> = emptyList(),
        val windKmh: Int = 0,
        val feelsLike: Int = Int.MIN_VALUE,
        val humidity: Int = -1,
        val uvIndex: Float = -1f
    )

    class WeatherRefreshWorker(
        appContext: Context,
        params: WorkerParameters
    ) : Worker(appContext, params) {
        override fun doWork(): Result {
            if (!hasListeners()) return Result.success()
            val pm = try {
                applicationContext.getSystemService(android.os.PowerManager::class.java)
            } catch (_: Throwable) {
                null
            }
            if (pm != null && (!pm.isInteractive || pm.isPowerSaveMode)) {
                return Result.success()
            }
            val prefs = NothingPrefs.get(applicationContext)
            val result = fetch(applicationContext, prefs)
            if (result != null) {
                val encoded = serialize(result)
                synchronized(cacheLock) {
                    parsedCache = ParsedCache(encoded, result)
                    prefs.weatherCache = encoded
                }
                main.post { listeners.forEach { it(result) } }
                return Result.success()
            }
            return Result.retry()
        }
    }

    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "weather-fetch").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val fetchLock = Any()
    private val cacheLock = Any()
    private var running = false
    private var rerunRequested = false
    private val pendingCallbacks = ArrayList<(Weather?) -> Unit>()
    @Volatile private var hasAttempted = false
    @Volatile private var lastAttemptElapsedMs = 0L
    @Volatile private var appCtxRef: Context? = null
    private val listeners = CopyOnWriteArraySet<(Weather?) -> Unit>()
    private val cityGeneration = AtomicInteger(0)

    private const val WORK_NAME = "nt_weather_periodic_refresh"
    private const val CACHE_FRESH_MS = 60 * 60 * 1000L
    private const val RETRY_BACKOFF_MS = 10 * 60 * 1000L
    private val IP_LOCATION_URLS = listOf("https://ipwho.is/", "https://ipapi.co/json/")

    private class ParsedCache(val raw: String?, val value: Weather?)
    @Volatile private var parsedCache = ParsedCache(null, null)

    fun attachAppContext(context: Context) {
        val app = context.applicationContext ?: context
        appCtxRef = app
        if (listeners.isEmpty()) cancelPeriodicRefresh(app)
    }

    fun hasListeners(): Boolean = listeners.isNotEmpty()

    fun addListener(prefs: NothingPrefs, listener: (Weather?) -> Unit): Weather? {
        val wasEmpty = listeners.isEmpty()
        listeners.add(listener)
        if (wasEmpty) {
            appCtxRef?.let { schedulePeriodicRefresh(it) }
        }
        return cached(prefs)
    }

    fun removeListener(listener: (Weather?) -> Unit) {
        listeners.remove(listener)
        if (listeners.isEmpty()) {
            appCtxRef?.let { cancelPeriodicRefresh(it) }
        }
    }

    /** Schedules OS-doze-aware periodic weather refresh strictly while a weather consumer is active. */
    fun schedulePeriodicRefresh(context: Context) {
        if (!hasListeners()) return
        try {
            val req = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(3, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            WorkManager.getInstance(context.applicationContext ?: context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        } catch (_: Throwable) {
            // Robolectric / test environments without WorkManager initializer fall back to on-demand refresh.
        }
    }

    fun cancelPeriodicRefresh(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext ?: context).cancelUniqueWork(WORK_NAME)
        } catch (_: Throwable) {
        }
    }

    fun cached(prefs: NothingPrefs): Weather? {
        val raw = prefs.weatherCache
        val snap = parsedCache
        if (snap.raw == raw) return snap.value
        val parsed = parse(raw)
        parsedCache = ParsedCache(raw, parsed)
        return parsed
    }

    fun refresh(
        context: Context,
        prefs: NothingPrefs,
        force: Boolean = false,
        callback: (Weather?) -> Unit
    ) {
        val cachedNow = cached(prefs)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && cachedNow != null && nowWall - cachedNow.updatedAt in 0..CACHE_FRESH_MS) {
            callback(cachedNow)
            return
        }
        if (!force && hasAttempted && nowElapsed - lastAttemptElapsedMs in 0..RETRY_BACKOFF_MS) {
            callback(cachedNow)
            return
        }
        val shouldStart: Boolean
        synchronized(fetchLock) {
            pendingCallbacks.add(callback)
            if (running) {
                if (force) rerunRequested = true
                shouldStart = false
            } else {
                running = true
                rerunRequested = false
                shouldStart = true
            }
        }
        if (!shouldStart) return
        val appCtx = context.applicationContext ?: context
        io.execute { drainFetchLoop(appCtx, prefs) }
    }

    private fun drainFetchLoop(appCtx: Context, prefs: NothingPrefs) {
        while (true) {
            val generation = cityGeneration.get()
            synchronized(fetchLock) { rerunRequested = false }
            hasAttempted = true
            lastAttemptElapsedMs = SystemClock.elapsedRealtime()
            val result = fetch(appCtx, prefs)
            var callbacksBatch: List<(Weather?) -> Unit> = emptyList()
            var encodedToWrite: String? = null
            var retry = false
            synchronized(fetchLock) {
                if (generation != cityGeneration.get() || rerunRequested) {
                    retry = true
                } else {
                    if (result != null) {
                        val encoded = serialize(result)
                        parsedCache = ParsedCache(encoded, result)
                        encodedToWrite = encoded
                    }
                    callbacksBatch = pendingCallbacks.toList()
                    pendingCallbacks.clear()
                    running = false
                }
            }
            if (retry) continue
            if (encodedToWrite != null) {
                synchronized(cacheLock) {
                    if (generation == cityGeneration.get()) {
                        prefs.weatherCache = encodedToWrite
                    }
                }
            }
            val resolved = result ?: cached(prefs)
            main.post {
                listeners.forEach { it(resolved) }
                callbacksBatch.forEach { it(resolved) }
            }
            return
        }
    }

    fun setCity(context: Context, prefs: NothingPrefs, city: String, callback: (Weather?) -> Unit) {
        prefs.weatherCity = city.trim().take(80)
        parsedCache = ParsedCache(null, null)
        prefs.weatherCache = null
        cityGeneration.incrementAndGet()
        refresh(context, prefs, force = true, callback = callback)
    }

    private fun fetch(context: Context, prefs: NothingPrefs): Weather? {
        val (lat, lon, city) = resolveCoordinates(context, prefs) ?: return null
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,uv_index,weather_code,is_day,wind_speed_10m" +
            "&hourly=temperature_2m,precipitation_probability" +
            "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2"
        val raw = HttpClients.getUtf8Bounded(url, context) ?: return null
        val dto = try {
            NtJson.decodeFromString<OpenMeteoResponseDto>(raw)
        } catch (_: Throwable) {
            return null
        }
        val current = dto.current ?: return null
        val temp = current.temperature2m?.takeIf { it.isFinite() } ?: return null
        val feelsLike = current.apparentTemperature?.takeIf { it.isFinite() }?.roundToInt() ?: Int.MIN_VALUE
        val humidity = current.relativeHumidity2m?.coerceIn(0, 100) ?: -1
        val uvIndex = current.uvIndex?.takeIf { it.isFinite() && it >= 0.0 }?.toFloat() ?: -1f
        val wind = current.windSpeed10m?.takeIf { it.isFinite() }?.roundToInt() ?: 0
        val high = dto.daily?.maxTemps?.firstOrNull()?.takeIf { it.isFinite() }?.roundToInt() ?: temp.roundToInt()
        val low = dto.daily?.minTemps?.firstOrNull()?.takeIf { it.isFinite() }?.roundToInt() ?: temp.roundToInt()

        val hTemps = ArrayList<Int>(12)
        val hRain = ArrayList<Int>(12)
        val hourly = dto.hourly
        if (hourly != null) {
            val startIdx = resolveHourlyStartIndex(
                currentTime = current.time.orEmpty(),
                hourlyTimes = hourly.time,
                fallbackHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            )
            for (i in 0 until 12) {
                val idx = startIdx + i
                val tv = hourly.temperatures.getOrNull(idx)
                if (tv != null && tv.isFinite()) {
                    hTemps += tv.roundToInt()
                    val rp = hourly.rainProbs.getOrNull(idx)
                    if (rp != null) hRain += rp.coerceIn(0, 100)
                }
            }
        }

        val displayCity = city.trim().take(80).ifEmpty { "LOCAL" }
        return Weather(
            city = displayCity,
            temperature = temp.roundToInt(),
            condition = conditionFor(current.weatherCode),
            high = high,
            low = low,
            isDay = current.isDay == 1,
            updatedAt = System.currentTimeMillis(),
            hourlyTemps = hTemps,
            hourlyRainProbs = hRain,
            windKmh = wind,
            feelsLike = feelsLike,
            humidity = humidity,
            uvIndex = uvIndex
        )
    }

    @VisibleForTesting
    internal fun resolveHourlyStartIndex(
        currentTime: String,
        hourlyTimes: List<String>,
        fallbackHour: Int
    ): Int {
        if (currentTime.length >= 13 && hourlyTimes.isNotEmpty()) {
            val hourPrefix = currentTime.substring(0, 13)
            val idx = hourlyTimes.indexOfFirst { it.startsWith(hourPrefix) }
            if (idx >= 0) return idx
        }
        if (currentTime.length >= 13) {
            val parsedHour = currentTime.substring(11, 13).toIntOrNull()
            if (parsedHour != null && parsedHour in 0..23) return parsedHour
        }
        return fallbackHour.coerceIn(0, 23)
    }

    @VisibleForTesting
    internal fun resolveHourlyStartIndex(json: JSONObject, fallbackHour: Int): Int {
        val currentTime = json.optJSONObject("current")?.optString("time", "").orEmpty()
        val arr = json.optJSONObject("hourly")?.optJSONArray("time")
        val times = if (arr != null) (0 until arr.length()).map { arr.optString(it, "") } else emptyList()
        return resolveHourlyStartIndex(currentTime, times, fallbackHour)
    }

    private fun geocode(context: Context, name: String): Pair<Double, Double>? {
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(name, "UTF-8") + "&count=1&language=en&format=json"
        val raw = HttpClients.getUtf8Bounded(url, context) ?: return null
        val resp = try {
            NtJson.decodeFromString<GeocodingResponseDto>(raw)
        } catch (_: Throwable) {
            return null
        }
        val first = resp.results.firstOrNull() ?: return null
        val lat = first.latitude ?: return null
        val lon = first.longitude ?: return null
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    @VisibleForTesting
    internal fun resolveCoordinates(context: Context, prefs: NothingPrefs): Triple<Double, Double, String>? {
        val manual = prefs.weatherCity.trim()
        if (manual.isNotEmpty()) {
            val geo = geocode(context, manual) ?: return null
            return Triple(geo.first, geo.second, manual)
        }
        resolveCoarseLocation(context)?.let { return it }
        ipLocation(context)?.let { return it }
        return null
    }

    @VisibleForTesting
    @Suppress("DEPRECATION")
    internal fun resolveCoarseLocation(context: Context): Triple<Double, Double, String>? {
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCoarse && !hasFine) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val loc: Location = (try {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        } catch (_: SecurityException) {
            null
        }) ?: return null

        val rawLat = loc.latitude
        val rawLon = loc.longitude
        if (!rawLat.isFinite() || !rawLon.isFinite() || rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) {
            return null
        }
        val lat = round(rawLat * 100.0) / 100.0
        val lon = round(rawLon * 100.0) / 100.0
        val city = try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
            (addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea)?.trim()?.take(80).orEmpty()
        } catch (_: Throwable) {
            ""
        }.ifBlank { "Local" }
        return Triple(lat, lon, city)
    }

    private fun ipLocation(context: Context): Triple<Double, Double, String>? =
        IP_LOCATION_URLS.firstNotNullOfOrNull { url ->
            val raw = HttpClients.getUtf8Bounded(url, context) ?: return@firstNotNullOfOrNull null
            val dto = try {
                NtJson.decodeFromString<IpLocationResponseDto>(raw)
            } catch (_: Throwable) {
                return@firstNotNullOfOrNull null
            }
            if (!dto.success) return@firstNotNullOfOrNull null
            val rawLat = dto.latitude ?: return@firstNotNullOfOrNull null
            val rawLon = dto.longitude ?: return@firstNotNullOfOrNull null
            if (!rawLat.isFinite() || !rawLon.isFinite() || rawLat !in -90.0..90.0 || rawLon !in -180.0..180.0) {
                return@firstNotNullOfOrNull null
            }
            val lat = round(rawLat * 100.0) / 100.0
            val lon = round(rawLon * 100.0) / 100.0
            val city = dto.city?.trim().orEmpty().take(80)
                .ifBlank { dto.region?.trim().orEmpty().take(80) }
                .ifBlank { "LOCAL" }
            Triple(lat, lon, city)
        }

    private fun conditionFor(code: Int): String = when (code) {
        0 -> "CLEAR"
        1 -> "MOSTLY CLEAR"
        2 -> "PARTLY CLOUDY"
        3 -> "OVERCAST"
        45, 48 -> "FOG"
        51, 53, 55, 56, 57 -> "DRIZZLE"
        61, 63, 65, 66, 67 -> "RAIN"
        71, 73, 75, 77 -> "SNOW"
        80, 81, 82 -> "SHOWERS"
        85, 86 -> "SNOW SHOWERS"
        95, 96, 99 -> "THUNDERSTORM"
        else -> "UNKNOWN"
    }

    private fun serialize(w: Weather): String = NtJson.encodeToString(
        CachedWeatherDto(
            city = w.city,
            temp = w.temperature,
            condition = w.condition,
            high = w.high,
            low = w.low,
            day = w.isDay,
            at = w.updatedAt,
            wind = w.windKmh,
            feelsLike = w.feelsLike.takeIf { it != Int.MIN_VALUE },
            humidity = w.humidity.takeIf { it >= 0 },
            uv = w.uvIndex.takeIf { it >= 0f }?.toDouble(),
            hTemps = w.hourlyTemps,
            hRain = w.hourlyRainProbs,
        )
    )

    private fun parse(raw: String?): Weather? {
        if (raw.isNullOrBlank()) return null
        return try {
            val dto = NtJson.decodeFromString<CachedWeatherDto>(raw)
            Weather(
                city = dto.city.ifBlank { "LOCAL" },
                temperature = dto.temp,
                condition = dto.condition,
                high = dto.high,
                low = dto.low,
                isDay = dto.day,
                updatedAt = dto.at,
                hourlyTemps = dto.hTemps,
                hourlyRainProbs = dto.hRain,
                windKmh = dto.wind,
                feelsLike = dto.feelsLike ?: Int.MIN_VALUE,
                humidity = dto.humidity?.coerceIn(-1, 100) ?: -1,
                uvIndex = dto.uv?.toFloat() ?: -1f
            )
        } catch (_: Throwable) {
            null
        }
    }
}

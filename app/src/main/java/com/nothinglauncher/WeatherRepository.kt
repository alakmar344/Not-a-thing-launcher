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
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Live weather + 12-hour forecast sparkline for the Weather element & Dock Space (Open-Meteo, no API key).
 * A manual city can be set from Settings; otherwise the approximate city is resolved from the network's public IP.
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
    private val listeners = CopyOnWriteArraySet<(Weather?) -> Unit>()
    private val cityGeneration = AtomicInteger(0)

    private const val CACHE_FRESH_MS = 30 * 60 * 1000L
    private const val RETRY_BACKOFF_MS = 5 * 60 * 1000L
    private const val MAX_HTTP_BYTES = 1024 * 1024
    private val IP_LOCATION_URLS = listOf("https://ipwho.is/", "https://ipapi.co/json/")
    private val USER_AGENT = "NotAThingLauncher/${BuildConfig.VERSION_NAME} (Android)"

    private class ParsedCache(val raw: String?, val value: Weather?)

    @Volatile
    private var parsedCache: ParsedCache? = null

    fun cached(prefs: NothingPrefs): Weather? {
        val raw = prefs.weatherCache
        val hit = parsedCache
        if (hit != null && hit.raw == raw) return hit.value
        val parsed = parse(raw)
        parsedCache = ParsedCache(raw, parsed)
        return parsed
    }

    fun isFresh(weather: Weather?): Boolean {
        if (weather == null) return false
        val age = System.currentTimeMillis() - weather.updatedAt
        return age in 0 until CACHE_FRESH_MS
    }

    fun addListener(prefs: NothingPrefs, listener: (Weather?) -> Unit): Weather? {
        listeners += listener
        val cached = cached(prefs)
        main.post { if (listener in listeners) listener(cached) }
        return cached
    }

    fun removeListener(listener: (Weather?) -> Unit) {
        listeners -= listener
    }

    fun hasListeners(): Boolean = listeners.isNotEmpty()

    fun refresh(
        context: Context,
        prefs: NothingPrefs,
        force: Boolean = false,
        callback: (Weather?) -> Unit
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force) {
            val cached = cached(prefs)
            val inBackoff = hasAttempted && (nowElapsed - lastAttemptElapsedMs) in 0 until RETRY_BACKOFF_MS
            if (isFresh(cached) || inBackoff) {
                callback(cached)
                return
            }
        }
        val shouldStart: Boolean
        synchronized(fetchLock) {
            pendingCallbacks += callback
            if (running) {
                if (force) rerunRequested = true
                shouldStart = false
            } else {
                running = true
                hasAttempted = true
                lastAttemptElapsedMs = nowElapsed
                shouldStart = true
            }
        }
        if (shouldStart) {
            val appCtx = context.applicationContext ?: context
            io.execute { runFetch(appCtx, prefs) }
        }
    }

    private fun runFetch(context: Context, prefs: NothingPrefs) {
        while (true) {
            val generation: Int
            synchronized(fetchLock) {
                rerunRequested = false
                generation = cityGeneration.get()
            }
            val result = try {
                fetch(context, prefs)
            } catch (_: Exception) {
                null
            }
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
        val json = getJson(url) ?: return null
        val current = json.optJSONObject("current") ?: return null
        val daily = json.optJSONObject("daily")
        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (temp.isNaN()) return null
        val apparentRaw = current.optDouble("apparent_temperature", Double.NaN)
        val feelsLike = if (!apparentRaw.isNaN()) apparentRaw.roundToInt() else Int.MIN_VALUE
        val humidity = if (current.has("relative_humidity_2m")) current.optInt("relative_humidity_2m", -1).coerceIn(0, 100) else -1
        val uvRaw = current.optDouble("uv_index", Double.NaN)
        val uvIndex = if (!uvRaw.isNaN() && uvRaw >= 0.0) uvRaw.toFloat() else -1f
        val code = current.optInt("weather_code", -1)
        val isDay = current.optInt("is_day", 1) == 1
        val wind = current.optDouble("wind_speed_10m", 0.0).takeUnless { it.isNaN() }?.roundToInt() ?: 0
        val high = (daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp) ?: temp)
            .takeUnless { it.isNaN() }?.roundToInt() ?: temp.roundToInt()
        val low = (daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp) ?: temp)
            .takeUnless { it.isNaN() }?.roundToInt() ?: temp.roundToInt()

        val hourly = json.optJSONObject("hourly")
        val hTemps = ArrayList<Int>(12)
        val hRain = ArrayList<Int>(12)
        if (hourly != null) {
            val tArr = hourly.optJSONArray("temperature_2m")
            val rArr = hourly.optJSONArray("precipitation_probability")
            val startIdx = resolveHourlyStartIndex(
                json,
                Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            )
            if (tArr != null) {
                for (i in 0 until 12) {
                    val idx = startIdx + i
                    if (idx < tArr.length()) {
                        val tv = tArr.optDouble(idx, Double.NaN)
                        if (!tv.isNaN()) hTemps += tv.roundToInt()
                    }
                    if (rArr != null && idx < rArr.length()) {
                        hRain += rArr.optInt(idx, 0).coerceIn(0, 100)
                    }
                }
            }
        }

        val displayCity = city.trim().take(80).ifEmpty { "LOCAL" }
        return Weather(
            city = displayCity,
            temperature = temp.roundToInt(),
            condition = conditionFor(code),
            high = high,
            low = low,
            isDay = isDay,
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
    internal fun resolveHourlyStartIndex(json: JSONObject, fallbackHour: Int): Int {
        val currentTime = json.optJSONObject("current")?.optString("time", "").orEmpty()
        val hTimeArr = json.optJSONObject("hourly")?.optJSONArray("time")
        if (currentTime.length >= 13 && hTimeArr != null) {
            val hourPrefix = currentTime.substring(0, 13)
            for (i in 0 until hTimeArr.length()) {
                val entry = hTimeArr.optString(i, "")
                if (entry.startsWith(hourPrefix)) return i
            }
        }
        if (currentTime.length >= 13) {
            val parsedHour = currentTime.substring(11, 13).toIntOrNull()
            if (parsedHour != null && parsedHour in 0..23) return parsedHour
        }
        return fallbackHour.coerceIn(0, 23)
    }

    private fun geocode(name: String): Pair<Double, Double>? {
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(name, "UTF-8") + "&count=1&language=en&format=json"
        val json = getJson(url) ?: return null
        val results = json.optJSONArray("results") ?: return null
        val first = results.optJSONObject(0) ?: return null
        val lat = first.optDouble("latitude", Double.NaN)
        val lon = first.optDouble("longitude", Double.NaN)
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    @VisibleForTesting
    internal fun resolveCoordinates(context: Context, prefs: NothingPrefs): Triple<Double, Double, String>? {
        val manual = prefs.weatherCity.trim()
        if (manual.isNotEmpty()) {
            val geo = geocode(manual) ?: return null
            return Triple(geo.first, geo.second, manual)
        }
        resolveCoarseLocation(context)?.let { return it }
        ipLocation()?.let { return it }
        val fallback = geocode("London") ?: return null
        return Triple(fallback.first, fallback.second, "London")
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
        // Round to ~1.1 km grid before querying Open-Meteo.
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

    private fun ipLocation(): Triple<Double, Double, String>? =
        IP_LOCATION_URLS.firstNotNullOfOrNull { url -> getJson(url)?.let(::parseIpLocation) }

    private fun parseIpLocation(json: JSONObject): Triple<Double, Double, String>? {
        if (!json.optBoolean("success", true)) return null
        val lat = json.optDouble("latitude", Double.NaN)
        val lon = json.optDouble("longitude", Double.NaN)
        fun field(name: String): String =
            if (json.isNull(name)) "" else json.optString(name, "").trim().take(80)
        val city = field("city").ifBlank { field("region") }.ifBlank { "LOCAL" }
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return Triple(lat, lon, city)
    }

    private fun getJson(urlString: String): JSONObject? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            if (!url.protocol.equals("https", ignoreCase = true)) return null
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { input ->
                val buf = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_HTTP_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            JSONObject(String(bytes, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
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

    private fun serialize(w: Weather): String = JSONObject().apply {
        put("city", w.city)
        put("temp", w.temperature)
        put("condition", w.condition)
        put("high", w.high)
        put("low", w.low)
        put("day", w.isDay)
        put("at", w.updatedAt)
        put("wind", w.windKmh)
        if (w.feelsLike != Int.MIN_VALUE) put("feelsLike", w.feelsLike)
        if (w.humidity >= 0) put("humidity", w.humidity)
        if (w.uvIndex >= 0f) put("uv", w.uvIndex.toDouble())
        put("hTemps", JSONArray(w.hourlyTemps))
        put("hRain", JSONArray(w.hourlyRainProbs))
    }.toString()

    private fun parse(raw: String?): Weather? {
        if (raw.isNullOrBlank()) return null
        return try {
            val o = JSONObject(raw)
            if (!o.has("temp")) return null
            val hTemps = o.optJSONArray("hTemps")?.let { arr ->
                (0 until arr.length()).map { arr.optInt(it) }
            }.orEmpty()
            val hRain = o.optJSONArray("hRain")?.let { arr ->
                (0 until arr.length()).map { arr.optInt(it) }
            }.orEmpty()
            Weather(
                city = o.optString("city", "").ifBlank { "LOCAL" },
                temperature = o.optInt("temp"),
                condition = o.optString("condition", ""),
                high = o.optInt("high"),
                low = o.optInt("low"),
                isDay = o.optBoolean("day", true),
                updatedAt = o.optLong("at", 0L),
                hourlyTemps = hTemps,
                hourlyRainProbs = hRain,
                windKmh = o.optInt("wind", 0),
                feelsLike = if (o.has("feelsLike")) o.optInt("feelsLike", Int.MIN_VALUE) else Int.MIN_VALUE,
                humidity = if (o.has("humidity")) o.optInt("humidity", -1).coerceIn(-1, 100) else -1,
                uvIndex = if (o.has("uv")) o.optDouble("uv", -1.0).toFloat() else -1f
            )
        } catch (_: Exception) {
            null
        }
    }
}

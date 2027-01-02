package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Responsive Nothing-style Weather view:
 * - Compact (2x2): city header, dot-matrix temperature, scaled condition glyph, concise condition.
 * - Wide (4x2+): side-by-side temperature + glyph + 12-hour dot-matrix temperature sparkline.
 */
class WeatherDotsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs), com.nothinglauncher.core.FontHelper.FontAware {

    private val density = resources.displayMetrics.density

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_on)
    }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_off)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_brand)
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentPaint.color
        alpha = 0x24
    }
    private val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_on)
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
        fontFeatureSettings = "tnum"
        letterSpacing = -0.045f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
        letterSpacing = 0.01f
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.REGULAR) } catch (_: Exception) { null }
    }
    private val sparkAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, resources.displayMetrics)
        letterSpacing = 0.01f
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { textPaint.typeface }
        textAlign = Paint.Align.RIGHT
        alpha = 0xC8
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13.5f, resources.displayMetrics)
        letterSpacing = -0.005f
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
    }

    override fun onFontFamilyChanged(family: com.nothinglauncher.core.data.BootPrefs.FontFamily) {
        val med = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
        val reg = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.REGULAR) } catch (_: Exception) { null }
        tempPaint.typeface = med
        sparkAxisPaint.typeface = med
        titlePaint.typeface = med
        textPaint.typeface = reg
        invalidate()
    }

    var accentColor: Int
        get() = accentPaint.color
        set(value) {
            accentPaint.color = value
            haloPaint.color = value
            haloPaint.alpha = 0x24
            invalidate()
        }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        tempPaint.color = sc.textPrimary
        titlePaint.color = sc.textPrimary
        textPaint.color = sc.textSecondary
        sparkAxisPaint.color = sc.textSecondary
        sparkAxisPaint.alpha = 0xC8
        invalidate()
    }

    private val moonPath = Path()
    private val biteRect = Path()
    private var moonKeyX = Float.NaN
    private var moonKeyY = Float.NaN

    private var cityUpper = ""
    private var conditionUpper = ""
    private var conditionKey = ""

    var city: String = ""
        set(value) {
            field = value
            cityUpper = value.trim().lowercase(Locale.getDefault())
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            invalidate()
        }

    var temperature: String = "--\u00B0"
        set(value) { field = value; invalidate() }

    var condition: String = context.getString(R.string.weather_loading)
        set(value) {
            field = value
            conditionUpper = value.trim().lowercase(Locale.getDefault())
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            conditionKey = value.uppercase(Locale.US)
            invalidate()
        }

    var highLow: String = ""
        set(value) {
            field = value
            displayFooter = if (detailMode == 0 && lastWeather != null) {
                "${lastWeather!!.high}\u00B0 / ${lastWeather!!.low}\u00B0"
            } else {
                value
            }
            invalidate()
        }

    private var displayFooter: String = ""

    var isDay: Boolean = true
        set(value) { field = value; invalidate() }

    var hourlyTemps: List<Int> = emptyList()
        set(value) {
            field = value
            val count = min(value.size, 12)
            if (count >= 2) {
                var lo = Int.MAX_VALUE
                var hi = Int.MIN_VALUE
                for (i in 0 until count) {
                    val t = value[i]
                    if (t < lo) lo = t
                    if (t > hi) hi = t
                }
                sparkMinLabel = "${lo}\u00B0"
                sparkMaxLabel = "${hi}\u00B0"
            } else {
                sparkMinLabel = ""
                sparkMaxLabel = ""
            }
            invalidate()
        }

    var hourlyRainProbs: List<Int> = emptyList()
        set(value) { field = value; invalidate() }

    var windKmh: Int = 0
        set(value) { field = value; invalidate() }

    /** 0 = H/L + Wind (default), 1 = Feels / Humidity / UV, 2 = 12h Peak + Rain %. */
    var detailMode: Int = 0
        set(value) {
            val next = ((value % 3) + 3) % 3
            if (field == next) return
            field = next
            applyDetailFooter(lastWeather)
            invalidate()
        }

    private var lastWeather: WeatherRepository.Weather? = null
    private var sparkMinLabel: String = ""
    private var sparkMaxLabel: String = ""

    fun cycleDetailMode(): Int {
        detailMode = (detailMode + 1) % 3
        return detailMode
    }

    init {
        conditionUpper = condition.uppercase()
        conditionKey = condition.uppercase(Locale.US)
        contentDescription = condition
    }

    fun bind(weather: WeatherRepository.Weather?) {
        lastWeather = weather
        if (weather == null) {
            city = context.getString(R.string.weather_local)
            temperature = "--\u00B0"
            condition = context.getString(R.string.weather_unavailable)
            highLow = context.getString(R.string.weather_tap_refresh)
            hourlyTemps = emptyList()
            hourlyRainProbs = emptyList()
            windKmh = 0
            contentDescription = condition
            return
        }
        city = weather.city
        temperature = "${weather.temperature}\u00B0"
        condition = weather.condition
        windKmh = weather.windKmh
        isDay = weather.isDay
        hourlyTemps = weather.hourlyTemps
        hourlyRainProbs = weather.hourlyRainProbs
        applyDetailFooter(weather)
        val spokenCond = weather.condition.lowercase(Locale.getDefault())
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        contentDescription = "${weather.city}, ${weather.temperature}\u00B0, $spokenCond"
    }

    private fun applyDetailFooter(weather: WeatherRepository.Weather?) {
        if (weather == null) return
        highLow = when (detailMode) {
            1 -> {
                val parts = ArrayList<String>(3)
                if (weather.feelsLike != Int.MIN_VALUE) parts += context.getString(R.string.nt_weather_feels_fmt, weather.feelsLike)
                if (weather.humidity >= 0) parts += context.getString(R.string.nt_weather_hum_fmt, weather.humidity)
                if (weather.uvIndex >= 0f) parts += context.getString(R.string.nt_weather_uv_fmt, weather.uvIndex.roundToInt())
                if (parts.isEmpty()) context.getString(R.string.nt_weather_wind_fmt, weather.windKmh) else parts.joinToString(" \u00B7 ")
            }
            2 -> {
                val maxRain = weather.hourlyRainProbs.take(12).maxOrNull() ?: 0
                val temps = weather.hourlyTemps.take(12)
                if (temps.isNotEmpty()) {
                    context.getString(R.string.nt_weather_12h_fmt, temps.min(), temps.max(), maxRain)
                } else {
                    "${context.getString(R.string.nt_weather_rain_fmt, maxRain)} \u00B7 ${context.getString(R.string.nt_weather_wind_fmt, weather.windKmh)}"
                }
            }
            else -> if (weather.windKmh > 0) {
                "H:${weather.high}\u00B0  L:${weather.low}\u00B0  \u00B7  ${weather.windKmh}KM/H"
            } else {
                "H:${weather.high}\u00B0  L:${weather.low}\u00B0"
            }
        }
        displayFooter = when (detailMode) {
            1, 2 -> highLow
            else -> "${weather.high}\u00B0 / ${weather.low}\u00B0"
        }
    }

    private var fitCityKey: String? = null
    private var fitCityMaxW = -1f
    private var cachedCityText = ""
    private var fitCondKey: String? = null
    private var fitCondMaxW = -1f
    private var cachedCondText = ""
    private var fitHlKey: String? = null
    private var fitHlMaxW = -1f
    private var cachedHlText = ""

    private fun ellipsizeToWidth(src: String, paint: Paint, maxW: Float): String {
        if (src.isEmpty() || maxW <= 0f) return ""
        val fit = paint.breakText(src, true, maxW, null)
        return if (fit < src.length && fit > 1) src.substring(0, fit - 1).trimEnd() + "\u2026" else src.substring(0, fit)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val compact = width < height * 1.45f
        val showSpark = hourlyTemps.size >= 4 && (!compact || height >= 132f * density)
        val padX = (if (compact) 12f else 14f) * density
        val padY = (if (compact) 14f else 16f) * density

        // 1. Clean City header (no red-dot prefix)
        val cityX = padX
        val maxCityW = (if (compact) width - padX - 28f * density - cityX else width - padX - cityX).coerceAtLeast(0f)
        if (fitCityKey != cityUpper || fitCityMaxW != maxCityW) {
            cachedCityText = ellipsizeToWidth(cityUpper, titlePaint, maxCityW)
            fitCityKey = cityUpper
            fitCityMaxW = maxCityW
        }
        canvas.drawText(cachedCityText, cityX, padY + 3.5f * density, titlePaint)

        // 2. Crisp Plus Jakarta Sans Light hero temperature
        tempPaint.textSize = (if (compact) 32f else 42f) * density
        val tempBaselineY = padY + (if (compact) 16f else 18f) * density - tempPaint.ascent()
        canvas.drawText(temperature, padX, tempBaselineY, tempPaint)

        // 3. Precision micro-dot condition art
        if (compact) {
            canvas.save()
            val iconScale = 0.68f
            val ix = width - padX - 18f * density
            val iy = padY + 4f * density
            canvas.translate(ix, iy)
            canvas.scale(iconScale, iconScale)
            drawConditionIcon(canvas, 0f, 0f)
            canvas.restore()
        } else {
            val iconCx = width - padX - 30f * density
            val iconCy = padY + 18f * density + tempPaint.textSize * 0.48f
            drawConditionIcon(canvas, iconCx, iconCy)
        }

        // 4. Footer: condition + high/low + optional 12h dot sparkline on wide or tall tiles
        val footerY = height - 13f * density
        val leftMaxW = (if (showSpark && !compact) width * 0.48f else (width - padX * 2f)).coerceAtLeast(0f)
        val condY = if (showSpark && compact) footerY - 58f * density else footerY - 14f * density
        val hlY = if (showSpark && compact) footerY - 44f * density else footerY
        if (fitCondKey != conditionUpper || fitCondMaxW != leftMaxW) {
            cachedCondText = ellipsizeToWidth(conditionUpper, titlePaint, leftMaxW)
            fitCondKey = conditionUpper
            fitCondMaxW = leftMaxW
        }
        canvas.drawText(cachedCondText, padX, condY, titlePaint)
        val shownFooter = displayFooter.ifBlank { highLow }
        if (shownFooter.isNotBlank()) {
            if (fitHlKey != shownFooter || fitHlMaxW != leftMaxW) {
                cachedHlText = ellipsizeToWidth(shownFooter, textPaint, leftMaxW)
                fitHlKey = shownFooter
                fitHlMaxW = leftMaxW
            }
            canvas.drawText(cachedHlText, padX, hlY, textPaint)
        }

        if (showSpark) {
            if (compact) {
                drawSparkline(canvas, padX, footerY - 26f * density, width - padX, footerY - 2f * density)
            } else {
                drawSparkline(canvas, width * 0.54f, footerY - 24f * density, width - padX, footerY - 2f * density)
            }
        }
    }

    private val sparkFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sparkLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val sparkPath = Path()
    private val sparkFillPath = Path()
    private var sparkGradTop = -1f
    private var sparkGradBottom = -1f
    private var sparkGradColor = 0
    private var cachedAxisMax = ""
    private var cachedAxisMin = ""
    private var cachedAxisSize = -1f
    private var cachedAxisTf: android.graphics.Typeface? = null
    private var cachedMaxAxisW = 0f

    private fun drawSparkline(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        val count = min(hourlyTemps.size, 12)
        if (count < 2 || right <= left || bottom <= top) return
        var minT = Int.MAX_VALUE
        var maxT = Int.MIN_VALUE
        for (i in 0 until count) {
            val v = hourlyTemps[i]
            if (v < minT) minT = v
            if (v > maxT) maxT = v
        }
        val span = (maxT - minT).coerceAtLeast(1)
        val axisSize = sparkAxisPaint.textSize
        val axisTf = sparkAxisPaint.typeface
        if (cachedAxisMax != sparkMaxLabel || cachedAxisMin != sparkMinLabel ||
            cachedAxisSize != axisSize || cachedAxisTf !== axisTf
        ) {
            cachedAxisMax = sparkMaxLabel
            cachedAxisMin = sparkMinLabel
            cachedAxisSize = axisSize
            cachedAxisTf = axisTf
            cachedMaxAxisW = maxOf(
                sparkAxisPaint.measureText(sparkMaxLabel),
                sparkAxisPaint.measureText(sparkMinLabel)
            )
        }
        val maxAxisW = cachedMaxAxisW
        val labelMargin = if (maxAxisW > 0f) maxAxisW + 10f * density else 0f
        val plotRight = (right - labelMargin).coerceAtLeast(left + 12f * density)
        val stepX = (plotRight - left) / (count - 1).coerceAtLeast(1)
        val dotR = 1.75f * density
        val rainY = bottom + 4.5f * density
        val heightSpan = bottom - top

        sparkPath.reset()
        sparkFillPath.reset()
        sparkLinePaint.color = onPaint.color
        sparkLinePaint.alpha = 0xB8

        var prevX = left
        var prevY = bottom - ((hourlyTemps[0] - minT).toFloat() / span) * heightSpan
        sparkPath.moveTo(prevX, prevY)
        sparkFillPath.moveTo(prevX, bottom)
        sparkFillPath.lineTo(prevX, prevY)

        var cx = left
        for (idx in 1 until count) {
            cx += stepX
            val cy = bottom - ((hourlyTemps[idx] - minT).toFloat() / span) * heightSpan
            val midX = (prevX + cx) * 0.5f
            sparkPath.cubicTo(midX, prevY, midX, cy, cx, cy)
            sparkFillPath.cubicTo(midX, prevY, midX, cy, cx, cy)
            prevX = cx
            prevY = cy
        }
        sparkFillPath.lineTo(prevX, bottom)
        sparkFillPath.close()

        val areaBase = onPaint.color
        if (sparkGradTop != top || sparkGradBottom != bottom || sparkGradColor != areaBase) {
            sparkGradTop = top
            sparkGradBottom = bottom
            sparkGradColor = areaBase
            val fillStart = android.graphics.Color.argb(
                0x2A,
                android.graphics.Color.red(areaBase),
                android.graphics.Color.green(areaBase),
                android.graphics.Color.blue(areaBase)
            )
            sparkFillPaint.shader = android.graphics.LinearGradient(
                0f, top, 0f, bottom,
                fillStart, 0x00000000,
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(sparkFillPath, sparkFillPaint)
        canvas.drawPath(sparkPath, sparkLinePaint)

        cx = left
        for (idx in 0 until count) {
            val t = hourlyTemps[idx]
            val norm = (t - minT).toFloat() / span.toFloat()
            val cy = bottom - norm * heightSpan
            val rainPct = if (idx < hourlyRainProbs.size) hourlyRainProbs[idx] else 0
            if (rainPct >= 25) {
                canvas.drawCircle(cx, rainY, if (rainPct >= 60) 1.5f * density else 1.1f * density, accentPaint)
            }
            if (idx == 0 || t == maxT) {
                if (idx == 0) canvas.drawCircle(cx, cy, dotR * 2.1f, haloPaint)
                canvas.drawCircle(cx, cy, dotR * 1.25f, if (idx == 0) accentPaint else onPaint)
            }
            cx += stepX
        }
        if (sparkMaxLabel.isNotEmpty() && right - plotRight >= labelMargin * 0.85f) {
            if (top >= 88f * density) {
                canvas.drawText("12h", right, top - 7f * density, sparkAxisPaint)
            }
            canvas.drawText(sparkMaxLabel, right, top + 6f * density, sparkAxisPaint)
            canvas.drawText(sparkMinLabel, right, bottom + 2f * density, sparkAxisPaint)
        }
    }

    private fun drawConditionIcon(canvas: Canvas, cx: Float, cy: Float) {
        val c = conditionKey
        val thunder = c.contains("THUNDER")
        val rain = c.contains("RAIN") || c.contains("DRIZZLE") || c.contains("SHOWER")
        val snow = c.contains("SNOW")
        val cloudy = thunder || rain || snow || c.contains("CLOUD") || c.contains("OVERCAST") || c.contains("FOG")
        if (!cloudy && isDay) {
            canvas.drawCircle(cx, cy, 7.6f * density, onPaint)
            val rayDist = 15.5f * density
            val outerDist = 20.5f * density
            val rayR = 1.75f * density
            val outerR = 1.05f * density
            for (i in 0 until 8) {
                val rx = cx + rayDist * SUN_COS_8[i]
                val ry = cy + rayDist * SUN_SIN_8[i]
                canvas.drawCircle(rx, ry, rayR, if (i % 2 == 0) accentPaint else onPaint)
                if (i % 2 == 1) {
                    canvas.drawCircle(cx + outerDist * SUN_COS_8[i], cy + outerDist * SUN_SIN_8[i], outerR, offPaint)
                }
            }
            return
        }
        if (!cloudy && !isDay) {
            if (cx != moonKeyX || cy != moonKeyY) {
                moonKeyX = cx; moonKeyY = cy
                moonPath.reset()
                moonPath.addCircle(cx, cy, 10f * density, Path.Direction.CW)
                biteRect.reset()
                biteRect.addCircle(cx + 5f * density, cy - 3f * density, 9f * density, Path.Direction.CW)
                moonPath.op(biteRect, Path.Op.DIFFERENCE)
            }
            canvas.drawPath(moonPath, onPaint)
            canvas.drawCircle(cx - 1f * density, cy + 1f * density, 2f * density, accentPaint)
            canvas.drawCircle(cx + 12f * density, cy - 9f * density, 1.25f * density, onPaint)
            return
        }
        val cloudY = cy - 2f * density
        for (col in -4..4) {
            val px = cx + col * 4.2f * density
            val lift = (4 - kotlin.math.abs(col)).coerceAtLeast(0)
            canvas.drawCircle(px, cloudY - lift * 1.4f * density, 2.4f * density, onPaint)
        }
        for (col in -4..4) {
            canvas.drawCircle(cx + col * 4.2f * density, cloudY + 4f * density, 2.4f * density, onPaint)
        }
        if (thunder) {
            canvas.drawCircle(cx + 1.5f * density, cloudY + 10f * density, 2.2f * density, accentPaint)
            canvas.drawCircle(cx - 1.5f * density, cloudY + 13.5f * density, 2.0f * density, accentPaint)
            canvas.drawCircle(cx + 0.5f * density, cloudY + 17f * density, 1.5f * density, accentPaint)
        } else if (snow) {
            for (col in -3..3 step 2) {
                canvas.drawCircle(cx + col * 4.5f * density, cloudY + 12f * density, 1.7f * density, onPaint)
            }
        } else if (rain) {
            for (col in -3..3) {
                val px = cx + col * 4.5f * density
                val py = cloudY + 11f * density + (if (col % 2 == 0) 0f else 3f * density)
                canvas.drawCircle(px, py, 1.5f * density, if (col == 0) accentPaint else onPaint)
            }
        }
    }

    private companion object {
        val SUN_COS_8 = FloatArray(8) { i -> cos(Math.toRadians(i * 45.0)).toFloat() }
        val SUN_SIN_8 = FloatArray(8) { i -> sin(Math.toRadians(i * 45.0)).toFloat() }
    }
}

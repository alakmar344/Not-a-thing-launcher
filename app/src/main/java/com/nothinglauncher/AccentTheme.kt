package com.nothinglauncher

import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Lucent Paper & Obsidian v1.0 accent palette and widget surface resolver.
 * Default is canonical Signal Red (#C41926 light / #FF525C dark).
 */
object AccentTheme {

    enum class Palette(val colorHex: Int, val labelRes: Int) {
        RED(0xFFC41926.toInt(), R.string.accent_red),
        AMBER(0xFFC2874A.toInt(), R.string.accent_amber),
        PHOSPHOR(0xFF4B8E6C.toInt(), R.string.accent_phosphor),
        COBALT(0xFF4A5E82.toInt(), R.string.accent_cobalt),
        MONO(0xFF7D828E.toInt(), R.string.accent_mono),
        DYNAMIC(0xFFC41926.toInt(), R.string.accent_dynamic)
    }

    enum class WidgetSurface(val labelRes: Int) {
        DEFAULT(R.string.nt_surface_default),
        DARK(R.string.nt_surface_dark),
        PAPER(R.string.nt_surface_paper),
        GLASS(R.string.nt_surface_glass)
    }

    enum class SurfacePreset(val labelRes: Int) {
        DEFAULT(R.string.nt_surface_preset_default),
        CONTRAST(R.string.nt_surface_preset_contrast),
        DARK(R.string.nt_surface_preset_dark),
        PAPER(R.string.nt_surface_preset_paper),
        GLASS(R.string.nt_surface_preset_glass),
        LIQUID(R.string.nt_surface_preset_liquid)
    }

    val WIDGET_SURFACE_KEYS: List<Pair<String, Int>> = listOf(
        "clock" to R.string.element_clock,
        "battery" to R.string.battery,
        "calendar" to R.string.calendar_widget,
        "weather" to R.string.element_weather,
        "media" to R.string.element_media,
        "timer" to R.string.element_timer,
        "note" to R.string.element_note,
        "habit" to R.string.element_habit,
        "vitals" to R.string.element_vitals,
        "compass" to R.string.element_compass,
        "folder" to R.string.element_folder,
        "desk" to R.string.element_desk,
        "kinetic" to R.string.element_kinetic,
        "toggles" to R.string.element_toggles,
        "bento_stack" to R.string.nt_bento_widget_label,
        "year_dots" to R.string.nt_year_widget_label,
        "intention" to R.string.nt_element_intention
    )

    private val CONTRAST_MAP: Map<String, WidgetSurface> = mapOf(
        "clock" to WidgetSurface.DARK,
        "battery" to WidgetSurface.PAPER,
        "calendar" to WidgetSurface.PAPER,
        "weather" to WidgetSurface.DARK,
        "media" to WidgetSurface.GLASS,
        "timer" to WidgetSurface.DARK,
        "note" to WidgetSurface.PAPER,
        "habit" to WidgetSurface.GLASS,
        "vitals" to WidgetSurface.DARK,
        "compass" to WidgetSurface.DARK,
        "folder" to WidgetSurface.GLASS,
        "desk" to WidgetSurface.DARK,
        "kinetic" to WidgetSurface.DARK,
        "toggles" to WidgetSurface.GLASS,
        "bento_stack" to WidgetSurface.GLASS,
        "year_dots" to WidgetSurface.PAPER,
        "intention" to WidgetSurface.GLASS
    )

    private val LIQUID_MAP: Map<String, WidgetSurface> = mapOf(
        "clock" to WidgetSurface.GLASS,
        "battery" to WidgetSurface.PAPER,
        "calendar" to WidgetSurface.GLASS,
        "weather" to WidgetSurface.GLASS,
        "media" to WidgetSurface.GLASS,
        "timer" to WidgetSurface.GLASS,
        "note" to WidgetSurface.PAPER,
        "habit" to WidgetSurface.GLASS,
        "vitals" to WidgetSurface.GLASS,
        "compass" to WidgetSurface.GLASS,
        "folder" to WidgetSurface.GLASS,
        "desk" to WidgetSurface.GLASS,
        "kinetic" to WidgetSurface.DARK,
        "toggles" to WidgetSurface.GLASS,
        "bento_stack" to WidgetSurface.GLASS,
        "year_dots" to WidgetSurface.GLASS,
        "intention" to WidgetSurface.GLASS
    )

    fun applySurfacePreset(context: Context, preset: SurfacePreset) {
        val prefs = NothingPrefs.get(context)
        prefs.editBatch {
            when (preset) {
                SurfacePreset.DEFAULT -> clearAllWidgetSurfaces()
                SurfacePreset.CONTRAST -> WIDGET_SURFACE_KEYS.forEach { (k, _) ->
                    setWidgetSurface(k, CONTRAST_MAP[k] ?: WidgetSurface.DEFAULT)
                }
                SurfacePreset.DARK -> WIDGET_SURFACE_KEYS.forEach { (k, _) ->
                    setWidgetSurface(k, WidgetSurface.DARK)
                }
                SurfacePreset.PAPER -> WIDGET_SURFACE_KEYS.forEach { (k, _) ->
                    setWidgetSurface(k, WidgetSurface.PAPER)
                }
                SurfacePreset.GLASS -> WIDGET_SURFACE_KEYS.forEach { (k, _) ->
                    setWidgetSurface(k, WidgetSurface.GLASS)
                }
                SurfacePreset.LIQUID -> WIDGET_SURFACE_KEYS.forEach { (k, _) ->
                    setWidgetSurface(k, LIQUID_MAP[k] ?: WidgetSurface.GLASS)
                }
            }
        }
    }

    fun activeSurfacePreset(context: Context): SurfacePreset {
        val prefs = NothingPrefs.get(context)
        val all = prefs.allWidgetSurfaces()
        if (all.isEmpty()) return SurfacePreset.DEFAULT
        fun matchesMap(target: (String) -> WidgetSurface): Boolean =
            WIDGET_SURFACE_KEYS.all { (k, _) -> prefs.widgetSurface(k) == target(k) }
        return when {
            matchesMap { LIQUID_MAP[it] ?: WidgetSurface.GLASS } -> SurfacePreset.LIQUID
            matchesMap { CONTRAST_MAP[it] ?: WidgetSurface.DEFAULT } -> SurfacePreset.CONTRAST
            matchesMap { WidgetSurface.PAPER } -> SurfacePreset.PAPER
            matchesMap { WidgetSurface.GLASS } -> SurfacePreset.GLASS
            matchesMap { WidgetSurface.DARK } -> SurfacePreset.DARK
            else -> {
                val clock = prefs.widgetSurface("clock")
                val battery = prefs.widgetSurface("battery")
                when {
                    clock == WidgetSurface.GLASS && battery == WidgetSurface.PAPER -> SurfacePreset.LIQUID
                    clock == WidgetSurface.DARK && battery == WidgetSurface.PAPER -> SurfacePreset.CONTRAST
                    clock == WidgetSurface.PAPER -> SurfacePreset.PAPER
                    clock == WidgetSurface.GLASS -> SurfacePreset.GLASS
                    clock == WidgetSurface.DARK -> SurfacePreset.DARK
                    else -> SurfacePreset.DEFAULT
                }
            }
        }
    }

    data class SurfaceColors(
        val onDot: Int,
        val offDot: Int,
        val textPrimary: Int,
        val textSecondary: Int
    )

    fun surfaceColors(context: Context, widgetKey: String, defaultLight: Boolean = false): SurfaceColors {
        val surface = NothingPrefs.get(context).widgetSurface(widgetKey)
        val usePaper = surface == WidgetSurface.PAPER || (surface == WidgetSurface.DEFAULT && defaultLight)
        val useDark = surface == WidgetSurface.DARK
        return when {
            usePaper -> SurfaceColors(
                onDot = ContextCompat.getColor(context, R.color.ink),
                offDot = ContextCompat.getColor(context, R.color.paper_dot_off),
                textPrimary = ContextCompat.getColor(context, R.color.ink),
                textSecondary = ContextCompat.getColor(context, R.color.ink_secondary)
            )
            useDark -> SurfaceColors(
                onDot = 0xFFEFEEEA.toInt(),
                offDot = 0xFF353947.toInt(),
                textPrimary = 0xFFEFEEEA.toInt(),
                textSecondary = 0xFFA6AAB7.toInt()
            )
            else -> SurfaceColors(
                onDot = ContextCompat.getColor(context, R.color.dot_on),
                offDot = ContextCompat.getColor(context, R.color.dot_off),
                textPrimary = ContextCompat.getColor(context, R.color.text_primary),
                textSecondary = ContextCompat.getColor(context, R.color.text_secondary)
            )
        }
    }

    @Volatile private var cachedDynamicAccent: Int = 0
    @Volatile private var cachedDynamicAtMs: Long = 0L
    private const val DYNAMIC_CACHE_TTL_MS = 60_000L

    fun invalidateDynamicAccentCache() {
        cachedDynamicAccent = 0
        cachedDynamicAtMs = 0L
    }

    fun resolveDynamicAccent(context: Context): Int {
        val now = android.os.SystemClock.uptimeMillis()
        val existing = cachedDynamicAccent
        if (existing != 0 && now - cachedDynamicAtMs in 0..DYNAMIC_CACHE_TTL_MS) return existing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try {
                val wm = WallpaperManager.getInstance(context)
                val colors = wm?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (colors != null) {
                    val candidates = listOfNotNull(colors.primaryColor, colors.secondaryColor, colors.tertiaryColor)
                    val hsv = FloatArray(3)
                    var best: Int? = null
                    var bestScore = -1f
                    for (c in candidates) {
                        val argb = c.toArgb()
                        Color.colorToHSV(argb, hsv)
                        val sat = hsv[1]
                        val v = hsv[2]
                        val score = sat * 1.4f + if (v in 0.35f..0.92f) 0.4f else 0f
                        if (score > bestScore && sat >= 0.18f) {
                            bestScore = score
                            best = argb
                        }
                    }
                    if (best != null) {
                        Color.colorToHSV(best, hsv)
                        hsv[1] = hsv[1].coerceIn(0.26f, 0.56f)
                        hsv[2] = hsv[2].coerceIn(0.56f, 0.84f)
                        val resolved = Color.HSVToColor(0xFF, hsv)
                        cachedDynamicAccent = resolved
                        cachedDynamicAtMs = now
                        return resolved
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return Palette.RED.colorHex.also {
            cachedDynamicAccent = it
            cachedDynamicAtMs = now
        }
    }

    fun accentColor(context: Context): Int {
        val prefs = NothingPrefs.get(context)
        return when {
            prefs.focusMode -> ContextCompat.getColor(context, R.color.text_secondary)
            else -> com.nothinglauncher.mindful.FocusModes.modeAccentOverride(prefs) ?: rawAccentColor(context)
        }
    }

    fun accentColorFor(context: Context, sc: SurfaceColors): Int =
        if (NothingPrefs.get(context).focusMode) sc.textSecondary else accentColor(context)

    fun rawAccentColor(context: Context): Int {
        val boot = com.nothinglauncher.core.data.BootPrefs.snapshot
        val isNight = LucentSurfaces.isNight(context)
        if (boot.accentHueDeg >= 0f) {
            val scheme = com.nothinglauncher.core.design.HctColorEngine.derive(
                boot.accentHueDeg,
                boot.accentIntensityPct
            )
            return if (isNight) scheme.accentDark else scheme.accentLight
        }
        val palette = NothingPrefs.get(context).accentPalette
        return when {
            palette == Palette.DYNAMIC -> resolveDynamicAccent(context)
            palette == Palette.COBALT && isNight -> 0xFF7E96C2.toInt()
            palette == Palette.RED && isNight -> 0xFFFF525C.toInt()
            palette == Palette.RED && !isNight -> 0xFFC41926.toInt()
            palette == Palette.AMBER && !isNight -> 0xFF945E21.toInt()
            palette == Palette.PHOSPHOR && !isNight -> 0xFF336F50.toInt()
            palette == Palette.MONO && !isNight -> 0xFF5A606E.toInt()
            else -> palette.colorHex
        }
    }

    fun softAccentColor(context: Context, alpha: Int = 0x38): Int {
        val base = accentColor(context)
        return Color.argb(alpha.coerceIn(0, 255), Color.red(base), Color.green(base), Color.blue(base))
    }

    fun tintDot(dotView: View, context: Context) {
        val c = accentColor(context)
        dotView.background?.mutate()?.setTint(c)
            ?: run { dotView.backgroundTintList = ColorStateList.valueOf(c) }
    }

    fun tintDot(dotView: View, context: Context, sc: SurfaceColors) {
        val c = accentColorFor(context, sc)
        dotView.background?.mutate()?.setTint(c)
            ?: run { dotView.backgroundTintList = ColorStateList.valueOf(c) }
    }

    fun createSwatchDrawable(context: Context, palette: Palette, selected: Boolean): GradientDrawable {
        val d = context.resources.displayMetrics.density
        val strokePx = if (selected) (1.6f * d).toInt().coerceAtLeast(2) else (0.75f * d).toInt().coerceAtLeast(1)
        val isNight = LucentSurfaces.isNight(context)
        val strokeColor = ContextCompat.getColor(
            context,
            if (selected) R.color.text_primary else R.color.hairline_strong
        )
        if (palette == Palette.DYNAMIC) {
            val dynamicCol = resolveDynamicAccent(context)
            val secondaryCol = if (isNight) 0xFF7D74C8.toInt() else 0xFF6B62B8.toInt()
            return GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(dynamicCol, secondaryCol, 0xFF5A9FB8.toInt())
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(strokePx, strokeColor)
            }
        }
        val fillColor = if (palette == Palette.MONO) {
            ContextCompat.getColor(context, R.color.dot_on)
        } else {
            palette.colorHex
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(strokePx, strokeColor)
        }
    }

    /**
     * Populates an interactive 6-dot hardware accent palette strip shared by CustomizeSheet and Settings.
     * Shows a calm hint when a Living Mode (`Night`/`Zen`) temporarily shifts the active accent.
     */
    fun populateSwatchStrip(
        context: Context,
        container: LinearLayout,
        labelView: TextView? = null,
        sizeDp: Int = 24,
        gapDp: Int = 10,
        onSelected: (Palette) -> Unit
    ) {
        val prefs = NothingPrefs.get(context)
        val d = context.resources.displayMetrics.density
        val sizePx = (sizeDp * d).toInt()
        val gapPx = (gapDp * d).toInt()
        val entries = Palette.entries
        container.removeAllViews()
        val views = ArrayList<View>(entries.size)

        fun updateSelectionUi(active: Palette) {
            entries.forEachIndexed { idx, palette ->
                val v = views[idx]
                val sel = palette == active
                v.background = createSwatchDrawable(context, palette, sel)
                v.scaleX = if (sel) 1.09f else 1f
                v.scaleY = if (sel) 1.09f else 1f
                v.isSelected = sel
                (v.parent as? View)?.isSelected = sel
            }
            if (labelView != null) {
                val baseLabel = context.getString(active.labelRes)
                val modeOverride = com.nothinglauncher.mindful.FocusModes.modeAccentOverride(prefs)
                if (modeOverride != null && !prefs.focusMode) {
                    val modeShort = context.getString(
                        com.nothinglauncher.mindful.FocusModes.resolveEffectiveMode(prefs).shortLabelRes
                    )
                    labelView.text = "$baseLabel · $modeShort"
                } else {
                    labelView.text = baseLabel
                }
            }
        }

        entries.forEachIndexed { idx, palette ->
            val dot = View(context).apply {
                isDuplicateParentStateEnabled = true
            }
            val dotLp = android.widget.FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER)
            val touchSizePx = maxOf(sizePx, (44f * d).toInt())
            val hit = android.widget.FrameLayout(context).apply {
                contentDescription = context.getString(palette.labelRes)
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.90f)
                addView(dot, dotLp)
                androidx.core.view.ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat
                    ) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isCheckable = true
                        info.isChecked = host.isSelected
                    }
                })
                setOnClickListener {
                    prefs.accentPalette = palette
                    com.nothinglauncher.core.data.LauncherDataStore.setAccentHue(context, -1f, com.nothinglauncher.core.data.BootPrefs.snapshot.accentIntensityPct)
                    updateSelectionUi(palette)
                    onSelected(palette)
                }
            }
            val lp = LinearLayout.LayoutParams(touchSizePx, touchSizePx).apply {
                if (idx > 0) marginStart = (gapPx - (touchSizePx - sizePx)).coerceAtLeast(0)
            }
            views += dot
            container.addView(hit, lp)
        }
        container.gravity = (container.gravity and Gravity.HORIZONTAL_GRAVITY_MASK) or Gravity.CENTER_VERTICAL
        updateSelectionUi(prefs.accentPalette)
    }

    private val themeListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    fun addThemeListener(listener: () -> Unit) { themeListeners += listener }
    fun removeThemeListener(listener: () -> Unit) { themeListeners -= listener }
    fun notifyThemeChanged() {
        themeListeners.forEach {
            try { it() } catch (_: Throwable) {}
        }
        com.nothinglauncher.core.LauncherStateStore.notifyThemeChanged()
    }

    fun applyWidgetSurface(view: View, context: Context, widgetKey: String, defaultLight: Boolean = false) {
        val surface = NothingPrefs.get(context).widgetSurface(widgetKey)
        val density = context.resources.displayMetrics.density
        val radius = context.resources.getDimension(R.dimen.tile_radius)
        when (surface) {
            WidgetSurface.DEFAULT -> {
                val isDark = LucentSurfaces.isNight(context)
                val useDarkSurface = isDark && !defaultLight
                val cur = view.background as? com.nothinglauncher.core.design.LucentSurfaceDrawable
                if (cur != null && cur.matchesConfig(radius, useDarkSurface, com.nothinglauncher.core.design.LucentSurfaceDrawable.Style.CARD)) return
                view.background = LucentSurfaces.forCard(context, useDarkSurface, radius)
            }
            WidgetSurface.DARK -> view.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF1C2028.toInt(), 0xFF151820.toInt())
            ).apply {
                cornerRadius = radius
                setStroke((0.45f * density).toInt().coerceAtLeast(1), 0x12FFFFFF.toInt())
            }
            WidgetSurface.PAPER -> view.background = GradientDrawable().apply {
                cornerRadius = radius
                setColor(ContextCompat.getColor(context, R.color.paper))
                if (LucentSurfaces.isNight(context)) {
                    setStroke((0.45f * density).toInt().coerceAtLeast(1), ContextCompat.getColor(context, R.color.tile_light_stroke))
                }
            }
            WidgetSurface.GLASS -> {
                val isDark = LucentSurfaces.isNight(context)
                val cur = view.background as? com.nothinglauncher.core.design.LucentSurfaceDrawable
                if (cur != null && cur.matchesConfig(radius, isDark, com.nothinglauncher.core.design.LucentSurfaceDrawable.Style.CARD)) return
                view.background = LucentSurfaces.forCard(context, isDark, radius)
            }
        }
    }

    /**
     * Styles a chip/button pill inside a widget using resolved [SurfaceColors] so PAPER surfaces
     * in dark mode and DARK surfaces in light mode always preserve crisp WCAG contrast.
     */
    fun applySurfacePill(view: TextView, sc: SurfaceColors, active: Boolean) {
        val d = view.resources.displayMetrics.density
        val pillBg = GradientDrawable().apply {
            cornerRadius = 999f * d
            if (active) {
                setColor(sc.textPrimary)
            } else {
                setColor(Color.TRANSPARENT)
                val strokeColor = Color.argb(
                    0x55,
                    Color.red(sc.textPrimary),
                    Color.green(sc.textPrimary),
                    Color.blue(sc.textPrimary)
                )
                setStroke((0.9f * d).toInt().coerceAtLeast(1), strokeColor)
            }
        }
        view.background = pillBg
        if (active) {
            // Invert relative to sc.textPrimary so active pill text stays high-contrast on any surface.
            val bgLuminance = Color.luminance(sc.textPrimary)
            view.setTextColor(if (bgLuminance > 0.5f) 0xFF151820.toInt() else 0xFFF7F6F2.toInt())
        } else {
            view.setTextColor(sc.textPrimary)
        }
    }

    /**
     * Styles a sub-tile/chip inside a widget (e.g. Hardware Toggles) so it adapts to Paper,
     * Obsidian Dark, and Frosted Glass surfaces with crisp contrast in both light and dark modes.
     */
    fun applySurfaceTile(
        view: View,
        context: Context,
        widgetKey: String,
        active: Boolean,
        defaultLight: Boolean = false
    ): SurfaceColors {
        val colors = surfaceColors(context, widgetKey, defaultLight)
        if (active) {
            view.setBackgroundResource(R.drawable.bg_tile_active)
            val activeFg = ContextCompat.getColor(context, R.color.pill_active_text)
            val sec = if (NothingPrefs.get(context).focusMode) {
                Color.argb(0xB8, Color.red(activeFg), Color.green(activeFg), Color.blue(activeFg))
            } else {
                accentColor(context)
            }
            return SurfaceColors(
                onDot = activeFg,
                offDot = colors.offDot,
                textPrimary = activeFg,
                textSecondary = sec
            )
        }
        applyWidgetSurface(view, context, widgetKey, defaultLight)
        return colors
    }
}

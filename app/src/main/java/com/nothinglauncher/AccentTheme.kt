package com.nothinglauncher

import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.HctColorEngine
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.ThemeSnapshot
import java.util.Calendar
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Cohesive v1.5 accent palette, widget style, and semantic surface-color resolver.
 *
 * All surface colors resolve from [LucentSurfaces.isNight] + [ThemeSnapshot] (never raw OS
 * `uiMode` resources), guaranteeing zero polarity mismatch across Paper/Obsidian/AMOLED and
 * mathematically enforced WCAG AA contrast across every widget and active pill/tile.
 */
object AccentTheme {

    enum class Palette(val colorHex: Int, val labelRes: Int) {
        RED(DesignTokens.SIGNAL_RED_LIGHT, R.string.accent_red),
        AMBER(DesignTokens.AMBER_LIGHT, R.string.accent_amber),
        PHOSPHOR(DesignTokens.PHOSPHOR_LIGHT, R.string.accent_phosphor),
        COBALT(DesignTokens.COBALT_LIGHT, R.string.accent_cobalt),
        MONO(DesignTokens.MONO_LIGHT, R.string.accent_mono),
        DYNAMIC(DesignTokens.SIGNAL_RED_LIGHT, R.string.accent_dynamic)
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
        "intention" to R.string.nt_element_intention,
        "away_time" to R.string.nt_away_widget_label,
        "collector" to R.string.nt_collector_widget_label,
        "quick_tile_1x1" to R.string.nt_quick_tile_1x1_label,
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
        "intention" to WidgetSurface.GLASS,
        "away_time" to WidgetSurface.PAPER,
        "collector" to WidgetSurface.GLASS,
        "quick_tile_1x1" to WidgetSurface.DARK,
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
        "intention" to WidgetSurface.GLASS,
        "away_time" to WidgetSurface.GLASS,
        "collector" to WidgetSurface.GLASS,
        "quick_tile_1x1" to WidgetSurface.GLASS,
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
        val textSecondary: Int,
        val isDark: Boolean = true,
        val surfaceBg: Int = DesignTokens.OBSIDIAN_SURFACE,
    )

    fun surfaceColors(context: Context, widgetKey: String, defaultLight: Boolean = false): SurfaceColors {
        val surface = NothingPrefs.get(context).widgetSurface(widgetKey)
        val isSystemNight = LucentSurfaces.isNight(context)
        val useDark = when (surface) {
            WidgetSurface.PAPER -> false
            WidgetSurface.DARK -> true
            WidgetSurface.GLASS -> isSystemNight
            WidgetSurface.DEFAULT -> isSystemNight && !defaultLight
        }
        val amoled = useDark && BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK
        val snap = LucentSurfaces.snapshot(context, darkMode = useDark, amoled = amoled)
        return SurfaceColors(
            onDot = snap.dotOn,
            offDot = snap.dotOff,
            textPrimary = snap.ink,
            textSecondary = snap.inkSecondary,
            isDark = useDark,
            surfaceBg = snap.surfaceRaised,
        )
    }

    @Volatile private var cachedDynamicAccent: Int = 0
    @Volatile private var cachedDynamicAtMs: Long = 0L
    private const val DYNAMIC_CACHE_TTL_MS = 60_000L

    fun invalidateDynamicAccentCache() {
        cachedDynamicAccent = 0
        cachedDynamicAtMs = 0L
    }

    fun resolveDynamicAccent(context: Context): Int {
        val isNight = LucentSurfaces.isNight(context)
        val now = android.os.SystemClock.uptimeMillis()
        val existing = cachedDynamicAccent
        if (existing != 0 && now - cachedDynamicAtMs in 0..DYNAMIC_CACHE_TTL_MS) {
            return DesignTokens.ensureReadableText(
                existing,
                if (isNight) DesignTokens.OBSIDIAN_RAISED else DesignTokens.PAPER_RAISED
            )
        }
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
                        return DesignTokens.ensureReadableText(
                            resolved,
                            if (isNight) DesignTokens.OBSIDIAN_RAISED else DesignTokens.PAPER_RAISED
                        )
                    }
                }
            } catch (_: Throwable) {
            }
        }
        val fallback = if (isNight) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT
        cachedDynamicAccent = fallback
        cachedDynamicAtMs = now
        return fallback
    }

    fun accentColor(context: Context): Int {
        val prefs = NothingPrefs.get(context)
        val isNight = LucentSurfaces.isNight(context)
        val bg = if (isNight) DesignTokens.OBSIDIAN_RAISED else DesignTokens.PAPER_RAISED
        return when {
            prefs.focusMode -> if (isNight) DesignTokens.OBSIDIAN_INK_SECONDARY else DesignTokens.PAPER_INK_SECONDARY
            else -> {
                val override = com.nothinglauncher.mindful.FocusModes.modeAccentOverride(prefs, isDark = isNight)
                DesignTokens.ensureReadableText(override ?: rawAccentColor(context, isNight), bg)
            }
        }
    }

    fun accentColorFor(context: Context, sc: SurfaceColors): Int {
        val prefs = NothingPrefs.get(context)
        if (prefs.focusMode) return sc.textSecondary
        val override = com.nothinglauncher.mindful.FocusModes.modeAccentOverride(prefs, isDark = sc.isDark)
        val raw = override ?: rawAccentColor(context, sc.isDark)
        return DesignTokens.ensureReadableText(raw, sc.surfaceBg, DesignTokens.MIN_CONTRAST_AA)
    }

    fun rawAccentColor(context: Context, isNight: Boolean = LucentSurfaces.isNight(context)): Int {
        val boot = BootPrefs.snapshot
        if (boot.accentHueDeg >= 0f) {
            val scheme = HctColorEngine.derive(boot.accentHueDeg, boot.accentIntensityPct)
            return if (isNight) scheme.accentDark else scheme.accentLight
        }
        val palette = NothingPrefs.get(context).accentPalette
        return paletteColorFor(palette, isNight, context)
    }

    fun paletteColorFor(palette: Palette, isNight: Boolean, context: Context? = null): Int = when (palette) {
        Palette.DYNAMIC -> if (context != null) resolveDynamicAccent(context) else if (isNight) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT
        Palette.RED -> if (isNight) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT
        Palette.AMBER -> if (isNight) DesignTokens.AMBER_DARK else DesignTokens.AMBER_LIGHT
        Palette.PHOSPHOR -> if (isNight) DesignTokens.PHOSPHOR_DARK else DesignTokens.PHOSPHOR_LIGHT
        Palette.COBALT -> if (isNight) DesignTokens.COBALT_DARK else DesignTokens.COBALT_LIGHT
        Palette.MONO -> if (isNight) DesignTokens.MONO_DARK else DesignTokens.MONO_LIGHT
    }

    fun softAccentColor(context: Context, alpha: Int = 0x38): Int {
        val base = accentColor(context)
        return Color.argb(alpha.coerceIn(0, 255), Color.red(base), Color.green(base), Color.blue(base))
    }

    fun destructiveColor(context: Context): Int =
        if (LucentSurfaces.isNight(context)) DesignTokens.DESTRUCTIVE_DARK else DesignTokens.DESTRUCTIVE_LIGHT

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
        val strokePx = if (selected) (DesignTokens.STROKE_ACTIVE_RING_DP * d).toInt().coerceAtLeast(2) else (DesignTokens.STROKE_CONTROL_DP * d).toInt().coerceAtLeast(1)
        val snap = LucentSurfaces.snapshot(context)
        val strokeColor = if (selected) snap.ink else snap.hairlineStrong
        if (palette == Palette.DYNAMIC) {
            val dynamicCol = resolveDynamicAccent(context)
            val secondaryCol = if (snap.isDark) 0xFF7D74C8.toInt() else 0xFF6B62B8.toInt()
            return GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(dynamicCol, secondaryCol, 0xFF5A9FB8.toInt())
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(strokePx, strokeColor)
            }
        }
        val fillColor = if (palette == Palette.MONO) snap.ink else paletteColorFor(palette, snap.isDark, context)
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(strokePx, strokeColor)
        }
    }

    /**
     * Populates the shared 6-dot accent palette strip used by CustomizeSheet and Settings.
     * Selection clears automatically when a custom HCT hue overrides preset palettes.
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

        fun updateSelectionUi(active: Palette?) {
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
                val boot = BootPrefs.snapshot
                val baseLabel = if (boot.accentHueDeg >= 0f) {
                    HctColorEngine.describeHue(boot.accentHueDeg)
                } else {
                    context.getString((active ?: prefs.accentPalette).labelRes)
                }
                val modeOverride = com.nothinglauncher.mindful.FocusModes.modeAccentOverride(
                    prefs,
                    isDark = LucentSurfaces.isNight(context)
                )
                if (modeOverride != null && !prefs.focusMode) {
                    val modeShort = context.getString(
                        com.nothinglauncher.mindful.FocusModes.resolveEffectiveMode(prefs, Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).shortLabelRes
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
            val touchSizePx = maxOf(sizePx, (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt())
            val hit = android.widget.FrameLayout(context).apply {
                contentDescription = context.getString(palette.labelRes)
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.90f)
                addView(dot, dotLp)
                ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: AccessibilityNodeInfoCompat
                    ) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isCheckable = true
                        info.isChecked = host.isSelected
                    }
                })
                setOnClickListener {
                    // Single coordinated update: clear custom hue in DataStore/BootPrefs then set preset.
                    prefs.accentPalette = palette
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
        updateSelectionUi(if (BootPrefs.snapshot.accentHueDeg >= 0f) null else prefs.accentPalette)
    }

    private val themeListeners = CopyOnWriteArraySet<() -> Unit>()

    fun addThemeListener(listener: () -> Unit) { themeListeners += listener }
    fun removeThemeListener(listener: () -> Unit) { themeListeners -= listener }
    fun notifyThemeChanged() {
        themeListeners.forEach {
            try { it() } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
            }
        }
        com.nothinglauncher.core.LauncherStateStore.notifyThemeChanged()
    }

    /** Applies the unified [LucentSurfaceDrawable] engine across all 4 `WidgetSurface` styles. */
    fun applyWidgetSurface(view: View, context: Context, widgetKey: String, defaultLight: Boolean = false) {
        val surface = NothingPrefs.get(context).widgetSurface(widgetKey)
        val radius = LucentSurfaces.scaledCornerPx(context, DesignTokens.CORNER_TILE_DP)
        val systemDark = LucentSurfaces.isNight(context)
        val useDark = when (surface) {
            WidgetSurface.PAPER -> false
            WidgetSurface.DARK -> true
            WidgetSurface.GLASS -> systemDark
            WidgetSurface.DEFAULT -> systemDark && !defaultLight
        }
        val amoled = useDark && BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK
        val tint = LucentSurfaces.adaptiveTintColor(context)
        val cur = view.background as? LucentSurfaceDrawable
        if (cur != null && cur.matchesConfig(
                radiusPx = radius,
                darkMode = useDark,
                style = LucentSurfaceDrawable.Style.CARD,
                tintColor = tint,
                amoled = amoled
            )
        ) {
            return
        }
        view.background = LucentSurfaces.forCard(
            context = context,
            darkMode = useDark,
            radiusPx = radius,
            amoled = amoled,
        )
    }

    /**
     * Styles a chip/button pill inside a widget using resolved [SurfaceColors] so contrast stays
     * WCAG AA (`>= 4.5:1`) on Paper, Obsidian, AMOLED, and Adaptive surfaces.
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
            view.setTextColor(
                DesignTokens.ensureReadableText(sc.surfaceBg, sc.textPrimary, DesignTokens.MIN_CONTRAST_AA)
            )
        } else {
            view.setTextColor(sc.textPrimary)
        }
    }

    /**
     * Styles a sub-tile inside a widget (e.g. Hardware Toggles) with guaranteed WCAG AA foreground
     * and accent contrast on both inactive and inverted-active states.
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
            val radius = LucentSurfaces.scaledCornerPx(context, DesignTokens.CORNER_CONTROL_DP)
            val activeBg = colors.textPrimary
            val activeFg = DesignTokens.ensureReadableText(colors.surfaceBg, activeBg, DesignTokens.MIN_CONTRAST_AA)
            val prefs = NothingPrefs.get(context)
            val rawAcc = if (prefs.focusMode) {
                DesignTokens.blendArgb(activeFg, activeBg, 0.22f)
            } else {
                com.nothinglauncher.mindful.FocusModes.modeAccentOverride(prefs, isDark = !colors.isDark)
                    ?: rawAccentColor(context, !colors.isDark)
            }
            val safeAccent = DesignTokens.ensureReadableText(rawAcc, activeBg, DesignTokens.MIN_CONTRAST_AA)
            view.background = GradientDrawable().apply {
                cornerRadius = radius
                setColor(activeBg)
            }
            return SurfaceColors(
                onDot = activeFg,
                offDot = DesignTokens.blendArgb(activeFg, activeBg, 0.65f),
                textPrimary = activeFg,
                textSecondary = safeAccent,
                isDark = !colors.isDark,
                surfaceBg = activeBg,
            )
        }
        applyWidgetSurface(view, context, widgetKey, defaultLight)
        return colors
    }
}

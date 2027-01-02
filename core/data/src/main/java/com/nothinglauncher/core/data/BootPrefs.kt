package com.nothinglauncher.core.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Synchronous frame-1 boot snapshot (`nt_boot_flags`, < 1 KB XML).
 *
 * Read **once** synchronously in `Application.onCreate()` so `DeviceProfile`, theme inflation,
 * and frame-1 icon rendering never flash or call `runBlocking`. Persisted authoritatively via
 * [LauncherDataStore] (hydrated asynchronously once at startup). Stateless Shizuku IPC workers
 * MUST NEVER touch this.
 */
object BootPrefs {

    const val FILE = "nt_boot_flags"

    enum class LookPreset(val id: String) {
        CLASSIC("classic"),
        LUCENT("lucent"),
        ADAPTIVE("adaptive");

        companion object {
            fun fromId(raw: String?): LookPreset =
                entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LUCENT
        }
    }

    enum class FontFamily(val id: String) {
        GEIST("geist"),
        PLUS_JAKARTA("plus_jakarta"),
        SPACE_GROTESK("space_grotesk");

        companion object {
            fun fromId(raw: String?): FontFamily =
                entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GEIST
        }
    }

    enum class ThemeMode(val id: String) {
        SYSTEM("system"),
        LIGHT("light"),
        DARK("dark"),
        BLACK("black");

        companion object {
            fun fromId(raw: String?): ThemeMode =
                entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SYSTEM
        }
    }

    /** Global concentric corner language scaling every card, widget, dock, sheet, folder & pill. */
    enum class CornerLanguage(val id: String, val scale: Float) {
        CRISP("crisp", 0.55f),
        BALANCED("balanced", 1.0f),
        SOFT("soft", 1.32f);

        companion object {
            fun fromId(raw: String?): CornerLanguage =
                entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BALANCED
        }
    }

    /** Global layout spacing & row density rhythm across chrome, sheets, Settings, and widgets. */
    enum class DensityMode(val id: String, val scale: Float) {
        COMPACT("compact", 0.88f),
        STANDARD("standard", 1.0f),
        AIRY("airy", 1.14f);

        companion object {
            fun fromId(raw: String?): DensityMode =
                entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: STANDARD
        }
    }

    data class BootSnapshot(
        val themeMode: ThemeMode = ThemeMode.SYSTEM,
        val lookPreset: LookPreset = LookPreset.LUCENT,
        val frostLevelPct: Int = DEFAULT_FROST_PCT,
        val fontFamily: FontFamily = FontFamily.GEIST,
        val accentHueDeg: Float = -1f,
        val accentIntensityPct: Int = DEFAULT_INTENSITY_PCT,
        val wallpaperTintIcons: Boolean = false,
        val clockFrameless: Boolean = true,
        val iconStyle: String = "COLOR",
        val iconShape: String = "SQUIRCLE",
        val defaultsApplied: Boolean = false,
        val v29Migrated: Boolean = false,
        val cornerLanguage: CornerLanguage = CornerLanguage.BALANCED,
        val densityMode: DensityMode = DensityMode.STANDARD,
        val folderLayout: String = "GRID",
        val v15Migrated: Boolean = false,
        val visualBlurEnabled: Boolean = true,
        val animationBlurEnabled: Boolean = true,
    )

    const val DEFAULT_FROST_PCT = 70
    const val DEFAULT_INTENSITY_PCT = 65

    private val VALID_ICON_STYLES = setOf("MONO", "COLOR", "DOTS", "GLASS")
    private val VALID_ICON_SHAPES = setOf("SQUIRCLE", "CIRCLE")
    private val VALID_FOLDER_LAYOUTS = setOf("GRID", "MAX_XL", "ARC", "RADIAL", "HERO", "STACK")

    private const val K_THEME_MODE = "theme_mode"
    private const val K_LOOK_PRESET = "look_preset"
    private const val K_FROST_PCT = "frost_pct"
    private const val K_FONT_FAMILY = "font_family"
    private const val K_ACCENT_HUE = "accent_hue_deg"
    private const val K_ACCENT_INTENSITY = "accent_intensity_pct"
    private const val K_WALLPAPER_TINT_ICONS = "wallpaper_tint_icons"
    private const val K_CLOCK_FRAMELESS = "clock_frameless"
    private const val K_ICON_STYLE = "icon_style"
    private const val K_ICON_SHAPE = "icon_shape"
    private const val K_DEFAULTS_APPLIED = "defaults_applied"
    private const val K_V29_MIGRATED = "v29_migrated"
    private const val K_CORNER_LANGUAGE = "corner_language"
    private const val K_DENSITY_MODE = "density_mode"
    private const val K_FOLDER_LAYOUT = "folder_layout"
    private const val K_V15_MIGRATED = "v15_migrated"
    private const val K_VISUAL_BLUR = "visual_blur_enabled"
    private const val K_ANIMATION_BLUR = "animation_blur_enabled"

    private val updateLock = Any()
    private val listeners = CopyOnWriteArraySet<(BootSnapshot) -> Unit>()
    private val mutableState = MutableStateFlow(BootSnapshot())

    @Volatile private var cached: BootSnapshot = BootSnapshot()
    @Volatile private var prefsRef: SharedPreferences? = null

    /** Current immutable snapshot; guaranteed safe for synchronous frame-1 reads. */
    val snapshot: BootSnapshot get() = cached

    /** Reactive stream emitting every committed [BootSnapshot] change. */
    val stateFlow: StateFlow<BootSnapshot> = mutableState.asStateFlow()

    fun sanitizeHue(hueDeg: Float): Float {
        if (!hueDeg.isFinite() || hueDeg < 0f) return -1f
        var h = hueDeg % 360f
        if (h < 0f) h += 360f
        return h
    }

    fun sanitizeIconStyle(raw: String?): String {
        val norm = raw?.trim()?.uppercase()
        return if (norm in VALID_ICON_STYLES) norm!! else "COLOR"
    }

    fun sanitizeIconShape(raw: String?): String {
        val norm = raw?.trim()?.uppercase()
        return if (norm in VALID_ICON_SHAPES) norm!! else "SQUIRCLE"
    }

    fun sanitizeFolderLayout(raw: String?): String {
        val norm = raw?.trim()?.uppercase()
        return if (norm in VALID_FOLDER_LAYOUTS) norm!! else "GRID"
    }

    private fun sanitize(raw: BootSnapshot): BootSnapshot = raw.copy(
        frostLevelPct = raw.frostLevelPct.coerceIn(0, 100),
        accentHueDeg = sanitizeHue(raw.accentHueDeg),
        accentIntensityPct = raw.accentIntensityPct.coerceIn(0, 100),
        iconStyle = sanitizeIconStyle(raw.iconStyle),
        iconShape = sanitizeIconShape(raw.iconShape),
        folderLayout = sanitizeFolderLayout(raw.folderLayout),
    )

    fun addListener(listener: (BootSnapshot) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (BootSnapshot) -> Unit) {
        listeners.remove(listener)
    }

    /** Read once inside `NothingApplication.onCreate()`. Safe to call repeatedly in unit tests. */
    fun init(context: Context): BootSnapshot {
        val appCtx = context.applicationContext ?: context
        val sp = try {
            appCtx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }
        val next = synchronized(updateLock) {
            prefsRef = sp
            val loaded = if (sp == null) {
                BootSnapshot()
            } else {
                sanitize(
                    BootSnapshot(
                        themeMode = ThemeMode.fromId(sp.getString(K_THEME_MODE, null)),
                        lookPreset = LookPreset.fromId(sp.getString(K_LOOK_PRESET, null)),
                        frostLevelPct = sp.getInt(K_FROST_PCT, DEFAULT_FROST_PCT),
                        fontFamily = FontFamily.fromId(sp.getString(K_FONT_FAMILY, null)),
                        accentHueDeg = sp.getFloat(K_ACCENT_HUE, -1f),
                        accentIntensityPct = sp.getInt(K_ACCENT_INTENSITY, DEFAULT_INTENSITY_PCT),
                        wallpaperTintIcons = sp.getBoolean(K_WALLPAPER_TINT_ICONS, false),
                        clockFrameless = sp.getBoolean(K_CLOCK_FRAMELESS, true),
                        iconStyle = sp.getString(K_ICON_STYLE, "COLOR") ?: "COLOR",
                        iconShape = sp.getString(K_ICON_SHAPE, "SQUIRCLE") ?: "SQUIRCLE",
                        defaultsApplied = sp.getBoolean(K_DEFAULTS_APPLIED, false),
                        v29Migrated = sp.getBoolean(K_V29_MIGRATED, false),
                        cornerLanguage = CornerLanguage.fromId(sp.getString(K_CORNER_LANGUAGE, null)),
                        densityMode = DensityMode.fromId(sp.getString(K_DENSITY_MODE, null)),
                        folderLayout = sp.getString(K_FOLDER_LAYOUT, "GRID") ?: "GRID",
                        v15Migrated = sp.getBoolean(K_V15_MIGRATED, false),
                        visualBlurEnabled = sp.getBoolean(K_VISUAL_BLUR, true),
                        animationBlurEnabled = sp.getBoolean(K_ANIMATION_BLUR, true),
                    )
                )
            }
            cached = loaded
            mutableState.value = loaded
            loaded
        }
        return next
    }

    private val listenerLock = Any()
    @Volatile var revision: Long = 0L
        private set

    /** Atomically updates the in-memory snapshot (invoking [transform] once) and persists via `apply()` only on change. */
    fun update(context: Context? = null, transform: (BootSnapshot) -> BootSnapshot): BootSnapshot =
        updateInternal(context, expectedRevision = -1L, transform = transform)

    /** Applies [transform] only if no newer mutation occurred since [expectedRevision]. */
    fun updateIfRevisionMatches(
        context: Context? = null,
        expectedRevision: Long,
        transform: (BootSnapshot) -> BootSnapshot,
    ): BootSnapshot = updateInternal(context, expectedRevision, transform)

    private fun updateInternal(
        context: Context?,
        expectedRevision: Long,
        transform: (BootSnapshot) -> BootSnapshot,
    ): BootSnapshot {
        val next: BootSnapshot
        val changed: Boolean
        synchronized(updateLock) {
            if (expectedRevision >= 0L && revision != expectedRevision) {
                return cached
            }
            val sp = prefsRef ?: context?.let { ctx ->
                try {
                    (ctx.applicationContext ?: ctx).getSharedPreferences(FILE, Context.MODE_PRIVATE)
                } catch (_: Throwable) {
                    null
                }
            }?.also { prefsRef = it }
            val prev = cached
            next = sanitize(transform(prev))
            changed = next != prev
            if (changed) {
                cached = next
                revision++
                mutableState.value = next
                sp?.edit()?.apply {
                    putString(K_THEME_MODE, next.themeMode.id)
                    putString(K_LOOK_PRESET, next.lookPreset.id)
                    putInt(K_FROST_PCT, next.frostLevelPct)
                    putString(K_FONT_FAMILY, next.fontFamily.id)
                    putFloat(K_ACCENT_HUE, next.accentHueDeg)
                    putInt(K_ACCENT_INTENSITY, next.accentIntensityPct)
                    putBoolean(K_WALLPAPER_TINT_ICONS, next.wallpaperTintIcons)
                    putBoolean(K_CLOCK_FRAMELESS, next.clockFrameless)
                    putString(K_ICON_STYLE, next.iconStyle)
                    putString(K_ICON_SHAPE, next.iconShape)
                    putBoolean(K_DEFAULTS_APPLIED, next.defaultsApplied)
                    putBoolean(K_V29_MIGRATED, next.v29Migrated)
                    putString(K_CORNER_LANGUAGE, next.cornerLanguage.id)
                    putString(K_DENSITY_MODE, next.densityMode.id)
                    putString(K_FOLDER_LAYOUT, next.folderLayout)
                    putBoolean(K_V15_MIGRATED, next.v15Migrated)
                    putBoolean(K_VISUAL_BLUR, next.visualBlurEnabled)
                    putBoolean(K_ANIMATION_BLUR, next.animationBlurEnabled)
                    apply()
                }
            }
        }
        if (changed) {
            synchronized(listenerLock) {
                val latest = cached
                for (listener in listeners) {
                    try {
                        listener(latest)
                    } catch (t: Throwable) {
                        if (t is VirtualMachineError) throw t
                    }
                }
            }
        }
        return next
    }

    /**
     * One-shot read-only seed from legacy `not_a_thing` SharedPreferences.
     *
     * Matches canonical `NothingPrefs` enum ordinals exactly:
     * - `NothingPrefs.Background`: `0=DOTS, 1=BLACK, 2=WALLPAPER, 3=SILK`
     * - `NothingPrefs.IconStyle`: `0=MONO, 1=COLOR, 2=DOTS, 3=GLASS`
     * - `NothingPrefs.IconShape`: `0=SQUIRCLE, 1=CIRCLE`
     * - `AccentTheme.Palette`: `0=RED, 1=AMBER, 2=PHOSPHOR, 3=COBALT, 4=MONO, 5=DYNAMIC`
     */
    fun migrateFromLegacyIfNeeded(context: Context) {
        val alreadyMigrated = synchronized(updateLock) { cached.v29Migrated }
        if (alreadyMigrated) return
        val appCtx = context.applicationContext ?: context
        val legacy = try {
            appCtx.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        } ?: return
        if (legacy.all.isEmpty()) {
            update(appCtx) { it.copy(v29Migrated = true, v15Migrated = true) }
            return
        }
        val bgOrdinal = runCatching { legacy.getInt("background", -1) }.getOrDefault(-1)
        val bgStr = runCatching { legacy.getString("background", null) }.getOrNull()
        val look = when {
            bgOrdinal == 2 || bgStr.equals("WALLPAPER", true) -> LookPreset.ADAPTIVE
            bgOrdinal == 0 || bgStr.equals("DOTS", true) -> LookPreset.CLASSIC
            bgOrdinal == 1 || bgStr.equals("BLACK", true) -> LookPreset.LUCENT
            bgOrdinal == 3 || bgStr.equals("SILK", true) -> LookPreset.LUCENT
            else -> LookPreset.LUCENT
        }
        val themeMode = when {
            bgOrdinal == 1 || bgStr.equals("BLACK", true) -> ThemeMode.BLACK
            else -> ThemeMode.SYSTEM
        }
        val iconStyle = when (runCatching { legacy.getInt("v13_icon_style", -1) }.getOrDefault(-1)) {
            0 -> "MONO"
            1 -> "COLOR"
            2 -> "DOTS"
            3 -> "GLASS"
            else -> sanitizeIconStyle(runCatching { legacy.getString("v13_icon_style", "COLOR") }.getOrNull())
        }
        val iconShape = when (runCatching { legacy.getInt("v18_icon_shape", -1) }.getOrDefault(-1)) {
            0 -> "SQUIRCLE"
            1 -> "CIRCLE"
            else -> sanitizeIconShape(runCatching { legacy.getString("v18_icon_shape", "SQUIRCLE") }.getOrNull())
        }
        val folderLayout = sanitizeFolderLayout(
            runCatching { legacy.getString("folder_layout_v0", "GRID") }.getOrNull()
        )
        // Only preserve legacy preset hue override when migrating explicitly from v29.1; preset swatches
        // are canonical in v1.5 and leave accentHueDeg at -1f so preset identity stays intact.
        update(appCtx) {
            it.copy(
                lookPreset = look,
                themeMode = themeMode,
                clockFrameless = runCatching { legacy.getBoolean("v28_clock_frameless", true) }.getOrDefault(true),
                iconStyle = iconStyle,
                iconShape = iconShape,
                folderLayout = folderLayout,
                defaultsApplied = runCatching { legacy.getBoolean("defaults_applied_v11", false) }.getOrDefault(false),
                v29Migrated = true,
                v15Migrated = true,
            )
        }
    }

    /** Test-only reset helper. */
    fun resetForTest() {
        synchronized(updateLock) {
            val fresh = BootSnapshot()
            cached = fresh
            mutableState.value = fresh
            prefsRef = null
            listeners.clear()
        }
    }
}

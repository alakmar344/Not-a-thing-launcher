package com.nothinglauncher.core.data

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Fix #4 — Minimal synchronous frame-1 boot flags (`nt_boot_flags`, < 1 KB XML).
 *
 * Read **once** synchronously in `Application.onCreate()` so `DeviceProfile`, theme inflation,
 * and frame-1 icon rendering never flash or call `runBlocking` on Android 12–14 flash storage.
 * All non-boot settings live in main-process-only [LauncherDataStore]; structured history lives
 * in main-process-only [NothingDatabase]. Stateless Shizuku IPC workers MUST NEVER touch this.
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
    )

    const val DEFAULT_FROST_PCT = 70
    const val DEFAULT_INTENSITY_PCT = 65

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

    private val updateLock = Any()
    private val listeners = CopyOnWriteArraySet<(BootSnapshot) -> Unit>()

    @Volatile private var cached: BootSnapshot = BootSnapshot()
    @Volatile private var prefsRef: SharedPreferences? = null

    /** Current immutable snapshot; guaranteed safe for synchronous frame-1 reads. */
    val snapshot: BootSnapshot get() = cached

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
                BootSnapshot(
                    themeMode = ThemeMode.fromId(sp.getString(K_THEME_MODE, null)),
                    lookPreset = LookPreset.fromId(sp.getString(K_LOOK_PRESET, null)),
                    frostLevelPct = sp.getInt(K_FROST_PCT, DEFAULT_FROST_PCT).coerceIn(0, 100),
                    fontFamily = FontFamily.fromId(sp.getString(K_FONT_FAMILY, null)),
                    accentHueDeg = sp.getFloat(K_ACCENT_HUE, -1f),
                    accentIntensityPct = sp.getInt(K_ACCENT_INTENSITY, DEFAULT_INTENSITY_PCT).coerceIn(0, 100),
                    wallpaperTintIcons = sp.getBoolean(K_WALLPAPER_TINT_ICONS, false),
                    clockFrameless = sp.getBoolean(K_CLOCK_FRAMELESS, true),
                    iconStyle = sp.getString(K_ICON_STYLE, "COLOR") ?: "COLOR",
                    iconShape = sp.getString(K_ICON_SHAPE, "SQUIRCLE") ?: "SQUIRCLE",
                    defaultsApplied = sp.getBoolean(K_DEFAULTS_APPLIED, false),
                    v29Migrated = sp.getBoolean(K_V29_MIGRATED, false),
                )
            }
            cached = loaded
            loaded
        }
        return next
    }

    /** Atomically updates the in-memory snapshot (invoking [transform] once) and persists via `apply()`. */
    fun update(context: Context? = null, transform: (BootSnapshot) -> BootSnapshot): BootSnapshot {
        val next: BootSnapshot
        val changed: Boolean
        synchronized(updateLock) {
            val sp = prefsRef ?: context?.let { ctx ->
                try {
                    (ctx.applicationContext ?: ctx).getSharedPreferences(FILE, Context.MODE_PRIVATE)
                } catch (_: Throwable) {
                    null
                }
            }?.also { prefsRef = it }
            val prev = cached
            val raw = transform(prev)
            next = raw.copy(
                frostLevelPct = raw.frostLevelPct.coerceIn(0, 100),
                accentIntensityPct = raw.accentIntensityPct.coerceIn(0, 100),
            )
            changed = next != prev
            cached = next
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
                apply()
            }
        }
        if (changed) {
            for (listener in listeners) {
                try {
                    listener(next)
                } catch (_: Throwable) {
                }
            }
        }
        return next
    }

    /** One-shot read-only seed from legacy `v29.1` SharedPreferences (`not_a_thing`) on first V0 boot. */
    fun migrateFromLegacyIfNeeded(context: Context) {
        if (cached.v29Migrated) return
        val appCtx = context.applicationContext ?: context
        val legacy = try {
            appCtx.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        } ?: return
        if (legacy.all.isEmpty()) {
            update(appCtx) { it.copy(v29Migrated = true) }
            return
        }
        // `background` is stored as ordinal Int in NothingPrefs (`0=SILK, 1=DOTS, 2=BLACK, 3=WALLPAPER`),
        // with string fallback for older test fixtures.
        val bgOrdinal = runCatching { legacy.getInt("background", -1) }.getOrDefault(-1)
        val bgStr = runCatching { legacy.getString("background", null) }.getOrNull()
        val look = when {
            bgOrdinal == 3 || bgStr.equals("WALLPAPER", true) -> LookPreset.ADAPTIVE
            bgOrdinal == 1 || bgStr.equals("DOTS", true) -> LookPreset.CLASSIC
            else -> LookPreset.LUCENT
        }
        val themeMode = when {
            bgOrdinal == 2 || bgStr.equals("BLACK", true) -> ThemeMode.BLACK
            else -> ThemeMode.SYSTEM
        }
        val iconStyle = when (runCatching { legacy.getInt("v13_icon_style", -1) }.getOrDefault(-1)) {
            0 -> "COLOR"
            1 -> "MONO"
            2 -> "GLASS"
            3 -> "DOTS"
            else -> runCatching { legacy.getString("v13_icon_style", "COLOR") }.getOrNull() ?: "COLOR"
        }
        val iconShape = when (runCatching { legacy.getInt("v18_icon_shape", -1) }.getOrDefault(-1)) {
            0 -> "SQUIRCLE"
            1 -> "CIRCLE"
            else -> runCatching { legacy.getString("v18_icon_shape", "SQUIRCLE") }.getOrNull() ?: "SQUIRCLE"
        }
        val paletteOrd = runCatching { legacy.getInt("v13_accent_palette", -1) }.getOrDefault(-1)
        val paletteHue = when (paletteOrd) {
            0 -> 3f     // RED
            1 -> 30f    // AMBER
            2 -> 149f   // PHOSPHOR
            3 -> 219f   // COBALT
            else -> -1f // MONO / DYNAMIC / unset
        }
        val paletteIntensity = if (paletteOrd == 4) 0 else DEFAULT_INTENSITY_PCT
        update(appCtx) {
            it.copy(
                lookPreset = look,
                themeMode = themeMode,
                accentHueDeg = if (it.accentHueDeg < 0f && paletteHue >= 0f) paletteHue else it.accentHueDeg,
                accentIntensityPct = if (paletteOrd == 4) paletteIntensity else it.accentIntensityPct,
                clockFrameless = runCatching { legacy.getBoolean("v28_clock_frameless", true) }.getOrDefault(true),
                iconStyle = iconStyle,
                iconShape = iconShape,
                defaultsApplied = runCatching { legacy.getBoolean("defaults_applied_v11", false) }.getOrDefault(false),
                v29Migrated = true,
            )
        }
    }

    /** Test-only reset helper. */
    fun resetForTest() {
        synchronized(updateLock) {
            cached = BootSnapshot()
            prefsRef = null
            listeners.clear()
        }
    }
}

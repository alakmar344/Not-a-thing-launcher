package com.nothinglauncher.core.data

import android.app.Application
import android.content.Context
import android.os.Process
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private const val DATASTORE_NAME = "nothing_launcher_v0"
private const val TAG = "LauncherDataStore"

/**
 * Intentionally does NOT attach `SharedPreferencesMigration(context, "not_a_thing")`:
 * Jetpack DataStore's default `MIGRATE_ALL_KEYS` calls `SharedPreferences.Editor.clear()` in
 * `cleanUp()`, which would wipe all live `NothingPrefs` settings (Vault, notes, labels, streaks).
 * One-shot non-destructive legacy seeding happens inside [BootPrefs.migrateFromLegacyIfNeeded].
 */
private val Context.internalLauncherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = DATASTORE_NAME,
)

/**
 * Main-process-only Jetpack DataStore backing all cohesive v1.5 environment settings.
 *
 * [BootPrefs] serves synchronous frame-1 reads; [LauncherDataStore] persists authoritatively
 * and hydrates back into [BootPrefs] on startup via [hydrateBootPrefs] so the two stores stay
 * bidirectionally coherent without calling `runBlocking` on the main thread.
 */
object LauncherDataStore {

    sealed interface LoadState {
        data object Loading : LoadState
        data class Loaded(val preferences: Preferences) : LoadState
    }

    object Keys {
        val LOOK_PRESET = stringPreferencesKey("v0_look_preset")
        val THEME_MODE = stringPreferencesKey("v0_theme_mode")
        val FROST_PCT = intPreferencesKey("v0_frost_pct")
        val FONT_FAMILY = stringPreferencesKey("v0_font_family")
        val ACCENT_HUE_DEG = floatPreferencesKey("v0_accent_hue_deg")
        val ACCENT_INTENSITY_PCT = intPreferencesKey("v0_accent_intensity_pct")
        val WALLPAPER_TINT_ICONS = booleanPreferencesKey("v0_wallpaper_tint_icons")
        val FOLDER_LAYOUT = stringPreferencesKey("v0_folder_layout")
        val CORNER_LANGUAGE = stringPreferencesKey("v15_corner_language")
        val DENSITY_MODE = stringPreferencesKey("v15_density_mode")
        val CLOCK_FRAMELESS = booleanPreferencesKey("v15_clock_frameless")
        val ICON_STYLE = stringPreferencesKey("v15_icon_style")
        val ICON_SHAPE = stringPreferencesKey("v15_icon_shape")
        val VISUAL_BLUR_ENABLED = booleanPreferencesKey("v21_visual_blur")
        val ANIMATION_BLUR_ENABLED = booleanPreferencesKey("v21_animation_blur")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var cachedFlow: StateFlow<LoadState>? = null
    @Volatile private var hydrated = false

    private fun isMainProcess(context: Context): Boolean {
        val processName = Application.getProcessName()
        return processName.isNullOrEmpty() || processName == context.packageName
    }

    private fun ensureMainProcess(context: Context) {
        check(isMainProcess(context)) {
            "LauncherDataStore is main-process-only; UID=${Process.myUid()} must use stateless Binder IPC."
        }
    }

    fun store(context: Context): DataStore<Preferences> {
        val appCtx = context.applicationContext ?: context
        ensureMainProcess(appCtx)
        return appCtx.internalLauncherDataStore
    }

    fun preferencesFlow(context: Context): Flow<Preferences> =
        store(context).data.catch { e ->
            if (e is IOException) {
                Log.w(TAG, "DataStore read IOException; emitting emptyPreferences()", e)
                emit(emptyPreferences())
            } else {
                throw e
            }
        }

    fun loadStateFlow(context: Context): StateFlow<LoadState> {
        cachedFlow?.let { return it }
        synchronized(this) {
            cachedFlow?.let { return it }
            val created = preferencesFlow(context)
                .map<Preferences, LoadState> { LoadState.Loaded(it) }
                .stateIn(
                    scope = scope,
                    started = SharingStarted.Eagerly,
                    initialValue = LoadState.Loading
                )
            cachedFlow = created
            return created
        }
    }

    /** Reconciles persisted DataStore values into [BootPrefs] once per process start. */
    fun hydrateBootPrefs(context: Context, onHydrated: (() -> Unit)? = null) {
        val appCtx = context.applicationContext ?: context
        if (!isMainProcess(appCtx) || hydrated) return
        hydrated = true
        val startRevision = BootPrefs.revision
        scope.launch {
            try {
                val prefs = preferencesFlow(appCtx).first()
                if (prefs.asMap().isEmpty()) {
                    onHydrated?.invoke()
                    return@launch
                }
                BootPrefs.updateIfRevisionMatches(appCtx, startRevision) { cur ->
                    cur.copy(
                        lookPreset = prefs[Keys.LOOK_PRESET]?.let { BootPrefs.LookPreset.fromId(it) } ?: cur.lookPreset,
                        themeMode = prefs[Keys.THEME_MODE]?.let { BootPrefs.ThemeMode.fromId(it) } ?: cur.themeMode,
                        frostLevelPct = prefs[Keys.FROST_PCT] ?: cur.frostLevelPct,
                        fontFamily = prefs[Keys.FONT_FAMILY]?.let { BootPrefs.FontFamily.fromId(it) } ?: cur.fontFamily,
                        accentHueDeg = prefs[Keys.ACCENT_HUE_DEG] ?: cur.accentHueDeg,
                        accentIntensityPct = prefs[Keys.ACCENT_INTENSITY_PCT] ?: cur.accentIntensityPct,
                        wallpaperTintIcons = prefs[Keys.WALLPAPER_TINT_ICONS] ?: cur.wallpaperTintIcons,
                        folderLayout = prefs[Keys.FOLDER_LAYOUT] ?: cur.folderLayout,
                        cornerLanguage = prefs[Keys.CORNER_LANGUAGE]?.let { BootPrefs.CornerLanguage.fromId(it) } ?: cur.cornerLanguage,
                        densityMode = prefs[Keys.DENSITY_MODE]?.let { BootPrefs.DensityMode.fromId(it) } ?: cur.densityMode,
                        clockFrameless = prefs[Keys.CLOCK_FRAMELESS] ?: cur.clockFrameless,
                        iconStyle = prefs[Keys.ICON_STYLE] ?: cur.iconStyle,
                        iconShape = prefs[Keys.ICON_SHAPE] ?: cur.iconShape,
                        visualBlurEnabled = prefs[Keys.VISUAL_BLUR_ENABLED] ?: cur.visualBlurEnabled,
                        animationBlurEnabled = prefs[Keys.ANIMATION_BLUR_ENABLED] ?: cur.animationBlurEnabled,
                    )
                }
                onHydrated?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                Log.w(TAG, "hydrateBootPrefs failed", t)
            }
        }
    }

    fun editAsync(context: Context, block: suspend (MutablePreferences) -> Unit) {
        val appCtx = context.applicationContext ?: context
        ensureMainProcess(appCtx)
        scope.launch {
            try {
                appCtx.internalLauncherDataStore.edit(block)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                Log.w(TAG, "editAsync failed", t)
            }
        }
    }

    fun setLookPreset(context: Context, preset: BootPrefs.LookPreset) {
        BootPrefs.update(context) { it.copy(lookPreset = preset) }
        editAsync(context) { it[Keys.LOOK_PRESET] = preset.id }
    }

    fun setThemeMode(context: Context, mode: BootPrefs.ThemeMode) {
        BootPrefs.update(context) { it.copy(themeMode = mode) }
        editAsync(context) { it[Keys.THEME_MODE] = mode.id }
    }

    fun setFrostPct(context: Context, pct: Int) {
        val clamped = pct.coerceIn(0, 100)
        BootPrefs.update(context) { it.copy(frostLevelPct = clamped) }
        editAsync(context) { it[Keys.FROST_PCT] = clamped }
    }

    fun setFontFamily(context: Context, font: BootPrefs.FontFamily) {
        BootPrefs.update(context) { it.copy(fontFamily = font) }
        editAsync(context) { it[Keys.FONT_FAMILY] = font.id }
    }

    fun setAccentHue(context: Context, hueDeg: Float, intensityPct: Int) {
        val clampedHue = BootPrefs.sanitizeHue(hueDeg)
        val clampedInt = intensityPct.coerceIn(0, 100)
        BootPrefs.update(context) { it.copy(accentHueDeg = clampedHue, accentIntensityPct = clampedInt) }
        editAsync(context) {
            it[Keys.ACCENT_HUE_DEG] = clampedHue
            it[Keys.ACCENT_INTENSITY_PCT] = clampedInt
        }
    }

    fun clearAccentHue(context: Context) {
        BootPrefs.update(context) { if (it.accentHueDeg >= 0f) it.copy(accentHueDeg = -1f) else it }
        editAsync(context) { it[Keys.ACCENT_HUE_DEG] = -1f }
    }

    fun setWallpaperTintIcons(context: Context, enabled: Boolean) {
        BootPrefs.update(context) { it.copy(wallpaperTintIcons = enabled) }
        editAsync(context) { it[Keys.WALLPAPER_TINT_ICONS] = enabled }
    }

    fun setCornerLanguage(context: Context, language: BootPrefs.CornerLanguage) {
        BootPrefs.update(context) { it.copy(cornerLanguage = language) }
        editAsync(context) { it[Keys.CORNER_LANGUAGE] = language.id }
    }

    fun setDensityMode(context: Context, mode: BootPrefs.DensityMode) {
        BootPrefs.update(context) { it.copy(densityMode = mode) }
        editAsync(context) { it[Keys.DENSITY_MODE] = mode.id }
    }

    fun setFolderLayout(context: Context, layout: String) {
        val safe = BootPrefs.sanitizeFolderLayout(layout)
        BootPrefs.update(context) { it.copy(folderLayout = safe) }
        editAsync(context) { it[Keys.FOLDER_LAYOUT] = safe }
    }

    fun setClockFrameless(context: Context, frameless: Boolean) {
        BootPrefs.update(context) { it.copy(clockFrameless = frameless) }
        editAsync(context) { it[Keys.CLOCK_FRAMELESS] = frameless }
    }

    fun setIconStyle(context: Context, style: String) {
        val safe = BootPrefs.sanitizeIconStyle(style)
        BootPrefs.update(context) { it.copy(iconStyle = safe) }
        editAsync(context) { it[Keys.ICON_STYLE] = safe }
    }

    fun setIconShape(context: Context, shape: String) {
        val safe = BootPrefs.sanitizeIconShape(shape)
        BootPrefs.update(context) { it.copy(iconShape = safe) }
        editAsync(context) { it[Keys.ICON_SHAPE] = safe }
    }

    fun setVisualBlurEnabled(context: Context, enabled: Boolean) {
        BootPrefs.update(context) { it.copy(visualBlurEnabled = enabled) }
        editAsync(context) { it[Keys.VISUAL_BLUR_ENABLED] = enabled }
    }

    fun setAnimationBlurEnabled(context: Context, enabled: Boolean) {
        BootPrefs.update(context) { it.copy(animationBlurEnabled = enabled) }
        editAsync(context) { it[Keys.ANIMATION_BLUR_ENABLED] = enabled }
    }

    /** Atomically applies a full [BootPrefs.BootSnapshot] preset and mirrors all keys to DataStore. */
    fun applySnapshot(context: Context, transform: (BootPrefs.BootSnapshot) -> BootPrefs.BootSnapshot) {
        val next = BootPrefs.update(context, transform)
        editAsync(context) { prefs ->
            prefs[Keys.THEME_MODE] = next.themeMode.id
            prefs[Keys.LOOK_PRESET] = next.lookPreset.id
            prefs[Keys.FROST_PCT] = next.frostLevelPct
            prefs[Keys.FONT_FAMILY] = next.fontFamily.id
            prefs[Keys.ACCENT_HUE_DEG] = next.accentHueDeg
            prefs[Keys.ACCENT_INTENSITY_PCT] = next.accentIntensityPct
            prefs[Keys.WALLPAPER_TINT_ICONS] = next.wallpaperTintIcons
            prefs[Keys.FOLDER_LAYOUT] = next.folderLayout
            prefs[Keys.CORNER_LANGUAGE] = next.cornerLanguage.id
            prefs[Keys.DENSITY_MODE] = next.densityMode.id
            prefs[Keys.CLOCK_FRAMELESS] = next.clockFrameless
            prefs[Keys.ICON_STYLE] = next.iconStyle
            prefs[Keys.ICON_SHAPE] = next.iconShape
            prefs[Keys.VISUAL_BLUR_ENABLED] = next.visualBlurEnabled
            prefs[Keys.ANIMATION_BLUR_ENABLED] = next.animationBlurEnabled
        }
    }

    fun resetHydrationForTest() {
        hydrated = false
    }
}

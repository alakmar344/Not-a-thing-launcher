package com.nothinglauncher.core.data

import android.app.Application
import android.content.Context
import android.os.Process
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

private const val DATASTORE_NAME = "nothing_launcher_v0"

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
 * Fix #4 — Main-process-only Jetpack DataStore for all non-boot launcher preferences and
 * reactive V0 settings (folder layout, Lucent material sliders, catalog metadata, etc.).
 *
 * Strictly guarded to the main launcher process so separate processes (e.g. Shizuku's UID=2000
 * `DebloatUserService`) can never trigger DataStore's multi-process crash.
 */
object LauncherDataStore {

    object Keys {
        // V0 appearance & Pixel Lab controls (mirrored to BootPrefs where needed on frame 1)
        val LOOK_PRESET = stringPreferencesKey("v0_look_preset")
        val THEME_MODE = stringPreferencesKey("v0_theme_mode")
        val FROST_PCT = intPreferencesKey("v0_frost_pct")
        val FONT_FAMILY = stringPreferencesKey("v0_font_family")
        val ACCENT_HUE_DEG = floatPreferencesKey("v0_accent_hue_deg")
        val ACCENT_INTENSITY_PCT = intPreferencesKey("v0_accent_intensity_pct")
        val WALLPAPER_TINT_ICONS = booleanPreferencesKey("v0_wallpaper_tint_icons")
        val LUCENT_RIM_ALPHA_PCT = intPreferencesKey("v0_lucent_rim_alpha_pct")
        val SHADOW_RANGE_DP = intPreferencesKey("v0_shadow_range_dp")
        val SHADOW_OPACITY_PCT = intPreferencesKey("v0_shadow_opacity_pct")
        val FOLDER_LAYOUT = stringPreferencesKey("v0_folder_layout")
        val FOLDER_BLUR_PCT = intPreferencesKey("v0_folder_blur_pct")
        val NOW_BRIEF_ENABLED = booleanPreferencesKey("v0_now_brief_enabled")
        val AWAY_TIME_ENABLED = booleanPreferencesKey("v0_away_time_enabled")
        val SHOW_DEBLOAT_BADGE = booleanPreferencesKey("v0_show_debloat_badge")
        val UAD_CATALOG_FETCHED_AT = stringPreferencesKey("v0_uad_catalog_fetched_at")
        val UAD_CATALOG_JSON_SHA = stringPreferencesKey("v0_uad_catalog_sha256")
        val DEBLOAT_PREFER_UNINSTALL = booleanPreferencesKey("v0_debloat_prefer_uninstall")
        val ONBOARDING_V0_DONE = booleanPreferencesKey("v0_onboarding_done")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var cachedFlow: StateFlow<Preferences>? = null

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
            if (e is IOException) emit(emptyPreferences()) else throw e
        }

    fun stateFlow(context: Context): StateFlow<Preferences> {
        cachedFlow?.let { return it }
        synchronized(this) {
            cachedFlow?.let { return it }
            val created = preferencesFlow(context).stateIn(
                scope = scope,
                started = SharingStarted.Eagerly,
                initialValue = emptyPreferences()
            )
            cachedFlow = created
            return created
        }
    }

    fun editAsync(context: Context, block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        val appCtx = context.applicationContext ?: context
        ensureMainProcess(appCtx)
        scope.launch {
            try {
                appCtx.internalLauncherDataStore.edit(block)
            } catch (_: Throwable) {
            }
        }
    }

    /** Convenience setter updating both DataStore and the tiny frame-1 [BootPrefs] mirror. */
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
        val clampedHue = if (hueDeg < 0f) -1f else ((hueDeg % 360f) + 360f) % 360f
        val clampedInt = intensityPct.coerceIn(0, 100)
        BootPrefs.update(context) { it.copy(accentHueDeg = clampedHue, accentIntensityPct = clampedInt) }
        editAsync(context) {
            it[Keys.ACCENT_HUE_DEG] = clampedHue
            it[Keys.ACCENT_INTENSITY_PCT] = clampedInt
        }
    }

    fun setWallpaperTintIcons(context: Context, enabled: Boolean) {
        BootPrefs.update(context) { it.copy(wallpaperTintIcons = enabled) }
        editAsync(context) { it[Keys.WALLPAPER_TINT_ICONS] = enabled }
    }
}

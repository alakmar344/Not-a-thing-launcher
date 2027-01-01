package com.nothinglauncher.icons

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.android.launcher3.LauncherAppState
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.graphics.NothingIconThemeBridge
import com.android.launcher3.graphics.theme.ThemePreference
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BaseIconFactory.IconOptions
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.icons.SourceHint
import com.android.launcher3.icons.ThemedBitmap
import com.android.launcher3.icons.cache.LauncherActivityCachingLogic
import com.nothinglauncher.IconFactory
import com.nothinglauncher.NothingPrefs

/**
 * Icon and label customization facade for Not a Thing Launcher.
 *
 * Android 16 notes:
 * - Upstream AOSP turned [LauncherActivityCachingLogic] into a Kotlin `object` and moved icon
 *   theming into [com.android.launcher3.graphics.ThemeManager] / `IconThemeFactory`.
 * - [registerThemeBridge] plugs [IconFactory] (Ink, Glass, Matrix, Pure), icon packs, and per-app
 *   overrides directly into AOSP 16's native `ThemeManager` pipeline via Dagger.
 */
class NothingIconLogic(@Suppress("UNUSED_PARAMETER") context: Context) {

    private var appContext: Context? = context.applicationContext ?: context

    fun getLabel(objectInfo: LauncherActivityInfo): CharSequence {
        val ctx = appContext
        if (ctx != null) {
            val custom = NothingPrefs.get(ctx).customAppLabels[objectInfo.componentName.flattenToString()]
            if (!custom.isNullOrBlank()) return custom
        }
        return LauncherActivityCachingLogic.getLabel(objectInfo) ?: objectInfo.label
    }

    fun loadIcon(context: Context, info: LauncherActivityInfo): BitmapInfo {
        appContext = context.applicationContext ?: context
        val prefs = NothingPrefs.get(context)
        val app = LauncherAppState.getInstance(context)
        val idp = app.invariantDeviceProfile
        val compKey = info.componentName.flattenToString()
        val customSpec = prefs.customAppIcons[compKey].orEmpty()
        val overrideDrawable = customSpec.takeIf { it.isNotBlank() }?.let { spec ->
            IconPackManager.loadOverrideDrawable(context, spec)
        }
        val packDrawable = overrideDrawable ?: prefs.iconPackPackage.takeIf { it.isNotBlank() }?.let { pack ->
            IconPackManager.loadIconForComponent(context, pack, info.componentName)
        }
        val source = packDrawable ?: app.iconCache.iconProvider.getIcon(info.activityInfo, idp.fillResIconDpi)
        val style = currentStyle(context)
        val shape = currentShape(context)
        val rendered = IconFactory.render(
            context.resources,
            source,
            style,
            idp.iconBitmapSize,
            cacheKey = "${compKey}_${prefs.iconPackPackage}_${customSpec}",
            shape = shape
        )
        val bmp = (rendered as? BitmapDrawable)?.bitmap
            ?: return LauncherIcons.obtain(context).use { li ->
                li.createBadgedIconBitmap(source, IconOptions().setUser(info.user))
            }
        return wrapRenderedBitmap(context, info, bmp)
    }

    companion object {
        private val themeBridgeDelegate = object : NothingIconThemeBridge.IconRendererDelegate {
            override fun renderIconBitmap(
                context: Context,
                icon: AdaptiveIconDrawable,
                info: BitmapInfo,
                factory: BaseIconFactory,
                sourceHint: SourceHint?,
                themeId: String,
            ): Bitmap? {
                val prefs = NothingPrefs.get(context)
                val comp = sourceHint?.key?.componentName
                val compKey = comp?.flattenToString().orEmpty()
                val customSpec = if (compKey.isNotEmpty()) prefs.customAppIcons[compKey].orEmpty() else ""
                val overrideDrawable = customSpec.takeIf { it.isNotBlank() }?.let { spec ->
                    IconPackManager.loadOverrideDrawable(context, spec)
                }
                val packDrawable = overrideDrawable ?: if (comp != null && prefs.iconPackPackage.isNotBlank()) {
                    IconPackManager.loadIconForComponent(context, prefs.iconPackPackage, comp)
                } else {
                    null
                }
                val source = packDrawable ?: icon
                val cacheKey = if (compKey.isNotEmpty()) {
                    "${compKey}_${prefs.iconPackPackage}_${customSpec}"
                } else {
                    null
                }
                val rendered = IconFactory.render(
                    context.resources,
                    source,
                    currentStyle(context),
                    factory.iconBitmapSize,
                    cacheKey = cacheKey,
                    shape = currentShape(context),
                )
                val baseBmp = (rendered as? BitmapDrawable)?.bitmap ?: return null
                return if (com.nothinglauncher.core.data.BootPrefs.snapshot.wallpaperTintIcons) {
                    applyWallpaperTint(context, baseBmp)
                } else {
                    baseBmp
                }
            }
        }

        private fun applyWallpaperTint(context: Context, source: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val isDark = isNight(context) == 1
            val accent = com.nothinglauncher.AccentTheme.rawAccentColor(context)
            val r = android.graphics.Color.red(accent) / 255f
            val g = android.graphics.Color.green(accent) / 255f
            val b = android.graphics.Color.blue(accent) / 255f
            // Gently shift midtones toward the wallpaper/HCT accent while preserving crisp whites and deep blacks.
            val blend = if (isDark) 0.24f else 0.18f
            val keep = 1f - blend
            val cm = android.graphics.ColorMatrix(
                floatArrayOf(
                    keep + blend * r * 0.65f, blend * r * 0.35f, 0f, 0f, blend * r * 12f,
                    0f, keep + blend * g * 0.65f, blend * g * 0.35f, 0f, blend * g * 12f,
                    blend * b * 0.35f, 0f, keep + blend * b * 0.65f, 0f, blend * b * 12f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = android.graphics.ColorMatrixColorFilter(cm)
            }
            canvas.drawBitmap(source, 0f, 0f, paint)
            return out
        }

        /** Registers the product [IconFactory] renderer with `:launcher3`'s Dagger `IconThemeFactory`. */
        fun registerThemeBridge() {
            NothingIconThemeBridge.register(themeBridgeDelegate)
        }

        /** Builds the unique [ThemePreference.ThemeValue] key for the active icon configuration. */
        fun currentThemeValue(context: Context): ThemePreference.ThemeValue {
            val prefs = NothingPrefs.get(context)
            val style = prefs.iconStyle.name.lowercase()
            val shape = prefs.iconShape.name.lowercase()
            val night = if (isNight(context) == 1) "dark" else "light"
            val pack = prefs.iconPackPackage
            val tintTag = if (com.nothinglauncher.core.data.BootPrefs.snapshot.wallpaperTintIcons) {
                val hex = (com.nothinglauncher.AccentTheme.rawAccentColor(context) and 0x00FFFFFF).toString(16)
                "-wt$hex"
            } else {
                ""
            }
            // v3 prefix invalidates pre-V0 cached bitmaps and isolates wallpaper-tinted icons by accent.
            val id = if (pack.isBlank()) {
                "v3-$style-$shape-$night$tintTag"
            } else {
                "v3-$style-$shape-$night$tintTag-p${pack.hashCode().toUInt().toString(16)}"
            }
            return ThemePreference.ThemeValue(NothingIconThemeBridge.FACTORY_ID, id)
        }

        /** True when [info] carries a rendered Nothing theme bitmap ready for display. */
        fun hasThemedBitmap(info: BitmapInfo?): Boolean =
            info != null &&
                !info.isLowRes &&
                info.themedBitmap != null &&
                info.themedBitmap !== ThemedBitmap.NOT_SUPPORTED

        /**
         * Returns the themed [Drawable] for [info] (`Ink`/`Glass`/`Matrix`/`Pure` + active shape)
         * so non-[com.android.launcher3.BubbleTextView] surfaces (List mode, Recents strip) match
         * Home Screen and App Drawer Grid icons identically.
         */
        fun drawableForInfo(context: Context, info: BitmapInfo): Drawable =
            if (hasThemedBitmap(info)) {
                info.newIcon(context, BitmapInfo.FLAG_THEMED)
            } else {
                BitmapDrawable(context.resources, info.icon)
            }

        internal fun syncThemePreference(context: Context) {
            val appCtx = context.applicationContext ?: context
            if (appCtx !is com.android.launcher3.LauncherApplication) return
            val target = currentThemeValue(appCtx)
            val themePref = LauncherComponentProvider.get(appCtx).themePreference
            if (themePref.value != target) {
                themePref.setValue(target)
            }
        }

        internal fun wrapRenderedBitmap(
            context: Context,
            info: LauncherActivityInfo,
            bmp: Bitmap
        ): BitmapInfo {
            LauncherIcons.obtain(context).use { li ->
                // createIconBitmap(Bitmap, false) preserves exact dimensions when matching iconBitmapSize,
                // extracting clean dominant hue for folder rings while keeping 1:1 sharpness.
                val baseInfo = li.createIconBitmap(bmp, false)
                val flagOp = li.getBitmapFlagOp(IconOptions().setUser(info.user))
                return baseInfo.withFlags(flagOp)
            }
        }

        fun currentStyle(context: Context): NothingPrefs.IconStyle =
            NothingPrefs.get(context).iconStyle

        fun currentShape(context: Context): NothingPrefs.IconShape =
            NothingPrefs.get(context).iconShape

        fun applyStyle(context: Context, style: NothingPrefs.IconStyle) {
            val prefs = NothingPrefs.get(context)
            prefs.iconStyle = style
            com.nothinglauncher.core.data.LauncherDataStore.setIconStyle(context, style.name)
            IconFactory.clearCache()
            syncThemePreference(context)
            refreshAll(context)
        }

        fun applyShape(context: Context, shape: NothingPrefs.IconShape) {
            val prefs = NothingPrefs.get(context)
            prefs.iconShape = shape
            com.nothinglauncher.core.data.LauncherDataStore.setIconShape(context, shape.name)
            syncThemePreference(context)
            refreshAll(context)
        }

        fun isNight(context: Context): Int =
            if (com.nothinglauncher.LucentSurfaces.isNight(context)) 1 else 0

        /** Re-renders every cached icon (light/dark switch, icon style, shape, pack, or rename). */
        fun refreshAll(context: Context) {
            IconFactory.clearCache()
            syncThemePreference(context)
            val appCtx = context.applicationContext ?: context
            if (appCtx !is com.android.launcher3.LauncherApplication) return
            val app = LauncherAppState.getInstance(appCtx)
            val idp = app.invariantDeviceProfile
            app.iconCache.updateIconParams(idp.fillResIconDpi, idp.iconBitmapSize)
            app.model.forceReload()
        }
    }
}

package com.nothinglauncher.icons

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import com.android.launcher3.LauncherAppState
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.graphics.theme.ThemePreference
import com.android.launcher3.icons.BaseIconFactory.IconOptions
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.icons.cache.LauncherActivityCachingLogic
import com.nothinglauncher.IconFactory
import com.nothinglauncher.NothingPrefs

/**
 * Icon and label customization facade for Not a Thing Launcher.
 *
 * Android 16 notes:
 * - Upstream AOSP turned [LauncherActivityCachingLogic] into a Kotlin `object` and moved icon
 *   theming into [com.android.launcher3.graphics.ThemeManager] / `IconThemeFactory`.
 * - This class retains the custom [IconFactory] rendering, per-app icon/label overrides, and
 *   refresh helpers used across Home, Drawer, Customize, Settings, and Smart Folders.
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
            IconFactory.clearCache()
            val targetTheme = if (style != NothingPrefs.IconStyle.COLOR) {
                ThemePreference.MONO_THEME_VALUE
            } else {
                null
            }
            val appCtx = context.applicationContext ?: context
            if (appCtx is com.android.launcher3.LauncherApplication) {
                val themePref = LauncherComponentProvider.get(appCtx).themePreference
                if (themePref.value != targetTheme) {
                    themePref.setValue(targetTheme)
                }
            }
            refreshAll(context)
        }

        fun applyShape(context: Context, shape: NothingPrefs.IconShape) {
            val prefs = NothingPrefs.get(context)
            prefs.iconShape = shape
            refreshAll(context)
        }

        fun isNight(context: Context): Int =
            if ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES) 1 else 0

        /** Re-renders every cached icon (light/dark switch, icon style, shape, pack, or rename). */
        fun refreshAll(context: Context) {
            IconFactory.clearCache()
            val appCtx = context.applicationContext ?: context
            if (appCtx !is com.android.launcher3.LauncherApplication) return
            val app = LauncherAppState.getInstance(appCtx)
            val idp = app.invariantDeviceProfile
            app.iconCache.updateIconParams(idp.fillResIconDpi, idp.iconBitmapSize)
            app.model.forceReload()
        }
    }
}

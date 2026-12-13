package com.nothinglauncher.icons

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.icons.BaseIconFactory.IconOptions
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.LauncherActivityCachingLogic
import com.android.launcher3.icons.LauncherIcons
import com.android.launcher3.util.Themes
import com.nothinglauncher.IconFactory
import com.nothinglauncher.NothingPrefs

/**
 * Launcher3 builds every app icon and label through this class (`R.string.launcher_activity_logic_class`).
 *
 * v18 rewrite:
 * - Constructs [BitmapInfo] directly from the exact pixel-size bitmap rendered by [IconFactory]
 *   so [BaseIconFactory.normalizeAndWrapToAdaptiveIcon] never double-shrinks or blurs icons.
 * - Eliminates the fresh-install AOSP `THEMED_ICONS` override bug so user choice always wins.
 * - Supports Squircle & Circle icon geometry alongside Pure, Ink, Glass, and Matrix styles.
 */
class NothingIconLogic(@Suppress("UNUSED_PARAMETER") context: Context) : LauncherActivityCachingLogic() {

    private var appContext: Context? = context.applicationContext ?: context

    override fun getLabel(objectInfo: LauncherActivityInfo): CharSequence {
        val ctx = appContext
        if (ctx != null) {
            val custom = NothingPrefs.get(ctx).customAppLabels[objectInfo.componentName.flattenToString()]
            if (!custom.isNullOrBlank()) return custom
        }
        return super.getLabel(objectInfo)
    }

    override fun loadIcon(context: Context, info: LauncherActivityInfo): BitmapInfo {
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
        val source = packDrawable ?: app.iconProvider.getIcon(info, idp.fillResIconDpi)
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
        val bmp = (rendered as? BitmapDrawable)?.bitmap ?: return super.loadIcon(context, info)
        return wrapRenderedBitmap(context, info, bmp)
    }

    companion object {
        internal fun wrapRenderedBitmap(
            context: Context,
            info: LauncherActivityInfo,
            bmp: Bitmap
        ): BitmapInfo {
            LauncherIcons.obtain(context).use { li ->
                // createIconBitmap(Bitmap) preserves exact dimensions when matching mIconBitmapSize,
                // extracting clean dominant hue for folder rings while keeping 1:1 sharpness.
                val baseInfo = li.createIconBitmap(bmp)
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
            val themed = style != NothingPrefs.IconStyle.COLOR
            if (Themes.isThemedIconEnabled(context) != themed) {
                LauncherPrefs.get(context).put(LauncherPrefs.THEMED_ICONS.to(themed))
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
            val app = LauncherAppState.getInstanceNoCreate() ?: return
            if (app.context !== context.applicationContext) return
            val idp = app.invariantDeviceProfile
            app.iconCache.updateIconParams(idp.fillResIconDpi, idp.iconBitmapSize)
            app.model.forceReload()
        }
    }
}

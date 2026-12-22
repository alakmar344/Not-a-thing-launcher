/*
 * Copyright (C) 2026 Not a Thing Launcher contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.graphics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.util.Log
import com.android.launcher3.graphics.theme.IconThemeFactory
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.icons.FastBitmapDrawableDelegate
import com.android.launcher3.icons.FastBitmapDrawableDelegate.DelegateFactory
import com.android.launcher3.icons.IconShape
import com.android.launcher3.icons.IconThemeController
import com.android.launcher3.icons.SourceHint
import com.android.launcher3.icons.ThemedBitmap
import com.android.launcher3.logging.StatsLogManager.LauncherEvent.LAUNCHER_THEMED_ICON_ENABLED
import com.android.launcher3.logging.StatsLogManager.StatsLogger
import java.io.ByteArrayOutputStream

/**
 * Extension seam connecting AOSP 16's [ThemeManager] / [IconThemeFactory] Dagger multibinding
 * to the product layer (`com.nothinglauncher.icons.NothingIconLogic`) without modifying
 * vendored sources under `third_party/aosp/`.
 */
object NothingIconThemeBridge {

    private const val TAG = "NothingIconThemeBridge"

    /** Dagger multibinding key and [com.android.launcher3.graphics.theme.ThemePreference] factory id. */
    const val FACTORY_ID = "nothing"

    interface IconRendererDelegate {
        fun renderIconBitmap(
            context: Context,
            icon: AdaptiveIconDrawable,
            info: BitmapInfo,
            factory: BaseIconFactory,
            sourceHint: SourceHint?,
            themeId: String,
        ): Bitmap?
    }

    @Volatile
    private var delegate: IconRendererDelegate? = null

    fun register(renderer: IconRendererDelegate?) {
        delegate = renderer
    }

    fun hasDelegate(): Boolean = delegate != null

    internal fun render(
        context: Context,
        icon: AdaptiveIconDrawable,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint?,
        themeId: String,
    ): Bitmap? {
        val current = delegate ?: return null
        return try {
            current.renderIconBitmap(context, icon, info, factory, sourceHint, themeId)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Custom icon render failed for themeId=$themeId", e)
            null
        }
    }
}

/**
 * Native AOSP 16 [IconThemeFactory] bound into `ICON_FACTORIES` via Dagger `@IntoMap`.
 */
class NothingIconThemeFactory(private val context: Context) : IconThemeFactory {

    override fun createController(themeId: String): IconThemeController? =
        if (themeId.isBlank()) null else NothingIconThemeController(context, themeId)

    override fun logThemeEvent(themeId: String, logger: StatsLogger) {
        if (!themeId.startsWith("color")) {
            logger.log(LAUNCHER_THEMED_ICON_ENABLED)
        }
    }
}

/**
 * Renders icons through [NothingIconThemeBridge] and serializes them as PNG bytes so
 * Launcher3's SQLite icon cache can restore them cleanly across process restarts.
 */
class NothingIconThemeController(
    private val context: Context,
    override val themeID: String,
) : IconThemeController {

    override fun createThemedBitmap(
        icon: AdaptiveIconDrawable,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint?,
    ): ThemedBitmap {
        val bmp = NothingIconThemeBridge.render(context, icon, info, factory, sourceHint, themeID)
            ?: return ThemedBitmap.NOT_SUPPORTED
        return RenderedThemedBitmap(bmp)
    }

    override fun decode(
        bytes: ByteArray,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint,
    ): ThemedBitmap {
        if (bytes.isEmpty()) return ThemedBitmap.NOT_SUPPORTED
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val decoded = try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: RuntimeException) {
            null
        }
        return if (decoded != null) RenderedThemedBitmap(decoded) else ThemedBitmap.NOT_SUPPORTED
    }

    override fun createThemedAdaptiveIcon(
        context: Context,
        originalIcon: AdaptiveIconDrawable,
        info: BitmapInfo?,
    ): AdaptiveIconDrawable? = null
}

/** [ThemedBitmap] wrapping an already-composited Nothing icon bitmap. */
class RenderedThemedBitmap(internal val bitmap: Bitmap) : ThemedBitmap {

    override fun newDelegateFactory(info: BitmapInfo, context: Context): DelegateFactory =
        DelegateFactory { _, _, _, _ -> RenderedIconDelegate(bitmap) }

    override fun serialize(): ByteArray {
        if (bitmap.isRecycled) return ByteArray(0)
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        val software = if (isHardware) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return ByteArray(0)
        } else {
            bitmap
        }
        return try {
            ByteArrayOutputStream().use { out ->
                if (software.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray()
                else ByteArray(0)
            }
        } catch (_: RuntimeException) {
            ByteArray(0)
        } finally {
            if (isHardware && software !== bitmap) {
                software.recycle()
            }
        }
    }
}

private class RenderedIconDelegate(private val bitmap: Bitmap) : FastBitmapDrawableDelegate {

    override fun drawContent(
        info: BitmapInfo,
        iconShape: IconShape,
        canvas: Canvas,
        bounds: Rect,
        paint: Paint,
    ) {
        if (!bitmap.isRecycled) {
            canvas.drawBitmap(bitmap, null, bounds, paint)
        }
    }

    override fun isThemed(): Boolean = true

    override fun getIconColor(info: BitmapInfo): Int = info.color
}

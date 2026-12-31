package com.nothinglauncher.core.design

import android.content.Context
import android.os.Build
import android.view.Window
import android.view.WindowManager
import java.util.function.Consumer

/**
 * Fix #1 — True behind-window blur helper strictly for **full overlay windows / dialogs / sheets**
 * (never for Home dock or widgets sitting directly over the live wallpaper!).
 *
 * Uses Android 12+ `Window.setBackgroundBlurRadius()` / `FLAG_BLUR_BEHIND` gated on
 * `WindowManager.isCrossWindowBlurEnabled` AND `!SurfaceRuntime.isLiteTier(context)`, reacting
 * live via `addCrossWindowBlurEnabledListener` and gracefully invoking [onFallback] when firmware
 * disables cross-window blur (common on budget Android 12–15 phones).
 */
object WindowBlurHelper {

    data class Handle(private val detach: () -> Unit) {
        fun release() = detach()
    }

    const val DEFAULT_SHEET_BLUR_DP = 28f
    const val DEFAULT_DIALOG_BLUR_DP = 22f

    fun isSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (SurfaceRuntime.isLiteTier(context)) return false
        val wm = context.getSystemService(WindowManager::class.java) ?: return false
        return try {
            wm.isCrossWindowBlurEnabled
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Attaches cross-window blur to [window] if available, otherwise invokes [onStateChanged] with
     * `blurActive = false` so the host swaps to its clean satin fallback background.
     */
    fun attach(
        window: Window,
        context: Context,
        blurRadiusDp: Float = DEFAULT_SHEET_BLUR_DP,
        onStateChanged: (blurActive: Boolean) -> Unit,
    ): Handle {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || SurfaceRuntime.isLiteTier(context)) {
            onStateChanged(false)
            return Handle {}
        }
        val wm = context.getSystemService(WindowManager::class.java)
        if (wm == null) {
            onStateChanged(false)
            return Handle {}
        }
        val radiusPx = (blurRadiusDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

        fun apply(enabled: Boolean) {
            try {
                if (enabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = radiusPx
                    }
                    window.setBackgroundBlurRadius(radiusPx)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = 0
                    }
                    window.setBackgroundBlurRadius(0)
                }
            } catch (_: Throwable) {
                onStateChanged(false)
                return
            }
            onStateChanged(enabled)
        }

        val listener = Consumer<Boolean> { enabled -> apply(enabled) }
        val initial = try {
            wm.isCrossWindowBlurEnabled
        } catch (_: Throwable) {
            false
        }
        apply(initial)
        return try {
            wm.addCrossWindowBlurEnabledListener(listener)
            Handle {
                try {
                    wm.removeCrossWindowBlurEnabledListener(listener)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
            Handle {}
        }
    }
}

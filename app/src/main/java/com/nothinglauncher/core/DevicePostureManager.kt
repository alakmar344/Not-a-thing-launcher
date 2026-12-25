package com.nothinglauncher.core

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.view.ViewGroup
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import androidx.window.layout.WindowMetricsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Live responsive posture & adaptive layout engine powered by Jetpack WindowManager 1.5.1
 * (`WindowInfoTracker`, `FoldingFeature`, `WindowMetricsCalculator`).
 *
 * Classifies every phone, short-landscape screen, split-screen window, foldable (cover, unfolded,
 * tabletop `HORIZONTAL` half-opened, book `VERTICAL` half-opened), and tablet/desktop display into
 * an immutable [PostureSnapshot] and concrete [AdaptivePolicy].
 */
object DevicePostureManager {

    enum class WidthClass { COMPACT, MEDIUM, EXPANDED, LARGE }
    enum class HeightClass { SHORT, MEDIUM, TALL }
    enum class FoldPosture { FLAT, TABLETOP, BOOK }
    enum class DeskSplitMode { PHONE_STACK, TABLETOP_SPLIT, BOOK_SPLIT, TABLET_COCKPIT }
    enum class SpaceSplitMode { PHONE_SINGLE, BOOK_SPLIT, TABLET_BENTO }

    data class PostureSnapshot(
        val windowWidthDp: Int,
        val windowHeightDp: Int,
        val smallestWidthDp: Int,
        val density: Float,
        val foldPosture: FoldPosture = FoldPosture.FLAT,
        val isSeparating: Boolean = false,
        val hingeBoundsPx: Rect? = null,
        val isMultiWindow: Boolean = false
    ) {
        val widthClass: WidthClass
            get() = when {
                windowWidthDp >= 1200 -> WidthClass.LARGE
                windowWidthDp >= 840 -> WidthClass.EXPANDED
                windowWidthDp >= 600 -> WidthClass.MEDIUM
                else -> WidthClass.COMPACT
            }

        val heightClass: HeightClass
            get() = when {
                windowHeightDp < 480 -> HeightClass.SHORT
                windowHeightDp < 900 -> HeightClass.MEDIUM
                else -> HeightClass.TALL
            }

        val isLandscape: Boolean get() = windowWidthDp > windowHeightDp

        val isLargeScreen: Boolean
            get() = smallestWidthDp >= 600 || windowWidthDp >= 680 || foldPosture != FoldPosture.FLAT

        val isUltraWide: Boolean get() = windowWidthDp >= 900

        /** Hinge top coordinate in pixels when [foldPosture] is [FoldPosture.TABLETOP]. */
        val hingeTopPx: Int get() = hingeBoundsPx?.top ?: 0
        val hingeBottomPx: Int get() = hingeBoundsPx?.bottom ?: 0
        val hingeLeftPx: Int get() = hingeBoundsPx?.left ?: 0
        val hingeRightPx: Int get() = hingeBoundsPx?.right ?: 0
        val hingeHeightPx: Int get() = hingeBoundsPx?.height() ?: 0
        val hingeWidthPx: Int get() = hingeBoundsPx?.width() ?: 0
    }

    data class AdaptivePolicy(
        val drawerListColumns: Int,
        val searchCommandColumns: Int,
        val deskSplitMode: DeskSplitMode,
        val spaceSplitMode: SpaceSplitMode,
        val deskToggleColumns: Int,
        val compactWideHeader: Boolean,
        val pipScaleFactor: Float,
        val maxSheetWidthDp: Int,
        val maxSheetHeightFraction: Float
    ) {
        val useTwoColumnSpace: Boolean get() = spaceSplitMode != SpaceSplitMode.PHONE_SINGLE
        val useTwoColumnDesk: Boolean get() = deskSplitMode != DeskSplitMode.PHONE_STACK
    }

    @Volatile
    private var overrideSnapshotForTests: PostureSnapshot? = null

    fun setSnapshotForTests(snapshot: PostureSnapshot?) {
        overrideSnapshotForTests = snapshot
    }

    fun snapshot(context: Context): PostureSnapshot {
        overrideSnapshotForTests?.let { return it }
        val cfg = context.resources.configuration
        val dm = context.resources.displayMetrics
        val density = dm.density.coerceAtLeast(0.75f)
        val activity = findActivity(context)
        if (activity != null) {
            try {
                val bounds = WindowMetricsCalculator.getOrCreate().computeCurrentWindowMetrics(activity).bounds
                val wDp = (bounds.width() / density).toInt().coerceAtLeast(1)
                val hDp = (bounds.height() / density).toInt().coerceAtLeast(1)
                val multi = try {
                    activity.isInMultiWindowMode
                } catch (_: Throwable) {
                    false
                }
                return PostureSnapshot(
                    windowWidthDp = wDp,
                    windowHeightDp = hDp,
                    smallestWidthDp = cfg.smallestScreenWidthDp.takeIf { it > 0 } ?: min(wDp, hDp),
                    density = density,
                    isMultiWindow = multi
                )
            } catch (_: Throwable) {
                // Fall back to Configuration metrics on host/Robolectric/layoutlib.
            }
        }
        val wDp = cfg.screenWidthDp.takeIf { it > 0 } ?: (dm.widthPixels / density).toInt().coerceAtLeast(1)
        val hDp = cfg.screenHeightDp.takeIf { it > 0 } ?: (dm.heightPixels / density).toInt().coerceAtLeast(1)
        val swDp = cfg.smallestScreenWidthDp.takeIf { it > 0 } ?: min(wDp, hDp)
        return PostureSnapshot(
            windowWidthDp = wDp,
            windowHeightDp = hDp,
            smallestWidthDp = swDp,
            density = density,
            isMultiWindow = false
        )
    }

    fun fromLayoutInfo(context: Context, layoutInfo: WindowLayoutInfo): PostureSnapshot {
        overrideSnapshotForTests?.let { return it }
        val base = snapshot(context)
        val folding = layoutInfo.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
            ?: return base
        val posture = when {
            folding.state == FoldingFeature.State.HALF_OPENED &&
                folding.orientation == FoldingFeature.Orientation.HORIZONTAL -> FoldPosture.TABLETOP
            folding.state == FoldingFeature.State.HALF_OPENED &&
                folding.orientation == FoldingFeature.Orientation.VERTICAL -> FoldPosture.BOOK
            else -> FoldPosture.FLAT
        }
        return base.copy(
            foldPosture = posture,
            isSeparating = folding.isSeparating,
            hingeBoundsPx = Rect(folding.bounds)
        )
    }

    fun policy(snapshot: PostureSnapshot): AdaptivePolicy {
        val w = snapshot.windowWidthDp
        val h = snapshot.windowHeightDp
        val drawerCols = when {
            snapshot.foldPosture == FoldPosture.BOOK -> 2
            w >= 900 -> 3
            w >= 580 -> 2
            else -> 1
        }
        val cmdCols = when {
            snapshot.foldPosture == FoldPosture.BOOK && w < 820 -> 1
            w >= 680 -> 2
            else -> 1
        }
        val deskMode = when {
            snapshot.foldPosture == FoldPosture.TABLETOP -> DeskSplitMode.TABLETOP_SPLIT
            snapshot.foldPosture == FoldPosture.BOOK -> DeskSplitMode.BOOK_SPLIT
            w >= 600 -> DeskSplitMode.TABLET_COCKPIT
            else -> DeskSplitMode.PHONE_STACK
        }
        val spaceMode = when {
            snapshot.foldPosture == FoldPosture.BOOK -> SpaceSplitMode.BOOK_SPLIT
            w >= 600 -> SpaceSplitMode.TABLET_BENTO
            else -> SpaceSplitMode.PHONE_SINGLE
        }
        val toggleCols = if (deskMode == DeskSplitMode.TABLET_COCKPIT && w < 760) 2 else 4
        val compactWideHeader = (w in 600..760)
        val pipScale = when {
            w >= 900 -> 1.08f
            w >= 600 -> 1.03f
            w < 360 || h < 560 -> 0.90f
            else -> 1.0f
        }
        val maxSheetWidthDp = when {
            snapshot.foldPosture == FoldPosture.BOOK -> ((w / 2) - 24).coerceIn(300, 480)
            w >= 600 -> 540
            else -> w
        }
        val maxSheetHeightFraction = when {
            snapshot.heightClass == HeightClass.SHORT -> 0.94f
            snapshot.isMultiWindow -> 0.90f
            else -> 0.86f
        }
        return AdaptivePolicy(
            drawerListColumns = drawerCols,
            searchCommandColumns = cmdCols,
            deskSplitMode = deskMode,
            spaceSplitMode = spaceMode,
            deskToggleColumns = toggleCols,
            compactWideHeader = compactWideHeader,
            pipScaleFactor = pipScale,
            maxSheetWidthDp = maxSheetWidthDp,
            maxSheetHeightFraction = maxSheetHeightFraction
        )
    }

    fun policy(context: Context): AdaptivePolicy = policy(snapshot(context))

    fun sheetWindowWidthPx(context: Context, snap: PostureSnapshot = snapshot(context)): Int {
        if (snap.windowWidthDp < 600 && snap.foldPosture == FoldPosture.FLAT) {
            return ViewGroup.LayoutParams.MATCH_PARENT
        }
        val pol = policy(snap)
        val density = snap.density.coerceAtLeast(0.75f)
        val maxPx = (pol.maxSheetWidthDp * density).toInt()
        val marginPx = (48f * density).toInt()
        val windowWidthPx = (snap.windowWidthDp * density).toInt()
        return min(windowWidthPx - marginPx, maxPx).coerceAtLeast(1)
    }

    fun sheetMaxHeightPx(context: Context, snap: PostureSnapshot = snapshot(context)): Int {
        val pol = policy(snap)
        val density = snap.density.coerceAtLeast(0.75f)
        val windowHeightPx = (snap.windowHeightDp * density).toInt()
        return (windowHeightPx * pol.maxSheetHeightFraction).toInt().coerceAtLeast((240f * density).toInt())
    }

    /**
     * Subscribes an [Activity] to live Jetpack WindowManager `FoldingFeature` updates.
     * Always returns a clean cancellation handle to call from `onStop()` / `onDestroy()`.
     */
    fun observe(activity: Activity, onPostureChanged: (PostureSnapshot) -> Unit): () -> Unit {
        val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        try {
            val tracker = WindowInfoTracker.getOrCreate(activity)
            scope.launch {
                try {
                    tracker.windowLayoutInfo(activity).collect { info ->
                        onPostureChanged(fromLayoutInfo(activity, info))
                    }
                } catch (_: Throwable) {
                    // Gracefully degrade on environments without WindowManager extensions.
                }
            }
        } catch (_: Throwable) {
            onPostureChanged(snapshot(activity))
        }
        return { scope.cancel() }
    }

    private fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is android.content.ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}

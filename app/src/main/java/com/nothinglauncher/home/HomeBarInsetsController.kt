package com.nothinglauncher.home

import android.view.View
import android.view.ViewGroup
import com.nothinglauncher.drawer.DrawerHeader
import java.lang.ref.WeakReference

/**
 * Owns grounded Hotseat dock/Search-pill geometry and cached DrawerHeader / SearchPill lookups.
 */
internal class HomeBarInsetsController(
    private val host: NothingLauncher
) {

    private var cachedDrawerHeaderRef: WeakReference<DrawerHeader>? = null
    private var cachedSearchPillRef: WeakReference<HotseatSearchPill>? = null

    fun repositionHotseatStack() {
        val hs = host.hotseat ?: return
        val dockIcons = hs.shortcutsAndWidgets ?: return
        val pill = hs.qsb ?: return
        if (host.deviceProfile.isVerticalBarLayout || host.deviceProfile.isQsbInline) {
            dockIcons.translationY = 0f
            pill.translationY = 0f
            return
        }
        hs.clipChildren = false
        hs.clipToPadding = false
        if (dockIcons.height <= 0 || hs.height <= 0) return
        val d = host.resources.displayMetrics.density
        // Swap AOSP's Dock-above-QSB stack cleanly via GPU translationY so the grounded Dock sits
        // above the gesture bar and the compact centered Search pill hovers 12dp above it.
        val dockBottomAnchor = if (pill.bottom > dockIcons.bottom) pill.bottom else hs.height - hs.paddingBottom
        val dockTy = (dockBottomAnchor - dockIcons.bottom).toFloat()
        if (dockIcons.translationY != dockTy) dockIcons.translationY = dockTy
        if (pill.height > 0) {
            val gapPx = (12f * d).toInt()
            val pillTargetBottom = dockIcons.top + dockIcons.translationY - gapPx
            val pillTy = pillTargetBottom - pill.bottom
            if (pill.translationY != pillTy) pill.translationY = pillTy
        }
    }

    fun refreshDrawerHeader() {
        val av = host.appsView ?: return
        val cached = cachedDrawerHeaderRef?.get()
        val header = if (cached != null && cached.isAttachedToWindow) {
            cached
        } else {
            findFirstView(av, DrawerHeader::class.java)?.also {
                cachedDrawerHeaderRef = WeakReference(it)
            }
        }
        header?.refresh()
    }

    fun refreshSearchPillVisibility() {
        val hs = host.hotseat ?: return
        val cached = cachedSearchPillRef?.get()
        val pill = if (cached != null && cached.isAttachedToWindow) {
            cached
        } else {
            findFirstView(hs, HotseatSearchPill::class.java)?.also {
                cachedSearchPillRef = WeakReference(it)
            }
        }
        pill?.refreshVisibility()
        pill?.refreshAccent()
        repositionHotseatStack()
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : View> findFirstView(root: View, cls: Class<T>): T? {
        if (cls.isInstance(root)) return root as T
        if (root !is ViewGroup) return null
        for (i in 0 until root.childCount) {
            val found = findFirstView(root.getChildAt(i), cls)
            if (found != null) return found
        }
        return null
    }
}

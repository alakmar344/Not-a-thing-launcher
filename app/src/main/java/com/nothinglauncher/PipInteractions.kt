package com.nothinglauncher

import java.util.WeakHashMap

/**
 * Lightweight, zero-leak coordinator routing launcher UI micro-events
 * (scroll, scrub, search, habit check-in, timer, torch, app launch, vault)
 * to currently visible [MascotView] instances without background polling.
 */
object PipInteractions {

    enum class Scope {
        HOME,
        DRAWER,
        SPACE,
        WIDGET,
        DESK,
        SETTINGS,
        ENTRY,
        VAULT,
        SHEET
    }

    private val views = WeakHashMap<MascotView, Scope>()

    @Synchronized
    fun register(view: MascotView, scope: Scope) {
        views[view] = scope
    }

    @Synchronized
    fun unregister(view: MascotView) {
        views.remove(view)
    }

    private inline fun dispatch(scope: Scope?, block: (MascotView) -> Unit) {
        val snapshot: List<MascotView> = synchronized(this) {
            if (views.isEmpty()) return
            val out = ArrayList<MascotView>(views.size)
            for ((v, s) in views) {
                if ((scope == null || s == scope) && v.isAttachedToWindow && v.isShown) {
                    out += v
                }
            }
            out
        }
        for (i in snapshot.indices) {
            block(snapshot[i])
        }
    }

    fun notifyScroll(scope: Scope, dx: Float, dy: Float, fast: Boolean = false) {
        dispatch(scope) { it.reactScroll(dx, dy, fast) }
    }

    fun notifyScrub(scope: Scope, normX: Float, normY: Float) {
        dispatch(scope) { it.reactScrub(normX, normY) }
    }

    fun notifySearch(queryLen: Int, hasSmartMatch: Boolean, emptyResults: Boolean) {
        dispatch(Scope.DRAWER) { it.reactSearch(queryLen, hasSmartMatch, emptyResults) }
    }

    fun notifyGaze(scope: Scope, x: Float, y: Float) {
        dispatch(scope) {
            it.lookX = x
            it.lookY = y
        }
    }

    fun notifyCelebrate(scope: Scope? = null) {
        dispatch(scope) { it.reactCelebrate() }
    }

    fun notifyWink(scope: Scope? = null) {
        dispatch(scope) { it.reactWink() }
    }

    fun notifyNod(scope: Scope? = null) {
        dispatch(scope) { it.reactNod() }
    }

    fun notifyBeaconFlare(scope: Scope? = null) {
        dispatch(scope) { it.reactBeaconFlare() }
    }

    fun notifyStartled(scope: Scope? = null) {
        dispatch(scope) { it.reactStartled() }
    }

    fun notifyTapHappy(scope: Scope? = null) {
        dispatch(scope) { it.reactTap() }
    }

    fun notifyLookAtScreen(scope: Scope?, rawX: Float, rawY: Float, tiltToward: Boolean = false) {
        dispatch(scope) { it.lookAtScreenPoint(rawX, rawY, tiltToward) }
    }

    fun notifyWindMomentum(scope: Scope?, dxVelocityNorm: Float, dyVelocityNorm: Float = 0f) {
        dispatch(scope) { it.applyWindMomentum(dxVelocityNorm, dyVelocityNorm) }
    }

    fun notifyDance(scope: Scope? = null) {
        dispatch(scope) { it.reactDance() }
    }

    fun notifyFlip(scope: Scope? = null) {
        dispatch(scope) { it.reactFlip() }
    }

    fun notifyAntennaPoke(scope: Scope? = null) {
        dispatch(scope) { it.reactAntennaPoke() }
    }

    fun notifyWave(scope: Scope? = null) {
        dispatch(scope) { it.reactGreetWave() }
    }

    fun notifyHelping(scope: Scope? = null) {
        dispatch(scope) { it.reactHelping() }
    }
}

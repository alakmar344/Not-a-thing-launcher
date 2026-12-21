package com.nothinglauncher

import android.content.Context
import android.view.View
import com.nothinglauncher.core.SystemEventHub
import java.util.TimeZone

/**
 * Keeps long-lived launcher views (habits, companion, -1 Space, YearDots, Pip stage) in sync when
 * midnight, clock edits, or timezone changes roll over to a new local calendar day without polling.
 *
 * Delegates broadcast registration to [SystemEventHub] so all attached views share a single
 * ref-counted system BroadcastReceiver and timezone-safe day-key formatting.
 */
object DayRolloverWatcher {

    fun currentDayKey(nowMs: Long = System.currentTimeMillis()): String =
        SystemEventHub.dayKey(nowMs, TimeZone.getDefault())

    fun dayKeyDaysAgo(daysAgo: Int, nowMs: Long = System.currentTimeMillis()): String =
        SystemEventHub.dayKeyDaysAgo(daysAgo, nowMs, TimeZone.getDefault())

    fun attach(view: View, onRollover: () -> Unit): () -> Unit {
        val ctx = view.context.applicationContext ?: view.context
        var lastDay = currentDayKey()
        var unsubscribeHub: (() -> Unit)? = null

        fun checkRollover(force: Boolean) {
            val today = currentDayKey()
            if (force || today != lastDay) {
                lastDay = today
                if (view.isAttachedToWindow) onRollover()
            }
        }

        fun syncRegistration() {
            val want = view.isAttachedToWindow &&
                view.windowVisibility == View.VISIBLE &&
                view.isShown &&
                com.nothinglauncher.perf.HomeSurfaceVisibility.isHostVisible(view)
            if (want && unsubscribeHub == null) {
                unsubscribeHub = SystemEventHub.subscribeRollover(ctx) {
                    checkRollover(force = true)
                }
                checkRollover(force = false)
            } else if (!want && unsubscribeHub != null) {
                unsubscribeHub?.invoke()
                unsubscribeHub = null
            }
        }

        val visibilityListener = { syncRegistration() }
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
                syncRegistration()
                checkRollover(force = false)
            }

            override fun onViewDetachedFromWindow(v: View) {
                com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
                unsubscribeHub?.invoke()
                unsubscribeHub = null
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        if (view.isAttachedToWindow) {
            com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
            syncRegistration()
        }

        return {
            view.removeOnAttachStateChangeListener(attachListener)
            com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
            unsubscribeHub?.invoke()
            unsubscribeHub = null
        }
    }
}

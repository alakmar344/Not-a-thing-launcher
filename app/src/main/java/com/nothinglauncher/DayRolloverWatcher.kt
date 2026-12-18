package com.nothinglauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.View
import androidx.core.content.ContextCompat
import com.nothinglauncher.perf.HomeSurfaceVisibility
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Keeps long-lived launcher views (habits, companion, -1 Space, Pip stage) in sync when midnight,
 * clock edits, or timezone changes roll over to a new local calendar day without polling.
 */
object DayRolloverWatcher {

    private val DATE_FMT_TL = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun currentDayKey(nowMs: Long = System.currentTimeMillis()): String =
        DATE_FMT_TL.get()!!.format(Calendar.getInstance().apply { timeInMillis = nowMs }.time)

    fun dayKeyDaysAgo(daysAgo: Int, nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -daysAgo)
        }
        return DATE_FMT_TL.get()!!.format(cal.time)
    }

    fun attach(view: View, onRollover: () -> Unit): () -> Unit {
        val ctx = view.context
        var lastDay = currentDayKey()
        var registered = false

        fun checkRollover(force: Boolean) {
            val today = currentDayKey()
            if (force || today != lastDay) {
                lastDay = today
                if (view.isAttachedToWindow) onRollover()
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                checkRollover(force = true)
            }
        }

        fun syncRegistration() {
            val want = view.isAttachedToWindow &&
                view.windowVisibility == View.VISIBLE &&
                view.isShown &&
                HomeSurfaceVisibility.isHostVisible(view)
            if (want && !registered) {
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_DATE_CHANGED)
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                }
                try {
                    ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                    registered = true
                } catch (_: Throwable) {
                }
                checkRollover(force = false)
            } else if (!want && registered) {
                try {
                    ctx.unregisterReceiver(receiver)
                } catch (_: IllegalArgumentException) {
                }
                registered = false
            }
        }

        val visibilityListener = { syncRegistration() }
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                HomeSurfaceVisibility.addListener(visibilityListener)
                syncRegistration()
                checkRollover(force = false)
            }

            override fun onViewDetachedFromWindow(v: View) {
                HomeSurfaceVisibility.removeListener(visibilityListener)
                if (registered) {
                    try {
                        ctx.unregisterReceiver(receiver)
                    } catch (_: IllegalArgumentException) {
                    }
                    registered = false
                }
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        if (view.isAttachedToWindow) {
            HomeSurfaceVisibility.addListener(visibilityListener)
            syncRegistration()
        }

        return {
            view.removeOnAttachStateChangeListener(attachListener)
            HomeSurfaceVisibility.removeListener(visibilityListener)
            if (registered) {
                try {
                    ctx.unregisterReceiver(receiver)
                } catch (_: IllegalArgumentException) {
                }
                registered = false
            }
        }
    }
}

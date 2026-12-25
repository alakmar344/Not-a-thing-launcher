package com.nothinglauncher.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Single process-wide, ref-counted multiplexer for system broadcasts (`DATE_CHANGED`,
 * `TIME_CHANGED`, `TIMEZONE_CHANGED`, `BATTERY_CHANGED`, `AUDIO_BECOMING_NOISY`).
 *
 * Eliminates duplicate OS BroadcastReceiver registrations across widgets/overlays while
 * keeping zero active receivers whenever no surface is listening. Also provides timezone-safe
 * calendar day-key formatting (fixing stale ThreadLocal SimpleDateFormat timezone bugs).
 */
object SystemEventHub {

    data class BatterySnapshot(
        val levelPct: Int,
        val charging: Boolean,
        val tempCelsius: Float,
        val powerSaveMode: Boolean,
        val rawIntent: Intent? = null
    )

    private val lock = Any()

    // --- Day rollover / time / timezone ---
    private val rolloverListeners = CopyOnWriteArraySet<() -> Unit>()
    private var rolloverCtx: Context? = null
    private val rolloverReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            for (l in rolloverListeners) {
                try {
                    l()
                } catch (_: Throwable) {
                }
            }
        }
    }

    // --- Battery ---
    private val batteryListeners = CopyOnWriteArraySet<(BatterySnapshot) -> Unit>()
    private var batteryCtx: Context? = null
    @Volatile private var lastBattery: BatterySnapshot? = null
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctx = context?.applicationContext ?: batteryCtx ?: return
            val snap = parseBattery(ctx, intent) ?: return
            lastBattery = snap
            for (l in batteryListeners) {
                try {
                    l(snap)
                } catch (_: Throwable) {
                }
            }
        }
    }

    // --- Audio becoming noisy (headphone/BT unplug) ---
    private val noisyListeners = CopyOnWriteArraySet<() -> Unit>()
    private var noisyCtx: Context? = null
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioManager.ACTION_AUDIO_BECOMING_NOISY) return
            for (l in noisyListeners) {
                try {
                    l()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /** Formats `yyyy-MM-dd` using the active [timeZone] (never stale after timezone switches). */
    fun dayKey(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = timeZone
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        return fmt.format(cal.time)
    }

    fun dayKeyDaysAgo(
        daysAgo: Int,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = timeZone
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return fmt.format(cal.time)
    }

    fun subscribeRollover(context: Context, listener: () -> Unit): () -> Unit {
        val app = context.applicationContext ?: context
        synchronized(lock) {
            rolloverListeners += listener
            if (rolloverCtx == null) {
                try {
                    val filter = IntentFilter().apply {
                        addAction(Intent.ACTION_DATE_CHANGED)
                        addAction(Intent.ACTION_TIME_CHANGED)
                        addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    }
                    ContextCompat.registerReceiver(app, rolloverReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                    rolloverCtx = app
                } catch (_: Throwable) {
                }
            }
        }
        return {
            synchronized(lock) {
                rolloverListeners -= listener
                if (rolloverListeners.isEmpty()) {
                    val ctx = rolloverCtx
                    rolloverCtx = null
                    if (ctx != null) {
                        try {
                            ctx.unregisterReceiver(rolloverReceiver)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    fun subscribeBattery(context: Context, listener: (BatterySnapshot) -> Unit): () -> Unit {
        val app = context.applicationContext ?: context
        var initial: BatterySnapshot?
        synchronized(lock) {
            batteryListeners += listener
            if (batteryCtx == null) {
                try {
                    val sticky = ContextCompat.registerReceiver(
                        app,
                        batteryReceiver,
                        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    batteryCtx = app
                    initial = parseBattery(app, sticky) ?: lastBattery
                    if (initial != null) lastBattery = initial
                } catch (_: Throwable) {
                    initial = lastBattery
                }
            } else {
                initial = lastBattery
            }
        }
        initial?.let {
            try {
                listener(it)
            } catch (_: Throwable) {
            }
        }
        return {
            synchronized(lock) {
                batteryListeners -= listener
                if (batteryListeners.isEmpty()) {
                    val ctx = batteryCtx
                    batteryCtx = null
                    if (ctx != null) {
                        try {
                            ctx.unregisterReceiver(batteryReceiver)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    fun subscribeAudioNoisy(context: Context, listener: () -> Unit): () -> Unit {
        val app = context.applicationContext ?: context
        synchronized(lock) {
            noisyListeners += listener
            if (noisyCtx == null) {
                try {
                    ContextCompat.registerReceiver(
                        app,
                        noisyReceiver,
                        IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    noisyCtx = app
                } catch (_: Throwable) {
                }
            }
        }
        return {
            synchronized(lock) {
                noisyListeners -= listener
                if (noisyListeners.isEmpty()) {
                    val ctx = noisyCtx
                    noisyCtx = null
                    if (ctx != null) {
                        try {
                            ctx.unregisterReceiver(noisyReceiver)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    fun readBatterySticky(context: Context): BatterySnapshot? {
        synchronized(lock) {
            lastBattery?.let { if (batteryCtx != null) return it }
        }
        val app = context.applicationContext ?: context
        return try {
            val intent = app.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            parseBattery(app, intent)?.also { snap ->
                synchronized(lock) {
                    if (batteryCtx == null || lastBattery == null) {
                        lastBattery = snap
                    }
                }
            }
        } catch (_: Throwable) {
            lastBattery
        }
    }

    private fun parseBattery(context: Context, intent: Intent?): BatterySnapshot? {
        if (intent == null) return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return null
        val pct = (level * 100f / scale).toInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val powerSave = try {
            context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        } catch (_: Throwable) {
            false
        }
        return BatterySnapshot(
            levelPct = pct,
            charging = charging,
            tempCelsius = tempTenths / 10f,
            powerSaveMode = powerSave,
            rawIntent = intent
        )
    }

    @androidx.annotation.VisibleForTesting
    internal fun activeReceiverCounts(): Triple<Int, Int, Int> = synchronized(lock) {
        Triple(rolloverListeners.size, batteryListeners.size, noisyListeners.size)
    }

    @androidx.annotation.VisibleForTesting
    internal fun resetForTests() = synchronized(lock) {
        rolloverListeners.clear()
        batteryListeners.clear()
        noisyListeners.clear()
        lastBattery = null
        rolloverCtx?.let { try { it.unregisterReceiver(rolloverReceiver) } catch (_: Throwable) {} }
        batteryCtx?.let { try { it.unregisterReceiver(batteryReceiver) } catch (_: Throwable) {} }
        noisyCtx?.let { try { it.unregisterReceiver(noisyReceiver) } catch (_: Throwable) {} }
        rolloverCtx = null
        batteryCtx = null
        noisyCtx = null
    }
}

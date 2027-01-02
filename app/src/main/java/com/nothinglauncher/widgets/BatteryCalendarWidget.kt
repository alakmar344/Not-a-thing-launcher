package com.nothinglauncher.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetHostView
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.BatteryDotsView
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.Intents
import com.nothinglauncher.R
import java.util.Calendar
import java.util.Locale

/** Battery dot gauge next to a calendar tile (day, weekday, next alarm / event). */
class BatteryCalendarWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_battery_cal
    override val descriptionRes = R.string.element_battery_cal_sub
    override val previewRes = R.drawable.preview_widget_battery_cal
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 4
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val appCtx = ctx.applicationContext ?: ctx
        val inflater = LayoutInflater.from(ctx)
        val accent = AccentTheme.accentColor(ctx)
        val gap = ctx.resources.getDimensionPixelSize(R.dimen.nt_tile_gap)
        var onShown: () -> Unit = {}
        val row = object : LinearLayout(ctx) {
            override fun onWindowVisibilityChanged(visibility: Int) {
                super.onWindowVisibilityChanged(visibility)
                if (isAttachedToWindow) onShown()
            }
        }.apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
        }

        val battery = inflater.inflate(R.layout.widget_battery, row, false)
        val batteryView = battery.findViewById<BatteryDotsView>(R.id.battery)
        val chargingBolt = battery.findViewById<View>(R.id.chargingBolt)
        batteryView.accentColor = accent
        chargingBolt.isVisible = batteryView.charging
        batteryView.onStateChanged = { _, charging -> chargingBolt.isVisible = charging }
        battery.setOnClickListener { Intents.openBatterySettings(it.context, it) }

        val calendar = inflater.inflate(R.layout.widget_calendar, row, false)
        val calDot = calendar.findViewById<View>(R.id.calDot)
        AccentTheme.tintDot(calDot, ctx)
        calendar.setOnClickListener { Intents.openCalendar(it.context, it) }

        row.addView(battery, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            .apply { marginEnd = gap / 2 })
        row.addView(calendar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            .apply { marginStart = gap / 2 })

        fun bindCalendar() {
            AccentTheme.applyWidgetSurface(battery, ctx, "battery", defaultLight = false)
            AccentTheme.applyWidgetSurface(calendar, ctx, "calendar", defaultLight = false)
            val calColors = AccentTheme.surfaceColors(ctx, "calendar", defaultLight = false)
            val batColors = AccentTheme.surfaceColors(ctx, "battery", defaultLight = false)
            battery.findViewById<TextView?>(R.id.batteryLabel)?.setTextColor(batColors.textSecondary)
            val batAccent = AccentTheme.accentColorFor(ctx, batColors)
            batteryView.accentColor = batAccent
            batteryView.applySurfaceColors(batColors)
            (chargingBolt as? android.widget.ImageView)?.imageTintList =
                android.content.res.ColorStateList.valueOf(batAccent)
            AccentTheme.tintDot(calDot, ctx)
            val now = Calendar.getInstance()
            val monthTv = calendar.findViewById<TextView>(R.id.calMonth)
            val dayDots = calendar.findViewById<DotMatrixView>(R.id.calDay)
            val weekdayTv = calendar.findViewById<TextView>(R.id.calWeekday)
            val weekdayPill = calendar.findViewById<TextView?>(R.id.calWeekdayPill)
            monthTv.setTextColor(calColors.textSecondary)
            dayDots.dotColor = calColors.onDot
            weekdayTv.setTextColor(calColors.textSecondary)
            weekdayPill?.let { AccentTheme.applySurfacePill(it, calColors, active = false) }
            monthTv.text = DateFormat.format("MMMM", now).toString()
            dayDots.text = now.get(Calendar.DAY_OF_MONTH).toString()
            weekdayPill?.text = "W${com.nothinglauncher.core.DateWeekUtils.isoWeekNumber(now)}"
            weekdayTv.text = DateFormat.format("EEEE", now)
            val alarm = (ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock
            val alarmRow = calendar.findViewById<View>(R.id.calAlarmRow)
            val alarmText = calendar.findViewById<TextView>(R.id.calAlarm)
            calendar.findViewById<android.widget.ImageView?>(R.id.calAlarmIcon)?.imageTintList =
                android.content.res.ColorStateList.valueOf(calColors.textSecondary)
            alarmText.setTextColor(calColors.textSecondary)
            alarmRow.isVisible = alarm != null
            if (alarm != null) {
                val pattern = if (DateFormat.is24HourFormat(ctx)) "EEE HH:mm" else "EEE h:mm a"
                alarmText.text = DateFormat.format(pattern, alarm.triggerTime)
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (row.isAttachedToWindow) bindCalendar()
            }
        }
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        var rolloverSub: (() -> Unit)? = null
        var receiverRegistered = false
        fun syncReceiver() {
            val want = com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(row)
            if (want && !receiverRegistered) {
                val filter = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                val registered = try {
                    androidx.core.content.ContextCompat.registerReceiver(
                        appCtx,
                        receiver,
                        filter,
                        androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    true
                } catch (_: Throwable) {
                    false
                }
                rolloverSub = com.nothinglauncher.core.SystemEventHub.subscribeRollover(appCtx) {
                    if (row.isAttachedToWindow) row.post { if (row.isAttachedToWindow) bindCalendar() }
                }
                receiverRegistered = registered || rolloverSub != null
                bindCalendar()
            } else if (!want && receiverRegistered) {
                rolloverSub?.invoke()
                rolloverSub = null
                try { appCtx.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) {}
                receiverRegistered = false
            }
        }
        onShown = ::syncReceiver
        val visibilityListener = { syncReceiver() }
        row.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.FONT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.CORNER
                ) {
                    if (row.isAttachedToWindow) row.post { if (row.isAttachedToWindow) bindCalendar() }
                }
                com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
                syncReceiver()
                bindCalendar()
            }

            override fun onViewDetachedFromWindow(v: View) {
                com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
                stateSub?.unsubscribe()
                stateSub = null
                rolloverSub?.invoke()
                rolloverSub = null
                if (receiverRegistered) {
                    try { appCtx.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) {}
                    receiverRegistered = false
                }
            }
        })
        bindCalendar()
        return row
    }
}

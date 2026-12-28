package com.nothinglauncher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DayRolloverWatcher
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min

/**
 * Interactive 28-day LED contribution matrix (Habit Pegboard).
 *
 * - Tap the `+` / `✓` pill to mark or unmark today.
 * - Tap ANY dot cell directly in the 7×4 matrix to log or backfill that specific day.
 * - Tap the streak badge (or long-press the card) to open the full 28-day Habit Log Sheet.
 * - Automatically rolls over at midnight / clock / timezone change via [DayRolloverWatcher].
 */
class HabitMatrixWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_habit
    override val descriptionRes = R.string.element_habit_sub
    override val previewRes = R.drawable.preview_widget_habit
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 2
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_habit_matrix, host, false)
        val dot = root.findViewById<View>(R.id.habitDot)
        val title = root.findViewById<TextView>(R.id.habitTitle)
        val streakTv = root.findViewById<TextView>(R.id.habitStreak)
        val grid = root.findViewById<HabitPegboardView>(R.id.habitGrid)
        val toggleBtn = root.findViewById<TextView>(R.id.habitToggle)

        fun bind() {
            val today = todayKey()
            AccentTheme.applyWidgetSurface(root, ctx, "habit", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "habit", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            AccentTheme.tintDot(dot, ctx)
            grid.accentColor = accent
            grid.applySurfaceColors(sc)
            title.setTextColor(sc.textPrimary)
            AccentTheme.applySurfacePill(streakTv, sc, active = false)
            streakTv.setTextColor(sc.textSecondary)
            title.text = formattedHabitTitle(prefs)
            val dates = prefs.habitDates
            val streak = computeStreak(dates)
            streakTv.text = "${streak}d"
            val doneToday = dates.contains(today)
            toggleBtn.setText(if (doneToday) R.string.habit_done else R.string.habit_log)
            AccentTheme.applySurfacePill(toggleBtn, sc, active = doneToday)
            grid.refreshForCurrentDay(dates)
        }

        fun pulseGrid(added: Boolean) {
            if (added) PipInteractions.notifyCelebrate() else PipInteractions.notifyNod()
            if (added && com.nothinglauncher.perf.VisualTier.motionAllowed(ctx)) {
                grid.animate().cancel()
                grid.scaleX = 0.96f
                grid.scaleY = 0.96f
                grid.animate().scaleX(1f).scaleY(1f).setDuration(220L).start()
            }
        }

        title.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                ctx,
                ctx.getString(R.string.habit_rename_title),
                ctx.getString(R.string.habit_rename_hint),
                prefs.habitTitle,
                maxLength = 20
            ) { name ->
                if (name.isNotBlank()) prefs.habitTitle = name.uppercase(Locale.getDefault())
                bind()
            }
        }

        streakTv.setOnClickListener {
            Tactile.tick(it)
            showHistorySheet(ctx)
        }

        root.setOnLongClickListener {
            Tactile.tick(it)
            showHistorySheet(ctx)
            true
        }

        val logTodayClick = View.OnClickListener {
            Tactile.confirm(it)
            val added = toggleToday(prefs)
            bind()
            pulseGrid(added)
        }
        toggleBtn.setOnClickListener(logTodayClick)
        grid.setOnClickListener(logTodayClick)
        grid.onDateCellSelected = { dateKey ->
            Tactile.confirm(grid)
            val added = toggleDate(prefs, dateKey)
            bind()
            pulseGrid(added)
            if (dateKey != todayKey()) {
                val msg = ctx.getString(
                    if (added) R.string.nt_habit_backfilled else R.string.nt_habit_removed,
                    shortDateLabel(dateKey)
                )
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }

        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.HABITS,
                    com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.MODE
                ) {
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bind() }
                }
                bind()
            }

            override fun onViewDetachedFromWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = null
            }
        })
        DayRolloverWatcher.attach(root) { bind() }

        bind()
        return root
    }

    companion object {
        private val DATE_FMT_TL = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        }
        private val SHORT_LABEL_FMT_TL = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM d", Locale.US)
        }
        private val HABIT_KEY_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
        private val PRESET_HABITS = listOf("FOCUS", "READ", "MOVE", "JOURNAL", "MEDITATE", "WATER")

        fun formattedHabitTitle(prefs: NothingPrefs): String =
            prefs.habitTitle.trim().lowercase(Locale.getDefault())
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }

        @JvmOverloads
        fun todayKey(nowMs: Long = System.currentTimeMillis()): String =
            DayRolloverWatcher.currentDayKey(nowMs)

        @JvmOverloads
        fun dateKeyDaysAgo(daysAgo: Int, nowMs: Long = System.currentTimeMillis()): String =
            DayRolloverWatcher.dayKeyDaysAgo(daysAgo, nowMs)

        fun isDoneToday(prefs: NothingPrefs): Boolean =
            prefs.habitDates.contains(todayKey())

        fun toggleDate(prefs: NothingPrefs, dateKey: String): Boolean {
            val cleanKey = dateKey.trim()
            if (!HABIT_KEY_REGEX.matches(cleanKey)) return false
            val next = prefs.habitDates.toMutableSet()
            val added = if (cleanKey in next) {
                next.remove(cleanKey)
                false
            } else {
                next.add(cleanKey)
                true
            }
            prefs.habitDates = next
            val streak = computeStreak(next)
            if (streak > prefs.habitBestStreak) {
                prefs.habitBestStreak = streak
            }
            return added
        }

        fun toggleToday(prefs: NothingPrefs): Boolean =
            toggleDate(prefs, todayKey())

        @JvmOverloads
        fun computeStreak(dates: Set<String>, nowMs: Long = System.currentTimeMillis()): Int {
            val tz = java.util.TimeZone.getDefault()
            val fmt = DATE_FMT_TL.get()!!.apply { timeZone = tz }
            val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
            var streak = 0
            if (!dates.contains(fmt.format(cal.time))) {
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
            while (dates.contains(fmt.format(cal.time))) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
            return streak
        }

        @JvmOverloads
        fun countLoggedInLastDays(
            dates: Set<String>,
            days: Int = 28,
            nowMs: Long = System.currentTimeMillis()
        ): Int {
            var count = 0
            for (d in 0 until days) {
                if (dateKeyDaysAgo(d, nowMs) in dates) count++
            }
            return count
        }

        fun shortDateLabel(dateKey: String, nowMs: Long = System.currentTimeMillis()): String {
            if (dateKey == todayKey(nowMs)) return "Today"
            if (dateKey == dateKeyDaysAgo(1, nowMs)) return "Yesterday"
            return try {
                val tz = java.util.TimeZone.getDefault()
                val parseFmt = DATE_FMT_TL.get()!!.apply { timeZone = tz }
                val outFmt = SHORT_LABEL_FMT_TL.get()!!.apply { timeZone = tz }
                val d = parseFmt.parse(dateKey) ?: return dateKey
                outFmt.format(d)
            } catch (_: Throwable) {
                dateKey
            }
        }

        private var activeHistoryDialog: java.lang.ref.WeakReference<android.app.Dialog>? = null

        fun dismissActive() {
            val dlg = activeHistoryDialog?.get()
            activeHistoryDialog = null
            try {
                if (dlg?.isShowing == true) dlg.dismiss()
            } catch (_: Throwable) {
            }
        }

        fun showHistorySheet(context: Context, onChanged: (() -> Unit)? = null) {
            dismissActive()
            val prefs = NothingPrefs.get(context)
            val root = LayoutInflater.from(context).inflate(R.layout.sheet_habit_log, null)
            val dialog = Sheets.create(context, root)
            activeHistoryDialog = java.lang.ref.WeakReference(dialog)
            dialog.setOnDismissListener {
                if (activeHistoryDialog?.get() === dialog) activeHistoryDialog = null
            }

            val titleTv = root.findViewById<TextView>(R.id.habitSheetTitle)
            val renameBtn = root.findViewById<TextView>(R.id.habitSheetRename)
            val presetStrip = root.findViewById<LinearLayout>(R.id.habitPresetStrip)
            val streakStat = root.findViewById<TextView>(R.id.habitStatStreak)
            val bestStat = root.findViewById<TextView>(R.id.habitStatBest)
            val monthStat = root.findViewById<TextView>(R.id.habitStatMonth)
            val calendarGrid = root.findViewById<LinearLayout>(R.id.habitCalendarGrid)
            val todayBtn = root.findViewById<TextView>(R.id.habitSheetTodayBtn)

            val dp = context.resources.displayMetrics.density
            fun dpPx(v: Int): Int = (v * dp + 0.5f).toInt()

            lateinit var bindSheet: () -> Unit
            bindSheet = {
                val accent = AccentTheme.accentColor(context)
                val today = todayKey()
                val dates = prefs.habitDates
                val streak = computeStreak(dates)
                val best = maxOf(prefs.habitBestStreak, streak)
                if (best > prefs.habitBestStreak) prefs.habitBestStreak = best
                val logged28 = countLoggedInLastDays(dates, 28)

                titleTv.text = formattedHabitTitle(prefs)
                streakStat.text = "${streak}d"
                bestStat.text = "${best}d"
                monthStat.text = "$logged28/28"

                val doneToday = today in dates
                todayBtn.setText(if (doneToday) R.string.nt_habit_today_unmark else R.string.nt_habit_today_mark)
                if (doneToday) {
                    todayBtn.setBackgroundResource(R.drawable.bg_pill_outline)
                    todayBtn.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                } else {
                    todayBtn.setBackgroundResource(R.drawable.bg_pill_white)
                    todayBtn.setTextColor(ContextCompat.getColor(context, R.color.pill_active_text))
                }

                // Preset habit pills
                presetStrip.removeAllViews()
                val currentUpper = prefs.habitTitle.trim().uppercase(Locale.US)
                for (preset in PRESET_HABITS) {
                    val active = currentUpper == preset
                    val pill = TextView(context).apply {
                        text = preset.lowercase(Locale.getDefault())
                            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                        textSize = 11.5f
                        isSingleLine = true
                        setPadding(dpPx(12), dpPx(6), dpPx(12), dpPx(6))
                        setBackgroundResource(if (active) R.drawable.bg_pill_white else R.drawable.bg_pill_outline)
                        setTextColor(
                            ContextCompat.getColor(
                                context,
                                if (active) R.color.pill_active_text else R.color.text_secondary
                            )
                        )
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dpPx(8) }
                        setOnClickListener {
                            Tactile.tick(it)
                            prefs.habitTitle = preset
                            bindSheet()
                            onChanged?.invoke()
                        }
                    }
                    presetStrip.addView(pill)
                }

                // 4x7 interactive calendar matrix
                calendarGrid.removeAllViews()
                val baseCal = Calendar.getInstance()
                baseCal.add(Calendar.DAY_OF_YEAR, -27)
                for (row in 0 until 4) {
                    val rowView = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            if (row < 3) bottomMargin = dpPx(6)
                        }
                    }
                    for (col in 0 until 7) {
                        val key = DATE_FMT_TL.get()!!.format(baseCal.time)
                        val dayOfMonth = baseCal.get(Calendar.DAY_OF_MONTH)
                        val isToday = key == today
                        val done = key in dates
                        val cell = TextView(context).apply {
                            text = if (isToday && done) "✓" else dayOfMonth.toString()
                            textSize = if (isToday && done) 13f else 12f
                            gravity = Gravity.CENTER
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setBackgroundResource(
                                when {
                                    done && isToday -> R.drawable.bg_tile_active
                                    done -> R.drawable.bg_pill_white
                                    else -> R.drawable.bg_pill_outline
                                }
                            )
                            setTextColor(
                                when {
                                    done && isToday -> accent
                                    done -> ContextCompat.getColor(context, R.color.pill_active_text)
                                    isToday -> accent
                                    else -> ContextCompat.getColor(context, R.color.text_secondary)
                                }
                            )
                            layoutParams = LinearLayout.LayoutParams(0, dpPx(38), 1f).apply {
                                if (col < 6) marginEnd = dpPx(6)
                            }
                            setOnClickListener {
                                Tactile.confirm(it)
                                val added = toggleDate(prefs, key)
                                if (added) PipInteractions.notifyCelebrate() else PipInteractions.notifyNod()
                                bindSheet()
                                onChanged?.invoke()
                            }
                        }
                        rowView.addView(cell)
                        baseCal.add(Calendar.DAY_OF_YEAR, 1)
                    }
                    calendarGrid.addView(rowView)
                }
            }

            renameBtn.setOnClickListener {
                Tactile.tick(it)
                Sheets.showTextInput(
                    context,
                    context.getString(R.string.habit_rename_title),
                    context.getString(R.string.habit_rename_hint),
                    prefs.habitTitle,
                    maxLength = 20
                ) { name ->
                    if (name.isNotBlank()) prefs.habitTitle = name.uppercase(Locale.getDefault())
                    bindSheet()
                    onChanged?.invoke()
                }
            }

            todayBtn.setOnClickListener {
                Tactile.confirm(it)
                val added = toggleToday(prefs)
                if (added) PipInteractions.notifyCelebrate() else PipInteractions.notifyNod()
                bindSheet()
                onChanged?.invoke()
            }

            DayRolloverWatcher.attach(root) { bindSheet() }
            bindSheet()
            Sheets.showSafely(context, dialog)
        }
    }
}

class HabitPegboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_on) }
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_on) }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_off) }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.accent_brand) }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentPaint.color
        alpha = 0x2C
    }
    private val todayRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.resources.displayMetrics.density * 1.4f
        color = accentPaint.color
        alpha = 0xAA
    }

    var onDateCellSelected: ((String) -> Unit)? = null

    var accentColor: Int
        get() = accentPaint.color
        set(value) {
            accentPaint.color = value
            haloPaint.color = value
            haloPaint.alpha = 0x2C
            todayRingPaint.color = value
            todayRingPaint.alpha = 0xAA
            invalidate()
        }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        streakPaint.color = sc.onDot
        onPaint.alpha = 200
        streakPaint.alpha = 248
        offPaint.color = sc.offDot
        offPaint.alpha = 255
        invalidate()
    }

    var completedDates: Set<String> = emptySet()
        set(value) {
            field = value
            cachedDayKey = ""
            invalidate()
        }

    fun refreshForCurrentDay(dates: Set<String> = completedDates) {
        completedDates = dates
        cachedDayKey = ""
        invalidate()
    }

    private val doneMask = BooleanArray(TOTAL_DAYS)
    private val dateKeys = Array(TOTAL_DAYS) { "" }
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val cal = Calendar.getInstance()
    private var cachedDayKey: String = ""

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var downIndex = -1
    private var pendingCellIndex = -1

    private var longPressFired = false
    private val longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong()
    private val longPressRunnable = Runnable {
        if (downIndex >= 0 && (parent as? View)?.performLongClick() == true) {
            longPressFired = true
            downIndex = -1
            pendingCellIndex = -1
        }
    }

    private fun ensureMask() {
        val tz = java.util.TimeZone.getDefault()
        cal.timeZone = tz
        dateFmt.timeZone = tz
        cal.timeInMillis = System.currentTimeMillis()
        val key = dateFmt.format(cal.time)
        if (key == cachedDayKey) return
        cachedDayKey = key
        cal.add(Calendar.DAY_OF_YEAR, -(TOTAL_DAYS - 1))
        for (i in 0 until TOTAL_DAYS) {
            val k = dateFmt.format(cal.time)
            dateKeys[i] = k
            doneMask[i] = completedDates.contains(k)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    private fun cellIndexAt(x: Float, y: Float): Int {
        if (width <= 0 || height <= 0) return -1
        val col = ((x / width.toFloat()) * COLS).toInt()
        val row = ((y / height.toFloat()) * ROWS).toInt()
        if (col !in 0 until COLS || row !in 0 until ROWS) return -1
        return row * COLS + col
    }

    @VisibleForTesting
    fun dateKeyAtPoint(x: Float, y: Float): String? {
        ensureMask()
        val idx = cellIndexAt(x, y)
        return if (idx in 0 until TOTAL_DAYS) dateKeys[idx] else null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downIndex = cellIndexAt(event.x, event.y)
                pendingCellIndex = -1
                longPressFired = false
                removeCallbacks(longPressRunnable)
                postDelayed(longPressRunnable, longPressTimeoutMs)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(event.x - downX, event.y - downY) > touchSlop) {
                    removeCallbacks(longPressRunnable)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                if (longPressFired) {
                    longPressFired = false
                    return true
                }
                val upIndex = cellIndexAt(event.x, event.y)
                val moved = hypot(event.x - downX, event.y - downY)
                if (moved <= touchSlop * 1.5f && upIndex in 0 until TOTAL_DAYS && upIndex == downIndex) {
                    pendingCellIndex = upIndex
                    performClick()
                    return true
                }
                downIndex = -1
                pendingCellIndex = -1
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                longPressFired = false
                downIndex = -1
                pendingCellIndex = -1
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        val idx = pendingCellIndex
        pendingCellIndex = -1
        val cellHandler = onDateCellSelected
        if (idx in 0 until TOTAL_DAYS && cellHandler != null) {
            ensureMask()
            cellHandler.invoke(dateKeys[idx])
            return true
        }
        return super.performClick()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        ensureMask()
        val pitchX = width / COLS.toFloat()
        val pitchY = height / ROWS.toFloat()
        val r = min(pitchX, pitchY) * 0.25f
        val todayR = r * 1.24f
        val offR = r * 0.80f

        for (i in 0 until TOTAL_DAYS) {
            val row = i / COLS
            val col = i % COLS
            val isToday = i == TOTAL_DAYS - 1
            val done = doneMask[i]
            val linkedStreak = done && ((i > 0 && doneMask[i - 1]) || (i + 1 < TOTAL_DAYS && doneMask[i + 1]))
            val cx = (col + 0.5f) * pitchX
            val cy = (row + 0.5f) * pitchY
            if (isToday) {
                if (done) {
                    canvas.drawCircle(cx, cy, todayR * 1.58f, haloPaint)
                } else {
                    canvas.drawCircle(cx, cy, r * 1.15f, todayRingPaint)
                }
            }
            val paint = when {
                done && isToday -> accentPaint
                done && linkedStreak -> streakPaint
                done -> onPaint
                else -> offPaint
            }
            canvas.drawCircle(cx, cy, if (isToday && done) todayR else if (done) r else offR, paint)
        }
    }

    private companion object {
        const val COLS = 7
        const val ROWS = 4
        const val TOTAL_DAYS = COLS * ROWS
    }
}

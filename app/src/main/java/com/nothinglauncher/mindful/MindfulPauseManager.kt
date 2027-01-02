package com.nothinglauncher.mindful

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.android.launcher3.util.Executors
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DayRolloverWatcher
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.NothingSwitch
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import org.json.JSONObject
import kotlin.math.ceil

/**
 * Mindful App-Launch Pause ("Intent Gate") & Living Modes hub.
 *
 * Intercepts launches of user-selected distracting apps directly inside
 * [com.nothinglauncher.home.NothingLauncher.startActivitySafely] — zero AccessibilityService,
 * zero UsageStats polling, and 0.00% background battery drain.
 */
object MindfulPauseManager {

    private const val BYPASS_TTL_MS = 6_000L
    private const val FRAME_STEP_MS = 48L // ~20 fps only during active breathing sheet, 0 fps once closed

    /** Well-known social/video/feed packages offered as a 1-tap offline helper inside the picker. */
    val SUGGESTED_SOCIAL_PACKAGES: Set<String> = setOf(
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.google.android.youtube",
        "com.facebook.katana",
        "com.snapchat.android",
        "com.instagram.barcelona",
        "tv.twitch.android.app",
        "com.netflix.mediaclient",
        "com.pinterest"
    )

    @Volatile private var bypassPkg: String? = null
    @Volatile private var bypassExpiresAtUptimeMs: Long = 0L
    private val lastOpenTimestamps = HashMap<String, Long>()
    private var activePauseDialog: Dialog? = null
    private val trackedDialogs = ArrayList<java.lang.ref.WeakReference<Dialog>>()

    fun isPauseShowing(): Boolean = activePauseDialog?.isShowing == true

    private fun trackDialog(dialog: Dialog) {
        trackedDialogs.removeAll { it.get() == null }
        trackedDialogs.add(java.lang.ref.WeakReference(dialog))
        Sheets.addOnDismissListener(dialog) {
            trackedDialogs.removeAll { it.get() == null || it.get() === dialog }
        }
    }

    fun dismissActive() {
        try {
            if (activePauseDialog?.isShowing == true) activePauseDialog?.dismiss()
        } catch (_: Throwable) {
        }
        activePauseDialog = null
        val snapshot = trackedDialogs.toList()
        trackedDialogs.clear()
        for (ref in snapshot) {
            val dlg = ref.get() ?: continue
            try {
                if (dlg.isShowing) dlg.dismiss()
            } catch (_: Throwable) {
            }
        }
    }

    /** Grants a short one-shot launch bypass so "Open anyway" uses normal Launcher3 animations. */
    fun grantOneShotBypass(packageName: String, nowUptimeMs: Long = SystemClock.uptimeMillis()) {
        bypassPkg = packageName
        bypassExpiresAtUptimeMs = nowUptimeMs + BYPASS_TTL_MS
    }

    fun consumeBypassIfValid(packageName: String, nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        val pkg = bypassPkg ?: return false
        if (pkg == packageName && nowUptimeMs <= bypassExpiresAtUptimeMs) {
            bypassPkg = null
            bypassExpiresAtUptimeMs = 0L
            return true
        }
        if (nowUptimeMs > bypassExpiresAtUptimeMs) {
            bypassPkg = null
            bypassExpiresAtUptimeMs = 0L
        }
        return false
    }

    fun shouldIntercept(context: Context, packageName: String?, consumeBypass: Boolean = true): Boolean {
        if (packageName.isNullOrBlank() || packageName == context.packageName) return false
        val prefs = NothingPrefs.get(context)
        if (!prefs.mindfulPauseEnabled) return false
        if (packageName !in prefs.mindfulPackages) return false
        if (!consumeBypass) return true
        return !consumeBypassIfValid(packageName)
    }

    /** Active daily intention, automatically clearing display if carried over from an earlier day. */
    fun activeIntention(prefs: NothingPrefs, todayKey: String = DayRolloverWatcher.currentDayKey()): String {
        return if (prefs.dailyIntentionDate == todayKey) prefs.dailyIntention.trim() else ""
    }

    fun setDailyIntention(prefs: NothingPrefs, text: String, todayKey: String = DayRolloverWatcher.currentDayKey()) {
        prefs.dailyIntention = text.trim().take(72)
        prefs.dailyIntentionDate = todayKey
    }

    fun impulsesSavedToday(prefs: NothingPrefs, todayKey: String = DayRolloverWatcher.currentDayKey()): Int {
        return if (prefs.mindfulSavedDate == todayKey) prefs.mindfulSavedToday else 0
    }

    fun recordImpulseSaved(prefs: NothingPrefs, todayKey: String = DayRolloverWatcher.currentDayKey()): Int {
        val nextToday = if (prefs.mindfulSavedDate == todayKey) prefs.mindfulSavedToday + 1 else 1
        prefs.mindfulSavedDate = todayKey
        prefs.mindfulSavedToday = nextToday
        prefs.mindfulTotalSaved = (prefs.mindfulTotalSaved + 1).coerceAtMost(999_999)
        return nextToday
    }

    fun opensTodayFor(
        prefs: NothingPrefs,
        packageName: String,
        todayKey: String = DayRolloverWatcher.currentDayKey()
    ): Int {
        if (prefs.mindfulOpensDate != todayKey) return 0
        val raw = prefs.mindfulOpensJson
        if (raw.isBlank()) return 0
        return try {
            JSONObject(raw).optInt(packageName, 0).coerceAtLeast(0)
        } catch (_: Throwable) {
            0
        }
    }

    fun recordAppOpened(
        prefs: NothingPrefs,
        packageName: String,
        nowMs: Long = System.currentTimeMillis(),
        todayKey: String = DayRolloverWatcher.currentDayKey(nowMs)
    ): Int {
        val obj = if (prefs.mindfulOpensDate == todayKey && prefs.mindfulOpensJson.isNotBlank()) {
            try { JSONObject(prefs.mindfulOpensJson) } catch (_: Throwable) { JSONObject() }
        } else {
            JSONObject()
        }
        val nextCount = obj.optInt(packageName, 0).coerceAtLeast(0) + 1
        obj.put(packageName, nextCount)
        prefs.mindfulOpensDate = todayKey
        prefs.mindfulOpensJson = obj.toString()
        synchronized(lastOpenTimestamps) { lastOpenTimestamps[packageName] = nowMs }
        return nextCount
    }

    fun lastOpenAgoLabel(packageName: String, nowMs: Long = System.currentTimeMillis()): String? {
        val last = synchronized(lastOpenTimestamps) { lastOpenTimestamps[packageName] } ?: return null
        val diffMin = ((nowMs - last) / 60_000L).toInt()
        if (diffMin < 0) return null
        return when {
            diffMin < 1 -> "<1m"
            diffMin < 60 -> "${diffMin}m"
            else -> "${diffMin / 60}h"
        }
    }

    /** Shows the calm frosted Liquid Glass breathing gate before opening a distracting app. */
    fun showPauseSheet(
        context: Context,
        appLabel: String,
        packageName: String,
        onProceed: () -> Unit
    ) {
        dismissActive()
        val prefs = NothingPrefs.get(context)
        val root = LayoutInflater.from(context).inflate(R.layout.sheet_mindful_pause, null)
        val dialog = Sheets.create(context, root)
        activePauseDialog = dialog

        val modeBadge = root.findViewById<TextView>(R.id.mindfulModeBadge)
        val appTitle = root.findViewById<TextView>(R.id.mindfulAppName)
        val statsTv = root.findViewById<TextView>(R.id.mindfulStats)
        val intentionCard = root.findViewById<View>(R.id.mindfulIntentionCard)
        val intentionTv = root.findViewById<TextView>(R.id.mindfulIntentionText)
        val breathRing = root.findViewById<BreathRingView>(R.id.mindfulBreathRing)
        val cueTv = root.findViewById<TextView>(R.id.mindfulCueText)
        val stayBtn = root.findViewById<TextView>(R.id.mindfulStayBtn)
        val openBtn = root.findViewById<TextView>(R.id.mindfulOpenBtn)

        val accent = AccentTheme.accentColor(context)
        breathRing.accentColor = accent
        modeBadge.text = FocusModes.effectiveLabel(context, prefs)
        appTitle.text = appLabel.ifBlank { packageName.substringAfterLast('.') }

        val priorOpens = opensTodayFor(prefs, packageName)
        val ago = lastOpenAgoLabel(packageName)
        statsTv.text = when {
            priorOpens <= 0 -> context.getString(R.string.nt_mindful_first_open)
            ago != null -> context.getString(R.string.nt_mindful_open_count_ago, priorOpens + 1, ago)
            else -> context.getString(R.string.nt_mindful_open_count, priorOpens + 1)
        }

        val intention = activeIntention(prefs)
        intentionCard.isVisible = intention.isNotBlank()
        intentionTv.text = intention

        val waitSec = FocusModes.effectivePauseSeconds(prefs)
        val waitMs = waitSec * 1000L
        val startUptime = SystemClock.uptimeMillis()
        val handler = Handler(Looper.getMainLooper())
        var unlocked = false
        var dismissed = false

        openBtn.isEnabled = false
        openBtn.alpha = 0.55f
        openBtn.text = context.getString(R.string.nt_mindful_breathe_wait, waitSec)
        breathRing.centerLabel = waitSec.toString()
        cueTv.setText(R.string.nt_mindful_inhale)

        val animateRing = com.nothinglauncher.perf.VisualTier.motionAllowed(context)
        val stepMs = if (animateRing) FRAME_STEP_MS else 500L

        val tickRunnable = object : Runnable {
            var lastRemSec = -1
            var lastCueRes = -1
            override fun run() {
                if (dismissed || !dialog.isShowing) return
                val elapsed = (SystemClock.uptimeMillis() - startUptime).coerceAtLeast(0L)
                val progress = (elapsed.toFloat() / waitMs.toFloat()).coerceIn(0f, 1f)
                breathRing.countdownProgress = progress
                // Smooth inhale/exhale sine curve across the pause duration (static when reduced motion is on)
                breathRing.breathPhase = if (animateRing) {
                    0.5f - 0.5f * kotlin.math.cos(progress * Math.PI * 2.0).toFloat()
                } else {
                    0.25f
                }
                val remSec = ceil(((waitMs - elapsed).coerceAtLeast(0L)) / 1000.0).toInt()
                if (progress < 1f) {
                    val cueRes = if (progress < 0.52f) R.string.nt_mindful_inhale else R.string.nt_mindful_exhale
                    if (remSec != lastRemSec) {
                        lastRemSec = remSec
                        breathRing.centerLabel = remSec.toString()
                        openBtn.text = context.getString(R.string.nt_mindful_breathe_wait, remSec)
                    }
                    if (cueRes != lastCueRes) {
                        lastCueRes = cueRes
                        cueTv.setText(cueRes)
                    }
                    handler.postDelayed(this, stepMs)
                } else {
                    unlocked = true
                    breathRing.breathPhase = 0.15f
                    breathRing.centerLabel = "✓"
                    cueTv.setText(R.string.nt_mindful_ready)
                    openBtn.isEnabled = true
                    openBtn.alpha = 1f
                    openBtn.text = context.getString(R.string.nt_mindful_open_anyway, appTitle.text)
                    openBtn.announceForAccessibility(openBtn.text)
                }
            }
        }

        Tactile.press(stayBtn, 0.96f)
        stayBtn.setOnClickListener {
            Tactile.confirm(it)
            val savedToday = recordImpulseSaved(prefs)
            Toast.makeText(
                context,
                context.getString(R.string.nt_mindful_saved_toast, savedToday),
                Toast.LENGTH_SHORT
            ).show()
            dialog.dismiss()
        }

        Tactile.press(openBtn, 0.96f)
        openBtn.setOnClickListener {
            if (!unlocked) return@setOnClickListener
            Tactile.tick(it)
            recordAppOpened(prefs, packageName)
            grantOneShotBypass(packageName)
            dialog.dismiss()
            onProceed()
        }

        Sheets.addOnDismissListener(dialog) {
            dismissed = true
            handler.removeCallbacks(tickRunnable)
            if (activePauseDialog === dialog) activePauseDialog = null
        }

        Sheets.showSafely(context, dialog)
        handler.post(tickRunnable)
    }

    /** Sleek Living Modes + Daily Intention quick-switch sheet. */
    fun showModeSheet(context: Context, onChanged: () -> Unit = {}): Dialog {
        val prefs = NothingPrefs.get(context)
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d + 0.5f).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(20))
        }
        val dialog = Sheets.create(context, root)

        root.addView(TextView(context).apply {
            setText(R.string.nt_mode_sheet_title)
            textSize = 18f
            typeface = com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
            setTextColor(context.getColor(R.color.text_primary))
        })
        root.addView(TextView(context).apply {
            setText(R.string.nt_mode_sheet_sub)
            textSize = 12.5f
            setTextColor(context.getColor(R.color.text_secondary))
            setPadding(0, dp(3), 0, dp(12))
        })

        val card = SettingsUi.card(root)
        val modes = FocusModes.HomeMode.entries
        SettingsUi.choiceRow(
            card,
            context.getString(R.string.nt_setting_home_mode),
            null,
            modes.map { context.getString(it.shortLabelRes) },
            modes.indexOf(prefs.homeMode).coerceAtLeast(0)
        ) { idx ->
            FocusModes.applyMode(context, modes[idx])
            onChanged()
        }
        SettingsUi.switchRow(
            card,
            context.getString(R.string.nt_setting_auto_schedule),
            context.getString(R.string.nt_setting_auto_schedule_sub),
            prefs.autoScheduleModes
        ) {
            prefs.autoScheduleModes = it
            AccentTheme.notifyThemeChanged()
            onChanged()
        }
        SettingsUi.actionRow(
            card,
            context.getString(R.string.nt_setting_daily_intention),
            activeIntention(prefs).ifBlank { context.getString(R.string.nt_intention_empty) }
        ) {
            dialog.dismiss()
            showIntentionEditor(context, onChanged)
        }
        SettingsUi.actionRow(
            card,
            context.getString(R.string.nt_mode_manage_apps),
            context.getString(
                R.string.nt_setting_mindful_apps_sub,
                prefs.mindfulPackages.size,
                impulsesSavedToday(prefs)
            )
        ) {
            dialog.dismiss()
            showAppsPickerSheet(context, onChanged)
        }

        trackDialog(dialog)
        Sheets.showSafely(context, dialog)
        return dialog
    }

    fun showIntentionEditor(context: Context, onChanged: () -> Unit = {}) {
        val prefs = NothingPrefs.get(context)
        val dialog = Sheets.showTextInput(
            context,
            context.getString(R.string.nt_intention_set_title),
            context.getString(R.string.nt_intention_hint),
            activeIntention(prefs),
            maxLength = 72
        ) { updated ->
            setDailyIntention(prefs, updated)
            AccentTheme.notifyThemeChanged()
            onChanged()
        }
        trackDialog(dialog)
    }

    /** Fast async picker for choosing which apps trigger Mindful Pause. */
    fun showAppsPickerSheet(context: Context, onChanged: () -> Unit = {}): Dialog {
        val prefs = NothingPrefs.get(context)
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d + 0.5f).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(20))
        }
        val dialog = Sheets.create(context, root)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                setText(R.string.nt_setting_mindful_apps)
                textSize = 18f
                typeface = com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
                setTextColor(context.getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }
        val socialBtn = TextView(context).apply {
            setText(R.string.nt_mindful_add_social)
            textSize = 11f
            setTextColor(context.getColor(R.color.text_primary))
            setBackgroundResource(R.drawable.bg_pill_outline)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            minHeight = dp(36)
            gravity = Gravity.CENTER
            isEnabled = false
            alpha = 0.5f
            Tactile.press(this)
        }
        header.addView(socialBtn)
        root.addView(header)

        val searchBox = EditText(context).apply {
            setHint(R.string.nt_mindful_search_hint)
            textSize = 13f
            setSingleLine(true)
            setTextColor(context.getColor(R.color.text_primary))
            setHintTextColor(context.getColor(R.color.text_tertiary))
            setBackgroundResource(R.drawable.bg_pill_outline)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        root.addView(searchBox)

        val scroll = NestedScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(320)
            ).apply { topMargin = dp(10) }
        }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll)

        var allApps: List<Pair<String, String>> = emptyList() // (packageName, label)

        fun renderList(filter: String) {
            list.removeAllViews()
            val selected = prefs.mindfulPackages
            val q = filter.trim().lowercase()
            val rows = allApps
                .filter { (pkg, label) -> q.isEmpty() || label.lowercase().contains(q) || pkg.lowercase().contains(q) }
                .sortedWith(compareByDescending<Pair<String, String>> { it.first in selected }.thenBy { it.second.lowercase() })
            rows.forEach { (pkg, label) ->
                val isChecked = pkg in selected
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(48)
                    isFocusable = true
                    isClickable = true
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                    addView(TextView(context).apply {
                        text = label
                        textSize = 14f
                        setTextColor(context.getColor(R.color.text_primary))
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    val sw = NothingSwitch(context).apply {
                        contentDescription = label
                        setChecked(isChecked, animate = false, notify = false)
                        onCheckedChange = { checked ->
                            val cur = prefs.mindfulPackages
                            prefs.mindfulPackages = if (checked) cur + pkg else cur - pkg
                            onChanged()
                        }
                    }
                    addView(sw)
                    setOnClickListener { sw.performClick() }
                    androidx.core.view.ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                        override fun onInitializeAccessibilityNodeInfo(
                            host: View,
                            info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat
                        ) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            info.isCheckable = true
                            info.isChecked = sw.isChecked
                        }
                    })
                }
                list.addView(row)
            }
        }

        socialBtn.setOnClickListener {
            Tactile.confirm(it)
            val installed = allApps.map { pair -> pair.first }.toSet()
            val matches = SUGGESTED_SOCIAL_PACKAGES.intersect(installed)
            if (matches.isNotEmpty()) {
                prefs.mindfulPackages = prefs.mindfulPackages + matches
                renderList(searchBox.text?.toString().orEmpty())
                onChanged()
            } else {
                Toast.makeText(context, R.string.nt_mindful_no_social_found, Toast.LENGTH_SHORT).show()
            }
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                renderList(s?.toString().orEmpty())
            }
        })

        // Load launchable apps off the main thread using WeakReferences so opening never leaks an Activity.
        val appCtx = context.applicationContext ?: context
        val selfPkg = context.packageName
        val contextRef = java.lang.ref.WeakReference(context)
        val dialogRef = java.lang.ref.WeakReference(dialog)
        Executors.MODEL_EXECUTOR.execute {
            val pm = appCtx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = try {
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            } catch (_: Throwable) {
                emptyList()
            }
            val hiddenSnapshot = prefs.hiddenPackages
            val map = LinkedHashMap<String, String>()
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == selfPkg || pkg in hiddenSnapshot || pkg in map) continue
                val label = try {
                    ri.loadLabel(pm).toString().ifBlank { pkg.substringAfterLast('.') }
                } catch (_: Throwable) {
                    pkg.substringAfterLast('.')
                }
                map[pkg] = label
            }
            val loaded = map.entries.map { it.key to it.value }
            Executors.MAIN_EXECUTOR.execute {
                val host = contextRef.get() ?: return@execute
                val dlg = dialogRef.get() ?: return@execute
                val hostAlive = host !is android.app.Activity ||
                    (!host.isFinishing && !host.isDestroyed)
                if (hostAlive && dlg.isShowing) {
                    val hiddenNow = prefs.hiddenPackages
                    allApps = loaded.filter { it.first !in hiddenNow }
                    socialBtn.isEnabled = true
                    socialBtn.alpha = 1f
                    renderList(searchBox.text?.toString().orEmpty())
                }
            }
        }

        trackDialog(dialog)
        Sheets.showSafely(context, dialog)
        return dialog
    }
}

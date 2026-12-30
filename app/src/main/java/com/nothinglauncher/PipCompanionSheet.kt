package com.nothinglauncher

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Paint
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.widgets.HabitMatrixWidget
import java.util.Calendar
import java.util.Locale

/**
 * Interactive Pocket Companion Hub for Pip.
 *
 * Gives Pip warm personality and real daily utility:
 * - Pettable Pip with customizable name, finish, flair, size, and Home tap action
 * - Live Today's Tasks checklist synced bidirectionally with Essential Space
 * - Contextual primary smart action (complete next task, log habit, pause/start focus)
 * - Direct habit check-in + 28-day Habit History sheet + Focus presets + Sound + Desk HUD
 */
object PipCompanionSheet {

    private var currentDialog: Dialog? = null

    fun isShowing(): Boolean = currentDialog?.isShowing == true

    fun dismissActive() {
        try {
            if (currentDialog?.isShowing == true) currentDialog?.dismiss()
        } catch (_: Throwable) {
        }
        currentDialog = null
    }

    private tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

    fun moodLabel(mood: MascotView.Mood): String = when (mood) {
        MascotView.Mood.CALM -> "Calm"
        MascotView.Mood.HAPPY -> "Happy"
        MascotView.Mood.CURIOUS -> "Curious"
        MascotView.Mood.FOCUS -> "Focus"
        MascotView.Mood.SLEEPY -> "Sleepy"
        MascotView.Mood.JAMMING -> "Vibing"
        MascotView.Mood.CHARGING -> "Charging"
        MascotView.Mood.GUARDIAN -> "Guarded"
        MascotView.Mood.SMART -> "Smart"
        MascotView.Mood.THINKING -> "Thinking"
        MascotView.Mood.PROUD -> "Proud"
        MascotView.Mood.LOVE -> "Loved"
        MascotView.Mood.DIZZY -> "Dizzy"
        MascotView.Mood.STARTLED -> "Startled"
        MascotView.Mood.HELPING -> "Helpful"
        MascotView.Mood.EXCITED -> "Excited"
    }

    fun resolveContextMood(context: Context): MascotView.Mood {
        val prefs = NothingPrefs.get(context)
        prefs.resolvePinnedMood()?.let { return it }
        val timer = FocusTimerRepository.snapshot(context)
        val media = MediaSessionRepository.state
        val habitDone = HabitMatrixWidget.isDoneToday(prefs)
        val pendingTask = EssentialChecklist.nextPending(prefs.essentialNote) != null
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isLate = prefs.nightDimDots && (hour >= 22 || hour < 6)
        return when {
            timer.running || prefs.focusMode -> MascotView.Mood.FOCUS
            (media.permissionGranted && media.hasSession && media.isPlaying) || FocusSoundEngine.isPlaying() ->
                MascotView.Mood.JAMMING
            pendingTask && hour in 7..21 -> MascotView.Mood.HELPING
            isLate -> MascotView.Mood.SLEEPY
            habitDone -> MascotView.Mood.HAPPY
            else -> MascotView.Mood.CALM
        }
    }

    fun resolveSmartWhisper(context: Context): String {
        val prefs = NothingPrefs.get(context)
        val timer = FocusTimerRepository.snapshot(context)
        val media = MediaSessionRepository.state
        val weather = WeatherRepository.cached(prefs)
        val habitDone = HabitMatrixWidget.isDoneToday(prefs)
        val streak = HabitMatrixWidget.computeStreak(prefs.habitDates)
        val nextTask = EssentialChecklist.nextPending(prefs.essentialNote)
        val habitLabel = HabitMatrixWidget.formattedHabitTitle(prefs)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val savedToday = com.nothinglauncher.mindful.MindfulPauseManager.impulsesSavedToday(prefs)
        val intention = com.nothinglauncher.mindful.MindfulPauseManager.activeIntention(prefs)
        return when {
            timer.running -> context.getString(R.string.nt_companion_focus, timer.display)
            nextTask != null -> "Next task: ${nextTask.text}"
            savedToday > 0 -> "Saved $savedToday distracting tap${if (savedToday == 1) "" else "s"} today!"
            intention.isNotBlank() -> "Focus: $intention"
            !habitDone && streak > 0 ->
                "Keep your ${streak}d $habitLabel streak going!"
            !habitDone ->
                context.getString(R.string.nt_pip_whisper_habit_nudge, habitLabel.lowercase(Locale.getDefault()))
            media.hasSession && media.isPlaying && media.title.isNotBlank() ->
                context.getString(R.string.nt_companion_jamming, media.title)
            habitDone && streak > 0 ->
                "$habitLabel · ${streak}d streak done today"
            weather != null ->
                context.getString(R.string.nt_companion_weather, weather.temperature, weather.condition)
            hour >= 22 || hour < 6 ->
                context.getString(R.string.nt_companion_sleepy)
            else ->
                context.getString(R.string.nt_companion_calm)
        }
    }

    fun show(context: Context) {
        val activity = findActivity(context) ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        dismissActive()

        val prefs = NothingPrefs.get(activity)
        val root = LayoutInflater.from(activity).inflate(R.layout.sheet_pip_companion, null)
        val dialog = Sheets.create(activity, root)
        currentDialog = dialog

        val mascot = root.findViewById<MascotView>(R.id.pipSheetMascot)
        val nameTv = root.findViewById<TextView>(R.id.pipSheetName)
        val moodBadge = root.findViewById<TextView>(R.id.pipSheetMoodBadge)
        val whisperTv = root.findViewById<TextView>(R.id.pipSheetWhisper)
        val primaryBtn = root.findViewById<TextView>(R.id.pipPrimaryAction)
        val checklistAddBtn = root.findViewById<TextView>(R.id.pipChecklistAddBtn)
        val checklistContainer = root.findViewById<LinearLayout>(R.id.pipChecklistContainer)
        val timerBtn = root.findViewById<TextView>(R.id.pipActionTimer)
        val focusModeBtn = root.findViewById<TextView>(R.id.pipActionFocusMode)
        val soundBtn = root.findViewById<TextView>(R.id.pipActionSound)
        val habitBtn = root.findViewById<TextView>(R.id.pipActionHabit)
        val habitHistoryBtn = root.findViewById<TextView>(R.id.pipActionHabitHistory)
        val noteBtn = root.findViewById<TextView>(R.id.pipActionNote)
        val deskBtn = root.findViewById<TextView>(R.id.pipActionDesk)
        val vaultBtn = root.findViewById<TextView>(R.id.pipActionVault)
        val settingsBtn = root.findViewById<TextView>(R.id.pipActionSettings)
        val finishRow = root.findViewById<LinearLayout>(R.id.pipFinishRow)
        val flairRow = root.findViewById<LinearLayout>(R.id.pipFlairRow)
        val tapRow = root.findViewById<LinearLayout>(R.id.pipTapRow)
        val moodRow = root.findViewById<LinearLayout>(R.id.pipMoodRow)
        val tipsRow = root.findViewById<LinearLayout>(R.id.pipTipsRow)

        PipInteractions.register(mascot, PipInteractions.Scope.SHEET)

        val d = activity.resources.displayMetrics.density
        fun dpPx(v: Int): Int = (v * d + 0.5f).toInt()

        var selectedMoodOverride: MascotView.Mood? = prefs.resolvePinnedMood()
        var transientWhisper: String? = null

        fun styleActionPill(tv: TextView, active: Boolean) {
            tv.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            tv.setTextColor(
                activity.getColor(if (active) R.color.pill_active_text else R.color.text_primary)
            )
        }

        lateinit var bind: () -> Unit

        fun renderChecklist() {
            checklistContainer.removeAllViews()
            val entries = EssentialChecklist.entries(prefs.essentialNote)
            if (entries.isEmpty()) {
                val emptyTv = TextView(activity).apply {
                    text = activity.getString(R.string.nt_pip_checklist_empty)
                    textSize = 12f
                    setTextColor(activity.getColor(R.color.text_tertiary))
                    setPadding(dpPx(2), dpPx(4), dpPx(2), dpPx(4))
                }
                checklistContainer.addView(emptyTv)
                return
            }

            entries.take(5).forEachIndexed { idx, entry ->
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    setBackgroundResource(R.drawable.bg_pill_outline)
                    setPadding(dpPx(10), dpPx(7), dpPx(10), dpPx(7))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) topMargin = dpPx(6)
                    }
                    Tactile.press(this, 0.98f)
                    setOnClickListener {
                        Tactile.confirm(it)
                        val updated = EssentialChecklist.toggleLine(prefs.essentialNote, entry.lineIndex)
                        prefs.essentialNote = updated
                        val nowDone = !entry.checked
                        if (nowDone) {
                            mascot.reactCelebrate()
                            PipInteractions.notifyCelebrate()
                            transientWhisper = "Checked off “${entry.text}”!"
                        } else {
                            mascot.reactNod()
                            transientWhisper = null
                        }
                        prefs.recordPipInteraction()
                        bind()
                    }
                }
                val box = TextView(activity).apply {
                    text = if (entry.checked) "✓" else "○"
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(
                        if (entry.checked) AccentTheme.accentColor(activity)
                        else activity.getColor(R.color.text_secondary)
                    )
                    layoutParams = LinearLayout.LayoutParams(dpPx(22), dpPx(22)).apply {
                        marginEnd = dpPx(8)
                    }
                }
                val label = TextView(activity).apply {
                    text = entry.text
                    textSize = 12.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(
                        activity.getColor(if (entry.checked) R.color.text_tertiary else R.color.text_primary)
                    )
                    paintFlags = if (entry.checked) {
                        paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                    } else {
                        paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                    }
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                row.addView(box)
                row.addView(label)
                checklistContainer.addView(row)
            }
        }

        fun renderStyleChips() {
            // Finishes
            finishRow.removeAllViews()
            val finishes = listOf(
                com.nothinglauncher.core.design.PipFinish.STEEL to R.string.nt_pip_finish_steel,
                com.nothinglauncher.core.design.PipFinish.CERAMIC to R.string.nt_pip_finish_ceramic,
                com.nothinglauncher.core.design.PipFinish.SAGE to R.string.nt_pip_finish_sage,
                com.nothinglauncher.core.design.PipFinish.COPPER to R.string.nt_pip_finish_copper,
                com.nothinglauncher.core.design.PipFinish.OBSIDIAN to R.string.nt_pip_finish_obsidian
            )
            finishes.forEachIndexed { idx, (fin, labelRes) ->
                val active = prefs.pipFinish == fin
                val chip = TextView(activity).apply {
                    setText(labelRes)
                    textSize = 11f
                    setPadding(dpPx(10), dpPx(5), dpPx(10), dpPx(5))
                    setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                    setTextColor(activity.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { if (idx > 0) marginStart = dpPx(6) }
                    setOnClickListener {
                        Tactile.tick(it)
                        prefs.pipFinish = fin
                        mascot.syncFromPrefs(activity)
                        mascot.reactTap()
                        bind()
                    }
                }
                finishRow.addView(chip)
            }

            // Flairs + Sizes combined cleanly on flairRow
            flairRow.removeAllViews()
            val flairs = listOf(
                com.nothinglauncher.core.design.PipFlair.SPROUT to R.string.nt_pip_flair_sprout,
                com.nothinglauncher.core.design.PipFlair.STAR to R.string.nt_pip_flair_star,
                com.nothinglauncher.core.design.PipFlair.HALO to R.string.nt_pip_flair_halo,
                com.nothinglauncher.core.design.PipFlair.BEACON to R.string.nt_pip_flair_beacon
            )
            flairs.forEachIndexed { idx, (flair, labelRes) ->
                val active = prefs.pipFlair == flair
                val chip = TextView(activity).apply {
                    setText(labelRes)
                    textSize = 11f
                    setPadding(dpPx(10), dpPx(5), dpPx(10), dpPx(5))
                    setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                    setTextColor(activity.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { if (idx > 0) marginStart = dpPx(6) }
                    setOnClickListener {
                        Tactile.tick(it)
                        prefs.pipFlair = flair
                        mascot.syncFromPrefs(activity)
                        mascot.reactBeaconFlare()
                        bind()
                    }
                }
                flairRow.addView(chip)
            }

            // Tap behavior + stage size chips
            tapRow.removeAllViews()
            val tapModes = listOf(
                NothingPrefs.PipTapAction.WHISPER to R.string.nt_pip_tap_whisper,
                NothingPrefs.PipTapAction.HUB to R.string.nt_pip_tap_hub,
                NothingPrefs.PipTapAction.FOCUS to R.string.nt_pip_tap_focus,
                NothingPrefs.PipTapAction.CHECKLIST to R.string.nt_pip_tap_checklist,
                NothingPrefs.PipTapAction.HABIT to R.string.nt_pip_tap_habit
            )
            tapModes.forEachIndexed { idx, (action, labelRes) ->
                val active = prefs.pipTapAction == action
                val chip = TextView(activity).apply {
                    setText(labelRes)
                    textSize = 11f
                    setPadding(dpPx(10), dpPx(5), dpPx(10), dpPx(5))
                    setBackgroundResource(if (active) R.drawable.bg_pill_white else R.drawable.bg_pill_outline)
                    setTextColor(activity.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { if (idx > 0) marginStart = dpPx(6) }
                    setOnClickListener {
                        Tactile.tick(it)
                        prefs.pipTapAction = action
                        mascot.reactNod()
                        bind()
                    }
                }
                tapRow.addView(chip)
            }
            val sizes = listOf(
                NothingPrefs.PipStageSize.COMPACT to R.string.nt_pip_preset_compact,
                NothingPrefs.PipStageSize.STANDARD to R.string.nt_pip_preset_standard,
                NothingPrefs.PipStageSize.HERO to R.string.nt_pip_preset_hero
            )
            sizes.forEach { (sz, labelRes) ->
                val active = prefs.pipStageSize == sz
                val chip = TextView(activity).apply {
                    setText(labelRes)
                    textSize = 11f
                    setPadding(dpPx(10), dpPx(5), dpPx(10), dpPx(5))
                    setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                    setTextColor(activity.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dpPx(6) }
                    setOnClickListener {
                        Tactile.tick(it)
                        prefs.pipStageSize = sz
                        mascot.reactTap()
                        bind()
                    }
                }
                tapRow.addView(chip)
            }
        }

        bind = {
            mascot.syncFromPrefs(activity)
            nameTv.text = prefs.pipName
            val effMood = selectedMoodOverride ?: resolveContextMood(activity)
            mascot.mood = effMood
            moodBadge.text = "${moodLabel(effMood)} · ${com.nothinglauncher.mindful.FocusModes.effectiveLabel(activity, prefs)}"
            moodBadge.setTextColor(AccentTheme.accentColor(activity))
            moodBadge.setOnClickListener {
                Tactile.tick(it)
                com.nothinglauncher.mindful.MindfulPauseManager.showModeSheet(activity) { bind() }
            }
            whisperTv.text = transientWhisper ?: resolveSmartWhisper(activity)

            val timer = FocusTimerRepository.snapshot(activity)
            timerBtn.text = if (timer.running) {
                activity.getString(R.string.nt_pip_action_focus_pause, timer.display)
            } else {
                activity.getString(R.string.nt_pip_action_focus_start)
            }
            styleActionPill(timerBtn, timer.running)

            val focusOn = prefs.focusMode
            focusModeBtn.setText(if (focusOn) R.string.nt_pip_action_quiet_on else R.string.nt_pip_action_quiet_off)
            styleActionPill(focusModeBtn, focusOn)

            val soundProfile = FocusSoundEngine.current
            soundBtn.text = if (soundProfile == FocusSoundEngine.Profile.OFF) {
                activity.getString(R.string.nt_sound_off)
            } else {
                activity.getString(R.string.nt_pip_action_sound, activity.getString(soundProfile.labelRes))
            }
            styleActionPill(soundBtn, soundProfile != FocusSoundEngine.Profile.OFF)

            val habitDone = HabitMatrixWidget.isDoneToday(prefs)
            val streak = HabitMatrixWidget.computeStreak(prefs.habitDates)
            val habitTitle = HabitMatrixWidget.formattedHabitTitle(prefs)
            habitBtn.text = if (habitDone) {
                "✓ $habitTitle · ${streak.coerceAtLeast(1)}d"
            } else {
                "+ Log $habitTitle"
            }
            styleActionPill(habitBtn, habitDone)

            val hasNote = prefs.essentialNote.isNotBlank()
            noteBtn.text = if (hasNote) {
                prefs.essentialNote.lineSequence().firstOrNull()?.take(14)?.ifBlank { null }
                    ?: activity.getString(R.string.nt_pip_action_note)
            } else {
                activity.getString(R.string.nt_pip_action_note)
            }
            styleActionPill(noteBtn, hasNote)

            // Contextual primary smart CTA button right in hero card
            val nextTask = EssentialChecklist.nextPending(prefs.essentialNote)
            when {
                timer.running -> {
                    primaryBtn.text = activity.getString(R.string.nt_pip_action_focus_pause, timer.display)
                    primaryBtn.setOnClickListener {
                        Tactile.confirm(it)
                        FocusTimerRepository.toggleStartPause(activity)
                        mascot.reactWink()
                        bind()
                    }
                }
                nextTask != null -> {
                    primaryBtn.text = "✓ Done: ${nextTask.text.take(18)}"
                    primaryBtn.setOnClickListener {
                        Tactile.confirm(it)
                        prefs.essentialNote = EssentialChecklist.toggleLine(prefs.essentialNote, nextTask.lineIndex)
                        mascot.reactCelebrate()
                        PipInteractions.notifyCelebrate()
                        transientWhisper = "Nice! Finished “${nextTask.text}”"
                        bind()
                    }
                }
                !habitDone -> {
                    primaryBtn.text = "+ Log $habitTitle"
                    primaryBtn.setOnClickListener {
                        Tactile.confirm(it)
                        HabitMatrixWidget.toggleToday(prefs)
                        mascot.reactCelebrate()
                        PipInteractions.notifyCelebrate()
                        transientWhisper = null
                        bind()
                    }
                }
                else -> {
                    primaryBtn.text = activity.getString(R.string.nt_pip_action_focus_start)
                    primaryBtn.setOnClickListener {
                        Tactile.confirm(it)
                        if (FocusTimerRepository.snapshot(activity).finished) {
                            FocusTimerRepository.setPresetMinutes(activity, 25)
                        }
                        FocusTimerRepository.toggleStartPause(activity)
                        mascot.reactNod()
                        bind()
                    }
                }
            }

            renderChecklist()
            renderStyleChips()
        }

        nameTv.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                activity,
                activity.getString(R.string.nt_pip_rename_title),
                activity.getString(R.string.nt_pip_rename_hint),
                prefs.pipName,
                maxLength = 16
            ) { updated ->
                prefs.pipName = updated
                mascot.reactGreetWave()
                bind()
            }
        }

        checklistAddBtn.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                activity,
                activity.getString(R.string.nt_pip_checklist_title),
                activity.getString(R.string.nt_pip_checklist_hint),
                "",
                maxLength = 60
            ) { item ->
                if (item.isNotBlank()) {
                    prefs.essentialNote = EssentialChecklist.appendTask(prefs.essentialNote, item)
                    mascot.reactHelping()
                    transientWhisper = "Added “${item.trim()}” to Today"
                    bind()
                }
            }
        }

        mascot.onMascotReaction = { reaction ->
            transientWhisper = when (reaction) {
                MascotView.Reaction.PET_BLISS -> activity.getString(R.string.nt_pip_whisper_pet)
                MascotView.Reaction.FLING_DIZZY -> activity.getString(R.string.nt_pip_whisper_dizzy)
                MascotView.Reaction.DOUBLE_TAP_LOVE -> activity.getString(R.string.nt_pip_whisper_love)
                MascotView.Reaction.SMART_AHA -> activity.getString(R.string.nt_pip_whisper_smart)
                else -> null
            }
            whisperTv.text = transientWhisper ?: resolveSmartWhisper(activity)
        }
        mascot.onMascotTap = {
            transientWhisper = null
            prefs.recordPipInteraction()
            bind()
        }

        Tactile.press(timerBtn, 0.96f)
        timerBtn.setOnClickListener {
            Tactile.confirm(it)
            if (!FocusTimerRepository.snapshot(activity).running && FocusTimerRepository.snapshot(activity).finished) {
                FocusTimerRepository.setPresetMinutes(activity, 25)
            }
            FocusTimerRepository.toggleStartPause(activity)
            val running = FocusTimerRepository.snapshot(activity).running
            if (running) {
                mascot.reactNod()
                PipInteractions.notifyNod()
            } else {
                mascot.reactWink()
            }
            transientWhisper = null
            bind()
        }

        Tactile.press(focusModeBtn, 0.96f)
        focusModeBtn.setOnClickListener {
            Tactile.confirm(it)
            prefs.focusMode = !prefs.focusMode
            AccentTheme.notifyThemeChanged()
            (activity as? NothingLauncher)?.refreshBackdropPublic()
            mascot.reactNod()
            PipInteractions.notifyNod()
            transientWhisper = null
            bind()
        }

        Tactile.press(soundBtn, 0.96f)
        soundBtn.setOnClickListener {
            Tactile.confirm(it)
            val next = FocusSoundEngine.cycle()
            if (next != FocusSoundEngine.Profile.OFF) {
                prefs.soundscapePreset = next.ordinal
            }
            if (next != FocusSoundEngine.Profile.OFF) mascot.reactTap() else mascot.reactNod()
            transientWhisper = null
            bind()
        }

        Tactile.press(habitBtn, 0.96f)
        habitBtn.setOnClickListener {
            Tactile.confirm(it)
            val doneNow = HabitMatrixWidget.toggleToday(prefs)
            if (doneNow) {
                mascot.reactCelebrate()
                PipInteractions.notifyCelebrate()
            } else {
                mascot.reactNod()
            }
            transientWhisper = null
            bind()
        }

        Tactile.press(habitHistoryBtn, 0.96f)
        habitHistoryBtn.setOnClickListener {
            Tactile.tick(it)
            HabitMatrixWidget.showHistorySheet(activity) { bind() }
        }

        Tactile.press(noteBtn, 0.96f)
        noteBtn.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                activity,
                activity.getString(R.string.essential_note_title),
                activity.getString(R.string.quick_note_hint),
                prefs.essentialNote,
                maxLength = 320
            ) { updated ->
                prefs.essentialNote = updated
                mascot.reactNod()
                bind()
            }
        }

        Tactile.press(deskBtn, 0.96f)
        deskBtn.setOnClickListener {
            Tactile.confirm(it)
            dialog.dismiss()
            DeskHudActivity.launch(activity)
        }

        Tactile.press(vaultBtn, 0.96f)
        vaultBtn.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            HiddenVaultSheet.openWithAuth(activity) {
                (activity as? NothingLauncher)?.refreshHiddenApps()
            }
        }

        Tactile.press(settingsBtn, 0.96f)
        settingsBtn.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            Intents.start(activity, Intent(activity, NothingSettingsActivity::class.java))
        }

        // Expressions preview strip (includes Helpful & Excited!)
        val moodChoices: List<Pair<MascotView.Mood?, String>> = listOf(
            null to "Auto",
            MascotView.Mood.HAPPY to "Happy",
            MascotView.Mood.HELPING to "Helpful",
            MascotView.Mood.EXCITED to "Excited",
            MascotView.Mood.CURIOUS to "Curious",
            MascotView.Mood.SMART to "Smart",
            MascotView.Mood.FOCUS to "Focus",
            MascotView.Mood.JAMMING to "Vibing",
            MascotView.Mood.PROUD to "Proud",
            MascotView.Mood.LOVE to "Loved",
            MascotView.Mood.SLEEPY to "Sleepy"
        )
        val moodButtons = ArrayList<TextView>(moodChoices.size)
        fun syncMoodPills() {
            moodChoices.forEachIndexed { idx, (choiceMood, _) ->
                val active = selectedMoodOverride == choiceMood
                val pill = moodButtons[idx]
                pill.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                pill.setTextColor(activity.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
            }
        }
        moodChoices.forEachIndexed { idx, (choiceMood, label) ->
            val pill = TextView(activity).apply {
                text = label
                textSize = 11.5f
                setPadding(dpPx(12), dpPx(6), dpPx(12), dpPx(6))
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.95f)
                setOnClickListener {
                    Tactile.tick(it)
                    selectedMoodOverride = choiceMood
                    prefs.pipPinnedMood = choiceMood?.name ?: ""
                    transientWhisper = null
                    mascot.reactNod()
                    syncMoodPills()
                    bind()
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx > 0) marginStart = dpPx(6)
            }
            moodButtons += pill
            moodRow.addView(pill, lp)
        }
        syncMoodPills()

        // Command Search Tips strip
        val tips = listOf("mode work", "pause", "eco", "log", "pip dance", "=18% of 240", "timer 15m")
        tips.forEachIndexed { idx, cmd ->
            val chip = TextView(activity).apply {
                text = cmd
                textSize = 11.5f
                setTextColor(activity.getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.bg_pill_outline)
                setPadding(dpPx(12), dpPx(6), dpPx(12), dpPx(6))
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.95f)
                setOnClickListener {
                    Tactile.confirm(it)
                    val launcher = activity as? Launcher
                    if (launcher != null) {
                        dialog.dismiss()
                        launcher.stateManager.goToState(LauncherState.ALL_APPS, true)
                        launcher.appsView?.postDelayed({
                            if (activity.isFinishing || activity.isDestroyed) return@postDelayed
                            val edit = launcher.appsView?.searchUiManager?.editText ?: return@postDelayed
                            if (!edit.isAttachedToWindow) return@postDelayed
                            edit.setText(cmd)
                            edit.setSelection(cmd.length)
                            edit.requestFocus()
                            edit.showKeyboard()
                        }, 80L)
                    } else {
                        try {
                            val cm = activity.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("Pip Command", cmd))
                            Toast.makeText(activity, activity.getString(R.string.nt_pip_tip_copied, cmd), Toast.LENGTH_SHORT).show()
                        } catch (_: Throwable) {}
                        mascot.reactBeaconFlare()
                    }
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx > 0) marginStart = dpPx(6)
            }
            tipsRow.addView(chip, lp)
        }

        val timerListener: () -> Unit = { if (dialog.isShowing) root.post { if (dialog.isShowing) bind() } }
        val soundListener: (FocusSoundEngine.Profile) -> Unit = { if (dialog.isShowing) root.post { if (dialog.isShowing) bind() } }
        val stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
            com.nothinglauncher.core.LauncherStateStore.Topic.PIP,
            com.nothinglauncher.core.LauncherStateStore.Topic.HABITS,
            com.nothinglauncher.core.LauncherStateStore.Topic.NOTE,
            com.nothinglauncher.core.LauncherStateStore.Topic.TIMER,
            com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
            com.nothinglauncher.core.LauncherStateStore.Topic.MINDFUL,
            com.nothinglauncher.core.LauncherStateStore.Topic.ECO,
            com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
            com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
            com.nothinglauncher.core.LauncherStateStore.Topic.ICONS
        ) {
            if (dialog.isShowing) root.post { if (dialog.isShowing) bind() }
        }

        FocusTimerRepository.addListener(timerListener)
        FocusSoundEngine.addListener(soundListener)
        DayRolloverWatcher.attach(root) { if (dialog.isShowing) bind() }
        dialog.setOnDismissListener {
            PipInteractions.unregister(mascot)
            FocusTimerRepository.removeListener(timerListener)
            FocusSoundEngine.removeListener(soundListener)
            stateSub.unsubscribe()
            if (currentDialog === dialog) currentDialog = null
        }

        bind()
        Sheets.showSafely(activity, dialog)
    }
}

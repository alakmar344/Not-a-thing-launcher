package com.nothinglauncher

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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

/**
 * Interactive Pocket Companion Hub for Pip.
 *
 * Gives Pip direct utility across the launcher: tap/pet/fling Pip, preview expressions,
 * trigger 1-tap Focus Timer, Quiet Focus, Soundscapes, Habit check-ins, Quick Notes,
 * Desk HUD, Vault, and launch prefilled Command Search shortcuts.
 */
object PipCompanionSheet {

    private var currentDialog: Dialog? = null

    fun isShowing(): Boolean = currentDialog?.isShowing == true

    fun dismissActive() {
        currentDialog?.dismiss()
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
    }

    fun resolveContextMood(context: Context): MascotView.Mood {
        val prefs = NothingPrefs.get(context)
        val timer = FocusTimerRepository.snapshot(context)
        val media = MediaSessionRepository.state
        val habitDone = HabitMatrixWidget.isDoneToday(prefs)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isLate = prefs.nightDimDots && (hour >= 22 || hour < 6)
        return when {
            timer.running || prefs.focusMode -> MascotView.Mood.FOCUS
            (media.permissionGranted && media.hasSession && media.isPlaying) || FocusSoundEngine.isPlaying() ->
                MascotView.Mood.JAMMING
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
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            timer.running -> context.getString(R.string.nt_companion_focus, timer.display)
            media.hasSession && media.isPlaying && media.title.isNotBlank() ->
                context.getString(R.string.nt_companion_jamming, media.title)
            !habitDone && streak > 0 ->
                context.getString(R.string.nt_pip_whisper_habit_nudge, prefs.habitTitle.lowercase())
            habitDone && streak > 0 ->
                context.getString(R.string.nt_companion_habit_done, streak)
            weather != null ->
                context.getString(R.string.nt_companion_weather, weather.temperature, weather.condition)
            hour >= 22 || hour < 6 ->
                context.getString(R.string.nt_companion_sleepy)
            else -> context.getString(R.string.nt_pip_whisper_smart)
        }
    }

    fun show(context: Context) {
        val activity = findActivity(context)
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            DeskHudActivity.launch(context)
            return
        }
        dismissActive()

        val prefs = NothingPrefs.get(activity)
        val root = LayoutInflater.from(activity).inflate(R.layout.sheet_pip_companion, null)
        val dialog = Sheets.create(activity, root)
        currentDialog = dialog

        val mascot = root.findViewById<MascotView>(R.id.pipSheetMascot)
        mascot.groundedShadow = true
        val moodBadge = root.findViewById<TextView>(R.id.pipSheetMoodBadge)
        val whisperTv = root.findViewById<TextView>(R.id.pipSheetWhisper)
        val timerBtn = root.findViewById<TextView>(R.id.pipActionTimer)
        val focusModeBtn = root.findViewById<TextView>(R.id.pipActionFocusMode)
        val soundBtn = root.findViewById<TextView>(R.id.pipActionSound)
        val habitBtn = root.findViewById<TextView>(R.id.pipActionHabit)
        val noteBtn = root.findViewById<TextView>(R.id.pipActionNote)
        val deskBtn = root.findViewById<TextView>(R.id.pipActionDesk)
        val vaultBtn = root.findViewById<TextView>(R.id.pipActionVault)
        val settingsBtn = root.findViewById<TextView>(R.id.pipActionSettings)
        val moodRow = root.findViewById<LinearLayout>(R.id.pipMoodRow)
        val tipsRow = root.findViewById<LinearLayout>(R.id.pipTipsRow)

        var selectedMoodOverride: MascotView.Mood? = null
        var transientWhisper: String? = null

        fun styleActionPill(tv: TextView, active: Boolean) {
            tv.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            tv.setTextColor(activity.getColor(if (active) R.color.pill_active_text else R.color.text_primary))
        }

        fun bind() {
            val activeMood = selectedMoodOverride ?: resolveContextMood(activity)
            mascot.syncFromPrefs(activity)
            mascot.mood = activeMood
            moodBadge.text = moodLabel(activeMood)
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
            soundBtn.text = activity.getString(R.string.nt_pip_action_sound, activity.getString(soundProfile.labelRes))
            styleActionPill(soundBtn, soundProfile != FocusSoundEngine.Profile.OFF)

            val habitDone = HabitMatrixWidget.isDoneToday(prefs)
            val streak = HabitMatrixWidget.computeStreak(prefs.habitDates)
            habitBtn.text = if (habitDone) {
                activity.getString(R.string.nt_pip_action_habit_done, streak.coerceAtLeast(1))
            } else {
                activity.getString(R.string.nt_pip_action_habit_log)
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

        Tactile.press(noteBtn, 0.96f)
        noteBtn.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                activity,
                activity.getString(R.string.essential_note_title),
                activity.getString(R.string.quick_note_hint),
                prefs.essentialNote,
                maxLength = 180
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

        // Build expressions preview strip
        val d = activity.resources.displayMetrics.density
        val moodChoices: List<Pair<MascotView.Mood?, String>> = listOf(
            null to "Auto",
            MascotView.Mood.HAPPY to "Happy",
            MascotView.Mood.CURIOUS to "Curious",
            MascotView.Mood.SMART to "Smart",
            MascotView.Mood.FOCUS to "Focus",
            MascotView.Mood.JAMMING to "Vibing",
            MascotView.Mood.PROUD to "Proud",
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
                setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.95f)
                setOnClickListener {
                    Tactile.tick(it)
                    selectedMoodOverride = choiceMood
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
                if (idx > 0) marginStart = (6 * d).toInt()
            }
            moodButtons += pill
            moodRow.addView(pill, lp)
        }
        syncMoodPills()

        // Build Command Search Tips strip
        val tips = listOf("pip dance", "pip flip", "=18% of 240", "25c to f", "timer 15m", "dice", "uuid")
        tips.forEachIndexed { idx, cmd ->
            val chip = TextView(activity).apply {
                text = cmd
                textSize = 11.5f
                setTextColor(activity.getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.bg_pill_outline)
                setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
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
                            val edit = launcher.appsView?.searchUiManager?.editText ?: return@postDelayed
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
                if (idx > 0) marginStart = (6 * d).toInt()
            }
            tipsRow.addView(chip, lp)
        }

        val timerListener: () -> Unit = { if (dialog.isShowing) root.post { bind() } }
        val soundListener: (FocusSoundEngine.Profile) -> Unit = { if (dialog.isShowing) root.post { bind() } }
        val themeListener: () -> Unit = { if (dialog.isShowing) root.post { bind() } }

        FocusTimerRepository.addListener(timerListener)
        FocusSoundEngine.addListener(soundListener)
        AccentTheme.addThemeListener(themeListener)
        dialog.setOnDismissListener {
            FocusTimerRepository.removeListener(timerListener)
            FocusSoundEngine.removeListener(soundListener)
            AccentTheme.removeThemeListener(themeListener)
            if (currentDialog === dialog) currentDialog = null
        }

        bind()
        Sheets.showSafely(activity, dialog)
    }
}

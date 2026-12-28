package com.nothinglauncher.search

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.Intents
import com.nothinglauncher.LauncherEntryActivity
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.widgets.HabitMatrixWidget
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * 100% offline Command Bar engine + fuzzy/acronym app matcher.
 * Evaluates math & percentages, unit/temperature conversions, timezone lookups,
 * device quick toggles, optional contacts, and clean web search actions.
 */
object CommandEngine {

    enum class Kind { ANSWER, ACTION, CONTACT, WEB }

    data class CommandResult(
        val kind: Kind,
        val badge: String,
        val title: String,
        val subtitle: String,
        val copyValue: String? = null,
        val previewColor: Int? = null,
        val action: (Context) -> Unit
    )

    private val NUM_FMT_TL = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.####")
    }

    private fun fmtNum(v: Double): String = NUM_FMT_TL.get()!!.format(if (v == 0.0) 0.0 else v)

    fun evaluate(context: Context, rawQuery: String): List<CommandResult> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<CommandResult>(4)

        evalMath(q)?.let { ans ->
            out += CommandResult(
                kind = Kind.ANSWER,
                badge = "CALC",
                title = ans,
                subtitle = "Tap to copy result",
                copyValue = ans
            ) { ctx -> copyToClipboard(ctx, ans) }
        }

        evalConversion(q)?.let { (res, detail) ->
            out += CommandResult(
                kind = Kind.ANSWER,
                badge = "UNIT",
                title = res,
                subtitle = "$detail · Tap to copy",
                copyValue = res
            ) { ctx -> copyToClipboard(ctx, res) }
        }

        evalTimezone(q)?.let { (timeText, zoneDetail) ->
            out += CommandResult(
                kind = Kind.ANSWER,
                badge = "TIME",
                title = timeText,
                subtitle = zoneDetail
            ) { ctx -> copyToClipboard(ctx, timeText) }
        }

        evalColor(q)?.let { (title, sub, copy) ->
            out += CommandResult(
                kind = Kind.ANSWER,
                badge = "HEX",
                title = title,
                subtitle = sub,
                copyValue = copy,
                previewColor = evalColorInt(q)
            ) { ctx -> copyToClipboard(ctx, copy) }
        }

        evalUtility(q)?.let { (badge, title, sub, copy) ->
            out += CommandResult(
                kind = Kind.ANSWER,
                badge = badge,
                title = title,
                subtitle = sub,
                copyValue = copy
            ) { ctx -> copyToClipboard(ctx, copy, sensitive = (badge == "KEY")) }
        }

        evalQuickAction(context, q)?.let { out += it }
        evalContacts(context, q, out)

        if (q.length >= 2) {
            out += CommandResult(
                kind = Kind.WEB,
                badge = "WEB",
                title = "Search web for \"$q\"",
                subtitle = "Open in default browser"
            ) { ctx ->
                val url = "https://duckduckgo.com/?q=" + Uri.encode(q)
                Intents.start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
        return out
    }

    private fun copyToClipboard(context: Context, text: String, sensitive: Boolean = false) {
        try {
            val cm = context.getSystemService(ClipboardManager::class.java)
            val clip = ClipData.newPlainText("Launcher Command", text)
            if (sensitive && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = android.os.PersistableBundle().apply {
                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
            cm?.setPrimaryClip(clip)
            val toastText = if (sensitive) {
                context.getString(R.string.nt_password_copied)
            } else {
                context.getString(R.string.copied_fmt, text)
            }
            Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {}
    }

    private fun evalQuickAction(context: Context, q: String): CommandResult? {
        val low = q.lowercase(Locale.US)
        val timerMatch = TIMER_CMD_RE.matchEntire(low)
        if (timerMatch != null) {
            val mins = timerMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 180) ?: 25
            return CommandResult(
                Kind.ACTION, "TIMER",
                "Start ${mins}m Focus Timer",
                "Syncs across Home widget & Dock Space"
            ) { ctx ->
                val p = NothingPrefs.get(ctx)
                p.timerStopwatchMode = false
                FocusTimerRepository.setPresetMinutes(ctx, mins)
                FocusTimerRepository.toggleStartPause(ctx)
                Toast.makeText(ctx, "${mins}m Focus Timer started", Toast.LENGTH_SHORT).show()
            }
        }
        if (low.startsWith("note ") && q.length > 5) {
            val noteBody = q.substring(5).trim().take(2000)
            if (noteBody.isNotEmpty()) {
                return CommandResult(
                    Kind.ACTION, "NOTE",
                    "Save to Focus Note",
                    noteBody
                ) { ctx ->
                    NothingPrefs.get(ctx).essentialNote = noteBody
                    Toast.makeText(ctx, "Saved to Focus Note", Toast.LENGTH_SHORT).show()
                }
            }
        }
        if (low.startsWith("preset ")) {
            val target = low.removePrefix("preset ").trim()
            val preset = when {
                target.startsWith("tele") -> SetupBackupManager.Preset.TELEMETRY
                target.startsWith("mono") -> SetupBackupManager.Preset.MONOLITH
                target.startsWith("comm") -> SetupBackupManager.Preset.COMMAND
                target.startsWith("stud") -> SetupBackupManager.Preset.STUDIO
                else -> null
            }
            if (preset != null) {
                return CommandResult(
                    Kind.ACTION, "PRESET",
                    "Apply ${context.getString(preset.titleRes)}",
                    context.getString(preset.subtitleRes)
                ) { ctx ->
                    SetupBackupManager.applyPreset(ctx, preset)
                    Toast.makeText(ctx, "${ctx.getString(preset.titleRes)} applied", Toast.LENGTH_SHORT).show()
                }
            }
        }
        return when {
            low == "desk" || low == "standby" || low == "hud" || low == "desk hud" -> CommandResult(
                Kind.ACTION, "HUD",
                "Open Matrix Desk HUD",
                "Full-screen StandBy clock, weather & focus cockpit"
            ) { DeskHudActivity.launch(it) }
            low == "stopwatch" || low == "sw" -> CommandResult(
                Kind.ACTION, "TIMER",
                "Start Stopwatch",
                "Counts up in Focus Timer & Dock Space"
            ) { ctx ->
                val p = NothingPrefs.get(ctx)
                p.timerStopwatchMode = true
                FocusTimerRepository.reset(ctx)
                FocusTimerRepository.toggleStartPause(ctx)
                Toast.makeText(ctx, "Stopwatch started", Toast.LENGTH_SHORT).show()
            }
            low == "pause timer" || low == "stop timer" -> CommandResult(
                Kind.ACTION, "TIMER",
                "Pause Focus Timer",
                "Keeps remaining focus progress"
            ) { ctx ->
                if (NothingPrefs.get(ctx).timerRunning) FocusTimerRepository.toggleStartPause(ctx)
            }
            low == "reset timer" -> CommandResult(
                Kind.ACTION, "TIMER",
                "Reset Focus Timer",
                "Resets countdown/stopwatch"
            ) { FocusTimerRepository.reset(it) }
            low == "pip dance" || low == "pip vibe" -> CommandResult(
                Kind.ACTION, "PIP",
                "Make Pip Dance",
                "Musical antenna jam & hops"
            ) { PipInteractions.notifyDance() }
            low == "pip flip" || low == "pip spin" -> CommandResult(
                Kind.ACTION, "PIP",
                "Make Pip Do a Flip",
                "360° spring aerial"
            ) { PipInteractions.notifyFlip() }
            low == "pip ping" || low == "pip beacon" -> CommandResult(
                Kind.ACTION, "PIP",
                "Ping Pip Beacon",
                "Radar pulse & telemetry check"
            ) { PipInteractions.notifyAntennaPoke() }
            low == "pip reset" -> CommandResult(
                Kind.ACTION, "PIP",
                "Reset Pip to Dock",
                "Returns Pip cleanly to the Dock horizon"
            ) { ctx ->
                NothingPrefs.get(ctx).resetPipPerch()
                PipInteractions.notifyTapHappy()
            }
            low == "pip" || low == "mascot" || low == "companion" || low == "ask pip" -> CommandResult(
                Kind.ACTION, "PIP",
                "Open Pip Companion",
                PipCompanionSheet.resolveSmartWhisper(context)
            ) { ctx -> PipCompanionSheet.show(ctx) }
            low == "torch" || low == "flashlight" || low == "flash" -> CommandResult(
                Kind.ACTION, "CMD",
                if (HardwareControlRepository.torchOn) "Turn Flashlight Off" else "Turn Flashlight On",
                "Hardware torch toggle"
            ) {
                HardwareControlRepository.toggleTorch(it)
                if (HardwareControlRepository.torchOn) PipInteractions.notifyBeaconFlare() else PipInteractions.notifyNod()
            }
            low == "focus" || low == "focus mode" -> CommandResult(
                Kind.ACTION, "CMD",
                if (NothingPrefs.get(context).focusMode) "Exit Focus Mode" else "Enter Focus Mode",
                "Monochrome low-distraction home"
            ) {
                val p = NothingPrefs.get(it)
                p.focusMode = !p.focusMode
                PipInteractions.notifyNod()
                Toast.makeText(
                    it,
                    if (p.focusMode) "Focus Mode active" else "Focus Mode off",
                    Toast.LENGTH_SHORT
                ).show()
            }
            low == "mode" || low == "modes" -> CommandResult(
                Kind.ACTION, "MODE",
                "Living Mode: ${com.nothinglauncher.mindful.FocusModes.effectiveLabel(context)}",
                "Tap to switch Auto / Work / Zen / Night"
            ) { ctx -> com.nothinglauncher.mindful.MindfulPauseManager.showModeSheet(ctx) }
            low.startsWith("mode ") -> {
                val target = low.removePrefix("mode ").trim()
                val resolved = when {
                    target.startsWith("aut") -> com.nothinglauncher.mindful.FocusModes.HomeMode.AUTO
                    target.startsWith("std") || target.startsWith("sta") || target.startsWith("day") ->
                        com.nothinglauncher.mindful.FocusModes.HomeMode.STANDARD
                    target.startsWith("wor") || target.startsWith("deep") ->
                        com.nothinglauncher.mindful.FocusModes.HomeMode.DEEP_WORK
                    target.startsWith("zen") || target.startsWith("min") ->
                        com.nothinglauncher.mindful.FocusModes.HomeMode.ZEN
                    target.startsWith("nig") || target.startsWith("sle") ->
                        com.nothinglauncher.mindful.FocusModes.HomeMode.NIGHT
                    else -> null
                }
                resolved?.let { m ->
                    CommandResult(
                        Kind.ACTION, "MODE",
                        "Switch to ${context.getString(m.labelRes)}",
                        "Adapts dimming, labels, whispers & mindful pause"
                    ) { ctx ->
                        com.nothinglauncher.mindful.FocusModes.applyMode(ctx, m)
                        Toast.makeText(ctx, ctx.getString(m.labelRes), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            low.startsWith("intent ") && q.length > 7 -> {
                val body = q.substring(7).trim()
                CommandResult(
                    Kind.ACTION, "INTENT",
                    "Set today’s intention",
                    body
                ) { ctx ->
                    com.nothinglauncher.mindful.MindfulPauseManager.setDailyIntention(NothingPrefs.get(ctx), body)
                    AccentTheme.notifyThemeChanged()
                    Toast.makeText(ctx, "Intention set", Toast.LENGTH_SHORT).show()
                }
            }
            low == "pause" || low == "mindful" || low == "detox" -> {
                val p = NothingPrefs.get(context)
                val saved = com.nothinglauncher.mindful.MindfulPauseManager.impulsesSavedToday(p)
                CommandResult(
                    Kind.ACTION, "PAUSE",
                    "Mindful Pause (${p.mindfulPackages.size} apps)",
                    "$saved impulses saved today · tap to configure"
                ) { ctx -> com.nothinglauncher.mindful.MindfulPauseManager.showAppsPickerSheet(ctx) }
            }
            low == "eco" || low == "ultra eco" || low == "zero idle" -> {
                val p = NothingPrefs.get(context)
                CommandResult(
                    Kind.ACTION, "ECO",
                    if (p.ultraEcoMode) "Disable Ultra Zero-Idle" else "Enable Ultra Zero-Idle",
                    "0 fps static rest · no blinks, ripples, or blur"
                ) { ctx ->
                    val prefs = NothingPrefs.get(ctx)
                    prefs.ultraEcoMode = !prefs.ultraEcoMode
                    Toast.makeText(
                        ctx,
                        if (prefs.ultraEcoMode) "Ultra Zero-Idle on" else "Balanced Zero-Idle on",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            low == "caffeine" || low == "awake" -> CommandResult(
                Kind.ACTION, "CMD",
                if (NothingPrefs.get(context).caffeineEnabled) "Disable Caffeine (Screen Awake)" else "Enable Caffeine (Keep Screen On)",
                "Home screen display lock"
            ) {
                val p = NothingPrefs.get(it)
                p.caffeineEnabled = !p.caffeineEnabled
                Toast.makeText(
                    it,
                    if (p.caffeineEnabled) "Caffeine active" else "Caffeine off",
                    Toast.LENGTH_SHORT
                ).show()
            }
            low == "wifi" || low == "wi-fi" -> CommandResult(
                Kind.ACTION, "SYS", "Open Wi-Fi Settings", "Network & internet"
            ) { Intents.start(it, Intent(Settings.ACTION_WIFI_SETTINGS)) }
            low == "bt" || low == "bluetooth" -> CommandResult(
                Kind.ACTION, "SYS", "Open Bluetooth Settings", "Connected devices"
            ) { Intents.start(it, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            low == "battery" -> CommandResult(
                Kind.ACTION, "SYS", "Open Battery Usage", "Power & charging status"
            ) { Intents.openBatterySettings(it) }
            low == "storage" -> CommandResult(
                Kind.ACTION, "SYS", "Open Storage Settings", "Free space & files"
            ) { Intents.start(it, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }
            low == "display" -> CommandResult(
                Kind.ACTION, "SYS", "Open Display Settings", "Brightness, dark mode & refresh rate"
            ) { Intents.start(it, Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
            low == "wallpaper" || low == "wall" -> CommandResult(
                Kind.ACTION, "SYS", "Choose Wallpaper", "System wallpaper picker"
            ) { Intents.openWallpaperPicker(it) }
            low == "settings" || low == "launcher settings" || low == "config" -> CommandResult(
                Kind.ACTION, "SYS", "Not a Thing Settings", "Grid, icon style, gestures, quality"
            ) { Intents.start(it, Intent(it, NothingSettingsActivity::class.java)) }
            low == "hub" || low == "setup" -> CommandResult(
                Kind.ACTION, "HUB", "Open Setup & Permissions Hub", "Presets, permissions & JSON backup"
            ) { Intents.start(it, Intent(it, LauncherEntryActivity::class.java)) }
            low == "dream" || low == "standby screen" -> CommandResult(
                Kind.ACTION, "SYS", "Open StandBy Screensaver Settings", "Configure docked dot clock dream"
            ) { Intents.openDreamSettings(it) }
            low == "cockpit" -> CommandResult(
                Kind.ACTION, "HUD", "Open Desk Cockpit", "Switch stage directly to full telemetry cockpit"
            ) { ctx ->
                NothingPrefs.get(ctx).deskMode = 0
                DeskHudActivity.launch(ctx)
            }
            low == "glyph" || low == "matrix" -> CommandResult(
                Kind.ACTION, "HUD", "Open Matrix LED Visualizer", "Reactor, Breathe, Spectrum & Radar visualizer stage"
            ) { ctx ->
                NothingPrefs.get(ctx).deskMode = 3
                DeskHudActivity.launch(ctx)
            }
            low == "habit" || low == "habits" || low == "log" || low == "log habit" || low == "check in" || low == "streak" -> {
                val p = NothingPrefs.get(context)
                val done = HabitMatrixWidget.isDoneToday(p)
                CommandResult(
                    Kind.ACTION, "HABIT",
                    if (done) "Open Habit Log (${HabitMatrixWidget.computeStreak(p.habitDates)}d)" else "Log Habit: ${p.habitTitle}",
                    "Current streak: ${HabitMatrixWidget.computeStreak(p.habitDates)} days · Best ${p.habitBestStreak}d"
                ) { ctx ->
                    if (!HabitMatrixWidget.isDoneToday(NothingPrefs.get(ctx))) {
                        HabitMatrixWidget.toggleToday(NothingPrefs.get(ctx))
                        PipInteractions.notifyCelebrate()
                        Toast.makeText(ctx, "Habit logged", Toast.LENGTH_SHORT).show()
                    } else {
                        HabitMatrixWidget.showHistorySheet(ctx)
                    }
                }
            }
            low == "clear note" || low == "wipe note" -> CommandResult(
                Kind.ACTION, "NOTE", "Clear Focus Note", "Empties shared Dock Space & Desk scratchpad"
            ) { ctx ->
                NothingPrefs.get(ctx).essentialNote = ""
                Toast.makeText(ctx, "Focus Note cleared", Toast.LENGTH_SHORT).show()
            }
            low == "noise" || low == "soundscape" -> CommandResult(
                Kind.ACTION, "SOUND",
                if (FocusSoundEngine.isPlaying()) "Cycle Ambient Soundscape" else "Play Focus Soundscape",
                "Current: ${context.getString(FocusSoundEngine.current.labelRes)}"
            ) {
                val next = FocusSoundEngine.cycle()
                Toast.makeText(it, it.getString(next.labelRes), Toast.LENGTH_SHORT).show()
            }
            low == "brown" -> CommandResult(
                Kind.ACTION, "SOUND", "Play Brown Noise", "Warm low-frequency focus noise"
            ) { ctx ->
                FocusSoundEngine.setContext(ctx)
                NothingPrefs.get(ctx).soundscapePreset = FocusSoundEngine.Profile.BROWN.ordinal
                FocusSoundEngine.setProfile(FocusSoundEngine.Profile.BROWN)
            }
            low == "rain" -> CommandResult(
                Kind.ACTION, "SOUND", "Play Rain Soundscape", "Gentle procedural rainfall"
            ) { ctx ->
                FocusSoundEngine.setContext(ctx)
                NothingPrefs.get(ctx).soundscapePreset = FocusSoundEngine.Profile.RAIN.ordinal
                FocusSoundEngine.setProfile(FocusSoundEngine.Profile.RAIN)
            }
            low == "40hz" || low == "gamma" -> CommandResult(
                Kind.ACTION, "SOUND", "Play 40Hz Gamma Focus", "Binaural-inspired cognitive pulse"
            ) { ctx ->
                FocusSoundEngine.setContext(ctx)
                NothingPrefs.get(ctx).soundscapePreset = FocusSoundEngine.Profile.GAMMA_40HZ.ordinal
                FocusSoundEngine.setProfile(FocusSoundEngine.Profile.GAMMA_40HZ)
            }
            low == "noise off" || low == "sound off" -> CommandResult(
                Kind.ACTION, "SOUND", "Stop Ambient Soundscape", "Silence focus audio stream"
            ) { ctx ->
                NothingPrefs.get(ctx).soundscapePreset = FocusSoundEngine.Profile.OFF.ordinal
                FocusSoundEngine.stop()
            }
            low == "sessions" || low == "stats" -> {
                val (count, mins) = FocusTimerRepository.todayStats(context)
                CommandResult(
                    Kind.ANSWER, "FOCUS",
                    "$count session${if (count == 1) "" else "s"} · ${mins}m today",
                    "Tap to copy summary",
                    "$count sessions · ${mins}m today"
                ) { ctx -> copyToClipboard(ctx, "$count sessions · ${mins}m today") }
            }
            low.startsWith("accent ") -> {
                val target = low.removePrefix("accent ").trim()
                val palette = when {
                    target.startsWith("red") || target.startsWith("sig") -> AccentTheme.Palette.RED
                    target.startsWith("amb") || target.startsWith("ora") -> AccentTheme.Palette.AMBER
                    target.startsWith("grn") || target.startsWith("gre") || target.startsWith("pho") -> AccentTheme.Palette.PHOSPHOR
                    target.startsWith("blu") || target.startsWith("cob") -> AccentTheme.Palette.COBALT
                    target.startsWith("mon") || target.startsWith("whi") -> AccentTheme.Palette.MONO
                    target.startsWith("dyn") || target.startsWith("wal") -> AccentTheme.Palette.DYNAMIC
                    else -> null
                }
                palette?.let { pal ->
                    CommandResult(
                        Kind.ACTION, "LOOK",
                        "Set accent: ${context.getString(pal.labelRes)}",
                        "Applies immediately across your launcher"
                    ) { ctx ->
                        NothingPrefs.get(ctx).accentPalette = pal
                        AccentTheme.notifyThemeChanged()
                        Toast.makeText(ctx, "${ctx.getString(pal.labelRes)} accent", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            low.startsWith("bg ") -> {
                val target = low.removePrefix("bg ").trim()
                val bg = when {
                    target.startsWith("dot") || target.startsWith("gri") -> NothingPrefs.Background.DOTS
                    target.startsWith("sil") -> NothingPrefs.Background.SILK
                    target.startsWith("bla") || target.startsWith("amo") || target.startsWith("pur") -> NothingPrefs.Background.BLACK
                    target.startsWith("wal") || target.startsWith("pho") -> NothingPrefs.Background.WALLPAPER
                    else -> null
                }
                bg?.let { b ->
                    val label = when (b) {
                        NothingPrefs.Background.DOTS -> "Grid"
                        NothingPrefs.Background.SILK -> "Silk"
                        NothingPrefs.Background.BLACK -> "Pure black"
                        NothingPrefs.Background.WALLPAPER -> "Wallpaper"
                    }
                    CommandResult(
                        Kind.ACTION, "LOOK",
                        "Canvas: $label",
                        "Switch home screen backdrop"
                    ) { ctx ->
                        NothingPrefs.get(ctx).background = b
                        AccentTheme.notifyThemeChanged()
                        Toast.makeText(ctx, "$label canvas", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            low == "liquid" || low == "glass" -> CommandResult(
                Kind.ACTION, "LOOK",
                "Apply Liquid theme",
                "Subtle specular glass across cards"
            ) { ctx ->
                AccentTheme.applySurfacePreset(ctx, AccentTheme.SurfacePreset.LIQUID)
                AccentTheme.notifyThemeChanged()
                Toast.makeText(ctx, R.string.nt_theme_liquid, Toast.LENGTH_SHORT).show()
            }
            else -> null
        }
    }

    private val TIMER_CMD_RE = Regex("""^timer\s+(\d{1,3})\s*(?:m|min|mins|minutes)?$""")
    private val HEX_COLOR_RE = Regex("""^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$""")
    private val RGB_COLOR_RE = Regex("""^rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)$""", RegexOption.IGNORE_CASE)
    private val DICE_RE = Regex("""^roll\s+(\d*)d(\d+)$""", RegexOption.IGNORE_CASE)
    private val RADIX_RE = Regex("""^\s*(0x[0-9a-fA-F]+|0b[01]+|-?\d+)\s+(?:to|in)\s+(hex|dec|decimal|bin|binary|oct|octal)\s*$""", RegexOption.IGNORE_CASE)
    private val SPLIT_RE = Regex("""^split\s+(\d+(?:\.\d+)?)\s+(?:by|/)\s+(\d+)\s*$""", RegexOption.IGNORE_CASE)
    private val TIP_RE = Regex("""^tip\s+(\d+(?:\.\d+)?)\s*%\s+(?:on|of)\s+(\d+(?:\.\d+)?)\s*$""", RegexOption.IGNORE_CASE)
    private val PASS_CMD_RE = Regex("""^pass(?:word)?(?:\s+(\d+))?$""", RegexOption.IGNORE_CASE)
    private val DAYS_UNTIL_RE = Regex("""^(?:days\s+until|until|since)\s+(\d{4})-(\d{2})-(\d{2})$""", RegexOption.IGNORE_CASE)
    private val DATE_OFFSET_RE = Regex("""^today\s*([+\-])\s*(\d{1,4})\s*([dw]?)$""", RegexOption.IGNORE_CASE)

    fun displayBadge(rawBadge: String): String = when (rawBadge.uppercase(Locale.US)) {
        "CALC", "MATH" -> "="
        "DEV" -> "Code"
        "UNIT" -> "Unit"
        "TIME" -> "Time"
        "DATE" -> "Date"
        "SOUND" -> "Sound"
        "LOOK", "PRESET" -> "Theme"
        "TIMER", "FOCUS" -> "Focus"
        "NOTE" -> "Note"
        "RNG" -> "Roll"
        "KEY" -> "Key"
        "CLR", "COLOR", "HEX" -> "Color"
        "WEB" -> "Web"
        "CALL" -> "Call"
        "HUD" -> "StandBy"
        else -> rawBadge.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
    }

    internal fun evalColorInt(q: String): Int? {
        HEX_COLOR_RE.matchEntire(q.trim())?.let { m ->
            return try { Color.parseColor("#${m.groupValues[1]}") } catch (_: Throwable) { null }
        }
        RGB_COLOR_RE.matchEntire(q.trim())?.let { m ->
            val r = m.groupValues[1].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val g = m.groupValues[2].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val b = m.groupValues[3].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            return Color.rgb(r, g, b)
        }
        return null
    }

    internal fun evalColor(q: String): Triple<String, String, String>? {
        HEX_COLOR_RE.matchEntire(q.trim())?.let { m ->
            val raw = m.groupValues[1].uppercase(Locale.US)
            val color = Color.parseColor("#$raw")
            val rgb = "rgb(${Color.red(color)}, ${Color.green(color)}, ${Color.blue(color)})"
            return Triple("#$raw", "$rgb · Tap to copy", rgb)
        }
        RGB_COLOR_RE.matchEntire(q.trim())?.let { m ->
            val r = m.groupValues[1].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val g = m.groupValues[2].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val b = m.groupValues[3].toIntOrNull()?.takeIf { it in 0..255 } ?: return null
            val hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
            return Triple(hex, "RGB($r, $g, $b) · Tap to copy", hex)
        }
        return null
    }

    private val secureRng = java.security.SecureRandom()

    internal fun evalUtility(q: String): List4? {
        val low = q.trim().lowercase(Locale.US)
        if (low == "uuid") {
            val u = UUID.randomUUID().toString()
            return List4("DEV", u, "Random UUID · Tap to copy", u)
        }
        if (low == "flip" || low == "flip coin" || low == "coin") {
            val side = if (secureRng.nextBoolean()) "HEADS" else "TAILS"
            return List4("RNG", side, "Coin flip · Tap to copy", side)
        }
        PASS_CMD_RE.matchEntire(low)?.let { m ->
            val len = m.groupValues[1].toIntOrNull()?.coerceIn(8, 32) ?: 16
            val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
            val lower = "abcdefghijkmnopqrstuvwxyz"
            val digits = "23456789"
            val symbols = "!@#$%"
            val all = upper + lower + digits + symbols
            val buf = CharArray(len)
            buf[0] = upper[secureRng.nextInt(upper.length)]
            buf[1] = lower[secureRng.nextInt(lower.length)]
            buf[2] = digits[secureRng.nextInt(digits.length)]
            buf[3] = symbols[secureRng.nextInt(symbols.length)]
            for (i in 4 until len) buf[i] = all[secureRng.nextInt(all.length)]
            // Fisher-Yates shuffle using CSPRNG so required classes aren't pinned to indexes 0..3.
            for (i in len - 1 downTo 1) {
                val j = secureRng.nextInt(i + 1)
                val tmp = buf[i]
                buf[i] = buf[j]
                buf[j] = tmp
            }
            val pw = String(buf)
            java.util.Arrays.fill(buf, '\u0000')
            return List4("KEY", pw, "${len}-char password · Tap to copy", pw)
        }
        DICE_RE.matchEntire(low)?.let { m ->
            val count = (m.groupValues[1].toIntOrNull() ?: 1).coerceIn(1, 10)
            val sides = (m.groupValues[2].toIntOrNull() ?: 6).coerceIn(2, 1000)
            val rolls = List(count) { secureRng.nextInt(sides) + 1 }
            val sum = rolls.sum()
            val detail = if (count == 1) "d$sides · Tap to copy" else "${rolls.joinToString(" + ")} (${count}d$sides)"
            return List4("RNG", sum.toString(), detail, sum.toString())
        }
        RADIX_RE.matchEntire(low)?.let { m ->
            val src = m.groupValues[1].lowercase(Locale.US)
            val target = m.groupValues[2].lowercase(Locale.US)
            val parsed: Long? = when {
                src.startsWith("0x") -> src.drop(2).toLongOrNull(16)
                src.startsWith("0b") -> src.drop(2).toLongOrNull(2)
                else -> src.toLongOrNull(10)
            }
            if (parsed != null) {
                val out = when (target) {
                    "hex" -> "0x${parsed.toString(16).uppercase(Locale.US)}"
                    "bin", "binary" -> "0b${parsed.toString(2)}"
                    "oct", "octal" -> "0o${parsed.toString(8)}"
                    else -> parsed.toString(10)
                }
                return List4("DEV", out, "${src.uppercase(Locale.US)} → ${target.uppercase(Locale.US)} · Tap to copy", out)
            }
        }
        SPLIT_RE.matchEntire(low)?.let { m ->
            val total = m.groupValues[1].toDoubleOrNull()
            val ways = m.groupValues[2].toIntOrNull()
            if (total != null && ways != null && ways > 0) {
                val each = fmtNum(total / ways)
                return List4("MATH", "$each / person", "${fmtNum(total)} ÷ $ways · Tap to copy", each)
            }
        }
        TIP_RE.matchEntire(low)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull()
            val base = m.groupValues[2].toDoubleOrNull()
            if (pct != null && base != null) {
                val tipAmt = base * (pct / 100.0)
                val totalStr = fmtNum(base + tipAmt)
                return List4("MATH", "$totalStr total (${fmtNum(tipAmt)} tip)", "${fmtNum(pct)}% on ${fmtNum(base)} · Tap to copy", totalStr)
            }
        }
        if (low == "week" || low == "day of year") {
            val today = java.time.LocalDate.now()
            val week = com.nothinglauncher.core.DateWeekUtils.isoWeekNumber(Calendar.getInstance())
            val doy = today.dayOfYear
            val out = String.format(Locale.US, "W%02d · Day %d", week, doy)
            return List4("DATE", out, "${today.year} ISO calendar · Tap to copy", out)
        }
        DAYS_UNTIL_RE.matchEntire(low)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val d = m.groupValues[3].toIntOrNull() ?: return null
            val targetDate = try {
                java.time.LocalDate.of(y, mo, d)
            } catch (_: java.time.DateTimeException) {
                return null
            }
            val diffDays = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), targetDate)
            val title = when {
                diffDays == 0L -> "Today"
                diffDays > 0L -> "$diffDays day${if (diffDays == 1L) "" else "s"} left"
                else -> "${abs(diffDays)} day${if (abs(diffDays) == 1L) "" else "s"} ago"
            }
            val dateStr = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
            return List4("DATE", title, "$dateStr · Tap to copy", title)
        }
        DATE_OFFSET_RE.matchEntire(low)?.let { m ->
            val sign = if (m.groupValues[1] == "-") -1 else 1
            val amount = m.groupValues[2].toIntOrNull() ?: return null
            val unit = m.groupValues[3].lowercase(Locale.US)
            val days = sign * if (unit == "w") amount * 7 else amount
            val targetCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
            val fmt = java.text.SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
            val out = fmt.format(targetCal.time)
            val labelUnit = if (unit == "w") "w" else "d"
            return List4("DATE", out, "Today ${m.groupValues[1]}$amount$labelUnit · Tap to copy", out)
        }
        return null
    }

    internal data class List4(val badge: String, val title: String, val subtitle: String, val copy: String)

    private fun evalContacts(context: Context, q: String, out: MutableList<CommandResult>) {
        if (q.length < 2) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        try {
            val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q))
            val proj = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                var added = 0
                while (c.moveToNext() && added < 2) {
                    val name = c.getString(0)?.trim().orEmpty()
                    val num = c.getString(1)?.trim().orEmpty()
                    if (name.isEmpty() || num.isEmpty()) continue
                    added++
                    out += CommandResult(
                        Kind.CONTACT, "CALL", name, num
                    ) { ctx ->
                        Intents.start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))))
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    // --- Timezones ---

    private val ZONE_ALIASES = mapOf(
        "utc" to "UTC", "gmt" to "GMT", "london" to "Europe/London", "uk" to "Europe/London",
        "nyc" to "America/New_York", "ny" to "America/New_York", "est" to "America/New_York",
        "sf" to "America/Los_Angeles", "la" to "America/Los_Angeles", "pst" to "America/Los_Angeles",
        "tokyo" to "Asia/Tokyo", "jst" to "Asia/Tokyo",
        "india" to "Asia/Kolkata", "ist" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata", "delhi" to "Asia/Kolkata",
        "paris" to "Europe/Paris", "berlin" to "Europe/Berlin", "cet" to "Europe/Berlin",
        "dubai" to "Asia/Dubai", "singapore" to "Asia/Singapore", "sydney" to "Australia/Sydney"
    )

    private val TZ_CITY_MAP: Map<String, String> by lazy {
        val ids = TimeZone.getAvailableIDs()
        val m = HashMap<String, String>(ids.size)
        for (id in ids) {
            val key = id.substringAfterLast('/').replace('_', ' ').lowercase(Locale.US)
            m.putIfAbsent(key, id)
        }
        m
    }

    private val TZ_FMT_TL = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm · EEE, MMM d", Locale.US)
    }

    internal fun evalTimezone(q: String): Pair<String, String>? {
        val low = q.trim().lowercase(Locale.US)
        if (!low.startsWith("time ")) return null
        val target = low.removePrefix("time ").trim()
        val zoneId = ZONE_ALIASES[target] ?: TZ_CITY_MAP[target] ?: return null
        val tz = TimeZone.getTimeZone(zoneId)
        val fmt = TZ_FMT_TL.get()!!
        fmt.timeZone = tz
        return fmt.format(Date()) to tz.id.replace('_', ' ')
    }

    // --- Unit conversions ---

    private val CONV_RE = Regex(
        """^\s*(-?\d+(?:\.\d+)?)\s*([a-zA-Z]+)\s+(?:to|in)\s+([a-zA-Z]+)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val LENGTH_METERS = mapOf(
        "m" to 1.0, "km" to 1000.0, "cm" to 0.01, "mm" to 0.001,
        "mi" to 1609.344, "ft" to 0.3048, "in" to 0.0254, "yd" to 0.9144
    )
    private val MASS_GRAMS = mapOf(
        "g" to 1.0, "kg" to 1000.0, "lb" to 453.59237, "lbs" to 453.59237, "oz" to 28.349523125
    )
    private val DATA_MB = mapOf("kb" to 1.0 / 1024.0, "mb" to 1.0, "gb" to 1024.0, "tb" to 1024.0 * 1024.0)
    private val SPEED_MPS = mapOf(
        "mps" to 1.0, "kmh" to (1.0 / 3.6), "kph" to (1.0 / 3.6),
        "mph" to 0.44704, "kt" to 0.514444, "kts" to 0.514444, "knots" to 0.514444
    )
    private val VOLUME_ML = mapOf(
        "ml" to 1.0, "l" to 1000.0, "cup" to 236.588, "cups" to 236.588,
        "floz" to 29.5735, "gal" to 3785.411784
    )
    private val AREA_SQM = mapOf(
        "sqm" to 1.0, "sqft" to 0.09290304, "acre" to 4046.8564224, "acres" to 4046.8564224, "ha" to 10000.0
    )
    private val ENERGY_J = mapOf(
        "j" to 1.0, "kj" to 1000.0, "cal" to 4.184, "kcal" to 4184.0, "wh" to 3600.0, "kwh" to 3_600_000.0
    )
    private val TIME_SEC = mapOf(
        "ms" to 0.001, "s" to 1.0, "sec" to 1.0, "min" to 60.0, "mins" to 60.0,
        "h" to 3600.0, "hr" to 3600.0, "hrs" to 3600.0, "d" to 86400.0, "day" to 86400.0, "days" to 86400.0
    )

    private fun convertTable(value: Double, from: String, to: String, table: Map<String, Double>, upper: Boolean = false): Pair<String, String>? {
        val f = table[from] ?: return null
        val t = table[to] ?: return null
        val out = value * f / t
        val fLbl = if (upper) from.uppercase(Locale.US) else from
        val tLbl = if (upper) to.uppercase(Locale.US) else to
        return "${fmtNum(out)} $tLbl" to "${fmtNum(value)} $fLbl"
    }

    internal fun evalConversion(q: String): Pair<String, String>? {
        val m = CONV_RE.matchEntire(q) ?: return null
        val value = m.groupValues[1].toDoubleOrNull() ?: return null
        val from = m.groupValues[2].lowercase(Locale.US)
        val to = m.groupValues[3].lowercase(Locale.US)

        if ((from == "c" || from == "celsius") && (to == "f" || to == "fahrenheit")) {
            val out = value * 9.0 / 5.0 + 32.0
            return "${fmtNum(out)} °F" to "${fmtNum(value)} °C"
        }
        if ((from == "f" || from == "fahrenheit") && (to == "c" || to == "celsius")) {
            val out = (value - 32.0) * 5.0 / 9.0
            return "${fmtNum(out)} °C" to "${fmtNum(value)} °F"
        }
        if (from == "deg" && to == "rad") return "${fmtNum(Math.toRadians(value))} rad" to "${fmtNum(value)} deg"
        if (from == "rad" && to == "deg") return "${fmtNum(Math.toDegrees(value))} deg" to "${fmtNum(value)} rad"

        return convertTable(value, from, to, LENGTH_METERS)
            ?: convertTable(value, from, to, MASS_GRAMS)
            ?: convertTable(value, from, to, DATA_MB, upper = true)
            ?: convertTable(value, from, to, SPEED_MPS)
            ?: convertTable(value, from, to, VOLUME_ML)
            ?: convertTable(value, from, to, AREA_SQM)
            ?: convertTable(value, from, to, ENERGY_J)
            ?: convertTable(value, from, to, TIME_SEC)
    }

    // --- Math & percentage recursive-descent evaluator ---

    private val PCT_OF_RE = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*%\s*of\s*(-?\d+(?:\.\d+)?)\s*$""", RegexOption.IGNORE_CASE)

    internal fun evalMath(q: String): String? {
        PCT_OF_RE.matchEntire(q)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull() ?: return null
            val base = m.groupValues[2].toDoubleOrNull() ?: return null
            return fmtNum((pct / 100.0) * base)
        }
        val clean = q.removePrefix("=").replace(" ", "").lowercase(Locale.US)
        if (clean.isEmpty() || clean.all { it.isDigit() || it == '.' }) return null // plain number isn't a math expression
        if (!clean.any { it == '+' || it == '-' || it == '*' || it == '/' || it == '^' || it == '%' || it == '(' }) return null
        return try {
            val parser = ExprParser(clean)
            val result = parser.parse()
            if (!parser.atEnd() || result.isNaN() || result.isInfinite()) null
            else fmtNum(result)
        } catch (_: Throwable) {
            null
        }
    }

    private class ExprParser(private val s: String) {
        private var pos = 0
        private var depth = 0
        private var lastTermWasPercent = false

        private fun enter() {
            if (++depth > 64) throw IllegalArgumentException("Expression too deep")
        }

        private fun exit() {
            depth--
        }

        fun atEnd() = pos >= s.length

        fun parse(): Double = parseAddSub()

        private fun parseAddSub(): Double {
            enter()
            try {
                var v = parseMulDiv()
                var leftWasPercent = lastTermWasPercent
                while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                    val op = s[pos++]
                    lastTermWasPercent = false
                    val r = parseMulDiv()
                    val rightWasPercent = lastTermWasPercent
                    v = if (rightWasPercent && !leftWasPercent) {
                        if (op == '+') v * (1.0 + r) else v * (1.0 - r)
                    } else {
                        if (op == '+') v + r else v - r
                    }
                    leftWasPercent = leftWasPercent && rightWasPercent
                    lastTermWasPercent = leftWasPercent
                }
                return v
            } finally {
                exit()
            }
        }

        private fun parseMulDiv(): Double {
            enter()
            try {
                var v = parsePow()
                while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                    val op = s[pos++]
                    val r = parsePow()
                    lastTermWasPercent = false
                    if (op == '/' && r == 0.0) return Double.NaN
                    v = if (op == '*') v * r else v / r
                }
                return v
            } finally {
                exit()
            }
        }

        private fun parsePow(): Double {
            enter()
            try {
                var v = parseUnary()
                if (pos < s.length && s[pos] == '^') {
                    pos++
                    val exp = parsePow()
                    lastTermWasPercent = false
                    v = v.pow(exp)
                }
                return v
            } finally {
                exit()
            }
        }

        private fun parseUnary(): Double {
            enter()
            try {
                return when {
                    pos < s.length && s[pos] == '-' -> { pos++; -parseUnary().also { lastTermWasPercent = false } }
                    pos < s.length && s[pos] == '+' -> { pos++; parseUnary() }
                    else -> parseAtom()
                }
            } finally {
                exit()
            }
        }

        private fun parseAtom(): Double {
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = parseAddSub()
                if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("Unclosed (")
                pos++
                lastTermWasPercent = false
                return if (pos < s.length && s[pos] == '%') { pos++; lastTermWasPercent = true; v / 100.0 } else v
            }
            if (pos < s.length && s[pos].isLetter()) {
                val fnStart = pos
                while (pos < s.length && s[pos].isLetter()) pos++
                val name = s.substring(fnStart, pos)
                lastTermWasPercent = false
                if (pos < s.length && s[pos] == '(') {
                    pos++
                    val arg = parseAddSub()
                    if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("Unclosed (")
                    pos++
                    return when (name) {
                        "sqrt" -> kotlin.math.sqrt(arg)
                        "abs" -> kotlin.math.abs(arg)
                        "sin" -> kotlin.math.sin(arg)
                        "cos" -> kotlin.math.cos(arg)
                        "tan" -> kotlin.math.tan(arg)
                        "log" -> kotlin.math.log10(arg)
                        "ln" -> kotlin.math.ln(arg)
                        "floor" -> kotlin.math.floor(arg)
                        "ceil" -> kotlin.math.ceil(arg)
                        else -> throw IllegalArgumentException("Unknown fn: $name")
                    }
                }
                return when (name) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    else -> throw IllegalArgumentException("Unknown sym: $name")
                }
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Unexpected char")
            var num = s.substring(start, pos).toDouble()
            if (pos < s.length && s[pos] == '%') {
                pos++
                num /= 100.0
                lastTermWasPercent = true
            } else {
                lastTermWasPercent = false
            }
            return num
        }
    }

    // --- Fuzzy + acronym app scoring ---

    fun scoreApp(rawQuery: String, appTitle: String): Int {
        var qs = 0
        var qe = rawQuery.length
        while (qs < qe && rawQuery[qs] <= ' ') qs++
        while (qe > qs && rawQuery[qe - 1] <= ' ') qe--
        var ts = 0
        var te = appTitle.length
        while (ts < te && appTitle[ts] <= ' ') ts++
        while (te > ts && appTitle[te - 1] <= ' ') te--
        val qLen = qe - qs
        val tLen = te - ts
        if (qLen <= 0 || tLen <= 0) return 0

        if (tLen >= qLen && matchesSlice(appTitle, ts, rawQuery, qs, qLen)) {
            return if (tLen == qLen) 120 else 100
        }

        // Single zero-allocation pass over word delimiters (' ', '-', '_', '.', '/'):
        // checks word-prefix (score 80) AND tracks word-initials match (score 75).
        var initialPos = 0
        var initialsFailed = qLen < 2
        var idx = ts
        while (idx < te) {
            while (idx < te && isWordSep(appTitle[idx])) idx++
            if (idx >= te) break
            val wStart = idx
            while (idx < te && !isWordSep(appTitle[idx])) idx++
            val wLen = idx - wStart
            if (wLen >= qLen && matchesSlice(appTitle, wStart, rawQuery, qs, qLen)) return 80
            if (!initialsFailed && initialPos < qLen) {
                if (lowerChar(appTitle[wStart]) == lowerChar(rawQuery[qs + initialPos])) {
                    initialPos++
                } else {
                    initialsFailed = true
                }
            }
        }
        if (!initialsFailed && initialPos == qLen) return 75

        // CamelCase initials: "YouTube" -> "yt"
        if (qLen >= 2) {
            var camelPos = 0
            var camelFailed = false
            for (i in ts until te) {
                val c = appTitle[i]
                if (i == ts || c.isUpperCase()) {
                    if (camelPos < qLen) {
                        if (lowerChar(c) == lowerChar(rawQuery[qs + camelPos])) {
                            camelPos++
                        } else {
                            camelFailed = true
                            break
                        }
                    } else {
                        break
                    }
                }
            }
            if (!camelFailed && camelPos == qLen) return 72
        }

        if (tLen >= qLen && containsSlice(appTitle, ts, te, rawQuery, qs, qLen)) return 55

        if (qLen >= 3) {
            idx = ts
            while (idx < te) {
                while (idx < te && isWordSep(appTitle[idx])) idx++
                if (idx >= te) break
                val wStart = idx
                while (idx < te && !isWordSep(appTitle[idx])) idx++
                val wLen = idx - wStart
                if (wLen >= 3) {
                    val cmpEnd = min(idx, wStart + qLen + 1)
                    if (editDistance1Slice(rawQuery, qs, qe, appTitle, wStart, cmpEnd)) return 32
                }
            }
        }
        return 0
    }

    private fun isWordSep(c: Char): Boolean =
        c == ' ' || c == '-' || c == '_' || c == '.' || c == '/'

    private fun lowerChar(c: Char): Char =
        if (c in 'A'..'Z') (c.code + 32).toChar() else c.lowercaseChar()

    private fun matchesSlice(a: String, aStart: Int, b: String, bStart: Int, len: Int): Boolean {
        for (i in 0 until len) {
            if (lowerChar(a[aStart + i]) != lowerChar(b[bStart + i])) return false
        }
        return true
    }

    private fun containsSlice(
        hay: String, hStart: Int, hEnd: Int,
        needle: String, nStart: Int, nLen: Int
    ): Boolean {
        val last = hEnd - nLen
        val firstChar = lowerChar(needle[nStart])
        var i = hStart
        while (i <= last) {
            if (lowerChar(hay[i]) == firstChar && matchesSlice(hay, i, needle, nStart, nLen)) {
                return true
            }
            i++
        }
        return false
    }

    private fun editDistance1Slice(
        a: String, aStart: Int, aEnd: Int,
        b: String, bStart: Int, bEnd: Int
    ): Boolean {
        val aLen = aEnd - aStart
        val bLen = bEnd - bStart
        if (kotlin.math.abs(aLen - bLen) > 1) return false
        var i = aStart
        var j = bStart
        var edits = 0
        while (i < aEnd && j < bEnd) {
            if (lowerChar(a[i]) == lowerChar(b[j])) {
                i++; j++
            } else {
                if (++edits > 1) return false
                when {
                    aLen > bLen -> i++
                    bLen > aLen -> j++
                    else -> { i++; j++ }
                }
            }
        }
        if (i < aEnd || j < bEnd) edits++
        return edits <= 1
    }
}

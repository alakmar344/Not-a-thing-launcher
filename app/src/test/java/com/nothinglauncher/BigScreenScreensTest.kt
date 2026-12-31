package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.ClockWidget
import com.nothinglauncher.widgets.HabitPegboardView
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Paparazzi visual snapshots for big-screen / tablet / foldable (`w600dp`+ / `PIXEL_C` landscape)
 * layouts: Dual-Column Bento Studio Home, Glyph Desk HUD Cockpit, and -1 Essential Space.
 */
class BigScreenScreensTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_C.copy(
            nightMode = NightMode.NIGHT,
            softButtons = false
        ),
        theme = "NtTheme.Backdrop.Dark",
        maxPercentDifference = 0.5
    )

    private val ctx get() = paparazzi.context
    private val density get() = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()
    private fun color(id: Int) = ContextCompat.getColor(ctx, id)

    @Before
    fun setUp() = VisualTier.setForTests(VisualTier.Tier.RICH)

    @After
    fun tearDown() = VisualTier.setForTests(null)

    private fun sampleWeather() = WeatherRepository.Weather(
        city = "LONDON",
        temperature = 21,
        condition = "Clear",
        high = 24,
        low = 14,
        isDay = true,
        updatedAt = 0L,
        hourlyTemps = listOf(18, 19, 20, 21, 23, 24, 23, 21, 19, 17, 16, 15),
        hourlyRainProbs = listOf(5, 10, 15, 45, 70, 80, 50, 25, 10, 5, 5, 5),
        windKmh = 16
    )

    @Test
    fun tabletBentoHome() {
        val prefs = NothingPrefs.get(ctx)
        val prevFrameless = prefs.clockFrameless
        val prevPresence = prefs.pipPresenceMode
        prefs.clockFrameless = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.WIDGET_ONLY
        try {
            val stage = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = DotGridDrawable.forTier(ctx)
                setPadding(dp(44), dp(48), dp(44), dp(32))
            }

            val split = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.TOP
            }
            val hero = LayoutInflater.from(ctx).inflate(R.layout.widget_hero_glance, split, false).apply {
                findViewById<TextView>(R.id.heroDate).text = "Sat, Dec 26 · W52"
                findViewById<TextView>(R.id.heroClock).apply {
                    text = "10:09"
                    textSize = 84f
                }
                AccentTheme.tintDot(findViewById(R.id.heroAccentDot), ctx)
                findViewById<TextView>(R.id.heroBattery).apply {
                    visibility = View.VISIBLE
                    text = "84%"
                }
                findViewById<View>(R.id.heroWeatherSep).visibility = View.VISIBLE
                findViewById<TextView>(R.id.heroWeather).apply {
                    visibility = View.VISIBLE
                    text = "21° Clear"
                }
            }
            split.addView(hero, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f))

            val rail = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }
            val weatherView = LayoutInflater.from(ctx).inflate(R.layout.widget_weather, rail, false)
            weatherView.findViewById<WeatherDotsView>(R.id.weatherView).bind(sampleWeather())
            rail.addView(weatherView, LinearLayout.LayoutParams(MATCH, dp(192)))

            val deskWidget = LayoutInflater.from(ctx).inflate(R.layout.widget_desk_briefing, rail, false)
            deskWidget.findViewById<TextView>(R.id.deskWidgetHeadline).setText(R.string.greeting_morning)
            deskWidget.findViewById<TextView>(R.id.deskWidgetWeather).text = "21° London"
            deskWidget.findViewById<TextView>(R.id.deskWidgetSub).text = "10:30 · Design Review • Alarm Thu 07:30"
            deskWidget.findViewById<TextView>(R.id.deskWidgetTimerBtn).text = "▶ 18:00"
            rail.addView(deskWidget, LinearLayout.LayoutParams(MATCH, dp(188)).apply { topMargin = dp(16) })

            split.addView(rail, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(28)
            })
            stage.addView(split, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))

            stage.addView(View(ctx), LinearLayout.LayoutParams(MATCH, 0, 1f))
            val pill = LayoutInflater.from(ctx).inflate(R.layout.search_container_hotseat, stage, false).also {
                (it as? com.nothinglauncher.home.HotseatSearchPill)?.refreshAccent()
            }
            stage.addView(
                pill,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                }
            )
            paparazzi.snapshot(stage)
        } finally {
            prefs.clockFrameless = prevFrameless
            prefs.pipPresenceMode = prevPresence
        }
    }

    @Test
    fun tabletDeskHudCockpit() {
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_desk_hud, null)
        root.findViewById<View>(R.id.deskRoot).background = DotGridDrawable.forTier(ctx)
        root.findViewById<TextView>(R.id.deskDate).text = "Thursday, November 26"
        root.findViewById<TextView>(R.id.deskClockModePill).setText(R.string.format_24h)
        root.findViewById<DotMatrixClockView>(R.id.deskClock).previewTime = 10 to 9
        root.findViewById<SecondsTickerView>(R.id.deskSeconds).previewSecond = 37
        root.findViewById<TextView>(R.id.deskNextBanner).text = "11:00 · Architecture Sync"
        root.findViewById<BatteryDotsView>(R.id.deskBattery).level = 88
        root.findViewById<WeatherDotsView>(R.id.deskWeather).bind(sampleWeather())
        root.findViewById<DotRingGaugeView>(R.id.deskTimerRing).apply {
            progress01 = 0.72f
            highlightActive = true
            centerText = "18:00"
            subtitle = ctx.getString(R.string.timer_running)
        }
        root.findViewById<TextView>(R.id.deskTimerAction).text = "25m"
        root.findViewById<TextView>(R.id.deskMediaTitle).text = "Midnight Echo"
        root.findViewById<TextView>(R.id.deskMediaArtist).text = "Ambient Ensemble"
        root.findViewById<TextView>(R.id.deskNotePreview).text =
            "Finalize keynote deck\nReview design prototypes"
        paparazzi.snapshot(root)
    }

    @Test
    fun tabletEssentialSpace() {
        val root = LayoutInflater.from(ctx).inflate(R.layout.essential_space_overlay, null)
        root.background = DotGridDrawable.forTier(ctx)
        root.findViewById<TextView>(R.id.essentialGreeting).text = "Thursday, Nov 26"
        root.findViewById<TextView>(R.id.essentialBriefingHeadline).setText(R.string.greeting_morning)
        root.findViewById<TextView>(R.id.essentialWeatherPill).text = "21° London"
        root.findViewById<TextView>(R.id.essentialBriefingSub).text = "11:00 · Architecture Sync · Alarm 07:30"
        root.findViewById<TextView>(R.id.spaceNoteBody).text =
            "Prepare review deck and send prototypes before noon."
        root.findViewById<TextView>(R.id.spaceFocusStats)?.apply {
            visibility = View.VISIBLE
            text = "2 sessions · 50m today"
        }
        root.findViewById<TextView>(R.id.spaceHabitTitle).text = "Deep work"
        root.findViewById<TextView>(R.id.spaceHabitStreak).text = "12d"
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dates = (0 until 12).map { offset ->
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }.let { fmt.format(it.time) }
        }.toSet()
        root.findViewById<HabitPegboardView>(R.id.spaceHabitGrid).completedDates = dates
        root.findViewById<TextView>(R.id.spaceMediaTitle)?.text = "Midnight Echo"
        root.findViewById<TextView>(R.id.spaceMediaArtist)?.text = "Ambient Ensemble"
        paparazzi.snapshot(root)
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}

/**
 * Paparazzi visual snapshots for unfolded foldable inner screens (`673×841dp`, `w600dp`+)
 * verifying scroll-safe Desk HUD headers, 2×2 quick toggles, and vertical Space timer cards.
 */
class FoldableScreensTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_C.copy(
            screenWidth = 1768,
            screenHeight = 2208,
            xdpi = 420,
            ydpi = 420,
            density = com.android.resources.Density.create(420),
            orientation = com.android.resources.ScreenOrientation.PORTRAIT,
            nightMode = NightMode.NIGHT,
            softButtons = false
        ),
        theme = "NtTheme.Backdrop.Dark",
        maxPercentDifference = 0.5
    )

    private val ctx get() = paparazzi.context

    @Before
    fun setUp() = VisualTier.setForTests(VisualTier.Tier.RICH)

    @After
    fun tearDown() = VisualTier.setForTests(null)

    @Test
    fun foldableUnfoldedDeskHud() {
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_desk_hud, null)
        root.findViewById<View>(R.id.deskRoot).background = DotGridDrawable.forTier(ctx)
        root.findViewById<TextView>(R.id.deskDate).text = "Thursday, November 26"
        root.findViewById<TextView>(R.id.deskClockModePill).setText(R.string.format_24h)
        root.findViewById<DotMatrixClockView>(R.id.deskClock).previewTime = 10 to 9
        root.findViewById<SecondsTickerView>(R.id.deskSeconds).previewSecond = 37
        root.findViewById<View?>(R.id.deskNextBanner)?.visibility = View.GONE
        root.findViewById<BatteryDotsView>(R.id.deskBattery).level = 91
        root.findViewById<WeatherDotsView>(R.id.deskWeather).bind(
            WeatherRepository.Weather("LONDON", 21, "Clear", 24, 14, true, 0L, listOf(18, 19, 20, 21, 23, 24, 23, 21, 19, 17, 16, 15))
        )
        root.findViewById<DotRingGaugeView>(R.id.deskTimerRing).apply {
            progress01 = 0.55f
            highlightActive = true
            centerText = "12:30"
            subtitle = ctx.getString(R.string.timer_running)
        }
        root.findViewById<TextView>(R.id.deskMediaTitle).text = "Midnight Echo"
        root.findViewById<TextView>(R.id.deskMediaArtist).text = "Ambient Ensemble"
        root.findViewById<TextView>(R.id.deskNotePreview).text = "Verify hinge spacing\nCheck 2x2 quick toggles"
        paparazzi.snapshot(root)
    }

    @Test
    fun foldableUnfoldedSpace() {
        val root = LayoutInflater.from(ctx).inflate(R.layout.essential_space_overlay, null)
        root.background = DotGridDrawable.forTier(ctx)
        root.findViewById<TextView>(R.id.essentialGreeting).text = "Thursday, Nov 26"
        root.findViewById<TextView>(R.id.essentialBriefingHeadline).setText(R.string.greeting_morning)
        root.findViewById<TextView>(R.id.essentialWeatherPill).text = "21° London"
        root.findViewById<TextView>(R.id.essentialBriefingSub).text = "11:00 · Fold Check · Alarm 07:30"
        root.findViewById<TextView>(R.id.spaceNoteBody).text = "Focus timer card stays roomy at 673dp."
        root.findViewById<TextView>(R.id.spaceHabitTitle).text = "Deep work"
        root.findViewById<TextView>(R.id.spaceHabitStreak).text = "14d"
        root.findViewById<TextView>(R.id.spaceMediaTitle)?.text = "Midnight Echo"
        root.findViewById<TextView>(R.id.spaceMediaArtist)?.text = "Ambient Ensemble"
        paparazzi.snapshot(root)
    }
}

/**
 * Short-landscape / split-screen snapshot verifying scroll-safe Customize Studio sheet.
 */
class FoldableCoverScreensTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6.copy(
            orientation = com.android.resources.ScreenOrientation.LANDSCAPE,
            nightMode = NightMode.NIGHT,
            softButtons = false
        ),
        theme = "NtTheme.Backdrop.Dark",
        maxPercentDifference = 0.5
    )

    @Before
    fun setUp() = VisualTier.setForTests(VisualTier.Tier.RICH)

    @After
    fun tearDown() = VisualTier.setForTests(null)

    @Test
    fun shortLandscapeCustomize() {
        val ctx = paparazzi.context
        val root = LayoutInflater.from(ctx).inflate(R.layout.sheet_customize, null)
        fun bindTile(id: Int, iconRes: Int, labelRes: Int) {
            val tile = root.findViewById<View>(id) ?: return
            tile.findViewById<android.widget.ImageView>(R.id.tileIcon)?.setImageResource(iconRes)
            tile.findViewById<TextView>(R.id.tileLabel)?.setText(labelRes)
        }
        bindTile(R.id.tileWallpaper, R.drawable.ic_wallpaper, R.string.nt_tile_wallpaper)
        bindTile(R.id.tileWidgets, R.drawable.nt_ic_apps, R.string.nt_tile_widgets)
        bindTile(R.id.tileShare, R.drawable.ic_share, R.string.nt_tile_share)
        bindTile(R.id.tileSettings, R.drawable.ic_tune, R.string.nt_tile_preferences)
        root.findViewById<TextView>(R.id.customizeFrostLabel)?.text =
            ctx.getString(R.string.nt_customize_frost_fmt, 70)
        root.findViewById<com.google.android.material.slider.Slider>(R.id.customizeFrostSlider)?.value = 70f
        paparazzi.snapshot(root)
    }
}

/**
 * Light-mode tablet Bento Studio Home snapshot verifying WCAG AA light contrast and warm paper styling.
 */
class BigScreenLightScreensTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_C.copy(
            nightMode = NightMode.NOTNIGHT,
            softButtons = false
        ),
        theme = "NtTheme.Backdrop.Light",
        maxPercentDifference = 0.5
    )

    private val ctx get() = paparazzi.context
    private val density get() = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    @Before
    fun setUp() = VisualTier.setForTests(VisualTier.Tier.RICH)

    @After
    fun tearDown() = VisualTier.setForTests(null)

    @Test
    fun tabletBentoHomeLight() {
        val prefs = NothingPrefs.get(ctx)
        val prevFrameless = prefs.clockFrameless
        val prevPresence = prefs.pipPresenceMode
        prefs.clockFrameless = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.WIDGET_ONLY
        try {
            val match = ViewGroup.LayoutParams.MATCH_PARENT
            val stage = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = DotGridDrawable.forTier(ctx)
                setPadding(dp(44), dp(48), dp(44), dp(32))
            }
            val split = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.TOP
            }
            val hero = LayoutInflater.from(ctx).inflate(R.layout.widget_hero_glance, split, false).apply {
                findViewById<TextView>(R.id.heroDate).text = "Sat, Dec 26 · W52"
                findViewById<TextView>(R.id.heroClock).apply {
                    text = "10:09"
                    textSize = 84f
                }
                AccentTheme.tintDot(findViewById(R.id.heroAccentDot), ctx)
                findViewById<TextView>(R.id.heroBattery).apply {
                    visibility = View.VISIBLE
                    text = "84%"
                }
                findViewById<View>(R.id.heroWeatherSep).visibility = View.VISIBLE
                findViewById<TextView>(R.id.heroWeather).apply {
                    visibility = View.VISIBLE
                    text = "21° Clear"
                }
            }
            split.addView(hero, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f))

            val rail = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val weatherView = LayoutInflater.from(ctx).inflate(R.layout.widget_weather, rail, false)
            weatherView.findViewById<WeatherDotsView>(R.id.weatherView).bind(
                WeatherRepository.Weather("LONDON", 21, "Clear", 24, 14, true, 0L, listOf(18, 19, 20, 21, 23, 24, 23, 21, 19, 17, 16, 15))
            )
            rail.addView(weatherView, LinearLayout.LayoutParams(match, dp(192)))

            val deskWidget = LayoutInflater.from(ctx).inflate(R.layout.widget_desk_briefing, rail, false)
            deskWidget.findViewById<TextView>(R.id.deskWidgetHeadline).setText(R.string.greeting_morning)
            deskWidget.findViewById<TextView>(R.id.deskWidgetWeather).text = "21° London"
            deskWidget.findViewById<TextView>(R.id.deskWidgetSub).text = "10:30 · Design Review • Alarm Thu 07:30"
            deskWidget.findViewById<TextView>(R.id.deskWidgetTimerBtn).text = "▶ 18:00"
            rail.addView(deskWidget, LinearLayout.LayoutParams(match, dp(188)).apply { topMargin = dp(16) })

            split.addView(rail, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(28)
            })
            stage.addView(split, LinearLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT))

            stage.addView(View(ctx), LinearLayout.LayoutParams(match, 0, 1f))
            val pill = LayoutInflater.from(ctx).inflate(R.layout.search_container_hotseat, stage, false).also {
                (it as? com.nothinglauncher.home.HotseatSearchPill)?.refreshAccent()
            }
            stage.addView(
                pill,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                }
            )
            paparazzi.snapshot(stage)
        } finally {
            prefs.clockFrameless = prevFrameless
            prefs.pipPresenceMode = prevPresence
        }
    }
}

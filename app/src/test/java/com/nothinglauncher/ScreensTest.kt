package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.KineticMatrixView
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
 * Renders the Not a Thing surfaces from the real layouts, styles and icon factory, arranged the
 * way Launcher3 shows them (Launcher3's own containers need a running launcher, so the stage is
 * assembled here). CI publishes these images with every release.
 */
abstract class ScreensTest(private val night: Boolean) {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            nightMode = if (night) NightMode.NIGHT else NightMode.NOTNIGHT,
            softButtons = false
        ),
        theme = if (night) "NtTheme.Backdrop.Dark" else "NtTheme.Backdrop.Light",
        maxPercentDifference = 0.5
    )

    private val ctx get() = paparazzi.context
    private val density get() = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()
    private fun color(id: Int) = ContextCompat.getColor(ctx, id)

    /** Goldens show the full look (8 GB-class phones); [homeLite] shows the Lite tier. */
    @Before
    fun fullTier() = VisualTier.setForTests(VisualTier.Tier.RICH)

    @After
    fun resetTier() = VisualTier.setForTests(null)

    private fun backdrop(child: View): View = FrameLayout(ctx).apply {
        background = DotGridDrawable.forTier(ctx)
        addView(child, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** A sample app icon (glyph on a coloured adaptive background) through the v10 factory. */
    private fun icon(glyph: Int, bg: Int, style: NothingPrefs.IconStyle): ImageView {
        val fg = ContextCompat.getDrawable(ctx, glyph)!!.mutate().apply { setTint(Color.WHITE) }
        // Layoutlib has no system icon mask, so feed the factory the adaptive layers directly.
        val layers = IconFactory.Layers(ColorDrawable(bg), InsetDrawable(fg, 0.34f), null)
        return ImageView(ctx).apply {
            setImageDrawable(IconFactory.renderLayers(ctx.resources, layers, style, dp(56)))
        }
    }

    private fun appCell(label: String, glyph: Int, bg: Int, style: NothingPrefs.IconStyle, showLabel: Boolean = true) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(icon(glyph, bg, style), LinearLayout.LayoutParams(dp(56), dp(56)))
            if (showLabel) addView(TextView(ctx, null, 0, com.android.launcher3.R.style.BaseIcon_Workspace).apply {
                text = label
                setTextColor(color(R.color.text_primary))
                textSize = 13f
                setPadding(0, dp(6), 0, 0)
            })
        }

    private val apps = listOf(
        Triple("Photos", R.drawable.ic_wallpaper, 0xFF4285F4.toInt()),
        Triple("Browser", R.drawable.ic_globe, 0xFF34A853.toInt()),
        Triple("Clock", R.drawable.ic_alarm, 0xFF5F6368.toInt()),
        Triple("Settings", R.drawable.ic_tune, 0xFF1A73E8.toInt()),
        Triple("Music", R.drawable.ic_play, 0xFFEA4335.toInt()),
        Triple("Search", R.drawable.ic_search, 0xFFFBBC04.toInt()),
        Triple("Home", R.drawable.ic_home, 0xFF00897B.toInt()),
        Triple("Info", R.drawable.ic_info, 0xFF8E24AA.toInt())
    )

    private fun row(items: List<Triple<String, Int, Int>>, style: NothingPrefs.IconStyle, labels: Boolean = true) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            items.forEach { (l, g, b) ->
                addView(appCell(l, g, b, style, labels), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }

    private fun widget(w: com.nothinglauncher.widgets.NothingWidget, heightDp: Int) =
        AppWidgetHostView(ctx).also { w.onViewCreated(it) } to LinearLayout.LayoutParams(MATCH, dp(heightDp))

    private fun freezeClockWidget(root: View) {
        root.findViewById<EditorialClockView?>(R.id.clockEditorial)?.previewTime = 10 to 9
        root.findViewById<DotMatrixClockView>(R.id.clock)?.previewTime = 10 to 9
        root.findViewById<SecondsTickerView>(R.id.secondsTicker)?.previewSecond = 37
    }

    private fun home(style: NothingPrefs.IconStyle): View {
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(36), dp(16), dp(24))
        }
        widget(ClockWidget(ctx), 196).let { (v, lp) ->
            freezeClockWidget(v)
            column.addView(v, lp)
        }
        widget(BatteryCalendarWidget(ctx), 176).let { (v, lp) ->
            // The renderer has no battery; show a typical level like the v10 showcase.
            v.findViewById<BatteryDotsView>(R.id.battery).level = 78
            column.addView(v, lp.apply { topMargin = dp(12) })
        }
        column.addView(row(apps.take(4), style), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(28) })
        column.addView(row(apps.drop(4), style), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        column.addView(View(ctx), LinearLayout.LayoutParams(MATCH, 0, 1f))
        val dock = row(apps.takeLast(4), style, labels = false).apply {
            background = LiquidGlassDrawable.forDock(ctx, LiquidGlassDrawable.isNight(ctx), dp(28).toFloat())
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        column.addView(
            dock,
            LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        column.addView(
            LayoutInflater.from(ctx).inflate(R.layout.search_container_hotseat, column, false).also { pill ->
                (pill as? com.nothinglauncher.home.HotseatSearchPill)?.refreshAccent()
            },
            LinearLayout.LayoutParams(MATCH, dp(52)).apply { topMargin = dp(12) }
        )
        val stageContainer = backdrop(column) as FrameLayout
        val pipStage = (LayoutInflater.from(ctx).inflate(R.layout.pip_stage_overlay, stageContainer, false)
            as com.nothinglauncher.pip.PipStageOverlay).apply {
            setDockBoundsProviderForTests {
                if (dock.width > 0 && dock.height > 0) {
                    val locC = IntArray(2)
                    val locD = IntArray(2)
                    stageContainer.getLocationInWindow(locC)
                    dock.getLocationInWindow(locD)
                    val l = locD[0] - locC[0]
                    val t = locD[1] - locC[1]
                    android.graphics.Rect(l, t, l + dock.width, t + dock.height)
                } else null
            }
            mascotViewForTests().staticPreview = true
            mascotViewForTests().groundedShadow = true
        }
        stageContainer.addView(pipStage, FrameLayout.LayoutParams(MATCH, MATCH))
        return stageContainer
    }

    @Test
    fun homeMono() = paparazzi.snapshot(home(NothingPrefs.IconStyle.MONO))

    @Test
    fun homeColor() = paparazzi.snapshot(home(NothingPrefs.IconStyle.COLOR))

    /** 3–4 GB phones: flat grid, no glow or light pool. */
    @Test
    fun homeLite() {
        VisualTier.setForTests(VisualTier.Tier.LITE)
        paparazzi.snapshot(home(NothingPrefs.IconStyle.MONO))
    }

    /** The LED clock's power-on scan, frozen just past half way. */
    @Test
    fun clockPowerOn() {
        val home = home(NothingPrefs.IconStyle.MONO)
        fun findEditorial(v: View): EditorialClockView? = v as? EditorialClockView
            ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { findEditorial(g.getChildAt(it)) } }
        fun find(v: View): DotMatrixClockView? = v as? DotMatrixClockView
            ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        findEditorial(home)?.visibility = View.GONE
        val clock = requireNotNull(find(home)) { "no clock on home" }
        clock.visibility = View.VISIBLE
        clock.reveal = 0.58f
        paparazzi.snapshot(home)
    }

    private fun drawerHeaderView(mode: NothingPrefs.DrawerLayoutMode, showScrub: Boolean = true): View {
        NothingPrefs.get(ctx).drawerLayoutMode = mode
        val header = LayoutInflater.from(ctx).inflate(R.layout.nt_drawer_header, null)
        header.findViewById<TextView>(R.id.drawerCount).text = "26"
        (header as? com.nothinglauncher.drawer.DrawerHeader)?.apply {
            showScrubLetter(if (showScrub) "M" else null)
            bindModeTabs()
        }
        return header
    }

    private fun drawerSearchView(): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = LiquidGlassDrawable.forPill(ctx, radiusPx = 25f * density)
        setPadding(dp(18), 0, dp(18), 0)
        addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_search_sm)
        }, LinearLayout.LayoutParams(dp(18), dp(18)))
        addView(TextView(ctx).apply {
            text = ctx.getString(R.string.nt_drawer_search_apps_hint)
            setTextColor(color(R.color.text_tertiary))
            textSize = 15.5f
            setPadding(dp(12), 0, 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun renderDrawerGrid(style: NothingPrefs.IconStyle): View {
        val stage = FrameLayout(ctx).apply {
            background = DotGridDrawable.forTier(ctx)
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(22), 0, 0)
        }
        column.addView(drawerHeaderView(NothingPrefs.DrawerLayoutMode.GRID, showScrub = true), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(drawerSearchView(), LinearLayout.LayoutParams(MATCH, dp(50)).apply { setMargins(dp(20), dp(2), dp(20), dp(20)) })
        val grid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(28), 0) }
        grid.addView(row(apps.take(4), style))
        grid.addView(row(apps.drop(4), style), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })
        column.addView(grid)
        stage.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        val wave = com.nothinglauncher.drawer.DotWaveIndexView(ctx).apply {
            setActiveLetter("M")
        }
        stage.addView(
            wave,
            FrameLayout.LayoutParams(dp(56), MATCH, Gravity.END).apply {
                topMargin = dp(200)
                bottomMargin = dp(40)
            }
        )
        return stage
    }

    @Test
    fun drawer() = paparazzi.snapshot(renderDrawerGrid(NothingPrefs.IconStyle.COLOR))

    @Test
    fun drawerMono() = paparazzi.snapshot(renderDrawerGrid(NothingPrefs.IconStyle.MONO))

    @Test
    fun drawerGroups() {
        val prefs = NothingPrefs.get(ctx)
        val prevMode = prefs.drawerLayoutMode
        try {
            val stage = FrameLayout(ctx).apply {
                background = DotGridDrawable.forTier(ctx)
            }
            val column = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(22), 0, 0)
            }
            column.addView(drawerHeaderView(NothingPrefs.DrawerLayoutMode.CATEGORIES, showScrub = false), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
            column.addView(drawerSearchView(), LinearLayout.LayoutParams(MATCH, dp(50)).apply { setMargins(dp(20), dp(2), dp(20), dp(18)) })

            fun groupCard(title: String, count: String, items: List<Triple<String, Int, Int>>): View =
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    background = LiquidGlassDrawable.forCard(ctx, radiusPx = dp(24).toFloat())
                    setPadding(dp(4), dp(2), dp(4), dp(14))
                    val hdr = LayoutInflater.from(ctx).inflate(R.layout.item_drawer_category, this, false)
                    AccentTheme.tintDot(hdr.findViewById(R.id.catDot), ctx)
                    hdr.findViewById<TextView>(R.id.catTitle).text = title
                    hdr.findViewById<TextView>(R.id.catCount).text = count
                    addView(hdr)
                    addView(row(items, NothingPrefs.IconStyle.MONO), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(6)
                        leftMargin = dp(8)
                        rightMargin = dp(8)
                    })
                }

            column.addView(groupCard(ctx.getString(R.string.nt_cat_media), "4", apps.take(4)), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(16), 0, dp(16), dp(12)) })
            column.addView(groupCard(ctx.getString(R.string.nt_cat_utils), "4", apps.drop(4)), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(16), 0, dp(16), dp(12)) })
            stage.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
            paparazzi.snapshot(stage)
        } finally {
            prefs.drawerLayoutMode = prevMode
        }
    }

    @Test
    fun customizeSheet() {
        val sheet = LayoutInflater.from(ctx).inflate(R.layout.sheet_customize, null)
        Sheets.applySheetSurface(ctx, sheet)
        val dots = sheet.findViewById<LinearLayout>(R.id.customizeAccentDots)
        val label = sheet.findViewById<TextView>(R.id.customizeAccentLabel)
        AccentTheme.populateSwatchStrip(ctx, dots, label, sizeDp = 20, gapDp = 8) {}
        sheet.findViewById<TextView>(R.id.chipIconColor).apply {
            setBackgroundResource(R.drawable.bg_tile_active)
            setTextColor(color(R.color.pill_active_text))
        }
        sheet.findViewById<TextView>(R.id.chipShapeSquircle).apply {
            setBackgroundResource(R.drawable.bg_tile_active)
            setTextColor(color(R.color.pill_active_text))
        }
        sheet.findViewById<TextView>(R.id.chipBgBlack).apply {
            setBackgroundResource(R.drawable.bg_tile_active)
            setTextColor(color(R.color.pill_active_text))
        }
        sheet.findViewById<View>(R.id.themeCardLiquid)?.background =
            LiquidGlassDrawable.forCard(ctx, radiusPx = 18f * ctx.resources.displayMetrics.density, accentStrokeColor = color(R.color.accent_brand))
        sheet.findViewById<View>(R.id.themePreviewGlassChip)?.background = LiquidGlassDrawable.forPill(ctx, radiusPx = 4f * density)
        listOf(
            Triple(R.id.tileWallpaper, R.drawable.ic_wallpaper, R.string.nt_tile_wallpaper),
            Triple(R.id.tileWidgets, R.drawable.nt_ic_apps, R.string.nt_tile_widgets),
            Triple(R.id.tileShare, R.drawable.ic_share, R.string.nt_tile_share),
            Triple(R.id.tileSettings, R.drawable.ic_tune, R.string.nt_tile_preferences)
        ).forEach { (id, icon, lbl) ->
            val tile = sheet.findViewById<View>(id)
            tile.findViewById<ImageView>(R.id.tileIcon).setImageResource(icon)
            tile.findViewById<TextView>(R.id.tileLabel).setText(lbl)
        }
        val stage = FrameLayout(ctx).apply {
            addView(home(NothingPrefs.IconStyle.COLOR))
            addView(View(ctx).apply { setBackgroundColor(0x88000000.toInt()) })
            addView(sheet, FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        }
        paparazzi.snapshot(stage)
    }

    @Test
    fun settings() {
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_settings, null)
        root.findViewById<View>(R.id.settingsRoot).background = DotGridDrawable.forTier(ctx)
        val list = root.findViewById<LinearLayout>(R.id.settingsList)
        val accent = color(R.color.accent_brand)
        SettingsUi.section(list, ctx.getString(R.string.section_home), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_grid), null, listOf("3 × 3", "4 × 4", "5 × 5"), 1) {}
            SettingsUi.switchRow(card, ctx.getString(R.string.setting_seconds), null, true) {}
            SettingsUi.switchRow(card, ctx.getString(R.string.nt_setting_lock_home), null, false) {}
        }
        SettingsUi.section(list, ctx.getString(R.string.nt_section_mindful), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_home_mode), null, listOf(ctx.getString(R.string.nt_mode_auto), ctx.getString(R.string.nt_mode_standard_short), ctx.getString(R.string.nt_mode_work_short), ctx.getString(R.string.nt_mode_zen), ctx.getString(R.string.nt_mode_night)), 0) {}
            SettingsUi.switchRow(card, ctx.getString(R.string.nt_setting_mindful_pause), null, false) {}
        }
        SettingsUi.section(list, ctx.getString(R.string.nt_section_customize), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.choiceRow(card, ctx.getString(R.string.setting_background), null, listOf(ctx.getString(R.string.nt_chip_silk), ctx.getString(R.string.nt_chip_grid), ctx.getString(R.string.bg_black), ctx.getString(R.string.bg_wallpaper)), 0) {}
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_icon_style), null, listOf(ctx.getString(R.string.nt_chip_ink), ctx.getString(R.string.nt_chip_pure), ctx.getString(R.string.nt_chip_matrix), ctx.getString(R.string.nt_chip_glass)), 1) {}
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_icon_shape), null, listOf(ctx.getString(R.string.nt_shape_squircle), ctx.getString(R.string.nt_shape_circle)), 0) {}
        }
        paparazzi.snapshot(root)
    }

    @Test
    fun widgetsShowcase() {
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(36), dp(16), dp(24))
        }
        val weatherCard = LayoutInflater.from(ctx).inflate(R.layout.widget_weather, column, false)
        weatherCard.findViewById<WeatherDotsView>(R.id.weatherView).bind(
            WeatherRepository.Weather(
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
        )
        column.addView(weatherCard, LinearLayout.LayoutParams(MATCH, dp(136)))

        val mediaCard = com.nothinglauncher.widgets.MediaWidget(ctx).createView(AppWidgetHostView(ctx))
        mediaCard.findViewById<TextView>(R.id.mediaTitle).text = "Midnight Echo"
        mediaCard.findViewById<TextView>(R.id.mediaArtist).text = "Ambient Ensemble"
        mediaCard.findViewById<TextView>(R.id.mediaArtist).visibility = View.VISIBLE
        mediaCard.findViewById<MediaDotsView>(R.id.mediaVisualizer).isPlaying = true
        column.addView(mediaCard, LinearLayout.LayoutParams(MATCH, dp(144)).apply { topMargin = dp(10) })

        val bottomRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val timerCard = LayoutInflater.from(ctx).inflate(R.layout.widget_timer, bottomRow, false)
        timerCard.findViewById<DotRingGaugeView>(R.id.timerRing).apply {
            progress01 = 0.72f
            highlightActive = true
            centerText = "18:00"
            subtitle = ""
        }
        timerCard.findViewById<TextView>(R.id.timerActionBtn).text = "25m"
        bottomRow.addView(timerCard, LinearLayout.LayoutParams(0, dp(164), 1f))
        bottomRow.addView(View(ctx), LinearLayout.LayoutParams(dp(12), 1))

        val habitCard = LayoutInflater.from(ctx).inflate(R.layout.widget_habit_matrix, bottomRow, false)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dates = (0 until 12).map { offset ->
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }.let { fmt.format(it.time) }
        }.toSet()
        habitCard.findViewById<TextView>(R.id.habitTitle).text = "Deep work"
        habitCard.findViewById<TextView>(R.id.habitStreak).text = "12d"
        habitCard.findViewById<HabitPegboardView>(R.id.habitGrid).completedDates = dates
        habitCard.findViewById<TextView>(R.id.habitToggle).apply {
            setText(R.string.habit_done)
            setBackgroundResource(R.drawable.bg_pill_white)
            setTextColor(color(R.color.pill_active_text))
        }
        bottomRow.addView(habitCard, LinearLayout.LayoutParams(0, dp(164), 1f))

        column.addView(bottomRow, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        val kineticCard = LayoutInflater.from(ctx).inflate(R.layout.widget_kinetic_matrix, column, false)
        AccentTheme.tintDot(kineticCard.findViewById(R.id.kineticDot), ctx)
        kineticCard.findViewById<TextView>(R.id.kineticModePill).setText(R.string.nt_kinetic_snake)
        kineticCard.findViewById<TextView>(R.id.kineticHint).text =
            ctx.getString(R.string.nt_kinetic_hint_snake, 4)
        kineticCard.findViewById<KineticMatrixView>(R.id.kineticMatrix).apply {
            mode = KineticMatrixView.Mode.SNAKE
            snakeBody.clear()
            listOf(3 to 4, 4 to 4, 5 to 4, 5 to 5, 6 to 5, 7 to 5, 8 to 5).forEach {
                snakeBody.addLast(it)
            }
            snakeFood = 11 to 3
            snakeScore = 4
        }
        column.addView(kineticCard, LinearLayout.LayoutParams(MATCH, dp(128)).apply { topMargin = dp(10) })

        val companionCard = com.nothinglauncher.widgets.CompanionWidget(ctx).createView(AppWidgetHostView(ctx))
        column.addView(companionCard, LinearLayout.LayoutParams(MATCH, dp(102)).apply { topMargin = dp(10) })
        paparazzi.snapshot(backdrop(column))
    }

    @Test
    fun deskHudGlyph() {
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_desk_hud, null)
        root.findViewById<View>(R.id.deskRoot).background = DotGridDrawable.forTier(ctx)
        root.findViewById<View>(R.id.deskCockpitStage).visibility = View.GONE
        root.findViewById<View>(R.id.deskGlyphStage).visibility = View.VISIBLE
        listOf(R.id.deskModeCockpit, R.id.deskModeClock, R.id.deskModeFocus).forEach { id ->
            root.findViewById<TextView>(id).apply {
                setBackgroundResource(R.drawable.bg_pill_outline)
                setTextColor(color(R.color.text_secondary))
            }
        }
        root.findViewById<TextView>(R.id.deskModeGlyph).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            setTextColor(color(R.color.pill_active_text))
        }
        root.findViewById<TextView>(R.id.deskGlyphTime).text = "10:09"
        root.findViewById<GlyphMatrixCanvasView>(R.id.deskGlyphCanvas).apply {
            timerRunning = true
            timerProgress01 = 0.68f
            isAudioActive = true
        }
        root.findViewById<TextView>(R.id.deskGlyphMediaPill).text = "▶ Midnight Echo"
        root.findViewById<TextView>(R.id.deskGlyphTimerPill).text = "▶ 18:00"
        paparazzi.snapshot(root)
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    }
}

class ScreensDarkTest : ScreensTest(night = true)

class ScreensLightTest : ScreensTest(night = false)

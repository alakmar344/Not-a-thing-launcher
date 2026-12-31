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
import androidx.core.view.isVisible
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.nothinglauncher.drawer.DrawerMenuSheet
import com.nothinglauncher.perf.VisualTier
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
 * v28.0 Paparazzi visual showcase for Not a Thing Launcher:
 * Home (frameless Hero, thumb-zone grid, compact centered Search pill above grounded Dock),
 * Drawer Grid (borderless Frequent row + A–Z grid + bottom Search/⋮),
 * Drawer Search (bottom-up matches above IME spacer),
 * Drawer Smart Clusters (2×2 cards), and Drawer Menu sheet (Dark & Light).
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

    @Before
    fun fullTier() = VisualTier.setForTests(VisualTier.Tier.RICH)

    @After
    fun resetTier() = VisualTier.setForTests(null)

    private fun backdrop(child: View): View = FrameLayout(ctx).apply {
        background = DotGridDrawable.forTier(ctx)
        addView(child, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun icon(glyph: Int, bg: Int, style: NothingPrefs.IconStyle, sizeDp: Int = 56): ImageView {
        val fg = ContextCompat.getDrawable(ctx, glyph)!!.mutate().apply { setTint(Color.WHITE) }
        val layers = IconFactory.Layers(ColorDrawable(bg), InsetDrawable(fg, 0.34f), null)
        return ImageView(ctx).apply {
            setImageDrawable(IconFactory.renderLayers(ctx.resources, layers, style, dp(sizeDp)))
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
                textSize = 12.5f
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

    private val extraApps = listOf(
        Triple("Alarms", R.drawable.ic_alarm, 0xFF546E7A.toInt()),
        Triple("Notes", R.drawable.ic_note, 0xFFF4B400.toInt()),
        Triple("Focus", R.drawable.ic_focus, 0xFF4B8E6C.toInt()),
        Triple("Timer", R.drawable.ic_timer, 0xFFD93025.toInt()),
        Triple("Sound", R.drawable.ic_volume, 0xFF5C6BC0.toInt()),
        Triple("Share", R.drawable.ic_share, 0xFF00ACC1.toInt()),
        Triple("Backup", R.drawable.ic_backup, 0xFF795548.toInt()),
        Triple("Voice", R.drawable.ic_mic, 0xFFE53935.toInt())
    )

    private fun row(items: List<Triple<String, Int, Int>>, style: NothingPrefs.IconStyle, labels: Boolean = true) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            items.forEach { (l, g, b) ->
                addView(appCell(l, g, b, style, labels), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }

    private fun bindSampleHero(root: View) {
        root.findViewById<TextView>(R.id.heroDate)?.text = "Sat, Dec 26 · W52"
        root.findViewById<TextView>(R.id.heroClock)?.text = "10:09"
        root.findViewById<View>(R.id.heroAccentDot)?.let { AccentTheme.tintDot(it, ctx) }
        root.findViewById<TextView>(R.id.heroBattery)?.apply {
            isVisible = true
            text = "78%"
        }
        root.findViewById<View>(R.id.heroWeatherSep)?.isVisible = true
        root.findViewById<TextView>(R.id.heroWeather)?.apply {
            isVisible = true
            text = "21° Clear"
        }
        root.findViewById<View>(R.id.heroActiveCueSep)?.isVisible = false
        root.findViewById<TextView>(R.id.heroActiveCue)?.isVisible = false
    }

    private fun home(style: NothingPrefs.IconStyle): View {
        val prefs = NothingPrefs.get(ctx)
        val prevFrameless = prefs.clockFrameless
        val prevPresence = prefs.pipPresenceMode
        prefs.clockFrameless = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.WIDGET_ONLY
        try {
            val column = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(68), dp(20), dp(22))
            }
            val hero = LayoutInflater.from(ctx).inflate(R.layout.widget_hero_glance, column, false).also {
                bindSampleHero(it)
            }
            column.addView(hero, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))

            // Generous inverted negative space separating viewing area (~38%) from thumb interaction zone (~55%).
            column.addView(View(ctx), LinearLayout.LayoutParams(MATCH, 0, 1f))

            column.addView(row(apps.take(4), style), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
            column.addView(row(apps.drop(4), style), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })

            // Compact centered iOS-style Search pill hovering directly above the grounded translucent Dock.
            val pill = LayoutInflater.from(ctx).inflate(R.layout.search_container_hotseat, column, false).also {
                (it as? com.nothinglauncher.home.HotseatSearchPill)?.refreshAccent()
            }
            column.addView(
                pill,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(28)
                }
            )

            val dock = row(apps.takeLast(4), style, labels = false).apply {
                background = LiquidGlassDrawable.forDock(ctx, LiquidGlassDrawable.isNight(ctx), dp(28).toFloat())
                setPadding(dp(8), dp(10), dp(8), dp(10))
            }
            column.addView(
                dock,
                LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) }
            )
            return backdrop(column)
        } finally {
            prefs.clockFrameless = prevFrameless
            prefs.pipPresenceMode = prevPresence
        }
    }

    @Test
    fun homeMono() = paparazzi.snapshot(home(NothingPrefs.IconStyle.MONO))

    @Test
    fun homeColor() = paparazzi.snapshot(home(NothingPrefs.IconStyle.COLOR))

    @Test
    fun homeLite() {
        VisualTier.setForTests(VisualTier.Tier.LITE)
        paparazzi.snapshot(home(NothingPrefs.IconStyle.MONO))
    }

    /** Boxed LED Matrix clock power-on scan (kept accessible in widget picker / Settings). */
    @Test
    fun clockPowerOn() {
        val prefs = NothingPrefs.get(ctx)
        val prev = prefs.clockFrameless
        prefs.clockFrameless = false
        try {
            val column = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(52), dp(18), dp(22))
            }
            val clockHost = AppWidgetHostView(ctx).also { ClockWidget(ctx).onViewCreated(it) }
            clockHost.findViewById<EditorialClockView?>(R.id.clockEditorial)?.visibility = View.GONE
            clockHost.findViewById<DotMatrixClockView>(R.id.clock)?.apply {
                visibility = View.VISIBLE
                previewTime = 10 to 9
                reveal = 0.58f
            }
            clockHost.findViewById<SecondsTickerView>(R.id.secondsTicker)?.apply {
                visibility = View.VISIBLE
                previewSecond = 37
            }
            column.addView(clockHost, LinearLayout.LayoutParams(MATCH, dp(196)))
            column.addView(View(ctx), LinearLayout.LayoutParams(MATCH, 0, 1f))
            column.addView(row(apps.take(4), NothingPrefs.IconStyle.MONO))
            column.addView(row(apps.drop(4), NothingPrefs.IconStyle.MONO), LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })
            val dock = row(apps.takeLast(4), NothingPrefs.IconStyle.MONO, labels = false).apply {
                background = LiquidGlassDrawable.forDock(ctx, LiquidGlassDrawable.isNight(ctx), dp(28).toFloat())
                setPadding(dp(8), dp(10), dp(8), dp(10))
            }
            column.addView(dock, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(24) })
            paparazzi.snapshot(backdrop(column))
        } finally {
            prefs.clockFrameless = prev
        }
    }

    private fun bottomDrawerSearchCapsule(
        queryText: String? = null,
        showClear: Boolean = false,
        focused: Boolean = false
    ): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val stroke = if (focused) AccentTheme.accentColor(ctx) else 0
        background = LiquidGlassDrawable.forPill(
            ctx,
            darkMode = LiquidGlassDrawable.isNight(ctx),
            radiusPx = dp(26).toFloat(),
            accentStrokeColor = stroke
        )
        setPadding(dp(18), 0, dp(8), 0)
        addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_search_sm)
            setColorFilter(color(R.color.text_secondary))
        }, LinearLayout.LayoutParams(dp(18), dp(18)))
        addView(TextView(ctx).apply {
            text = queryText ?: ctx.getString(R.string.nt_drawer_search_apps_hint)
            setTextColor(color(if (queryText != null) R.color.text_primary else R.color.text_tertiary))
            textSize = 15.5f
            setPadding(dp(12), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageView(ctx).apply {
            setImageResource(if (showClear) R.drawable.ic_close else R.drawable.ic_more_vert)
            setColorFilter(color(R.color.text_primary))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
    }

    private fun renderDrawerGrid(style: NothingPrefs.IconStyle): View {
        val stage = FrameLayout(ctx).apply {
            background = DotGridDrawable.forTier(ctx)
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(20), 0, 0)
        }
        // Minimal whisper grabber handle only — zero stacked masthead chrome!
        column.addView(
            LayoutInflater.from(ctx).inflate(R.layout.nt_drawer_header, column, false),
            LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // Borderless Frequent row (top 4 apps) + whisper 0.5dp hairline divider.
        val frequentWrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(6))
        }
        frequentWrap.addView(row(apps.take(4), style))
        frequentWrap.addView(View(ctx).apply {
            alpha = 0.72f
            setBackgroundColor(color(R.color.hairline_strong))
        }, LinearLayout.LayoutParams(MATCH, dp(1).coerceAtLeast(1)).apply {
            setMargins(dp(14), dp(14), dp(14), dp(10))
        })
        column.addView(frequentWrap)

        // Clean vertical A–Z grid directly beneath the hairline.
        val grid = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(6), dp(14), 0)
        }
        val gridRows = listOf(extraApps.take(4), apps.take(4), apps.drop(4), extraApps.drop(4))
        gridRows.forEachIndexed { i, items ->
            grid.addView(
                row(items, style),
                LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (i > 0) topMargin = dp(20)
                }
            )
        }
        column.addView(grid, LinearLayout.LayoutParams(MATCH, 0, 1f))
        stage.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))

        // Whisper-faint resting right-edge hairline scrubber.
        stage.addView(
            com.nothinglauncher.drawer.DotWaveIndexView(ctx),
            FrameLayout.LayoutParams(dp(40), MATCH, Gravity.END).apply {
                topMargin = dp(48)
                bottomMargin = dp(96)
            }
        )

        // Single bottom-anchored Search + ⋮ capsule in the thumb zone.
        stage.addView(
            bottomDrawerSearchCapsule(),
            FrameLayout.LayoutParams(MATCH, dp(52), Gravity.BOTTOM).apply {
                setMargins(dp(20), 0, dp(20), dp(22))
            }
        )
        return stage
    }

    @Test
    fun drawer() = paparazzi.snapshot(renderDrawerGrid(NothingPrefs.IconStyle.COLOR))

    @Test
    fun drawerMono() = paparazzi.snapshot(renderDrawerGrid(NothingPrefs.IconStyle.MONO))

    @Test
    fun drawerSearch() {
        val stage = FrameLayout(ctx).apply {
            addView(renderDrawerGrid(NothingPrefs.IconStyle.MONO))
            addView(View(ctx).apply {
                setBackgroundColor(if (night) 0xFF07080A.toInt() else 0xFFF4F3EE.toInt())
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        val searchColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
        }

        // Secondary command card above matches (bottom-up flow).
        val cmdCard = LayoutInflater.from(ctx).inflate(R.layout.item_search_command, searchColumn, false).apply {
            findViewById<TextView>(R.id.cmdBadge).text = "WEB"
            findViewById<TextView>(R.id.cmdTitle).text = "Search web for “spot”"
            findViewById<TextView>(R.id.cmdSubtitle).text = "Open default browser"
        }
        searchColumn.addView(cmdCard, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(16), 0, dp(16), dp(6))
        })

        // Secondary app match above best match.
        val secondMatch = LayoutInflater.from(ctx).inflate(R.layout.item_drawer_search_app, searchColumn, false).apply {
            findViewById<View>(R.id.searchAppDivider).isVisible = true
            findViewById<ImageView>(R.id.searchAppIcon).setImageDrawable(
                icon(R.drawable.ic_search, 0xFFFBBC04.toInt(), NothingPrefs.IconStyle.MONO, 42).drawable
            )
            findViewById<TextView>(R.id.searchAppTitle).text = "Spotlights"
            findViewById<View>(R.id.searchAppAction).isVisible = false
        }
        searchColumn.addView(secondMatch)

        // Best match sits right above the thumb-anchored Search capsule.
        val bestMatch = LayoutInflater.from(ctx).inflate(R.layout.item_drawer_search_app, searchColumn, false).apply {
            findViewById<View>(R.id.searchAppDivider).isVisible = false
            findViewById<ImageView>(R.id.searchAppIcon).setImageDrawable(
                icon(R.drawable.ic_play, 0xFF1DB954.toInt(), NothingPrefs.IconStyle.MONO, 42).drawable
            )
            findViewById<TextView>(R.id.searchAppTitle).text = "Spotify"
            findViewById<TextView>(R.id.searchAppAction).apply {
                isVisible = true
                setTextColor(AccentTheme.accentColor(ctx))
            }
        }
        searchColumn.addView(bestMatch)

        searchColumn.addView(
            bottomDrawerSearchCapsule(queryText = "spot", showClear = true, focused = true),
            LinearLayout.LayoutParams(MATCH, dp(52)).apply {
                setMargins(dp(20), dp(10), dp(20), dp(12))
            }
        )

        // Calm mock IME spacer showing thumb-zone anchoring above the keyboard.
        val imeSpacer = FrameLayout(ctx).apply {
            setBackgroundColor(if (night) 0xFF121419.toInt() else 0xFFE5E3DC.toInt())
            addView(TextView(ctx).apply {
                text = "Keyboard"
                setTextColor(color(R.color.text_tertiary))
                textSize = 12.5f
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        searchColumn.addView(imeSpacer, LinearLayout.LayoutParams(MATCH, dp(236)))

        stage.addView(searchColumn, FrameLayout.LayoutParams(MATCH, MATCH))
        paparazzi.snapshot(stage)
    }

    @Test
    fun drawerGroups() {
        val stage = FrameLayout(ctx).apply {
            background = DotGridDrawable.forTier(ctx)
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(20), 0, 0)
        }
        column.addView(
            LayoutInflater.from(ctx).inflate(R.layout.nt_drawer_header, column, false),
            LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        fun bindSide(
            card: View,
            titleView: TextView,
            iconViews: List<ImageView>,
            fourthIcon: ImageView,
            miniQuad: View,
            miniIcons: List<ImageView>,
            title: String,
            clusterApps: List<Triple<String, Int, Int>>
        ) {
            card.background = LiquidGlassDrawable.forCard(ctx, radiusPx = dp(24).toFloat())
            titleView.text = title
            iconViews.forEachIndexed { idx, iv ->
                val a = clusterApps[idx]
                iv.setImageDrawable(icon(a.second, a.third, NothingPrefs.IconStyle.MONO, 52).drawable)
            }
            if (clusterApps.size > 4) {
                fourthIcon.isVisible = false
                miniQuad.isVisible = true
                miniIcons.forEachIndexed { idx, mv ->
                    val a = clusterApps.getOrNull(3 + idx)
                    if (a != null) {
                        mv.isVisible = true
                        mv.setImageDrawable(icon(a.second, a.third, NothingPrefs.IconStyle.MONO, 24).drawable)
                    } else {
                        mv.visibility = View.INVISIBLE
                    }
                }
            } else {
                miniQuad.isVisible = false
                fourthIcon.isVisible = true
                val a = clusterApps[3]
                fourthIcon.setImageDrawable(icon(a.second, a.third, NothingPrefs.IconStyle.MONO, 52).drawable)
            }
        }

        val clustersWrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), 0)
        }
        val pairs = listOf(
            Pair("Media" to (apps.take(4) + extraApps.take(3)), "Communication" to (apps.drop(4) + extraApps.drop(4).take(2))),
            Pair("Productivity" to extraApps.take(4), "Utilities" to (extraApps.drop(4) + apps.take(2)))
        )
        for ((leftPair, rightPair) in pairs) {
            val pairView = LayoutInflater.from(ctx).inflate(R.layout.item_drawer_cluster_pair, clustersWrap, false)
            bindSide(
                pairView.findViewById(R.id.clusterLeftCard),
                pairView.findViewById(R.id.clusterLeftTitle),
                listOf(pairView.findViewById(R.id.clusterLeftIcon0), pairView.findViewById(R.id.clusterLeftIcon1), pairView.findViewById(R.id.clusterLeftIcon2)),
                pairView.findViewById(R.id.clusterLeftIcon3),
                pairView.findViewById(R.id.clusterLeftMiniQuad),
                listOf(pairView.findViewById(R.id.clusterLeftMini0), pairView.findViewById(R.id.clusterLeftMini1), pairView.findViewById(R.id.clusterLeftMini2), pairView.findViewById(R.id.clusterLeftMini3)),
                leftPair.first,
                leftPair.second
            )
            bindSide(
                pairView.findViewById(R.id.clusterRightCard),
                pairView.findViewById(R.id.clusterRightTitle),
                listOf(pairView.findViewById(R.id.clusterRightIcon0), pairView.findViewById(R.id.clusterRightIcon1), pairView.findViewById(R.id.clusterRightIcon2)),
                pairView.findViewById(R.id.clusterRightIcon3),
                pairView.findViewById(R.id.clusterRightMiniQuad),
                listOf(pairView.findViewById(R.id.clusterRightMini0), pairView.findViewById(R.id.clusterRightMini1), pairView.findViewById(R.id.clusterRightMini2), pairView.findViewById(R.id.clusterRightMini3)),
                rightPair.first,
                rightPair.second
            )
            clustersWrap.addView(pairView)
        }
        column.addView(clustersWrap)
        stage.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        stage.addView(
            bottomDrawerSearchCapsule(),
            FrameLayout.LayoutParams(MATCH, dp(52), Gravity.BOTTOM).apply {
                setMargins(dp(20), 0, dp(20), dp(22))
            }
        )
        paparazzi.snapshot(stage)
    }

    @Test
    fun drawerMenu() {
        val prefs = NothingPrefs.get(ctx)
        val prevMode = prefs.drawerLayoutMode
        prefs.drawerLayoutMode = NothingPrefs.DrawerLayoutMode.GRID
        try {
            val menu = LayoutInflater.from(ctx).inflate(R.layout.sheet_drawer_menu, null)
            Sheets.applySheetSurface(ctx, menu)
            DrawerMenuSheet.bind(menu, visibleAppCount = 48)
            val stage = FrameLayout(ctx).apply {
                addView(renderDrawerGrid(NothingPrefs.IconStyle.MONO))
                addView(View(ctx).apply { setBackgroundColor(0x88000000.toInt()) })
                addView(menu, FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
            }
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
        sheet.findViewById<TextView>(R.id.customizeFrostLabel)?.text =
            ctx.getString(R.string.nt_customize_frost_fmt, 70)
        sheet.findViewById<com.google.android.material.slider.Slider>(R.id.customizeFrostSlider)?.value = 70f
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
        val searchPill = TextView(ctx).apply {
            text = ctx.getString(R.string.nt_settings_search_hint)
            textSize = 14f
            setTextColor(color(R.color.text_tertiary))
            background = LiquidGlassDrawable.forPill(ctx, radiusPx = dp(24).toFloat())
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        list.addView(searchPill)
        SettingsUi.section(list, ctx.getString(R.string.section_home), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_grid), null, listOf("3 × 3", "4 × 4", "5 × 5"), 1) {}
            SettingsUi.switchRow(card, ctx.getString(R.string.nt_setting_clock_frameless), null, true) {}
            SettingsUi.switchRow(card, ctx.getString(R.string.setting_seconds), null, false) {}
        }
        SettingsUi.section(list, ctx.getString(R.string.nt_section_clean_debloat), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.actionRow(card, ctx.getString(R.string.nt_setting_instant_declutter), ctx.getString(R.string.nt_setting_instant_declutter_sub)) {}
            SettingsUi.actionRow(card, ctx.getString(R.string.nt_setting_deep_debloat), ctx.getString(R.string.nt_setting_deep_debloat_sub)) {}
        }
        SettingsUi.section(list, ctx.getString(R.string.nt_section_customize), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.actionRow(card, ctx.getString(R.string.nt_pixel_lab_title), ctx.getString(R.string.nt_pixel_lab_sub)) {}
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_icon_style), null, listOf(ctx.getString(R.string.nt_chip_ink), ctx.getString(R.string.nt_chip_pure), ctx.getString(R.string.nt_chip_matrix), ctx.getString(R.string.nt_chip_glass)), 1) {}
            SettingsUi.choiceRow(card, ctx.getString(R.string.nt_setting_icon_shape), null, listOf(ctx.getString(R.string.nt_shape_squircle), ctx.getString(R.string.nt_shape_circle)), 0) {}
        }
        SettingsUi.section(list, ctx.getString(R.string.nt_section_mindful), accent)
        SettingsUi.card(list).also { card ->
            SettingsUi.switchRow(card, ctx.getString(R.string.nt_setting_mindful_pause), null, false) {}
        }
        paparazzi.snapshot(root)
    }

    @Test
    fun widgetsShowcase() {
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(18))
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
        column.addView(weatherCard, LinearLayout.LayoutParams(MATCH, dp(130)))

        val mediaCard = com.nothinglauncher.widgets.MediaWidget(ctx).createView(AppWidgetHostView(ctx))
        mediaCard.findViewById<TextView>(R.id.mediaTitle).text = "Midnight Echo"
        mediaCard.findViewById<TextView>(R.id.mediaArtist).text = "Ambient Ensemble"
        mediaCard.findViewById<TextView>(R.id.mediaArtist).visibility = View.VISIBLE
        mediaCard.findViewById<MediaDotsView>(R.id.mediaVisualizer).isPlaying = true
        column.addView(mediaCard, LinearLayout.LayoutParams(MATCH, dp(136)).apply { topMargin = dp(8) })

        val bottomRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val timerCard = LayoutInflater.from(ctx).inflate(R.layout.widget_timer, bottomRow, false)
        timerCard.findViewById<DotRingGaugeView>(R.id.timerRing).apply {
            progress01 = 0.72f
            highlightActive = true
            centerText = "18:00"
            subtitle = ""
        }
        timerCard.findViewById<TextView>(R.id.timerActionBtn).text = "25m"
        bottomRow.addView(timerCard, LinearLayout.LayoutParams(0, dp(144), 1f))
        bottomRow.addView(View(ctx), LinearLayout.LayoutParams(dp(10), 1))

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
        bottomRow.addView(habitCard, LinearLayout.LayoutParams(0, dp(144), 1f))

        column.addView(bottomRow, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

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
        column.addView(kineticCard, LinearLayout.LayoutParams(MATCH, dp(106)).apply { topMargin = dp(8) })

        val v0Row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val awayCard = com.nothinglauncher.widgets.AwayTimeWidget(ctx).createView(AppWidgetHostView(ctx))
        val collectorCard = com.nothinglauncher.widgets.CollectorWidget(ctx).createView(AppWidgetHostView(ctx))
        val quickTileCard = com.nothinglauncher.widgets.QuickTile1x1Widget(ctx).createView(AppWidgetHostView(ctx))
        v0Row.addView(awayCard, LinearLayout.LayoutParams(0, dp(112), 1.6f))
        v0Row.addView(View(ctx), LinearLayout.LayoutParams(dp(8), 1))
        v0Row.addView(collectorCard, LinearLayout.LayoutParams(0, dp(112), 1.5f))
        v0Row.addView(View(ctx), LinearLayout.LayoutParams(dp(8), 1))
        v0Row.addView(quickTileCard, LinearLayout.LayoutParams(dp(80), dp(112)))
        column.addView(v0Row, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        val companionCard = com.nothinglauncher.widgets.CompanionWidget(ctx).createView(AppWidgetHostView(ctx))
        column.addView(companionCard, LinearLayout.LayoutParams(MATCH, dp(88)).apply { topMargin = dp(8) })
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

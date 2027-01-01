package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.Intents
import com.nothinglauncher.MediaArtDotsView
import com.nothinglauncher.MediaDotsView
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.perf.VisualTier
import java.util.Locale

/**
 * Now playing + transport controls + Bayer halftone dot-matrix album art + output route pill.
 */
class MediaWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_media
    override val descriptionRes = R.string.element_media_sub
    override val previewRes = R.drawable.preview_widget_media
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 3
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_media_player, host, false)
        val dot = root.findViewById<View>(R.id.mediaDot)
        val label = root.findViewById<TextView>(R.id.mediaLabel)
        val route = root.findViewById<TextView>(R.id.mediaRoute)
        val title = root.findViewById<TextView>(R.id.mediaTitle)
        val artist = root.findViewById<TextView>(R.id.mediaArtist)
        val artView = root.findViewById<MediaArtDotsView>(R.id.mediaArtDots)
        val coverView = root.findViewById<ImageView?>(R.id.mediaCoverArt)?.apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val r = 14f * view.resources.displayMetrics.density
                    outline.setRoundRect(0, 0, view.width, view.height, r)
                }
            }
        }
        val visualizer = root.findViewById<MediaDotsView>(R.id.mediaVisualizer)
        val playPause = root.findViewById<ImageView>(R.id.mediaPlayPause)
        val next = root.findViewById<ImageView>(R.id.mediaNext)
        val prev = root.findViewById<ImageView>(R.id.mediaPrev)
        val useHalftone = VisualTier.current(ctx) != VisualTier.Tier.LITE
        var lastVinylKey: Long = 0L
        var cachedVinyl: Bitmap? = null
        var lastAuraKey: Int = 0
        var lastAuraDrawable: GradientDrawable? = null

        fun apply(state: MediaSessionRepository.State) {
            // Unwrap any prior aura LayerDrawable so AccentTheme can reuse the underlying LucentSurfaceDrawable cleanly.
            (root.background as? LayerDrawable)?.getDrawable(0)?.let { root.background = it }
            AccentTheme.applyWidgetSurface(root, ctx, "media", defaultLight = false)
            val baseSurfaceBg = root.background
            val sc = AccentTheme.surfaceColors(ctx, "media", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            AccentTheme.tintDot(dot, ctx)
            label.setTextColor(sc.textSecondary)
            route.setTextColor(sc.textSecondary)
            title.setTextColor(sc.textPrimary)
            artist.setTextColor(sc.textSecondary)
            visualizer.accentColor = accent
            visualizer.applySurfaceColors(sc)
            artView.accentColor = accent
            artView.applySurfaceColors(sc)

            val canControl = state.permissionGranted && state.hasSession
            val cleanRoute = state.outputRoute.lowercase(Locale.getDefault())
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
            label.setText(if (state.permissionGranted) R.string.media_label else R.string.media_label_empty)
            label.isVisible = !canControl
            dot.isVisible = false
            route.text = if (canControl) cleanRoute else ""
            route.isVisible = canControl && state.outputRoute.isNotBlank()
            title.text = when {
                !state.permissionGranted -> ctx.getString(R.string.media_permission_needed)
                !state.hasSession -> ctx.getString(R.string.media_no_session)
                state.title.isBlank() -> ctx.getString(R.string.media_connect_hint)
                else -> state.title
            }
            artist.text = if (canControl) state.artist else ""
            artist.isVisible = canControl && state.artist.isNotBlank()
            val preferCover = NothingPrefs.get(ctx).iconStyle != NothingPrefs.IconStyle.MONO &&
                NothingPrefs.get(ctx).iconStyle != NothingPrefs.IconStyle.DOTS
            val hasBmp = canControl && state.artBitmap != null && preferCover
            val hasDots = useHalftone && canControl && !hasBmp && state.artHalftone != null
            if (hasBmp) {
                coverView?.isVisible = true
                coverView?.setImageBitmap(state.artBitmap)
                artView.isVisible = false
            } else if (hasDots) {
                coverView?.isVisible = false
                artView.isVisible = true
                artView.matrix = state.artHalftone
            } else {
                coverView?.isVisible = true
                val vKey = (accent.toLong() shl 32) xor (sc.textPrimary.toLong() and 0xFFFFFFFFL)
                val vinyl = cachedVinyl?.takeIf { lastVinylKey == vKey && !it.isRecycled }
                    ?: buildVinylCover(accent, sc.textPrimary).also {
                        cachedVinyl = it
                        lastVinylKey = vKey
                    }
                coverView?.setImageBitmap(vinyl)
                artView.isVisible = false
            }
            if (canControl && state.artAccentColor != 0 && useHalftone) {
                val isDarkSurface = Color.luminance(sc.textPrimary) > 0.5f
                val glowAlpha = if (isDarkSurface) 0x22 else 0x16
                val wash = Color.argb(glowAlpha, Color.red(state.artAccentColor), Color.green(state.artAccentColor), Color.blue(state.artAccentColor))
                val aura = if (lastAuraKey == wash && lastAuraDrawable != null) {
                    lastAuraDrawable!!
                } else {
                    val r = ctx.resources.getDimension(R.dimen.tile_radius)
                    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(wash, 0x00000000)).apply {
                        cornerRadius = r
                    }.also {
                        lastAuraKey = wash
                        lastAuraDrawable = it
                    }
                }
                if (baseSurfaceBg != null) {
                    root.background = LayerDrawable(arrayOf(baseSurfaceBg, aura))
                }
            }
            visualizer.isPlaying = canControl && state.isPlaying
            visualizer.isVisible = canControl || !useHalftone
            playPause.setImageResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            playPause.contentDescription = ctx.getString(
                if (state.isPlaying) R.string.media_pause_cd else R.string.media_play_cd
            )
            listOf(playPause, next, prev).forEach {
                it.isEnabled = canControl
                it.alpha = if (canControl) 1f else 0.4f
            }
            next.imageTintList = android.content.res.ColorStateList.valueOf(sc.textPrimary)
            prev.imageTintList = android.content.res.ColorStateList.valueOf(sc.textPrimary)
            playPause.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(sc.textPrimary)
            }
            playPause.imageTintList = android.content.res.ColorStateList.valueOf(
                com.nothinglauncher.core.design.DesignTokens.ensureReadableText(sc.surfaceBg, sc.textPrimary)
            )
        }

        val prefs = com.nothinglauncher.NothingPrefs.get(ctx)
        val listener: (MediaSessionRepository.State) -> Unit = { state ->
            if (root.isAttachedToWindow) apply(state)
        }
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_ACCENT_PALETTE,
                NothingPrefs.K_FOCUS_MODE,
                NothingPrefs.K_WIDGET_SURFACES,
                NothingPrefs.K_HOME_MODE,
                NothingPrefs.K_AUTO_SCHEDULE_MODES,
                NothingPrefs.K_ULTRA_ECO,
                "v13_icon_style" -> if (root.isAttachedToWindow) apply(MediaSessionRepository.state)
            }
        }
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                prefs.addListener(prefListener)
                stateSub?.unsubscribe()
                stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ICONS,
                    com.nothinglauncher.core.LauncherStateStore.Topic.FONT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.CORNER,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ECO,
                ) {
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) apply(MediaSessionRepository.state) }
                }
                MediaSessionRepository.start(ctx.applicationContext)
                apply(MediaSessionRepository.addListener(listener))
            }

            override fun onViewDetachedFromWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = null
                prefs.removeListener(prefListener)
                MediaSessionRepository.removeListener(listener)
            }
        })
        apply(MediaSessionRepository.state)

        com.nothinglauncher.Tactile.press(root, 0.985f)
        root.setOnClickListener {
            val state = MediaSessionRepository.state
            when {
                !state.permissionGranted -> Intents.openNotificationAccess(it.context, it)
                state.packageName.isNotBlank() -> Intents.openApp(it.context, state.packageName, it)
            }
        }
        com.nothinglauncher.Tactile.press(playPause, 0.92f, tickOnUp = false)
        com.nothinglauncher.Tactile.press(next, 0.90f)
        com.nothinglauncher.Tactile.press(prev, 0.90f)
        playPause.setOnClickListener {
            com.nothinglauncher.Tactile.confirm(it)
            MediaSessionRepository.playPause()
        }
        next.setOnClickListener {
            com.nothinglauncher.Tactile.tick(it)
            MediaSessionRepository.next()
        }
        prev.setOnClickListener {
            com.nothinglauncher.Tactile.tick(it)
            MediaSessionRepository.previous()
        }
        return root
    }

    private fun buildVinylCover(accent: Int, ink: Int): Bitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val isDark = Color.luminance(ink) > 0.45f
        val darkTone = if (isDark) 0xFF212430.toInt() else 0xFFEBE8DE.toInt()
        val botTone = if (isDark) 0xFF14161E.toInt() else 0xFFDCD8CC.toInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(
            0f, 0f, s.toFloat(), s.toFloat(),
            darkTone, botTone, android.graphics.Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p)
        p.shader = null
        val cx = s * 0.5f
        val cy = s * 0.5f
        p.color = Color.argb(0x2A, Color.red(accent), Color.green(accent), Color.blue(accent))
        c.drawCircle(cx, cy, s * 0.42f, p)
        p.color = if (isDark) 0xFF0E1016.toInt() else 0xFF20222A.toInt()
        c.drawCircle(cx, cy, s * 0.35f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f
        p.color = Color.argb(0x38, Color.red(ink), Color.green(ink), Color.blue(ink))
        c.drawCircle(cx, cy, s * 0.28f, p)
        c.drawCircle(cx, cy, s * 0.21f, p)
        p.style = Paint.Style.FILL
        p.color = accent
        c.drawCircle(cx, cy, s * 0.13f, p)
        p.color = darkTone
        c.drawCircle(cx, cy, s * 0.042f, p)
        return bmp
    }
}

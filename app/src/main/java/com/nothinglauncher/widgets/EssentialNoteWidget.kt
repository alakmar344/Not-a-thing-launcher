package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.VoiceMemoRepository

/**
 * Essential Note & Voice Memo Tile (2x2 or 4x2): synced live with Essential Space.
 * Tap note to edit right from home; tap play pill to play the newest voice memo.
 */
class EssentialNoteWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_note
    override val descriptionRes = R.string.element_note_sub
    override val previewRes = R.drawable.preview_widget_note
    override val spanX = 2
    override val spanY = 2
    override val minSpanX = 2
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_essential_note, host, false)
        val appCtx = ctx.applicationContext ?: ctx
        val dot = root.findViewById<View>(R.id.noteWidgetDot)
        val title = root.findViewById<TextView?>(R.id.noteWidgetTitle)
        val body = root.findViewById<TextView>(R.id.noteWidgetBody)
        val memoChip = root.findViewById<View>(R.id.noteWidgetMemoChip)
        val memoIcon = root.findViewById<ImageView>(R.id.noteWidgetMemoIcon)
        val memoText = root.findViewById<TextView>(R.id.noteWidgetMemoText)
        var latestMemo: VoiceMemoRepository.Memo? = null
        var memoQueryGen = 0
        var memoLoaded = false

        fun applyMemoChip(latest: VoiceMemoRepository.Memo?) {
            latestMemo = latest
            memoChip.isVisible = latest != null
            if (latest != null) {
                val playing = VoiceMemoRepository.activePlayingPath == latest.file.absolutePath
                memoIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
                memoIcon.contentDescription = ctx.getString(
                    if (playing) R.string.media_pause_cd else R.string.media_play_cd
                )
                memoText.text = latest.label
            }
        }

        fun bind(refreshMemos: Boolean = false) {
            AccentTheme.applyWidgetSurface(root, ctx, "note", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "note", defaultLight = false)
            AccentTheme.tintDot(dot, ctx, sc)
            title?.setTextColor(sc.textSecondary)
            val txt = prefs.essentialNote
            body.text = if (txt.isBlank()) ctx.getString(R.string.note_empty_hint) else txt
            body.setTextColor(if (txt.isBlank()) sc.textSecondary else sc.textPrimary)
            AccentTheme.applySurfacePill(memoText, sc, active = false)
            memoText.background = null
            (memoText.parent as? View)?.let { pill ->
                pill.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * ctx.resources.displayMetrics.density
                    val stroke = android.graphics.Color.argb(
                        0x55,
                        android.graphics.Color.red(sc.textPrimary),
                        android.graphics.Color.green(sc.textPrimary),
                        android.graphics.Color.blue(sc.textPrimary)
                    )
                    setStroke((0.9f * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1), stroke)
                }
            }
            memoIcon.setColorFilter(sc.textPrimary)

            applyMemoChip(latestMemo)
            if (refreshMemos || !memoLoaded) {
                memoLoaded = true
                val gen = ++memoQueryGen
                com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                    val latest = VoiceMemoRepository.listMemos(appCtx).firstOrNull()
                    root.post {
                        if (root.isAttachedToWindow && gen == memoQueryGen) {
                            applyMemoChip(latest)
                        }
                    }
                }
            }
        }

        val memoListener: () -> Unit = { if (root.isAttachedToWindow) bind(refreshMemos = true) }
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null

        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.NOTE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.MODE
                ) {
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bind(refreshMemos = false) }
                }
                VoiceMemoRepository.addListener(memoListener)
                bind(refreshMemos = true)
            }

            override fun onViewDetachedFromWindow(v: View) {
                memoQueryGen++
                stateSub?.unsubscribe()
                stateSub = null
                VoiceMemoRepository.removeListener(memoListener)
            }
        })

        root.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                ctx,
                ctx.getString(R.string.essential_note_title),
                ctx.getString(R.string.quick_note_hint),
                prefs.essentialNote,
                maxLength = 2000
            ) { updated ->
                prefs.essentialNote = updated
                bind(refreshMemos = false)
            }
        }

        memoChip.setOnClickListener {
            val latest = latestMemo ?: VoiceMemoRepository.listMemos(appCtx).firstOrNull() ?: return@setOnClickListener
            Tactile.confirm(it)
            VoiceMemoRepository.togglePlayback(latest)
            bind(refreshMemos = true)
        }

        bind(refreshMemos = false)
        return root
    }
}

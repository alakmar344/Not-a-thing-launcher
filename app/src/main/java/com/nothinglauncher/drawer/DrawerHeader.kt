package com.nothinglauncher.drawer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Process
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.android.launcher3.Insettable
import com.android.launcher3.Launcher
import com.android.launcher3.allapps.AllAppsStore
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.IconFactory
import com.nothinglauncher.Intents
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.settings.NothingSettingsActivity

/**
 * Redesigned v27.6 App Drawer masthead:
 * - Subtle centered modal-sheet grabber cue
 * - Bold editorial title + tabular count badge + inline scrub badge
 * - Paired 38dp optical utility discs (Hidden Vault + Preferences)
 * - Visible 3-way segmented mode bar (Grid · List · Groups)
 * - Calm uniform-slot Recent apps tray using themed [NothingIconLogic.drawableForInfo] icons
 */
class DrawerHeader @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs), Insettable {

    private val listener = AllAppsStore.OnUpdateListener {
        updateCount()
        bindRecents()
    }
    private var stateSub: LauncherStateStore.Subscription? = null
    private var store: AllAppsStore? = null

    override fun onFinishInflate() {
        super.onFinishInflate()
        findViewById<MascotView?>(R.id.drawerMascot)?.apply {
            onMascotTap = { PipCompanionSheet.show(context) }
            onMascotLongPress = { PipCompanionSheet.show(context) }
        }
        findViewById<View>(R.id.drawerSettings).setOnClickListener {
            Intents.start(context, Intent(context, NothingSettingsActivity::class.java), it)
        }
        findViewById<View>(R.id.drawerDesk)?.setOnClickListener {
            Tactile.confirm(it)
            com.nothinglauncher.DeskHudActivity.launch(context)
        }
        findViewById<View>(R.id.drawerVault)?.setOnClickListener {
            val appsView = try {
                Launcher.getLauncher(context).appsView as? NothingAllAppsContainerView
            } catch (_: RuntimeException) {
                null
            }
            appsView?.openVault() ?: HiddenVaultSheet.openWithAuth(context) { }
        }
        fun selectMode(mode: NothingPrefs.DrawerLayoutMode, anchor: View) {
            val prefs = NothingPrefs.get(context)
            if (prefs.drawerLayoutMode != mode) {
                Tactile.tick(anchor)
                prefs.drawerLayoutMode = mode
                bindModeTabs()
                try {
                    (Launcher.getLauncher(context).appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
                } catch (_: RuntimeException) {}
            }
        }
        findViewById<View?>(R.id.drawerModeGrid)?.setOnClickListener {
            selectMode(NothingPrefs.DrawerLayoutMode.GRID, it)
        }
        findViewById<View?>(R.id.drawerModeList)?.setOnClickListener {
            selectMode(NothingPrefs.DrawerLayoutMode.LIST, it)
        }
        findViewById<View?>(R.id.drawerModeGroups)?.setOnClickListener {
            selectMode(NothingPrefs.DrawerLayoutMode.CATEGORIES, it)
        }
        bindModeTabs()
    }

    override fun setInsets(insets: Rect) {
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = insets.top
            it.leftMargin = insets.left
            it.rightMargin = insets.right
            layoutParams = it
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        findViewById<MascotView?>(R.id.drawerMascot)?.let {
            PipInteractions.register(it, PipInteractions.Scope.DRAWER)
        }
        store = try {
            Launcher.getLauncher(context).appsView.appsStore.also { it.addUpdateListener(listener) }
        } catch (_: RuntimeException) {
            null
        }
        stateSub?.unsubscribe()
        stateSub = LauncherStateStore.subscribe(
            LauncherStateStore.Topic.DRAWER,
            LauncherStateStore.Topic.RECENTS,
            LauncherStateStore.Topic.PIP,
            LauncherStateStore.Topic.HIDDEN_APPS,
            LauncherStateStore.Topic.ICONS,
            LauncherStateStore.Topic.LABELS,
            LauncherStateStore.Topic.THEME,
            LauncherStateStore.Topic.ACCENT,
            LauncherStateStore.Topic.MODE
        ) { topics ->
            post {
                if (!isAttachedToWindow) return@post
                if (LauncherStateStore.Topic.HIDDEN_APPS in topics) updateCount()
                bindModeTabs()
                bindMascot()
                if (LauncherStateStore.Topic.RECENTS in topics ||
                    LauncherStateStore.Topic.ICONS in topics ||
                    LauncherStateStore.Topic.HIDDEN_APPS in topics ||
                    LauncherStateStore.Topic.LABELS in topics
                ) {
                    bindRecents()
                }
            }
        }
        refresh()
    }

    fun refresh() {
        updateCount()
        bindModeTabs()
        bindMascot()
        bindRecents()
    }

    fun showScrubLetter(letter: String?) {
        val badge = findViewById<TextView?>(R.id.drawerScrubBadge) ?: return
        if (letter.isNullOrBlank()) {
            badge.isVisible = false
        } else {
            badge.text = letter
            badge.setTextColor(AccentTheme.accentColor(context))
            badge.isVisible = true
        }
    }

    private fun bindMascot() {
        val prefs = NothingPrefs.get(context)
        val show = prefs.showMascot
        findViewById<MascotView?>(R.id.drawerMascot)?.let { mascot ->
            mascot.isVisible = show
            if (show) {
                mascot.syncFromPrefs(context)
                val timerRunning = FocusTimerRepository.snapshot(context).running
                mascot.mood = when {
                    prefs.focusMode || timerRunning -> MascotView.Mood.FOCUS
                    FocusSoundEngine.isPlaying() -> MascotView.Mood.JAMMING
                    else -> MascotView.Mood.CURIOUS
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        findViewById<MascotView?>(R.id.drawerMascot)?.let { PipInteractions.unregister(it) }
        store?.removeUpdateListener(listener)
        store = null
        stateSub?.unsubscribe()
        stateSub = null
        super.onDetachedFromWindow()
    }

    fun bindModeTabs() {
        val mode = NothingPrefs.get(context).drawerLayoutMode
        val activeColor = ContextCompat.getColor(context, R.color.segmented_active_text)
        val inactiveColor = ContextCompat.getColor(context, R.color.text_secondary)

        fun styleTab(id: Int, selected: Boolean) {
            val tv = findViewById<TextView?>(id) ?: return
            tv.isSelected = selected
            if (selected) {
                tv.setBackgroundResource(R.drawable.bg_segmented_thumb)
                tv.setTextColor(activeColor)
            } else {
                tv.background = null
                tv.setTextColor(inactiveColor)
            }
        }
        styleTab(R.id.drawerModeGrid, mode == NothingPrefs.DrawerLayoutMode.GRID)
        styleTab(R.id.drawerModeList, mode == NothingPrefs.DrawerLayoutMode.LIST)
        styleTab(R.id.drawerModeGroups, mode == NothingPrefs.DrawerLayoutMode.CATEGORIES)

        val isNight = LiquidGlassDrawable.isNight(context)
        val d = resources.displayMetrics.density
        val discR = 19f * d
        findViewById<View?>(R.id.drawerVault)?.let { v ->
            val cur = v.background as? LiquidGlassDrawable
            if (cur == null || !cur.matchesConfig(discR, isNight, LiquidGlassDrawable.Style.ICON)) {
                v.background = LiquidGlassDrawable.forIconDisc(context, darkMode = isNight, radiusPx = discR)
            }
        }
        findViewById<View?>(R.id.drawerSettings)?.let { v ->
            val cur = v.background as? LiquidGlassDrawable
            if (cur == null || !cur.matchesConfig(discR, isNight, LiquidGlassDrawable.Style.ICON)) {
                v.background = LiquidGlassDrawable.forIconDisc(context, darkMode = isNight, radiusPx = discR)
            }
        }
        recentsScrollView?.let { s ->
            val cardR = 22f * d
            val cur = s.background as? LiquidGlassDrawable
            if (cur == null || !cur.matchesConfig(cardR, isNight, LiquidGlassDrawable.Style.CARD)) {
                s.background = LiquidGlassDrawable.forCard(context, darkMode = isNight, radiusPx = cardR)
            }
        }
    }

    private var lastRecentsSig: String? = null
    private var lastVisibleCount: Int = -1
    private val drawerCountView: TextView? by lazy(LazyThreadSafetyMode.NONE) { findViewById(R.id.drawerCount) }
    private val recentsScrollView: View? by lazy(LazyThreadSafetyMode.NONE) { findViewById(R.id.drawerRecentsScroll) }
    private val recentsRowView: LinearLayout? by lazy(LazyThreadSafetyMode.NONE) { findViewById(R.id.drawerRecentsRow) }

    private fun updateCount() {
        val apps = store?.apps ?: return
        val hidden = NothingPrefs.get(context).hiddenPackages
        var visible = 0
        for (i in apps.indices) {
            val pkg = apps[i].componentName?.packageName
            if (pkg == null || pkg !in hidden) visible++
        }
        if (visible == lastVisibleCount) return
        lastVisibleCount = visible
        drawerCountView?.text = visible.toString()
    }

    private fun bindRecents() {
        val scroll = recentsScrollView ?: return
        val row = recentsRowView ?: return
        val prefs = NothingPrefs.get(context)
        if (!prefs.showDrawerRecents) {
            lastRecentsSig = "OFF"
            scroll.isVisible = false
            return
        }
        val hidden = prefs.hiddenPackages
        val rawRecent = prefs.recentComponents
        val recent = ArrayList<ComponentName>(5)
        for (i in rawRecent.indices) {
            val cn = ComponentName.unflattenFromString(rawRecent[i]) ?: continue
            if (cn.packageName !in hidden) {
                recent += cn
                if (recent.size == 5) break
            }
        }
        if (recent.isEmpty()) {
            lastRecentsSig = "EMPTY"
            scroll.isVisible = false
            return
        }
        val style = NothingIconLogic.currentStyle(context)
        val shape = NothingIconLogic.currentShape(context)
        val packPkg = prefs.iconPackPackage
        val night = NothingIconLogic.isNight(context)
        val customLabels = prefs.customAppLabels
        val customIcons = prefs.customAppIcons
        val sig = buildString(128) {
            append(style.ordinal).append('|').append(shape.ordinal).append('|').append(packPkg).append('|').append(night).append('|')
            for (cn in recent) {
                val flat = cn.flattenToString()
                append(flat).append('=').append(customLabels[flat] ?: "")
                    .append(':').append(customIcons[flat] ?: "").append(';')
            }
        }
        if (sig == lastRecentsSig && row.childCount > 0) {
            scroll.isVisible = true
            return
        }
        lastRecentsSig = sig

        row.removeAllViews()
        val d = resources.displayMetrics.density
        val slotW = (64 * d).toInt()
        val iconPx = (44 * d).toInt()
        val myUser = Process.myUserHandle()
        val currentStore = store
        val la by lazy(LazyThreadSafetyMode.NONE) {
            try { context.getSystemService(LauncherApps::class.java) } catch (_: Throwable) { null }
        }

        for (cn in recent) {
            val compFlat = cn.flattenToString()
            val storeApp = currentStore?.getApp(com.android.launcher3.util.ComponentKey(cn, myUser))
            val storeInfo = storeApp?.bitmap
            // Avoid synchronous Binder IPC when AllAppsStore already holds title and bitmap.
            val labelText: CharSequence? = customLabels[compFlat] ?: storeApp?.title ?: try {
                la?.getActivityList(cn.packageName, myUser)?.firstOrNull { it.componentName == cn }?.label
            } catch (_: Throwable) {
                null
            }
            if (labelText == null) continue

            val slot = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.fg_ripple_tile)
                setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (2 * d).toInt())
                isClickable = true
                isFocusable = true
            }
            val overrideSpec = customIcons[compFlat].orEmpty()
            val cacheKey = "recent:$compFlat:${style.name}:${shape.name}:$packPkg:$overrideSpec:$night"
            val cached = IconFactory.getCached(resources, style, iconPx, cacheKey, shape)
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            when {
                cached != null -> iv.setImageDrawable(cached)
                storeInfo != null &&
                    NothingIconLogic.hasThemedBitmap(storeInfo) &&
                    packPkg.isBlank() &&
                    overrideSpec.isBlank() -> {
                    iv.setImageDrawable(NothingIconLogic.drawableForInfo(context, storeInfo))
                }
                else -> {
                    if (storeInfo != null && !storeInfo.isLowRes && overrideSpec.isBlank()) {
                        iv.setImageDrawable(NothingIconLogic.drawableForInfo(context, storeInfo))
                    }
                    val appCtx = context.applicationContext ?: context
                    com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                        val raw = (if (overrideSpec.isNotBlank()) IconPackManager.loadOverrideDrawable(appCtx, overrideSpec) else null)
                            ?: (if (packPkg.isNotBlank()) IconPackManager.loadIconForComponent(appCtx, packPkg, cn) else null)
                            ?: try {
                                la?.getActivityList(cn.packageName, myUser)
                                    ?.firstOrNull { it.componentName == cn }
                                    ?.getBadgedIcon(0)
                            } catch (_: Throwable) {
                                null
                            }
                        val rendered = raw?.let {
                            IconFactory.render(resources, it, style, iconPx, cacheKey = cacheKey, shape = shape)
                        }
                        if (rendered != null) {
                            iv.post {
                                if (iv.isAttachedToWindow && lastRecentsSig == sig) {
                                    iv.setImageDrawable(rendered)
                                }
                            }
                        }
                    }
                }
            }
            val tv = TextView(context).apply {
                text = labelText
                textSize = 10.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_HORIZONTAL
                includeFontPadding = false
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding(0, (5 * d).toInt(), 0, 0)
            }
            slot.addView(iv, LayoutParams(iconPx, iconPx))
            slot.addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            Tactile.press(slot, 0.94f)
            slot.setOnClickListener {
                Tactile.tick(it)
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(cn)
                val proceed = {
                    if (Intents.start(context, intent, it)) {
                        prefs.recordAppLaunch(compFlat)
                    }
                }
                if (!com.nothinglauncher.core.LauncherBridge.maybeInterceptLaunch(context, cn.packageName, proceed)) {
                    proceed()
                }
            }
            row.addView(slot, LayoutParams(slotW, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (4 * d).toInt()
            })
        }
        scroll.isVisible = row.childCount > 0
    }
}

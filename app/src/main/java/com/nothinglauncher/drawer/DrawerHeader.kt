package com.nothinglauncher.drawer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Process
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.android.launcher3.Insettable
import com.android.launcher3.Launcher
import com.android.launcher3.allapps.AllAppsStore
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.IconFactory
import com.nothinglauncher.Intents
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.settings.NothingSettingsActivity
import java.util.Locale

/**
 * v13 drawer header: dot-matrix "APPS", live count, Grid/List mode switcher, Hidden Vault lock,
 * Settings button, and optional Quick-Launch Recent Apps strip.
 */
class DrawerHeader @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs), Insettable {

    private val listener = AllAppsStore.OnUpdateListener {
        updateCount()
        bindRecents()
    }
    private var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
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
        findViewById<View>(R.id.drawerModeChip)?.setOnClickListener {
            val prefs = NothingPrefs.get(context)
            prefs.drawerLayoutMode = when (prefs.drawerLayoutMode) {
                NothingPrefs.DrawerLayoutMode.GRID -> NothingPrefs.DrawerLayoutMode.LIST
                NothingPrefs.DrawerLayoutMode.LIST -> NothingPrefs.DrawerLayoutMode.CATEGORIES
                NothingPrefs.DrawerLayoutMode.CATEGORIES -> NothingPrefs.DrawerLayoutMode.GRID
            }
            bindModeChip()
            try {
                (Launcher.getLauncher(context).appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            } catch (_: RuntimeException) {}
        }
        bindModeChip()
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
        stateSub = com.nothinglauncher.core.LauncherStateStore.subscribe(
            com.nothinglauncher.core.LauncherStateStore.Topic.DRAWER,
            com.nothinglauncher.core.LauncherStateStore.Topic.RECENTS,
            com.nothinglauncher.core.LauncherStateStore.Topic.PIP,
            com.nothinglauncher.core.LauncherStateStore.Topic.HIDDEN_APPS,
            com.nothinglauncher.core.LauncherStateStore.Topic.ICONS,
            com.nothinglauncher.core.LauncherStateStore.Topic.LABELS,
            com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
            com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
            com.nothinglauncher.core.LauncherStateStore.Topic.MODE
        ) { topics ->
            post {
                if (!isAttachedToWindow) return@post
                if (com.nothinglauncher.core.LauncherStateStore.Topic.HIDDEN_APPS in topics) updateCount()
                bindModeChip()
                bindMascot()
                if (com.nothinglauncher.core.LauncherStateStore.Topic.RECENTS in topics ||
                    com.nothinglauncher.core.LauncherStateStore.Topic.ICONS in topics ||
                    com.nothinglauncher.core.LauncherStateStore.Topic.HIDDEN_APPS in topics ||
                    com.nothinglauncher.core.LauncherStateStore.Topic.LABELS in topics
                ) {
                    bindRecents()
                }
            }
        }
        refresh()
    }

    fun refresh() {
        updateCount()
        bindModeChip()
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

    private fun bindModeChip() {
        val chip = findViewById<TextView>(R.id.drawerModeChip) ?: return
        val mode = NothingPrefs.get(context).drawerLayoutMode
        val resId = when (mode) {
            NothingPrefs.DrawerLayoutMode.GRID -> R.string.nt_drawer_mode_grid
            NothingPrefs.DrawerLayoutMode.LIST -> R.string.nt_drawer_mode_list
            NothingPrefs.DrawerLayoutMode.CATEGORIES -> R.string.nt_drawer_mode_groups
        }
        chip.setText(resId)
        val isNight = com.nothinglauncher.LiquidGlassDrawable.isNight(context)
        val d = resources.displayMetrics.density
        val pillR = 16f * d
        val pillBg = chip.background as? com.nothinglauncher.LiquidGlassDrawable
        if (pillBg == null || !pillBg.matchesConfig(pillR, isNight, com.nothinglauncher.LiquidGlassDrawable.Style.PILL)) {
            chip.background = com.nothinglauncher.LiquidGlassDrawable.forPill(context, darkMode = isNight, radiusPx = pillR)
        }
        chip.setTextColor(
            if (mode == NothingPrefs.DrawerLayoutMode.GRID) context.getColor(R.color.text_primary)
            else com.nothinglauncher.AccentTheme.accentColor(context)
        )
        val discR = 18f * d
        findViewById<View?>(R.id.drawerVault)?.let { v ->
            val cur = v.background as? com.nothinglauncher.LiquidGlassDrawable
            if (cur == null || !cur.matchesConfig(discR, isNight, com.nothinglauncher.LiquidGlassDrawable.Style.ICON)) {
                v.background = com.nothinglauncher.LiquidGlassDrawable.forIconDisc(context, darkMode = isNight, radiusPx = discR)
            }
        }
        findViewById<View?>(R.id.drawerSettings)?.let { v ->
            val cur = v.background as? com.nothinglauncher.LiquidGlassDrawable
            if (cur == null || !cur.matchesConfig(discR, isNight, com.nothinglauncher.LiquidGlassDrawable.Style.ICON)) {
                v.background = com.nothinglauncher.LiquidGlassDrawable.forIconDisc(context, darkMode = isNight, radiusPx = discR)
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
        val iconPx = (24 * d).toInt()
        val myUser = Process.myUserHandle()
        val currentStore = store
        val la by lazy(LazyThreadSafetyMode.NONE) {
            try { context.getSystemService(LauncherApps::class.java) } catch (_: Throwable) { null }
        }

        for (cn in recent) {
            val compFlat = cn.flattenToString()
            val storeApp = currentStore?.getApp(com.android.launcher3.util.ComponentKey(cn, myUser))
            val storeBmp = storeApp?.bitmap?.takeIf { !it.isLowRes }?.icon
            // Avoid synchronous Binder IPC when AllAppsStore already holds title and bitmap.
            val labelText: CharSequence? = customLabels[compFlat] ?: storeApp?.title ?: try {
                la?.getActivityList(cn.packageName, myUser)?.firstOrNull { it.componentName == cn }?.label
            } catch (_: Throwable) {
                null
            }
            if (labelText == null) continue

            val pill = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_pill_outline)
                setPadding((8 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
                isClickable = true
                isFocusable = true
            }
            val overrideSpec = customIcons[compFlat].orEmpty()
            val cacheKey = "recent:$compFlat:${style.name}:${shape.name}:$packPkg:$overrideSpec:$night"
            val cached = IconFactory.getCached(resources, style, iconPx, cacheKey, shape)
            val iv = ImageView(context)
            when {
                cached != null -> iv.setImageDrawable(cached)
                storeBmp != null && packPkg.isBlank() && overrideSpec.isBlank() ->
                    iv.setImageDrawable(android.graphics.drawable.BitmapDrawable(resources, storeBmp))
                else -> {
                    if (storeBmp != null && overrideSpec.isBlank()) {
                        iv.setImageDrawable(android.graphics.drawable.BitmapDrawable(resources, storeBmp))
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
                textSize = 11f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxWidth = (112 * d).toInt()
                setTextColor(context.getColor(R.color.text_primary))
                setPadding((6 * d).toInt(), 0, 0, 0)
            }
            pill.addView(iv, LayoutParams(iconPx, iconPx))
            pill.addView(tv)
            Tactile.press(pill, 0.96f)
            pill.setOnClickListener {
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
            row.addView(pill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = (8 * d).toInt()
            })
        }
        scroll.isVisible = row.childCount > 0
    }
}

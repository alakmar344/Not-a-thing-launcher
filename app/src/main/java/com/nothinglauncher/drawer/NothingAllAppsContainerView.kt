package com.nothinglauncher.drawer

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.launcher3.allapps.AllAppsGridAdapter
import com.android.launcher3.allapps.AlphabeticalAppsList
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.LauncherAllAppsContainerView
import com.android.launcher3.allapps.search.AllAppsSearchUiDelegate
import com.android.launcher3.allapps.search.SearchAdapterProvider
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.util.ComponentKey
import com.nothinglauncher.BigScreenUi
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.LauncherStateStore
import java.util.EnumMap
import java.util.Locale
import java.util.function.Predicate
import kotlin.math.abs

/**
 * v28.0 [LauncherAllAppsContainerView] wired via `res/layout/all_apps.xml` overlay (zero AOSP edits):
 * - Bottom-anchors the Search + `⋮` / `✕` capsule in the thumb zone with smooth IME lifting
 * - Overrides AOSP `setupHeader()` / `replaceAppsRVContainer()` rules dynamically after every rebind
 * - Stacks search results bottom-up (`reverseLayout = true`) so the best match sits right above the bar
 * - Injects a borderless 4-icon Frequent row + `0.5dp` hairline at the top of default `GRID` view
 * - Renders iOS App Library-style 2×2 Smart Clusters inside `⋮ → Smart`
 * - Keeps `DotWaveIndexView` whisper-faint at rest (hidden in `Smart` and search states)
 */
class NothingAllAppsContainerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LauncherAllAppsContainerView(context, attrs, defStyleAttr) {

    data class SmartCluster(
        val key: String,
        val title: String,
        val apps: List<AppInfo>
    )

    class CategoryAdapterItem(
        val key: String,
        val title: String,
        val count: Int,
        val collapsed: Boolean = false
    ) : BaseAllAppsAdapter.AdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_CATEGORY) {
        override fun isSameAs(other: BaseAllAppsAdapter.AdapterItem): Boolean =
            other is CategoryAdapterItem && other.key == key

        override fun isContentSame(other: BaseAllAppsAdapter.AdapterItem): Boolean =
            other is CategoryAdapterItem &&
                other.title == title &&
                other.count == count &&
                other.collapsed == collapsed
    }

    class ClusterPairAdapterItem(
        val left: SmartCluster,
        val right: SmartCluster?
    ) : BaseAllAppsAdapter.AdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_CLUSTER_PAIR) {
        override fun isSameAs(other: BaseAllAppsAdapter.AdapterItem): Boolean =
            other is ClusterPairAdapterItem &&
                other.left.key == left.key &&
                other.right?.key == right?.key

        override fun isContentSame(other: BaseAllAppsAdapter.AdapterItem): Boolean =
            other is ClusterPairAdapterItem &&
                other.left.apps.size == left.apps.size &&
                other.right?.apps?.size == right?.apps?.size &&
                other.left.apps.firstOrNull()?.componentName == left.apps.firstOrNull()?.componentName &&
                other.right?.apps?.firstOrNull()?.componentName == right?.apps?.firstOrNull()?.componentName
    }

    private val prefs: NothingPrefs by lazy(LazyThreadSafetyMode.NONE) { NothingPrefs.get(context) }
    private val collapsedBuckets = HashSet<String>()
    private var mainAppsList: AlphabeticalAppsList? = null
    private var workAppsList: AlphabeticalAppsList? = null
    private var searchAppsList: AlphabeticalAppsList? = null
    private var mainAdapter: AllAppsGridAdapter? = null
    private var workAdapter: AllAppsGridAdapter? = null
    private var searchAdapter: AllAppsGridAdapter? = null
    private var observedMainAdapter: AllAppsGridAdapter? = null
    private var observedWorkAdapter: AllAppsGridAdapter? = null
    private var lastAppliedHiddenPackages: Set<String>? = null
    private var lastClusterSignature: Int = 0
    private var applyingDecorations = false
    private var dotWaveIndex: DotWaveIndexView? = null
    private var trailingActionBtn: ImageView? = null
    private var bottomSearchScrim: View? = null
    private var searchHintsStrip: View? = null
    private var lastBottomScrimNight: Boolean? = null
    private var lastBottomScrimBg: NothingPrefs.Background? = null
    private var stateSub: LauncherStateStore.Subscription? = null
    private var lastNavBottomInset = 0
    private var lastImeLiftPx = 0
    private var queryHasText = false
    private var searchBoxFocused = false
    private var searchHintsDismissed = false
    private val hookedRvs = java.util.Collections.newSetFromMap(java.util.WeakHashMap<RecyclerView, Boolean>())

    private val listSyncObserver = object : RecyclerView.AdapterDataObserver() {
        val schedule = Runnable {
            if (!applyingDecorations && prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
                applyModeItemsIfNeeded()
            }
        }

        private fun maybePostClusterSync() {
            if (applyingDecorations || isSearching) return
            if (prefs.drawerLayoutMode != NothingPrefs.DrawerLayoutMode.CATEGORIES) return
            removeCallbacks(schedule)
            post(schedule)
        }

        override fun onChanged() = maybePostClusterSync()

        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = maybePostClusterSync()

        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = maybePostClusterSync()
    }

    override fun createSearchUiDelegate(): AllAppsSearchUiDelegate {
        return object : AllAppsSearchUiDelegate(this) {
            override fun createMainAdapterProvider(): SearchAdapterProvider<*> {
                return NothingSearchAdapterProvider(
                    context,
                    mActivityContext,
                    { isSearching }
                ) { position, inSearch ->
                    val list = when {
                        inSearch || isSearching -> searchAppsList
                        currentPage == AdapterHolder.WORK -> workAppsList
                        else -> mainAppsList
                    }
                    list?.adapterItems?.getOrNull(position)
                }
            }
        }
    }

    override fun createAdapter(appsList: AlphabeticalAppsList): BaseAllAppsAdapter {
        val role = when {
            mainAppsList == null || appsList === mainAppsList -> {
                mainAppsList = appsList
                AdapterHolder.MAIN
            }
            workAppsList == null || appsList === workAppsList -> {
                workAppsList = appsList
                AdapterHolder.WORK
            }
            else -> {
                if (searchAppsList == null) searchAppsList = appsList
                AdapterHolder.SEARCH
            }
        }
        val layoutInflater = android.view.LayoutInflater.from(mActivityContext)
        val adapter = object : AllAppsGridAdapter(
            mActivityContext, layoutInflater, appsList, mMainAdapterProvider
        ) {
            override fun getItemViewType(position: Int): Int {
                val baseType = super.getItemViewType(position)
                if (baseType == BaseAllAppsAdapter.VIEW_TYPE_ICON) {
                    if (role == AdapterHolder.SEARCH || isSearching) {
                        return NothingSearchAdapterProvider.VIEW_TYPE_SEARCH_APP
                    }
                    if (prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.LIST) {
                        return NothingSearchAdapterProvider.VIEW_TYPE_LIST_APP
                    }
                }
                return baseType
            }
        }
        if (role == AdapterHolder.SEARCH) {
            // Bottom-up search results: position 0 (best match) sits directly above the bottom Search capsule / keyboard.
            adapter.layoutManager.reverseLayout = true
            adapter.layoutManager.stackFromEnd = false
        }
        val baseSizer = adapter.layoutManager.spanSizeLookup
        adapter.layoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            init {
                isSpanIndexCacheEnabled = true
                isSpanGroupIndexCacheEnabled = true
            }

            override fun getSpanSize(position: Int): Int {
                val items = appsList.adapterItems
                val item = if (position in items.indices) items[position] else null
                if (item != null) {
                    if (item.viewType == NothingSearchAdapterProvider.VIEW_TYPE_COMMAND ||
                        item.viewType == NothingSearchAdapterProvider.VIEW_TYPE_CATEGORY ||
                        item.viewType == NothingSearchAdapterProvider.VIEW_TYPE_CLUSTER_PAIR ||
                        item.viewType == NothingSearchAdapterProvider.VIEW_TYPE_SEARCH_APP
                    ) {
                        return adapter.layoutManager.spanCount
                    }
                    if (role == AdapterHolder.SEARCH && item.viewType == BaseAllAppsAdapter.VIEW_TYPE_ICON) {
                        return adapter.layoutManager.spanCount
                    }
                    if (!isSearching &&
                        item.viewType == BaseAllAppsAdapter.VIEW_TYPE_ICON &&
                        prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.LIST
                    ) {
                        val cols = BigScreenUi.drawerListColumns(context).coerceAtLeast(1)
                        return (adapter.layoutManager.spanCount / cols).coerceAtLeast(1)
                    }
                }
                return baseSizer.getSpanSize(position)
            }
        }
        when (role) {
            AdapterHolder.MAIN -> mainAdapter = adapter
            AdapterHolder.WORK -> workAdapter = adapter
            AdapterHolder.SEARCH -> searchAdapter = adapter
        }
        return adapter
    }

    private fun ensureObserverAttached() {
        mainAdapter?.let { adapter ->
            if (observedMainAdapter !== adapter) {
                observedMainAdapter?.unregisterAdapterDataObserver(listSyncObserver)
                adapter.registerAdapterDataObserver(listSyncObserver)
                observedMainAdapter = adapter
            }
        }
        workAdapter?.let { adapter ->
            if (observedWorkAdapter !== adapter) {
                observedWorkAdapter?.unregisterAdapterDataObserver(listSyncObserver)
                adapter.registerAdapterDataObserver(listSyncObserver)
                observedWorkAdapter = adapter
            }
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        ensureObserverAttached()
        ensureBottomSearchActionAttached()
        ensureDotWaveAttached()
        wireSearchQueryCallback()
        wireImeLiftCallback()
        searchRecyclerView?.let { srv ->
            searchAppsList = srv.apps as? AlphabeticalAppsList
            (srv.layoutManager as? GridLayoutManager)?.reverseLayout = true
        }
        applyHiddenFilter()
        applyBottomSearchLayoutRules()
        updateDotWaveVisibility()
        applyBalancedRecyclerPadding()
    }

    override fun isCustomBottomSearchLayout(): Boolean = true

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureObserverAttached()
        ensureBottomSearchActionAttached()
        wireSearchQueryCallback()
        wireImeLiftCallback()
        applyBottomSearchLayoutRules()
        stateSub?.unsubscribe()
        stateSub = LauncherStateStore.subscribe(
            LauncherStateStore.Topic.ICONS,
            LauncherStateStore.Topic.LABELS,
            LauncherStateStore.Topic.THEME,
            LauncherStateStore.Topic.SURFACE,
            LauncherStateStore.Topic.BACKDROP,
            LauncherStateStore.Topic.ACCENT,
            LauncherStateStore.Topic.FONT,
            LauncherStateStore.Topic.CORNER,
            LauncherStateStore.Topic.DENSITY,
            LauncherStateStore.Topic.HIDDEN_APPS
        ) { topics ->
            post {
                if (!isAttachedToWindow) return@post
                (mSearchContainer as? DrawerSearchBox)?.refreshTheme()
                updateBottomSearchScrim()
                updateSearchBackdropDim()
                updateTrailingActionIcon()
                refreshSearchHintChipsTheme()
                com.nothinglauncher.core.FontHelper.applyRecursivePreservingWeight(this)
                if (LauncherStateStore.Topic.HIDDEN_APPS in topics) {
                    applyHiddenFilter()
                } else {
                    safeNotifyAdapter(mainAdapter, findViewById(com.android.launcher3.R.id.apps_list_view))
                    safeNotifyAdapter(workAdapter, findViewById(com.android.launcher3.R.id.apps_list_view_work))
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(listSyncObserver.schedule)
        stateSub?.unsubscribe()
        stateSub = null
        observedMainAdapter?.unregisterAdapterDataObserver(listSyncObserver)
        observedMainAdapter = null
        observedWorkAdapter?.unregisterAdapterDataObserver(listSyncObserver)
        observedWorkAdapter = null
        super.onDetachedFromWindow()
    }

    override fun setInsets(insets: Rect) {
        super.setInsets(insets)
        lastNavBottomInset = insets.bottom.coerceAtLeast(0)
        (mSearchContainer as? DrawerSearchBox)?.applyBottomInsets(lastNavBottomInset, lastImeLiftPx)
        updateBottomSearchScrim()
        applyBottomSearchLayoutRules()
        applyBalancedRecyclerPadding()
    }

    private fun wireSearchQueryCallback() {
        val box = mSearchContainer as? DrawerSearchBox ?: return
        box.onQueryChanged = { raw ->
            val hasText = raw.isNotEmpty()
            if (hasText != queryHasText) {
                queryHasText = hasText
                updateTrailingActionIcon()
                updateSearchHintsVisibility()
            }
        }
        box.onFocusStateChanged = { focused ->
            if (focused != searchBoxFocused) {
                searchBoxFocused = focused
                if (!focused) searchHintsDismissed = false
                updateSearchHintsVisibility()
            }
        }
    }

    private fun wireImeLiftCallback() {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            lastNavBottomInset = navBottom.coerceAtLeast(0)
            lastImeLiftPx = (imeBottom - navBottom).coerceAtLeast(0)
            (mSearchContainer as? DrawerSearchBox)?.applyBottomInsets(lastNavBottomInset, lastImeLiftPx)
            updateBottomSearchScrim()
            applyBalancedRecyclerPadding()
            updateSearchBackdropDim()
            insets
        }
        ViewCompat.setWindowInsetsAnimationCallback(
            this,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat {
                    val navBottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
                    val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    lastNavBottomInset = navBottom.coerceAtLeast(0)
                    lastImeLiftPx = (imeBottom - navBottom).coerceAtLeast(0)
                    (mSearchContainer as? DrawerSearchBox)?.applyBottomInsets(lastNavBottomInset, lastImeLiftPx)
                    updateBottomSearchScrim()
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    applyBalancedRecyclerPadding()
                }
            }
        )
    }

    private fun ensureBottomSearchActionAttached() {
        val searchBox = mSearchContainer ?: return
        ensureBottomSearchScrim(searchBox)
        ensureSearchHintsStrip(searchBox)
        if (trailingActionBtn != null && trailingActionBtn?.parent === this) {
            trailingActionBtn?.bringToFront()
            return
        }
        val d = resources.displayMetrics.density
        val size = (48 * d).toInt()
        val lp = RelativeLayout.LayoutParams(size, size).apply {
            addRule(RelativeLayout.ALIGN_END, R.id.search_container_all_apps)
            addRule(RelativeLayout.ALIGN_TOP, R.id.search_container_all_apps)
            addRule(RelativeLayout.ALIGN_BOTTOM, R.id.search_container_all_apps)
            marginEnd = (2 * d).toInt()
        }
        val btn = ImageView(context).apply {
            id = R.id.drawerSearchAction
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding((13 * d).toInt(), (13 * d).toInt(), (13 * d).toInt(), (13 * d).toInt())
            setBackgroundResource(R.drawable.fg_ripple_oval)
            isClickable = true
            isFocusable = true
            setOnClickListener { clicked ->
                Tactile.tick(clicked)
                if (queryHasText) {
                    searchUiManager.resetSearch()
                } else {
                    openDrawerMenu()
                }
            }
        }
        addView(btn, lp)
        trailingActionBtn = btn
        updateTrailingActionIcon()
    }

    private fun ensureBottomSearchScrim(searchBox: View) {
        val scrim = bottomSearchScrim?.takeIf { it.parent === this } ?: View(context).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val idx = indexOfChild(searchBox).coerceAtLeast(0)
            val lp = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                0
            ).apply {
                addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
            }
            addView(this, idx, lp)
            bottomSearchScrim = this
        }
        updateBottomSearchScrim(scrim, searchBox)
    }

    private fun updateBottomSearchScrim(scrim: View? = bottomSearchScrim, searchBox: View? = mSearchContainer) {
        if (scrim == null || searchBox == null) return
        val d = resources.displayMetrics.density
        val boxBottom = (searchBox as? DrawerSearchBox)?.restingBottomMarginPx()
            ?: (lastNavBottomInset + lastImeLiftPx + (14f * d).toInt())
        val boxH = searchBox.height.takeIf { it > 0 } ?: (52f * d).toInt()
        val fadePx = 24f * d
        val desiredH = boxBottom + boxH + fadePx.toInt()
        val snap = com.nothinglauncher.LucentSurfaces.snapshot(context)
        val dark = snap.isDark
        val bgMode = prefs.background
        val lp = scrim.layoutParams as? RelativeLayout.LayoutParams
        val heightChanged = lp != null && lp.height != desiredH
        if (lastBottomScrimNight != dark || lastBottomScrimBg != bgMode || scrim.background == null || heightChanged) {
            lastBottomScrimNight = dark
            lastBottomScrimBg = bgMode
            val solid = if (snap.isAmoled || bgMode == NothingPrefs.Background.BLACK) {
                android.graphics.Color.BLACK
            } else {
                snap.surface
            }
            val rgb = solid and 0x00FFFFFF
            val fadeStop = (fadePx / desiredH.coerceAtLeast(1)).coerceIn(0.1f, 0.45f)
            scrim.background = android.graphics.drawable.GradientDrawable().apply {
                orientation = android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM
                setColors(intArrayOf(rgb, solid, solid), floatArrayOf(0f, fadeStop, 1f))
            }
        }
        if (heightChanged && lp != null) {
            lp.height = desiredH
            scrim.layoutParams = lp
        }
    }

    private fun updateTrailingActionIcon() {
        val btn = trailingActionBtn ?: return
        if (queryHasText) {
            btn.setImageResource(R.drawable.ic_close)
            btn.contentDescription = context.getString(R.string.nt_drawer_clear_search_cd)
        } else {
            btn.setImageResource(R.drawable.ic_more_vert)
            btn.contentDescription = context.getString(R.string.nt_drawer_menu_cd)
        }
        btn.setColorFilter(ContextCompat.getColor(context, R.color.text_primary))
        btn.bringToFront()
    }

    fun visibleAppCount(): Int {
        val apps = appsStore?.apps ?: return 0
        val hidden = prefs.hiddenPackages
        var count = 0
        for (i in apps.indices) {
            val pkg = apps[i].componentName?.packageName
            if (pkg == null || pkg !in hidden) count++
        }
        return count
    }

    fun openDrawerMenu() {
        DrawerMenuSheet.show(
            context = mActivityContext,
            visibleAppCount = visibleAppCount(),
            onModeSelected = { refreshDrawerLayoutMode() },
            onOpenVault = { openVault() },
            onOpenFolders = { openDrawerFolders() }
        )
    }

    fun openDrawerFolders() {
        val hidden = prefs.hiddenPackages
        val visibleApps = appsStore?.apps?.filter { info ->
            val pkg = info.componentName?.packageName ?: info.targetPackage
            pkg == null || pkg !in hidden
        }.orEmpty()
        DrawerFoldersSheet.show(
            context = mActivityContext,
            installedApps = visibleApps,
            onChanged = {
                lastClusterSignature = 0
                if (prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
                    refreshDrawerLayoutMode()
                }
            }
        )
    }

    /**
     * Dynamically pins the Search capsule to the bottom thumb zone and places the grabber,
     * floating tabs, A–Z grid, and bottom-up search RecyclerView cleanly without modifying AOSP.
     */
    private fun applyBottomSearchLayoutRules() {
        if (isSearchBarFloating) return
        val d = resources.displayMetrics.density

        findViewById<View?>(R.id.nt_drawer_header)?.let { hdr ->
            (hdr.layoutParams as? RelativeLayout.LayoutParams)?.let { lp ->
                val changed = !lp.hasRule(RelativeLayout.ALIGN_PARENT_TOP)
                if (changed) {
                    lp.addRule(RelativeLayout.ALIGN_PARENT_TOP)
                    lp.removeRule(RelativeLayout.BELOW)
                    lp.removeRule(RelativeLayout.ALIGN_TOP)
                    hdr.layoutParams = lp
                }
            }
        }

        mSearchContainer?.let { sc ->
            (sc.layoutParams as? RelativeLayout.LayoutParams)?.let { lp ->
                val needsUpdate = !lp.hasRule(RelativeLayout.ALIGN_PARENT_BOTTOM) ||
                    lp.hasRule(RelativeLayout.BELOW) ||
                    lp.hasRule(RelativeLayout.ALIGN_TOP) ||
                    lp.hasRule(RelativeLayout.ALIGN_PARENT_TOP)
                if (needsUpdate) {
                    lp.removeRule(RelativeLayout.BELOW)
                    lp.removeRule(RelativeLayout.ALIGN_TOP)
                    lp.removeRule(RelativeLayout.ALIGN_PARENT_TOP)
                    lp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                    lp.addRule(RelativeLayout.CENTER_HORIZONTAL)
                    val hMargin = (20 * d).toInt()
                    lp.leftMargin = hMargin
                    lp.rightMargin = hMargin
                    lp.bottomMargin = lastNavBottomInset + lastImeLiftPx + (14 * d).toInt()
                    sc.layoutParams = lp
                }
            }
        }

        mHeader?.let { floatingHdr ->
            (floatingHdr.layoutParams as? RelativeLayout.LayoutParams)?.let { lp ->
                val desiredAnchor = R.id.nt_drawer_header
                val curBelow = lp.getRule(RelativeLayout.BELOW)
                if (curBelow != desiredAnchor || lp.hasRule(RelativeLayout.ALIGN_TOP) || lp.hasRule(RelativeLayout.ALIGN_PARENT_TOP) || lp.topMargin != 0) {
                    lp.removeRule(RelativeLayout.ALIGN_TOP)
                    lp.removeRule(RelativeLayout.ALIGN_PARENT_TOP)
                    lp.addRule(RelativeLayout.BELOW, desiredAnchor)
                    lp.topMargin = 0
                    floatingHdr.layoutParams = lp
                }
            }
        }

        val tabsHeight = if (mUsingTabs) {
            resources.getDimensionPixelSize(com.android.launcher3.R.dimen.all_apps_header_pill_height)
        } else {
            0
        }
        appsRecyclerViewContainer?.let { rvContainer ->
            (rvContainer.layoutParams as? RelativeLayout.LayoutParams)?.let { lp ->
                val desiredAnchor = R.id.nt_drawer_header
                val curBelow = lp.getRule(RelativeLayout.BELOW)
                if (curBelow != desiredAnchor ||
                    lp.hasRule(RelativeLayout.ALIGN_TOP) ||
                    lp.hasRule(RelativeLayout.ALIGN_PARENT_TOP) ||
                    !lp.hasRule(RelativeLayout.ALIGN_PARENT_BOTTOM) ||
                    lp.topMargin != tabsHeight
                ) {
                    lp.removeRule(RelativeLayout.ALIGN_TOP)
                    lp.removeRule(RelativeLayout.ALIGN_PARENT_TOP)
                    lp.addRule(RelativeLayout.BELOW, desiredAnchor)
                    lp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                    lp.topMargin = tabsHeight
                    lp.bottomMargin = 0
                    rvContainer.layoutParams = lp
                }
            }
        }

        searchRecyclerView?.let { srv ->
            (srv.layoutParams as? RelativeLayout.LayoutParams)?.let { lp ->
                val desiredBelow = R.id.nt_drawer_header
                val desiredAbove = R.id.search_container_all_apps
                val curBelow = lp.getRule(RelativeLayout.BELOW)
                val curAbove = lp.getRule(RelativeLayout.ABOVE)
                val bottomGap = (6 * d).toInt()
                if (curBelow != desiredBelow ||
                    curAbove != desiredAbove ||
                    lp.hasRule(RelativeLayout.ALIGN_TOP) ||
                    lp.hasRule(RelativeLayout.ALIGN_PARENT_TOP) ||
                    lp.topMargin != 0 ||
                    lp.bottomMargin != bottomGap
                ) {
                    lp.removeRule(RelativeLayout.ALIGN_TOP)
                    lp.removeRule(RelativeLayout.ALIGN_PARENT_TOP)
                    lp.addRule(RelativeLayout.BELOW, desiredBelow)
                    lp.addRule(RelativeLayout.ABOVE, desiredAbove)
                    lp.topMargin = 0
                    lp.bottomMargin = bottomGap
                    srv.layoutParams = lp
                }
            }
        }
        trailingActionBtn?.bringToFront()
    }

    private fun RelativeLayout.LayoutParams.hasRule(verb: Int): Boolean =
        getRule(verb) != 0

    override fun setSearchResults(results: ArrayList<BaseAllAppsAdapter.AdapterItem>?) {
        super.setSearchResults(results)
        onSearchResultsUpdated()
    }

    override fun setSearchResults(results: ArrayList<BaseAllAppsAdapter.AdapterItem>?, searchResultCode: Int) {
        super.setSearchResults(results, searchResultCode)
        onSearchResultsUpdated()
    }

    override fun onClearSearchResult() {
        super.onClearSearchResult()
        updateDotWaveVisibility()
        updateSearchBackdropDim()
    }

    private fun onSearchResultsUpdated() {
        updateDotWaveVisibility()
        updateSearchBackdropDim()
        searchRecyclerView?.let { srv ->
            (srv.layoutManager as? GridLayoutManager)?.reverseLayout = true
            srv.scrollToPosition(0)
        }
        trailingActionBtn?.bringToFront()
    }

    private fun updateSearchBackdropDim() {
        bottomSearchScrim?.visibility = if (isSearching) View.GONE else View.VISIBLE
        searchRecyclerView?.let { srv ->
            if (isSearching) {
                val snap = com.nothinglauncher.LucentSurfaces.snapshot(context)
                val color = if (snap.isAmoled || prefs.background == NothingPrefs.Background.BLACK) {
                    android.graphics.Color.BLACK
                } else {
                    androidx.core.graphics.ColorUtils.setAlphaComponent(snap.surface, if (snap.isDark) 0xDC else 0xE2)
                }
                srv.setBackgroundColor(color)
            } else {
                srv.background = null
            }
        }
        updateSearchHintsVisibility()
    }

    private fun refreshSearchHintChipsTheme() {
        val strip = searchHintsStrip as? android.widget.LinearLayout ?: return
        val snap = com.nothinglauncher.LucentSurfaces.snapshot(context)
        val scroller = strip.getChildAt(0) as? android.widget.HorizontalScrollView
        val chipsRow = scroller?.getChildAt(0) as? android.widget.LinearLayout
        if (chipsRow != null) {
            for (i in 0 until chipsRow.childCount) {
                val chip = chipsRow.getChildAt(i) as? android.widget.TextView ?: continue
                chip.setTextColor(snap.inkSecondary)
                chip.background = com.nothinglauncher.LucentSurfaces.forPill(context, darkMode = snap.isDark, radiusPx = snap.pillRadiusPx)
            }
        }
        (strip.getChildAt(1) as? ImageView)?.setColorFilter(snap.inkTertiary)
    }

    private fun ensureSearchHintsStrip(searchBox: View) {
        if (searchHintsStrip?.parent === this) {
            searchHintsStrip?.bringToFront()
            return
        }
        val d = resources.displayMetrics.density
        val row = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPaddingRelative((16 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
        }
        val scroller = android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val chipsRow = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val hints = arrayOf("2+2", "timer 10", "frost", "corner", "pixel lab", "note")
        val typeface = try {
            com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
        } catch (_: Exception) {
            null
        }
        val snap = com.nothinglauncher.LucentSurfaces.snapshot(context)
        val isNight = snap.isDark
        val radiusPx = snap.pillRadiusPx
        hints.forEachIndexed { idx, sample ->
            val chip = android.widget.TextView(context).apply {
                text = sample
                this.typeface = typeface
                textSize = 12f
                isSingleLine = true
                includeFontPadding = false
                setTextColor(snap.inkSecondary)
                minHeight = (36 * d).toInt()
                gravity = android.view.Gravity.CENTER
                setPaddingRelative((12 * d).toInt(), (7 * d).toInt(), (12 * d).toInt(), (7 * d).toInt())
                background = com.nothinglauncher.LucentSurfaces.forPill(context, darkMode = isNight, radiusPx = radiusPx)
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.94f)
                setOnClickListener { v ->
                    Tactile.tick(v)
                    (searchBox as? android.widget.EditText)?.let { et ->
                        et.setText(sample)
                        et.setSelection(sample.length)
                    }
                }
            }
            val clp = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx < hints.lastIndex) marginEnd = (6 * d).toInt()
            }
            chipsRow.addView(chip, clp)
        }
        scroller.addView(
            chipsRow,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        row.addView(
            scroller,
            android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        val dismiss = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(snap.inkTertiary)
            contentDescription = context.getString(R.string.nt_dismiss_hints_cd)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
            isClickable = true
            isFocusable = true
            setOnClickListener { v ->
                Tactile.tick(v)
                searchHintsDismissed = true
                updateSearchHintsVisibility()
            }
        }
        val dlp = android.widget.LinearLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt()).apply {
            marginStart = (4 * d).toInt()
        }
        row.addView(dismiss, dlp)
        val lp = RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.MATCH_PARENT,
            RelativeLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            addRule(RelativeLayout.ABOVE, R.id.search_container_all_apps)
            bottomMargin = (4 * d).toInt()
        }
        row.visibility = View.GONE
        addView(row, lp)
        searchHintsStrip = row
    }

    private fun updateSearchHintsVisibility() {
        val strip = searchHintsStrip ?: return
        val show = searchBoxFocused && !queryHasText && !isSearching && !searchHintsDismissed
        if (show) {
            refreshSearchHintChipsTheme()
            if (strip.visibility != View.VISIBLE) {
                strip.visibility = View.VISIBLE
                com.nothinglauncher.core.design.SpringMotion.slideInY(strip, 8f * resources.displayMetrics.density)
            }
            strip.bringToFront()
        } else {
            strip.visibility = View.GONE
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration?) {
        super.onConfigurationChanged(newConfig)
        post {
            if (isAttachedToWindow) {
                applyBottomSearchLayoutRules()
                refreshDrawerLayoutMode()
            }
        }
    }

    private fun ensureDotWaveAttached() {
        if (dotWaveIndex != null) return
        val d = resources.displayMetrics.density
        val lp = RelativeLayout.LayoutParams(
            (88 * d).toInt(),
            RelativeLayout.LayoutParams.MATCH_PARENT
        ).apply {
            addRule(RelativeLayout.ALIGN_PARENT_END)
            addRule(RelativeLayout.BELOW, R.id.nt_drawer_header)
            addRule(RelativeLayout.ABOVE, R.id.search_container_all_apps)
            topMargin = (20 * d).toInt()
            bottomMargin = (18 * d).toInt()
        }
        val wave = DotWaveIndexView(context).apply {
            layoutParams = lp
            onLetterSelected = { letter -> scrollToLetter(letter) }
        }
        addView(wave)
        dotWaveIndex = wave
        updateDotWaveVisibility()
    }

    private fun updateDotWaveVisibility() {
        val wave = dotWaveIndex ?: return
        val showWave = !isSearching && prefs.drawerLayoutMode != NothingPrefs.DrawerLayoutMode.CATEGORIES
        wave.visibility = if (showWave) View.VISIBLE else View.GONE
        findViewById<View?>(R.id.fast_scroller)?.visibility = View.GONE
        if (showWave) wave.bringToFront()
        trailingActionBtn?.bringToFront()
    }

    private fun applyBalancedRecyclerPadding() {
        val d = resources.displayMetrics.density
        val mode = prefs.drawerLayoutMode
        val startPx: Int
        val endPx: Int
        when (mode) {
            NothingPrefs.DrawerLayoutMode.LIST -> {
                startPx = 0
                endPx = 0
            }
            NothingPrefs.DrawerLayoutMode.CATEGORIES -> {
                startPx = (10 * d).toInt()
                endPx = (10 * d).toInt()
            }
            NothingPrefs.DrawerLayoutMode.GRID -> {
                startPx = (14 * d).toInt()
                endPx = (14 * d).toInt()
            }
        }
        val bottomClearance = (52 * d).toInt() +
            ((mSearchContainer as? DrawerSearchBox)?.restingBottomMarginPx() ?: (lastNavBottomInset + (14 * d).toInt())) +
            (22 * d).toInt()
        fun pad(rv: RecyclerView?) {
            rv ?: return
            rv.setPaddingRelative(startPx, (6 * d).toInt(), endPx, bottomClearance)
        }
        pad(findViewById(com.android.launcher3.R.id.apps_list_view))
        pad(findViewById(com.android.launcher3.R.id.apps_list_view_work))
        searchRecyclerView?.setPaddingRelative(0, (12 * d).toInt(), 0, (4 * d).toInt())
    }

    private fun scrollToLetter(letter: String) {
        val rv = activeRecyclerView ?: return
        val list = if (currentPage == AdapterHolder.WORK) workAppsList else mainAppsList
        val items = list?.adapterItems ?: return
        val targetUpper = letter.uppercase(Locale.ROOT)
        var targetPos = -1
        for (i in items.indices) {
            val info = items[i].itemInfo ?: continue
            val first = (info.title?.toString()?.trim()?.firstOrNull() ?: '#').uppercaseChar()
            val match = if (targetUpper == "#") {
                !first.isLetter()
            } else {
                first.isLetter() && first.toString() >= targetUpper
            }
            if (match) {
                targetPos = i
                break
            }
        }
        if (targetPos >= 0) {
            val lm = rv.layoutManager as? LinearLayoutManager
            if (lm != null) lm.scrollToPositionWithOffset(targetPos, 0)
            else rv.scrollToPosition(targetPos)
        }
    }

    override fun rebindAdapters(force: Boolean) {
        super.rebindAdapters(force)
        ensureObserverAttached()
        ensureBottomSearchActionAttached()
        ensureDotWaveAttached()
        val highTier = com.nothinglauncher.perf.VisualTier.current(context) != com.nothinglauncher.perf.VisualTier.Tier.LITE
        fun tuneRv(rv: RecyclerView?) {
            rv ?: return
            rv.setHasFixedSize(true)
            if (highTier) rv.setItemViewCacheSize(16)
            if (hookedRvs.add(rv)) {
            }
        }
        tuneRv(findViewById<RecyclerView?>(com.android.launcher3.R.id.apps_list_view))
        tuneRv(findViewById<RecyclerView?>(com.android.launcher3.R.id.apps_list_view_work))
        tuneRv(activeRecyclerView)
        tuneRv(searchRecyclerView)
        searchRecyclerView?.let { srv ->
            searchAppsList = srv.apps as? AlphabeticalAppsList
            (srv.layoutManager as? GridLayoutManager)?.reverseLayout = true
        }
        if (prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
            AppCategorizer.prewarmAsync(context, appsStore?.apps) {
                if (isAttachedToWindow && prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
                    applyModeItemsIfNeeded(forceRebuild = false)
                }
            }
        }
        applyHiddenFilter(force = force)
        applyBottomSearchLayoutRules()
        applyBalancedRecyclerPadding()
        updateDotWaveVisibility()
    }

    fun applyHiddenFilter(force: Boolean = false) {
        val hidden = prefs.hiddenPackages
        if (!force && lastAppliedHiddenPackages == hidden) {
            return
        }
        lastAppliedHiddenPackages = hidden.toSet()
        lastClusterSignature = 0
        mainAppsList?.updateItemFilter(Predicate { info ->
            val pkg = info?.targetComponent?.packageName ?: info?.targetPackage
            mPersonalMatcher.test(info) && (pkg == null || !hidden.contains(pkg))
        })
        val workUserMatcher = mWorkManager.userMatcher
        workAppsList?.updateItemFilter(Predicate { info ->
            val pkg = info?.targetComponent?.packageName ?: info?.targetPackage
            info != null && workUserMatcher.test(info.user) && (pkg == null || !hidden.contains(pkg))
        })
        applyModeItemsIfNeeded()
    }

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    private fun safeNotifyAdapter(adapter: AllAppsGridAdapter?, rv: RecyclerView?) {
        if (adapter == null) return
        if (rv != null && rv.isComputingLayout) {
            rv.post {
                if (isAttachedToWindow) {
                    applyingDecorations = true
                    adapter.notifyDataSetChanged()
                    applyingDecorations = false
                }
            }
        } else {
            applyingDecorations = true
            adapter.notifyDataSetChanged()
            applyingDecorations = false
        }
    }

    fun refreshDrawerLayoutMode() {
        lastClusterSignature = 0
        mainAdapter?.layoutManager?.spanSizeLookup?.apply {
            invalidateSpanIndexCache()
            invalidateSpanGroupIndexCache()
        }
        workAdapter?.layoutManager?.spanSizeLookup?.apply {
            invalidateSpanIndexCache()
            invalidateSpanGroupIndexCache()
        }
        mainAppsList?.updateAdapterItems()
        workAppsList?.updateAdapterItems()
        applyModeItemsIfNeeded(forceRebuild = true)
        applyBottomSearchLayoutRules()
        applyBalancedRecyclerPadding()
        updateDotWaveVisibility()
    }

    private fun applyModeItemsIfNeeded(forceRebuild: Boolean = false) {
        removeCallbacks(listSyncObserver.schedule)
        if (isSearching) return
        when (prefs.drawerLayoutMode) {
            NothingPrefs.DrawerLayoutMode.CATEGORIES -> {
                applySmartClustersToList(mainAppsList, mainAdapter, findViewById(com.android.launcher3.R.id.apps_list_view), forceRebuild)
                applySmartClustersToList(workAppsList, workAdapter, findViewById(com.android.launcher3.R.id.apps_list_view_work), forceRebuild)
            }
            NothingPrefs.DrawerLayoutMode.GRID,
            NothingPrefs.DrawerLayoutMode.LIST -> {
                if (forceRebuild) {
                    safeNotifyAdapter(mainAdapter, findViewById(com.android.launcher3.R.id.apps_list_view))
                    safeNotifyAdapter(workAdapter, findViewById(com.android.launcher3.R.id.apps_list_view_work))
                }
            }
        }
    }

    private fun applySmartClustersToList(
        list: AlphabeticalAppsList?,
        adapter: AllAppsGridAdapter?,
        rv: RecyclerView?,
        forceRebuild: Boolean
    ) {
        if (list == null || adapter == null) return
        if (!forceRebuild) {
            val current = list.adapterItems
            for (i in 0 until current.size) {
                if (current[i] is ClusterPairAdapterItem) return
            }
        } else {
            list.updateAdapterItems()
        }
        val items = list.adapterItems
        val seen = HashSet<ComponentKey>(items.size)
        val uniqueApps = ArrayList<AppInfo>(items.size)
        val appsByPkg = HashMap<String, ArrayList<AppInfo>>()
        for (i in 0 until items.size) {
            val info = items[i].itemInfo ?: continue
            val key = ComponentKey(info.componentName, info.user)
            if (!seen.add(key)) continue
            uniqueApps += info
            val pkg = info.componentName?.packageName ?: info.targetPackage
            if (!pkg.isNullOrBlank()) {
                appsByPkg.getOrPut(pkg) { ArrayList() }.add(info)
            }
        }
        val manualFolders = DrawerFolderStore.list(context)
        val claimedKeys = HashSet<ComponentKey>()
        val manualClusters = ArrayList<SmartCluster>(manualFolders.size)
        val locale = Locale.getDefault()
        val titleComparator = Comparator<AppInfo> { a, b ->
            val ta = a.title?.toString()?.lowercase(locale).orEmpty()
            val tb = b.title?.toString()?.lowercase(locale).orEmpty()
            ta.compareTo(tb)
        }
        for (folder in manualFolders) {
            val folderApps = ArrayList<AppInfo>(folder.packages.size)
            for (pkg in folder.packages) {
                val matches = appsByPkg[pkg] ?: continue
                for (app in matches) {
                    val key = ComponentKey(app.componentName, app.user)
                    folderApps += app
                    claimedKeys += key
                }
            }
            if (folderApps.isNotEmpty()) {
                folderApps.sortWith(titleComparator)
                manualClusters += SmartCluster(
                    key = "manual:${folder.id}",
                    title = folder.name,
                    apps = folderApps
                )
            }
        }
        val grouped = EnumMap<AppCategorizer.Bucket, ArrayList<AppInfo>>(AppCategorizer.Bucket::class.java)
        for (i in 0 until uniqueApps.size) {
            val info = uniqueApps[i]
            val key = ComponentKey(info.componentName, info.user)
            if (key in claimedKeys) continue
            val bucket = AppCategorizer.bucketFor(context, info)
            grouped.getOrPut(bucket) { ArrayList() }.add(info)
        }
        if (manualClusters.isEmpty() && grouped.isEmpty()) {
            items.clear()
            list.fastScrollerSections.clear()
            safeNotifyAdapter(adapter, rv)
            return
        }

        val clusters = ArrayList<SmartCluster>(manualClusters.size + grouped.size)
        clusters.addAll(manualClusters)
        for (bucket in AppCategorizer.Bucket.entries) {
            val bucketApps = grouped[bucket] ?: continue
            if (bucketApps.isEmpty()) continue
            bucketApps.sortWith(titleComparator)
            clusters += SmartCluster(
                key = bucket.name,
                title = context.getString(bucket.titleRes),
                apps = bucketApps
            )
        }

        val rebuilt = ArrayList<BaseAllAppsAdapter.AdapterItem>((clusters.size + 1) / 2)
        val sections = ArrayList<AlphabeticalAppsList.FastScrollSectionInfo>(clusters.size)
        var rowIdx = 0
        var i = 0
        while (i < clusters.size) {
            val left = clusters[i]
            val right = clusters.getOrNull(i + 1)
            sections += AlphabeticalAppsList.FastScrollSectionInfo(left.title.take(3).uppercase(locale), rowIdx)
            rebuilt += ClusterPairAdapterItem(left, right).apply { rowIndex = rowIdx++ }
            i += 2
        }

        var sig = 17
        sig = 31 * sig + com.nothinglauncher.icons.NothingIconLogic.currentStyle(context).ordinal
        sig = 31 * sig + com.nothinglauncher.icons.NothingIconLogic.currentShape(context).ordinal
        sig = 31 * sig + if (com.nothinglauncher.LucentSurfaces.isNight(context)) 1 else 0
        val customLabels = prefs.customAppLabels
        for (c in clusters) {
            sig = 31 * sig + c.key.hashCode()
            sig = 31 * sig + c.title.hashCode()
            sig = 31 * sig + c.apps.size
            for (app in c.apps) {
                val flat = app.componentName?.flattenToString().orEmpty()
                sig = 31 * sig + flat.hashCode()
                sig = 31 * sig + (app.user?.hashCode() ?: 0)
                sig = 31 * sig + (customLabels[flat]?.hashCode() ?: 0)
            }
        }
        val alreadyClustered = items.isNotEmpty() && items[0] is ClusterPairAdapterItem
        if (list === mainAppsList && !forceRebuild && alreadyClustered && sig == lastClusterSignature) {
            return
        }
        if (list === mainAppsList) lastClusterSignature = sig
        items.clear()
        items.addAll(rebuilt)
        list.fastScrollerSections.clear()
        list.fastScrollerSections.addAll(sections)
        adapter.layoutManager.spanSizeLookup.apply {
            invalidateSpanIndexCache()
            invalidateSpanGroupIndexCache()
        }
        safeNotifyAdapter(adapter, rv)
    }

    fun toggleCategory(key: String) {
        if (!collapsedBuckets.add(key)) {
            collapsedBuckets.remove(key)
        }
        if (prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
            refreshDrawerLayoutMode()
        }
    }

    fun isCategoryCollapsed(key: String): Boolean = collapsedBuckets.contains(key)

    fun openVault() {
        HiddenVaultSheet.openWithAuth(mActivityContext) {
            applyHiddenFilter()
        }
    }
}

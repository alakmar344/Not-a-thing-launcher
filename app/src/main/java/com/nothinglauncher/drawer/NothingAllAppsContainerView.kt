package com.nothinglauncher.drawer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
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
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.core.LauncherStateStore
import java.util.EnumMap
import java.util.Locale
import java.util.function.Predicate
import kotlin.math.abs

/**
 * Custom [LauncherAllAppsContainerView] wired via `res/layout/all_apps.xml` overlay:
 * - Installs [NothingSearchAdapterProvider] for inline Command Cards, themed List rows, and Smart Categories
 * - Paints rounded tonal bento card wells behind each Category group ([CategoryCardDecoration])
 * - Filters Vault-hidden apps cleanly across rebinds and keeps icons synced with `Topic.ICONS`/`LABELS`
 * - Supports instant Grid <-> List <-> Groups switching + refined Dot-Wave A-Z rail
 */
class NothingAllAppsContainerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LauncherAllAppsContainerView(context, attrs, defStyleAttr) {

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

    /**
     * Draws calm rounded tonal card wells behind each category group (header + its icon rows)
     * in `CATEGORIES` mode so Smart Drawer matches the iOS App Library / Nothing OS 3.0 card aesthetic.
     */
    private inner class CategoryCardDecoration : RecyclerView.ItemDecoration() {
        private val density = context.resources.displayMetrics.density
        private val insetX = 12f * density
        private val bottomPad = 10f * density
        private val groupGap = (12f * density).toInt()
        private val cornerR = 24f * density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (0.6f * density).coerceAtLeast(1f)
        }
        private val cardRect = RectF()

        override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
            if (isSearching || prefs.drawerLayoutMode != NothingPrefs.DrawerLayoutMode.CATEGORIES) return
            val pos = parent.getChildAdapterPosition(view)
            val adapter = parent.adapter ?: return
            if (pos > 0 && pos < adapter.itemCount && adapter.getItemViewType(pos) == NothingSearchAdapterProvider.VIEW_TYPE_CATEGORY) {
                outRect.top = groupGap
            }
        }

        override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            if (isSearching || prefs.drawerLayoutMode != NothingPrefs.DrawerLayoutMode.CATEGORIES) return
            val adapter = parent.adapter ?: return
            val count = parent.childCount
            if (count == 0) return

            val isNight = LiquidGlassDrawable.isNight(context)
            fillPaint.color = ContextCompat.getColor(context, R.color.surface)
            rimPaint.color = if (isNight) 0x16FFFFFF else 0x101A1E28

            val left = insetX
            val right = parent.width - insetX
            if (right <= left) return

            var groupTop = Float.NaN
            var groupBottom = Float.NaN
            var hasOpenGroup = false

            fun flush() {
                if (!hasOpenGroup || groupTop.isNaN() || groupBottom.isNaN()) return
                cardRect.set(left, groupTop, right, groupBottom + bottomPad)
                canvas.drawRoundRect(cardRect, cornerR, cornerR, fillPaint)
                canvas.drawRoundRect(cardRect, cornerR, cornerR, rimPaint)
                hasOpenGroup = false
                groupTop = Float.NaN
                groupBottom = Float.NaN
            }

            for (i in 0 until count) {
                val child = parent.getChildAt(i)
                val pos = parent.getChildAdapterPosition(child)
                if (pos == RecyclerView.NO_POSITION || pos >= adapter.itemCount) continue
                val viewType = adapter.getItemViewType(pos)
                val top = child.top.toFloat() + child.translationY
                val bot = child.bottom.toFloat() + child.translationY

                if (viewType == NothingSearchAdapterProvider.VIEW_TYPE_CATEGORY) {
                    flush()
                    hasOpenGroup = true
                    groupTop = top
                    groupBottom = bot
                } else if (viewType == BaseAllAppsAdapter.VIEW_TYPE_ICON) {
                    if (!hasOpenGroup) {
                        // Group started above the viewport; anchor smoothly off the top edge.
                        hasOpenGroup = true
                        groupTop = minOf(top - cornerR, -cornerR)
                    }
                    groupBottom = maxOf(groupBottom, bot)
                }
            }
            flush()
        }
    }

    private val prefs: NothingPrefs by lazy(LazyThreadSafetyMode.NONE) { NothingPrefs.get(context) }
    private val collapsedBuckets = HashSet<String>()
    private var mainAppsList: AlphabeticalAppsList? = null
    private var workAppsList: AlphabeticalAppsList? = null
    private var searchAppsList: AlphabeticalAppsList? = null
    private var mainAdapter: AllAppsGridAdapter? = null
    private var workAdapter: AllAppsGridAdapter? = null
    private var observedMainAdapter: AllAppsGridAdapter? = null
    private var observedWorkAdapter: AllAppsGridAdapter? = null
    private var applyingCategories = false
    private var dotWaveIndex: DotWaveIndexView? = null
    private var stateSub: LauncherStateStore.Subscription? = null
    private val categoryCardDecoration by lazy(LazyThreadSafetyMode.NONE) { CategoryCardDecoration() }
    private val hookedRvs = java.util.Collections.newSetFromMap(java.util.WeakHashMap<RecyclerView, Boolean>())
    private val pipScrollListener = object : RecyclerView.OnScrollListener() {
        private var wasDragging = false

        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                wasDragging = true
            } else if (newState == RecyclerView.SCROLL_STATE_IDLE && wasDragging) {
                wasDragging = false
                if (!recyclerView.canScrollVertically(-1) || !recyclerView.canScrollVertically(1)) {
                    PipInteractions.notifyNod(PipInteractions.Scope.DRAWER)
                } else {
                    PipInteractions.notifyGaze(PipInteractions.Scope.DRAWER, 0f, 0f)
                }
            }
        }

        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            if (dy != 0) {
                PipInteractions.notifyWindMomentum(
                    PipInteractions.Scope.DRAWER,
                    dxVelocityNorm = 0f,
                    dyVelocityNorm = (dy / 45f).coerceIn(-1f, 1f)
                )
                PipInteractions.notifyScroll(
                    PipInteractions.Scope.DRAWER,
                    dx = 0f,
                    dy = dy.toFloat(),
                    fast = abs(dy) > 95
                )
            }
        }
    }

    private val categorySyncObserver = object : RecyclerView.AdapterDataObserver() {
        val schedule = Runnable {
            if (!applyingCategories) applyCategoriesIfNeeded()
        }

        override fun onChanged() {
            if (!applyingCategories) {
                removeCallbacks(schedule)
                post(schedule)
            }
        }

        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
            if (!applyingCategories) {
                removeCallbacks(schedule)
                post(schedule)
            }
        }

        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) {
            if (!applyingCategories) {
                removeCallbacks(schedule)
                post(schedule)
            }
        }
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
                if (baseType == BaseAllAppsAdapter.VIEW_TYPE_ICON &&
                    !isSearching &&
                    prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.LIST
                ) {
                    return NothingSearchAdapterProvider.VIEW_TYPE_LIST_APP
                }
                return baseType
            }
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
                        item.viewType == NothingSearchAdapterProvider.VIEW_TYPE_CATEGORY
                    ) {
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
        }
        return adapter
    }

    private fun ensureObserverAttached() {
        mainAdapter?.let { adapter ->
            if (observedMainAdapter !== adapter) {
                observedMainAdapter?.unregisterAdapterDataObserver(categorySyncObserver)
                adapter.registerAdapterDataObserver(categorySyncObserver)
                observedMainAdapter = adapter
            }
        }
        workAdapter?.let { adapter ->
            if (observedWorkAdapter !== adapter) {
                observedWorkAdapter?.unregisterAdapterDataObserver(categorySyncObserver)
                adapter.registerAdapterDataObserver(categorySyncObserver)
                observedWorkAdapter = adapter
            }
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        ensureObserverAttached()
        ensureDotWaveAttached()
        searchRecyclerView?.let { srv ->
            searchAppsList = srv.apps as? AlphabeticalAppsList
        }
        applyHiddenFilter()
        updateDotWaveVisibility()
        applyBalancedRecyclerPadding()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureObserverAttached()
        stateSub?.unsubscribe()
        stateSub = LauncherStateStore.subscribe(
            LauncherStateStore.Topic.ICONS,
            LauncherStateStore.Topic.LABELS,
            LauncherStateStore.Topic.THEME,
            LauncherStateStore.Topic.ACCENT
        ) {
            post {
                if (isAttachedToWindow) {
                    safeNotifyAdapter(mainAdapter, findViewById(com.android.launcher3.R.id.apps_list_view))
                    safeNotifyAdapter(workAdapter, findViewById(com.android.launcher3.R.id.apps_list_view_work))
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(categorySyncObserver.schedule)
        stateSub?.unsubscribe()
        stateSub = null
        observedMainAdapter?.unregisterAdapterDataObserver(categorySyncObserver)
        observedMainAdapter = null
        observedWorkAdapter?.unregisterAdapterDataObserver(categorySyncObserver)
        observedWorkAdapter = null
        super.onDetachedFromWindow()
    }

    override fun setSearchResults(results: ArrayList<BaseAllAppsAdapter.AdapterItem>?) {
        super.setSearchResults(results)
        updateDotWaveVisibility()
    }

    override fun setSearchResults(results: ArrayList<BaseAllAppsAdapter.AdapterItem>?, searchResultCode: Int) {
        super.setSearchResults(results, searchResultCode)
        updateDotWaveVisibility()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration?) {
        super.onConfigurationChanged(newConfig)
        post {
            if (isAttachedToWindow) refreshDrawerLayoutMode()
        }
    }

    private fun ensureDotWaveAttached() {
        if (dotWaveIndex != null) return
        val d = resources.displayMetrics.density
        val headerId = R.id.all_apps_header
        val lp = RelativeLayout.LayoutParams(
            (92 * d).toInt(),
            RelativeLayout.LayoutParams.MATCH_PARENT
        ).apply {
            addRule(RelativeLayout.ALIGN_PARENT_END)
            addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
            if (findViewById<View?>(headerId) != null) {
                addRule(RelativeLayout.ALIGN_TOP, headerId)
                topMargin = (14 * d).toInt()
            } else {
                topMargin = (180 * d).toInt()
            }
            bottomMargin = (36 * d).toInt()
        }
        val wave = DotWaveIndexView(context).apply {
            layoutParams = lp
            onLetterSelected = { letter -> scrollToLetter(letter) }
            onScrubStateChanged = { letter ->
                val headerContainer = findViewById<android.view.ViewGroup?>(R.id.all_apps_header)
                val header = (headerContainer as? DrawerHeader)
                    ?: headerContainer?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { g.getChildAt(it) as? DrawerHeader } }
                    ?: (0 until childCount).firstNotNullOfOrNull { getChildAt(it) as? DrawerHeader }
                header?.showScrubLetter(letter)
            }
        }
        addView(wave)
        dotWaveIndex = wave
        updateDotWaveVisibility()
    }

    private fun updateDotWaveVisibility() {
        val wave = dotWaveIndex ?: return
        val showWave = !isSearching && prefs.drawerLayoutMode != NothingPrefs.DrawerLayoutMode.CATEGORIES
        wave.visibility = if (showWave) View.VISIBLE else View.GONE
        findViewById<View?>(R.id.fast_scroller)?.visibility =
            if (showWave) View.GONE else View.VISIBLE
        if (showWave) wave.bringToFront()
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
                startPx = (16 * d).toInt()
                endPx = (16 * d).toInt()
            }
            NothingPrefs.DrawerLayoutMode.GRID -> {
                startPx = (14 * d).toInt()
                endPx = (28 * d).toInt()
            }
        }
        fun pad(rv: RecyclerView?) {
            rv ?: return
            rv.setPaddingRelative(startPx, rv.paddingTop.coerceAtLeast((8 * d).toInt()), endPx, rv.paddingBottom.coerceAtLeast((36 * d).toInt()))
            rv.invalidateItemDecorations()
        }
        pad(findViewById(com.android.launcher3.R.id.apps_list_view))
        pad(findViewById(com.android.launcher3.R.id.apps_list_view_work))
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
        ensureDotWaveAttached()
        val highTier = com.nothinglauncher.perf.VisualTier.current(context) != com.nothinglauncher.perf.VisualTier.Tier.LITE
        fun tuneRv(rv: RecyclerView?) {
            rv ?: return
            rv.setHasFixedSize(true)
            if (highTier) rv.setItemViewCacheSize(16)
            if (hookedRvs.add(rv)) {
                rv.addOnScrollListener(pipScrollListener)
                if (rv.id == com.android.launcher3.R.id.apps_list_view || rv.id == com.android.launcher3.R.id.apps_list_view_work) {
                    rv.addItemDecoration(categoryCardDecoration)
                }
            }
        }
        tuneRv(findViewById<RecyclerView?>(com.android.launcher3.R.id.apps_list_view))
        tuneRv(findViewById<RecyclerView?>(com.android.launcher3.R.id.apps_list_view_work))
        tuneRv(activeRecyclerView)
        tuneRv(searchRecyclerView)
        AppCategorizer.prewarmAsync(context, appsStore?.apps) {
            if (isAttachedToWindow && prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
                applyCategoriesIfNeeded(forceRebuild = true)
            }
        }
        searchRecyclerView?.let { srv ->
            searchAppsList = srv.apps as? AlphabeticalAppsList
        }
        applyHiddenFilter()
        applyBalancedRecyclerPadding()
        updateDotWaveVisibility()
    }

    fun applyHiddenFilter() {
        val prefs = NothingPrefs.get(context)
        val hidden = prefs.hiddenPackages
        mainAppsList?.updateItemFilter(Predicate { info ->
            val pkg = info?.targetComponent?.packageName ?: info?.targetPackage
            mPersonalMatcher.test(info) && (pkg == null || !hidden.contains(pkg))
        })
        val workUserMatcher = mWorkManager.userMatcher
        workAppsList?.updateItemFilter(Predicate { info ->
            val pkg = info?.targetComponent?.packageName ?: info?.targetPackage
            info != null && workUserMatcher.test(info.user) && (pkg == null || !hidden.contains(pkg))
        })
        applyCategoriesIfNeeded()
    }

    private fun safeNotifyAdapter(adapter: AllAppsGridAdapter?, rv: RecyclerView?) {
        if (adapter == null) return
        if (rv != null && rv.isComputingLayout) {
            rv.post {
                if (isAttachedToWindow) {
                    applyingCategories = true
                    adapter.notifyDataSetChanged()
                    applyingCategories = false
                }
            }
        } else {
            applyingCategories = true
            adapter.notifyDataSetChanged()
            applyingCategories = false
        }
    }

    fun refreshDrawerLayoutMode() {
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
        if (prefs.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.CATEGORIES) {
            applyCategoriesIfNeeded(forceRebuild = true)
        } else {
            safeNotifyAdapter(mainAdapter, findViewById(com.android.launcher3.R.id.apps_list_view))
            safeNotifyAdapter(workAdapter, findViewById(com.android.launcher3.R.id.apps_list_view_work))
        }
        applyBalancedRecyclerPadding()
        updateDotWaveVisibility()
    }

    private fun applyCategoriesIfNeeded(forceRebuild: Boolean = false) {
        removeCallbacks(categorySyncObserver.schedule)
        if (isSearching) return
        if (prefs.drawerLayoutMode != NothingPrefs.DrawerLayoutMode.CATEGORIES) return
        applyCategoriesToList(mainAppsList, mainAdapter, findViewById(com.android.launcher3.R.id.apps_list_view), forceRebuild)
        applyCategoriesToList(workAppsList, workAdapter, findViewById(com.android.launcher3.R.id.apps_list_view_work), forceRebuild)
    }

    private fun applyCategoriesToList(
        list: AlphabeticalAppsList?,
        adapter: AllAppsGridAdapter?,
        rv: RecyclerView?,
        forceRebuild: Boolean
    ) {
        if (list == null || adapter == null) return
        val items = list.adapterItems
        if (!forceRebuild) {
            for (i in 0 until items.size) {
                if (items[i] is CategoryAdapterItem) return
            }
        }
        val seen = HashSet<ComponentKey>(items.size)
        val grouped = EnumMap<AppCategorizer.Bucket, ArrayList<AppInfo>>(AppCategorizer.Bucket::class.java)
        var totalApps = 0
        for (i in 0 until items.size) {
            val info = items[i].itemInfo ?: continue
            val key = ComponentKey(info.componentName, info.user)
            if (!seen.add(key)) continue
            val bucket = AppCategorizer.bucketFor(context, info)
            grouped.getOrPut(bucket) { ArrayList() }.add(info)
            totalApps++
        }
        if (totalApps == 0) {
            items.clear()
            list.fastScrollerSections.clear()
            safeNotifyAdapter(adapter, rv)
            return
        }

        val rebuilt = ArrayList<BaseAllAppsAdapter.AdapterItem>(totalApps + grouped.size)
        val sections = ArrayList<AlphabeticalAppsList.FastScrollSectionInfo>(grouped.size)
        val cols = mActivityContext.deviceProfile.numShownAllAppsColumns.coerceAtLeast(1)
        val locale = Locale.getDefault()
        val titleComparator = Comparator<AppInfo> { a, b ->
            val ta = a.title?.toString()?.lowercase(locale).orEmpty()
            val tb = b.title?.toString()?.lowercase(locale).orEmpty()
            ta.compareTo(tb)
        }
        var rowIndex = 0
        for (bucket in AppCategorizer.Bucket.entries) {
            val bucketApps = grouped[bucket] ?: continue
            if (bucketApps.isEmpty()) continue
            bucketApps.sortWith(titleComparator)
            val bucketTitle = context.getString(bucket.titleRes)
            val headerPos = rebuilt.size
            sections += AlphabeticalAppsList.FastScrollSectionInfo(
                bucketTitle.take(3).uppercase(locale),
                headerPos
            )
            val isCollapsed = collapsedBuckets.contains(bucket.name)
            rebuilt += CategoryAdapterItem(
                key = bucket.name,
                title = bucketTitle,
                count = bucketApps.size,
                collapsed = isCollapsed
            ).apply {
                this.rowIndex = rowIndex++
            }
            if (!isCollapsed) {
                for (idx in 0 until bucketApps.size) {
                    val item = BaseAllAppsAdapter.AdapterItem.asApp(bucketApps[idx])
                    item.rowIndex = rowIndex + idx / cols
                    item.rowAppIndex = idx % cols
                    rebuilt += item
                }
                rowIndex += (bucketApps.size + cols - 1) / cols
            }
        }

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
        PipInteractions.notifyNod(PipInteractions.Scope.DRAWER)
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

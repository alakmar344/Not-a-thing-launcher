package com.nothinglauncher.drawer

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.android.launcher3.allapps.AllAppsRecyclerView
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.search.DefaultSearchAdapterProvider
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.views.ActivityContext
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.IconFactory
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingBubbleTextView
import com.nothinglauncher.icons.NothingIconLogic

/**
 * Renders v28.0 App Drawer custom view types inside Launcher3's stock [com.android.launcher3.allapps.AllAppsGridAdapter]
 * without modifying `third_party/aosp/`:
 * - [VIEW_TYPE_FREQUENT_ROW]: borderless 4-icon Frequent row using [NothingBubbleTextView] (`FLAG_THEMED`) + 0.5dp hairline
 * - [VIEW_TYPE_CLUSTER_PAIR]: iOS App Library-style 2×2 Smart Cluster cards (3 direct-launch icons + mini expand quadrant)
 * - [VIEW_TYPE_SEARCH_APP]: bottom-up search app match rows with trailing "Open" cue on best match
 * - [VIEW_TYPE_LIST_APP]: spacious themed alphabetical list rows
 * - [VIEW_TYPE_COMMAND]: inline [com.nothinglauncher.search.CommandEngine] cards
 * - [VIEW_TYPE_CATEGORY]: legacy section header kept for layout compatibility
 */
class NothingSearchAdapterProvider(
    private val appContext: Context,
    launcher: ActivityContext,
    private val isSearchingProvider: () -> Boolean = { false },
    private val itemLookup: (position: Int, inSearch: Boolean) -> BaseAllAppsAdapter.AdapterItem?
) : DefaultSearchAdapterProvider(launcher) {

    private var highlighted: View? = null

    override fun isViewSupported(viewType: Int): Boolean =
        viewType == VIEW_TYPE_COMMAND ||
            viewType == VIEW_TYPE_LIST_APP ||
            viewType == VIEW_TYPE_CATEGORY ||
            viewType == VIEW_TYPE_FREQUENT_ROW ||
            viewType == VIEW_TYPE_CLUSTER_PAIR ||
            viewType == VIEW_TYPE_SEARCH_APP

    override fun getSupportedItemsPerRowArray(): IntArray = intArrayOf(1, 2, 3)

    override fun getItemsPerRow(viewType: Int, appsPerRow: Int): Int = when (viewType) {
        VIEW_TYPE_LIST_APP -> com.nothinglauncher.BigScreenUi.drawerListColumns(appContext)
        VIEW_TYPE_COMMAND -> com.nothinglauncher.BigScreenUi.searchCommandColumns(appContext)
        VIEW_TYPE_CATEGORY,
        VIEW_TYPE_FREQUENT_ROW,
        VIEW_TYPE_CLUSTER_PAIR,
        VIEW_TYPE_SEARCH_APP -> 1
        else -> appsPerRow
    }

    override fun onCreateViewHolder(
        layoutInflater: LayoutInflater,
        parent: ViewGroup,
        viewType: Int
    ): BaseAllAppsAdapter.ViewHolder? = when (viewType) {
        VIEW_TYPE_COMMAND -> {
            val v = layoutInflater.inflate(R.layout.item_search_command, parent, false)
            Tactile.press(v, 0.98f)
            BaseAllAppsAdapter.ViewHolder(v)
        }
        VIEW_TYPE_LIST_APP -> {
            val v = layoutInflater.inflate(R.layout.item_drawer_list_app, parent, false)
            Tactile.press(v, 0.985f)
            BaseAllAppsAdapter.ViewHolder(v)
        }
        VIEW_TYPE_SEARCH_APP -> {
            val v = layoutInflater.inflate(R.layout.item_drawer_search_app, parent, false)
            Tactile.press(v, 0.985f)
            BaseAllAppsAdapter.ViewHolder(v)
        }
        VIEW_TYPE_FREQUENT_ROW -> {
            val v = layoutInflater.inflate(R.layout.item_drawer_frequent_row, parent, false)
            BaseAllAppsAdapter.ViewHolder(v)
        }
        VIEW_TYPE_CLUSTER_PAIR -> {
            val v = layoutInflater.inflate(R.layout.item_drawer_cluster_pair, parent, false)
            BaseAllAppsAdapter.ViewHolder(v)
        }
        VIEW_TYPE_CATEGORY -> {
            val v = layoutInflater.inflate(R.layout.item_drawer_category, parent, false)
            BaseAllAppsAdapter.ViewHolder(v)
        }
        else -> null
    }

    private fun lookupAdapterItem(
        view: View,
        position: Int,
        inSearch: Boolean
    ): BaseAllAppsAdapter.AdapterItem? {
        val attached = (view.parent as? AllAppsRecyclerView)?.apps?.adapterItems?.getOrNull(position)
        return attached ?: itemLookup(position, inSearch)
    }

    override fun onBindView(holder: BaseAllAppsAdapter.ViewHolder, position: Int) {
        if (position == 0 && isSearchingProvider()) {
            highlighted = holder.itemView
        } else if (holder.itemView === highlighted && (!isSearchingProvider() || position != 0)) {
            highlighted = null
        }
        when (holder.itemViewType) {
            VIEW_TYPE_COMMAND -> bindCommand(holder.itemView, position)
            VIEW_TYPE_LIST_APP -> bindListApp(holder.itemView, position)
            VIEW_TYPE_SEARCH_APP -> bindSearchApp(holder.itemView, position)
            VIEW_TYPE_FREQUENT_ROW -> bindFrequentRow(holder.itemView, position)
            VIEW_TYPE_CLUSTER_PAIR -> bindClusterPair(holder.itemView, position)
            VIEW_TYPE_CATEGORY -> bindCategory(holder.itemView, position)
            else -> super.onBindView(holder, position)
        }
    }

    private class CatHolder(
        val dot: View,
        val title: TextView,
        val count: TextView?,
        val chevron: ImageView?
    )

    private class CmdHolder(
        val badge: TextView,
        val title: TextView,
        val subtitle: TextView,
        val swatch: View?
    )

    private class ListAppHolder(
        val title: TextView,
        val iconView: ImageView,
        val tag: TextView,
        val divider: View?
    )

    private class SearchAppHolder(
        val iconView: ImageView,
        val title: TextView,
        val action: TextView,
        val divider: View?
    )

    private class ClusterSideHolder(
        val container: View,
        val card: View,
        val title: TextView,
        val icons: Array<ImageView>,
        val miniQuad: View,
        val miniIcons: Array<ImageView>
    )

    private class ClusterPairHolder(
        val left: ClusterSideHolder,
        val right: ClusterSideHolder
    )

    private val prefs by lazy(LazyThreadSafetyMode.NONE) { NothingPrefs.get(appContext) }

    private fun bindFrequentRow(view: View, position: Int) {
        val item = lookupAdapterItem(view, position, false)
            as? NothingAllAppsContainerView.FrequentRowAdapterItem ?: return
        val row = view.findViewById<ViewGroup>(R.id.frequentIconsRow) ?: return
        val inflater = LayoutInflater.from(view.context)
        val apps = item.apps.take(4)
        val cols = mLauncher.deviceProfile.numShownAllAppsColumns.coerceAtLeast(4)
        val d = view.resources.displayMetrics.density

        row.removeAllViews()
        for (i in 0 until cols) {
            val info = apps.getOrNull(i)
            if (info != null) {
                val btv = inflater.inflate(R.layout.all_apps_prediction_row_icon, row, false) as NothingBubbleTextView
                btv.applyFromApplicationInfo(info)
                val custom = info.componentName?.let { prefs.customAppLabels[it.flattenToString()] }
                if (!custom.isNullOrBlank()) {
                    btv.text = custom
                }
                btv.setTextColor(ContextCompat.getColor(view.context, R.color.text_primary))
                btv.setOnClickListener(mLauncher.itemOnClickListener)
                btv.setOnLongClickListener(mLauncher.allAppsItemLongClickListener)
                val cellH = mLauncher.deviceProfile.allAppsProfile.cellHeightPx.takeIf { it > 0 }
                    ?: (92 * d).toInt()
                btv.layoutParams = android.widget.LinearLayout.LayoutParams(
                    0,
                    cellH,
                    1f
                ).apply {
                    marginStart = (2 * d).toInt()
                    marginEnd = (2 * d).toInt()
                }
                row.addView(btv)
            } else {
                row.addView(
                    View(view.context),
                    android.widget.LinearLayout.LayoutParams(0, 1, 1f)
                )
            }
        }
    }

    private fun bindClusterPair(view: View, position: Int) {
        val item = lookupAdapterItem(view, position, false)
            as? NothingAllAppsContainerView.ClusterPairAdapterItem ?: return
        var holder = view.getTag(R.id.nt_view_holder_tag) as? ClusterPairHolder
        if (holder == null) {
            holder = ClusterPairHolder(
                left = ClusterSideHolder(
                    container = view.findViewById(R.id.clusterLeft),
                    card = view.findViewById(R.id.clusterLeftCard),
                    title = view.findViewById(R.id.clusterLeftTitle),
                    icons = arrayOf(
                        view.findViewById(R.id.clusterLeftIcon0),
                        view.findViewById(R.id.clusterLeftIcon1),
                        view.findViewById(R.id.clusterLeftIcon2),
                        view.findViewById(R.id.clusterLeftIcon3)
                    ),
                    miniQuad = view.findViewById(R.id.clusterLeftMiniQuad),
                    miniIcons = arrayOf(
                        view.findViewById(R.id.clusterLeftMini0),
                        view.findViewById(R.id.clusterLeftMini1),
                        view.findViewById(R.id.clusterLeftMini2),
                        view.findViewById(R.id.clusterLeftMini3)
                    )
                ),
                right = ClusterSideHolder(
                    container = view.findViewById(R.id.clusterRight),
                    card = view.findViewById(R.id.clusterRightCard),
                    title = view.findViewById(R.id.clusterRightTitle),
                    icons = arrayOf(
                        view.findViewById(R.id.clusterRightIcon0),
                        view.findViewById(R.id.clusterRightIcon1),
                        view.findViewById(R.id.clusterRightIcon2),
                        view.findViewById(R.id.clusterRightIcon3)
                    ),
                    miniQuad = view.findViewById(R.id.clusterRightMiniQuad),
                    miniIcons = arrayOf(
                        view.findViewById(R.id.clusterRightMini0),
                        view.findViewById(R.id.clusterRightMini1),
                        view.findViewById(R.id.clusterRightMini2),
                        view.findViewById(R.id.clusterRightMini3)
                    )
                )
            )
            view.setTag(R.id.nt_view_holder_tag, holder)
        }
        bindSingleCluster(view.context, holder.left, item.left)
        bindSingleCluster(view.context, holder.right, item.right)
    }

    private fun bindSingleCluster(
        ctx: Context,
        side: ClusterSideHolder,
        cluster: NothingAllAppsContainerView.SmartCluster?
    ) {
        if (cluster == null) {
            side.container.visibility = View.INVISIBLE
            return
        }
        side.container.visibility = View.VISIBLE
        val d = ctx.resources.displayMetrics.density
        val isNight = LiquidGlassDrawable.isNight(ctx)
        val radiusPx = 24f * d
        val curBg = side.card.background as? LiquidGlassDrawable
        if (curBg == null || !curBg.matchesConfig(radiusPx, isNight, LiquidGlassDrawable.Style.CARD)) {
            side.card.background = LiquidGlassDrawable.forCard(ctx, darkMode = isNight, radiusPx = radiusPx)
        }
        side.title.text = cluster.title
        val openSheet = View.OnClickListener {
            Tactile.tick(it)
            SmartClusterSheet.show(ctx, cluster.title, cluster.apps)
        }
        Tactile.press(side.title, 0.96f)
        Tactile.press(side.card, 0.97f)
        side.title.setOnClickListener(openSheet)
        side.card.setOnClickListener(openSheet)

        val apps = cluster.apps
        val iconPx = (52 * d).toInt()
        val miniPx = (24 * d).toInt()
        val hasOverflow = apps.size > 4

        for (i in 0 until 3) {
            val iv = side.icons[i]
            val app = apps.getOrNull(i)
            if (app != null) {
                iv.visibility = View.VISIBLE
                iv.contentDescription = app.componentName?.let { prefs.customAppLabels[it.flattenToString()] } ?: app.title
                SmartClusterSheet.bindThemedIcon(ctx, iv, app, iconPx, prefs)
                Tactile.press(iv, 0.92f)
                iv.setOnClickListener { v ->
                    Tactile.tick(v)
                    SmartClusterSheet.launchApp(ctx, v, app)
                }
                iv.setOnLongClickListener(mLauncher.allAppsItemLongClickListener)
            } else {
                iv.visibility = View.INVISIBLE
                iv.setImageDrawable(null)
                iv.setOnClickListener(null)
                iv.setOnLongClickListener(null)
            }
        }

        if (hasOverflow) {
            side.icons[3].visibility = View.GONE
            side.icons[3].setImageDrawable(null)
            side.miniQuad.visibility = View.VISIBLE
            side.miniQuad.contentDescription = ctx.getString(R.string.nt_cluster_open_cd, cluster.title, apps.size)
            Tactile.press(side.miniQuad, 0.92f)
            side.miniQuad.setOnClickListener(openSheet)
            for (m in 0 until 4) {
                val miniIv = side.miniIcons[m]
                val app = apps.getOrNull(3 + m)
                if (app != null) {
                    miniIv.visibility = View.VISIBLE
                    SmartClusterSheet.bindThemedIcon(ctx, miniIv, app, miniPx, prefs)
                } else {
                    miniIv.visibility = View.INVISIBLE
                    miniIv.setImageDrawable(null)
                }
            }
        } else {
            side.miniQuad.visibility = View.GONE
            side.miniQuad.setOnClickListener(null)
            val fourth = apps.getOrNull(3)
            val iv3 = side.icons[3]
            if (fourth != null) {
                iv3.visibility = View.VISIBLE
                iv3.contentDescription = fourth.componentName?.let { prefs.customAppLabels[it.flattenToString()] } ?: fourth.title
                SmartClusterSheet.bindThemedIcon(ctx, iv3, fourth, iconPx, prefs)
                Tactile.press(iv3, 0.92f)
                iv3.setOnClickListener { v ->
                    Tactile.tick(v)
                    SmartClusterSheet.launchApp(ctx, v, fourth)
                }
                iv3.setOnLongClickListener(mLauncher.allAppsItemLongClickListener)
            } else {
                iv3.visibility = View.INVISIBLE
                iv3.setImageDrawable(null)
                iv3.setOnClickListener(null)
                iv3.setOnLongClickListener(null)
            }
        }
    }

    private fun bindSearchApp(view: View, position: Int) {
        val item = lookupAdapterItem(view, position, true) ?: return
        val info: AppInfo = item.itemInfo ?: return
        val ctx = view.context
        var holder = view.getTag(R.id.nt_view_holder_tag) as? SearchAppHolder
        if (holder == null) {
            holder = SearchAppHolder(
                view.findViewById(R.id.searchAppIcon),
                view.findViewById(R.id.searchAppTitle),
                view.findViewById(R.id.searchAppAction),
                view.findViewById(R.id.searchAppDivider)
            )
            view.setTag(R.id.nt_view_holder_tag, holder)
            view.setOnClickListener(mLauncher.itemOnClickListener)
            view.setOnLongClickListener(mLauncher.allAppsItemLongClickListener)
        }
        val cn = info.componentName
        holder.title.text = cn?.let { prefs.customAppLabels[it.flattenToString()] } ?: info.title
        val isBestAppMatch = position == 0 || (0 until position).none {
            lookupAdapterItem(view, it, true)?.viewType == VIEW_TYPE_SEARCH_APP
        }
        holder.action.isVisible = isBestAppMatch
        holder.action.setTextColor(AccentTheme.accentColor(ctx))
        // With reverseLayout=true, divider sits along the top edge separating matches growing upward.
        holder.divider?.isVisible = position > 0
        view.tag = info

        val size = (42 * ctx.resources.displayMetrics.density).toInt()
        bindRowIcon(ctx, view, holder.iconView, info, size, "search")
    }

    private fun bindCategory(view: View, position: Int) {
        val item = lookupAdapterItem(view, position, false) as? NothingAllAppsContainerView.CategoryAdapterItem ?: return
        var holder = view.getTag(R.id.nt_view_holder_tag) as? CatHolder
        if (holder == null) {
            holder = CatHolder(
                view.findViewById(R.id.catDot),
                view.findViewById(R.id.catTitle),
                view.findViewById(R.id.catCount),
                view.findViewById(R.id.catChevron)
            )
            view.setTag(R.id.nt_view_holder_tag, holder)
            view.setOnClickListener { clicked ->
                val catKey = clicked.tag as? String ?: return@setOnClickListener
                Tactile.tick(clicked)
                (mLauncher.appsView as? NothingAllAppsContainerView)?.toggleCategory(catKey)
            }
        }
        val ctx = view.context
        holder.dot.isVisible = true
        AccentTheme.tintDot(holder.dot, ctx)
        holder.title.text = item.title
        holder.count?.text = item.count.toString()
        holder.chevron?.rotation = if (item.collapsed) 0f else 90f
        view.tag = item.key
    }

    private fun bindCommand(view: View, position: Int) {
        val item = lookupAdapterItem(view, position, true) as? NothingSearchAlgorithm.CommandAdapterItem ?: return
        val cmd = item.command
        val ctx = view.context
        var holder = view.getTag(R.id.nt_view_holder_tag) as? CmdHolder
        if (holder == null) {
            holder = CmdHolder(
                view.findViewById(R.id.cmdBadge),
                view.findViewById(R.id.cmdTitle),
                view.findViewById(R.id.cmdSubtitle),
                view.findViewById(R.id.cmdColorSwatch)
            )
            view.setTag(R.id.nt_view_holder_tag, holder)
            view.setOnClickListener { clicked ->
                val active = clicked.tag as? com.nothinglauncher.search.CommandEngine.CommandResult ?: return@setOnClickListener
                Tactile.confirm(clicked)
                active.action(clicked.context)
            }
        }
        holder.badge.text = com.nothinglauncher.search.CommandEngine.displayBadge(cmd.badge)
        val isAccent = cmd.kind == com.nothinglauncher.search.CommandEngine.Kind.ANSWER
        holder.badge.setBackgroundResource(if (isAccent) R.drawable.bg_pill_white else R.drawable.bg_pill_outline)
        holder.badge.setTextColor(
            if (isAccent) ContextCompat.getColor(ctx, R.color.pill_active_text)
            else AccentTheme.accentColor(ctx)
        )
        holder.title.text = cmd.title
        holder.subtitle.text = cmd.subtitle
        val swatchView = holder.swatch
        if (swatchView != null) {
            val preview = cmd.previewColor
            if (preview != null) {
                val bg = (swatchView.background as? android.graphics.drawable.GradientDrawable)
                    ?: android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        val stroke = (1.5f * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(1)
                        setStroke(stroke, ContextCompat.getColor(ctx, R.color.hairline_strong))
                        swatchView.background = this
                    }
                bg.setColor(preview)
                swatchView.visibility = View.VISIBLE
            } else {
                swatchView.visibility = View.GONE
            }
        }
        view.tag = cmd
    }

    private fun bindListApp(view: View, position: Int) {
        val item = lookupAdapterItem(view, position, false) ?: return
        val info: AppInfo = item.itemInfo ?: return
        val ctx = view.context
        var holder = view.getTag(R.id.nt_view_holder_tag) as? ListAppHolder
        if (holder == null) {
            holder = ListAppHolder(
                view.findViewById(R.id.listAppTitle),
                view.findViewById(R.id.listAppIcon),
                view.findViewById(R.id.listAppTag),
                view.findViewById(R.id.listAppDivider)
            )
            view.setTag(R.id.nt_view_holder_tag, holder)
            view.setOnClickListener(mLauncher.itemOnClickListener)
            view.setOnLongClickListener(mLauncher.allAppsItemLongClickListener)
        }

        val cn = info.componentName
        holder.title.text = cn?.let { prefs.customAppLabels[it.flattenToString()] } ?: info.title
        val currSec = info.sectionName?.toString().orEmpty()
        val prevSec = if (position > 0) {
            (lookupAdapterItem(view, position - 1, false)?.itemInfo as? AppInfo)?.sectionName?.toString().orEmpty()
        } else {
            ""
        }
        val nextSec = (lookupAdapterItem(view, position + 1, false)?.itemInfo as? AppInfo)?.sectionName?.toString()
        holder.tag.text = if (position == 0 || currSec != prevSec) currSec else ""
        holder.tag.setTextColor(AccentTheme.accentColor(ctx))
        holder.divider?.visibility = if (nextSec != null) View.VISIBLE else View.INVISIBLE
        view.tag = info

        val size = (42 * ctx.resources.displayMetrics.density).toInt()
        bindRowIcon(ctx, view, holder.iconView, info, size, "list")
    }

    private fun bindRowIcon(
        ctx: Context,
        rowView: View,
        iconView: ImageView,
        info: AppInfo,
        size: Int,
        prefix: String
    ) {
        val cn = info.componentName
        val pkg = cn?.packageName ?: info.targetPackage
        if (NothingIconLogic.hasThemedBitmap(info.bitmap)) {
            iconView.setImageDrawable(NothingIconLogic.drawableForInfo(ctx, info.bitmap))
        } else if (!pkg.isNullOrBlank()) {
            val packPkg = prefs.iconPackPackage
            val style = NothingIconLogic.currentStyle(ctx)
            val shape = NothingIconLogic.currentShape(ctx)
            val night = NothingIconLogic.isNight(ctx)
            val compKey = cn?.flattenToString() ?: pkg
            val customSpec = prefs.customAppIcons[compKey].orEmpty()
            val cacheKey = "$prefix:$compKey:${style.name}:${shape.name}:$packPkg:$customSpec:$night"
            val cachedDrawable = IconFactory.getCached(ctx.resources, style, size, cacheKey, shape)
            if (cachedDrawable != null) {
                iconView.setImageDrawable(cachedDrawable)
            } else {
                iconView.setImageDrawable(NothingIconLogic.drawableForInfo(ctx, info.bitmap))
                val appCtx = ctx.applicationContext ?: ctx
                com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                    val customDrawable = customSpec.takeIf { it.isNotBlank() }?.let { spec ->
                        IconPackManager.loadOverrideDrawable(appCtx, spec)
                    }
                    val packIcon = customDrawable ?: if (packPkg.isNotBlank() && cn != null) {
                        IconPackManager.loadIconForComponent(appCtx, packPkg, cn)
                    } else {
                        null
                    }
                    val d = packIcon ?: try { appCtx.packageManager.getApplicationIcon(pkg) } catch (_: Throwable) { null }
                    val rendered = d?.let {
                        IconFactory.render(appCtx.resources, it, style, size, cacheKey = cacheKey, shape = shape)
                    }
                    if (rendered != null) {
                        iconView.post {
                            if (rowView.tag === info) {
                                iconView.setImageDrawable(rendered)
                            }
                        }
                    }
                }
            }
        } else {
            iconView.setImageDrawable(null)
        }
    }

    override fun launchHighlightedItem(): Boolean {
        val v = highlighted ?: return false
        val tag = v.tag
        if (tag is com.nothinglauncher.search.CommandEngine.CommandResult) {
            Tactile.confirm(v)
            tag.action(v.context)
            return true
        }
        if (tag is ItemInfo) {
            Tactile.confirm(v)
            return mLauncher.startActivitySafely(v, tag.intent, tag) != null
        }
        return super.launchHighlightedItem()
    }

    override fun getHighlightedItem(): View? = highlighted ?: super.getHighlightedItem()

    override fun clearHighlightedItem() {
        highlighted = null
        super.clearHighlightedItem()
    }

    companion object {
        const val VIEW_TYPE_COMMAND = 1 shl BaseAllAppsAdapter.NEXT_ID
        const val VIEW_TYPE_LIST_APP = 1 shl (BaseAllAppsAdapter.NEXT_ID + 1)
        const val VIEW_TYPE_CATEGORY = 1 shl (BaseAllAppsAdapter.NEXT_ID + 2)
        const val VIEW_TYPE_FREQUENT_ROW = 1 shl (BaseAllAppsAdapter.NEXT_ID + 3)
        const val VIEW_TYPE_CLUSTER_PAIR = 1 shl (BaseAllAppsAdapter.NEXT_ID + 4)
        const val VIEW_TYPE_SEARCH_APP = 1 shl (BaseAllAppsAdapter.NEXT_ID + 5)
    }
}

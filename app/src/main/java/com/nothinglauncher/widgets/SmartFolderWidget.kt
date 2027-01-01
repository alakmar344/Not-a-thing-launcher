package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.IconFactory
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.icons.NothingIconLogic

/**
 * Interactive 2x2 Essential Stack / Max Icon Card:
 * - Pick 1 app -> displays a giant 68dp centered Nothing Max Icon + label.
 * - Pick 2..4 apps -> displays a 2x2 directly-tappable circular Nothing icon stack.
 * - Tap header to rename; tap gear icon (or long-press title) to pick apps.
 */
class SmartFolderWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_folder
    override val descriptionRes = R.string.element_folder_sub
    override val previewRes = R.drawable.preview_widget_folder
    override val spanX = 2
    override val spanY = 2
    override val minSpanX = 2
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val widgetId = host.appWidgetId
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_smart_folder, host, false)
        val dot = root.findViewById<View>(R.id.sfDot)
        val title = root.findViewById<TextView>(R.id.sfTitle)
        val editBtn = root.findViewById<View>(R.id.sfEditBtn)
        val maxContainer = root.findViewById<View>(R.id.sfMaxContainer)
        val maxIcon = root.findViewById<ImageView>(R.id.sfMaxIcon)
        val maxLabel = root.findViewById<TextView>(R.id.sfMaxLabel)
        val gridContainer = root.findViewById<View>(R.id.sfGridContainer)
        val slots = listOf<ImageView>(
            root.findViewById(R.id.sfApp0),
            root.findViewById(R.id.sfApp1),
            root.findViewById(R.id.sfApp2),
            root.findViewById(R.id.sfApp3)
        )
        Tactile.press(maxContainer, 0.94f)
        slots.forEach { Tactile.press(it, 0.92f) }

        var cachedDefaultApps: List<ComponentName>? = null

        fun resolveDefaultApps(): List<ComponentName> {
            cachedDefaultApps?.let { return it }
            return try {
                val hidden = prefs.hiddenPackages
                val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
                la.getActivityList(null, Process.myUserHandle())
                    .asSequence()
                    .filter {
                        val pkg = it.applicationInfo.packageName
                        pkg != ctx.packageName && !hidden.contains(pkg)
                    }
                    .take(4)
                    .map { it.componentName }
                    .toList()
                    .also { cachedDefaultApps = it }
            } catch (_: Throwable) {
                emptyList()
            }
        }

        fun loadActivityInfo(la: LauncherApps?, cn: ComponentName): LauncherActivityInfo? = try {
            la?.getActivityList(cn.packageName, Process.myUserHandle())
                ?.firstOrNull { it.componentName == cn }
        } catch (_: Throwable) {
            null
        }

        fun launchComponent(v: View, cn: ComponentName) {
            Tactile.confirm(v)
            val launch = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
            val proceed: () -> Unit = {
                prefs.recordAppLaunch(cn.flattenToString())
                Intents.start(ctx, launch, v)
            }
            if (!com.nothinglauncher.core.LauncherBridge.maybeInterceptLaunch(ctx, cn.packageName, proceed)) {
                proceed()
            }
        }

        val labelCache = java.util.concurrent.ConcurrentHashMap<String, CharSequence>()
        fun bind() {
            AccentTheme.applyWidgetSurface(root, ctx, "folder", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "folder", defaultLight = false)
            AccentTheme.tintDot(dot, ctx)
            title.setTextColor(sc.textPrimary)
            (editBtn as? ImageView)?.setColorFilter(sc.textSecondary)
            title.text = prefs.quickFolderTitleFor(widgetId)
            val hidden = prefs.hiddenPackages
            val configured = prefs.quickFolderAppsFor(widgetId)
                .mapNotNull { ComponentName.unflattenFromString(it) }
                .filter { !hidden.contains(it.packageName) }
            val style = NothingIconLogic.currentStyle(ctx)
            val shape = NothingIconLogic.currentShape(ctx)
            val night = NothingIconLogic.isNight(ctx)
            val la = try { ctx.getSystemService(LauncherApps::class.java) } catch (_: Throwable) { null }

            fun resolveRawIcon(
                iconCtx: Context,
                cn: ComponentName,
                info: LauncherActivityInfo?,
                customSpec: String
            ): android.graphics.drawable.Drawable? {
                if (customSpec.isNotBlank()) {
                    com.nothinglauncher.icons.IconPackManager.loadOverrideDrawable(iconCtx, customSpec)?.let { return it }
                }
                val packPkg = prefs.iconPackPackage
                if (packPkg.isNotBlank()) {
                    com.nothinglauncher.icons.IconPackManager.loadIconForComponent(iconCtx, packPkg, cn)?.let { return it }
                }
                return info?.getBadgedIcon(0) ?: try { iconCtx.packageManager.getActivityIcon(cn) } catch (_: Throwable) { null }
            }

            fun bindIconAsync(iv: ImageView, cn: ComponentName, iconSize: Int, fallbackLabelView: TextView? = null) {
                val flat = cn.flattenToString()
                val packPkg = prefs.iconPackPackage
                val customSpec = prefs.customAppIcons[flat].orEmpty()
                val key = "folder:$flat:${style.name}:${shape.name}:$packPkg:$customSpec:$night"
                iv.tag = key
                val customLabel = prefs.customAppLabels[flat]
                val cached = IconFactory.getCached(ctx.resources, style, iconSize, key, shape)
                if (cached != null) {
                    iv.setImageDrawable(cached)
                    val immediate = customLabel ?: labelCache[flat] ?: cn.packageName
                    if (fallbackLabelView != null) fallbackLabelView.text = immediate
                    else iv.contentDescription = immediate
                    if (customLabel == null && !labelCache.containsKey(flat)) {
                        com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                            val resolved = loadActivityInfo(la, cn)?.label ?: cn.packageName
                            labelCache[flat] = resolved
                            iv.post {
                                if (iv.tag == key) {
                                    if (fallbackLabelView != null) fallbackLabelView.text = resolved
                                    else iv.contentDescription = resolved
                                }
                            }
                        }
                    }
                    return
                }
                iv.setImageResource(R.drawable.nt_ic_apps)
                val immediate = customLabel ?: labelCache[flat] ?: cn.packageName
                if (fallbackLabelView != null) fallbackLabelView.text = immediate
                else iv.contentDescription = immediate
                val appCtx = ctx.applicationContext ?: ctx
                com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                    val info = loadActivityInfo(la, cn)
                    val raw = resolveRawIcon(appCtx, cn, info, customSpec)
                    val rendered = raw?.let {
                        IconFactory.render(appCtx.resources, it, style, iconSize, cacheKey = key, shape = shape)
                    }
                    val resolvedLabel = customLabel ?: info?.label ?: cn.packageName
                    if (customLabel == null) labelCache[flat] = resolvedLabel
                    iv.post {
                        if (iv.tag == key) {
                            if (rendered != null) iv.setImageDrawable(rendered)
                            if (fallbackLabelView != null) {
                                fallbackLabelView.text = resolvedLabel
                            } else {
                                iv.contentDescription = resolvedLabel
                            }
                        }
                    }
                }
            }

            if (configured.size == 1) {
                // Single-app Max Icon hero mode
                val cn = configured.first()
                maxContainer.isVisible = true
                gridContainer.isVisible = false
                val iconSize = (68 * ctx.resources.displayMetrics.density).toInt()
                maxLabel.setTextColor(sc.textPrimary)
                bindIconAsync(maxIcon, cn, iconSize, maxLabel)
                maxContainer.setOnClickListener { launchComponent(it, cn) }
                return
            }

            maxContainer.isVisible = false
            gridContainer.isVisible = true
            val components = if (configured.isNotEmpty()) configured else resolveDefaultApps()
            val iconSize = (42 * ctx.resources.displayMetrics.density).toInt()

            slots.forEachIndexed { i, iv ->
                val cn = components.getOrNull(i)
                if (cn == null) {
                    iv.visibility = View.INVISIBLE
                    iv.setOnClickListener(null)
                } else {
                    iv.visibility = View.VISIBLE
                    bindIconAsync(iv, cn, iconSize, null)
                    iv.setOnClickListener { launchComponent(it, cn) }
                }
            }
        }

        fun showAppPicker() {
            val hidden = prefs.hiddenPackages
            val la = try { ctx.getSystemService(LauncherApps::class.java) } catch (_: Throwable) { null } ?: return
            val selected = prefs.quickFolderAppsFor(widgetId).toMutableList()
            val d = ctx.resources.displayMetrics.density
            val pad = (16 * d).toInt()
            val sheet = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_sheet)
                setPadding(pad, (14 * d).toInt(), pad, pad)
            }
            sheet.addView(DotMatrixView(ctx).apply {
                text = ctx.getString(R.string.nt_folder_pick_title)
                dotColor = ctx.getColor(R.color.dot_on)
                dotScale = 0.40f
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (18 * d).toInt())
            })
            sheet.addView(TextView(ctx).apply {
                setText(R.string.nt_folder_pick_sub)
                textSize = 12f
                setTextColor(ctx.getColor(R.color.text_secondary))
                setPadding(0, (6 * d).toInt(), 0, (10 * d).toInt())
            })
            val searchBox = android.widget.EditText(ctx).apply {
                setHint(R.string.nt_folder_search_hint)
                setHintTextColor(ctx.getColor(R.color.text_secondary))
                setTextColor(ctx.getColor(R.color.text_primary))
                textSize = 13f
                setSingleLine(true)
                setBackgroundResource(R.drawable.bg_search_pill)
                val hp = (14 * d).toInt()
                val vp = (8 * d).toInt()
                setPadding(hp, vp, hp, vp)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * d).toInt() }
            }
            sheet.addView(searchBox)
            val scroll = NestedScrollView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (290 * d).toInt())
            }
            val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            scroll.addView(list)
            sheet.addView(scroll)
            val dlg = Sheets.create(ctx, sheet)
            val style = NothingIconLogic.currentStyle(ctx)
            val shape = NothingIconLogic.currentShape(ctx)
            val iconPx = (30 * d).toInt()
            val accent = AccentTheme.accentColor(ctx)

            data class PickerRow(
                val flat: String,
                val searchKey: String,
                val row: LinearLayout,
                val titleTv: TextView,
                val badgeTv: TextView
            )
            val rowRefs = ArrayList<PickerRow>()

            fun updateSelectionUi() {
                rowRefs.forEach { ref ->
                    val idx = selected.indexOf(ref.flat)
                    val picked = idx >= 0
                    ref.row.setBackgroundResource(if (picked) R.drawable.bg_tile_active else R.drawable.bg_tile_dark)
                    ref.titleTv.setTextColor(
                        ctx.getColor(if (picked) R.color.pill_active_text else R.color.text_primary)
                    )
                    ref.badgeTv.isVisible = picked
                    if (picked) ref.badgeTv.text = "#${idx + 1}"
                }
            }

            val night = NothingIconLogic.isNight(ctx)
            val appCtx = ctx.applicationContext ?: ctx
            val selfPkg = ctx.packageName
            val hostRef = java.lang.ref.WeakReference(ctx)
            val dlgRef = java.lang.ref.WeakReference(dlg)

            searchBox.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) {
                    val needle = s?.toString()?.trim()?.lowercase().orEmpty()
                    rowRefs.forEach { ref ->
                        ref.row.isVisible = needle.isEmpty() || ref.searchKey.contains(needle)
                    }
                }
            })

            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val allApps = try {
                    la.getActivityList(null, Process.myUserHandle())
                        .filter {
                            val pkg = it.applicationInfo.packageName
                            pkg != selfPkg && !hidden.contains(pkg)
                        }
                        .sortedBy { it.label.toString().lowercase() }
                } catch (_: Throwable) {
                    emptyList()
                }
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    val host = hostRef.get() ?: return@execute
                    val activeDlg = dlgRef.get() ?: return@execute
                    val alive = host !is android.app.Activity || (!host.isFinishing && !host.isDestroyed)
                    if (!alive || !activeDlg.isShowing) return@execute
                    val needle = searchBox.text?.toString()?.trim()?.lowercase().orEmpty()
                    list.removeAllViews()
                    rowRefs.clear()
                    allApps.forEach { info ->
                        val flat = info.componentName.flattenToString()
                        val titleTv = TextView(host).apply {
                            text = prefs.customAppLabels[flat] ?: info.label
                            textSize = 13.5f
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            setPadding((12 * d).toInt(), 0, (8 * d).toInt(), 0)
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        val badgeTv = TextView(host).apply {
                            textSize = 11f
                            setTextColor(accent)
                            isVisible = false
                        }
                        val packPkg = prefs.iconPackPackage
                        val customSpec = prefs.customAppIcons[flat].orEmpty()
                        val cacheKey = "picker:$flat:${style.name}:${shape.name}:$packPkg:$customSpec:$night"
                        val iconView = ImageView(host).apply {
                            tag = cacheKey
                            val cached = IconFactory.getCached(host.resources, style, iconPx, cacheKey, shape)
                            if (cached != null) {
                                setImageDrawable(cached)
                            } else {
                                setImageResource(R.drawable.nt_ic_apps)
                                com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                                    val rawIcon = customSpec.takeIf { it.isNotBlank() }?.let {
                                        com.nothinglauncher.icons.IconPackManager.loadOverrideDrawable(appCtx, it)
                                    } ?: if (packPkg.isNotBlank()) {
                                        com.nothinglauncher.icons.IconPackManager.loadIconForComponent(appCtx, packPkg, info.componentName)
                                            ?: info.getBadgedIcon(0)
                                    } else {
                                        info.getBadgedIcon(0)
                                    }
                                    val rendered = IconFactory.render(
                                        appCtx.resources,
                                        rawIcon,
                                        style,
                                        iconPx,
                                        cacheKey = cacheKey,
                                        shape = shape
                                    )
                                    post {
                                        if (tag == cacheKey) {
                                            setImageDrawable(rendered)
                                        }
                                    }
                                }
                            }
                        }
                        val row = LinearLayout(host).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            minimumHeight = (48 * d).toInt()
                            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = (6 * d).toInt() }
                            addView(iconView, LinearLayout.LayoutParams(iconPx, iconPx))
                            addView(titleTv)
                            addView(badgeTv)
                        }
                        row.setOnClickListener {
                            Tactile.tick(it)
                            if (selected.contains(flat)) selected.remove(flat)
                            else if (selected.size < 4) selected.add(flat)
                            else {
                                selected.removeAt(0)
                                selected.add(flat)
                            }
                            prefs.setQuickFolderAppsFor(widgetId, selected)
                            updateSelectionUi()
                            bind()
                        }
                        val key = "${titleTv.text} $flat".lowercase()
                        row.isVisible = needle.isEmpty() || key.contains(needle)
                        rowRefs += PickerRow(
                            flat = flat,
                            searchKey = key,
                            row = row,
                            titleTv = titleTv,
                            badgeTv = badgeTv
                        )
                        list.addView(row)
                    }
                    updateSelectionUi()
                }
            }
            Sheets.showSafely(ctx, dlg)
        }

        title.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                ctx,
                ctx.getString(R.string.folder_rename_title),
                ctx.getString(R.string.folder_rename_hint),
                prefs.quickFolderTitleFor(widgetId),
                maxLength = 16
            ) { name ->
                if (name.isNotBlank()) prefs.setQuickFolderTitleFor(widgetId, name.uppercase())
                bind()
            }
        }
        editBtn.setOnClickListener {
            Tactile.tick(it)
            showAppPicker()
        }

        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.BENTO,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ICONS,
                    com.nothinglauncher.core.LauncherStateStore.Topic.LABELS,
                    com.nothinglauncher.core.LauncherStateStore.Topic.HIDDEN_APPS,
                    com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.MODE
                ) {
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bind() }
                }
                bind()
            }

            override fun onViewDetachedFromWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = null
            }
        })
        bind()
        return root
    }
}

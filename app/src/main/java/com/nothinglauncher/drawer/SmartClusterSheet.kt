package com.nothinglauncher.drawer

import android.app.Dialog
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.util.Executors
import com.nothinglauncher.IconFactory
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingIconLogic

/**
 * v28.0 frosted bottom sheet expanding all apps inside a 2×2 Smart Cluster card.
 * Keeps 100% shape + Ink/Mono icon unity via [NothingIconLogic.drawableForInfo] and [IconFactory].
 */
object SmartClusterSheet {

    private var currentDialog: Dialog? = null

    fun dismissActive() {
        try {
            if (currentDialog?.isShowing == true) currentDialog?.dismiss()
        } catch (_: Throwable) {
        }
        currentDialog = null
    }

    fun show(
        context: Context,
        title: String,
        apps: List<AppInfo>,
        onLaunch: ((View, AppInfo) -> Unit)? = null
    ): Dialog {
        dismissActive()
        val root = LayoutInflater.from(context).inflate(R.layout.sheet_smart_cluster, null)
        val dialog = Sheets.create(context, root)
        currentDialog = dialog
        Sheets.addOnDismissListener(dialog) {
            if (currentDialog === dialog) currentDialog = null
        }
        root.findViewById<TextView>(R.id.smartClusterTitle).text = title
        root.findViewById<TextView>(R.id.smartClusterCount).text = if (apps.size == 1) {
            context.getString(R.string.nt_drawer_app_count_one)
        } else {
            context.getString(R.string.nt_drawer_app_count_fmt, apps.size)
        }
        val grid = root.findViewById<LinearLayout>(R.id.smartClusterGrid)
        populateGrid(context, grid, apps) { v, info ->
            dialog.dismiss()
            if (onLaunch != null) {
                onLaunch(v, info)
            } else {
                launchApp(context, v, info)
            }
        }
        Sheets.showSafely(context, dialog)
        return dialog
    }

    private fun populateGrid(
        context: Context,
        grid: LinearLayout,
        apps: List<AppInfo>,
        onClick: (View, AppInfo) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        val prefs = NothingPrefs.get(context)
        val cols = if (com.nothinglauncher.BigScreenUi.isLargeScreen(context)) 5 else 4
        val iconPx = (52 * d).toInt()
        val snap = com.nothinglauncher.LucentSurfaces.snapshot(context)
        val labelColor = snap.ink
        var row: LinearLayout? = null
        apps.forEachIndexed { idx, info ->
            if (idx % cols == 0) {
                row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                    setPadding(0, if (idx == 0) 0 else (16 * d).toInt(), 0, 0)
                }
                grid.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.fg_ripple_tile)
                setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                isClickable = true
                isFocusable = true
            }
            val iv = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            bindThemedIcon(context, iv, info, iconPx, prefs)
            val cn = info.componentName
            val label = cn?.let { prefs.customAppLabels[it.flattenToString()] } ?: info.title
            val tv = TextView(context).apply {
                text = label
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_HORIZONTAL
                includeFontPadding = false
                setTextColor(labelColor)
                setPadding(0, (6 * d).toInt(), 0, 0)
                typeface = try {
                    com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
                } catch (_: Exception) {
                    null
                }
            }
            cell.addView(iv, LinearLayout.LayoutParams(iconPx, iconPx))
            cell.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            Tactile.press(cell, 0.94f)
            cell.setOnClickListener {
                Tactile.tick(it)
                onClick(it, info)
            }
            cell.setOnLongClickListener {
                Tactile.confirm(it)
                showAppActions(context, info, prefs)
                true
            }
            row?.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        val remainder = apps.size % cols
        if (remainder != 0 && row != null) {
            repeat(cols - remainder) {
                row!!.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            }
        }
    }

    private fun showAppActions(context: Context, info: AppInfo, prefs: NothingPrefs) {
        val pkg = info.componentName?.packageName ?: info.targetPackage ?: return
        val label = info.componentName?.let { prefs.customAppLabels[it.flattenToString()] } ?: info.title?.toString().orEmpty()
        val paused = pkg in prefs.mindfulPackages
        val options = listOf(
            context.getString(R.string.nt_batch_hide_vault),
            context.getString(if (paused) R.string.nt_mindful_shortcut_remove else R.string.nt_mindful_shortcut_add),
            "App info"
        )
        Sheets.showChoice(context, label, options, -1) { which ->
            when (which) {
                0 -> {
                    prefs.hiddenPackages = prefs.hiddenPackages + pkg
                    dismissActive()
                }
                1 -> {
                    val cur = prefs.mindfulPackages.toMutableSet()
                    if (!cur.add(pkg)) cur.remove(pkg)
                    prefs.mindfulPackages = cur
                }
                2 -> {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", pkg, null)
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    Intents.start(context, intent)
                }
            }
        }
    }

    internal fun bindThemedIcon(
        context: Context,
        imageView: ImageView,
        info: AppInfo,
        sizePx: Int,
        prefs: NothingPrefs = NothingPrefs.get(context)
    ) {
        val cn = info.componentName
        val pkg = cn?.packageName ?: info.targetPackage
        imageView.tag = info
        if (NothingIconLogic.hasThemedBitmap(info.bitmap)) {
            imageView.setImageDrawable(NothingIconLogic.drawableForInfo(context, info.bitmap))
            return
        }
        if (pkg.isNullOrBlank()) {
            imageView.setImageDrawable(null)
            return
        }
        val packPkg = prefs.iconPackPackage
        val style = NothingIconLogic.currentStyle(context)
        val shape = NothingIconLogic.currentShape(context)
        val night = NothingIconLogic.isNight(context)
        val compKey = cn?.flattenToString() ?: pkg
        val customSpec = prefs.customAppIcons[compKey].orEmpty()
        val cacheKey = "cluster:$compKey:${style.name}:${shape.name}:$packPkg:$customSpec:$night"
        val cached = IconFactory.getCached(context.resources, style, sizePx, cacheKey, shape)
        if (cached != null) {
            imageView.setImageDrawable(cached)
            return
        }
        imageView.setImageDrawable(NothingIconLogic.drawableForInfo(context, info.bitmap))
        val appCtx = context.applicationContext ?: context
        Executors.MODEL_EXECUTOR.execute {
            val customDrawable = customSpec.takeIf { it.isNotBlank() }?.let {
                IconPackManager.loadOverrideDrawable(appCtx, it)
            }
            val packIcon = customDrawable ?: if (packPkg.isNotBlank() && cn != null) {
                IconPackManager.loadIconForComponent(appCtx, packPkg, cn)
            } else {
                null
            }
            val raw = packIcon ?: try { appCtx.packageManager.getApplicationIcon(pkg) } catch (_: Throwable) { null }
            val rendered = raw?.let {
                IconFactory.render(appCtx.resources, it, style, sizePx, cacheKey = cacheKey, shape = shape)
            }
            if (rendered != null) {
                imageView.post {
                    if (imageView.tag === info) {
                        imageView.setImageDrawable(rendered)
                    }
                }
            }
        }
    }

    internal fun launchApp(context: Context, anchor: View, info: AppInfo) {
        val intent = info.intent ?: return
        val pkg = info.componentName?.packageName ?: info.targetPackage ?: intent.`package`
        val proceed = {
            if (Intents.start(context, intent, anchor)) {
                info.componentName?.let { NothingPrefs.get(context).recordAppLaunch(it.flattenToString()) }
            }
        }
        if (pkg == null || !LauncherBridge.maybeInterceptLaunch(context, pkg, proceed)) {
            proceed()
        }
    }
}

package com.nothinglauncher.feature.debloat

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Mode 1 Instant Declutter UI (zero setup, zero Shizuku, zero root).
 * Uses `ListAdapter` + `DiffUtil` + Material Components `1.14.0` chips/buttons.
 */
class DeclutterActivity : AppCompatActivity() {

    private var allItems: List<DeclutterAnalyzer.AppCandidate> = emptyList()
    private var selectedCategory: DeclutterAnalyzer.Category? = null
    private var hasUsageAccess: Boolean = false
    private lateinit var summaryView: TextView
    private lateinit var adapter: DeclutterAdapter

    private val isDark: Boolean
        get() = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> true
            BootPrefs.ThemeMode.LIGHT -> false
            BootPrefs.ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        delegate.localNightMode = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            BootPrefs.ThemeMode.LIGHT -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            BootPrefs.ThemeMode.SYSTEM -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = isDark
        val bg = if (dark) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
        val ink = if (dark) DesignTokens.OBSIDIAN_INK else DesignTokens.PAPER_INK
        val secondary = if (dark) 0xFF9EA4B2.toInt() else 0xFF545A68.toInt()
        val accent = if (dark) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT
        val geist = runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(this, com.nothinglauncher.core.design.R.font.geist)
        }.getOrNull()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(20), dp(14), dp(20), dp(12))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = dp(14) + bars.top, bottom = dp(12) + bars.bottom)
            insets
        }

        // Top bar
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val backBtn = MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "← Back"
            setTextColor(ink)
            if (geist != null) typeface = geist
            setOnClickListener { finish() }
        }
        topRow.addView(backBtn)
        val deepBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Deep Debloat ›"
            setTextColor(accent)
            if (geist != null) typeface = geist
            setOnClickListener { DeclutterBridge.openDeepDebloat(this@DeclutterActivity) }
        }
        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        topRow.addView(deepBtn)
        root.addView(topRow)

        root.addView(TextView(this).apply {
            text = "Clean & Declutter"
            textSize = 26f
            setTextColor(ink)
            if (geist != null) typeface = geist
            setPadding(dp(4), dp(6), dp(4), dp(2))
        })
        summaryView = TextView(this).apply {
            text = "Scanning installed apps safely (no deletions in Instant mode)…"
            textSize = 13f
            setTextColor(secondary)
            if (geist != null) typeface = geist
            setPadding(dp(4), 0, dp(4), dp(10))
        }
        root.addView(summaryView)

        val chipGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val allChip = Chip(this).apply {
            text = "All"
            isCheckable = true
            isChecked = true
            if (geist != null) typeface = geist
            setOnClickListener {
                selectedCategory = null
                submitFiltered()
            }
        }
        chipGroup.addView(allChip)
        DeclutterAnalyzer.Category.entries.forEach { cat ->
            chipGroup.addView(Chip(this).apply {
                text = cat.label
                isCheckable = true
                if (geist != null) typeface = geist
                setOnClickListener {
                    selectedCategory = cat
                    submitFiltered()
                }
            })
        }
        val chipScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipGroup)
        }
        root.addView(chipScroll)

        val actionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        actionBar.addView(MaterialButton(this).apply {
            text = "Calm Drawer Preset"
            if (geist != null) typeface = geist
            setOnClickListener { applyCalmDrawerPreset() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        actionBar.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Usage Access"
            if (geist != null) typeface = geist
            setOnClickListener {
                runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    .onFailure {
                        Toast.makeText(this@DeclutterActivity, "Usage Access settings unavailable on this device.", Toast.LENGTH_SHORT).show()
                    }
            }
        })
        root.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(actionBar)
        })

        adapter = DeclutterAdapter(
            dark = dark,
            ink = ink,
            secondary = secondary,
            onToggleHide = { item ->
                val next = !item.isHidden
                DeclutterBridge.setPackageHidden(this, item.packageName, next)
                allItems = allItems.map {
                    if (it.packageName == item.packageName) it.copy(isHidden = next) else it
                }
                updateSummary()
                submitFiltered()
            },
            onAppInfo = { item ->
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", item.packageName, null)
                        )
                    )
                }.onFailure {
                    Toast.makeText(this, "Unable to open App Info for ${item.label}.", Toast.LENGTH_SHORT).show()
                }
            },
        )
        val recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@DeclutterActivity)
            this.adapter = this@DeclutterActivity.adapter
        }
        root.addView(recycler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun updateSummary() {
        val hiddenCount = allItems.count { it.isHidden }
        val usageHint = if (hasUsageAccess) "30d usage active" else "grant Usage Access for unused detection"
        summaryView.text = "${allItems.size} suggestions · $hiddenCount hidden · $usageHint"
    }

    private fun reload() {
        lifecycleScope.launch {
            val (items, usageOk) = withContext(Dispatchers.IO) { DeclutterAnalyzer.scan(this@DeclutterActivity) }
            allItems = items
            hasUsageAccess = usageOk
            updateSummary()
            submitFiltered()
        }
    }

    private fun submitFiltered() {
        val cat = selectedCategory
        val filtered = if (cat == null) allItems else allItems.filter { cat in it.categories }
        adapter.submitList(filtered)
    }

    private fun applyCalmDrawerPreset() {
        val targets = allItems
            .filter {
                !it.isHidden && (
                    DeclutterAnalyzer.Category.OEM_CARRIER in it.categories ||
                        DeclutterAnalyzer.Category.RARELY_USED in it.categories
                    )
            }
            .map { it.packageName }
            .toSet()
        if (targets.isEmpty()) {
            Toast.makeText(this, "Drawer is already calm.", Toast.LENGTH_SHORT).show()
            return
        }
        DeclutterBridge.setPackagesHidden(this, targets, true)
        allItems = allItems.map { if (it.packageName in targets) it.copy(isHidden = true) else it }
        updateSummary()
        submitFiltered()
        Toast.makeText(this, "Hid ${targets.size} clutter apps from drawer (reversible).", Toast.LENGTH_SHORT).show()
    }

    private class DeclutterAdapter(
        private val dark: Boolean,
        private val ink: Int,
        private val secondary: Int,
        private val onToggleHide: (DeclutterAnalyzer.AppCandidate) -> Unit,
        private val onAppInfo: (DeclutterAnalyzer.AppCandidate) -> Unit,
    ) : ListAdapter<DeclutterAnalyzer.AppCandidate, DeclutterAdapter.VH>(DIFF) {

        class VH(val root: LinearLayout, val title: TextView, val sub: TextView, val hideBtn: MaterialButton, val infoBtn: MaterialButton) :
            RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val d = ctx.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(10), dp(12))
                background = GradientDrawable().apply {
                    cornerRadius = 16f * d
                    setColor(if (dark) 0xFF1A1D24.toInt() else Color.WHITE)
                    setStroke((0.7f * d).toInt().coerceAtLeast(1), if (dark) 0x22FFFFFF else 0x1A141517)
                }
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }
            val title = TextView(ctx).apply {
                textSize = 15f
                setTextColor(ink)
            }
            val sub = TextView(ctx).apply {
                textSize = 12f
                setTextColor(secondary)
            }
            textCol.addView(title)
            textCol.addView(sub)
            card.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
            val hideBtn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                textSize = 11.5f
                minWidth = 0
                setPadding(dp(10), dp(4), dp(10), dp(4))
            }
            val infoBtn = MaterialButton(ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                text = "Info"
                textSize = 11.5f
                minWidth = 0
                setPadding(dp(8), dp(4), dp(8), dp(4))
            }
            card.addView(hideBtn)
            card.addView(infoBtn)
            return VH(card, title, sub, hideBtn, infoBtn)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = getItem(position)
            holder.title.text = if (item.isArchived) "${item.label} · Archived" else item.label
            val tags = item.categories.joinToString(" · ") {
                if (it == DeclutterAnalyzer.Category.DUPLICATE_UTILITY && item.duplicateGroup != null) {
                    "Duplicate ${item.duplicateGroup}"
                } else {
                    it.label
                }
            }
            val age = if (item.lastUsedMs > 0L) {
                val days = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - item.lastUsedMs).coerceAtLeast(0L))
                " · ${days}d ago"
            } else {
                ""
            }
            holder.sub.text = "$tags$age\n${item.packageName}"
            holder.hideBtn.text = if (item.isHidden) "Unhide" else "Hide"
            holder.hideBtn.setOnClickListener { onToggleHide(item) }
            holder.infoBtn.setOnClickListener { onAppInfo(item) }
        }

        companion object {
            val DIFF = object : DiffUtil.ItemCallback<DeclutterAnalyzer.AppCandidate>() {
                override fun areItemsTheSame(
                    oldItem: DeclutterAnalyzer.AppCandidate,
                    newItem: DeclutterAnalyzer.AppCandidate
                ): Boolean = oldItem.packageName == newItem.packageName

                override fun areContentsTheSame(
                    oldItem: DeclutterAnalyzer.AppCandidate,
                    newItem: DeclutterAnalyzer.AppCandidate
                ): Boolean = oldItem == newItem
            }
        }
    }
}

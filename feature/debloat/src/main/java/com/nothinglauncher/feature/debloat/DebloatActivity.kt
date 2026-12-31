package com.nothinglauncher.feature.debloat

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.NothingDatabase
import com.nothinglauncher.core.design.DesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * Mode 2 **Deep Debloat** UI (Optional Shizuku, zero root, `/system` untouched).
 *
 * Enforces Fix #3:
 * - Hard-disables system-app batch actions unless a verified community safety catalog is loaded.
 * - Immutable OEM bootloop denylist (Xiaomi/HyperOS, Samsung, Vivo/OriginOS, ColorOS/OxygenOS).
 * - Per-package Expert Mode unlock only with recovery warning dialog.
 * - Atomic Room rollback journal + `restore-bloat.txt` export.
 */
class DebloatActivity : AppCompatActivity() {

    private var catalog: CommunityCatalogRepository.LoadedCatalog? = null
    private var service: IDebloatService? = null
    private var statusView: TextView? = null
    private var batchBtn: MaterialButton? = null
    private var rows: List<RowItem> = emptyList()
    private lateinit var adapter: SimpleRowAdapter

    private val importCatalogLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val loaded = CommunityCatalogRepository.importFromUri(this@DebloatActivity, uri)
            if (loaded != null) {
                catalog = loaded
                Toast.makeText(this@DebloatActivity, "Loaded ${loaded.entries.size} catalog rules.", Toast.LENGTH_SHORT).show()
                reloadList()
            } else {
                Toast.makeText(this@DebloatActivity, "Invalid or oversized JSON catalog.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val exportRestoreLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) { NothingDatabase.get(this@DebloatActivity).debloatJournalDao().getActiveEntries() }
            val script = DebloatEngine.buildAdbRestoreScript(entries)
            withContext(Dispatchers.IO) {
                contentResolver.openOutputStream(uri)?.use { it.write(script.toByteArray(Charsets.UTF_8)) }
            }
            Toast.makeText(this@DebloatActivity, "Exported restore-bloat.txt (${entries.size} active entries).", Toast.LENGTH_SHORT).show()
        }
    }

    private val serviceConn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = IDebloatService.Stub.asInterface(binder)
            updateStatusBanner()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            updateStatusBanner()
        }
    }

    private val shizukuBackend = object : DebloatEngine.Backend {
        override fun disablePackage(pkg: String): String = service?.disablePackageForUser0(pkg) ?: "ERR:NO_SHIZUKU"
        override fun uninstallKeepData(pkg: String): String = service?.uninstallPackageKeepDataForUser0(pkg) ?: "ERR:NO_SHIZUKU"
        override fun enablePackage(pkg: String): String = service?.enablePackageForUser0(pkg) ?: "ERR:NO_SHIZUKU"
        override fun restorePackage(pkg: String): String = service?.restorePackageForUser0(pkg) ?: "ERR:NO_SHIZUKU"
    }

    private val isDark: Boolean
        get() = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> true
            BootPrefs.ThemeMode.LIGHT -> false
            BootPrefs.ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        catalog = CommunityCatalogRepository.loadCached(this)
        val dark = isDark
        val bg = if (dark) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
        val ink = if (dark) DesignTokens.OBSIDIAN_INK else DesignTokens.PAPER_INK
        val secondary = if (dark) 0xFF9EA4B2.toInt() else 0xFF545A68.toInt()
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

        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nav.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "← Back"
            setTextColor(ink)
            setOnClickListener { finish() }
        })
        nav.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        nav.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Connect Shizuku"
            setOnClickListener { connectShizuku() }
        })
        root.addView(nav)

        root.addView(TextView(this).apply {
            text = "Deep Debloat"
            textSize = 26f
            setTextColor(ink)
            setPadding(dp(4), dp(4), dp(4), dp(2))
        })
        statusView = TextView(this).apply {
            textSize = 12.5f
            setTextColor(secondary)
            setPadding(dp(4), 0, dp(4), dp(8))
        }
        root.addView(statusView)

        val catalogRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        catalogRow.addView(MaterialButton(this).apply {
            text = "Fetch Safety List"
            setOnClickListener { fetchCatalog() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        catalogRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Import JSON"
            setOnClickListener { importCatalogLauncher.launch(arrayOf("application/json", "text/*")) }
        })
        root.addView(catalogRow)

        val safetyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(8))
        }
        batchBtn = MaterialButton(this).apply {
            text = "Batch Recommended"
            setOnClickListener { confirmRecommendedBatch() }
        }
        safetyRow.addView(batchBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        safetyRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Restore All"
            setOnClickListener { restoreAll() }
        })
        safetyRow.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "ADB"
            setTextColor(ink)
            setOnClickListener { exportRestoreLauncher.launch("restore-bloat.txt") }
        })
        root.addView(safetyRow)

        adapter = SimpleRowAdapter(dark, ink, secondary) { item -> onRowAction(item) }
        val recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@DebloatActivity)
            this.adapter = this@DebloatActivity.adapter
        }
        root.addView(recycler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        updateStatusBanner()
        reloadList()
    }

    override fun onDestroy() {
        runCatching {
            val args = Shizuku.UserServiceArgs(ComponentName(this, DebloatUserService::class.java))
                .daemon(false)
                .tag(DebloatUserService.SERVICE_TAG)
            Shizuku.unbindUserService(args, serviceConn, true)
        }
        super.onDestroy()
    }

    private fun updateStatusBanner() {
        val shizukuStatus = if (service != null) "Shizuku connected" else "Shizuku disconnected"
        val catStatus = catalog?.let { "Catalog: ${it.entries.size} rules" }
            ?: "No safety catalog loaded — system-app batch locked"
        val oem = Build.MANUFACTURER.orEmpty()
        statusView?.text = "$shizukuStatus · $catStatus · OEM guard: $oem"
        batchBtn?.isEnabled = DebloatEngine.isSystemBatchAllowed(catalog) && service != null
    }

    private fun connectShizuku() {
        val available = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!available) {
            Toast.makeText(this, "Start Shizuku first (Wireless Debugging) — Instant Declutter still works without it.", Toast.LENGTH_LONG).show()
            return
        }
        val granted = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        if (!granted) {
            Shizuku.requestPermission(4201)
            return
        }
        val args = Shizuku.UserServiceArgs(ComponentName(this, DebloatUserService::class.java))
            .daemon(false)
            .processNameSuffix("debloat_ipc")
            .tag(DebloatUserService.SERVICE_TAG)
            .version(1)
        runCatching { Shizuku.bindUserService(args, serviceConn) }
            .onFailure { Toast.makeText(this, "Shizuku bind failed: ${it.message}", Toast.LENGTH_SHORT).show() }
    }

    private fun fetchCatalog() {
        lifecycleScope.launch {
            Toast.makeText(this@DebloatActivity, "Fetching community safety list over HTTPS…", Toast.LENGTH_SHORT).show()
            val loaded = CommunityCatalogRepository.fetchFromHttps(this@DebloatActivity)
            if (loaded != null) {
                catalog = loaded
                Toast.makeText(this@DebloatActivity, "Loaded ${loaded.entries.size} safety rules.", Toast.LENGTH_SHORT).show()
                reloadList()
            } else {
                Toast.makeText(this@DebloatActivity, "Could not fetch catalog. Offline batch stays locked.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun reloadList() {
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val pm = packageManager
                pm.getInstalledApplications(PackageManager.MATCH_ALL)
                    .mapNotNull { ai ->
                        val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        if (!isSystem) return@mapNotNull null
                        val block = HardBlocklist.blockReason(ai.packageName)
                        val entry = catalog?.entries?.get(ai.packageName)
                        val tier = entry?.tier ?: CommunityCatalogRepository.RemovalTier.UNCATALOGED
                        RowItem(
                            packageName = ai.packageName,
                            label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName),
                            tier = tier,
                            blockReason = block,
                            description = entry?.description.orEmpty(),
                        )
                    }
                    .sortedWith(compareBy<RowItem> { it.blockReason != null }.thenBy { it.tier.ordinal }.thenBy { it.label.lowercase() })
            }
            rows = loaded
            adapter.submit(loaded)
            updateStatusBanner()
        }
    }

    private fun onRowAction(item: RowItem) {
        if (item.blockReason != null) {
            Toast.makeText(this, "Protected: ${item.blockReason}", Toast.LENGTH_LONG).show()
            return
        }
        if (service == null) {
            Toast.makeText(this, "Connect Shizuku first.", Toast.LENGTH_SHORT).show()
            return
        }
        val needsExpert = item.tier != CommunityCatalogRepository.RemovalTier.RECOMMENDED
        if (needsExpert) {
            AlertDialog.Builder(this)
                .setTitle("Expert unlock: ${item.label}")
                .setMessage(
                    "${item.packageName} is marked ${item.tier.name}.\n\n" +
                        "Disabling OEM packages can cause instability on certain ROM updates. " +
                        "Actions run with --user 0 (reversible via Restore All or ADB).\n\nDisable this single package?"
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock & Disable") { _, _ ->
                    executeTargets(listOf(Triple(item.packageName, item.label, true)), expertPkg = item.packageName)
                }
                .show()
        } else {
            executeTargets(listOf(Triple(item.packageName, item.label, true)), expertPkg = null)
        }
    }

    private fun confirmRecommendedBatch() {
        val candidates = rows.filter {
            it.blockReason == null && it.tier == CommunityCatalogRepository.RemovalTier.RECOMMENDED
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "No Recommended packages found.", Toast.LENGTH_SHORT).show()
            return
        }
        val preview = candidates.take(15).joinToString("\n") { "• ${it.label} (${it.packageName})" } +
            if (candidates.size > 15) "\n… and ${candidates.size - 15} more" else ""
        AlertDialog.Builder(this)
            .setTitle("Disable ${candidates.size} Recommended apps?")
            .setMessage("Uses pm disable-user --user 0 (fully reversible).\n\n$preview")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Confirm") { _, _ ->
                executeTargets(candidates.map { Triple(it.packageName, it.label, true) }, expertPkg = null)
            }
            .show()
    }

    private fun executeTargets(targets: List<Triple<String, String, Boolean>>, expertPkg: String?) {
        lifecycleScope.launch {
            val report = withContext(Dispatchers.IO) {
                DebloatEngine.execute(
                    targets = targets,
                    kind = DebloatEngine.ActionKind.DISABLE,
                    catalog = catalog,
                    dao = NothingDatabase.get(this@DebloatActivity).debloatJournalDao(),
                    backend = shizukuBackend,
                    expertUnlockedSinglePackage = expertPkg,
                )
            }
            Toast.makeText(
                this@DebloatActivity,
                "Disabled: ${report.succeeded.size} · Blocked: ${report.denied.size} · Failed: ${report.failed.size}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun restoreAll() {
        if (service == null) {
            Toast.makeText(this, "Connect Shizuku first (or export ADB script).", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val (ok, errs) = withContext(Dispatchers.IO) {
                val dao = NothingDatabase.get(this@DebloatActivity).debloatJournalDao()
                DebloatEngine.restoreEntries(dao.getActiveEntries(), dao, shizukuBackend)
            }
            Toast.makeText(this@DebloatActivity, "Restored $ok app(s) (${errs.size} errors).", Toast.LENGTH_LONG).show()
        }
    }

    data class RowItem(
        val packageName: String,
        val label: String,
        val tier: CommunityCatalogRepository.RemovalTier,
        val blockReason: String?,
        val description: String,
    )

    private class SimpleRowAdapter(
        private val dark: Boolean,
        private val ink: Int,
        private val secondary: Int,
        private val onClick: (RowItem) -> Unit,
    ) : RecyclerView.Adapter<SimpleRowAdapter.VH>() {

        private var data: List<RowItem> = emptyList()

        fun submit(next: List<RowItem>) {
            data = next
            notifyDataSetChanged()
        }

        class VH(val root: LinearLayout, val title: TextView, val sub: TextView, val btn: MaterialButton) : RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val d = ctx.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = 14f * d
                    setColor(if (dark) 0xFF1A1D24.toInt() else Color.WHITE)
                }
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val title = TextView(ctx).apply { textSize = 14f; setTextColor(ink) }
            val sub = TextView(ctx).apply { textSize = 11.5f; setTextColor(secondary) }
            col.addView(title); col.addView(sub)
            card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val btn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                textSize = 11f
                minWidth = 0
                setPadding(dp(10), dp(4), dp(10), dp(4))
            }
            card.addView(btn)
            return VH(card, title, sub, btn)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = data[position]
            holder.title.text = item.label
            holder.sub.text = if (item.blockReason != null) {
                "PROTECTED · ${item.packageName}"
            } else {
                "${item.tier.name} · ${item.packageName}"
            }
            holder.btn.text = if (item.blockReason != null) "Locked" else "Disable"
            holder.btn.isEnabled = item.blockReason == null
            holder.btn.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = data.size
    }
}

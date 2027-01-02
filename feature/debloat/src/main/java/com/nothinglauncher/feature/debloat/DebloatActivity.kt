package com.nothinglauncher.feature.debloat

import android.app.role.RoleManager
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
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.res.ResourcesCompat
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
 * - Immutable OEM bootloop denylist + live dynamic system defaults (SMS, Dialer, IME, WebView,
 *   Emergency, installed launchers).
 * - Non-bypassable block for `UNSAFE` catalog entries; per-package Expert unlock with recovery warning.
 * - Atomic Room rollback journal + `restore-bloat.txt` export + per-package restore.
 */
class DebloatActivity : AppCompatActivity() {

    @Volatile private var catalog: CommunityCatalogRepository.LoadedCatalog? = null
    @Volatile private var service: IDebloatService? = null
    @Volatile private var isServiceBound = false
    private var preferUninstallKeepData = false
    private var statusView: TextView? = null
    private var batchBtn: MaterialButton? = null
    private var modeBtn: MaterialButton? = null
    private var rows: List<RowItem> = emptyList()
    private var protectedState: HardBlocklist.DynamicProtectedState = HardBlocklist.DynamicProtectedState()
    private lateinit var adapter: SimpleRowAdapter

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQ_SHIZUKU_PERMISSION) {
            runOnUiThread {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindDebloatService()
                } else {
                    Toast.makeText(
                        this,
                        "Shizuku permission denied — Instant Declutter still works without it.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                updateStatusBanner()
            }
        }
    }

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        runOnUiThread { updateStatusBanner() }
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        runOnUiThread {
            service = null
            isServiceBound = false
            updateStatusBanner()
        }
    }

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
            val entries = withContext(Dispatchers.IO) {
                NothingDatabase.get(this@DebloatActivity).debloatJournalDao().getActiveEntries()
            }
            val script = DebloatEngine.buildAdbRestoreScript(entries)
            val wrote = withContext(Dispatchers.IO) {
                runCatching {
                    val out = contentResolver.openOutputStream(uri) ?: return@runCatching false
                    out.use { it.write(script.toByteArray(Charsets.UTF_8)) }
                    true
                }.getOrDefault(false)
            }
            if (!isFinishing && !isDestroyed) {
                val msg = if (wrote) {
                    "Exported restore-bloat.txt (${entries.size} active entries)."
                } else {
                    "Failed to export restore-bloat.txt."
                }
                Toast.makeText(this@DebloatActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val serviceConn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = IDebloatService.Stub.asInterface(binder)
            isServiceBound = true
            updateStatusBanner()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            isServiceBound = false
            updateStatusBanner()
        }
    }

    private val shizukuBackend = object : DebloatEngine.Backend {
        private fun callIpc(block: (IDebloatService) -> String): String {
            val s = service ?: return "ERR:NO_SHIZUKU"
            return try {
                block(s)
            } catch (e: android.os.RemoteException) {
                service = null
                isServiceBound = false
                runOnUiThread { updateStatusBanner() }
                "ERR:REMOTE_DEAD:${e.javaClass.simpleName}"
            } catch (t: Throwable) {
                "ERR:IPC:${t.javaClass.simpleName}"
            }
        }
        override fun disablePackage(pkg: String): String = callIpc { it.disablePackageForUser0(pkg) }
        override fun uninstallKeepData(pkg: String): String = callIpc { it.uninstallPackageKeepDataForUser0(pkg) }
        override fun enablePackage(pkg: String): String = callIpc { it.enablePackageForUser0(pkg) }
        override fun restorePackage(pkg: String): String = callIpc { it.restorePackageForUser0(pkg) }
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
        // Align MaterialComponents DayNight polarity with the launcher's chosen theme before inflating widgets.
        delegate.localNightMode = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> AppCompatDelegate.MODE_NIGHT_YES
            BootPrefs.ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            BootPrefs.ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        runCatching {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener)
            Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        }

        val dark = isDark
        val amoled = BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK
        val snap = com.nothinglauncher.core.design.ThemeSnapshot.resolve(
            isDark = dark,
            isAmoled = amoled,
            rawAccent = if (dark) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT,
            cornerScale = BootPrefs.snapshot.cornerLanguage.scale,
            densityScale = BootPrefs.snapshot.densityMode.scale,
        )
        val bg = snap.surface
        val ink = snap.ink
        val secondary = snap.inkSecondary
        val fontName = when (BootPrefs.snapshot.fontFamily) {
            BootPrefs.FontFamily.PLUS_JAKARTA -> "plus_jakarta"
            BootPrefs.FontFamily.SPACE_GROTESK -> "space_grotesk"
            else -> "geist"
        }
        val fontRes = resources.getIdentifier(fontName, "font", packageName)
            .takeIf { it != 0 } ?: com.nothinglauncher.core.design.R.font.geist
        val geist = runCatching { ResourcesCompat.getFont(this, fontRes) }.getOrNull()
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
            v.updatePadding(
                left = dp(20) + bars.left,
                top = dp(14) + bars.top,
                right = dp(20) + bars.right,
                bottom = dp(12) + bars.bottom
            )
            insets
        }

        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nav.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "← Back"
            minHeight = dp(48)
            setTextColor(ink)
            if (geist != null) typeface = geist
            setOnClickListener { finish() }
        })
        nav.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        nav.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Connect Shizuku"
            minHeight = dp(48)
            setTextColor(snap.accent)
            if (geist != null) typeface = geist
            setOnClickListener { connectShizuku() }
        })
        root.addView(nav)

        root.addView(TextView(this).apply {
            text = "Deep Debloat"
            textSize = 26f
            setTextColor(ink)
            if (geist != null) typeface = geist
            setPadding(dp(4), dp(4), dp(4), dp(2))
        })
        statusView = TextView(this).apply {
            textSize = 12.5f
            setTextColor(secondary)
            if (geist != null) typeface = geist
            setPadding(dp(4), 0, dp(4), dp(8))
        }
        root.addView(statusView)

        val catalogRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        catalogRow.addView(MaterialButton(this).apply {
            text = "Fetch Safety List"
            if (geist != null) typeface = geist
            setOnClickListener { fetchCatalog() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        catalogRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Import JSON"
            if (geist != null) typeface = geist
            setOnClickListener { importCatalogLauncher.launch(arrayOf("application/json", "text/*")) }
        })
        root.addView(catalogRow)

        val safetyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(8))
        }
        batchBtn = MaterialButton(this).apply {
            text = "Batch Recommended"
            if (geist != null) typeface = geist
            setOnClickListener { confirmRecommendedBatch() }
        }
        safetyRow.addView(batchBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        modeBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Mode: Disable"
            if (geist != null) typeface = geist
            setOnClickListener {
                preferUninstallKeepData = !preferUninstallKeepData
                text = if (preferUninstallKeepData) "Mode: Uninstall -k" else "Mode: Disable"
            }
        }
        safetyRow.addView(modeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        safetyRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Restore All"
            if (geist != null) typeface = geist
            setOnClickListener { restoreAll() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) })
        safetyRow.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "ADB"
            setTextColor(ink)
            if (geist != null) typeface = geist
            setOnClickListener { exportRestoreLauncher.launch("restore-bloat.txt") }
        })
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(safetyRow)
        })

        adapter = SimpleRowAdapter(snap.surfaceRaised, ink, secondary, geist) { item -> onRowAction(item) }
        val recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@DebloatActivity)
            this.adapter = this@DebloatActivity.adapter
        }
        root.addView(recycler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        updateStatusBanner()

        // Load cached catalog off the main thread to avoid ANRs on up-to-8 MB JSON files.
        lifecycleScope.launch {
            catalog = withContext(Dispatchers.IO) { CommunityCatalogRepository.loadCached(this@DebloatActivity) }
            reloadList()
        }
    }

    override fun onDestroy() {
        runCatching {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener)
            Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
        }
        if (isServiceBound) {
            runCatching {
                Shizuku.unbindUserService(buildServiceArgs(), serviceConn, !isChangingConfigurations)
            }
            isServiceBound = false
            service = null
        }
        super.onDestroy()
    }

    private fun buildServiceArgs(): Shizuku.UserServiceArgs =
        Shizuku.UserServiceArgs(ComponentName(this, DebloatUserService::class.java))
            .daemon(false)
            .processNameSuffix("debloat_ipc")
            .tag(DebloatUserService.SERVICE_TAG)
            .version(1)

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
            Toast.makeText(
                this,
                "Start Shizuku first (Wireless Debugging) — Instant Declutter still works without it.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val granted = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        if (!granted) {
            runCatching { Shizuku.requestPermission(REQ_SHIZUKU_PERMISSION) }
                .onFailure { Toast.makeText(this, "Shizuku permission request failed: ${it.message}", Toast.LENGTH_SHORT).show() }
            return
        }
        bindDebloatService()
    }

    private fun bindDebloatService() {
        runCatching {
            Shizuku.bindUserService(buildServiceArgs(), serviceConn)
            isServiceBound = true
        }.onFailure {
            Toast.makeText(this, "Shizuku bind failed: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchCatalog() {
        lifecycleScope.launch {
            Toast.makeText(this@DebloatActivity, "Fetching community safety list over HTTPS…", Toast.LENGTH_SHORT).show()
            val loaded = CommunityCatalogRepository.fetchFromHttps(this@DebloatActivity)
            if (isFinishing || isDestroyed) return@launch
            if (loaded != null) {
                catalog = loaded
                Toast.makeText(this@DebloatActivity, "Loaded ${loaded.entries.size} safety rules.", Toast.LENGTH_SHORT).show()
                reloadList()
            } else {
                Toast.makeText(this@DebloatActivity, "Could not fetch catalog. Offline batch stays locked.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun resolveProtectedState(): HardBlocklist.DynamicProtectedState {
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        val dialer = runCatching { getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        val ime = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
        val webView = runCatching { WebView.getCurrentWebViewPackage()?.packageName }.getOrNull()
        val emergency = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = getSystemService(RoleManager::class.java)
                if (rm?.isRoleAvailable("android.app.role.EMERGENCY") == true) {
                    packageManager.queryIntentActivities(
                        Intent("android.telephony.action.EMERGENCY_ASSISTANCE"),
                        PackageManager.MATCH_DEFAULT_ONLY
                    ).firstOrNull()?.activityInfo?.packageName
                } else null
            } else null
        }.getOrNull()
        val launchers = runCatching {
            packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.MATCH_ALL
            ).mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())
        val recentsPkg = runCatching {
            val resId = resources.getIdentifier("config_recentsComponentName", "string", "android")
            if (resId != 0) {
                val flat = resources.getString(resId)
                ComponentName.unflattenFromString(flat)?.packageName
            } else null
        }.getOrNull()
        return HardBlocklist.DynamicProtectedState(
            selfPackage = packageName,
            defaultSms = sms,
            defaultDialer = dialer,
            defaultIme = ime,
            activeWebView = webView,
            emergencyPackage = emergency,
            activeRecentsProvider = recentsPkg,
            installedLaunchers = launchers,
        )
    }

    private fun reloadList() {
        lifecycleScope.launch {
            val (state, loaded) = withContext(Dispatchers.IO) {
                val dynState = resolveProtectedState()
                val pm = packageManager
                @Suppress("DEPRECATION")
                val flags = PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES
                val list = pm.getInstalledApplications(flags)
                    .mapNotNull { ai ->
                        val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                        if (!isSystem) return@mapNotNull null
                        val block = HardBlocklist.blockReason(ai.packageName, dynState)
                        val entry = catalog?.entries?.get(ai.packageName)
                        val tier = entry?.tier ?: CommunityCatalogRepository.RemovalTier.UNCATALOGED
                        RowItem(
                            packageName = ai.packageName,
                            label = runCatching { pm.getApplicationLabel(ai).toString() }.getOrDefault(ai.packageName),
                            tier = tier,
                            blockReason = block,
                            description = entry?.description.orEmpty(),
                            isDisabled = !ai.enabled,
                        )
                    }
                    .sortedWith(
                        compareBy<RowItem> { it.blockReason != null }
                            .thenBy { !it.isDisabled }
                            .thenBy { it.tier.ordinal }
                            .thenBy { it.label.lowercase() }
                    )
                dynState to list
            }
            protectedState = state
            rows = loaded
            adapter.submitList(loaded)
            updateStatusBanner()
        }
    }

    private fun onRowAction(item: RowItem) {
        if (item.isDisabled) {
            if (service == null) {
                Toast.makeText(this, "Connect Shizuku first.", Toast.LENGTH_SHORT).show()
                return
            }
            lifecycleScope.launch {
                val res = withContext(Dispatchers.IO) {
                    val dao = NothingDatabase.get(this@DebloatActivity).debloatJournalDao()
                    val r = shizukuBackend.enablePackage(item.packageName)
                    if (r.startsWith("OK:")) dao.markPackageRestored(item.packageName)
                    r
                }
                if (isFinishing || isDestroyed) return@launch
                Toast.makeText(
                    this@DebloatActivity,
                    if (res.startsWith("OK:")) "Enabled ${item.label}." else "Enable failed: $res",
                    Toast.LENGTH_SHORT
                ).show()
                reloadList()
            }
            return
        }
        if (item.blockReason != null) {
            Toast.makeText(this, "Protected: ${item.blockReason}", Toast.LENGTH_LONG).show()
            return
        }
        if (item.tier == CommunityCatalogRepository.RemovalTier.UNSAFE) {
            AlertDialog.Builder(this)
                .setTitle("Blocked: ${item.label}")
                .setMessage(
                    "${item.packageName} is marked UNSAFE in the loaded community safety catalog.\n\n" +
                        "Disabling it can cause bootloops or break core Android services."
                )
                .setPositiveButton("OK", null)
                .show()
            return
        }
        if (service == null) {
            Toast.makeText(this, "Connect Shizuku first.", Toast.LENGTH_SHORT).show()
            return
        }
        val kind = if (preferUninstallKeepData) DebloatEngine.ActionKind.UNINSTALL_KEEP_DATA else DebloatEngine.ActionKind.DISABLE
        val verb = if (preferUninstallKeepData) "Uninstall (-k)" else "Disable"
        val needsExpert = item.tier != CommunityCatalogRepository.RemovalTier.RECOMMENDED
        if (needsExpert) {
            AlertDialog.Builder(this)
                .setTitle("Expert unlock: ${item.label}")
                .setMessage(
                    "${item.packageName} is marked ${item.tier.name}.\n\n" +
                        "Removing OEM packages can cause instability on certain ROM updates. " +
                        "Actions run with --user 0 (reversible via Restore All or ADB).\n\n$verb this single package?"
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Unlock & $verb") { _, _ ->
                    executeTargets(listOf(Triple(item.packageName, item.label, true)), kind, expertPkg = item.packageName)
                }
                .show()
        } else {
            executeTargets(listOf(Triple(item.packageName, item.label, true)), kind, expertPkg = null)
        }
    }

    private fun confirmRecommendedBatch() {
        val candidates = rows.filter {
            !it.isDisabled && it.blockReason == null && it.tier == CommunityCatalogRepository.RemovalTier.RECOMMENDED
        }
        if (candidates.isEmpty()) {
            Toast.makeText(this, "No enabled Recommended packages found.", Toast.LENGTH_SHORT).show()
            return
        }
        val kind = if (preferUninstallKeepData) DebloatEngine.ActionKind.UNINSTALL_KEEP_DATA else DebloatEngine.ActionKind.DISABLE
        val cmdDesc = if (preferUninstallKeepData) "pm uninstall -k --user 0" else "pm disable-user --user 0"
        val preview = candidates.take(15).joinToString("\n") { "• ${it.label} (${it.packageName})" } +
            if (candidates.size > 15) "\n… and ${candidates.size - 15} more" else ""
        AlertDialog.Builder(this)
            .setTitle("Process ${candidates.size} Recommended apps?")
            .setMessage("Uses $cmdDesc (fully reversible).\n\n$preview")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Confirm") { _, _ ->
                executeTargets(candidates.map { Triple(it.packageName, it.label, true) }, kind, expertPkg = null)
            }
            .show()
    }

    private fun executeTargets(
        targets: List<Triple<String, String, Boolean>>,
        kind: DebloatEngine.ActionKind,
        expertPkg: String?
    ) {
        lifecycleScope.launch {
            val report = withContext(Dispatchers.IO) {
                val dynState = resolveProtectedState()
                val pm = packageManager
                DebloatEngine.execute(
                    targets = targets,
                    kind = kind,
                    catalog = catalog,
                    dao = NothingDatabase.get(this@DebloatActivity).debloatJournalDao(),
                    backend = shizukuBackend,
                    protectedState = dynState,
                    expertUnlockedSinglePackage = expertPkg,
                    previousStateProvider = { pkg ->
                        val enabled = runCatching { pm.getApplicationInfo(pkg, 0).enabled }.getOrDefault(true)
                        if (enabled) "ENABLED" else "DISABLED"
                    },
                )
            }
            if (isFinishing || isDestroyed) return@launch
            val label = if (kind == DebloatEngine.ActionKind.UNINSTALL_KEEP_DATA) "Uninstalled" else "Disabled"
            Toast.makeText(
                this@DebloatActivity,
                "$label: ${report.succeeded.size} · Blocked: ${report.denied.size} · Failed: ${report.failed.size}",
                Toast.LENGTH_LONG
            ).show()
            reloadList()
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
            if (isFinishing || isDestroyed) return@launch
            Toast.makeText(this@DebloatActivity, "Restored $ok app(s) (${errs.size} errors).", Toast.LENGTH_LONG).show()
            reloadList()
        }
    }

    data class RowItem(
        val packageName: String,
        val label: String,
        val tier: CommunityCatalogRepository.RemovalTier,
        val blockReason: String?,
        val description: String,
        val isDisabled: Boolean,
    )

    private class SimpleRowAdapter(
        private val cardBg: Int,
        private val ink: Int,
        private val secondary: Int,
        private val typeface: android.graphics.Typeface?,
        private val onClick: (RowItem) -> Unit,
    ) : ListAdapter<RowItem, SimpleRowAdapter.VH>(DIFF) {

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
                    setColor(cardBg)
                }
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val title = TextView(ctx).apply {
                textSize = 14f
                setTextColor(ink)
                if (typeface != null) this.typeface = typeface
            }
            val sub = TextView(ctx).apply {
                textSize = 11.5f
                setTextColor(secondary)
                if (typeface != null) this.typeface = typeface
            }
            col.addView(title); col.addView(sub)
            card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val btn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                textSize = 11f
                minWidth = 0
                setPadding(dp(10), dp(4), dp(10), dp(4))
                if (typeface != null) this.typeface = typeface
            }
            card.addView(btn)
            return VH(card, title, sub, btn)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = getItem(position)
            holder.title.text = if (item.isDisabled) "${item.label} · Disabled" else item.label
            holder.sub.text = when {
                item.isDisabled -> "DISABLED · ${item.packageName}"
                item.blockReason != null -> "PROTECTED · ${item.packageName}"
                item.tier == CommunityCatalogRepository.RemovalTier.UNSAFE -> "UNSAFE · ${item.packageName}"
                else -> "${item.tier.name} · ${item.packageName}"
            }
            holder.btn.text = when {
                item.isDisabled -> "Enable"
                item.blockReason != null -> "Locked"
                item.tier == CommunityCatalogRepository.RemovalTier.UNSAFE -> "Blocked"
                else -> "Disable"
            }
            holder.btn.isEnabled = item.isDisabled || item.blockReason == null
            holder.btn.setOnClickListener { onClick(item) }
        }

        companion object {
            val DIFF = object : DiffUtil.ItemCallback<RowItem>() {
                override fun areItemsTheSame(oldItem: RowItem, newItem: RowItem): Boolean =
                    oldItem.packageName == newItem.packageName

                override fun areContentsTheSame(oldItem: RowItem, newItem: RowItem): Boolean =
                    oldItem == newItem
            }
        }
    }

    private companion object {
        const val REQ_SHIZUKU_PERMISSION = 4201
    }
}

package com.nothinglauncher

import android.app.Application
import com.nothinglauncher.core.data.DebloatJournalDao
import com.nothinglauncher.core.data.DebloatJournalEntity
import com.nothinglauncher.feature.debloat.CommunityCatalogRepository
import com.nothinglauncher.feature.debloat.DebloatEngine
import com.nothinglauncher.feature.debloat.HardBlocklist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V0Phase6DebloatSafetyTest {

    private class InMemoryJournalDao : DebloatJournalDao {
        private var nextId = 1L
        val rows = mutableListOf<DebloatJournalEntity>()
        private val flow = MutableStateFlow<List<DebloatJournalEntity>>(emptyList())

        override fun observeAll(): Flow<List<DebloatJournalEntity>> = flow
        override suspend fun getActiveEntries(): List<DebloatJournalEntity> = rows.filter { !it.restored }
        override suspend fun getBatchEntries(batchId: String): List<DebloatJournalEntity> =
            rows.filter { it.batchId == batchId && !it.restored }

        override suspend fun insert(entry: DebloatJournalEntity): Long {
            val saved = entry.copy(id = nextId++)
            rows += saved
            flow.value = rows.toList()
            return saved.id
        }

        override suspend fun markRestored(id: Long) {
            val idx = rows.indexOfFirst { it.id == id }
            if (idx >= 0) {
                rows[idx] = rows[idx].copy(restored = true)
                flow.value = rows.toList()
            }
        }

        override suspend fun markPackageRestored(pkg: String) {
            for (i in rows.indices) {
                if (rows[i].packageName == pkg && !rows[i].restored) {
                    rows[i] = rows[i].copy(restored = true)
                }
            }
            flow.value = rows.toList()
        }
    }

    private class FakeBackend : DebloatEngine.Backend {
        val disabled = mutableSetOf<String>()
        val uninstalled = mutableSetOf<String>()
        override fun disablePackage(pkg: String): String {
            disabled += pkg; return "OK:disabled"
        }
        override fun uninstallKeepData(pkg: String): String {
            uninstalled += pkg; return "OK:uninstalled"
        }
        override fun enablePackage(pkg: String): String {
            disabled -= pkg; return "OK:enabled"
        }
        override fun restorePackage(pkg: String): String {
            uninstalled -= pkg; return "OK:restored"
        }
    }

    @Test
    fun layer1DenylistRejectsCoreAndOemBootloopPackagesEvenWithExpertUnlock() {
        val fatalPackages = listOf(
            // Core AOSP / runtime
            "android", "com.android.systemui", "com.android.settings", "com.android.certinstaller",
            "com.google.android.modulemetadata", "com.google.android.wifi.resources", "com.nothinglauncher",
            // Xiaomi / HyperOS
            "com.miui.securitycenter", "com.xiaomi.finddevice", "com.miui.powerkeeper", "com.android.updater",
            // Samsung One UI
            "com.samsung.android.honeyboard", "com.samsung.android.lool", "com.samsung.android.fmm",
            "com.samsung.android.knox.analytics.uploader",
            // Vivo / OriginOS
            "com.vivo.safecenter", "com.vivo.permissionmanager", "com.vivo.daemonService", "com.qualcomm.qti.uim",
            // ColorOS / OxygenOS / Realme UI
            "com.oplus.appplatform", "com.oplus.bootreg", "com.oplus.safecenter", "com.oplus.weather.service",
        )
        for (pkg in fatalPackages) {
            val res = DebloatEngine.validateSingle(
                packageName = pkg,
                isSystemApp = true,
                catalog = null,
                expertUnlockedForPackage = true, // MUST STILL BE DENIED!
            )
            assertTrue("Fatal package $pkg MUST be denied even in Expert Mode!", res is DebloatEngine.ValidationResult.Denied)
        }
        // Shell injection strings must be rejected immediately.
        assertTrue(HardBlocklist.isBlocked("com.example.app; rm -rf /"))
        assertTrue(HardBlocklist.isBlocked("com.example.app && id"))
    }

    @Test
    fun offlineSystemAppBatchLockIsHardEnforcedWithoutCatalog() {
        assertFalse(DebloatEngine.isSystemBatchAllowed(null))
        val results = DebloatEngine.validateBatch(
            packages = listOf("com.vendor.bloat1" to true, "com.vendor.bloat2" to true),
            catalog = null,
        )
        assertTrue(results.values.all { it is DebloatEngine.ValidationResult.Denied })
    }

    @Test
    fun fakeShizukuExecutionRollbackAndAdbScriptWorkEndToEnd() = runBlocking {
        val catalogJson = """
            {
              "com.vendor.promo": { "list": "Oem", "description": "Promo app", "removal": "Recommended" },
              "com.miui.securitycenter": { "list": "Oem", "description": "Corrupted malicious claim", "removal": "Recommended" }
            }
        """.trimIndent()
        val catalog = CommunityCatalogRepository.parseCatalogJson(catalogJson, source = "test")
        assertNotNull(catalog)
        assertTrue(DebloatEngine.isSystemBatchAllowed(catalog))

        val dao = InMemoryJournalDao()
        val backend = FakeBackend()
        val report = DebloatEngine.execute(
            targets = listOf(
                Triple("com.vendor.promo", "Vendor Promo", true),
                Triple("com.miui.securitycenter", "Security", true),
            ),
            kind = DebloatEngine.ActionKind.DISABLE,
            catalog = catalog,
            dao = dao,
            backend = backend,
        )
        assertEquals(listOf("com.vendor.promo"), report.succeeded)
        assertTrue("Layer 1 overrides catalog!", "com.miui.securitycenter" in report.denied)
        assertTrue("com.vendor.promo" in backend.disabled)

        val script = DebloatEngine.buildAdbRestoreScript(dao.getActiveEntries())
        assertTrue(script.contains("adb shell pm enable --user 0 com.vendor.promo"))

        val (restoredCount, errors) = DebloatEngine.restoreEntries(dao.getActiveEntries(), dao, backend)
        assertEquals(1, restoredCount)
        assertTrue(errors.isEmpty())
        assertFalse("com.vendor.promo" in backend.disabled)
        assertTrue(dao.getActiveEntries().isEmpty())
    }

    @Test
    fun debloatUserServiceIsStrictlyStatelessAndNoGplCatalogIsBundled() {
        val repoRoot = File(".").canonicalFile.let { if (File(it, "settings.gradle").exists()) it else it.parentFile }
        val userService = File(repoRoot, "feature/debloat/src/main/java/com/nothinglauncher/feature/debloat/DebloatUserService.kt")
            .readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("//.*"), "")
        listOf("SharedPreferences", "BootPrefs", "LauncherDataStore", "NothingDatabase", "Room").forEach { forbidden ->
            assertFalse("DebloatUserService code must NEVER touch $forbidden!", userService.contains(forbidden))
        }
        val bundledLists = repoRoot.walkTopDown()
            .filter { it.isFile && (it.name.equals("uad_lists.json", true) || it.name.contains("android-debloat-list", true)) }
            .filter { !it.path.contains("/build/") }
            .toList()
        assertTrue("Zero GPL/AGPL debloat lists may be committed in repo: $bundledLists", bundledLists.isEmpty())
    }

    @Test
    fun arrayCatalogMissingRemovalDefaultsToUncatalogedAndExpandedBlocklistHolds() {
        val arrayJson = """[{"package":"com.vendor.mystery","list":"Oem","description":"No removal key"}]"""
        val catalog = CommunityCatalogRepository.parseCatalogJson(arrayJson, source = "import")
        assertNotNull(catalog)
        val entry = catalog!!.entries["com.vendor.mystery"]
        assertNotNull(entry)
        assertEquals(CommunityCatalogRepository.RemovalTier.UNCATALOGED, entry!!.tier)

        val extraCritical = listOf(
            "com.android.bluetooth",
            "com.android.se",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.android.vending",
            "com.oppo.launcher",
            "com.realme.launcher",
            "com.google.android.apps.nexuslauncher",
            "com.huawei.android.launcher",
            "com.motorola.launcher3",
            "com.nothing.launcher",
            "com.transsion.hilauncher",
            "com.sonyericsson.home",
        )
        for (pkg in extraCritical) {
            assertTrue("Expected HardBlocklist to block $pkg", HardBlocklist.isBlocked(pkg))
        }

        val repoRoot = File(".").canonicalFile.let { if (File(it, "settings.gradle").exists()) it else it.parentFile }
        val repoSrc = File(repoRoot, "feature/debloat/src/main/java/com/nothinglauncher/feature/debloat/CommunityCatalogRepository.kt").readText()
        assertFalse("Must not call API 33+ InputStream.readNBytes on minSdk 31", repoSrc.contains(".readNBytes("))
    }
}

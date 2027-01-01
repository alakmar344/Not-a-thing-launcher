package com.nothinglauncher.feature.debloat

import com.nothinglauncher.core.data.DebloatJournalDao
import com.nothinglauncher.core.data.DebloatJournalEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebloatSafetyTest {

    @Test
    fun hardBlocklist_protectsActiveRecentsEvenWithThreeLaunchers() {
        val state = HardBlocklist.DynamicProtectedState(
            activeRecentsProvider = "com.google.android.apps.nexuslauncher",
            installedLaunchers = setOf(
                "com.nothinglauncher",
                "com.google.android.apps.nexuslauncher",
                "com.teslacoilsw.launcher",
            ),
        )
        val reason = HardBlocklist.blockReason("com.google.android.apps.nexuslauncher", state)
        assertNotNull("Active Quickstep/Recents provider must stay blocked even with 3 launchers", reason)
        assertTrue(reason!!.contains("Quickstep/Recents"))
    }

    @Test
    fun debloatUserService_drainsLargeStdoutWithoutDeadlock() {
        // Emit >128KB (exceeds Linux 64KB pipe buffer) to prove concurrent drain prevents deadlock.
        val res = DebloatUserService.execCommandForTest(listOf("sh", "-c", "yes 0123456789abcdef | head -n 10000"), timeoutSeconds = 5)
        assertTrue("Expected OK prefix without timeout/deadlock, got: ${res.take(80)}", res.startsWith("OK:"))
    }

    @Test
    fun debloatEngine_honorsPreviousStateAndDoesNotMarkFailedIpcRestored() = runBlocking {
        val rows = mutableListOf<DebloatJournalEntity>()
        var nextId = 1L
        val dao = object : DebloatJournalDao {
            override fun observeAll(): kotlinx.coroutines.flow.Flow<List<DebloatJournalEntity>> =
                kotlinx.coroutines.flow.flowOf(rows.toList())
            override suspend fun insert(entry: DebloatJournalEntity): Long {
                val id = nextId++
                rows += entry.copy(id = id)
                return id
            }
            override suspend fun getActiveEntries(): List<DebloatJournalEntity> = rows.filter { !it.restored }
            override suspend fun getBatchEntries(batchId: String): List<DebloatJournalEntity> =
                rows.filter { it.batchId == batchId && !it.restored }
            override suspend fun markRestored(id: Long) {
                val idx = rows.indexOfFirst { it.id == id }
                if (idx >= 0) rows[idx] = rows[idx].copy(restored = true)
            }
            override suspend fun markPackageRestored(pkg: String) {
                rows.replaceAll { if (it.packageName == pkg && !it.restored) it.copy(restored = true) else it }
            }
        }
        val enabled = mutableListOf<String>()
        val backend = object : DebloatEngine.Backend {
            override fun disablePackage(pkg: String): String = "ERR:TIMEOUT"
            override fun uninstallKeepData(pkg: String): String = "ERR:TIMEOUT"
            override fun enablePackage(pkg: String): String {
                enabled += pkg
                return "OK:enabled"
            }
            override fun restorePackage(pkg: String): String = "OK:restored"
        }

        val report = DebloatEngine.execute(
            targets = listOf(Triple("com.example.userapp", "User App", false)),
            kind = DebloatEngine.ActionKind.DISABLE,
            catalog = null,
            dao = dao,
            backend = backend,
        )
        assertEquals(1, report.failed.size)
        assertEquals("Timed-out IPC must remain active/un-restored in journal", 1, dao.getActiveEntries().size)

        val alreadyDisabled = DebloatJournalEntity(
            id = 99L,
            batchId = "b1",
            packageName = "com.example.preexisting",
            appLabel = "Pre-disabled",
            action = "DISABLE",
            previousState = "DISABLED",
            listTier = "RECOMMENDED",
            restored = false,
        )
        rows += alreadyDisabled
        val script = DebloatEngine.buildAdbRestoreScript(listOf(alreadyDisabled))
        assertFalse("Already-disabled entry must not emit pm enable", script.contains("adb shell pm enable"))
        DebloatEngine.restoreEntries(listOf(alreadyDisabled), dao, backend)
        assertTrue("Already-disabled entry must not call enablePackage", enabled.isEmpty())
    }

    @Test
    fun communityCatalog_enforcesUtf8ByteLimitAndParsesValidJson() {
        val valid = CommunityCatalogRepository.parseCatalogJson(
            """{"com.example.bloat":{"list":"Oem","description":"Test","removal":"Recommended"}}""",
            source = "test"
        )
        assertNotNull(valid)
        assertEquals(CommunityCatalogRepository.RemovalTier.RECOMMENDED, valid!!.entries["com.example.bloat"]!!.tier)
        val oversizedUtf8 = "\"" + "é".repeat(4_300_000) + "\"" // ~8.6 MB UTF-8 despite < 8M chars
        assertNull(CommunityCatalogRepository.parseCatalogJson(oversizedUtf8, source = "test"))
    }
}

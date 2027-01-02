package com.nothinglauncher.feature.debloat

import com.nothinglauncher.core.data.DebloatJournalDao
import com.nothinglauncher.core.data.DebloatJournalEntity
import com.nothinglauncher.feature.debloat.CommunityCatalogRepository.LoadedCatalog
import com.nothinglauncher.feature.debloat.CommunityCatalogRepository.RemovalTier
import java.util.UUID

/**
 * Layer 2 + Layer 3 Safety Gate, Offline System-App Batch Lock, Atomic Rollback Journal, and
 * ADB emergency recovery script generator.
 *
 * Uses an injectable [Backend] interface so unit tests exercise every single safety invariant
 * with a Fake Shizuku backend.
 */
object DebloatEngine {

    enum class ActionKind { DISABLE, UNINSTALL_KEEP_DATA }

    interface Backend {
        fun disablePackage(pkg: String): String
        fun uninstallKeepData(pkg: String): String
        fun enablePackage(pkg: String): String
        fun restorePackage(pkg: String): String
    }

    sealed class ValidationResult {
        data object Allowed : ValidationResult()
        data class Denied(val reason: String) : ValidationResult()
    }

    data class ExecutionReport(
        val batchId: String,
        val succeeded: List<String>,
        val denied: Map<String, String>,
        val failed: Map<String, String>,
    )

    /**
     * Fix #3 Hard Offline Batch-Lock:
     * System-app batch actions in Deep Mode are **hard-disabled** unless a verified community
     * safety catalog is loaded locally.
     */
    fun isSystemBatchAllowed(catalog: LoadedCatalog?): Boolean =
        catalog != null && catalog.entries.isNotEmpty()

    /** Validates a single-package Deep Mode action against Layer 1 + Layer 2 rules. */
    fun validateSingle(
        packageName: String,
        isSystemApp: Boolean,
        catalog: LoadedCatalog?,
        protectedState: HardBlocklist.DynamicProtectedState = HardBlocklist.DynamicProtectedState(),
        expertUnlockedForPackage: Boolean = false,
    ): ValidationResult {
        val hardReason = HardBlocklist.blockReason(packageName, protectedState)
        if (hardReason != null) return ValidationResult.Denied(hardReason)

        if (!isSystemApp) return ValidationResult.Allowed

        val entry = catalog?.entries?.get(packageName)
        val tier = entry?.tier ?: RemovalTier.UNCATALOGED
        return when (tier) {
            RemovalTier.UNSAFE -> ValidationResult.Denied("Catalog marks $packageName as Unsafe.")
            RemovalTier.RECOMMENDED -> ValidationResult.Allowed
            RemovalTier.ADVANCED,
            RemovalTier.EXPERT,
            RemovalTier.UNCATALOGED -> {
                if (expertUnlockedForPackage) ValidationResult.Allowed
                else ValidationResult.Denied(
                    "System package is ${tier.name.lowercase()} — unlock Expert Mode for this single package after reading the recovery warning."
                )
            }
        }
    }

    /** Validates a batch action — strictly enforces offline system-app batch lock! */
    fun validateBatch(
        packages: List<Pair<String, Boolean>>, // (packageName, isSystemApp)
        catalog: LoadedCatalog?,
        protectedState: HardBlocklist.DynamicProtectedState = HardBlocklist.DynamicProtectedState(),
    ): Map<String, ValidationResult> {
        val hasSystem = packages.any { it.second }
        if (hasSystem && !isSystemBatchAllowed(catalog)) {
            return packages.associate { (pkg, isSystem) ->
                if (isSystem) {
                    pkg to ValidationResult.Denied(
                        "Offline batch lock: load the community safety list to unlock batch system-app debloat, or inspect apps one by one."
                    )
                } else {
                    pkg to validateSingle(pkg, false, catalog, protectedState)
                }
            }
        }
        return packages.associate { (pkg, isSystem) ->
            // Batch actions NEVER carry expertUnlocked = true (per-package only!).
            pkg to validateSingle(pkg, isSystem, catalog, protectedState, expertUnlockedForPackage = false)
        }
    }

    /** Records pre-action rows in Room BEFORE invoking [backend] IPC (Layer 3 atomic journal). */
    suspend fun execute(
        targets: List<Triple<String, String, Boolean>>, // (packageName, appLabel, isSystemApp)
        kind: ActionKind,
        catalog: LoadedCatalog?,
        dao: DebloatJournalDao,
        backend: Backend,
        protectedState: HardBlocklist.DynamicProtectedState = HardBlocklist.DynamicProtectedState(),
        expertUnlockedSinglePackage: String? = null,
        previousStateProvider: (String) -> String = { "ENABLED" },
    ): ExecutionReport {
        val batchId = UUID.randomUUID().toString().take(12)
        val succeeded = mutableListOf<String>()
        val denied = linkedMapOf<String, String>()
        val failed = linkedMapOf<String, String>()

        val isBatch = targets.size > 1
        val batchResults = if (isBatch) {
            validateBatch(targets.map { it.first to it.third }, catalog, protectedState)
        } else {
            emptyMap()
        }
        for ((pkg, label, isSystem) in targets) {
            val validation = if (isBatch) {
                batchResults[pkg] ?: ValidationResult.Denied("Blocked by batch validator.")
            } else {
                validateSingle(
                    packageName = pkg,
                    isSystemApp = isSystem,
                    catalog = catalog,
                    protectedState = protectedState,
                    expertUnlockedForPackage = expertUnlockedSinglePackage == pkg,
                )
            }
            if (validation is ValidationResult.Denied) {
                denied[pkg] = validation.reason
                continue
            }
            val tier = catalog?.entries?.get(pkg)?.tier ?: RemovalTier.UNCATALOGED
            val prevState = runCatching { previousStateProvider(pkg) }.getOrDefault("ENABLED")
            val rowId = dao.insert(
                DebloatJournalEntity(
                    batchId = batchId,
                    packageName = pkg,
                    appLabel = label,
                    action = if (kind == ActionKind.DISABLE) "DISABLE" else "UNINSTALL",
                    previousState = prevState,
                    listTier = tier.name,
                    restored = false,
                )
            )
            val result = if (kind == ActionKind.DISABLE) {
                backend.disablePackage(pkg)
            } else {
                backend.uninstallKeepData(pkg)
            }
            if (result.startsWith("OK:")) {
                succeeded += pkg
            } else {
                failed[pkg] = result
                // Definite non-execution failures leave no device change; keep ERR:TIMEOUT active
                // because pm may have completed before the timeout elapsed.
                val neverExecuted = result.startsWith("ERR:INVALID_PACKAGE") ||
                    result.startsWith("ERR:HARD_BLOCKED") ||
                    result.startsWith("ERR:NO_SHIZUKU") ||
                    result.startsWith("ERR:REMOTE_DEAD") ||
                    result.startsWith("ERR:IPC:")
                if (neverExecuted) {
                    dao.markRestored(rowId)
                }
            }
        }
        return ExecutionReport(batchId, succeeded, denied, failed)
    }

    /** Restores a list of active journal rows back to their exact pre-action state. */
    suspend fun restoreEntries(
        entries: List<DebloatJournalEntity>,
        dao: DebloatJournalDao,
        backend: Backend,
    ): Pair<Int, Map<String, String>> {
        var ok = 0
        val errors = linkedMapOf<String, String>()
        for (entry in entries) {
            if (entry.restored) continue
            val res = when {
                entry.action == "UNINSTALL" -> backend.restorePackage(entry.packageName)
                entry.previousState.equals("DISABLED", ignoreCase = true) -> "OK:ALREADY_DISABLED"
                else -> backend.enablePackage(entry.packageName)
            }
            if (res.startsWith("OK:")) {
                dao.markRestored(entry.id)
                ok++
            } else {
                errors[entry.packageName] = res
            }
        }
        return ok to errors
    }

    /** Generates a plain-text ADB emergency recovery script (`restore-bloat.txt`). */
    fun buildAdbRestoreScript(entries: List<DebloatJournalEntity>): String = buildString {
        appendLine("# Not a Thing Launcher v1.5 — Emergency Debloat Restore Script")
        appendLine("# Run from a computer with ADB if Shizuku is unavailable:")
        appendLine()
        entries.filter { !it.restored }.distinctBy { it.packageName }.forEach { entry ->
            if (!HardBlocklist.PACKAGE_REGEX.matches(entry.packageName)) return@forEach
            val cmd = when {
                entry.action == "UNINSTALL" ->
                    "adb shell cmd package install-existing --user 0 ${entry.packageName}"
                entry.previousState.equals("DISABLED", ignoreCase = true) ->
                    "# Already disabled before debloat — left unchanged: ${entry.packageName}"
                else ->
                    "adb shell pm enable --user 0 ${entry.packageName}"
            }
            appendLine("# ${entry.appLabel} (${entry.listTier})")
            appendLine(cmd)
        }
    }
}

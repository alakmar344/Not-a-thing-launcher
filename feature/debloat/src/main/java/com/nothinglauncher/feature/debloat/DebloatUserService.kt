package com.nothinglauncher.feature.debloat

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Pure **stateless** Shizuku `UserService` running under UID=2000 (ADB shell privileges).
 *
 * Security & multi-process invariants:
 * - **NEVER** opens `Context.getSharedPreferences`, `BootPrefs`, `LauncherDataStore`, or `NothingDatabase`.
 * - Strictly validates every package argument against [HardBlocklist.PACKAGE_REGEX] and checks
 *   [HardBlocklist.isBlocked] as a second defense-in-depth gate before launching `ProcessBuilder`.
 * - Drains stdout/stderr concurrently BEFORE/DURING `waitFor(15s)` with a bounded buffer to prevent
 *   OS pipe-buffer deadlocks.
 * - Uses argument arrays only (zero `sh -c` string interpolation).
 * - Strictly `--user 0` commands only — never touches `/system` or breaks `dm-verity` / OTAs.
 */
class DebloatUserService : IDebloatService.Stub() {

    override fun disablePackageForUser0(packageName: String): String =
        execValidated(packageName, listOf("pm", "disable-user", "--user", "0", packageName))

    override fun uninstallPackageKeepDataForUser0(packageName: String): String =
        execValidated(packageName, listOf("pm", "uninstall", "-k", "--user", "0", packageName))

    override fun enablePackageForUser0(packageName: String): String =
        execValidated(packageName, listOf("pm", "enable", "--user", "0", packageName), allowProtected = true)

    override fun restorePackageForUser0(packageName: String): String =
        execValidated(packageName, listOf("cmd", "package", "install-existing", "--user", "0", packageName), allowProtected = true)

    override fun destroy() {
        exitProcess(0)
    }

    private fun execValidated(pkg: String, command: List<String>, allowProtected: Boolean = false): String {
        if (!HardBlocklist.PACKAGE_REGEX.matches(pkg)) {
            return "ERR:INVALID_PACKAGE"
        }
        if (!allowProtected && HardBlocklist.isBlocked(pkg)) {
            return "ERR:HARD_BLOCKED"
        }
        return runProcessBounded(command, 15)
    }

    companion object {
        const val SERVICE_TAG = "nt_debloat_service"
        private const val MAX_OUTPUT_BYTES = 16 * 1024

        internal fun execCommandForTest(command: List<String>, timeoutSeconds: Long = 15): String =
            runProcessBounded(command, timeoutSeconds)

        internal fun runProcessBounded(command: List<String>, timeoutSeconds: Long): String {
            return try {
                val proc = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                val outBuf = ByteArrayOutputStream()
                val readerThread = Thread {
                    try {
                        BufferedInputStream(proc.inputStream).use { stream ->
                            val chunk = ByteArray(4096)
                            var remaining = MAX_OUTPUT_BYTES
                            while (true) {
                                val n = stream.read(chunk)
                                if (n == -1) break
                                if (remaining > 0) {
                                    val take = minOf(n, remaining)
                                    outBuf.write(chunk, 0, take)
                                    remaining -= take
                                }
                                // Continue draining past MAX_OUTPUT_BYTES so child never blocks on a full pipe.
                            }
                        }
                    } catch (_: Throwable) {
                    }
                }.apply {
                    isDaemon = true
                    name = "nt-debloat-stdout"
                    start()
                }
                val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                if (!finished) {
                    proc.destroyForcibly()
                    readerThread.join(500L)
                    return "ERR:TIMEOUT"
                }
                readerThread.join(2_000L)
                val output = outBuf.toString(Charsets.UTF_8.name()).trim()
                val code = proc.exitValue()
                if (code == 0) "OK:$output" else "ERR($code):$output"
            } catch (t: Throwable) {
                "ERR:EXCEPTION:${t.javaClass.simpleName}:${t.message.orEmpty()}"
            }
        }
    }
}

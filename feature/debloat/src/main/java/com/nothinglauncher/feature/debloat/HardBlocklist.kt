package com.nothinglauncher.feature.debloat

/**
 * Fix #3 — Layer 1 Immutable Apache-2.0 Hard Denylist.
 *
 * **NEVER bypassable**, not even in Expert Mode or by importing a malformed/hostile JSON catalog.
 * Covers core AOSP runtime essentials, active dynamic defaults (SMS, Dialer, IME, WebView,
 * Emergency, sole Launcher), and documented fatal OEM bootloop triggers across:
 * - Xiaomi / Redmi / POCO (MIUI & HyperOS)
 * - Samsung (One UI)
 * - Vivo / iQOO (Funtouch OS & OriginOS)
 * - Oppo / OnePlus / Realme (ColorOS, OxygenOS, Realme UI)
 */
object HardBlocklist {

    val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    /** Exact package names that can soft-brick, break telephony/auth, or destroy launcher recovery. */
    val EXACT_BLOCKED: Set<String> = setOf(
        // Core AOSP & Android Runtime
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.providers.settings",
        "com.android.providers.media",
        "com.android.providers.media.module",
        "com.android.providers.telephony",
        "com.android.providers.contacts",
        "com.android.phone",
        "com.android.networkstack",
        "com.android.networkstack.tethering",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.android.certinstaller",
        "com.google.android.modulemetadata",
        "com.android.modulemetadata",
        "com.google.android.wifi.resources",
        "com.android.wifi.resources",
        "com.android.keychain",
        "com.android.server.telecom",
        "com.android.shell",
        "com.android.externalstorage",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.android.bluetooth",
        "com.android.se",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        "com.nothinglauncher",

        // Xiaomi / Redmi / POCO (MIUI & HyperOS) — documented recovery bootloop triggers
        "com.miui.securitycenter",
        "com.miui.securityadd",
        "com.miui.guardprovider",
        "com.lbe.security.miui",
        "com.xiaomi.finddevice",
        "com.miui.powerkeeper",
        "com.android.updater",
        "com.miui.packageinstaller",
        "com.xiaomi.account",
        "com.xiaomi.xmsf",
        "com.xiaomi.xmsfkeeper",
        "com.xiaomi.market",
        "com.miui.cloudservice",
        "com.miui.cloudbackup",
        "com.miui.cloudsync",
        "com.xiaomi.micloud.sdk",

        // Samsung (One UI) — DeX / Device Care / Find My Mobile bootloop risks
        "com.samsung.android.honeyboard",
        "com.samsung.android.lool",
        "com.samsung.android.fmm",
        "com.samsung.android.intellivoiceservice",

        // Vivo / iQOO (Funtouch OS & OriginOS) + Qualcomm SIM/VoLTE/TZ core
        "com.vivo.safecenter",
        "com.vivo.permissionmanager",
        "com.vivo.daemonService",
        "com.vivo.abe",
        "com.vivo.globalanimation",
        "com.bbk.SuperPowerSave",
        "com.qualcomm.qti.uim",
        "com.qualcomm.qti.uimGbaApp",
        "com.qualcomm.qti.remoteSimlockAuth",
        "com.qualcomm.qti.qms.service.trustzoneaccess",

        // Oppo / OnePlus / Realme (ColorOS, OxygenOS, Realme UI)
        "com.oplus.appplatform", // Known ColorOS 15 bootloop trigger
        "com.coloros.bootreg",
        "com.oplus.bootreg",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.oplus.battery",
        "com.oplus.athena",
        "com.oplus.exsystemservice",
        "com.oplus.weather.service", // Reported Realme UI bootloop trigger
    )

    /** Family prefixes always hard-blocked for safety. */
    val PREFIX_BLOCKED: Set<String> = setOf(
        "com.android.providers.",
        "com.android.networkstack.",
        "com.samsung.android.knox.",
        "com.sec.enterprise.knox.",
        "com.samsung.android.providers.",
        "com.samsung.android.app.settings.",
    )

    /** OEM home launchers blocked when sole fallback or Recents provider. */
    val OEM_LAUNCHERS: Set<String> = setOf(
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.bbk.launcher2",
        "com.oplus.launcher",
        "com.oppo.launcher",
        "com.realme.launcher",
        "com.google.android.apps.nexuslauncher",
        "com.huawei.android.launcher",
        "com.motorola.launcher3",
        "com.nothing.launcher",
        "com.transsion.hilauncher",
        "com.sonyericsson.home",
        "com.android.launcher",
    )

    data class DynamicProtectedState(
        val selfPackage: String = "com.nothinglauncher",
        val defaultSms: String? = null,
        val defaultDialer: String? = null,
        val defaultIme: String? = null,
        val activeWebView: String? = null,
        val emergencyPackage: String? = null,
        val activeRecentsProvider: String? = null,
        val installedLaunchers: Set<String> = emptySet(),
    )

    /** Returns `null` if safe to evaluate against Layer 2, or a plain-English block reason if forbidden. */
    fun blockReason(packageName: String, state: DynamicProtectedState = DynamicProtectedState()): String? {
        if (!PACKAGE_REGEX.matches(packageName)) {
            return "Invalid package identifier."
        }
        if (packageName == state.selfPackage || packageName == "com.nothinglauncher") {
            return "Cannot disable Not a Thing Launcher itself."
        }
        if (packageName in EXACT_BLOCKED) {
            return "Critical system / OEM bootloop-protected package (Layer 1 immutable denylist)."
        }
        if (PREFIX_BLOCKED.any { packageName.startsWith(it) }) {
            return "Protected system/OEM framework family (Layer 1 immutable denylist)."
        }
        if (packageName == state.defaultSms) return "Active default SMS app."
        if (packageName == state.defaultDialer) return "Active default Phone/Dialer app."
        if (packageName == state.defaultIme) return "Active keyboard (IME) — disabling locks text input."
        if (packageName == state.activeWebView) return "Sole active WebView provider."
        if (packageName == state.emergencyPackage) return "System Emergency / safety component."
        if (packageName == state.activeRecentsProvider) {
            return "Active Quickstep/Recents provider — disabling breaks gesture navigation."
        }
        if (packageName in OEM_LAUNCHERS &&
            (state.installedLaunchers.size <= 2 || state.activeRecentsProvider == null)
        ) {
            return "OEM Recents/Home fallback launcher — kept protected to prevent bootloop."
        }
        return null
    }

    fun isBlocked(packageName: String, state: DynamicProtectedState = DynamicProtectedState()): Boolean =
        blockReason(packageName, state) != null
}

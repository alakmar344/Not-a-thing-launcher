package com.nothinglauncher.feature.debloat

import android.content.Context

/**
 * Host bridge decoupling `:feature:debloat` from `:app`'s `NothingPrefs` / `NothingLauncher`.
 * Registered once during `NothingApplication.onCreate()`.
 */
object DeclutterBridge {

    interface Host {
        fun hiddenPackages(context: Context): Set<String>
        fun setPackageHidden(context: Context, packageName: String, hidden: Boolean)
        fun setPackagesHidden(context: Context, packageNames: Collection<String>, hidden: Boolean)
        fun openDeepDebloat(context: Context)
    }

    @Volatile private var host: Host? = null

    fun register(provider: Host) {
        host = provider
    }

    fun hiddenPackages(context: Context): Set<String> =
        host?.hiddenPackages(context).orEmpty()

    fun setPackageHidden(context: Context, packageName: String, hidden: Boolean) {
        host?.setPackageHidden(context, packageName, hidden)
    }

    fun setPackagesHidden(context: Context, packageNames: Collection<String>, hidden: Boolean) {
        host?.setPackagesHidden(context, packageNames, hidden)
    }

    fun openDeepDebloat(context: Context) {
        host?.openDeepDebloat(context)
    }
}

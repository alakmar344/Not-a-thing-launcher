package com.nothinglauncher.drawer

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.core.view.isVisible
import com.nothinglauncher.Intents
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.security.DeviceAuthGate
import java.lang.ref.WeakReference

/**
 * Biometric / device-credential protected Hidden Apps Vault (works across Android 8-17).
 * Fails closed whenever the device has a secure lock screen configured and authentication
 * cannot be verified.
 */
object HiddenVaultSheet {

    private var currentDialog: android.app.Dialog? = null

    fun dismissActive() {
        try {
            if (currentDialog?.isShowing == true) currentDialog?.dismiss()
        } catch (_: Throwable) {
        }
        currentDialog = null
    }

    internal enum class AuthPath {
        ALLOW_DIRECT,
        REQUIRE_BIOMETRIC_OR_CREDENTIAL,
        REQUIRE_CREDENTIAL_FALLBACK
    }

    @VisibleForTesting
    internal fun determineAuthPath(
        hiddenCount: Int,
        isDeviceSecure: Boolean,
        sdkInt: Int
    ): AuthPath = when (DeviceAuthGate.determineAuthPath(hiddenCount, isDeviceSecure, sdkInt)) {
        DeviceAuthGate.AuthPath.DIRECT -> AuthPath.ALLOW_DIRECT
        DeviceAuthGate.AuthPath.BIOMETRIC_PROMPT -> AuthPath.REQUIRE_BIOMETRIC_OR_CREDENTIAL
        DeviceAuthGate.AuthPath.CREDENTIAL_ACTIVITY -> AuthPath.REQUIRE_CREDENTIAL_FALLBACK
    }

    fun openWithAuth(context: Context, onHiddenChanged: () -> Unit) {
        val prefs = NothingPrefs.get(context)
        val km = context.getSystemService(KeyguardManager::class.java)
        val isSecure = km?.isDeviceSecure == true
        val activity = findActivity(context)
        when (determineAuthPath(prefs.hiddenPackages.size, isSecure, Build.VERSION.SDK_INT)) {
            AuthPath.ALLOW_DIRECT -> {
                showVaultDialog(activity ?: context, onHiddenChanged)
            }
            AuthPath.REQUIRE_BIOMETRIC_OR_CREDENTIAL,
            AuthPath.REQUIRE_CREDENTIAL_FALLBACK -> {
                val targetContext = activity ?: context
                val ref = WeakReference(targetContext)
                com.nothinglauncher.security.DeviceAuthGate.authenticate(
                    context = targetContext,
                    title = targetContext.getString(R.string.vault_auth_title),
                    subtitle = targetContext.getString(R.string.vault_auth_sub),
                    onSuccess = {
                        val host = ref.get() ?: return@authenticate
                        val hostActivity = findActivity(host)
                        if (hostActivity == null || (!hostActivity.isFinishing && !hostActivity.isDestroyed)) {
                            showVaultDialog(hostActivity ?: host, onHiddenChanged)
                        }
                    }
                )
            }
        }
    }

    private tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

    @VisibleForTesting
    internal fun showVaultDialog(context: Context, onHiddenChanged: () -> Unit) {
        dismissActive()
        val prefs = NothingPrefs.get(context)
        val root = LayoutInflater.from(context).inflate(R.layout.sheet_vault, null)
        val dialog = Sheets.create(context, root).also {
            com.nothinglauncher.security.DeviceAuthGate.applySecureWindow(it)
        }
        currentDialog = dialog
        val list = root.findViewById<LinearLayout>(R.id.vaultList)
        val scroll = root.findViewById<View>(R.id.vaultScroll)
        val empty = root.findViewById<View>(R.id.vaultEmpty)
        val count = root.findViewById<TextView>(R.id.vaultCount)
        val mascot = root.findViewById<MascotView?>(R.id.vaultMascot)
        mascot?.let { m ->
            PipInteractions.register(m, PipInteractions.Scope.VAULT)
            m.onMascotTap = { m.reactBeaconFlare() }
        }
        (scroll as? androidx.core.widget.NestedScrollView)?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if (dy != 0) PipInteractions.notifyScroll(PipInteractions.Scope.VAULT, 0f, dy.toFloat())
        }
        dialog.setOnDismissListener {
            if (currentDialog === dialog) currentDialog = null
            mascot?.let { PipInteractions.unregister(it) }
        }
        val d = context.resources.displayMetrics.density

        fun populate() {
            list.removeAllViews()
            val hidden = prefs.hiddenPackages.sorted()
            mascot?.let { m ->
                val show = prefs.showMascot
                m.isVisible = show
                if (show) {
                    m.syncFromPrefs(context)
                    m.mood = if (hidden.isEmpty()) MascotView.Mood.CURIOUS else MascotView.Mood.GUARDIAN
                }
            }
            count.text = context.getString(R.string.nt_vault_count_fmt, hidden.size)
            empty.isVisible = hidden.isEmpty()
            scroll?.layoutParams = scroll?.layoutParams?.apply {
                height = if (hidden.size > 5) (340 * d).toInt()
                else android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            }
            if (hidden.isEmpty()) return

            val card = SettingsUi.card(list)
            val rowsByPkg = LinkedHashMap<String, TextView>(hidden.size)
            for (pkg in hidden) {
                val initialLabel = pkg.substringAfterLast('.').ifBlank { pkg }
                val rowBinding = SettingsUi.actionRow(
                    card,
                    initialLabel,
                    context.getString(R.string.vault_tap_actions),
                    trailingIcon = R.drawable.ic_play
                ) {
                    Tactile.tick(card)
                    dialog.dismiss()
                    Intents.openApp(context, pkg)
                }
                rowsByPkg[pkg] = rowBinding.rowTitle
                rowBinding.root.setOnLongClickListener {
                    Tactile.confirm(it)
                    prefs.hiddenPackages = prefs.hiddenPackages - pkg
                    onHiddenChanged()
                    populate()
                    true
                }
                // Explicit 1-tap unhide chip alongside launch so users don't have to discover long-press.
                val unhideChip = TextView(context).apply {
                    text = context.getString(R.string.vault_unhide)
                    textSize = 11f
                    gravity = android.view.Gravity.CENTER
                    minHeight = (44 * d).toInt()
                    setTextColor(context.getColor(R.color.text_primary))
                    setBackgroundResource(R.drawable.bg_pill_outline)
                    setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                    isClickable = true
                    isFocusable = true
                    Tactile.press(this, 0.95f)
                    setOnClickListener {
                        Tactile.confirm(it)
                        prefs.hiddenPackages = prefs.hiddenPackages - pkg
                        onHiddenChanged()
                        mascot?.reactNod()
                        populate()
                    }
                }
                val trailingParent = rowBinding.rowTrailing.parent as? android.view.ViewGroup
                val idx = trailingParent?.indexOfChild(rowBinding.rowTrailing) ?: -1
                if (trailingParent != null && idx >= 0) {
                    trailingParent.addView(
                        unhideChip,
                        idx,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = (8 * d).toInt() }
                    )
                }
            }

            val appCtx = context.applicationContext ?: context
            val dialogRef = WeakReference(dialog)
            val labelsSnapshot = prefs.customAppLabels
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val la = appCtx.getSystemService(LauncherApps::class.java)
                val resolvedLabels = HashMap<String, String>(hidden.size)
                for (pkg in hidden) {
                    val activityInfo = try {
                        la?.getActivityList(pkg, Process.myUserHandle())?.firstOrNull()
                    } catch (_: Throwable) {
                        null
                    }
                    val compKey = activityInfo?.componentName?.flattenToString()
                    resolvedLabels[pkg] = (compKey?.let { labelsSnapshot[it] })
                        ?: activityInfo?.label?.toString()
                        ?: try {
                            appCtx.packageManager.getApplicationLabel(
                                appCtx.packageManager.getApplicationInfo(pkg, 0)
                            ).toString()
                        } catch (_: Throwable) {
                            pkg
                        }
                }
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    val dlg = dialogRef.get() ?: return@execute
                    if (!dlg.isShowing) return@execute
                    resolvedLabels.forEach { (pkg, label) ->
                        rowsByPkg[pkg]?.text = label
                    }
                }
            }
        }

        populate()
        Sheets.showSafely(context, dialog)
    }
}

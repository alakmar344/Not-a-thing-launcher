package com.nothinglauncher.security

import android.app.Activity
import android.app.Dialog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Base64
import android.view.WindowManager
import android.widget.Toast
import com.nothinglauncher.R
import com.nothinglauncher.drawer.VaultAuthActivity
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared fail-closed device/biometric authentication gate and single-use session
 * token authority for sensitive surfaces (Hidden Vault, Data Export, Data Import).
 */
object DeviceAuthGate {

    enum class AuthPath {
        DIRECT,
        BIOMETRIC_PROMPT,
        CREDENTIAL_ACTIVITY
    }

    /** Implemented by grant payloads holding sensitive memory (e.g. passphrases) cleared on expiry. */
    interface DisposablePayload {
        fun dispose()
    }

    private data class PendingAuth(
        val onSuccess: () -> Unit,
        val onFailure: (() -> Unit)?,
        val expiresAtMs: Long
    )

    private data class ActionGrant(
        val operation: String,
        val payload: Any?,
        val expiresAtMs: Long
    )

    private const val PENDING_AUTH_TTL_MS = 180_000L
    private const val ACTION_GRANT_TTL_MS = 120_000L
    private const val MAX_TRACKED_TOKENS = 32

    private val random = SecureRandom()
    private val pendingAuths = ConcurrentHashMap<String, PendingAuth>()
    private val actionGrants = ConcurrentHashMap<String, ActionGrant>()

    /**
     * Pure decision helper mapping lock state + SDK level to the authentication path.
     */
    @JvmStatic
    fun determineAuthPath(
        itemCount: Int,
        isDeviceSecure: Boolean,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): AuthPath {
        if (itemCount <= 0 || !isDeviceSecure) return AuthPath.DIRECT
        return if (sdkInt >= Build.VERSION_CODES.Q) {
            AuthPath.BIOMETRIC_PROMPT
        } else {
            AuthPath.CREDENTIAL_ACTIVITY
        }
    }

    /** Returns whether the device currently has a PIN, pattern, password, or biometric lock. */
    fun isDeviceSecure(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isDeviceSecure == true
    }

    /** Prevents screenshots, recents thumbnails, and obscured-touch tapjacking on sensitive windows. */
    fun applySecureWindow(activity: Activity?) {
        activity?.window?.apply {
            addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            decorView.filterTouchesWhenObscured = true
        }
    }

    /** Prevents screenshots and obscured-touch tapjacking on sensitive dialogs / sheets. */
    fun applySecureWindow(dialog: Dialog?) {
        dialog?.window?.apply {
            addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            decorView.filterTouchesWhenObscured = true
        }
    }

    /**
     * Authenticates the user with BiometricPrompt (API 29+) or confirm-device-credential
     * (API 26-28, plus fallback on OEM biometric errors).
     * Returns a [CancellationSignal] when BiometricPrompt is active so callers can cancel on teardown.
     */
    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (() -> Unit)? = null,
        onUnsecured: (() -> Unit)? = onSuccess
    ): CancellationSignal? {
        if (!isDeviceSecure(context)) {
            onUnsecured?.invoke()
            return null
        }
        val path = determineAuthPath(itemCount = 1, isDeviceSecure = true)
        return when (path) {
            AuthPath.DIRECT -> {
                onUnsecured?.invoke()
                null
            }
            AuthPath.BIOMETRIC_PROMPT -> tryBiometricAuth(context, title, subtitle, onSuccess, onFailure)
            AuthPath.CREDENTIAL_ACTIVITY -> {
                launchCredentialFallback(context, title, subtitle, onSuccess, onFailure)
                null
            }
        }
    }

    /** Mints a single-use, short-lived, cryptographically random authorization token. */
    fun mintActionGrant(operation: String, payload: Any? = null): String {
        purgeExpiredGrants()
        if (actionGrants.size >= MAX_TRACKED_TOKENS) {
            val oldest = actionGrants.entries.minByOrNull { it.value.expiresAtMs }
            if (oldest != null && actionGrants.remove(oldest.key, oldest.value)) {
                (oldest.value.payload as? DisposablePayload)?.dispose()
            }
        }
        val token = generateToken()
        actionGrants[token] = ActionGrant(
            operation = operation,
            payload = payload,
            expiresAtMs = nowMs() + ACTION_GRANT_TTL_MS
        )
        return token
    }

    /** Atomically consumes and validates a single-use authorization token for [expectedOperation]. */
    fun consumeActionGrant(token: String?, expectedOperation: String): Pair<Boolean, Any?> {
        purgeExpiredGrants()
        if (token.isNullOrBlank()) return false to null
        val grant = actionGrants.remove(token) ?: return false to null
        if (grant.operation != expectedOperation || nowMs() > grant.expiresAtMs) {
            (grant.payload as? DisposablePayload)?.dispose()
            return false to null
        }
        return true to grant.payload
    }

    /** Discards an unused grant (for example when a file picker is canceled). */
    fun revokeActionGrant(token: String?): Any? {
        if (token.isNullOrBlank()) return null
        val payload = actionGrants.remove(token)?.payload
        (payload as? DisposablePayload)?.dispose()
        return payload
    }

    private fun tryBiometricAuth(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (() -> Unit)?
    ): CancellationSignal? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            launchCredentialFallback(context, title, subtitle, onSuccess, onFailure)
            return null
        }
        val appCtx = context.applicationContext ?: context
        val signal = CancellationSignal()
        try {
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
                builder.setAllowedAuthenticators(authenticators)
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }

            val prompt = builder.build()
            prompt.authenticate(
                signal,
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult?
                    ) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        when (errorCode) {
                            BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS,
                            BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT,
                            BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE,
                            BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL,
                            BiometricPrompt.BIOMETRIC_ERROR_UNABLE_TO_PROCESS -> {
                                // Fall back cleanly to ConfirmDeviceCredential on OEM quirks
                                launchCredentialFallback(context, title, subtitle, onSuccess, onFailure)
                            }
                            BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,
                            BiometricPrompt.BIOMETRIC_ERROR_CANCELED -> {
                                onFailure?.invoke()
                            }
                            else -> {
                                val msg = errString?.takeIf { it.isNotBlank() }
                                    ?: appCtx.getString(R.string.vault_auth_required)
                                Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                                onFailure?.invoke()
                            }
                        }
                    }
                }
            )
            return signal
        } catch (_: Exception) {
            launchCredentialFallback(context, title, subtitle, onSuccess, onFailure)
            return null
        }
    }

    internal fun launchCredentialFallback(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: (() -> Unit)? = null
    ) {
        purgeExpiredPendingAuths()
        if (pendingAuths.size >= MAX_TRACKED_TOKENS) {
            val oldest = pendingAuths.entries.minByOrNull { it.value.expiresAtMs }
            if (oldest != null) pendingAuths.remove(oldest.key, oldest.value)
        }
        val token = generateToken()
        pendingAuths[token] = PendingAuth(
            onSuccess = onSuccess,
            onFailure = onFailure,
            expiresAtMs = nowMs() + PENDING_AUTH_TTL_MS
        )
        val intent = Intent(context, VaultAuthActivity::class.java).apply {
            putExtra(VaultAuthActivity.EXTRA_TOKEN, token)
            putExtra(VaultAuthActivity.EXTRA_TITLE, title)
            putExtra(VaultAuthActivity.EXTRA_SUBTITLE, subtitle)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            pendingAuths.remove(token)?.onFailure?.invoke()
            Toast.makeText(context.applicationContext ?: context, R.string.vault_auth_required, Toast.LENGTH_SHORT).show()
        }
    }

    /** Invoked by [VaultAuthActivity] when device credential verification succeeds. */
    internal fun completeAuthToken(token: String): Boolean {
        purgeExpiredPendingAuths()
        val pending = pendingAuths.remove(token) ?: return false
        return if (nowMs() <= pending.expiresAtMs) {
            pending.onSuccess.invoke()
            true
        } else {
            pending.onFailure?.invoke()
            false
        }
    }

    /** Invoked by [VaultAuthActivity] when authentication is canceled or fails. */
    internal fun cancelAuthToken(token: String) {
        purgeExpiredPendingAuths()
        pendingAuths.remove(token)?.onFailure?.invoke()
    }

    private fun purgeExpiredPendingAuths() {
        val now = nowMs()
        pendingAuths.entries.removeIf { it.value.expiresAtMs < now }
    }

    private fun purgeExpiredGrants() {
        val now = nowMs()
        val it = actionGrants.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (entry.value.expiresAtMs < now) {
                it.remove()
                (entry.value.payload as? DisposablePayload)?.dispose()
            }
        }
    }

    private fun generateToken(): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    private fun nowMs(): Long = SystemClock.elapsedRealtime()
}

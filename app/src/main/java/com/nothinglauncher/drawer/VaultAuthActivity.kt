package com.nothinglauncher.drawer

import android.app.KeyguardManager
import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.nothinglauncher.R
import com.nothinglauncher.security.DeviceAuthGate

/**
 * Translucent `FragmentActivity` hosting `androidx.biometric.BiometricPrompt` for non-`FragmentActivity`
 * callers (such as AOSP Launcher3's `NothingLauncher`) and fallback credential prompts.
 * Fails closed unless authentication explicitly succeeds.
 */
class VaultAuthActivity : FragmentActivity() {

    private var token: String = ""
    private var completed = false
    private var launchedAuth = false
    private var biometricPrompt: BiometricPrompt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceAuthGate.applySecureWindow(this)
        token = intent.getStringExtra(EXTRA_TOKEN).orEmpty()
        if (token.isEmpty()) {
            finish()
            return
        }
        if (savedInstanceState != null) {
            launchedAuth = savedInstanceState.getBoolean(STATE_LAUNCHED, false)
            completed = savedInstanceState.getBoolean(STATE_COMPLETED, false)
            if (completed) {
                finish()
                return
            }
        }
        val km = getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isDeviceSecure) {
            failClosed()
            return
        }
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: getString(R.string.vault_auth_title)
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)?.takeIf { it.isNotBlank() }
            ?: getString(R.string.vault_auth_sub)

        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    completed = true
                    if (!DeviceAuthGate.completeAuthToken(token)) {
                        Toast.makeText(this@VaultAuthActivity, R.string.vault_auth_required, Toast.LENGTH_SHORT).show()
                    }
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        val msg = errString.takeIf { it.isNotBlank() } ?: getString(R.string.vault_auth_required)
                        Toast.makeText(this@VaultAuthActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                    failClosed(silent = true)
                }
            }
        )
        biometricPrompt = prompt
        // If rotated while the system prompt was active, BiometricPrompt reattaches the callback
        // automatically once reconstructed above without launching a duplicate prompt.
        if (launchedAuth) return
        try {
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(authenticators)
                .build()
            launchedAuth = true
            prompt.authenticate(info)
        } catch (_: Throwable) {
            launchedAuth = false
            failClosed()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LAUNCHED, launchedAuth)
        outState.putBoolean(STATE_COMPLETED, completed)
    }

    override fun onDestroy() {
        if (isFinishing) {
            biometricPrompt?.cancelAuthentication()
            if (!completed && token.isNotEmpty()) {
                DeviceAuthGate.cancelAuthToken(token)
            }
        }
        super.onDestroy()
    }

    private fun failClosed(silent: Boolean = false) {
        if (completed) return
        completed = true
        DeviceAuthGate.cancelAuthToken(token)
        if (!silent) Toast.makeText(this, R.string.vault_auth_required, Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        const val EXTRA_TOKEN = "vault_auth_token"
        const val EXTRA_TITLE = "vault_auth_title"
        const val EXTRA_SUBTITLE = "vault_auth_subtitle"
        private const val STATE_LAUNCHED = "state_launched"
        private const val STATE_COMPLETED = "state_completed"
    }
}

package com.nothinglauncher.security

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Authenticated encryption (PBKDF2WithHmacSHA256 + AES-256-GCM) for protecting
 * Hidden Vault data in exported launcher backups.
 *
 * Pure JVM + javax.crypto implementation with zero external library footprint.
 */
object BackupCrypto {

    const val FORMAT_VERSION = 1
    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val KDF_ITERATIONS = 210_000
    const val MIN_PASSPHRASE_LEN = 6

    private const val MIN_ITERATIONS = 50_000
    private const val MAX_ITERATIONS = 500_000
    private const val SALT_BYTES = 16
    private const val MAX_SALT_BYTES = 32
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val MAX_CIPHERTEXT_BYTES = 64 * 1024
    private const val PACKAGE_MAX_LEN = 180
    private const val MAX_B64_SALT_LEN = ((MAX_SALT_BYTES + 2) / 3) * 4
    private const val MAX_B64_IV_LEN = ((IV_BYTES + 2) / 3) * 4
    private const val MAX_B64_CT_LEN = ((MAX_CIPHERTEXT_BYTES + 2) / 3) * 4

    private val AAD = "not-a-thing-vault-v1".toByteArray(Charsets.UTF_8)
    private val PACKAGE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val STRICT_B64_REGEX = Regex("^[A-Za-z0-9+/]*={0,2}$")
    private val random = SecureRandom()

    data class VaultPayload(
        val hiddenPackages: Set<String>,
        val hiddenLabels: Map<String, String>,
        val hiddenIcons: Map<String, String> = emptyMap()
    )

    /** Encrypts [payload] with [passphrase] into an authenticated AES-GCM envelope JSON object. */
    fun encryptVault(payload: VaultPayload, passphrase: CharArray): JSONObject {
        require(passphrase.size >= MIN_PASSPHRASE_LEN) {
            "Passphrase must be at least $MIN_PASSPHRASE_LEN characters"
        }
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val keyBytes = deriveKey(passphrase, salt, KDF_ITERATIONS)
        var plaintextJson: ByteArray? = null
        try {
            plaintextJson = JSONObject().apply {
                put("hiddenPackages", JSONArray(payload.hiddenPackages.sorted().take(500)))
                val labelsObj = JSONObject()
                var labelCount = 0
                for ((key, label) in payload.hiddenLabels) {
                    if (labelCount >= 500) break
                    val pkg = key.substringBefore('/')
                    if (key.length <= 256 && pkg in payload.hiddenPackages && label.isNotBlank()) {
                        labelsObj.put(key, label.take(64))
                        labelCount++
                    }
                }
                put("hiddenLabels", labelsObj)
                if (payload.hiddenIcons.isNotEmpty()) {
                    val iconsObj = JSONObject()
                    var iconCount = 0
                    for ((key, spec) in payload.hiddenIcons) {
                        if (iconCount >= 500) break
                        val pkg = key.substringBefore('/')
                        if (key.length <= 256 && pkg in payload.hiddenPackages && spec.contains('|')) {
                            iconsObj.put(key, spec.take(180))
                            iconCount++
                        }
                    }
                    put("hiddenIcons", iconsObj)
                }
            }.toString().toByteArray(Charsets.UTF_8)

            require(plaintextJson.size + (GCM_TAG_BITS / 8) <= MAX_CIPHERTEXT_BYTES) {
                "Vault payload exceeds maximum backup size"
            }

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(AAD)
            val ciphertext = cipher.doFinal(plaintextJson)

            return JSONObject().apply {
                put("v", FORMAT_VERSION)
                put("kdf", KDF_ALGORITHM)
                put("iter", KDF_ITERATIONS)
                put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ct", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            }
        } finally {
            plaintextJson?.let { Arrays.fill(it, 0.toByte()) }
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    /**
     * Decrypts and authenticates an `"encryptedVault"` JSON envelope.
     * Returns `null` if the passphrase is incorrect or the envelope/tag is malformed or tampered.
     */
    fun decryptVault(envelope: JSONObject, passphrase: CharArray): VaultPayload? {
        if (passphrase.isEmpty()) return null
        val version = envelope.opt("v") as? Int ?: return null
        if (version != FORMAT_VERSION) return null
        val kdf = envelope.opt("kdf") as? String ?: return null
        if (kdf != KDF_ALGORITHM) return null
        val iterations = envelope.opt("iter") as? Int ?: return null
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null

        val salt = decodeStrictBase64(envelope.opt("salt") as? String, MAX_B64_SALT_LEN) ?: return null
        val iv = decodeStrictBase64(envelope.opt("iv") as? String, MAX_B64_IV_LEN) ?: return null
        val ciphertext = decodeStrictBase64(envelope.opt("ct") as? String, MAX_B64_CT_LEN) ?: return null
        if (salt.size !in SALT_BYTES..MAX_SALT_BYTES) return null
        if (iv.size != IV_BYTES) return null
        if (ciphertext.size !in 16..MAX_CIPHERTEXT_BYTES) return null

        var keyBytes: ByteArray? = null
        var plainBytes: ByteArray? = null
        return try {
            val derived = deriveKey(passphrase, salt, iterations).also { keyBytes = it }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derived, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(AAD)
            val decrypted = cipher.doFinal(ciphertext).also { plainBytes = it }
            val root = JSONObject(String(decrypted, Charsets.UTF_8))
            val pkgs = linkedSetOf<String>()
            root.optJSONArray("hiddenPackages")?.let { arr ->
                val cap = arr.length().coerceAtMost(500)
                for (i in 0 until cap) {
                    val pkg = (arr.opt(i) as? String)?.trim().orEmpty()
                    if (pkg.length <= PACKAGE_MAX_LEN && PACKAGE_REGEX.matches(pkg)) {
                        pkgs.add(pkg)
                    }
                }
            }
            val labels = linkedMapOf<String, String>()
            root.optJSONObject("hiddenLabels")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext() && labels.size < 500) {
                    val key = keys.next()
                    val pkg = key.substringBefore('/')
                    if (key.length <= 256 && pkg in pkgs) {
                        val lbl = (obj.opt(key) as? String)?.trim()?.take(64).orEmpty()
                        if (lbl.isNotEmpty()) labels[key] = lbl
                    }
                }
            }
            val icons = linkedMapOf<String, String>()
            root.optJSONObject("hiddenIcons")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext() && icons.size < 500) {
                    val key = keys.next()
                    val pkg = key.substringBefore('/')
                    if (key.length <= 256 && pkg in pkgs) {
                        val spec = (obj.opt(key) as? String)?.trim()?.take(180).orEmpty()
                        if (spec.contains('|')) icons[key] = spec
                    }
                }
            }
            VaultPayload(hiddenPackages = pkgs, hiddenLabels = labels, hiddenIcons = icons)
        } catch (_: Throwable) {
            null
        } finally {
            plainBytes?.let { Arrays.fill(it, 0.toByte()) }
            keyBytes?.let { Arrays.fill(it, 0.toByte()) }
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun decodeStrictBase64(raw: String?, maxEncodedLen: Int): ByteArray? {
        if (raw.isNullOrEmpty() || raw.length > maxEncodedLen) return null
        if (raw.length % 4 != 0 || !STRICT_B64_REGEX.matches(raw)) return null
        return try {
            Base64.decode(raw, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

package com.elixryx.domex.data.security

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private const val PREFS_NAME = "domex_security_prefs"
private const val KEY_PIN_HASH = "pin_pbkdf2_hash"
private const val KEY_PIN_SALT = "pin_pbkdf2_salt"
private const val KEY_LOCAL_FINGERPRINT_ENABLED = "local_fingerprint_enabled"
private const val KEY_LAST_BACKGROUND_MS = "last_bg_ms"
private const val KEYSTORE_ALIAS = "domex_vault_master_key"
private const val PBKDF2_ITERATIONS = 120_000
private const val SALT_BYTES = 16
private const val GCM_IV_BYTES = 12
private const val GCM_TAG_BITS = 128

enum class BiometricStatus {
    READY,
    NOT_ENROLLED,
    UNAVAILABLE,
}

class SecurityVaultManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val random = SecureRandom()

    fun hasAppPinSet(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setAppPasscode(passcode: String) {
        require(passcode.length >= 4) { "Passcode must be at least 4 characters." }
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val hash = deriveKey(passcode, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    fun clearAppPasscode() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .apply()
    }

    fun verifyAppPasscode(passcode: String): Boolean {
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(expectedB64, Base64.NO_WRAP)
        val actual = deriveKey(passcode, salt)
        return constantTimeEquals(expected, actual)
    }

    fun isLocalFingerprintEnabled(): Boolean =
        prefs.getBoolean(KEY_LOCAL_FINGERPRINT_ENABLED, false)

    fun setLocalFingerprintEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_FINGERPRINT_ENABLED, enabled).apply()
    }

    fun hasAnyAppLockSet(): Boolean = hasAppPinSet() || (isLocalFingerprintEnabled() && isBiometricAvailable())

    fun markBackgrounded(timestampMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_BACKGROUND_MS, timestampMs).apply()
    }

    fun shouldAutoLock(timeoutMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!hasAnyAppLockSet() || timeoutMs == Long.MAX_VALUE) return false
        val lastBg = prefs.getLong(KEY_LAST_BACKGROUND_MS, 0L)
        if (lastBg == 0L) return false
        return (nowMs - lastBg) >= timeoutMs
    }

    fun hasFingerprintHardware(): Boolean {
        val pm = appContext.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                pm.hasSystemFeature(PackageManager.FEATURE_FACE))
    }

    fun getBiometricStatus(): BiometricStatus {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                val bm = appContext.getSystemService(BiometricManager::class.java) ?: return BiometricStatus.UNAVAILABLE
                val result = bm.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK,
                )
                when (result) {
                    BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.READY
                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
                    else -> if (hasFingerprintHardware()) BiometricStatus.NOT_ENROLLED else BiometricStatus.UNAVAILABLE
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                val bm = appContext.getSystemService(BiometricManager::class.java) ?: return BiometricStatus.UNAVAILABLE
                @Suppress("DEPRECATION")
                when (bm.canAuthenticate()) {
                    BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.READY
                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
                    else -> BiometricStatus.UNAVAILABLE
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                if (hasFingerprintHardware()) BiometricStatus.READY else BiometricStatus.UNAVAILABLE
            }
            else -> BiometricStatus.UNAVAILABLE
        }
    }

    fun isBiometricAvailable(): Boolean = getBiometricStatus() == BiometricStatus.READY

    fun showBiometricPrompt(
        activity: android.app.Activity,
        title: String = "Unlock DomeX",
        subtitle: String = "Verify with your device fingerprint (stored locally)",
        negativeButtonLabel: String = if (hasAppPinSet()) "Use PIN" else "Cancel",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Fingerprint unlock requires Android 9 or newer.")
            return
        }
        try {
            val executor = activity.mainExecutor
            val builder = BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton(negativeButtonLabel, executor) { _, _ ->
                    onError(if (hasAppPinSet()) "Switched to PIN unlock." else "Fingerprint verification cancelled.")
                }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK,
                )
            }
            val prompt = builder.build()
            prompt.authenticate(
                CancellationSignal(),
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onError(errString?.toString() ?: "Fingerprint authentication cancelled.")
                    }

                    override fun onAuthenticationFailed() {
                        onError("Fingerprint not recognized. Try again.")
                    }
                },
            )
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Fingerprint prompt unavailable.")
        }
    }

    // --- AES-256-GCM PASSWORD-BASED FILE ENCRYPTION ---
    suspend fun encryptFileWithPassword(source: File, password: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val plainBytes = source.readBytes()
            val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
            val iv = ByteArray(GCM_IV_BYTES).also { random.nextBytes(it) }
            val keyBytes = deriveKey(password, salt)
            val key = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val encrypted = cipher.doFinal(plainBytes)

            val out = ByteArray(4 + SALT_BYTES + GCM_IV_BYTES + encrypted.size)
            // Magic header: DMX1
            out[0] = 'D'.code.toByte()
            out[1] = 'M'.code.toByte()
            out[2] = 'X'.code.toByte()
            out[3] = '1'.code.toByte()
            System.arraycopy(salt, 0, out, 4, SALT_BYTES)
            System.arraycopy(iv, 0, out, 4 + SALT_BYTES, GCM_IV_BYTES)
            System.arraycopy(encrypted, 0, out, 4 + SALT_BYTES + GCM_IV_BYTES, encrypted.size)
            source.writeBytes(out)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun decryptFileWithPasswordToTemp(source: File, password: String, tempDest: File): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val blob = source.readBytes()
                if (blob.size < 4 + SALT_BYTES + GCM_IV_BYTES + 16) return@withContext false
                if (blob[0] != 'D'.code.toByte() || blob[1] != 'M'.code.toByte() ||
                    blob[2] != 'X'.code.toByte() || blob[3] != '1'.code.toByte()
                ) return@withContext false

                val salt = blob.copyOfRange(4, 4 + SALT_BYTES)
                val iv = blob.copyOfRange(4 + SALT_BYTES, 4 + SALT_BYTES + GCM_IV_BYTES)
                val ciphertext = blob.copyOfRange(4 + SALT_BYTES + GCM_IV_BYTES, blob.size)
                val key = SecretKeySpec(deriveKey(password, salt), "AES")
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plain = cipher.doFinal(ciphertext)
                tempDest.writeBytes(plain)
                true
            } catch (_: Exception) {
                false
            }
        }

    // --- ANDROID KEYSTORE AES-256-GCM FOR VAULT FILES ---
    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    suspend fun encryptForVault(source: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val plain = source.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(plain)
            val out = ByteArray(4 + 1 + iv.size + enc.size)
            out[0] = 'D'.code.toByte()
            out[1] = 'V'.code.toByte()
            out[2] = 'L'.code.toByte()
            out[3] = '1'.code.toByte()
            out[4] = iv.size.toByte()
            System.arraycopy(iv, 0, out, 5, iv.size)
            System.arraycopy(enc, 0, out, 5 + iv.size, enc.size)
            source.writeBytes(out)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun decryptVaultFileToTemp(source: File, tempDest: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val blob = source.readBytes()
            if (blob.size < 6) return@withContext false
            if (blob[0] != 'D'.code.toByte() || blob[1] != 'V'.code.toByte() ||
                blob[2] != 'L'.code.toByte() || blob[3] != '1'.code.toByte()
            ) return@withContext false
            val ivLen = blob[4].toInt() and 0xFF
            val iv = blob.copyOfRange(5, 5 + ivLen)
            val enc = blob.copyOfRange(5 + ivLen, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            tempDest.writeBytes(cipher.doFinal(enc))
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun secureEraseFile(file: File) = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext
        try {
            val size = file.length().coerceAtMost(20_000_000L).toInt()
            if (size > 0) {
                val zeros = ByteArray(size.coerceAtMost(64 * 1024))
                file.outputStream().use { out ->
                    var written = 0
                    while (written < size) {
                        val chunk = (size - written).coerceAtMost(zeros.size)
                        out.write(zeros, 0, chunk)
                        written += chunk
                    }
                    out.flush()
                }
            }
        } catch (_: Exception) {
            // Proceed with unlink
        } finally {
            file.delete()
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}

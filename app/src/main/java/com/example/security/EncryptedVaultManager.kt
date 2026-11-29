package com.example.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class VaultApiKeyType(
    val id: String,
    val label: String,
    val hint: String,
    val prefKey: String
) {
    GROQ("groq", "Groq API Key", "gsk_...", "enc_api_groq"),
    CLAUDE("claude", "Anthropic Claude Key", "sk-ant-...", "enc_api_claude"),
    OPENAI("openai", "OpenAI Codex Key", "sk-...", "enc_api_openai"),
    GEMINI("gemini", "Google Gemini API Key", "AIza...", "enc_api_gemini"),
    CUSTOM("custom", "Custom / Remote API Key", "Bearer token (optional)", "enc_api_custom"),
    GITHUB("github", "GitHub Personal Access Token", "ghp_... or github_pat_...", "enc_github_pat")
}

data class VaultSshEntry(
    val envId: Long,
    val password: String,
    val privateKeyPem: String,
    val passphrase: String
)

data class VaultMetadata(
    val biometricLockEnabled: Boolean = false,
    val lockAppOnLaunch: Boolean = false,
    val savedSshEnvIds: Set<Long> = emptySet(),
    val hasGitHubPat: Boolean = false,
    val configuredApiKeys: Set<VaultApiKeyType> = emptySet()
)

class EncryptedVaultManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getMetadata(): VaultMetadata {
        val rawIds = prefs.getStringSet(KEY_SSH_INDEX, emptySet()).orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        val storedKeys = VaultApiKeyType.entries.filter { prefs.contains(it.prefKey) }.toSet()
        return VaultMetadata(
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false),
            lockAppOnLaunch = prefs.getBoolean(KEY_LOCK_APP_LAUNCH, false),
            savedSshEnvIds = rawIds,
            hasGitHubPat = VaultApiKeyType.GITHUB in storedKeys,
            configuredApiKeys = storedKeys
        )
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
    }

    fun setLockAppOnLaunch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_APP_LAUNCH, enabled).apply()
    }

    fun saveSshEntry(entry: VaultSshEntry): Result<Unit> = runCatching {
        val json = JSONObject().apply {
            put("password", entry.password)
            put("privateKeyPem", entry.privateKeyPem)
            put("passphrase", entry.passphrase)
        }.toString()
        val encrypted = encryptString(json)
        val updatedIds = prefs.getStringSet(KEY_SSH_INDEX, emptySet()).orEmpty().toMutableSet()
        updatedIds.add(entry.envId.toString())
        prefs.edit()
            .putString(sshKeyFor(entry.envId), encrypted)
            .putStringSet(KEY_SSH_INDEX, updatedIds)
            .apply()
    }

    fun readSshEntry(envId: Long): Result<VaultSshEntry?> = runCatching {
        val blob = prefs.getString(sshKeyFor(envId), null) ?: return@runCatching null
        val plain = decryptString(blob)
        val json = JSONObject(plain)
        VaultSshEntry(
            envId = envId,
            password = json.optString("password", ""),
            privateKeyPem = json.optString("privateKeyPem", ""),
            passphrase = json.optString("passphrase", "")
        )
    }

    fun deleteSshEntry(envId: Long) {
        val updatedIds = prefs.getStringSet(KEY_SSH_INDEX, emptySet()).orEmpty().toMutableSet()
        updatedIds.remove(envId.toString())
        prefs.edit()
            .remove(sshKeyFor(envId))
            .putStringSet(KEY_SSH_INDEX, updatedIds)
            .apply()
    }

    fun saveApiKey(type: VaultApiKeyType, value: String): Result<Unit> = runCatching {
        val clean = value.trim()
        if (clean.isEmpty()) {
            prefs.edit().remove(type.prefKey).apply()
        } else {
            val encrypted = encryptString(clean)
            prefs.edit().putString(type.prefKey, encrypted).apply()
        }
    }

    fun readApiKey(type: VaultApiKeyType): Result<String> = runCatching {
        val blob = prefs.getString(type.prefKey, null) ?: return@runCatching ""
        decryptString(blob)
    }

    fun saveGitHubPat(token: String): Result<Unit> = saveApiKey(VaultApiKeyType.GITHUB, token)

    fun readGitHubPat(): Result<String> = readApiKey(VaultApiKeyType.GITHUB)

    fun clearAllVaultSecrets() {
        val ids = prefs.getStringSet(KEY_SSH_INDEX, emptySet()).orEmpty()
        val editor = prefs.edit()
        ids.forEach { editor.remove("${KEY_SSH_PREFIX}$it") }
        editor.remove(KEY_SSH_INDEX)
        VaultApiKeyType.entries.forEach { editor.remove(it.prefKey) }
        editor.apply()
    }

    private fun encryptString(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptString(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, StandardCharsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun sshKeyFor(envId: Long): String = "${KEY_SSH_PREFIX}$envId"

    companion object {
        private const val PREFS_NAME = "codepocket_encrypted_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "codepocket_vault_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_LOCK_APP_LAUNCH = "lock_app_launch"
        private const val KEY_SSH_INDEX = "ssh_env_ids"
        private const val KEY_SSH_PREFIX = "enc_ssh_"
    }
}

object BiometricHelper {

    fun isDeviceAuthAvailable(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
        return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isDeviceAuthAvailable(activity)) {
            onError("No biometric or device PIN enrolled on this device.")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    // System UI keeps dialog open for retry
                }
            }
        )

        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setConfirmationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            builder.setNegativeButtonText("Cancel")
        }

        prompt.authenticate(builder.build())
    }
}

package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class DeltaRegion(val label: String, val baseUrl: String) {
    GLOBAL("Delta Global", "https://api.delta.exchange/"),
    INDIA("Delta India", "https://api.india.delta.exchange/")
}

enum class ConnectionMode {
    DISCONNECTED,
    PUBLIC_FEED,
    AUTHENTICATED_READ_ONLY
}

data class ConnectionState(
    val mode: ConnectionMode = ConnectionMode.DISCONNECTED,
    val region: DeltaRegion = DeltaRegion.GLOBAL,
    val maskedApiKey: String = "",
    val hasStoredCredentials: Boolean = false,
    val setupCompleted: Boolean = false,
    val lastVerifiedEpochMs: Long? = null,
    val statusDetail: String = "Not connected"
)

class CredentialVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _connectionState = MutableStateFlow(loadInitialState())
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private fun loadInitialState(): ConnectionState {
        val regionName = prefs.getString(KEY_REGION, DeltaRegion.GLOBAL.name)
        val region = DeltaRegion.entries.firstOrNull { it.name == regionName } ?: DeltaRegion.GLOBAL
        val modeName = prefs.getString(KEY_MODE, ConnectionMode.DISCONNECTED.name)
        val mode = ConnectionMode.entries.firstOrNull { it.name == modeName } ?: ConnectionMode.DISCONNECTED
        val masked = prefs.getString(KEY_MASKED_API, "").orEmpty()
        val hasCreds = !prefs.getString(KEY_ENC_API_KEY, null).isNullOrBlank() &&
            !prefs.getString(KEY_ENC_API_SECRET, null).isNullOrBlank()
        val setupCompleted = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        val verifiedAt = prefs.getLong(KEY_VERIFIED_AT, 0L).takeIf { it > 0L }
        val detail = prefs.getString(KEY_STATUS_DETAIL, "Not connected").orEmpty()
        return ConnectionState(
            mode = mode,
            region = region,
            maskedApiKey = masked,
            hasStoredCredentials = hasCreds,
            setupCompleted = setupCompleted,
            lastVerifiedEpochMs = verifiedAt,
            statusDetail = detail
        )
    }

    fun saveAuthenticatedConnection(
        apiKey: String,
        apiSecret: String,
        region: DeltaRegion,
        detail: String
    ) {
        val trimmedKey = apiKey.trim()
        val trimmedSecret = apiSecret.trim()
        val masked = maskKey(trimmedKey)
        val encKey = encrypt(trimmedKey)
        val encSecret = encrypt(trimmedSecret)
        val now = System.currentTimeMillis()

        prefs.edit()
            .putString(KEY_ENC_API_KEY, encKey)
            .putString(KEY_ENC_API_SECRET, encSecret)
            .putString(KEY_MASKED_API, masked)
            .putString(KEY_REGION, region.name)
            .putString(KEY_MODE, ConnectionMode.AUTHENTICATED_READ_ONLY.name)
            .putBoolean(KEY_SETUP_COMPLETED, true)
            .putLong(KEY_VERIFIED_AT, now)
            .putString(KEY_STATUS_DETAIL, detail)
            .commit()

        _connectionState.value = ConnectionState(
            mode = ConnectionMode.AUTHENTICATED_READ_ONLY,
            region = region,
            maskedApiKey = masked,
            hasStoredCredentials = true,
            setupCompleted = true,
            lastVerifiedEpochMs = now,
            statusDetail = detail
        )
    }

    fun savePublicFeedConnection(region: DeltaRegion, detail: String) {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_REGION, region.name)
            .putString(KEY_MODE, ConnectionMode.PUBLIC_FEED.name)
            .putBoolean(KEY_SETUP_COMPLETED, true)
            .putLong(KEY_VERIFIED_AT, now)
            .putString(KEY_STATUS_DETAIL, detail)
            .commit()

        val hasCreds = !prefs.getString(KEY_ENC_API_KEY, null).isNullOrBlank()
        val masked = prefs.getString(KEY_MASKED_API, "").orEmpty()
        _connectionState.value = ConnectionState(
            mode = ConnectionMode.PUBLIC_FEED,
            region = region,
            maskedApiKey = masked,
            hasStoredCredentials = hasCreds,
            setupCompleted = true,
            lastVerifiedEpochMs = now,
            statusDetail = detail
        )
    }

    fun markDisconnected(reason: String) {
        prefs.edit()
            .putString(KEY_MODE, ConnectionMode.DISCONNECTED.name)
            .putString(KEY_STATUS_DETAIL, reason)
            .commit()
        _connectionState.value = _connectionState.value.copy(
            mode = ConnectionMode.DISCONNECTED,
            statusDetail = reason
        )
    }

    fun clearCredentials() {
        prefs.edit()
            .remove(KEY_ENC_API_KEY)
            .remove(KEY_ENC_API_SECRET)
            .remove(KEY_MASKED_API)
            .putString(KEY_MODE, ConnectionMode.DISCONNECTED.name)
            .putString(KEY_STATUS_DETAIL, "Credentials cleared — Disconnected")
            .commit()
        _connectionState.value = _connectionState.value.copy(
            mode = ConnectionMode.DISCONNECTED,
            maskedApiKey = "",
            hasStoredCredentials = false,
            lastVerifiedEpochMs = null,
            statusDetail = "Credentials cleared — Disconnected"
        )
    }

    fun getDecryptedCredentials(): Pair<String, String>? {
        val encKey = prefs.getString(KEY_ENC_API_KEY, null) ?: return null
        val encSecret = prefs.getString(KEY_ENC_API_SECRET, null) ?: return null
        val key = decrypt(encKey) ?: return null
        val secret = decrypt(encSecret) ?: return null
        return if (key.isNotBlank() && secret.isNotBlank()) key to secret else null
    }

    private fun maskKey(key: String): String {
        if (key.length <= 6) return "••••••"
        return "${key.take(4)}••••${key.takeLast(4)}"
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return null
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherText = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateAesKey(),
                GCMParameterSpec(128, iv)
            )
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "black_seeker_secure_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "black_seeker_delta_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12

        private const val KEY_ENC_API_KEY = "enc_api_key"
        private const val KEY_ENC_API_SECRET = "enc_api_secret"
        private const val KEY_MASKED_API = "masked_api_key"
        private const val KEY_REGION = "delta_region"
        private const val KEY_MODE = "connection_mode"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_VERIFIED_AT = "verified_at"
        private const val KEY_STATUS_DETAIL = "status_detail"
    }
}

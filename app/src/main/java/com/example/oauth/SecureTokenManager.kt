package com.example.oauth

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encryption abstraction for persistent OAuth token storage.
 * Production uses AndroidKeyStoreTokenCipher (hardware-backed AES-256-GCM when available).
 * JVM/unit tests can inject AesGcmTokenCipher with an ephemeral in-memory key.
 */
interface TokenCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String
}

/**
 * Android Keystore-backed AES-256-GCM cipher. Keys never leave the Keystore.
 * Each encryption uses a fresh 12-byte random IV prefixed to the ciphertext.
 */
class AndroidKeyStoreTokenCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : TokenCipher {

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return VERSION_PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    override fun decrypt(ciphertext: String): String {
        require(ciphertext.startsWith(VERSION_PREFIX)) { "Unsupported encrypted token payload format." }
        val raw = Base64.getDecoder().decode(ciphertext.removePrefix(VERSION_PREFIX))
        require(raw.size > 13) { "Corrupted encrypted token payload." }
        val ivLen = raw[0].toInt() and 0xFF
        require(ivLen in 12..16 && raw.size > 1 + ivLen) { "Invalid GCM IV length." }
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val encrypted = raw.copyOfRange(1 + ivLen, raw.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val decrypted = cipher.doFinal(encrypted)
        return String(decrypted, StandardCharsets.UTF_8)
    }

    companion object {
        const val DEFAULT_KEY_ALIAS = "jarvis_oauth_master_aes_key_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val VERSION_PREFIX = "v1:"
    }
}

/**
 * Standard JCE AES-256-GCM cipher for deterministic JVM/Robolectric testing where
 * hardware AndroidKeyStore provider is unavailable. Never writes keys to disk.
 */
class AesGcmTokenCipher(private val secretKey: SecretKey = generateKey()) : TokenCipher {
    private val random = SecureRandom()

    override fun encrypt(plaintext: String): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return "jce1:" + Base64.getEncoder().encodeToString(combined)
    }

    override fun decrypt(ciphertext: String): String {
        require(ciphertext.startsWith("jce1:")) { "Unsupported token payload format." }
        val raw = Base64.getDecoder().decode(ciphertext.removePrefix("jce1:"))
        val ivLen = raw[0].toInt() and 0xFF
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val encrypted = raw.copyOfRange(1 + ivLen, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), StandardCharsets.UTF_8)
    }

    companion object {
        fun generateKey(): SecretKey {
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256)
            return gen.generateKey()
        }
    }
}

/**
 * Keystore-encrypted persistent store for OAuth tokens.
 * - Never stores plain-text access/refresh/ID tokens.
 * - Never stores user passwords.
 * - Excluded from Android cloud backup & device transfer via XML rules.
 * - Never logs raw token values.
 */
class SecureTokenManager(
    context: Context,
    private val cipher: TokenCipher = AndroidKeyStoreTokenCipher(),
    prefsName: String = PREFS_NAME
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class StoredTokenPayload(
        val accessToken: String,
        val refreshToken: String? = null,
        val idToken: String? = null,
        val tokenType: String = "Bearer",
        val grantedScopes: List<String> = emptyList(),
        val issuedAtEpochMs: Long,
        val expiresAtEpochMs: Long? = null,
        val accountSubject: String? = null
    )

    fun saveTokenSet(providerId: String, tokenSet: OAuthTokenSet): Result<Unit> = runCatching {
        require(providerId.isNotBlank()) { "Provider ID cannot be blank." }
        require(tokenSet.accessToken.isNotBlank()) { "Access token cannot be blank." }
        val payload = StoredTokenPayload(
            accessToken = tokenSet.accessToken,
            refreshToken = tokenSet.refreshToken,
            idToken = tokenSet.idToken,
            tokenType = tokenSet.tokenType,
            grantedScopes = tokenSet.grantedScopes,
            issuedAtEpochMs = tokenSet.issuedAtEpochMs,
            expiresAtEpochMs = tokenSet.expiresAtEpochMs,
            accountSubject = tokenSet.accountSubject
        )
        val encoded = json.encodeToString(payload)
        val encrypted = cipher.encrypt(encoded)
        val committed = prefs.edit().putString(keyFor(providerId), encrypted).commit()
        if (!committed) error("Failed to persist encrypted credentials.")
    }

    fun getTokenSet(providerId: String): OAuthTokenSet? {
        val encrypted = prefs.getString(keyFor(providerId), null) ?: return null
        return runCatching {
            val decrypted = cipher.decrypt(encrypted)
            val payload = json.decodeFromString<StoredTokenPayload>(decrypted)
            OAuthTokenSet(
                accessToken = payload.accessToken,
                refreshToken = payload.refreshToken,
                idToken = payload.idToken,
                tokenType = payload.tokenType,
                grantedScopes = payload.grantedScopes,
                issuedAtEpochMs = payload.issuedAtEpochMs,
                expiresAtEpochMs = payload.expiresAtEpochMs,
                accountSubject = payload.accountSubject
            )
        }.getOrNull()
    }

    fun hasToken(providerId: String): Boolean = prefs.contains(keyFor(providerId))

    /** Exposes the encrypted blob solely for security verification tests (never plain-text). */
    fun getRawEncryptedValueForVerification(providerId: String): String? =
        prefs.getString(keyFor(providerId), null)

    fun deleteTokenSet(providerId: String) {
        prefs.edit().remove(keyFor(providerId)).commit()
    }

    fun clearAllTokens() {
        prefs.edit().clear().commit()
    }

    fun getAllStoredProviderIds(): Set<String> =
        prefs.all.keys
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }
            .toSet()

    private fun keyFor(providerId: String): String = "$KEY_PREFIX$providerId"

    companion object {
        const val PREFS_NAME = "jarvis_secure_oauth_tokens"
        private const val KEY_PREFIX = "enc_tok_"
    }
}

package com.example.voice.elevenlabs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the user-supplied ElevenLabs API key using an Android Keystore AES-256-GCM key.
 * Keys are never stored in plaintext, never hardcoded, and never logged.
 */
class ElevenLabsSecureStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "jarvis_elevenlabs_secure"
        private const val KEY_ALIAS = "jarvis_elevenlabs_aes_key"
        private const val FIELD_CIPHER = "api_key_cipher"
        private const val FIELD_IV = "api_key_iv"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_ENABLED = "enabled"
        private const val KEY_VOICE_ID = "voice_id"
        private const val KEY_MODEL_ID = "model_id"
        private const val KEY_STABILITY = "stability"
        private const val KEY_SIMILARITY = "similarity"
        private const val KEY_SPEED = "speed"
        private const val KEY_FORMAT = "format"
        private const val KEY_STREAMING = "streaming"
        private const val KEY_FALLBACK = "fallback"
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun saveApiKey(apiKey: String): Result<Unit> = runCatching {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey()
            return@runCatching
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(FIELD_CIPHER, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(FIELD_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    fun getApiKey(): String {
        val cipherB64 = prefs.getString(FIELD_CIPHER, null) ?: return ""
        val ivB64 = prefs.getString(FIELD_IV, null) ?: return ""
        return runCatching {
            val encrypted = Base64.decode(cipherB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun hasApiKey(): Boolean = !prefs.getString(FIELD_CIPHER, null).isNullOrBlank()

    fun clearApiKey() {
        prefs.edit().remove(FIELD_CIPHER).remove(FIELD_IV).apply()
    }

    fun saveConfig(config: ElevenLabsConfig) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putString(KEY_VOICE_ID, config.voiceId.trim())
            .putString(KEY_MODEL_ID, config.modelId.trim())
            .putFloat(KEY_STABILITY, config.stability.coerceIn(0f, 1f))
            .putFloat(KEY_SIMILARITY, config.similarityBoost.coerceIn(0f, 1f))
            .putFloat(KEY_SPEED, config.speed.coerceIn(0.5f, 1.5f))
            .putString(KEY_FORMAT, config.outputFormat.trim())
            .putBoolean(KEY_STREAMING, config.streamingEnabled)
            .putBoolean(KEY_FALLBACK, config.fallbackToOfflineVoice)
            .apply()
    }

    fun loadConfig(): ElevenLabsConfig = ElevenLabsConfig(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        voiceId = prefs.getString(KEY_VOICE_ID, "JBFqnCBsd6RMkjVDRZzb").orEmpty(),
        modelId = prefs.getString(KEY_MODEL_ID, "eleven_multilingual_v2").orEmpty(),
        stability = prefs.getFloat(KEY_STABILITY, 0.50f),
        similarityBoost = prefs.getFloat(KEY_SIMILARITY, 0.75f),
        speed = prefs.getFloat(KEY_SPEED, 1.0f),
        outputFormat = prefs.getString(KEY_FORMAT, "mp3_44100_128").orEmpty(),
        streamingEnabled = prefs.getBoolean(KEY_STREAMING, true),
        fallbackToOfflineVoice = prefs.getBoolean(KEY_FALLBACK, true)
    )
}

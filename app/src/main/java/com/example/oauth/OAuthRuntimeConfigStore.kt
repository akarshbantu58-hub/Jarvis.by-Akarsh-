package com.example.oauth

import android.content.Context
import android.content.SharedPreferences

/**
 * Stores optional NON-SECRET runtime OAuth 2.0 public configuration entered by the user:
 * - Public OAuth Client IDs (e.g., from Google Cloud / Microsoft Entra / Spotify / Dropbox)
 * - Optional HTTPS confidential backend proxy URLs (exchange / refresh / revoke)
 *
 * SECURITY RULE: Never stores client_secret values, API keys, or user passwords.
 */
class OAuthRuntimeConfigStore(
    context: Context,
    prefsName: String = PREFS_NAME
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    fun getPublicClientId(providerKey: String): String =
        prefs.getString("$CLIENT_PREFIX$providerKey", "").orEmpty().trim()

    fun setPublicClientId(providerKey: String, clientId: String) {
        val cleaned = clientId.trim()
        if (cleaned.isEmpty()) {
            prefs.edit().remove("$CLIENT_PREFIX$providerKey").apply()
        } else {
            prefs.edit().putString("$CLIENT_PREFIX$providerKey", cleaned).apply()
        }
    }

    fun getBackendExchangeUrl(): String =
        prefs.getString(KEY_BACKEND_EXCHANGE, "").orEmpty().trim()

    fun setBackendExchangeUrl(url: String): Result<Unit> {
        val cleaned = url.trim()
        if (cleaned.isNotEmpty() && !cleaned.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Backend exchange URL must start with https://"))
        }
        prefs.edit().putString(KEY_BACKEND_EXCHANGE, cleaned).apply()
        return Result.success(Unit)
    }

    fun getBackendRefreshUrl(): String =
        prefs.getString(KEY_BACKEND_REFRESH, "").orEmpty().trim()

    fun setBackendRefreshUrl(url: String): Result<Unit> {
        val cleaned = url.trim()
        if (cleaned.isNotEmpty() && !cleaned.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Backend refresh URL must start with https://"))
        }
        prefs.edit().putString(KEY_BACKEND_REFRESH, cleaned).apply()
        return Result.success(Unit)
    }

    fun getBackendRevokeUrl(): String =
        prefs.getString(KEY_BACKEND_REVOKE, "").orEmpty().trim()

    fun setBackendRevokeUrl(url: String): Result<Unit> {
        val cleaned = url.trim()
        if (cleaned.isNotEmpty() && !cleaned.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Backend revoke URL must start with https://"))
        }
        prefs.edit().putString(KEY_BACKEND_REVOKE, cleaned).apply()
        return Result.success(Unit)
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "jarvis_oauth_public_config"
        private const val CLIENT_PREFIX = "pub_cid_"
        private const val KEY_BACKEND_EXCHANGE = "backend_exchange_url"
        private const val KEY_BACKEND_REFRESH = "backend_refresh_url"
        private const val KEY_BACKEND_REVOKE = "backend_revoke_url"

        /** Groups providers that share a single OAuth app Client ID (Google Cloud / Entra ID). */
        fun clientGroupKeyFor(providerId: String): String = when {
            providerId.startsWith("google_") -> "google"
            providerId.startsWith("microsoft_") -> "microsoft"
            else -> providerId
        }
    }
}

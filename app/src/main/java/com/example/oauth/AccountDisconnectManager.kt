package com.example.oauth

/**
 * Handles secure account disconnection:
 * 1. Best-effort remote token revocation when the provider supports it.
 * 2. Unconditional wipe of Keystore-encrypted tokens from SecureTokenManager.
 * 3. Removal of pending redirect state from OAuthCallbackHandler.
 * 4. Cleanup of non-secret metadata in AccountConnectionDatabase.
 */
class AccountDisconnectManager(
    private val registry: OAuthProviderRegistry,
    private val tokenManager: SecureTokenManager,
    private val connectionDb: AccountConnectionDatabase,
    private val callbackHandler: OAuthCallbackHandler,
    private val authController: OAuthAuthorizationController
) {
    data class DisconnectResult(
        val providerId: String,
        val remoteRevoked: Boolean,
        val localWiped: Boolean
    )

    suspend fun disconnect(providerId: String): DisconnectResult {
        val config = registry.getById(providerId)
        val token = tokenManager.getTokenSet(providerId)
        var remoteRevoked = false

        if (config != null && token != null) {
            // Revoke refresh token first when present, otherwise access token
            val tokenToRevoke = token.refreshToken?.takeIf { it.isNotBlank() } ?: token.accessToken
            remoteRevoked = runCatching {
                authController.revokeToken(config, tokenToRevoke)
            }.getOrDefault(false)
        }

        // Always wipe local encrypted credentials & metadata regardless of network status
        tokenManager.deleteTokenSet(providerId)
        callbackHandler.clearPendingForProvider(providerId)
        connectionDb.deleteByProviderId(providerId)

        return DisconnectResult(
            providerId = providerId,
            remoteRevoked = remoteRevoked,
            localWiped = !tokenManager.hasToken(providerId)
        )
    }

    suspend fun disconnectAll(): List<DisconnectResult> {
        val ids = (tokenManager.getAllStoredProviderIds() + connectionDb.getAll().map { it.providerId }).distinct()
        val results = ids.map { disconnect(it) }
        tokenManager.clearAllTokens()
        callbackHandler.clearAllPending()
        connectionDb.clearAll()
        return results
    }
}

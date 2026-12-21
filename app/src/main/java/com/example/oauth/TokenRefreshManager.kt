package com.example.oauth

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Serializes OAuth 2.0 token expiration detection and refresh token rotation per provider.
 * Marks sessions EXPIRED or RECONNECT_REQUIRED honestly when refresh is unsupported or revoked.
 */
class TokenRefreshManager(
    private val registry: OAuthProviderRegistry,
    private val tokenManager: SecureTokenManager,
    private val connectionDb: AccountConnectionDatabase,
    private val authController: OAuthAuthorizationController,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val expirySkewMs: Long = 5 * 60 * 1000L
) {
    private val providerMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(providerId: String): Mutex =
        providerMutexes.getOrPut(providerId) { Mutex() }

    /**
     * Returns a valid non-expired token set for [providerId], refreshing automatically if permitted.
     */
    suspend fun getValidTokenOrRefresh(providerId: String): Result<OAuthTokenSet> =
        mutexFor(providerId).withLock {
            val config = registry.getById(providerId)
                ?: return@withLock Result.failure(
                    OAuthConfigException(
                        OAuthError(
                            code = OAuthErrorCode.NOT_SUPPORTED,
                            message = "Unknown OAuth provider: $providerId",
                            recoveryInstruction = "Select a registered provider from JARVIS Connect."
                        )
                    )
                )

            val current = tokenManager.getTokenSet(providerId)
                ?: run {
                    connectionDb.updateStatus(
                        providerId,
                        OAuthConnectionStatus.RECONNECT_REQUIRED,
                        OAuthError(
                            code = OAuthErrorCode.EXPIRED_TOKEN,
                            message = "No stored session token found for ${config.displayName}.",
                            recoveryInstruction = "Tap Reconnect to authorize ${config.displayName}.",
                            providerId = providerId
                        )
                    )
                    return@withLock Result.failure(
                        OAuthConfigException(
                            OAuthError(
                                code = OAuthErrorCode.EXPIRED_TOKEN,
                                message = "No stored session token found for ${config.displayName}.",
                                recoveryInstruction = "Tap Reconnect to authorize ${config.displayName}.",
                                providerId = providerId
                            )
                        )
                    )
                }

            val now = clockMs()
            if (!current.isExpired(nowMs = now, skewMs = expirySkewMs)) {
                return@withLock Result.success(current)
            }

            if (!config.supportsRefreshToken || current.refreshToken.isNullOrBlank()) {
                val err = OAuthError(
                    code = OAuthErrorCode.EXPIRED_TOKEN,
                    message = "${config.displayName} session expired and cannot refresh silently.",
                    recoveryInstruction = "Tap Reconnect to sign in again directly with ${config.displayName}.",
                    providerId = providerId
                )
                connectionDb.updateStatus(providerId, OAuthConnectionStatus.EXPIRED, err)
                return@withLock Result.failure(OAuthConfigException(err))
            }

            when (val res = authController.refreshAccessToken(config, current.refreshToken, current.grantedScopes)) {
                is TokenExchangeResult.Success -> {
                    val saved = tokenManager.saveTokenSet(providerId, res.tokenSet)
                    if (saved.isFailure) {
                        val err = OAuthError(
                            code = OAuthErrorCode.STORAGE_ERROR,
                            message = "Could not securely store refreshed credentials.",
                            recoveryInstruction = "Reconnect ${config.displayName} or check device lock screen security.",
                            providerId = providerId
                        )
                        connectionDb.updateStatus(providerId, OAuthConnectionStatus.ERROR, err)
                        return@withLock Result.failure(OAuthConfigException(err))
                    }
                    val existing = connectionDb.getByProviderId(providerId)
                    connectionDb.upsert(
                        (existing ?: AccountConnectionRecord(providerId, OAuthConnectionStatus.CONNECTED)).copy(
                            status = OAuthConnectionStatus.CONNECTED,
                            grantedScopes = res.tokenSet.grantedScopes,
                            tokenExpiresAtMs = res.tokenSet.expiresAtEpochMs,
                            lastSyncAtMs = clockMs(),
                            lastErrorCode = null,
                            lastErrorMessage = null,
                            recoveryInstruction = null,
                            supportsRefresh = !res.tokenSet.refreshToken.isNullOrBlank()
                        )
                    )
                    Result.success(res.tokenSet)
                }
                is TokenExchangeResult.Failure -> {
                    val nextStatus = when (res.error.code) {
                        OAuthErrorCode.REVOKED_AUTHORIZATION,
                        OAuthErrorCode.ACCESS_DENIED,
                        OAuthErrorCode.EXPIRED_TOKEN -> OAuthConnectionStatus.RECONNECT_REQUIRED
                        else -> OAuthConnectionStatus.ERROR
                    }
                    connectionDb.updateStatus(providerId, nextStatus, res.error)
                    Result.failure(OAuthConfigException(res.error))
                }
            }
        }

    /** Scans all stored connections and marks expired tokens accurately without wiping metadata. */
    suspend fun auditExpirations(): Int {
        val now = clockMs()
        var expiredCount = 0
        for (record in connectionDb.getAll()) {
            if (record.status == OAuthConnectionStatus.CONNECTED) {
                val token = tokenManager.getTokenSet(record.providerId)
                if (token == null) {
                    connectionDb.updateStatus(
                        record.providerId,
                        OAuthConnectionStatus.RECONNECT_REQUIRED,
                        OAuthError(
                            code = OAuthErrorCode.EXPIRED_TOKEN,
                            message = "Stored credentials are missing.",
                            recoveryInstruction = "Tap Reconnect to re-authorize this account.",
                            providerId = record.providerId
                        )
                    )
                    expiredCount++
                } else if (token.isExpired(nowMs = now, skewMs = 0L)) {
                    val status = if (record.supportsRefresh && !token.refreshToken.isNullOrBlank()) {
                        OAuthConnectionStatus.EXPIRED
                    } else {
                        OAuthConnectionStatus.RECONNECT_REQUIRED
                    }
                    connectionDb.updateStatus(
                        record.providerId,
                        status,
                        OAuthError(
                            code = OAuthErrorCode.EXPIRED_TOKEN,
                            message = "Access token has expired.",
                            recoveryInstruction = if (status == OAuthConnectionStatus.EXPIRED) {
                                "Tap Refresh Token or Reconnect to renew access."
                            } else {
                                "Tap Reconnect to sign in again with the provider."
                            },
                            providerId = record.providerId
                        )
                    )
                    expiredCount++
                }
            }
        }
        return expiredCount
    }
}

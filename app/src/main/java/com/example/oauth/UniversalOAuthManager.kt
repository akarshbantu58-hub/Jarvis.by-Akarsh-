package com.example.oauth

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Orchestrator facade for JARVIS Universal OAuth 2.0 authentication.
 * Coordinates provider registry, PKCE, redirect validation, token exchange,
 * Keystore-encrypted token storage, refresh rotation, agent permission gates,
 * account metadata Room persistence, and secure account disconnection.
 *
 * Zero fake logins or simulated connected accounts are performed here.
 */
class UniversalOAuthManager(
    val registry: OAuthProviderRegistry,
    val authController: OAuthAuthorizationController,
    val callbackHandler: OAuthCallbackHandler,
    val tokenManager: SecureTokenManager,
    val tokenRefreshManager: TokenRefreshManager,
    val connectionDb: AccountConnectionDatabase,
    val permissionManager: AccountPermissionManager,
    val disconnectManager: AccountDisconnectManager,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _connectionViews = MutableStateFlow<List<AccountConnectionView>>(emptyList())
    val connectionViews: StateFlow<List<AccountConnectionView>> = _connectionViews.asStateFlow()

    private val _dashboardMetrics = MutableStateFlow(OAuthDashboardMetrics())
    val dashboardMetrics: StateFlow<OAuthDashboardMetrics> = _dashboardMetrics.asStateFlow()

    private val _activeProviderId = MutableStateFlow<String?>(null)
    val activeProviderId: StateFlow<String?> = _activeProviderId.asStateFlow()

    private val _lastError = MutableStateFlow<OAuthError?>(null)
    val lastError: StateFlow<OAuthError?> = _lastError.asStateFlow()

    suspend fun refreshDashboardState() {
        tokenRefreshManager.auditExpirations()
        val storedMap = connectionDb.getAll().associateBy { it.providerId }
        val now = clockMs()

        val views = registry.getAll().map { config ->
            val stored = storedMap[config.providerId]
            val token = tokenManager.getTokenSet(config.providerId)
            val isTokenExpired = token?.isExpired(nowMs = now, skewMs = 0L) ?: false

            val effectiveRecord = if (stored != null) {
                val resolvedStatus = when {
                    !config.supportsOAuth && config.authMethod == AuthMethodType.NOT_SUPPORTED_SECURITY ->
                        OAuthConnectionStatus.NOT_SUPPORTED
                    !config.supportsOAuth -> OAuthConnectionStatus.LIMITED
                    _activeProviderId.value == config.providerId -> OAuthConnectionStatus.CONNECTING
                    else -> stored.status
                }
                stored.copy(status = resolvedStatus)
            } else {
                val defaultStatus = defaultInitialStatus(config)
                AccountConnectionRecord(
                    providerId = config.providerId,
                    status = if (_activeProviderId.value == config.providerId) OAuthConnectionStatus.CONNECTING else defaultStatus,
                    recoveryInstruction = if (defaultStatus == OAuthConnectionStatus.LIMITED || defaultStatus == OAuthConnectionStatus.NOT_SUPPORTED) {
                        config.setupRequirement
                    } else null
                )
            }

            AccountConnectionView(
                config = config,
                record = effectiveRecord,
                isTokenExpired = isTokenExpired,
                hasStoredToken = token != null
            )
        }

        _connectionViews.value = views
        _dashboardMetrics.value = computeMetrics(views)
    }

    /**
     * Initiates real browser-based OAuth 2.0 Authorization Code + PKCE sign-in.
     * Refuses to fake a connection if Client ID or required confidential backend is missing.
     */
    suspend fun beginConnection(
        providerId: String,
        requestedScopes: List<String>? = null,
        launchBrowser: Boolean = true
    ): Result<PendingAuthRequest> {
        val config = registry.getById(providerId)
            ?: return Result.failure(
                OAuthConfigException(
                    OAuthError(
                        code = OAuthErrorCode.NOT_SUPPORTED,
                        message = "Provider '$providerId' was not found.",
                        recoveryInstruction = "Pick a supported provider from JARVIS Connect."
                    )
                )
            )

        val scopes = requestedScopes ?: config.minimumScopes.map { it.scope }
        val prepared = authController.prepareAuthorizationRequest(config, scopes)
        if (prepared.isFailure) {
            val err = (prepared.exceptionOrNull() as? OAuthConfigException)?.oauthError
                ?: OAuthErrorHandler.fromException(providerId, prepared.exceptionOrNull() ?: IllegalStateException("Auth init failed"))
            _lastError.value = err
            connectionDb.updateStatus(
                providerId = providerId,
                status = when (err.code) {
                    OAuthErrorCode.NOT_SUPPORTED -> OAuthConnectionStatus.NOT_SUPPORTED
                    OAuthErrorCode.CLIENT_NOT_CONFIGURED,
                    OAuthErrorCode.BACKEND_REQUIRED,
                    OAuthErrorCode.APPROVAL_REQUIRED -> OAuthConnectionStatus.LIMITED
                    else -> OAuthConnectionStatus.ERROR
                },
                error = err
            )
            refreshDashboardState()
            return Result.failure(OAuthConfigException(err))
        }

        val pending = prepared.getOrThrow()
        _activeProviderId.value = providerId
        _lastError.value = null
        connectionDb.upsert(
            AccountConnectionRecord(
                providerId = providerId,
                status = OAuthConnectionStatus.CONNECTING,
                requestedScopes = pending.requestedScopes,
                supportsRefresh = config.supportsRefreshToken
            )
        )
        refreshDashboardState()

        if (launchBrowser) {
            val launched = authController.launchBrowserAuthorization(pending.authorizationUrl)
            if (launched.isFailure) {
                val err = OAuthError(
                    code = OAuthErrorCode.PROVIDER_API_ERROR,
                    message = "Could not open a secure browser to sign in with ${config.displayName}.",
                    recoveryInstruction = "Ensure Chrome or a default web browser is enabled and try again.",
                    providerId = providerId
                )
                _activeProviderId.value = null
                callbackHandler.clearPendingForProvider(providerId)
                _lastError.value = err
                connectionDb.updateStatus(providerId, OAuthConnectionStatus.ERROR, err)
                refreshDashboardState()
                return Result.failure(OAuthConfigException(err))
            }
        }

        return Result.success(pending)
    }

    /**
     * Handles a redirect callback URI received from [OAuthRedirectActivity].
     * Strictly validates redirect URI, CSRF state, exchanges code securely,
     * encrypts tokens in Keystore, validates profile where available, and updates Room metadata.
     */
    suspend fun handleRedirectUri(uri: Uri): Result<AccountConnectionRecord> {
        return handleCallbackResult(callbackHandler.handleRedirect(uri))
    }

    suspend fun handleRedirectUri(uriString: String): Result<AccountConnectionRecord> {
        return handleCallbackResult(callbackHandler.handleRedirect(uriString))
    }

    private suspend fun handleCallbackResult(callback: OAuthCallbackResult): Result<AccountConnectionRecord> {
        return when (callback) {
            is OAuthCallbackResult.Failure -> {
                _activeProviderId.value = null
                _lastError.value = callback.error
                callback.providerId?.let { pid ->
                    val status = if (callback.error.code == OAuthErrorCode.USER_CANCELLED) {
                        defaultInitialStatus(registry.getById(pid))
                    } else {
                        OAuthConnectionStatus.ERROR
                    }
                    connectionDb.updateStatus(pid, status, callback.error)
                }
                refreshDashboardState()
                Result.failure(OAuthConfigException(callback.error))
            }
            is OAuthCallbackResult.Success -> {
                val config = registry.getById(callback.providerId)
                    ?: return Result.failure(
                        OAuthConfigException(
                            OAuthError(
                                code = OAuthErrorCode.NOT_SUPPORTED,
                                message = "Callback referenced unknown provider.",
                                recoveryInstruction = "Start sign-in again from JARVIS Connect."
                            )
                        )
                    )

                when (val exchange = authController.exchangeAuthorizationCode(config, callback.authorizationCode, callback.pendingRequest)) {
                    is TokenExchangeResult.Failure -> {
                        _activeProviderId.value = null
                        _lastError.value = exchange.error
                        connectionDb.updateStatus(config.providerId, OAuthConnectionStatus.ERROR, exchange.error)
                        refreshDashboardState()
                        Result.failure(OAuthConfigException(exchange.error))
                    }
                    is TokenExchangeResult.Success -> {
                        val saveRes = tokenManager.saveTokenSet(config.providerId, exchange.tokenSet)
                        if (saveRes.isFailure) {
                            val err = OAuthError(
                                code = OAuthErrorCode.STORAGE_ERROR,
                                message = "Failed to encrypt and store tokens securely.",
                                recoveryInstruction = "Ensure Android device security is available and retry.",
                                providerId = config.providerId
                            )
                            _activeProviderId.value = null
                            _lastError.value = err
                            connectionDb.updateStatus(config.providerId, OAuthConnectionStatus.ERROR, err)
                            refreshDashboardState()
                            return Result.failure(OAuthConfigException(err))
                        }

                        // Best-effort read-only profile validation (never blocks valid tokens if endpoint missing)
                        val profile = authController.fetchUserProfile(config, exchange.tokenSet.accessToken).getOrNull()
                        val now = clockMs()
                        val record = AccountConnectionRecord(
                            providerId = config.providerId,
                            status = OAuthConnectionStatus.CONNECTED,
                            accountLabel = profile?.displayName ?: config.displayName,
                            accountEmail = profile?.email,
                            grantedScopes = exchange.tokenSet.grantedScopes,
                            requestedScopes = callback.pendingRequest.requestedScopes,
                            connectedAtMs = now,
                            lastSyncAtMs = now,
                            tokenExpiresAtMs = exchange.tokenSet.expiresAtEpochMs,
                            lastErrorCode = null,
                            lastErrorMessage = null,
                            recoveryInstruction = null,
                            supportsRefresh = config.supportsRefreshToken && !exchange.tokenSet.refreshToken.isNullOrBlank()
                        )
                        connectionDb.upsert(record)
                        _activeProviderId.value = null
                        _lastError.value = null
                        refreshDashboardState()
                        Result.success(record)
                    }
                }
            }
        }
    }

    suspend fun cancelPendingAuth(providerId: String? = _activeProviderId.value) {
        val target = providerId ?: return
        callbackHandler.clearPendingForProvider(target)
        _activeProviderId.value = null
        val err = OAuthErrorHandler.userCancelled(target)
        _lastError.value = err
        val cfg = registry.getById(target)
        connectionDb.updateStatus(target, defaultInitialStatus(cfg), err)
        refreshDashboardState()
    }

    suspend fun refreshSession(providerId: String): Result<OAuthTokenSet> {
        val res = tokenRefreshManager.getValidTokenOrRefresh(providerId)
        if (res.isFailure) {
            _lastError.value = (res.exceptionOrNull() as? OAuthConfigException)?.oauthError
        } else {
            _lastError.value = null
        }
        refreshDashboardState()
        return res
    }

    suspend fun validateConnection(providerId: String): Result<AccountConnectionRecord> {
        val config = registry.getById(providerId)
            ?: return Result.failure(IllegalArgumentException("Unknown provider: $providerId"))
        val tokenRes = tokenRefreshManager.getValidTokenOrRefresh(providerId)
        if (tokenRes.isFailure) {
            refreshDashboardState()
            return Result.failure(tokenRes.exceptionOrNull() ?: IllegalStateException("Session invalid"))
        }
        val token = tokenRes.getOrThrow()
        val profileRes = authController.fetchUserProfile(config, token.accessToken)
        if (profileRes.isFailure) {
            val err = (profileRes.exceptionOrNull() as? OAuthConfigException)?.oauthError
                ?: OAuthErrorHandler.fromException(providerId, profileRes.exceptionOrNull() ?: IllegalStateException("Validation failed"))
            _lastError.value = err
            val status = if (err.code == OAuthErrorCode.EXPIRED_TOKEN || err.code == OAuthErrorCode.REVOKED_AUTHORIZATION) {
                OAuthConnectionStatus.RECONNECT_REQUIRED
            } else {
                OAuthConnectionStatus.ERROR
            }
            connectionDb.updateStatus(providerId, status, err)
            refreshDashboardState()
            return Result.failure(OAuthConfigException(err))
        }
        val profile = profileRes.getOrNull()
        val existing = connectionDb.getByProviderId(providerId)
        val updated = (existing ?: AccountConnectionRecord(providerId, OAuthConnectionStatus.CONNECTED)).copy(
            status = OAuthConnectionStatus.CONNECTED,
            accountLabel = profile?.displayName ?: existing?.accountLabel ?: config.displayName,
            accountEmail = profile?.email ?: existing?.accountEmail,
            lastSyncAtMs = clockMs(),
            lastErrorCode = null,
            lastErrorMessage = null,
            recoveryInstruction = null
        )
        connectionDb.upsert(updated)
        _lastError.value = null
        refreshDashboardState()
        return Result.success(updated)
    }

    suspend fun disconnect(providerId: String): AccountDisconnectManager.DisconnectResult {
        val result = disconnectManager.disconnect(providerId)
        if (_activeProviderId.value == providerId) _activeProviderId.value = null
        _lastError.value = null
        refreshDashboardState()
        return result
    }

    suspend fun disconnectAll(): List<AccountDisconnectManager.DisconnectResult> {
        val results = disconnectManager.disconnectAll()
        _activeProviderId.value = null
        _lastError.value = null
        refreshDashboardState()
        return results
    }

    suspend fun checkAgentAccess(
        agentDomain: OAuthAgentDomain,
        providerId: String,
        requiredScopes: List<String> = emptyList(),
        isExternalWriteAction: Boolean = false
    ): AgentAccessDecision = permissionManager.checkAgentAccess(
        agentDomain = agentDomain,
        providerId = providerId,
        requiredScopes = requiredScopes,
        isExternalWriteAction = isExternalWriteAction
    )

    fun clearLastError() {
        _lastError.value = null
    }

    private fun defaultInitialStatus(config: OAuthProviderConfig?): OAuthConnectionStatus {
        if (config == null) return OAuthConnectionStatus.NOT_SUPPORTED
        return when {
            !config.supportsOAuth && config.authMethod == AuthMethodType.NOT_SUPPORTED_SECURITY ->
                OAuthConnectionStatus.NOT_SUPPORTED
            !config.supportsOAuth -> OAuthConnectionStatus.LIMITED
            !config.isClientIdConfigured() -> OAuthConnectionStatus.LIMITED
            config.backendRequiredForConfidentialExchange -> OAuthConnectionStatus.LIMITED
            config.requiresDeveloperApproval || config.requiresPaidApiPlan -> OAuthConnectionStatus.LIMITED
            else -> OAuthConnectionStatus.AVAILABLE
        }
    }

    internal fun computeMetrics(views: List<AccountConnectionView>): OAuthDashboardMetrics {
        // Strictly exclude NOT_SUPPORTED entries from connected count
        val connected = views.filter { it.config.supportsOAuth && it.record.status.countsAsConnected }
        val oauthProviders = views.filter { it.config.supportsOAuth }
        val configured = oauthProviders.count { it.config.isClientIdConfigured() }
        val needsReconnect = oauthProviders.count { it.record.status.needsAttention }
        val totalGranted = connected.sumOf { it.record.grantedScopes.size }
        val limitedOrApproval = views.count {
            it.record.status == OAuthConnectionStatus.LIMITED ||
                (it.config.supportsOAuth && (it.config.requiresDeveloperApproval || it.config.requiresPaidApiPlan || it.config.backendRequiredForConfidentialExchange))
        }
        val unsupported = views.count { !it.config.supportsOAuth && it.record.status == OAuthConnectionStatus.NOT_SUPPORTED }
        val recent = connected.sortedByDescending { it.record.connectedAtMs ?: 0L }.take(5)

        val healthScore = when {
            connected.isEmpty() && needsReconnect == 0 -> 100
            else -> {
                val denominator = (connected.size + needsReconnect).coerceAtLeast(1)
                ((connected.size * 100) / denominator).coerceIn(0, 100)
            }
        }
        val healthLabel = when {
            needsReconnect > 0 -> "Action Needed"
            connected.isNotEmpty() -> "Healthy"
            configured > 0 -> "Ready to Connect"
            else -> "Setup Required"
        }

        return OAuthDashboardMetrics(
            totalConnectedAccounts = connected.size,
            totalAvailableOAuthProviders = oauthProviders.size,
            totalConfiguredProviders = configured,
            accountsRequiringReconnection = needsReconnect,
            totalGrantedPermissions = totalGranted,
            limitedOrApprovalCount = limitedOrApproval,
            unsupportedCount = unsupported,
            recentlyConnected = recent,
            healthLabel = healthLabel,
            healthScorePercent = healthScore
        )
    }
}

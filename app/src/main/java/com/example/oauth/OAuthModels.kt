package com.example.oauth

/**
 * Exhaustive connection statuses for JARVIS Universal OAuth 2.0 providers.
 * Unsupported services are never counted as connected integrations.
 */
enum class OAuthConnectionStatus(val label: String) {
    AVAILABLE("Available"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    EXPIRED("Expired"),
    RECONNECT_REQUIRED("Reconnect Required"),
    LIMITED("Limited"),
    NOT_SUPPORTED("Not Supported"),
    ERROR("Error");

    val countsAsConnected: Boolean
        get() = this == CONNECTED

    val needsAttention: Boolean
        get() = this == EXPIRED || this == RECONNECT_REQUIRED || this == ERROR
}

enum class OAuthProviderCategory(val displayName: String) {
    GOOGLE("Google"),
    MICROSOFT("Microsoft"),
    PRODUCTIVITY("Productivity"),
    DEVELOPMENT("Development"),
    CREATIVE_BUSINESS("Creative & Business"),
    SOCIAL("Social"),
    NON_OAUTH("Non-OAuth / Local")
}

enum class OAuthAgentDomain(val displayName: String) {
    RESEARCH("Research Agent"),
    PRODUCTIVITY("Productivity Agent"),
    COMMUNICATION("Communication Agent"),
    DEVELOPMENT("Development Agent"),
    CREATIVE("Creative Agent")
}

enum class AuthMethodType(val label: String) {
    OAUTH2_PKCE("OAuth 2.0 + PKCE"),
    OIDC_PKCE("OpenID Connect + PKCE"),
    OAUTH2_CONFIDENTIAL_BACKEND("OAuth 2.0 (Backend Exchange)"),
    OAUTH2_TOKEN_WITH_APPROVAL("OAuth 2.0 (App Approval Required)"),
    ANDROID_INTENT_ONLY("Android Intents / No OAuth"),
    NOT_SUPPORTED_SECURITY("Blocked for Security")
}

data class OAuthScopeDefinition(
    val scope: String,
    val label: String,
    val description: String,
    val isWriteAccess: Boolean = false,
    val isSensitive: Boolean = false
)

/**
 * Declarative configuration for a single OAuth / service provider.
 * Client secrets are NEVER stored in this object or in the APK.
 */
data class OAuthProviderConfig(
    val providerId: String,
    val displayName: String,
    val shortCode: String,
    val brandColorHex: Long,
    val category: OAuthProviderCategory,
    val authMethod: AuthMethodType,
    val supportsOAuth: Boolean,
    val supportsPkce: Boolean,
    val supportsOidc: Boolean,
    val supportsRefreshToken: Boolean,
    val backendRequiredForConfidentialExchange: Boolean,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val revocationEndpoint: String? = null,
    val userInfoEndpoint: String? = null,
    val redirectUri: String = DEFAULT_REDIRECT_URI,
    val minimumScopes: List<OAuthScopeDefinition> = emptyList(),
    val elevatedOptionalScopes: List<OAuthScopeDefinition> = emptyList(),
    val agentDomains: List<OAuthAgentDomain> = emptyList(),
    val extraAuthParams: Map<String, String> = emptyMap(),
    val scopeSeparator: String = " ",
    val useBasicAuthForTokenExchange: Boolean = false,
    val requiresDeveloperApproval: Boolean = false,
    val requiresPaidApiPlan: Boolean = false,
    val setupRequirement: String,
    val knownLimitations: String,
    val documentationUrl: String,
    val clientIdProvider: () -> String = { "" },
    val linkedAppRegistryId: String? = null,
    val packageName: String? = null
) {
    fun resolvedClientId(): String = clientIdProvider().trim()

    fun isClientIdConfigured(): Boolean = resolvedClientId().isNotEmpty()

    fun allKnownScopeStrings(): Set<String> =
        (minimumScopes + elevatedOptionalScopes).map { it.scope }.toSet()

    companion object {
        const val DEFAULT_REDIRECT_SCHEME = "jarvisai"
        const val DEFAULT_REDIRECT_HOST = "oauth"
        const val DEFAULT_REDIRECT_PATH = "/callback"
        const val DEFAULT_REDIRECT_URI = "jarvisai://oauth/callback"
    }
}

/**
 * Encrypted token payload stored strictly inside SecureTokenManager (never in Room, never logged).
 */
data class OAuthTokenSet(
    val accessToken: String,
    val refreshToken: String? = null,
    val idToken: String? = null,
    val tokenType: String = "Bearer",
    val grantedScopes: List<String> = emptyList(),
    val issuedAtEpochMs: Long = System.currentTimeMillis(),
    val expiresAtEpochMs: Long? = null,
    val accountSubject: String? = null
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis(), skewMs: Long = 300_000L): Boolean {
        val expiry = expiresAtEpochMs ?: return false
        return nowMs >= (expiry - skewMs)
    }

    /** Safe string representation that never leaks tokens. */
    override fun toString(): String {
        return "OAuthTokenSet(tokenType=$tokenType, accessToken=[REDACTED], " +
            "hasRefreshToken=${!refreshToken.isNullOrBlank()}, " +
            "hasIdToken=${!idToken.isNullOrBlank()}, " +
            "scopesCount=${grantedScopes.size}, expiresAtEpochMs=$expiresAtEpochMs)"
    }
}

data class PendingAuthRequest(
    val providerId: String,
    val state: String,
    val codeVerifier: String,
    val nonce: String?,
    val redirectUri: String,
    val requestedScopes: List<String>,
    val authorizationUrl: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val expiresAtMs: Long = System.currentTimeMillis() + DEFAULT_TTL_MS
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs

    override fun toString(): String {
        return "PendingAuthRequest(providerId=$providerId, state=[REDACTED], " +
            "codeVerifier=[REDACTED], redirectUri=$redirectUri, scopesCount=${requestedScopes.size})"
    }

    companion object {
        const val DEFAULT_TTL_MS = 10 * 60 * 1000L
    }
}

sealed interface OAuthCallbackResult {
    data class Success(
        val providerId: String,
        val authorizationCode: String,
        val state: String,
        val pendingRequest: PendingAuthRequest
    ) : OAuthCallbackResult

    data class Failure(
        val providerId: String?,
        val error: OAuthError
    ) : OAuthCallbackResult
}

enum class OAuthErrorCode(val label: String) {
    USER_CANCELLED("Sign-in Cancelled"),
    ACCESS_DENIED("Permission Denied"),
    INVALID_REDIRECT_URI("Invalid Redirect URI"),
    STATE_MISMATCH("Security Check Failed"),
    SESSION_EXPIRED("Session Expired"),
    INVALID_SCOPE("Invalid Scope"),
    EXPIRED_TOKEN("Token Expired"),
    REVOKED_AUTHORIZATION("Authorization Revoked"),
    CLIENT_NOT_CONFIGURED("Client Setup Required"),
    BACKEND_REQUIRED("Backend Exchange Required"),
    APPROVAL_REQUIRED("Developer Approval Required"),
    NOT_SUPPORTED("OAuth Not Supported"),
    NETWORK_FAILURE("Network Failure"),
    PROVIDER_API_ERROR("Provider Error"),
    STORAGE_ERROR("Secure Storage Error"),
    UNKNOWN("Authentication Error")
}

data class OAuthError(
    val code: OAuthErrorCode,
    val message: String,
    val recoveryInstruction: String,
    val providerId: String? = null,
    val httpStatus: Int? = null
)

/**
 * Non-secret connection metadata record persisted in Room (`account_connections` table).
 */
data class AccountConnectionRecord(
    val providerId: String,
    val status: OAuthConnectionStatus,
    val accountLabel: String? = null,
    val accountEmail: String? = null,
    val grantedScopes: List<String> = emptyList(),
    val requestedScopes: List<String> = emptyList(),
    val connectedAtMs: Long? = null,
    val lastSyncAtMs: Long? = null,
    val tokenExpiresAtMs: Long? = null,
    val lastErrorCode: String? = null,
    val lastErrorMessage: String? = null,
    val recoveryInstruction: String? = null,
    val supportsRefresh: Boolean = false
)

data class AccountConnectionView(
    val config: OAuthProviderConfig,
    val record: AccountConnectionRecord,
    val isTokenExpired: Boolean,
    val hasStoredToken: Boolean
)

data class OAuthDashboardMetrics(
    val totalConnectedAccounts: Int = 0,
    val totalAvailableOAuthProviders: Int = 0,
    val totalConfiguredProviders: Int = 0,
    val accountsRequiringReconnection: Int = 0,
    val totalGrantedPermissions: Int = 0,
    val limitedOrApprovalCount: Int = 0,
    val unsupportedCount: Int = 0,
    val recentlyConnected: List<AccountConnectionView> = emptyList(),
    val healthLabel: String = "Idle",
    val healthScorePercent: Int = 100
)

data class AgentAccessDecision(
    val allowed: Boolean,
    val agentDomain: OAuthAgentDomain,
    val providerId: String,
    val grantedScopes: List<String>,
    val missingScopes: List<String>,
    val requiresUserApproval: Boolean,
    val reason: String
)

data class OAuthEndpointConfig(
    val backendExchangeUrl: String = "",
    val backendRefreshUrl: String = "",
    val backendRevokeUrl: String = "",
    private val exchangeUrlProvider: (() -> String)? = null,
    private val refreshUrlProvider: (() -> String)? = null,
    private val revokeUrlProvider: (() -> String)? = null
) {
    fun resolvedExchangeUrl(): String = (exchangeUrlProvider?.invoke() ?: backendExchangeUrl).trim()
    fun resolvedRefreshUrl(): String = (refreshUrlProvider?.invoke() ?: backendRefreshUrl).trim()
    fun resolvedRevokeUrl(): String = (revokeUrlProvider?.invoke() ?: backendRevokeUrl).trim()

    fun hasBackendExchange(): Boolean = resolvedExchangeUrl().startsWith("https://", ignoreCase = true)
    fun hasBackendRefresh(): Boolean = resolvedRefreshUrl().startsWith("https://", ignoreCase = true)
    fun hasBackendRevoke(): Boolean = resolvedRevokeUrl().startsWith("https://", ignoreCase = true)
}

package com.example.oauth

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Translates raw OAuth callback errors, HTTP failures, and network exceptions
 * into structured, safe, user-actionable OAuthError objects.
 * Automatically redacts tokens, auth codes, and secrets from error text.
 */
object OAuthErrorHandler {
    private val secretPatterns = listOf(
        Regex("(access_token|refresh_token|id_token|client_secret|code_verifier|authorization|bearer)\\s*[=:]\\s*[\"']?[^\\s&,;\"']+", RegexOption.IGNORE_CASE),
        Regex("Bearer\\s+[A-Za-z0-9\\-._~+/]+=*", RegexOption.IGNORE_CASE),
        Regex("ya29\\.[A-Za-z0-9\\-_]+"),
        Regex("gho_[A-Za-z0-9]+"),
        Regex("ghp_[A-Za-z0-9]+"),
        Regex("xox[bpars]-[A-Za-z0-9\\-]+")
    )

    fun redactSecrets(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var out = input
        secretPatterns.forEach { regex ->
            out = out!!.replace(regex, "[REDACTED]")
        }
        return out!!.take(260)
    }

    fun fromCallbackError(
        providerId: String?,
        errorParam: String,
        errorDescription: String?
    ): OAuthError {
        val safeDesc = redactSecrets(errorDescription).takeIf { it.isNotBlank() }
        return when (errorParam.lowercase()) {
            "access_denied" -> OAuthError(
                code = OAuthErrorCode.ACCESS_DENIED,
                message = safeDesc ?: "Authorization was declined in the provider sign-in screen.",
                recoveryInstruction = "Tap Connect again and approve the requested minimum permissions to link this account.",
                providerId = providerId
            )
            "cancelled", "canceled", "user_cancelled" -> OAuthError(
                code = OAuthErrorCode.USER_CANCELLED,
                message = "Sign-in was cancelled before finishing.",
                recoveryInstruction = "Tap Connect whenever you're ready to resume authorization.",
                providerId = providerId
            )
            "invalid_scope" -> OAuthError(
                code = OAuthErrorCode.INVALID_SCOPE,
                message = safeDesc ?: "The provider rejected one or more requested OAuth scopes.",
                recoveryInstruction = "Verify this scope is enabled in your provider developer console and matches app verification status.",
                providerId = providerId
            )
            "redirect_uri_mismatch", "invalid_redirect_uri" -> OAuthError(
                code = OAuthErrorCode.INVALID_REDIRECT_URI,
                message = safeDesc ?: "The redirect URI does not match the provider's registered callback.",
                recoveryInstruction = "Register exact redirect URI jarvisai://oauth/callback in the provider's OAuth app settings.",
                providerId = providerId
            )
            "invalid_client", "unauthorized_client" -> OAuthError(
                code = OAuthErrorCode.CLIENT_NOT_CONFIGURED,
                message = safeDesc ?: "Provider rejected the OAuth client configuration.",
                recoveryInstruction = "Check your public OAuth Client ID and ensure native/public PKCE flow is enabled.",
                providerId = providerId
            )
            else -> OAuthError(
                code = OAuthErrorCode.PROVIDER_API_ERROR,
                message = safeDesc ?: "Provider returned error: ${redactSecrets(errorParam)}.",
                recoveryInstruction = "Review the provider's app console settings and try connecting again.",
                providerId = providerId
            )
        }
    }

    fun fromHttpFailure(
        providerId: String,
        httpStatus: Int,
        oauthErrorField: String? = null,
        oauthDescription: String? = null
    ): OAuthError {
        val desc = redactSecrets(oauthDescription)
        val err = oauthErrorField?.lowercase().orEmpty()
        return when {
            err == "invalid_grant" -> OAuthError(
                code = OAuthErrorCode.REVOKED_AUTHORIZATION,
                message = desc.ifBlank { "Authorization code expired or access was revoked by the provider." },
                recoveryInstruction = "Tap Reconnect to sign in directly with the provider and issue a fresh session.",
                providerId = providerId,
                httpStatus = httpStatus
            )
            err == "invalid_scope" -> fromCallbackError(providerId, err, desc)
            err == "invalid_client" || err == "unauthorized_client" -> fromCallbackError(providerId, err, desc)
            httpStatus == 401 -> OAuthError(
                code = OAuthErrorCode.EXPIRED_TOKEN,
                message = desc.ifBlank { "Your session expired or was revoked (HTTP 401)." },
                recoveryInstruction = "Try Refresh Token, or tap Reconnect to re-authorize.",
                providerId = providerId,
                httpStatus = httpStatus
            )
            httpStatus == 403 -> OAuthError(
                code = OAuthErrorCode.ACCESS_DENIED,
                message = desc.ifBlank { "Provider denied access to this resource (HTTP 403)." },
                recoveryInstruction = "Confirm your account permissions, API plan tier, or organization admin consent.",
                providerId = providerId,
                httpStatus = httpStatus
            )
            httpStatus == 429 -> OAuthError(
                code = OAuthErrorCode.PROVIDER_API_ERROR,
                message = "Provider rate limit reached (HTTP 429).",
                recoveryInstruction = "Wait a moment and retry syncing or refreshing this connection.",
                providerId = providerId,
                httpStatus = httpStatus
            )
            httpStatus in 500..599 -> OAuthError(
                code = OAuthErrorCode.PROVIDER_API_ERROR,
                message = "Provider service is temporarily unavailable (HTTP $httpStatus).",
                recoveryInstruction = "Retry in a few minutes once the provider recovers.",
                providerId = providerId,
                httpStatus = httpStatus
            )
            else -> OAuthError(
                code = OAuthErrorCode.PROVIDER_API_ERROR,
                message = desc.ifBlank { "Token/API request failed (HTTP $httpStatus)." },
                recoveryInstruction = "Check provider status, Client ID, and redirect URI configuration, then retry.",
                providerId = providerId,
                httpStatus = httpStatus
            )
        }
    }

    fun fromException(providerId: String?, throwable: Throwable): OAuthError {
        val safeMsg = redactSecrets(throwable.message)
        return when (throwable) {
            is UnknownHostException -> OAuthError(
                code = OAuthErrorCode.NETWORK_FAILURE,
                message = "No internet connection or provider host could not be reached.",
                recoveryInstruction = "Reconnect to Wi-Fi or mobile data and try again.",
                providerId = providerId
            )
            is SocketTimeoutException -> OAuthError(
                code = OAuthErrorCode.NETWORK_FAILURE,
                message = "The provider took too long to respond.",
                recoveryInstruction = "Check your connection stability and tap Retry.",
                providerId = providerId
            )
            is IOException -> OAuthError(
                code = OAuthErrorCode.NETWORK_FAILURE,
                message = safeMsg.ifBlank { "Network error while communicating with the provider." },
                recoveryInstruction = "Verify network connectivity and retry.",
                providerId = providerId
            )
            else -> OAuthError(
                code = OAuthErrorCode.UNKNOWN,
                message = safeMsg.ifBlank { "Unexpected authentication error." },
                recoveryInstruction = "Cancel the current attempt and reconnect.",
                providerId = providerId
            )
        }
    }

    fun clientNotConfigured(config: OAuthProviderConfig): OAuthError = OAuthError(
        code = OAuthErrorCode.CLIENT_NOT_CONFIGURED,
        message = "${config.displayName} OAuth Client ID is not configured in this build.",
        recoveryInstruction = config.setupRequirement,
        providerId = config.providerId
    )

    fun backendRequired(config: OAuthProviderConfig): OAuthError = OAuthError(
        code = OAuthErrorCode.BACKEND_REQUIRED,
        message = "${config.displayName} requires a confidential client_secret exchange. Secrets are never shipped in this APK.",
        recoveryInstruction = "Set OAUTH_BACKEND_EXCHANGE_URL to your HTTPS token-exchange backend holding the provider client secret.",
        providerId = config.providerId
    )

    fun notSupported(config: OAuthProviderConfig): OAuthError = OAuthError(
        code = OAuthErrorCode.NOT_SUPPORTED,
        message = "${config.displayName} does not support official OAuth 2.0 in JARVIS.",
        recoveryInstruction = config.knownLimitations,
        providerId = config.providerId
    )

    fun userCancelled(providerId: String?): OAuthError = OAuthError(
        code = OAuthErrorCode.USER_CANCELLED,
        message = "Authorization was cancelled.",
        recoveryInstruction = "Tap Connect whenever you want to authenticate with this service.",
        providerId = providerId
    )
}

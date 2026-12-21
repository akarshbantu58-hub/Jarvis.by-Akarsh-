package com.example.oauth

import android.net.Uri
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Validates incoming OAuth 2.0 redirect URIs against an exact allowlist,
 * enforces single-use CSRF `state` matching, and rejects stale/replayed callbacks.
 */
class OAuthCallbackHandler(
    private val allowedRedirectUris: Set<String> = setOf(OAuthProviderConfig.DEFAULT_REDIRECT_URI),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val pendingByState = ConcurrentHashMap<String, PendingAuthRequest>()

    fun registerPendingRequest(request: PendingAuthRequest) {
        purgeExpired()
        // Keep only the latest pending request per provider to prevent stale replays
        pendingByState.entries.removeIf { it.value.providerId == request.providerId }
        pendingByState[request.state] = request
    }

    fun getPendingForProvider(providerId: String): PendingAuthRequest? {
        purgeExpired()
        return pendingByState.values.firstOrNull { it.providerId == providerId }
    }

    fun clearPendingForProvider(providerId: String) {
        pendingByState.entries.removeIf { it.value.providerId == providerId }
    }

    fun clearAllPending() {
        pendingByState.clear()
    }

    /** Strictly verifies scheme, host, and path (ignoring query/fragment parameters). */
    fun isRedirectUriValid(uriString: String): Boolean {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return isRedirectUriValid(parsed)
    }

    fun isRedirectUriValid(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path ?: ""
        val userInfo = uri.userInfo
        if (!userInfo.isNullOrEmpty()) return false

        return allowedRedirectUris.any { allowed ->
            val a = Uri.parse(allowed)
            val aScheme = a.scheme?.lowercase()
            val aHost = a.host?.lowercase()
            val aPath = a.path ?: ""
            scheme == aScheme && host == aHost && path == aPath &&
                (scheme == OAuthProviderConfig.DEFAULT_REDIRECT_SCHEME || scheme == "https")
        }
    }

    fun handleRedirect(uriString: String): OAuthCallbackResult {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return OAuthCallbackResult.Failure(
                providerId = null,
                error = OAuthError(
                    code = OAuthErrorCode.INVALID_REDIRECT_URI,
                    message = "Malformed redirect URI received.",
                    recoveryInstruction = "Ensure your OAuth app redirects to jarvisai://oauth/callback."
                )
            )
        return handleRedirect(uri)
    }

    fun handleRedirect(uri: Uri): OAuthCallbackResult {
        purgeExpired()
        if (!isRedirectUriValid(uri)) {
            return OAuthCallbackResult.Failure(
                providerId = null,
                error = OAuthError(
                    code = OAuthErrorCode.INVALID_REDIRECT_URI,
                    message = "Blocked redirect from untrusted URI destination.",
                    recoveryInstruction = "Configure exact redirect URI jarvisai://oauth/callback in your provider console."
                )
            )
        }

        val stateParam = uri.getQueryParameter("state")
        if (stateParam.isNullOrBlank()) {
            return OAuthCallbackResult.Failure(
                providerId = null,
                error = OAuthError(
                    code = OAuthErrorCode.STATE_MISMATCH,
                    message = "Redirect callback is missing the required security state token.",
                    recoveryInstruction = "Restart sign-in from JARVIS Connect."
                )
            )
        }

        // Single-use lookup using constant-time key verification
        val matchingKey = pendingByState.keys.firstOrNull { expected ->
            MessageDigest.isEqual(
                expected.toByteArray(Charsets.UTF_8),
                stateParam.toByteArray(Charsets.UTF_8)
            )
        } ?: return OAuthCallbackResult.Failure(
            providerId = null,
            error = OAuthError(
                code = OAuthErrorCode.STATE_MISMATCH,
                message = "Authorization state did not match or was already used.",
                recoveryInstruction = "For your security, stale or replayed callbacks are blocked. Start a new connection."
            )
        )

        val pending = pendingByState.remove(matchingKey)
            ?: return OAuthCallbackResult.Failure(
                providerId = null,
                error = OAuthError(
                    code = OAuthErrorCode.SESSION_EXPIRED,
                    message = "Pending authorization session expired.",
                    recoveryInstruction = "Tap Connect again to begin a fresh authorization flow."
                )
            )

        if (pending.isExpired(clockMs())) {
            return OAuthCallbackResult.Failure(
                providerId = pending.providerId,
                error = OAuthError(
                    code = OAuthErrorCode.SESSION_EXPIRED,
                    message = "Sign-in took longer than 10 minutes and expired.",
                    recoveryInstruction = "Tap Connect again to complete sign-in within 10 minutes.",
                    providerId = pending.providerId
                )
            )
        }

        val errorParam = uri.getQueryParameter("error")
        if (!errorParam.isNullOrBlank()) {
            val errorDesc = uri.getQueryParameter("error_description")
            return OAuthCallbackResult.Failure(
                providerId = pending.providerId,
                error = OAuthErrorHandler.fromCallbackError(pending.providerId, errorParam, errorDesc)
            )
        }

        val codeParam = uri.getQueryParameter("code")
        if (codeParam.isNullOrBlank()) {
            return OAuthCallbackResult.Failure(
                providerId = pending.providerId,
                error = OAuthError(
                    code = OAuthErrorCode.PROVIDER_API_ERROR,
                    message = "Provider callback did not include an authorization code.",
                    recoveryInstruction = "Confirm response_type=code is enabled for this OAuth client and try again.",
                    providerId = pending.providerId
                )
            )
        }

        return OAuthCallbackResult.Success(
            providerId = pending.providerId,
            authorizationCode = codeParam,
            state = stateParam,
            pendingRequest = pending
        )
    }

    private fun purgeExpired() {
        val now = clockMs()
        pendingByState.entries.removeIf { it.value.isExpired(now) }
    }
}

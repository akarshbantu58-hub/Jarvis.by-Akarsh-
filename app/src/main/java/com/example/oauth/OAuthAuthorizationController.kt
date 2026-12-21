package com.example.oauth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Result of a token exchange or refresh HTTP operation.
 */
sealed interface TokenExchangeResult {
    data class Success(val tokenSet: OAuthTokenSet) : TokenExchangeResult
    data class Failure(val error: OAuthError) : TokenExchangeResult
}

data class UserProfileInfo(
    val subject: String? = null,
    val displayName: String? = null,
    val email: String? = null
)

/**
 * Executes real OAuth 2.0 Authorization Code + PKCE flows, browser launches via
 * Custom Tabs / system browser, secure token exchange (or backend proxy for confidential clients),
 * OIDC/UserInfo profile validation, and official token revocation.
 *
 * Client secrets are NEVER included in this class or sent from the APK.
 */
class OAuthAuthorizationController(
    private val context: Context,
    private val callbackHandler: OAuthCallbackHandler,
    private val endpointConfig: OAuthEndpointConfig = OAuthEndpointConfig(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Builds a standards-compliant OAuth 2.0 / OIDC authorization URL and registers the
     * single-use pending state + PKCE verifier in OAuthCallbackHandler.
     */
    fun prepareAuthorizationRequest(
        config: OAuthProviderConfig,
        requestedScopes: List<String> = config.minimumScopes.map { it.scope }
    ): Result<PendingAuthRequest> {
        if (!config.supportsOAuth) {
            return Result.failure(OAuthConfigException(OAuthErrorHandler.notSupported(config)))
        }
        val clientId = config.resolvedClientId()
        if (clientId.isEmpty()) {
            return Result.failure(OAuthConfigException(OAuthErrorHandler.clientNotConfigured(config)))
        }
        if (config.backendRequiredForConfidentialExchange && !endpointConfig.hasBackendExchange()) {
            return Result.failure(OAuthConfigException(OAuthErrorHandler.backendRequired(config)))
        }
        if (!callbackHandler.isRedirectUriValid(config.redirectUri)) {
            return Result.failure(
                OAuthConfigException(
                    OAuthError(
                        code = OAuthErrorCode.INVALID_REDIRECT_URI,
                        message = "Configured redirect URI is not allowlisted.",
                        recoveryInstruction = "Use jarvisai://oauth/callback as the redirect URI.",
                        providerId = config.providerId
                    )
                )
            )
        }
        // Strictly ensure only known minimum scopes are requested unless explicitly permitted
        val allowed = config.allKnownScopeStrings()
        val sanitizedScopes = requestedScopes
            .map { it.trim() }
            .filter { it.isNotEmpty() && (allowed.isEmpty() || it in allowed) }
            .distinct()
        if (sanitizedScopes.isEmpty() && config.minimumScopes.isNotEmpty()) {
            return Result.failure(
                OAuthConfigException(
                    OAuthError(
                        code = OAuthErrorCode.INVALID_SCOPE,
                        message = "No valid OAuth scopes were selected for ${config.displayName}.",
                        recoveryInstruction = "Select the minimum required permissions and retry.",
                        providerId = config.providerId
                    )
                )
            )
        }

        val pkce = PKCEManager.generatePkcePair()
        val state = PKCEManager.generateState()
        val nonce = if (config.supportsOidc) PKCEManager.generateNonce() else null

        val uriBuilder = Uri.parse(config.authorizationEndpoint).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", config.redirectUri)
            .appendQueryParameter("state", state)

        if (sanitizedScopes.isNotEmpty()) {
            uriBuilder.appendQueryParameter("scope", sanitizedScopes.joinToString(config.scopeSeparator))
        }
        if (config.supportsPkce) {
            uriBuilder.appendQueryParameter("code_challenge", pkce.codeChallenge)
            uriBuilder.appendQueryParameter("code_challenge_method", pkce.method)
        }
        if (nonce != null) {
            uriBuilder.appendQueryParameter("nonce", nonce)
        }
        config.extraAuthParams.forEach { (k, v) ->
            uriBuilder.appendQueryParameter(k, v)
        }

        val authUrl = uriBuilder.build().toString()
        val now = clockMs()
        val pending = PendingAuthRequest(
            providerId = config.providerId,
            state = state,
            codeVerifier = pkce.codeVerifier,
            nonce = nonce,
            redirectUri = config.redirectUri,
            requestedScopes = sanitizedScopes,
            authorizationUrl = authUrl,
            createdAtMs = now,
            expiresAtMs = now + PendingAuthRequest.DEFAULT_TTL_MS
        )
        callbackHandler.registerPendingRequest(pending)
        return Result.success(pending)
    }

    /**
     * Opens the provider's official HTTPS authorization page in Custom Tabs (with safe fallback
     * to the default system browser). Never collects passwords inside JARVIS.
     */
    fun launchBrowserAuthorization(authorizationUrl: String): Result<Unit> = runCatching {
        val uri = Uri.parse(authorizationUrl)
        require(uri.scheme?.equals("https", ignoreCase = true) == true) {
            "Refusing to open non-HTTPS OAuth authorization URL."
        }
        val customTabIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val extras = Bundle().apply {
                putBinder("android.support.customtabs.extra.SESSION", null)
                putInt(
                    "android.support.customtabs.extra.TOOLBAR_COLOR",
                    ContextCompat.getColor(context, android.R.color.black)
                )
            }
            putExtras(extras)
        }
        context.startActivity(customTabIntent)
    }

    /**
     * Exchanges the authorization code for tokens using HTTPS POST.
     * Confidential providers are routed strictly to the configured HTTPS backend exchange URL.
     */
    suspend fun exchangeAuthorizationCode(
        config: OAuthProviderConfig,
        authorizationCode: String,
        pendingRequest: PendingAuthRequest
    ): TokenExchangeResult = withContext(Dispatchers.IO) {
        if (config.backendRequiredForConfidentialExchange) {
            if (!endpointConfig.hasBackendExchange()) {
                return@withContext TokenExchangeResult.Failure(OAuthErrorHandler.backendRequired(config))
            }
            return@withContext exchangeViaConfidentialBackend(config, authorizationCode, pendingRequest)
        }

        val formBuilder = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", authorizationCode)
            .add("redirect_uri", pendingRequest.redirectUri)
            .add("client_id", config.resolvedClientId())

        if (config.supportsPkce) {
            formBuilder.add("code_verifier", pendingRequest.codeVerifier)
        }

        val requestBuilder = Request.Builder()
            .url(config.tokenEndpoint)
            .post(formBuilder.build())
            .header("Accept", "application/json")
            .header("User-Agent", "JARVIS-AI-Android/1.0")

        if (config.useBasicAuthForTokenExchange) {
            // Installed public apps like Reddit send Basic base64(client_id:) with empty secret
            val basicCred = Base64.getEncoder()
                .encodeToString("${config.resolvedClientId()}:".toByteArray(Charsets.UTF_8))
            requestBuilder.header("Authorization", "Basic $basicCred")
        }

        executeTokenRequest(config, requestBuilder.build(), pendingRequest.requestedScopes, null)
    }

    suspend fun refreshAccessToken(
        config: OAuthProviderConfig,
        refreshToken: String,
        previousScopes: List<String>
    ): TokenExchangeResult = withContext(Dispatchers.IO) {
        if (!config.supportsRefreshToken || refreshToken.isBlank()) {
            return@withContext TokenExchangeResult.Failure(
                OAuthError(
                    code = OAuthErrorCode.EXPIRED_TOKEN,
                    message = "${config.displayName} does not have a valid refresh token.",
                    recoveryInstruction = "Tap Reconnect to sign in again directly with ${config.displayName}.",
                    providerId = config.providerId
                )
            )
        }

        if (config.backendRequiredForConfidentialExchange) {
            if (endpointConfig.hasBackendRefresh()) {
                return@withContext refreshViaConfidentialBackend(config, refreshToken, previousScopes)
            }
            return@withContext TokenExchangeResult.Failure(OAuthErrorHandler.backendRequired(config))
        }

        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("client_id", config.resolvedClientId())
            .build()

        val requestBuilder = Request.Builder()
            .url(config.tokenEndpoint)
            .post(form)
            .header("Accept", "application/json")
            .header("User-Agent", "JARVIS-AI-Android/1.0")

        if (config.useBasicAuthForTokenExchange) {
            val basicCred = Base64.getEncoder()
                .encodeToString("${config.resolvedClientId()}:".toByteArray(Charsets.UTF_8))
            requestBuilder.header("Authorization", "Basic $basicCred")
        }

        executeTokenRequest(config, requestBuilder.build(), previousScopes, refreshToken)
    }

    suspend fun fetchUserProfile(
        config: OAuthProviderConfig,
        accessToken: String
    ): Result<UserProfileInfo> = withContext(Dispatchers.IO) {
        val url = config.userInfoEndpoint ?: return@withContext Result.success(UserProfileInfo())
        runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/json")
                .header("User-Agent", "JARVIS-AI-Android/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw OAuthConfigException(OAuthErrorHandler.fromHttpFailure(config.providerId, resp.code))
                }
                val root = json.parseToJsonElement(body).jsonObject
                val dataNode = root["data"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: root
                UserProfileInfo(
                    subject = dataNode["sub"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["id"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["gid"]?.jsonPrimitive?.contentOrNull,
                    displayName = dataNode["name"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["displayName"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["login"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["username"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["handle"]?.jsonPrimitive?.contentOrNull,
                    email = dataNode["email"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["mail"]?.jsonPrimitive?.contentOrNull
                        ?: dataNode["userPrincipalName"]?.jsonPrimitive?.contentOrNull
                )
            }
        }
    }

    /** Best-effort official token revocation call (never leaks tokens or throws). */
    suspend fun revokeToken(
        config: OAuthProviderConfig,
        token: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (config.backendRequiredForConfidentialExchange && endpointConfig.hasBackendRevoke()) {
            return@withContext runCatching {
                val payload = """{"providerId":${jsonString(config.providerId)},"token":${jsonString(token)}}"""
                val req = Request.Builder()
                    .url(endpointConfig.resolvedRevokeUrl())
                    .post(payload.toRequestBody(JSON_MEDIA))
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }
        val revokeUrl = config.revocationEndpoint ?: return@withContext false
        runCatching {
            val form = FormBody.Builder()
                .add("token", token)
                .add("client_id", config.resolvedClientId())
                .build()
            val req = Request.Builder()
                .url(revokeUrl)
                .post(form)
                .header("Accept", "application/json")
                .header("User-Agent", "JARVIS-AI-Android/1.0")
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun exchangeViaConfidentialBackend(
        config: OAuthProviderConfig,
        code: String,
        pending: PendingAuthRequest
    ): TokenExchangeResult {
        val bodyJson = buildString {
            append('{')
            append("\"providerId\":").append(jsonString(config.providerId)).append(',')
            append("\"code\":").append(jsonString(code)).append(',')
            append("\"redirectUri\":").append(jsonString(pending.redirectUri)).append(',')
            append("\"codeVerifier\":").append(jsonString(pending.codeVerifier))
            append('}')
        }
        val req = Request.Builder()
            .url(endpointConfig.resolvedExchangeUrl())
            .post(bodyJson.toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .build()
        return executeTokenRequest(config, req, pending.requestedScopes, null)
    }

    private fun refreshViaConfidentialBackend(
        config: OAuthProviderConfig,
        refreshToken: String,
        previousScopes: List<String>
    ): TokenExchangeResult {
        val bodyJson = buildString {
            append('{')
            append("\"providerId\":").append(jsonString(config.providerId)).append(',')
            append("\"refreshToken\":").append(jsonString(refreshToken))
            append('}')
        }
        val req = Request.Builder()
            .url(endpointConfig.resolvedRefreshUrl())
            .post(bodyJson.toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .build()
        return executeTokenRequest(config, req, previousScopes, refreshToken)
    }

    private fun executeTokenRequest(
        config: OAuthProviderConfig,
        request: Request,
        fallbackScopes: List<String>,
        fallbackRefreshToken: String?
    ): TokenExchangeResult {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()

                if (!response.isSuccessful) {
                    val errField = obj?.get("error")?.jsonPrimitive?.contentOrNull
                    val errDesc = obj?.get("error_description")?.jsonPrimitive?.contentOrNull
                        ?: obj?.get("message")?.jsonPrimitive?.contentOrNull
                    return TokenExchangeResult.Failure(
                        OAuthErrorHandler.fromHttpFailure(config.providerId, response.code, errField, errDesc)
                    )
                }

                // Some providers (e.g. Slack) return HTTP 200 with ok:false
                val okFlag = obj?.get("ok")?.jsonPrimitive?.contentOrNull
                if (okFlag == "false") {
                    val errField = obj["error"]?.jsonPrimitive?.contentOrNull ?: "provider_error"
                    return TokenExchangeResult.Failure(
                        OAuthErrorHandler.fromHttpFailure(config.providerId, 400, errField, errField)
                    )
                }

                val accessToken = obj?.get("access_token")?.jsonPrimitive?.contentOrNull
                if (accessToken.isNullOrBlank()) {
                    return TokenExchangeResult.Failure(
                        OAuthError(
                            code = OAuthErrorCode.PROVIDER_API_ERROR,
                            message = "${config.displayName} token response did not contain an access token.",
                            recoveryInstruction = "Verify provider OAuth configuration and retry.",
                            providerId = config.providerId
                        )
                    )
                }

                val refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull ?: fallbackRefreshToken
                val idToken = obj["id_token"]?.jsonPrimitive?.contentOrNull
                val tokenType = obj["token_type"]?.jsonPrimitive?.contentOrNull ?: "Bearer"
                val expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull
                val scopeRaw = obj["scope"]?.jsonPrimitive?.contentOrNull
                val parsedScopes = scopeRaw
                    ?.split(' ', ',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    ?.takeIf { it.isNotEmpty() }
                    ?: fallbackScopes

                val now = clockMs()
                val tokenSet = OAuthTokenSet(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    idToken = idToken,
                    tokenType = tokenType,
                    grantedScopes = parsedScopes,
                    issuedAtEpochMs = now,
                    expiresAtEpochMs = expiresInSec?.let { now + (it * 1000L) }
                )
                TokenExchangeResult.Success(tokenSet)
            }
        } catch (t: Throwable) {
            TokenExchangeResult.Failure(OAuthErrorHandler.fromException(config.providerId, t))
        }
    }

    private fun jsonString(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
        return "\"$escaped\""
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }
}

class OAuthConfigException(val oauthError: OAuthError) : Exception(oauthError.message)

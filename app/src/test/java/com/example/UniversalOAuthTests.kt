package com.example

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.database.JarvisDatabase
import com.example.oauth.AccountConnectionDatabase
import com.example.oauth.AccountDisconnectManager
import com.example.oauth.AccountPermissionManager
import com.example.oauth.AesGcmTokenCipher
import com.example.oauth.AuthMethodType
import com.example.oauth.OAuthAgentDomain
import com.example.oauth.OAuthAuthorizationController
import com.example.oauth.OAuthCallbackHandler
import com.example.oauth.OAuthCallbackResult
import com.example.oauth.OAuthConnectionStatus
import com.example.oauth.OAuthEndpointConfig
import com.example.oauth.OAuthErrorCode
import com.example.oauth.OAuthErrorHandler
import com.example.oauth.OAuthProviderCategory
import com.example.oauth.OAuthProviderConfig
import com.example.oauth.OAuthProviderRegistry
import com.example.oauth.OAuthRedirectActivity
import com.example.oauth.OAuthScopeDefinition
import com.example.oauth.OAuthTokenSet
import com.example.oauth.PKCEManager
import com.example.oauth.PendingAuthRequest
import com.example.oauth.SecureTokenManager
import com.example.oauth.TokenRefreshManager
import com.example.oauth.UniversalOAuthManager
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UniversalOAuthTests {

    private lateinit var context: Context
    private lateinit var db: JarvisDatabase
    private lateinit var connectionDb: AccountConnectionDatabase
    private lateinit var tokenManager: SecureTokenManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        connectionDb = AccountConnectionDatabase(db.accountConnectionDao())
        tokenManager = SecureTokenManager(
            context = context,
            cipher = AesGcmTokenCipher(),
            prefsName = "test_secure_oauth_tokens"
        )
        tokenManager.clearAllTokens()
    }

    @After
    fun tearDown() {
        tokenManager.clearAllTokens()
        db.close()
    }

    private fun fakeHttpClient(handler: (okhttp3.Request) -> Pair<Int, String>): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val (code, body) = handler(req)
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    private fun buildManager(
        clockMs: () -> Long = { 1_700_000_000_000L },
        clientId: String = "test_public_client_id",
        endpointConfig: OAuthEndpointConfig = OAuthEndpointConfig(),
        httpClient: OkHttpClient = fakeHttpClient { 200 to "{}" }
    ): UniversalOAuthManager {
        val registry = OAuthProviderRegistry(
            OAuthProviderRegistry.defaultProviders(
                googleClientId = { clientId },
                microsoftClientId = { clientId },
                notionClientId = { clientId },
                githubClientId = { clientId },
                gitlabClientId = { clientId },
                dropboxClientId = { clientId },
                spotifyClientId = { clientId }
            )
        )
        val callbackHandler = OAuthCallbackHandler(clockMs = clockMs)
        val authController = OAuthAuthorizationController(
            context = context,
            callbackHandler = callbackHandler,
            endpointConfig = endpointConfig,
            httpClient = httpClient,
            clockMs = clockMs
        )
        val refreshManager = TokenRefreshManager(
            registry = registry,
            tokenManager = tokenManager,
            connectionDb = connectionDb,
            authController = authController,
            clockMs = clockMs
        )
        val permissionManager = AccountPermissionManager(
            registry = registry,
            tokenManager = tokenManager,
            connectionDb = connectionDb,
            clockMs = clockMs
        )
        val disconnectManager = AccountDisconnectManager(
            registry = registry,
            tokenManager = tokenManager,
            connectionDb = connectionDb,
            callbackHandler = callbackHandler,
            authController = authController
        )
        return UniversalOAuthManager(
            registry = registry,
            authController = authController,
            callbackHandler = callbackHandler,
            tokenManager = tokenManager,
            tokenRefreshManager = refreshManager,
            connectionDb = connectionDb,
            permissionManager = permissionManager,
            disconnectManager = disconnectManager,
            clockMs = clockMs
        )
    }

    // =========================================================================
    // 1. PKCE Generation & Verification
    // =========================================================================
    @Test
    fun pkce_generatesValidRfc7636PairAndVerifiesChallenge() {
        val pairA = PKCEManager.generatePkcePair()
        val pairB = PKCEManager.generatePkcePair()

        assertEquals("S256", pairA.method)
        assertTrue(PKCEManager.isValidVerifier(pairA.codeVerifier))
        assertTrue(pairA.codeVerifier.length in 43..128)
        assertNotEquals(pairA.codeVerifier, pairB.codeVerifier)
        assertTrue(PKCEManager.verifyCodeChallenge(pairA.codeVerifier, pairA.codeChallenge))
        assertFalse(PKCEManager.verifyCodeChallenge(pairB.codeVerifier, pairA.codeChallenge))
        assertFalse(pairA.toString().contains(pairA.codeVerifier))
    }

    // =========================================================================
    // 2. Redirect URI Validation & CSRF State Protection
    // =========================================================================
    @Test
    fun redirectValidation_blocksTamperedUrisAndReplayedStates() {
        val now = 1_700_000_000_000L
        val handler = OAuthCallbackHandler(clockMs = { now })

        assertTrue(handler.isRedirectUriValid("jarvisai://oauth/callback?code=abc&state=xyz"))
        assertFalse(handler.isRedirectUriValid("evil://oauth/callback?code=abc&state=xyz"))
        assertFalse(handler.isRedirectUriValid("jarvisai://wronghost/callback?code=abc&state=xyz"))
        assertFalse(handler.isRedirectUriValid("jarvisai://oauth/wrongpath?code=abc&state=xyz"))
        assertFalse(handler.isRedirectUriValid("jarvisai://user@oauth/callback?code=abc&state=xyz"))

        val pending = PendingAuthRequest(
            providerId = "google_drive",
            state = "state_secret_123",
            codeVerifier = PKCEManager.generateCodeVerifier(),
            nonce = "nonce_1",
            redirectUri = OAuthProviderConfig.DEFAULT_REDIRECT_URI,
            requestedScopes = listOf("openid", "email"),
            authorizationUrl = "https://accounts.google.com/o/oauth2/v2/auth",
            createdAtMs = now,
            expiresAtMs = now + 60_000L
        )
        handler.registerPendingRequest(pending)

        // Mismatched state blocked
        val badState = handler.handleRedirect("jarvisai://oauth/callback?code=auth_1&state=wrong")
        assertTrue(badState is OAuthCallbackResult.Failure)
        assertEquals(OAuthErrorCode.STATE_MISMATCH, (badState as OAuthCallbackResult.Failure).error.code)

        // First valid callback succeeds
        val ok = handler.handleRedirect("jarvisai://oauth/callback?code=auth_1&state=state_secret_123")
        assertTrue(ok is OAuthCallbackResult.Success)
        assertEquals("auth_1", (ok as OAuthCallbackResult.Success).authorizationCode)

        // Replayed callback with same state blocked
        val replay = handler.handleRedirect("jarvisai://oauth/callback?code=auth_1&state=state_secret_123")
        assertTrue(replay is OAuthCallbackResult.Failure)
        assertEquals(OAuthErrorCode.STATE_MISMATCH, (replay as OAuthCallbackResult.Failure).error.code)
    }

    // =========================================================================
    // 3. Token Encryption & Secret Redaction
    // =========================================================================
    @Test
    fun tokenEncryption_neverStoresPlaintextAndRedactsToString() {
        val secretAccess = "ya29.super_secret_access_token_987654"
        val secretRefresh = "1//0g_super_secret_refresh_token_123"
        val tokens = OAuthTokenSet(
            accessToken = secretAccess,
            refreshToken = secretRefresh,
            grantedScopes = listOf("openid", "https://www.googleapis.com/auth/drive.file"),
            expiresAtEpochMs = 1_700_003_600_000L
        )

        assertTrue(tokenManager.saveTokenSet("google_drive", tokens).isSuccess)
        val rawStored = tokenManager.getRawEncryptedValueForVerification("google_drive")
        assertNotNull(rawStored)
        assertTrue(rawStored!!.startsWith("jce1:"))
        assertFalse(rawStored.contains(secretAccess))
        assertFalse(rawStored.contains(secretRefresh))
        assertFalse(tokens.toString().contains(secretAccess))

        val loaded = tokenManager.getTokenSet("google_drive")
        assertNotNull(loaded)
        assertEquals(secretAccess, loaded!!.accessToken)
        assertEquals(secretRefresh, loaded.refreshToken)

        // Verify error handler redacts leaked tokens
        val redacted = OAuthErrorHandler.redactSecrets("Failed with Bearer ya29.abc_123 and access_token=tok_999")
        assertFalse(redacted.contains("ya29.abc_123"))
        assertFalse(redacted.contains("tok_999"))
    }

    // =========================================================================
    // 4. End-to-End OAuth 2.0 Login Flow (Code + PKCE + UserInfo)
    // =========================================================================
    @Test
    fun oauthLogin_completesPkceCodeExchangeAndProfileValidation() = runTest {
        var now = 1_700_000_000_000L
        var sawCodeVerifier = false
        val client = fakeHttpClient { req ->
            when {
                req.url.toString().contains("oauth2.googleapis.com/token") -> {
                    val buf = okio.Buffer()
                    req.body?.writeTo(buf)
                    val bodyStr = buf.readUtf8()
                    sawCodeVerifier = bodyStr.contains("code_verifier=")
                    200 to """{"access_token":"tok_drive_ok","refresh_token":"ref_drive_ok","expires_in":3600,"scope":"openid email https://www.googleapis.com/auth/drive.file"}"""
                }
                req.url.toString().contains("userinfo") -> {
                    200 to """{"sub":"user_42","name":"Alex Rivera","email":"alex@example.com"}"""
                }
                else -> 404 to "{}"
            }
        }
        val manager = buildManager(clockMs = { now }, httpClient = client)

        val beginRes = manager.beginConnection("google_drive", launchBrowser = false)
        assertTrue(beginRes.isSuccess)
        val pending = beginRes.getOrThrow()
        assertTrue(pending.authorizationUrl.contains("code_challenge_method=S256"))
        assertTrue(pending.authorizationUrl.contains("drive.file"))

        val callbackUri = Uri.parse(
            "jarvisai://oauth/callback?code=code_xyz&state=${pending.state}"
        )
        val result = manager.handleRedirectUri(callbackUri)
        assertTrue(result.isSuccess)
        assertTrue(sawCodeVerifier)

        val record = result.getOrThrow()
        assertEquals(OAuthConnectionStatus.CONNECTED, record.status)
        assertEquals("alex@example.com", record.accountEmail)
        assertEquals(3, record.grantedScopes.size)
        assertEquals(1, manager.dashboardMetrics.value.totalConnectedAccounts)
    }

    // =========================================================================
    // 5. Token Refresh & Expired/Revoked Handling
    // =========================================================================
    @Test
    fun tokenRefresh_rotatesExpiringTokenAndHandlesInvalidGrant() = runTest {
        var now = 1_700_000_000_000L
        var returnRevoked = false
        val client = fakeHttpClient {
            if (returnRevoked) {
                400 to """{"error":"invalid_grant","error_description":"Token revoked by user"}"""
            } else {
                200 to """{"access_token":"rotated_access","refresh_token":"rotated_refresh","expires_in":7200,"scope":"openid email https://www.googleapis.com/auth/drive.file"}"""
            }
        }
        val manager = buildManager(clockMs = { now }, httpClient = client)
        tokenManager.saveTokenSet(
            "google_drive",
            OAuthTokenSet(
                accessToken = "old_access",
                refreshToken = "old_refresh",
                grantedScopes = listOf("openid", "email", "https://www.googleapis.com/auth/drive.file"),
                expiresAtEpochMs = now + 120_000L // within 5-min skew window
            )
        )
        connectionDb.upsert(
            com.example.oauth.AccountConnectionRecord(
                providerId = "google_drive",
                status = OAuthConnectionStatus.CONNECTED,
                grantedScopes = listOf("openid", "email", "https://www.googleapis.com/auth/drive.file"),
                supportsRefresh = true,
                tokenExpiresAtMs = now + 120_000L
            )
        )

        val refreshed = manager.refreshSession("google_drive")
        assertTrue(refreshed.isSuccess)
        assertEquals("rotated_access", refreshed.getOrThrow().accessToken)

        // Advance past expiry and simulate revocation
        now += 8_000_000L
        returnRevoked = true
        val revokedRes = manager.refreshSession("google_drive")
        assertTrue(revokedRes.isFailure)
        assertEquals(
            OAuthConnectionStatus.RECONNECT_REQUIRED,
            connectionDb.getByProviderId("google_drive")?.status
        )
    }

    // =========================================================================
    // 6. Permission Restrictions & AI Agent Boundaries
    // =========================================================================
    @Test
    fun permissionManager_enforcesAgentDomainMinimumScopesAndApproval() = runTest {
        val now = 1_700_000_000_000L
        val manager = buildManager(clockMs = { now })

        // Connected Google Drive with drive.file (read-only/selected files)
        tokenManager.saveTokenSet(
            "google_drive",
            OAuthTokenSet(
                accessToken = "drive_tok",
                grantedScopes = listOf("openid", "email", "https://www.googleapis.com/auth/drive.file"),
                expiresAtEpochMs = now + 3_600_000L
            )
        )
        connectionDb.upsert(
            com.example.oauth.AccountConnectionRecord(
                providerId = "google_drive",
                status = OAuthConnectionStatus.CONNECTED,
                grantedScopes = listOf("openid", "email", "https://www.googleapis.com/auth/drive.file")
            )
        )

        // Research Agent allowed with granted minimum scope
        val okDecision = manager.checkAgentAccess(
            agentDomain = OAuthAgentDomain.RESEARCH,
            providerId = "google_drive",
            requiredScopes = listOf("https://www.googleapis.com/auth/drive.file"),
            isExternalWriteAction = false
        )
        assertTrue(okDecision.allowed)
        assertFalse(okDecision.requiresUserApproval)

        // Development Agent blocked from Google Drive
        val wrongAgent = manager.checkAgentAccess(
            agentDomain = OAuthAgentDomain.DEVELOPMENT,
            providerId = "google_drive",
            requiredScopes = listOf("https://www.googleapis.com/auth/drive.file")
        )
        assertFalse(wrongAgent.allowed)

        // Broad ungranted scope blocked
        val missingScope = manager.checkAgentAccess(
            agentDomain = OAuthAgentDomain.RESEARCH,
            providerId = "google_drive",
            requiredScopes = listOf("https://www.googleapis.com/auth/drive.readonly")
        )
        assertFalse(missingScope.allowed)
        assertTrue(missingScope.missingScopes.contains("https://www.googleapis.com/auth/drive.readonly"))

        // External write requires explicit approval
        val writeDecision = manager.checkAgentAccess(
            agentDomain = OAuthAgentDomain.RESEARCH,
            providerId = "google_drive",
            requiredScopes = listOf("https://www.googleapis.com/auth/drive.file"),
            isExternalWriteAction = true
        )
        assertTrue(writeDecision.allowed)
        assertTrue(writeDecision.requiresUserApproval)
    }

    // =========================================================================
    // 7. Confidential Backend Requirement & No Fake Connections
    // =========================================================================
    @Test
    fun confidentialProvider_blocksDirectClientSecretExchangeWhenBackendUnset() = runTest {
        val manager = buildManager(endpointConfig = OAuthEndpointConfig())
        val notionRes = manager.beginConnection("notion", launchBrowser = false)
        assertTrue(notionRes.isFailure)
        assertEquals(OAuthConnectionStatus.LIMITED, connectionDb.getByProviderId("notion")?.status)
        assertEquals(0, manager.dashboardMetrics.value.totalConnectedAccounts)
    }

    // =========================================================================
    // 8. Account Disconnection (Revoke + Unconditional Wipe)
    // =========================================================================
    @Test
    fun disconnect_attemptsRevokeAndAlwaysWipesLocalTokensAndMetadata() = runTest {
        val revokeCalls = AtomicInteger(0)
        val client = fakeHttpClient { req ->
            if (req.url.toString().contains("revoke")) {
                revokeCalls.incrementAndGet()
                200 to "{}"
            } else 200 to "{}"
        }
        val manager = buildManager(httpClient = client)
        tokenManager.saveTokenSet(
            "google_drive",
            OAuthTokenSet(accessToken = "tok", refreshToken = "ref", grantedScopes = listOf("openid"))
        )
        connectionDb.upsert(
            com.example.oauth.AccountConnectionRecord("google_drive", OAuthConnectionStatus.CONNECTED)
        )

        val res = manager.disconnect("google_drive")
        assertTrue(res.remoteRevoked)
        assertTrue(res.localWiped)
        assertEquals(1, revokeCalls.get())
        assertNull(tokenManager.getTokenSet("google_drive"))
        assertNull(connectionDb.getByProviderId("google_drive"))
    }

    // =========================================================================
    // 9. Provider Failures & Expired Session Metrics
    // =========================================================================
    @Test
    fun providerErrors_mapAccessDeniedAndInvalidScopeWithRecoveryInstructions() = runTest {
        val deniedErr = OAuthErrorHandler.fromCallbackError("google_gmail", "access_denied", "User cancelled")
        assertEquals(OAuthErrorCode.ACCESS_DENIED, deniedErr.code)
        assertTrue(deniedErr.recoveryInstruction.isNotBlank())

        val rateLimitErr = OAuthErrorHandler.fromHttpFailure("github", 429)
        assertEquals(OAuthErrorCode.PROVIDER_API_ERROR, rateLimitErr.code)

        var now = 1_700_000_000_000L
        val manager = buildManager(clockMs = { now })

        // Save an already-expired non-refreshable session
        tokenManager.saveTokenSet(
            "google_drive",
            OAuthTokenSet(
                accessToken = "expired_tok",
                refreshToken = null,
                expiresAtEpochMs = now - 5_000L
            )
        )
        connectionDb.upsert(
            com.example.oauth.AccountConnectionRecord(
                providerId = "google_drive",
                status = OAuthConnectionStatus.CONNECTED,
                supportsRefresh = false
            )
        )
        manager.refreshDashboardState()
        val updated = connectionDb.getByProviderId("google_drive")
        assertEquals(OAuthConnectionStatus.RECONNECT_REQUIRED, updated?.status)
        assertEquals(1, manager.dashboardMetrics.value.accountsRequiringReconnection)
        assertEquals(0, manager.dashboardMetrics.value.totalConnectedAccounts)
    }

    // =========================================================================
    // 10. Registry Honesty & Manifest Redirect Activity Check
    // =========================================================================
    @Test
    fun registryAndManifest_includeAllProviderCategoriesAndNeverCountUnsupported() = runTest {
        val registry = OAuthProviderRegistry(OAuthProviderRegistry.defaultProviders())
        val categories = registry.getAll().map { it.category }.toSet()
        assertTrue(OAuthProviderCategory.GOOGLE in categories)
        assertTrue(OAuthProviderCategory.MICROSOFT in categories)
        assertTrue(OAuthProviderCategory.PRODUCTIVITY in categories)
        assertTrue(OAuthProviderCategory.DEVELOPMENT in categories)
        assertTrue(OAuthProviderCategory.CREATIVE_BUSINESS in categories)
        assertTrue(OAuthProviderCategory.SOCIAL in categories)

        val banking = registry.getById("banking_upi")
        assertNotNull(banking)
        assertFalse(banking!!.supportsOAuth)
        assertEquals(AuthMethodType.NOT_SUPPORTED_SECURITY, banking.authMethod)

        val manager = buildManager()
        manager.refreshDashboardState()
        assertEquals(0, manager.dashboardMetrics.value.totalConnectedAccounts)
        assertTrue(manager.dashboardMetrics.value.unsupportedCount >= 1)

        // Verify OAuthRedirectActivity is registered in AndroidManifest
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, OAuthRedirectActivity::class.java),
            0
        )
        assertTrue(info.exported)
    }

    @Test
    fun runtimeConfigStore_validatesHttpsAndMapsAppRegistryEntries() {
        val store = com.example.oauth.OAuthRuntimeConfigStore(context, "test_oauth_pub_cfg")
        store.clearAll()

        // Group key shares public Client ID across Google / Microsoft suites
        assertEquals("google", com.example.oauth.OAuthRuntimeConfigStore.clientGroupKeyFor("google_gmail"))
        assertEquals("google", com.example.oauth.OAuthRuntimeConfigStore.clientGroupKeyFor("google_drive"))
        assertEquals("microsoft", com.example.oauth.OAuthRuntimeConfigStore.clientGroupKeyFor("microsoft_outlook"))
        assertEquals("notion", com.example.oauth.OAuthRuntimeConfigStore.clientGroupKeyFor("notion"))

        store.setPublicClientId("google", "my-public-google-id.apps.googleusercontent.com")
        assertEquals("my-public-google-id.apps.googleusercontent.com", store.getPublicClientId("google"))

        // Reject insecure http:// confidential backend URL
        assertTrue(store.setBackendExchangeUrl("http://insecure.example.com/exchange").isFailure)
        assertTrue(store.setBackendExchangeUrl("https://secure.example.com/oauth/exchange").isSuccess)
        assertEquals("https://secure.example.com/oauth/exchange", store.getBackendExchangeUrl())

        // Dynamic endpoint resolution reads live provider lambda
        val dynEndpoints = OAuthEndpointConfig(exchangeUrlProvider = { store.getBackendExchangeUrl() })
        assertTrue(dynEndpoints.hasBackendExchange())
        assertEquals("https://secure.example.com/oauth/exchange", dynEndpoints.resolvedExchangeUrl())

        // findForApp matches popular apps by ID, package name, or display name
        val registry = OAuthProviderRegistry(OAuthProviderRegistry.defaultProviders())
        assertEquals("google_gmail", registry.findForApp("gmail", "com.google.android.gm", "Gmail")?.providerId)
        assertEquals("google_drive", registry.findForApp("google_drive", "com.google.android.apps.docs", "Google Drive")?.providerId)
        assertEquals("notion", registry.findForApp("notion", "notion.id", "Notion")?.providerId)
        assertEquals("spotify", registry.findForApp("spotify", "com.spotify.music", "Spotify")?.providerId)
        assertEquals("github", registry.findForApp("gh_app", "com.github.android", "GitHub")?.providerId)
        assertNull(registry.findForApp("vlc_player", "org.videolan.vlc", "VLC"))
        store.clearAll()
    }
}

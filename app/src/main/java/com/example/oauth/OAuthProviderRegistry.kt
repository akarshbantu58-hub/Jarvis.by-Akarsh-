package com.example.oauth

import com.example.BuildConfig

/**
 * Modular registry of official OAuth 2.0 / OpenID Connect providers and documented
 * non-OAuth limitations. Zero client secrets are stored in the APK.
 * Public client IDs are optionally injected via BuildConfig (from environment / .env)
 * without hardcoding credentials.
 */
class OAuthProviderRegistry(
    initialProviders: List<OAuthProviderConfig> = defaultProviders()
) {
    private val providers = LinkedHashMap<String, OAuthProviderConfig>()

    init {
        initialProviders.forEach { providers[it.providerId] = it }
    }

    fun getAll(): List<OAuthProviderConfig> = providers.values.toList()

    fun getById(providerId: String): OAuthProviderConfig? = providers[providerId]

    fun getByCategory(category: OAuthProviderCategory): List<OAuthProviderConfig> =
        providers.values.filter { it.category == category }

    fun getOAuthCapableProviders(): List<OAuthProviderConfig> =
        providers.values.filter { it.supportsOAuth }

    fun getByAgentDomain(domain: OAuthAgentDomain): List<OAuthProviderConfig> =
        providers.values.filter { domain in it.agentDomains }

    /** Allows adding future OAuth providers modularly without touching core auth logic. */
    fun registerProvider(config: OAuthProviderConfig) {
        providers[config.providerId] = config
    }

    fun findByLinkedAppId(appId: String): OAuthProviderConfig? =
        providers.values.firstOrNull { it.linkedAppRegistryId == appId }

    fun findByPackageName(packageName: String): OAuthProviderConfig? =
        providers.values.firstOrNull { it.packageName == packageName }

    fun findForApp(appId: String, packageName: String, appName: String): OAuthProviderConfig? {
        findByLinkedAppId(appId)?.let { return it }
        findByPackageName(packageName)?.let { return it }
        val normalizedApp = appName.trim().lowercase()
        if (normalizedApp.isNotEmpty()) {
            providers.values.firstOrNull {
                val p = it.displayName.lowercase()
                p == normalizedApp || p.startsWith(normalizedApp) || normalizedApp.startsWith(p.substringBefore(" ("))
            }?.let { return it }
        }
        return null
    }

    companion object {
        private const val GOOGLE_AUTH = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val GOOGLE_TOKEN = "https://oauth2.googleapis.com/token"
        private const val GOOGLE_REVOKE = "https://oauth2.googleapis.com/revoke"
        private const val GOOGLE_USERINFO = "https://openidconnect.googleapis.com/v1/userinfo"

        private const val MS_AUTH = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
        private const val MS_TOKEN = "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        private const val MS_GRAPH_ME = "https://graph.microsoft.com/v1.0/me"

        private fun safeConfig(getter: () -> String): () -> String = {
            runCatching { getter() }.getOrDefault("")
        }

        fun defaultProviders(
            googleClientId: () -> String = safeConfig { BuildConfig.OAUTH_GOOGLE_CLIENT_ID },
            microsoftClientId: () -> String = safeConfig { BuildConfig.OAUTH_MICROSOFT_CLIENT_ID },
            notionClientId: () -> String = safeConfig { BuildConfig.OAUTH_NOTION_CLIENT_ID },
            trelloClientId: () -> String = safeConfig { BuildConfig.OAUTH_TRELLO_CLIENT_ID },
            asanaClientId: () -> String = safeConfig { BuildConfig.OAUTH_ASANA_CLIENT_ID },
            slackClientId: () -> String = safeConfig { BuildConfig.OAUTH_SLACK_CLIENT_ID },
            discordClientId: () -> String = safeConfig { BuildConfig.OAUTH_DISCORD_CLIENT_ID },
            githubClientId: () -> String = safeConfig { BuildConfig.OAUTH_GITHUB_CLIENT_ID },
            gitlabClientId: () -> String = safeConfig { BuildConfig.OAUTH_GITLAB_CLIENT_ID },
            canvaClientId: () -> String = safeConfig { BuildConfig.OAUTH_CANVA_CLIENT_ID },
            figmaClientId: () -> String = safeConfig { BuildConfig.OAUTH_FIGMA_CLIENT_ID },
            dropboxClientId: () -> String = safeConfig { BuildConfig.OAUTH_DROPBOX_CLIENT_ID },
            spotifyClientId: () -> String = safeConfig { BuildConfig.OAUTH_SPOTIFY_CLIENT_ID },
            redditClientId: () -> String = safeConfig { BuildConfig.OAUTH_REDDIT_CLIENT_ID },
            linkedinClientId: () -> String = safeConfig { BuildConfig.OAUTH_LINKEDIN_CLIENT_ID },
            xClientId: () -> String = safeConfig { BuildConfig.OAUTH_X_CLIENT_ID }
        ): List<OAuthProviderConfig> = listOf(
            // =========================================================================
            // GOOGLE
            // =========================================================================
            OAuthProviderConfig(
                providerId = "google_drive",
                displayName = "Google Drive",
                shortCode = "GD",
                brandColorHex = 0xFF34A853,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account identifier."),
                    OAuthScopeDefinition("email", "Email address", "Display which Google account is connected."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/drive.file",
                        "Selected Drive files",
                        "Access only files opened or created with JARVIS — not your entire Drive."
                    )
                ),
                elevatedOptionalScopes = listOf(
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/drive.readonly",
                        "Read all Drive files",
                        "Broad read-only access requiring Google verification.",
                        isSensitive = true
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH, OAuthAgentDomain.PRODUCTIVITY),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                setupRequirement = "Configure a Google Cloud Android/Web OAuth Client ID (OAUTH_GOOGLE_CLIENT_ID) with redirect URI jarvisai://oauth/callback.",
                knownLimitations = "Uses drive.file minimum scope for selected-file access. Broader Drive scopes require Google OAuth verification.",
                documentationUrl = "https://developers.google.com/identity/protocols/oauth2/native-app",
                clientIdProvider = googleClientId,
                linkedAppRegistryId = "google_drive",
                packageName = "com.google.android.apps.docs"
            ),
            OAuthProviderConfig(
                providerId = "google_gmail",
                displayName = "Gmail",
                shortCode = "GM",
                brandColorHex = 0xFFEA4335,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account identifier."),
                    OAuthScopeDefinition("email", "Email address", "Display which Gmail address is connected."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/gmail.readonly",
                        "Read-only Gmail access",
                        "Read message headers and snippets to summarize your inbox without sending or deleting.",
                        isSensitive = true
                    )
                ),
                elevatedOptionalScopes = listOf(
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/gmail.compose",
                        "Create drafts",
                        "Prepare draft replies for your explicit review (never auto-sends).",
                        isWriteAccess = true,
                        isSensitive = true
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                requiresDeveloperApproval = true,
                setupRequirement = "Configure OAUTH_GOOGLE_CLIENT_ID. Gmail scopes are Google Restricted Scopes and require OAuth app verification + CASA assessment for public release.",
                knownLimitations = "Requests gmail.readonly only by default. Sending/deleting email is never enabled without explicit draft approval.",
                documentationUrl = "https://developers.google.com/gmail/api/auth/scopes",
                clientIdProvider = googleClientId,
                linkedAppRegistryId = "gmail",
                packageName = "com.google.android.gm"
            ),
            OAuthProviderConfig(
                providerId = "google_calendar",
                displayName = "Google Calendar",
                shortCode = "GC",
                brandColorHex = 0xFF4285F4,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account identifier."),
                    OAuthScopeDefinition("email", "Email address", "Display the connected calendar owner."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/calendar.readonly",
                        "Read events",
                        "Inspect upcoming events and availability before requesting edit access."
                    )
                ),
                elevatedOptionalScopes = listOf(
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/calendar.events",
                        "Modify calendar events",
                        "Create or update events only when approved by you.",
                        isWriteAccess = true,
                        isSensitive = true
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                setupRequirement = "Configure OAUTH_GOOGLE_CLIENT_ID with Google Calendar API enabled in Cloud Console.",
                knownLimitations = "Defaults to calendar.readonly. Creating or changing events requires upgrading scope approval.",
                documentationUrl = "https://developers.google.com/calendar/api/auth",
                clientIdProvider = googleClientId,
                linkedAppRegistryId = "google_calendar",
                packageName = "com.google.android.calendar"
            ),
            OAuthProviderConfig(
                providerId = "google_docs",
                displayName = "Google Docs",
                shortCode = "DO",
                brandColorHex = 0xFF4285F4,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account."),
                    OAuthScopeDefinition("email", "Email address", "Display connected account."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/drive.file",
                        "Selected Docs files",
                        "Read and work with documents opened or created through JARVIS."
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH, OAuthAgentDomain.PRODUCTIVITY),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                setupRequirement = "Enable Google Docs API and configure OAUTH_GOOGLE_CLIENT_ID.",
                knownLimitations = "Uses drive.file minimum scope; full documents.readonly requires Google verification.",
                documentationUrl = "https://developers.google.com/docs/api/how-tos/authorizing",
                clientIdProvider = googleClientId,
                linkedAppRegistryId = "google_docs",
                packageName = "com.google.android.apps.docs.editors.docs"
            ),
            OAuthProviderConfig(
                providerId = "google_sheets",
                displayName = "Google Sheets",
                shortCode = "SH",
                brandColorHex = 0xFF0F9D58,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account."),
                    OAuthScopeDefinition("email", "Email address", "Display connected account."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/drive.file",
                        "Selected Sheets files",
                        "Access only spreadsheets opened or created via JARVIS."
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH, OAuthAgentDomain.PRODUCTIVITY),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                setupRequirement = "Enable Google Sheets API and configure OAUTH_GOOGLE_CLIENT_ID.",
                knownLimitations = "Uses drive.file minimum scope instead of broad spreadsheets access.",
                documentationUrl = "https://developers.google.com/sheets/api/scopes",
                clientIdProvider = googleClientId,
                linkedAppRegistryId = "google_sheets",
                packageName = "com.google.android.apps.docs.editors.sheets"
            ),
            OAuthProviderConfig(
                providerId = "google_tasks",
                displayName = "Google Tasks",
                shortCode = "GT",
                brandColorHex = 0xFF1A73E8,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account."),
                    OAuthScopeDefinition("email", "Email address", "Display connected account."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/tasks.readonly",
                        "Read task lists",
                        "View your task lists and due dates."
                    )
                ),
                elevatedOptionalScopes = listOf(
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/tasks",
                        "Manage tasks",
                        "Create or complete tasks after approval.",
                        isWriteAccess = true
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                setupRequirement = "Enable Google Tasks API and configure OAUTH_GOOGLE_CLIENT_ID.",
                knownLimitations = "Read-only by default. Modifying tasks requires elevated approval.",
                documentationUrl = "https://developers.google.com/tasks/reference/rest",
                clientIdProvider = googleClientId,
                linkedAppRegistryId = "google_tasks",
                packageName = "com.google.android.apps.tasks"
            ),
            OAuthProviderConfig(
                providerId = "google_contacts",
                displayName = "Google Contacts",
                shortCode = "CO",
                brandColorHex = 0xFF3367D6,
                category = OAuthProviderCategory.GOOGLE,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = GOOGLE_AUTH,
                tokenEndpoint = GOOGLE_TOKEN,
                revocationEndpoint = GOOGLE_REVOKE,
                userInfoEndpoint = GOOGLE_USERINFO,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "Sign in identity", "Verify your Google account."),
                    OAuthScopeDefinition("email", "Email address", "Display connected account."),
                    OAuthScopeDefinition(
                        "https://www.googleapis.com/auth/contacts.readonly",
                        "Read contacts",
                        "Look up contact names/emails without modifying your address book.",
                        isSensitive = true
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION),
                extraAuthParams = mapOf("access_type" to "offline", "prompt" to "consent"),
                requiresDeveloperApproval = true,
                setupRequirement = "Enable People API and configure OAUTH_GOOGLE_CLIENT_ID (subject to Google sensitive scope verification).",
                knownLimitations = "Read-only access only; People API verification required for public multi-user apps.",
                documentationUrl = "https://developers.google.com/people/api/rest",
                clientIdProvider = googleClientId,
                packageName = "com.google.android.contacts"
            ),

            // =========================================================================
            // MICROSOFT (Entra ID / Microsoft Graph)
            // =========================================================================
            OAuthProviderConfig(
                providerId = "microsoft_outlook",
                displayName = "Outlook Mail",
                shortCode = "OL",
                brandColorHex = 0xFF0078D4,
                category = OAuthProviderCategory.MICROSOFT,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = MS_AUTH,
                tokenEndpoint = MS_TOKEN,
                userInfoEndpoint = MS_GRAPH_ME,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Microsoft account."),
                    OAuthScopeDefinition("profile", "Basic profile", "Display your name in connected accounts."),
                    OAuthScopeDefinition("offline_access", "Refresh session", "Allow secure token refresh without re-login."),
                    OAuthScopeDefinition("Mail.Read", "Read Outlook mail", "Summarize messages without sending or deleting.", isSensitive = true)
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION),
                setupRequirement = "Register a public native Android app in Microsoft Entra ID (OAUTH_MICROSOFT_CLIENT_ID) with redirect URI jarvisai://oauth/callback.",
                knownLimitations = "Uses delegated Mail.Read only. Sending email requires explicit user draft approval and Mail.Send scope.",
                documentationUrl = "https://learn.microsoft.com/en-us/entra/identity-platform/v2-oauth2-auth-code-flow",
                clientIdProvider = microsoftClientId,
                linkedAppRegistryId = "outlook",
                packageName = "com.microsoft.office.outlook"
            ),
            OAuthProviderConfig(
                providerId = "microsoft_onedrive",
                displayName = "OneDrive",
                shortCode = "OD",
                brandColorHex = 0xFF0364B8,
                category = OAuthProviderCategory.MICROSOFT,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = MS_AUTH,
                tokenEndpoint = MS_TOKEN,
                userInfoEndpoint = MS_GRAPH_ME,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Microsoft account."),
                    OAuthScopeDefinition("offline_access", "Refresh session", "Renew access tokens securely."),
                    OAuthScopeDefinition("Files.Read", "Read OneDrive files", "Read files needed for research summaries.")
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH, OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Configure OAUTH_MICROSOFT_CLIENT_ID with Files.Read delegated permission in Entra ID.",
                knownLimitations = "Read-only file scope by default; Microsoft 365 org tenants may require admin consent.",
                documentationUrl = "https://learn.microsoft.com/en-us/graph/api/resources/onedrive",
                clientIdProvider = microsoftClientId,
                linkedAppRegistryId = "onedrive",
                packageName = "com.microsoft.skydrive"
            ),
            OAuthProviderConfig(
                providerId = "microsoft_calendar",
                displayName = "Microsoft Calendar",
                shortCode = "MC",
                brandColorHex = 0xFF106EBE,
                category = OAuthProviderCategory.MICROSOFT,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = MS_AUTH,
                tokenEndpoint = MS_TOKEN,
                userInfoEndpoint = MS_GRAPH_ME,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Microsoft account."),
                    OAuthScopeDefinition("offline_access", "Refresh session", "Renew access tokens securely."),
                    OAuthScopeDefinition("Calendars.Read", "Read calendar events", "Check schedule availability before any write request.")
                ),
                elevatedOptionalScopes = listOf(
                    OAuthScopeDefinition("Calendars.ReadWrite", "Create/update events", "Requires explicit user approval.", isWriteAccess = true)
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Configure OAUTH_MICROSOFT_CLIENT_ID with Calendars.Read delegated permission.",
                knownLimitations = "Read-only by default. Tenant admins may restrict external app consent.",
                documentationUrl = "https://learn.microsoft.com/en-us/graph/api/resources/calendar",
                clientIdProvider = microsoftClientId
            ),
            OAuthProviderConfig(
                providerId = "microsoft_todo",
                displayName = "Microsoft To Do",
                shortCode = "TD",
                brandColorHex = 0xFF2564CF,
                category = OAuthProviderCategory.MICROSOFT,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = MS_AUTH,
                tokenEndpoint = MS_TOKEN,
                userInfoEndpoint = MS_GRAPH_ME,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Microsoft account."),
                    OAuthScopeDefinition("offline_access", "Refresh session", "Renew access tokens securely."),
                    OAuthScopeDefinition("Tasks.Read", "Read tasks", "View To Do lists and due items.")
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Configure OAUTH_MICROSOFT_CLIENT_ID with Tasks.Read delegated permission.",
                knownLimitations = "Read-only task lists by default; write actions require Tasks.ReadWrite approval.",
                documentationUrl = "https://learn.microsoft.com/en-us/graph/api/resources/todo-overview",
                clientIdProvider = microsoftClientId,
                linkedAppRegistryId = "microsoft_todo",
                packageName = "com.microsoft.todos"
            ),
            OAuthProviderConfig(
                providerId = "microsoft_teams",
                displayName = "Microsoft Teams",
                shortCode = "MT",
                brandColorHex = 0xFF6264A7,
                category = OAuthProviderCategory.MICROSOFT,
                authMethod = AuthMethodType.OAUTH2_TOKEN_WITH_APPROVAL,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = MS_AUTH,
                tokenEndpoint = MS_TOKEN,
                userInfoEndpoint = MS_GRAPH_ME,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Microsoft account."),
                    OAuthScopeDefinition("offline_access", "Refresh session", "Renew access tokens securely."),
                    OAuthScopeDefinition("Chat.Read", "Read Teams chats", "Requires organization admin consent in most tenants.", isSensitive = true)
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION),
                requiresDeveloperApproval = true,
                setupRequirement = "Configure OAUTH_MICROSOFT_CLIENT_ID. Work/school IT admins must approve Chat.Read delegated access.",
                knownLimitations = "Personal Microsoft accounts have limited Teams Graph API support; org tenants require IT admin consent.",
                documentationUrl = "https://learn.microsoft.com/en-us/graph/teams-concept-overview",
                clientIdProvider = microsoftClientId,
                linkedAppRegistryId = "microsoft_teams",
                packageName = "com.microsoft.teams"
            ),
            OAuthProviderConfig(
                providerId = "microsoft_graph",
                displayName = "Microsoft Graph",
                shortCode = "MG",
                brandColorHex = 0xFF00A4EF,
                category = OAuthProviderCategory.MICROSOFT,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = MS_AUTH,
                tokenEndpoint = MS_TOKEN,
                userInfoEndpoint = MS_GRAPH_ME,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Microsoft identity."),
                    OAuthScopeDefinition("offline_access", "Refresh session", "Renew access tokens securely."),
                    OAuthScopeDefinition("User.Read", "Basic profile", "Read your display name and email from Graph /me.")
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY, OAuthAgentDomain.RESEARCH),
                setupRequirement = "Configure OAUTH_MICROSOFT_CLIENT_ID in Entra ID.",
                knownLimitations = "Starts with User.Read only. Additional Graph workloads require explicit consent.",
                documentationUrl = "https://learn.microsoft.com/en-us/graph/auth-v2-user",
                clientIdProvider = microsoftClientId
            ),

            // =========================================================================
            // PRODUCTIVITY
            // =========================================================================
            OAuthProviderConfig(
                providerId = "notion",
                displayName = "Notion",
                shortCode = "NT",
                brandColorHex = 0xFF37352F,
                category = OAuthProviderCategory.PRODUCTIVITY,
                authMethod = AuthMethodType.OAUTH2_CONFIDENTIAL_BACKEND,
                supportsOAuth = true,
                supportsPkce = false,
                supportsOidc = false,
                supportsRefreshToken = false,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://api.notion.com/v1/oauth/authorize",
                tokenEndpoint = "https://api.notion.com/v1/oauth/token",
                extraAuthParams = mapOf("owner" to "user"),
                useBasicAuthForTokenExchange = true,
                minimumScopes = listOf(
                    OAuthScopeDefinition(
                        "notion.selected_pages",
                        "Selected workspace pages",
                        "Notion lets you choose exact pages/databases during browser consent."
                    )
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH, OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Requires OAUTH_NOTION_CLIENT_ID plus a secure backend exchange endpoint (OAUTH_BACKEND_EXCHANGE_URL) holding the Notion client secret.",
                knownLimitations = "Notion requires HTTP Basic auth with client_secret at token exchange and does not issue standard public PKCE tokens.",
                documentationUrl = "https://developers.notion.com/docs/authorization",
                clientIdProvider = notionClientId,
                linkedAppRegistryId = "notion",
                packageName = "notion.id"
            ),
            OAuthProviderConfig(
                providerId = "trello",
                displayName = "Trello",
                shortCode = "TR",
                brandColorHex = 0xFF0079BF,
                category = OAuthProviderCategory.PRODUCTIVITY,
                authMethod = AuthMethodType.OAUTH2_TOKEN_WITH_APPROVAL,
                supportsOAuth = true,
                supportsPkce = false,
                supportsOidc = false,
                supportsRefreshToken = false,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://auth.atlassian.com/authorize",
                tokenEndpoint = "https://auth.atlassian.com/oauth/token",
                minimumScopes = listOf(
                    OAuthScopeDefinition("read:me", "Read profile", "Display connected Trello/Atlassian account."),
                    OAuthScopeDefinition("read:board:trello", "Read boards", "Inspect Trello boards and card titles.")
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY),
                requiresDeveloperApproval = true,
                setupRequirement = "Requires Atlassian/Trello Power-Up OAuth configuration (OAUTH_TRELLO_CLIENT_ID) and confidential backend token exchange.",
                knownLimitations = "Trello legacy API uses token authorization while modern Atlassian OAuth 2.0 (3LO) requires backend secret exchange.",
                documentationUrl = "https://developer.atlassian.com/cloud/trello/guides/rest-api/authorization/",
                clientIdProvider = trelloClientId,
                linkedAppRegistryId = "trello",
                packageName = "com.trello"
            ),
            OAuthProviderConfig(
                providerId = "asana",
                displayName = "Asana",
                shortCode = "AS",
                brandColorHex = 0xFFF06A6A,
                category = OAuthProviderCategory.PRODUCTIVITY,
                authMethod = AuthMethodType.OAUTH2_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://app.asana.com/-/oauth_authorize",
                tokenEndpoint = "https://app.asana.com/-/oauth_token",
                revocationEndpoint = "https://app.asana.com/-/oauth_revoke",
                userInfoEndpoint = "https://app.asana.com/api/1.0/users/me",
                minimumScopes = listOf(
                    OAuthScopeDefinition("default", "Asana workspace access", "Access tasks and projects permitted by your Asana role.")
                ),
                agentDomains = listOf(OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Register a native app in Asana Developer Console (OAUTH_ASANA_CLIENT_ID) with redirect URI jarvisai://oauth/callback.",
                knownLimitations = "Asana's OAuth app uses workspace-scoped permissions rather than fine-grained read-only scopes unless restricted in app console.",
                documentationUrl = "https://developers.asana.com/docs/oauth",
                clientIdProvider = asanaClientId,
                packageName = "com.asana.app"
            ),
            OAuthProviderConfig(
                providerId = "slack",
                displayName = "Slack",
                shortCode = "SL",
                brandColorHex = 0xFF4A154B,
                category = OAuthProviderCategory.PRODUCTIVITY,
                authMethod = AuthMethodType.OAUTH2_CONFIDENTIAL_BACKEND,
                supportsOAuth = true,
                supportsPkce = false,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://slack.com/oauth/v2/authorize",
                tokenEndpoint = "https://slack.com/api/oauth.v2.access",
                revocationEndpoint = "https://slack.com/api/auth.revoke",
                userInfoEndpoint = "https://slack.com/api/openid.connect.userInfo",
                scopeSeparator = ",",
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your Slack user identity."),
                    OAuthScopeDefinition("channels:read", "Read public channels", "List public channels in your workspace."),
                    OAuthScopeDefinition("channels:history", "Read channel messages", "Summarize messages from joined public channels.", isSensitive = true)
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION, OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Requires OAUTH_SLACK_CLIENT_ID and secure backend exchange (OAUTH_BACKEND_EXCHANGE_URL) for Slack client_secret.",
                knownLimitations = "Slack OAuth v2 requires client_secret during oauth.v2.access; workspace admins may restrict app installs.",
                documentationUrl = "https://api.slack.com/authentication/oauth-v2",
                clientIdProvider = slackClientId,
                linkedAppRegistryId = "slack",
                packageName = "com.Slack"
            ),
            OAuthProviderConfig(
                providerId = "discord",
                displayName = "Discord",
                shortCode = "DC",
                brandColorHex = 0xFF5865F2,
                category = OAuthProviderCategory.PRODUCTIVITY,
                authMethod = AuthMethodType.OAUTH2_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://discord.com/oauth2/authorize",
                tokenEndpoint = "https://discord.com/api/oauth2/token",
                revocationEndpoint = "https://discord.com/api/oauth2/token/revoke",
                userInfoEndpoint = "https://discord.com/api/users/@me",
                minimumScopes = listOf(
                    OAuthScopeDefinition("identify", "Basic profile", "Read your Discord username and avatar."),
                    OAuthScopeDefinition("guilds", "Server list", "List servers you belong to (no message content access).")
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION),
                setupRequirement = "Register an app in Discord Developer Portal (OAUTH_DISCORD_CLIENT_ID) and add redirect URI jarvisai://oauth/callback.",
                knownLimitations = "Standard user OAuth does not grant reading private DMs or arbitrary server message histories.",
                documentationUrl = "https://discord.com/developers/docs/topics/oauth2",
                clientIdProvider = discordClientId,
                linkedAppRegistryId = "discord",
                packageName = "com.discord"
            ),

            // =========================================================================
            // DEVELOPMENT
            // =========================================================================
            OAuthProviderConfig(
                providerId = "github",
                displayName = "GitHub",
                shortCode = "GH",
                brandColorHex = 0xFF24292E,
                category = OAuthProviderCategory.DEVELOPMENT,
                authMethod = AuthMethodType.OAUTH2_CONFIDENTIAL_BACKEND,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = false,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://github.com/login/oauth/authorize",
                tokenEndpoint = "https://github.com/login/oauth/access_token",
                userInfoEndpoint = "https://api.github.com/user",
                minimumScopes = listOf(
                    OAuthScopeDefinition("read:user", "Read user profile", "Display your GitHub handle and avatar."),
                    OAuthScopeDefinition("public_repo", "Public repositories", "Inspect public repos without accessing private code.")
                ),
                elevatedOptionalScopes = listOf(
                    OAuthScopeDefinition("repo", "Full repository access", "Broad read/write to private repos (use GitHub App for per-repo selection).", isWriteAccess = true, isSensitive = true)
                ),
                agentDomains = listOf(OAuthAgentDomain.DEVELOPMENT),
                setupRequirement = "Requires OAUTH_GITHUB_CLIENT_ID plus backend exchange (OAUTH_BACKEND_EXCHANGE_URL) for GitHub OAuth client_secret. Prefer GitHub App installation for selected repositories.",
                knownLimitations = "Classic GitHub OAuth Apps require client_secret on token exchange and do not support per-repository selection (use a GitHub App for repo-scoped tokens).",
                documentationUrl = "https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps",
                clientIdProvider = githubClientId,
                packageName = "com.github.android"
            ),
            OAuthProviderConfig(
                providerId = "gitlab",
                displayName = "GitLab",
                shortCode = "GL",
                brandColorHex = 0xFFFC6D26,
                category = OAuthProviderCategory.DEVELOPMENT,
                authMethod = AuthMethodType.OIDC_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = true,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://gitlab.com/oauth/authorize",
                tokenEndpoint = "https://gitlab.com/oauth/token",
                revocationEndpoint = "https://gitlab.com/oauth/revoke",
                userInfoEndpoint = "https://gitlab.com/oauth/userinfo",
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your GitLab identity."),
                    OAuthScopeDefinition("read_user", "Read user profile", "Display your GitLab username."),
                    OAuthScopeDefinition("read_api", "Read-only API", "Inspect repositories and issues without modifying code.")
                ),
                agentDomains = listOf(OAuthAgentDomain.DEVELOPMENT),
                setupRequirement = "Create a non-confidential GitLab OAuth application (OAUTH_GITLAB_CLIENT_ID) with redirect URI jarvisai://oauth/callback.",
                knownLimitations = "Read-only API scope by default; write actions require explicit elevated approval.",
                documentationUrl = "https://docs.gitlab.com/ee/api/oauth2.html",
                clientIdProvider = gitlabClientId
            ),

            // =========================================================================
            // CREATIVE & BUSINESS
            // =========================================================================
            OAuthProviderConfig(
                providerId = "canva",
                displayName = "Canva",
                shortCode = "CV",
                brandColorHex = 0xFF00C4CC,
                category = OAuthProviderCategory.CREATIVE_BUSINESS,
                authMethod = AuthMethodType.OAUTH2_CONFIDENTIAL_BACKEND,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://www.canva.com/api/oauth/authorize",
                tokenEndpoint = "https://api.canva.com/rest/v1/oauth/token",
                revocationEndpoint = "https://api.canva.com/rest/v1/oauth/revoke",
                minimumScopes = listOf(
                    OAuthScopeDefinition("profile:read", "Read profile", "Display your Canva account name."),
                    OAuthScopeDefinition("design:meta:read", "Read design metadata", "List design titles and folders without editing.")
                ),
                agentDomains = listOf(OAuthAgentDomain.CREATIVE),
                requiresDeveloperApproval = true,
                setupRequirement = "Requires Canva Connect API developer approval, OAUTH_CANVA_CLIENT_ID, and backend exchange for client_secret.",
                knownLimitations = "Canva Connect API enforces PKCE S256 plus confidential client credentials during token exchange.",
                documentationUrl = "https://www.canva.dev/docs/connect/authentication/",
                clientIdProvider = canvaClientId,
                linkedAppRegistryId = "canva",
                packageName = "com.canva.editor"
            ),
            OAuthProviderConfig(
                providerId = "figma",
                displayName = "Figma",
                shortCode = "FG",
                brandColorHex = 0xFFA259FF,
                category = OAuthProviderCategory.CREATIVE_BUSINESS,
                authMethod = AuthMethodType.OAUTH2_CONFIDENTIAL_BACKEND,
                supportsOAuth = true,
                supportsPkce = false,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://www.figma.com/oauth",
                tokenEndpoint = "https://api.figma.com/v1/oauth/token",
                userInfoEndpoint = "https://api.figma.com/v1/me",
                scopeSeparator = ",",
                minimumScopes = listOf(
                    OAuthScopeDefinition("files:read", "Read Figma files", "Inspect design file metadata and comments without editing.")
                ),
                agentDomains = listOf(OAuthAgentDomain.CREATIVE, OAuthAgentDomain.DEVELOPMENT),
                setupRequirement = "Register a Figma OAuth app (OAUTH_FIGMA_CLIENT_ID) and configure backend exchange (OAUTH_BACKEND_EXCHANGE_URL) for client_secret.",
                knownLimitations = "Figma requires client_secret at token exchange; direct secret-free native PKCE exchange is not supported.",
                documentationUrl = "https://www.figma.com/developers/api#oauth2",
                clientIdProvider = figmaClientId,
                linkedAppRegistryId = "figma",
                packageName = "com.figma.mirror"
            ),
            OAuthProviderConfig(
                providerId = "dropbox",
                displayName = "Dropbox",
                shortCode = "DB",
                brandColorHex = 0xFF0061FF,
                category = OAuthProviderCategory.CREATIVE_BUSINESS,
                authMethod = AuthMethodType.OAUTH2_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://www.dropbox.com/oauth2/authorize",
                tokenEndpoint = "https://api.dropboxapi.com/oauth2/token",
                revocationEndpoint = "https://api.dropboxapi.com/2/auth/token/revoke",
                extraAuthParams = mapOf("token_access_type" to "offline"),
                minimumScopes = listOf(
                    OAuthScopeDefinition("account_info.read", "Read account info", "Display connected Dropbox name and email."),
                    OAuthScopeDefinition("files.metadata.read", "Read file metadata", "List file names and folders (read-only).")
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH, OAuthAgentDomain.PRODUCTIVITY),
                setupRequirement = "Create a Dropbox App with PKCE enabled (OAUTH_DROPBOX_CLIENT_ID) and redirect URI jarvisai://oauth/callback.",
                knownLimitations = "Uses read-only metadata scope by default; content downloads require explicit files.content.read scope.",
                documentationUrl = "https://developers.dropbox.com/oauth-guide",
                clientIdProvider = dropboxClientId,
                linkedAppRegistryId = "dropbox",
                packageName = "com.dropbox.android"
            ),
            OAuthProviderConfig(
                providerId = "spotify",
                displayName = "Spotify",
                shortCode = "SP",
                brandColorHex = 0xFF1DB954,
                category = OAuthProviderCategory.CREATIVE_BUSINESS,
                authMethod = AuthMethodType.OAUTH2_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://accounts.spotify.com/authorize",
                tokenEndpoint = "https://accounts.spotify.com/api/token",
                userInfoEndpoint = "https://api.spotify.com/v1/me",
                minimumScopes = listOf(
                    OAuthScopeDefinition("user-read-email", "Account identifier", "Display connected Spotify account."),
                    OAuthScopeDefinition("playlist-read-private", "Read playlists", "View playlists without modifying them.")
                ),
                agentDomains = listOf(OAuthAgentDomain.CREATIVE),
                setupRequirement = "Register a Spotify app (OAUTH_SPOTIFY_CLIENT_ID) with redirect URI jarvisai://oauth/callback.",
                knownLimitations = "New Spotify apps start in Development Mode (up to 25 allowlisted users) until Quota Extension is approved.",
                documentationUrl = "https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow",
                clientIdProvider = spotifyClientId,
                linkedAppRegistryId = "spotify",
                packageName = "com.spotify.music"
            ),

            // =========================================================================
            // SOCIAL
            // =========================================================================
            OAuthProviderConfig(
                providerId = "reddit",
                displayName = "Reddit",
                shortCode = "RD",
                brandColorHex = 0xFFFF4500,
                category = OAuthProviderCategory.SOCIAL,
                authMethod = AuthMethodType.OAUTH2_TOKEN_WITH_APPROVAL,
                supportsOAuth = true,
                supportsPkce = false,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://www.reddit.com/api/v1/authorize.compact",
                tokenEndpoint = "https://www.reddit.com/api/v1/access_token",
                revocationEndpoint = "https://www.reddit.com/api/v1/revoke_token",
                userInfoEndpoint = "https://oauth.reddit.com/api/v1/me",
                useBasicAuthForTokenExchange = true,
                extraAuthParams = mapOf("duration" to "permanent"),
                requiresDeveloperApproval = true,
                requiresPaidApiPlan = true,
                minimumScopes = listOf(
                    OAuthScopeDefinition("identity", "Read identity", "Display connected Reddit username."),
                    OAuthScopeDefinition("read", "Read posts", "Read public posts and subreddits (no posting).")
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH),
                setupRequirement = "Register an installed app on Reddit (OAUTH_REDDIT_CLIENT_ID) with redirect URI jarvisai://oauth/callback. Reddit Data API terms may require approval/paid commercial tier.",
                knownLimitations = "Installed app flow uses HTTP Basic auth with client_id and empty password. Commercial or high-volume usage requires Reddit API approval/paid plan.",
                documentationUrl = "https://github.com/reddit-archive/reddit/wiki/OAuth2",
                clientIdProvider = redditClientId,
                linkedAppRegistryId = "reddit",
                packageName = "com.reddit.frontpage"
            ),
            OAuthProviderConfig(
                providerId = "linkedin",
                displayName = "LinkedIn",
                shortCode = "IN",
                brandColorHex = 0xFF0A66C2,
                category = OAuthProviderCategory.SOCIAL,
                authMethod = AuthMethodType.OAUTH2_CONFIDENTIAL_BACKEND,
                supportsOAuth = true,
                supportsPkce = false,
                supportsOidc = true,
                supportsRefreshToken = false,
                backendRequiredForConfidentialExchange = true,
                authorizationEndpoint = "https://www.linkedin.com/oauth/v2/authorization",
                tokenEndpoint = "https://www.linkedin.com/oauth/v2/accessToken",
                userInfoEndpoint = "https://api.linkedin.com/v2/userinfo",
                requiresDeveloperApproval = true,
                minimumScopes = listOf(
                    OAuthScopeDefinition("openid", "OpenID identity", "Verify your LinkedIn identity."),
                    OAuthScopeDefinition("profile", "Basic profile", "Display your name and profile photo.")
                ),
                agentDomains = listOf(OAuthAgentDomain.COMMUNICATION),
                setupRequirement = "Enable Sign In with LinkedIn using OpenID Connect (OAUTH_LINKEDIN_CLIENT_ID) plus backend exchange for client_secret.",
                knownLimitations = "Posting, messaging, and profile feed APIs require LinkedIn Partner Program approval. Standard apps do not receive refresh tokens.",
                documentationUrl = "https://learn.microsoft.com/en-us/linkedin/shared/authentication/authorization-code-flow",
                clientIdProvider = linkedinClientId,
                linkedAppRegistryId = "linkedin",
                packageName = "com.linkedin.android"
            ),
            OAuthProviderConfig(
                providerId = "x_twitter",
                displayName = "X (Twitter)",
                shortCode = "X",
                brandColorHex = 0xFF1DA1F2,
                category = OAuthProviderCategory.SOCIAL,
                authMethod = AuthMethodType.OAUTH2_PKCE,
                supportsOAuth = true,
                supportsPkce = true,
                supportsOidc = false,
                supportsRefreshToken = true,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "https://x.com/i/oauth2/authorize",
                tokenEndpoint = "https://api.x.com/2/oauth2/token",
                revocationEndpoint = "https://api.x.com/2/oauth2/revoke",
                userInfoEndpoint = "https://api.x.com/2/users/me",
                requiresPaidApiPlan = true,
                minimumScopes = listOf(
                    OAuthScopeDefinition("users.read", "Read profile", "Display your X username."),
                    OAuthScopeDefinition("tweet.read", "Read posts", "Read timeline/posts within your API tier quota.")
                ),
                agentDomains = listOf(OAuthAgentDomain.RESEARCH),
                setupRequirement = "Register an X Developer Portal app (OAUTH_X_CLIENT_ID) with OAuth 2.0 PKCE enabled.",
                knownLimitations = "X API Free tier is strictly write/rate-limited; reading timelines or search requires Basic/Pro paid API tiers.",
                documentationUrl = "https://docs.x.com/resources/fundamentals/authentication/oauth-2-0/authorization-code",
                clientIdProvider = xClientId,
                packageName = "com.twitter.android"
            ),

            // =========================================================================
            // DOCUMENTED NON-OAUTH / SECURITY-RESTRICTED SERVICES
            // =========================================================================
            OAuthProviderConfig(
                providerId = "whatsapp_personal",
                displayName = "WhatsApp (Personal)",
                shortCode = "WA",
                brandColorHex = 0xFF25D366,
                category = OAuthProviderCategory.NON_OAUTH,
                authMethod = AuthMethodType.ANDROID_INTENT_ONLY,
                supportsOAuth = false,
                supportsPkce = false,
                supportsOidc = false,
                supportsRefreshToken = false,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "",
                tokenEndpoint = "",
                setupRequirement = "No OAuth setup exists for personal WhatsApp accounts. Use Android Intents or opt-in Notification Assistant.",
                knownLimitations = "Meta only provides Cloud API OAuth for verified WhatsApp Business accounts, not personal chats. JARVIS never reads WhatsApp databases.",
                documentationUrl = "https://developers.facebook.com/docs/whatsapp/cloud-api",
                linkedAppRegistryId = "whatsapp",
                packageName = "com.whatsapp"
            ),
            OAuthProviderConfig(
                providerId = "banking_upi",
                displayName = "Banking & UPI Apps",
                shortCode = "BK",
                brandColorHex = 0xFFF59E0B,
                category = OAuthProviderCategory.NON_OAUTH,
                authMethod = AuthMethodType.NOT_SUPPORTED_SECURITY,
                supportsOAuth = false,
                supportsPkce = false,
                supportsOidc = false,
                supportsRefreshToken = false,
                backendRequiredForConfidentialExchange = false,
                authorizationEndpoint = "",
                tokenEndpoint = "",
                setupRequirement = "Intentionally unavailable for user safety and financial regulation compliance.",
                knownLimitations = "JARVIS never connects to banking, UPI, wallet, OTP, or payment apps and never counts them as connected integrations.",
                documentationUrl = "https://developer.android.com/privacy-and-security/security-best-practices"
            )
        )
    }
}

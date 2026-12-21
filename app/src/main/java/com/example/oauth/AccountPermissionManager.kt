package com.example.oauth

/**
 * Enforces minimum-permission checks and agent-level access boundaries.
 * Every JARVIS AI Agent must pass [checkAgentAccess] before calling any connected service.
 */
class AccountPermissionManager(
    private val registry: OAuthProviderRegistry,
    private val tokenManager: SecureTokenManager,
    private val connectionDb: AccountConnectionDatabase,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    /**
     * Evaluates whether [agentDomain] may invoke [providerId] with [requiredScopes].
     * External write/modify/send actions always require explicit user approval.
     */
    suspend fun checkAgentAccess(
        agentDomain: OAuthAgentDomain,
        providerId: String,
        requiredScopes: List<String> = emptyList(),
        isExternalWriteAction: Boolean = false
    ): AgentAccessDecision {
        val config = registry.getById(providerId)
            ?: return AgentAccessDecision(
                allowed = false,
                agentDomain = agentDomain,
                providerId = providerId,
                grantedScopes = emptyList(),
                missingScopes = requiredScopes,
                requiresUserApproval = true,
                reason = "Provider '$providerId' is not registered."
            )

        if (!config.supportsOAuth) {
            return AgentAccessDecision(
                allowed = false,
                agentDomain = agentDomain,
                providerId = providerId,
                grantedScopes = emptyList(),
                missingScopes = requiredScopes,
                requiresUserApproval = true,
                reason = config.knownLimitations
            )
        }

        if (agentDomain !in config.agentDomains) {
            return AgentAccessDecision(
                allowed = false,
                agentDomain = agentDomain,
                providerId = providerId,
                grantedScopes = emptyList(),
                missingScopes = requiredScopes,
                requiresUserApproval = true,
                reason = "${agentDomain.displayName} is not authorized to access ${config.displayName}."
            )
        }

        val record = connectionDb.getByProviderId(providerId)
        if (record == null || record.status != OAuthConnectionStatus.CONNECTED) {
            return AgentAccessDecision(
                allowed = false,
                agentDomain = agentDomain,
                providerId = providerId,
                grantedScopes = record?.grantedScopes.orEmpty(),
                missingScopes = requiredScopes,
                requiresUserApproval = true,
                reason = "${config.displayName} is not connected (status: ${record?.status?.label ?: "Not connected"})."
            )
        }

        val token = tokenManager.getTokenSet(providerId)
        if (token == null || token.isExpired(nowMs = clockMs(), skewMs = 0L)) {
            return AgentAccessDecision(
                allowed = false,
                agentDomain = agentDomain,
                providerId = providerId,
                grantedScopes = record.grantedScopes,
                missingScopes = requiredScopes,
                requiresUserApproval = true,
                reason = "${config.displayName} session has expired. Refresh or reconnect first."
            )
        }

        val effectiveGranted = token.grantedScopes.toSet()
        val missing = requiredScopes.filter { it !in effectiveGranted }
        if (missing.isNotEmpty()) {
            return AgentAccessDecision(
                allowed = false,
                agentDomain = agentDomain,
                providerId = providerId,
                grantedScopes = token.grantedScopes,
                missingScopes = missing,
                requiresUserApproval = true,
                reason = "Missing required permission scope(s): ${missing.joinToString(", ")}."
            )
        }

        val involvesWriteScope = isExternalWriteAction || requiredScopes.any { req ->
            (config.minimumScopes + config.elevatedOptionalScopes).any { it.scope == req && it.isWriteAccess }
        }

        return AgentAccessDecision(
            allowed = true,
            agentDomain = agentDomain,
            providerId = providerId,
            grantedScopes = token.grantedScopes,
            missingScopes = emptyList(),
            requiresUserApproval = involvesWriteScope,
            reason = if (involvesWriteScope) {
                "Permitted with explicit user approval before modifying or sending external data."
            } else {
                "Permitted (minimum read-only access verified)."
            }
        )
    }

    /** Returns only connected, non-expired providers permitted for a specific AI agent. */
    suspend fun getConnectedProvidersForAgent(agentDomain: OAuthAgentDomain): List<OAuthProviderConfig> {
        val now = clockMs()
        return registry.getByAgentDomain(agentDomain).filter { cfg ->
            if (!cfg.supportsOAuth) return@filter false
            val record = connectionDb.getByProviderId(cfg.providerId) ?: return@filter false
            val token = tokenManager.getTokenSet(cfg.providerId) ?: return@filter false
            record.status == OAuthConnectionStatus.CONNECTED && !token.isExpired(nowMs = now, skewMs = 0L)
        }
    }

    /** Computes the strict minimum scope set for initial user authorization. */
    fun getMinimumRequestedScopes(config: OAuthProviderConfig): List<OAuthScopeDefinition> =
        config.minimumScopes
}

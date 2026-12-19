package com.example.integrations

/**
 * Computes honest real-time health reports for each app adapter based on
 * installation state, security restrictions, permissions, and connection state.
 */
class IntegrationHealthMonitor(
    private val discoveryEngine: AppDiscoveryEngine,
    private val permissionManager: AppPermissionManager,
    private val oauthManager: OAuthConnectionManager
) {
    fun evaluate(profile: AppCapabilityProfile): AppIntegrationState {
        val now = System.currentTimeMillis()
        val installed = discoveryEngine.isInstalled(profile.packageName)
        val missing = permissionManager.getMissingPermissions(profile)
        val connected = oauthManager.isConnected(profile.id)

        val (status, health) = when {
            profile.isFinanceRestricted ->
                IntegrationStatus.LIMITED to "Finance app: launch-only by security policy. No automation or notification reading."
            !profile.accessibilitySupported && !profile.apiAvailable && profile.primaryMethod == IntegrationMethod.ANDROID_INTENT ->
                IntegrationStatus.LIMITED to if (installed) "Installed • Basic launch/share intent only." else "Not installed • Limited intent support."
            connected && missing.isEmpty() ->
                IntegrationStatus.CONNECTED to if (installed) "Healthy • Connected (${profile.primaryMethod.label})." else "Connected • Install app for full local launch."
            connected && missing.isNotEmpty() ->
                IntegrationStatus.LIMITED to "Connected, needs: ${missing.joinToString(", ")}"
            !installed && profile.primaryMethod == IntegrationMethod.APP_EXTENSION ->
                IntegrationStatus.AVAILABLE to "Built-in JARVIS extension ready offline."
            !installed && !profile.apiAvailable ->
                IntegrationStatus.NOT_SUPPORTED to "App not installed on device."
            missing.isNotEmpty() ->
                IntegrationStatus.LIMITED to "Installed • Grant ${missing.joinToString(", ")} for full automation."
            else ->
                IntegrationStatus.AVAILABLE to "Ready via ${profile.primaryMethod.label}."
        }

        return AppIntegrationState(
            profile = profile,
            isInstalled = installed,
            status = status,
            isConnected = connected,
            missingPermissions = missing,
            healthSummary = health,
            lastCheckedAt = now
        )
    }
}

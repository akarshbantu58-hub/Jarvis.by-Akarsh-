package com.example.integrations

import com.example.database.AppConnectionDao
import com.example.database.AppConnectionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Facade managing the 105-app Universal App Connectivity store:
 * discovery, capability inspection, OAuth connection metadata, permission checks,
 * adapter health monitoring, and master disconnect.
 */
class AppIntegrationManager(
    val discoveryEngine: AppDiscoveryEngine,
    val capabilityRegistry: AppCapabilityRegistry,
    val oauthManager: OAuthConnectionManager,
    val permissionManager: AppPermissionManager,
    val healthMonitor: IntegrationHealthMonitor,
    val actionEngine: UniversalActionEngine,
    val appScreenUnderstanding: AppScreenUnderstanding,
    val workflowEngine: AppWorkflowEngine,
    private val connectionDao: AppConnectionDao
) {
    private val _states = MutableStateFlow<List<AppIntegrationState>>(emptyList())
    val states: StateFlow<List<AppIntegrationState>> = _states.asStateFlow()

    suspend fun refreshAll() = withContext(Dispatchers.IO) {
        val evaluated = capabilityRegistry.getAllCapabilities().map { profile ->
            val state = healthMonitor.evaluate(profile)
            connectionDao.upsert(
                AppConnectionEntity(
                    appId = profile.id,
                    packageName = profile.packageName,
                    isConnected = state.isConnected,
                    connectionStatus = state.status.name,
                    lastHealthCheckAt = state.lastCheckedAt,
                    healthMessage = state.healthSummary,
                    adapterVersion = profile.adapterVersion
                )
            )
            state
        }
        _states.value = evaluated
    }

    suspend fun connectApp(appId: String) {
        val profile = UniversalAppRegistry.findById(appId) ?: return
        val mode = if (profile.apiAvailable) "OAuth / API Ready (configure client ID for cloud sync)" else profile.primaryMethod.label
        oauthManager.connect(appId, mode)
        refreshAll()
    }

    suspend fun disconnectApp(appId: String) {
        oauthManager.disconnect(appId)
        refreshAll()
    }

    suspend fun checkSingleHealth(appId: String): AppIntegrationState? {
        val profile = UniversalAppRegistry.findById(appId) ?: return null
        val updated = healthMonitor.evaluate(profile)
        _states.value = _states.value.map { if (it.profile.id == appId) updated else it }
        return updated
    }

    suspend fun masterDisconnectAndClear() {
        oauthManager.masterDisconnectAll()
        connectionDao.clearAll()
        refreshAll()
    }

    fun launchApp(packageName: String): Boolean {
        return discoveryEngine.launchApp(packageName)
    }
}

package com.example.cloud

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CloudConfigRepository(
    private val context: Context,
    private val onApplyRemoteConfig: (CloudConfig) -> Unit = {}
) {
    companion object {
        private const val TAG = "JarvisCloudConfig"
        const val ACTIVE_CONFIG_COLLECTION = "cloud_configs"
        const val ACTIVE_CONFIG_DOC_ID = "active"
        const val RELEASES_COLLECTION = "config_releases"
        const val USERS_COLLECTION = "users"
        const val DIAGNOSTICS_COLLECTION = "device_diagnostics"
        const val ADMINS_COLLECTION = "admins"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val auth: FirebaseAuth by lazy {
        com.example.ai.ensureFirebaseAppInitialized(context)
        FirebaseAuth.getInstance()
    }
    private val firestore: FirebaseFirestore by lazy {
        com.example.ai.ensureFirebaseAppInitialized(context)
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }
    private val remoteConfig: FirebaseRemoteConfig by lazy {
        FirebaseRemoteConfig.getInstance().apply {
            val settings = FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(300L)
                .build()
            setConfigSettingsAsync(settings)
            setDefaultsAsync(
                mapOf(
                    "ai_model" to "gemini-2.5-flash",
                    "min_app_version_code" to 1L,
                    "enable_cross_app_automation" to true,
                    "enable_creative_studio" to true,
                    "enable_elevenlabs_voice" to true,
                    "enable_streaming_chat" to true,
                    "enable_overlay_assistant" to true,
                    "theme_preset" to "crimson_glass",
                    "primary_hex" to "#FF3B30",
                    "orange_hex" to "#FF8A24"
                )
            )
        }
    }

    private val _uiState = MutableStateFlow(CloudUpdateUiState())
    val uiState: StateFlow<CloudUpdateUiState> = _uiState.asStateFlow()

    private var activeConfigListenerJob: Job? = null
    private var releasesListenerJob: Job? = null
    private var diagnosticsListenerJob: Job? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        scope.launch {
            onAuthUserChanged(firebaseAuth.currentUser)
        }
    }

    init {
        runCatching { auth.addAuthStateListener(authStateListener) }
    }

    fun start() {
        scope.launch {
            fetchRemoteConfigDefaults()
            val user = runCatching { auth.currentUser }.getOrNull()
            if (user != null) {
                onAuthUserChanged(user)
            }
        }
    }

    suspend fun attemptSilentSignIn() {
        _uiState.update { it.copy(isSyncing = true) }
        val result = GoogleAuthHelper.attemptAutoSignIn(context, auth)
        val user = result.getOrNull()
        _uiState.update { it.copy(isSyncing = false) }
        if (user != null) {
            onAuthUserChanged(user)
        }
    }

    suspend fun signInWithGoogle(): Result<CloudUserState> {
        _uiState.update { it.copy(isSyncing = true, lastError = null) }
        return try {
            val user = GoogleAuthHelper.signInWithGoogle(context, auth).getOrThrow()
            val state = onAuthUserChanged(user)
            Result.success(state)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.message ?: "Google Sign-In failed."
            _uiState.update { it.copy(isSyncing = false, lastError = msg, lastSyncStatus = msg) }
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        stopListeners()
        GoogleAuthHelper.signOut(context, auth)
        _uiState.update {
            CloudUpdateUiState(
                activeConfig = it.activeConfig,
                isRemoteConfigActive = it.isRemoteConfigActive,
                compatibilityState = CompatibilityState.FALLBACK_LOCAL,
                lastSyncStatus = "Signed out. Running with cached/default configuration."
            )
        }
    }

    private suspend fun onAuthUserChanged(user: FirebaseUser?): CloudUserState {
        if (user == null) {
            stopListeners()
            _uiState.update {
                it.copy(
                    isSignedIn = false,
                    currentUser = null,
                    isSyncing = false,
                    isFirestoreListenerActive = false,
                    releaseHistory = emptyList(),
                    deviceDiagnostics = emptyList(),
                    lastSyncStatus = "Sign in with Google to enable live cloud sync."
                )
            }
            return CloudUserState()
        }

        val hasAdminDoc = checkAdminDocExists(user.uid)
        val isAdmin = CloudAdminPolicy.isVerifiedAdmin(user.email, user.isEmailVerified, hasAdminDoc)
        val userState = CloudUserState(
            uid = user.uid,
            email = user.email.orEmpty(),
            displayName = user.displayName.orEmpty(),
            emailVerified = user.isEmailVerified,
            isAdmin = isAdmin
        )
        _uiState.update {
            it.copy(
                isSignedIn = true,
                currentUser = userState,
                isSyncing = false,
                lastError = null,
                lastSyncStatus = if (isAdmin) "Signed in as verified JARVIS Admin." else "Signed in. Listening for cloud updates..."
            )
        }
        startListeners(userState)
        ensureUserProfileExists(userState)
        return userState
    }

    private suspend fun checkAdminDocExists(uid: String): Boolean {
        return try {
            firestore.collection(ADMINS_COLLECTION).document(uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    private fun startListeners(user: CloudUserState) {
        stopListeners()

        // 1. Live active global config listener (authenticated users only)
        activeConfigListenerJob = firestore.collection(ACTIVE_CONFIG_COLLECTION)
            .document(ACTIVE_CONFIG_DOC_ID)
            .snapshots()
            .onEach { snapshot ->
                if (!snapshot.exists()) {
                    _uiState.update {
                        it.copy(
                            isFirestoreListenerActive = true,
                            compatibilityState = CompatibilityState.FALLBACK_LOCAL,
                            lastSyncTimestampMs = System.currentTimeMillis(),
                            lastSyncStatus = "Connected to Firestore. No remote release published yet — using Remote Config / local defaults."
                        )
                    }
                    return@onEach
                }
                val config = snapshot.toObject(CloudConfig::class.java) ?: return@onEach
                val compat = CloudAdminPolicy.evaluateCompatibility(BuildConfig.VERSION_CODE, config)
                val statusMsg = when (compat) {
                    CompatibilityState.COMPATIBLE -> "Synced cloud config v${config.versionNumber} (${config.aiModel})."
                    CompatibilityState.UPDATE_REQUIRED -> "Cloud config v${config.versionNumber} requires app versionCode ${config.minAppVersionCode}+. Update via Google Play."
                    CompatibilityState.FALLBACK_LOCAL -> "Cloud config v${config.versionNumber} is paused; running local defaults."
                }
                _uiState.update {
                    it.copy(
                        isFirestoreListenerActive = true,
                        activeConfig = config,
                        compatibilityState = compat,
                        lastSyncTimestampMs = System.currentTimeMillis(),
                        lastSyncStatus = statusMsg,
                        lastError = null
                    )
                }
                if (compat == CompatibilityState.COMPATIBLE) {
                    onApplyRemoteConfig(config)
                }
                reportDeviceDiagnostic(config, compat, statusMsg)
            }
            .catch { cause ->
                val msg = if (cause is Exception) {
                    FirestoreErrorHandler.handleFirestoreError(cause, OperationType.GET, "$ACTIVE_CONFIG_COLLECTION/$ACTIVE_CONFIG_DOC_ID", auth)
                } else cause.message ?: "Cloud listener error."
                _uiState.update { it.copy(isFirestoreListenerActive = false, lastError = msg, lastSyncStatus = msg) }
            }
            .launchIn(scope)

        // 2. Release history listener (admin-only to comply with Firestore rules)
        if (user.isAdmin) {
            releasesListenerJob = firestore.collection(RELEASES_COLLECTION)
                .orderBy("versionNumber", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .onEach { querySnap ->
                    val list = querySnap.documents.mapNotNull { it.toObject(ConfigRelease::class.java) }
                    _uiState.update { it.copy(releaseHistory = list) }
                }
                .catch { cause ->
                    if (cause is Exception) {
                        FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, RELEASES_COLLECTION, auth)
                    }
                }
                .launchIn(scope)

            diagnosticsListenerJob = firestore.collection(DIAGNOSTICS_COLLECTION)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(25)
                .snapshots()
                .onEach { querySnap ->
                    val list = querySnap.documents.mapNotNull { it.toObject(DeviceSyncDiagnostic::class.java) }
                    _uiState.update { it.copy(deviceDiagnostics = list) }
                }
                .catch { cause ->
                    if (cause is Exception) {
                        FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, DIAGNOSTICS_COLLECTION, auth)
                    }
                }
                .launchIn(scope)
        }
    }

    private fun stopListeners() {
        activeConfigListenerJob?.cancel()
        activeConfigListenerJob = null
        releasesListenerJob?.cancel()
        releasesListenerJob = null
        diagnosticsListenerJob?.cancel()
        diagnosticsListenerJob = null
    }

    suspend fun fetchRemoteConfigDefaults(): Result<Boolean> {
        return try {
            val activated = remoteConfig.fetchAndActivate().await()
            val rcConfig = CloudConfig(
                versionNumber = 1L,
                minAppVersionCode = remoteConfig.getLong("min_app_version_code").coerceAtLeast(1L),
                aiModel = remoteConfig.getString("ai_model").ifBlank { "gemini-2.5-flash" },
                enableCrossAppAutomation = remoteConfig.getBoolean("enable_cross_app_automation"),
                enableCreativeStudio = remoteConfig.getBoolean("enable_creative_studio"),
                enableElevenLabsVoice = remoteConfig.getBoolean("enable_elevenlabs_voice"),
                enableStreamingChat = remoteConfig.getBoolean("enable_streaming_chat"),
                enableOverlayAssistant = remoteConfig.getBoolean("enable_overlay_assistant"),
                themePreset = remoteConfig.getString("theme_preset").ifBlank { "crimson_glass" },
                primaryHex = remoteConfig.getString("primary_hex").ifBlank { "#FF3B30" },
                orangeHex = remoteConfig.getString("orange_hex").ifBlank { "#FF8A24" },
                notes = "Firebase Remote Config defaults"
            )
            _uiState.update {
                it.copy(
                    isRemoteConfigActive = true,
                    activeConfig = if (it.activeConfig.id.isBlank()) rcConfig else it.activeConfig
                )
            }
            Result.success(activated)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Remote Config fetch skipped: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun publishConfig(draft: CloudPublishDraft, action: String = "publish"): Result<Long> {
        val user = _uiState.value.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google as admin to publish."))
        if (!user.isAdmin) {
            return Result.failure(IllegalStateException("Developer-only action: verified admin account required."))
        }
        val cleanModel = draft.aiModel.trim().ifBlank { "gemini-2.5-flash" }
        val primary = CloudAdminPolicy.normalizeHex(draft.primaryHex(), "#FF3B30")
        val orange = CloudAdminPolicy.normalizeHex(draft.orangeHex(), "#FF8A24")
        val nextVersion = (_uiState.value.activeConfig.versionNumber.coerceAtLeast(0L) + 1L)
        val releaseId = "rel_v${nextVersion}_${UUID.randomUUID().toString().take(6)}"
        val safeAction = if (action == "rollback") "rollback" else "publish"
        val docStatus = if (safeAction == "rollback") "rolled_back" else "published"

        val configMap = hashMapOf<String, Any>(
            "versionNumber" to nextVersion,
            "minAppVersionCode" to draft.minAppVersionCode.coerceAtLeast(1L),
            "aiModel" to cleanModel,
            "systemPrompt" to draft.systemPrompt.trim().take(4000),
            "temperature" to draft.temperature.coerceIn(0.0, 2.0),
            "enableCrossAppAutomation" to draft.featureFlags.enableCrossAppAutomation,
            "enableCreativeStudio" to draft.featureFlags.enableCreativeStudio,
            "enableElevenLabsVoice" to draft.featureFlags.enableElevenLabsVoice,
            "enableStreamingChat" to draft.featureFlags.enableStreamingChat,
            "enableOverlayAssistant" to draft.featureFlags.enableOverlayAssistant,
            "themePreset" to draft.themeConfig.themePreset.trim().ifBlank { "crimson_glass" }.take(40),
            "primaryHex" to primary,
            "orangeHex" to orange,
            "status" to docStatus,
            "notes" to draft.notes.trim().ifBlank { "Published configuration v$nextVersion" }.take(1000),
            "publishedByUid" to user.uid,
            "publisherLabel" to "JARVIS Release Admin",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val releaseMap = hashMapOf<String, Any>(
            "versionNumber" to nextVersion,
            "minAppVersionCode" to draft.minAppVersionCode.coerceAtLeast(1L),
            "aiModel" to cleanModel,
            "systemPrompt" to draft.systemPrompt.trim().take(4000),
            "temperature" to draft.temperature.coerceIn(0.0, 2.0),
            "enableCrossAppAutomation" to draft.featureFlags.enableCrossAppAutomation,
            "enableCreativeStudio" to draft.featureFlags.enableCreativeStudio,
            "enableElevenLabsVoice" to draft.featureFlags.enableElevenLabsVoice,
            "enableStreamingChat" to draft.featureFlags.enableStreamingChat,
            "enableOverlayAssistant" to draft.featureFlags.enableOverlayAssistant,
            "themePreset" to draft.themeConfig.themePreset.trim().ifBlank { "crimson_glass" }.take(40),
            "primaryHex" to primary,
            "orangeHex" to orange,
            "action" to safeAction,
            "notes" to draft.notes.trim().ifBlank { "Published configuration v$nextVersion" }.take(1000),
            "publishedByUid" to user.uid,
            "publisherLabel" to "JARVIS Release Admin",
            "createdAt" to FieldValue.serverTimestamp()
        )

        return try {
            _uiState.update { it.copy(isSyncing = true, lastError = null) }
            val activeRef = firestore.collection(ACTIVE_CONFIG_COLLECTION).document(ACTIVE_CONFIG_DOC_ID)
            val existing = activeRef.get().await()
            if (!existing.exists()) {
                configMap["createdAt"] = FieldValue.serverTimestamp()
            } else {
                val createdTs = existing.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (createdTs != null) {
                    configMap["createdAt"] = createdTs
                } else {
                    configMap["createdAt"] = FieldValue.serverTimestamp()
                }
            }
            val batch = firestore.batch()
            batch.set(activeRef, configMap)
            batch.set(firestore.collection(RELEASES_COLLECTION).document(releaseId), releaseMap)
            batch.commit().await()
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    lastSyncStatus = if (safeAction == "rollback") {
                        "Rolled back to release snapshot as v$nextVersion."
                    } else {
                        "Published cloud config v$nextVersion to all eligible devices."
                    }
                )
            }
            Result.success(nextVersion)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "$ACTIVE_CONFIG_COLLECTION/$ACTIVE_CONFIG_DOC_ID", auth)
            _uiState.update { it.copy(isSyncing = false, lastError = msg, lastSyncStatus = msg) }
            Result.failure(IllegalStateException(msg))
        }
    }

    suspend fun rollbackToRelease(release: ConfigRelease): Result<Long> {
        val draft = CloudPublishDraft(
            aiModel = release.aiModel,
            systemPrompt = release.systemPrompt,
            temperature = release.temperature,
            minAppVersionCode = release.minAppVersionCode,
            featureFlags = FeatureFlags(
                enableCrossAppAutomation = release.enableCrossAppAutomation,
                enableCreativeStudio = release.enableCreativeStudio,
                enableElevenLabsVoice = release.enableElevenLabsVoice,
                enableStreamingChat = release.enableStreamingChat,
                enableOverlayAssistant = release.enableOverlayAssistant
            ),
            themeConfig = RemoteThemeConfig(
                themePreset = release.themePreset,
                primaryHex = release.primaryHex,
                orangeHex = release.orangeHex
            ),
            notes = "Rollback to v${release.versionNumber}: ${release.notes}".take(950)
        )
        return publishConfig(draft, action = "rollback")
    }

    private suspend fun ensureUserProfileExists(user: CloudUserState) {
        try {
            val ref = firestore.collection(USERS_COLLECTION).document(user.uid)
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "displayName" to user.displayName.take(80),
                "syncEnabled" to true,
                "lastAppVersionCode" to BuildConfig.VERSION_CODE.toLong(),
                "lastSyncedConfigVersion" to _uiState.value.activeConfig.versionNumber,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                snap.getTimestamp("createdAt")?.let { payload["createdAt"] = it }
                    ?: run { payload["createdAt"] = FieldValue.serverTimestamp() }
                ref.set(payload, SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "$USERS_COLLECTION/${user.uid}", auth)
        }
    }

    private suspend fun reportDeviceDiagnostic(
        config: CloudConfig,
        compat: CompatibilityState,
        syncMessage: String
    ) {
        val user = _uiState.value.currentUser ?: return
        val deviceId = "dev_${user.uid.take(16)}_${Build.MODEL.replace(Regex("[^a-zA-Z0-9]"), "_").take(24)}"
        try {
            val ref = firestore.collection(DIAGNOSTICS_COLLECTION).document(deviceId)
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "userId" to user.uid,
                "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}".take(100),
                "androidVersion" to (Build.VERSION.RELEASE ?: "unknown").take(32),
                "appVersionCode" to BuildConfig.VERSION_CODE.toLong(),
                "appliedConfigVersion" to if (compat == CompatibilityState.COMPATIBLE) config.versionNumber else 0L,
                "compatibilityStatus" to when (compat) {
                    CompatibilityState.COMPATIBLE -> "compatible"
                    CompatibilityState.UPDATE_REQUIRED -> "update_required"
                    CompatibilityState.FALLBACK_LOCAL -> "fallback_local"
                },
                "remoteConfigActive" to _uiState.value.isRemoteConfigActive,
                "lastSyncMessage" to syncMessage.take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                snap.getTimestamp("createdAt")?.let { payload["createdAt"] = it }
                    ?: run { payload["createdAt"] = FieldValue.serverTimestamp() }
                ref.set(payload, SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "$DIAGNOSTICS_COLLECTION/$deviceId", auth)
        }
    }

    private fun CloudPublishDraft.primaryHex(): String = themeConfig.primaryHex
    private fun CloudPublishDraft.orangeHex(): String = themeConfig.orangeHex

    fun close() {
        stopListeners()
        runCatching { auth.removeAuthStateListener(authStateListener) }
    }
}

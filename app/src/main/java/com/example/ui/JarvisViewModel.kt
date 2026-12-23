package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApplication
import com.example.accessibility.ScreenSnapshot
import com.example.ai.ConnectionDiagnostics
import com.example.ai.SmartAiToolType
import com.example.agent.AgentApprovalRequest
import com.example.agent.AgentProgressSnapshot
import com.example.agent.AgentTask
import com.example.agent.CommunicationDraft
import com.example.agent.ReplyTone
import com.example.automation.AutonomousTask
import com.example.automation.ConfirmationRequest
import com.example.core.DeviceTelemetry
import com.example.core.JarvisCoreState
import com.example.core.LaunchableApp
import com.example.core.PermissionStatusItem
import com.example.database.AgentFeedbackEntity
import com.example.database.ChatMessageEntity
import com.example.database.ConversationThreadEntity
import com.example.database.MemoryCategory
import com.example.database.MemoryEntity
import com.example.database.NoteEntity
import com.example.database.ReminderEntity
import com.example.database.TaskHistoryEntity
import com.example.integrations.AppIntegrationState
import com.example.oauth.AccountConnectionView
import com.example.oauth.AgentAccessDecision
import com.example.oauth.OAuthAgentDomain
import com.example.oauth.OAuthDashboardMetrics
import com.example.oauth.OAuthError
import com.example.voice.InstalledVoiceModelInfo
import com.example.voice.VoiceDownloadProgress
import com.example.voice.VoiceModelSpec
import com.example.voice.VoiceModelStatus
import com.example.voice.VoiceTelemetry
import com.example.overlay.JarvisOverlayService
import com.example.settings.AccentPreset
import com.example.settings.AnimationIntensity
import com.example.settings.AssistantLanguage
import com.example.settings.JarvisSettings
import com.example.settings.ListeningMode
import com.example.settings.ThemeMode
import com.example.tools.CalculatorEngine
import com.example.tools.DocumentPreview
import com.example.tools.TimerState
import com.example.tools.WeatherReport
import com.example.ui.components.AvatarMood
import com.example.wakeword.WakeWordService
import com.example.wakeword.WakeWordState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class JarvisViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as JarvisApplication).container

    val settings: StateFlow<JarvisSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisSettings())

    val coreState: StateFlow<JarvisCoreState> = container.coreState
    val avatarMood: StateFlow<AvatarMood> = container.avatarMood
    val lastReactionText: StateFlow<String> = container.lastReactionText
    val streamingReply: StateFlow<String> = container.streamingReply
    val isFirebaseConnected: Boolean get() = container.aiRepository.isFirebaseConnected
    val aiStatusLabel: String get() = container.aiRepository.connectionStatusLabel
    val aiDiagnostics: StateFlow<ConnectionDiagnostics> = container.aiConnectorManager.diagnostics
    fun testAiConnection() {
        viewModelScope.launch { container.aiConnectorManager.testConnection() }
    }
    val isSpeaking: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        container.speechController.isSpeaking,
        container.ttsEngine.isSpeaking,
        container.elevenLabsPlaybackController.isPlaying
    ) { neural, system, eleven -> neural || system || eleven }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val neuralAudioLevel: StateFlow<Float> = container.speechController.audioLevel
    val neuralVoiceStatus: StateFlow<VoiceModelStatus> = container.voiceModelManager.status
    val installedNeuralModel: StateFlow<InstalledVoiceModelInfo?> = container.voiceModelManager.installedModel
    val neuralDownloadProgress: StateFlow<VoiceDownloadProgress?> = container.voiceModelManager.downloadProgress
    val neuralModelError: StateFlow<String?> = container.voiceModelManager.lastError
    val neuralVoiceTelemetry: StateFlow<VoiceTelemetry> = container.jarvisVoiceEngine.telemetry
    val availableVoices: StateFlow<List<String>> = container.ttsEngine.availableVoices
    val isVoiceListening: StateFlow<Boolean> = container.voiceCommandEngine.isListening
    val partialTranscript: StateFlow<String> = container.voiceCommandEngine.partialText
    val voiceRmsLevel: StateFlow<Float> = container.voiceCommandEngine.rmsLevel
    val voiceError: StateFlow<String?> = container.voiceCommandEngine.lastError

    val wakeWordState: StateFlow<WakeWordState> = container.wakeWordEngine.state
    val wakeWordAudioLevel: StateFlow<Float> = container.wakeWordEngine.audioLevel
    val wakeServiceRunning: StateFlow<Boolean> = WakeWordService.serviceRunning
    val overlayActive: StateFlow<Boolean> = JarvisOverlayService.isOverlayActive

    val activeTask: StateFlow<AutonomousTask?> = container.multiTaskEngine.activeTask
    val queuedTasks: StateFlow<List<AutonomousTask>> = container.multiTaskEngine.queuedTasks
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = container.confirmationManager.pendingRequest

    // Persistent Autonomous Agent Engine
    val agentTasks: StateFlow<List<AgentTask>> = container.agentTaskManager.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val agentProgress: StateFlow<AgentProgressSnapshot> = container.agentTaskManager.progressSnapshot
    val agentApproval: StateFlow<AgentApprovalRequest?> = container.agentTaskManager.pendingApproval
    val communicationDrafts: StateFlow<List<CommunicationDraft>> = container.agentTaskManager.communicationDrafts
    val lastCommunicationSummary: StateFlow<String?> = container.agentTaskManager.lastCommunicationSummary
    val agentFeedback: StateFlow<List<AgentFeedbackEntity>> = container.agentTaskManager.feedbackList
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Universal App Connectivity (105 apps)
    val appIntegrations: StateFlow<List<AppIntegrationState>> = container.appIntegrationManager.states

    // Universal OAuth 2.0 Authentication System
    val oauthConnections: StateFlow<List<AccountConnectionView>> = container.universalOAuthManager.connectionViews
    val oauthMetrics: StateFlow<OAuthDashboardMetrics> = container.universalOAuthManager.dashboardMetrics
    val oauthActiveProviderId: StateFlow<String?> = container.universalOAuthManager.activeProviderId
    val oauthLastError: StateFlow<OAuthError?> = container.universalOAuthManager.lastError

    val chatMessages: StateFlow<List<ChatMessageEntity>> = container.memoryRepository.chatMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversationThreads: StateFlow<List<ConversationThreadEntity>> = container.memoryRepository.conversationThreads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeThreadId = MutableStateFlow("default_thread")
    val activeThreadId: StateFlow<String> = _activeThreadId.asStateFlow()

    val activeThreadMessages: StateFlow<List<ChatMessageEntity>> =
        kotlinx.coroutines.flow.combine(chatMessages, _activeThreadId) { all, threadId ->
            all.filter { it.conversationId == threadId }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = container.memoryRepository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val taskHistory: StateFlow<List<TaskHistoryEntity>> = container.memoryRepository.taskHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = container.notesRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> = container.remindersRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val timerState: StateFlow<TimerState> = container.timerController.state

    private val _permissionStatuses = MutableStateFlow<List<PermissionStatusItem>>(emptyList())
    val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

    private val _deviceTelemetry = MutableStateFlow(container.deviceInfoProvider.snapshot())
    val deviceTelemetry: StateFlow<DeviceTelemetry> = _deviceTelemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<LaunchableApp>>(emptyList())
    val installedApps: StateFlow<List<LaunchableApp>> = _installedApps.asStateFlow()

    private val _screenSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
    val screenSnapshot: StateFlow<ScreenSnapshot?> = _screenSnapshot.asStateFlow()

    private val _weatherReport = MutableStateFlow<WeatherReport?>(null)
    val weatherReport: StateFlow<WeatherReport?> = _weatherReport.asStateFlow()

    private val _weatherError = MutableStateFlow<String?>(null)
    val weatherError: StateFlow<String?> = _weatherError.asStateFlow()

    private val _weatherLoading = MutableStateFlow(false)
    val weatherLoading: StateFlow<Boolean> = _weatherLoading.asStateFlow()

    private val _smartToolOutput = MutableStateFlow("")
    val smartToolOutput: StateFlow<String> = _smartToolOutput.asStateFlow()

    private val _documentPreview = MutableStateFlow<DocumentPreview?>(null)
    val documentPreview: StateFlow<DocumentPreview?> = _documentPreview.asStateFlow()

    private val _selectedPhotoUri = MutableStateFlow<Uri?>(null)
    val selectedPhotoUri: StateFlow<Uri?> = _selectedPhotoUri.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        refreshPermissionsAndTelemetry()
        loadInstalledApps()
        container.agentTaskManager.startObserving()
        refreshAppIntegrations()
        refreshOAuthAccounts()

        viewModelScope.launch {
            WakeWordService.wakeEvents.collectLatest {
                container.setCoreState(JarvisCoreState.ACTIVATING)
                kotlinx.coroutines.delay(420L)
                startVoiceCommandCapture()
            }
        }

        viewModelScope.launch {
            container.coreState.collectLatest { state ->
                if (state == JarvisCoreState.SUCCESS) {
                    kotlinx.coroutines.delay(1100L)
                    if (container.coreState.value == JarvisCoreState.SUCCESS) {
                        container.setCoreState(JarvisCoreState.IDLE)
                    }
                }
            }
        }
    }

    fun refreshPermissionsAndTelemetry() {
        _permissionStatuses.value = container.permissionManager.getAllStatuses()
        _deviceTelemetry.value = container.deviceInfoProvider.snapshot()
        _screenSnapshot.value = container.accessibilityController.inspectScreen()
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = container.installedAppsProvider.getLaunchableApps()
        }
    }

    fun sendCommand(text: String, speakReply: Boolean = true) {
        viewModelScope.launch {
            container.handleUserCommand(text, speakReply = speakReply, conversationId = _activeThreadId.value)
        }
    }

    fun sendCommandInActiveThread(text: String) = sendCommand(text, speakReply = settings.value.neuralAutoSpeakReplies)

    fun startNewChatThread() {
        viewModelScope.launch {
            val newId = container.memoryRepository.createThread("New Conversation")
            _activeThreadId.value = newId
        }
    }

    fun selectChatThread(threadId: String) {
        _activeThreadId.value = threadId
    }

    fun deleteChatThread(threadId: String) {
        viewModelScope.launch {
            container.memoryRepository.deleteThread(threadId)
            if (_activeThreadId.value == threadId) {
                _activeThreadId.value = "default_thread"
            }
        }
    }

    fun regenerateLastResponse() {
        val lastUser = activeThreadMessages.value.lastOrNull { it.role == "USER" } ?: return
        sendCommandInActiveThread(lastUser.text)
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    // Offline Neural Voice Center actions
    fun refreshNeuralVoiceState() {
        container.voiceModelManager.refreshInstalledState()
        container.jarvisVoiceEngine.refreshRuntimeAvailability()
    }

    fun selectNeuralVoiceModel(modelId: String) {
        viewModelScope.launch { container.settingsRepository.setNeuralVoiceModelId(modelId) }
    }

    fun importNeuralVoiceFromSaf(uri: Uri) {
        viewModelScope.launch {
            val res = container.voiceModelManager.importFromSafUri(uri)
            if (res.isSuccess) {
                val initRes = container.jarvisVoiceEngine.initialize(container.toVoiceSettings(settings.value))
                _statusBanner.value = if (initRes.isSuccess) {
                    "Offline neural voice installed and ready!"
                } else {
                    "Model imported. Note: ${initRes.exceptionOrNull()?.message}"
                }
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Voice model import failed."
            }
        }
    }

    fun downloadNeuralVoiceModel(spec: VoiceModelSpec, allowMetered: Boolean) {
        viewModelScope.launch {
            val res = container.voiceModelManager.downloadAndInstallModel(spec, allowMetered)
            if (res.isSuccess) {
                val initRes = container.jarvisVoiceEngine.initialize(container.toVoiceSettings(settings.value))
                _statusBanner.value = if (initRes.isSuccess) {
                    "${spec.displayName} installed & ready offline!"
                } else {
                    "Model installed. Note: ${initRes.exceptionOrNull()?.message}"
                }
            } else {
                val msg = res.exceptionOrNull()?.message
                if (msg != null && !msg.contains("paused", ignoreCase = true) && !msg.contains("cancelled", ignoreCase = true)) {
                    _statusBanner.value = msg
                }
            }
        }
    }

    fun pauseNeuralVoiceDownload() = container.voiceModelManager.pauseDownload()
    fun cancelNeuralVoiceOperation() = container.voiceModelManager.cancelActiveOperation()
    fun isOnMeteredNetwork(): Boolean = container.voiceModelManager.isOnMeteredNetwork()
    fun getNeuralVoiceFreeSpaceBytes(): Long = container.voiceModelManager.getAvailableFreeSpaceBytes()
    fun getNeuralVoiceUsedSpaceBytes(): Long = container.voiceModelManager.getStorageUsedBytes()

    fun deleteNeuralVoiceModel() {
        viewModelScope.launch {
            container.speechController.release()
            container.voiceModelManager.deleteInstalledModel()
            _statusBanner.value = "Offline voice model removed. AI chat remains active."
        }
    }

    fun previewNeuralVoice() {
        container.speechController.previewVoice(
            settings = container.toVoiceSettings(settings.value),
            onError = { err -> _statusBanner.value = err }
        )
    }

    fun speakTextOffline(text: String) {
        container.speechController.speak(
            text = text,
            settings = container.toVoiceSettings(settings.value),
            onError = { err -> _statusBanner.value = err }
        )
    }

    fun setNeuralVoiceRate(rate: Float) = viewModelScope.launch { container.settingsRepository.setNeuralVoiceRate(rate) }
    fun setNeuralVoicePitch(pitch: Float) = viewModelScope.launch { container.settingsRepository.setNeuralVoicePitch(pitch) }
    fun setNeuralVoiceVolume(vol: Float) = viewModelScope.launch { container.settingsRepository.setNeuralVoiceVolume(vol) }
    fun setNeuralAutoSpeak(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setNeuralAutoSpeak(enabled) }
    fun setNeuralAllowCellular(allow: Boolean) = viewModelScope.launch { container.settingsRepository.setNeuralAllowCellular(allow) }
    fun setNeuralCpuThreads(threads: Int) = viewModelScope.launch { container.settingsRepository.setNeuralCpuThreads(threads) }

    fun startVoiceCommandCapture() {
        if (!container.permissionManager.isMicrophoneGranted()) {
            container.recordError("Microphone permission is required for voice commands.")
            _statusBanner.value = "Grant Microphone permission in Permissions to speak."
            return
        }
        container.setCoreState(JarvisCoreState.LISTENING)
        container.voiceCommandEngine.startListening(
            languageTag = settings.value.language.code,
            onResult = { spoken ->
                sendCommand(spoken, speakReply = true)
            },
            onNoMatch = { tip ->
                container.setCoreState(JarvisCoreState.IDLE)
                container.updateAvatarReaction("Didn't catch that", AvatarMood.IDLE)
                _statusBanner.value = tip
                if (settings.value.wakeWordEnabled) {
                    WakeWordService.resumeListening(getApplication())
                }
            },
            onError = { err ->
                container.recordError(err)
                if (settings.value.wakeWordEnabled) {
                    WakeWordService.resumeListening(getApplication())
                }
            }
        )
    }

    fun stopVoiceListening() {
        container.voiceCommandEngine.stopListening()
        container.setCoreState(JarvisCoreState.IDLE)
    }

    fun stopSpeaking() {
        container.speechController.stop()
        container.ttsEngine.stop()
        container.elevenLabsTtsManager.stop()
        container.setCoreState(JarvisCoreState.IDLE)
    }

    fun toggleWakeWordService(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            container.wakeWordEngine.configure(
                phrase = settings.value.wakePhrase,
                sensitivityValue = settings.value.wakeWordSensitivity
            )
            if (enabled) {
                if (!container.permissionManager.isMicrophoneGranted()) {
                    _statusBanner.value = "Microphone permission must be granted before starting Wake-Word service."
                    container.settingsRepository.setWakeWordEnabled(false)
                    return@launch
                }
                container.settingsRepository.setWakeWordEnabled(true)
                WakeWordService.startService(context)
            } else {
                container.settingsRepository.setWakeWordEnabled(false)
                WakeWordService.stopService(context)
            }
        }
    }

    fun toggleOverlay(context: Context, show: Boolean) {
        if (show) {
            if (!container.permissionManager.isOverlayGranted()) {
                _statusBanner.value = "Display Over Other Apps permission is required."
                context.startActivity(container.permissionManager.createOverlaySettingsIntent())
                return
            }
            JarvisOverlayService.startOverlay(context)
        } else {
            JarvisOverlayService.stopOverlay(context)
        }
    }

    fun launchSiriOverlayPanel(context: Context) {
        if (!container.permissionManager.isOverlayGranted()) {
            _statusBanner.value = "Grant Display Over Other Apps to launch the Siri-style overlay."
            context.startActivity(container.permissionManager.createOverlaySettingsIntent())
            return
        }
        JarvisOverlayService.startOverlay(context, openPanelImmediately = true)
    }

    // Autonomous task controls
    fun pauseTasks() = container.multiTaskEngine.pause()
    fun resumeTasks() = container.multiTaskEngine.resume()
    fun cancelTasks() = container.multiTaskEngine.cancelAll()
    fun submitConfirmation(approved: Boolean, selectedCandidate: String? = null) {
        container.confirmationManager.submitDecision(approved, selectedCandidate)
    }

    fun inspectCurrentScreen() {
        _screenSnapshot.value = container.accessibilityController.inspectScreen()
        viewModelScope.launch {
            val res = container.screenUnderstandingEngine.inspectAndAnalyze("Read and summarize my current screen.")
            _smartToolOutput.value = res.text
        }
    }

    // Autonomous Agent Engine actions
    fun startAgentTask(instruction: String) {
        viewModelScope.launch {
            container.agentTaskManager.startTask(instruction, useAiRefinement = true)
            _statusBanner.value = "Agent task dispatched."
        }
    }

    fun scheduleBackgroundAgentTask(instruction: String, delayMinutes: Long = 1L) {
        viewModelScope.launch {
            container.agentTaskManager.scheduleBackgroundTask(instruction, delayMinutes)
            _statusBanner.value = "Queued via WorkManager (battery-friendly)."
        }
    }

    fun pauseAgentTask(taskId: String) {
        viewModelScope.launch { container.agentTaskManager.pauseTask(taskId) }
    }

    fun resumeAgentTask(taskId: String) {
        viewModelScope.launch { container.agentTaskManager.resumeTask(taskId) }
    }

    fun stopAgentTask(taskId: String) {
        viewModelScope.launch { container.agentTaskManager.stopTask(taskId) }
    }

    fun submitAgentApproval(approved: Boolean, editedDraft: String? = null) {
        container.agentTaskManager.submitApproval(approved, editedDraft)
    }

    fun saveAgentFeedback(taskId: String, outcome: String, correctionNote: String, learnedPreference: String?) {
        viewModelScope.launch {
            container.agentTaskManager.saveFeedback(taskId, outcome, correctionNote, learnedPreference)
            _statusBanner.value = "Feedback saved for future plans."
        }
    }

    fun analyzeNotificationsAndDraftReplies(tone: ReplyTone) {
        viewModelScope.launch {
            container.agentTaskManager.analyzeNotificationsAndDraftReplies(tone)
        }
    }

    // Universal App Connect actions
    fun refreshAppIntegrations() {
        viewModelScope.launch { container.appIntegrationManager.refreshAll() }
    }

    fun connectIntegration(appId: String) {
        viewModelScope.launch {
            container.appIntegrationManager.connectApp(appId)
            _statusBanner.value = "Connection metadata saved."
        }
    }

    fun disconnectIntegration(appId: String) {
        viewModelScope.launch {
            container.appIntegrationManager.disconnectApp(appId)
            _statusBanner.value = "Disconnected integration."
        }
    }

    fun checkIntegrationHealth(appId: String) {
        viewModelScope.launch {
            val res = container.appIntegrationManager.checkSingleHealth(appId)
            res?.let { _statusBanner.value = "${it.profile.appName}: ${it.healthSummary}" }
        }
    }

    fun masterDisconnectIntegrations() {
        viewModelScope.launch {
            container.appIntegrationManager.masterDisconnectAndClear()
            _statusBanner.value = "All app connections disconnected & cleared."
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        container.appPermissionManager.openNotificationListenerSettings()
    }

    // Universal OAuth 2.0 Account Actions
    fun refreshOAuthAccounts() {
        viewModelScope.launch { container.universalOAuthManager.refreshDashboardState() }
    }

    fun startOAuthConnection(providerId: String, requestedScopes: List<String>? = null) {
        viewModelScope.launch {
            val res = container.universalOAuthManager.beginConnection(providerId, requestedScopes, launchBrowser = true)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Could not start OAuth sign-in."
            } else {
                _statusBanner.value = "Opening official provider sign-in page..."
            }
        }
    }

    fun cancelOAuthConnection(providerId: String? = null) {
        viewModelScope.launch { container.universalOAuthManager.cancelPendingAuth(providerId) }
    }

    fun refreshOAuthToken(providerId: String) {
        viewModelScope.launch {
            val res = container.universalOAuthManager.refreshSession(providerId)
            _statusBanner.value = if (res.isSuccess) {
                "Session refreshed securely."
            } else {
                res.exceptionOrNull()?.message ?: "Refresh failed — reconnect required."
            }
        }
    }

    fun validateOAuthConnection(providerId: String) {
        viewModelScope.launch {
            val res = container.universalOAuthManager.validateConnection(providerId)
            _statusBanner.value = if (res.isSuccess) {
                "Connection verified."
            } else {
                res.exceptionOrNull()?.message ?: "Connection check failed."
            }
        }
    }

    fun disconnectOAuthAccount(providerId: String) {
        viewModelScope.launch {
            val result = container.universalOAuthManager.disconnect(providerId)
            _statusBanner.value = if (result.remoteRevoked) {
                "Account revoked remotely & local encrypted tokens wiped."
            } else {
                "Local encrypted tokens wiped & account disconnected."
            }
        }
    }

    fun disconnectAllOAuthAccounts() {
        viewModelScope.launch {
            container.universalOAuthManager.disconnectAll()
            _statusBanner.value = "All OAuth tokens securely wiped and disconnected."
        }
    }

    suspend fun checkOAuthAgentAccess(
        agentDomain: OAuthAgentDomain,
        providerId: String,
        requiredScopes: List<String> = emptyList(),
        isExternalWriteAction: Boolean = false
    ): AgentAccessDecision = container.universalOAuthManager.checkAgentAccess(
        agentDomain = agentDomain,
        providerId = providerId,
        requiredScopes = requiredScopes,
        isExternalWriteAction = isExternalWriteAction
    )

    fun clearOAuthError() {
        container.universalOAuthManager.clearLastError()
    }

    fun findOAuthProviderForApp(appId: String, packageName: String, appName: String) =
        container.oauthProviderRegistry.findForApp(appId, packageName, appName)

    fun getStoredPublicClientId(providerId: String): String {
        val groupKey = com.example.oauth.OAuthRuntimeConfigStore.clientGroupKeyFor(providerId)
        return container.oauthRuntimeConfigStore.getPublicClientId(groupKey)
    }

    fun getStoredBackendExchangeUrl(): String =
        container.oauthRuntimeConfigStore.getBackendExchangeUrl()

    fun savePublicOAuthConfigAndConnect(
        providerId: String,
        publicClientId: String,
        backendExchangeUrl: String?
    ): Result<Unit> {
        val cleanedClientId = publicClientId.trim()
        if (cleanedClientId.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your public OAuth Client ID first (never paste a client secret or password)."))
        }
        if (!backendExchangeUrl.isNullOrBlank()) {
            val urlRes = container.oauthRuntimeConfigStore.setBackendExchangeUrl(backendExchangeUrl)
            if (urlRes.isFailure) return urlRes
        }
        val groupKey = com.example.oauth.OAuthRuntimeConfigStore.clientGroupKeyFor(providerId)
        container.oauthRuntimeConfigStore.setPublicClientId(groupKey, cleanedClientId)
        startOAuthConnection(providerId)
        return Result.success(Unit)
    }

    fun hasBackendExchangeConfigured(): Boolean =
        com.example.BuildConfig.OAUTH_BACKEND_EXCHANGE_URL.startsWith("https://", ignoreCase = true) ||
            container.oauthRuntimeConfigStore.getBackendExchangeUrl().startsWith("https://", ignoreCase = true)

    // App launch & Registry
    fun allAppIntegrations() = container.actionRegistry.allIntegrations()
    fun launchPackage(packageName: String): Boolean = container.appIntegrationManager.launchApp(packageName)

    // Permission setting intents
    fun openOverlaySettings(context: Context) = context.startActivity(container.permissionManager.createOverlaySettingsIntent())
    fun openAccessibilitySettings(context: Context) = context.startActivity(container.permissionManager.createAccessibilitySettingsIntent())
    fun getDefaultAssistantRoleIntent() = container.permissionManager.createDefaultAssistantRoleIntent()
    fun openDefaultAssistantSettings(context: Context) = context.startActivity(container.permissionManager.createDefaultAssistantSettingsIntent())
    fun openAppDetailsSettings(context: Context) = context.startActivity(container.permissionManager.createAppDetailsSettingsIntent())

    // Tools
    fun evaluateMath(expr: String): Result<String> =
        CalculatorEngine.evaluate(expr).map { CalculatorEngine.formatResult(it) }

    fun saveNote(id: Long = 0, title: String, content: String, tag: String = "General") {
        viewModelScope.launch { container.notesRepository.saveNote(id, title, content, tag) }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { container.notesRepository.deleteNote(id) }
    }

    fun addReminder(title: String, delayMinutes: Int) {
        viewModelScope.launch { container.remindersRepository.addReminder(getApplication(), title, delayMinutes) }
    }

    fun toggleReminder(id: Long, completed: Boolean) {
        viewModelScope.launch { container.remindersRepository.toggleCompleted(id, completed) }
    }

    fun deleteReminder(id: Long) {
        viewModelScope.launch { container.remindersRepository.deleteReminder(id) }
    }

    fun startTimer(seconds: Int, label: String) = container.timerController.start(seconds, label)
    fun pauseTimer() = container.timerController.pause()
    fun resumeTimer() = container.timerController.resume()
    fun cancelTimer() = container.timerController.cancel()

    fun fetchWeather(city: String) {
        viewModelScope.launch {
            _weatherLoading.value = true
            _weatherError.value = null
            container.settingsRepository.setManualWeatherCity(city)
            container.weatherService.fetchWeatherForCity(city)
                .onSuccess { _weatherReport.value = it }
                .onFailure { _weatherError.value = it.localizedMessage ?: "Failed to load weather." }
            _weatherLoading.value = false
        }
    }

    fun runSmartAiTool(type: SmartAiToolType, input: String, targetLang: String? = null) {
        viewModelScope.launch {
            val res = container.aiRepository.runSmartTool(type, input, targetLang)
            _smartToolOutput.value = res.text
        }
    }

    fun loadDocument(uri: Uri) {
        container.fileAssistantTool.readTextDocument(uri)
            .onSuccess { _documentPreview.value = it }
            .onFailure { _statusBanner.value = "Failed to read file: ${it.localizedMessage}" }
    }

    fun setSelectedPhoto(uri: Uri?) {
        _selectedPhotoUri.value = uri
    }

    // Memory Manager
    fun saveMemory(category: MemoryCategory, key: String, value: String) {
        viewModelScope.launch {
            container.memoryRepository.saveMemory(category, key, value, settings.value.memoryEnabled)
                .onFailure { _statusBanner.value = it.message }
        }
    }

    fun updateMemory(memory: MemoryEntity) {
        viewModelScope.launch {
            container.memoryRepository.updateMemory(memory)
                .onFailure { _statusBanner.value = it.message }
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { container.memoryRepository.deleteMemory(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.memoryRepository.clearTaskHistory()
            container.memoryRepository.clearChatHistory()
            _statusBanner.value = "Task and chat history cleared."
        }
    }

    fun clearAllPersonalData() {
        viewModelScope.launch {
            container.memoryRepository.clearAllPersonalData()
            _statusBanner.value = "All personal memories and history wiped."
        }
    }

    // Settings updates
    fun completeOnboarding() = viewModelScope.launch { container.settingsRepository.setOnboardingCompleted(true) }
    fun setPreferredName(name: String) = viewModelScope.launch { container.settingsRepository.setPreferredName(name) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { container.settingsRepository.setThemeMode(mode) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { container.settingsRepository.setAccentPreset(preset) }
    fun setCustomAccent(argb: Long) = viewModelScope.launch { container.settingsRepository.setCustomAccent(argb) }
    fun setAnimationIntensity(intensity: AnimationIntensity) = viewModelScope.launch { container.settingsRepository.setAnimationIntensity(intensity) }
    fun setGeminiModel(model: String) = viewModelScope.launch { container.settingsRepository.setGeminiModel(model) }
    fun setLanguage(lang: AssistantLanguage) = viewModelScope.launch { container.settingsRepository.setLanguage(lang) }
    fun setWakePhrase(phrase: String) = viewModelScope.launch { container.settingsRepository.setWakePhrase(phrase) }
    fun setScreenOffWakeEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setScreenOffWakeEnabled(enabled)
            if (wakeServiceRunning.value) {
                WakeWordService.startService(context)
            }
        }
    }
    fun openBatteryOptimizationSettings(context: Context) {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    fun setWakeSensitivity(value: Float) = viewModelScope.launch { container.settingsRepository.setWakeWordSensitivity(value) }
    fun setListeningMode(mode: ListeningMode) = viewModelScope.launch { container.settingsRepository.setListeningMode(mode) }
    fun setTtsSpeed(speed: Float) = viewModelScope.launch { container.settingsRepository.setTtsSpeed(speed) }
    fun setTtsVolume(volume: Float) = viewModelScope.launch { container.settingsRepository.setTtsVolume(volume) }
    fun setTtsVoice(voice: String) = viewModelScope.launch { container.settingsRepository.setTtsVoice(voice) }
    fun setOverlaySize(sizeDp: Int) = viewModelScope.launch { container.settingsRepository.setOverlaySize(sizeDp) }
    fun setOverlayOpacity(opacity: Float) = viewModelScope.launch { container.settingsRepository.setOverlayOpacity(opacity) }
    fun setMemoryEnabled(enabled: Boolean) = viewModelScope.launch { container.settingsRepository.setMemoryEnabled(enabled) }
    fun setRequireConfirmation(req: Boolean) = viewModelScope.launch { container.settingsRepository.setRequireConfirmation(req) }
    fun clearStatusBanner() { _statusBanner.value = null }

    private val _openChatRequest = MutableStateFlow(false)
    val openChatRequest: StateFlow<Boolean> = _openChatRequest.asStateFlow()
    fun requestOpenChat() { _openChatRequest.value = true }
    fun consumeOpenChatRequest() { _openChatRequest.value = false }

    fun buildDiagnosticReport(): String = container.buildDiagnosticReport(settings.value)

    // ─── One-Install Cloud Update Architecture ──────────────────────────
    val cloudUpdateState: StateFlow<com.example.cloud.CloudUpdateUiState> =
        container.cloudConfigRepository.uiState
    val playUpdateState: StateFlow<com.example.cloud.NativeUpdateCheckResult> =
        container.playInAppUpdateManager.state

    fun startCloudSync() {
        container.cloudConfigRepository.start()
    }

    fun signInCloudWithGoogle(context: Context) {
        viewModelScope.launch {
            val res = container.cloudConfigRepository.signInWithGoogle()
            res.onFailure { _statusBanner.value = it.message ?: "Google Sign-In failed." }
            res.onSuccess { user ->
                _statusBanner.value = if (user.isAdmin) "Signed in as verified JARVIS Admin." else "Cloud sync active for ${user.displayName}."
            }
        }
    }

    fun signOutCloud() {
        viewModelScope.launch {
            container.cloudConfigRepository.signOut()
            _statusBanner.value = "Signed out of cloud sync."
        }
    }

    fun refreshRemoteConfig() {
        viewModelScope.launch {
            val res = container.cloudConfigRepository.fetchRemoteConfigDefaults()
            _statusBanner.value = if (res.isSuccess) "Remote Config refreshed." else "Remote Config fetch skipped; using defaults."
        }
    }

    fun publishCloudConfig(draft: com.example.cloud.CloudPublishDraft) {
        viewModelScope.launch {
            container.cloudConfigRepository.publishConfig(draft)
                .onSuccess { v -> _statusBanner.value = "Published cloud config v$v to all compatible devices." }
                .onFailure { err -> _statusBanner.value = err.message ?: "Publish failed." }
        }
    }

    fun rollbackCloudConfig(release: com.example.cloud.ConfigRelease) {
        viewModelScope.launch {
            container.cloudConfigRepository.rollbackToRelease(release)
                .onSuccess { v -> _statusBanner.value = "Rolled back configuration as v$v." }
                .onFailure { err -> _statusBanner.value = err.message ?: "Rollback failed." }
        }
    }

    fun checkPlayNativeUpdate() {
        viewModelScope.launch {
            val res = container.playInAppUpdateManager.checkForNativeUpdate()
            _statusBanner.value = res.message
        }
    }

    fun launchPlayNativeUpdate(activity: android.app.Activity) {
        val started = container.playInAppUpdateManager.startUpdateFlow(activity)
        if (!started) {
            _statusBanner.value = "Google Play update flow is unavailable for this build."
        }
    }

    // ─── ElevenLabs Neural Voice ────────────────────────────────────────
    val elevenLabsConfig: StateFlow<com.example.voice.elevenlabs.ElevenLabsConfig> =
        container.elevenLabsConfigManager.config
    val elevenLabsDiagnostics: StateFlow<com.example.voice.elevenlabs.ElevenLabsDiagnostics> =
        container.elevenLabsTtsManager.diagnostics
    val elevenLabsVoices: StateFlow<List<com.example.voice.elevenlabs.ElevenLabsVoiceProfile>> =
        container.elevenLabsTtsManager.voices
    val elevenLabsPlaying: StateFlow<Boolean> =
        container.elevenLabsPlaybackController.isPlaying

    fun updateElevenLabsConfig(transform: (com.example.voice.elevenlabs.ElevenLabsConfig) -> com.example.voice.elevenlabs.ElevenLabsConfig) {
        container.elevenLabsConfigManager.update(transform)
    }

    fun saveElevenLabsApiKey(apiKey: String) {
        container.elevenLabsConfigManager.saveApiKey(apiKey)
            .onSuccess { _statusBanner.value = "ElevenLabs key encrypted in Android Keystore." }
            .onFailure { _statusBanner.value = "Failed to encrypt key: ${it.message}" }
    }

    fun clearElevenLabsApiKey() {
        container.elevenLabsConfigManager.clearApiKey()
        _statusBanner.value = "ElevenLabs API key removed from Keystore."
    }

    fun testElevenLabsConnection() {
        viewModelScope.launch {
            val diag = container.elevenLabsTtsManager.testConnection()
            _statusBanner.value = diag.statusMessage
        }
    }

    fun previewElevenLabsVoice(sampleText: String) {
        viewModelScope.launch {
            container.elevenLabsPreviewManager.preview(
                sampleText = sampleText,
                onFallback = { text -> speakTextOffline(text) },
                onError = { msg -> _statusBanner.value = msg }
            )
        }
    }

    fun stopElevenLabsPlayback() {
        container.elevenLabsTtsManager.stop()
    }

    // ─── Cross-App Accessibility Automation ─────────────────────────────
    val crossAppState: StateFlow<com.example.automation.crossapp.CrossAppExecutionState> =
        container.crossAppExecutionEngine.state

    fun startGeminiToWhatsAppWorkflow(prompt: String, recipient: String, caption: String = "") {
        val plan = container.crossAppExecutionEngine.taskPlanner.planGeminiImageToWhatsApp(prompt, recipient, caption)
        container.crossAppExecutionEngine.startPlan(plan)
    }

    fun pauseCrossAppTask() = container.crossAppExecutionEngine.pause()
    fun resumeCrossAppTask() = container.crossAppExecutionEngine.resume()
    fun stopCrossAppTask() = container.crossAppExecutionEngine.stopImmediately()
    fun resolveCrossAppConfirmation(approved: Boolean) = container.crossAppExecutionEngine.resolveConfirmation(approved)
}

package com.example.core

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.accessibility.AccessibilityController
import com.example.accessibility.AppNavigator
import com.example.ai.AiRepository
import com.example.ai.ChatTurn
import com.example.ai.FirebaseAiRepository
import com.example.agent.ActionController
import com.example.agent.AgentTaskManager
import com.example.agent.ApprovalManager
import com.example.agent.CommunicationAssistant
import com.example.agent.ProgressTracker
import com.example.agent.ScreenReader
import com.example.agent.TaskExecutor as AgentTaskExecutor
import com.example.agent.TaskMemory
import com.example.agent.TaskNotificationManager
import com.example.agent.TaskPlanner as AgentTaskPlanner
import com.example.agent.TaskRecoveryEngine
import com.example.agent.TaskScheduler
import com.example.automation.ActionRegistry
import com.example.automation.ConfirmationManager
import com.example.automation.MultiTaskEngine
import com.example.automation.ParsedCommandIntent
import com.example.automation.ScreenUnderstandingEngine
import com.example.automation.TaskExecutor
import com.example.automation.TaskParser
import com.example.automation.TaskPlanner
import com.example.automation.TaskQueue
import com.example.automation.TaskRecoveryManager
import com.example.automation.TaskVerifier
import com.example.database.JarvisDatabase
import com.example.integrations.AppCapabilityRegistry
import com.example.integrations.AppDiscoveryEngine
import com.example.integrations.AppIntegrationManager
import com.example.integrations.AppPermissionManager
import com.example.integrations.AppScreenUnderstanding
import com.example.integrations.AppWorkflowEngine
import com.example.integrations.IntegrationHealthMonitor
import com.example.integrations.OAuthConnectionManager
import com.example.integrations.UniversalActionEngine
import com.example.memory.MemoryRepository
import com.example.notifications.JarvisNotificationManager
import com.example.oauth.AccountConnectionDatabase
import com.example.oauth.AccountDisconnectManager
import com.example.oauth.AccountPermissionManager
import com.example.oauth.OAuthAuthorizationController
import com.example.oauth.OAuthCallbackHandler
import com.example.oauth.OAuthEndpointConfig
import com.example.oauth.OAuthProviderRegistry
import com.example.oauth.SecureTokenManager
import com.example.oauth.TokenRefreshManager
import com.example.oauth.UniversalOAuthManager
import com.example.settings.SettingsRepository
import com.example.tools.FileAssistantTool
import com.example.tools.NotesRepository
import com.example.tools.RemindersRepository
import com.example.tools.TimerController
import com.example.ui.components.AvatarMood
import com.example.tools.WeatherService
import com.example.voice.AudioPlayer
import com.example.voice.JarvisVoiceEngine
import com.example.voice.SpeechController
import com.example.voice.TextToSpeechEngine
import com.example.voice.VoiceCommandEngine
import com.example.voice.VoiceModelManager
import com.example.voice.VoiceSettings
import com.example.wakeword.WakeWordEngine
import com.example.wakeword.WakeWordService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class JarvisCoreState {
    IDLE,
    ACTIVATING,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING,
    SUCCESS,
    ERROR
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val voiceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settingsRepository by lazy { SettingsRepository(appContext) }
    val database by lazy { JarvisDatabase.getInstance(appContext) }
    val memoryRepository by lazy {
        MemoryRepository(
            database.memoryDao(),
            database.taskHistoryDao(),
            database.chatMessageDao()
        )
    }

    val permissionManager by lazy { PermissionManager(appContext) }
    val deviceInfoProvider by lazy { DeviceInfoProvider(appContext) }
    val installedAppsProvider by lazy { InstalledAppsProvider(appContext) }

    val aiCredentialManager by lazy { com.example.ai.SecureCredentialManager(appContext) }
    private val firebaseAiRepository by lazy { FirebaseAiRepository(aiCredentialManager) }
    val aiRepository: AiRepository by lazy { firebaseAiRepository }
    val aiProvider: com.example.ai.AIProvider by lazy { com.example.ai.GeminiProvider(firebaseAiRepository) }
    val aiConnectorManager by lazy {
        val manager = com.example.ai.AIConnectorManager(
            provider = aiProvider,
            credentials = aiCredentialManager,
            healthChecker = com.example.ai.ConnectionHealthChecker(aiProvider, aiCredentialManager)
        )
        firebaseAiRepository.attachDiagnosticsCallback { success, modelUsed, latencyMs, error ->
            if (success) manager.recordSuccess(modelUsed, latencyMs)
            else if (error != null) manager.recordFailure(error)
        }
        manager
    }

    val accessibilityController by lazy { AccessibilityController() }
    val appNavigator by lazy { AppNavigator(appContext, installedAppsProvider, accessibilityController) }
    val actionRegistry by lazy { ActionRegistry() }
    val confirmationManager by lazy { ConfirmationManager() }
    val taskParser by lazy { TaskParser(actionRegistry, installedAppsProvider) }
    val taskPlanner by lazy { TaskPlanner(taskParser) }
    val taskQueue by lazy { TaskQueue() }
    val taskVerifier by lazy { TaskVerifier(accessibilityController) }
    val taskRecoveryManager by lazy { TaskRecoveryManager(accessibilityController) }
    val taskExecutor by lazy {
        TaskExecutor(
            appNavigator = appNavigator,
            accessibilityController = accessibilityController,
            confirmationManager = confirmationManager,
            verifier = taskVerifier,
            recoveryManager = taskRecoveryManager
        )
    }
    val multiTaskEngine by lazy {
        MultiTaskEngine(
            taskQueue = taskQueue,
            taskExecutor = taskExecutor,
            confirmationManager = confirmationManager,
            memoryRepository = memoryRepository
        )
    }
    val screenUnderstandingEngine by lazy {
        ScreenUnderstandingEngine(accessibilityController, aiRepository)
    }

    // Universal App Connectivity (105 apps across 11 categories)
    val screenReader by lazy { ScreenReader(accessibilityController) }
    val appDiscoveryEngine by lazy { AppDiscoveryEngine(appContext) }
    val appCapabilityRegistry by lazy { AppCapabilityRegistry() }
    val oauthConnectionManager by lazy { OAuthConnectionManager(appContext) }
    val appPermissionManager by lazy { AppPermissionManager(appContext, permissionManager) }
    val integrationHealthMonitor by lazy {
        IntegrationHealthMonitor(appDiscoveryEngine, appPermissionManager, oauthConnectionManager)
    }
    val universalActionEngine by lazy { UniversalActionEngine() }
    val appScreenUnderstanding by lazy { AppScreenUnderstanding(screenReader) }
    val appWorkflowEngine by lazy { AppWorkflowEngine() }
    val appIntegrationManager by lazy {
        AppIntegrationManager(
            discoveryEngine = appDiscoveryEngine,
            capabilityRegistry = appCapabilityRegistry,
            oauthManager = oauthConnectionManager,
            permissionManager = appPermissionManager,
            healthMonitor = integrationHealthMonitor,
            actionEngine = universalActionEngine,
            appScreenUnderstanding = appScreenUnderstanding,
            workflowEngine = appWorkflowEngine,
            connectionDao = database.appConnectionDao()
        )
    }

    // Universal OAuth 2.0 Authentication System
    val oauthRuntimeConfigStore by lazy { com.example.oauth.OAuthRuntimeConfigStore(appContext) }
    val oauthProviderRegistry by lazy {
        fun resolveClientId(buildConfigVal: () -> String, groupKey: String): () -> String = {
            runCatching { buildConfigVal() }.getOrDefault("").trim()
                .ifEmpty { oauthRuntimeConfigStore.getPublicClientId(groupKey) }
        }
        OAuthProviderRegistry(
            OAuthProviderRegistry.defaultProviders(
                googleClientId = resolveClientId({ com.example.BuildConfig.OAUTH_GOOGLE_CLIENT_ID }, "google"),
                microsoftClientId = resolveClientId({ com.example.BuildConfig.OAUTH_MICROSOFT_CLIENT_ID }, "microsoft"),
                notionClientId = resolveClientId({ com.example.BuildConfig.OAUTH_NOTION_CLIENT_ID }, "notion"),
                trelloClientId = resolveClientId({ com.example.BuildConfig.OAUTH_TRELLO_CLIENT_ID }, "trello"),
                asanaClientId = resolveClientId({ com.example.BuildConfig.OAUTH_ASANA_CLIENT_ID }, "asana"),
                slackClientId = resolveClientId({ com.example.BuildConfig.OAUTH_SLACK_CLIENT_ID }, "slack"),
                discordClientId = resolveClientId({ com.example.BuildConfig.OAUTH_DISCORD_CLIENT_ID }, "discord"),
                githubClientId = resolveClientId({ com.example.BuildConfig.OAUTH_GITHUB_CLIENT_ID }, "github"),
                gitlabClientId = resolveClientId({ com.example.BuildConfig.OAUTH_GITLAB_CLIENT_ID }, "gitlab"),
                canvaClientId = resolveClientId({ com.example.BuildConfig.OAUTH_CANVA_CLIENT_ID }, "canva"),
                figmaClientId = resolveClientId({ com.example.BuildConfig.OAUTH_FIGMA_CLIENT_ID }, "figma"),
                dropboxClientId = resolveClientId({ com.example.BuildConfig.OAUTH_DROPBOX_CLIENT_ID }, "dropbox"),
                spotifyClientId = resolveClientId({ com.example.BuildConfig.OAUTH_SPOTIFY_CLIENT_ID }, "spotify"),
                redditClientId = resolveClientId({ com.example.BuildConfig.OAUTH_REDDIT_CLIENT_ID }, "reddit"),
                linkedinClientId = resolveClientId({ com.example.BuildConfig.OAUTH_LINKEDIN_CLIENT_ID }, "linkedin"),
                xClientId = resolveClientId({ com.example.BuildConfig.OAUTH_X_CLIENT_ID }, "x_twitter")
            )
        )
    }
    val oauthCallbackHandler by lazy { OAuthCallbackHandler() }
    val secureTokenManager by lazy { SecureTokenManager(appContext) }
    val accountConnectionDatabase by lazy { AccountConnectionDatabase(database.accountConnectionDao()) }
    val oauthAuthorizationController by lazy {
        OAuthAuthorizationController(
            context = appContext,
            callbackHandler = oauthCallbackHandler,
            endpointConfig = OAuthEndpointConfig(
                exchangeUrlProvider = {
                    com.example.BuildConfig.OAUTH_BACKEND_EXCHANGE_URL.trim()
                        .ifEmpty { oauthRuntimeConfigStore.getBackendExchangeUrl() }
                },
                refreshUrlProvider = {
                    com.example.BuildConfig.OAUTH_BACKEND_REFRESH_URL.trim()
                        .ifEmpty { oauthRuntimeConfigStore.getBackendRefreshUrl() }
                },
                revokeUrlProvider = {
                    com.example.BuildConfig.OAUTH_BACKEND_REVOKE_URL.trim()
                        .ifEmpty { oauthRuntimeConfigStore.getBackendRevokeUrl() }
                }
            )
        )
    }
    val tokenRefreshManager by lazy {
        TokenRefreshManager(
            registry = oauthProviderRegistry,
            tokenManager = secureTokenManager,
            connectionDb = accountConnectionDatabase,
            authController = oauthAuthorizationController
        )
    }
    val accountPermissionManager by lazy {
        AccountPermissionManager(
            registry = oauthProviderRegistry,
            tokenManager = secureTokenManager,
            connectionDb = accountConnectionDatabase
        )
    }
    val accountDisconnectManager by lazy {
        AccountDisconnectManager(
            registry = oauthProviderRegistry,
            tokenManager = secureTokenManager,
            connectionDb = accountConnectionDatabase,
            callbackHandler = oauthCallbackHandler,
            authController = oauthAuthorizationController
        )
    }
    val universalOAuthManager by lazy {
        UniversalOAuthManager(
            registry = oauthProviderRegistry,
            authController = oauthAuthorizationController,
            callbackHandler = oauthCallbackHandler,
            tokenManager = secureTokenManager,
            tokenRefreshManager = tokenRefreshManager,
            connectionDb = accountConnectionDatabase,
            permissionManager = accountPermissionManager,
            disconnectManager = accountDisconnectManager
        )
    }

    // Persistent Autonomous Agent Engine
    val actionController by lazy { ActionController(appContext, accessibilityController, appNavigator, screenReader) }
    val taskMemory by lazy { TaskMemory(database.agentTaskDao(), database.agentFeedbackDao()) }
    val approvalManager by lazy { ApprovalManager() }
    val progressTracker by lazy { ProgressTracker() }
    val taskNotificationManager by lazy { TaskNotificationManager(appContext) }
    val taskRecoveryEngine by lazy { TaskRecoveryEngine(actionController, screenReader) }
    val communicationAssistant by lazy { CommunicationAssistant(aiRepository, screenReader) }
    val agentTaskPlanner by lazy {
        AgentTaskPlanner(appWorkflowEngine, universalActionEngine, aiRepository, taskMemory)
    }
    val agentTaskExecutor by lazy {
        AgentTaskExecutor(
            actionController = actionController,
            screenReader = screenReader,
            recoveryEngine = taskRecoveryEngine,
            approvalManager = approvalManager,
            communicationAssistant = communicationAssistant,
            actionEngine = universalActionEngine,
            aiRepository = aiRepository,
            taskMemory = taskMemory,
            notificationManager = taskNotificationManager
        )
    }
    val taskScheduler by lazy { TaskScheduler(appContext) }
    val agentTaskManager by lazy {
        AgentTaskManager(
            taskPlanner = agentTaskPlanner,
            taskExecutor = agentTaskExecutor,
            taskMemory = taskMemory,
            progressTracker = progressTracker,
            approvalManager = approvalManager,
            taskScheduler = taskScheduler,
            communicationAssistant = communicationAssistant
        )
    }

    val wakeWordEngine by lazy { WakeWordEngine(appContext) }
    val voiceCommandEngine by lazy { VoiceCommandEngine(appContext) }
    val ttsEngine by lazy { TextToSpeechEngine(appContext) }

    // Offline Neural Voice Engine (Sherpa-ONNX Piper/VITS — zero silent fallback to system TTS)
    val voiceModelManager by lazy { VoiceModelManager(appContext) }
    val jarvisVoiceEngine by lazy { JarvisVoiceEngine(voiceModelManager) }
    val audioPlayer by lazy { AudioPlayer(appContext) }
    val speechController by lazy { SpeechController(jarvisVoiceEngine, voiceModelManager, audioPlayer) }

    val notesRepository by lazy { NotesRepository(database.noteDao()) }
    val remindersRepository by lazy { RemindersRepository(database.reminderDao()) }
    val timerController by lazy { TimerController(appContext) }
    val weatherService by lazy { WeatherService() }
    val fileAssistantTool by lazy { FileAssistantTool(appContext) }

    // One-Install Cloud Update Architecture (Firebase Firestore + Remote Config + Play In-App Updates)
    val playInAppUpdateManager by lazy { com.example.cloud.PlayInAppUpdateManager(appContext) }
    val cloudConfigRepository by lazy {
        com.example.cloud.CloudConfigRepository(appContext) { remoteConfig ->
            aiRepository.updateSelectedModel(remoteConfig.aiModel)
        }
    }

    // ElevenLabs Neural Voice Subsystem (Keystore AES-256-GCM encrypted API key)
    val elevenLabsSecureStore by lazy { com.example.voice.elevenlabs.ElevenLabsSecureStore(appContext) }
    val elevenLabsConfigManager by lazy { com.example.voice.elevenlabs.VoiceConfigurationManager(elevenLabsSecureStore) }
    val elevenLabsProvider by lazy { com.example.voice.elevenlabs.ElevenLabsProvider() }
    val elevenLabsCacheManager by lazy { com.example.voice.elevenlabs.VoiceCacheManager(appContext) }
    val elevenLabsStreamingEngine by lazy { com.example.voice.elevenlabs.AudioStreamingEngine() }
    val elevenLabsPlaybackController by lazy { com.example.voice.elevenlabs.SpeechPlaybackController() }
    val elevenLabsFallbackManager by lazy { com.example.voice.elevenlabs.VoiceFallbackManager() }
    val elevenLabsTtsManager by lazy {
        com.example.voice.elevenlabs.ElevenLabsTTSManager(
            configManager = elevenLabsConfigManager,
            provider = elevenLabsProvider,
            streamingEngine = elevenLabsStreamingEngine,
            cacheManager = elevenLabsCacheManager,
            playbackController = elevenLabsPlaybackController,
            fallbackManager = elevenLabsFallbackManager
        )
    }
    val elevenLabsPreviewManager by lazy { com.example.voice.elevenlabs.VoicePreviewManager(elevenLabsTtsManager) }

    // Advanced Cross-App Accessibility Automation Engine (Gemini -> WhatsApp + 12-state Orb)
    val crossAppExecutionEngine by lazy {
        com.example.automation.crossapp.TaskExecutionEngine(appContext, accessibilityController)
    }

    private val _coreState = MutableStateFlow(JarvisCoreState.IDLE)
    val coreState: StateFlow<JarvisCoreState> = _coreState.asStateFlow()

    private val _avatarMood = MutableStateFlow(AvatarMood.IDLE)
    val avatarMood: StateFlow<AvatarMood> = _avatarMood.asStateFlow()

    private val _lastReactionText = MutableStateFlow("")
    val lastReactionText: StateFlow<String> = _lastReactionText.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _lastErrorLog = MutableStateFlow<String?>(null)
    val lastErrorLog: StateFlow<String?> = _lastErrorLog.asStateFlow()

    fun setCoreState(state: JarvisCoreState) {
        _coreState.value = state
        _avatarMood.value = AvatarMood.fromCoreState(state, _lastReactionText.value)
    }

    fun updateAvatarReaction(text: String, overrideMood: AvatarMood? = null) {
        val snippet = text.trim()
            .replace(Regex("\\s+"), " ")
            .take(44)
        if (snippet.isNotEmpty()) {
            _lastReactionText.value = snippet
        }
        _avatarMood.value = overrideMood ?: AvatarMood.fromCoreState(_coreState.value, text)
    }

    fun recordError(message: String) {
        Log.e("JarvisCore", message)
        _lastErrorLog.value = message
        _coreState.value = JarvisCoreState.ERROR
        _lastReactionText.value = message.take(42)
        _avatarMood.value = AvatarMood.ERROR
    }

    suspend fun handleUserCommand(
        rawCommand: String,
        speakReply: Boolean = true,
        conversationId: String = "default_thread"
    ): String {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return "Please say or type a command."
        val settings = settingsRepository.settingsFlow.first()
        aiRepository.updateSelectedModel(settings.selectedGeminiModel)
        memoryRepository.renameOrTouchThread(
            threadId = conversationId,
            title = trimmed.take(42)
        )
        // Fetch prior history BEFORE saving current user prompt to avoid duplicate consecutive "user" turns
        val priorHistory = memoryRepository.chatMessages.first()
            .filter { it.conversationId == conversationId }
            .takeLast(14)
            .map { ChatTurn(role = it.role, text = it.text) }
        memoryRepository.addChatMessage("USER", trimmed, conversationId = conversationId)
        _coreState.value = JarvisCoreState.THINKING
        val incomingMood = AvatarMood.fromText(trimmed)
        _avatarMood.value = if (incomingMood == AvatarMood.IDLE) AvatarMood.THINKING else incomingMood
        _lastReactionText.value = "Hmm, thinking..."

        return when (val intent = taskPlanner.plan(trimmed)) {
            is ParsedCommandIntent.MultiTask -> {
                _coreState.value = JarvisCoreState.EXECUTING
                _avatarMood.value = AvatarMood.TECH
                val planSummary = "Planned ${intent.tasks.size} autonomous task(s): " +
                    intent.tasks.joinToString(" -> ") { it.targetApp }
                _lastReactionText.value = planSummary.take(42)
                memoryRepository.addChatMessage("JARVIS", planSummary, conversationId = conversationId)

                multiTaskEngine.enqueueAndRun(
                    tasks = intent.tasks,
                    onSpeakPrompt = { prompt ->
                        if (speakReply && settings.neuralAutoSpeakReplies) {
                            voiceScope.launch { speakWithBestVoice(prompt, settings) }
                        }
                    },
                    onAllFinished = { finalSummary ->
                        val failed = finalSummary.contains("failure", ignoreCase = true)
                        _coreState.value = if (failed) {
                            _lastErrorLog.value = finalSummary
                            JarvisCoreState.ERROR
                        } else {
                            JarvisCoreState.IDLE
                        }
                        _avatarMood.value = if (failed) AvatarMood.ERROR else AvatarMood.HAPPY
                        _lastReactionText.value = finalSummary.take(42)
                        if (speakReply && settings.neuralAutoSpeakReplies) {
                            voiceScope.launch {
                                speakWithBestVoice(finalSummary, settings) {
                                    if (settings.wakeWordEnabled && permissionManager.isMicrophoneGranted()) {
                                        WakeWordService.resumeListening(appContext)
                                    }
                                }
                            }
                        } else if (settings.wakeWordEnabled && permissionManager.isMicrophoneGranted()) {
                            WakeWordService.resumeListening(appContext)
                        }
                    }
                )
                planSummary
            }
            is ParsedCommandIntent.ScreenQuery -> {
                val aiResult = screenUnderstandingEngine.inspectAndAnalyze(intent.question)
                memoryRepository.addChatMessage("JARVIS", aiResult.text, requiresFirebaseNotice = aiResult.isSampleResponse, conversationId = conversationId)
                updateAvatarReaction(aiResult.text, AvatarMood.fromText(aiResult.text))
                speakAndResume(aiResult.text, speakReply && settings.neuralAutoSpeakReplies, settings)
                aiResult.text
            }
            is ParsedCommandIntent.Conversation -> {
                val memContext = memoryRepository.buildContextPrompt(settings.memoryEnabled)
                val activeSummary = multiTaskEngine.activeTask.value?.let {
                    "${it.instruction} [${it.status.name}]"
                }
                val recentHistory = priorHistory
                _streamingReply.value = ""
                val repo = aiRepository
                val aiResult = if (repo is FirebaseAiRepository) {
                    repo.generateChatReplyStreaming(
                        prompt = intent.prompt.ifEmpty { trimmed },
                        history = recentHistory,
                        memoryContext = memContext,
                        languageCode = settings.language.code,
                        activeTaskSummary = activeSummary,
                        onPartialText = { partial ->
                            _streamingReply.value = partial
                            _avatarMood.value = AvatarMood.fromText(partial).let {
                                if (it == AvatarMood.IDLE) AvatarMood.SPEAKING else it
                            }
                        }
                    )
                } else {
                    repo.generateChatReply(
                        prompt = intent.prompt.ifEmpty { trimmed },
                        history = recentHistory,
                        memoryContext = memContext,
                        languageCode = settings.language.code,
                        activeTaskSummary = activeSummary
                    )
                }
                _streamingReply.value = ""
                if (aiResult.notice != null && aiResult.text.startsWith("AI Error:")) {
                    _lastErrorLog.value = aiResult.notice
                }
                memoryRepository.addChatMessage("JARVIS", aiResult.text, requiresFirebaseNotice = aiResult.isSampleResponse, conversationId = conversationId)
                if (aiResult.text.startsWith("AI Error:")) {
                    _coreState.value = JarvisCoreState.ERROR
                    _avatarMood.value = AvatarMood.ERROR
                    _lastReactionText.value = "Connection issue"
                    aiResult.text
                } else {
                    val replyMood = AvatarMood.fromText(aiResult.text)
                    _avatarMood.value = if (replyMood == AvatarMood.IDLE) AvatarMood.HAPPY else replyMood
                    _lastReactionText.value = aiResult.text.replace(Regex("\\s+"), " ").take(42)
                    speakAndResume(aiResult.text, speakReply && settings.neuralAutoSpeakReplies, settings)
                    aiResult.text
                }
            }
        }
    }

    fun toVoiceSettings(settings: com.example.settings.JarvisSettings): VoiceSettings = VoiceSettings(
        selectedModelId = settings.neuralVoiceModelId,
        speakingRate = settings.neuralVoiceRate,
        pitchFactor = settings.neuralVoicePitch,
        volume = settings.neuralVoiceVolume,
        cpuThreads = settings.neuralCpuThreads,
        autoSpeakReplies = settings.neuralAutoSpeakReplies,
        allowCellularDownload = settings.neuralAllowCellular
    )

    private fun speakWithSystemTts(
        text: String,
        settings: com.example.settings.JarvisSettings,
        onDone: (() -> Unit)? = null
    ) {
        val cleanText = text
            .replace(Regex("[*_#`]+"), "")
            .trim()
        if (cleanText.isEmpty()) {
            onDone?.invoke()
            return
        }
        _coreState.value = JarvisCoreState.SPEAKING
        _avatarMood.value = AvatarMood.SPEAKING
        ttsEngine.speak(
            text = cleanText,
            languageCode = settings.language.code,
            speed = (settings.ttsSpeed * 0.98f).coerceIn(0.75f, 1.35f),
            volume = settings.ttsVolume.coerceIn(0.3f, 1.0f),
            voiceName = settings.ttsVoiceName,
            onDone = { onDone?.invoke() }
        )
    }

    private suspend fun speakWithBestVoice(
        text: String,
        settings: com.example.settings.JarvisSettings,
        onDone: (() -> Unit)? = null
    ) {
        val cleanText = text.replace(Regex("[*_#`]+"), "").trim()
        if (cleanText.isEmpty()) {
            onDone?.invoke()
            return
        }
        _coreState.value = JarvisCoreState.SPEAKING
        _avatarMood.value = AvatarMood.SPEAKING

        val elevenCfg = elevenLabsConfigManager.config.value
        val hasElevenKey = elevenLabsConfigManager.hasApiKey()

        // Tier 1: ElevenLabs Neural Voice when enabled and configured
        if (elevenCfg.enabled && hasElevenKey) {
            val played = elevenLabsTtsManager.speak(
                text = cleanText,
                onFallbackRequested = { fallbackText ->
                    speakWithOfflineOrSystemVoice(fallbackText, settings, onDone)
                },
                onDone = { onDone?.invoke() },
                onError = { msg -> _lastErrorLog.value = msg }
            )
            if (played) return
            return
        }

        // Tier 2 -> Tier 3: Offline Neural Voice or Android System TTS out-of-the-box
        speakWithOfflineOrSystemVoice(cleanText, settings, onDone)
    }

    private fun speakWithOfflineOrSystemVoice(
        text: String,
        settings: com.example.settings.JarvisSettings,
        onDone: (() -> Unit)? = null
    ) {
        if (speechController.isModelInstalled()) {
            _coreState.value = JarvisCoreState.SPEAKING
            _avatarMood.value = AvatarMood.SPEAKING
            speechController.speak(
                text = text,
                settings = toVoiceSettings(settings),
                onError = { msg ->
                    _lastErrorLog.value = msg
                    speakWithSystemTts(text, settings, onDone)
                },
                onDone = { onDone?.invoke() }
            )
        } else {
            speakWithSystemTts(text, settings, onDone)
        }
    }

    private suspend fun speakAndResume(
        text: String,
        speakReply: Boolean,
        settings: com.example.settings.JarvisSettings
    ) {
        val reactionMood = AvatarMood.fromText(text).let {
            if (it == AvatarMood.IDLE) AvatarMood.HAPPY else it
        }
        if (speakReply) {
            speakWithBestVoice(text, settings) {
                _coreState.value = JarvisCoreState.SUCCESS
                _avatarMood.value = reactionMood
                if (settings.wakeWordEnabled && permissionManager.isMicrophoneGranted()) {
                    WakeWordService.resumeListening(appContext)
                }
            }
        } else {
            _coreState.value = JarvisCoreState.SUCCESS
            _avatarMood.value = reactionMood
            delay(850L)
            if (_coreState.value == JarvisCoreState.SUCCESS) {
                _coreState.value = JarvisCoreState.IDLE
            }
            if (settings.wakeWordEnabled && permissionManager.isMicrophoneGranted()) {
                WakeWordService.resumeListening(appContext)
            }
        }
    }

    fun buildDiagnosticReport(settings: com.example.settings.JarvisSettings): String {
        val telemetry = deviceInfoProvider.snapshot()
        val activeTask = multiTaskEngine.activeTask.value
        return buildString {
            appendLine("=== JARVIS AI DIAGNOSTIC REPORT ===")
            appendLine("Device: ${telemetry.manufacturer} ${telemetry.model} (Android ${telemetry.androidVersion}, SDK ${telemetry.sdkInt}, ABI ${telemetry.abi})")
            appendLine("RAM: ${telemetry.availableRamMb} MB free / ${telemetry.totalRamMb} MB total")
            appendLine("Storage: ${String.format("%.2f", telemetry.freeStorageGb)} GB free / ${String.format("%.2f", telemetry.totalStorageGb)} GB total")
            appendLine("Network: ${telemetry.networkStatus}")
            appendLine("AI Engine: ${aiRepository.connectionStatusLabel} (Model: ${settings.selectedGeminiModel})")
            appendLine("Microphone Permission: ${permissionManager.isMicrophoneGranted()}")
            appendLine("Wake-Word Engine State: ${wakeWordEngine.state.value}")
            appendLine("Wake-Word Foreground Service: ${WakeWordService.serviceRunning.value}")
            appendLine("Screen-Off Wake Word Enabled: ${settings.screenOffWakeEnabled}")
            appendLine("Accessibility Service: ${permissionManager.isAccessibilityEnabled()}")
            appendLine("Floating Overlay Permission: ${permissionManager.isOverlayGranted()}")
            appendLine("Default Assistant Status: ${permissionManager.isDefaultAssistant()}")
            appendLine("Active Task: ${activeTask?.let { "${it.taskId} - ${it.instruction} (${it.status})" } ?: "None"}")
            appendLine("Autonomous Agents Active: ${progressTracker.snapshot.value.activeAgentsCount}")
            appendLine("Universal App Catalog: ${appIntegrationManager.capabilityRegistry.getAllCapabilities().size} apps")
            val oauthM = universalOAuthManager.dashboardMetrics.value
            appendLine("OAuth 2.0: ${oauthM.totalConnectedAccounts} connected / ${oauthM.totalAvailableOAuthProviders} available / ${oauthM.accountsRequiringReconnection} need reconnect (${oauthM.healthLabel})")
            appendLine("Last Error: ${_lastErrorLog.value ?: voiceCommandEngine.lastError.value ?: wakeWordEngine.lastError.value ?: "None"}")
        }
    }
}

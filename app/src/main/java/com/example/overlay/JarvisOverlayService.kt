package com.example.overlay

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.SiriInvocationActivity
import com.example.core.JarvisCoreState
import com.example.notifications.JarvisNotificationManager
import com.example.ui.components.AvatarMood
import com.example.wakeword.WakeWordService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Native Android WindowManager system overlay (TYPE_APPLICATION_OVERLAY) hosting the
 * compact (~62% width, max 520dp) and expanded (~70% width, max 540dp) Gemini-inspired
 * floating JARVIS capsule. Never occupies full screen or MATCH_PARENT width.
 */
class JarvisOverlayService : Service() {

    companion object {
        private const val TAG = "JarvisOverlayService"
        const val ACTION_SHOW = "com.example.overlay.SHOW"
        const val ACTION_HIDE = "com.example.overlay.HIDE"
        const val ACTION_OPEN_PANEL = "com.example.overlay.OPEN_PANEL"
        const val ACTION_WAKE_ACTIVATE = "com.example.overlay.WAKE_ACTIVATE"
        const val EXTRA_OPEN_CHAT = "com.example.EXTRA_OPEN_CHAT"

        private val _isOverlayActive = MutableStateFlow(false)
        val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

        fun startOverlay(context: Context, openPanelImmediately: Boolean = false): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = if (openPanelImmediately) ACTION_OPEN_PANEL else ACTION_SHOW
            }
            return launchForegroundService(context, intent)
        }

        fun activateFromWakeWord(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = ACTION_WAKE_ACTIVATE
            }
            return launchForegroundService(context, intent)
        }

        fun stopOverlay(context: Context) {
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = ACTION_HIDE
            }
            runCatching { context.startService(intent) }
        }

        private fun launchForegroundService(context: Context, intent: Intent): Boolean {
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrElse {
                Log.w(TAG, "Failed to start overlay service: ${it.message}")
                false
            }
        }
    }

    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var currentParams: WindowManager.LayoutParams? = null
    private var stateObserverJob: Job? = null
    private var activeActionJob: Job? = null

    private val _uiState = MutableStateFlow(OverlayUiState())
    private var capsuleOffsetXFromCenterPx = 0
    private var capsuleOffsetYFromBottomPx = 0
    private var positionInitialized = false
    private var lastSubmittedCommand: String = ""

    private val app: JarvisApplication
        get() = application as JarvisApplication

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        JarvisNotificationManager.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            teardownOverlay()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "SYSTEM_ALERT_WINDOW permission not granted.")
            teardownOverlay()
            stopSelf()
            return START_NOT_STICKY
        }

        startOverlayForeground()

        val action = intent?.action ?: ACTION_SHOW
        serviceScope.launch {
            val settings = app.container.settingsRepository.settingsFlow.first()
            _uiState.update {
                it.copy(
                    orbSizeDp = settings.overlaySizeDp.coerceIn(48, 96),
                    overlayOpacity = settings.overlayOpacity.coerceIn(0.60f, 1.0f),
                    wakeServiceRunning = WakeWordService.serviceRunning.value,
                    language = settings.language
                )
            }
            ensureOverlayAttached()
            when (action) {
                ACTION_OPEN_PANEL -> expandToMode(startListeningImmediately = false)
                ACTION_WAKE_ACTIVATE -> expandToMode(startListeningImmediately = true)
                else -> applyWindowLayoutForMode(_uiState.value.mode)
            }
        }
        return START_STICKY
    }

    private fun startOverlayForeground() {
        val hideIntent = PendingIntent.getService(
            this,
            20,
            Intent(this, JarvisOverlayService::class.java).apply { action = ACTION_HIDE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = JarvisNotificationManager.buildOverlayNotification(this, hideIntent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                JarvisNotificationManager.NOTIFICATION_ID_OVERLAY,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(JarvisNotificationManager.NOTIFICATION_ID_OVERLAY, notification)
        }
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return

        val owner = OverlayLifecycleOwner()
        lifecycleOwner = owner
        val density = resources.displayMetrics.density
        if (!positionInitialized) {
            capsuleOffsetXFromCenterPx = 0
            capsuleOffsetYFromBottomPx = (22 * density).roundToInt()
            positionInitialized = true
        }

        val initialParams = buildWindowLayoutParams(OverlayMode.COMPACT_CAPSULE)
        currentParams = initialParams

        val callbacks = OverlayCallbacks(
            onDragDelta = { dx, dy -> dragCapsuleBy(dx, dy) },
            onMicTap = { handleMicTap() },
            onCloseOverlay = { closeOverlayCleanly() },
            onMinimizeToCompact = { minimizeToCompact() },
            onExpandMode = { expandToMode(startListeningImmediately = false) },
            onToggleAttachments = {
                _uiState.update { it.copy(isAttachmentsExpanded = !it.isAttachmentsExpanded) }
            },
            onReadScreen = { triggerScreenUnderstanding() },
            onEnterInputMode = { enterInputMode() },
            onTypedQueryChange = { q -> _uiState.update { it.copy(typedQuery = q) } },
            onSubmitQuery = { query -> submitTextCommand(query) },
            onRetryLast = {
                if (lastSubmittedCommand.isNotBlank()) {
                    executeCommand(lastSubmittedCommand)
                } else {
                    expandToMode(startListeningImmediately = true)
                }
            },
            onQuickCommand = { cmd -> submitQuickCommand(cmd) },
            onCycleLanguage = { cycleLanguage() },
            onApprove = { resolveApproval(approved = true) },
            onCancelApproval = { resolveApproval(approved = false) },
            onToggleWakeService = { toggleWakeService() },
            onOpenFullHud = { openFullScreenHud() },
            onOpenConversation = { openFullConversation() },
            onOpenQuickSettings = { openQuickSettings() },
            onCloseQuickSettings = { minimizeToCompact() }
        )

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            owner.attachTo(this)
            setContent {
                val state by _uiState.collectAsStateWithLifecycle()
                GeminiOverlayRoot(state = state, callbacks = callbacks)
            }
        }

        owner.onCreate()
        overlayView = composeView
        runCatching {
            windowManager.addView(composeView, initialParams)
            owner.onResume()
            _isOverlayActive.value = true
            observeLiveEngineState()
        }.onFailure { err ->
            Log.e(TAG, "Failed to add overlay ComposeView: ${err.message}", err)
            owner.onDestroy()
            lifecycleOwner = null
            overlayView = null
            _isOverlayActive.value = false
        }
    }

    private fun observeLiveEngineState() {
        stateObserverJob?.cancel()
        val container = app.container
        stateObserverJob = serviceScope.launch {
            launch { container.coreState.collectLatest { refreshVisualState() } }
            launch { container.voiceCommandEngine.isListening.collectLatest { refreshVisualState() } }
            launch {
                container.voiceCommandEngine.partialText.collectLatest { partial ->
                    if (partial.isNotBlank() || container.voiceCommandEngine.isListening.value) {
                        _uiState.update { it.copy(transcript = partial) }
                    }
                }
            }
            launch {
                container.voiceCommandEngine.rmsLevel.collectLatest { rms ->
                    _uiState.update { it.copy(micAudioLevel = rms.coerceIn(0f, 1f)) }
                }
            }
            launch {
                container.speechController.isSpeaking.collectLatest { refreshVisualState() }
            }
            launch {
                container.elevenLabsPlaybackController.isPlaying.collectLatest { refreshVisualState() }
            }
            launch {
                container.ttsEngine.isSpeaking.collectLatest { sysSpeaking ->
                    _uiState.update { it.copy(isSystemTtsSpeaking = sysSpeaking) }
                    refreshVisualState()
                }
            }
            launch {
                container.avatarMood.collectLatest { mood ->
                    _uiState.update { it.copy(avatarMood = mood) }
                }
            }
            launch {
                container.lastReactionText.collectLatest { label ->
                    _uiState.update { it.copy(latestReactionLabel = label) }
                }
            }
            launch {
                container.speechController.audioLevel.collectLatest { lvl ->
                    _uiState.update { it.copy(ttsAudioLevel = lvl.coerceIn(0f, 1f)) }
                }
            }
            launch {
                container.speechController.currentSentence.collectLatest { sentence ->
                    if (sentence.isNotBlank()) {
                        _uiState.update { it.copy(responseText = sentence) }
                    }
                }
            }
            launch {
                container.streamingReply.collectLatest { partialReply ->
                    if (partialReply.isNotBlank()) {
                        _uiState.update {
                            it.copy(
                                responseText = partialReply,
                                isStreamingReply = true
                            )
                        }
                        if (_uiState.value.mode == OverlayMode.COMPACT_CAPSULE) {
                            expandToMode(startListeningImmediately = false)
                        }
                    } else {
                        _uiState.update { it.copy(isStreamingReply = false) }
                    }
                }
            }
            launch { container.multiTaskEngine.activeTask.collectLatest { refreshVisualState() } }
            launch { container.agentTaskManager.progressSnapshot.collectLatest { refreshVisualState() } }
            launch {
                container.confirmationManager.pendingRequest.collectLatest { req ->
                    refreshVisualState()
                    if (req != null && _uiState.value.mode == OverlayMode.COMPACT_CAPSULE) {
                        expandToMode(startListeningImmediately = false)
                    }
                }
            }
            launch {
                container.approvalManager.pendingApproval.collectLatest { req ->
                    refreshVisualState()
                    if (req != null && _uiState.value.mode == OverlayMode.COMPACT_CAPSULE) {
                        expandToMode(startListeningImmediately = false)
                    }
                }
            }
            launch {
                WakeWordService.serviceRunning.collectLatest { running ->
                    _uiState.update { it.copy(wakeServiceRunning = running) }
                }
            }
            launch {
                container.settingsRepository.settingsFlow.collectLatest { settings ->
                    _uiState.update {
                        it.copy(
                            orbSizeDp = settings.overlaySizeDp.coerceIn(48, 96),
                            overlayOpacity = settings.overlayOpacity.coerceIn(0.60f, 1.0f),
                            language = settings.language
                        )
                    }
                }
            }
        }
    }

    private fun refreshVisualState() {
        val c = app.container
        val legacyApproval = c.confirmationManager.pendingRequest.value
        val agentApproval = c.approvalManager.pendingApproval.value
        val legacyTask = c.multiTaskEngine.activeTask.value
        val agentSnapshot = c.agentTaskManager.progressSnapshot.value
        val isListening = c.voiceCommandEngine.isListening.value
        val isSpeaking = c.speechController.isSpeaking.value ||
            c.ttsEngine.isSpeaking.value ||
            c.elevenLabsPlaybackController.isPlaying.value
        val core = c.coreState.value

        val hasApproval = legacyApproval != null || agentApproval != null
        val hasTask = legacyTask != null || agentSnapshot.runningCount > 0
        val mapped = OverlayBoundsMath.mapVisualState(
            coreState = core,
            isListening = isListening,
            isSpeaking = isSpeaking,
            hasPendingApproval = hasApproval,
            hasActiveTask = hasTask,
            hasError = core == JarvisCoreState.ERROR
        )

        val taskLabel = when {
            legacyTask != null -> "${legacyTask.targetApp}: ${legacyTask.currentStepTitle}"
            agentSnapshot.runningCount > 0 -> "${agentSnapshot.currentAppControlled}: ${agentSnapshot.currentStep}"
            else -> ""
        }
        val taskProgress = when {
            legacyTask != null -> legacyTask.progressFraction
            agentSnapshot.runningCount > 0 -> agentSnapshot.overallProgress
            else -> 0f
        }

        val approvalSource: ApprovalSource
        val approvalTitle: String
        val approvalSummary: String
        val approvalAction: String
        when {
            agentApproval != null -> {
                approvalSource = ApprovalSource.AGENT_APPROVAL
                approvalTitle = agentApproval.title
                approvalSummary = agentApproval.summary
                approvalAction = agentApproval.actionLabel
            }
            legacyApproval != null -> {
                approvalSource = ApprovalSource.MULTI_TASK_CONFIRMATION
                approvalTitle = legacyApproval.title
                approvalSummary = legacyApproval.previewMessage
                approvalAction = legacyApproval.actionLabel
            }
            else -> {
                approvalSource = ApprovalSource.NONE
                approvalTitle = ""
                approvalSummary = ""
                approvalAction = "Approve"
            }
        }

        val computedMood = when (mapped) {
            OverlayVisualState.LISTENING -> AvatarMood.LISTENING
            OverlayVisualState.SPEAKING -> AvatarMood.SPEAKING
            OverlayVisualState.THINKING -> AvatarMood.THINKING
            OverlayVisualState.EXECUTING -> AvatarMood.TECH
            OverlayVisualState.WAITING_APPROVAL -> AvatarMood.SURPRISED
            OverlayVisualState.ERROR -> AvatarMood.ERROR
            OverlayVisualState.IDLE -> {
                val reaction = c.lastReactionText.value.ifBlank { _uiState.value.responseText }
                val textMood = AvatarMood.fromText(reaction)
                if (textMood != AvatarMood.IDLE) textMood else c.avatarMood.value
            }
        }

        _uiState.update { current ->
            current.copy(
                visualState = mapped,
                statusLabel = OverlayBoundsMath.statusLabelFor(mapped),
                avatarMood = computedMood,
                taskLabel = taskLabel,
                taskProgress = taskProgress,
                approvalSource = approvalSource,
                approvalTitle = approvalTitle,
                approvalSummary = approvalSummary,
                approvalActionLabel = approvalAction,
                errorMessage = if (mapped == OverlayVisualState.ERROR) {
                    current.errorMessage ?: c.lastErrorLog.value ?: c.voiceCommandEngine.lastError.value
                } else {
                    null
                }
            )
        }
    }

    private fun expandToMode(startListeningImmediately: Boolean) {
        hideSoftKeyboard()
        _uiState.update {
            it.copy(
                mode = OverlayMode.EXPANDED_CAPSULE,
                isAttachmentsExpanded = false,
                errorMessage = null
            )
        }
        applyWindowLayoutForMode(OverlayMode.EXPANDED_CAPSULE)
        if (startListeningImmediately) {
            startVoiceListening()
        }
    }

    private fun enterInputMode() {
        app.container.voiceCommandEngine.stopListening()
        _uiState.update {
            it.copy(
                mode = OverlayMode.COMPACT_INPUT,
                isAttachmentsExpanded = false,
                errorMessage = null
            )
        }
        applyWindowLayoutForMode(OverlayMode.COMPACT_INPUT)
        overlayView?.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            overlayView?.let { v ->
                v.requestFocus()
                imm?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    private fun openQuickSettings() {
        hideSoftKeyboard()
        _uiState.update {
            it.copy(
                mode = OverlayMode.QUICK_SETTINGS,
                isAttachmentsExpanded = false
            )
        }
        applyWindowLayoutForMode(OverlayMode.QUICK_SETTINGS)
    }

    private fun minimizeToCompact() {
        hideSoftKeyboard()
        app.container.voiceCommandEngine.stopListening()
        app.container.speechController.stop()
        app.container.ttsEngine.stop()
        _uiState.update {
            it.copy(
                mode = OverlayMode.COMPACT_CAPSULE,
                isAttachmentsExpanded = false,
                typedQuery = "",
                transcript = "",
                responseText = "",
                errorMessage = null,
                micAudioLevel = 0f,
                ttsAudioLevel = 0f
            )
        }
        applyWindowLayoutForMode(OverlayMode.COMPACT_CAPSULE)
        resumeWakeWordIfEnabled()
    }

    private fun closeOverlayCleanly() {
        // Hide overlay without stopping unrelated background tasks such as WakeWordService
        hideSoftKeyboard()
        app.container.voiceCommandEngine.stopListening()
        app.container.speechController.stop()
        app.container.ttsEngine.stop()
        app.container.elevenLabsTtsManager.stop()
        resumeWakeWordIfEnabled()
        teardownOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun resumeWakeWordIfEnabled() {
        serviceScope.launch {
            val settings = app.container.settingsRepository.settingsFlow.first()
            if (settings.wakeWordEnabled && app.container.permissionManager.isMicrophoneGranted()) {
                WakeWordService.resumeListening(this@JarvisOverlayService)
            }
        }
    }

    private fun handleMicTap() {
        val c = app.container
        when {
            c.speechController.isSpeaking.value ||
                c.ttsEngine.isSpeaking.value ||
                c.elevenLabsPlaybackController.isPlaying.value -> {
                c.speechController.stop()
                c.ttsEngine.stop()
                c.elevenLabsTtsManager.stop()
                return
            }
            c.voiceCommandEngine.isListening.value -> {
                c.voiceCommandEngine.stopListening()
                return
            }
            else -> {
                expandToMode(startListeningImmediately = true)
            }
        }
    }

    private fun startVoiceListening() {
        _uiState.update {
            it.copy(
                transcript = "",
                responseText = "",
                errorMessage = null,
                isAttachmentsExpanded = false,
                statusLabel = "Listening..."
            )
        }
        app.container.setCoreState(JarvisCoreState.LISTENING)
        serviceScope.launch {
            val settings = app.container.settingsRepository.settingsFlow.first()
            app.container.voiceCommandEngine.startListening(
                languageTag = settings.language.code,
                onResult = { spoken ->
                    _uiState.update { it.copy(transcript = spoken) }
                    executeCommand(spoken)
                },
                onNoMatch = { tip ->
                    _uiState.update {
                        it.copy(
                            visualState = OverlayVisualState.IDLE,
                            statusLabel = "Ready",
                            errorMessage = null,
                            latestReactionLabel = "Didn't catch that",
                            micAudioLevel = 0f
                        )
                    }
                    app.container.setCoreState(JarvisCoreState.IDLE)
                    resumeWakeWordIfEnabled()
                },
                onError = { err ->
                    _uiState.update {
                        it.copy(
                            visualState = OverlayVisualState.ERROR,
                            statusLabel = "Request failed",
                            errorMessage = err,
                            micAudioLevel = 0f
                        )
                    }
                    app.container.setCoreState(JarvisCoreState.IDLE)
                    serviceScope.launch {
                        delay(3200L)
                        if (_uiState.value.errorMessage == err) {
                            _uiState.update { it.copy(errorMessage = null) }
                            refreshVisualState()
                        }
                    }
                }
            )
        }
    }

    private fun submitTextCommand(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        hideSoftKeyboard()
        _uiState.update {
            it.copy(
                mode = OverlayMode.EXPANDED_CAPSULE,
                typedQuery = "",
                transcript = trimmed,
                responseText = "",
                isAttachmentsExpanded = false,
                errorMessage = null
            )
        }
        applyWindowLayoutForMode(OverlayMode.EXPANDED_CAPSULE)
        executeCommand(trimmed)
    }

    private fun submitQuickCommand(command: String) {
        _uiState.update {
            it.copy(
                mode = OverlayMode.EXPANDED_CAPSULE,
                isAttachmentsExpanded = false,
                errorMessage = null,
                responseText = ""
            )
        }
        applyWindowLayoutForMode(OverlayMode.EXPANDED_CAPSULE)
        executeCommand(command)
    }

    private fun executeCommand(command: String) {
        lastSubmittedCommand = command
        activeActionJob?.cancel()
        activeActionJob = serviceScope.launch {
            _uiState.update {
                it.copy(
                    errorMessage = null,
                    visualState = OverlayVisualState.THINKING,
                    statusLabel = "Thinking..."
                )
            }
            val reply = runCatching {
                app.container.handleUserCommand(command, speakReply = true)
            }.getOrElse { err ->
                val msg = err.localizedMessage ?: "AI connection failed. Please try again."
                _uiState.update {
                    it.copy(
                        errorMessage = msg,
                        visualState = OverlayVisualState.ERROR,
                        statusLabel = "Request failed"
                    )
                }
                app.container.setCoreState(JarvisCoreState.IDLE)
                return@launch
            }
            if (reply.startsWith("AI Error:", ignoreCase = true)) {
                _uiState.update {
                    it.copy(
                        responseText = "",
                        errorMessage = reply.removePrefix("AI Error:").trim(),
                        visualState = OverlayVisualState.ERROR,
                        statusLabel = "Request failed"
                    )
                }
            } else {
                _uiState.update { it.copy(responseText = reply) }
            }
            refreshVisualState()
        }
    }

    private fun triggerScreenUnderstanding() {
        if (_uiState.value.isScreenAnalyzing) return
        _uiState.update {
            it.copy(
                mode = OverlayMode.EXPANDED_CAPSULE,
                isAttachmentsExpanded = false,
                isScreenAnalyzing = true,
                errorMessage = null,
                statusLabel = "Thinking..."
            )
        }
        applyWindowLayoutForMode(OverlayMode.EXPANDED_CAPSULE)
        activeActionJob?.cancel()
        activeActionJob = serviceScope.launch {
            app.container.setCoreState(JarvisCoreState.THINKING)
            val result = runCatching {
                app.container.screenUnderstandingEngine.inspectAndAnalyze(
                    "Briefly describe what is on the current screen and suggest helpful next actions."
                )
            }
            result.onSuccess { aiRes ->
                _uiState.update {
                    it.copy(
                        isScreenAnalyzing = false,
                        responseText = aiRes.text
                    )
                }
                app.container.setCoreState(JarvisCoreState.IDLE)
                refreshVisualState()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScreenAnalyzing = false,
                        errorMessage = err.localizedMessage ?: "Could not inspect screen.",
                        visualState = OverlayVisualState.ERROR,
                        statusLabel = "Request failed"
                    )
                }
                app.container.setCoreState(JarvisCoreState.IDLE)
            }
        }
    }

    private fun cycleLanguage() {
        val next = OverlayBoundsMath.nextLanguage(_uiState.value.language)
        _uiState.update { it.copy(language = next) }
        serviceScope.launch {
            app.container.settingsRepository.setLanguage(next)
        }
    }

    private fun resolveApproval(approved: Boolean) {
        when (_uiState.value.approvalSource) {
            ApprovalSource.AGENT_APPROVAL -> app.container.approvalManager.submitDecision(approved)
            ApprovalSource.MULTI_TASK_CONFIRMATION -> app.container.confirmationManager.submitDecision(approved)
            ApprovalSource.NONE -> Unit
        }
        refreshVisualState()
    }

    private fun toggleWakeService() {
        if (WakeWordService.serviceRunning.value) {
            WakeWordService.stopService(this)
        } else {
            WakeWordService.startService(this)
        }
        minimizeToCompact()
    }

    private fun openFullScreenHud() {
        runCatching {
            startActivity(Intent(this, SiriInvocationActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        }
        minimizeToCompact()
    }

    private fun openFullConversation() {
        runCatching {
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_OPEN_CHAT, true)
            })
        }
        minimizeToCompact()
    }

    private fun dragCapsuleBy(dx: Float, dy: Float) {
        val params = currentParams ?: return
        val view = overlayView ?: return
        val safe = currentSafeArea()
        val density = resources.displayMetrics.density
        val mode = _uiState.value.mode
        val capsuleWidth = OverlayBoundsMath.computeCapsuleWidthPx(safe, density, mode)
        val estimatedHeight = view.height.takeIf { it > 0 } ?: (72 * density).roundToInt()
        val edgeMarginPx = (10 * density).roundToInt()

        val clamped = OverlayBoundsMath.clampCapsuleOffset(
            desiredOffsetX = (capsuleOffsetXFromCenterPx + dx).roundToInt(),
            desiredOffsetYFromBottom = (capsuleOffsetYFromBottomPx - dy).roundToInt(),
            capsuleWidthPx = capsuleWidth,
            capsuleEstimatedHeightPx = estimatedHeight,
            safeArea = safe,
            edgeMarginPx = edgeMarginPx
        )
        capsuleOffsetXFromCenterPx = clamped.x
        capsuleOffsetYFromBottomPx = clamped.y
        params.x = capsuleOffsetXFromCenterPx
        params.y = capsuleOffsetYFromBottomPx
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun applyWindowLayoutForMode(mode: OverlayMode) {
        val view = overlayView ?: return
        val newParams = buildWindowLayoutParams(mode)
        currentParams = newParams
        runCatching { windowManager.updateViewLayout(view, newParams) }
    }

    private fun buildWindowLayoutParams(mode: OverlayMode): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val safe = currentSafeArea()
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        }

        // Never use MATCH_PARENT width — keep capsule strictly proportional (~62% compact, ~70% expanded)
        val widthPx = OverlayBoundsMath.computeCapsuleWidthPx(safe, density, mode)
        val estimatedHeightPx = when (mode) {
            OverlayMode.COMPACT_CAPSULE -> (156 * density).roundToInt()
            OverlayMode.COMPACT_INPUT -> (76 * density).roundToInt()
            OverlayMode.EXPANDED_CAPSULE -> (240 * density).roundToInt()
            OverlayMode.QUICK_SETTINGS -> (260 * density).roundToInt()
        }
        val baseDesiredY = if (mode == OverlayMode.COMPACT_INPUT) {
            (14 * density).roundToInt()
        } else {
            capsuleOffsetYFromBottomPx
        }
        val clamped = OverlayBoundsMath.clampCapsuleOffset(
            desiredOffsetX = capsuleOffsetXFromCenterPx,
            desiredOffsetYFromBottom = baseDesiredY,
            capsuleWidthPx = widthPx,
            capsuleEstimatedHeightPx = estimatedHeightPx,
            safeArea = safe,
            edgeMarginPx = (10 * density).roundToInt()
        )
        if (mode != OverlayMode.COMPACT_INPUT) {
            capsuleOffsetXFromCenterPx = clamped.x
            capsuleOffsetYFromBottomPx = clamped.y
        }

        val flags = if (mode == OverlayMode.COMPACT_INPUT) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }

        return WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = clamped.x
            y = clamped.y
            if (mode == OverlayMode.COMPACT_INPUT) {
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            }
        }
    }

    private fun currentSafeArea(): OverlayBoundsMath.SafeArea {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.navigationBars() or
                    WindowInsets.Type.statusBars() or
                    WindowInsets.Type.displayCutout()
            )
            OverlayBoundsMath.SafeArea(
                screenWidthPx = metrics.bounds.width(),
                screenHeightPx = metrics.bounds.height(),
                leftInsetPx = insets.left,
                rightInsetPx = insets.right,
                topInsetPx = insets.top,
                bottomInsetPx = insets.bottom
            )
        } else {
            val dm = resources.displayMetrics
            val fallbackNavPx = (48 * dm.density).roundToInt()
            OverlayBoundsMath.SafeArea(
                screenWidthPx = dm.widthPixels,
                screenHeightPx = dm.heightPixels,
                bottomInsetPx = fallbackNavPx
            )
        }
    }

    private fun hideSoftKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        overlayView?.windowToken?.let { token ->
            imm?.hideSoftInputFromWindow(token, 0)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (overlayView != null) {
            applyWindowLayoutForMode(_uiState.value.mode)
        }
    }

    private fun teardownOverlay() {
        hideSoftKeyboard()
        stateObserverJob?.cancel()
        stateObserverJob = null
        activeActionJob?.cancel()
        activeActionJob = null
        overlayView?.let { view ->
            lifecycleOwner?.onPause()
            runCatching { windowManager.removeView(view) }
        }
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        overlayView = null
        currentParams = null
        _isOverlayActive.value = false
    }

    override fun onDestroy() {
        teardownOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

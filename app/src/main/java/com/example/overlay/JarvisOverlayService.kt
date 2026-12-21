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
 * Native Android system overlay service rendering the Gemini-style deep black
 * floating orb and glowing electric-blue/cyan horizontal capsule using Jetpack Compose
 * directly inside WindowManager (TYPE_APPLICATION_OVERLAY).
 */
class JarvisOverlayService : Service() {

    companion object {
        private const val TAG = "JarvisOverlayService"
        const val ACTION_SHOW = "com.example.overlay.SHOW"
        const val ACTION_HIDE = "com.example.overlay.HIDE"
        const val ACTION_OPEN_PANEL = "com.example.overlay.OPEN_PANEL"
        const val ACTION_WAKE_ACTIVATE = "com.example.overlay.WAKE_ACTIVATE"

        private val _isOverlayActive = MutableStateFlow(false)
        val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

        fun startOverlay(context: Context, openPanelImmediately: Boolean = false): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = if (openPanelImmediately) ACTION_OPEN_PANEL else ACTION_SHOW
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            return true
        }

        fun activateFromWakeWord(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = ACTION_WAKE_ACTIVATE
            }
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrElse {
                Log.w(TAG, "Failed to expand overlay from wake word: ${it.message}")
                false
            }
        }

        fun stopOverlay(context: Context) {
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = ACTION_HIDE
            }
            runCatching { context.startService(intent) }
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
    private var orbOffsetXFromEndPx = 0
    private var orbOffsetYFromBottomPx = 0
    private var capsuleOffsetXFromCenterPx = 0
    private var capsuleOffsetYFromBottomPx = 0
    private var positionInitialized = false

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
                    overlayOpacity = settings.overlayOpacity.coerceIn(0.45f, 1.0f),
                    wakeServiceRunning = WakeWordService.serviceRunning.value
                )
            }
            ensureOverlayAttached()
            when (action) {
                ACTION_OPEN_PANEL -> expandToCapsule(startListeningImmediately = false)
                ACTION_WAKE_ACTIVATE -> expandToCapsule(startListeningImmediately = true)
                else -> {
                    if (_uiState.value.mode == OverlayMode.IDLE_ORB) {
                        applyWindowLayoutForMode(OverlayMode.IDLE_ORB)
                    }
                }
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
            orbOffsetXFromEndPx = (16 * density).roundToInt()
            orbOffsetYFromBottomPx = (92 * density).roundToInt()
            capsuleOffsetXFromCenterPx = 0
            capsuleOffsetYFromBottomPx = (24 * density).roundToInt()
            positionInitialized = true
        }

        val initialParams = buildWindowLayoutParams(OverlayMode.IDLE_ORB)
        currentParams = initialParams

        val callbacks = OverlayCallbacks(
            onOrbTap = { expandToCapsule(startListeningImmediately = false) },
            onOrbLongPress = { openQuickSettings() },
            onOrbDragDelta = { dx, dy -> dragOrbBy(dx, dy) },
            onCapsuleDragDelta = { dx, dy -> dragCapsuleBy(dx, dy) },
            onMicTap = { handleMicTap() },
            onCloseCapsule = { collapseToIdleOrb() },
            onToggleAttachments = {
                _uiState.update { it.copy(isAttachmentsExpanded = !it.isAttachmentsExpanded) }
            },
            onReadScreen = { triggerScreenUnderstanding() },
            onEnterInputMode = { enterInputMode() },
            onTypedQueryChange = { q -> _uiState.update { it.copy(typedQuery = q) } },
            onSubmitQuery = { query -> submitTextCommand(query) },
            onQuickCommand = { cmd -> submitQuickCommand(cmd) },
            onApprove = { resolveApproval(approved = true) },
            onCancelApproval = { resolveApproval(approved = false) },
            onToggleWakeService = { toggleWakeService() },
            onOpenFullHud = { openFullScreenHud() },
            onOpenMainApp = { openMainApp() },
            onHideOverlay = { stopOverlay(this) },
            onCloseQuickSettings = { collapseToIdleOrb() }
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
            launch {
                container.coreState.collectLatest { refreshVisualState() }
            }
            launch {
                container.voiceCommandEngine.isListening.collectLatest { refreshVisualState() }
            }
            launch {
                container.voiceCommandEngine.partialText.collectLatest { partial ->
                    if (partial.isNotBlank() || container.voiceCommandEngine.isListening.value) {
                        _uiState.update { it.copy(transcript = partial) }
                    }
                }
            }
            launch {
                container.voiceCommandEngine.rmsLevel.collectLatest { rms ->
                    if (container.voiceCommandEngine.isListening.value) {
                        _uiState.update { it.copy(audioLevel = rms) }
                    }
                }
            }
            launch {
                container.wakeWordEngine.audioLevel.collectLatest { lvl ->
                    if (!container.voiceCommandEngine.isListening.value && !container.speechController.isSpeaking.value) {
                        _uiState.update { it.copy(audioLevel = lvl) }
                    }
                }
            }
            launch {
                container.speechController.isSpeaking.collectLatest { refreshVisualState() }
            }
            launch {
                container.speechController.audioLevel.collectLatest { lvl ->
                    if (container.speechController.isSpeaking.value) {
                        _uiState.update { it.copy(audioLevel = lvl) }
                    }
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
                        _uiState.update { it.copy(responseText = partialReply) }
                    }
                }
            }
            launch {
                container.multiTaskEngine.activeTask.collectLatest { refreshVisualState() }
            }
            launch {
                container.agentTaskManager.progressSnapshot.collectLatest { refreshVisualState() }
            }
            launch {
                container.confirmationManager.pendingRequest.collectLatest { req ->
                    refreshVisualState()
                    if (req != null && _uiState.value.mode == OverlayMode.IDLE_ORB) {
                        expandToCapsule(startListeningImmediately = false)
                    }
                }
            }
            launch {
                container.approvalManager.pendingApproval.collectLatest { req ->
                    refreshVisualState()
                    if (req != null && _uiState.value.mode == OverlayMode.IDLE_ORB) {
                        expandToCapsule(startListeningImmediately = false)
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
                    val newOrbSize = settings.overlaySizeDp.coerceIn(48, 96)
                    val changedSize = newOrbSize != _uiState.value.orbSizeDp
                    _uiState.update {
                        it.copy(
                            orbSizeDp = newOrbSize,
                            overlayOpacity = settings.overlayOpacity.coerceIn(0.45f, 1.0f)
                        )
                    }
                    if (changedSize && _uiState.value.mode == OverlayMode.IDLE_ORB) {
                        applyWindowLayoutForMode(OverlayMode.IDLE_ORB)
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
        val isSpeaking = c.speechController.isSpeaking.value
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

        _uiState.update { current ->
            current.copy(
                visualState = mapped,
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

    private fun expandToCapsule(startListeningImmediately: Boolean) {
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
        _uiState.update {
            it.copy(
                mode = OverlayMode.QUICK_SETTINGS,
                isAttachmentsExpanded = false
            )
        }
        applyWindowLayoutForMode(OverlayMode.QUICK_SETTINGS)
    }

    private fun collapseToIdleOrb() {
        hideSoftKeyboard()
        app.container.voiceCommandEngine.stopListening()
        app.container.speechController.stop()
        app.container.ttsEngine.stop()
        _uiState.update {
            it.copy(
                mode = OverlayMode.IDLE_ORB,
                isAttachmentsExpanded = false,
                typedQuery = "",
                transcript = "",
                errorMessage = null,
                audioLevel = 0f
            )
        }
        applyWindowLayoutForMode(OverlayMode.IDLE_ORB)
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
            c.speechController.isSpeaking.value -> {
                c.speechController.stop()
                c.ttsEngine.stop()
                return
            }
            c.voiceCommandEngine.isListening.value -> {
                c.voiceCommandEngine.stopListening()
                return
            }
            else -> {
                if (_uiState.value.mode == OverlayMode.COMPACT_INPUT) {
                    hideSoftKeyboard()
                    _uiState.update { it.copy(mode = OverlayMode.EXPANDED_CAPSULE) }
                    applyWindowLayoutForMode(OverlayMode.EXPANDED_CAPSULE)
                }
                startVoiceListening()
            }
        }
    }

    private fun startVoiceListening() {
        _uiState.update {
            it.copy(
                transcript = "",
                responseText = "",
                errorMessage = null,
                isAttachmentsExpanded = false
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
                onError = { err ->
                    _uiState.update {
                        it.copy(
                            visualState = OverlayVisualState.ERROR,
                            errorMessage = err,
                            audioLevel = 0f
                        )
                    }
                    app.container.setCoreState(JarvisCoreState.IDLE)
                    serviceScope.launch {
                        delay(2600L)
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
        activeActionJob?.cancel()
        activeActionJob = serviceScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            val reply = runCatching {
                app.container.handleUserCommand(command, speakReply = true)
            }.getOrElse { err ->
                val msg = err.localizedMessage ?: "Command failed."
                _uiState.update { it.copy(errorMessage = msg, visualState = OverlayVisualState.ERROR) }
                return@launch
            }
            _uiState.update { it.copy(responseText = reply) }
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
                errorMessage = null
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
                        visualState = OverlayVisualState.ERROR
                    )
                }
                app.container.setCoreState(JarvisCoreState.IDLE)
            }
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
        collapseToIdleOrb()
    }

    private fun openFullScreenHud() {
        runCatching {
            startActivity(Intent(this, SiriInvocationActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        }
        collapseToIdleOrb()
    }

    private fun openMainApp() {
        runCatching {
            startActivity(Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        }
        collapseToIdleOrb()
    }

    private fun dragOrbBy(dx: Float, dy: Float) {
        val params = currentParams ?: return
        val view = overlayView ?: return
        val safe = currentSafeArea()
        val density = resources.displayMetrics.density
        val orbPx = (_uiState.value.orbSizeDp * density).roundToInt()
        val edgeMarginPx = (8 * density).roundToInt()

        val clamped = OverlayBoundsMath.clampOrbPosition(
            desiredXFromEnd = (orbOffsetXFromEndPx - dx).roundToInt(),
            desiredYFromBottom = (orbOffsetYFromBottomPx - dy).roundToInt(),
            orbWindowSizePx = orbPx,
            safeArea = safe,
            edgeMarginPx = edgeMarginPx
        )
        orbOffsetXFromEndPx = clamped.x
        orbOffsetYFromBottomPx = clamped.y
        params.x = orbOffsetXFromEndPx
        params.y = orbOffsetYFromBottomPx
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun dragCapsuleBy(dx: Float, dy: Float) {
        val params = currentParams ?: return
        val view = overlayView ?: return
        val safe = currentSafeArea()
        val density = resources.displayMetrics.density
        val capsuleWidth = OverlayBoundsMath.computeCapsuleWidthPx(safe, density)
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

        return when (mode) {
            OverlayMode.IDLE_ORB -> {
                val orbPx = (_uiState.value.orbSizeDp * density).roundToInt()
                val clamped = OverlayBoundsMath.clampOrbPosition(
                    desiredXFromEnd = orbOffsetXFromEndPx,
                    desiredYFromBottom = orbOffsetYFromBottomPx,
                    orbWindowSizePx = orbPx,
                    safeArea = safe,
                    edgeMarginPx = (8 * density).roundToInt()
                )
                orbOffsetXFromEndPx = clamped.x
                orbOffsetYFromBottomPx = clamped.y
                WindowManager.LayoutParams(
                    orbPx,
                    orbPx,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.END
                    x = orbOffsetXFromEndPx
                    y = orbOffsetYFromBottomPx
                }
            }

            OverlayMode.COMPACT_INPUT -> {
                val widthPx = OverlayBoundsMath.computeCapsuleWidthPx(safe, density)
                val clamped = OverlayBoundsMath.clampCapsuleOffset(
                    desiredOffsetX = capsuleOffsetXFromCenterPx,
                    desiredOffsetYFromBottom = (16 * density).roundToInt(),
                    capsuleWidthPx = widthPx,
                    capsuleEstimatedHeightPx = (80 * density).roundToInt(),
                    safeArea = safe,
                    edgeMarginPx = (10 * density).roundToInt()
                )
                WindowManager.LayoutParams(
                    widthPx,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    x = clamped.x
                    y = clamped.y
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                }
            }

            OverlayMode.EXPANDED_CAPSULE, OverlayMode.QUICK_SETTINGS -> {
                val maxWidthDp = if (mode == OverlayMode.QUICK_SETTINGS) 380f else 560f
                val widthPx = OverlayBoundsMath.computeCapsuleWidthPx(
                    safeArea = safe,
                    density = density,
                    maxTabletWidthDp = maxWidthDp
                )
                val clamped = OverlayBoundsMath.clampCapsuleOffset(
                    desiredOffsetX = capsuleOffsetXFromCenterPx,
                    desiredOffsetYFromBottom = capsuleOffsetYFromBottomPx,
                    capsuleWidthPx = widthPx,
                    capsuleEstimatedHeightPx = (96 * density).roundToInt(),
                    safeArea = safe,
                    edgeMarginPx = (10 * density).roundToInt()
                )
                capsuleOffsetXFromCenterPx = clamped.x
                capsuleOffsetYFromBottomPx = clamped.y
                WindowManager.LayoutParams(
                    widthPx,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    x = capsuleOffsetXFromCenterPx
                    y = capsuleOffsetYFromBottomPx
                }
            }
        }
    }

    private fun currentSafeArea(): OverlayBoundsMath.SafeArea {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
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

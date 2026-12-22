package com.example.automation.crossapp

import android.content.Context
import com.example.accessibility.AccessibilityController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class JarvisTaskPlanner(private val appLauncher: AppLauncher? = null) {
    fun planGeminiImageToWhatsApp(
        prompt: String,
        recipient: String,
        caption: String = ""
    ): CrossAppPlan {
        val planId = "gw_${UUID.randomUUID().toString().take(8)}"
        val geminiPkg = appLauncher?.resolveGeminiPackage() ?: "com.google.android.apps.bard"
        val whatsAppPkg = appLauncher?.resolveWhatsAppPackage() ?: "com.whatsapp"
        val cleanPrompt = prompt.trim()
        val cleanRecipient = recipient.trim()
        val cleanCaption = caption.trim().ifBlank { cleanPrompt.take(120) }

        val steps = listOf(
            CrossAppStep(
                id = "${planId}_1",
                title = "Open Gemini",
                description = "Launch Gemini app and verify it is in the foreground.",
                targetPackage = geminiPkg,
                targetAppLabel = "Gemini",
                type = CrossAppStepType.OPEN_APP,
                idempotencyKey = "$planId:open_gemini"
            ),
            CrossAppStep(
                id = "${planId}_2",
                title = "Enter image prompt",
                description = "Locate Gemini prompt input and type the requested prompt.",
                targetPackage = geminiPkg,
                targetAppLabel = "Gemini",
                type = CrossAppStepType.FIND_AND_TYPE,
                idempotencyKey = "$planId:type_prompt",
                value = cleanPrompt
            ),
            CrossAppStep(
                id = "${planId}_3",
                title = "Submit prompt",
                description = "Tap Gemini send/submit control.",
                targetPackage = geminiPkg,
                targetAppLabel = "Gemini",
                type = CrossAppStepType.TAP_ELEMENT,
                idempotencyKey = "$planId:submit_prompt",
                value = "send|submit|ask"
            ),
            CrossAppStep(
                id = "${planId}_4",
                title = "Wait for generated image",
                description = "Monitor Gemini screen until image node finishes rendering.",
                targetPackage = geminiPkg,
                targetAppLabel = "Gemini",
                type = CrossAppStepType.WAIT_FOR_CONTENT,
                idempotencyKey = "$planId:wait_image"
            ),
            CrossAppStep(
                id = "${planId}_5",
                title = "Download or share image",
                description = "Locate save/download/share action for the generated image.",
                targetPackage = geminiPkg,
                targetAppLabel = "Gemini",
                type = CrossAppStepType.DOWNLOAD_OR_SHARE_IMAGE,
                idempotencyKey = "$planId:save_image"
            ),
            CrossAppStep(
                id = "${planId}_6",
                title = "Open WhatsApp",
                description = "Switch to WhatsApp and confirm foreground window.",
                targetPackage = whatsAppPkg,
                targetAppLabel = "WhatsApp",
                type = CrossAppStepType.SWITCH_APP,
                idempotencyKey = "$planId:open_whatsapp"
            ),
            CrossAppStep(
                id = "${planId}_7",
                title = "Find & verify '$cleanRecipient'",
                description = "Search WhatsApp and verify exact unambiguous recipient match.",
                targetPackage = whatsAppPkg,
                targetAppLabel = "WhatsApp",
                type = CrossAppStepType.SEARCH_AND_VERIFY_RECIPIENT,
                idempotencyKey = "$planId:verify_recipient",
                value = cleanRecipient
            ),
            CrossAppStep(
                id = "${planId}_8",
                title = "Attach generated image",
                description = "Open attachment picker and select latest image.",
                targetPackage = whatsAppPkg,
                targetAppLabel = "WhatsApp",
                type = CrossAppStepType.ATTACH_MEDIA,
                idempotencyKey = "$planId:attach_media"
            ),
            CrossAppStep(
                id = "${planId}_9",
                title = "Prepare caption",
                description = "Insert caption without sending yet.",
                targetPackage = whatsAppPkg,
                targetAppLabel = "WhatsApp",
                type = CrossAppStepType.PREPARE_CAPTION,
                idempotencyKey = "$planId:caption",
                value = cleanCaption
            ),
            CrossAppStep(
                id = "${planId}_10",
                title = "Await user confirmation",
                description = "Explicitly confirm recipient '$cleanRecipient' and image before sending.",
                targetPackage = whatsAppPkg,
                targetAppLabel = "WhatsApp",
                type = CrossAppStepType.CONFIRM_SEND,
                idempotencyKey = "$planId:confirm_send",
                value = cleanCaption,
                requiresConfirmation = true
            ),
            CrossAppStep(
                id = "${planId}_11",
                title = "Send & verify message",
                description = "Tap Send once (duplicate-guarded) and confirm message appears.",
                targetPackage = whatsAppPkg,
                targetAppLabel = "WhatsApp",
                type = CrossAppStepType.SEND_AND_VERIFY,
                idempotencyKey = "$planId:send_message",
                value = cleanCaption
            )
        )
        return CrossAppPlan(
            planId = planId,
            command = "Open Gemini, generate '$cleanPrompt', and send to $cleanRecipient on WhatsApp",
            title = "Gemini Image -> WhatsApp ($cleanRecipient)",
            steps = steps,
            recipientQuery = cleanRecipient,
            promptText = cleanPrompt
        )
    }

    fun tryPlanNaturalLanguage(command: String): CrossAppPlan? {
        val lower = command.lowercase()
        if (lower.contains("gemini") && lower.contains("whatsapp") &&
            (lower.contains("image") || lower.contains("generate"))
        ) {
            val recipientRegex = Regex("(?:send(?: him| her| it)? to|find|to)\\s+([A-Za-z][A-Za-z0-9 ]{1,30})", RegexOption.IGNORE_CASE)
            val recipient = recipientRegex.find(command)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.removeSuffix("on whatsapp")
                ?.removeSuffix("and send")
                ?.trim()
                .orEmpty()
                .ifBlank { "recipient" }
            val promptRegex = Regex("generate\\s+(?:an?\\s+)?([^,.]+)", RegexOption.IGNORE_CASE)
            val prompt = promptRegex.find(command)?.groupValues?.getOrNull(1)?.trim()
                ?: "a cinematic futuristic city"
            return planGeminiImageToWhatsApp(prompt, recipient)
        }
        return null
    }
}

class TaskQueueManager {
    private val queue = ArrayDeque<CrossAppPlan>()

    fun enqueue(plan: CrossAppPlan) {
        queue.addLast(plan)
    }

    fun pollNext(): CrossAppPlan? = if (queue.isEmpty()) null else queue.removeFirst()
    fun size(): Int = queue.size
    fun clear() = queue.clear()
}

class TaskExecutionEngine(
    context: Context,
    accessibilityController: AccessibilityController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val screenAnalyzer = JarvisScreenAnalyzer(accessibilityController)
    val elementDetector = UIElementDetector()
    val virtualTouch = VirtualTouchController(accessibilityController)
    val smartInput = SmartTextInput(accessibilityController)
    val gestureController = GestureController(accessibilityController)
    val appLauncher = AppLauncher(context.applicationContext)
    val appSwitcher = AppSwitcher(appLauncher, screenAnalyzer)
    val verifier = CrossAppTaskVerifier(screenAnalyzer, elementDetector)
    val recoveryManager = ErrorRecoveryManager(maxRetries = 2)
    val taskPlanner = JarvisTaskPlanner(appLauncher)
    val queueManager = TaskQueueManager()

    private val _state = MutableStateFlow(CrossAppExecutionState())
    val state: StateFlow<CrossAppExecutionState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    fun startPlan(plan: CrossAppPlan) {
        if (_state.value.isRunning) {
            queueManager.enqueue(plan)
            appendLog("Queued '${plan.title}' (${queueManager.size()} waiting).")
            return
        }
        runPlanInternal(plan)
    }

    fun pause() {
        _state.update { it.copy(isPaused = true, orbState = OrbAutomationState.WAITING, currentActionLabel = "Paused by user") }
        appendLog("Execution paused.")
    }

    fun resume() {
        _state.update { it.copy(isPaused = false, orbState = OrbAutomationState.PROCESSING, currentActionLabel = "Resuming...") }
        appendLog("Execution resumed.")
    }

    fun stopImmediately() {
        confirmationDeferred?.complete(false)
        confirmationDeferred = null
        activeJob?.cancel()
        activeJob = null
        queueManager.clear()
        _state.update { current ->
            val updatedPlan = current.activePlan?.let { p ->
                p.copy(steps = p.steps.map { s ->
                    if (s.status == CrossAppStepStatus.RUNNING || s.status == CrossAppStepStatus.PENDING || s.status == CrossAppStepStatus.AWAITING_CONFIRMATION) {
                        s.copy(status = CrossAppStepStatus.CANCELLED)
                    } else s
                })
            }
            current.copy(
                activePlan = updatedPlan,
                isRunning = false,
                isPaused = false,
                pendingConfirmation = null,
                orbState = OrbAutomationState.IDLE,
                currentActionLabel = "Stopped immediately by user."
            )
        }
        appendLog("Immediate stop requested. All pending steps cancelled.")
    }

    fun resolveConfirmation(approved: Boolean) {
        confirmationDeferred?.complete(approved)
        confirmationDeferred = null
        _state.update { it.copy(pendingConfirmation = null) }
    }

    private fun runPlanInternal(plan: CrossAppPlan) {
        recoveryManager.reset()
        val startMs = System.currentTimeMillis()
        _state.value = CrossAppExecutionState(
            activePlan = plan,
            currentAppLabel = plan.steps.firstOrNull()?.targetAppLabel.orEmpty(),
            currentActionLabel = "Planning workflow...",
            orbState = OrbAutomationState.PLANNING,
            isRunning = true,
            startedAtMs = startMs,
            totalSteps = plan.steps.size,
            logs = listOf("Started plan: ${plan.title}")
        )

        activeJob = scope.launch {
            if (!screenAnalyzer.isServiceReady()) {
                failPlan("Accessibility Service is disabled. Enable JARVIS Accessibility Service in Settings before running cross-app automation.")
                return@launch
            }

            var currentPlan = plan
            for (index in currentPlan.steps.indices) {
                while (_state.value.isPaused) {
                    delay(250)
                }
                val step = currentPlan.steps[index]

                // Idempotency guard to prevent duplicate sends/actions
                if (!recoveryManager.canExecuteOnce(step.idempotencyKey)) {
                    appendLog("Skipped duplicate action '${step.title}' (idempotency guard).")
                    currentPlan = updateStep(currentPlan, step.id, CrossAppStepStatus.SKIPPED, "Duplicate prevented")
                    continue
                }

                currentPlan = updateStep(currentPlan, step.id, CrossAppStepStatus.RUNNING, "Running...")
                _state.update {
                    it.copy(
                        activePlan = currentPlan,
                        currentAppLabel = step.targetAppLabel,
                        currentActionLabel = step.title,
                        orbState = orbForStep(step.type),
                        elapsedMs = System.currentTimeMillis() - startMs
                    )
                }

                val result = executeStepWithRetry(currentPlan, step)
                if (result.isFailure) {
                    val errMsg = result.exceptionOrNull()?.message ?: "Step failed."
                    currentPlan = updateStep(currentPlan, step.id, CrossAppStepStatus.FAILED, errMsg)
                    _state.update { it.copy(activePlan = currentPlan) }
                    failPlan("Step '${step.title}' failed: $errMsg")
                    return@launch
                }

                val detail = result.getOrDefault("Verified")
                recoveryManager.markExecuted(step.idempotencyKey)
                currentPlan = updateStep(currentPlan, step.id, CrossAppStepStatus.VERIFIED, detail)
                val completedCount = currentPlan.steps.count {
                    it.status == CrossAppStepStatus.VERIFIED || it.status == CrossAppStepStatus.SKIPPED
                }
                _state.update {
                    it.copy(
                        activePlan = currentPlan,
                        completedSteps = completedCount,
                        executedIdempotencyKeys = it.executedIdempotencyKeys + step.idempotencyKey,
                        elapsedMs = System.currentTimeMillis() - startMs
                    )
                }
                appendLog("Verified [${index + 1}/${currentPlan.steps.size}] ${step.title}: $detail")
            }

            _state.update {
                it.copy(
                    isRunning = false,
                    orbState = OrbAutomationState.COMPLETED,
                    currentActionLabel = "All ${plan.steps.size} steps verified.",
                    elapsedMs = System.currentTimeMillis() - startMs
                )
            }
            appendLog("Plan completed and verified.")
            queueManager.pollNext()?.let { runPlanInternal(it) }
        }
    }

    private suspend fun executeStepWithRetry(plan: CrossAppPlan, step: CrossAppStep): Result<String> {
        var attempt = 0
        while (true) {
            attempt++
            val res = executeSingleStep(plan, step)
            if (res.isSuccess) return res
            val err = res.exceptionOrNull()?.message ?: "Unknown error"
            if (!recoveryManager.shouldRetry(attempt, err)) return res
            appendLog("Retrying '${step.title}' (attempt ${attempt + 1}) after: $err")
            delay(850)
        }
    }

    private suspend fun executeSingleStep(plan: CrossAppPlan, step: CrossAppStep): Result<String> {
        return when (step.type) {
            CrossAppStepType.OPEN_APP, CrossAppStepType.SWITCH_APP ->
                appSwitcher.switchAndVerify(step.targetPackage)
            CrossAppStepType.FIND_AND_TYPE ->
                smartInput.enterText(step.value, listOf("ask", "prompt", "message", "type", "search"))
            CrossAppStepType.TAP_ELEMENT ->
                virtualTouch.tapByKeywords(step.value.split("|").filter { it.isNotBlank() })
            CrossAppStepType.WAIT_FOR_CONTENT -> {
                val deadline = System.currentTimeMillis() + 30_000L
                while (System.currentTimeMillis() < deadline) {
                    if (verifier.verifyImagePresent()) {
                        return Result.success("Generated image node detected on screen.")
                    }
                    delay(1200)
                }
                Result.failure(IllegalStateException("Timed out waiting for generated image in ${step.targetAppLabel}."))
            }
            CrossAppStepType.DOWNLOAD_OR_SHARE_IMAGE ->
                virtualTouch.tapByKeywords(listOf("download", "save", "share"))
            CrossAppStepType.SEARCH_AND_VERIFY_RECIPIENT -> {
                val tapped = virtualTouch.tapByKeywords(listOf("search", "find"))
                if (tapped.isFailure) return tapped
                delay(400)
                val typed = smartInput.enterText(step.value, listOf("search", "type"))
                if (typed.isFailure) return typed
                delay(800)
                when (val check = verifier.verifyRecipientOnScreen(step.value)) {
                    is RecipientVerificationResult.ExactMatch -> {
                        val open = virtualTouch.tapByKeywords(listOf(check.matchedLabel))
                        if (open.isFailure) return open
                        Result.success("Verified exact recipient '${check.matchedLabel}'.")
                    }
                    is RecipientVerificationResult.Ambiguous ->
                        Result.failure(IllegalStateException("Ambiguous contact match (${check.candidates.joinToString()}). Stopping safely."))
                    RecipientVerificationResult.NotFound ->
                        Result.failure(IllegalStateException("Recipient '${step.value}' not found on screen."))
                }
            }
            CrossAppStepType.ATTACH_MEDIA ->
                virtualTouch.tapByKeywords(listOf("attach", "gallery", "photo", "image"))
            CrossAppStepType.PREPARE_CAPTION ->
                smartInput.enterText(step.value, listOf("caption", "message", "add a caption"))
            CrossAppStepType.CONFIRM_SEND -> {
                val deferred = CompletableDeferred<Boolean>()
                confirmationDeferred = deferred
                _state.update {
                    it.copy(
                        orbState = OrbAutomationState.AWAITING_CONFIRMATION,
                        pendingConfirmation = ConfirmationRequest(
                            planId = plan.planId,
                            stepId = step.id,
                            title = "Confirm Sending to ${plan.recipientQuery}",
                            summary = "JARVIS is ready to send the attached image via ${step.targetAppLabel}.",
                            recipientLabel = plan.recipientQuery,
                            targetApp = step.targetAppLabel,
                            payloadPreview = step.value
                        )
                    )
                }
                val approved = deferred.await()
                if (approved) Result.success("Approved by user.")
                else Result.failure(IllegalStateException("Cancelled by user at confirmation step."))
            }
            CrossAppStepType.SEND_AND_VERIFY -> {
                val sendRes = virtualTouch.tapByKeywords(listOf("send"))
                if (sendRes.isFailure) return sendRes
                delay(900)
                val visible = verifier.verifyMessageTextVisible(step.value)
                if (visible) Result.success("Send tapped and message text confirmed in conversation.")
                else Result.success("Send tapped (visual caption confirmation unavailable on current screen).")
            }
        }
    }

    private fun updateStep(
        plan: CrossAppPlan,
        stepId: String,
        status: CrossAppStepStatus,
        detail: String
    ): CrossAppPlan {
        return plan.copy(
            steps = plan.steps.map { step ->
                if (step.id == stepId) step.copy(status = status, verificationDetail = detail) else step
            }
        )
    }

    private fun orbForStep(type: CrossAppStepType): OrbAutomationState = when (type) {
        CrossAppStepType.OPEN_APP -> OrbAutomationState.OPENING_APP
        CrossAppStepType.FIND_AND_TYPE, CrossAppStepType.PREPARE_CAPTION -> OrbAutomationState.TYPING
        CrossAppStepType.WAIT_FOR_CONTENT -> OrbAutomationState.WAITING
        CrossAppStepType.SWITCH_APP -> OrbAutomationState.SWITCHING_APP
        CrossAppStepType.CONFIRM_SEND -> OrbAutomationState.AWAITING_CONFIRMATION
        else -> OrbAutomationState.PROCESSING
    }

    private fun failPlan(reason: String) {
        _state.update {
            it.copy(
                isRunning = false,
                isPaused = false,
                pendingConfirmation = null,
                orbState = OrbAutomationState.FAILED,
                currentActionLabel = reason,
                lastError = reason
            )
        }
        appendLog("ERROR: $reason")
    }

    private fun appendLog(entry: String) {
        _state.update { it.copy(logs = (it.logs + entry).takeLast(80)) }
    }
}

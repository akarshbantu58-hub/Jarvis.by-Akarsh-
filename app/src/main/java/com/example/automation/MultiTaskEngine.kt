package com.example.automation

import android.net.Uri
import com.example.accessibility.AccessibilityController
import com.example.accessibility.AppNavigator
import com.example.database.TaskHistoryEntity
import com.example.memory.MemoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TaskQueue {
    private val _queuedTasks = MutableStateFlow<List<AutonomousTask>>(emptyList())
    val queuedTasks: StateFlow<List<AutonomousTask>> = _queuedTasks.asStateFlow()

    fun setQueue(tasks: List<AutonomousTask>) {
        _queuedTasks.value = tasks
    }

    fun updateTask(updated: AutonomousTask) {
        _queuedTasks.value = _queuedTasks.value.map {
            if (it.taskId == updated.taskId) updated else it
        }
    }

    fun clear() {
        _queuedTasks.value = emptyList()
    }
}

class TaskExecutor(
    private val appNavigator: AppNavigator,
    private val accessibilityController: AccessibilityController,
    private val confirmationManager: ConfirmationManager,
    private val verifier: TaskVerifier,
    private val recoveryManager: TaskRecoveryManager
) {
    suspend fun execute(
        task: AutonomousTask,
        isPaused: () -> Boolean,
        isCancelled: () -> Boolean,
        onTaskUpdated: (AutonomousTask) -> Unit,
        onSpeakPrompt: (String) -> Unit
    ): AutonomousTask {
        var current = task.copy(status = TaskState.RUNNING)
        onTaskUpdated(current)

        val steps = current.steps.toMutableList()
        for (idx in steps.indices) {
            while (isPaused() && !isCancelled()) {
                if (current.status != TaskState.PAUSED) {
                    current = current.copy(status = TaskState.PAUSED)
                    onTaskUpdated(current)
                }
                delay(200)
            }
            if (isCancelled()) {
                steps[idx] = steps[idx].copy(status = StepStatus.SKIPPED, detail = "Cancelled by user")
                current = current.copy(
                    status = TaskState.CANCELLED,
                    steps = steps.toList(),
                    executionResult = "Task cancelled by user."
                )
                onTaskUpdated(current)
                return current
            }

            if (current.status == TaskState.PAUSED) {
                current = current.copy(status = TaskState.RUNNING)
            }

            val step = steps[idx].copy(status = StepStatus.RUNNING)
            steps[idx] = step
            current = current.copy(steps = steps.toList())
            onTaskUpdated(current)

            val outcome = runStep(
                task = current,
                step = step,
                onStateChange = { newState ->
                    current = current.copy(status = newState)
                    onTaskUpdated(current)
                },
                onSpeakPrompt = onSpeakPrompt
            )

            if (outcome.isFailure) {
                val errMsg = outcome.exceptionOrNull()?.message ?: "Step failed"
                val recoveryInfo = recoveryManager.inspectForRecovery()
                steps[idx] = step.copy(status = StepStatus.FAILED, detail = errMsg)
                current = current.copy(
                    status = TaskState.FAILED,
                    steps = steps.toList(),
                    errorDetails = "$errMsg ($recoveryInfo)",
                    verificationResult = "Failed at step: ${step.title}"
                )
                onTaskUpdated(current)
                return current
            } else {
                val detail = outcome.getOrDefault("Completed")
                steps[idx] = step.copy(status = StepStatus.COMPLETED, detail = detail)
                current = current.copy(
                    status = TaskState.RUNNING,
                    steps = steps.toList(),
                    verificationResult = if (step.actionType == ActionType.VERIFY_UI_STATE) detail else current.verificationResult
                )
                onTaskUpdated(current)
            }
        }

        return current.copy(
            status = TaskState.COMPLETED,
            executionResult = "All ${steps.size} steps executed for ${current.targetApp}."
        ).also(onTaskUpdated)
    }

    private suspend fun runStep(
        task: AutonomousTask,
        step: ExecutionStep,
        onStateChange: (TaskState) -> Unit,
        onSpeakPrompt: (String) -> Unit
    ): Result<String> {
        return when (step.actionType) {
            ActionType.LAUNCH_APP -> {
                appNavigator.openApp(step.targetQuery).map { pkg -> "Launched $pkg" }
            }
            ActionType.OPEN_YOUTUBE_SEARCH -> {
                val ok = appNavigator.openYouTubeSearch(step.targetQuery)
                delay(1400)
                if (ok) Result.success("Opened YouTube search for '${step.targetQuery}'")
                else Result.failure(IllegalStateException("Could not open YouTube search."))
            }
            ActionType.OPEN_BROWSER_SEARCH -> {
                val url = "https://www.google.com/search?q=${Uri.encode(step.targetQuery)}"
                val ok = appNavigator.openUrlInBrowser(url)
                delay(1400)
                if (ok) Result.success("Opened browser search for '${step.targetQuery}'")
                else Result.failure(IllegalStateException("No browser available to open search."))
            }
            ActionType.ACCESSIBILITY_SEARCH_CONTACT,
            ActionType.ACCESSIBILITY_SEARCH_ACCOUNT -> {
                if (!accessibilityController.isServiceActive()) {
                    return Result.failure(
                        IllegalStateException("Accessibility Service is disabled. Enable JARVIS Accessibility Service to search inside ${task.targetApp}.")
                    )
                }
                accessibilityController.virtualTapByText("Search")
                delay(600)
                val typed = accessibilityController.enterText(step.targetQuery, listOf("search", "type", "find"), submitIme = true)
                delay(900)
                val matches = accessibilityController.findMatchingLabels(step.targetQuery.removePrefix("@"))
                if (matches.size > 1) {
                    onStateChange(TaskState.WAITING_FOR_CONFIRMATION)
                    onSpeakPrompt("I found multiple matches for ${step.targetQuery}. Which one do you mean?")
                    val decision = confirmationManager.requestConfirmation(
                        ConfirmationRequest(
                            taskId = task.taskId,
                            title = "Select ${task.targetApp} match",
                            previewMessage = "Multiple matches found for '${step.targetQuery}'. Select the exact one:",
                            targetApp = task.targetApp,
                            actionLabel = "Select",
                            candidates = matches.take(5)
                        )
                    )
                    if (!decision.approved) {
                        return Result.failure(IllegalStateException("Contact/account selection cancelled by user."))
                    }
                    val chosen = decision.selectedCandidate ?: matches.first()
                    accessibilityController.virtualTapByText(chosen)
                    delay(700)
                    Result.success("Selected '$chosen'")
                } else if (matches.size == 1 || typed) {
                    matches.firstOrNull()?.let { accessibilityController.virtualTapByText(it) }
                    delay(700)
                    Result.success("Located '${step.targetQuery}'")
                } else {
                    Result.failure(IllegalStateException("Could not find '${step.targetQuery}' in ${task.targetApp}."))
                }
            }
            ActionType.VIRTUAL_TAP -> {
                accessibilityController.virtualTapByText(step.targetQuery)
            }
            ActionType.IN_APP_SEARCH -> {
                accessibilityController.performInAppSearch(step.targetQuery)
            }
            ActionType.ACCESSIBILITY_OPEN_FIRST_REEL -> {
                if (!accessibilityController.isServiceActive()) {
                    return Result.failure(IllegalStateException("Accessibility Service is required to open Reels."))
                }
                val openedReelsTab = accessibilityController.clickByText("Reels") ||
                    accessibilityController.clickByText("Reel")
                delay(800)
                if (!openedReelsTab) {
                    accessibilityController.scrollForward()
                    delay(600)
                }
                Result.success("Prepared Reels view on ${task.targetApp}")
            }
            ActionType.ACCESSIBILITY_ENTER_TEXT,
            ActionType.ACCESSIBILITY_PREPARE_SOCIAL_ACTION -> {
                if (!accessibilityController.isServiceActive()) {
                    return Result.failure(IllegalStateException("Accessibility Service is required to prepare text in ${task.targetApp}."))
                }
                if (step.actionType == ActionType.ACCESSIBILITY_PREPARE_SOCIAL_ACTION) {
                    accessibilityController.virtualTapByText(step.targetQuery)
                    delay(500)
                }
                val entered = accessibilityController.enterText(
                    step.inputText,
                    listOf("message", "comment", "write", "type")
                )
                if (entered) {
                    Result.success("Prepared text: \"${step.inputText}\"")
                } else {
                    Result.failure(IllegalStateException("Input field not accessible in ${task.targetApp} to enter \"${step.inputText}\"."))
                }
            }
            ActionType.CONFIRM_EXTERNAL_ACTION -> {
                onStateChange(TaskState.WAITING_FOR_CONFIRMATION)
                onSpeakPrompt(step.inputText)
                val decision = confirmationManager.requestConfirmation(
                    ConfirmationRequest(
                        taskId = task.taskId,
                        title = "Confirm ${task.targetApp} Action",
                        previewMessage = step.inputText,
                        targetApp = task.targetApp,
                        actionLabel = step.targetQuery.ifBlank { "Approve" }
                    )
                )
                if (!decision.approved) {
                    return Result.failure(IllegalStateException("User declined external action (${step.targetQuery})."))
                }
                if (accessibilityController.isServiceActive()) {
                    accessibilityController.virtualTapByText(step.targetQuery)
                }
                Result.success("User approved and executed '${step.targetQuery}'")
            }
            ActionType.VERIFY_UI_STATE -> {
                val (ok, msg) = verifier.verifyTargetApp(step.targetQuery)
                if (ok) Result.success(msg) else Result.failure(IllegalStateException(msg))
            }
            ActionType.ACCESSIBILITY_CLICK -> {
                accessibilityController.virtualTapByText(step.targetQuery)
            }
            ActionType.ACCESSIBILITY_SCROLL -> {
                if (accessibilityController.scrollForward()) Result.success("Scrolled down")
                else Result.failure(IllegalStateException("No scrollable view found."))
            }
            ActionType.ACCESSIBILITY_SCROLL_UP -> {
                if (accessibilityController.scrollBackward()) Result.success("Scrolled up")
                else Result.failure(IllegalStateException("No scrollable view found."))
            }
            ActionType.GLOBAL_BACK -> {
                if (accessibilityController.performBack()) Result.success("Navigated Back")
                else Result.failure(IllegalStateException("Accessibility Service required for Back navigation."))
            }
            ActionType.GLOBAL_HOME -> {
                if (accessibilityController.performHome()) Result.success("Returned to Home screen")
                else Result.failure(IllegalStateException("Accessibility Service required for Home navigation."))
            }
            ActionType.READ_SCREEN -> {
                val text = accessibilityController.inspectScreen()?.summarizeVisibleText().orEmpty()
                if (text.isNotEmpty()) Result.success(text)
                else Result.failure(IllegalStateException("No accessible screen content found."))
            }
        }
    }
}

class MultiTaskEngine(
    private val taskQueue: TaskQueue,
    private val taskExecutor: TaskExecutor,
    val confirmationManager: ConfirmationManager,
    private val memoryRepository: MemoryRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var executionJob: Job? = null

    private val _activeTask = MutableStateFlow<AutonomousTask?>(null)
    val activeTask: StateFlow<AutonomousTask?> = _activeTask.asStateFlow()

    val queuedTasks: StateFlow<List<AutonomousTask>> = taskQueue.queuedTasks

    @Volatile
    private var paused = false

    @Volatile
    private var cancelled = false

    fun enqueueAndRun(
        tasks: List<AutonomousTask>,
        onSpeakPrompt: (String) -> Unit,
        onAllFinished: (String) -> Unit
    ) {
        if (tasks.isEmpty()) return
        executionJob?.cancel()
        paused = false
        cancelled = false
        taskQueue.setQueue(tasks)

        executionJob = scope.launch {
            var completedCount = 0
            var failureReason: String? = null

            for (idx in tasks.indices) {
                val task = tasks[idx]
                if (cancelled || failureReason != null) {
                    val halted = task.copy(
                        status = TaskState.CANCELLED,
                        errorDetails = failureReason?.let { "Halted because previous task failed: $it" }
                            ?: "Cancelled by user."
                    )
                    taskQueue.updateTask(halted)
                    persistHistory(halted)
                    continue
                }

                val finished = try {
                    taskExecutor.execute(
                        task = task,
                        isPaused = { paused },
                        isCancelled = { cancelled },
                        onTaskUpdated = { updated ->
                            _activeTask.value = updated
                            taskQueue.updateTask(updated)
                        },
                        onSpeakPrompt = onSpeakPrompt
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    task.copy(
                        status = TaskState.FAILED,
                        errorDetails = e.localizedMessage ?: "Unexpected execution error"
                    )
                }

                _activeTask.value = finished
                taskQueue.updateTask(finished)
                persistHistory(finished)

                when (finished.status) {
                    TaskState.COMPLETED -> completedCount++
                    TaskState.FAILED -> failureReason = finished.errorDetails ?: "Task failed"
                    TaskState.CANCELLED -> cancelled = true
                    else -> {}
                }
            }

            val summary = when {
                cancelled -> "Task sequence cancelled ($completedCount/${tasks.size} completed)."
                failureReason != null -> "Stopped after failure: $failureReason ($completedCount/${tasks.size} completed)."
                else -> "Completed all $completedCount autonomous task(s)."
            }
            onAllFinished(summary)
        }
    }

    fun pause() {
        paused = true
    }

    fun resume() {
        paused = false
    }

    fun cancelAll() {
        cancelled = true
        paused = false
        confirmationManager.cancelPending()
        executionJob?.cancel()
    }

    private suspend fun persistHistory(task: AutonomousTask) {
        memoryRepository.recordTaskHistory(
            TaskHistoryEntity(
                taskId = task.taskId,
                instruction = task.instruction,
                targetApp = task.targetApp,
                status = task.status.name,
                stepsSummary = task.steps.joinToString(" -> ") { "${it.title} [${it.status.name}]" },
                executionResult = task.executionResult,
                verificationResult = task.verificationResult,
                errorDetails = task.errorDetails,
                createdAt = task.createdAt
            )
        )
    }
}

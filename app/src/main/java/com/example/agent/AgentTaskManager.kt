package com.example.agent

import com.example.database.AgentFeedbackEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Top-level facade coordinating the persistent autonomous agent lifecycle:
 * planning, execution, pause/resume/stop, background scheduling, approval gates,
 * communication drafts, restart recovery, and user feedback learning.
 */
class AgentTaskManager(
    private val taskPlanner: TaskPlanner,
    private val taskExecutor: TaskExecutor,
    private val taskMemory: TaskMemory,
    private val progressTracker: ProgressTracker,
    val approvalManager: ApprovalManager,
    private val taskScheduler: TaskScheduler,
    val communicationAssistant: CommunicationAssistant
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningJobs = mutableMapOf<String, Job>()

    val tasks: Flow<List<AgentTask>> = taskMemory.tasks
    val feedbackList: Flow<List<AgentFeedbackEntity>> = taskMemory.feedbackList
    val progressSnapshot: StateFlow<AgentProgressSnapshot> = progressTracker.snapshot
    val pendingApproval: StateFlow<AgentApprovalRequest?> = approvalManager.pendingApproval
    val communicationDrafts: StateFlow<List<CommunicationDraft>> = communicationAssistant.drafts
    val lastCommunicationSummary: StateFlow<String?> = communicationAssistant.lastSummary

    private var observerStarted = false

    fun startObserving() {
        if (observerStarted) return
        observerStarted = true
        scope.launch {
            taskMemory.recoverInterruptedTasksOnStartup()
            taskMemory.tasks.collectLatest { list ->
                progressTracker.updateFromTasks(list)
            }
        }
    }

    suspend fun startTask(instruction: String, useAiRefinement: Boolean = false): AgentTask {
        startObserving()
        val planned = taskPlanner.createTaskPlan(instruction, useAiRefinement = useAiRefinement)
        taskMemory.saveTask(planned)
        launchExecution(planned)
        return planned
    }

    suspend fun scheduleBackgroundTask(instruction: String, delayMinutes: Long = 1L): AgentTask {
        startObserving()
        val planned = taskPlanner.createTaskPlan(instruction, useAiRefinement = false).copy(
            status = AgentTaskStatus.QUEUED,
            errorInfo = if (delayMinutes > 0) "Scheduled via WorkManager in ${delayMinutes}m (battery-friendly)." else "Queued in WorkManager."
        )
        taskMemory.saveTask(planned)
        taskScheduler.scheduleDeferredTask(planned.taskId, delayMinutes)
        return planned
    }

    suspend fun resumeTask(taskId: String) {
        startObserving()
        val stored = taskMemory.getTask(taskId) ?: return
        if (stored.status == AgentTaskStatus.COMPLETED) return
        val reset = stored.copy(status = AgentTaskStatus.QUEUED, errorInfo = null, lastActivity = System.currentTimeMillis())
        taskMemory.saveTask(reset)
        launchExecution(reset)
    }

    suspend fun pauseTask(taskId: String) {
        runningJobs.remove(taskId)?.cancel()
        taskScheduler.cancelScheduledTask(taskId)
        val stored = taskMemory.getTask(taskId) ?: return
        taskMemory.saveTask(
            stored.copy(
                status = AgentTaskStatus.PAUSED,
                lastActivity = System.currentTimeMillis(),
                errorInfo = "Paused by user. Tap Resume to continue."
            )
        )
    }

    suspend fun stopTask(taskId: String) {
        runningJobs.remove(taskId)?.cancel()
        taskScheduler.cancelScheduledTask(taskId)
        approvalManager.clear()
        val stored = taskMemory.getTask(taskId) ?: return
        taskMemory.saveTask(
            stored.copy(
                status = AgentTaskStatus.FAILED,
                lastActivity = System.currentTimeMillis(),
                errorInfo = "Stopped by user."
            )
        )
    }

    fun submitApproval(approved: Boolean, editedDraft: String? = null) {
        approvalManager.submitDecision(approved, editedDraft)
    }

    suspend fun saveFeedback(
        taskId: String,
        outcome: String,
        correctionNote: String,
        learnedPreference: String?
    ) {
        taskMemory.recordFeedback(taskId, outcome, correctionNote, learnedPreference)
    }

    suspend fun analyzeNotificationsAndDraftReplies(tone: ReplyTone): String {
        val summary = communicationAssistant.summarizeIncoming()
        communicationAssistant.draftReplies(tone = tone)
        return summary
    }

    fun notifyExternalTaskUpdate(task: AgentTask) {
        // Flow observer from Room automatically updates progressTracker; hook kept for WorkManager clarity.
        scope.launch {
            taskMemory.saveTask(task)
        }
    }

    private fun launchExecution(task: AgentTask) {
        runningJobs.remove(task.taskId)?.cancel()
        val job = scope.launch {
            try {
                taskExecutor.execute(task) { /* Room Flow broadcasts automatically */ }
            } finally {
                runningJobs.remove(task.taskId)
            }
        }
        runningJobs[task.taskId] = job
    }
}

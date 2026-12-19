package com.example.agent

import com.example.ai.AiRepository
import com.example.ai.SmartAiToolType
import com.example.integrations.UniversalActionEngine
import com.example.integrations.UniversalAppRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Executes AgentTask steps sequentially with persistence after every step,
 * pause/resume support, safe recovery on missing UI elements, and explicit
 * user approval gates before preparing any external reply or message draft.
 */
class TaskExecutor(
    private val actionController: ActionController,
    private val screenReader: ScreenReader,
    private val recoveryEngine: TaskRecoveryEngine,
    private val approvalManager: ApprovalManager,
    private val communicationAssistant: CommunicationAssistant,
    private val actionEngine: UniversalActionEngine,
    private val aiRepository: AiRepository,
    private val taskMemory: TaskMemory,
    private val notificationManager: TaskNotificationManager
) {
    suspend fun execute(
        initialTask: AgentTask,
        onTaskUpdated: (AgentTask) -> Unit
    ): AgentTask {
        var task = initialTask.copy(
            status = AgentTaskStatus.RUNNING,
            lastActivity = System.currentTimeMillis(),
            errorInfo = null
        )
        persistAndNotify(task, "Starting ${task.targetApp} workflow", onTaskUpdated)

        val steps = task.steps.toMutableList()
        val completedLabels = mutableListOf<String>()
        val failedLabels = mutableListOf<String>()
        var lastDraftToPrepare: String? = null
        var summaryNotes = StringBuilder()

        for (index in task.currentStepIndex until steps.size) {
            // Check cooperative pause/cancel
            val latestStored = taskMemory.getTask(task.taskId)
            if (latestStored?.status == AgentTaskStatus.PAUSED) {
                return latestStored
            }

            val step = steps[index]
            if (step.status == AgentStepStatus.COMPLETED || step.status == AgentStepStatus.SKIPPED) {
                completedLabels.add(step.title)
                continue
            }

            steps[index] = step.copy(status = AgentStepStatus.RUNNING)
            task = task.copy(
                steps = steps.toList(),
                currentStepIndex = index,
                lastActivity = System.currentTimeMillis()
            )
            persistAndNotify(task, step.title, onTaskUpdated)

            try {
                when (step.kind) {
                    AgentStepKind.LAUNCH_APP -> {
                        val out = actionController.launchApp(step.target.ifBlank { task.packageName }, task.targetApp)
                        steps[index] = step.copy(
                            status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.FAILED,
                            resultNote = out.detail
                        )
                        if (out.success) completedLabels.add(step.title) else failedLabels.add("${step.title}: ${out.detail}")
                    }

                    AgentStepKind.INSPECT_SCREEN -> {
                        val screen = screenReader.readCurrentScreen()
                        val note = if (!screen.isServiceActive) {
                            "Accessibility is off; skipped live UI scan."
                        } else if (screen.isProtected) {
                            "Protected screen detected (${screen.protectionReason}); stopped inspection safely."
                        } else {
                            "Detected ${screen.appTitleHint} (${screen.buttons.size} buttons, ${screen.textFields.size} fields)."
                        }
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = note)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.TAP_ELEMENT -> {
                        var out = actionController.tapElement(step.target)
                        if (!out.success && step.target.isNotBlank()) {
                            out = recoveryEngine.recoverMissingElement(step.target)
                        }
                        steps[index] = step.copy(
                            status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.FAILED,
                            resultNote = out.detail
                        )
                        if (out.success) completedLabels.add(step.title) else failedLabels.add("${step.title}: ${out.detail}")
                    }

                    AgentStepKind.ENTER_TEXT -> {
                        val textToEnter = lastDraftToPrepare ?: step.inputText
                        val out = actionController.enterText(textToEnter)
                        steps[index] = step.copy(
                            status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.FAILED,
                            resultNote = out.detail
                        )
                        if (out.success) completedLabels.add(step.title) else failedLabels.add("${step.title}: ${out.detail}")
                    }

                    AgentStepKind.IN_APP_SEARCH -> {
                        val out = actionController.performInAppSearch(step.target.ifBlank { step.inputText })
                        steps[index] = step.copy(
                            status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.FAILED,
                            resultNote = out.detail
                        )
                        if (out.success) completedLabels.add(step.title) else failedLabels.add("${step.title}: ${out.detail}")
                    }

                    AgentStepKind.SCROLL_DOWN -> {
                        val out = actionController.scrollDown()
                        steps[index] = step.copy(status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.SKIPPED, resultNote = out.detail)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.SCROLL_UP -> {
                        val out = actionController.scrollUp()
                        steps[index] = step.copy(status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.SKIPPED, resultNote = out.detail)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.NAVIGATE_BACK -> {
                        val out = actionController.navigateBack()
                        steps[index] = step.copy(status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.FAILED, resultNote = out.detail)
                        if (out.success) completedLabels.add(step.title) else failedLabels.add(step.title)
                    }

                    AgentStepKind.WAIT_FOR_LOAD -> {
                        val out = actionController.waitForLoad(2500L)
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = out.detail)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.READ_NOTIFICATIONS -> {
                        val items = communicationAssistant.getPermittedNotifications(step.target.takeIf { it.isNotBlank() && it != "com.example" })
                        val note = "Read ${items.size} permitted notification(s) (${items.count { it.isQuestion }} question(s))."
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = note)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.AI_SUMMARIZE -> {
                        val pkgFilter = task.packageName.takeIf { it.isNotBlank() && it != "com.example" }
                        val summary = communicationAssistant.summarizeIncoming(pkgFilter)
                        summaryNotes.appendLine(summary.take(300))
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = summary.take(240))
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.AI_DRAFT_REPLY -> {
                        val pkgFilter = task.packageName.takeIf { it.isNotBlank() && it != "com.example" }
                        val drafts = communicationAssistant.draftReplies(
                            tone = ReplyTone.CONCISE,
                            packageFilter = pkgFilter,
                            userGuidance = step.inputText
                        )
                        lastDraftToPrepare = drafts.firstOrNull()?.suggestedReply
                        val note = "Prepared ${drafts.size} reply draft(s) awaiting review."
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = note)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.AI_RESEARCH -> {
                        val prefs = runCatching { taskMemory.getLearnedPreferencesSummary() }.getOrDefault("")
                        val res = aiRepository.runSmartTool(
                            toolType = SmartAiToolType.STUDY,
                            input = buildString {
                                append("Provide a concise actionable brief for: ${step.inputText.ifBlank { task.description }}")
                                if (prefs.isNotBlank()) append("\nRemember user preferences: $prefs")
                            }
                        )
                        val note = res.text.take(260)
                        summaryNotes.appendLine(note)
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = note)
                        completedLabels.add(step.title)
                    }

                    AgentStepKind.OPEN_INTENT -> {
                        val profile = UniversalAppRegistry.findByPackage(step.target)
                        val planned = actionEngine.buildIntentForCommand(step.inputText.ifBlank { task.description }, profile)
                        val out = if (planned != null) {
                            actionController.openSafeIntent(planned.intent, planned.description)
                        } else {
                            actionController.launchApp(step.target, task.targetApp)
                        }
                        steps[index] = step.copy(
                            status = if (out.success) AgentStepStatus.COMPLETED else AgentStepStatus.FAILED,
                            resultNote = out.detail
                        )
                        if (out.success) completedLabels.add(step.title) else failedLabels.add("${step.title}: ${out.detail}")
                    }

                    AgentStepKind.REQUIRE_APPROVAL -> {
                        steps[index] = step.copy(status = AgentStepStatus.WAITING_APPROVAL, resultNote = "Waiting for user confirmation")
                        task = task.copy(
                            steps = steps.toList(),
                            currentStepIndex = index,
                            status = AgentTaskStatus.WAITING_FOR_APPROVAL,
                            lastActivity = System.currentTimeMillis()
                        )
                        persistAndNotify(task, "Approval needed before continuing in ${task.targetApp}", onTaskUpdated)

                        val decision = approvalManager.requestApproval(
                            AgentApprovalRequest(
                                taskId = task.taskId,
                                title = "Approve ${task.targetApp} Action",
                                summary = task.approvalPrompt ?: "Review the prepared content before JARVIS proceeds. Messages are never sent automatically.",
                                draftText = lastDraftToPrepare,
                                targetApp = task.targetApp,
                                actionLabel = "Approve & Prepare"
                            )
                        )
                        if (decision.approved) {
                            lastDraftToPrepare = decision.editedDraft ?: lastDraftToPrepare
                            val note = if (!lastDraftToPrepare.isNullOrBlank()) {
                                val entered = actionController.enterText(lastDraftToPrepare!!)
                                if (entered.success) "Approved and prepared draft text (not sent)."
                                else "Approved! Copy or review your draft in the Agent Dashboard."
                            } else {
                                "User approved continuation."
                            }
                            steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = note)
                            completedLabels.add(step.title)
                            task = task.copy(status = AgentTaskStatus.RUNNING)
                        } else {
                            steps[index] = step.copy(status = AgentStepStatus.SKIPPED, resultNote = "Declined by user; nothing sent.")
                            task = task.copy(
                                steps = steps.toList(),
                                status = AgentTaskStatus.PAUSED,
                                lastActivity = System.currentTimeMillis(),
                                errorInfo = "Paused because action approval was declined."
                            )
                            persistAndNotify(task, "Paused — user declined approval", onTaskUpdated)
                            return task
                        }
                    }

                    AgentStepKind.VERIFY_RESULT -> {
                        val summary = buildString {
                            append("Completed ${completedLabels.size} of ${steps.size} steps")
                            if (failedLabels.isNotEmpty()) append(" (${failedLabels.size} issue(s))")
                            append(".")
                            if (summaryNotes.isNotBlank()) append(" ").append(summaryNotes.toString().trim().take(180))
                        }
                        steps[index] = step.copy(status = AgentStepStatus.COMPLETED, resultNote = summary)
                        completedLabels.add(step.title)
                    }
                }
            } catch (ce: CancellationException) {
                task = task.copy(
                    steps = steps.toList(),
                    currentStepIndex = index,
                    status = AgentTaskStatus.PAUSED,
                    lastActivity = System.currentTimeMillis(),
                    errorInfo = "Paused cleanly. Tap Resume to continue."
                )
                taskMemory.saveTask(task)
                onTaskUpdated(task)
                throw ce
            } catch (e: Exception) {
                steps[index] = step.copy(
                    status = AgentStepStatus.FAILED,
                    resultNote = e.localizedMessage ?: "Unexpected step error"
                )
                failedLabels.add("${step.title}: ${e.localizedMessage ?: "Error"}")
            }

            delay(180L)
        }

        val finalStatus = when {
            failedLabels.isNotEmpty() && completedLabels.isEmpty() -> AgentTaskStatus.FAILED
            else -> AgentTaskStatus.COMPLETED
        }
        val reportSummary = buildString {
            append("${completedLabels.size} done")
            if (failedLabels.isNotEmpty()) append(", ${failedLabels.size} attention needed")
            if (lastDraftToPrepare != null) append(" • Draft ready for review")
        }
        val finished = task.copy(
            steps = steps.toList(),
            currentStepIndex = steps.lastIndex.coerceAtLeast(0),
            status = finalStatus,
            lastActivity = System.currentTimeMillis(),
            errorInfo = failedLabels.firstOrNull(),
            feedbackSummary = reportSummary
        )
        persistAndNotify(finished, reportSummary, onTaskUpdated)
        return finished
    }

    private suspend fun persistAndNotify(
        task: AgentTask,
        message: String,
        onTaskUpdated: (AgentTask) -> Unit
    ) {
        taskMemory.saveTask(task)
        notificationManager.notifyTaskUpdate(task, message)
        onTaskUpdated(task)
    }
}

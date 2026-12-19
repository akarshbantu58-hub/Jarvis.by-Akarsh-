package com.example.agent

import kotlinx.serialization.Serializable

enum class AgentTaskStatus {
    QUEUED,
    PLANNING,
    RUNNING,
    WAITING_FOR_APPROVAL,
    PAUSED,
    COMPLETED,
    FAILED
}

@Serializable
enum class AgentStepKind {
    LAUNCH_APP,
    INSPECT_SCREEN,
    TAP_ELEMENT,
    ENTER_TEXT,
    IN_APP_SEARCH,
    SCROLL_DOWN,
    SCROLL_UP,
    NAVIGATE_BACK,
    WAIT_FOR_LOAD,
    READ_NOTIFICATIONS,
    AI_SUMMARIZE,
    AI_DRAFT_REPLY,
    AI_RESEARCH,
    OPEN_INTENT,
    REQUIRE_APPROVAL,
    VERIFY_RESULT
}

@Serializable
enum class AgentStepStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    WAITING_APPROVAL,
    SKIPPED
}

@Serializable
data class AgentStep(
    val stepIndex: Int,
    val title: String,
    val kind: AgentStepKind,
    val target: String = "",
    val inputText: String = "",
    val status: AgentStepStatus = AgentStepStatus.PENDING,
    val resultNote: String = ""
)

data class AgentTask(
    val taskId: String,
    val description: String,
    val targetApp: String,
    val packageName: String,
    val integrationMethod: String,
    val steps: List<AgentStep>,
    val currentStepIndex: Int,
    val status: AgentTaskStatus,
    val startTime: Long,
    val lastActivity: Long,
    val errorInfo: String? = null,
    val requiredPermissions: List<String> = emptyList(),
    val requiresApproval: Boolean = false,
    val approvalPrompt: String? = null,
    val feedbackSummary: String? = null
) {
    val currentStepLabel: String
        get() = steps.getOrNull(currentStepIndex)?.title
            ?: if (status == AgentTaskStatus.COMPLETED) "All steps completed" else "Preparing plan"

    val progressFraction: Float
        get() {
            if (steps.isEmpty()) return if (status == AgentTaskStatus.COMPLETED) 1f else 0f
            val done = steps.count { it.status == AgentStepStatus.COMPLETED || it.status == AgentStepStatus.SKIPPED }
            return (done.toFloat() / steps.size.toFloat()).coerceIn(0f, 1f)
        }
}

data class AgentApprovalRequest(
    val taskId: String,
    val title: String,
    val summary: String,
    val draftText: String? = null,
    val targetApp: String,
    val actionLabel: String = "Approve & Prepare"
)

data class AgentProgressSnapshot(
    val activeAgentsCount: Int = 0,
    val runningCount: Int = 0,
    val completedCount: Int = 0,
    val pendingApprovalCount: Int = 0,
    val currentAppControlled: String = "Idle",
    val currentStep: String = "Waiting for instructions",
    val overallProgress: Float = 0f
)

data class AgentFeedbackReport(
    val taskId: String,
    val completedSteps: List<String>,
    val failedSteps: List<String>,
    val pendingApproval: Boolean,
    val explanation: String
)

enum class ReplyTone(val label: String) {
    FRIENDLY("Friendly"),
    PROFESSIONAL("Professional"),
    CONCISE("Concise"),
    CASUAL("Casual")
}

data class CommunicationDraft(
    val sourceApp: String,
    val sender: String,
    val summary: String,
    val needsReply: Boolean,
    val tone: ReplyTone,
    val suggestedReply: String
)

package com.example.automation

import java.util.UUID

enum class TaskState {
    RECEIVED,
    UNDERSTANDING,
    PLANNING,
    WAITING_FOR_PERMISSION,
    WAITING_FOR_CONFIRMATION,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class StepStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
    SKIPPED
}

enum class ActionType {
    LAUNCH_APP,
    ACCESSIBILITY_CLICK,
    VIRTUAL_TAP,
    IN_APP_SEARCH,
    ACCESSIBILITY_SEARCH_CONTACT,
    ACCESSIBILITY_SEARCH_ACCOUNT,
    ACCESSIBILITY_ENTER_TEXT,
    ACCESSIBILITY_OPEN_FIRST_REEL,
    ACCESSIBILITY_PREPARE_SOCIAL_ACTION,
    ACCESSIBILITY_SCROLL,
    ACCESSIBILITY_SCROLL_UP,
    GLOBAL_BACK,
    GLOBAL_HOME,
    CONFIRM_EXTERNAL_ACTION,
    VERIFY_UI_STATE,
    OPEN_YOUTUBE_SEARCH,
    OPEN_BROWSER_SEARCH,
    READ_SCREEN
}

data class ExecutionStep(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val actionType: ActionType,
    val targetQuery: String = "",
    val inputText: String = "",
    val status: StepStatus = StepStatus.PENDING,
    val detail: String = ""
)

data class ConfirmationRequest(
    val taskId: String,
    val title: String,
    val previewMessage: String,
    val targetApp: String,
    val actionLabel: String,
    val candidates: List<String> = emptyList()
)

data class AutonomousTask(
    val taskId: String = "TASK-" + UUID.randomUUID().toString().take(8).uppercase(),
    val instruction: String,
    val targetApp: String,
    val targetPackage: String?,
    val steps: List<ExecutionStep>,
    val status: TaskState = TaskState.RECEIVED,
    val requiredPermissions: List<String> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val executionResult: String = "",
    val errorDetails: String? = null,
    val verificationResult: String = "Pending",
    val createdAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() {
            if (steps.isEmpty()) return 0f
            val completed = steps.count { it.status == StepStatus.COMPLETED }
            return completed.toFloat() / steps.size.toFloat()
        }

    val currentStepTitle: String
        get() = steps.firstOrNull { it.status == StepStatus.RUNNING }?.title
            ?: steps.firstOrNull { it.status == StepStatus.PENDING }?.title
            ?: status.name
}

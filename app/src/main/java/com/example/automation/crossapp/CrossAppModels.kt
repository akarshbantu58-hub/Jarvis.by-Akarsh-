package com.example.automation.crossapp

import com.example.core.JarvisCoreState

enum class OrbAutomationState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    UNDERSTANDING("Understanding"),
    PLANNING("Planning"),
    OPENING_APP("Opening application"),
    TYPING("Typing"),
    PROCESSING("Processing"),
    WAITING("Waiting"),
    SWITCHING_APP("Switching application"),
    AWAITING_CONFIRMATION("Awaiting confirmation"),
    COMPLETED("Completed"),
    FAILED("Failed");

    fun toCoreState(): JarvisCoreState = when (this) {
        IDLE -> JarvisCoreState.IDLE
        LISTENING -> JarvisCoreState.LISTENING
        UNDERSTANDING, PLANNING -> JarvisCoreState.THINKING
        OPENING_APP, TYPING, PROCESSING, WAITING, SWITCHING_APP, AWAITING_CONFIRMATION -> JarvisCoreState.EXECUTING
        COMPLETED -> JarvisCoreState.SUCCESS
        FAILED -> JarvisCoreState.ERROR
    }
}

enum class CrossAppStepType {
    OPEN_APP,
    FIND_AND_TYPE,
    TAP_ELEMENT,
    WAIT_FOR_CONTENT,
    DOWNLOAD_OR_SHARE_IMAGE,
    SWITCH_APP,
    SEARCH_AND_VERIFY_RECIPIENT,
    ATTACH_MEDIA,
    PREPARE_CAPTION,
    CONFIRM_SEND,
    SEND_AND_VERIFY
}

enum class CrossAppStepStatus {
    PENDING,
    RUNNING,
    AWAITING_CONFIRMATION,
    VERIFIED,
    FAILED,
    SKIPPED,
    CANCELLED
}

data class CrossAppStep(
    val id: String,
    val title: String,
    val description: String,
    val targetPackage: String,
    val targetAppLabel: String,
    val type: CrossAppStepType,
    val idempotencyKey: String,
    val value: String = "",
    val requiresConfirmation: Boolean = false,
    val status: CrossAppStepStatus = CrossAppStepStatus.PENDING,
    val verificationDetail: String = "",
    val attemptCount: Int = 0
)

data class CrossAppPlan(
    val planId: String,
    val command: String,
    val title: String,
    val steps: List<CrossAppStep>,
    val recipientQuery: String = "",
    val promptText: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

sealed interface RecipientVerificationResult {
    data class ExactMatch(val matchedLabel: String) : RecipientVerificationResult
    data class Ambiguous(val candidates: List<String>) : RecipientVerificationResult
    data object NotFound : RecipientVerificationResult
}

data class ConfirmationRequest(
    val planId: String,
    val stepId: String,
    val title: String,
    val summary: String,
    val recipientLabel: String,
    val targetApp: String,
    val payloadPreview: String
)

data class CrossAppExecutionState(
    val activePlan: CrossAppPlan? = null,
    val currentAppLabel: String = "",
    val currentActionLabel: String = "Ready",
    val orbState: OrbAutomationState = OrbAutomationState.IDLE,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val startedAtMs: Long = 0L,
    val elapsedMs: Long = 0L,
    val completedSteps: Int = 0,
    val totalSteps: Int = 0,
    val pendingConfirmation: ConfirmationRequest? = null,
    val executedIdempotencyKeys: Set<String> = emptySet(),
    val logs: List<String> = emptyList(),
    val lastError: String? = null
)

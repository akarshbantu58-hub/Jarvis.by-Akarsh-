package com.example.agent

import kotlinx.coroutines.delay

/**
 * Attempts safe recovery when an expected UI element is missing or a screen is loading:
 * retries with backoff, scrolls to reveal off-screen controls, and pauses honestly
 * instead of guessing blind coordinates when unrecoverable.
 */
class TaskRecoveryEngine(
    private val actionController: ActionController,
    private val screenReader: ScreenReader
) {
    suspend fun recoverMissingElement(targetLabel: String, maxAttempts: Int = 2): ActionOutcome {
        for (attempt in 1..maxAttempts) {
            val state = screenReader.readCurrentScreen()
            if (state.isProtected) {
                return ActionOutcome(false, "Stopped on protected screen (${state.protectionReason}).")
            }
            if (state.isLoading) {
                actionController.waitForLoad(2000L)
            } else if (state.scrollableCount > 0) {
                actionController.scrollDown()
            } else {
                delay(400L * attempt)
            }
            val retry = actionController.tapElement(targetLabel)
            if (retry.success) {
                return ActionOutcome(true, "Recovered on attempt $attempt: tapped \"$targetLabel\".", retry.screenChanged)
            }
        }
        return ActionOutcome(
            success = false,
            detail = "Could not locate \"$targetLabel\" after $maxAttempts recovery attempts."
        )
    }
}

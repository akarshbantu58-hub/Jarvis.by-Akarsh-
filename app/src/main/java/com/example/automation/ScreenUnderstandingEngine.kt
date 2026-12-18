package com.example.automation

import com.example.accessibility.AccessibilityController
import com.example.ai.AiRepository
import com.example.ai.AiResult

class ScreenUnderstandingEngine(
    private val accessibilityController: AccessibilityController,
    private val aiRepository: AiRepository
) {
    suspend fun inspectAndAnalyze(
        question: String,
        hasVisualCaptureConsent: Boolean = false
    ): AiResult {
        val snapshot = accessibilityController.inspectScreen()
        val summary = when {
            !accessibilityController.isServiceActive() ->
                "JARVIS Accessibility Service is currently disabled. Enable it in Permissions to inspect active app interfaces."
            snapshot == null ->
                "No external window snapshot captured yet."
            snapshot.hasProtectedContent ->
                "Protected screen detected (${snapshot.protectionReason}). Sensitive content was skipped."
            else ->
                "Active app: ${snapshot.packageName}\nVisible controls & text:\n${snapshot.summarizeVisibleText()}"
        }
        return aiRepository.analyzeScreen(
            screenSummary = summary,
            userQuestion = question,
            hasVisualCapture = hasVisualCaptureConsent
        )
    }
}

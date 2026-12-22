package com.example

import android.graphics.Rect
import com.example.accessibility.ScreenSnapshot
import com.example.accessibility.UiNodeSnapshot
import com.example.automation.crossapp.CrossAppStepType
import com.example.automation.crossapp.ErrorRecoveryManager
import com.example.automation.crossapp.JarvisTaskPlanner
import com.example.automation.crossapp.OrbAutomationState
import com.example.automation.crossapp.RecipientVerificationResult
import com.example.automation.crossapp.UIElementDetector
import com.example.core.JarvisCoreState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossAppAutomationTests {

    @Test
    fun geminiToWhatsAppPlanIncludesVerificationConfirmationAndSendGuard() {
        val planner = JarvisTaskPlanner()
        val plan = planner.planGeminiImageToWhatsApp("a futuristic city", "Tarun")
        assertEquals(11, plan.steps.size)
        assertTrue(plan.steps.any { it.type == CrossAppStepType.SEARCH_AND_VERIFY_RECIPIENT && it.value == "Tarun" })
        val confirmStep = plan.steps.firstOrNull { it.type == CrossAppStepType.CONFIRM_SEND }
        assertNotNull(confirmStep)
        assertTrue(confirmStep!!.requiresConfirmation)
        // Unique idempotency keys across all steps
        assertEquals(plan.steps.size, plan.steps.map { it.idempotencyKey }.toSet().size)
    }

    @Test
    fun naturalLanguagePlannerExtractsGeminiWhatsAppWorkflow() {
        val planner = JarvisTaskPlanner()
        val plan = planner.tryPlanNaturalLanguage(
            "Hey JARVIS, open Gemini, generate a cinematic 4K image of a futuristic city, wait for the image, download it, open WhatsApp, find Tarun, and send him the generated image."
        )
        assertNotNull(plan)
        assertTrue(plan!!.recipientQuery.contains("Tarun", ignoreCase = true))
    }

    @Test
    fun recipientVerifierRejectsAmbiguousMatches() {
        val detector = UIElementDetector()
        val snapshot = ScreenSnapshot(
            packageName = "com.whatsapp",
            nodes = listOf(
                node("Tarun Kumar"),
                node("Tarun Office"),
                node("Search")
            ),
            hasProtectedContent = false,
            protectionReason = null
        )
        val result = detector.verifyRecipientCandidates(snapshot, "Tarun")
        assertTrue(result is RecipientVerificationResult.Ambiguous)

        val exactSnapshot = snapshot.copy(nodes = listOf(node("Tarun"), node("Search")))
        val exact = detector.verifyRecipientCandidates(exactSnapshot, "Tarun")
        assertEquals(RecipientVerificationResult.ExactMatch("Tarun"), exact)
    }

    @Test
    fun errorRecoveryPreventsDuplicateActionsAndUnsafeRetries() {
        val recovery = ErrorRecoveryManager(maxRetries = 2)
        assertTrue(recovery.canExecuteOnce("plan1:send"))
        recovery.markExecuted("plan1:send")
        assertFalse(recovery.canExecuteOnce("plan1:send"))

        assertTrue(recovery.shouldRetry(1, "Temporary UI timeout"))
        assertFalse(recovery.shouldRetry(2, "Temporary UI timeout"))
        assertFalse(recovery.shouldRetry(1, "Ambiguous contact match"))
        assertFalse(recovery.shouldRetry(1, "Blocked safely on protected screen"))
    }

    @Test
    fun allTwelveOrbStatesMapCleanlyToCoreState() {
        assertEquals(12, OrbAutomationState.entries.size)
        assertEquals(JarvisCoreState.IDLE, OrbAutomationState.IDLE.toCoreState())
        assertEquals(JarvisCoreState.LISTENING, OrbAutomationState.LISTENING.toCoreState())
        assertEquals(JarvisCoreState.THINKING, OrbAutomationState.PLANNING.toCoreState())
        assertEquals(JarvisCoreState.EXECUTING, OrbAutomationState.AWAITING_CONFIRMATION.toCoreState())
        assertEquals(JarvisCoreState.SUCCESS, OrbAutomationState.COMPLETED.toCoreState())
        assertEquals(JarvisCoreState.ERROR, OrbAutomationState.FAILED.toCoreState())
    }

    private fun node(label: String) = UiNodeSnapshot(
        id = label.hashCode(),
        packageName = "com.whatsapp",
        className = "android.widget.TextView",
        viewId = null,
        text = label,
        contentDescription = null,
        isClickable = true,
        isEditable = false,
        isScrollable = false,
        isPassword = false,
        bounds = Rect(0, 0, 200, 80)
    )
}

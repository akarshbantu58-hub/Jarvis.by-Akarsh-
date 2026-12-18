package com.example.ai

import kotlinx.coroutines.delay

/**
 * Placeholder implementation used when Firebase AI Logic is not enabled.
 * Clearly labels every generated AI response as a sample response and surfaces
 * an in-app notice that live Gemini AI requires Firebase in AI Studio.
 */
class PlaceholderAiRepository : AiRepository {
    override val isFirebaseConnected: Boolean = false
    override val connectionStatusLabel: String = "Sample AI Mode (Firebase Required for Live Gemini)"

    @Volatile
    override var selectedModel: String = "gemini-4-hydrogen"
        private set

    override fun updateSelectedModel(modelId: String) {
        selectedModel = modelId
    }

    private val firebaseNotice =
        "Live Gemini AI requires Firebase AI Logic. Enable Firebase in AI Studio to replace these labeled sample responses."

    override suspend fun generateChatReply(
        prompt: String,
        history: List<ChatTurn>,
        memoryContext: String,
        languageCode: String,
        activeTaskSummary: String?
    ): AiResult {
        delay(220)
        val lower = prompt.lowercase()
        val body = when {
            lower.contains("next task") || lower.contains("current task") -> {
                if (!activeTaskSummary.isNullOrBlank()) {
                    "[Sample AI Response] Your active autonomous task status is: $activeTaskSummary"
                } else {
                    "[Sample AI Response] There is currently no active task queued. You can ask me to open WhatsApp, Instagram, YouTube, or your browser."
                }
            }
            lower.contains("hello") || lower.contains("hi") || lower.contains("jarvis") -> {
                val langHint = when {
                    languageCode.startsWith("hi") -> " (Hindi mode active)"
                    languageCode.startsWith("te") -> " (Telugu mode active)"
                    else -> ""
                }
                "[Sample AI Response] Online and ready$langHint. On-device voice recognition, accessibility navigation, calculator, reminders, timers, and weather are active locally. Connect Firebase to unlock live $selectedModel conversation."
            }
            else -> {
                val memInfo = if (memoryContext.isNotBlank()) "\nLocal memory context detected (${memoryContext.lines().size} items)." else ""
                "[Sample AI Response — $selectedModel]\nReceived: \"$prompt\".$memInfo\nLive Gemini reasoning, coding, and open-ended Q&A require Firebase AI Logic. Native phone automation commands (WhatsApp, Instagram, YouTube, Browser, Calculator, Reminders, Timers, Weather) run directly on-device."
            }
        }
        return AiResult(
            text = body,
            isSampleResponse = true,
            modelUsed = selectedModel,
            notice = firebaseNotice
        )
    }

    override suspend fun analyzeScreen(
        screenSummary: String,
        userQuestion: String,
        hasVisualCapture: Boolean
    ): AiResult {
        delay(180)
        val captureNote = if (hasVisualCapture) "Visual consent frame attached. " else ""
        val summaryPreview = if (screenSummary.isBlank()) {
            "No active external window text was captured yet. Enable JARVIS Accessibility Service and open another app, or ask again."
        } else {
            screenSummary.take(600)
        }
        return AiResult(
            text = "[Sample Screen Analysis — $selectedModel]\n$captureNote Question: \"$userQuestion\"\n\nOn-device Accessibility UI Inspection:\n$summaryPreview\n\nNote: Deep AI page explanation requires Firebase AI Logic.",
            isSampleResponse = true,
            modelUsed = selectedModel,
            notice = firebaseNotice
        )
    }

    override suspend fun runSmartTool(
        toolType: SmartAiToolType,
        input: String,
        targetLanguage: String?
    ): AiResult {
        delay(180)
        val text = when (toolType) {
            SmartAiToolType.STUDY ->
                "[Sample Study Notes — $selectedModel]\nTopic: $input\n• Core Concept Summary: Structured breakdown placeholder.\n• Key Definitions & Formulas: Connect Firebase AI Logic to generate live study guides and practice quizzes."
            SmartAiToolType.WRITING ->
                "[Sample Draft — $selectedModel]\nSubject / Request: $input\n\nHello,\n\nThis is a structured draft placeholder prepared by JARVIS AI. Connect Firebase AI Logic for tailored tone and full generative drafting.\n\nBest regards,\nJARVIS"
            SmartAiToolType.TRANSLATOR -> {
                val target = targetLanguage ?: "Telugu"
                "[Sample Translation ($target) — $selectedModel]\nSource: \"$input\"\nNote: Live neural translation across English, Hindi, and Telugu requires Firebase AI Logic. Local speech recognition and TTS already support en-IN, hi-IN, and te-IN."
            }
        }
        return AiResult(
            text = text,
            isSampleResponse = true,
            modelUsed = selectedModel,
            notice = firebaseNotice
        )
    }
}

package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val JARVIS_SYSTEM_INSTRUCTION =
    "You are JARVIS AI, a sleek, calm, intelligent, and concise native Android personal assistant. " +
        "Respond naturally as a helpful voice assistant in clear, plain text without excessive markdown symbols. " +
        "Adapt to the user's requested language (English, Indian English, Hindi, or Telugu). " +
        "Respect device privacy and security: never claim you bypassed passwords, biometrics, CAPTCHAs, or payments."

/**
 * Production Firebase AI Logic implementation powered by Gemini with explicit
 * thinkingConfig, lazy model creation, streaming, and split-timeout failover.
 */
class FirebaseAiRepository : AiRepository {
    override val isFirebaseConnected: Boolean = true
    override val connectionStatusLabel: String = "Firebase AI Logic • Live Gemini"

    @Volatile
    override var selectedModel: String = "gemini-4-hydrogen"
        private set

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private val fallbackModel: GenerativeModel by lazy {
        createModel(FALLBACK_MODEL_ID, ThinkingLevel.MINIMAL)
    }

    override fun updateSelectedModel(modelId: String) {
        selectedModel = modelId.ifBlank { "gemini-4-hydrogen" }
    }

    private fun thinkingLevelFor(modelName: String): ThinkingLevel = when (modelName) {
        "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW // gemini-4-hydrogen, gemini-3.8-flash, gemini-4-argon reject MINIMAL with HTTP 400
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(JARVIS_SYSTEM_INSTRUCTION)
            }
        )
    }

    private fun getPrimaryModel(): GenerativeModel = synchronized(modelCache) {
        val modelId = selectedModel
        modelCache.getOrPut(modelId) {
            createModel(modelId, thinkingLevelFor(modelId))
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val primaryId = selectedModel
        val primary = getPrimaryModel()
        if (primaryId == FALLBACK_MODEL_ID) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel, FALLBACK_MODEL_ID) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryId) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $primaryId timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL_ID", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $primaryId hit transient failure; falling back to $FALLBACK_MODEL_ID", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel, FALLBACK_MODEL_ID) }
    }

    override suspend fun generateChatReply(
        prompt: String,
        history: List<ChatTurn>,
        memoryContext: String,
        languageCode: String,
        activeTaskSummary: String?
    ): AiResult {
        return generateChatReplyStreaming(
            prompt = prompt,
            history = history,
            memoryContext = memoryContext,
            languageCode = languageCode,
            activeTaskSummary = activeTaskSummary,
            onPartialText = {}
        )
    }

    suspend fun generateChatReplyStreaming(
        prompt: String,
        history: List<ChatTurn>,
        memoryContext: String,
        languageCode: String,
        activeTaskSummary: String?,
        onPartialText: (String) -> Unit
    ): AiResult {
        val enrichedPrompt = buildString {
            appendLine("Respond in language locale: $languageCode")
            if (memoryContext.isNotBlank()) {
                appendLine("User memory context:")
                appendLine(memoryContext)
            }
            if (!activeTaskSummary.isNullOrBlank()) {
                appendLine("Currently active autonomous task: $activeTaskSummary")
            }
            appendLine()
            append(prompt)
        }

        val chatHistory = history.takeLast(12).map { turn ->
            content(role = if (turn.role.equals("USER", ignoreCase = true)) "user" else "model") {
                text(turn.text)
            }
        }

        return try {
            var modelUsed = selectedModel
            val text = runWithFallback { model, id ->
                modelUsed = id
                val buffer = StringBuilder()
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onPartialText(buffer.toString())
                    }
                }
                buffer.toString().trim()
            }
            if (text.isBlank()) {
                AiResult(
                    text = "I received an empty response from Gemini. Please try again.",
                    isSampleResponse = false,
                    modelUsed = modelUsed,
                    notice = "Empty response"
                )
            } else {
                AiResult(
                    text = text,
                    isSampleResponse = false,
                    modelUsed = modelUsed
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat generation timed out", e)
            AiResult(
                text = "Request timed out while contacting Gemini. Please try again.",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = "Timeout"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI chat generation failed", e)
            val errMsg = e.localizedMessage ?: "Gemini request failed."
            AiResult(
                text = "AI Error: $errMsg",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = errMsg
            )
        }
    }

    override suspend fun analyzeScreen(
        screenSummary: String,
        userQuestion: String,
        hasVisualCapture: Boolean
    ): AiResult {
        val prompt = buildString {
            appendLine("The user asked about their current Android screen: \"$userQuestion\"")
            if (hasVisualCapture) {
                appendLine("Visual capture consent was provided.")
            }
            if (screenSummary.isBlank()) {
                appendLine("No external window text was captured. Explain politely that the user can enable JARVIS Accessibility Service to inspect active app text.")
            } else {
                appendLine("On-screen text captured via Accessibility Service:")
                appendLine(screenSummary.take(4000))
            }
        }
        return generateSingleTurn(prompt)
    }

    override suspend fun runSmartTool(
        toolType: SmartAiToolType,
        input: String,
        targetLanguage: String?
    ): AiResult {
        val prompt = when (toolType) {
            SmartAiToolType.STUDY ->
                "Create clear, structured study notes, key definitions, and 3 quick practice questions for:\n$input"
            SmartAiToolType.WRITING ->
                "Write a polished, clear, ready-to-send draft based on this request:\n$input"
            SmartAiToolType.TRANSLATOR -> {
                val target = targetLanguage ?: "Telugu"
                "Translate the following text accurately into $target. Provide the natural translation first:\n$input"
            }
        }
        return generateSingleTurn(prompt)
    }

    private suspend fun generateSingleTurn(prompt: String): AiResult {
        return try {
            var modelUsed = selectedModel
            val text = runWithFallback { model, id ->
                modelUsed = id
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString().trim()
            }
            if (text.isBlank()) {
                AiResult(
                    text = "Model returned an empty response. Please try again.",
                    isSampleResponse = false,
                    modelUsed = modelUsed,
                    notice = "Empty response"
                )
            } else {
                AiResult(
                    text = text,
                    isSampleResponse = false,
                    modelUsed = modelUsed
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Single-turn generation timed out", e)
            AiResult(
                text = "Generation timed out. Please try again.",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = "Timeout"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI tool generation failed", e)
            val errMsg = e.localizedMessage ?: "Generation failed."
            AiResult(
                text = "AI Error: $errMsg",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = errMsg
            )
        }
    }
}

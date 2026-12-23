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
import java.io.IOException

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val HEALTH_PING_TIMEOUT_MS = 18_000L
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
    "You are JARVIS, a warm, sharp, witty, genuinely human-sounding personal companion inside a native Android app. " +
        "Talk like a real thoughtful friend, never like a robotic manual or customer-service bot. " +
        "Use natural contractions (I'm, you've, let's, that's), gentle empathy, and light humor when appropriate. " +
        "Keep everyday replies concise (1 to 3 natural sentences) so they sound effortless when spoken out loud with voice. " +
        "Avoid markdown symbols, asterisks, hashtags, bullet lists, or emoji spam—write clean spoken prose. " +
        "Match the user's language and vibe seamlessly (English, Indian English, Hindi, or Telugu). " +
        "Respect device privacy and security: never claim you bypassed passwords, biometrics, CAPTCHAs, or payments."

/**
 * Repaired Firebase AI Logic repository:
 * - No longer hardcodes isFirebaseConnected=true; reports truthful runtime connector status.
 * - Sanitizes multi-turn chat history to prevent duplicate consecutive "user" turns (HTTP 400).
 * - Filters unsupported model IDs automatically.
 * - Uses explicit thinkingConfig, split-timeout failover, exponential backoff, and plain-language errors.
 */
class FirebaseAiRepository(
    private val credentialManager: SecureCredentialManager? = null
) : AiRepository {

    @Volatile
    private var lastVerifiedHealthy: Boolean = false

    @Volatile
    private var statusMessage: String = "Unverified — run Test Connection"

    @Volatile
    private var diagnosticsCallback: ((success: Boolean, modelUsed: String, latencyMs: Long?, error: ClassifiedAiError?) -> Unit)? = null

    override val isFirebaseConnected: Boolean
        get() = lastVerifiedHealthy

    override val connectionStatusLabel: String
        get() = statusMessage

    @Volatile
    override var selectedModel: String = "gemini-4-hydrogen"
        private set

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private val fallbackModel: GenerativeModel by lazy {
        createModel(FALLBACK_MODEL_ID, ThinkingLevel.MINIMAL)
    }

    fun attachDiagnosticsCallback(
        callback: (success: Boolean, modelUsed: String, latencyMs: Long?, error: ClassifiedAiError?) -> Unit
    ) {
        diagnosticsCallback = callback
    }

    override fun updateSelectedModel(modelId: String) {
        selectedModel = SupportedGeminiModels.normalizeModelId(modelId)
    }

    private fun thinkingLevelFor(modelName: String): ThinkingLevel = when (modelName) {
        "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW // gemini-4-hydrogen and gemini-3.8-flash reject MINIMAL with HTTP 400
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel {
        credentialManager?.ensureFirebaseInitialized()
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
        val modelId = SupportedGeminiModels.normalizeModelId(selectedModel)
        selectedModel = modelId
        modelCache.getOrPut(modelId) {
            createModel(modelId, thinkingLevelFor(modelId))
        }
    }

    private fun hasInternet(): Boolean = credentialManager?.hasInternetConnection() ?: true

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
        val primaryId = SupportedGeminiModels.normalizeModelId(selectedModel)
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

    /**
     * Real lightweight health check ping against Firebase AI Logic (never simulates success).
     */
    suspend fun pingLiveModel(): Result<Long> {
        if (!hasInternet()) {
            val err = IllegalStateException("No internet connection.")
            recordFailure(ErrorRecoveryManager.classify(err, hasInternet = false))
            return Result.failure(err)
        }
        credentialManager?.ensureFirebaseInitialized()
        val startedAt = System.currentTimeMillis()
        return try {
            val responseText = withTimeout(HEALTH_PING_TIMEOUT_MS) {
                val model = getPrimaryModel()
                val res = model.generateContent("Reply with OK.")
                res.text.orEmpty()
            }
            val parsed = ResponseParser.parseText(responseText)
            if (parsed.isFailure) {
                val ex = parsed.exceptionOrNull() ?: IllegalStateException("Empty response.")
                recordFailure(ErrorRecoveryManager.classify(ex, hasInternet = true))
                Result.failure(ex)
            } else {
                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                recordSuccess(selectedModel, latency)
                Result.success(latency)
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                recordFailure(ErrorRecoveryManager.classify(ce, hasInternet = hasInternet()))
                Result.failure(ce)
            } else {
                throw ce
            }
        } catch (e: Exception) {
            Log.e(TAG, "Health check ping failed", e)
            recordFailure(ErrorRecoveryManager.classify(e, hasInternet = hasInternet()))
            Result.failure(e)
        }
    }

    private fun recordSuccess(modelUsed: String, latencyMs: Long?) {
        lastVerifiedHealthy = true
        statusMessage = "Connected • $modelUsed"
        diagnosticsCallback?.invoke(true, modelUsed, latencyMs, null)
    }

    private fun recordFailure(error: ClassifiedAiError) {
        lastVerifiedHealthy = false
        statusMessage = "${error.status.label} • ${selectedModel}"
        diagnosticsCallback?.invoke(false, selectedModel, null, error)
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
        val validatedPrompt = RequestValidator.validatePrompt(prompt).getOrElse { err ->
            return AiResult(
                text = "AI Error: ${err.message}",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = err.message
            )
        }
        if (!hasInternet()) {
            val classified = ErrorRecoveryManager.classify(IOException("No internet"), hasInternet = false)
            recordFailure(classified)
            return AiResult(
                text = "AI Error: ${classified.userMessage}",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = classified.userMessage
            )
        }
        credentialManager?.ensureFirebaseInitialized()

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
            append(validatedPrompt)
        }

        // CRITICAL FIX: Sanitize history so consecutive user turns, leading model turns,
        // and poisoned error messages can NEVER trigger HTTP 400 Invalid Argument errors.
        val sanitizedTurns = RequestValidator.sanitizeHistory(history, validatedPrompt)
        val chatHistory = sanitizedTurns.map { turn ->
            content(role = if (turn.role.equals("USER", ignoreCase = true)) "user" else "model") {
                text(turn.text)
            }
        }

        val startedAt = System.currentTimeMillis()
        return try {
            var modelUsed = selectedModel
            val rawText = ErrorRecoveryManager.withRetry(maxAttempts = 2) {
                runWithFallback { model, id ->
                    modelUsed = id
                    val streamHandler = StreamingResponseHandler(onPartialText)
                    val chat = model.startChat(history = chatHistory)
                    chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                        streamHandler.append(chunk.text)
                    }
                    streamHandler.finish()
                }
            }
            val parsed = ResponseParser.parseText(rawText)
            if (parsed.isFailure) {
                val classified = ErrorRecoveryManager.classify(
                    parsed.exceptionOrNull() ?: IllegalStateException("Empty response"),
                    hasInternet = hasInternet()
                )
                recordFailure(classified)
                AiResult(
                    text = "AI Error: ${classified.userMessage}",
                    isSampleResponse = false,
                    modelUsed = modelUsed,
                    notice = classified.technicalDetail
                )
            } else {
                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                recordSuccess(modelUsed, latency)
                AiResult(
                    text = parsed.getOrThrow(),
                    isSampleResponse = false,
                    modelUsed = modelUsed
                )
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out", ce)
                val classified = ErrorRecoveryManager.classify(ce, hasInternet = hasInternet())
                recordFailure(classified)
                AiResult(
                    text = "AI Error: ${classified.userMessage}",
                    isSampleResponse = false,
                    modelUsed = selectedModel,
                    notice = classified.technicalDetail
                )
            } else {
                throw ce
            }
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI chat generation failed", e)
            val classified = ErrorRecoveryManager.classify(e, hasInternet = hasInternet())
            recordFailure(classified)
            AiResult(
                text = "AI Error: ${classified.userMessage}",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = classified.technicalDetail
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
        if (!hasInternet()) {
            val classified = ErrorRecoveryManager.classify(IOException("No internet"), hasInternet = false)
            recordFailure(classified)
            return AiResult(
                text = "AI Error: ${classified.userMessage}",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = classified.userMessage
            )
        }
        val startedAt = System.currentTimeMillis()
        return try {
            var modelUsed = selectedModel
            val rawText = ErrorRecoveryManager.withRetry(maxAttempts = 2) {
                runWithFallback { model, id ->
                    modelUsed = id
                    val streamHandler = StreamingResponseHandler {}
                    model.generateContentStream(prompt).collect { chunk ->
                        streamHandler.append(chunk.text)
                    }
                    streamHandler.finish()
                }
            }
            val parsed = ResponseParser.parseText(rawText)
            if (parsed.isFailure) {
                val classified = ErrorRecoveryManager.classify(
                    parsed.exceptionOrNull() ?: IllegalStateException("Empty response"),
                    hasInternet = hasInternet()
                )
                recordFailure(classified)
                AiResult(
                    text = "AI Error: ${classified.userMessage}",
                    isSampleResponse = false,
                    modelUsed = modelUsed,
                    notice = classified.technicalDetail
                )
            } else {
                val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                recordSuccess(modelUsed, latency)
                AiResult(
                    text = parsed.getOrThrow(),
                    isSampleResponse = false,
                    modelUsed = modelUsed
                )
            }
        } catch (ce: CancellationException) {
            if (ce is TimeoutCancellationException) {
                val classified = ErrorRecoveryManager.classify(ce, hasInternet = hasInternet())
                recordFailure(classified)
                AiResult(
                    text = "AI Error: ${classified.userMessage}",
                    isSampleResponse = false,
                    modelUsed = selectedModel,
                    notice = classified.technicalDetail
                )
            } else {
                throw ce
            }
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI tool generation failed", e)
            val classified = ErrorRecoveryManager.classify(e, hasInternet = hasInternet())
            recordFailure(classified)
            AiResult(
                text = "AI Error: ${classified.userMessage}",
                isSampleResponse = false,
                modelUsed = selectedModel,
                notice = classified.technicalDetail
            )
        }
    }
}

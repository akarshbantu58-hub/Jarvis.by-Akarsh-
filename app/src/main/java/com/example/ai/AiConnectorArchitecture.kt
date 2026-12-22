package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Clean, honest AI connector architecture with real health checks, input validation,
 * alternating-turn history sanitization, streaming safety, and exponential backoff.
 */
enum class ConnectionStatus(val label: String) {
    UNKNOWN("Not Checked"),
    CHECKING("Testing..."),
    CONNECTED("Connected"),
    OFFLINE("No Internet"),
    AUTH_FAILED("Authentication Failed"),
    RATE_LIMITED("Rate Limited"),
    SERVER_UNAVAILABLE("Server Unavailable"),
    INVALID_CONFIG("Invalid Config"),
    MALFORMED_RESPONSE("Invalid Response"),
    TIMEOUT("Timed Out")
}

data class ConnectionDiagnostics(
    val status: ConnectionStatus = ConnectionStatus.UNKNOWN,
    val activeModel: String = "gemini-4-hydrogen",
    val lastCheckedEpochMs: Long = 0L,
    val latencyMs: Long? = null,
    val userMessage: String = "Tap Test Connection to verify live Gemini connectivity.",
    val technicalDetail: String? = null,
    val hasInternet: Boolean = true,
    val isFirebaseInitialized: Boolean = false,
    val hasRecaptchaConfig: Boolean = false,
    val lastErrorStatus: ConnectionStatus? = null
) {
    val isHealthy: Boolean
        get() = status == ConnectionStatus.CONNECTED
}

data class ClassifiedAiError(
    val status: ConnectionStatus,
    val userMessage: String,
    val technicalDetail: String,
    val isRetryable: Boolean
)

/**
 * Provider abstraction so JARVIS can swap or test AI backends cleanly.
 */
interface AIProvider {
    val providerName: String
    val selectedModel: String
    fun updateSelectedModel(modelId: String)
    suspend fun ping(): Result<Long>
    suspend fun generateChatStreaming(
        prompt: String,
        history: List<ChatTurn>,
        memoryContext: String,
        languageCode: String,
        activeTaskSummary: String?,
        onPartialText: (String) -> Unit
    ): AiResult
}

/**
 * Validates prompts and sanitizes chat history so Gemini NEVER receives
 * duplicate consecutive "user" turns, leading "model" turns, or poisoned error strings.
 */
object RequestValidator {
    const val MAX_PROMPT_LENGTH = 8000
    const val MAX_HISTORY_TURNS = 12

    fun validatePrompt(rawPrompt: String): Result<String> {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter or speak a message first."))
        }
        return Result.success(trimmed.take(MAX_PROMPT_LENGTH))
    }

    /**
     * Normalizes conversation history for Gemini multi-turn chat:
     * 1. Drops blank entries and prior error messages ("AI Error: ...").
     * 2. Drops trailing duplicate matching the current user prompt.
     * 3. Ensures the list starts with a "user" turn.
     * 4. Collapses consecutive same-role turns by joining text cleanly.
     * 5. Ends strictly on a "model" turn so the caller's sendMessage("user") always alternates!
     */
    fun sanitizeHistory(
        rawHistory: List<ChatTurn>,
        currentUserPrompt: String,
        maxTurns: Int = MAX_HISTORY_TURNS
    ): List<ChatTurn> {
        val normalizedPrompt = currentUserPrompt.trim()
        val filtered = rawHistory
            .map { ChatTurn(role = if (it.role.equals("USER", ignoreCase = true)) "USER" else "MODEL", text = it.text.trim()) }
            .filter { turn ->
                turn.text.isNotEmpty() &&
                    !turn.text.startsWith("AI Error:", ignoreCase = true) &&
                    !turn.text.startsWith("Request timed out while contacting Gemini", ignoreCase = true)
            }
            .toMutableList()

        // Strip trailing user turn if it matches the prompt about to be sent (fixes HTTP 400 / double-send)
        while (filtered.isNotEmpty() &&
            filtered.last().role == "USER" &&
            filtered.last().text == normalizedPrompt
        ) {
            filtered.removeAt(filtered.lastIndex)
        }

        // Collapse consecutive same-role turns
        val collapsed = mutableListOf<ChatTurn>()
        for (turn in filtered) {
            val prev = collapsed.lastOrNull()
            if (prev != null && prev.role == turn.role) {
                collapsed[collapsed.lastIndex] = prev.copy(text = "${prev.text}\n${turn.text}")
            } else {
                collapsed.add(turn)
            }
        }

        // Bound history length
        val bounded = collapsed.takeLast(maxTurns).toMutableList()

        // Gemini history MUST start with "user"
        while (bounded.isNotEmpty() && bounded.first().role != "USER") {
            bounded.removeAt(0)
        }

        // Gemini startChat(history) followed by sendMessage(user) MUST end with "model"
        while (bounded.isNotEmpty() && bounded.last().role != "MODEL") {
            bounded.removeAt(bounded.lastIndex)
        }

        return bounded
    }
}

/**
 * Validates and cleans model text outputs, flagging empty or malformed responses honestly.
 */
object ResponseParser {
    fun parseText(raw: String?): Result<String> {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalStateException("Unsupported response format: model returned empty content."))
        }
        return Result.success(cleaned)
    }
}

/**
 * Safely accumulates streaming text deltas while ignoring thought-only null chunks.
 */
class StreamingResponseHandler(private val onPartialText: (String) -> Unit) {
    private val buffer = StringBuilder()

    fun append(delta: String?) {
        if (!delta.isNullOrEmpty()) {
            buffer.append(delta)
            onPartialText(buffer.toString())
        }
    }

    fun finish(): String = buffer.toString().trim()
}

/**
 * Checks device/Firebase/App Check readiness WITHOUT ever reading, storing, or logging secret keys.
 */
class SecureCredentialManager(private val context: Context) {
    fun hasInternetConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isFirebaseInitialized(): Boolean = runCatching {
        FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    fun ensureFirebaseInitialized(): Boolean = ensureFirebaseAppInitialized(context)

    fun hasRecaptchaSiteKeyResource(): Boolean = runCatching {
        val id = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
        id != 0 && context.getString(id).isNotBlank()
    }.getOrDefault(false)
}

/**
 * Maps real runtime/network/SDK exceptions into honest, plain-language user diagnostics
 * and performs bounded exponential backoff retries ONLY on transient failures.
 */
object ErrorRecoveryManager {
    private const val TAG = "ErrorRecoveryManager"

    fun classify(error: Throwable, hasInternet: Boolean = true): ClassifiedAiError {
        if (!hasInternet || error is UnknownHostException) {
            return ClassifiedAiError(
                status = ConnectionStatus.OFFLINE,
                userMessage = "No internet connection. Check Wi-Fi or mobile data and try again.",
                technicalDetail = error.message ?: error::class.java.simpleName,
                isRetryable = false
            )
        }
        if (error is TimeoutCancellationException || error is RequestTimeoutException || error is SocketTimeoutException) {
            return ClassifiedAiError(
                status = ConnectionStatus.TIMEOUT,
                userMessage = "Server unavailable or timed out. Please try again in a moment.",
                technicalDetail = error.message ?: "Request timed out",
                isRetryable = true
            )
        }
        if (error is QuotaExceededException) {
            return ClassifiedAiError(
                status = ConnectionStatus.RATE_LIMITED,
                userMessage = "Request limit reached. Please wait briefly before sending another request.",
                technicalDetail = error.message ?: "HTTP 429 quota exceeded",
                isRetryable = true
            )
        }
        val msg = error.message.orEmpty()
        val lower = msg.lowercase()
        return when {
            "app check" in lower || "403" in lower || "permission_denied" in lower || "unauthenticated" in lower || "401" in lower -> {
                ClassifiedAiError(
                    status = ConnectionStatus.AUTH_FAILED,
                    userMessage = "Authentication failed. Verify Firebase App Check attestation and project setup.",
                    technicalDetail = msg.ifBlank { "HTTP 401/403 authentication error" },
                    isRetryable = false
                )
            }
            "invalid_argument" in lower || "not found" in lower || "404" in lower || "400" in lower || "model" in lower && "unsupported" in lower -> {
                ClassifiedAiError(
                    status = ConnectionStatus.INVALID_CONFIG,
                    userMessage = "Invalid API configuration. Select a supported Gemini model in AI Settings.",
                    technicalDetail = msg.ifBlank { "Invalid request or model ID" },
                    isRetryable = false
                )
            }
            "429" in lower || "quota" in lower || "rate limit" in lower || "resource_exhausted" in lower || "resource exhausted" in lower -> {
                ClassifiedAiError(
                    status = ConnectionStatus.RATE_LIMITED,
                    userMessage = "Request limit reached. Please try again shortly.",
                    technicalDetail = msg.ifBlank { "Rate limit reached" },
                    isRetryable = true
                )
            }
            "503" in lower || "504" in lower || "overloaded" in lower || "high demand" in lower || "unavailable" in lower || error is ServerException || error is IOException -> {
                ClassifiedAiError(
                    status = ConnectionStatus.SERVER_UNAVAILABLE,
                    userMessage = "Server unavailable right now. Please try again shortly.",
                    technicalDetail = msg.ifBlank { error::class.java.simpleName },
                    isRetryable = true
                )
            }
            "empty" in lower || "malformed" in lower || "unsupported response" in lower || "stopped" in lower -> {
                ClassifiedAiError(
                    status = ConnectionStatus.MALFORMED_RESPONSE,
                    userMessage = "Unsupported response format returned by the AI service.",
                    technicalDetail = msg.ifBlank { "Malformed response" },
                    isRetryable = false
                )
            }
            else -> {
                ClassifiedAiError(
                    status = ConnectionStatus.SERVER_UNAVAILABLE,
                    userMessage = msg.ifBlank { "Could not complete AI request. Please try again." },
                    technicalDetail = error::class.java.simpleName + if (msg.isNotBlank()) ": $msg" else "",
                    isRetryable = false
                )
            }
        }
    }

    suspend fun <T> withRetry(
        maxAttempts: Int = 2,
        initialDelayMs: Long = 600L,
        block: suspend (attempt: Int) -> T
    ): T {
        var lastError: Throwable? = null
        var delayMs = initialDelayMs
        for (attempt in 1..maxAttempts) {
            try {
                return block(attempt)
            } catch (ce: CancellationException) {
                if (ce is TimeoutCancellationException && attempt < maxAttempts) {
                    lastError = ce
                    Log.w(TAG, "Attempt $attempt timed out; retrying in ${delayMs}ms")
                    delay(delayMs)
                    delayMs *= 2
                } else {
                    throw ce
                }
            } catch (e: Exception) {
                lastError = e
                val classified = classify(e)
                if (!classified.isRetryable || attempt >= maxAttempts) {
                    throw e
                }
                Log.w(TAG, "Attempt $attempt hit transient error (${classified.status}); retrying in ${delayMs}ms")
                delay(delayMs)
                delayMs *= 2
            }
        }
        throw lastError ?: IllegalStateException("Retry failed without exception.")
    }
}

/**
 * Wraps the active FirebaseAiRepository cleanly under the AIProvider interface.
 */
class GeminiProvider(
    private val repository: FirebaseAiRepository
) : AIProvider {
    override val providerName: String = "Firebase AI Logic • Gemini"
    override val selectedModel: String
        get() = repository.selectedModel

    override fun updateSelectedModel(modelId: String) {
        repository.updateSelectedModel(modelId)
    }

    override suspend fun ping(): Result<Long> = repository.pingLiveModel()

    override suspend fun generateChatStreaming(
        prompt: String,
        history: List<ChatTurn>,
        memoryContext: String,
        languageCode: String,
        activeTaskSummary: String?,
        onPartialText: (String) -> Unit
    ): AiResult = repository.generateChatReplyStreaming(
        prompt = prompt,
        history = history,
        memoryContext = memoryContext,
        languageCode = languageCode,
        activeTaskSummary = activeTaskSummary,
        onPartialText = onPartialText
    )
}

/**
 * Executes a real connectivity ping (never fakes CONNECTED status!).
 */
class ConnectionHealthChecker(
    private val provider: AIProvider,
    private val credentials: SecureCredentialManager
) {
    suspend fun check(): ConnectionDiagnostics {
        val now = System.currentTimeMillis()
        val hasNet = credentials.hasInternetConnection()
        val firebaseReady = credentials.isFirebaseInitialized()
        val hasRecaptcha = credentials.hasRecaptchaSiteKeyResource()
        val model = provider.selectedModel

        if (!hasNet) {
            return ConnectionDiagnostics(
                status = ConnectionStatus.OFFLINE,
                activeModel = model,
                lastCheckedEpochMs = now,
                userMessage = "No internet connection. Connect to Wi-Fi or mobile data and retest.",
                hasInternet = false,
                isFirebaseInitialized = firebaseReady,
                hasRecaptchaConfig = hasRecaptcha,
                lastErrorStatus = ConnectionStatus.OFFLINE
            )
        }
        if (!firebaseReady) {
            return ConnectionDiagnostics(
                status = ConnectionStatus.INVALID_CONFIG,
                activeModel = model,
                lastCheckedEpochMs = now,
                userMessage = "Invalid API configuration: FirebaseApp is not initialized.",
                technicalDetail = "Ensure google-services.json matches applicationId.",
                hasInternet = true,
                isFirebaseInitialized = false,
                hasRecaptchaConfig = hasRecaptcha,
                lastErrorStatus = ConnectionStatus.INVALID_CONFIG
            )
        }

        val pingResult = provider.ping()
        return pingResult.fold(
            onSuccess = { latencyMs ->
                ConnectionDiagnostics(
                    status = ConnectionStatus.CONNECTED,
                    activeModel = model,
                    lastCheckedEpochMs = System.currentTimeMillis(),
                    latencyMs = latencyMs,
                    userMessage = "Connected to Gemini ($model) in ${latencyMs} ms.",
                    hasInternet = true,
                    isFirebaseInitialized = true,
                    hasRecaptchaConfig = hasRecaptcha,
                    lastErrorStatus = null
                )
            },
            onFailure = { err ->
                val classified = ErrorRecoveryManager.classify(err, hasInternet = credentials.hasInternetConnection())
                ConnectionDiagnostics(
                    status = classified.status,
                    activeModel = model,
                    lastCheckedEpochMs = System.currentTimeMillis(),
                    userMessage = classified.userMessage,
                    technicalDetail = classified.technicalDetail,
                    hasInternet = hasNet,
                    isFirebaseInitialized = firebaseReady,
                    hasRecaptchaConfig = hasRecaptcha,
                    lastErrorStatus = classified.status
                )
            }
        )
    }
}

/**
 * Central state manager exposing live, truthful AI connector diagnostics to Home, Chat, and Settings.
 */
class AIConnectorManager(
    val provider: AIProvider,
    private val credentials: SecureCredentialManager,
    private val healthChecker: ConnectionHealthChecker
) {
    private val _diagnostics = MutableStateFlow(
        ConnectionDiagnostics(
            status = ConnectionStatus.UNKNOWN,
            activeModel = provider.selectedModel,
            hasInternet = credentials.hasInternetConnection(),
            isFirebaseInitialized = credentials.isFirebaseInitialized(),
            hasRecaptchaConfig = credentials.hasRecaptchaSiteKeyResource(),
            userMessage = "Tap Test Connection to verify live Gemini connectivity."
        )
    )
    val diagnostics: StateFlow<ConnectionDiagnostics> = _diagnostics.asStateFlow()

    suspend fun testConnection(): ConnectionDiagnostics {
        _diagnostics.update {
            it.copy(
                status = ConnectionStatus.CHECKING,
                activeModel = provider.selectedModel,
                userMessage = "Checking connection to ${provider.selectedModel}..."
            )
        }
        val result = healthChecker.check()
        _diagnostics.value = result
        return result
    }

    fun recordSuccess(modelUsed: String, latencyMs: Long? = null) {
        _diagnostics.update {
            it.copy(
                status = ConnectionStatus.CONNECTED,
                activeModel = modelUsed,
                latencyMs = latencyMs ?: it.latencyMs,
                lastCheckedEpochMs = System.currentTimeMillis(),
                userMessage = "Connected to Gemini ($modelUsed).",
                technicalDetail = null,
                hasInternet = true,
                isFirebaseInitialized = true,
                lastErrorStatus = null
            )
        }
    }

    fun recordFailure(error: ClassifiedAiError) {
        _diagnostics.update {
            it.copy(
                status = error.status,
                activeModel = provider.selectedModel,
                lastCheckedEpochMs = System.currentTimeMillis(),
                userMessage = error.userMessage,
                technicalDetail = error.technicalDetail,
                hasInternet = credentials.hasInternetConnection(),
                isFirebaseInitialized = credentials.isFirebaseInitialized(),
                lastErrorStatus = error.status
            )
        }
    }
}

package com.example

import com.example.ai.ChatTurn
import com.example.ai.ConnectionStatus
import com.example.ai.ErrorRecoveryManager
import com.example.ai.RequestValidator
import com.example.ai.ResponseParser
import com.example.ai.StreamingResponseHandler
import com.example.ai.SupportedGeminiModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AiConnectorTests {

    @Test
    fun sanitizeHistory_stripsDuplicateTrailingPromptAndPoisonedErrors() {
        val raw = listOf(
            ChatTurn("MODEL", "Stale leading model greeting"),
            ChatTurn("USER", "Hello JARVIS"),
            ChatTurn("USER", "What is the weather?"),
            ChatTurn("MODEL", "AI Error: HTTP 403 App Check failed"),
            ChatTurn("MODEL", "It is 28C and sunny."),
            ChatTurn("USER", "Open YouTube")
        )
        val sanitized = RequestValidator.sanitizeHistory(raw, currentUserPrompt = "Open YouTube")
        assertEquals(2, sanitized.size)
        assertEquals("USER", sanitized[0].role)
        assertTrue(sanitized[0].text.contains("Hello JARVIS"))
        assertTrue(sanitized[0].text.contains("What is the weather?"))
        assertEquals("MODEL", sanitized[1].role)
        assertEquals("It is 28C and sunny.", sanitized[1].text)
    }

    @Test
    fun sanitizeHistory_alwaysAlternatesAndEndsOnModel() {
        val raw = listOf(
            ChatTurn("USER", "First"),
            ChatTurn("MODEL", "Reply 1"),
            ChatTurn("USER", "Second"),
            ChatTurn("MODEL", "Reply 2"),
            ChatTurn("USER", "Unanswered question")
        )
        val sanitized = RequestValidator.sanitizeHistory(raw, currentUserPrompt = "Follow up")
        assertEquals(4, sanitized.size)
        assertEquals("USER", sanitized.first().role)
        assertEquals("MODEL", sanitized.last().role)
        for (i in 0 until sanitized.lastIndex) {
            assertTrue("Turns must strictly alternate", sanitized[i].role != sanitized[i + 1].role)
        }
    }

    @Test
    fun validatePrompt_rejectsBlankAndBoundsExcessiveLength() {
        assertTrue(RequestValidator.validatePrompt("   ").isFailure)
        val ok = RequestValidator.validatePrompt("  Explain quantum computing  ")
        assertTrue(ok.isSuccess)
        assertEquals("Explain quantum computing", ok.getOrThrow())

        val huge = "x".repeat(RequestValidator.MAX_PROMPT_LENGTH + 500)
        assertEquals(RequestValidator.MAX_PROMPT_LENGTH, RequestValidator.validatePrompt(huge).getOrThrow().length)
    }

    @Test
    fun responseParser_rejectsBlankContent() {
        assertTrue(ResponseParser.parseText(null).isFailure)
        assertTrue(ResponseParser.parseText("   ").isFailure)
        assertEquals("Hello", ResponseParser.parseText("  Hello  ").getOrThrow())
    }

    @Test
    fun streamingResponseHandler_ignoresNullAndEmptyDeltas() {
        val emitted = mutableListOf<String>()
        val handler = StreamingResponseHandler { emitted.add(it) }
        handler.append(null)
        handler.append("")
        handler.append("Hello ")
        handler.append("world")
        assertEquals(listOf("Hello ", "Hello world"), emitted)
        assertEquals("Hello world", handler.finish())
    }

    @Test
    fun supportedGeminiModels_rejectsUnsupportedArgonModelId() {
        val normalized = SupportedGeminiModels.normalizeModelId("gemini-4-argon")
        assertTrue(normalized != "gemini-4-argon")
        assertTrue(SupportedGeminiModels.catalog.any { it.id == normalized })
    }

    @Test
    fun errorRecoveryManager_classifiesAllMajorFailureModesHonestly() {
        val offline = ErrorRecoveryManager.classify(UnknownHostException("no host"), hasInternet = false)
        assertEquals(ConnectionStatus.OFFLINE, offline.status)
        assertFalse(offline.isRetryable)

        val auth = ErrorRecoveryManager.classify(RuntimeException("HTTP 403 App Check token rejected"))
        assertEquals(ConnectionStatus.AUTH_FAILED, auth.status)
        assertFalse(auth.isRetryable)

        val invalidCfg = ErrorRecoveryManager.classify(RuntimeException("HTTP 400 INVALID_ARGUMENT: bad model"))
        assertEquals(ConnectionStatus.INVALID_CONFIG, invalidCfg.status)
        assertFalse(invalidCfg.isRetryable)

        val rate = ErrorRecoveryManager.classify(RuntimeException("HTTP 429 RESOURCE_EXHAUSTED quota"))
        assertEquals(ConnectionStatus.RATE_LIMITED, rate.status)
        assertTrue(rate.isRetryable)

        val server = ErrorRecoveryManager.classify(IOException("503 service unavailable"))
        assertEquals(ConnectionStatus.SERVER_UNAVAILABLE, server.status)
        assertTrue(server.isRetryable)

        val timeout = ErrorRecoveryManager.classify(SocketTimeoutException("read timed out"))
        assertEquals(ConnectionStatus.TIMEOUT, timeout.status)
        assertTrue(timeout.isRetryable)

        val malformed = ErrorRecoveryManager.classify(IllegalStateException("Unsupported response format: empty"))
        assertEquals(ConnectionStatus.MALFORMED_RESPONSE, malformed.status)
        assertFalse(malformed.isRetryable)
    }
}

package com.example

import com.example.voice.elevenlabs.ElevenLabsCatalog
import com.example.voice.elevenlabs.ElevenLabsConfig
import com.example.voice.elevenlabs.VoiceFallbackManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ElevenLabsTests {

    @Test
    fun configValidationEnforcesSafeParameterRanges() {
        assertTrue(ElevenLabsCatalog.isConfigValid(ElevenLabsConfig()))
        assertFalse(ElevenLabsCatalog.isConfigValid(ElevenLabsConfig(voiceId = "")))
        assertFalse(ElevenLabsCatalog.isConfigValid(ElevenLabsConfig(stability = 1.8f)))
        assertFalse(ElevenLabsCatalog.isConfigValid(ElevenLabsConfig(speed = 0.1f)))
    }

    @Test
    fun secretRedactorMasksApiKeyFromErrorMessages() {
        val fakeKey = "xi_secret_token_987654"
        val raw = "Failed calling endpoint with key $fakeKey returned HTTP 401"
        val redacted = ElevenLabsCatalog.redactSecret(raw, fakeKey)
        assertFalse(redacted.contains(fakeKey))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun fallbackManagerFallsBackSafelyWhenUnconfiguredOrOnError() {
        val manager = VoiceFallbackManager()
        val enabled = ElevenLabsConfig(enabled = true, fallbackToOfflineVoice = true)
        val noFallback = ElevenLabsConfig(enabled = true, fallbackToOfflineVoice = false)

        assertTrue(manager.shouldFallback(enabled, hasApiKey = false, elevenLabsError = null))
        assertTrue(manager.shouldFallback(enabled, hasApiKey = true, elevenLabsError = IllegalStateException("429")))
        assertFalse(manager.shouldFallback(enabled, hasApiKey = true, elevenLabsError = null))
        assertFalse(manager.shouldFallback(noFallback, hasApiKey = false, elevenLabsError = IllegalStateException("err")))
    }
}

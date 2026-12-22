package com.example.voice.elevenlabs

data class ElevenLabsConfig(
    val enabled: Boolean = false,
    val voiceId: String = "JBFqnCBsd6RMkjVDRZzb",
    val modelId: String = "eleven_multilingual_v2",
    val stability: Float = 0.50f,
    val similarityBoost: Float = 0.75f,
    val speed: Float = 1.0f,
    val outputFormat: String = "mp3_44100_128",
    val streamingEnabled: Boolean = true,
    val fallbackToOfflineVoice: Boolean = true
)

data class ElevenLabsVoiceProfile(
    val voiceId: String,
    val name: String,
    val category: String = "premade",
    val description: String = ""
)

enum class ElevenLabsConnectionState {
    UNCONFIGURED,
    TESTING,
    CONNECTED,
    AUTH_FAILED,
    QUOTA_EXCEEDED,
    ERROR
}

data class ElevenLabsDiagnostics(
    val state: ElevenLabsConnectionState = ElevenLabsConnectionState.UNCONFIGURED,
    val hasApiKey: Boolean = false,
    val statusMessage: String = "Not configured. Enter your ElevenLabs API key to enable neural cloud voice.",
    val characterCount: Long = 0L,
    val characterLimit: Long = 0L,
    val tier: String = "",
    val lastCheckedMs: Long = 0L
) {
    fun summaryText(): String = buildString {
        append("Status: ${state.name}")
        if (tier.isNotBlank()) append(" • Tier: $tier")
        if (characterLimit > 0L) append(" • Quota: $characterCount / $characterLimit chars")
        append(" • $statusMessage")
    }
}

object ElevenLabsCatalog {
    val supportedModels = listOf(
        "eleven_multilingual_v2",
        "eleven_flash_v2_5",
        "eleven_turbo_v2_5"
    )
    val supportedFormats = listOf(
        "mp3_44100_128",
        "mp3_22050_32",
        "pcm_24000"
    )

    fun redactSecret(raw: String, apiKey: String): String {
        if (apiKey.isBlank()) return raw
        return raw.replace(apiKey, "[REDACTED]")
    }

    fun isConfigValid(config: ElevenLabsConfig): Boolean =
        config.voiceId.isNotBlank() &&
            config.modelId.isNotBlank() &&
            config.stability in 0f..1f &&
            config.similarityBoost in 0f..1f &&
            config.speed in 0.5f..1.5f
}

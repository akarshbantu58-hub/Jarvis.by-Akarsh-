package com.example.ai

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val description: String
)

enum class SmartAiToolType {
    STUDY,
    WRITING,
    TRANSLATOR
}

data class ChatTurn(
    val role: String,
    val text: String
)

data class AiResult(
    val text: String,
    val isSampleResponse: Boolean,
    val modelUsed: String,
    val notice: String? = null
)

object SupportedGeminiModels {
    val catalog = listOf(
        GeminiModelOption(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            description = "Default efficiency model for chat, reasoning, multimodal, and task planning."
        ),
        GeminiModelOption(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            description = "Ultra-fast low-latency model ideal for 4GB RAM tablets and quick replies."
        ),
        GeminiModelOption(
            id = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            description = "Balanced general intelligence and multimodal understanding."
        )
    )

    fun normalizeModelId(requested: String): String {
        val trimmed = requested.trim()
        return if (catalog.any { it.id == trimmed }) trimmed else "gemini-4-hydrogen"
    }
}

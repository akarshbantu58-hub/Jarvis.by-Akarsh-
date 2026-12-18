package com.example.ai

interface AiRepository {
    val isFirebaseConnected: Boolean
    val connectionStatusLabel: String
    val selectedModel: String

    fun updateSelectedModel(modelId: String)

    suspend fun generateChatReply(
        prompt: String,
        history: List<ChatTurn>,
        memoryContext: String,
        languageCode: String,
        activeTaskSummary: String?
    ): AiResult

    suspend fun analyzeScreen(
        screenSummary: String,
        userQuestion: String,
        hasVisualCapture: Boolean
    ): AiResult

    suspend fun runSmartTool(
        toolType: SmartAiToolType,
        input: String,
        targetLanguage: String? = null
    ): AiResult
}

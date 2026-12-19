package com.example.agent

import com.example.ai.AiRepository
import com.example.ai.SmartAiToolType
import com.example.notifications.CapturedNotificationItem
import com.example.notifications.JarvisNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Permitted AI communication assistant that reads only opted-in notifications
 * (skipping OTP/banking) and accessible screen text to summarize conversations
 * and prepare multi-tone reply drafts. Never sends messages automatically.
 */
class CommunicationAssistant(
    private val aiRepository: AiRepository,
    private val screenReader: ScreenReader
) {
    private val _drafts = MutableStateFlow<List<CommunicationDraft>>(emptyList())
    val drafts: StateFlow<List<CommunicationDraft>> = _drafts.asStateFlow()

    private val _lastSummary = MutableStateFlow<String?>(null)
    val lastSummary: StateFlow<String?> = _lastSummary.asStateFlow()

    fun getPermittedNotifications(packageFilter: String? = null): List<CapturedNotificationItem> {
        val all = JarvisNotificationListenerService.recentNotifications.value
        return if (packageFilter.isNullOrBlank()) all
        else all.filter { it.packageName.equals(packageFilter, ignoreCase = true) }
    }

    suspend fun summarizeIncoming(packageFilter: String? = null): String {
        val notifications = getPermittedNotifications(packageFilter)
        val screenText = screenReader.readCurrentScreen().takeIf {
            it.isServiceActive && !it.isProtected
        }?.visibleTextSummary.orEmpty()

        if (notifications.isEmpty() && screenText.isBlank()) {
            val msg = "No permitted notifications or readable messages found. Enable Notification Access or open a conversation first."
            _lastSummary.value = msg
            return msg
        }

        val combined = buildString {
            if (notifications.isNotEmpty()) {
                appendLine("Recent permitted notifications:")
                notifications.take(12).forEach { n ->
                    val flag = if (n.isQuestion) " [Question]" else ""
                    appendLine("- ${n.appLabel} | ${n.title}: ${n.preview}$flag")
                }
            }
            if (screenText.isNotBlank()) {
                appendLine()
                appendLine("Current visible screen snippet:")
                appendLine(screenText.take(800))
            }
        }

        val result = aiRepository.runSmartTool(
            toolType = SmartAiToolType.STUDY,
            input = "Organize by importance, highlight questions needing replies, and keep concise:\n$combined"
        )
        val summary = result.text.ifBlank {
            "Found ${notifications.size} notification(s) (${notifications.count { it.isQuestion }} question(s))."
        }
        _lastSummary.value = summary
        return summary
    }

    suspend fun draftReplies(
        tone: ReplyTone = ReplyTone.CONCISE,
        packageFilter: String? = null,
        userGuidance: String = ""
    ): List<CommunicationDraft> {
        val notifications = getPermittedNotifications(packageFilter)
        val actionable = notifications.filter { it.isQuestion || it.categoryHint == "Messages" || it.categoryHint == "Email" }
            .ifEmpty { notifications }
            .take(5)

        if (actionable.isEmpty()) {
            val fallbackText = buildFallbackDraftText(tone, userGuidance)
            val screenApp = screenReader.readCurrentScreen().appTitleHint.ifBlank { "Active App" }
            val draft = CommunicationDraft(
                sourceApp = screenApp,
                sender = "Conversation",
                summary = "Prepared from current guidance (no notification buffer items).",
                needsReply = true,
                tone = tone,
                suggestedReply = fallbackText
            )
            _drafts.value = listOf(draft)
            return _drafts.value
        }

        val generated = actionable.map { item ->
            val prompt = buildString {
                append("Draft one short ${tone.label.lowercase()} reply (max 2 sentences, no quotes, ready to review before sending) ")
                append("to ${item.title} on ${item.appLabel} regarding: \"${item.preview}\".")
                if (userGuidance.isNotBlank()) append(" User preference: $userGuidance.")
            }
            val aiRes = aiRepository.runSmartTool(
                toolType = SmartAiToolType.WRITING,
                input = prompt
            )
            val replyText = aiRes.text.takeUnless { it.startsWith("AI Error:") }?.trim()
                ?: buildFallbackDraftText(tone, item.preview)

            CommunicationDraft(
                sourceApp = item.appLabel,
                sender = item.title.ifBlank { item.appLabel },
                summary = item.preview,
                needsReply = item.isQuestion || item.categoryHint == "Messages",
                tone = tone,
                suggestedReply = replyText
            )
        }
        _drafts.value = generated
        return generated
    }

    fun clearDrafts() {
        _drafts.value = emptyList()
        _lastSummary.value = null
    }

    private fun buildFallbackDraftText(tone: ReplyTone, context: String): String {
        val topic = if (context.isNotBlank()) " regarding your note" else ""
        return when (tone) {
            ReplyTone.FRIENDLY -> "Thanks for reaching out$topic! I'll follow up with you shortly."
            ReplyTone.PROFESSIONAL -> "Thank you for your message$topic. I will review this and get back to you soon."
            ReplyTone.CONCISE -> "Got it$topic—will follow up shortly."
            ReplyTone.CASUAL -> "Hey, saw this$topic! I'll get back to you in a bit."
        }
    }
}

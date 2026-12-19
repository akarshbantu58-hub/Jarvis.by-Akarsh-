package com.example.agent

import com.example.accessibility.AccessibilityController
import com.example.accessibility.ScreenSnapshot
import com.example.accessibility.UiNodeSnapshot

data class StructuredScreenState(
    val packageName: String,
    val appTitleHint: String,
    val isServiceActive: Boolean,
    val isProtected: Boolean,
    val protectionReason: String?,
    val isLoading: Boolean,
    val hasError: Boolean,
    val errorSnippet: String?,
    val buttons: List<UiNodeSnapshot>,
    val textFields: List<UiNodeSnapshot>,
    val menus: List<UiNodeSnapshot>,
    val scrollableCount: Int,
    val visibleTextSummary: String,
    val signatureHash: Int,
    val timestamp: Long
) {
    fun hasChangedFrom(previous: StructuredScreenState?): Boolean {
        if (previous == null) return true
        return packageName != previous.packageName || signatureHash != previous.signatureHash
    }
}

/**
 * Structured screen intelligence layer powered by Android AccessibilityService.
 * Identifies app identity, interactive controls, text inputs, menus, loading indicators,
 * and visible error states without bypassing protected security screens.
 */
class ScreenReader(
    private val accessibilityController: AccessibilityController
) {
    private val loadingKeywords = listOf("loading", "please wait", "fetching", "syncing", "connecting")
    private val errorKeywords = listOf("something went wrong", "no internet", "try again", "failed to load", "error occurred", "couldn't load")

    @Volatile
    private var lastState: StructuredScreenState? = null

    fun readCurrentScreen(): StructuredScreenState {
        if (!accessibilityController.isServiceActive()) {
            return StructuredScreenState(
                packageName = "",
                appTitleHint = "Accessibility Off",
                isServiceActive = false,
                isProtected = false,
                protectionReason = null,
                isLoading = false,
                hasError = false,
                errorSnippet = null,
                buttons = emptyList(),
                textFields = emptyList(),
                menus = emptyList(),
                scrollableCount = 0,
                visibleTextSummary = "Accessibility Service is disabled.",
                signatureHash = 0,
                timestamp = System.currentTimeMillis()
            )
        }

        val snapshot = accessibilityController.inspectScreen()
        val parsed = snapshot?.let { parseSnapshot(it) } ?: StructuredScreenState(
            packageName = "",
            appTitleHint = "Unknown Screen",
            isServiceActive = true,
            isProtected = false,
            protectionReason = null,
            isLoading = false,
            hasError = false,
            errorSnippet = null,
            buttons = emptyList(),
            textFields = emptyList(),
            menus = emptyList(),
            scrollableCount = 0,
            visibleTextSummary = "No accessible window available right now.",
            signatureHash = 1,
            timestamp = System.currentTimeMillis()
        )
        lastState = parsed
        return parsed
    }

    fun getLastState(): StructuredScreenState? = lastState

    private fun parseSnapshot(snapshot: ScreenSnapshot): StructuredScreenState {
        val nodes = snapshot.nodes
        val buttons = nodes.filter {
            it.isClickable && !it.isEditable && (
                it.className.contains("Button", ignoreCase = true) ||
                    it.className.contains("ImageButton", ignoreCase = true) ||
                    it.displayLabel.isNotBlank()
                )
        }
        val textFields = nodes.filter { it.isEditable && !it.isPassword }
        val menus = nodes.filter {
            val id = it.viewId.orEmpty().lowercase()
            val desc = it.contentDescription.orEmpty().lowercase()
            id.contains("menu") || id.contains("more") || desc.contains("menu") || desc.contains("more options")
        }
        val scrollableCount = nodes.count { it.isScrollable }
        val summary = snapshot.summarizeVisibleText(1800)
        val lower = summary.lowercase()
        val isLoading = loadingKeywords.any { it in lower }
        val matchedError = errorKeywords.firstOrNull { it in lower }
        val signature = (snapshot.packageName + "|" + summary.take(400) + "|" + nodes.size).hashCode()

        return StructuredScreenState(
            packageName = snapshot.packageName,
            appTitleHint = snapshot.packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() },
            isServiceActive = true,
            isProtected = snapshot.hasProtectedContent,
            protectionReason = snapshot.protectionReason,
            isLoading = isLoading,
            hasError = matchedError != null,
            errorSnippet = matchedError,
            buttons = buttons,
            textFields = textFields,
            menus = menus,
            scrollableCount = scrollableCount,
            visibleTextSummary = summary,
            signatureHash = signature,
            timestamp = snapshot.timestamp
        )
    }
}

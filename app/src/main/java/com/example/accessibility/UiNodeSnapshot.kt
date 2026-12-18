package com.example.accessibility

import android.graphics.Rect

data class UiNodeSnapshot(
    val id: Int,
    val packageName: String,
    val className: String,
    val viewId: String?,
    val text: String?,
    val contentDescription: String?,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isPassword: Boolean,
    val bounds: Rect
) {
    val displayLabel: String
        get() = listOfNotNull(text?.takeIf { it.isNotBlank() }, contentDescription?.takeIf { it.isNotBlank() })
            .firstOrNull()
            .orEmpty()
}

data class ScreenSnapshot(
    val packageName: String,
    val nodes: List<UiNodeSnapshot>,
    val hasProtectedContent: Boolean,
    val protectionReason: String?,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun summarizeVisibleText(maxChars: Int = 1200): String {
        if (hasProtectedContent) {
            return "Protected screen detected ($protectionReason). JARVIS will not read or interact with sensitive fields."
        }
        return nodes
            .mapNotNull { it.displayLabel.takeIf { s -> s.isNotBlank() } }
            .distinct()
            .joinToString(" | ")
            .take(maxChars)
    }
}

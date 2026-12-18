package com.example.automation

data class AppIntegrationSpec(
    val id: String,
    val displayName: String,
    val packageName: String,
    val supportedActions: List<String>,
    val requiresAccessibilityForNavigation: Boolean = true
)

class ActionRegistry {
    private val integrations = linkedMapOf(
        "whatsapp" to AppIntegrationSpec(
            id = "whatsapp",
            displayName = "WhatsApp",
            packageName = "com.whatsapp",
            supportedActions = listOf("Open app", "Search contact", "Disambiguate duplicate names", "Prepare message", "Confirm & Send")
        ),
        "instagram" to AppIntegrationSpec(
            id = "instagram",
            displayName = "Instagram",
            packageName = "com.instagram.android",
            supportedActions = listOf("Open app", "Search @username", "Open public profile", "Open first reel", "Prepare like/follow/comment with approval")
        ),
        "youtube" to AppIntegrationSpec(
            id = "youtube",
            displayName = "YouTube",
            packageName = "com.google.android.youtube",
            supportedActions = listOf("Open app", "Search videos", "Scroll & inspect results")
        ),
        "chrome" to AppIntegrationSpec(
            id = "chrome",
            displayName = "Browser / Chrome",
            packageName = "com.android.chrome",
            supportedActions = listOf("Open browser", "Web search", "Read page content")
        ),
        "gmail" to AppIntegrationSpec(
            id = "gmail",
            displayName = "Gmail",
            packageName = "com.google.android.gm",
            supportedActions = listOf("Open Gmail", "Compose draft", "Read inbox titles")
        ),
        "maps" to AppIntegrationSpec(
            id = "maps",
            displayName = "Google Maps",
            packageName = "com.google.android.apps.maps",
            supportedActions = listOf("Open Maps", "Search places")
        ),
        "calendar" to AppIntegrationSpec(
            id = "calendar",
            displayName = "Calendar",
            packageName = "com.google.android.calendar",
            supportedActions = listOf("Open Calendar", "Inspect schedule")
        ),
        "phone" to AppIntegrationSpec(
            id = "phone",
            displayName = "Phone",
            packageName = "com.google.android.dialer",
            supportedActions = listOf("Open Phone dialer")
        ),
        "notes" to AppIntegrationSpec(
            id = "notes",
            displayName = "JARVIS Notes",
            packageName = "local.notes",
            supportedActions = listOf("Create note", "Search notes"),
            requiresAccessibilityForNavigation = false
        )
    )

    fun allIntegrations(): List<AppIntegrationSpec> = integrations.values.toList()

    fun findByKeyword(text: String): AppIntegrationSpec? {
        val lower = text.lowercase()
        return when {
            lower.contains("whatsapp") -> integrations["whatsapp"]
            lower.contains("instagram") || lower.contains("insta") -> integrations["instagram"]
            lower.contains("youtube") -> integrations["youtube"]
            lower.contains("chrome") || lower.contains("browser") || lower.contains("google search") -> integrations["chrome"]
            lower.contains("gmail") || lower.contains("email") -> integrations["gmail"]
            lower.contains("maps") -> integrations["maps"]
            lower.contains("calendar") -> integrations["calendar"]
            lower.contains("phone") || lower.contains("dialer") -> integrations["phone"]
            else -> null
        }
    }
}

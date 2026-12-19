package com.example.integrations

enum class AppCategory(val displayName: String) {
    COMMUNICATION("Communication"),
    SOCIAL_MEDIA("Social Media"),
    PRODUCTIVITY("Productivity"),
    BROWSERS_SEARCH("Browsers & Search"),
    CREATIVE("Creative"),
    MUSIC_VIDEO("Music & Video"),
    SHOPPING("Shopping"),
    TRAVEL_TRANSPORT("Travel & Transport"),
    FINANCE("Finance"),
    LEARNING("Learning"),
    SYSTEM_UTILITIES("System & Utilities")
}

enum class IntegrationMethod(val label: String) {
    OFFICIAL_API("Official API / OAuth"),
    ANDROID_INTENT("Android Intents"),
    ACCESSIBILITY("Accessibility Automation"),
    APP_EXTENSION("App Adapter Extension"),
    NOTIFICATION("Notification Integration")
}

enum class IntegrationStatus(val label: String) {
    AVAILABLE("Available"),
    CONNECTED("Connected"),
    LIMITED("Limited"),
    NOT_SUPPORTED("Not Supported"),
    ERROR("Error")
}

data class AppCapabilityProfile(
    val id: String,
    val appName: String,
    val packageName: String,
    val category: AppCategory,
    val primaryMethod: IntegrationMethod,
    val supportedMethods: List<IntegrationMethod>,
    val availableActions: List<String>,
    val requiredPermissions: List<String>,
    val apiAvailable: Boolean,
    val accessibilitySupported: Boolean,
    val knownLimitations: String,
    val requiresApprovalForExternal: Boolean = false,
    val isFinanceRestricted: Boolean = false,
    val adapterVersion: String = "1.0.0"
)

data class AppIntegrationState(
    val profile: AppCapabilityProfile,
    val isInstalled: Boolean,
    val status: IntegrationStatus,
    val isConnected: Boolean,
    val missingPermissions: List<String>,
    val healthSummary: String,
    val lastCheckedAt: Long
)

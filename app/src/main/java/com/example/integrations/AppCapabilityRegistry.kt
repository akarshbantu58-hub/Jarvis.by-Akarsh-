package com.example.integrations

/**
 * Resolves the best real integration method and capability report for any app.
 */
class AppCapabilityRegistry {
    fun getAllCapabilities(): List<AppCapabilityProfile> = UniversalAppRegistry.catalog

    fun getByCategory(category: AppCategory): List<AppCapabilityProfile> =
        UniversalAppRegistry.catalog.filter { it.category == category }

    fun getBestMethod(profile: AppCapabilityProfile, hasAccessibility: Boolean, hasNotifications: Boolean): IntegrationMethod {
        if (profile.isFinanceRestricted) return IntegrationMethod.ANDROID_INTENT
        if (profile.primaryMethod == IntegrationMethod.OFFICIAL_API && profile.apiAvailable) {
            return IntegrationMethod.OFFICIAL_API
        }
        if (profile.primaryMethod == IntegrationMethod.ACCESSIBILITY && hasAccessibility) {
            return IntegrationMethod.ACCESSIBILITY
        }
        if (profile.supportedMethods.contains(IntegrationMethod.NOTIFICATION) && hasNotifications) {
            return IntegrationMethod.NOTIFICATION
        }
        if (profile.supportedMethods.contains(IntegrationMethod.APP_EXTENSION)) {
            return IntegrationMethod.APP_EXTENSION
        }
        return IntegrationMethod.ANDROID_INTENT
    }
}

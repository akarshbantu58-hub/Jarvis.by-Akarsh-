package com.example.integrations

import com.example.agent.ScreenReader
import com.example.agent.StructuredScreenState

data class AppAwareScreenContext(
    val screenState: StructuredScreenState,
    val matchedApp: AppCapabilityProfile?
)

/**
 * Combines Accessibility screen state with the matched capability profile
 * from UniversalAppRegistry so the agent respects app-specific security policies.
 */
class AppScreenUnderstanding(
    private val screenReader: ScreenReader
) {
    fun inspectWithAppProfile(): AppAwareScreenContext {
        val state = screenReader.readCurrentScreen()
        val profile = if (state.packageName.isNotBlank()) {
            UniversalAppRegistry.findByPackage(state.packageName)
        } else null
        return AppAwareScreenContext(state, profile)
    }
}

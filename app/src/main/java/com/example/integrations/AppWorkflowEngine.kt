package com.example.integrations

import com.example.agent.AgentStep
import com.example.agent.AgentStepKind

/**
 * Builds modular multi-step workflow steps validated against each app's
 * real capability profile and security restrictions.
 */
class AppWorkflowEngine {
    fun buildWorkflowForApp(
        profile: AppCapabilityProfile,
        instruction: String
    ): List<AgentStep> {
        if (profile.isFinanceRestricted) {
            return listOf(
                AgentStep(0, "Open ${profile.appName} (read/automation restricted)", AgentStepKind.LAUNCH_APP, target = profile.packageName),
                AgentStep(1, "Security pause: handle transaction manually", AgentStepKind.VERIFY_RESULT, target = profile.appName)
            )
        }

        val lower = instruction.lowercase()
        val steps = mutableListOf<AgentStep>()
        var idx = 0

        if (lower.contains("organise") || lower.contains("organize") || lower.contains("summarise") || lower.contains("summarize")) {
            steps.add(AgentStep(idx++, "Read permitted notifications", AgentStepKind.READ_NOTIFICATIONS, target = profile.packageName))
            steps.add(AgentStep(idx++, "Summarize important updates with Gemini", AgentStepKind.AI_SUMMARIZE, inputText = instruction))
        }
        if (lower.contains("reply") || lower.contains("message") || lower.contains("prepare")) {
            steps.add(AgentStep(idx++, "Draft reply suggestions with Gemini", AgentStepKind.AI_DRAFT_REPLY, target = profile.appName, inputText = instruction))
            steps.add(AgentStep(idx++, "Await user approval before preparing draft", AgentStepKind.REQUIRE_APPROVAL, target = profile.appName, inputText = instruction))
        }
        if (steps.isEmpty()) {
            steps.add(AgentStep(idx++, "Open ${profile.appName}", AgentStepKind.LAUNCH_APP, target = profile.packageName))
            if (lower.contains("search") || lower.contains("find")) {
                val query = instruction.replace(Regex("(?i).*?(search(\\s+for)?|find)\\s+"), "").trim()
                if (query.isNotEmpty() && profile.accessibilitySupported) {
                    steps.add(AgentStep(idx++, "Wait for ${profile.appName} to settle", AgentStepKind.WAIT_FOR_LOAD))
                    steps.add(AgentStep(idx++, "Search for \"$query\"", AgentStepKind.IN_APP_SEARCH, target = query))
                }
            }
            if (profile.accessibilitySupported) {
                steps.add(AgentStep(idx++, "Verify visible screen state", AgentStepKind.INSPECT_SCREEN))
            }
        }
        steps.add(AgentStep(idx, "Verify outcome & save feedback report", AgentStepKind.VERIFY_RESULT, target = profile.appName))
        return steps
    }
}

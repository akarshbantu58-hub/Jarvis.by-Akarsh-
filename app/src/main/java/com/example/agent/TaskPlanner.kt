package com.example.agent

import com.example.ai.AiRepository
import com.example.ai.SmartAiToolType
import com.example.integrations.AppWorkflowEngine
import com.example.integrations.IntegrationMethod
import com.example.integrations.UniversalActionEngine
import com.example.integrations.UniversalAppRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * Breaks natural-language instructions into persistent, structured multi-step AgentTasks
 * backed by UniversalAppRegistry capabilities, security boundaries, and optional Gemini planning.
 */
class TaskPlanner(
    private val workflowEngine: AppWorkflowEngine,
    private val actionEngine: UniversalActionEngine,
    private val aiRepository: AiRepository,
    private val taskMemory: TaskMemory
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun createTaskPlan(
        instruction: String,
        useAiRefinement: Boolean = false
    ): AgentTask {
        val now = System.currentTimeMillis()
        val lower = instruction.lowercase()
        val matchedApp = UniversalAppRegistry.searchByNameOrAlias(instruction)
            ?: when {
                lower.contains("message") || lower.contains("chat") -> UniversalAppRegistry.findById("google_messages")
                lower.contains("email") || lower.contains("inbox") -> UniversalAppRegistry.findById("gmail")
                lower.contains("compare") || lower.contains("research") || lower.contains("search") ->
                    UniversalAppRegistry.findById("chrome")
                else -> null
            }

        val targetAppName = matchedApp?.appName ?: "JARVIS Agent"
        val targetPackage = matchedApp?.packageName ?: "com.example"
        val integrationMethod = matchedApp?.primaryMethod?.label ?: IntegrationMethod.APP_EXTENSION.label
        val requiredPermissions = matchedApp?.requiredPermissions ?: emptyList()

        val baseSteps = when {
            matchedApp?.isFinanceRestricted == true -> workflowEngine.buildWorkflowForApp(matchedApp, instruction)
            lower.contains("research") || lower.contains("compare") -> buildResearchPlan(instruction, matchedApp?.packageName)
            lower.contains("organise") || lower.contains("organize") || lower.contains("summarise") ||
                lower.contains("summarize") || lower.contains("reply") || lower.contains("message") -> {
                val appProfile = matchedApp ?: UniversalAppRegistry.findById("google_messages")
                if (appProfile != null) workflowEngine.buildWorkflowForApp(appProfile, instruction)
                else buildCommunicationFallbackPlan(instruction)
            }
            matchedApp != null -> {
                val intentAction = actionEngine.buildIntentForCommand(instruction, matchedApp)
                if (intentAction != null) {
                    listOf(
                        AgentStep(0, intentAction.description, AgentStepKind.OPEN_INTENT, target = matchedApp.packageName, inputText = instruction),
                        AgentStep(1, "Wait for ${matchedApp.appName} to settle", AgentStepKind.WAIT_FOR_LOAD),
                        AgentStep(2, "Verify visible screen state", AgentStepKind.INSPECT_SCREEN),
                        AgentStep(3, "Confirm outcome & save feedback", AgentStepKind.VERIFY_RESULT, target = matchedApp.appName)
                    )
                } else {
                    workflowEngine.buildWorkflowForApp(matchedApp, instruction)
                }
            }
            else -> buildGeneralAiPlan(instruction)
        }

        val finalSteps = if (useAiRefinement && baseSteps.size <= 2 && matchedApp?.isFinanceRestricted != true) {
            tryAiRefineSteps(instruction, targetAppName, baseSteps)
        } else {
            baseSteps
        }

        val requiresApproval = matchedApp?.requiresApprovalForExternal == true ||
            finalSteps.any { it.kind == AgentStepKind.REQUIRE_APPROVAL }

        return AgentTask(
            taskId = "agent_${UUID.randomUUID().toString().take(8)}",
            description = instruction.trim(),
            targetApp = targetAppName,
            packageName = targetPackage,
            integrationMethod = integrationMethod,
            steps = finalSteps,
            currentStepIndex = 0,
            status = AgentTaskStatus.QUEUED,
            startTime = now,
            lastActivity = now,
            requiredPermissions = requiredPermissions,
            requiresApproval = requiresApproval,
            approvalPrompt = if (requiresApproval) {
                "Review and approve before JARVIS prepares or shares anything in $targetAppName."
            } else null
        )
    }

    private fun buildResearchPlan(instruction: String, browserPackage: String?): List<AgentStep> = listOf(
        AgentStep(0, "Analyze research goal & saved preferences", AgentStepKind.AI_RESEARCH, inputText = instruction),
        AgentStep(1, "Open browser search results", AgentStepKind.OPEN_INTENT, target = browserPackage ?: "com.android.chrome", inputText = instruction),
        AgentStep(2, "Wait for results to settle", AgentStepKind.WAIT_FOR_LOAD),
        AgentStep(3, "Inspect & summarize key findings", AgentStepKind.AI_SUMMARIZE, inputText = instruction),
        AgentStep(4, "Verify outcome & save feedback report", AgentStepKind.VERIFY_RESULT, target = "Browser")
    )

    private fun buildCommunicationFallbackPlan(instruction: String): List<AgentStep> = listOf(
        AgentStep(0, "Read permitted notifications", AgentStepKind.READ_NOTIFICATIONS),
        AgentStep(1, "Summarize important conversations", AgentStepKind.AI_SUMMARIZE, inputText = instruction),
        AgentStep(2, "Draft reply suggestions", AgentStepKind.AI_DRAFT_REPLY, inputText = instruction),
        AgentStep(3, "Await explicit user approval", AgentStepKind.REQUIRE_APPROVAL, inputText = instruction),
        AgentStep(4, "Verify outcome & save report", AgentStepKind.VERIFY_RESULT)
    )

    private fun buildGeneralAiPlan(instruction: String): List<AgentStep> = listOf(
        AgentStep(0, "Break down request with Gemini", AgentStepKind.AI_RESEARCH, inputText = instruction),
        AgentStep(1, "Inspect active screen context", AgentStepKind.INSPECT_SCREEN),
        AgentStep(2, "Prepare summary & next actions", AgentStepKind.AI_SUMMARIZE, inputText = instruction),
        AgentStep(3, "Verify outcome & save report", AgentStepKind.VERIFY_RESULT)
    )

    private suspend fun tryAiRefineSteps(
        instruction: String,
        targetApp: String,
        fallback: List<AgentStep>
    ): List<AgentStep> {
        val prefs = runCatching { taskMemory.getLearnedPreferencesSummary() }.getOrDefault("")
        val prompt = buildString {
            append("Return ONLY a JSON array of 3 to 5 concise step objects with keys \"title\" and \"kind\" ")
            append("(allowed kinds: LAUNCH_APP, INSPECT_SCREEN, WAIT_FOR_LOAD, READ_NOTIFICATIONS, AI_SUMMARIZE, AI_DRAFT_REPLY, AI_RESEARCH, REQUIRE_APPROVAL, VERIFY_RESULT) ")
            append("for this Android task targeting $targetApp: \"$instruction\".")
            if (prefs.isNotBlank()) append(" User preferences: $prefs.")
        }
        val res = runCatching { aiRepository.runSmartTool(SmartAiToolType.STUDY, prompt) }.getOrNull()
            ?: return fallback
        val raw = res.text.trim()
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) return fallback

        return runCatching {
            val arr = json.parseToJsonElement(raw.substring(start, end + 1)).jsonArray
            arr.mapIndexedNotNull { idx, elem ->
                val obj = elem.jsonObject
                val title = obj["title"]?.jsonPrimitive?.content?.take(80) ?: return@mapIndexedNotNull null
                val kindName = obj["kind"]?.jsonPrimitive?.content.orEmpty()
                val kind = runCatching { AgentStepKind.valueOf(kindName) }.getOrDefault(AgentStepKind.AI_RESEARCH)
                AgentStep(idx, title, kind, target = targetApp, inputText = instruction)
            }.takeIf { it.isNotEmpty() } ?: fallback
        }.getOrDefault(fallback)
    }
}

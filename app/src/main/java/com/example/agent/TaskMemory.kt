package com.example.agent

import com.example.database.AgentFeedbackDao
import com.example.database.AgentFeedbackEntity
import com.example.database.AgentTaskDao
import com.example.database.AgentTaskEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/**
 * Persistent Room-backed task memory enabling restart recovery, step tracking,
 * user corrections, and approved preference learning without storing private message dumps.
 */
class TaskMemory(
    private val taskDao: AgentTaskDao,
    private val feedbackDao: AgentFeedbackDao
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val tasks: Flow<List<AgentTask>> = taskDao.observeAll().map { list ->
        list.map { entityToDomain(it) }
    }

    val feedbackList: Flow<List<AgentFeedbackEntity>> = feedbackDao.observeAll()

    suspend fun saveTask(task: AgentTask) {
        taskDao.upsert(domainToEntity(task))
    }

    suspend fun getTask(taskId: String): AgentTask? =
        taskDao.getById(taskId)?.let { entityToDomain(it) }

    suspend fun recoverInterruptedTasksOnStartup(): Int {
        val interrupted = taskDao.getInterruptedTasks()
        interrupted.forEach { entity ->
            taskDao.upsert(
                entity.copy(
                    status = AgentTaskStatus.PAUSED.name,
                    lastActivity = System.currentTimeMillis(),
                    errorInfo = "Paused after app restart. Tap Resume to continue safely from step ${entity.currentStepIndex + 1}."
                )
            )
        }
        return interrupted.size
    }

    suspend fun recordFeedback(
        taskId: String,
        outcome: String,
        correctionNote: String,
        learnedPreference: String?
    ) {
        feedbackDao.insert(
            AgentFeedbackEntity(
                taskId = taskId,
                outcome = outcome,
                correctionNote = correctionNote.take(400),
                learnedPreference = learnedPreference?.take(200)
            )
        )
    }

    suspend fun getLearnedPreferencesSummary(): String {
        return feedbackDao.getLearnedPreferences()
            .mapNotNull { it.learnedPreference?.takeIf(String::isNotBlank) }
            .distinct()
            .joinToString("; ")
    }

    suspend fun clearAll() {
        taskDao.clearAll()
        feedbackDao.clearAll()
    }

    private fun domainToEntity(task: AgentTask): AgentTaskEntity {
        val planJson = runCatching { json.encodeToString(task.steps) }.getOrDefault("[]")
        return AgentTaskEntity(
            taskId = task.taskId,
            description = task.description,
            targetApp = task.targetApp,
            packageName = task.packageName,
            integrationMethod = task.integrationMethod,
            planJson = planJson,
            currentStepIndex = task.currentStepIndex,
            currentStepLabel = task.currentStepLabel,
            status = task.status.name,
            startTime = task.startTime,
            lastActivity = task.lastActivity,
            errorInfo = task.errorInfo,
            requiredPermissionsCsv = task.requiredPermissions.joinToString(","),
            requiresApproval = task.requiresApproval,
            approvalPrompt = task.approvalPrompt,
            feedbackSummary = task.feedbackSummary
        )
    }

    private fun entityToDomain(entity: AgentTaskEntity): AgentTask {
        val steps = runCatching { json.decodeFromString<List<AgentStep>>(entity.planJson) }.getOrDefault(emptyList())
        val status = runCatching { AgentTaskStatus.valueOf(entity.status) }.getOrDefault(AgentTaskStatus.PAUSED)
        return AgentTask(
            taskId = entity.taskId,
            description = entity.description,
            targetApp = entity.targetApp,
            packageName = entity.packageName,
            integrationMethod = entity.integrationMethod,
            steps = steps,
            currentStepIndex = entity.currentStepIndex,
            status = status,
            startTime = entity.startTime,
            lastActivity = entity.lastActivity,
            errorInfo = entity.errorInfo,
            requiredPermissions = entity.requiredPermissionsCsv.split(",").filter { it.isNotBlank() },
            requiresApproval = entity.requiresApproval,
            approvalPrompt = entity.approvalPrompt,
            feedbackSummary = entity.feedbackSummary
        )
    }
}

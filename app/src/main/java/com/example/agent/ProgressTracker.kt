package com.example.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Aggregates live metrics across all persistent and active agent tasks
 * for the Agent Dashboard UI and notifications.
 */
class ProgressTracker {
    private val _snapshot = MutableStateFlow(AgentProgressSnapshot())
    val snapshot: StateFlow<AgentProgressSnapshot> = _snapshot.asStateFlow()

    fun updateFromTasks(tasks: List<AgentTask>) {
        val running = tasks.filter { it.status == AgentTaskStatus.RUNNING || it.status == AgentTaskStatus.PLANNING }
        val waiting = tasks.filter { it.status == AgentTaskStatus.WAITING_FOR_APPROVAL }
        val completed = tasks.count { it.status == AgentTaskStatus.COMPLETED }
        val active = running.firstOrNull() ?: waiting.firstOrNull()

        _snapshot.value = AgentProgressSnapshot(
            activeAgentsCount = running.size + waiting.size,
            runningCount = running.size,
            completedCount = completed,
            pendingApprovalCount = waiting.size,
            currentAppControlled = active?.targetApp ?: "Idle",
            currentStep = active?.currentStepLabel ?: "Waiting for instructions",
            overallProgress = active?.progressFraction ?: if (tasks.isNotEmpty() && completed == tasks.size) 1f else 0f
        )
    }
}

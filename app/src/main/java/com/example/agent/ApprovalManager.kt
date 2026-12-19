package com.example.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ApprovalDecision(
    val approved: Boolean,
    val editedDraft: String? = null
)

/**
 * Explicit user-approval gate preventing JARVIS from sending messages, posting content,
 * or executing consequential external actions without conscious confirmation.
 */
class ApprovalManager {
    private val _pendingApproval = MutableStateFlow<AgentApprovalRequest?>(null)
    val pendingApproval: StateFlow<AgentApprovalRequest?> = _pendingApproval.asStateFlow()

    @Volatile
    private var activeDeferred: CompletableDeferred<ApprovalDecision>? = null

    suspend fun requestApproval(request: AgentApprovalRequest): ApprovalDecision {
        activeDeferred?.complete(ApprovalDecision(false))
        val deferred = CompletableDeferred<ApprovalDecision>()
        activeDeferred = deferred
        _pendingApproval.value = request
        return try {
            deferred.await()
        } finally {
            if (_pendingApproval.value?.taskId == request.taskId) {
                _pendingApproval.value = null
            }
            if (activeDeferred === deferred) {
                activeDeferred = null
            }
        }
    }

    fun submitDecision(approved: Boolean, editedDraft: String? = null) {
        val deferred = activeDeferred
        _pendingApproval.value = null
        activeDeferred = null
        deferred?.complete(ApprovalDecision(approved, editedDraft))
    }

    fun clear() {
        activeDeferred?.complete(ApprovalDecision(false))
        activeDeferred = null
        _pendingApproval.value = null
    }
}

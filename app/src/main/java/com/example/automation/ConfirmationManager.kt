package com.example.automation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConfirmationDecision(
    val approved: Boolean,
    val selectedCandidate: String? = null
)

class ConfirmationManager {
    private val _pendingRequest = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingRequest: StateFlow<ConfirmationRequest?> = _pendingRequest.asStateFlow()

    private var deferred: CompletableDeferred<ConfirmationDecision>? = null

    suspend fun requestConfirmation(request: ConfirmationRequest): ConfirmationDecision {
        deferred?.cancel()
        val nextDeferred = CompletableDeferred<ConfirmationDecision>()
        deferred = nextDeferred
        _pendingRequest.value = request
        return try {
            nextDeferred.await()
        } finally {
            _pendingRequest.value = null
            if (deferred === nextDeferred) deferred = null
        }
    }

    fun submitDecision(approved: Boolean, selectedCandidate: String? = null) {
        deferred?.complete(ConfirmationDecision(approved, selectedCandidate))
    }

    fun cancelPending() {
        deferred?.complete(ConfirmationDecision(approved = false))
    }
}

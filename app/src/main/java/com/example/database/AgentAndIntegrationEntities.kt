package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val taskId: String,
    val description: String,
    val targetApp: String,
    val packageName: String,
    val integrationMethod: String,
    val planJson: String,
    val currentStepIndex: Int,
    val currentStepLabel: String,
    val status: String,
    val startTime: Long,
    val lastActivity: Long,
    val errorInfo: String?,
    val requiredPermissionsCsv: String,
    val requiresApproval: Boolean,
    val approvalPrompt: String?,
    val feedbackSummary: String?
)

@Entity(tableName = "agent_feedback")
data class AgentFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val outcome: String,
    val correctionNote: String,
    val learnedPreference: String?,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_connections")
data class AppConnectionEntity(
    @PrimaryKey val appId: String,
    val packageName: String,
    val isConnected: Boolean,
    val connectionStatus: String,
    val lastHealthCheckAt: Long,
    val healthMessage: String,
    val adapterVersion: String = "1.0.0"
)

/**
 * Non-secret OAuth 2.0 connection metadata stored in Room.
 * Access tokens, refresh tokens, and ID tokens are strictly kept inside SecureTokenManager.
 */
@Entity(tableName = "account_connections")
data class AccountConnectionEntity(
    @PrimaryKey val providerId: String,
    val status: String,
    val accountLabel: String?,
    val accountEmail: String?,
    val grantedScopesCsv: String,
    val requestedScopesCsv: String,
    val connectedAtMs: Long?,
    val lastSyncAtMs: Long?,
    val tokenExpiresAtMs: Long?,
    val lastErrorCode: String?,
    val lastErrorMessage: String?,
    val recoveryInstruction: String?,
    val supportsRefresh: Boolean
)


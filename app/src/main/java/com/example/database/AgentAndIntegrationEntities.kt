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

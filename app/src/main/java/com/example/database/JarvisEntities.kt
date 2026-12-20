package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MemoryCategory {
    PROFILE,
    LANGUAGE,
    VOICE,
    CUSTOM_COMMAND,
    INSTRUCTION,
    PROJECT_CONTEXT,
    FREQUENT_TASK
}

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_history")
data class TaskHistoryEntity(
    @PrimaryKey val taskId: String,
    val instruction: String,
    val targetApp: String,
    val status: String,
    val stepsSummary: String,
    val executionResult: String,
    val verificationResult: String,
    val errorDetails: String?,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val tag: String = "General",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val triggerAtMillis: Long,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversation_threads")
data class ConversationThreadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String = "default_thread",
    val role: String,
    val text: String,
    val requiresFirebaseNotice: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

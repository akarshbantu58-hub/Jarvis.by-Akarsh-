package com.example.memory

import com.example.database.ChatMessageDao
import com.example.database.ChatMessageEntity
import com.example.database.ConversationThreadEntity
import com.example.database.MemoryCategory
import com.example.database.MemoryDao
import com.example.database.MemoryEntity
import com.example.database.TaskHistoryDao
import com.example.database.TaskHistoryEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MemoryRepository(
    private val memoryDao: MemoryDao,
    private val taskHistoryDao: TaskHistoryDao,
    private val chatMessageDao: ChatMessageDao
) {
    val memories: Flow<List<MemoryEntity>> = memoryDao.observeAll()
    val taskHistory: Flow<List<TaskHistoryEntity>> = taskHistoryDao.observeRecent()
    val chatMessages: Flow<List<ChatMessageEntity>> = chatMessageDao.observeMessages()
    val conversationThreads: Flow<List<ConversationThreadEntity>> = chatMessageDao.observeThreads()

    fun observeMessagesForThread(threadId: String): Flow<List<ChatMessageEntity>> =
        chatMessageDao.observeMessagesForThread(threadId)

    suspend fun createThread(title: String = "New Conversation"): String {
        val id = "thread_${UUID.randomUUID().toString().take(8)}"
        chatMessageDao.upsertThread(
            ConversationThreadEntity(id = id, title = title.take(60), updatedAt = System.currentTimeMillis())
        )
        return id
    }

    suspend fun renameOrTouchThread(threadId: String, title: String) {
        chatMessageDao.upsertThread(
            ConversationThreadEntity(id = threadId, title = title.ifBlank { "Conversation" }.take(60), updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteThread(threadId: String) {
        chatMessageDao.deleteMessagesForThread(threadId)
        chatMessageDao.deleteThread(threadId)
    }

    private val sensitiveKeywords = listOf(
        "password", "passcode", "pin ", "otp", "cvv", "credit card",
        "debit card", "ssn", "bank account", "secret key", "private key"
    )

    fun containsSensitiveData(text: String): Boolean {
        val lower = text.lowercase()
        return sensitiveKeywords.any { lower.contains(it) }
    }

    suspend fun saveMemory(
        category: MemoryCategory,
        key: String,
        value: String,
        memoryEnabled: Boolean
    ): Result<Unit> {
        if (!memoryEnabled) {
            return Result.failure(IllegalStateException("Personal memory is disabled in Privacy Settings."))
        }
        if (key.isBlank() || value.isBlank()) {
            return Result.failure(IllegalArgumentException("Memory key and value cannot be empty."))
        }
        if (containsSensitiveData(key) || containsSensitiveData(value)) {
            return Result.failure(SecurityException("Sensitive credentials or financial identifiers cannot be stored in JARVIS memory."))
        }
        memoryDao.upsert(
            MemoryEntity(
                category = category.name,
                key = key.trim(),
                value = value.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    suspend fun updateMemory(memory: MemoryEntity): Result<Unit> {
        if (containsSensitiveData(memory.key) || containsSensitiveData(memory.value)) {
            return Result.failure(SecurityException("Sensitive data cannot be saved in JARVIS memory."))
        }
        memoryDao.update(memory.copy(updatedAt = System.currentTimeMillis()))
        return Result.success(Unit)
    }

    suspend fun deleteMemory(id: Long) = memoryDao.deleteById(id)

    suspend fun buildContextPrompt(memoryEnabled: Boolean): String {
        if (!memoryEnabled) return ""
        val items = memoryDao.getAllOnce().take(15)
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { "[${it.category}] ${it.key}: ${it.value}" }
    }

    suspend fun recordTaskHistory(entry: TaskHistoryEntity) {
        taskHistoryDao.upsert(entry)
    }

    suspend fun deleteTaskHistory(taskId: String) = taskHistoryDao.deleteById(taskId)

    suspend fun clearTaskHistory() = taskHistoryDao.clearAll()

    suspend fun addChatMessage(
        role: String,
        text: String,
        requiresFirebaseNotice: Boolean = false,
        conversationId: String = "default_thread"
    ) {
        chatMessageDao.insert(
            ChatMessageEntity(
                conversationId = conversationId,
                role = role,
                text = text,
                requiresFirebaseNotice = requiresFirebaseNotice,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearChatHistory() {
        chatMessageDao.clearAll()
        chatMessageDao.clearThreads()
    }

    suspend fun clearAllPersonalData() {
        memoryDao.clearAll()
        taskHistoryDao.clearAll()
        chatMessageDao.clearAll()
        chatMessageDao.clearThreads()
    }
}

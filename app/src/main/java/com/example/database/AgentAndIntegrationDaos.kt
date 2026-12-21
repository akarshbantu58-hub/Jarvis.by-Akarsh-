package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AgentTaskDao {
    @Query("SELECT * FROM agent_tasks ORDER BY lastActivity DESC LIMIT 100")
    fun observeAll(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun getById(taskId: String): AgentTaskEntity?

    @Query("SELECT * FROM agent_tasks WHERE status IN ('RUNNING', 'PLANNING')")
    suspend fun getInterruptedTasks(): List<AgentTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: AgentTaskEntity)

    @Query("DELETE FROM agent_tasks WHERE taskId = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("DELETE FROM agent_tasks")
    suspend fun clearAll()
}

@Dao
interface AgentFeedbackDao {
    @Query("SELECT * FROM agent_feedback ORDER BY createdAt DESC LIMIT 100")
    fun observeAll(): Flow<List<AgentFeedbackEntity>>

    @Query("SELECT * FROM agent_feedback WHERE learnedPreference IS NOT NULL AND learnedPreference != '' ORDER BY createdAt DESC LIMIT 30")
    suspend fun getLearnedPreferences(): List<AgentFeedbackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(feedback: AgentFeedbackEntity): Long

    @Query("DELETE FROM agent_feedback")
    suspend fun clearAll()
}

@Dao
interface AppConnectionDao {
    @Query("SELECT * FROM app_connections")
    fun observeAll(): Flow<List<AppConnectionEntity>>

    @Query("SELECT * FROM app_connections WHERE appId = :appId LIMIT 1")
    suspend fun getByAppId(appId: String): AppConnectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(connection: AppConnectionEntity)

    @Query("DELETE FROM app_connections")
    suspend fun clearAll()
}

@Dao
interface AccountConnectionDao {
    @Query("SELECT * FROM account_connections ORDER BY providerId ASC")
    fun observeAll(): Flow<List<AccountConnectionEntity>>

    @Query("SELECT * FROM account_connections ORDER BY providerId ASC")
    suspend fun getAll(): List<AccountConnectionEntity>

    @Query("SELECT * FROM account_connections WHERE providerId = :providerId LIMIT 1")
    suspend fun getByProviderId(providerId: String): AccountConnectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccountConnectionEntity)

    @Query("DELETE FROM account_connections WHERE providerId = :providerId")
    suspend fun deleteByProviderId(providerId: String)

    @Query("DELETE FROM account_connections")
    suspend fun clearAll()
}


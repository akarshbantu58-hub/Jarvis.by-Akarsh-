package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MemoryEntity::class,
        TaskHistoryEntity::class,
        NoteEntity::class,
        ReminderEntity::class,
        ChatMessageEntity::class,
        AgentTaskEntity::class,
        AgentFeedbackEntity::class,
        AppConnectionEntity::class,
        ConversationThreadEntity::class,
        AccountConnectionEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao
    abstract fun taskHistoryDao(): TaskHistoryDao
    abstract fun noteDao(): NoteDao
    abstract fun reminderDao(): ReminderDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun agentFeedbackDao(): AgentFeedbackDao
    abstract fun appConnectionDao(): AppConnectionDao
    abstract fun accountConnectionDao(): AccountConnectionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_tasks (
                        taskId TEXT NOT NULL PRIMARY KEY,
                        description TEXT NOT NULL,
                        targetApp TEXT NOT NULL,
                        packageName TEXT NOT NULL,
                        integrationMethod TEXT NOT NULL,
                        planJson TEXT NOT NULL,
                        currentStepIndex INTEGER NOT NULL,
                        currentStepLabel TEXT NOT NULL,
                        status TEXT NOT NULL,
                        startTime INTEGER NOT NULL,
                        lastActivity INTEGER NOT NULL,
                        errorInfo TEXT,
                        requiredPermissionsCsv TEXT NOT NULL,
                        requiresApproval INTEGER NOT NULL,
                        approvalPrompt TEXT,
                        feedbackSummary TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_feedback (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        taskId TEXT NOT NULL,
                        outcome TEXT NOT NULL,
                        correctionNote TEXT NOT NULL,
                        learnedPreference TEXT,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_connections (
                        appId TEXT NOT NULL PRIMARY KEY,
                        packageName TEXT NOT NULL,
                        isConnected INTEGER NOT NULL,
                        connectionStatus TEXT NOT NULL,
                        lastHealthCheckAt INTEGER NOT NULL,
                        healthMessage TEXT NOT NULL,
                        adapterVersion TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS conversation_threads (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "ALTER TABLE chat_messages ADD COLUMN conversationId TEXT NOT NULL DEFAULT 'default_thread'"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO conversation_threads (id, title, updatedAt) VALUES ('default_thread', 'Main Conversation', ${System.currentTimeMillis()})"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS account_connections (
                        providerId TEXT NOT NULL PRIMARY KEY,
                        status TEXT NOT NULL,
                        accountLabel TEXT,
                        accountEmail TEXT,
                        grantedScopesCsv TEXT NOT NULL,
                        requestedScopesCsv TEXT NOT NULL,
                        connectedAtMs INTEGER,
                        lastSyncAtMs INTEGER,
                        tokenExpiresAtMs INTEGER,
                        lastErrorCode TEXT,
                        lastErrorMessage TEXT,
                        recoveryInstruction TEXT,
                        supportsRefresh INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_assistant_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

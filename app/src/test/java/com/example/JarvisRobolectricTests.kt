package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.automation.ActionRegistry
import com.example.automation.ParsedCommandIntent
import com.example.automation.TaskParser
import com.example.core.InstalledAppsProvider
import com.example.database.JarvisDatabase
import com.example.database.MemoryCategory
import com.example.memory.MemoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JarvisRobolectricTests {

    @Test
    fun appName_matchesJarvisAi() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("JARVIS AI", context.getString(R.string.app_name))
    }

    @Test
    fun taskParser_splitsCompoundWhatsAppAndInstagramCommands() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = TaskParser(ActionRegistry(), InstalledAppsProvider(context))

        val parsed = parser.parse(
            "Hey JARVIS, open WhatsApp, prepare a message for Tarun saying I will come tomorrow, then open Instagram and search for @example"
        )
        assertTrue(parsed is ParsedCommandIntent.MultiTask)
        val tasks = (parsed as ParsedCommandIntent.MultiTask).tasks
        assertEquals(2, tasks.size)
        assertEquals("WhatsApp", tasks[0].targetApp)
        assertTrue(tasks[0].requiresConfirmation)
        assertEquals("Instagram", tasks[1].targetApp)
    }

    @Test
    fun taskParser_detectsScreenUnderstandingQueries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = TaskParser(ActionRegistry(), InstalledAppsProvider(context))

        val parsed = parser.parse("JARVIS, read my screen")
        assertTrue(parsed is ParsedCommandIntent.ScreenQuery)
    }

    @Test
    fun taskParser_parsesVirtualTapAndInAppSearchCommands() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = TaskParser(ActionRegistry(), InstalledAppsProvider(context))

        val tapParsed = parser.parse("Hey JARVIS, tap Search, then search for Android 16 in this app")
        assertTrue(tapParsed is ParsedCommandIntent.MultiTask)
        val tasks = (tapParsed as ParsedCommandIntent.MultiTask).tasks
        assertEquals(2, tasks.size)
        assertEquals(com.example.automation.ActionType.VIRTUAL_TAP, tasks[0].steps.first().actionType)
        assertEquals("Search", tasks[0].steps.first().targetQuery)
        assertEquals(com.example.automation.ActionType.IN_APP_SEARCH, tasks[1].steps.first().actionType)
        assertEquals("Android 16", tasks[1].steps.first().targetQuery)
    }

    @Test
    fun memoryRepository_blocksSensitiveDataAndPersistsSafeMemory() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MemoryRepository(db.memoryDao(), db.taskHistoryDao(), db.chatMessageDao())
            val blocked = repo.saveMemory(
                category = MemoryCategory.INSTRUCTION,
                key = "Bank Password",
                value = "secret123",
                memoryEnabled = true
            )
            assertTrue(blocked.isFailure)

            val saved = repo.saveMemory(
                category = MemoryCategory.PROJECT_CONTEXT,
                key = "Workspace",
                value = "Optimize for Galaxy Tab A9",
                memoryEnabled = true
            )
            assertTrue(saved.isSuccess)
            val all = repo.memories.first()
            assertEquals(1, all.size)
            assertFalse(all.first().value.isBlank())
        } finally {
            db.close()
        }
    }

    @Test
    fun settingsRepository_persistsScreenOffWakeWordSetting() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsRepo = com.example.settings.SettingsRepository(context)
        settingsRepo.setScreenOffWakeEnabled(true)
        assertTrue(settingsRepo.settingsFlow.first().screenOffWakeEnabled)
        settingsRepo.setScreenOffWakeEnabled(false)
        assertFalse(settingsRepo.settingsFlow.first().screenOffWakeEnabled)
    }

    @Test
    fun manifest_registersSiriInvocationActivityAndVoiceInteractionService() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager

        val activityComponent = android.content.ComponentName(context, SiriInvocationActivity::class.java)
        val activityInfo = pm.getActivityInfo(activityComponent, 0)
        assertEquals(SiriInvocationActivity::class.java.name, activityInfo.name)

        val serviceComponent = android.content.ComponentName(
            context,
            com.example.voice.JarvisVoiceInteractionService::class.java
        )
        val serviceInfo = pm.getServiceInfo(serviceComponent, 0)
        assertEquals(
            android.Manifest.permission.BIND_VOICE_INTERACTION,
            serviceInfo.permission
        )
    }

    @Test
    fun coreState_containsAllEightSiriStates() {
        val names = com.example.core.JarvisCoreState.entries.map { it.name }.toSet()
        assertEquals(
            setOf("IDLE", "ACTIVATING", "LISTENING", "THINKING", "SPEAKING", "EXECUTING", "SUCCESS", "ERROR"),
            names
        )
    }

    @Test
    fun firebaseAiRepository_reportsLiveConnectionAndDefaultModel() {
        val repo = com.example.ai.FirebaseAiRepository()
        assertTrue(repo.isFirebaseConnected)
        assertEquals("gemini-4-hydrogen", repo.selectedModel)
        repo.updateSelectedModel("gemini-3.5-flash-lite")
        assertEquals("gemini-3.5-flash-lite", repo.selectedModel)
    }
}

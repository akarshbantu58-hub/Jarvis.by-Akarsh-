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
@Config(sdk = [35])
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
    fun firebaseAiRepository_reportsTruthfulInitialStatusAndNormalizesModels() {
        val repo = com.example.ai.FirebaseAiRepository()
        org.junit.Assert.assertFalse(repo.isFirebaseConnected)
        assertTrue(repo.connectionStatusLabel.contains("Unverified", ignoreCase = true))
        assertEquals("gemini-4-hydrogen", repo.selectedModel)
        repo.updateSelectedModel("gemini-3.5-flash-lite")
        assertEquals("gemini-3.5-flash-lite", repo.selectedModel)
        repo.updateSelectedModel("gemini-4-argon")
        assertTrue(repo.selectedModel != "gemini-4-argon")
    }

    @Test
    fun universalAppRegistry_hasOver100AppsAllCategoriesAndProtectsFinance() {
        val catalog = com.example.integrations.UniversalAppRegistry.catalog
        assertTrue("Expected >= 100 apps, got ${catalog.size}", catalog.size >= 100)
        val categoriesPresent = catalog.map { it.category }.toSet()
        assertEquals(com.example.integrations.AppCategory.entries.toSet(), categoriesPresent)

        val financeApps = catalog.filter { it.category == com.example.integrations.AppCategory.FINANCE }
        assertTrue(financeApps.isNotEmpty())
        assertTrue(financeApps.all { it.isFinanceRestricted })
    }

    @Test
    fun taskMemory_recoversInterruptedTasksOnStartup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val memory = com.example.agent.TaskMemory(db.agentTaskDao(), db.agentFeedbackDao())
            val task = com.example.agent.AgentTask(
                taskId = "agent_restart_1",
                description = "Organise WhatsApp messages",
                targetApp = "WhatsApp",
                packageName = "com.whatsapp",
                integrationMethod = "Accessibility",
                steps = listOf(
                    com.example.agent.AgentStep(0, "Read notifications", com.example.agent.AgentStepKind.READ_NOTIFICATIONS),
                    com.example.agent.AgentStep(1, "Draft replies", com.example.agent.AgentStepKind.AI_DRAFT_REPLY)
                ),
                currentStepIndex = 1,
                status = com.example.agent.AgentTaskStatus.RUNNING,
                startTime = 1000L,
                lastActivity = 2000L
            )
            memory.saveTask(task)
            val recoveredCount = memory.recoverInterruptedTasksOnStartup()
            assertEquals(1, recoveredCount)
            val restored = memory.getTask("agent_restart_1")
            assertEquals(com.example.agent.AgentTaskStatus.PAUSED, restored?.status)
            assertEquals(1, restored?.currentStepIndex)

            memory.recordFeedback("agent_restart_1", "Good", "Great summary", "Keep replies concise")
            assertTrue(memory.getLearnedPreferencesSummary().contains("Keep replies concise"))
        } finally {
            db.close()
        }
    }

    @Test
    fun manifest_registersNotificationListenerService() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val component = android.content.ComponentName(
            context,
            com.example.notifications.JarvisNotificationListenerService::class.java
        )
        val info = pm.getServiceInfo(component, 0)
        assertEquals(
            android.Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE,
            info.permission
        )
    }

    @Test
    fun agentTaskPlanner_createsApprovalGatedPlanForWhatsAppMessages() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val memory = com.example.agent.TaskMemory(db.agentTaskDao(), db.agentFeedbackDao())
            val planner = com.example.agent.TaskPlanner(
                workflowEngine = com.example.integrations.AppWorkflowEngine(),
                actionEngine = com.example.integrations.UniversalActionEngine(),
                aiRepository = com.example.ai.FirebaseAiRepository(),
                taskMemory = memory
            )
            val plan = planner.createTaskPlan("Organise my WhatsApp messages and prepare replies")
            assertEquals("WhatsApp", plan.targetApp)
            assertTrue(plan.requiresApproval)
            assertTrue(plan.steps.any { it.kind == com.example.agent.AgentStepKind.READ_NOTIFICATIONS })
            assertTrue(plan.steps.any { it.kind == com.example.agent.AgentStepKind.REQUIRE_APPROVAL })
        } finally {
            db.close()
        }
    }

    @Test
    fun officialVoiceCatalog_usesVerifiedSherpaOnnxGitHubReleaseUrls() {
        val models = com.example.voice.OfficialVoiceCatalog.all
        assertTrue(models.size >= 2)
        models.forEach { spec ->
            assertTrue(
                spec.downloadUrl.startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/")
            )
            assertTrue(spec.archiveFileName.endsWith(".tar.bz2"))
            assertTrue(spec.approximateSizeBytes > 10_000_000L)
        }
    }

    @Test
    fun voiceModelManager_freshInstallStartsNotInstalledAndPersistsAfterValidZipImportAndDeletesCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = com.example.voice.VoiceModelManager(context)
        manager.deleteInstalledModel()
        assertEquals(com.example.voice.VoiceModelStatus.NOT_INSTALLED, manager.status.value)

        // Build valid synthetic Piper/VITS zip bundle in cacheDir
        val zipFile = java.io.File(context.cacheDir, "test_piper_alan.zip")
        java.util.zip.ZipOutputStream(java.io.FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("vits-piper-en_GB-alan-medium/en_GB-alan-medium.onnx"))
            zos.write(ByteArray(2048) { 0x42 })
            zos.closeEntry()
            zos.putNextEntry(java.util.zip.ZipEntry("vits-piper-en_GB-alan-medium/tokens.txt"))
            zos.write("a 1\nb 2\n".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(java.util.zip.ZipEntry("vits-piper-en_GB-alan-medium/espeak-ng-data/phontab"))
            zos.write(ByteArray(64))
            zos.closeEntry()
        }

        try {
            val installRes = manager.installFromLocalArchiveOrFile(
                archiveOrFile = zipFile,
                modelId = "vits-piper-en_GB-alan-medium",
                displayName = "Alan (British Male)",
                version = "test-1.0",
                accent = "en-GB",
                sourceMethod = "IMPORT",
                expectedSha256 = null
            )
            assertTrue(installRes.isSuccess)
            assertEquals(com.example.voice.VoiceModelStatus.READY, manager.status.value)
            assertTrue(installRes.getOrThrow().hasEspeakDataDir)

            // Simulate app restart with a fresh VoiceModelManager instance
            val restartedManager = com.example.voice.VoiceModelManager(context)
            assertEquals(com.example.voice.VoiceModelStatus.READY, restartedManager.status.value)
            assertEquals("vits-piper-en_GB-alan-medium", restartedManager.installedModel.value?.modelId)

            // Delete model cleanly
            assertTrue(restartedManager.deleteInstalledModel())
            assertEquals(com.example.voice.VoiceModelStatus.NOT_INSTALLED, restartedManager.status.value)
        } finally {
            zipFile.delete()
        }
    }

    @Test
    fun voiceModelManager_rejectsCorruptArchiveChecksumMismatchAndZipSlip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = com.example.voice.VoiceModelManager(context)
        manager.deleteInstalledModel()

        // 1. Corrupt/missing tokens.txt zip
        val badZip = java.io.File(context.cacheDir, "invalid_model.zip")
        java.util.zip.ZipOutputStream(java.io.FileOutputStream(badZip)).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("README.txt"))
            zos.write("not a voice model".toByteArray())
            zos.closeEntry()
        }

        // 2. Zip-slip malicious path entry
        val slipZip = java.io.File(context.cacheDir, "slip_model.zip")
        java.util.zip.ZipOutputStream(java.io.FileOutputStream(slipZip)).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("../../evil.onnx"))
            zos.write(ByteArray(32))
            zos.closeEntry()
        }

        try {
            val badRes = manager.installFromLocalArchiveOrFile(badZip, "bad", "Bad", "1", "en", "IMPORT", null)
            assertTrue(badRes.isFailure)
            assertEquals(com.example.voice.VoiceModelStatus.ERROR, manager.status.value)

            val mismatchRes = manager.installFromLocalArchiveOrFile(badZip, "bad2", "Bad", "1", "en", "IMPORT", "0000deadbeef")
            assertTrue(mismatchRes.isFailure)
            assertTrue(manager.lastError.value.orEmpty().contains("Checksum", ignoreCase = true))

            val slipRes = manager.installFromLocalArchiveOrFile(slipZip, "slip", "Slip", "1", "en", "IMPORT", null)
            assertTrue(slipRes.isFailure)
        } finally {
            badZip.delete()
            slipZip.delete()
            manager.deleteInstalledModel()
        }
    }

    @Test
    fun speechController_splitsSentencesCleanlyAndAudioPlayerComputesRealRms() {
        val parts = com.example.voice.SpeechController.splitIntoSentences(
            "Good evening. Systems are nominal! Ready for your next instruction?"
        )
        assertEquals(3, parts.size)
        assertEquals("Good evening.", parts[0])

        val silence = com.example.voice.AudioPlayer.convertFloatToPcm16(FloatArray(64) { 0f })
        assertEquals(0f, com.example.voice.AudioPlayer.computeNormalizedRms(silence, 0, silence.size), 0.001f)

        val tone = com.example.voice.AudioPlayer.convertFloatToPcm16(FloatArray(64) { 0.5f })
        assertTrue(com.example.voice.AudioPlayer.computeNormalizedRms(tone, 0, tone.size) > 0.5f)
    }

    @Test
    fun memoryRepository_supportsMultipleConversationThreadsAndDeletion() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = MemoryRepository(db.memoryDao(), db.taskHistoryDao(), db.chatMessageDao())
            val t1 = repo.createThread("Science Chat")
            val t2 = repo.createThread("Travel Plan")
            repo.addChatMessage("USER", "Explain relativity", conversationId = t1)
            repo.addChatMessage("USER", "Plan Tokyo trip", conversationId = t2)

            assertEquals(2, repo.conversationThreads.first().size)
            assertEquals(1, repo.observeMessagesForThread(t1).first().size)
            assertEquals(1, repo.observeMessagesForThread(t2).first().size)

            repo.deleteThread(t1)
            assertEquals(1, repo.conversationThreads.first().size)
            assertEquals(0, repo.observeMessagesForThread(t1).first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun jarvisVoiceEngine_failsHonestlyWhenModelMissingWithoutSystemTtsFallback() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = com.example.voice.VoiceModelManager(context)
        manager.deleteInstalledModel()
        val engine = com.example.voice.JarvisVoiceEngine(manager)

        val initRes = engine.initialize(com.example.voice.VoiceSettings())
        assertTrue(initRes.isFailure)
        assertFalse(engine.isReady())
    }
}

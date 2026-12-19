package com.example.agent

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.JarvisApplication
import java.util.concurrent.TimeUnit

/**
 * Schedules deferrable, battery-respecting long-running agent tasks using
 * Android WorkManager so tasks survive process death and device idle states.
 */
class TaskScheduler(private val context: Context) {
    fun scheduleDeferredTask(taskId: String, delayMinutes: Long = 0L) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<AgentBackgroundWorker>()
            .setInputData(workDataOf(KEY_TASK_ID to taskId))
            .setConstraints(constraints)
            .setInitialDelay(delayMinutes.coerceAtLeast(0L), TimeUnit.MINUTES)
            .addTag(TAG_AGENT_WORK)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork("jarvis_agent_$taskId", ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelScheduledTask(taskId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("jarvis_agent_$taskId")
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val TAG_AGENT_WORK = "jarvis_agent_background"
    }
}

class AgentBackgroundWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(TaskScheduler.KEY_TASK_ID) ?: return Result.failure()
        val app = applicationContext as? JarvisApplication ?: return Result.failure()
        val container = app.container

        val stored = container.taskMemory.getTask(taskId) ?: return Result.failure()
        if (stored.status == AgentTaskStatus.COMPLETED || stored.status == AgentTaskStatus.PAUSED) {
            return Result.success()
        }

        val updated = container.agentTaskExecutor.execute(
            initialTask = stored,
            onTaskUpdated = { latest ->
                container.agentTaskManager.notifyExternalTaskUpdate(latest)
            }
        )
        return if (updated.status == AgentTaskStatus.FAILED) Result.retry() else Result.success()
    }
}

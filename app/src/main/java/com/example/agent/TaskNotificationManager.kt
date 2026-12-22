package com.example.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.notifications.JarvisNotificationManager

/**
 * Posts progress, approval-needed, completion, and error notifications for long-running
 * autonomous agent tasks while respecting Android 13+ POST_NOTIFICATIONS permission.
 */
class TaskNotificationManager(private val context: Context) {
    private fun canNotify(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun notifyTaskUpdate(task: AgentTask, message: String) {
        if (!canNotify()) return
        JarvisNotificationManager.ensureChannels(context)
        val notificationId = 2000 + (task.taskId.hashCode() and 0x0FFF)
        val title = when (task.status) {
            AgentTaskStatus.WAITING_FOR_APPROVAL -> "Approval Needed • ${task.targetApp}"
            AgentTaskStatus.COMPLETED -> "Task Completed • ${task.targetApp}"
            AgentTaskStatus.FAILED -> "Task Needs Attention • ${task.targetApp}"
            AgentTaskStatus.PAUSED -> "Task Paused • ${task.targetApp}"
            else -> "JARVIS Agent • ${task.targetApp}"
        }
        val builder = NotificationCompat.Builder(context, JarvisNotificationManager.CHANNEL_TASKS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(task.status == AgentTaskStatus.COMPLETED || task.status == AgentTaskStatus.FAILED)
            .setOngoing(task.status == AgentTaskStatus.RUNNING)
            .setContentIntent(JarvisNotificationManager.buildMainActivityPendingIntent(context))

        if (task.status == AgentTaskStatus.RUNNING) {
            builder.setProgress(100, (task.progressFraction * 100).toInt(), false)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked concurrently at runtime; skip notification safely.
        }
    }
}

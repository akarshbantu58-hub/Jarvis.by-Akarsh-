package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object JarvisNotificationManager {
    const val CHANNEL_WAKEWORD = "jarvis_wakeword_channel"
    const val CHANNEL_OVERLAY = "jarvis_overlay_channel"
    const val CHANNEL_REMINDERS = "jarvis_reminders_channel"
    const val CHANNEL_TASKS = "jarvis_tasks_channel"

    const val NOTIFICATION_ID_WAKEWORD = 1001
    const val NOTIFICATION_ID_OVERLAY = 1002

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_WAKEWORD,
                    "Hands-Free Wake-Word Service",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active while JARVIS is listening locally for Hey JARVIS."
                    setShowBadge(false)
                },
                NotificationChannel(
                    CHANNEL_OVERLAY,
                    "Floating JARVIS Orb",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active while the floating JARVIS orb is displayed."
                    setShowBadge(false)
                },
                NotificationChannel(
                    CHANNEL_REMINDERS,
                    "Reminders & Timers",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for JARVIS reminders and countdown timers."
                },
                NotificationChannel(
                    CHANNEL_TASKS,
                    "Autonomous Task Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Updates on multi-step autonomous tasks."
                }
            )
            nm.createNotificationChannels(channels)
        }
    }

    fun buildMainActivityPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildOverlayNotification(context: Context, stopIntent: PendingIntent): Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_OVERLAY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.overlay_notification_title))
            .setContentText(context.getString(R.string.overlay_notification_text))
            .setOngoing(true)
            .setContentIntent(buildMainActivityPendingIntent(context))
            .addAction(0, "Hide Orb", stopIntent)
            .build()
    }

    fun postReminderOrTimerNotification(context: Context, id: Int, title: String, body: String) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(buildMainActivityPendingIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}

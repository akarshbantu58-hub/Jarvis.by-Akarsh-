package com.example.wakeword

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.JarvisApplication
import com.example.R
import com.example.notifications.JarvisNotificationManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class WakeWordService : Service() {
    companion object {
        private const val TAG = "WakeWordService"
        const val ACTION_START = "com.example.wakeword.START"
        const val ACTION_STOP = "com.example.wakeword.STOP"
        const val ACTION_PAUSE = "com.example.wakeword.PAUSE"
        const val ACTION_RESUME = "com.example.wakeword.RESUME"

        private val _serviceRunning = MutableStateFlow(false)
        val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

        private val _wakeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val wakeEvents: SharedFlow<Unit> = _wakeEvents.asSharedFlow()

        fun startService(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun pauseListening(context: Context) {
            if (!_serviceRunning.value) return
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_PAUSE }
            context.startService(intent)
        }

        fun resumeListening(context: Context) {
            if (!_serviceRunning.value) return
            val intent = Intent(context, WakeWordService::class.java).apply { action = ACTION_RESUME }
            context.startService(intent)
        }
    }

    private lateinit var engine: WakeWordEngine

    override fun onCreate() {
        super.onCreate()
        val app = application as JarvisApplication
        engine = app.container.wakeWordEngine
        JarvisNotificationManager.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                engine.stop()
                _serviceRunning.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                engine.pause()
                updateNotification(paused = true)
                return START_STICKY
            }
            ACTION_RESUME -> {
                engine.resume()
                updateNotification(paused = false)
                return START_STICKY
            }
            else -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "Cannot start microphone foreground service without RECORD_AUDIO")
                    _serviceRunning.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                val notification = buildNotification(paused = false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        JarvisNotificationManager.NOTIFICATION_ID_WAKEWORD,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                } else {
                    startForeground(JarvisNotificationManager.NOTIFICATION_ID_WAKEWORD, notification)
                }
                _serviceRunning.value = true
                engine.start {
                    updateNotification(paused = true)
                    _wakeEvents.tryEmit(Unit)
                }
                return START_STICKY
            }
        }
    }

    private fun updateNotification(paused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(JarvisNotificationManager.NOTIFICATION_ID_WAKEWORD, buildNotification(paused))
    }

    private fun buildNotification(paused: Boolean): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            10,
            Intent(this, WakeWordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleActionIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, WakeWordService::class.java).apply {
                action = if (paused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, JarvisNotificationManager.CHANNEL_WAKEWORD)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wakeword_notification_title))
            .setContentText(
                if (paused) "Paused while capturing or speaking command."
                else getString(R.string.wakeword_notification_text)
            )
            .setOngoing(true)
            .setContentIntent(JarvisNotificationManager.buildMainActivityPendingIntent(this))
            .addAction(0, if (paused) "Resume" else "Pause", toggleActionIntent)
            .addAction(0, "Stop Listening", stopIntent)
            .build()
    }

    override fun onDestroy() {
        engine.stop()
        _serviceRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

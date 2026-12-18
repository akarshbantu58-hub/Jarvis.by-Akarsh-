package com.example.overlay

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.notifications.JarvisNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class JarvisOverlayService : Service() {
    companion object {
        private const val TAG = "JarvisOverlayService"
        const val ACTION_SHOW = "com.example.overlay.SHOW"
        const val ACTION_HIDE = "com.example.overlay.HIDE"

        private val _isOverlayActive = MutableStateFlow(false)
        val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

        fun startOverlay(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, JarvisOverlayService::class.java).apply { action = ACTION_SHOW }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            return true
        }

        fun stopOverlay(context: Context) {
            val intent = Intent(context, JarvisOverlayService::class.java).apply { action = ACTION_HIDE }
            context.startService(intent)
        }
    }

    private lateinit var windowManager: WindowManager
    private var orbView: View? = null
    private var compactPanelView: View? = null
    private var isPanelOpen = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var orbSizeDp = 64
    private var orbOpacity = 0.92f
    private var accentColorInt = Color.parseColor("#00E5FF")

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        JarvisNotificationManager.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            removeViews()
            _isOverlayActive.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "SYSTEM_ALERT_WINDOW permission not granted.")
            _isOverlayActive.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        val hideIntent = PendingIntent.getService(
            this,
            20,
            Intent(this, JarvisOverlayService::class.java).apply { action = ACTION_HIDE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = JarvisNotificationManager.buildOverlayNotification(this, hideIntent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                JarvisNotificationManager.NOTIFICATION_ID_OVERLAY,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(JarvisNotificationManager.NOTIFICATION_ID_OVERLAY, notification)
        }

        serviceScope.launch {
            val app = application as JarvisApplication
            val settings = app.container.settingsRepository.settingsFlow.first()
            orbSizeDp = settings.overlaySizeDp
            orbOpacity = settings.overlayOpacity
            accentColorInt = when (settings.accentPreset) {
                com.example.settings.AccentPreset.CUSTOM -> settings.customAccentArgb.toInt()
                else -> settings.accentPreset.primaryHex.toInt()
            }
            showOrb()
        }
        return START_STICKY
    }

    private fun showOrb() {
        if (orbView != null) {
            removeViews()
        }
        val density = resources.displayMetrics.density
        val sizePx = (orbSizeDp * density).toInt()

        val layoutParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (240 * density).toInt()
        }

        val orbContainer = FrameLayout(this).apply {
            alpha = orbOpacity
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6040C1E"))
                setStroke((3 * density).toInt(), accentColorInt)
            }
            val label = TextView(this@JarvisOverlayService).apply {
                text = "J"
                setTextColor(accentColorInt)
                textSize = 20f
                gravity = Gravity.CENTER
            }
            addView(label, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var downTime = 0L

        orbContainer.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    downTime = System.currentTimeMillis()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layoutParams.x = initialX + (event.rawX - touchX).toInt()
                    layoutParams.y = initialY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(orbContainer, layoutParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = abs(event.rawX - touchX)
                    val dy = abs(event.rawY - touchY)
                    val duration = System.currentTimeMillis() - downTime
                    if (dx < 12 * density && dy < 12 * density) {
                        if (duration >= 650) {
                            // Long press hides overlay cleanly
                            stopOverlay(this@JarvisOverlayService)
                        } else {
                            toggleCompactPanel()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        orbView = orbContainer
        windowManager.addView(orbContainer, layoutParams)
        _isOverlayActive.value = true
    }

    private fun toggleCompactPanel() {
        if (isPanelOpen) {
            compactPanelView?.let { runCatching { windowManager.removeView(it) } }
            compactPanelView = null
            isPanelOpen = false
            return
        }

        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()
        val panelParams = WindowManager.LayoutParams(
            (310 * density).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        val app = application as JarvisApplication
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2050D1E"))
                cornerRadius = 20f * density
                setStroke((2 * density).toInt(), accentColorInt)
            }
        }

        val header = TextView(this).apply {
            text = "J.A.R.V.I.S. COMPACT CORE"
            setTextColor(accentColorInt)
            textSize = 14f
        }

        val taskStatusText = TextView(this).apply {
            val active = app.container.multiTaskEngine.activeTask.value
            text = active?.let { "Task: ${it.instruction} (${it.status})" } ?: "Ready for command."
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, (6 * density).toInt(), 0, (10 * density).toInt())
        }

        val input = EditText(this).apply {
            hint = "Command JARVIS..."
            setHintTextColor(Color.parseColor("#8CA3BA"))
            setTextColor(Color.WHITE)
            textSize = 14f
        }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (8 * density).toInt(), 0, 0)
        }

        val micBtn = Button(this).apply {
            text = "Mic"
            setOnClickListener {
                taskStatusText.text = "Listening..."
                app.container.voiceCommandEngine.startListening(
                    onResult = { spoken ->
                        input.setText(spoken)
                        serviceScope.launch {
                            taskStatusText.text = app.container.handleUserCommand(spoken)
                        }
                    },
                    onError = { err -> taskStatusText.text = err }
                )
            }
        }

        val sendBtn = Button(this).apply {
            text = "Run"
            setOnClickListener {
                val cmd = input.text?.toString()?.trim().orEmpty()
                if (cmd.isNotEmpty()) {
                    serviceScope.launch {
                        taskStatusText.text = app.container.handleUserCommand(cmd)
                    }
                }
            }
        }

        val stopTtsBtn = Button(this).apply {
            text = "Mute"
            setOnClickListener {
                app.container.ttsEngine.stop()
                taskStatusText.text = "Speech stopped."
            }
        }

        row1.addView(micBtn)
        row1.addView(sendBtn)
        row1.addView(stopTtsBtn)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (6 * density).toInt(), 0, 0)
        }

        val openBtn = Button(this).apply {
            text = "Open App"
            setOnClickListener {
                startActivity(Intent(this@JarvisOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                toggleCompactPanel()
            }
        }

        val hideOrbBtn = Button(this).apply {
            text = "Hide Orb"
            setOnClickListener { stopOverlay(this@JarvisOverlayService) }
        }

        val closeBtn = Button(this).apply {
            text = "Close"
            setOnClickListener { toggleCompactPanel() }
        }

        row2.addView(openBtn)
        row2.addView(hideOrbBtn)
        row2.addView(closeBtn)

        panel.addView(header)
        panel.addView(taskStatusText)
        panel.addView(input)
        panel.addView(row1)
        panel.addView(row2)

        compactPanelView = panel
        isPanelOpen = true
        windowManager.addView(panel, panelParams)
    }

    private fun removeViews() {
        compactPanelView?.let { runCatching { windowManager.removeView(it) } }
        compactPanelView = null
        isPanelOpen = false
        orbView?.let { runCatching { windowManager.removeView(it) } }
        orbView = null
    }

    override fun onDestroy() {
        removeViews()
        serviceScope.cancel()
        _isOverlayActive.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

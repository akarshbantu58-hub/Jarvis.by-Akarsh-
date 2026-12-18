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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.notifications.JarvisNotificationManager
import com.example.settings.AccentPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class JarvisOverlayService : Service() {
    companion object {
        private const val TAG = "JarvisOverlayService"
        const val ACTION_SHOW = "com.example.overlay.SHOW"
        const val ACTION_HIDE = "com.example.overlay.HIDE"
        const val ACTION_OPEN_PANEL = "com.example.overlay.OPEN_PANEL"

        private val _isOverlayActive = MutableStateFlow(false)
        val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

        fun startOverlay(context: Context, openPanelImmediately: Boolean = false): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                action = if (openPanelImmediately) ACTION_OPEN_PANEL else ACTION_SHOW
            }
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
    private var orbContainerView: View? = null
    private var orbCanvasView: SiriOrbOverlayView? = null
    private var compactPanelView: View? = null
    private var panelOrbView: SiriOrbOverlayView? = null
    private var voiceObserverJob: Job? = null
    private var isPanelOpen = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var orbSizeDp = 68
    private var orbOpacity = 0.95f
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

        val openImmediately = intent?.action == ACTION_OPEN_PANEL
        serviceScope.launch {
            val app = application as JarvisApplication
            val settings = app.container.settingsRepository.settingsFlow.first()
            orbSizeDp = settings.overlaySizeDp
            orbOpacity = settings.overlayOpacity
            accentColorInt = when (settings.accentPreset) {
                AccentPreset.CUSTOM -> settings.customAccentArgb.toInt()
                else -> settings.accentPreset.primaryHex.toInt()
            }
            showOrb()
            if (openImmediately && !isPanelOpen) {
                toggleCompactPanel()
            }
        }
        return START_STICKY
    }

    private fun showOrb() {
        if (orbContainerView != null) {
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
            gravity = Gravity.BOTTOM or Gravity.END
            x = (18 * density).toInt()
            y = (140 * density).toInt()
        }

        val siriOrb = SiriOrbOverlayView(this, accentColorInt)
        val container = FrameLayout(this).apply {
            alpha = orbOpacity
            addView(siriOrb, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var downTime = 0L

        container.setOnTouchListener { _, event ->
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
                    val maxX = (resources.displayMetrics.widthPixels - sizePx).coerceAtLeast(0)
                    val maxY = (resources.displayMetrics.heightPixels - sizePx - (48 * density).toInt()).coerceAtLeast(0)
                    layoutParams.x = (initialX - (event.rawX - touchX).toInt()).coerceIn(0, maxX)
                    layoutParams.y = (initialY - (event.rawY - touchY).toInt()).coerceIn(0, maxY)
                    windowManager.updateViewLayout(container, layoutParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = abs(event.rawX - touchX)
                    val dy = abs(event.rawY - touchY)
                    val duration = System.currentTimeMillis() - downTime
                    if (dx < 12 * density && dy < 12 * density) {
                        if (duration >= 600) {
                            showQuickSettingsPanel()
                        } else {
                            toggleCompactPanel()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        orbCanvasView = siriOrb
        orbContainerView = container
        windowManager.addView(container, layoutParams)
        observeVoiceLevels()
        _isOverlayActive.value = true
    }

    private fun observeVoiceLevels() {
        voiceObserverJob?.cancel()
        val app = application as JarvisApplication
        voiceObserverJob = serviceScope.launch {
            launch {
                app.container.voiceCommandEngine.isListening.collectLatest { listening ->
                    orbCanvasView?.setVoiceState(listening, app.container.voiceCommandEngine.rmsLevel.value)
                    panelOrbView?.setVoiceState(listening, app.container.voiceCommandEngine.rmsLevel.value)
                }
            }
            launch {
                app.container.voiceCommandEngine.rmsLevel.collectLatest { rms ->
                    val listening = app.container.voiceCommandEngine.isListening.value
                    orbCanvasView?.setVoiceState(listening, rms)
                    panelOrbView?.setVoiceState(listening, rms)
                }
            }
        }
    }

    private fun toggleCompactPanel() {
        if (isPanelOpen) {
            compactPanelView?.let { runCatching { windowManager.removeView(it) } }
            compactPanelView = null
            panelOrbView = null
            isPanelOpen = false
            return
        }

        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels
        val targetWidth = minOf((360 * density).toInt(), (screenWidth * 0.92f).toInt())

        val panelParams = WindowManager.LayoutParams(
            targetWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (28 * density).toInt()
        }

        val app = application as JarvisApplication
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#E60B152A"),
                    Color.parseColor("#F0040915")
                )
            ).apply {
                cornerRadius = 30f * density
                setStroke((1.5f * density).toInt(), Color.argb(125, 255, 255, 255))
            }
        }

        // Top Siri Aura Bar
        val auraBar = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accentColorInt, Color.parseColor("#2979FF"), Color.parseColor("#A855F7"))
            ).apply { cornerRadius = 6f * density }
        }
        panel.addView(auraBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (4 * density).toInt()
        ))

        // Header Row with Siri Orb + Status
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * density).toInt(), 0, (6 * density).toInt())
        }
        val miniOrb = SiriOrbOverlayView(this, accentColorInt)
        panelOrbView = miniOrb
        headerRow.addView(miniOrb, LinearLayout.LayoutParams((46 * density).toInt(), (46 * density).toInt()))

        val headerCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((10 * density).toInt(), 0, 0, 0)
        }
        val titleView = TextView(this).apply {
            text = "J.A.R.V.I.S. ASSISTANT"
            setTextColor(accentColorInt)
            textSize = 13f
        }
        val statusText = TextView(this).apply {
            val active = app.container.multiTaskEngine.activeTask.value
            text = active?.let { "${it.targetApp}: ${it.currentStepTitle}" }
                ?: "How can I help? Tap Mic or type a tap/search command."
            setTextColor(Color.parseColor("#E6F1FF"))
            textSize = 13f
        }
        headerCol.addView(titleView)
        headerCol.addView(statusText)
        headerRow.addView(headerCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(headerRow)

        val input = EditText(this).apply {
            hint = "e.g. Tap Search, Search GTA 6 on YouTube..."
            setHintTextColor(Color.parseColor("#7D97B4"))
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        panel.addView(input)

        // Quick Siri-like Virtual Tap & Search Chips
        val quickScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, (4 * density).toInt(), 0, (8 * density).toInt())
        }
        val chipsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val quickActions = listOf(
            "Tap Search" to "tap search",
            "Read Screen" to "read my screen",
            "Scroll Down" to "scroll down",
            "Go Back" to "go back",
            "Go Home" to "go home"
        )
        quickActions.forEach { (label, cmd) ->
            val chip = styledActionButton(label, density, primary = false).apply {
                setOnClickListener {
                    serviceScope.launch {
                        statusText.text = app.container.handleUserCommand(cmd, speakReply = true)
                    }
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * density).toInt() }
            chipsRow.addView(chip, lp)
        }
        quickScroll.addView(chipsRow)
        panel.addView(quickScroll)

        // Primary Controls Row
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (4 * density).toInt(), 0, 0)
        }

        val micBtn = styledActionButton("Speak", density, primary = true).apply {
            setOnClickListener {
                statusText.text = "Listening..."
                app.container.voiceCommandEngine.startListening(
                    onResult = { spoken ->
                        input.setText(spoken)
                        serviceScope.launch {
                            statusText.text = app.container.handleUserCommand(spoken)
                        }
                    },
                    onError = { err -> statusText.text = err }
                )
            }
        }

        val sendBtn = styledActionButton("Execute", density, primary = false).apply {
            setOnClickListener {
                val cmd = input.text?.toString()?.trim().orEmpty()
                if (cmd.isNotEmpty()) {
                    serviceScope.launch {
                        statusText.text = app.container.handleUserCommand(cmd)
                    }
                }
            }
        }

        val stopTtsBtn = styledActionButton("Mute", density, primary = false).apply {
            setOnClickListener {
                app.container.ttsEngine.stop()
                statusText.text = "Speech stopped."
            }
        }

        val weightLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (6 * density).toInt()
        }
        row1.addView(micBtn, weightLp)
        row1.addView(sendBtn, weightLp)
        row1.addView(stopTtsBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row1)

        // Secondary Row
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (6 * density).toInt(), 0, 0)
        }

        val openBtn = styledActionButton("Full HUD", density, primary = false).apply {
            setOnClickListener {
                startActivity(Intent(this@JarvisOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                toggleCompactPanel()
            }
        }
        val hideOrbBtn = styledActionButton("Hide Orb", density, primary = false).apply {
            setOnClickListener { stopOverlay(this@JarvisOverlayService) }
        }
        val closeBtn = styledActionButton("Minimize", density, primary = false).apply {
            setOnClickListener { toggleCompactPanel() }
        }
        row2.addView(openBtn, weightLp)
        row2.addView(hideOrbBtn, weightLp)
        row2.addView(closeBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row2)

        compactPanelView = panel
        isPanelOpen = true
        windowManager.addView(panel, panelParams)
    }

    private fun showQuickSettingsPanel() {
        if (isPanelOpen) {
            toggleCompactPanel()
        }
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels
        val targetWidth = minOf((320 * density).toInt(), (screenWidth * 0.88f).toInt())

        val params = WindowManager.LayoutParams(
            targetWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (32 * density).toInt()
        }

        val app = application as JarvisApplication
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#EB0B152A"),
                    Color.parseColor("#F5040915")
                )
            ).apply {
                cornerRadius = 28f * density
                setStroke((1.5f * density).toInt(), Color.argb(135, 255, 255, 255))
            }
        }

        val title = TextView(this).apply {
            text = "JARVIS QUICK SETTINGS"
            setTextColor(accentColorInt)
            textSize = 13f
            setPadding(0, 0, 0, (10 * density).toInt())
        }
        panel.addView(title)

        val btnLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = (8 * density).toInt() }

        panel.addView(styledActionButton("Open Full-Screen Voice HUD", density, primary = true).apply {
            setOnClickListener {
                startActivity(Intent(this@JarvisOverlayService, com.example.SiriInvocationActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
                toggleCompactPanel()
            }
        }, btnLp)

        panel.addView(styledActionButton("Toggle Hands-Free Wake Service", density, primary = false).apply {
            setOnClickListener {
                val running = com.example.wakeword.WakeWordService.serviceRunning.value
                if (running) com.example.wakeword.WakeWordService.stopService(this@JarvisOverlayService)
                else com.example.wakeword.WakeWordService.startService(this@JarvisOverlayService)
                toggleCompactPanel()
            }
        }, btnLp)

        panel.addView(styledActionButton("Open Main App", density, primary = false).apply {
            setOnClickListener {
                startActivity(Intent(this@JarvisOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                toggleCompactPanel()
            }
        }, btnLp)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val halfLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (6 * density).toInt()
        }
        row.addView(styledActionButton("Hide Orb", density, primary = false).apply {
            setOnClickListener { stopOverlay(this@JarvisOverlayService) }
        }, halfLp)
        row.addView(styledActionButton("Close", density, primary = false).apply {
            setOnClickListener { toggleCompactPanel() }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row)

        compactPanelView = panel
        isPanelOpen = true
        windowManager.addView(panel, params)
    }

    private fun styledActionButton(label: String, density: Float, primary: Boolean): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(if (primary) Color.parseColor("#020612") else Color.WHITE)
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 14f * density
                setColor(if (primary) accentColorInt else Color.parseColor("#18294A"))
                if (!primary) setStroke((1 * density).toInt(), Color.argb(90, 0, 229, 255))
            }
        }
    }

    private fun removeViews() {
        voiceObserverJob?.cancel()
        compactPanelView?.let { runCatching { windowManager.removeView(it) } }
        compactPanelView = null
        panelOrbView = null
        isPanelOpen = false
        orbContainerView?.let { runCatching { windowManager.removeView(it) } }
        orbContainerView = null
        orbCanvasView = null
    }

    override fun onDestroy() {
        removeViews()
        serviceScope.cancel()
        _isOverlayActive.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

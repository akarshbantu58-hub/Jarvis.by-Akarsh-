package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.overlay.SiriOrbOverlayView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class JarvisVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Log.d("JarvisVoiceInteraction", "VoiceInteractionService ready as system default assistant.")
    }
}

class JarvisVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return JarvisVoiceInteractionSession(this)
    }
}

class JarvisVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var statusView: TextView
    private lateinit var inputField: EditText
    private lateinit var siriOrb: SiriOrbOverlayView
    private var voiceJob: Job? = null
    private val accentColor = Color.parseColor("#00E5FF")

    override fun onCreateContentView(): View {
        val density = context.resources.displayMetrics.density
        val pad = (18 * density).toInt()
        val app = context.applicationContext as JarvisApplication

        val backdrop = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#8802050D"))
            setOnClickListener { hide() }
        }

        val sheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            isClickable = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#E60B152A"),
                    Color.parseColor("#F5050B18")
                )
            ).apply {
                cornerRadii = floatArrayOf(
                    30f * density, 30f * density,
                    30f * density, 30f * density,
                    0f, 0f, 0f, 0f
                )
                setStroke((1.5 * density).toInt(), Color.argb(125, 255, 255, 255))
            }
        }

        // Top Siri-like iridescent indicator strip
        val auraStrip = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accentColor, Color.parseColor("#2979FF"), Color.parseColor("#A855F7"), Color.parseColor("#EC4899"))
            ).apply { cornerRadius = 8f * density }
        }
        sheet.addView(auraStrip, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (5 * density).toInt()
        ))

        // Animated Siri Orb + Header
        val orbRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (14 * density).toInt(), 0, (10 * density).toInt())
        }
        siriOrb = SiriOrbOverlayView(context, accentColor)
        orbRow.addView(siriOrb, LinearLayout.LayoutParams((62 * density).toInt(), (62 * density).toInt()))

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * density).toInt(), 0, 0, 0)
        }
        val title = TextView(context).apply {
            text = "J.A.R.V.I.S. • SYSTEM ASSISTANT"
            setTextColor(accentColor)
            textSize = 13f
        }
        statusView = TextView(context).apply {
            text = "Listening... Say a command, tap, or search."
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(0, (4 * density).toInt(), 0, 0)
        }
        titleCol.addView(title)
        titleCol.addView(statusView)
        orbRow.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        sheet.addView(orbRow)

        inputField = EditText(context).apply {
            hint = "Ask JARVIS, tap a button, or search..."
            setHintTextColor(Color.parseColor("#7D97B4"))
            setTextColor(Color.WHITE)
            textSize = 15f
        }
        sheet.addView(inputField)

        // Quick Virtual Tap / Search Suggestions
        val quickScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, (6 * density).toInt(), 0, (10 * density).toInt())
        }
        val chipsRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "Tap Search" to "tap search",
            "Read Screen" to "read my screen",
            "Search YouTube" to "open YouTube and search for latest tech",
            "Scroll Down" to "scroll down",
            "Go Home" to "go home"
        ).forEach { (label, cmd) ->
            val chip = styledBtn(label, density, primary = false).apply {
                setOnClickListener { executeQuery(app, cmd) }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * density).toInt() }
            chipsRow.addView(chip, lp)
        }
        quickScroll.addView(chipsRow)
        sheet.addView(quickScroll)

        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (4 * density).toInt(), 0, (8 * density).toInt())
        }
        val lpWeight = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (6 * density).toInt()
        }

        val micBtn = styledBtn("Speak", density, primary = true).apply {
            setOnClickListener { startVoiceCapture(app) }
        }
        val runBtn = styledBtn("Run", density, primary = false).apply {
            setOnClickListener {
                val cmd = inputField.text?.toString()?.trim().orEmpty()
                if (cmd.isNotEmpty()) executeQuery(app, cmd)
            }
        }
        val openAppBtn = styledBtn("Full HUD", density, primary = false).apply {
            setOnClickListener {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                hide()
            }
        }
        val closeBtn = styledBtn("Close", density, primary = false).apply {
            setOnClickListener { hide() }
        }

        actionsRow.addView(micBtn, lpWeight)
        actionsRow.addView(runBtn, lpWeight)
        actionsRow.addView(openAppBtn, lpWeight)
        actionsRow.addView(closeBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        sheet.addView(actionsRow)

        backdrop.addView(
            sheet,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        voiceJob = scope.launch {
            launch {
                app.container.voiceCommandEngine.isListening.collectLatest { listening ->
                    siriOrb.setVoiceState(listening, app.container.voiceCommandEngine.rmsLevel.value)
                }
            }
            launch {
                app.container.voiceCommandEngine.rmsLevel.collectLatest { rms ->
                    siriOrb.setVoiceState(app.container.voiceCommandEngine.isListening.value, rms)
                }
            }
            launch {
                app.container.voiceCommandEngine.partialText.collectLatest { partial ->
                    if (partial.isNotBlank()) {
                        statusView.text = "\"$partial\""
                    }
                }
            }
        }

        return backdrop
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val app = context.applicationContext as JarvisApplication
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoiceCapture(app)
        } else {
            statusView.text = "Ready. Type a command or grant Microphone in JARVIS Permissions."
        }
    }

    private fun startVoiceCapture(app: JarvisApplication) {
        statusView.text = "Listening..."
        app.container.voiceCommandEngine.startListening(
            onResult = { transcript ->
                inputField.setText(transcript)
                executeQuery(app, transcript)
            },
            onError = { err ->
                statusView.text = err
            }
        )
    }

    private fun executeQuery(app: JarvisApplication, query: String) {
        statusView.text = "Processing: $query"
        scope.launch {
            val response = app.container.handleUserCommand(query, speakReply = true)
            statusView.text = response
        }
    }

    private fun styledBtn(label: String, density: Float, primary: Boolean): Button {
        return Button(context).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(if (primary) Color.parseColor("#020612") else Color.WHITE)
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 14f * density
                setColor(if (primary) accentColor else Color.parseColor("#18294A"))
                if (!primary) setStroke((1 * density).toInt(), Color.argb(90, 0, 229, 255))
            }
        }
    }

    override fun onDestroy() {
        voiceJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}

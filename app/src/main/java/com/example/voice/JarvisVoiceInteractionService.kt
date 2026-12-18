package com.example.voice

import android.content.Context
import android.content.Intent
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
import android.widget.LinearLayout
import android.widget.TextView
import com.example.JarvisApplication
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class JarvisVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Log.d("JarvisVoiceInteraction", "VoiceInteractionService ready as system assistant.")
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

    override fun onCreateContentView(): View {
        val density = context.resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE040B1A"))
                cornerRadius = 24f * density
                setStroke((2 * density).toInt(), Color.parseColor("#00E5FF"))
            }
        }

        val title = TextView(context).apply {
            text = "J.A.R.V.I.S. SYSTEM ASSISTANT"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 15f
        }

        statusView = TextView(context).apply {
            text = "System assistant session active. Speak or enter a command."
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(0, (8 * density).toInt(), 0, (12 * density).toInt())
        }

        inputField = EditText(context).apply {
            hint = "Ask JARVIS or issue a multi-step command..."
            setHintTextColor(Color.parseColor("#8CA3BA"))
            setTextColor(Color.WHITE)
        }

        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, (10 * density).toInt(), 0, 0)
        }

        val app = context.applicationContext as JarvisApplication
        val micBtn = Button(context).apply {
            text = "Speak"
            setOnClickListener {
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
        }

        val runBtn = Button(context).apply {
            text = "Run"
            setOnClickListener {
                val cmd = inputField.text?.toString()?.trim().orEmpty()
                if (cmd.isNotEmpty()) executeQuery(app, cmd)
            }
        }

        val openAppBtn = Button(context).apply {
            text = "Full HUD"
            setOnClickListener {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                hide()
            }
        }

        val closeBtn = Button(context).apply {
            text = "Close"
            setOnClickListener { hide() }
        }

        actionsRow.addView(micBtn)
        actionsRow.addView(runBtn)
        actionsRow.addView(openAppBtn)
        actionsRow.addView(closeBtn)

        root.addView(title)
        root.addView(statusView)
        root.addView(inputField)
        root.addView(actionsRow)
        return root
    }

    private fun executeQuery(app: JarvisApplication, query: String) {
        statusView.text = "Processing: $query"
        scope.launch {
            val response = app.container.handleUserCommand(query)
            statusView.text = response
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

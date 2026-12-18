package com.example.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.sin

/**
 * Custom hardware-friendly Canvas View rendering a Siri-inspired holographic
 * iridescent energy orb with glowing multi-spectrum cyan/cobalt/violet rings
 * and audio-reactive pulse.
 */
class SiriOrbOverlayView(
    context: Context,
    private val accentColor: Int = Color.parseColor("#00E5FF")
) : View(context) {

    private var phase = 0f
    private var voiceLevel = 0f
    private var isListening = false

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val innerCorePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val shaderMatrix = Matrix()

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    fun setVoiceState(listening: Boolean, level: Float = 0f) {
        isListening = listening
        voiceLevel = level.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (minOf(width, height) / 2f) * 0.90f
        if (r <= 2f) return

        val reactiveBoost = if (isListening) 0.12f + (voiceLevel * 0.18f) else 0.04f

        // 1. Ambient Siri aurora glow
        glowPaint.shader = RadialGradient(
            cx,
            cy,
            r * (1f + reactiveBoost),
            intArrayOf(
                Color.argb(210, 0, 229, 255),
                Color.argb(145, 59, 130, 246),
                Color.argb(110, 168, 85, 247),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.18f, 0.50f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, glowPaint)

        // 2. Dark obsidian glass backing
        innerCorePaint.shader = null
        innerCorePaint.color = Color.parseColor("#E6040917")
        canvas.drawCircle(cx, cy, r * 0.78f, innerCorePaint)

        // 3. Swirling iridescent Siri ring
        val sweepColors = intArrayOf(
            accentColor,
            Color.parseColor("#2979FF"),
            Color.parseColor("#A855F7"),
            Color.parseColor("#EC4899"),
            accentColor
        )
        val sweep = SweepGradient(cx, cy, sweepColors, null)
        shaderMatrix.setRotate(phase, cx, cy)
        sweep.setLocalMatrix(shaderMatrix)
        ringPaint.shader = sweep
        ringPaint.strokeWidth = r * 0.13f
        canvas.drawCircle(cx, cy, r * 0.78f, ringPaint)

        // 4. Inner swirling waveform ring
        val waveRadius = r * (0.46f + (if (isListening) voiceLevel * 0.14f else 0.04f * sin(Math.toRadians(phase * 2.0)).toFloat()))
        wavePaint.color = if (isListening) Color.parseColor("#67E8F9") else accentColor
        wavePaint.strokeWidth = r * 0.06f
        canvas.drawCircle(cx, cy, waveRadius, wavePaint)

        // 5. Luminous central core dot
        innerCorePaint.shader = RadialGradient(
            cx,
            cy,
            r * 0.36f,
            intArrayOf(
                Color.WHITE,
                accentColor,
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 0.36f, innerCorePaint)
    }
}

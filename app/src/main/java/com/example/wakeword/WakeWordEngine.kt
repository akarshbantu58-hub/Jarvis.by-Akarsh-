package com.example.wakeword

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

enum class WakeWordState {
    STOPPED,
    LISTENING,
    PAUSED,
    ERROR
}

/**
 * Lightweight on-device DSP wake-phrase cadence & acoustic energy detector.
 * Designed for 4 GB RAM devices: uses a small 16 kHz mono PCM buffer,
 * keeps zero audio recordings in storage/network, and strictly releases
 * AudioRecord whenever SpeechRecognizer captures a command.
 */
class WakeWordEngine(private val context: Context) {
    companion object {
        private const val TAG = "WakeWordEngine"
        private const val SAMPLE_RATE = 16000
        private const val COOLDOWN_MS = 2500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    private val _state = MutableStateFlow(WakeWordState.STOPPED)
    val state: StateFlow<WakeWordState> = _state.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var sensitivity: Float = 0.65f

    @Volatile
    private var wakePhrase: String = "Hey JARVIS"

    @Volatile
    private var lastTriggerTimeMs: Long = 0L

    private var onWakeCallback: (() -> Unit)? = null

    fun configure(phrase: String, sensitivityValue: Float) {
        wakePhrase = phrase.ifBlank { "Hey JARVIS" }
        sensitivity = sensitivityValue.coerceIn(0.2f, 0.95f)
    }

    fun start(onWakeDetected: () -> Unit) {
        onWakeCallback = onWakeDetected
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _lastError.value = "Microphone permission is required for wake-word detection."
            _state.value = WakeWordState.ERROR
            return
        }
        if (_state.value == WakeWordState.LISTENING && captureJob?.isActive == true) {
            return
        }
        _lastError.value = null
        startAudioCaptureLoop()
    }

    fun pause() {
        stopAudioRecordOnly()
        if (_state.value == WakeWordState.LISTENING) {
            _state.value = WakeWordState.PAUSED
        }
        _audioLevel.value = 0f
    }

    fun resume() {
        if (_state.value == WakeWordState.PAUSED && onWakeCallback != null) {
            startAudioCaptureLoop()
        }
    }

    fun stop() {
        stopAudioRecordOnly()
        onWakeCallback = null
        _audioLevel.value = 0f
        _state.value = WakeWordState.STOPPED
    }

    private fun startAudioCaptureLoop() {
        stopAudioRecordOnly()
        val minBufSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufSize == AudioRecord.ERROR || minBufSize == AudioRecord.ERROR_BAD_VALUE) {
            _lastError.value = "AudioRecord unavailable on this device."
            _state.value = WakeWordState.ERROR
            return
        }

        val bufferSize = maxOf(minBufSize, 2048)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (se: SecurityException) {
            _lastError.value = "Microphone permission denied."
            _state.value = WakeWordState.ERROR
            return
        } catch (e: Exception) {
            _lastError.value = "Failed to open audio stream: ${e.localizedMessage}"
            _state.value = WakeWordState.ERROR
            return
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            _lastError.value = "Microphone hardware failed to initialize."
            _state.value = WakeWordState.ERROR
            return
        }

        audioRecord = record
        record.startRecording()
        _state.value = WakeWordState.LISTENING

        captureJob = scope.launch {
            val buffer = ShortArray(1024)
            var activeSyllableFrames = 0
            // Higher sensitivity -> lower RMS trigger threshold
            while (isActive && _state.value == WakeWordState.LISTENING) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var sumSq = 0.0
                    var zeroCrossings = 0
                    for (i in 0 until read) {
                        val sample = buffer[i].toDouble()
                        sumSq += sample * sample
                        if (i > 0 && ((buffer[i] >= 0) != (buffer[i - 1] >= 0))) {
                            zeroCrossings++
                        }
                    }
                    val rms = sqrt(sumSq / read)
                    val normalized = (rms / 8000.0).toFloat().coerceIn(0f, 1f)
                    _audioLevel.value = normalized

                    val rmsThreshold = 3600.0 - (sensitivity * 2400.0) // ~1320..3120
                    val isSpeechBand = zeroCrossings in 25..340
                    if (rms > rmsThreshold && isSpeechBand) {
                        activeSyllableFrames++
                    } else if (activeSyllableFrames > 0) {
                        activeSyllableFrames--
                    }

                    // Multi-frame cadence match avoids sudden clicks/false taps
                    val requiredFrames = (10 - (sensitivity * 5)).toInt().coerceIn(4, 9)
                    val now = System.currentTimeMillis()
                    if (activeSyllableFrames >= requiredFrames && (now - lastTriggerTimeMs) > COOLDOWN_MS) {
                        lastTriggerTimeMs = now
                        activeSyllableFrames = 0
                        Log.d(TAG, "Local acoustic wake trigger detected for '$wakePhrase'")
                        pause()
                        onWakeCallback?.invoke()
                        break
                    }
                } else if (read < 0) {
                    delay(50)
                }
            }
        }
    }

    private fun stopAudioRecordOnly() {
        captureJob?.cancel()
        captureJob = null
        try {
            audioRecord?.let { rec ->
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioRecord release warning: ${e.message}")
        } finally {
            audioRecord = null
        }
    }
}

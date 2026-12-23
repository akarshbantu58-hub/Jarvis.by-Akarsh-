package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.wakeword.WakeWordService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VoiceCommandEngine(private val context: Context) {
    companion object {
        private const val TAG = "VoiceCommandEngine"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var activeSessionId: Long = 0L

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        languageTag: String = "en-IN",
        onResult: (String) -> Unit,
        onError: (String) -> Unit = {},
        onNoMatch: (String) -> Unit = {}
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val msg = "Microphone permission is missing. Grant Microphone access to speak."
            _lastError.value = msg
            onError(msg)
            return
        }
        if (!isRecognitionAvailable()) {
            val msg = "On-device or system SpeechRecognizer service is unavailable on this device."
            _lastError.value = msg
            onError(msg)
            return
        }

        // Strict mutual exclusion: pause WakeWordService mic capture before opening SpeechRecognizer
        WakeWordService.pauseListening(context)

        mainHandler.post {
            try {
                val sessionId = ++activeSessionId
                var sessionFinished = false
                var bestPartial = ""

                runCatching { speechRecognizer?.cancel() }
                runCatching { speechRecognizer?.destroy() }
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (sessionId != activeSessionId) return
                        _isListening.value = true
                        _partialText.value = ""
                        _lastError.value = null
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        if (sessionId != activeSessionId) return
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _rmsLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        if (sessionId != activeSessionId) return
                        _isListening.value = false
                        _rmsLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        if (sessionId != activeSessionId || sessionFinished) return
                        sessionFinished = true
                        _isListening.value = false
                        _rmsLevel.value = 0f

                        // Recover valid partial speech if recognizer failed only at finalization
                        val isBenignNoSpeech = error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        if (isBenignNoSpeech && bestPartial.isNotBlank()) {
                            Log.i(TAG, "Recovered partial transcript after error $error")
                            _lastError.value = null
                            _partialText.value = bestPartial
                            onResult(bestPartial)
                            return
                        }

                        val msg = mapSpeechError(error)
                        if (isBenignNoSpeech || error == SpeechRecognizer.ERROR_CLIENT) {
                            _lastError.value = null
                            Log.i(TAG, "SpeechRecognizer ended without match ($error): $msg")
                            onNoMatch(msg)
                        } else {
                            _lastError.value = msg
                            Log.w(TAG, "SpeechRecognizer error: $msg ($error)")
                            onError(msg)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        if (sessionId != activeSessionId || sessionFinished) return
                        sessionFinished = true
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val transcript = matches?.firstOrNull()?.trim().orEmpty().ifBlank { bestPartial }
                        _partialText.value = transcript
                        if (transcript.isNotEmpty()) {
                            _lastError.value = null
                            onResult(transcript)
                        } else {
                            val msg = "Didn't catch that — tap the mic and try again."
                            _lastError.value = null
                            onNoMatch(msg)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (sessionId != activeSessionId) return
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotBlank()) {
                            bestPartial = partial
                            _partialText.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                val msg = "Failed to start voice recognition: ${e.localizedMessage}"
                _lastError.value = msg
                onError(msg)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    fun destroy() {
        mainHandler.post {
            activeSessionId++
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
        SpeechRecognizer.ERROR_CLIENT -> "Voice session cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
        SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network timeout."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap the mic and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy — please try again."
        SpeechRecognizer.ERROR_SERVER -> "Speech service server error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected — tap the mic to try again."
        else -> "Speech recognition error ($code)."
    }
}

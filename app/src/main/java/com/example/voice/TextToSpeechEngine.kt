package com.example.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class TextToSpeechEngine(context: Context) {
    companion object {
        private const val TAG = "TextToSpeechEngine"
    }

    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<String>>(listOf("Default"))
    val availableVoices: StateFlow<List<String>> = _availableVoices.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var pendingOnDone: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                _lastError.value = null
                refreshVoices()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        pendingOnDone?.invoke()
                        pendingOnDone = null
                    }

                    @Deprecated("Deprecated in API 21")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        _lastError.value = "Speech synthesis error."
                        pendingOnDone?.invoke()
                        pendingOnDone = null
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        _lastError.value = "Speech synthesis failed (code $errorCode)."
                        pendingOnDone?.invoke()
                        pendingOnDone = null
                    }
                })
            } else {
                _lastError.value = "Text-to-Speech engine unavailable (status $status)."
                Log.e(TAG, "TTS initialization failed: $status")
            }
        }
    }

    private fun refreshVoices() {
        val voices = runCatching {
            tts?.voices
                ?.filter { !it.isNetworkConnectionRequired }
                ?.map { it.name }
                ?.distinct()
                ?.sorted()
                ?.take(20)
                ?: emptyList()
        }.getOrDefault(emptyList())
        _availableVoices.value = listOf("Default") + voices
    }

    fun speak(
        text: String,
        languageCode: String = "en-IN",
        speed: Float = 1.0f,
        volume: Float = 0.9f,
        voiceName: String = "Default",
        onDone: (() -> Unit)? = null
    ) {
        val cleanText = text
            .replace("[Sample AI Response]", "")
            .replace("[Sample AI Response —", "")
            .trim()
        if (cleanText.isEmpty()) {
            onDone?.invoke()
            return
        }
        val engine = tts
        if (!isInitialized || engine == null) {
            _lastError.value = "TTS engine not ready yet."
            onDone?.invoke()
            return
        }
        val locale = Locale.forLanguageTag(languageCode)
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.ENGLISH)
        }
        engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))

        if (voiceName != "Default") {
            engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
        }

        pendingOnDone = onDone
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1.0f))
        }
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
    }

    fun stop() {
        pendingOnDone = null
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        pendingOnDone = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
        _isSpeaking.value = false
    }
}

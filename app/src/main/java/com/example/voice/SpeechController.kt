package com.example.voice

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates sentence-level offline neural speech generation with bounded queueing,
 * AudioTrack playback, audio-reactive visualizer level emission, immediate cancellation,
 * and strict separation from online chat (no silent fallback to Google/Samsung TTS).
 */
class SpeechController(
    private val voiceEngine: JarvisVoiceEngine,
    private val modelManager: VoiceModelManager,
    private val audioPlayer: AudioPlayer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeSpeechJob: Job? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _currentSentence = MutableStateFlow("")
    val currentSentence: StateFlow<String> = _currentSentence.asStateFlow()

    private val _lastSpeechError = MutableStateFlow<String?>(null)
    val lastSpeechError: StateFlow<String?> = _lastSpeechError.asStateFlow()

    val audioLevel: StateFlow<Float> = audioPlayer.audioLevel

    fun speak(
        text: String,
        settings: VoiceSettings,
        onError: ((String) -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        stop()
        val sentences = splitIntoSentences(text).take(MAX_QUEUED_SENTENCES)
        if (sentences.isEmpty()) {
            onDone?.invoke()
            return
        }
        _lastSpeechError.value = null

        activeSpeechJob = scope.launch {
            if (!voiceEngine.isReady()) {
                val initRes = voiceEngine.initialize(settings)
                if (initRes.isFailure) {
                    val msg = initRes.exceptionOrNull()?.localizedMessage
                        ?: "Offline neural voice model is not ready."
                    _lastSpeechError.value = msg
                    _isSpeaking.value = false
                    onError?.invoke(msg)
                    onDone?.invoke()
                    return@launch
                }
            }

            _isSpeaking.value = true
            try {
                for ((idx, sentence) in sentences.withIndex()) {
                    _currentSentence.value = sentence
                    val chunkRes = voiceEngine.synthesize(
                        text = sentence,
                        speed = settings.speakingRate,
                        speakerId = 0
                    )
                    val chunk = chunkRes.getOrElse { err ->
                        val msg = err.localizedMessage ?: "Offline voice synthesis failed."
                        _lastSpeechError.value = msg
                        onError?.invoke(msg)
                        return@launch
                    }
                    audioPlayer.playPcmFloat(
                        samples = chunk.samples,
                        sampleRateHz = chunk.sampleRateHz,
                        volume = settings.volume,
                        pitchFactor = settings.pitchFactor
                    )
                    if (idx < sentences.lastIndex && settings.sentencePauseMs > 0L) {
                        delay(settings.sentencePauseMs.coerceIn(0L, 600L))
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Audio playback error."
                _lastSpeechError.value = msg
                onError?.invoke(msg)
            } finally {
                _currentSentence.value = ""
                _isSpeaking.value = false
                onDone?.invoke()
            }
        }
    }

    fun previewVoice(settings: VoiceSettings, onError: (String) -> Unit) {
        speak(
            text = "Systems nominal. I am JARVIS, operating entirely offline using your local neural voice model.",
            settings = settings,
            onError = onError
        )
    }

    fun stop() {
        activeSpeechJob?.cancel()
        activeSpeechJob = null
        audioPlayer.stop()
        _currentSentence.value = ""
        _isSpeaking.value = false
    }

    suspend fun release() {
        stop()
        audioPlayer.release()
        voiceEngine.release()
    }

    fun isModelInstalled(): Boolean = modelManager.status.value == VoiceModelStatus.READY

    companion object {
        private const val MAX_QUEUED_SENTENCES = 18

        internal fun splitIntoSentences(rawText: String): List<String> {
            val cleaned = rawText
                .replace(Regex("[*_`#]+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isEmpty()) return emptyList()
            return cleaned.split(Regex("(?<=[.!?])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .flatMap { chunk ->
                    if (chunk.length <= 240) listOf(chunk)
                    else chunk.chunked(220).map { it.trim() }.filter { it.isNotEmpty() }
                }
        }
    }
}

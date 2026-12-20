package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Plays synthesized PCM float audio through Android AudioTrack with:
 * - Audio focus request / abandonment (API 26+)
 * - Real-time RMS audio level emission for UI visualizers (never random fake animation)
 * - Immediate cancellation and safe resource cleanup
 * - Volume and subtle playback-rate/pitch control where supported
 */
class AudioPlayer(context: Context) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var activeTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null
    private val cancelled = AtomicBoolean(false)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    suspend fun playPcmFloat(
        samples: FloatArray,
        sampleRateHz: Int,
        volume: Float = 0.95f,
        pitchFactor: Float = 1.0f
    ) = withContext(Dispatchers.IO) {
        if (samples.isEmpty() || sampleRateHz <= 0) return@withContext
        cancelled.set(false)

        val pcm16 = convertFloatToPcm16(samples)
        val effectiveRate = (sampleRateHz * pitchFactor.coerceIn(0.82f, 1.18f)).toInt()
            .coerceIn(8000, 48000)

        val minBufBytes = AudioTrack.getMinBufferSize(
            effectiveRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(effectiveRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val focusAcquired = requestAudioFocus(attrs)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBufBytes.coerceAtLeast(effectiveRate / 4 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()

        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
            track?.release()
            if (focusAcquired) abandonAudioFocus()
            throw IllegalStateException("AudioTrack failed to initialize for ${effectiveRate}Hz speech playback.")
        }

        activeTrack = track
        _isPlaying.value = true
        try {
            track.setVolume(volume.coerceIn(0.05f, 1.0f))
            track.play()

            val chunkShorts = 1024
            var offset = 0
            while (offset < pcm16.size && !cancelled.get()) {
                val count = minOf(chunkShorts, pcm16.size - offset)
                _audioLevel.value = computeNormalizedRms(pcm16, offset, count)
                val written = track.write(pcm16, offset, count, AudioTrack.WRITE_BLOCKING)
                if (written < 0) break
                offset += written
            }
        } catch (ce: CancellationException) {
            cancelled.set(true)
            throw ce
        } finally {
            _audioLevel.value = 0f
            _isPlaying.value = false
            runCatching {
                track.pause()
                track.flush()
                track.stop()
            }
            runCatching { track.release() }
            if (activeTrack === track) activeTrack = null
            if (focusAcquired) abandonAudioFocus()
        }
    }

    fun stop() {
        cancelled.set(true)
        _audioLevel.value = 0f
        _isPlaying.value = false
        activeTrack?.let { track ->
            runCatching {
                track.pause()
                track.flush()
                track.stop()
            }
        }
    }

    fun release() {
        stop()
        activeTrack = null
    }

    private fun requestAudioFocus(attrs: AudioAttributes): Boolean {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    stop()
                }
            }
            .build()
        focusRequest = req
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    companion object {
        internal fun convertFloatToPcm16(samples: FloatArray): ShortArray {
            val out = ShortArray(samples.size)
            for (i in samples.indices) {
                val clamped = samples[i].coerceIn(-1.0f, 1.0f)
                out[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        internal fun computeNormalizedRms(pcm: ShortArray, offset: Int, count: Int): Float {
            if (count <= 0) return 0f
            var sumSq = 0.0
            for (i in offset until offset + count) {
                val norm = pcm[i] / 32768.0
                sumSq += norm * norm
            }
            val rms = sqrt(sumSq / count).toFloat()
            return (rms * 3.2f).coerceIn(0f, 1f)
        }
    }
}

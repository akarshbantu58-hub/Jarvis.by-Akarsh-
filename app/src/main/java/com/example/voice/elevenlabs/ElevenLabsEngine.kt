package com.example.voice.elevenlabs

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class VoiceCacheManager(context: Context) {
    private val cacheDir = File(context.cacheDir, "elevenlabs_audio").apply { mkdirs() }

    fun fileFor(text: String, config: ElevenLabsConfig): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${config.voiceId}|${config.modelId}|${config.outputFormat}|$text".toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        val ext = if (config.outputFormat.startsWith("pcm")) "pcm" else "mp3"
        return File(cacheDir, "$digest.$ext")
    }

    fun getCached(text: String, config: ElevenLabsConfig): File? {
        val file = fileFor(text, config)
        return if (file.exists() && file.length() > 128L) file else null
    }

    fun clear() {
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}

class AudioStreamingEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    suspend fun synthesizeToFile(
        apiKey: String,
        text: String,
        config: ElevenLabsConfig,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key is not configured."))
        }
        val endpoint = if (config.streamingEnabled) {
            "https://api.elevenlabs.io/v1/text-to-speech/${config.voiceId}/stream?output_format=${config.outputFormat}"
        } else {
            "https://api.elevenlabs.io/v1/text-to-speech/${config.voiceId}?output_format=${config.outputFormat}"
        }
        val bodyJson = JSONObject()
            .put("text", text)
            .put("model_id", config.modelId)
            .put(
                "voice_settings",
                JSONObject()
                    .put("stability", config.stability.toDouble())
                    .put("similarity_boost", config.similarityBoost.toDouble())
                    .put("speed", config.speed.toDouble())
            )
            .toString()

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("xi-api-key", apiKey)
            .addHeader("Accept", "audio/mpeg")
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty().take(200)
                    val safeMsg = ElevenLabsCatalog.redactSecret("HTTP ${response.code}: $err", apiKey)
                    throw IllegalStateException(safeMsg)
                }
                val stream = response.body?.byteStream()
                    ?: throw IllegalStateException("Empty audio stream received.")
                outputFile.outputStream().use { out ->
                    stream.copyTo(out)
                }
            }
            outputFile
        }
    }
}

class SpeechPlaybackController {
    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun playFile(file: File, onComplete: () -> Unit = {}, onError: (String) -> Unit = {}) {
        stop()
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _isPlaying.value = false
                    stop()
                    onComplete()
                }
                setOnErrorListener { _, what, extra ->
                    _isPlaying.value = false
                    stop()
                    onError("Playback error ($what/$extra)")
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _isPlaying.value = true
        }.onFailure { e ->
            _isPlaying.value = false
            onError(e.message ?: "Unable to play audio.")
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
        _isPlaying.value = false
    }
}

class VoiceFallbackManager {
    fun shouldFallback(
        config: ElevenLabsConfig,
        hasApiKey: Boolean,
        elevenLabsError: Throwable?
    ): Boolean {
        if (!config.fallbackToOfflineVoice) return false
        return !config.enabled || !hasApiKey || elevenLabsError != null
    }
}

class ElevenLabsProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    suspend fun testConnection(apiKey: String): ElevenLabsDiagnostics = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ElevenLabsDiagnostics(
                state = ElevenLabsConnectionState.UNCONFIGURED,
                hasApiKey = false,
                statusMessage = "Enter your ElevenLabs API key first.",
                lastCheckedMs = System.currentTimeMillis()
            )
        }
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/user/subscription")
            .addHeader("xi-api-key", apiKey)
            .get()
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                when (resp.code) {
                    200 -> {
                        val json = JSONObject(body)
                        val count = json.optLong("character_count", 0L)
                        val limit = json.optLong("character_limit", 0L)
                        val tier = json.optString("tier", "unknown")
                        val exceeded = limit > 0L && count >= limit
                        ElevenLabsDiagnostics(
                            state = if (exceeded) ElevenLabsConnectionState.QUOTA_EXCEEDED else ElevenLabsConnectionState.CONNECTED,
                            hasApiKey = true,
                            statusMessage = if (exceeded) "Connected, but monthly character quota is exhausted." else "Connected and ready for neural speech synthesis.",
                            characterCount = count,
                            characterLimit = limit,
                            tier = tier,
                            lastCheckedMs = System.currentTimeMillis()
                        )
                    }
                    401, 403 -> ElevenLabsDiagnostics(
                        state = ElevenLabsConnectionState.AUTH_FAILED,
                        hasApiKey = true,
                        statusMessage = "Authentication failed (HTTP ${resp.code}). Verify your ElevenLabs API key.",
                        lastCheckedMs = System.currentTimeMillis()
                    )
                    429 -> ElevenLabsDiagnostics(
                        state = ElevenLabsConnectionState.QUOTA_EXCEEDED,
                        hasApiKey = true,
                        statusMessage = "Rate limit or quota reached (HTTP 429).",
                        lastCheckedMs = System.currentTimeMillis()
                    )
                    else -> ElevenLabsDiagnostics(
                        state = ElevenLabsConnectionState.ERROR,
                        hasApiKey = true,
                        statusMessage = ElevenLabsCatalog.redactSecret("HTTP ${resp.code}: ${body.take(140)}", apiKey),
                        lastCheckedMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (e: Exception) {
            ElevenLabsDiagnostics(
                state = ElevenLabsConnectionState.ERROR,
                hasApiKey = true,
                statusMessage = ElevenLabsCatalog.redactSecret(e.message ?: "Network error", apiKey),
                lastCheckedMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun fetchVoices(apiKey: String): Result<List<ElevenLabsVoiceProfile>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key required."))
        }
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/voices")
            .addHeader("xi-api-key", apiKey)
            .get()
            .build()
        runCatching {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(ElevenLabsCatalog.redactSecret("HTTP ${resp.code}", apiKey))
                }
                val arr = JSONObject(body).optJSONArray("voices") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            ElevenLabsVoiceProfile(
                                voiceId = obj.optString("voice_id"),
                                name = obj.optString("name"),
                                category = obj.optString("category", "custom"),
                                description = obj.optString("description", "")
                            )
                        )
                    }
                }.filter { it.voiceId.isNotBlank() && it.name.isNotBlank() }
            }
        }
    }
}

class VoiceConfigurationManager(private val store: ElevenLabsSecureStore) {
    private val _config = MutableStateFlow(store.loadConfig())
    val config: StateFlow<ElevenLabsConfig> = _config.asStateFlow()

    fun update(transform: (ElevenLabsConfig) -> ElevenLabsConfig) {
        val next = transform(_config.value)
        store.saveConfig(next)
        _config.value = next
    }

    fun saveApiKey(apiKey: String): Result<Unit> = store.saveApiKey(apiKey)
    fun hasApiKey(): Boolean = store.hasApiKey()
    fun apiKey(): String = store.getApiKey()
    fun clearApiKey() = store.clearApiKey()
}

class ElevenLabsTTSManager(
    private val configManager: VoiceConfigurationManager,
    private val provider: ElevenLabsProvider,
    private val streamingEngine: AudioStreamingEngine,
    private val cacheManager: VoiceCacheManager,
    val playbackController: SpeechPlaybackController,
    private val fallbackManager: VoiceFallbackManager
) {
    private val _diagnostics = MutableStateFlow(
        ElevenLabsDiagnostics(hasApiKey = configManager.hasApiKey())
    )
    val diagnostics: StateFlow<ElevenLabsDiagnostics> = _diagnostics.asStateFlow()

    private val _voices = MutableStateFlow<List<ElevenLabsVoiceProfile>>(emptyList())
    val voices: StateFlow<List<ElevenLabsVoiceProfile>> = _voices.asStateFlow()

    suspend fun testConnection(): ElevenLabsDiagnostics {
        _diagnostics.value = _diagnostics.value.copy(
            state = ElevenLabsConnectionState.TESTING,
            hasApiKey = configManager.hasApiKey(),
            statusMessage = "Testing ElevenLabs connection..."
        )
        val diag = provider.testConnection(configManager.apiKey())
        _diagnostics.value = diag
        if (diag.state == ElevenLabsConnectionState.CONNECTED) {
            provider.fetchVoices(configManager.apiKey()).onSuccess { _voices.value = it }
        }
        return diag
    }

    suspend fun speak(
        text: String,
        onFallbackRequested: (String) -> Unit,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {}
    ): Boolean {
        val cfg = configManager.config.value
        val key = configManager.apiKey()
        if (!cfg.enabled || key.isBlank() || !ElevenLabsCatalog.isConfigValid(cfg)) {
            if (fallbackManager.shouldFallback(cfg, key.isNotBlank(), null)) {
                onFallbackRequested(text)
            } else {
                onDone()
            }
            return false
        }
        val cached = cacheManager.getCached(text, cfg)
        val audioResult = if (cached != null) {
            Result.success(cached)
        } else {
            streamingEngine.synthesizeToFile(key, text, cfg, cacheManager.fileFor(text, cfg))
        }
        return audioResult.fold(
            onSuccess = { file ->
                playbackController.playFile(file, onComplete = onDone, onError = { msg ->
                    onError(msg)
                    if (cfg.fallbackToOfflineVoice) onFallbackRequested(text) else onDone()
                })
                true
            },
            onFailure = { err ->
                val safeMsg = ElevenLabsCatalog.redactSecret(err.message ?: "Synthesis error", key)
                _diagnostics.value = _diagnostics.value.copy(
                    state = ElevenLabsConnectionState.ERROR,
                    statusMessage = safeMsg
                )
                onError(safeMsg)
                if (fallbackManager.shouldFallback(cfg, true, err)) {
                    onFallbackRequested(text)
                } else {
                    onDone()
                }
                false
            }
        )
    }

    fun stop() = playbackController.stop()
}

class VoicePreviewManager(private val ttsManager: ElevenLabsTTSManager) {
    suspend fun preview(
        sampleText: String = "Systems online. I am JARVIS, ready to assist.",
        onFallback: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ): Boolean = ttsManager.speak(sampleText, onFallbackRequested = onFallback, onError = onError)
}

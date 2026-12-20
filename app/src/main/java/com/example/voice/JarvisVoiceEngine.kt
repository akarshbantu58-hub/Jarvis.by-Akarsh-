package com.example.voice

import android.content.res.AssetManager
import android.os.Debug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SynthesizedSpeechChunk(
    val samples: FloatArray,
    val sampleRateHz: Int,
    val latencyMs: Long,
    val durationMs: Long
)

/**
 * Offline neural voice engine wrapping the official k2-fsa Sherpa-ONNX `OfflineTts`
 * Kotlin API (Piper/VITS) strictly from private filesystem paths (`assetManager = null`).
 *
 * Design guarantees:
 * - Single native model instance guarded by Mutex
 * - Runs strictly off the main thread on CPU (tuned for ~4 GB RAM tablets)
 * - Measures actual inference latency, audio duration, and native heap RAM
 * - NEVER silently falls back to Google, Samsung, or Android system TTS
 * - Reports honest diagnostics if the Sherpa-ONNX ARM64 AAR is absent from this build
 */
class JarvisVoiceEngine(
    private val modelManager: VoiceModelManager
) {
    private val engineMutex = Mutex()
    private var nativeTtsInstance: Any? = null
    private var loadedModelId: String? = null
    private var loadedSampleRate: Int = 22050

    private val _telemetry = MutableStateFlow(VoiceTelemetry())
    val telemetry: StateFlow<VoiceTelemetry> = _telemetry.asStateFlow()

    init {
        refreshRuntimeAvailability()
    }

    fun isSherpaNativeRuntimeAvailable(): Boolean {
        return runCatching {
            Class.forName("com.k2fsa.sherpa.onnx.OfflineTts")
            true
        }.getOrDefault(false)
    }

    fun refreshRuntimeAvailability(): Boolean {
        val present = isSherpaNativeRuntimeAvailable()
        _telemetry.value = _telemetry.value.copy(
            nativeRuntimeAvailable = present,
            runtimeStatusDetail = if (present) {
                "Sherpa-ONNX native runtime loaded (ARM64 CPU mode)."
            } else {
                "Sherpa-ONNX ARM64 native AAR is not included in this APK yet. Add the official k2-fsa/sherpa-onnx AAR to app/libs/ or build via GitHub Actions."
            }
        )
        return present
    }

    fun isReady(): Boolean = nativeTtsInstance != null && loadedModelId != null

    suspend fun initialize(settings: VoiceSettings): Result<Unit> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            val info = modelManager.refreshInstalledState()
                ?: return@withLock Result.failure(
                    IllegalStateException("Offline voice model is not installed. Open Voice Setup to import or download a model.")
                )
            val paths = modelManager.resolveInstalledModelPaths(info)
                ?: return@withLock Result.failure(
                    IllegalStateException("Installed voice model files could not be located in private storage.")
                )
            if (loadedModelId == info.modelId && nativeTtsInstance != null) {
                return@withLock Result.success(Unit)
            }
            releaseLocked()

            if (!refreshRuntimeAvailability()) {
                return@withLock Result.failure(
                    IllegalStateException(
                        "Sherpa-ONNX ARM64 native library is not present in this build. " +
                            "No fallback to system TTS is used. Rebuild with the official sherpa-onnx AAR in app/libs/."
                    )
                )
            }

            runCatching {
                val ramBefore = currentNativeRamMb()
                val vitsCfg = instantiateVitsConfig(
                    modelPath = paths.onnxFile.absolutePath,
                    tokensPath = paths.tokensFile.absolutePath,
                    lexiconPath = paths.lexiconFile?.absolutePath.orEmpty(),
                    dataDirPath = paths.espeakDataDir?.absolutePath.orEmpty(),
                    noiseScale = settings.noiseScale,
                    noiseScaleW = settings.noiseScaleW,
                    lengthScale = (1f / settings.speakingRate.coerceIn(0.6f, 1.5f))
                )
                val modelCfg = instantiateModelConfig(
                    vits = vitsCfg,
                    numThreads = settings.cpuThreads.coerceIn(1, 4),
                    provider = "cpu"
                )
                val ttsCfg = instantiateOfflineTtsConfig(modelCfg)

                val offlineTtsClass = Class.forName("com.k2fsa.sherpa.onnx.OfflineTts")
                val ctor = offlineTtsClass.getConstructor(AssetManager::class.java, ttsCfg.javaClass)
                // Pass assetManager = null so Sherpa-ONNX loads strictly from private filesystem paths!
                val instance = ctor.newInstance(null, ttsCfg)
                val sr = (offlineTtsClass.getMethod("sampleRate").invoke(instance) as? Int) ?: 22050

                nativeTtsInstance = instance
                loadedModelId = info.modelId
                loadedSampleRate = sr
                val ramDelta = (currentNativeRamMb() - ramBefore).coerceAtLeast(0L)
                _telemetry.value = _telemetry.value.copy(
                    lastSampleRateHz = sr,
                    estimatedNativeRamMb = if (ramDelta > 0L) ramDelta else currentNativeRamMb(),
                    runtimeStatusDetail = "Ready offline • ${info.displayName} (${sr} Hz, CPU)"
                )
            }.onFailure { err ->
                releaseLocked()
                _telemetry.value = _telemetry.value.copy(
                    runtimeStatusDetail = "Model init failed: ${err.localizedMessage ?: "Incompatible model or native library."}"
                )
            }
        }
    }

    suspend fun synthesize(
        text: String,
        speed: Float = 0.96f,
        speakerId: Int = 0
    ): Result<SynthesizedSpeechChunk> = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            val instance = nativeTtsInstance ?: return@withLock Result.failure(
                IllegalStateException("Offline neural voice engine is not initialized.")
            )
            runCatching {
                val startNs = System.nanoTime()
                val generateMethod = instance.javaClass.getMethod(
                    "generate",
                    String::class.java,
                    Int::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType
                )
                val generatedObj = generateMethod.invoke(
                    instance,
                    text.trim(),
                    speakerId,
                    speed.coerceIn(0.6f, 1.6f)
                ) ?: throw IllegalStateException("Sherpa-ONNX returned null audio output.")

                val samples = readFloatArrayProperty(generatedObj, "getSamples", "samples")
                val sr = (readIntProperty(generatedObj, "getSampleRate", "sampleRate") ?: loadedSampleRate)
                val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
                val durationMs = if (sr > 0) (samples.size * 1000L) / sr else 0L

                _telemetry.value = _telemetry.value.copy(
                    lastInferenceLatencyMs = latencyMs,
                    lastAudioDurationMs = durationMs,
                    lastSampleRateHz = sr,
                    estimatedNativeRamMb = currentNativeRamMb()
                )
                SynthesizedSpeechChunk(samples, sr, latencyMs, durationMs)
            }
        }
    }

    suspend fun release() = withContext(Dispatchers.IO) {
        engineMutex.withLock { releaseLocked() }
    }

    private fun releaseLocked() {
        nativeTtsInstance?.let { instance ->
            runCatching { instance.javaClass.getMethod("release").invoke(instance) }
        }
        nativeTtsInstance = null
        loadedModelId = null
    }

    private fun currentNativeRamMb(): Long {
        return runCatching { Debug.getNativeHeapAllocatedSize() / (1024L * 1024L) }.getOrDefault(0L)
    }

    private fun instantiateVitsConfig(
        modelPath: String,
        tokensPath: String,
        lexiconPath: String,
        dataDirPath: String,
        noiseScale: Float,
        noiseScaleW: Float,
        lengthScale: Float
    ): Any {
        val cls = Class.forName("com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig")
        val obj = cls.getDeclaredConstructor().newInstance()
        setField(obj, "model", modelPath)
        setField(obj, "tokens", tokensPath)
        setField(obj, "lexicon", lexiconPath)
        setField(obj, "dataDir", dataDirPath)
        setField(obj, "noiseScale", noiseScale)
        setField(obj, "noiseScaleW", noiseScaleW)
        setField(obj, "lengthScale", lengthScale)
        return obj
    }

    private fun instantiateModelConfig(vits: Any, numThreads: Int, provider: String): Any {
        val cls = Class.forName("com.k2fsa.sherpa.onnx.OfflineTtsModelConfig")
        val obj = cls.getDeclaredConstructor().newInstance()
        setField(obj, "vits", vits)
        setField(obj, "numThreads", numThreads)
        setField(obj, "provider", provider)
        setField(obj, "debug", false)
        return obj
    }

    private fun instantiateOfflineTtsConfig(modelCfg: Any): Any {
        val cls = Class.forName("com.k2fsa.sherpa.onnx.OfflineTtsConfig")
        val obj = cls.getDeclaredConstructor().newInstance()
        setField(obj, "model", modelCfg)
        return obj
    }

    private fun setField(target: Any, name: String, value: Any) {
        val field = runCatching { target.javaClass.getDeclaredField(name) }.getOrNull() ?: return
        field.isAccessible = true
        field.set(target, value)
    }

    private fun readFloatArrayProperty(target: Any, getter: String, field: String): FloatArray {
        return runCatching {
            target.javaClass.getMethod(getter).invoke(target) as? FloatArray
        }.getOrNull() ?: runCatching {
            val f = target.javaClass.getDeclaredField(field).apply { isAccessible = true }
            f.get(target) as? FloatArray
        }.getOrNull() ?: FloatArray(0)
    }

    private fun readIntProperty(target: Any, getter: String, field: String): Int? {
        return runCatching {
            target.javaClass.getMethod(getter).invoke(target) as? Int
        }.getOrNull() ?: runCatching {
            val f = target.javaClass.getDeclaredField(field).apply { isAccessible = true }
            f.get(target) as? Int
        }.getOrNull()
    }
}

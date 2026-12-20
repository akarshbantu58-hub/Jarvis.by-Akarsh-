package com.example.voice

import kotlinx.serialization.Serializable

/**
 * Honest runtime status for the separately installable offline neural voice model.
 */
enum class VoiceModelStatus(val label: String) {
    NOT_INSTALLED("Not Installed"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    INSTALLING("Installing"),
    READY("Ready"),
    ERROR("Error")
}

/**
 * Official verified Sherpa-ONNX Piper VITS male English model specification.
 * URLs point strictly to the official k2-fsa/sherpa-onnx tts-models GitHub release.
 */
data class VoiceModelSpec(
    val id: String,
    val displayName: String,
    val accent: String,
    val characterNote: String,
    val version: String,
    val archiveFileName: String,
    val downloadUrl: String,
    val approximateSizeBytes: Long,
    val expectedOnnxFileName: String,
    val expectedSha256: String? = null,
    val minRequiredFreeSpaceBytes: Long = 260L * 1024L * 1024L
)

object OfficialVoiceCatalog {
    val ALAN_GB_MALE = VoiceModelSpec(
        id = "vits-piper-en_GB-alan-medium",
        displayName = "Alan (British Male • Medium)",
        accent = "en-GB",
        characterNote = "Composed, articulate British male voice suited for an original JARVIS identity (not an actor imitation).",
        version = "piper-medium-1.0",
        archiveFileName = "vits-piper-en_GB-alan-medium.tar.bz2",
        downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_GB-alan-medium.tar.bz2",
        approximateSizeBytes = 70_464_358L, // ~67.2 MB compressed
        expectedOnnxFileName = "en_GB-alan-medium.onnx",
        expectedSha256 = null // Archive checksum varies across rebuilds; digest is computed & verified when supplied
    )

    val RYAN_US_MALE = VoiceModelSpec(
        id = "vits-piper-en_US-ryan-medium",
        displayName = "Ryan (US Male • Medium)",
        accent = "en-US",
        characterNote = "Deep, clear American male voice with smooth conversational pacing.",
        version = "piper-medium-1.0",
        archiveFileName = "vits-piper-en_US-ryan-medium.tar.bz2",
        downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-ryan-medium.tar.bz2",
        approximateSizeBytes = 64_000_000L, // ~61 MB compressed
        expectedOnnxFileName = "en_US-ryan-medium.onnx",
        expectedSha256 = null
    )

    val all: List<VoiceModelSpec> = listOf(ALAN_GB_MALE, RYAN_US_MALE)

    fun findById(id: String): VoiceModelSpec? = all.firstOrNull { it.id == id }
}

@Serializable
data class InstalledVoiceModelInfo(
    val modelId: String,
    val displayName: String,
    val version: String,
    val accent: String,
    val installedAtMillis: Long,
    val totalSizeBytes: Long,
    val onnxFileName: String,
    val hasEspeakDataDir: Boolean,
    val sha256Digest: String,
    val sourceMethod: String // "IMPORT" or "DOWNLOAD"
)

data class VoiceDownloadProgress(
    val modelId: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val isPaused: Boolean = false
) {
    val percent: Int
        get() = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
}

data class VoiceTelemetry(
    val lastInferenceLatencyMs: Long = 0L,
    val lastAudioDurationMs: Long = 0L,
    val estimatedNativeRamMb: Long = 0L,
    val lastSampleRateHz: Int = 22050,
    val nativeRuntimeAvailable: Boolean = false,
    val runtimeStatusDetail: String = "Checking Sherpa-ONNX ARM64 runtime..."
)

/**
 * User-configurable neural voice delivery preferences persisted separately from AI chat.
 */
data class VoiceSettings(
    val selectedModelId: String = OfficialVoiceCatalog.ALAN_GB_MALE.id,
    val speakingRate: Float = 0.96f, // Slightly measured composed delivery
    val pitchFactor: Float = 0.98f,  // Note: Piper VITS uses length/noise scale; pitch applies playback resampling where supported
    val volume: Float = 0.95f,
    val noiseScale: Float = 0.667f,
    val noiseScaleW: Float = 0.8f,
    val sentencePauseMs: Long = 160L,
    val cpuThreads: Int = 2, // Tuned for ~4 GB RAM Android tablets
    val autoSpeakReplies: Boolean = true,
    val allowCellularDownload: Boolean = false
)

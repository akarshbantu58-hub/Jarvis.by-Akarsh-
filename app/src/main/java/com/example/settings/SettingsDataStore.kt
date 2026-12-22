package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_preferences")

enum class ThemeMode { DARK, LIGHT }
enum class AccentPreset(val label: String, val primaryHex: Long) {
    CYAN("Electric Cyan", 0xFF00E5FF),
    RED("JARVIS Red", 0xFFFF3B30),
    ORANGE("Solar Orange", 0xFFFF8A24),
    BLUE("Cobalt Blue", 0xFF2979FF),
    PURPLE("Arc Violet", 0xFFA855F7),
    GREEN("Emerald Matrix", 0xFF00E676),
    CUSTOM("Custom", 0xFFFF3B30)
}
enum class AnimationIntensity(val label: String) { LOW("Battery Saver"), BALANCED("Balanced (Tab A9)"), HIGH("Full Hologram") }
enum class AssistantLanguage(val code: String, val displayName: String) {
    EN_IN("en-IN", "English (India)"),
    EN_US("en-US", "English (US)"),
    HI_IN("hi-IN", "Hindi (हिन्दी)"),
    TE_IN("te-IN", "Telugu (తెలుగు)")
}
enum class ListeningMode(val label: String) {
    PUSH_TO_TALK("Tap to Speak"),
    WAKE_WORD_FOREGROUND("Hands-Free (Foreground Service)"),
    HYBRID("Tap + Foreground Wake Word")
}

data class JarvisSettings(
    val onboardingCompleted: Boolean = false,
    val preferredName: String = "Commander",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.RED,
    val customAccentArgb: Long = 0xFFFF3B30,
    val animationIntensity: AnimationIntensity = AnimationIntensity.BALANCED,
    val selectedGeminiModel: String = "gemini-4-hydrogen",
    val language: AssistantLanguage = AssistantLanguage.EN_IN,
    val wakePhrase: String = "Hey JARVIS",
    val wakeWordEnabled: Boolean = false,
    val screenOffWakeEnabled: Boolean = false,
    val wakeWordSensitivity: Float = 0.65f,
    val listeningMode: ListeningMode = ListeningMode.HYBRID,
    val ttsSpeed: Float = 1.0f,
    val ttsVolume: Float = 0.9f,
    val ttsVoiceName: String = "Default",
    val overlaySizeDp: Int = 64,
    val overlayOpacity: Float = 0.92f,
    val memoryEnabled: Boolean = true,
    val requireConfirmationForExternalActions: Boolean = true,
    val manualWeatherCity: String = "Hyderabad",
    val neuralVoiceModelId: String = "vits-piper-en_GB-alan-medium",
    val neuralVoiceRate: Float = 0.96f,
    val neuralVoicePitch: Float = 0.98f,
    val neuralVoiceVolume: Float = 0.95f,
    val neuralAutoSpeakReplies: Boolean = true,
    val neuralAllowCellular: Boolean = false,
    val neuralCpuThreads: Int = 2
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PREFERRED_NAME = stringPreferencesKey("preferred_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT = stringPreferencesKey("custom_accent")
        val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val LANGUAGE = stringPreferencesKey("language")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val SCREEN_OFF_WAKE_ENABLED = booleanPreferencesKey("screen_off_wake_enabled")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val LISTENING_MODE = stringPreferencesKey("listening_mode")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
        val TTS_VOLUME = floatPreferencesKey("tts_volume")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val OVERLAY_SIZE = intPreferencesKey("overlay_size")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val REQUIRE_CONFIRMATION = booleanPreferencesKey("require_confirmation")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val NEURAL_MODEL_ID = stringPreferencesKey("neural_voice_model_id")
        val NEURAL_RATE = floatPreferencesKey("neural_voice_rate")
        val NEURAL_PITCH = floatPreferencesKey("neural_voice_pitch")
        val NEURAL_VOLUME = floatPreferencesKey("neural_voice_volume")
        val NEURAL_AUTO_SPEAK = booleanPreferencesKey("neural_auto_speak")
        val NEURAL_ALLOW_CELLULAR = booleanPreferencesKey("neural_allow_cellular")
        val NEURAL_CPU_THREADS = intPreferencesKey("neural_cpu_threads")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            preferredName = prefs[Keys.PREFERRED_NAME] ?: "Commander",
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: "DARK") }.getOrDefault(ThemeMode.DARK),
            accentPreset = runCatching { AccentPreset.valueOf(prefs[Keys.ACCENT_PRESET] ?: "CYAN") }.getOrDefault(AccentPreset.CYAN),
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT]?.toLongOrNull() ?: 0xFF00E5FF,
            animationIntensity = runCatching { AnimationIntensity.valueOf(prefs[Keys.ANIMATION_INTENSITY] ?: "BALANCED") }.getOrDefault(AnimationIntensity.BALANCED),
            selectedGeminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-4-hydrogen",
            language = runCatching { AssistantLanguage.valueOf(prefs[Keys.LANGUAGE] ?: "EN_IN") }.getOrDefault(AssistantLanguage.EN_IN),
            wakePhrase = prefs[Keys.WAKE_PHRASE] ?: "Hey JARVIS",
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            screenOffWakeEnabled = prefs[Keys.SCREEN_OFF_WAKE_ENABLED] ?: false,
            wakeWordSensitivity = prefs[Keys.WAKE_SENSITIVITY] ?: 0.65f,
            listeningMode = runCatching { ListeningMode.valueOf(prefs[Keys.LISTENING_MODE] ?: "HYBRID") }.getOrDefault(ListeningMode.HYBRID),
            ttsSpeed = prefs[Keys.TTS_SPEED] ?: 1.0f,
            ttsVolume = prefs[Keys.TTS_VOLUME] ?: 0.9f,
            ttsVoiceName = prefs[Keys.TTS_VOICE] ?: "Default",
            overlaySizeDp = prefs[Keys.OVERLAY_SIZE] ?: 64,
            overlayOpacity = prefs[Keys.OVERLAY_OPACITY] ?: 0.92f,
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            requireConfirmationForExternalActions = prefs[Keys.REQUIRE_CONFIRMATION] ?: true,
            manualWeatherCity = prefs[Keys.WEATHER_CITY] ?: "Hyderabad",
            neuralVoiceModelId = prefs[Keys.NEURAL_MODEL_ID] ?: "vits-piper-en_GB-alan-medium",
            neuralVoiceRate = prefs[Keys.NEURAL_RATE] ?: 0.96f,
            neuralVoicePitch = prefs[Keys.NEURAL_PITCH] ?: 0.98f,
            neuralVoiceVolume = prefs[Keys.NEURAL_VOLUME] ?: 0.95f,
            neuralAutoSpeakReplies = prefs[Keys.NEURAL_AUTO_SPEAK] ?: true,
            neuralAllowCellular = prefs[Keys.NEURAL_ALLOW_CELLULAR] ?: false,
            neuralCpuThreads = prefs[Keys.NEURAL_CPU_THREADS] ?: 2
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = update { it[Keys.ONBOARDING_COMPLETED] = completed }
    suspend fun setPreferredName(name: String) = update { it[Keys.PREFERRED_NAME] = name.ifBlank { "Commander" } }
    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setAccentPreset(preset: AccentPreset) = update { it[Keys.ACCENT_PRESET] = preset.name }
    suspend fun setCustomAccent(argb: Long) = update {
        it[Keys.ACCENT_PRESET] = AccentPreset.CUSTOM.name
        it[Keys.CUSTOM_ACCENT] = argb.toString()
    }
    suspend fun setAnimationIntensity(intensity: AnimationIntensity) = update { it[Keys.ANIMATION_INTENSITY] = intensity.name }
    suspend fun setGeminiModel(model: String) = update { it[Keys.GEMINI_MODEL] = model }
    suspend fun setLanguage(language: AssistantLanguage) = update { it[Keys.LANGUAGE] = language.name }
    suspend fun setWakePhrase(phrase: String) = update { it[Keys.WAKE_PHRASE] = phrase.ifBlank { "Hey JARVIS" } }
    suspend fun setWakeWordEnabled(enabled: Boolean) = update { it[Keys.WAKE_WORD_ENABLED] = enabled }
    suspend fun setScreenOffWakeEnabled(enabled: Boolean) = update { it[Keys.SCREEN_OFF_WAKE_ENABLED] = enabled }
    suspend fun setWakeWordSensitivity(sensitivity: Float) = update { it[Keys.WAKE_SENSITIVITY] = sensitivity.coerceIn(0.2f, 0.95f) }
    suspend fun setListeningMode(mode: ListeningMode) = update { it[Keys.LISTENING_MODE] = mode.name }
    suspend fun setTtsSpeed(speed: Float) = update { it[Keys.TTS_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    suspend fun setTtsVolume(volume: Float) = update { it[Keys.TTS_VOLUME] = volume.coerceIn(0.1f, 1.0f) }
    suspend fun setTtsVoice(voiceName: String) = update { it[Keys.TTS_VOICE] = voiceName }
    suspend fun setOverlaySize(sizeDp: Int) = update { it[Keys.OVERLAY_SIZE] = sizeDp.coerceIn(48, 96) }
    suspend fun setOverlayOpacity(opacity: Float) = update { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 1.0f) }
    suspend fun setMemoryEnabled(enabled: Boolean) = update { it[Keys.MEMORY_ENABLED] = enabled }
    suspend fun setRequireConfirmation(require: Boolean) = update { it[Keys.REQUIRE_CONFIRMATION] = require }
    suspend fun setManualWeatherCity(city: String) = update { it[Keys.WEATHER_CITY] = city.ifBlank { "Hyderabad" } }
    suspend fun setNeuralVoiceModelId(id: String) = update { it[Keys.NEURAL_MODEL_ID] = id }
    suspend fun setNeuralVoiceRate(rate: Float) = update { it[Keys.NEURAL_RATE] = rate.coerceIn(0.6f, 1.5f) }
    suspend fun setNeuralVoicePitch(pitch: Float) = update { it[Keys.NEURAL_PITCH] = pitch.coerceIn(0.82f, 1.18f) }
    suspend fun setNeuralVoiceVolume(vol: Float) = update { it[Keys.NEURAL_VOLUME] = vol.coerceIn(0.1f, 1.0f) }
    suspend fun setNeuralAutoSpeak(enabled: Boolean) = update { it[Keys.NEURAL_AUTO_SPEAK] = enabled }
    suspend fun setNeuralAllowCellular(allow: Boolean) = update { it[Keys.NEURAL_ALLOW_CELLULAR] = allow }
    suspend fun setNeuralCpuThreads(threads: Int) = update { it[Keys.NEURAL_CPU_THREADS] = threads.coerceIn(1, 4) }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.jarvisDataStore.edit(block)
    }
}

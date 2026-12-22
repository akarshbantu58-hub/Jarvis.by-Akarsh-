package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class FeatureFlags(
    val enableCrossAppAutomation: Boolean = true,
    val enableCreativeStudio: Boolean = true,
    val enableElevenLabsVoice: Boolean = true,
    val enableStreamingChat: Boolean = true,
    val enableOverlayAssistant: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class RemoteThemeConfig(
    val themePreset: String = "crimson_glass",
    val primaryHex: String = "#FF3B30",
    val orangeHex: String = "#FF8A24"
)

@Keep
@IgnoreExtraProperties
data class CloudConfig(
    @DocumentId val id: String = "",
    val versionNumber: Long = 1L,
    val minAppVersionCode: Long = 1L,
    val aiModel: String = "gemini-2.5-flash",
    val systemPrompt: String = "You are JARVIS, a concise, accurate, safety-first native Android assistant.",
    val temperature: Double = 0.4,
    val enableCrossAppAutomation: Boolean = true,
    val enableCreativeStudio: Boolean = true,
    val enableElevenLabsVoice: Boolean = true,
    val enableStreamingChat: Boolean = true,
    val enableOverlayAssistant: Boolean = true,
    val themePreset: String = "crimson_glass",
    val primaryHex: String = "#FF3B30",
    val orangeHex: String = "#FF8A24",
    val status: String = "published",
    val notes: String = "Default bundled configuration",
    val publishedByUid: String = "",
    val publisherLabel: String = "JARVIS Defaults",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toFeatureFlags(): FeatureFlags = FeatureFlags(
        enableCrossAppAutomation = enableCrossAppAutomation,
        enableCreativeStudio = enableCreativeStudio,
        enableElevenLabsVoice = enableElevenLabsVoice,
        enableStreamingChat = enableStreamingChat,
        enableOverlayAssistant = enableOverlayAssistant
    )

    fun toRemoteTheme(): RemoteThemeConfig = RemoteThemeConfig(
        themePreset = themePreset,
        primaryHex = primaryHex,
        orangeHex = orangeHex
    )

    fun isCompatibleWith(appVersionCode: Int): Boolean =
        appVersionCode.toLong() >= minAppVersionCode
}

@Keep
@IgnoreExtraProperties
data class ConfigRelease(
    @DocumentId val id: String = "",
    val versionNumber: Long = 1L,
    val minAppVersionCode: Long = 1L,
    val aiModel: String = "gemini-2.5-flash",
    val systemPrompt: String = "",
    val temperature: Double = 0.4,
    val enableCrossAppAutomation: Boolean = true,
    val enableCreativeStudio: Boolean = true,
    val enableElevenLabsVoice: Boolean = true,
    val enableStreamingChat: Boolean = true,
    val enableOverlayAssistant: Boolean = true,
    val themePreset: String = "crimson_glass",
    val primaryHex: String = "#FF3B30",
    val orangeHex: String = "#FF8A24",
    val action: String = "publish",
    val notes: String = "",
    val publishedByUid: String = "",
    val publisherLabel: String = "",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSyncProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val syncEnabled: Boolean = true,
    val lastAppVersionCode: Long = 1L,
    val lastSyncedConfigVersion: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceSyncDiagnostic(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceModel: String = "",
    val androidVersion: String = "",
    val appVersionCode: Long = 1L,
    val appliedConfigVersion: Long = 0L,
    val compatibilityStatus: String = "fallback_local",
    val remoteConfigActive: Boolean = false,
    val lastSyncMessage: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class CloudPublishDraft(
    val aiModel: String,
    val systemPrompt: String,
    val temperature: Double,
    val minAppVersionCode: Long,
    val featureFlags: FeatureFlags,
    val themeConfig: RemoteThemeConfig,
    val notes: String
)

enum class CompatibilityState {
    COMPATIBLE,
    UPDATE_REQUIRED,
    FALLBACK_LOCAL
}

data class CloudUserState(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val emailVerified: Boolean = false,
    val isAdmin: Boolean = false
)

data class CloudUpdateUiState(
    val isSignedIn: Boolean = false,
    val currentUser: CloudUserState? = null,
    val isSyncing: Boolean = false,
    val isRemoteConfigActive: Boolean = false,
    val isFirestoreListenerActive: Boolean = false,
    val activeConfig: CloudConfig = CloudConfig(),
    val compatibilityState: CompatibilityState = CompatibilityState.FALLBACK_LOCAL,
    val releaseHistory: List<ConfigRelease> = emptyList(),
    val deviceDiagnostics: List<DeviceSyncDiagnostic> = emptyList(),
    val lastSyncTimestampMs: Long = 0L,
    val lastSyncStatus: String = "Sign in with Google to enable live cloud sync.",
    val lastError: String? = null
)

object CloudAdminPolicy {
    const val PRIMARY_ADMIN_EMAIL = "bantuakarsh46@gmail.com"

    fun isVerifiedAdmin(email: String?, emailVerified: Boolean, hasAdminDoc: Boolean = false): Boolean {
        if (hasAdminDoc) return true
        return emailVerified && email?.trim().equals(PRIMARY_ADMIN_EMAIL, ignoreCase = true)
    }

    fun evaluateCompatibility(appVersionCode: Int, config: CloudConfig): CompatibilityState {
        return when {
            config.versionNumber <= 1L && config.id.isBlank() -> CompatibilityState.FALLBACK_LOCAL
            config.status.equals("paused", ignoreCase = true) -> CompatibilityState.FALLBACK_LOCAL
            config.isCompatibleWith(appVersionCode) -> CompatibilityState.COMPATIBLE
            else -> CompatibilityState.UPDATE_REQUIRED
        }
    }

    fun isValidHexColor(hex: String): Boolean {
        val normalized = hex.trim()
        return Regex("^#?[0-9a-fA-F]{6}([0-9a-fA-F]{2})?$").matches(normalized)
    }

    fun normalizeHex(hex: String, fallback: String): String {
        val raw = hex.trim()
        if (!isValidHexColor(raw)) return fallback
        return if (raw.startsWith("#")) raw.uppercase() else "#${raw.uppercase()}"
    }
}

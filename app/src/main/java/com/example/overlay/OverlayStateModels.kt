package com.example.overlay

import androidx.compose.ui.graphics.Color
import com.example.core.JarvisCoreState
import com.example.settings.AssistantLanguage
import com.example.ui.components.AvatarMood
import kotlin.math.roundToInt

/**
 * Red & Orange Liquid Glass palette for the JARVIS compact floating capsule overlay.
 */
object OverlayPalette {
    val Background = Color(0xFF0A0A0D)
    val Capsule = Color(0xFF15151B)
    val PrimaryRed = Color(0xFFFF3B30)
    val DeepRed = Color(0xFFA81724)
    val PrimaryOrange = Color(0xFFFF8A24)
    val Amber = Color(0xFFFFB347)
    val TextSecondary = Color(0xFFA6A6B0)
    val TextPrimary = Color(0xFFFFFFFF)

    // Backwards-compatible aliases used by existing overlay composables & previews
    val MainSurface = Capsule
    val PrimaryBlue = PrimaryRed
    val ElectricBlue = PrimaryRed
    val Cyan = PrimaryOrange
    val Glow = Amber

    val GlassTopHighlight = Color(0x30FFFFFF)
    val GlassButtonBg = Color(0x28221A1B)
    val GlassButtonBorder = Color(0x40FF8A24)
    val GlassDivider = Color(0x24FFFFFF)
    val ErrorAccent = Color(0xFFFF5A52)
    val ApprovalAccent = Color(0xFFFFB347)
}

enum class OverlayMode {
    COMPACT_CAPSULE,
    EXPANDED_CAPSULE,
    COMPACT_INPUT,
    QUICK_SETTINGS
}

enum class OverlayVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING,
    WAITING_APPROVAL,
    ERROR
}

enum class ApprovalSource {
    NONE,
    MULTI_TASK_CONFIRMATION,
    AGENT_APPROVAL
}

data class OverlayUiState(
    val mode: OverlayMode = OverlayMode.COMPACT_CAPSULE,
    val visualState: OverlayVisualState = OverlayVisualState.IDLE,
    val transcript: String = "",
    val responseText: String = "",
    val isStreamingReply: Boolean = false,
    val typedQuery: String = "",
    val taskLabel: String = "",
    val taskProgress: Float = 0f,
    val approvalTitle: String = "",
    val approvalSummary: String = "",
    val approvalActionLabel: String = "Approve",
    val approvalSource: ApprovalSource = ApprovalSource.NONE,
    val errorMessage: String? = null,
    val micAudioLevel: Float = 0f,
    val ttsAudioLevel: Float = 0f,
    val isSystemTtsSpeaking: Boolean = false,
    val isAttachmentsExpanded: Boolean = false,
    val wakeServiceRunning: Boolean = false,
    val overlayOpacity: Float = 0.96f,
    val orbSizeDp: Int = 64,
    val isScreenAnalyzing: Boolean = false,
    val language: AssistantLanguage = AssistantLanguage.EN_IN,
    val statusLabel: String = "Ready",
    val avatarMood: AvatarMood = AvatarMood.IDLE,
    val latestReactionLabel: String = ""
) {
    /** Active real audio level from whichever real engine is active (mic or neural TTS). */
    val activeAudioLevel: Float
        get() = when (visualState) {
            OverlayVisualState.LISTENING -> micAudioLevel.coerceIn(0f, 1f)
            OverlayVisualState.SPEAKING -> ttsAudioLevel.coerceIn(0f, 1f)
            else -> 0f
        }
}

/**
 * Pure geometry helper guaranteeing the floating capsule NEVER stretches full-width:
 * - Compact mode: ~62% of available screen width (min 280dp, max 520dp).
 * - Expanded mode: ~70% of available screen width (min 300dp, max 540dp).
 */
object OverlayBoundsMath {
    const val COMPACT_WIDTH_FRACTION = 0.62f
    const val EXPANDED_WIDTH_FRACTION = 0.70f
    const val COMPACT_MIN_WIDTH_DP = 280f
    const val COMPACT_MAX_WIDTH_DP = 520f
    const val EXPANDED_MIN_WIDTH_DP = 300f
    const val EXPANDED_MAX_WIDTH_DP = 540f

    data class SafeArea(
        val screenWidthPx: Int,
        val screenHeightPx: Int,
        val leftInsetPx: Int = 0,
        val rightInsetPx: Int = 0,
        val topInsetPx: Int = 0,
        val bottomInsetPx: Int = 0
    )

    data class IntOffsetPair(val x: Int, val y: Int)

    fun computeCompactCapsuleWidthPx(
        safeArea: SafeArea,
        density: Float,
        edgeMarginDp: Float = 12f
    ): Int {
        val availableWidthPx = (safeArea.screenWidthPx - safeArea.leftInsetPx - safeArea.rightInsetPx -
            (edgeMarginDp * 2f * density).roundToInt()).coerceAtLeast(1)
        val targetPx = (availableWidthPx * COMPACT_WIDTH_FRACTION).roundToInt()
        val minPx = (COMPACT_MIN_WIDTH_DP * density).roundToInt()
        val maxPx = (COMPACT_MAX_WIDTH_DP * density).roundToInt()
        return targetPx.coerceIn(minPx, maxPx).coerceAtMost(availableWidthPx)
    }

    fun computeExpandedCapsuleWidthPx(
        safeArea: SafeArea,
        density: Float,
        edgeMarginDp: Float = 12f
    ): Int {
        val availableWidthPx = (safeArea.screenWidthPx - safeArea.leftInsetPx - safeArea.rightInsetPx -
            (edgeMarginDp * 2f * density).roundToInt()).coerceAtLeast(1)
        val targetPx = (availableWidthPx * EXPANDED_WIDTH_FRACTION).roundToInt()
        val minPx = (EXPANDED_MIN_WIDTH_DP * density).roundToInt()
        val maxPx = (EXPANDED_MAX_WIDTH_DP * density).roundToInt()
        return targetPx.coerceIn(minPx, maxPx).coerceAtMost(availableWidthPx)
    }

    fun computeCapsuleWidthPx(
        safeArea: SafeArea,
        density: Float,
        mode: OverlayMode = OverlayMode.COMPACT_CAPSULE
    ): Int = when (mode) {
        OverlayMode.COMPACT_CAPSULE -> computeCompactCapsuleWidthPx(safeArea, density)
        OverlayMode.EXPANDED_CAPSULE, OverlayMode.COMPACT_INPUT -> computeExpandedCapsuleWidthPx(safeArea, density)
        OverlayMode.QUICK_SETTINGS -> {
            val availableWidthPx = (safeArea.screenWidthPx - safeArea.leftInsetPx - safeArea.rightInsetPx -
                (24f * density).roundToInt()).coerceAtLeast(1)
            val maxPx = (360f * density).roundToInt()
            val minPx = (280f * density).roundToInt()
            (availableWidthPx * 0.65f).roundToInt().coerceIn(minPx, maxPx).coerceAtMost(availableWidthPx)
        }
    }

    fun clampCapsuleOffset(
        desiredOffsetX: Int,
        desiredOffsetYFromBottom: Int,
        capsuleWidthPx: Int,
        capsuleEstimatedHeightPx: Int,
        safeArea: SafeArea,
        edgeMarginPx: Int
    ): IntOffsetPair {
        val usableWidth = (safeArea.screenWidthPx - safeArea.leftInsetPx - safeArea.rightInsetPx - edgeMarginPx * 2)
            .coerceAtLeast(capsuleWidthPx)
        val maxHorizontalShift = ((usableWidth - capsuleWidthPx) / 2f).roundToInt().coerceAtLeast(0)
        val minY = safeArea.bottomInsetPx + edgeMarginPx
        val maxY = (safeArea.screenHeightPx - safeArea.topInsetPx - capsuleEstimatedHeightPx - edgeMarginPx)
            .coerceAtLeast(minY)
        return IntOffsetPair(
            x = desiredOffsetX.coerceIn(-maxHorizontalShift, maxHorizontalShift),
            y = desiredOffsetYFromBottom.coerceIn(minY, maxY)
        )
    }

    fun mapVisualState(
        coreState: JarvisCoreState,
        isListening: Boolean,
        isSpeaking: Boolean,
        hasPendingApproval: Boolean,
        hasActiveTask: Boolean,
        hasError: Boolean
    ): OverlayVisualState = when {
        hasPendingApproval -> OverlayVisualState.WAITING_APPROVAL
        isListening || coreState == JarvisCoreState.LISTENING -> OverlayVisualState.LISTENING
        isSpeaking || coreState == JarvisCoreState.SPEAKING -> OverlayVisualState.SPEAKING
        coreState == JarvisCoreState.THINKING || coreState == JarvisCoreState.ACTIVATING -> OverlayVisualState.THINKING
        hasActiveTask || coreState == JarvisCoreState.EXECUTING -> OverlayVisualState.EXECUTING
        hasError || coreState == JarvisCoreState.ERROR -> OverlayVisualState.ERROR
        else -> OverlayVisualState.IDLE
    }

    fun statusLabelFor(state: OverlayVisualState): String = when (state) {
        OverlayVisualState.IDLE -> "Ready"
        OverlayVisualState.LISTENING -> "Listening..."
        OverlayVisualState.THINKING -> "Thinking..."
        OverlayVisualState.SPEAKING -> "Speaking..."
        OverlayVisualState.EXECUTING -> "Executing..."
        OverlayVisualState.WAITING_APPROVAL -> "Approval needed"
        OverlayVisualState.ERROR -> "Request failed"
    }

    fun shortLanguageTag(lang: AssistantLanguage): String = when (lang) {
        AssistantLanguage.EN_IN, AssistantLanguage.EN_US -> "EN"
        AssistantLanguage.HI_IN -> "हिं"
        AssistantLanguage.TE_IN -> "తె"
    }

    fun nextLanguage(current: AssistantLanguage): AssistantLanguage = when (current) {
        AssistantLanguage.EN_IN, AssistantLanguage.EN_US -> AssistantLanguage.TE_IN
        AssistantLanguage.TE_IN -> AssistantLanguage.HI_IN
        AssistantLanguage.HI_IN -> AssistantLanguage.EN_IN
    }
}

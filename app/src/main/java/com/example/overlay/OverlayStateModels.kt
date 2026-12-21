package com.example.overlay

import androidx.compose.ui.graphics.Color
import com.example.core.JarvisCoreState
import kotlin.math.roundToInt

/**
 * Exact visual palette for the JARVIS floating overlay system.
 * Deep black glass paired with electric blue and cyan lower-edge illumination.
 */
object OverlayPalette {
    val Background = Color(0xFF08090D)
    val MainSurface = Color(0xFF111318)
    val ElectricBlue = Color(0xFF1769FF)
    val Cyan = Color(0xFF27D8FF)
    val Glow = Color(0xFF65BFFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB9C0CC)

    val GlassTopHighlight = Color(0x28FFFFFF)
    val GlassButtonBg = Color(0x22FFFFFF)
    val GlassDivider = Color(0x1FFFFFFF)
    val ErrorAccent = Color(0xFFFF6B8A)
    val ApprovalAccent = Color(0xFFFFB547)
}

enum class OverlayMode {
    IDLE_ORB,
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
    val mode: OverlayMode = OverlayMode.IDLE_ORB,
    val visualState: OverlayVisualState = OverlayVisualState.IDLE,
    val transcript: String = "",
    val responseText: String = "",
    val typedQuery: String = "",
    val taskLabel: String = "",
    val taskProgress: Float = 0f,
    val approvalTitle: String = "",
    val approvalSummary: String = "",
    val approvalActionLabel: String = "Approve",
    val approvalSource: ApprovalSource = ApprovalSource.NONE,
    val errorMessage: String? = null,
    val audioLevel: Float = 0f,
    val isAttachmentsExpanded: Boolean = false,
    val wakeServiceRunning: Boolean = false,
    val overlayOpacity: Float = 0.96f,
    val orbSizeDp: Int = 64,
    val isScreenAnalyzing: Boolean = false
)

/**
 * Pure geometry helper for clamping overlay positions cleanly inside safe display bounds.
 * Kept Android-free so it can be unit-tested across phone and tablet portrait/landscape sizes.
 */
object OverlayBoundsMath {
    data class SafeArea(
        val screenWidthPx: Int,
        val screenHeightPx: Int,
        val leftInsetPx: Int = 0,
        val rightInsetPx: Int = 0,
        val topInsetPx: Int = 0,
        val bottomInsetPx: Int = 0
    )

    data class IntOffsetPair(val x: Int, val y: Int)

    fun clampOrbPosition(
        desiredXFromEnd: Int,
        desiredYFromBottom: Int,
        orbWindowSizePx: Int,
        safeArea: SafeArea,
        edgeMarginPx: Int
    ): IntOffsetPair {
        val minX = safeArea.rightInsetPx + edgeMarginPx
        val maxX = (safeArea.screenWidthPx - safeArea.leftInsetPx - orbWindowSizePx - edgeMarginPx)
            .coerceAtLeast(minX)
        val minY = safeArea.bottomInsetPx + edgeMarginPx
        val maxY = (safeArea.screenHeightPx - safeArea.topInsetPx - orbWindowSizePx - edgeMarginPx)
            .coerceAtLeast(minY)
        return IntOffsetPair(
            x = desiredXFromEnd.coerceIn(minX, maxX),
            y = desiredYFromBottom.coerceIn(minY, maxY)
        )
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

    fun computeCapsuleWidthPx(
        safeArea: SafeArea,
        density: Float,
        horizontalMarginDp: Float = 14f,
        maxTabletWidthDp: Float = 560f
    ): Int {
        val marginPx = (horizontalMarginDp * density).roundToInt()
        val availablePx = (safeArea.screenWidthPx - safeArea.leftInsetPx - safeArea.rightInsetPx - marginPx * 2)
            .coerceAtLeast((240f * density).roundToInt())
        val maxPx = (maxTabletWidthDp * density).roundToInt()
        return minOf(availablePx, maxPx)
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
}

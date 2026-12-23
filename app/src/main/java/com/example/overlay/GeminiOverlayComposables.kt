package com.example.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwipeDown
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AvatarShape
import com.example.ui.components.AvatarSize
import com.example.ui.components.FloatingBouncingAvatarOverlay
import com.example.ui.components.JarvisAvatar

data class OverlayCallbacks(
    val onDragDelta: (dx: Float, dy: Float) -> Unit,
    val onMicTap: () -> Unit,
    val onCloseOverlay: () -> Unit,
    val onMinimizeToCompact: () -> Unit,
    val onExpandMode: () -> Unit,
    val onToggleAttachments: () -> Unit,
    val onReadScreen: () -> Unit,
    val onEnterInputMode: () -> Unit,
    val onTypedQueryChange: (String) -> Unit,
    val onSubmitQuery: (String) -> Unit,
    val onRetryLast: () -> Unit,
    val onQuickCommand: (String) -> Unit,
    val onCycleLanguage: () -> Unit,
    val onApprove: () -> Unit,
    val onCancelApproval: () -> Unit,
    val onToggleWakeService: () -> Unit,
    val onOpenFullHud: () -> Unit,
    val onOpenConversation: () -> Unit,
    val onOpenQuickSettings: () -> Unit,
    val onCloseQuickSettings: () -> Unit
)

@Composable
fun GeminiOverlayRoot(
    state: OverlayUiState,
    callbacks: OverlayCallbacks,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = state.mode,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f)
            ) + slideInVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                initialOffsetY = { it / 6 }
            )) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.95f))
        },
        label = "overlay_mode_transition",
        modifier = modifier
    ) { mode ->
        when (mode) {
            OverlayMode.COMPACT_CAPSULE -> CompactFloatingCapsule(
                state = state,
                callbacks = callbacks
            )

            OverlayMode.EXPANDED_CAPSULE -> ExpandedFloatingCapsule(
                state = state,
                callbacks = callbacks
            )

            OverlayMode.COMPACT_INPUT -> CompactInputCapsule(
                state = state,
                callbacks = callbacks
            )

            OverlayMode.QUICK_SETTINGS -> GeminiQuickSettingsPanel(
                state = state,
                callbacks = callbacks
            )
        }
    }
}

/**
 * Dedicated top drag handle strip so dragging repositions the capsule cleanly
 * without ever intercepting clicks on Plus, Ask JARVIS, Microphone, or Close buttons.
 */
@Composable
private fun CapsuleDragHandle(
    onDragDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth(0.42f)
            .height(16.dp)
            .semantics { contentDescription = "Drag handle to reposition JARVIS capsule" }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .testTag("overlay_drag_handle")
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(3.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.30f))
        )
    }
}

/**
 * Circular translucent glass button used inside the floating capsule.
 * Always keeps at least a 48.dp touch target via the outer IconButton.
 */
@Composable
private fun CircularGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    tint: Color = OverlayPalette.TextPrimary,
    highlighted: Boolean = false
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (highlighted) {
                        Brush.verticalGradient(
                            listOf(
                                OverlayPalette.PrimaryBlue.copy(alpha = 0.55f),
                                OverlayPalette.Cyan.copy(alpha = 0.42f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.14f),
                                OverlayPalette.GlassButtonBg
                            )
                        )
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (highlighted) OverlayPalette.Cyan.copy(alpha = 0.72f)
                    else OverlayPalette.GlassButtonBorder,
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

private fun Modifier.ambientBottomGlow(
    primary: Color = OverlayPalette.PrimaryBlue,
    cyan: Color = OverlayPalette.Cyan,
    strength: Float = 0.38f
): Modifier = drawBehind {
    val glowHeight = 16.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                primary.copy(alpha = strength * 0.45f),
                cyan.copy(alpha = strength * 0.32f),
                Color.Transparent
            ),
            startY = size.height - 6.dp.toPx(),
            endY = size.height + glowHeight
        ),
        topLeft = Offset(10.dp.toPx(), size.height - 10.dp.toPx()),
        size = Size((size.width - 20.dp.toPx()).coerceAtLeast(10f), glowHeight + 10.dp.toPx()),
        cornerRadius = CornerRadius(40.dp.toPx(), 40.dp.toPx())
    )
}

/**
 * Compact Mode (~62% width, min 280dp, max 520dp, height ~62dp, 40dp corner radius).
 * Contains only: dedicated drag handle, circular Plus, "Ask JARVIS" centre label,
 * circular Microphone, and circular Close. Zero conversation clutter.
 */
@Composable
fun CompactFloatingCapsule(
    state: OverlayUiState,
    callbacks: OverlayCallbacks
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .alpha(state.overlayOpacity.coerceIn(0.60f, 1f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = state.isAttachmentsExpanded,
            enter = fadeIn(tween(150)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(110)) + slideOutVertically { it / 2 }
        ) {
            OverlayAttachmentTray(
                language = state.language,
                isScreenAnalyzing = state.isScreenAnalyzing,
                onReadScreen = callbacks.onReadScreen,
                onQuickCommand = callbacks.onQuickCommand,
                onCycleLanguage = callbacks.onCycleLanguage,
                onOpenConversation = callbacks.onOpenConversation,
                onOpenSettings = callbacks.onOpenQuickSettings
            )
        }

        // Bouncing expressive AI avatar floating directly above the compact capsule
        FloatingBouncingAvatarOverlay(
            mood = state.avatarMood,
            reactionText = state.latestReactionLabel.ifBlank {
                if (state.visualState == OverlayVisualState.IDLE) "" else state.statusLabel
            },
            audioLevel = state.activeAudioLevel,
            avatarSize = AvatarSize.MD,
            avatarShape = AvatarShape.SQUIRCLE,
            draggable = false,
            onAvatarTap = callbacks.onMicTap
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .ambientBottomGlow(strength = if (state.visualState == OverlayVisualState.IDLE) 0.36f else 0.58f)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(40.dp),
                    ambientColor = OverlayPalette.PrimaryBlue,
                    spotColor = OverlayPalette.Cyan
                )
                .clip(RoundedCornerShape(40.dp))
                .testTag("overlay_compact_capsule")
        ) {
            CapsuleAuroraCanvas(
                visualState = state.visualState,
                audioLevel = state.activeAudioLevel,
                taskProgress = state.taskProgress,
                compactMode = true,
                cornerRadiusDp = 40f,
                modifier = Modifier.matchParentSize()
            )

            // Main button row (buttons stay 100% clickable, never intercepted by drag)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularGlassIconButton(
                    icon = if (state.isAttachmentsExpanded) Icons.Rounded.Close else Icons.Outlined.Add,
                    contentDescription = if (state.isAttachmentsExpanded) "Close tools" else "Additional assistant actions",
                    testTag = "overlay_plus_button",
                    onClick = callbacks.onToggleAttachments
                )

                // Centre label: "Ask JARVIS" (tap to type)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Type or ask JARVIS",
                            onClick = callbacks.onEnterInputMode
                        )
                        .padding(horizontal = 6.dp)
                        .testTag("overlay_ask_text_area")
                ) {
                    Text(
                        text = "Ask JARVIS",
                        color = OverlayPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                CircularGlassIconButton(
                    icon = Icons.Outlined.Mic,
                    contentDescription = "Speak to JARVIS",
                    testTag = "overlay_mic_button",
                    onClick = callbacks.onMicTap
                )

                CircularGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Hide JARVIS overlay",
                    testTag = "overlay_close_button",
                    tint = OverlayPalette.TextSecondary,
                    onClick = callbacks.onCloseOverlay
                )
            }

            // Dedicated drag handle layered cleanly at top centre
            CapsuleDragHandle(
                onDragDelta = callbacks.onDragDelta,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

/**
 * Expanded Mode (~70% width, min 300dp, max 540dp).
 * Expands vertically to display genuine audio-reactive visualizer, live transcription,
 * streaming AI response preview, task progress, approval controls, and quick actions.
 */
@Composable
fun ExpandedFloatingCapsule(
    state: OverlayUiState,
    callbacks: OverlayCallbacks
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .alpha(state.overlayOpacity.coerceIn(0.65f, 1f))
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = state.isAttachmentsExpanded,
            enter = fadeIn(tween(150)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(110)) + slideOutVertically { it / 2 }
        ) {
            OverlayAttachmentTray(
                language = state.language,
                isScreenAnalyzing = state.isScreenAnalyzing,
                onReadScreen = callbacks.onReadScreen,
                onQuickCommand = callbacks.onQuickCommand,
                onCycleLanguage = callbacks.onCycleLanguage,
                onOpenConversation = callbacks.onOpenConversation,
                onOpenSettings = callbacks.onOpenQuickSettings
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .ambientBottomGlow(strength = 0.62f)
                .shadow(
                    elevation = 20.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = OverlayPalette.PrimaryBlue,
                    spotColor = OverlayPalette.Cyan
                )
                .clip(RoundedCornerShape(32.dp))
                .testTag("overlay_expanded_capsule")
        ) {
            CapsuleAuroraCanvas(
                visualState = state.visualState,
                audioLevel = state.activeAudioLevel,
                taskProgress = state.taskProgress,
                compactMode = false,
                cornerRadiusDp = 32f,
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Dedicated top drag handle
                CapsuleDragHandle(onDragDelta = callbacks.onDragDelta)

                // Status header row: status dot/label + EN/HI/TE switch + Minimize + Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        JarvisAvatar(
                            mood = state.avatarMood,
                            size = AvatarSize.SM,
                            shape = AvatarShape.SQUIRCLE,
                            audioLevel = state.activeAudioLevel,
                            onClick = callbacks.onMicTap,
                            modifier = Modifier.testTag("overlay_expanded_avatar")
                        )
                        val dotColor = when (state.visualState) {
                            OverlayVisualState.ERROR -> OverlayPalette.ErrorAccent
                            OverlayVisualState.WAITING_APPROVAL -> OverlayPalette.ApprovalAccent
                            OverlayVisualState.LISTENING, OverlayVisualState.SPEAKING -> OverlayPalette.Cyan
                            OverlayVisualState.THINKING -> OverlayPalette.PrimaryBlue
                            else -> OverlayPalette.Cyan.copy(alpha = 0.72f)
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = state.statusLabel,
                            color = OverlayPalette.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Compact language switcher (English / Telugu / Hindi)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(30.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, OverlayPalette.GlassButtonBorder, RoundedCornerShape(15.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Switch voice language",
                                onClick = callbacks.onCycleLanguage
                            )
                            .padding(horizontal = 10.dp)
                            .testTag("overlay_language_chip")
                    ) {
                        Text(
                            text = OverlayBoundsMath.shortLanguageTag(state.language),
                            color = OverlayPalette.Cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = callbacks.onMinimizeToCompact,
                        modifier = Modifier.testTag("overlay_minimize_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize to compact capsule",
                            tint = OverlayPalette.TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(
                        onClick = callbacks.onCloseOverlay,
                        modifier = Modifier.testTag("overlay_expanded_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hide JARVIS overlay",
                            tint = OverlayPalette.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Genuine Audio-Reactive Visualizer Strip
                if (state.visualState in setOf(
                        OverlayVisualState.LISTENING,
                        OverlayVisualState.SPEAKING,
                        OverlayVisualState.THINKING
                    )
                ) {
                    RealAudioVisualizer(
                        visualState = state.visualState,
                        micAudioLevel = state.micAudioLevel,
                        ttsAudioLevel = state.ttsAudioLevel,
                        isSystemTtsSpeaking = state.isSystemTtsSpeaking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .padding(horizontal = 10.dp)
                    )
                }

                // Live transcription line
                if (state.transcript.isNotBlank()) {
                    Text(
                        text = state.transcript,
                        color = OverlayPalette.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                            .testTag("overlay_live_transcript")
                    )
                }

                // Streaming AI response preview (bounded vertical height so it never fills the screen)
                if (state.responseText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .heightIn(max = 128.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = state.responseText,
                            color = OverlayPalette.TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.testTag("overlay_response_preview")
                        )
                    }
                }

                // Multi-step task progress indicator
                if (state.visualState == OverlayVisualState.EXECUTING && state.taskLabel.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = state.taskLabel,
                            color = OverlayPalette.Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            progress = { state.taskProgress.coerceIn(0f, 1f) },
                            color = OverlayPalette.Cyan,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }

                // Approval card (explicit user confirmation)
                if (state.visualState == OverlayVisualState.WAITING_APPROVAL) {
                    InlineApprovalSection(
                        title = state.approvalTitle,
                        summary = state.approvalSummary,
                        actionLabel = state.approvalActionLabel,
                        onApprove = callbacks.onApprove,
                        onCancel = callbacks.onCancelApproval
                    )
                }

                // Attractive error state with retry
                if (state.visualState == OverlayVisualState.ERROR) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(OverlayPalette.ErrorAccent.copy(alpha = 0.14f))
                            .border(1.dp, OverlayPalette.ErrorAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = state.errorMessage ?: "Connection interrupted. Please try again.",
                            color = OverlayPalette.ErrorAccent,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = callbacks.onRetryLast,
                            modifier = Modifier.testTag("overlay_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry last request",
                                tint = OverlayPalette.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Bottom action row inside expanded capsule
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularGlassIconButton(
                        icon = if (state.isAttachmentsExpanded) Icons.Rounded.Close else Icons.Outlined.Add,
                        contentDescription = "Additional assistant actions",
                        testTag = "overlay_expanded_plus_button",
                        onClick = callbacks.onToggleAttachments
                    )

                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Type a command",
                                onClick = callbacks.onEnterInputMode
                            )
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "Ask JARVIS...",
                            color = OverlayPalette.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }

                    CircularGlassIconButton(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Open full conversation",
                        testTag = "overlay_conversation_button",
                        onClick = callbacks.onOpenConversation
                    )

                    val isActiveVoice = state.visualState == OverlayVisualState.LISTENING ||
                        state.visualState == OverlayVisualState.SPEAKING
                    CircularGlassIconButton(
                        icon = when (state.visualState) {
                            OverlayVisualState.LISTENING -> Icons.Rounded.GraphicEq
                            OverlayVisualState.SPEAKING -> Icons.Rounded.Stop
                            else -> Icons.Outlined.Mic
                        },
                        contentDescription = when (state.visualState) {
                            OverlayVisualState.LISTENING -> "Stop listening"
                            OverlayVisualState.SPEAKING -> "Stop speaking"
                            else -> "Start voice input"
                        },
                        testTag = "overlay_expanded_mic_button",
                        highlighted = isActiveVoice,
                        tint = if (isActiveVoice) Color.White else OverlayPalette.TextPrimary,
                        onClick = callbacks.onMicTap
                    )
                }
            }
        }
    }
}

/**
 * Keyboard-enabled compact input capsule preserving floating proportions.
 */
@Composable
fun CompactInputCapsule(
    state: OverlayUiState,
    callbacks: OverlayCallbacks
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .alpha(state.overlayOpacity.coerceIn(0.65f, 1f))
            .ambientBottomGlow(strength = 0.48f)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(40.dp),
                ambientColor = OverlayPalette.PrimaryBlue,
                spotColor = OverlayPalette.Cyan
            )
            .clip(RoundedCornerShape(40.dp))
            .testTag("overlay_compact_input_capsule")
    ) {
        CapsuleAuroraCanvas(
            visualState = state.visualState,
            audioLevel = state.activeAudioLevel,
            taskProgress = state.taskProgress,
            compactMode = true,
            cornerRadiusDp = 40f,
            modifier = Modifier.matchParentSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularGlassIconButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Back to compact capsule",
                testTag = "overlay_input_minimize_button",
                onClick = callbacks.onMinimizeToCompact
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (state.typedQuery.isEmpty()) {
                    Text(
                        text = "Ask JARVIS",
                        color = OverlayPalette.TextSecondary,
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = state.typedQuery,
                    onValueChange = callbacks.onTypedQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = OverlayPalette.TextPrimary,
                        fontSize = 15.sp
                    ),
                    cursorBrush = SolidColor(OverlayPalette.Cyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (state.typedQuery.isNotBlank()) {
                                callbacks.onSubmitQuery(state.typedQuery.trim())
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("overlay_query_input")
                )
            }

            CircularGlassIconButton(
                icon = Icons.Outlined.Mic,
                contentDescription = "Voice input",
                testTag = "overlay_input_mic_button",
                onClick = callbacks.onMicTap
            )

            val hasQuery = state.typedQuery.isNotBlank()
            CircularGlassIconButton(
                icon = if (hasQuery) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Close,
                contentDescription = if (hasQuery) "Send message to JARVIS" else "Hide overlay",
                testTag = if (hasQuery) "overlay_send_button" else "overlay_input_close_button",
                highlighted = hasQuery,
                onClick = {
                    if (hasQuery) {
                        callbacks.onSubmitQuery(state.typedQuery.trim())
                    } else {
                        callbacks.onCloseOverlay()
                    }
                }
            )
        }

        CapsuleDragHandle(
            onDragDelta = callbacks.onDragDelta,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun OverlayAttachmentTray(
    language: com.example.settings.AssistantLanguage,
    isScreenAnalyzing: Boolean,
    onReadScreen: () -> Unit,
    onQuickCommand: (String) -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenConversation: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayPalette.Capsule.copy(alpha = 0.95f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OverlayPalette.GlassButtonBorder, RoundedCornerShape(22.dp))
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OverlayQuickChip(
                icon = Icons.Outlined.ScreenshotMonitor,
                label = if (isScreenAnalyzing) "Reading..." else "Read Screen",
                onClick = onReadScreen,
                highlight = true
            )
            OverlayQuickChip(
                icon = Icons.Outlined.ChatBubbleOutline,
                label = "Conversation",
                onClick = onOpenConversation
            )
            OverlayQuickChip(
                icon = Icons.Outlined.Translate,
                label = OverlayBoundsMath.shortLanguageTag(language),
                onClick = onCycleLanguage
            )
            OverlayQuickChip(
                icon = Icons.Outlined.Search,
                label = "Tap Search",
                onClick = { onQuickCommand("tap search") }
            )
            OverlayQuickChip(
                icon = Icons.Outlined.SwipeDown,
                label = "Scroll",
                onClick = { onQuickCommand("scroll down") }
            )
            OverlayQuickChip(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                label = "Back",
                onClick = { onQuickCommand("go back") }
            )
            OverlayQuickChip(
                icon = Icons.Outlined.Home,
                label = "Home",
                onClick = { onQuickCommand("go home") }
            )
            OverlayQuickChip(
                icon = Icons.Outlined.Settings,
                label = "Options",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun OverlayQuickChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlight: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (highlight) OverlayPalette.PrimaryBlue.copy(alpha = 0.28f)
                else Color.White.copy(alpha = 0.08f)
            )
            .border(
                width = 1.dp,
                color = if (highlight) OverlayPalette.Cyan.copy(alpha = 0.62f)
                else OverlayPalette.GlassButtonBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlight) OverlayPalette.Cyan else OverlayPalette.TextPrimary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = OverlayPalette.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun InlineApprovalSection(
    title: String,
    summary: String,
    actionLabel: String,
    onApprove: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(OverlayPalette.ApprovalAccent.copy(alpha = 0.12f))
            .border(1.dp, OverlayPalette.ApprovalAccent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .padding(12.dp)
    ) {
        Text(
            text = title.ifBlank { "Approval Required" },
            color = OverlayPalette.ApprovalAccent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = summary,
                color = OverlayPalette.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(role = Role.Button, onClick = onCancel)
                    .testTag("overlay_cancel_approval_button")
            ) {
                Text("Cancel", color = OverlayPalette.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(OverlayPalette.PrimaryBlue, OverlayPalette.Cyan)
                        )
                    )
                    .clickable(role = Role.Button, onClick = onApprove)
                    .testTag("overlay_approve_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = OverlayPalette.Background,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = actionLabel.ifBlank { "Approve" },
                    color = OverlayPalette.Background,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GeminiQuickSettingsPanel(
    state: OverlayUiState,
    callbacks: OverlayCallbacks
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = OverlayPalette.Background.copy(alpha = 0.96f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.18f), OverlayPalette.Cyan.copy(alpha = 0.65f))
                ),
                shape = RoundedCornerShape(26.dp)
            )
            .testTag("overlay_quick_settings_panel")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "JARVIS Overlay",
                    color = OverlayPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (state.wakeServiceRunning) "Wake ON" else "Wake OFF",
                    color = if (state.wakeServiceRunning) OverlayPalette.Cyan else OverlayPalette.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            QuickSettingsRow(
                icon = Icons.Rounded.Hearing,
                label = if (state.wakeServiceRunning) "Stop \"Hey JARVIS\" Wake Service" else "Start \"Hey JARVIS\" Wake Service",
                accent = state.wakeServiceRunning,
                onClick = callbacks.onToggleWakeService
            )
            QuickSettingsRow(
                icon = Icons.Outlined.ChatBubbleOutline,
                label = "Open Full Conversation",
                onClick = callbacks.onOpenConversation
            )
            QuickSettingsRow(
                icon = Icons.Outlined.OpenInFull,
                label = "Open Full-Screen Voice HUD",
                onClick = callbacks.onOpenFullHud
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(onClick = callbacks.onCloseOverlay)
                        .testTag("overlay_hide_button")
                ) {
                    Text("Hide", color = OverlayPalette.TextPrimary, fontSize = 13.sp)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(OverlayPalette.PrimaryBlue.copy(alpha = 0.28f))
                        .clickable(onClick = callbacks.onCloseQuickSettings)
                        .testTag("overlay_quick_settings_close")
                ) {
                    Text("Done", color = OverlayPalette.Cyan, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun QuickSettingsRow(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (accent) OverlayPalette.PrimaryBlue.copy(alpha = 0.22f)
                else Color.White.copy(alpha = 0.06f)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accent) OverlayPalette.Cyan else OverlayPalette.TextPrimary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = OverlayPalette.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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

data class OverlayCallbacks(
    val onOrbTap: () -> Unit,
    val onOrbLongPress: () -> Unit,
    val onOrbDragDelta: (dx: Float, dy: Float) -> Unit,
    val onCapsuleDragDelta: (dx: Float, dy: Float) -> Unit,
    val onMicTap: () -> Unit,
    val onCloseCapsule: () -> Unit,
    val onToggleAttachments: () -> Unit,
    val onReadScreen: () -> Unit,
    val onEnterInputMode: () -> Unit,
    val onTypedQueryChange: (String) -> Unit,
    val onSubmitQuery: (String) -> Unit,
    val onQuickCommand: (String) -> Unit,
    val onApprove: () -> Unit,
    val onCancelApproval: () -> Unit,
    val onToggleWakeService: () -> Unit,
    val onOpenFullHud: () -> Unit,
    val onOpenMainApp: () -> Unit,
    val onHideOverlay: () -> Unit,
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
                initialScale = 0.88f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
            )) togetherWith (fadeOut(tween(130)) + scaleOut(targetScale = 0.90f))
        },
        label = "overlay_mode_transition",
        modifier = modifier
    ) { mode ->
        when (mode) {
            OverlayMode.IDLE_ORB -> GeminiIdleOrbComposable(
                state = state,
                onTap = callbacks.onOrbTap,
                onLongPress = callbacks.onOrbLongPress,
                onDragDelta = callbacks.onOrbDragDelta
            )

            OverlayMode.EXPANDED_CAPSULE -> GeminiFloatingCapsuleComposable(
                state = state,
                callbacks = callbacks
            )

            OverlayMode.COMPACT_INPUT -> GeminiCompactInputCapsule(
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GeminiIdleOrbComposable(
    state: OverlayUiState,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDragDelta: (Float, Float) -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(state.orbSizeDp.dp)
            .minimumInteractiveComponentSize()
            .alpha(state.overlayOpacity.coerceIn(0.4f, 1f))
            .semantics { contentDescription = "JARVIS floating assistant orb. Tap to open, long-press for quick settings." }
            .testTag("overlay_idle_orb")
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Open JARVIS overlay",
                onLongClickLabel = "Open JARVIS quick settings",
                onClick = onTap,
                onLongClick = onLongPress
            )
    ) {
        IdleOrbNebulaCanvas(
            audioLevel = state.audioLevel,
            visualState = state.visualState,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun GeminiFloatingCapsuleComposable(
    state: OverlayUiState,
    callbacks: OverlayCallbacks
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(state.overlayOpacity.coerceIn(0.55f, 1f))
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Optional expanded response preview card only when reply/error exceeds the slim bar
        val showExpandedReply = state.responseText.isNotBlank() &&
            state.responseText.length > 52 &&
            state.visualState in setOf(OverlayVisualState.SPEAKING, OverlayVisualState.IDLE)
        AnimatedVisibility(
            visible = showExpandedReply,
            enter = fadeIn(tween(180)) + slideInVertically { it / 3 },
            exit = fadeOut(tween(120)) + slideOutVertically { it / 3 }
        ) {
            OverlayResponseCard(
                text = state.responseText,
                onOpenApp = callbacks.onOpenMainApp,
                onDismiss = callbacks.onCloseCapsule
            )
        }

        // Expandable `+` quick tools tray
        AnimatedVisibility(
            visible = state.isAttachmentsExpanded,
            enter = fadeIn(tween(160)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically { it / 2 }
        ) {
            OverlayAttachmentTray(
                isScreenAnalyzing = state.isScreenAnalyzing,
                onReadScreen = callbacks.onReadScreen,
                onQuickCommand = callbacks.onQuickCommand,
                onOpenChat = callbacks.onOpenMainApp
            )
        }

        // Explicit approval bar (for consequential agent/automation actions)
        AnimatedVisibility(
            visible = state.visualState == OverlayVisualState.WAITING_APPROVAL,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically { it / 2 }
        ) {
            OverlayApprovalCard(
                title = state.approvalTitle,
                summary = state.approvalSummary,
                actionLabel = state.approvalActionLabel,
                onApprove = callbacks.onApprove,
                onCancel = callbacks.onCancelApproval
            )
        }

        // Main Gemini-style black translucent floating capsule with glowing blue/cyan bottom edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(32.dp),
                    ambientColor = OverlayPalette.ElectricBlue,
                    spotColor = OverlayPalette.Cyan
                )
                .clip(RoundedCornerShape(32.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        callbacks.onCapsuleDragDelta(dragAmount.x, dragAmount.y)
                    }
                }
                .testTag("overlay_expanded_capsule")
        ) {
            CapsuleAuroraCanvas(
                visualState = state.visualState,
                audioLevel = state.audioLevel,
                taskProgress = state.taskProgress,
                compactMode = false,
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Subtle top drag handle indicator
                Box(
                    modifier = Modifier
                        .padding(top = 5.dp)
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.24f))
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // LEFT: + button & circular glass screen-attach button
                    IconButton(
                        onClick = callbacks.onToggleAttachments,
                        modifier = Modifier.testTag("overlay_plus_button")
                    ) {
                        Icon(
                            imageVector = if (state.isAttachmentsExpanded) Icons.Rounded.Close else Icons.Outlined.Add,
                            contentDescription = if (state.isAttachmentsExpanded) "Close tools" else "More tools and attachments",
                            tint = OverlayPalette.TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = callbacks.onReadScreen,
                        modifier = Modifier.testTag("overlay_screen_attach_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(OverlayPalette.GlassButtonBg)
                        ) {
                            if (state.isScreenAnalyzing) {
                                CircularProgressIndicator(
                                    color = OverlayPalette.Cyan,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.ScreenshotMonitor,
                                    contentDescription = "Inspect current screen",
                                    tint = OverlayPalette.TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // CENTER: Ask JARVIS / live transcript / status (tap to open keyboard input)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Type a command to JARVIS",
                                onClick = callbacks.onEnterInputMode
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("overlay_ask_text_area")
                    ) {
                        CapsuleCenterContent(state = state)
                    }

                    // RIGHT: Microphone button & Close button
                    IconButton(
                        onClick = callbacks.onMicTap,
                        modifier = Modifier.testTag("overlay_mic_button")
                    ) {
                        val isActiveVoice = state.visualState == OverlayVisualState.LISTENING ||
                            state.visualState == OverlayVisualState.SPEAKING
                        Icon(
                            imageVector = when (state.visualState) {
                                OverlayVisualState.LISTENING -> Icons.Rounded.GraphicEq
                                OverlayVisualState.SPEAKING -> Icons.Rounded.Stop
                                else -> Icons.Outlined.Mic
                            },
                            contentDescription = when (state.visualState) {
                                OverlayVisualState.LISTENING -> "Stop listening"
                                OverlayVisualState.SPEAKING -> "Stop speaking"
                                else -> "Speak to JARVIS"
                            },
                            tint = if (isActiveVoice) OverlayPalette.Cyan else OverlayPalette.TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    IconButton(
                        onClick = callbacks.onCloseCapsule,
                        modifier = Modifier.testTag("overlay_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Minimize overlay to orb",
                            tint = OverlayPalette.TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleCenterContent(state: OverlayUiState) {
    when (state.visualState) {
        OverlayVisualState.LISTENING -> {
            val label = state.transcript.ifBlank { "Listening..." }
            Text(
                text = label,
                color = OverlayPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        OverlayVisualState.THINKING -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    color = OverlayPalette.Cyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "JARVIS is thinking...",
                    color = OverlayPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OverlayVisualState.SPEAKING -> {
            Text(
                text = state.responseText.ifBlank { "Speaking..." },
                color = OverlayPalette.TextPrimary,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        OverlayVisualState.EXECUTING -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = state.taskLabel.ifBlank { "Running task..." },
                    color = OverlayPalette.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.taskProgress > 0f) {
                    LinearProgressIndicator(
                        progress = { state.taskProgress.coerceIn(0f, 1f) },
                        color = OverlayPalette.Cyan,
                        trackColor = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
        }

        OverlayVisualState.WAITING_APPROVAL -> {
            Text(
                text = "Approval required",
                color = OverlayPalette.ApprovalAccent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        OverlayVisualState.ERROR -> {
            Text(
                text = state.errorMessage ?: "Something went wrong",
                color = OverlayPalette.ErrorAccent,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        OverlayVisualState.IDLE -> {
            val text = state.responseText.takeIf { it.isNotBlank() && it.length <= 52 } ?: "Ask JARVIS"
            Text(
                text = text,
                color = if (text == "Ask JARVIS") OverlayPalette.TextSecondary else OverlayPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Compact docked input pill matching the keyboard-ready floating bar layout:
 * subtle top handle, +, live text input ("Ask JARVIS"), microphone, and wave/send button.
 */
@Composable
fun GeminiCompactInputCapsule(
    state: OverlayUiState,
    callbacks: OverlayCallbacks
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(state.overlayOpacity.coerceIn(0.6f, 1f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = state.isAttachmentsExpanded,
            enter = fadeIn(tween(150)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically { it / 2 }
        ) {
            OverlayAttachmentTray(
                isScreenAnalyzing = state.isScreenAnalyzing,
                onReadScreen = callbacks.onReadScreen,
                onQuickCommand = callbacks.onQuickCommand,
                onOpenChat = callbacks.onOpenMainApp
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = OverlayPalette.ElectricBlue,
                    spotColor = OverlayPalette.Cyan
                )
                .clip(RoundedCornerShape(30.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        callbacks.onCapsuleDragDelta(dragAmount.x, dragAmount.y)
                    }
                }
                .testTag("overlay_compact_input_capsule")
        ) {
            CapsuleAuroraCanvas(
                visualState = state.visualState,
                audioLevel = state.audioLevel,
                taskProgress = state.taskProgress,
                compactMode = true,
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = callbacks.onToggleAttachments,
                        modifier = Modifier.testTag("overlay_input_plus_button")
                    ) {
                        Icon(
                            imageVector = if (state.isAttachmentsExpanded) Icons.Rounded.Close else Icons.Outlined.Add,
                            contentDescription = "Tools and quick actions",
                            tint = OverlayPalette.TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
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

                    IconButton(
                        onClick = callbacks.onMicTap,
                        modifier = Modifier.testTag("overlay_input_mic_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = "Voice input",
                            tint = OverlayPalette.TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    val hasQuery = state.typedQuery.isNotBlank()
                    IconButton(
                        onClick = {
                            if (hasQuery) {
                                callbacks.onSubmitQuery(state.typedQuery.trim())
                            } else {
                                callbacks.onMicTap()
                            }
                        },
                        modifier = Modifier.testTag(if (hasQuery) "overlay_send_button" else "overlay_wave_button")
                    ) {
                        Icon(
                            imageVector = if (hasQuery) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.GraphicEq,
                            contentDescription = if (hasQuery) "Send to JARVIS" else "Start live voice",
                            tint = if (hasQuery) OverlayPalette.Cyan else OverlayPalette.TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayAttachmentTray(
    isScreenAnalyzing: Boolean,
    onReadScreen: () -> Unit,
    onQuickCommand: (String) -> Unit,
    onOpenChat: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayPalette.MainSurface.copy(alpha = 0.94f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OverlayPalette.GlassDivider, RoundedCornerShape(22.dp))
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
                icon = Icons.Outlined.ChatBubbleOutline,
                label = "Open Chat",
                onClick = onOpenChat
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
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (highlight) OverlayPalette.ElectricBlue.copy(alpha = 0.24f)
                else Color.White.copy(alpha = 0.08f)
            )
            .border(
                width = 1.dp,
                color = if (highlight) OverlayPalette.Cyan.copy(alpha = 0.55f)
                else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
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
private fun OverlayResponseCard(
    text: String,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayPalette.MainSurface.copy(alpha = 0.94f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(OverlayPalette.GlassTopHighlight, OverlayPalette.Cyan.copy(alpha = 0.35f))
                ),
                shape = RoundedCornerShape(22.dp)
            )
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "JARVIS",
                    color = OverlayPalette.Cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                )
                Row {
                    Text(
                        text = "Open Chat",
                        color = OverlayPalette.Glow,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenApp)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "Hide",
                        color = OverlayPalette.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = text,
                color = OverlayPalette.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OverlayApprovalCard(
    title: String,
    summary: String,
    actionLabel: String,
    onApprove: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayPalette.MainSurface.copy(alpha = 0.96f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OverlayPalette.ApprovalAccent.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title.ifBlank { "Approval Required" },
                color = OverlayPalette.ApprovalAccent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = summary,
                    color = OverlayPalette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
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
                    Text("Cancel", color = OverlayPalette.TextPrimary, fontWeight = FontWeight.Medium)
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
                                listOf(OverlayPalette.ElectricBlue, OverlayPalette.Cyan)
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.18f), OverlayPalette.Cyan.copy(alpha = 0.6f))
                ),
                shape = RoundedCornerShape(26.dp)
            )
            .testTag("overlay_quick_settings_panel")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = OverlayPalette.Cyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "JARVIS Overlay",
                        color = OverlayPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = if (state.wakeServiceRunning) "Wake ON" else "Wake OFF",
                    color = if (state.wakeServiceRunning) OverlayPalette.Cyan else OverlayPalette.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            QuickSettingsRow(
                icon = Icons.Rounded.Hearing,
                label = if (state.wakeServiceRunning) "Pause \"Hey JARVIS\" Wake Service" else "Enable \"Hey JARVIS\" Wake Service",
                accent = state.wakeServiceRunning,
                onClick = callbacks.onToggleWakeService
            )
            QuickSettingsRow(
                icon = Icons.Outlined.OpenInFull,
                label = "Open Full-Screen Voice HUD",
                onClick = callbacks.onOpenFullHud
            )
            QuickSettingsRow(
                icon = Icons.Outlined.ChatBubbleOutline,
                label = "Open JARVIS App",
                onClick = callbacks.onOpenMainApp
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
                        .clickable(onClick = callbacks.onHideOverlay)
                        .testTag("overlay_hide_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = null,
                            tint = OverlayPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("Hide", color = OverlayPalette.TextPrimary, fontSize = 13.sp)
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(OverlayPalette.ElectricBlue.copy(alpha = 0.25f))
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
                if (accent) OverlayPalette.ElectricBlue.copy(alpha = 0.20f)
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

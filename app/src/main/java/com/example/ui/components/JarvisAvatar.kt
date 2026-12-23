package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.JarvisCoreState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * All 12 color presets faithfully ported from the expressive blinking AI Avatar spec.
 */
enum class AvatarColor(
    val id: String,
    val coreColor: Color,
    val midColor: Color,
    val rimColor: Color,
    val edgeColor: Color,
    val glowColor: Color,
    val irisBottomColor: Color
) {
    BLUE(
        id = "blue",
        coreColor = Color(0xFF0D4D9A),
        midColor = Color(0xFF3D7DD8),
        rimColor = Color(0xFF6FB3FF),
        edgeColor = Color(0xFFE0EEFF),
        glowColor = Color(0xFF1466D8),
        irisBottomColor = Color(0xFFD4ECFF)
    ),
    ORANGE(
        id = "orange",
        coreColor = Color(0xFFA63E10),
        midColor = Color(0xFFE27A2A),
        rimColor = Color(0xFFFFB46A),
        edgeColor = Color(0xFFFFE8CC),
        glowColor = Color(0xFFE86400),
        irisBottomColor = Color(0xFFFFD9B8)
    ),
    RED(
        id = "red",
        coreColor = Color(0xFFA60033),
        midColor = Color(0xFFE74668),
        rimColor = Color(0xFFFF8AAA),
        edgeColor = Color(0xFFFFD6E8),
        glowColor = Color(0xFFDF185C),
        irisBottomColor = Color(0xFFFFCDE4)
    ),
    GREEN(
        id = "green",
        coreColor = Color(0xFF0A6633),
        midColor = Color(0xFF2AA666),
        rimColor = Color(0xFF73D9A6),
        edgeColor = Color(0xFFDCF8EA),
        glowColor = Color(0xFF10A858),
        irisBottomColor = Color(0xFFCCF5E0)
    ),
    PURPLE(
        id = "purple",
        coreColor = Color(0xFF4D1E99),
        midColor = Color(0xFF8352D8),
        rimColor = Color(0xFFB58BFF),
        edgeColor = Color(0xFFECE2FF),
        glowColor = Color(0xFF7036DF),
        irisBottomColor = Color(0xFFE2D4FF)
    ),
    YELLOW(
        id = "yellow",
        coreColor = Color(0xFF996E00),
        midColor = Color(0xFFD9A61A),
        rimColor = Color(0xFFFFD259),
        edgeColor = Color(0xFFFFF5CC),
        glowColor = Color(0xFFDC9E00),
        irisBottomColor = Color(0xFFFFEEB3)
    ),
    CYAN(
        id = "cyan",
        coreColor = Color(0xFF006B7D),
        midColor = Color(0xFF19A8BF),
        rimColor = Color(0xFF6ADEEF),
        edgeColor = Color(0xFFD8F8FD),
        glowColor = Color(0xFF00A5BF),
        irisBottomColor = Color(0xFFC4F3FB)
    ),
    PINK(
        id = "pink",
        coreColor = Color(0xFF99185C),
        midColor = Color(0xFFDB4A96),
        rimColor = Color(0xFFFF91C8),
        edgeColor = Color(0xFFFFE0F0),
        glowColor = Color(0xFFD42882),
        irisBottomColor = Color(0xFFFFD1E8)
    ),
    INDIGO(
        id = "indigo",
        coreColor = Color(0xFF24288C),
        midColor = Color(0xFF5057C9),
        rimColor = Color(0xFF8C94F5),
        edgeColor = Color(0xFFE0E3FF),
        glowColor = Color(0xFF3F45C4),
        irisBottomColor = Color(0xFFD1D6FF)
    ),
    LIME(
        id = "lime",
        coreColor = Color(0xFF4E7A00),
        midColor = Color(0xFF86B81A),
        rimColor = Color(0xFFC2EB59),
        edgeColor = Color(0xFFF0FCCC),
        glowColor = Color(0xFF77B300),
        irisBottomColor = Color(0xFFE3F8B3)
    ),
    TURQUOISE(
        id = "turquoise",
        coreColor = Color(0xFF006B60),
        midColor = Color(0xFF19A899),
        rimColor = Color(0xFF6ADBD0),
        edgeColor = Color(0xFFD6FAF6),
        glowColor = Color(0xFF00A696),
        irisBottomColor = Color(0xFFC2F5F0)
    ),
    VIOLET(
        id = "violet",
        coreColor = Color(0xFF66148A),
        midColor = Color(0xFF9E3EC4),
        rimColor = Color(0xFFCC80EB),
        edgeColor = Color(0xFFF3DEFF),
        glowColor = Color(0xFF8C25BD),
        irisBottomColor = Color(0xFFE8CCFA)
    )
}

enum class AvatarSize(val dp: Dp) {
    SM(32.dp),
    MD(48.dp),
    LG(64.dp)
}

enum class AvatarShape {
    CIRCLE,
    SQUARE,
    SQUIRCLE
}

/**
 * Expressive moods driving avatar color, floating bounce physics, and eye animation.
 */
enum class AvatarMood(
    val defaultColor: AvatarColor,
    val label: String,
    val floatAmplitudeDp: Float,
    val floatPeriodMs: Int
) {
    IDLE(AvatarColor.BLUE, "Ready", 4.5f, 2800),
    LISTENING(AvatarColor.CYAN, "Listening", 7.5f, 1200),
    THINKING(AvatarColor.INDIGO, "Thinking", 5.5f, 1500),
    SPEAKING(AvatarColor.ORANGE, "Speaking", 9.0f, 680),
    HAPPY(AvatarColor.GREEN, "Happy", 10.0f, 760),
    EXCITED(AvatarColor.YELLOW, "Excited", 11.5f, 620),
    AFFECTION(AvatarColor.PINK, "Warm", 7.0f, 1100),
    PLAYFUL(AvatarColor.VIOLET, "Playful", 8.5f, 900),
    TECH(AvatarColor.TURQUOISE, "Focused", 4.5f, 1700),
    SURPRISED(AvatarColor.PURPLE, "Whoa!", 9.5f, 720),
    ERROR(AvatarColor.RED, "Alert", 3.0f, 540);

    companion object {
        fun fromText(text: String): AvatarMood {
            val lower = text.trim().lowercase()
            if (lower.isEmpty()) return IDLE

            val errorTerms = listOf(
                "error", "failed", "can't", "cannot", "unable", "sorry", "wrong",
                "offline", "timeout", "denied", "problem", "issue", "crash", "broken"
            )
            if (errorTerms.any { it in lower }) return ERROR

            val affectionTerms = listOf(
                "love", "miss you", "sweet", "thank you", "thanks a lot", "appreciate",
                "kind", "hug", "heart", "sweetheart", "buddy", "best friend", "proud of you"
            )
            if (affectionTerms.any { it in lower }) return AFFECTION

            val playfulTerms = listOf(
                "haha", "hehe", "lol", "joke", "funny", "roast", "silly", "wink", "prank", "meme"
            )
            if (playfulTerms.any { it in lower }) return PLAYFUL

            val excitedTerms = listOf(
                "awesome", "amazing", "incredible", "woohoo", "yay", "fantastic",
                "brilliant", "perfect", "let's go", "congrats", "congratulations", "celebrate"
            )
            if (excitedTerms.any { it in lower }) return EXCITED

            val surprisedTerms = listOf(
                "whoa", "wow", "omg", "seriously", "no way", "unbelievable", "shocking", "really?"
            )
            if (surprisedTerms.any { it in lower }) return SURPRISED

            val happyTerms = listOf(
                "happy", "great", "good morning", "good afternoon", "good evening",
                "nice", "glad", "smile", "hello", "hey", "hi ", "welcome", "done", "all set", "cheers"
            )
            if (happyTerms.any { it in lower } || lower == "hi") return HAPPY

            val techTerms = listOf(
                "code", "kotlin", "android", "api", "firebase", "compile", "debug",
                "build", "server", "battery", "settings", "alarm", "timer", "weather"
            )
            if (techTerms.any { it in lower }) return TECH

            if (lower.endsWith("?") || lower.startsWith("why ") || lower.startsWith("how ")) {
                return THINKING
            }

            return IDLE
        }

        fun fromCoreState(
            state: JarvisCoreState,
            messageText: String = ""
        ): AvatarMood = when (state) {
            JarvisCoreState.LISTENING, JarvisCoreState.ACTIVATING -> LISTENING
            JarvisCoreState.THINKING -> THINKING
            JarvisCoreState.SPEAKING -> SPEAKING
            JarvisCoreState.EXECUTING -> TECH
            JarvisCoreState.ERROR -> ERROR
            JarvisCoreState.SUCCESS -> {
                val msgMood = fromText(messageText)
                if (msgMood == IDLE) HAPPY else msgMood
            }
            JarvisCoreState.IDLE -> fromText(messageText)
        }
    }
}

private data class GrainSpeck(
    val xFrac: Float,
    val yFrac: Float,
    val alpha: Float,
    val isLight: Boolean
)

/**
 * Native Jetpack Compose port of the expressive blinking AI Avatar orb.
 * Supports all 12 color presets, 3 sizes, 3 shapes, 60 ms staggered blinking pill eyes,
 * mood-reactive gaze/expression, film-grain sheen, floating bounce, and elastic tap squish.
 */
@Composable
fun JarvisAvatar(
    modifier: Modifier = Modifier,
    blinking: Boolean = true,
    color: AvatarColor? = null,
    mood: AvatarMood = AvatarMood.IDLE,
    size: AvatarSize = AvatarSize.LG,
    sizeOverride: Dp? = null,
    shape: AvatarShape = AvatarShape.CIRCLE,
    floatingBounce: Boolean = true,
    audioLevel: Float = 0f,
    reactionKey: Int = 0,
    onClick: (() -> Unit)? = null
) {
    val resolvedColor = color ?: mood.defaultColor
    val visualSize = sizeOverride ?: size.dp

    val animatedCore by animateColorAsState(resolvedColor.coreColor, tween(420), label = "av_core")
    val animatedMid by animateColorAsState(resolvedColor.midColor, tween(420), label = "av_mid")
    val animatedRim by animateColorAsState(resolvedColor.rimColor, tween(420), label = "av_rim")
    val animatedEdge by animateColorAsState(resolvedColor.edgeColor, tween(420), label = "av_edge")
    val animatedGlow by animateColorAsState(resolvedColor.glowColor, tween(420), label = "av_glow")
    val animatedIrisBottom by animateColorAsState(resolvedColor.irisBottomColor, tween(420), label = "av_iris")

    val orbShape: Shape = remember(shape, visualSize) {
        when (shape) {
            AvatarShape.CIRCLE -> CircleShape
            AvatarShape.SQUARE -> RoundedCornerShape(visualSize * 0.14f)
            AvatarShape.SQUIRCLE -> RoundedCornerShape(visualSize * 0.36f)
        }
    }

    // Deterministic film grain speckles matching the subtle SVG turbulence texture overlay
    val grainSpecks = remember {
        val rng = Random(42_1337)
        List(72) {
            GrainSpeck(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                alpha = 0.03f + rng.nextFloat() * 0.055f,
                isLight = rng.nextBoolean()
            )
        }
    }

    // Elastic bouncy tap squish matching cubic-bezier(0.34, 1.56, 0.64, 1)
    val tapScaleX = remember { Animatable(1f) }
    val tapScaleY = remember { Animatable(1f) }
    val reactionOffsetY = remember { Animatable(0f) }
    val errorShakeX = remember { Animatable(0f) }
    var tapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(tapCount, reactionKey, mood) {
        if (tapCount > 0 || reactionKey > 0) {
            launch {
                tapScaleX.snapTo(1.16f)
                tapScaleX.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f)
                )
            }
            launch {
                tapScaleY.snapTo(1.28f)
                tapScaleY.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.40f, stiffness = 400f)
                )
            }
            launch {
                reactionOffsetY.snapTo(-14f)
                reactionOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.44f, stiffness = 360f)
                )
            }
        }
        if (mood == AvatarMood.ERROR) {
            launch {
                for (step in listOf(-7f, 7f, -5f, 5f, -2f, 0f)) {
                    errorShakeX.animateTo(step, tween(52, easing = FastOutSlowInEasing))
                }
            }
        } else {
            errorShakeX.animateTo(0f, tween(120))
        }
    }

    // Floating vertical bounce driven by mood + speaking audio level
    val infinite = rememberInfiniteTransition(label = "avatar_motion")
    val floatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = mood.floatPeriodMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "avatar_float_phase"
    )
    val floatOffsetY = if (floatingBounce) {
        val audioBoost = if (mood == AvatarMood.SPEAKING || mood == AvatarMood.LISTENING) {
            audioLevel.coerceIn(0f, 1f) * 6f
        } else 0f
        sin(floatPhase) * (mood.floatAmplitudeDp + audioBoost)
    } else 0f

    // 60 ms staggered blinking pill eyes (3.6s cycle, dips to 0.07 around 93-97%)
    val blinkLeft by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3600
                1f at 0
                1f at 3280
                0.07f at 3380
                0.07f at 3460
                1f at 3580
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "avatar_blink_left"
    )

    var rightEyeActive by remember { mutableStateOf(false) }
    LaunchedEffect(blinking) {
        rightEyeActive = false
        if (blinking) {
            delay(60L)
            rightEyeActive = true
        }
    }
    val blinkRightRaw by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3600
                1f at 0
                1f at 3340
                0.07f at 3440
                0.07f at 3520
                1f at 3600
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "avatar_blink_right"
    )

    // Subtle glancing motion when thinking or playful
    val glanceX by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "avatar_glance"
    )

    // Dynamic eye proportions per mood
    val targetEyeHeightScale = when (mood) {
        AvatarMood.HAPPY -> 0.56f
        AvatarMood.EXCITED -> 1.18f
        AvatarMood.SURPRISED -> 1.28f
        AvatarMood.LISTENING -> 1.10f + audioLevel.coerceIn(0f, 1f) * 0.16f
        AvatarMood.SPEAKING -> 0.92f + audioLevel.coerceIn(0f, 1f) * 0.25f + (sin(floatPhase * 2f) * 0.08f)
        AvatarMood.ERROR -> 0.68f
        AvatarMood.AFFECTION -> 0.78f
        else -> 1f
    }
    val eyeHeightScale by animateFloatAsState(
        targetValue = targetEyeHeightScale,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 360f),
        label = "eye_mood_height"
    )

    val eyeWidthScale by animateFloatAsState(
        targetValue = when (mood) {
            AvatarMood.HAPPY, AvatarMood.AFFECTION -> 1.18f
            AvatarMood.SURPRISED -> 1.14f
            AvatarMood.ERROR -> 1.22f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 360f),
        label = "eye_mood_width"
    )

    val eyeGazeX = when (mood) {
        AvatarMood.THINKING -> glanceX * (visualSize.value * 0.08f)
        AvatarMood.PLAYFUL -> (visualSize.value * 0.045f)
        else -> 0f
    }
    val eyeGazeY = when (mood) {
        AvatarMood.THINKING -> -(visualSize.value * 0.04f)
        AvatarMood.LISTENING -> -(visualSize.value * 0.025f)
        AvatarMood.HAPPY -> -(visualSize.value * 0.02f)
        AvatarMood.ERROR -> (visualSize.value * 0.02f)
        else -> 0f
    }

    val leftScaleY = if (blinking) blinkLeft * eyeHeightScale else eyeHeightScale
    val rightBase = if (blinking && rightEyeActive) blinkRightRaw else 1f
    val rightPlayfulSquint = if (mood == AvatarMood.PLAYFUL) 0.34f else 1f
    val rightScaleY = rightBase * eyeHeightScale * rightPlayfulSquint

    val orbBoxModifier = modifier
        .graphicsLayer {
            translationX = errorShakeX.value * density
            translationY = (floatOffsetY + reactionOffsetY.value) * density
            scaleX = tapScaleX.value
            scaleY = tapScaleY.value
            rotationZ = when (mood) {
                AvatarMood.THINKING -> glanceX * 4.5f
                AvatarMood.PLAYFUL -> 4f
                AvatarMood.HAPPY -> sin(floatPhase) * 3.2f
                else -> 0f
            }
        }
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Interact with JARVIS avatar",
                        onClick = {
                            tapCount++
                            onClick()
                        }
                    )
            } else {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    tapCount++
                }
            }
        )
        .semantics { contentDescription = "JARVIS avatar, ${mood.label}" }

    Box(
        contentAlignment = Alignment.Center,
        modifier = orbBoxModifier
    ) {
        // Outer ambient glow halo matching CSS box-shadow + sphere body
        Box(
            modifier = Modifier
                .size(visualSize)
                .drawBehind {
                    val glowRadius = this.size.minDimension * (0.98f + audioLevel.coerceIn(0f, 1f) * 0.16f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                animatedGlow.copy(alpha = 0.42f),
                                animatedGlow.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = center
                    )
                }
                .clip(orbShape)
        ) {
            // Sphere radial gradient, film-grain speckles, shine ellipse & depth vignette
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasW = this.size.width
                val canvasH = this.size.height
                val minDim = this.size.minDimension
                val maxDim = this.size.maxDimension
                val centerRadial = Offset(canvasW * 0.50f, canvasH * 0.45f)
                val sphereRadius = maxDim * 0.62f

                drawRect(
                    brush = Brush.radialGradient(
                        0.00f to animatedCore,
                        0.40f to animatedMid,
                        0.68f to animatedRim,
                        1.00f to animatedEdge,
                        center = centerRadial,
                        radius = sphereRadius
                    )
                )

                // Subtle bottom-right shadow depth for 3D glass roundness
                drawRect(
                    brush = Brush.radialGradient(
                        0.0f to Color.Transparent,
                        0.55f to Color.Black.copy(alpha = 0.10f),
                        1.0f to Color.Black.copy(alpha = 0.34f),
                        center = Offset(canvasW * 0.28f, canvasH * 0.25f),
                        radius = maxDim * 0.95f
                    )
                )

                // Monochrome grain noise overlay
                val speckSize = (minDim * 0.022f).coerceAtLeast(1f)
                for (speck in grainSpecks) {
                    drawRect(
                        color = if (speck.isLight) Color.White.copy(alpha = speck.alpha)
                        else Color.Black.copy(alpha = speck.alpha),
                        topLeft = Offset(speck.xFrac * canvasW, speck.yFrac * canvasH),
                        size = Size(speckSize, speckSize)
                    )
                }

                // Upper-left elliptical specular shine highlight
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.72f),
                            Color.White.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(canvasW * 0.30f, canvasH * 0.22f),
                        radius = minDim * 0.34f
                    ),
                    topLeft = Offset(canvasW * 0.11f, canvasH * 0.06f),
                    size = Size(canvasW * 0.44f, canvasH * 0.30f)
                )

                // Two expressive blinking pill eyes with 60ms stagger & iris gradient
                val eyeW = canvasW * 0.145f * eyeWidthScale
                val eyeH = canvasH * 0.265f
                val eyeGap = canvasW * 0.20f
                val eyeCenterY = canvasH * 0.52f + eyeGazeY * density
                val leftCenterX = canvasW * 0.50f - eyeGap * 0.5f - eyeW * 0.15f + eyeGazeX * density
                val rightCenterX = canvasW * 0.50f + eyeGap * 0.5f + eyeW * 0.15f + eyeGazeX * density

                val eyeBrush = Brush.linearGradient(
                    colors = listOf(Color.White, animatedIrisBottom),
                    start = Offset(0f, eyeCenterY - eyeH * 0.5f),
                    end = Offset(eyeW, eyeCenterY + eyeH * 0.5f)
                )

                val lH = (eyeH * leftScaleY).coerceAtLeast(canvasH * 0.025f)
                val rH = (eyeH * rightScaleY).coerceAtLeast(canvasH * 0.025f)

                drawRoundRect(
                    brush = eyeBrush,
                    topLeft = Offset(leftCenterX - eyeW / 2f, eyeCenterY - lH / 2f),
                    size = Size(eyeW, lH),
                    cornerRadius = CornerRadius(eyeW / 2f, eyeW / 2f)
                )

                drawRoundRect(
                    brush = eyeBrush,
                    topLeft = Offset(rightCenterX - eyeW / 2f, eyeCenterY - rH / 2f),
                    size = Size(eyeW, rH),
                    cornerRadius = CornerRadius(eyeW / 2f, eyeW / 2f)
                )
            }
        }
    }
}

/**
 * Floating bouncing companion overlay combining the expressive [JarvisAvatar]
 * with a compact live reaction pill showing JARVIS's current mood or short reply snippet.
 * Can be docked above the system overlay capsule or dragged freely inside the app.
 */
@Composable
fun FloatingBouncingAvatarOverlay(
    mood: AvatarMood,
    reactionText: String = "",
    audioLevel: Float = 0f,
    avatarSize: AvatarSize = AvatarSize.MD,
    avatarShape: AvatarShape = AvatarShape.SQUIRCLE,
    draggable: Boolean = false,
    onAvatarTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }
    var tapBurstKey by remember { mutableIntStateOf(0) }

    val pillVisible = reactionText.isNotBlank() || mood != AvatarMood.IDLE
    val pillLabel = reactionText.ifBlank { mood.label }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .then(
                if (draggable) {
                    Modifier
                        .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) }
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                            }
                        }
                } else {
                    Modifier
                }
            )
            .testTag("floating_bouncing_avatar_overlay")
    ) {
        AnimatedVisibility(
            visible = pillVisible,
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.85f,
                transformOrigin = TransformOrigin(0.5f, 1f)
            ),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.88f)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xE60E1016),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .widthIn(max = 210.dp)
                    .heightIn(min = 26.dp)
                    .border(
                        width = 1.dp,
                        color = mood.defaultColor.rimColor.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(mood.defaultColor.rimColor)
                    )
                    Text(
                        text = pillLabel,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        JarvisAvatar(
            mood = mood,
            size = avatarSize,
            shape = avatarShape,
            floatingBounce = true,
            audioLevel = audioLevel,
            reactionKey = tapBurstKey,
            onClick = {
                tapBurstKey++
                onAvatarTap()
            },
            modifier = Modifier.testTag("jarvis_avatar_orb")
        )
    }
}

package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CompanionState
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonError
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.StarlightWhite
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun KiaraAnimatedAvatar(
    state: CompanionState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 210.dp,
    showStateBadge: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "kiara_avatar")

    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    CompanionState.THINKING -> 2200
                    CompanionState.SPEAKING -> 3800
                    CompanionState.LISTENING -> 4500
                    else -> 9000
                },
                easing = LinearEasing
            )
        ),
        label = "orbital_rotation"
    )

    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_pulse"
    )

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "audio_level"
    )

    val targetScale = when (state) {
        CompanionState.LISTENING -> 1.02f + smoothLevel * 0.05f
        CompanionState.SPEAKING -> 1.01f + smoothLevel * 0.06f
        CompanionState.THINKING -> 1.0f + idlePulse * 0.025f
        else -> 1.0f + idlePulse * 0.015f
    }

    val avatarScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
        label = "avatar_scale"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (state) {
            CompanionState.LISTENING -> NeonCyan
            CompanionState.SPEAKING -> NeonPink
            CompanionState.THINKING -> NeonPurple
            CompanionState.ERROR -> NeonError
            CompanionState.IDLE -> NeonCyan
        },
        animationSpec = tween(350),
        label = "primary_glow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (state) {
            CompanionState.LISTENING -> NeonPurple
            CompanionState.SPEAKING -> NeonCyan
            CompanionState.THINKING -> NeonPink
            CompanionState.ERROR -> NeonPink
            CompanionState.IDLE -> NeonPurple
        },
        animationSpec = tween(350),
        label = "secondary_glow"
    )

    Box(
        modifier = modifier.size(avatarSize + 44.dp),
        contentAlignment = Alignment.Center
    ) {
        // Holographic Neon Aura & State Rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (avatarSize.toPx() / 2f)

            // Ambient radial glow
            val auraRadius = baseRadius + 22.dp.toPx() + (smoothLevel * 14.dp.toPx())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = 0.34f + smoothLevel * 0.25f),
                        secondaryGlow.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = center
            )

            // Listening sonar ripples
            if (state == CompanionState.LISTENING) {
                val ripple1 = baseRadius + 8.dp.toPx() + (idlePulse * 18.dp.toPx())
                val ripple2 = baseRadius + 4.dp.toPx() + (((idlePulse + 0.5f) % 1f) * 20.dp.toPx())
                drawCircle(
                    color = NeonCyan.copy(alpha = (1f - idlePulse) * 0.55f),
                    radius = ripple1,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = NeonPurple.copy(alpha = (1f - ((idlePulse + 0.5f) % 1f)) * 0.45f),
                    radius = ripple2,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Speaking harmonic equalizer halo
            if (state == CompanionState.SPEAKING) {
                val barCount = 36
                for (i in 0 until barCount) {
                    val angleRad = Math.toRadians((i * (360.0 / barCount)) + rotation * 0.6)
                    val wave = abs(sin((i * 0.65f) + rotation * 0.08f))
                    val barLen = 4.dp.toPx() + (smoothLevel * 13.dp.toPx() * wave)
                    val rStart = baseRadius + 4.dp.toPx()
                    val rEnd = rStart + barLen
                    val start = Offset(
                        center.x + (rStart * kotlin.math.cos(angleRad)).toFloat(),
                        center.y + (rStart * kotlin.math.sin(angleRad)).toFloat()
                    )
                    val end = Offset(
                        center.x + (rEnd * kotlin.math.cos(angleRad)).toFloat(),
                        center.y + (rEnd * kotlin.math.sin(angleRad)).toFloat()
                    )
                    drawLine(
                        color = if (i % 2 == 0) NeonPink.copy(alpha = 0.85f) else NeonCyan.copy(alpha = 0.85f),
                        start = start,
                        end = end,
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Rotating holographic orbital arc
            val arcRadius = baseRadius + 7.dp.toPx()
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(primaryGlow, secondaryGlow, NeonPink, primaryGlow),
                    center = center
                ),
                startAngle = rotation,
                sweepAngle = if (state == CompanionState.THINKING) 250f else 170f,
                useCenter = false,
                topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                size = Size(arcRadius * 2f, arcRadius * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Core Avatar Portrait
        Box(
            modifier = Modifier
                .size(avatarSize)
                .scale(avatarScale)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(primaryGlow, NeonPurple, NeonPink)),
                    shape = CircleShape
                )
                .background(NavyVoid)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_kiara_avatar),
                contentDescription = stringResource(id = R.string.cd_kiara_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showStateBadge) {
            val badgeText = when (state) {
                CompanionState.IDLE -> "Ready • तैयार"
                CompanionState.LISTENING -> "Listening…"
                CompanionState.THINKING -> "Thinking…"
                CompanionState.SPEAKING -> "Speaking…"
                CompanionState.ERROR -> "Attention"
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = NavySurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, primaryGlow.copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(primaryGlow)
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = StarlightWhite
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceWaveform(
    state: CompanionState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "voice_wave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing)
        ),
        label = "wave_phase"
    )

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "wave_level"
    )

    val barCount = 28
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f
        val barSpacing = width / (barCount + 1)
        val barWidth = (barSpacing * 0.48f).coerceIn(3.dp.toPx(), 7.dp.toPx())

        val activeAmplitude = when (state) {
            CompanionState.LISTENING -> 0.25f + smoothLevel * 0.75f
            CompanionState.SPEAKING -> 0.30f + smoothLevel * 0.70f
            CompanionState.THINKING -> 0.24f
            else -> 0.08f
        }

        val gradient = Brush.horizontalGradient(
            colors = listOf(NeonCyan, NeonPurple, NeonPink, NeonCyan)
        )

        for (i in 0 until barCount) {
            val normalizedPos = i / (barCount - 1f)
            val envelope = sin(normalizedPos * Math.PI).toFloat()
            val harmonic = abs(sin(phase + i * 0.45f))
            val barHeight = (4.dp.toPx() + (height * 0.82f * activeAmplitude * envelope * (0.35f + 0.65f * harmonic)))
                .coerceAtMost(height - 4.dp.toPx())
            val x = barSpacing * (i + 1) - barWidth / 2f
            val y = centerY - barHeight / 2f

            drawRoundRect(
                brush = gradient,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (state == CompanionState.IDLE) 0.45f else 0.95f
            )
        }
    }
}

@Composable
fun GlowingMicButton(
    state: CompanionState,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mic_glow")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_pulse"
    )

    val active = state == CompanionState.LISTENING || state == CompanionState.SPEAKING
    val ringColor by animateColorAsState(
        targetValue = when (state) {
            CompanionState.LISTENING -> NeonCyan
            CompanionState.SPEAKING -> NeonPink
            CompanionState.THINKING -> NeonPurple
            else -> NeonCyan
        },
        label = "mic_ring_color"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val glowRadius = radius * (0.82f + (if (active) 0.14f * pulse + audioLevel * 0.08f else 0.08f * pulse))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = if (active) 0.55f else 0.30f),
                        NeonPurple.copy(alpha = 0.16f),
                        Color.Transparent
                    )
                ),
                radius = glowRadius
            )
        }

        Box(
            modifier = Modifier
                .size(68.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(
                    brush = Brush.linearGradient(
                        colors = when (state) {
                            CompanionState.LISTENING -> listOf(NeonCyan, NeonPurple)
                            CompanionState.SPEAKING -> listOf(NeonPink, NeonPurple)
                            else -> listOf(NeonPurple, NeonPink)
                        }
                    )
                )
                .border(
                    width = 1.5.dp,
                    color = StarlightWhite.copy(alpha = 0.55f),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(bounded = true, color = StarlightWhite),
                    role = Role.Button,
                    onClick = onClick
                )
                .testTag("mic_button"),
            contentAlignment = Alignment.Center
        ) {
            val icon = when (state) {
                CompanionState.LISTENING -> Icons.Rounded.Stop
                CompanionState.SPEAKING -> Icons.Rounded.Stop
                CompanionState.THINKING -> Icons.Rounded.GraphicEq
                else -> Icons.Rounded.Mic
            }
            Icon(
                imageVector = icon,
                contentDescription = stringResource(id = R.string.cd_mic_button),
                tint = StarlightWhite,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

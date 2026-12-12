package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.VoicePhase
import com.example.ui.theme.LocalJarvisHudPalette

@Composable
fun JarvisVoiceOrb(
    phase: VoicePhase,
    rmsNormalized: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val hud = LocalJarvisHudPalette.current

    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb")
    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    VoicePhase.LISTENING_COMMAND, VoicePhase.THINKING -> 2400
                    VoicePhase.SPEAKING -> 3200
                    VoicePhase.STANDBY_WAKE -> 5500
                    VoicePhase.IDLE -> 9000
                },
                easing = LinearEasing
            )
        ),
        label = "outer_angle"
    )

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val ringColor = when (phase) {
        VoicePhase.LISTENING_COMMAND -> tertiary
        VoicePhase.SPEAKING -> primary
        VoicePhase.THINKING -> secondary
        VoicePhase.STANDBY_WAKE -> hud.success
        VoicePhase.IDLE -> primary.copy(alpha = 0.72f)
    }

    val voiceBoost = if (phase == VoicePhase.LISTENING_COMMAND) rmsNormalized * 0.22f else 0f

    Box(
        modifier = modifier
            .size(164.dp)
            .testTag("jarvis_mic_orb")
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(164.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.42f * (pulse + voiceBoost).coerceAtMost(1.16f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = 0.28f),
                        ringColor.copy(alpha = 0.05f),
                        ringColor.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = size.minDimension * 0.5f
                )
            )

            // Outer segmented orbital arc
            val arcRadius = size.minDimension * 0.44f
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            drawArc(
                color = ringColor.copy(alpha = 0.85f),
                startAngle = outerAngle,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = secondary.copy(alpha = 0.65f),
                startAngle = outerAngle + 180f,
                sweepAngle = 95f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Inner counter-rotating arc
            val innerRadius = baseRadius * 0.78f
            val innerTopLeft = Offset(center.x - innerRadius, center.y - innerRadius)
            val innerSize = Size(innerRadius * 2f, innerRadius * 2f)
            drawArc(
                color = ringColor.copy(alpha = 0.55f),
                startAngle = -outerAngle * 1.4f,
                sweepAngle = 220f,
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(ringColor, secondary)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            val icon = when (phase) {
                VoicePhase.LISTENING_COMMAND -> Icons.Rounded.GraphicEq
                VoicePhase.SPEAKING -> Icons.Rounded.VolumeUp
                VoicePhase.THINKING -> Icons.Rounded.AutoAwesome
                VoicePhase.STANDBY_WAKE, VoicePhase.IDLE -> Icons.Rounded.Mic
            }
            val desc = when (phase) {
                VoicePhase.LISTENING_COMMAND -> "Listening to voice command"
                VoicePhase.SPEAKING -> "Jarvis is speaking"
                VoicePhase.THINKING -> "Jarvis is thinking"
                VoicePhase.STANDBY_WAKE -> "Hey Jarvis standby active, tap to speak"
                VoicePhase.IDLE -> "Tap to speak with Jarvis"
            }
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

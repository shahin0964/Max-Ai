package com.max.ai.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.max.ai.agent.AgentMode
import com.max.ai.agent.OrbPhase
import com.max.ai.ui.theme.MaxColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PulseVoiceOrb(
    phase: OrbPhase,
    mode: AgentMode,
    rmsDb: Float,
    isOnlineReady: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = when {
        phase == OrbPhase.LISTENING -> MaxColors.OfflineEmerald
        mode == AgentMode.ONLINE || (mode == AgentMode.AUTO && isOnlineReady) -> MaxColors.OnlineCyan
        else -> MaxColors.OfflineEmerald
    }
    val secondaryColor = when {
        mode == AgentMode.OFFLINE -> Color(0xFF059669)
        else -> MaxColors.OnlineViolet
    }

    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
    val waveAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_angle"
    )
    val breathe by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val rmsScale by animateFloatAsState(
        targetValue = if (phase == OrbPhase.LISTENING) 1f + (rmsDb / 24f) else 1f,
        label = "rms_scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(164.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        ) {
            Canvas(modifier = Modifier.size(164.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (size.minDimension / 2f) * 0.56f * breathe * rmsScale

                // Outer ambient aura
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.28f),
                            secondaryColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseRadius * 1.65f
                    ),
                    radius = baseRadius * 1.65f,
                    center = center
                )

                // Harmonic orbiting rings
                val ringCount = if (phase == OrbPhase.IDLE) 2 else 3
                for (i in 1..ringCount) {
                    val offsetAngle = waveAngle + (i * 1.2f)
                    val dx = cos(offsetAngle) * (if (phase == OrbPhase.IDLE) 2.5f else 6f)
                    val dy = sin(offsetAngle) * (if (phase == OrbPhase.IDLE) 2.5f else 6f)
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.35f / i),
                        radius = baseRadius * (1f + i * 0.14f),
                        center = Offset(center.x + dx, center.y + dy),
                        style = Stroke(width = 2.5f)
                    )
                }

                // Core sphere
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(primaryColor, secondaryColor),
                        start = Offset(center.x - baseRadius, center.y - baseRadius),
                        end = Offset(center.x + baseRadius, center.y + baseRadius)
                    ),
                    radius = baseRadius,
                    center = center
                )
            }

            val icon = when (phase) {
                OrbPhase.IDLE -> Icons.Rounded.Mic
                OrbPhase.LISTENING -> Icons.Rounded.GraphicEq
                OrbPhase.THINKING -> Icons.Rounded.Psychology
                OrbPhase.SPEAKING -> Icons.Rounded.VolumeUp
            }
            Icon(
                imageVector = icon,
                contentDescription = "Max Ai Voice Orb",
                tint = MaxColors.ObsidianBg,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        val statusLabel = when (phase) {
            OrbPhase.IDLE -> "Tap orb to speak"
            OrbPhase.LISTENING -> "Listening..."
            OrbPhase.THINKING -> "Thinking..."
            OrbPhase.SPEAKING -> "Speaking (tap to stop)"
        }
        Text(
            text = statusLabel,
            color = MaxColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

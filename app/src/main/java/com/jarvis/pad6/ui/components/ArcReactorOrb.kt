package com.jarvis.pad6.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.VoiceState
import com.jarvis.pad6.ui.theme.JarvisColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArcReactorOrb(
    voiceState: VoiceState,
    activeProvider: AiProvider,
    size: Dp = 156.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "orb")
    val spinDuration = when (voiceState) {
        VoiceState.THINKING -> 2600
        VoiceState.LISTENING -> 4200
        VoiceState.SPEAKING -> 3400
        else -> 12000
    }
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(spinDuration, easing = LinearEasing)
        ),
        label = "outerAngle"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween((spinDuration * 0.72f).toInt(), easing = LinearEasing)
        ),
        label = "innerAngle"
    )
    val pulse by transition.animateFloat(
        initialValue = if (voiceState == VoiceState.IDLE) 0.90f else 0.84f,
        targetValue = if (voiceState == VoiceState.IDLE) 1.03f else 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (voiceState == VoiceState.SPEAKING) 480 else 1150,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val coreColor = when (voiceState) {
        VoiceState.ERROR -> JarvisColors.Error
        VoiceState.LISTENING -> JarvisColors.Cyan
        VoiceState.THINKING -> JarvisColors.Violet
        VoiceState.SPEAKING -> JarvisColors.Emerald
        VoiceState.IDLE -> activeProvider.accentColor
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .size(size)
            .then(clickMod),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val c = Offset(w / 2f, h / 2f)
            val baseR = (minOf(w, h) / 2f) * 0.86f

            // Ambient radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.34f * pulse),
                        coreColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = c,
                    radius = baseR * 1.18f * pulse
                ),
                radius = baseR * 1.18f * pulse,
                center = c
            )

            // Outer dashed telemetry ring
            rotate(outerAngle, c) {
                val r = baseR * 0.92f
                val tl = Offset(c.x - r, c.y - r)
                val sz = Size(r * 2f, r * 2f)
                for (i in 0 until 8) {
                    drawArc(
                        color = coreColor.copy(alpha = if (i % 2 == 0) 0.85f else 0.30f),
                        startAngle = i * 45f + 6f,
                        sweepAngle = 28f,
                        useCenter = false,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                    )
                }

                // Four cardinal AI nodes (ChatGPT, Claude, Gemini, Antigravity)
                val nodeColors = listOf(
                    JarvisColors.Emerald,
                    JarvisColors.Terracotta,
                    JarvisColors.Blue,
                    JarvisColors.Violet
                )
                nodeColors.forEachIndexed { idx, nc ->
                    val rad = Math.toRadians((idx * 90).toDouble())
                    val nx = c.x + (r * cos(rad)).toFloat()
                    val ny = c.y + (r * sin(rad)).toFloat()
                    drawCircle(color = nc.copy(alpha = 0.35f), radius = 11f, center = Offset(nx, ny))
                    drawCircle(color = nc, radius = 5.5f, center = Offset(nx, ny))
                }
            }

            // Counter-rotating inner ring
            rotate(innerAngle, c) {
                val r = baseR * 0.68f
                val tl = Offset(c.x - r, c.y - r)
                val sz = Size(r * 2f, r * 2f)
                for (i in 0 until 3) {
                    drawArc(
                        color = JarvisColors.CyanSoft.copy(alpha = 0.72f),
                        startAngle = i * 120f + 12f,
                        sweepAngle = 82f,
                        useCenter = false,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )
                }
            }

            // Triangular Arc Core
            val triR = baseR * 0.42f * pulse
            val triPath = Path().apply {
                moveTo(c.x, c.y - triR)
                lineTo(c.x + triR * 0.88f, c.y + triR * 0.62f)
                lineTo(c.x - triR * 0.88f, c.y + triR * 0.62f)
                close()
            }
            drawPath(
                path = triPath,
                color = coreColor.copy(alpha = 0.16f)
            )
            drawPath(
                path = triPath,
                color = Color.White.copy(alpha = 0.88f),
                style = Stroke(width = 3f, join = StrokeJoin.Round)
            )

            // Center glowing reactor core
            drawCircle(
                color = coreColor.copy(alpha = 0.55f),
                radius = baseR * 0.19f * pulse,
                center = c
            )
            drawCircle(
                color = Color.White,
                radius = baseR * 0.085f * pulse,
                center = c
            )
        }
    }
}

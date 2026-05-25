package com.modernpager.controller.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GeminiLoader(
    modifier: Modifier = Modifier,
    loaderSize: Dp = 132.dp
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surface = MaterialTheme.colorScheme.surface
    val background = MaterialTheme.colorScheme.background

    val transition = rememberInfiniteTransition(label = "gemini_loader")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gemini_rotation"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gemini_pulse"
    )

    Box(modifier = modifier.size(loaderSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(loaderSize)) {
            val minDim = minOf(size.width, size.height)
            val center = center
            val outerRadius = minDim * 0.34f * pulse
            val innerRadius = minDim * 0.20f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.22f),
                        background.copy(alpha = 0f)
                    ),
                    radius = minDim * 0.52f,
                    center = center
                ),
                radius = minDim * 0.52f,
                center = center
            )

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        primary,
                        secondary,
                        tertiary,
                        primary
                    )
                ),
                startAngle = rotation,
                sweepAngle = 295f,
                useCenter = false,
                topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                size = androidx.compose.ui.geometry.Size(outerRadius * 2, outerRadius * 2),
                style = Stroke(width = minDim * 0.055f, cap = StrokeCap.Round)
            )

            drawCircle(
                color = surface,
                radius = innerRadius,
                center = center
            )

            val angleRad = Math.toRadians(rotation.toDouble())
            val orbitX = center.x + cos(angleRad).toFloat() * outerRadius
            val orbitY = center.y + sin(angleRad).toFloat() * outerRadius
            drawCircle(
                color = secondary,
                radius = minDim * 0.04f,
                center = Offset(orbitX, orbitY)
            )
        }
    }
}

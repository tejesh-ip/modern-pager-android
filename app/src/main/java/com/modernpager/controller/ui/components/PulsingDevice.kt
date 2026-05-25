package com.modernpager.controller.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
@Composable
fun PulsingDevice(
    modifier: Modifier = Modifier,
    isConnected: Boolean = false,
    isPairing: Boolean = false,
    color: Color = Color(0xFF00D4FF) // Using theme primary color value
) {
    val infiniteTransition = rememberInfiniteTransition(label = "device_pulse")
    
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    
    val connectionScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isPairing) 1.1f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "connection_scale"
    )

    Canvas(
        modifier = modifier.size(120.dp)
    ) {
        val center = this.center
        val radius = size.minDimension / 4
        
        // Outer pulse ring
        if (isPairing || isConnected) {
            drawCircle(
                color = color.copy(alpha = pulseAlpha * 0.3f),
                radius = radius * 2f * connectionScale,
                center = center
            )
        }
        
        // Middle ring
        drawCircle(
            color = color.copy(alpha = 0.5f),
            radius = radius * 1.5f,
            center = center
        )
        
        // Core device
        drawCircle(
            color = color,
            radius = radius,
            center = center
        )
        
        // Inner highlight
        drawCircle(
            color = Color.White.copy(alpha = 0.3f),
            radius = radius * 0.6f,
            center = center
        )
    }
}
package com.modernpager.controller.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val ModernPagerLightScheme = lightColorScheme(
    primary = Teal600,
    secondary = ElectricCyan,
    tertiary = LimeMint,
    background = SurfaceBase,
    surface = SurfaceCard,
    surfaceVariant = SurfaceMuted,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Slate950,
    onSurface = Slate950,
    onSurfaceVariant = Slate700,
    outline = Slate200,
    outlineVariant = Slate200,
    error = CoralAccent,
    onError = Color.White,
    tertiaryContainer = Teal100,
    onTertiaryContainer = Slate950,
    surfaceContainer = SurfaceMuted,
    surfaceContainerHighest = SurfaceCard
)

private val ModernPagerDarkScheme = darkColorScheme(
    primary = Teal500,
    secondary = ElectricCyan,
    tertiary = LimeMint,
    background = Color(0xFF1A273A),
    surface = Color(0xFF223248),
    surfaceVariant = Color(0xFF30435C),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFFEAF2FC),
    onSurface = Color(0xFFEAF2FC),
    onSurfaceVariant = Color(0xFFC2D0E2),
    outline = Color(0xFF4A6080),
    outlineVariant = Color(0xFF4A6080),
    error = CoralAccent,
    onError = Color.White,
    tertiaryContainer = Color(0xFF243A14),
    onTertiaryContainer = Color(0xFFE7F7CC),
    surfaceContainer = Color(0xFF273A53),
    surfaceContainerHighest = Color(0xFF324965)
)

@Composable
fun ModernPagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ModernPagerDarkScheme else ModernPagerLightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

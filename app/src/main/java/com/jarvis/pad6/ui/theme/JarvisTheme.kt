package com.jarvis.pad6.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object JarvisColors {
    val Background = Color(0xFF070B12)
    val Surface = Color(0xFF0D1420)
    val SurfaceElevated = Color(0xFF141E30)
    val SurfaceHighlight = Color(0xFF1B2940)
    val Border = Color(0xFF233552)
    val BorderGlow = Color(0x6600E5FF)

    val Cyan = Color(0xFF00E5FF)
    val CyanSoft = Color(0xFF66F0FF)
    val Blue = Color(0xFF4C8BF5)
    val Emerald = Color(0xFF10A37F)
    val Terracotta = Color(0xFFD97757)
    val Violet = Color(0xFF9D7BFF)
    val Gold = Color(0xFFF5B041)
    val Error = Color(0xFFFF5C72)

    val TextPrimary = Color(0xFFF0F6FF)
    val TextSecondary = Color(0xFF95A8C4)
    val TextMuted = Color(0xFF627591)
}

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisColors.Cyan,
    onPrimary = Color(0xFF03151B),
    primaryContainer = Color(0xFF0C3542),
    onPrimaryContainer = JarvisColors.CyanSoft,
    secondary = JarvisColors.Violet,
    onSecondary = Color.White,
    tertiary = JarvisColors.Gold,
    background = JarvisColors.Background,
    onBackground = JarvisColors.TextPrimary,
    surface = JarvisColors.Surface,
    onSurface = JarvisColors.TextPrimary,
    surfaceVariant = JarvisColors.SurfaceElevated,
    onSurfaceVariant = JarvisColors.TextSecondary,
    outline = JarvisColors.Border,
    error = JarvisColors.Error
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        content = content
    )
}

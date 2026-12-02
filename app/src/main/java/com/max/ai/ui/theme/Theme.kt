package com.max.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object MaxColors {
    val ObsidianBg = Color(0xFF07090F)
    val SurfaceGlass = Color(0xFF111622)
    val SurfaceCard = Color(0xFF171E2E)
    val BorderSubtle = Color(0xFF263047)
    val TextPrimary = Color(0xFFF3F6FC)
    val TextMuted = Color(0xFF8C9AB5)

    val OfflineEmerald = Color(0xFF10E5A3)
    val OnlineCyan = Color(0xFF38BDF8)
    val OnlineViolet = Color(0xFF8B5CF6)
    val ActionAmber = Color(0xFFF59E0B)
    val ErrorRose = Color(0xFFF43F5E)
}

private val MaxDarkColorScheme = darkColorScheme(
    primary = MaxColors.OfflineEmerald,
    secondary = MaxColors.OnlineCyan,
    tertiary = MaxColors.OnlineViolet,
    background = MaxColors.ObsidianBg,
    surface = MaxColors.SurfaceGlass,
    surfaceVariant = MaxColors.SurfaceCard,
    onPrimary = Color(0xFF04130D),
    onBackground = MaxColors.TextPrimary,
    onSurface = MaxColors.TextPrimary,
    onSurfaceVariant = MaxColors.TextMuted,
    outline = MaxColors.BorderSubtle
)

@Composable
fun MaxAiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaxDarkColorScheme,
        content = content
    )
}

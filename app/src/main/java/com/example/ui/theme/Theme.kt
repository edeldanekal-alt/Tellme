package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TellmeLightColorScheme = lightColorScheme(
    primary = TellmeDarkGreen,
    onPrimary = Color.White,
    primaryContainer = TellmeOutgoingBubble,
    onPrimaryContainer = TellmeTextPrimary,
    secondary = TellmeSendGreen,
    onSecondary = Color.White,
    tertiary = TellmeMintOnline,
    background = TellmeChatWallpaper,
    onBackground = TellmeTextPrimary,
    surface = TellmeGlassCard,
    onSurface = TellmeTextPrimary,
    surfaceVariant = TellmeSoftMintBg,
    onSurfaceVariant = TellmeTextSecondary,
    outline = TellmeGlassBorderGreen,
    error = TellmeErrorRed,
    onError = Color.White
)

@Composable
fun TellmeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TellmeLightColorScheme,
        typography = TellmeTypography,
        content = content
    )
}

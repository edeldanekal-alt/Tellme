package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val LocalTellmeDarkTheme = compositionLocalOf { false }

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

private val TellmeDarkColorScheme = darkColorScheme(
    primary = TellmeDarkAccentGreen,
    onPrimary = Color(0xFF031525),
    primaryContainer = Color(0xFF123659),
    onPrimaryContainer = TellmeDarkTextPrimary,
    secondary = Color(0xFF0EA5E9),
    onSecondary = Color.White,
    tertiary = TellmeMintOnline,
    background = TellmeDarkBg,
    onBackground = TellmeDarkTextPrimary,
    surface = TellmeDarkCard,
    onSurface = TellmeDarkTextPrimary,
    surfaceVariant = TellmeDarkSoftMint,
    onSurfaceVariant = TellmeDarkTextSecondary,
    outline = TellmeDarkBorder,
    error = TellmeErrorRed,
    onError = Color.White
)

object TellmeThemeColors {
    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalTellmeDarkTheme.current

    val canvasBg: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkBg else TellmeChatWallpaper

    val surfaceScreenBg: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkBg else Color.White

    val glassCard: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkCard else TellmeGlassCard

    val softMint: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkSoftMint else TellmeSoftMintBg

    val incomingBubble: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkIncomingBubble else TellmeIncomingBubble

    val textPrimary: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkTextPrimary else TellmeTextPrimary

    val textSecondary: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkTextSecondary else TellmeTextSecondary

    val accentDarkOrMint: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkAccentGreen else TellmeDarkGreen

    val borderGreen: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkBorder else TellmeGlassBorderGreen

    val glassHighlight: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkCrystalSheen else TellmeGlassHighlight

    val divider: Color
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkDivider else TellmeDivider

    val headerBrush: Brush
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkHeaderBrush else TellmeGlossyHeaderBrush

    val mineBubbleBrush: Brush
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkBubbleMineBrush else TellmeGlossyBubbleMineBrush

    val actionBrush: Brush
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) TellmeDarkCrystalActionBrush else TellmeGlossyActionBrush

    val listBgBrush: Brush
        @Composable
        @ReadOnlyComposable
        get() = if (LocalTellmeDarkTheme.current) {
            Brush.verticalGradient(
                colors = listOf(TellmeDarkBg, Color(0xFF0A162B), Color(0xFF050B16))
            )
        } else {
            Brush.verticalGradient(colors = listOf(TellmeChatWallpaper.copy(alpha = 0.6f), Color.White))
        }
}

@Composable
fun TellmeTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalTellmeDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) TellmeDarkColorScheme else TellmeLightColorScheme,
            typography = TellmeTypography,
            content = content
        )
    }
}

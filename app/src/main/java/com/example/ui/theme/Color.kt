package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Modern Glass Glossy Green Theme Tokens
val TellmeDarkGreen = Color(0xFF064E3B)       // Deep emerald forest
val TellmeGlossyGreenMid = Color(0xFF047857)  // Luminous jade
val TellmeTealGreen = Color(0xFF0D9488)       // Emerald teal highlight
val TellmeSendGreen = Color(0xFF10B981)       // Glossy emerald action
val TellmeMintOnline = Color(0xFF22C55E)      // Bright live dot
val TellmeSoftMintBg = Color(0xFFE6FBF0)      // Frosted mint tint

// Glassmorphic Surfaces & Borders
val TellmeGlassWhite = Color(0xD9FFFFFF)      // 85% frosted white
val TellmeGlassCard = Color(0xEBFFFFFF)       // 92% crisp glass card
val TellmeGlassGreenTint = Color(0xE0DCFCE7)  // Frosted mint glass
val TellmeGlassBorderLight = Color(0x80FFFFFF)
val TellmeGlassBorderGreen = Color(0x6610B981)
val TellmeGlassHighlight = Color(0x40FFFFFF)

// Chat Canvas & Bubbles (Glossy Emerald Glass)
val TellmeChatWallpaper = Color(0xFFE7F3EC)   // Soft misty sage-mint glass canvas
val TellmeWallpaperGlowTop = Color(0x3310B981)
val TellmeWallpaperGlowBottom = Color(0x260D9488)
val TellmeWallpaperPattern = Color(0xFF065F46)

val TellmeOutgoingBubble = Color(0xFFC8F7D6)  // Glossy mint outgoing bubble
val TellmeOutgoingBubbleEnd = Color(0xFFDDFCE7)
val TellmeIncomingBubble = Color(0xF0FFFFFF)  // Frosted white incoming bubble

val TellmeTextPrimary = Color(0xFF0F241D)
val TellmeTextSecondary = Color(0xFF527165)
val TellmeReadTickBlue = Color(0xFF0EA5E9)
val TellmeDivider = Color(0xFFD1E7DC)
val TellmeErrorRed = Color(0xFFDC2626)
val TellmeOfflineGray = Color(0xFF94A3B8)

// Dark Emerald Glass Mode Tokens
val TellmeDarkBg = Color(0xFF091410)
val TellmeDarkSurface = Color(0xFF11211B)
val TellmeDarkCard = Color(0xE6162B23)
val TellmeDarkSoftMint = Color(0xFF18362B)
val TellmeDarkIncomingBubble = Color(0xEB1A3028)
val TellmeDarkBorder = Color(0x662DD4BF)
val TellmeDarkDivider = Color(0xFF213C32)
val TellmeDarkTextPrimary = Color(0xFFEAF7F1)
val TellmeDarkTextSecondary = Color(0xFF9BBBAE)
val TellmeDarkAccentGreen = Color(0xFF34D399)

// Glossy Gradient Brushes
val TellmeGlossyHeaderBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF054736),
        Color(0xFF065F46),
        Color(0xFF0D9488)
    )
)

val TellmeDarkHeaderBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF032C21),
        Color(0xFF054232),
        Color(0xFF085C53)
    )
)

val TellmeGlossyActionBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF34D399),
        Color(0xFF10B981),
        Color(0xFF059669)
    )
)

val TellmeGlossyBubbleMineBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFD9FDE5),
        Color(0xFFBDF7CE)
    )
)

val TellmeDarkBubbleMineBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF0E5A42),
        Color(0xFF0A4734)
    )
)

val SenderNamePalette = listOf(
    Color(0xFF0284C7),
    Color(0xFF9333EA),
    Color(0xFFEA580C),
    Color(0xFF0D9488),
    Color(0xFFDB2777),
    Color(0xFF4F46E5),
    Color(0xFF7C3AED),
    Color(0xFF15803D)
)

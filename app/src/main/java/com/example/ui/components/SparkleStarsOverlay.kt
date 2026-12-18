package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.sin

private data class SparkleStarSpec(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val phaseOffset: Float,
    val twinkleSpeed: Float,
    val fallCycles: Int,
    val swayAmplitude: Float,
    val swayCycles: Int,
    val tintIndex: Int
)

/**
 * Lightweight, non-interactive overlay drawing tiny twinkling stars
 * gently falling from top to bottom like snow when Sparkle Mode is enabled.
 * Colors automatically adapt to the selected theme so stars always stand out clearly:
 * - Dark theme: sparkling white & ice-white stars.
 * - Light/Default theme: vibrant violet & amethyst stars.
 */
@Composable
fun SparkleStarsOverlay(
    isDarkTheme: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = remember(isDarkTheme) {
        if (isDarkTheme) {
            listOf(
                Color(0xFFFFFFFF),
                Color(0xFFF8FAFC),
                Color(0xFFE0F2FE),
                Color(0xFFF1F5F9),
                Color(0xFFECFDF5)
            )
        } else {
            listOf(
                Color(0xFF7C3AED),
                Color(0xFF8B5CF6),
                Color(0xFFA855F7),
                Color(0xFF6D28D9),
                Color(0xFF9333EA)
            )
        }
    }

    val stars = remember {
        listOf(
            SparkleStarSpec(0.06f, 0.08f, 2.9f, 0.00f, 3f, 2, 0.018f, 2, 0),
            SparkleStarSpec(0.18f, 0.35f, 2.0f, 0.28f, 4f, 1, 0.014f, 3, 1),
            SparkleStarSpec(0.31f, 0.72f, 2.6f, 0.62f, 2f, 2, 0.020f, 2, 2),
            SparkleStarSpec(0.45f, 0.17f, 2.2f, 0.14f, 5f, 1, 0.015f, 2, 3),
            SparkleStarSpec(0.58f, 0.54f, 3.0f, 0.77f, 3f, 2, 0.022f, 3, 0),
            SparkleStarSpec(0.72f, 0.89f, 2.4f, 0.41f, 4f, 1, 0.016f, 2, 4),
            SparkleStarSpec(0.86f, 0.21f, 2.8f, 0.89f, 3f, 2, 0.019f, 2, 1),
            SparkleStarSpec(0.95f, 0.63f, 2.1f, 0.53f, 5f, 1, 0.012f, 3, 2),
            SparkleStarSpec(0.09f, 0.44f, 2.3f, 0.36f, 4f, 1, 0.017f, 2, 3),
            SparkleStarSpec(0.24f, 0.04f, 3.1f, 0.71f, 3f, 2, 0.021f, 2, 0),
            SparkleStarSpec(0.39f, 0.57f, 2.0f, 0.09f, 5f, 1, 0.013f, 3, 4),
            SparkleStarSpec(0.64f, 0.13f, 2.7f, 0.58f, 3f, 2, 0.018f, 2, 1),
            SparkleStarSpec(0.81f, 0.48f, 2.5f, 0.22f, 4f, 1, 0.016f, 2, 0),
            SparkleStarSpec(0.13f, 0.82f, 2.6f, 0.82f, 3f, 2, 0.019f, 3, 2),
            SparkleStarSpec(0.29f, 0.26f, 1.9f, 0.47f, 5f, 1, 0.014f, 2, 3),
            SparkleStarSpec(0.51f, 0.94f, 2.4f, 0.16f, 3f, 2, 0.017f, 2, 0),
            SparkleStarSpec(0.76f, 0.31f, 3.0f, 0.65f, 2f, 2, 0.023f, 2, 4),
            SparkleStarSpec(0.92f, 0.09f, 2.2f, 0.33f, 4f, 1, 0.015f, 3, 1),
            SparkleStarSpec(0.05f, 0.68f, 2.8f, 0.91f, 3f, 2, 0.018f, 2, 0),
            SparkleStarSpec(0.22f, 0.91f, 2.1f, 0.44f, 5f, 1, 0.013f, 2, 2),
            SparkleStarSpec(0.47f, 0.39f, 2.5f, 0.11f, 3f, 2, 0.020f, 3, 3),
            SparkleStarSpec(0.68f, 0.76f, 2.2f, 0.73f, 4f, 1, 0.016f, 2, 0),
            SparkleStarSpec(0.89f, 0.58f, 2.9f, 0.26f, 3f, 2, 0.019f, 2, 4),
            SparkleStarSpec(0.15f, 0.19f, 2.4f, 0.59f, 4f, 1, 0.017f, 3, 1),
            SparkleStarSpec(0.34f, 0.42f, 3.0f, 0.04f, 2f, 2, 0.021f, 2, 0),
            SparkleStarSpec(0.56f, 0.24f, 2.0f, 0.86f, 5f, 1, 0.014f, 2, 2),
            SparkleStarSpec(0.79f, 0.64f, 2.6f, 0.39f, 3f, 2, 0.018f, 3, 3),
            SparkleStarSpec(0.94f, 0.37f, 2.3f, 0.67f, 4f, 1, 0.013f, 2, 0),
            SparkleStarSpec(0.08f, 0.95f, 2.7f, 0.19f, 3f, 2, 0.020f, 2, 4),
            SparkleStarSpec(0.28f, 0.61f, 2.2f, 0.74f, 4f, 1, 0.015f, 3, 1),
            SparkleStarSpec(0.49f, 0.83f, 2.9f, 0.48f, 3f, 2, 0.019f, 2, 0),
            SparkleStarSpec(0.71f, 0.03f, 2.5f, 0.31f, 4f, 1, 0.017f, 2, 2)
        )
    }

    val transition = rememberInfiniteTransition(label = "tellme_sparkle_stars")
    val fallClock by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tellme_sparkle_fall_clock"
    )

    val starPath = remember { Path() }
    val glowFactor = if (isDarkTheme) 0.28f else 0.20f
    val maxAlpha = if (isDarkTheme) 0.90f else 0.78f

    Canvas(modifier = modifier.fillMaxSize()) {
        val density = this.density
        val spanY = 1.12f // Wrap seamlessly from -0.06f above top to +1.06f below bottom
        stars.forEach { star ->
            // Gentle continuous twinkle
            val wave = (sin(((fallClock * star.twinkleSpeed + star.phaseOffset) * 2f * PI).toFloat()) + 1f) * 0.5f
            val alpha = 0.16f + (wave * wave) * maxAlpha
            if (alpha <= 0.12f) return@forEach

            // Smooth downward snowfall motion (uses integer fallCycles for seamless loop reset)
            val rawProgress = (star.yOffset + fallClock * star.fallCycles) % 1f
            val yFraction = rawProgress * spanY - 0.06f

            // Subtle horizontal breeze sway
            val sway = sin(((fallClock * star.swayCycles + star.phaseOffset) * 2f * PI).toFloat()) * star.swayAmplitude
            val xFraction = (star.xFraction + sway).coerceIn(0.01f, 0.99f)

            val tint = palette[star.tintIndex % palette.size]
            val cx = size.width * xFraction
            val cy = size.height * yFraction
            val r = star.radiusDp * density * (0.76f + wave * 0.44f)
            val inner = r * 0.26f

            starPath.reset()
            starPath.moveTo(cx, cy - r)
            starPath.quadraticTo(cx + inner, cy - inner, cx + r, cy)
            starPath.quadraticTo(cx + inner, cy + inner, cx, cy + r)
            starPath.quadraticTo(cx - inner, cy + inner, cx - r, cy)
            starPath.quadraticTo(cx - inner, cy - inner, cx, cy - r)
            starPath.close()

            drawCircle(
                color = tint.copy(alpha = alpha * glowFactor),
                radius = r * 1.65f,
                center = Offset(cx, cy)
            )
            drawPath(
                path = starPath,
                color = tint.copy(alpha = alpha)
            )
        }
    }
}

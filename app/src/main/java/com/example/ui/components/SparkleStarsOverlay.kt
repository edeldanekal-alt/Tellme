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
    val yFraction: Float,
    val radiusDp: Float,
    val phaseOffset: Float,
    val speedMultiplier: Float,
    val tintIndex: Int
)

/**
 * Lightweight, non-interactive overlay drawing tiny twinkling stars
 * over the frontpage when Sparkle Mode is enabled in Settings.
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
            SparkleStarSpec(0.06f, 0.08f, 2.9f, 0.00f, 1.05f, 0),
            SparkleStarSpec(0.18f, 0.05f, 2.0f, 0.28f, 1.35f, 1),
            SparkleStarSpec(0.31f, 0.12f, 2.6f, 0.62f, 0.92f, 2),
            SparkleStarSpec(0.45f, 0.07f, 2.2f, 0.14f, 1.48f, 3),
            SparkleStarSpec(0.58f, 0.14f, 3.0f, 0.77f, 0.88f, 0),
            SparkleStarSpec(0.72f, 0.09f, 2.4f, 0.41f, 1.22f, 4),
            SparkleStarSpec(0.86f, 0.11f, 2.8f, 0.89f, 1.08f, 1),
            SparkleStarSpec(0.95f, 0.18f, 2.1f, 0.53f, 1.38f, 2),
            SparkleStarSpec(0.09f, 0.24f, 2.3f, 0.36f, 1.18f, 3),
            SparkleStarSpec(0.24f, 0.21f, 3.1f, 0.71f, 0.95f, 0),
            SparkleStarSpec(0.39f, 0.27f, 2.0f, 0.09f, 1.44f, 4),
            SparkleStarSpec(0.64f, 0.23f, 2.7f, 0.58f, 1.12f, 1),
            SparkleStarSpec(0.81f, 0.28f, 2.5f, 0.22f, 0.96f, 0),
            SparkleStarSpec(0.13f, 0.39f, 2.6f, 0.82f, 1.28f, 2),
            SparkleStarSpec(0.29f, 0.36f, 1.9f, 0.47f, 1.52f, 3),
            SparkleStarSpec(0.51f, 0.34f, 2.4f, 0.16f, 1.02f, 0),
            SparkleStarSpec(0.76f, 0.41f, 3.0f, 0.65f, 0.85f, 4),
            SparkleStarSpec(0.92f, 0.38f, 2.2f, 0.33f, 1.34f, 1),
            SparkleStarSpec(0.05f, 0.52f, 2.8f, 0.91f, 1.10f, 0),
            SparkleStarSpec(0.22f, 0.49f, 2.1f, 0.44f, 1.42f, 2),
            SparkleStarSpec(0.47f, 0.54f, 2.5f, 0.11f, 0.98f, 3),
            SparkleStarSpec(0.68f, 0.51f, 2.2f, 0.73f, 1.26f, 0),
            SparkleStarSpec(0.89f, 0.58f, 2.9f, 0.26f, 0.90f, 4),
            SparkleStarSpec(0.15f, 0.66f, 2.4f, 0.59f, 1.32f, 1),
            SparkleStarSpec(0.34f, 0.62f, 3.0f, 0.04f, 0.94f, 0),
            SparkleStarSpec(0.56f, 0.69f, 2.0f, 0.86f, 1.46f, 2),
            SparkleStarSpec(0.79f, 0.64f, 2.6f, 0.39f, 1.14f, 3),
            SparkleStarSpec(0.94f, 0.74f, 2.3f, 0.67f, 1.24f, 0),
            SparkleStarSpec(0.08f, 0.81f, 2.7f, 0.19f, 0.99f, 4),
            SparkleStarSpec(0.28f, 0.86f, 2.2f, 0.74f, 1.36f, 1),
            SparkleStarSpec(0.49f, 0.83f, 2.9f, 0.48f, 0.87f, 0),
            SparkleStarSpec(0.71f, 0.89f, 2.5f, 0.31f, 1.20f, 2)
        )
    }

    val transition = rememberInfiniteTransition(label = "tellme_sparkle_stars")
    val clock by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tellme_sparkle_clock"
    )

    val starPath = remember { Path() }
    val glowFactor = if (isDarkTheme) 0.28f else 0.20f
    val maxAlpha = if (isDarkTheme) 0.90f else 0.78f

    Canvas(modifier = modifier.fillMaxSize()) {
        val density = this.density
        stars.forEach { star ->
            val wave = (sin(((clock * star.speedMultiplier + star.phaseOffset) * 2f * PI).toFloat()) + 1f) * 0.5f
            val alpha = 0.08f + (wave * wave) * maxAlpha
            if (alpha <= 0.12f) return@forEach

            val tint = palette[star.tintIndex % palette.size]
            val cx = size.width * star.xFraction
            val cy = size.height * star.yFraction
            val r = star.radiusDp * density * (0.72f + wave * 0.52f)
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

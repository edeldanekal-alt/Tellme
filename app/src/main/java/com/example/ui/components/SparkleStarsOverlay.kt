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
    val tint: Color
)

/**
 * Lightweight, non-interactive overlay drawing a small number of tiny twinkling stars
 * over the frontpage when Sparkle Mode is enabled in Settings.
 */
@Composable
fun SparkleStarsOverlay(
    modifier: Modifier = Modifier
) {
    val stars = remember {
        listOf(
            SparkleStarSpec(0.08f, 0.14f, 3.2f, 0.00f, 1.0f, Color(0xFFFFFFFF)),
            SparkleStarSpec(0.24f, 0.09f, 2.4f, 0.35f, 1.3f, Color(0xFFBAE6FD)),
            SparkleStarSpec(0.42f, 0.19f, 2.8f, 0.72f, 0.9f, Color(0xFFFDE68A)),
            SparkleStarSpec(0.67f, 0.11f, 3.0f, 0.18f, 1.2f, Color(0xFFFFFFFF)),
            SparkleStarSpec(0.88f, 0.16f, 2.6f, 0.56f, 1.1f, Color(0xFF99F6E4)),
            SparkleStarSpec(0.14f, 0.34f, 2.2f, 0.84f, 1.4f, Color(0xFFDDD6FE)),
            SparkleStarSpec(0.79f, 0.31f, 2.9f, 0.44f, 0.8f, Color(0xFFFFFFFF)),
            SparkleStarSpec(0.93f, 0.46f, 2.3f, 0.12f, 1.2f, Color(0xFFFDE68A)),
            SparkleStarSpec(0.06f, 0.56f, 2.7f, 0.63f, 1.0f, Color(0xFFBAE6FD)),
            SparkleStarSpec(0.54f, 0.49f, 2.1f, 0.91f, 1.5f, Color(0xFFFFFFFF)),
            SparkleStarSpec(0.21f, 0.71f, 2.6f, 0.27f, 0.95f, Color(0xFF99F6E4)),
            SparkleStarSpec(0.73f, 0.66f, 3.1f, 0.49f, 1.15f, Color(0xFFFFFFFF)),
            SparkleStarSpec(0.46f, 0.82f, 2.3f, 0.76f, 1.3f, Color(0xFFFDE68A)),
            SparkleStarSpec(0.85f, 0.88f, 2.8f, 0.08f, 0.85f, Color(0xFFDDD6FE))
        )
    }

    val transition = rememberInfiniteTransition(label = "tellme_sparkle_stars")
    val clock by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tellme_sparkle_clock"
    )

    val starPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxSize()) {
        val density = this.density
        stars.forEach { star ->
            val wave = (sin(((clock * star.speedMultiplier + star.phaseOffset) * 2f * PI).toFloat()) + 1f) * 0.5f
            val alpha = 0.08f + (wave * wave) * 0.77f
            if (alpha <= 0.1f) return@forEach

            val cx = size.width * star.xFraction
            val cy = size.height * star.yFraction
            val r = star.radiusDp * density * (0.72f + wave * 0.45f)
            val inner = r * 0.26f

            starPath.reset()
            starPath.moveTo(cx, cy - r)
            starPath.quadraticTo(cx + inner, cy - inner, cx + r, cy)
            starPath.quadraticTo(cx + inner, cy + inner, cx, cy + r)
            starPath.quadraticTo(cx - inner, cy + inner, cx - r, cy)
            starPath.quadraticTo(cx - inner, cy - inner, cx, cy - r)
            starPath.close()

            drawCircle(
                color = star.tint.copy(alpha = alpha * 0.22f),
                radius = r * 1.45f,
                center = androidx.compose.ui.geometry.Offset(cx, cy)
            )
            drawPath(
                path = starPath,
                color = star.tint.copy(alpha = alpha)
            )
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.ui.theme.TellmeDarkBg
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeDarkSoftMint
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors

@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val isDark = TellmeThemeColors.isDark
    val logoScale = remember { Animatable(0.72f) }
    val contentAlpha = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "dove_flap_transition")
    val wingFlapAngle by infiniteTransition.animateFloat(
        initialValue = -26f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wing_flap_angle"
    )
    val floatOffsetY by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dove_float_y"
    )

    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    LaunchedEffect(Unit) {
        contentAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420)
        )
    }

    val bgBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(TellmeDarkBg, TellmeDarkSoftMint, TellmeDarkBg)
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color.White, TellmeSoftMintBg.copy(alpha = 0.8f), Color.White)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier
                    .size(144.dp)
                    .offset(y = floatOffsetY.dp)
                    .scale(logoScale.value)
                    .border(2.dp, TellmeThemeColors.borderGreen, CircleShape),
                shape = CircleShape,
                color = if (isDark) TellmeDarkSoftMint else TellmeSoftMintBg,
                shadowElevation = 8.dp
            ) {
                AnimatedCartoonDoveCanvas(
                    wingFlapDegrees = wingFlapAngle,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = stringResource(id = R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ),
                color = TellmeThemeColors.accentDarkOrMint
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(id = R.string.splash_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TellmeThemeColors.textSecondary
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
                .alpha(contentAlpha.value),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_dove_logo),
                contentDescription = null,
                tint = TellmeTealGreen,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(id = R.string.splash_footer),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                ),
                color = TellmeTealGreen
            )
        }
    }
}

@Composable
private fun AnimatedCartoonDoveCanvas(
    wingFlapDegrees: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.52f
        val cy = h * 0.56f

        // Soft sky glow behind dove
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(TellmeSendGreen.copy(alpha = 0.30f), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.5f
            ),
            radius = w * 0.5f,
            center = Offset(cx, cy)
        )

        // Back wing (flapping slightly offset in angle)
        rotate(degrees = -wingFlapDegrees * 0.85f - 18f, pivot = Offset(cx - w * 0.04f, cy - h * 0.04f)) {
            val backWing = Path().apply {
                moveTo(cx - w * 0.02f, cy - h * 0.04f)
                cubicTo(
                    cx - w * 0.20f, cy - h * 0.36f,
                    cx - w * 0.42f, cy - h * 0.28f,
                    cx - w * 0.28f, cy - h * 0.05f
                )
                cubicTo(
                    cx - w * 0.18f, cy - h * 0.01f,
                    cx - w * 0.08f, cy,
                    cx - w * 0.02f, cy - h * 0.04f
                )
                close()
            }
            drawPath(backWing, color = Color(0xFFD1FAE5))
            drawPath(backWing, color = TellmeDarkGreen, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
        }

        // Tail feathers
        val tailPath = Path().apply {
            moveTo(cx - w * 0.18f, cy + h * 0.06f)
            lineTo(cx - w * 0.40f, cy + h * 0.14f)
            quadraticTo(cx - w * 0.35f, cy + h * 0.24f, cx - w * 0.16f, cy + h * 0.15f)
            close()
        }
        drawPath(tailPath, color = Color.White)
        drawPath(tailPath, color = TellmeDarkGreen, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))

        // Cartoon dove body
        val bodyPath = Path().apply {
            moveTo(cx - w * 0.20f, cy + h * 0.09f)
            cubicTo(
                cx - w * 0.12f, cy + h * 0.25f,
                cx + w * 0.18f, cy + h * 0.24f,
                cx + w * 0.22f, cy + h * 0.02f
            )
            cubicTo(
                cx + w * 0.26f, cy - h * 0.16f,
                cx + w * 0.12f, cy - h * 0.24f,
                cx + w * 0.04f, cy - h * 0.14f
            )
            cubicTo(
                cx - w * 0.04f, cy - h * 0.06f,
                cx - w * 0.14f, cy - h * 0.01f,
                cx - w * 0.20f, cy + h * 0.09f
            )
            close()
        }
        drawPath(bodyPath, color = Color.White)
        drawPath(bodyPath, color = TellmeDarkGreen, style = Stroke(width = 2.8.dp.toPx(), join = StrokeJoin.Round))

        // Cute orange beak + tiny olive leaf
        val beakPath = Path().apply {
            moveTo(cx + w * 0.22f, cy - h * 0.11f)
            lineTo(cx + w * 0.34f, cy - h * 0.07f)
            lineTo(cx + w * 0.21f, cy - h * 0.03f)
            close()
        }
        drawPath(beakPath, color = Color(0xFFF59E0B))
        drawPath(beakPath, color = TellmeDarkGreen, style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round))

        val leafPath = Path().apply {
            moveTo(cx + w * 0.32f, cy - h * 0.06f)
            quadraticTo(cx + w * 0.42f, cy - h * 0.14f, cx + w * 0.40f, cy - h * 0.01f)
            quadraticTo(cx + w * 0.35f, cy + h * 0.02f, cx + w * 0.32f, cy - h * 0.06f)
            close()
        }
        drawPath(leafPath, color = TellmeSendGreen)

        // Friendly cartoon eye & rosy cheek
        drawCircle(
            color = TellmeDarkGreen,
            radius = w * 0.028f,
            center = Offset(cx + w * 0.15f, cy - h * 0.11f)
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.010f,
            center = Offset(cx + w * 0.158f, cy - h * 0.118f)
        )
        drawCircle(
            color = Color(0xFFFDA4AF),
            radius = w * 0.026f,
            center = Offset(cx + w * 0.12f, cy - h * 0.05f)
        )

        // Front flapping cartoon wing
        rotate(degrees = wingFlapDegrees, pivot = Offset(cx - w * 0.02f, cy - h * 0.01f)) {
            val frontWing = Path().apply {
                moveTo(cx + w * 0.04f, cy - h * 0.01f)
                cubicTo(
                    cx - w * 0.08f, cy - h * 0.38f,
                    cx - w * 0.36f, cy - h * 0.34f,
                    cx - w * 0.25f, cy - h * 0.04f
                )
                cubicTo(
                    cx - w * 0.16f, cy + h * 0.06f,
                    cx - w * 0.02f, cy + h * 0.06f,
                    cx + w * 0.04f, cy - h * 0.01f
                )
                close()
            }
            drawPath(
                frontWing,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, TellmeSoftMintBg)
                )
            )
            drawPath(frontWing, color = TellmeDarkGreen, style = Stroke(width = 2.8.dp.toPx(), join = StrokeJoin.Round))
            // Wing feather accent lines
            drawLine(
                color = TellmeTealGreen.copy(alpha = 0.7f),
                start = Offset(cx - w * 0.10f, cy - h * 0.14f),
                end = Offset(cx - w * 0.22f, cy - h * 0.16f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = TellmeTealGreen.copy(alpha = 0.7f),
                start = Offset(cx - w * 0.08f, cy - h * 0.07f),
                end = Offset(cx - w * 0.20f, cy - h * 0.08f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

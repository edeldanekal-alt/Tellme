package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TellmeThemeColors

data class CartoonSticker(
    val id: String,
    val label: String,
    val gestureHint: String,
    val bgColor: Color,
    val accentColor: Color
)

/**
 * 1 pack of 10 cute cartoon human-expression + gesture stickers drawn directly
 * with Compose Canvas (0 KB image bloat — crisp at any DPI!).
 */
object TellmeStickerPack {
    val ALL: List<CartoonSticker> = listOf(
        CartoonSticker("wave", "Hai!", "Lambaikan tangan", Color(0xFFFFF4D6), Color(0xFFF59E0B)),
        CartoonSticker("laugh", "Haha!", "Ketawa tepuk tangan", Color(0xFFFFEDD5), Color(0xFFEA580C)),
        CartoonSticker("thumbs_up", "Mantap!", "Acungkan jempol", Color(0xFFDCFCE7), Color(0xFF16A34A)),
        CartoonSticker("cheer", "Semangat!", "Angkat dua tangan", Color(0xFFE0F2FE), Color(0xFF0284C7)),
        CartoonSticker("shy", "Malu~", "Tutup pipi", Color(0xFFFCE7F3), Color(0xFFDB2777)),
        CartoonSticker("cry", "Hiks..", "Usap air mata", Color(0xFFDBEAFE), Color(0xFF2563EB)),
        CartoonSticker("angry", "Hmph!", "Tangan di pinggang", Color(0xFFFEE2E2), Color(0xFFDC2626)),
        CartoonSticker("shock", "Hah?!", "Tangan di pipi", Color(0xFFFEF3C7), Color(0xFFD97706)),
        CartoonSticker("hug", "Peluk!", "Tangan terbuka", Color(0xFFF3E8FF), Color(0xFF9333EA)),
        CartoonSticker("chill", "Santai", "Pose peace", Color(0xFFCCFBF1), Color(0xFF0D9488))
    )

    fun byId(id: String): CartoonSticker? = ALL.firstOrNull { it.id == id }
}

@Composable
fun CartoonStickerGraphic(
    stickerId: String,
    size: Dp = 104.dp,
    modifier: Modifier = Modifier
) {
    val sticker = TellmeStickerPack.byId(stickerId) ?: TellmeStickerPack.ALL.first()
    val skin = Color(0xFFFFDFC4)
    val ink = Color(0xFF1F2937)
    val blush = Color(0xFFF9A8D4)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(22.dp))
                .background(sticker.bgColor.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(size * 0.88f)) {
                val w = this.size.width
                val h = this.size.height
                val cx = w * 0.5f
                val headR = w * 0.30f
                val headCy = h * 0.44f

                // Shirt / shoulders
                drawRoundRect(
                    color = sticker.accentColor,
                    topLeft = Offset(cx - w * 0.24f, headCy + headR * 0.72f),
                    size = Size(w * 0.48f, h * 0.26f),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
                )

                // Hair tuft / cap behind head
                drawCircle(
                    color = ink,
                    radius = headR * 1.04f,
                    center = Offset(cx, headCy - headR * 0.12f)
                )

                // Head
                drawCircle(
                    color = skin,
                    radius = headR,
                    center = Offset(cx, headCy)
                )
                drawCircle(
                    color = ink,
                    radius = headR,
                    center = Offset(cx, headCy),
                    style = Stroke(width = w * 0.025f)
                )

                // Rosy cheeks
                drawCircle(color = blush.copy(alpha = 0.65f), radius = w * 0.055f, center = Offset(cx - headR * 0.56f, headCy + headR * 0.20f))
                drawCircle(color = blush.copy(alpha = 0.65f), radius = w * 0.055f, center = Offset(cx + headR * 0.56f, headCy + headR * 0.20f))

                // Eyes & Mouth per expression
                val eyeY = headCy - headR * 0.08f
                val eyeDx = headR * 0.40f
                val strokeW = w * 0.032f

                when (sticker.id) {
                    "wave" -> {
                        drawCircle(ink, w * 0.035f, Offset(cx - eyeDx, eyeY))
                        drawCircle(ink, w * 0.035f, Offset(cx + eyeDx, eyeY))
                        val mouth = Path().apply {
                            moveTo(cx - headR * 0.26f, headCy + headR * 0.26f)
                            quadraticTo(cx, headCy + headR * 0.52f, cx + headR * 0.26f, headCy + headR * 0.26f)
                        }
                        drawPath(mouth, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        // Waving hand on right
                        drawCircle(skin, w * 0.095f, Offset(w * 0.84f, h * 0.36f))
                        drawCircle(ink, w * 0.095f, Offset(w * 0.84f, h * 0.36f), style = Stroke(strokeW * 0.7f))
                        drawLine(sticker.accentColor, Offset(w * 0.88f, h * 0.21f), Offset(w * 0.94f, h * 0.26f), strokeW * 0.7f, StrokeCap.Round)
                    }
                    "laugh" -> {
                        // Happy closed ^ ^ eyes
                        listOf(-1f, 1f).forEach { dir ->
                            val e = Path().apply {
                                moveTo(cx + dir * (eyeDx - w * 0.06f), eyeY + w * 0.02f)
                                quadraticTo(cx + dir * eyeDx, eyeY - w * 0.07f, cx + dir * (eyeDx + w * 0.06f), eyeY + w * 0.02f)
                            }
                            drawPath(e, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        }
                        val mouth = Path().apply {
                            moveTo(cx - headR * 0.34f, headCy + headR * 0.18f)
                            quadraticTo(cx, headCy + headR * 0.68f, cx + headR * 0.34f, headCy + headR * 0.18f)
                            close()
                        }
                        drawPath(mouth, Color(0xFFEF4444))
                        drawPath(mouth, ink, style = Stroke(strokeW * 0.8f, cap = StrokeCap.Round))
                        // Clapping hands
                        drawCircle(skin, w * 0.075f, Offset(cx - w * 0.08f, h * 0.80f))
                        drawCircle(skin, w * 0.075f, Offset(cx + w * 0.08f, h * 0.80f))
                    }
                    "thumbs_up" -> {
                        drawCircle(ink, w * 0.036f, Offset(cx - eyeDx, eyeY))
                        drawCircle(ink, w * 0.036f, Offset(cx + eyeDx, eyeY))
                        val smile = Path().apply {
                            moveTo(cx - headR * 0.24f, headCy + headR * 0.26f)
                            quadraticTo(cx, headCy + headR * 0.50f, cx + headR * 0.24f, headCy + headR * 0.26f)
                        }
                        drawPath(smile, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        // Thumbs up gesture
                        drawRoundRect(skin, Offset(w * 0.72f, h * 0.54f), Size(w * 0.16f, h * 0.16f), CornerRadius(12f, 12f))
                        drawRoundRect(skin, Offset(w * 0.76f, h * 0.40f), Size(w * 0.07f, h * 0.18f), CornerRadius(12f, 12f))
                        drawRoundRect(ink, Offset(w * 0.72f, h * 0.54f), Size(w * 0.16f, h * 0.16f), CornerRadius(12f, 12f), style = Stroke(strokeW * 0.65f))
                    }
                    "cheer" -> {
                        drawCircle(sticker.accentColor, w * 0.048f, Offset(cx - eyeDx, eyeY))
                        drawCircle(sticker.accentColor, w * 0.048f, Offset(cx + eyeDx, eyeY))
                        val smile = Path().apply {
                            moveTo(cx - headR * 0.30f, headCy + headR * 0.22f)
                            quadraticTo(cx, headCy + headR * 0.56f, cx + headR * 0.30f, headCy + headR * 0.22f)
                        }
                        drawPath(smile, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        // Both arms raised high
                        drawLine(skin, Offset(cx - w * 0.20f, h * 0.68f), Offset(w * 0.14f, h * 0.24f), w * 0.07f, StrokeCap.Round)
                        drawLine(skin, Offset(cx + w * 0.20f, h * 0.68f), Offset(w * 0.86f, h * 0.24f), w * 0.07f, StrokeCap.Round)
                    }
                    "shy" -> {
                        drawLine(ink, Offset(cx - eyeDx - w * 0.05f, eyeY), Offset(cx - eyeDx + w * 0.05f, eyeY + w * 0.02f), strokeW, StrokeCap.Round)
                        drawLine(ink, Offset(cx + eyeDx - w * 0.05f, eyeY + w * 0.02f), Offset(cx + eyeDx + w * 0.05f, eyeY), strokeW, StrokeCap.Round)
                        val mouth = Path().apply {
                            moveTo(cx - w * 0.06f, headCy + headR * 0.32f)
                            quadraticTo(cx, headCy + headR * 0.42f, cx + w * 0.06f, headCy + headR * 0.32f)
                        }
                        drawPath(mouth, ink, style = Stroke(strokeW * 0.8f, cap = StrokeCap.Round))
                        // Hands covering cheeks
                        drawCircle(skin, w * 0.085f, Offset(cx - headR * 0.72f, headCy + headR * 0.30f))
                        drawCircle(skin, w * 0.085f, Offset(cx + headR * 0.72f, headCy + headR * 0.30f))
                    }
                    "cry" -> {
                        drawLine(ink, Offset(cx - eyeDx - w * 0.05f, eyeY), Offset(cx - eyeDx + w * 0.05f, eyeY), strokeW, StrokeCap.Round)
                        drawLine(ink, Offset(cx + eyeDx - w * 0.05f, eyeY), Offset(cx + eyeDx + w * 0.05f, eyeY), strokeW, StrokeCap.Round)
                        // Tears
                        drawRoundRect(Color(0xFF3B82F6), Offset(cx - eyeDx - w * 0.03f, eyeY + w * 0.04f), Size(w * 0.06f, h * 0.16f), CornerRadius(8f, 8f))
                        drawRoundRect(Color(0xFF3B82F6), Offset(cx + eyeDx - w * 0.03f, eyeY + w * 0.04f), Size(w * 0.06f, h * 0.16f), CornerRadius(8f, 8f))
                        val sad = Path().apply {
                            moveTo(cx - headR * 0.22f, headCy + headR * 0.42f)
                            quadraticTo(cx, headCy + headR * 0.18f, cx + headR * 0.22f, headCy + headR * 0.42f)
                        }
                        drawPath(sad, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }
                    "angry" -> {
                        drawLine(ink, Offset(cx - eyeDx - w * 0.06f, eyeY - w * 0.05f), Offset(cx - eyeDx + w * 0.05f, eyeY + w * 0.01f), strokeW, StrokeCap.Round)
                        drawLine(ink, Offset(cx + eyeDx + w * 0.06f, eyeY - w * 0.05f), Offset(cx + eyeDx - w * 0.05f, eyeY + w * 0.01f), strokeW, StrokeCap.Round)
                        drawCircle(ink, w * 0.032f, Offset(cx - eyeDx, eyeY + w * 0.03f))
                        drawCircle(ink, w * 0.032f, Offset(cx + eyeDx, eyeY + w * 0.03f))
                        drawLine(ink, Offset(cx - headR * 0.24f, headCy + headR * 0.34f), Offset(cx + headR * 0.24f, headCy + headR * 0.34f), strokeW, StrokeCap.Round)
                        // Puff vein symbol
                        drawLine(Color(0xFFDC2626), Offset(w * 0.72f, h * 0.18f), Offset(w * 0.80f, h * 0.24f), strokeW * 0.8f, StrokeCap.Round)
                        drawLine(Color(0xFFDC2626), Offset(w * 0.80f, h * 0.18f), Offset(w * 0.72f, h * 0.24f), strokeW * 0.8f, StrokeCap.Round)
                    }
                    "shock" -> {
                        drawCircle(Color.White, w * 0.065f, Offset(cx - eyeDx, eyeY))
                        drawCircle(Color.White, w * 0.065f, Offset(cx + eyeDx, eyeY))
                        drawCircle(ink, w * 0.028f, Offset(cx - eyeDx, eyeY))
                        drawCircle(ink, w * 0.028f, Offset(cx + eyeDx, eyeY))
                        drawCircle(ink, w * 0.075f, Offset(cx, headCy + headR * 0.36f))
                        // Hands on face
                        drawCircle(skin, w * 0.08f, Offset(cx - headR * 0.85f, headCy + headR * 0.12f))
                        drawCircle(skin, w * 0.08f, Offset(cx + headR * 0.85f, headCy + headR * 0.12f))
                    }
                    "hug" -> {
                        listOf(-1f, 1f).forEach { dir ->
                            val e = Path().apply {
                                moveTo(cx + dir * (eyeDx - w * 0.05f), eyeY + w * 0.01f)
                                quadraticTo(cx + dir * eyeDx, eyeY - w * 0.06f, cx + dir * (eyeDx + w * 0.05f), eyeY + w * 0.01f)
                            }
                            drawPath(e, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        }
                        val smile = Path().apply {
                            moveTo(cx - headR * 0.26f, headCy + headR * 0.26f)
                            quadraticTo(cx, headCy + headR * 0.50f, cx + headR * 0.26f, headCy + headR * 0.26f)
                        }
                        drawPath(smile, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        // Open hugging arms
                        drawLine(skin, Offset(cx - w * 0.20f, h * 0.72f), Offset(w * 0.08f, h * 0.58f), w * 0.085f, StrokeCap.Round)
                        drawLine(skin, Offset(cx + w * 0.20f, h * 0.72f), Offset(w * 0.92f, h * 0.58f), w * 0.085f, StrokeCap.Round)
                    }
                    else -> { // chill / peace
                        drawCircle(ink, w * 0.036f, Offset(cx - eyeDx, eyeY))
                        drawLine(ink, Offset(cx + eyeDx - w * 0.05f, eyeY), Offset(cx + eyeDx + w * 0.05f, eyeY), strokeW, StrokeCap.Round)
                        val smile = Path().apply {
                            moveTo(cx - headR * 0.22f, headCy + headR * 0.28f)
                            quadraticTo(cx, headCy + headR * 0.46f, cx + headR * 0.22f, headCy + headR * 0.28f)
                        }
                        drawPath(smile, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        // Peace V fingers
                        drawLine(skin, Offset(w * 0.80f, h * 0.58f), Offset(w * 0.75f, h * 0.38f), w * 0.05f, StrokeCap.Round)
                        drawLine(skin, Offset(w * 0.80f, h * 0.58f), Offset(w * 0.87f, h * 0.39f), w * 0.05f, StrokeCap.Round)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = sticker.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = sticker.accentColor
        )
    }
}

@Composable
fun StickerPickerTray(
    onSelectSticker: (CartoonSticker) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = TellmeThemeColors.glassCard,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sticker_picker_tray")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = "Stiker Ekspresi Tellme (10)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TellmeThemeColors.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                items(TellmeStickerPack.ALL, key = { it.id }) { sticker ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSticker(sticker) }
                            .padding(2.dp)
                            .testTag("sticker_item_${sticker.id}")
                    ) {
                        CartoonStickerGraphic(stickerId = sticker.id, size = 56.dp)
                    }
                }
            }
        }
    }
}

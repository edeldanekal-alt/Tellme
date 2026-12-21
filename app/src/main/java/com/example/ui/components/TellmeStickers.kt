package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aistudio.tellme.kqmtxz.R
import com.example.ui.theme.TellmeThemeColors

data class CartoonSticker(
    val id: String,
    val label: String,
    @DrawableRes val drawableRes: Int
)

/**
 * 20 exact die-cut WebP stickers sliced pixel-for-pixel from the user's character sheet
 * (with all built-in Indonesian text preserved intact inside each sticker).
 */
object TellmeStickerPack {
    val ALL: List<CartoonSticker> = listOf(
        CartoonSticker("otw_bro", "OTW BRO", R.drawable.sticker_otw_bro),
        CartoonSticker("santai_aje", "SANTAI AJE", R.drawable.sticker_santai_aje),
        CartoonSticker("emang_gw_pikirin", "EMANG GW PIKIRIN", R.drawable.sticker_emang_gw_pikirin),
        CartoonSticker("ngakak", "NGAKAK", R.drawable.sticker_ngakak),
        CartoonSticker("hah", "HAH?!", R.drawable.sticker_hah),
        CartoonSticker("ngambek", "NGAMBEK!", R.drawable.sticker_ngambek),
        CartoonSticker("hikss", "HIKSS..", R.drawable.sticker_hikss),
        CartoonSticker("malu_banget", "MALU BANGET", R.drawable.sticker_malu_banget),
        CartoonSticker("mantap", "MANTAP!", R.drawable.sticker_mantap),
        CartoonSticker("gasss", "GASSS!", R.drawable.sticker_gasss),
        CartoonSticker("laper", "LAPER...", R.drawable.sticker_laper),
        CartoonSticker("ngantuk", "NGANTUK", R.drawable.sticker_ngantuk),
        CartoonSticker("capek_banget", "CAPEK BANGET", R.drawable.sticker_capek_banget),
        CartoonSticker("salah_kirim", "SALAH KIRIM!", R.drawable.sticker_salah_kirim),
        CartoonSticker("diam_dulu", "DIAM DULU", R.drawable.sticker_diam_dulu),
        CartoonSticker("siap", "SIAP!", R.drawable.sticker_siap),
        CartoonSticker("makasih", "MAKASIH", R.drawable.sticker_makasih),
        CartoonSticker("peluk_dong", "PELUK DONG", R.drawable.sticker_peluk_dong),
        CartoonSticker("gajian", "GAJIAN!!", R.drawable.sticker_gajian),
        CartoonSticker("mager", "MAGER", R.drawable.sticker_mager)
    )

    // Backward-compatibility map for any older sticker messages already sent
    private val LEGACY_MAP: Map<String, String> = mapOf(
        "wave" to "otw_bro",
        "laugh" to "ngakak",
        "thumbs_up" to "mantap",
        "cheer" to "gasss",
        "shy" to "malu_banget",
        "cry" to "hikss",
        "angry" to "ngambek",
        "shock" to "hah",
        "hug" to "peluk_dong",
        "chill" to "santai_aje"
    )

    fun byId(id: String): CartoonSticker? {
        val resolved = LEGACY_MAP[id] ?: id
        return ALL.firstOrNull { it.id == resolved }
    }
}

@Composable
fun CartoonStickerGraphic(
    stickerId: String,
    size: Dp = 132.dp,
    modifier: Modifier = Modifier
) {
    val sticker = TellmeStickerPack.byId(stickerId) ?: TellmeStickerPack.ALL.first()
    Image(
        painter = painterResource(id = sticker.drawableRes),
        contentDescription = sticker.label,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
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
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = "Stiker Tellme (${TellmeStickerPack.ALL.size})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TellmeThemeColors.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp)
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
                        CartoonStickerGraphic(stickerId = sticker.id, size = 76.dp)
                    }
                }
            }
        }
    }
}

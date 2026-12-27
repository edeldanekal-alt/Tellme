package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aistudio.tellme.kqmtxz.R
import com.example.data.CustomStickerItem
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors

data class CartoonSticker(
    val id: String,
    val label: String,
    @DrawableRes val drawableRes: Int,
    val isAnimated: Boolean = false
)

/**
 * 8 animated cute Asian girl stickers ("Bocil Asia") matching the reference video style & live motion.
 */
object AnimatedKidsStickerPack {
    val ALL: List<CartoonSticker> = listOf(
        CartoonSticker("bocil_senyum", "Senyum", R.drawable.sticker_bocil_senyum, isAnimated = true),
        CartoonSticker("bocil_cemberut", "Cemberut", R.drawable.sticker_bocil_cemberut, isAnimated = true),
        CartoonSticker("bocil_melet", "Melet!", R.drawable.sticker_bocil_melet, isAnimated = true),
        CartoonSticker("bocil_kaget", "Kaget!", R.drawable.sticker_bocil_kaget, isAnimated = true),
        CartoonSticker("bocil_ngambek", "Ngambek", R.drawable.sticker_bocil_ngambek, isAnimated = true),
        CartoonSticker("bocil_cibir", "Hmmp!", R.drawable.sticker_bocil_cibir, isAnimated = true),
        CartoonSticker("bocil_makasih", "Makasih", R.drawable.sticker_bocil_makasih, isAnimated = true),
        CartoonSticker("bocil_muach", "Muach!", R.drawable.sticker_bocil_muach, isAnimated = true)
    )
}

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
        "chill" to "santai_aje",
        "kid_boy_happy" to "bocil_senyum",
        "kid_boy_hello" to "bocil_melet",
        "kid_boy_shock" to "bocil_kaget",
        "kid_boy_sad" to "bocil_cemberut",
        "kid_boy_angry" to "bocil_ngambek",
        "kid_girl_shy" to "bocil_cibir",
        "kid_girl_love" to "bocil_muach",
        "kid_girl_ok" to "bocil_makasih",
        "kid_girl_sleepy" to "bocil_cemberut",
        "kid_girl_think" to "bocil_kaget"
    )

    fun byId(id: String): CartoonSticker? {
        val resolved = LEGACY_MAP[id] ?: id
        return ALL.firstOrNull { it.id == resolved }
            ?: AnimatedKidsStickerPack.ALL.firstOrNull { it.id == resolved }
    }
}

@Composable
fun CartoonStickerGraphic(
    stickerId: String,
    size: Dp = 132.dp,
    modifier: Modifier = Modifier
) {
    val sticker = TellmeStickerPack.byId(stickerId) ?: TellmeStickerPack.ALL.first()
    if (sticker.isAnimated) {
        AsyncImage(
            model = sticker.drawableRes,
            contentDescription = sticker.label,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(14.dp))
        )
    } else {
        Image(
            painter = painterResource(id = sticker.drawableRes),
            contentDescription = sticker.label,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size)
        )
    }
}

private enum class StickerTrayTab(val title: String, val tag: String) {
    TELLME("Tellme", "sticker_tab_tellme"),
    CUSTOM("Your sticker", "sticker_tab_your_sticker"),
    ANIMATED_KIDS("Bocil Asia", "sticker_tab_bocil_asia")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerPickerTray(
    onSelectSticker: (CartoonSticker) -> Unit,
    customStickers: List<CustomStickerItem> = emptyList(),
    onSelectCustomSticker: (CustomStickerItem) -> Unit = {},
    onCreateStickerClick: () -> Unit = {},
    onDeleteCustomSticker: (CustomStickerItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<CustomStickerItem?>(null) }
    var selectedTab by remember { mutableStateOf(StickerTrayTab.TELLME) }

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = TellmeThemeColors.glassCard,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sticker_picker_tray")
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            // 3 separated sticker tabs: Tellme | Your sticker | Bocil Asia
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StickerTrayTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    val countSuffix = when (tab) {
                        StickerTrayTab.TELLME -> ""
                        StickerTrayTab.CUSTOM -> if (customStickers.isNotEmpty()) " (${customStickers.size})" else ""
                        StickerTrayTab.ANIMATED_KIDS -> ""
                    }
                    Surface(
                        onClick = { selectedTab = tab },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) TellmeSendGreen else TellmeThemeColors.softMint.copy(alpha = 0.7f),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .testTag(tab.tag)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = "${tab.title}$countSuffix",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                ),
                                color = if (isSelected) Color.White else TellmeThemeColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val sectionLabel = when (selectedTab) {
                    StickerTrayTab.TELLME -> "Stiker Tellme (${TellmeStickerPack.ALL.size})"
                    StickerTrayTab.CUSTOM -> "Your sticker (${customStickers.size})"
                    StickerTrayTab.ANIMATED_KIDS -> "Bocil Asia Animasi (${AnimatedKidsStickerPack.ALL.size})"
                }
                Text(
                    text = sectionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TellmeThemeColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selectedTab == StickerTrayTab.CUSTOM) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tahan stiker untuk hapus",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TellmeThemeColors.textSecondary.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
            ) {
                when (selectedTab) {
                    StickerTrayTab.TELLME -> {
                        items(TellmeStickerPack.ALL, key = { "tellme_${it.id}" }) { sticker ->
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

                    StickerTrayTab.CUSTOM -> {
                        item(key = "create_custom_sticker_tile") {
                            Surface(
                                onClick = onCreateStickerClick,
                                shape = RoundedCornerShape(14.dp),
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .border(1.5.dp, TellmeSendGreen.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                    .testTag("sticker_create_custom_btn")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(4.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(TellmeSendGreen)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Buat Stiker",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Buat",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        ),
                                        color = TellmeThemeColors.accentDarkOrMint
                                    )
                                }
                            }
                        }

                        items(customStickers, key = { "custom_${it.id}" }) { custom ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(TellmeThemeColors.softMint.copy(alpha = 0.4f))
                                    .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(14.dp))
                                    .combinedClickable(
                                        onClick = { onSelectCustomSticker(custom) },
                                        onLongClick = { pendingDelete = custom }
                                    )
                                    .padding(3.dp)
                                    .testTag("custom_sticker_item_${custom.id}")
                            ) {
                                AsyncImage(
                                    model = custom.displayModel,
                                    contentDescription = custom.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                if (custom.isAnimated) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.Black.copy(alpha = 0.62f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = if (custom.isVideoSource) "ANIM" else "GIF",
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    StickerTrayTab.ANIMATED_KIDS -> {
                        items(AnimatedKidsStickerPack.ALL, key = { "kid_${it.id}" }) { sticker ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(TellmeThemeColors.softMint.copy(alpha = 0.25f))
                                    .clickable { onSelectSticker(sticker) }
                                    .padding(2.dp)
                                    .testTag("sticker_item_${sticker.id}")
                            ) {
                                CartoonStickerGraphic(stickerId = sticker.id, size = 76.dp)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(TellmeSendGreen.copy(alpha = 0.85f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "GIF",
                                        color = Color.White,
                                        fontSize = 7.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Hapus Stiker?") },
            text = { Text("Stiker \"${target.label}\" akan dihapus dari koleksimu.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDeleteCustomSticker(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text("Hapus", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

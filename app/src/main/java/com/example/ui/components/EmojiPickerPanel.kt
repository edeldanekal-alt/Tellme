package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TellmeThemeColors

private data class EmojiCategory(
    val icon: String,
    val title: String,
    val emojis: List<String>
)

private val TellmeEmojiCategories = listOf(
    EmojiCategory(
        icon = "😀",
        title = "Ekspresi",
        emojis = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
            "🙂", "🙃", "😉", "😊", "😇", "🥰", "😍", "🤩",
            "😘", "😗", "😚", "😋", "😛", "😜", "🤪", "😝",
            "🤑", "🤗", "🤭", "🤫", "🤔", "🤐", "🤨", "😐",
            "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔",
            "😪", "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🤧",
            "🥵", "🥶", "😵", "🤯", "🤠", "🥳", "😎", "🤓",
            "🧐", "😕", "😟", "🙁", "😮", "😯", "😲", "😳",
            "🥺", "😦", "😧", "😨", "😰", "😥", "😢", "😭",
            "😱", "😖", "😣", "😞", "😓", "😩", "😫", "🥱",
            "😤", "😡", "😠", "🤬"
        )
    ),
    EmojiCategory(
        icon = "👍",
        title = "Gestur",
        emojis = listOf(
            "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🤟",
            "🤘", "🤙", "👈", "👉", "👆", "👇", "☝️", "✋",
            "🤚", "🖐️", "🖖", "👋", "🤝", "👏", "🙌", "👐",
            "🤲", "🙏", "✍️", "💅", "💪", "🦾", "👀", "👁️",
            "🫶", "🫰", "🫵", "🫡", "🫂", "👤", "👥"
        )
    ),
    EmojiCategory(
        icon = "❤️",
        title = "Hati & Simbol",
        emojis = listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
            "🤎", "💔", "❤️‍🔥", "💕", "💞", "💓", "💗", "💖",
            "💘", "💝", "✨", "🌟", "⭐", "🔥", "💥", "💫",
            "💯", "✅", "❌", "⭕", "❓", "❗", "💬", "🕊️",
            "🔔", "🔕", "🔒", "🔓", "📌", "📍"
        )
    ),
    EmojiCategory(
        icon = "🍔",
        title = "Makanan & Minuman",
        emojis = listOf(
            "☕", "🍵", "🧋", "🥤", "🧃", "🥛", "🍼", "🍺",
            "🍻", "🥂", "🍷", "🥃", "🍸", "🍹", "🧊", "🫖",
            "🍎", "🍏", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇",
            "🍓", "🫐", "🍈", "🍒", "🍑", "🥭", "🍍", "🥥",
            "🥝", "🍅", "🥑", "🥦", "🌽", "🌶️", "🍔", "🍟",
            "🍕", "🌭", "🥪", "🌮", "🌯", "🥙", "🥚", "🍳",
            "🥞", "🧇", "🍗", "🍖", "🥩", "🍜", "🍝", "🍲",
            "🍛", "🍣", "🍱", "🍤", "🍙", "🍚", "🍘", "🥟",
            "🍢", "🍧", "🍨", "🍦", "🥧", "🍰", "🎂", "🧁",
            "🍮", "🍭", "🍬", "🍫", "🍿", "🍩", "🍪", "🍯"
        )
    ),
    EmojiCategory(
        icon = "🚗",
        title = "Kendaraan & Transportasi",
        emojis = listOf(
            "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑",
            "🚒", "🚐", "🛻", "🚚", "🚛", "🚜", "🛵", "🏍️",
            "🚲", "🛴", "🛹", "🛼", "🛺", "🚔", "🚍", "🚘",
            "🚖", "🚆", "🚇", "🚈", "🚉", "🚊", "🚝", "🚄",
            "🚅", "🚂", "🚃", "🚋", "✈️", "🛫", "🛬", "🛩️",
            "🚁", "🚀", "🛸", "🛰️", "⛵", "🚤", "🛥️", "🛳️",
            "⛴️", "🚢", "⚓", "⛽", "🚦", "🚥", "🛑", "🚧"
        )
    ),
    EmojiCategory(
        icon = "🇮🇩",
        title = "Bendera Negara",
        emojis = listOf(
            "🇮🇩", "🇲🇾", "🇸🇬", "🇹🇭", "🇵🇭", "🇻🇳", "🇧🇳", "🇰🇭",
            "🇱🇦", "🇲🇲", "🇹🇱", "🇯🇵", "🇰🇷", "🇨🇳", "🇹🇼", "🇭🇰",
            "🇮🇳", "🇵🇰", "🇧🇩", "🇱🇰", "🇸🇦", "🇦🇪", "🇶🇦", "🇹🇷",
            "🇺🇸", "🇬🇧", "🇨🇦", "🇦🇺", "🇳🇿", "🇫🇷", "🇩🇪", "🇮🇹",
            "🇪🇸", "🇵🇹", "🇳🇱", "🇧🇪", "🇨🇭", "🇸🇪", "🇳🇴", "🇩🇰",
            "🇷🇺", "🇺🇦", "🇵🇱", "🇬🇷", "🇪🇬", "🇿🇦", "🇳🇬", "🇲🇦",
            "🇧🇷", "🇦🇷", "🇲🇽", "🇨🇴", "🇵🇪", "🇨🇱", "🏳️", "🏴",
            "🏁", "🚩"
        )
    ),
    EmojiCategory(
        icon = "📱",
        title = "Peralatan Elektronik",
        emojis = listOf(
            "📱", "📲", "☎️", "📞", "📟", "📠", "💻", "🖥️",
            "🖨️", "⌨️", "🖱️", "🖲️", "💽", "💾", "💿", "📀",
            "📷", "📸", "📹", "🎥", "📽️", "📺", "📻", "🎙️",
            "🎚️", "🎛️", "🎧", "🔊", "🔉", "🔈", "🔇", "🔋",
            "🪫", "🔌", "💡", "🔦", "🕯️", "📡", "⌚", "⏰",
            "⏱️", "⏲️", "🕹️", "🎮", "🧲", "🔬", "🔭", "🛠️"
        )
    ),
    EmojiCategory(
        icon = "🐶",
        title = "Hewan",
        emojis = listOf(
            "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
            "🐻‍❄️", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸", "🐵",
            "🙈", "🙉", "🙊", "🐔", "🐧", "🐦", "🕊️", "🦅",
            "🦆", "🦉", "🦇", "🐺", "🐗", "🐴", "🦄", "🐝",
            "🐛", "🦋", "🐌", "🐞", "🐜", "🦟", "🐢", "🐍",
            "🦎", "🦖", "🦕", "🐙", "🦑", "🦐", "🦀", "🐡",
            "🐠", "🐟", "🐬", "🐳", "🐋", "🦈", "🐊", "🐘",
            "🦒", "🐪", "🐫", "🦘", "🦬", "🦌", "🐑", "🐐"
        )
    ),
    EmojiCategory(
        icon = "🎉",
        title = "Aktivitas & Alam",
        emojis = listOf(
            "🎉", "🎊", "🎈", "🎁", "🏆", "🥇", "🥈", "🥉",
            "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🏸", "🏓",
            "🎯", "🎲", "🎵", "🎶", "🎤", "🎨", "📚", "📄",
            "📁", "🏠", "🏢", "🕌", "☀️", "🌙", "🌈", "☔"
        )
    )
)

@Composable
fun EmojiPickerPanel(
    onEmojiSelected: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableIntStateOf(0) }
    val currentCategory = TellmeEmojiCategories[selectedCategory.coerceIn(0, TellmeEmojiCategories.lastIndex)]

    Surface(
        color = TellmeThemeColors.glassCard,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(264.dp)
            .testTag("emoji_picker_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = TellmeThemeColors.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TellmeThemeColors.softMint.copy(alpha = 0.55f))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TellmeEmojiCategories.forEachIndexed { index, category ->
                        val isSelected = index == selectedCategory
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) TellmeThemeColors.glassCard else Color.Transparent
                                )
                                .clickable { selectedCategory = index }
                                .testTag("emoji_category_$index")
                        ) {
                            Text(
                                text = category.icon,
                                fontSize = 19.sp
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onBackspace,
                    modifier = Modifier.testTag("emoji_backspace_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = "Hapus karakter",
                        tint = TellmeThemeColors.accentDarkOrMint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = currentCategory.title,
                style = MaterialTheme.typography.labelSmall,
                color = TellmeThemeColors.textSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 44.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(currentCategory.emojis) { emoji ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onEmojiSelected(emoji) }
                    ) {
                        Text(text = emoji, fontSize = 24.sp)
                    }
                }
            }
        }
    }
}

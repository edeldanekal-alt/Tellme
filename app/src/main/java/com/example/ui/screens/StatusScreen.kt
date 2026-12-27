package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.StatusMediaType
import com.example.data.TellmeStatusItem
import com.example.data.TellmeUser
import com.example.data.UserStatusGroup
import com.example.data.formatStatusTimeAgo
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeOfflineGray
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors

@Composable
fun StatusScreen(
    currentUser: TellmeUser,
    myStatuses: List<TellmeStatusItem>,
    friendStatusGroups: List<UserStatusGroup>,
    onOpenMyStatuses: () -> Unit,
    onOpenGroupStatus: (UserStatusGroup) -> Unit,
    onAddStatusClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recentGroups = remember(friendStatusGroups) {
        friendStatusGroups.filter { it.hasUnviewed }.sortedByDescending { it.latestAt }
    }
    val viewedGroups = remember(friendStatusGroups) {
        friendStatusGroups.filterNot { it.hasUnviewed }.sortedByDescending { it.latestAt }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .testTag("status_list"),
            contentPadding = PaddingValues(top = 10.dp, bottom = 92.dp)
        ) {
            // My Status Card
            item(key = "my_status_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            if (myStatuses.isNotEmpty()) onOpenMyStatuses() else onAddStatusClick()
                        }
                        .testTag("my_status_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            val ringModifier = if (myStatuses.isNotEmpty()) {
                                Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .border(
                                        2.5.dp,
                                        Brush.linearGradient(
                                            listOf(TellmeMintOnline, TellmeSendGreen)
                                        ),
                                        CircleShape
                                    )
                                    .padding(3.dp)
                            } else {
                                Modifier.size(56.dp)
                            }
                            Box(
                                modifier = ringModifier,
                                contentAlignment = Alignment.Center
                            ) {
                                TellmeUserAvatar(
                                    photoUrl = currentUser.foto,
                                    displayName = currentUser.nama.ifBlank { currentUser.username },
                                    size = if (myStatuses.isNotEmpty()) 50.dp else 54.dp
                                )
                            }
                            if (myStatuses.isEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = TellmeSendGreen,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .border(2.dp, Color.White, CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Status Saya",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.5.sp
                                ),
                                color = TellmeThemeColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val latestMine = myStatuses.maxByOrNull { it.createdAt }
                            Text(
                                text = if (latestMine != null) {
                                    "${myStatuses.size} status • ${formatStatusTimeAgo(latestMine.createdAt)}"
                                } else {
                                    "Ketuk untuk tambah foto, video, atau MP3"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TellmeThemeColors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            onClick = onAddStatusClick,
                            shape = RoundedCornerShape(14.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(14.dp))
                                .testTag("my_status_add_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Tambah status",
                                    tint = TellmeSendGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Tambah",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.accentDarkOrMint
                                )
                            }
                        }
                    }
                }
            }

            if (recentGroups.isNotEmpty()) {
                item(key = "section_recent") {
                    Text(
                        text = "Pembaruan Terbaru",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = TellmeTealGreen,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
                items(items = recentGroups, key = { "recent_${it.ownerUid}" }) { group ->
                    FriendStatusRow(
                        group = group,
                        unviewed = true,
                        onClick = { onOpenGroupStatus(group) }
                    )
                    HorizontalDivider(
                        color = TellmeThemeColors.divider,
                        modifier = Modifier.padding(start = 82.dp, end = 16.dp)
                    )
                }
            }

            if (viewedGroups.isNotEmpty()) {
                item(key = "section_viewed") {
                    Text(
                        text = "Sudah Dilihat",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = TellmeThemeColors.textSecondary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
                items(items = viewedGroups, key = { "viewed_${it.ownerUid}" }) { group ->
                    FriendStatusRow(
                        group = group,
                        unviewed = false,
                        onClick = { onOpenGroupStatus(group) }
                    )
                    HorizontalDivider(
                        color = TellmeThemeColors.divider,
                        modifier = Modifier.padding(start = 82.dp, end = 16.dp)
                    )
                }
            }

            if (recentGroups.isEmpty() && viewedGroups.isEmpty()) {
                item(key = "status_empty_friends") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Belum ada update status teman",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Update foto, video, atau musik MP3 dari kamu dan teman akan tampil di sini selama 24 jam.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onAddStatusClick,
            containerColor = TellmeSendGreen,
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(18.dp)
                .testTag("status_fab_add")
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = "Buat status baru"
            )
        }
    }
}

@Composable
private fun FriendStatusRow(
    group: UserStatusGroup,
    unviewed: Boolean,
    onClick: () -> Unit
) {
    val latest = group.statuses.maxByOrNull { it.createdAt }
    val hasMusic = group.statuses.any { it.hasMusic }
    val hasVideo = latest?.mediaType == StatusMediaType.VIDEO

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("friend_status_row_${group.ownerUid}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .border(
                    width = 2.5.dp,
                    brush = if (unviewed) {
                        Brush.linearGradient(listOf(TellmeMintOnline, TellmeSendGreen))
                    } else {
                        Brush.linearGradient(listOf(TellmeOfflineGray.copy(alpha = 0.65f), TellmeOfflineGray.copy(alpha = 0.45f)))
                    },
                    shape = CircleShape
                )
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            TellmeUserAvatar(
                photoUrl = group.ownerFoto,
                displayName = group.ownerName,
                size = 48.dp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = group.ownerName.ifBlank { "Tellme User" },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (unviewed) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = TellmeThemeColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatStatusTimeAgo(group.latestAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = TellmeThemeColors.textSecondary,
                    maxLines = 1
                )
                if (group.statuses.size > 1) {
                    Text(
                        text = "• ${group.statuses.size} status",
                        style = MaterialTheme.typography.bodySmall,
                        color = TellmeThemeColors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (hasVideo) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = "Status video",
                    tint = TellmeTealGreen,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (hasMusic) {
                Surface(
                    shape = CircleShape,
                    color = TellmeThemeColors.softMint,
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "Ada musik MP3",
                            tint = TellmeSendGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.R
import com.example.data.AttachmentType
import com.example.data.TellmeUser
import com.example.ui.MainTab
import com.example.ui.TellmeUiState
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.EmojiPickerPanel
import com.example.ui.components.TellmeRichInputBar
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.components.VoiceNoteRecorderState
import com.example.ui.components.WhatsAppBubbleItem
import com.example.ui.components.WhatsAppWallpaperCanvas
import com.example.ui.components.copyPinToClipboard
import com.example.ui.components.sharePinIntent
import com.example.ui.theme.TellmeChatWallpaper
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeDivider
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassBorderGreen
import com.example.ui.theme.TellmeGlassCard
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeGlossyActionBrush
import com.example.ui.theme.TellmeGlossyHeaderBrush
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeOfflineGray
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeTextPrimary
import com.example.ui.theme.TellmeTextSecondary
import kotlinx.coroutines.delay
import java.io.File

private val HOME_OFFICE_MIME_TYPES = arrayOf(
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/pdf"
)

@Composable
fun HomeScreen(
    uiState: TellmeUiState,
    onSelectTab: (MainTab) -> Unit,
    onOpenMyProfile: () -> Unit,
    onOpenPrivateChat: (TellmeUser) -> Unit,
    onAddFriendInputChanged: (String) -> Unit,
    onAddFriendClick: () -> Unit,
    onPublicMessageInputChanged: (String) -> Unit,
    onAppendPublicEmoji: (String) -> Unit,
    onBackspacePublicEmoji: () -> Unit,
    onSendPublicClick: () -> Unit,
    onSendPublicMediaAttachment: (Uri, AttachmentType) -> Unit,
    onSendPublicVoiceNote: (File, Int) -> Unit,
    onDismissPublicError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentUser = uiState.currentUser ?: return

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .imePadding()
    ) {
        // Sticky Glossy Dark Green Header
        Surface(
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(TellmeGlossyHeaderBrush)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .size(38.dp)
                            .border(1.dp, TellmeGlassHighlight, CircleShape),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_dove_logo),
                                contentDescription = stringResource(id = R.string.chat_dove_cd),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(id = R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (currentUser.stealthMode) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFCD34D),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(id = R.string.status_stealth_self),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = Color(0xFFFDE68A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (uiState.isOnline) TellmeMintOnline else Color(0xFFFBBF24)
                                        )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        id = if (uiState.isOnline) {
                                            R.string.status_online
                                        } else {
                                            R.string.status_connecting
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenMyProfile,
                        modifier = Modifier.testTag("top_profile_button")
                    ) {
                        TellmeUserAvatar(
                            photoUrl = currentUser.foto,
                            displayName = currentUser.nama.ifBlank { currentUser.username },
                            size = 34.dp,
                            containerColor = TellmeSoftMintBg,
                            textColor = TellmeDarkGreen
                        )
                    }
                }

                // Tabs: Chat | Chat Umum | Teman
                val selectedIndex = uiState.selectedTab.ordinal
                TabRow(
                    selectedTabIndex = selectedIndex,
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    indicator = { tabPositions ->
                        if (selectedIndex < tabPositions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                height = 3.dp,
                                color = Color.White
                            )
                        }
                    },
                    divider = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(TellmeGlassHighlight)
                        )
                    }
                ) {
                    Tab(
                        selected = uiState.selectedTab == MainTab.CHATS,
                        onClick = { onSelectTab(MainTab.CHATS) },
                        modifier = Modifier.testTag("tab_chats"),
                        text = {
                            Text(
                                text = stringResource(id = R.string.tab_chats),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = if (uiState.selectedTab == MainTab.CHATS) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    }
                                ),
                                color = Color.White.copy(
                                    alpha = if (uiState.selectedTab == MainTab.CHATS) 1f else 0.75f
                                )
                            )
                        }
                    )
                    Tab(
                        selected = uiState.selectedTab == MainTab.PUBLIC_CHAT,
                        onClick = { onSelectTab(MainTab.PUBLIC_CHAT) },
                        modifier = Modifier.testTag("tab_public_chat"),
                        text = {
                            Text(
                                text = stringResource(id = R.string.tab_public_chat),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = if (uiState.selectedTab == MainTab.PUBLIC_CHAT) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    }
                                ),
                                color = Color.White.copy(
                                    alpha = if (uiState.selectedTab == MainTab.PUBLIC_CHAT) 1f else 0.75f
                                )
                            )
                        }
                    )
                    Tab(
                        selected = uiState.selectedTab == MainTab.FRIENDS,
                        onClick = { onSelectTab(MainTab.FRIENDS) },
                        modifier = Modifier.testTag("tab_friends"),
                        text = {
                            Text(
                                text = stringResource(id = R.string.tab_friends),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = if (uiState.selectedTab == MainTab.FRIENDS) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Medium
                                    }
                                ),
                                color = Color.White.copy(
                                    alpha = if (uiState.selectedTab == MainTab.FRIENDS) 1f else 0.75f
                                )
                            )
                        }
                    )
                }
            }
        }

        // Tab Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (uiState.selectedTab) {
                MainTab.CHATS -> ChatsTabContent(
                    friends = uiState.friends,
                    isLoadingFriends = uiState.isLoadingFriends,
                    onOpenPublicChat = { onSelectTab(MainTab.PUBLIC_CHAT) },
                    onOpenFriendsTab = { onSelectTab(MainTab.FRIENDS) },
                    onFriendClick = onOpenPrivateChat
                )

                MainTab.PUBLIC_CHAT -> PublicChatTabContent(
                    currentUsername = currentUser.username,
                    uiState = uiState,
                    onMessageInputChanged = onPublicMessageInputChanged,
                    onAppendEmoji = onAppendPublicEmoji,
                    onBackspaceEmoji = onBackspacePublicEmoji,
                    onSendClick = onSendPublicClick,
                    onSendMediaAttachment = onSendPublicMediaAttachment,
                    onSendVoiceNote = onSendPublicVoiceNote,
                    onDismissError = onDismissPublicError
                )

                MainTab.FRIENDS -> FriendsTabContent(
                    currentUser = currentUser,
                    friends = uiState.friends,
                    addFriendInput = uiState.addFriendInput,
                    isAddingFriend = uiState.isAddingFriend,
                    addFriendFeedback = uiState.addFriendFeedback,
                    addFriendIsError = uiState.addFriendIsError,
                    onInputChanged = onAddFriendInputChanged,
                    onAddFriendClick = onAddFriendClick,
                    onFriendClick = onOpenPrivateChat
                )
            }
        }
    }
}

@Composable
private fun ChatsTabContent(
    friends: List<TellmeUser>,
    isLoadingFriends: Boolean,
    onOpenPublicChat: () -> Unit,
    onOpenFriendsTab: () -> Unit,
    onFriendClick: (TellmeUser) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TellmeChatWallpaper.copy(alpha = 0.45f), Color.White)
                )
            )
            .navigationBarsPadding()
            .testTag("chats_list"),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item(key = "pinned_public_chat") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = TellmeGlassCard,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenPublicChat)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(TellmeGlossyActionBrush)
                            .border(1.dp, TellmeGlassHighlight, CircleShape)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_dove_logo),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(id = R.string.public_room_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeTextPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TellmeSoftMintBg
                            ) {
                                Text(
                                    text = "Grup Umum",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TellmeDarkGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(id = R.string.public_room_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item(key = "friends_header") {
            Text(
                text = stringResource(id = R.string.friends_section_title),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = TellmeTealGreen,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }

        when {
            isLoadingFriends && friends.isEmpty() -> {
                item(key = "friends_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = TellmeDarkGreen)
                    }
                }
            }

            friends.isEmpty() -> {
                item(key = "friends_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeSoftMintBg,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = TellmeDarkGreen,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(id = R.string.friends_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = R.string.friends_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onOpenFriendsTab,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TellmeSendGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Tambah Teman",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            else -> {
                items(items = friends, key = { it.uid }) { friend ->
                    FriendChatListRow(
                        friend = friend,
                        onClick = { onFriendClick(friend) }
                    )
                    HorizontalDivider(
                        color = TellmeDivider,
                        modifier = Modifier.padding(start = 80.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendChatListRow(
    friend: TellmeUser,
    onClick: () -> Unit
) {
    val friendOnline = friend.isVisibleOnline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("friend_row_${friend.username}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            TellmeUserAvatar(
                photoUrl = friend.foto,
                displayName = friend.username.ifBlank { friend.nama },
                size = 50.dp
            )
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(if (friendOnline) TellmeMintOnline else TellmeOfflineGray)
                    .border(2.dp, Color.White, CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = friend.username,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = TellmeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${friend.nama.ifBlank { friend.username }} • ${if (friendOnline) "Online" else "Offline"}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (friendOnline) TellmeTealGreen else TellmeTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.Chat,
            contentDescription = null,
            tint = TellmeTealGreen,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PublicChatTabContent(
    currentUsername: String,
    uiState: TellmeUiState,
    onMessageInputChanged: (String) -> Unit,
    onAppendEmoji: (String) -> Unit,
    onBackspaceEmoji: () -> Unit,
    onSendClick: () -> Unit,
    onSendMediaAttachment: (Uri, AttachmentType) -> Unit,
    onSendVoiceNote: (File, Int) -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val lastId = uiState.publicMessages.lastOrNull()?.id
    val count = uiState.publicMessages.size

    var isEmojiOpen by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    val recorder = remember { VoiceNoteRecorderState(context) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSendMediaAttachment(uri, AttachmentType.IMAGE) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onSendMediaAttachment(uri, AttachmentType.VIDEO) }

    val officeDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onSendMediaAttachment(uri, AttachmentType.OFFICE) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && recorder.startRecording()) {
            recordingSeconds = 0
            isRecordingVoice = true
        }
    }

    DisposableEffect(Unit) {
        onDispose { recorder.stopAndDiscard() }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            delay(1000L)
            recordingSeconds++
        }
    }

    BackHandler(enabled = isEmojiOpen) {
        isEmojiOpen = false
    }

    LaunchedEffect(count, lastId) {
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TellmeChatWallpaper)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            WhatsAppWallpaperCanvas(modifier = Modifier.fillMaxSize())

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
            ) {
                when {
                    uiState.isInitialPublicLoading && uiState.publicMessages.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = TellmeDarkGreen)
                        }
                    }

                    uiState.publicMessages.isEmpty() -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = TellmeGlassCard,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp)
                                .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(22.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(id = R.string.chat_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TellmeTextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(id = R.string.chat_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TellmeTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("chat_message_list"),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "today_header") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = TellmeGlassCard,
                                        shadowElevation = 1.dp,
                                        modifier = Modifier.border(
                                            1.dp,
                                            TellmeGlassBorderGreen,
                                            RoundedCornerShape(12.dp)
                                        )
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.chat_today_badge),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.4.sp
                                            ),
                                            color = TellmeTextSecondary,
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = 5.dp
                                            )
                                        )
                                    }
                                }
                            }

                            items(
                                items = uiState.publicMessages,
                                key = { it.id }
                            ) { msg ->
                                val isMine = msg.sender.equals(currentUsername, ignoreCase = true)
                                WhatsAppBubbleItem(
                                    messageId = msg.id,
                                    sender = msg.sender,
                                    text = msg.text,
                                    formattedTime = msg.formattedTime,
                                    isMine = isMine,
                                    isPending = msg.isPending,
                                    showSenderName = true,
                                    attachment = msg.attachment
                                )
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.publicChatError != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TellmeErrorRed,
                        shadowElevation = 4.dp,
                        modifier = Modifier.clickable(onClick = onDismissError)
                    ) {
                        Text(
                            text = uiState.publicChatError.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        TellmeRichInputBar(
            value = uiState.publicMessageInput,
            isSending = uiState.isSendingPublic,
            isEmojiOpen = isEmojiOpen,
            isRecordingVoice = isRecordingVoice,
            recordingSeconds = recordingSeconds,
            onValueChange = onMessageInputChanged,
            onToggleEmoji = {
                isEmojiOpen = !isEmojiOpen
                if (isEmojiOpen) keyboardController?.hide()
            },
            onAttachClick = {
                isEmojiOpen = false
                showAttachSheet = true
            },
            onStartVoiceRecord = {
                isEmojiOpen = false
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    if (recorder.startRecording()) {
                        recordingSeconds = 0
                        isRecordingVoice = true
                    }
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onCancelVoiceRecord = {
                recorder.stopAndDiscard()
                isRecordingVoice = false
                recordingSeconds = 0
            },
            onSendVoiceRecord = {
                val result = recorder.stopAndGetFile()
                isRecordingVoice = false
                recordingSeconds = 0
                if (result != null) {
                    onSendVoiceNote(result.first, result.second)
                }
            },
            onSendTextClick = onSendClick
        )

        if (isEmojiOpen) {
            EmojiPickerPanel(
                onEmojiSelected = onAppendEmoji,
                onBackspace = onBackspaceEmoji,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    }

    if (showAttachSheet) {
        AttachmentPickerSheet(
            onDismiss = { showAttachSheet = false },
            onPickImage = {
                imagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickVideo = {
                videoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onPickOfficeDocument = {
                officeDocPicker.launch(HOME_OFFICE_MIME_TYPES)
            }
        )
    }
}

@Composable
private fun FriendsTabContent(
    currentUser: TellmeUser,
    friends: List<TellmeUser>,
    addFriendInput: String,
    isAddingFriend: Boolean,
    addFriendFeedback: String?,
    addFriendIsError: Boolean,
    onInputChanged: (String) -> Unit,
    onAddFriendClick: () -> Unit,
    onFriendClick: (TellmeUser) -> Unit
) {
    val context = LocalContext.current
    var copiedBanner by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TellmeChatWallpaper.copy(alpha = 0.65f), Color.White)
                )
            )
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "my_pin_banner") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                shadowElevation = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(TellmeGlossyHeaderBrush)
                    .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(id = R.string.my_pin_banner_label)} • ${currentUser.username}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = currentUser.pin,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 4.sp
                            ),
                            color = Color.White
                        )
                        if (copiedBanner) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(id = R.string.pin_copied_message),
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeMintOnline
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            copyPinToClipboard(context, currentUser.pin)
                            copiedBanner = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin PIN",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            sharePinIntent(context, currentUser.username, currentUser.pin)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Bagikan PIN",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        item(key = "add_friend_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = TellmeGlassCard,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(id = R.string.add_friend_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeDarkGreen
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = addFriendInput,
                        onValueChange = onInputChanged,
                        placeholder = {
                            Text(stringResource(id = R.string.add_friend_placeholder))
                        },
                        singleLine = true,
                        enabled = !isAddingFriend,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { onAddFriendClick() }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TellmeDarkGreen,
                            cursorColor = TellmeDarkGreen
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_friend_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        onClick = { if (!isAddingFriend) onAddFriendClick() },
                        enabled = !isAddingFriend,
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(TellmeGlossyActionBrush)
                            .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(24.dp))
                            .testTag("add_friend_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            if (isAddingFriend) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Mencari…", color = Color.White)
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(id = R.string.add_friend_button),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    if (!addFriendFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (addFriendIsError) {
                                TellmeErrorRed.copy(alpha = 0.1f)
                            } else {
                                TellmeSoftMintBg
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (addFriendIsError) {
                                        Icons.Rounded.ErrorOutline
                                    } else {
                                        Icons.Rounded.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = if (addFriendIsError) TellmeErrorRed else TellmeSendGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = addFriendFeedback,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (addFriendIsError) TellmeErrorRed else TellmeDarkGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        if (friends.isNotEmpty()) {
            item(key = "friends_list_label") {
                Text(
                    text = "${stringResource(id = R.string.friends_section_title)} (${friends.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeTealGreen,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            items(items = friends, key = { "friend_card_${it.uid}" }) { friend ->
                val friendOnline = friend.isVisibleOnline
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeGlassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onFriendClick(friend) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            TellmeUserAvatar(
                                photoUrl = friend.foto,
                                displayName = friend.username.ifBlank { friend.nama },
                                size = 46.dp
                            )
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (friendOnline) TellmeMintOnline else TellmeOfflineGray
                                    )
                                    .border(2.dp, Color.White, CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = friend.username,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeTextPrimary
                            )
                            Text(
                                text = "${friend.nama} • PIN: ${friend.pin} • ${if (friendOnline) "Online" else "Offline"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (friendOnline) TellmeTealGreen else TellmeTextSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TellmeSoftMintBg
                        ) {
                            Text(
                                text = "Chat",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeDarkGreen,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

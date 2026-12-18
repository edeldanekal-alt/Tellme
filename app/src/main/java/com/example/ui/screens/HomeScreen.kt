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
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.CallLogDirection
import com.example.data.CallLogEntry
import com.example.data.ChatAttachment
import com.example.data.ForwardPayload
import com.example.data.FriendRequest
import com.example.data.TellmeUser
import com.example.data.VoipCallType
import com.example.data.resolveEnglishGreeting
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
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeOfflineGray
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors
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
    onOpenSettings: () -> Unit,
    onOpenPrivateChat: (TellmeUser) -> Unit,
    onInspectFriendProfile: (TellmeUser) -> Unit,
    onAddFriendInputChanged: (String) -> Unit,
    onAddFriendClick: () -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onDeclineFriendRequest: (FriendRequest) -> Unit,
    onBlockFriend: (TellmeUser) -> Unit,
    onBlockSenderByUsername: (String) -> Unit,
    onUnblockUser: (TellmeUser) -> Unit,
    onPublicMessageInputChanged: (String) -> Unit,
    onAppendPublicEmoji: (String) -> Unit,
    onBackspacePublicEmoji: () -> Unit,
    onSendPublicClick: () -> Unit,
    onSendPublicMediaAttachment: (Uri, AttachmentType) -> Unit,
    onSendPublicVoiceNote: (File, Int) -> Unit,
    onSaveAttachment: (String, ChatAttachment) -> Unit,
    onForwardMessage: (ForwardPayload) -> Unit,
    onDeletePublicMessageForMe: (String) -> Unit,
    onDeletePublicMessageForEveryone: (String) -> Unit,
    onDismissPublicError: () -> Unit,
    onStartVoiceCallFromLog: (TellmeUser) -> Unit = {},
    onStartVideoCallFromLog: (TellmeUser) -> Unit = {},
    onDeleteCallLog: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentUser = uiState.currentUser ?: return
    var greetingText by remember { mutableStateOf(resolveEnglishGreeting()) }
    LaunchedEffect(Unit) {
        while (true) {
            greetingText = resolveEnglishGreeting()
            delay(60_000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.surfaceScreenBg)
            .imePadding()
    ) {
        // Sticky Glossy Header
        Surface(
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(TellmeThemeColors.headerBrush)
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
                            .border(1.dp, TellmeThemeColors.glassHighlight, CircleShape),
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = greetingText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = Color.White.copy(alpha = 0.84f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("top_english_greeting")
                            )
                        }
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

                // Tabs: Chat | Chat Umum | Teman + Setting button right next to Teman
                val selectedIndex = uiState.selectedTab.ordinal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabRow(
                        selectedTabIndex = selectedIndex,
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                        indicator = { tabPositions ->
                            if (selectedIndex < tabPositions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                    height = 3.dp,
                                    color = Color.White
                                )
                            }
                        },
                        divider = {}
                    ) {
                        Tab(
                            selected = uiState.selectedTab == MainTab.CHATS,
                            onClick = { onSelectTab(MainTab.CHATS) },
                            modifier = Modifier.testTag("tab_chats"),
                            text = {
                                Text(
                                    text = stringResource(id = R.string.tab_chats),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = if (uiState.selectedTab == MainTab.CHATS) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = Color.White.copy(
                                        alpha = if (uiState.selectedTab == MainTab.CHATS) 1f else 0.75f
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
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
                                        fontSize = 12.5.sp,
                                        fontWeight = if (uiState.selectedTab == MainTab.PUBLIC_CHAT) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = Color.White.copy(
                                        alpha = if (uiState.selectedTab == MainTab.PUBLIC_CHAT) 1f else 0.75f
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        val reqCount = uiState.incomingFriendRequests.size
                        val friendsLabel = if (reqCount > 0) {
                            "${stringResource(id = R.string.tab_friends)} ($reqCount)"
                        } else {
                            stringResource(id = R.string.tab_friends)
                        }
                        Tab(
                            selected = uiState.selectedTab == MainTab.FRIENDS,
                            onClick = { onSelectTab(MainTab.FRIENDS) },
                            modifier = Modifier.testTag("tab_friends"),
                            text = {
                                Text(
                                    text = friendsLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = if (uiState.selectedTab == MainTab.FRIENDS) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = Color.White.copy(
                                        alpha = if (uiState.selectedTab == MainTab.FRIENDS) 1f else 0.75f
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }

                    // Setting option directly next to Teman on frontpage top bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onOpenSettings)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("top_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(id = R.string.settings_title),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(id = R.string.settings_title),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TellmeThemeColors.glassHighlight)
                )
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
                    callLogs = uiState.callLogs,
                    isLoadingFriends = uiState.isLoadingFriends,
                    onOpenPublicChat = { onSelectTab(MainTab.PUBLIC_CHAT) },
                    onOpenFriendsTab = { onSelectTab(MainTab.FRIENDS) },
                    onFriendClick = onOpenPrivateChat,
                    onInspectFriendProfile = onInspectFriendProfile,
                    onStartVoiceCallFromLog = onStartVoiceCallFromLog,
                    onStartVideoCallFromLog = onStartVideoCallFromLog,
                    onDeleteCallLog = onDeleteCallLog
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
                    onSaveAttachment = onSaveAttachment,
                    onForwardMessage = onForwardMessage,
                    onDeleteForMe = onDeletePublicMessageForMe,
                    onDeleteForEveryone = onDeletePublicMessageForEveryone,
                    onBlockSenderByUsername = onBlockSenderByUsername,
                    onDismissError = onDismissPublicError
                )

                MainTab.FRIENDS -> FriendsTabContent(
                    currentUser = currentUser,
                    friends = uiState.friends,
                    incomingRequests = uiState.incomingFriendRequests,
                    blockedUsers = uiState.blockedUsers,
                    addFriendInput = uiState.addFriendInput,
                    isAddingFriend = uiState.isAddingFriend,
                    addFriendFeedback = uiState.addFriendFeedback,
                    addFriendIsError = uiState.addFriendIsError,
                    onInputChanged = onAddFriendInputChanged,
                    onAddFriendClick = onAddFriendClick,
                    onAcceptRequest = onAcceptFriendRequest,
                    onDeclineRequest = onDeclineFriendRequest,
                    onBlockFriend = onBlockFriend,
                    onUnblockUser = onUnblockUser,
                    onFriendClick = onOpenPrivateChat,
                    onInspectFriendProfile = onInspectFriendProfile
                )
            }
        }
    }
}

@Composable
private fun ChatsTabContent(
    friends: List<TellmeUser>,
    callLogs: List<CallLogEntry>,
    isLoadingFriends: Boolean,
    onOpenPublicChat: () -> Unit,
    onOpenFriendsTab: () -> Unit,
    onFriendClick: (TellmeUser) -> Unit,
    onInspectFriendProfile: (TellmeUser) -> Unit,
    onStartVoiceCallFromLog: (TellmeUser) -> Unit,
    onStartVideoCallFromLog: (TellmeUser) -> Unit,
    onDeleteCallLog: (String) -> Unit
) {
    val context = LocalContext.current
    var showCallLogs by remember { mutableStateOf(false) }
    val missedCount = remember(callLogs) {
        callLogs.count { it.direction == CallLogDirection.MISSED }
    }
    var pendingLogCall by remember { mutableStateOf<Pair<TellmeUser, VoipCallType>?>(null) }

    val voicePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingLogCall
        pendingLogCall = null
        if (granted && pending != null) {
            onStartVoiceCallFromLog(pending.first)
        }
    }

    val videoPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val pending = pendingLogCall
        pendingLogCall = null
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk && pending != null) {
            onStartVideoCallFromLog(pending.first)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .navigationBarsPadding()
            .testTag("chats_list"),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item(key = "chats_mode_switcher") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { showCallLogs = false },
                    shape = RoundedCornerShape(16.dp),
                    color = if (!showCallLogs) TellmeSendGreen else TellmeThemeColors.glassCard,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(
                            1.dp,
                            if (!showCallLogs) TellmeSendGreen else TellmeThemeColors.borderGreen,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("chats_subtab_conversations")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = null,
                            tint = if (!showCallLogs) Color.White else TellmeThemeColors.accentDarkOrMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(id = R.string.call_logs_tab_chats),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (!showCallLogs) Color.White else TellmeThemeColors.textPrimary
                        )
                    }
                }

                Surface(
                    onClick = { showCallLogs = true },
                    shape = RoundedCornerShape(16.dp),
                    color = if (showCallLogs) TellmeSendGreen else TellmeThemeColors.glassCard,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(
                            1.dp,
                            if (showCallLogs) TellmeSendGreen else TellmeThemeColors.borderGreen,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("chats_subtab_call_logs")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = if (showCallLogs) Color.White else TellmeThemeColors.accentDarkOrMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (missedCount > 0) {
                                "${stringResource(id = R.string.call_logs_tab_history)} ($missedCount)"
                            } else {
                                stringResource(id = R.string.call_logs_tab_history)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (showCallLogs) Color.White else TellmeThemeColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (showCallLogs) {
            if (callLogs.isEmpty()) {
                item(key = "call_logs_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(id = R.string.call_logs_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = R.string.call_logs_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(items = callLogs, key = { "call_log_${it.id}" }) { log ->
                    val peerFriend = friends.firstOrNull { it.uid == log.peerUid } ?: TellmeUser(
                        uid = log.peerUid,
                        username = log.peerName,
                        nama = log.peerName,
                        foto = log.peerFoto
                    )
                    CallLogListRow(
                        entry = log,
                        onVoiceCallback = {
                            if (log.peerUid.isNotBlank()) {
                                val micOk = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (micOk) {
                                    onStartVoiceCallFromLog(peerFriend)
                                } else {
                                    pendingLogCall = peerFriend to VoipCallType.AUDIO
                                    voicePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onVideoCallback = {
                            if (log.peerUid.isNotBlank()) {
                                val micOk = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val camOk = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (micOk && camOk) {
                                    onStartVideoCallFromLog(peerFriend)
                                } else {
                                    pendingLogCall = peerFriend to VoipCallType.VIDEO
                                    videoPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.RECORD_AUDIO,
                                            Manifest.permission.CAMERA
                                        )
                                    )
                                }
                            }
                        },
                        onDelete = { onDeleteCallLog(log.id) }
                    )
                    HorizontalDivider(
                        color = TellmeThemeColors.divider,
                        modifier = Modifier.padding(start = 78.dp)
                    )
                }
            }
            return@LazyColumn
        }

        item(key = "pinned_public_chat") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = TellmeThemeColors.glassCard,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(18.dp))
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
                            .background(TellmeThemeColors.actionBrush)
                            .border(1.dp, TellmeThemeColors.glassHighlight, CircleShape)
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
                                color = TellmeThemeColors.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TellmeThemeColors.softMint
                            ) {
                                Text(
                                    text = "Grup Umum",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(id = R.string.public_room_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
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
                        CircularProgressIndicator(color = TellmeThemeColors.accentDarkOrMint)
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
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(id = R.string.friends_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = R.string.friends_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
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
                        onClick = { onFriendClick(friend) },
                        onAvatarClick = { onInspectFriendProfile(friend) }
                    )
                    HorizontalDivider(
                        color = TellmeThemeColors.divider,
                        modifier = Modifier.padding(start = 80.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CallLogListRow(
    entry: CallLogEntry,
    onVoiceCallback: () -> Unit,
    onVideoCallback: () -> Unit,
    onDelete: () -> Unit
) {
    val isMissed = entry.direction == CallLogDirection.MISSED
    val dirIcon = when (entry.direction) {
        CallLogDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallLogDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallLogDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
    }
    val dirColor = when (entry.direction) {
        CallLogDirection.INCOMING -> TellmeSendGreen
        CallLogDirection.OUTGOING -> TellmeTealGreen
        CallLogDirection.MISSED -> TellmeErrorRed
    }
    val dirLabel = when (entry.direction) {
        CallLogDirection.INCOMING -> "Masuk"
        CallLogDirection.OUTGOING -> "Keluar"
        CallLogDirection.MISSED -> "Tak terjawab (Misscall)"
    }
    val typeLabel = if (entry.callType == VoipCallType.VIDEO) "Video Call" else "Voice Call"
    val durationLabel = if (entry.durationSec > 0) {
        val m = entry.durationSec / 60
        val s = entry.durationSec % 60
        String.format("%02d:%02d", m, s)
    } else {
        null
    }
    val timeText = remember(entry.timestampMillis) {
        if (entry.timestampMillis <= 0L) {
            "--:--"
        } else {
            val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault())
            fmt.format(java.util.Date(entry.timestampMillis))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("call_log_row_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TellmeUserAvatar(
            photoUrl = entry.peerFoto,
            displayName = entry.peerName,
            size = 46.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.peerName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isMissed) TellmeErrorRed else TellmeThemeColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TellmeThemeColors.softMint
                ) {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TellmeThemeColors.accentDarkOrMint,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = dirIcon,
                    contentDescription = dirLabel,
                    tint = dirColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                val detail = buildString {
                    append(dirLabel)
                    if (durationLabel != null) {
                        append(" • ")
                        append(durationLabel)
                    }
                    append(" • ")
                    append(timeText)
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMissed) TellmeErrorRed else TellmeThemeColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onVoiceCallback) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = "Panggil suara",
                tint = TellmeSendGreen,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onVideoCallback) {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = "Video Call",
                tint = TellmeTealGreen,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Hapus log",
                tint = TellmeThemeColors.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun FriendChatListRow(
    friend: TellmeUser,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit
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
        Box(
            contentAlignment = Alignment.BottomEnd,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
                .testTag("friend_avatar_${friend.username}")
        ) {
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
                color = TellmeThemeColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${friend.nama.ifBlank { friend.username }} • ${if (friendOnline) "Online" else "Offline"}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (friendOnline) TellmeTealGreen else TellmeThemeColors.textSecondary,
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
    onSaveAttachment: (String, ChatAttachment) -> Unit,
    onForwardMessage: (ForwardPayload) -> Unit,
    onDeleteForMe: (String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onBlockSenderByUsername: (String) -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    val blockedUsernames = remember(uiState.blockedUsers) {
        uiState.blockedUsers.map { it.username.lowercase() }.toSet()
    }
    val visibleMessages = remember(uiState.publicMessages, blockedUsernames, uiState.hiddenMessageIds) {
        uiState.publicMessages.filter { msg ->
            msg.sender.lowercase() !in blockedUsernames && msg.id !in uiState.hiddenMessageIds
        }
    }

    val lastId = visibleMessages.lastOrNull()?.id
    val count = visibleMessages.size

    var isEmojiOpen by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var blockSenderPendingConfirm by remember { mutableStateOf<String?>(null) }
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
            .background(TellmeThemeColors.canvasBg)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            WhatsAppWallpaperCanvas(
                chatBackground = uiState.chatBackground,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
            ) {
                when {
                    uiState.isInitialPublicLoading && visibleMessages.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = TellmeThemeColors.accentDarkOrMint)
                        }
                    }

                    visibleMessages.isEmpty() -> {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = TellmeThemeColors.glassCard,
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp)
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(id = R.string.chat_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TellmeThemeColors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(id = R.string.chat_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TellmeThemeColors.textSecondary,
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
                                        color = TellmeThemeColors.glassCard,
                                        shadowElevation = 1.dp,
                                        modifier = Modifier.border(
                                            1.dp,
                                            TellmeThemeColors.borderGreen,
                                            RoundedCornerShape(12.dp)
                                        )
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.chat_today_badge),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.4.sp
                                            ),
                                            color = TellmeThemeColors.textSecondary,
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = 5.dp
                                            )
                                        )
                                    }
                                }
                            }

                            items(
                                items = visibleMessages,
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
                                    attachment = msg.attachment,
                                    deliveryState = msg.deliveryState,
                                    canDeleteForEveryone = isMine,
                                    onSaveAttachment = onSaveAttachment,
                                    onForwardMessage = onForwardMessage,
                                    onDeleteForMe = onDeleteForMe,
                                    onDeleteForEveryone = onDeleteForEveryone,
                                    onBlockSender = { targetName ->
                                        blockSenderPendingConfirm = targetName
                                    }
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

    val pendingBlockName = blockSenderPendingConfirm
    if (pendingBlockName != null) {
        AlertDialog(
            onDismissRequest = { blockSenderPendingConfirm = null },
            title = { Text("Blokir $pendingBlockName?") },
            text = {
                Text("Pengguna ini akan diblokir sehingga pesan dan panggilannya tidak lagi muncul di aplikasi Anda.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        blockSenderPendingConfirm = null
                        onBlockSenderByUsername(pendingBlockName)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text(stringResource(id = R.string.block_user_action), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { blockSenderPendingConfirm = null }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }
}

@Composable
private fun FriendsTabContent(
    currentUser: TellmeUser,
    friends: List<TellmeUser>,
    incomingRequests: List<FriendRequest>,
    blockedUsers: List<TellmeUser>,
    addFriendInput: String,
    isAddingFriend: Boolean,
    addFriendFeedback: String?,
    addFriendIsError: Boolean,
    onInputChanged: (String) -> Unit,
    onAddFriendClick: () -> Unit,
    onAcceptRequest: (FriendRequest) -> Unit,
    onDeclineRequest: (FriendRequest) -> Unit,
    onBlockFriend: (TellmeUser) -> Unit,
    onUnblockUser: (TellmeUser) -> Unit,
    onFriendClick: (TellmeUser) -> Unit,
    onInspectFriendProfile: (TellmeUser) -> Unit
) {
    val context = LocalContext.current
    var copiedBanner by remember { mutableStateOf(false) }
    var friendPendingBlock by remember { mutableStateOf<TellmeUser?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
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
                    .background(TellmeThemeColors.headerBrush)
                    .border(1.dp, TellmeThemeColors.glassHighlight, RoundedCornerShape(22.dp))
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
                color = TellmeThemeColors.glassCard,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(id = R.string.add_friend_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeThemeColors.accentDarkOrMint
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
                            focusedBorderColor = TellmeThemeColors.accentDarkOrMint,
                            cursorColor = TellmeThemeColors.accentDarkOrMint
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
                            .background(TellmeThemeColors.actionBrush)
                            .border(1.dp, TellmeThemeColors.glassHighlight, RoundedCornerShape(24.dp))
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
                                    Text("Mengirim Permintaan…", color = Color.White)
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
                                TellmeThemeColors.softMint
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
                                    color = if (addFriendIsError) {
                                        TellmeErrorRed
                                    } else {
                                        TellmeThemeColors.accentDarkOrMint
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Incoming Friend Requests requiring Recipient Approval
        if (incomingRequests.isNotEmpty()) {
            item(key = "friend_requests_label") {
                Text(
                    text = "${stringResource(id = R.string.friend_requests_title)} (${incomingRequests.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeSendGreen,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            items(items = incomingRequests, key = { "req_${it.fromUid}" }) { req ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .testTag("friend_request_card_${req.fromUsername}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TellmeUserAvatar(
                                photoUrl = req.fromFoto,
                                displayName = req.fromUsername.ifBlank { req.fromNama },
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = req.fromUsername,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = "${req.fromNama} • PIN: ${req.fromPin}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onDeclineRequest(req) },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("decline_req_${req.fromUsername}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = TellmeErrorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(id = R.string.friend_request_decline),
                                    color = TellmeErrorRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = { onAcceptRequest(req) },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TellmeSendGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("accept_req_${req.fromUsername}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(id = R.string.friend_request_accept),
                                    fontWeight = FontWeight.Bold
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
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onFriendClick(friend) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.BottomEnd,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onInspectFriendProfile(friend) }
                        ) {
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
                                color = TellmeThemeColors.textPrimary
                            )
                            Text(
                                text = "${friend.nama} • PIN: ${friend.pin} • ${if (friendOnline) "Online" else "Offline"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (friendOnline) TellmeTealGreen else TellmeThemeColors.textSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TellmeThemeColors.softMint
                        ) {
                            Text(
                                text = "Chat",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeThemeColors.accentDarkOrMint,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = { friendPendingBlock = friend },
                            modifier = Modifier.testTag("friend_block_${friend.username}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = stringResource(id = R.string.block_user_action),
                                tint = TellmeErrorRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Blocked Users Management
        if (blockedUsers.isNotEmpty()) {
            item(key = "blocked_users_label") {
                Text(
                    text = "${stringResource(id = R.string.blocked_users_title)} (${blockedUsers.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeErrorRed,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }

            items(items = blockedUsers, key = { "blocked_${it.uid}" }) { blocked ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeErrorRed.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = TellmeErrorRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = blocked.username.ifBlank { blocked.nama },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                            Text(
                                text = "Diblokir",
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeErrorRed
                            )
                        }
                        TextButton(
                            onClick = { onUnblockUser(blocked) },
                            modifier = Modifier.testTag("unblock_${blocked.username}")
                        ) {
                            Text(
                                text = stringResource(id = R.string.unblock_user_action),
                                color = TellmeSendGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    val targetToBlock = friendPendingBlock
    if (targetToBlock != null) {
        AlertDialog(
            onDismissRequest = { friendPendingBlock = null },
            title = { Text("Blokir ${targetToBlock.username}?") },
            text = {
                Text("Pengguna ini akan dihapus dari daftar teman dan dipindahkan ke daftar blokir.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        friendPendingBlock = null
                        onBlockFriend(targetToBlock)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text(stringResource(id = R.string.block_user_action), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { friendPendingBlock = null }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }
}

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.R
import com.example.data.AttachmentType
import com.example.data.ChatAttachment
import com.example.data.ChatBackgroundStyle
import com.example.data.CustomStickerItem
import com.example.ui.components.CustomStickerCreatorDialog
import com.example.data.ForwardPayload
import com.example.data.PrivateMessage
import com.example.data.TellmeUser
import com.example.data.formatLastSeenWhatsApp
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.CartoonSticker
import com.example.ui.components.EmojiPickerPanel
import com.example.ui.components.PaperFlakeDisintegrationRow
import com.example.ui.components.StickerPickerTray
import com.example.ui.components.TellmeMediaPlaybackCoordinator
import com.example.ui.components.TellmeRichInputBar
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.components.VideoTrimDialog
import com.example.ui.components.VoiceNoteRecorderState
import com.example.ui.components.WhatsAppBubbleItem
import com.example.ui.components.WhatsAppWallpaperCanvas
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeOfflineGray
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private val OFFICE_MIME_TYPES = arrayOf(
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/pdf"
)

private val AUDIO_MIME_TYPES = arrayOf(
    "audio/*",
    "application/ogg",
    "video/mp4"
)

private val ANY_FILE_MIME_TYPES = arrayOf("*/*")

@Composable
fun PrivateChatScreen(
    myUser: TellmeUser,
    friend: TellmeUser,
    messages: List<PrivateMessage>,
    hiddenMessageIds: Set<String>,
    messageInput: String,
    isSending: Boolean,
    isInitialLoading: Boolean,
    isLoadingOlderMessages: Boolean = false,
    hasMoreOlderMessages: Boolean = false,
    isFriendTyping: Boolean = false,
    isOnline: Boolean = true,
    chatBackground: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,
    errorMessage: String?,
    onBackClick: () -> Unit,
    onMessageInputChanged: (String) -> Unit,
    onAppendEmoji: (String) -> Unit,
    onBackspaceEmoji: () -> Unit,
    onSendClick: () -> Unit,
    onRetryMessage: (String) -> Unit = {},
    onLoadOlderMessages: () -> Unit = {},
    onSendMediaAttachment: (Uri, AttachmentType) -> Unit,
    onSendVoiceNote: (File, Int) -> Unit,
    onSaveAttachment: (String, ChatAttachment) -> Unit,
    onForwardMessage: (ForwardPayload) -> Unit,
    onDeleteForMe: (String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onDeleteMultipleForMe: (Set<String>) -> Unit = {},
    onDeleteMultipleForEveryone: (Set<String>) -> Unit = {},
    onInspectFriendProfile: (TellmeUser) -> Unit,
    onStartVoiceCall: (TellmeUser) -> Unit,
    onStartVideoCall: (TellmeUser) -> Unit,
    onBlockFriend: (TellmeUser) -> Unit,
    onDismissError: () -> Unit,
    unreadCount: Int = 0,
    onScrolledToBottomWithUnread: () -> Unit = {},
    replyingToMessage: PrivateMessage? = null,
    editingMessage: PrivateMessage? = null,
    onStartReply: (PrivateMessage) -> Unit = {},
    onCancelReply: () -> Unit = {},
    onStartEdit: (PrivateMessage) -> Unit = {},
    onCancelEdit: () -> Unit = {},
    onSendSticker: (CartoonSticker) -> Unit = {},
    customStickers: List<CustomStickerItem> = emptyList(),
    onSendCustomSticker: (CustomStickerItem) -> Unit = {},
    onCustomStickerCreated: (CustomStickerItem) -> Unit = {},
    onDeleteCustomSticker: (CustomStickerItem) -> Unit = {},
    onSendTrimmedVideo: (Uri, Long, Long) -> Unit = { uri, _, _ -> onSendMediaAttachment(uri, AttachmentType.VIDEO) },
    onTogglePauseVideoUpload: (String) -> Unit = {},
    onCancelMediaUpload: (String) -> Unit = {},
    onOpenStatusById: (ownerUid: String, statusId: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val visibleMessages = remember(messages, hiddenMessageIds) {
        if (hiddenMessageIds.isEmpty()) messages
        else messages.filterNot { it.id in hiddenMessageIds }
    }
    val lastId = visibleMessages.lastOrNull()?.id
    val count = visibleMessages.size

    var isEmojiOpen by remember { mutableStateOf(false) }
    var showStickerTab by remember { mutableStateOf(false) }
    var pendingTrimVideoUri by remember { mutableStateOf<Uri?>(null) }
    var showCustomStickerCreator by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedMessageIds by remember { mutableStateOf(setOf<String>()) }
    var showMultiDeleteDialog by remember { mutableStateOf(false) }
    var vanishingMessages by remember(friend.uid) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var previousVisibleMeta by remember(friend.uid) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(visibleMessages) {
        val currentMap = visibleMessages.associate { msg ->
            val mine = if (msg.senderUid.isNotBlank()) msg.senderUid == myUser.uid
            else msg.senderName.equals(myUser.username, ignoreCase = true)
            msg.id to mine
        }
        val removed = previousVisibleMeta.filterKeys { it !in currentMap }
        if (removed.isNotEmpty() && previousVisibleMeta.size <= currentMap.size + 40) {
            vanishingMessages = vanishingMessages + removed
        }
        previousVisibleMeta = currentMap
    }
    val recorder = remember { VoiceNoteRecorderState(context) }

    val selectableIds = remember(visibleMessages) {
        visibleMessages.filterNot { it.isPending }.map { it.id }.toSet()
    }
    LaunchedEffect(selectableIds) {
        if (isSelectionMode) {
            selectedMessageIds = selectedMessageIds.intersect(selectableIds)
            if (selectedMessageIds.isEmpty() && selectableIds.isEmpty()) {
                isSelectionMode = false
            }
        }
    }

    var pendingCameraPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraActionIsVideo by remember { mutableStateOf<Boolean?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val resolvedType = com.example.data.MediaAttachmentHelper.resolveGalleryMediaType(context, uri)
            if (resolvedType == AttachmentType.VIDEO) {
                pendingTrimVideoUri = uri
            } else {
                onSendMediaAttachment(uri, resolvedType)
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraPhotoUri
        pendingCameraPhotoUri = null
        if (success && uri != null) {
            onSendMediaAttachment(uri, AttachmentType.IMAGE)
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val uri = pendingCameraVideoUri
        pendingCameraVideoUri = null
        if (success && uri != null) {
            pendingTrimVideoUri = uri
        }
    }

    val launchCameraCapture: (Boolean) -> Unit = { isVideo ->
        val uri = com.example.data.MediaAttachmentHelper.createCameraCaptureUri(context, isVideo)
        if (uri != null) {
            if (isVideo) {
                pendingCameraVideoUri = uri
                captureVideoLauncher.launch(uri)
            } else {
                pendingCameraPhotoUri = uri
                takePictureLauncher.launch(uri)
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val isVideo = pendingCameraActionIsVideo
        pendingCameraActionIsVideo = null
        if (granted && isVideo != null) {
            launchCameraCapture(isVideo)
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onSendMediaAttachment(uri, AttachmentType.AUDIO) }

    val officeDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onSendMediaAttachment(uri, AttachmentType.OFFICE) }

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onSendMediaAttachment(uri, AttachmentType.FILE) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && recorder.startRecording()) {
            recordingSeconds = 0
            isRecordingVoice = true
        }
    }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceCall(friend)
        }
    }

    val videoCallPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            onStartVideoCall(friend)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder.stopAndDiscard()
            TellmeMediaPlaybackCoordinator.pauseAll()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            delay(1000L)
            recordingSeconds++
        }
    }

    BackHandler {
        when {
            isSelectionMode -> {
                isSelectionMode = false
                selectedMessageIds = emptySet()
            }
            isEmojiOpen -> isEmojiOpen = false
            else -> onBackClick()
        }
    }

    LaunchedEffect(count, lastId, isFriendTyping) {
        val totalItems = count + if (isFriendTyping) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.canvasBg)
            .imePadding()
    ) {
        // Glossy Green Glass Header for 1-on-1 Private Chat
        Surface(
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(TellmeThemeColors.headerBrush)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isSelectionMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)
                            .testTag("private_chat_selection_bar"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedMessageIds = emptySet()
                            },
                            modifier = Modifier.testTag("private_chat_cancel_select")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Batal pilih",
                                tint = Color.White
                            )
                        }
                        Text(
                            text = stringResource(id = R.string.selected_count_format, selectedMessageIds.size),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                selectedMessageIds = if (selectedMessageIds.size == selectableIds.size) {
                                    emptySet()
                                } else {
                                    selectableIds
                                }
                            },
                            modifier = Modifier.testTag("private_chat_select_all")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(id = R.string.select_all_action),
                                tint = Color.White
                            )
                        }
                        IconButton(
                            enabled = selectedMessageIds.isNotEmpty(),
                            onClick = { showMultiDeleteDialog = true },
                            modifier = Modifier.testTag("private_chat_delete_selected")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(id = R.string.action_delete),
                                tint = if (selectedMessageIds.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.4f)
                            )
                        }
                    }
                } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("private_chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.chat_back_cd),
                            tint = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onInspectFriendProfile(friend) }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                            .testTag("private_chat_header_profile")
                    ) {
                        TellmeUserAvatar(
                            photoUrl = friend.foto,
                            displayName = friend.username.ifBlank { friend.nama },
                            size = 40.dp,
                            containerColor = TellmeTealGreen,
                            textColor = Color.White
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = friend.username.ifBlank { friend.nama },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isFriendTyping) {
                                    Text(
                                        text = stringResource(id = R.string.typing_status_label),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TellmeMintOnline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("private_chat_typing_status")
                                    )
                                } else {
                                    val friendOnline = isOnline && friend.isVisibleOnline
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    !isOnline -> TellmeErrorRed
                                                    friendOnline -> TellmeMintOnline
                                                    else -> TellmeOfflineGray
                                                }
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            !isOnline -> "${stringResource(id = R.string.no_connection_label)} • Mode Baca"
                                            else -> formatLastSeenWhatsApp(
                                                isOnline = friend.isOnline,
                                                lastSeenMillis = friend.lastSeen,
                                                stealthMode = friend.stealthMode
                                            )
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 13.sp,
                                            fontWeight = if (friendOnline) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (friendOnline) TellmeMintOnline else Color.White.copy(alpha = 0.9f),
                                        maxLines = 2,
                                        softWrap = true
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                onStartVoiceCall(friend)
                            } else {
                                callPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.testTag("private_voip_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = stringResource(id = R.string.voip_call_cd),
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = {
                            val micGranted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val camGranted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (micGranted && camGranted) {
                                onStartVideoCall(friend)
                            } else {
                                videoCallPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.RECORD_AUDIO,
                                        Manifest.permission.CAMERA
                                    )
                                )
                            }
                        },
                        modifier = Modifier.testTag("private_video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = stringResource(id = R.string.voip_video_call_cd),
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = { showBlockDialog = true },
                        modifier = Modifier.testTag("private_block_user_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = stringResource(id = R.string.block_user_action),
                            tint = Color.White
                        )
                    }
                }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TellmeGlassHighlight)
                )
            }
        }

        // Chat Wallpaper & Bubbles
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            WhatsAppWallpaperCanvas(
                chatBackground = chatBackground,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
            ) {
                when {
                    isInitialLoading && visibleMessages.isEmpty() -> {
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
                                Surface(
                                    shape = CircleShape,
                                    color = TellmeThemeColors.softMint,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = TellmeThemeColors.accentDarkOrMint,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Chat Pribadi dengan ${friend.username}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TellmeThemeColors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Percakapan terenkripsi AES-256 dan hanya dapat dilihat Anda berdua.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TellmeThemeColors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        // Load previous 50 messages when scrolling up to the top
                        LaunchedEffect(listState.firstVisibleItemIndex, hasMoreOlderMessages, isLoadingOlderMessages) {
                            if (listState.firstVisibleItemIndex == 0 && hasMoreOlderMessages && !isLoadingOlderMessages) {
                                onLoadOlderMessages()
                            }
                        }

                        // Auto-reset unread badge & lastRead when user reaches the bottom of the chat
                        val isScrolledToBottom by remember {
                            derivedStateOf {
                                val layoutInfo = listState.layoutInfo
                                val total = layoutInfo.totalItemsCount
                                if (total == 0) true
                                else {
                                    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                    lastVisible >= total - 1
                                }
                            }
                        }
                        LaunchedEffect(isScrolledToBottom, unreadCount, lastId) {
                            if (isScrolledToBottom && unreadCount > 0) {
                                onScrolledToBottomWithUnread()
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("private_chat_list"),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isLoadingOlderMessages) {
                                item(key = "loading_older_indicator") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = TellmeThemeColors.accentDarkOrMint
                                        )
                                    }
                                }
                            }
                            items(
                                items = visibleMessages,
                                key = { it.id }
                            ) { msg ->
                                val isMine = if (msg.senderUid.isNotBlank()) {
                                    msg.senderUid == myUser.uid
                                } else {
                                    msg.senderName.equals(myUser.username, ignoreCase = true)
                                }
                                WhatsAppBubbleItem(
                                    messageId = msg.id,
                                    sender = msg.senderName,
                                    text = msg.text,
                                    formattedTime = msg.formattedTime,
                                    isMine = isMine,
                                    isPending = msg.isPending,
                                    isFailed = msg.isFailed,
                                    showSenderName = false,
                                    attachment = msg.attachment,
                                    deliveryState = msg.deliveryState,
                                    canDeleteForEveryone = isMine,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = msg.id in selectedMessageIds,
                                    onRetryClick = if (msg.isFailed) {
                                        { onRetryMessage(msg.id) }
                                    } else {
                                        null
                                    },
                                    onToggleSelect = {
                                        if (!msg.isPending && !msg.isFailed) {
                                            selectedMessageIds = if (msg.id in selectedMessageIds) {
                                                selectedMessageIds - msg.id
                                            } else {
                                                selectedMessageIds + msg.id
                                            }
                                            if (selectedMessageIds.isEmpty()) {
                                                isSelectionMode = false
                                            }
                                        }
                                    },
                                    onEnterSelectionMode = {
                                        if (!msg.isPending) {
                                            isSelectionMode = true
                                            selectedMessageIds = setOf(msg.id)
                                        }
                                    },
                                    onSaveAttachment = onSaveAttachment,
                                    onForwardMessage = onForwardMessage,
                                    onDeleteForMe = { id ->
                                        vanishingMessages = vanishingMessages + (id to isMine)
                                        onDeleteForMe(id)
                                    },
                                    onDeleteForEveryone = { id ->
                                        vanishingMessages = vanishingMessages + (id to isMine)
                                        onDeleteForEveryone(id)
                                    },
                                    replyToMessageId = msg.replyToMessageId,
                                    replyToText = msg.replyToText,
                                    replyToSender = msg.replyToSender,
                                    replyToStatusOwnerUid = msg.replyToStatusOwnerUid,
                                    replyToStatusMediaType = msg.replyToStatusMediaType,
                                    replyToStatusThumbUrl = msg.replyToStatusThumbUrl,
                                    isEdited = msg.isEdited,
                                    onReplyQuoteClick = { targetId ->
                                        if (msg.replyToStatusOwnerUid.isNotBlank()) {
                                            onOpenStatusById(msg.replyToStatusOwnerUid, targetId)
                                        } else {
                                            val idx = visibleMessages.indexOfFirst { it.id == targetId }
                                            if (idx >= 0) {
                                                scope.launch { listState.animateScrollToItem(idx) }
                                            }
                                        }
                                    },
                                    onReplyClick = {
                                        onStartReply(msg)
                                    },
                                    onEditClick = if (isMine && (msg.attachment == null || msg.attachment.type == AttachmentType.NONE)) {
                                        { onStartEdit(msg) }
                                    } else {
                                        null
                                    },
                                    onPauseResumeUploadClick = { msgId ->
                                        onTogglePauseVideoUpload(msgId)
                                    },
                                    onCancelUploadClick = onCancelMediaUpload
                                )
                            }

                            if (vanishingMessages.isNotEmpty()) {
                                items(
                                    items = vanishingMessages.entries.toList(),
                                    key = { "flake_${it.key}" }
                                ) { (msgId, wasMine) ->
                                    PaperFlakeDisintegrationRow(
                                        seedKey = msgId,
                                        isMine = wasMine,
                                        onFinished = {
                                            vanishingMessages = vanishingMessages - msgId
                                        }
                                    )
                                }
                            }

                            if (isFriendTyping) {
                                item(key = "typing_indicator") {
                                    TypingIndicatorBubble(
                                        senderName = friend.username.ifBlank { friend.nama }
                                    )
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = errorMessage != null,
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
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (editingMessage != null || replyingToMessage != null) {
            val isEditMode = editingMessage != null
            val bannerTitle = if (isEditMode) {
                "Edit Pesan"
            } else {
                "Membalas ${replyingToMessage?.senderName.orEmpty().ifBlank { "Pesan" }}"
            }
            val bannerBody = if (isEditMode) {
                editingMessage?.text.orEmpty()
            } else {
                replyingToMessage?.text.orEmpty().ifBlank { "Lampiran" }
            }
            Surface(
                color = TellmeThemeColors.glassCard,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (isEditMode) "edit_preview_banner" else "reply_preview_banner")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isEditMode) TellmeThemeColors.accentDarkOrMint else TellmeSendGreen)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        imageVector = if (isEditMode) Icons.Rounded.Edit else Icons.Rounded.Reply,
                        contentDescription = null,
                        tint = if (isEditMode) TellmeThemeColors.accentDarkOrMint else TellmeSendGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = bannerTitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isEditMode) TellmeThemeColors.accentDarkOrMint else TellmeSendGreen,
                            maxLines = 1
                        )
                        Text(
                            text = bannerBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = TellmeThemeColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { if (isEditMode) onCancelEdit() else onCancelReply() },
                        modifier = Modifier.testTag("cancel_reply_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Batal",
                            tint = TellmeThemeColors.textSecondary
                        )
                    }
                }
            }
        }

        TellmeRichInputBar(
            value = messageInput,
            isSending = isSending,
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TellmeThemeColors.glassCard)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = { showStickerTab = false },
                        shape = RoundedCornerShape(12.dp),
                        color = if (!showStickerTab) TellmeSendGreen else TellmeThemeColors.softMint,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("picker_tab_emoji")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "Emoji",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (!showStickerTab) Color.White else TellmeThemeColors.textPrimary
                            )
                        }
                    }
                    Surface(
                        onClick = { showStickerTab = true },
                        shape = RoundedCornerShape(12.dp),
                        color = if (showStickerTab) TellmeSendGreen else TellmeThemeColors.softMint,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("picker_tab_sticker")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "Stiker (${20 + customStickers.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (showStickerTab) Color.White else TellmeThemeColors.textPrimary
                            )
                        }
                    }
                }
                if (showStickerTab) {
                    StickerPickerTray(
                        onSelectSticker = { sticker ->
                            onSendSticker(sticker)
                        },
                        customStickers = customStickers,
                        onSelectCustomSticker = { custom ->
                            onSendCustomSticker(custom)
                        },
                        onCreateStickerClick = {
                            showCustomStickerCreator = true
                        },
                        onDeleteCustomSticker = onDeleteCustomSticker
                    )
                } else {
                    EmojiPickerPanel(
                        onEmojiSelected = onAppendEmoji,
                        onBackspace = onBackspaceEmoji
                    )
                }
            }
        }
    }

    if (showCustomStickerCreator) {
        CustomStickerCreatorDialog(
            onDismiss = { showCustomStickerCreator = false },
            onStickerCreated = { created ->
                showCustomStickerCreator = false
                onCustomStickerCreated(created)
            }
        )
    }

    val trimUri = pendingTrimVideoUri
    if (trimUri != null) {
        VideoTrimDialog(
            videoUri = trimUri,
            onDismiss = { pendingTrimVideoUri = null },
            onConfirmTrim = { startMs, endMs ->
                pendingTrimVideoUri = null
                onSendTrimmedVideo(trimUri, startMs, endMs)
            }
        )
    }

    if (showAttachSheet) {
        AttachmentPickerSheet(
            onDismiss = { showAttachSheet = false },
            onPickGallery = {
                galleryPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onCapturePhoto = {
                val camOk = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (camOk) {
                    launchCameraCapture(false)
                } else {
                    pendingCameraActionIsVideo = false
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onCaptureVideo = {
                val camOk = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (camOk) {
                    launchCameraCapture(true)
                } else {
                    pendingCameraActionIsVideo = true
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onPickAudio = {
                audioPicker.launch(AUDIO_MIME_TYPES)
            },
            onPickOfficeDocument = {
                officeDocPicker.launch(OFFICE_MIME_TYPES)
            },
            onPickAnyFile = {
                anyFilePicker.launch(ANY_FILE_MIME_TYPES)
            }
        )
    }

    if (showMultiDeleteDialog && selectedMessageIds.isNotEmpty()) {
        val selectedMineCount = visibleMessages.count { msg ->
            msg.id in selectedMessageIds && (
                msg.senderUid == myUser.uid ||
                    (msg.senderUid.isBlank() && msg.senderName.equals(myUser.username, ignoreCase = true))
                )
        }
        val totalSelected = selectedMessageIds.size
        AlertDialog(
            onDismissRequest = { showMultiDeleteDialog = false },
            title = {
                Text(
                    text = stringResource(id = R.string.delete_multiple_title, totalSelected),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (selectedMineCount in 1 until totalSelected) {
                            "Anda memilih $selectedMineCount pesan Anda dan ${totalSelected - selectedMineCount} pesan teman."
                        } else {
                            "Pilih cara menghapus $totalSelected pesan terpilih:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TellmeThemeColors.textSecondary
                    )
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            val ids = selectedMessageIds
                            val vanish = ids.associateWith { id ->
                                val m = visibleMessages.firstOrNull { it.id == id }
                                m != null && (m.senderUid == myUser.uid || (m.senderUid.isBlank() && m.senderName.equals(myUser.username, ignoreCase = true)))
                            }
                            vanishingMessages = vanishingMessages + vanish
                            showMultiDeleteDialog = false
                            isSelectionMode = false
                            selectedMessageIds = emptySet()
                            onDeleteMultipleForMe(ids)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multi_delete_for_me_button")
                    ) {
                        Text(
                            text = "${stringResource(id = R.string.delete_for_me)} ($totalSelected)",
                            fontWeight = FontWeight.SemiBold,
                            color = TellmeThemeColors.textPrimary
                        )
                    }
                    if (selectedMineCount > 0) {
                        Button(
                            onClick = {
                                val ids = selectedMessageIds
                                val vanish = ids.associateWith { id ->
                                    val m = visibleMessages.firstOrNull { it.id == id }
                                    m != null && (m.senderUid == myUser.uid || (m.senderUid.isBlank() && m.senderName.equals(myUser.username, ignoreCase = true)))
                                }
                                vanishingMessages = vanishingMessages + vanish
                                showMultiDeleteDialog = false
                                isSelectionMode = false
                                selectedMessageIds = emptySet()
                                onDeleteMultipleForEveryone(ids)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TellmeErrorRed,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("multi_delete_for_everyone_button")
                        ) {
                            Text(
                                text = if (selectedMineCount == totalSelected) {
                                    "${stringResource(id = R.string.delete_for_everyone)} ($selectedMineCount)"
                                } else {
                                    "Hapus $selectedMineCount untuk semua"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMultiDeleteDialog = false }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text("Blokir ${friend.username}?") },
            text = {
                Text(
                    "Pengguna ini akan dihapus dari daftar teman dan tidak dapat mengirim pesan atau menelepon Anda."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockDialog = false
                        onBlockFriend(friend)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text("Blokir", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

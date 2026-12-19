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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.example.data.ForwardPayload
import com.example.data.PrivateMessage
import com.example.data.TellmeGroup
import com.example.data.TellmeUser
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.EmojiPickerPanel
import com.example.ui.components.PaperFlakeDisintegrationRow
import com.example.ui.components.TellmeRichInputBar
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.components.VoiceNoteRecorderState
import com.example.ui.components.WhatsAppBubbleItem
import com.example.ui.components.WhatsAppWallpaperCanvas
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.delay
import java.io.File

private val GROUP_OFFICE_MIME_TYPES = arrayOf(
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/pdf"
)

private val GROUP_AUDIO_MIME_TYPES = arrayOf(
    "audio/*",
    "application/ogg",
    "video/mp4"
)

private val GROUP_ANY_FILE_MIME_TYPES = arrayOf("*/*")

@Composable
fun GroupChatScreen(
    myUser: TellmeUser,
    group: TellmeGroup,
    allFriends: List<TellmeUser>,
    messages: List<PrivateMessage>,
    hiddenMessageIds: Set<String>,
    messageInput: String,
    isSending: Boolean,
    isInitialLoading: Boolean,
    isOnline: Boolean,
    chatBackground: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,
    errorMessage: String?,
    onBackClick: () -> Unit,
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
    onDeleteMultipleForMe: (Set<String>) -> Unit = {},
    onDeleteMultipleForEveryone: (Set<String>) -> Unit = {},
    onInviteFriendsToGroup: (TellmeGroup, List<String>) -> Unit,
    onLeaveGroup: (TellmeGroup) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val visibleMessages = remember(messages, hiddenMessageIds) {
        if (hiddenMessageIds.isEmpty()) messages
        else messages.filterNot { it.id in hiddenMessageIds }
    }
    val lastId = visibleMessages.lastOrNull()?.id
    val count = visibleMessages.size

    var isEmojiOpen by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var showGroupInfoDialog by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedMessageIds by remember { mutableStateOf(setOf<String>()) }
    var showMultiDeleteDialog by remember { mutableStateOf(false) }
    var vanishingMessages by remember(group.groupId) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var previousVisibleMeta by remember(group.groupId) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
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
            onSendMediaAttachment(uri, resolvedType)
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
            onSendMediaAttachment(uri, AttachmentType.VIDEO)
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

    DisposableEffect(Unit) {
        onDispose { recorder.stopAndDiscard() }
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

    LaunchedEffect(count, lastId) {
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    val invitableFriends = remember(allFriends, group) {
        val existingOrPending = (group.memberUids + group.pendingInviteUids).toSet()
        allFriends.filter { it.uid !in existingOrPending }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.canvasBg)
            .imePadding()
    ) {
        // Glossy Header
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
                            .testTag("group_chat_selection_bar"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedMessageIds = emptySet()
                            },
                            modifier = Modifier.testTag("group_chat_cancel_select")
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
                            modifier = Modifier.testTag("group_chat_select_all")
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
                            modifier = Modifier.testTag("group_chat_delete_selected")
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
                        modifier = Modifier.testTag("group_chat_back_button")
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
                            .clickable { showGroupInfoDialog = true }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                            .testTag("group_chat_header_info")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier
                                .size(40.dp)
                                .border(1.dp, TellmeGlassHighlight, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = group.name,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = buildString {
                                append("${group.memberUids.size} anggota")
                                if (!isOnline) {
                                    append(" • ")
                                    append(context.getString(R.string.no_connection_label))
                                }
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { showInviteDialog = true },
                        modifier = Modifier.testTag("group_invite_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = "Undang Teman ke Grup",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = { showGroupInfoDialog = true },
                        modifier = Modifier.testTag("group_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Info Grup",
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
                                    text = group.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Grup terenkripsi AES-256. Hanya teman yang menerima undangan yang dapat masuk.",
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
                                .testTag("group_chat_list"),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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
                                    showSenderName = true,
                                    attachment = msg.attachment,
                                    deliveryState = msg.deliveryState,
                                    canDeleteForEveryone = isMine,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = msg.id in selectedMessageIds,
                                    onToggleSelect = {
                                        if (!msg.isPending) {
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
                                    }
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
                audioPicker.launch(GROUP_AUDIO_MIME_TYPES)
            },
            onPickOfficeDocument = {
                officeDocPicker.launch(GROUP_OFFICE_MIME_TYPES)
            },
            onPickAnyFile = {
                anyFilePicker.launch(GROUP_ANY_FILE_MIME_TYPES)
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
                            "Anda memilih $selectedMineCount pesan Anda dan ${totalSelected - selectedMineCount} pesan anggota lain."
                        } else {
                            "Pilih cara menghapus $totalSelected pesan terpilih:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TellmeThemeColors.textSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            val ids = selectedMessageIds
                            showMultiDeleteDialog = false
                            isSelectionMode = false
                            selectedMessageIds = emptySet()
                            onDeleteMultipleForMe(ids)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("group_multi_delete_for_me_button")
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
                                .heightIn(min = 48.dp)
                                .testTag("group_multi_delete_for_everyone_button")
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

    if (showInviteDialog) {
        InviteFriendsToGroupDialog(
            group = group,
            invitableFriends = invitableFriends,
            onDismiss = { showInviteDialog = false },
            onConfirmInvite = { selectedUids ->
                showInviteDialog = false
                onInviteFriendsToGroup(group, selectedUids)
            }
        )
    }

    if (showGroupInfoDialog) {
        AlertDialog(
            onDismissRequest = { showGroupInfoDialog = false },
            title = {
                Column {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${group.memberUids.size} anggota aktif • ${group.pendingInviteUids.size} menunggu konfirmasi",
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeThemeColors.textSecondary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val memberDisplayList = if (group.memberProfiles.isNotEmpty()) {
                            group.memberProfiles
                        } else {
                            group.memberUids.map { uid ->
                                allFriends.firstOrNull { it.uid == uid }
                                    ?: if (uid == myUser.uid) myUser else TellmeUser(uid = uid, username = "Anggota")
                            }
                        }
                        items(items = memberDisplayList, key = { "grp_mem_${it.uid}" }) { member ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TellmeUserAvatar(
                                    photoUrl = member.foto,
                                    displayName = member.username.ifBlank { member.nama },
                                    size = 36.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val nameLabel = buildString {
                                        append(member.username.ifBlank { member.nama })
                                        if (member.uid == myUser.uid) append(" (Anda)")
                                    }
                                    Text(
                                        text = nameLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TellmeThemeColors.textPrimary
                                    )
                                    if (member.uid == group.creatorUid) {
                                        Text(
                                            text = "Pembuat Grup",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TellmeTealGreen
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = TellmeThemeColors.divider)

                    OutlinedButton(
                        onClick = {
                            showGroupInfoDialog = false
                            showInviteDialog = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = null,
                            tint = TellmeSendGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Undang Teman Lain", color = TellmeSendGreen, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            showGroupInfoDialog = false
                            showLeaveConfirm = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TellmeErrorRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("leave_group_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Keluar dari Grup", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showGroupInfoDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Keluar dari ${group.name}?") },
            text = {
                Text("Anda tidak lagi menerima pesan dari grup ini kecuali diundang dan menerima ulang.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveGroup(group)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text("Keluar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }
}

@Composable
private fun InviteFriendsToGroupDialog(
    group: TellmeGroup,
    invitableFriends: List<TellmeUser>,
    onDismiss: () -> Unit,
    onConfirmInvite: (List<String>) -> Unit
) {
    var selectedUids by remember { mutableStateOf(setOf<String>()) }
    val allSelected = invitableFriends.isNotEmpty() && selectedUids.size == invitableFriends.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Undang Teman ke ${group.name}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            if (invitableFriends.isEmpty()) {
                Text(
                    text = "Semua teman di friendlist Anda sudah bergabung atau sudah diundang ke grup ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TellmeThemeColors.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            selectedUids = if (allSelected) emptySet()
                            else invitableFriends.map { it.uid }.toSet()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = TellmeThemeColors.softMint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = allSelected,
                                onCheckedChange = { checked ->
                                    selectedUids = if (checked) invitableFriends.map { it.uid }.toSet() else emptySet()
                                },
                                colors = CheckboxDefaults.colors(checkedColor = TellmeSendGreen)
                            )
                            Text(
                                text = "Pilih Semua Teman (${invitableFriends.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = invitableFriends, key = { it.uid }) { friend ->
                            val isChecked = friend.uid in selectedUids
                            Surface(
                                onClick = {
                                    selectedUids = if (isChecked) selectedUids - friend.uid else selectedUids + friend.uid
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = TellmeThemeColors.glassCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedUids = if (checked) selectedUids + friend.uid else selectedUids - friend.uid
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = TellmeSendGreen)
                                    )
                                    TellmeUserAvatar(
                                        photoUrl = friend.foto,
                                        displayName = friend.username.ifBlank { friend.nama },
                                        size = 34.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = friend.username.ifBlank { friend.nama },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TellmeThemeColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (invitableFriends.isNotEmpty()) {
                Button(
                    onClick = { onConfirmInvite(selectedUids.toList()) },
                    enabled = selectedUids.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen)
                ) {
                    Text("Kirim Undangan (${selectedUids.size})", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.confirm_cancel))
            }
        }
    )
}

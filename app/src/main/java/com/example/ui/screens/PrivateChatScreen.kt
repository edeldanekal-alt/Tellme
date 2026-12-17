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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import com.example.data.PrivateMessage
import com.example.data.TellmeUser
import com.example.ui.components.AttachmentPickerSheet
import com.example.ui.components.EmojiPickerPanel
import com.example.ui.components.TellmeRichInputBar
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.components.VoiceNoteRecorderState
import com.example.ui.components.WhatsAppBubbleItem
import com.example.ui.components.WhatsAppWallpaperCanvas
import com.example.ui.theme.TellmeChatWallpaper
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassBorderGreen
import com.example.ui.theme.TellmeGlassCard
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeGlossyHeaderBrush
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeOfflineGray
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeTextPrimary
import com.example.ui.theme.TellmeTextSecondary
import kotlinx.coroutines.delay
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

@Composable
fun PrivateChatScreen(
    myUser: TellmeUser,
    friend: TellmeUser,
    messages: List<PrivateMessage>,
    messageInput: String,
    isSending: Boolean,
    isInitialLoading: Boolean,
    errorMessage: String?,
    onBackClick: () -> Unit,
    onMessageInputChanged: (String) -> Unit,
    onAppendEmoji: (String) -> Unit,
    onBackspaceEmoji: () -> Unit,
    onSendClick: () -> Unit,
    onSendMediaAttachment: (Uri, AttachmentType) -> Unit,
    onSendVoiceNote: (File, Int) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val lastId = messages.lastOrNull()?.id
    val count = messages.size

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

    BackHandler {
        if (isEmojiOpen) {
            isEmojiOpen = false
        } else {
            onBackClick()
        }
    }

    LaunchedEffect(count, lastId) {
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeChatWallpaper)
            .imePadding()
    ) {
        // Glossy Green Glass Header for 1-on-1 Private Chat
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
                        .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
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

                    TellmeUserAvatar(
                        photoUrl = friend.foto,
                        displayName = friend.username.ifBlank { friend.nama },
                        size = 40.dp,
                        containerColor = TellmeTealGreen,
                        textColor = Color.White
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = friend.username.ifBlank { friend.nama },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val friendOnline = friend.isVisibleOnline
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (friendOnline) TellmeMintOnline else TellmeOfflineGray
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (friendOnline) {
                                    "${friend.nama.ifBlank { "Teman" }} • Online"
                                } else {
                                    "${friend.nama.ifBlank { "Teman" }} • Offline"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
            WhatsAppWallpaperCanvas(modifier = Modifier.fillMaxSize())

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
            ) {
                when {
                    isInitialLoading && messages.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = TellmeDarkGreen)
                        }
                    }

                    messages.isEmpty() -> {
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
                                Surface(
                                    shape = CircleShape,
                                    color = TellmeSoftMintBg,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = TellmeDarkGreen,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Chat Pribadi dengan ${friend.username}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TellmeTextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Pesan hanya dapat dilihat oleh Anda berdua.",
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
                                .testTag("private_chat_list"),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "private_badge") {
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = 5.dp
                                            )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = TellmeTealGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = stringResource(id = R.string.private_chat_badge),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 0.4.sp
                                                ),
                                                color = TellmeTextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            items(
                                items = messages,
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
                                    showSenderName = false,
                                    attachment = msg.attachment
                                )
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

        // Rich Input Bar + Emoji Picker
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
                officeDocPicker.launch(OFFICE_MIME_TYPES)
            }
        )
    }
}

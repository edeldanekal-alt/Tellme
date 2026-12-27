package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import coil.size.Size as CoilSize
import com.aistudio.tellme.kqmtxz.R
import com.example.auth.findActivity
import com.example.data.AttachmentType
import com.example.data.ChatAttachment
import com.example.data.ChatBackgroundStyle
import com.example.data.ForwardPayload
import com.example.data.MediaAttachmentHelper
import com.example.data.MessageDeliveryState
import com.example.data.TellmeGroup
import com.example.data.TellmeUser
import com.example.data.formatLastSeenWhatsApp
import com.example.ui.theme.SenderNamePalette
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassBorderLight
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeReadTickBlue
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors
import com.example.ui.theme.TellmeWallpaperGlowBottom
import com.example.ui.theme.TellmeWallpaperGlowTop
import com.example.ui.theme.TellmeWallpaperPattern
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

fun copyPinToClipboard(context: Context, pin: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Tellme PIN", pin))
}

fun sharePinIntent(context: Context, username: String, pin: String) {
    val shareText = "Tambahkan saya di aplikasi Tellme!\nUsername: $username\nKode PIN: $pin"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan PIN Tellme"))
}

@Composable
fun TellmeUserAvatar(
    photoUrl: String?,
    displayName: String,
    size: Dp,
    modifier: Modifier = Modifier,
    containerColor: Color = TellmeSoftMintBg,
    textColor: Color = TellmeDarkGreen
) {
    val context = LocalContext.current
    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    }
    val model = remember(photoUrl) {
        MediaAttachmentHelper.toCoilImageModel(photoUrl)
    }
    val isGifPhoto = remember(photoUrl) {
        MediaAttachmentHelper.isGifPhoto(photoUrl)
    }
    val imageRequest = remember(model, context, isGifPhoto) {
        model?.let {
            ImageRequest.Builder(context)
                .data(it)
                .allowHardware(false)
                .apply {
                    if (isGifPhoto) {
                        repeatCount(-1)
                    } else {
                        size(CoilSize(256, 256))
                    }
                }
                .crossfade(false)
                .build()
        }
    }

    Surface(
        modifier = modifier
            .size(size)
            .border(1.5.dp, TellmeThemeColors.glassHighlight, CircleShape),
        shape = CircleShape,
        color = containerColor
    ) {
        if (imageRequest != null) {
            SubcomposeAsyncImage(
                model = imageRequest,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                loading = {
                    InitialAvatarBox(initial = initial, textColor = textColor, size = size)
                },
                error = {
                    InitialAvatarBox(initial = initial, textColor = textColor, size = size)
                }
            )
        } else {
            InitialAvatarBox(initial = initial, textColor = textColor, size = size)
        }
    }
}

@Composable
private fun InitialAvatarBox(
    initial: String,
    textColor: Color,
    size: Dp
) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold
            ),
            color = textColor
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WhatsAppBubbleItem(
    messageId: String,
    sender: String,
    text: String,
    formattedTime: String,
    isMine: Boolean,
    isPending: Boolean,
    isFailed: Boolean = false,
    showSenderName: Boolean,
    attachment: ChatAttachment? = null,
    deliveryState: MessageDeliveryState = when {
        isFailed -> MessageDeliveryState.FAILED
        isPending -> MessageDeliveryState.PENDING
        else -> MessageDeliveryState.SENT_OFFLINE_SINGLE
    },
    canDeleteForEveryone: Boolean = isMine,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onRetryClick: (() -> Unit)? = null,
    onToggleSelect: (() -> Unit)? = null,
    onEnterSelectionMode: (() -> Unit)? = null,
    onSaveAttachment: ((String, ChatAttachment) -> Unit)? = null,
    onForwardMessage: ((ForwardPayload) -> Unit)? = null,
    onDeleteForMe: ((String) -> Unit)? = null,
    onDeleteForEveryone: ((String) -> Unit)? = null,
    onBlockSender: ((String) -> Unit)? = null,
    replyToMessageId: String = "",
    replyToText: String = "",
    replyToSender: String = "",
    replyToStatusOwnerUid: String = "",
    replyToStatusMediaType: String = "",
    replyToStatusThumbUrl: String = "",
    isEdited: Boolean = false,
    onReplyQuoteClick: ((String) -> Unit)? = null,
    onReplyClick: (() -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onPauseResumeUploadClick: ((String) -> Unit)? = null,
    onCancelUploadClick: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val bubbleScope = rememberCoroutineScope()
    var isOpeningAttachment by remember(messageId) { mutableStateOf(false) }
    var previewImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var previewImageLocalFile by remember { mutableStateOf<File?>(null) }
    var previewImageIsGif by remember { mutableStateOf(false) }
    var showStickerPreview by remember { mutableStateOf(false) }
    var showActionMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val bubbleShape = if (isMine) {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 4.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp
        )
    } else {
        RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 16.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp
        )
    }

    val senderColor = remember(sender) {
        val index = abs(sender.hashCode()) % SenderNamePalette.size
        SenderNamePalette[index]
    }

    val canDeleteAny = onDeleteForMe != null || (canDeleteForEveryone && onDeleteForEveryone != null)
    val canSelectMessage = !isPending && onEnterSelectionMode != null
    val canCopyText = text.isNotBlank()
    val canEditText = isMine && !isPending && !isFailed && onEditClick != null &&
        text.isNotBlank() && (attachment == null || attachment.type == AttachmentType.NONE)
    val hasActions = !isSelectionMode && (canCopyText || canSelectMessage || (
        !isPending && (
            onReplyClick != null ||
                canEditText ||
                (attachment != null && onSaveAttachment != null) ||
                onForwardMessage != null ||
                canDeleteAny ||
                (!isMine && onBlockSender != null && sender.isNotBlank() && sender != "Anonim")
            )
        ))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(TellmeSendGreen.copy(alpha = 0.16f))
                } else {
                    Modifier
                }
            )
            .then(
                if (isSelectionMode && onToggleSelect != null) {
                    Modifier.clickable(onClick = onToggleSelect)
                } else {
                    Modifier
                }
            )
            .padding(vertical = if (isSelectionMode) 2.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        if (isSelectionMode && !isMine) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Terpilih" else "Pilih pesan",
                tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(22.dp)
                    .testTag("msg_select_indicator_$messageId")
            )
        }
        Box(modifier = Modifier.weight(1f, fill = false)) {
            Surface(
                shape = bubbleShape,
                color = Color.Transparent,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .padding(
                        start = if (isMine && !isSelectionMode) 52.dp else 0.dp,
                        end = if (!isMine && !isSelectionMode) 52.dp else 0.dp
                    )
                    .widthIn(min = 96.dp, max = 304.dp)
                    .clip(bubbleShape)
                    .then(
                        if (isMine) {
                            Modifier
                                .background(TellmeThemeColors.mineBubbleBrush, bubbleShape)
                                .border(1.dp, if (isSelected) TellmeSendGreen else TellmeThemeColors.borderGreen, bubbleShape)
                        } else {
                            Modifier
                                .background(TellmeThemeColors.incomingBubble, bubbleShape)
                                .border(1.dp, if (isSelected) TellmeSendGreen else TellmeThemeColors.glassHighlight, bubbleShape)
                        }
                    )
                    .combinedClickable(
                        onClick = {
                            if (isSelectionMode) onToggleSelect?.invoke()
                        },
                        onLongClick = {
                            if (isSelectionMode) {
                                onToggleSelect?.invoke()
                            } else if (hasActions) {
                                showActionMenu = true
                            }
                        }
                    )
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = 11.dp,
                        end = 10.dp,
                        top = 7.dp,
                        bottom = 6.dp
                    )
                ) {
                    if (showSenderName && !isMine) {
                        Text(
                            text = sender,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = senderColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    if (replyToText.isNotBlank() || replyToMessageId.isNotBlank()) {
                        val isStatusReply = replyToStatusOwnerUid.isNotBlank() ||
                            replyToStatusMediaType.isNotBlank() ||
                            replyToSender.contains("• Status")
                        val accentBarColor = if (isStatusReply) Color(0xFF9B8CFF) else TellmeSendGreen
                        val statusIcon = when (replyToStatusMediaType.uppercase()) {
                            "VIDEO" -> Icons.Rounded.Videocam
                            "AUDIO" -> Icons.Rounded.MusicNote
                            "PHOTO" -> Icons.Rounded.Image
                            else -> null
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TellmeThemeColors.softMint.copy(alpha = if (isMine) 0.55f else 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 5.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = replyToMessageId.isNotBlank() && onReplyQuoteClick != null) {
                                    onReplyQuoteClick?.invoke(replyToMessageId)
                                }
                                .testTag("msg_reply_quote_$messageId")
                        ) {
                            if (isStatusReply) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .background(accentBarColor)
                                    )
                                    Column(
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (replyToSender.contains("• Status")) {
                                                replyToSender
                                            } else {
                                                "${replyToSender.ifBlank { "Teman" }} • Status"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = accentBarColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (statusIcon != null) {
                                                Icon(
                                                    imageVector = statusIcon,
                                                    contentDescription = null,
                                                    tint = TellmeThemeColors.textSecondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = replyToText.ifBlank { "Status" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TellmeThemeColors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (replyToStatusThumbUrl.isNotBlank()) {
                                        coil.compose.AsyncImage(
                                            model = replyToStatusThumbUrl,
                                            contentDescription = "Thumbnail status",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                                        )
                                    } else if (replyToStatusMediaType.equals("AUDIO", ignoreCase = true)) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .background(
                                                    Color(0xFF0F4036),
                                                    RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
                                                )
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MusicNote,
                                                contentDescription = "Status MP3",
                                                tint = TellmeMintOnline,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(32.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(accentBarColor)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = replyToSender.ifBlank { "Pesan" },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = accentBarColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = replyToText.ifBlank { "Lampiran" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TellmeThemeColors.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (attachment != null && attachment.type != AttachmentType.NONE) {
                        when (attachment.type) {
                            AttachmentType.IMAGE -> {
                                val isUploadingImage = attachment.uploadProgress in 0..99
                                val bytes = remember(attachment.dataBase64) {
                                    if (attachment.hasRemoteUrl) null
                                    else MediaAttachmentHelper.decodeBase64Bytes(attachment.dataBase64)
                                }
                                if (isUploadingImage && !attachment.hasRemoteUrl && bytes == null) {
                                    val pct = attachment.uploadProgress.coerceIn(0, 99)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFF10202C),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(148.dp)
                                            .testTag("image_uploading_$messageId")
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center,
                                            modifier = Modifier.padding(horizontal = 20.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                progress = { (pct / 100f).coerceIn(0.05f, 1f) },
                                                color = TellmeSendGreen,
                                                strokeWidth = 3.dp,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = "Mengunggah foto $pct%...",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                progress = { pct / 100f },
                                                color = TellmeSendGreen,
                                                trackColor = Color.White.copy(alpha = 0.25f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(5.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                            )
                                            if (onCancelUploadClick != null) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                TextButton(
                                                    onClick = { onCancelUploadClick(messageId) },
                                                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("cancel_upload_$messageId")
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(16.dp),
                                                        color = Color(0xFFD32F2F).copy(alpha = 0.9f)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Close,
                                                                contentDescription = "Batal kirim foto",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Text(
                                                                text = "Batal",
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                                color = Color.White
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                } else if (attachment.hasRemoteUrl || bytes != null) {
                                    val isGif = remember(attachment.mimeType, attachment.fileName, attachment.mediaUrl, bytes) {
                                        attachment.mimeType.equals("image/gif", ignoreCase = true) ||
                                            attachment.fileName.endsWith(".gif", ignoreCase = true) ||
                                            attachment.mediaUrl.substringBefore('?').endsWith(".gif", ignoreCase = true) ||
                                            MediaAttachmentHelper.isGifBytes(bytes)
                                    }
                                    var localImageFile by remember(messageId, attachment.mediaUrl) {
                                        mutableStateOf(
                                            com.example.data.TellmeLocalMediaStore.findLocalFile(
                                                context,
                                                messageId,
                                                attachment
                                            )
                                        )
                                    }
                                    LaunchedEffect(messageId, attachment.mediaUrl, bytes) {
                                        if (localImageFile == null) {
                                            withContext(Dispatchers.IO) {
                                                if (attachment.hasRemoteUrl) {
                                                    com.example.data.TellmeLocalMediaStore.ensureRemoteDownloaded(
                                                        context = context,
                                                        messageId = messageId,
                                                        attachment = attachment
                                                    ).getOrNull()?.let { localImageFile = it }
                                                } else if (bytes != null && bytes.isNotEmpty()) {
                                                    com.example.data.TellmeLocalMediaStore.saveBytesCopy(
                                                        context = context,
                                                        bytes = bytes,
                                                        messageId = messageId,
                                                        attachment = attachment
                                                    )?.let { localImageFile = it }
                                                }
                                            }
                                        }
                                    }
                                    val imageModel: Any = when {
                                        localImageFile != null && localImageFile!!.exists() && localImageFile!!.length() > 0L -> localImageFile!!
                                        attachment.hasRemoteUrl -> attachment.mediaUrl
                                        else -> bytes!!
                                    }
                                    val thumbReq = remember(imageModel, context, isGif) {
                                        ImageRequest.Builder(context)
                                            .data(imageModel)
                                            .apply {
                                                if (isGif) {
                                                    allowHardware(false)
                                                    repeatCount(-1)
                                                } else {
                                                    size(CoilSize(720, 720))
                                                }
                                            }
                                            .crossfade(false)
                                            .build()
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 140.dp, max = 230.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    previewImageIsGif = isGif
                                                    val saved = localImageFile?.takeIf { it.exists() && it.length() > 0L }
                                                    if (saved != null) {
                                                        previewImageLocalFile = saved
                                                        previewImageUrl = null
                                                        previewImageBytes = null
                                                    } else if (attachment.hasRemoteUrl) {
                                                        previewImageLocalFile = null
                                                        previewImageUrl = attachment.mediaUrl
                                                        previewImageBytes = null
                                                    } else {
                                                        previewImageLocalFile = null
                                                        previewImageBytes = bytes
                                                        previewImageUrl = null
                                                    }
                                                },
                                                onLongClick = { if (hasActions) showActionMenu = true }
                                            )
                                    ) {
                                        SubcomposeAsyncImage(
                                            model = thumbReq,
                                            contentDescription = attachment.fileName,
                                            contentScale = if (isGif) ContentScale.Fit else ContentScale.Crop,
                                            loading = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(160.dp)
                                                        .background(Color(0xFF10202C)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    CircularProgressIndicator(
                                                        color = TellmeSendGreen,
                                                        strokeWidth = 2.5.dp,
                                                        modifier = Modifier.size(28.dp)
                                                    )
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 140.dp, max = 230.dp)
                                        )
                                        if (isGif) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.Black.copy(alpha = 0.62f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = "GIF",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 10.sp
                                                    ),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }

                            AttachmentType.VOICE -> {
                                VoiceNoteBubblePlayer(
                                    messageId = messageId,
                                    attachment = attachment
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            AttachmentType.VIDEO -> {
                                VideoBubblePlayer(
                                    messageId = messageId,
                                    attachment = attachment,
                                    onLongClick = { if (hasActions) showActionMenu = true },
                                    onPauseResumeUploadClick = { onPauseResumeUploadClick?.invoke(messageId) },
                                    onCancelUploadClick = onCancelUploadClick?.let { cb -> { cb(messageId) } }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            AttachmentType.AUDIO -> {
                                val openAudio: () -> Unit = {
                                    if (!isOpeningAttachment) {
                                        val cached = com.example.data.TellmeLocalMediaStore.findLocalFile(
                                            context,
                                            messageId,
                                            attachment
                                        )
                                        if (cached != null) {
                                            MediaAttachmentHelper.openLocalFileWithViewer(context, cached, attachment)
                                        } else if (attachment.hasRemoteUrl) {
                                            isOpeningAttachment = true
                                            bubbleScope.launch {
                                                val res = com.example.data.TellmeLocalMediaStore.ensureRemoteDownloaded(
                                                    context = context,
                                                    messageId = messageId,
                                                    attachment = attachment
                                                )
                                                isOpeningAttachment = false
                                                res.getOrNull()?.let { file ->
                                                    MediaAttachmentHelper.openLocalFileWithViewer(context, file, attachment)
                                                }
                                            }
                                        } else {
                                            MediaAttachmentHelper.openAttachmentWithViewer(context, messageId, attachment)
                                        }
                                    }
                                }
                                if (isPending && attachment.uploadProgress in 0..99) {
                                    AttachmentFileCard(
                                        icon = Icons.Rounded.MusicNote,
                                        badgeText = "${attachment.uploadProgress}%",
                                        badgeColor = Color(0xFF0EA5E9),
                                        fileName = attachment.fileName.ifBlank { "Audio" },
                                        sizeBytes = attachment.sizeBytes,
                                        uploadProgress = attachment.uploadProgress,
                                        isLoading = false,
                                        onClick = { onCancelUploadClick?.invoke(messageId) }
                                    )
                                } else {
                                    VoiceNoteBubblePlayer(
                                        messageId = messageId,
                                        attachment = attachment,
                                        label = attachment.fileName.ifBlank { "Audio" },
                                        accentColor = Color(0xFF0EA5E9),
                                        isMusic = true,
                                        onOpenExternal = openAudio
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            AttachmentType.OFFICE -> {
                                val ext = attachment.fileName.substringAfterLast('.', "").uppercase()
                                val badgeColor = when (ext) {
                                    "DOC", "DOCX" -> Color(0xFF2563EB)
                                    "XLS", "XLSX" -> Color(0xFF16A34A)
                                    "PPT", "PPTX" -> Color(0xFFEA580C)
                                    "PDF" -> Color(0xFFDC2626)
                                    else -> TellmeTealGreen
                                }
                                val isUploadingDoc = isPending && attachment.uploadProgress in 0..99
                                AttachmentFileCard(
                                    icon = Icons.Rounded.Description,
                                    badgeText = if (isUploadingDoc) "${attachment.uploadProgress}%" else ext.ifBlank { "DOC" },
                                    badgeColor = badgeColor,
                                    fileName = attachment.fileName.ifBlank { "Dokumen" },
                                    sizeBytes = attachment.sizeBytes,
                                    uploadProgress = if (isUploadingDoc) attachment.uploadProgress else -1,
                                    isLoading = isOpeningAttachment,
                                    onClick = {
                                        if (isUploadingDoc) {
                                            onCancelUploadClick?.invoke(messageId)
                                        } else if (!isOpeningAttachment) {
                                            val cached = com.example.data.TellmeLocalMediaStore.findLocalFile(
                                                context,
                                                messageId,
                                                attachment
                                            )
                                            if (cached != null) {
                                                MediaAttachmentHelper.openLocalFileWithViewer(context, cached, attachment)
                                            } else if (attachment.hasRemoteUrl) {
                                                isOpeningAttachment = true
                                                bubbleScope.launch {
                                                    val res = com.example.data.TellmeLocalMediaStore.ensureRemoteDownloaded(
                                                        context = context,
                                                        messageId = messageId,
                                                        attachment = attachment
                                                    )
                                                    isOpeningAttachment = false
                                                    res.getOrNull()?.let { file ->
                                                        MediaAttachmentHelper.openLocalFileWithViewer(context, file, attachment)
                                                    }
                                                }
                                            } else {
                                                MediaAttachmentHelper.openAttachmentWithViewer(context, messageId, attachment)
                                            }
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            AttachmentType.FILE -> {
                                val ext = attachment.fileName.substringAfterLast('.', "").uppercase()
                                val (fileIcon, badgeColor) = when (ext) {
                                    "APK" -> Icons.Rounded.Android to Color(0xFF16A34A)
                                    "ZIP", "RAR", "7Z", "TAR", "GZ" -> Icons.Rounded.FolderZip to Color(0xFFD97706)
                                    "EXE", "MSI" -> Icons.Rounded.Terminal to Color(0xFF475569)
                                    "PDF" -> Icons.Rounded.Description to Color(0xFFDC2626)
                                    "MP3", "WAV", "OGG", "M4A", "FLAC", "AAC" -> Icons.Rounded.MusicNote to Color(0xFF0EA5E9)
                                    else -> Icons.Rounded.InsertDriveFile to TellmeTealGreen
                                }
                                val isUploadingFile = isPending && attachment.uploadProgress in 0..99
                                AttachmentFileCard(
                                    icon = fileIcon,
                                    badgeText = if (isUploadingFile) "${attachment.uploadProgress}%" else ext.ifBlank { "FILE" },
                                    badgeColor = badgeColor,
                                    fileName = attachment.fileName.ifBlank { "File" },
                                    sizeBytes = attachment.sizeBytes,
                                    uploadProgress = if (isUploadingFile) attachment.uploadProgress else -1,
                                    isLoading = isOpeningAttachment,
                                    onClick = {
                                        if (isUploadingFile) {
                                            onCancelUploadClick?.invoke(messageId)
                                        } else if (!isOpeningAttachment) {
                                            val cached = com.example.data.TellmeLocalMediaStore.findLocalFile(
                                                context,
                                                messageId,
                                                attachment
                                            )
                                            if (cached != null) {
                                                MediaAttachmentHelper.openLocalFileWithViewer(context, cached, attachment)
                                            } else if (attachment.hasRemoteUrl) {
                                                isOpeningAttachment = true
                                                bubbleScope.launch {
                                                    val res = com.example.data.TellmeLocalMediaStore.ensureRemoteDownloaded(
                                                        context = context,
                                                        messageId = messageId,
                                                        attachment = attachment
                                                    )
                                                    isOpeningAttachment = false
                                                    res.getOrNull()?.let { file ->
                                                        MediaAttachmentHelper.openLocalFileWithViewer(context, file, attachment)
                                                    }
                                                }
                                            } else {
                                                MediaAttachmentHelper.openAttachmentWithViewer(context, messageId, attachment)
                                            }
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            AttachmentType.STICKER -> {
                                val isCustomSticker = attachment.hasRemoteUrl
                                var localStickerFile by remember(messageId, attachment.mediaUrl) {
                                    mutableStateOf(
                                        if (isCustomSticker) {
                                            com.example.data.TellmeLocalMediaStore.findLocalFile(
                                                context,
                                                messageId,
                                                attachment
                                            )
                                        } else null
                                    )
                                }
                                LaunchedEffect(isCustomSticker, messageId, attachment.mediaUrl) {
                                    if (isCustomSticker && localStickerFile == null) {
                                        withContext(Dispatchers.IO) {
                                            com.example.data.TellmeLocalMediaStore.ensureRemoteDownloaded(
                                                context = context,
                                                messageId = messageId,
                                                attachment = attachment
                                            ).getOrNull()?.let { localStickerFile = it }
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .combinedClickable(
                                            onClick = {
                                                if (isCustomSticker) {
                                                    showStickerPreview = true
                                                }
                                            },
                                            onLongClick = { if (hasActions) showActionMenu = true }
                                        )
                                        .testTag("sticker_bubble_$messageId")
                                ) {
                                    if (isCustomSticker) {
                                        val stickerModel: Any = localStickerFile
                                            ?.takeIf { it.exists() && it.length() > 0L }
                                            ?: attachment.mediaUrl
                                        coil.compose.AsyncImage(
                                            model = stickerModel,
                                            contentDescription = attachment.fileName.ifBlank { "Stiker" },
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(136.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                        )
                                    } else {
                                        CartoonStickerGraphic(
                                            stickerId = attachment.stickerId.ifBlank { "otw_bro" },
                                            size = 132.dp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }

                            AttachmentType.NONE -> Unit
                        }
                    }

                    val showTextLine = text.isNotBlank() && !(
                        attachment?.type == AttachmentType.VOICE && text.startsWith("🎤")
                        ) && !(
                        attachment?.type == AttachmentType.IMAGE && text == "📷 Gambar"
                        ) && !(
                        attachment?.type == AttachmentType.VIDEO && text == "🎬 Video"
                        ) && !(
                        attachment?.type == AttachmentType.AUDIO && text.startsWith("🎵 ")
                        ) && !(
                        attachment?.type == AttachmentType.OFFICE && text.startsWith("📄 ")
                        ) && !(
                        attachment?.type == AttachmentType.FILE && text.startsWith("📎 ")
                        ) && !(
                        attachment?.type == AttachmentType.STICKER && text.startsWith("😊 ")
                        )

                    if (showTextLine) {
                        SelectionContainer {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp
                                ),
                                color = TellmeThemeColors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasActions) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Opsi pesan",
                                tint = TellmeThemeColors.textSecondary,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(16.dp)
                                    .clickable { showActionMenu = true }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        if (isEdited) {
                            Text(
                                text = "diedit",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = TellmeThemeColors.textSecondary.copy(alpha = 0.85f),
                                modifier = Modifier.testTag("msg_edited_label_$messageId")
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = TellmeThemeColors.textSecondary
                        )
                        if (isMine) {
                            Spacer(modifier = Modifier.width(4.dp))
                            val effectiveState = when {
                                isFailed -> MessageDeliveryState.FAILED
                                isPending -> MessageDeliveryState.PENDING
                                else -> deliveryState
                            }
                            when (effectiveState) {
                                MessageDeliveryState.PENDING -> {
                                    Text(
                                        text = "Mengirim…",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = TellmeThemeColors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = "Mengirim",
                                        tint = TellmeThemeColors.textSecondary,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .testTag("msg_tick_PENDING")
                                    )
                                }
                                MessageDeliveryState.FAILED -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable(enabled = onRetryClick != null) {
                                                onRetryClick?.invoke()
                                            }
                                            .testTag("msg_retry_failed")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = "Gagal - klik untuk kirim ulang",
                                            tint = TellmeErrorRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "Gagal - klik kirim ulang",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = TellmeErrorRed
                                        )
                                    }
                                }
                                MessageDeliveryState.SENT_OFFLINE_SINGLE -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Done,
                                        contentDescription = "Terkirim",
                                        tint = TellmeThemeColors.textSecondary,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .testTag("msg_tick_SENT_OFFLINE_SINGLE")
                                    )
                                }
                                MessageDeliveryState.DELIVERED_DOUBLE_GRAY -> {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = "Terkirim, belum dibaca",
                                        tint = TellmeThemeColors.textSecondary,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .testTag("msg_tick_DELIVERED_DOUBLE_GRAY")
                                    )
                                }
                                MessageDeliveryState.READ_DOUBLE_BLUE -> {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = "Sudah dibaca",
                                        tint = TellmeReadTickBlue,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .testTag("msg_tick_READ_DOUBLE_BLUE")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = showActionMenu,
                onDismissRequest = { showActionMenu = false }
            ) {
                if (!isPending && onReplyClick != null) {
                    DropdownMenuItem(
                        text = { Text("Balas") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Reply,
                                contentDescription = null,
                                tint = TellmeSendGreen
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            onReplyClick()
                        }
                    )
                }
                if (canEditText) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = TellmeThemeColors.accentDarkOrMint
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            onEditClick?.invoke()
                        }
                    )
                }
                if (canCopyText) {
                    DropdownMenuItem(
                        text = { Text(stringResource(id = R.string.action_copy_text)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = TellmeThemeColors.accentDarkOrMint
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Tellme Chat", text))
                            Toast.makeText(
                                context,
                                context.getString(R.string.chat_text_copied),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
                if (!isPending && attachment != null && onSaveAttachment != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(id = R.string.action_save_device)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = TellmeSendGreen
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            onSaveAttachment(messageId, attachment)
                        }
                    )
                }
                if (!isPending && onForwardMessage != null) {
                    DropdownMenuItem(
                        text = { Text(stringResource(id = R.string.action_forward)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Forward,
                                contentDescription = null,
                                tint = TellmeTealGreen
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            onForwardMessage(ForwardPayload(text = text, attachment = attachment))
                        }
                    )
                }
                if (!isPending && !isMine && onBlockSender != null && sender.isNotBlank() && sender != "Anonim") {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${stringResource(id = R.string.block_user_action)} $sender",
                                color = TellmeErrorRed
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = TellmeErrorRed
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            onBlockSender(sender)
                        }
                    )
                }
                if (canSelectMessage) {
                    DropdownMenuItem(
                        text = { Text(stringResource(id = R.string.select_messages_action)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = TellmeSendGreen
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            onEnterSelectionMode?.invoke()
                        }
                    )
                }
                if (canDeleteAny) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(id = R.string.action_delete),
                                color = TellmeErrorRed
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = TellmeErrorRed
                            )
                        },
                        onClick = {
                            showActionMenu = false
                            showDeleteDialog = true
                        }
                    )
                }
            }
        }
        if (isSelectionMode && isMine) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Terpilih" else "Pilih pesan",
                tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(22.dp)
                    .testTag("msg_select_indicator_$messageId")
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = {
                Text(
                    text = stringResource(id = R.string.delete_dialog_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pilih cara menghapus pesan ini:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TellmeThemeColors.textSecondary
                    )
                    if (onDeleteForMe != null) {
                        OutlinedButton(
                            onClick = {
                                showDeleteDialog = false
                                onDeleteForMe(messageId)
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("delete_for_me_button")
                        ) {
                            Text(
                                text = stringResource(id = R.string.delete_for_me),
                                fontWeight = FontWeight.SemiBold,
                                color = TellmeThemeColors.textPrimary
                            )
                        }
                    }
                    if (canDeleteForEveryone && onDeleteForEveryone != null) {
                        Button(
                            onClick = {
                                showDeleteDialog = false
                                onDeleteForEveryone(messageId)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TellmeErrorRed,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("delete_for_everyone_button")
                        ) {
                            Text(
                                text = stringResource(id = R.string.delete_for_everyone),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    if (previewImageLocalFile != null || previewImageBytes != null || !previewImageUrl.isNullOrBlank()) {
        val activePreviewData: Any? = previewImageLocalFile?.takeIf { it.exists() && it.length() > 0L }
            ?: previewImageUrl?.takeIf { it.isNotBlank() }
            ?: previewImageBytes
        Dialog(
            onDismissRequest = {
                previewImageLocalFile = null
                previewImageBytes = null
                previewImageUrl = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable {
                        previewImageLocalFile = null
                        previewImageBytes = null
                        previewImageUrl = null
                    }
            ) {
                val fullPreviewReq = remember(activePreviewData, previewImageIsGif, context) {
                    activePreviewData?.let { raw ->
                        ImageRequest.Builder(context)
                            .data(raw)
                            .apply {
                                if (previewImageIsGif) {
                                    allowHardware(false)
                                    repeatCount(-1)
                                }
                            }
                            .crossfade(false)
                            .build()
                    }
                }
                SubcomposeAsyncImage(
                    model = fullPreviewReq ?: activePreviewData,
                    contentDescription = "Pratinjau gambar",
                    contentScale = ContentScale.Fit,
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = TellmeSendGreen, strokeWidth = 3.dp)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (attachment != null && onSaveAttachment != null) {
                        IconButton(
                            onClick = { onSaveAttachment(messageId, attachment) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(id = R.string.action_save_device),
                                tint = Color.White
                            )
                        }
                    }
                    if (onForwardMessage != null) {
                        IconButton(
                            onClick = {
                                previewImageLocalFile = null
                                previewImageBytes = null
                                previewImageUrl = null
                                onForwardMessage(ForwardPayload(text = text, attachment = attachment))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Forward,
                                contentDescription = stringResource(id = R.string.action_forward),
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(onClick = {
                        previewImageLocalFile = null
                        previewImageBytes = null
                        previewImageUrl = null
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showStickerPreview && attachment != null && attachment.type == AttachmentType.STICKER && attachment.hasRemoteUrl) {
        val stickerScope = rememberCoroutineScope()
        var isSavingSticker by remember { mutableStateOf(false) }
        var isSavedSticker by remember { mutableStateOf(false) }
        LaunchedEffect(attachment.mediaUrl, attachment.stickerId) {
            val savedList = com.example.data.CustomStickerStore.loadAll(context)
            isSavedSticker = savedList.any {
                it.mediaUrl == attachment.mediaUrl ||
                    (attachment.stickerId.isNotBlank() && it.id == attachment.stickerId)
            }
        }
        val stickerLabel = remember(attachment.fileName) {
            attachment.fileName.substringBeforeLast('.').ifBlank { "Stiker Kustom" }
        }
        val stickerIsAnimated = remember(attachment.mimeType, attachment.fileName, attachment.mediaUrl) {
            attachment.mimeType.contains("gif", ignoreCase = true) ||
                attachment.fileName.endsWith(".gif", ignoreCase = true) ||
                attachment.mediaUrl.substringBefore('?').endsWith(".gif", ignoreCase = true)
        }
        val localSavedFile = remember(messageId, attachment.mediaUrl) {
            com.example.data.TellmeLocalMediaStore.findLocalFile(context, messageId, attachment)
        }
        val previewModel: Any = localSavedFile?.takeIf { it.exists() && it.length() > 0L } ?: attachment.mediaUrl
        Dialog(
            onDismissRequest = { showStickerPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = true)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stickerLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val previewReq = remember(previewModel, stickerIsAnimated, context) {
                        ImageRequest.Builder(context)
                            .data(previewModel)
                            .apply {
                                if (stickerIsAnimated) {
                                    allowHardware(false)
                                    repeatCount(-1)
                                }
                            }
                            .crossfade(false)
                            .build()
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(228.dp)
                    ) {
                        coil.compose.AsyncImage(
                            model = previewReq,
                            contentDescription = stickerLabel,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    }
                    Button(
                        onClick = {
                            if (!isSavingSticker) {
                                isSavingSticker = true
                                stickerScope.launch {
                                    val res = com.example.data.CustomStickerStore.saveReceivedSticker(
                                        context = context,
                                        stickerId = attachment.stickerId,
                                        label = stickerLabel,
                                        mediaUrl = attachment.mediaUrl,
                                        isAnimated = stickerIsAnimated
                                    )
                                    isSavingSticker = false
                                    res.onSuccess {
                                        isSavedSticker = true
                                        Toast.makeText(
                                            context,
                                            "Stiker disimpan ke Stiker Saya",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Gagal menyimpan stiker",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        },
                        enabled = !isSavingSticker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_custom_sticker_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TellmeSendGreen,
                            contentColor = Color.White
                        )
                    ) {
                        if (isSavingSticker) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Menyimpan...")
                        } else {
                            Icon(
                                imageVector = if (isSavedSticker) Icons.Rounded.Check else Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isSavedSticker) "Tersimpan di Stiker Saya" else "Simpan ke Stiker Saya")
                        }
                    }
                    TextButton(
                        onClick = { showStickerPreview = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("close_sticker_preview_button")
                    ) {
                        Text("Tutup")
                    }
                }
            }
        }
    }
}

@Composable
fun ForwardMessageDialog(
    friends: List<TellmeUser>,
    groups: List<TellmeGroup> = emptyList(),
    onDismiss: () -> Unit,
    onForwardToGroup: (TellmeGroup) -> Unit = {},
    onForwardToFriend: (TellmeUser) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Teruskan Pesan ke…",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = groups, key = { "fwd_grp_${it.groupId}" }) { group ->
                    Surface(
                        onClick = { onForwardToGroup(group) },
                        shape = RoundedCornerShape(14.dp),
                        color = TellmeThemeColors.softMint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = TellmeSendGreen,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = "Grup • ${group.memberUids.size} anggota",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                    }
                }
                items(items = friends, key = { "fwd_${it.uid}" }) { friend ->
                    Surface(
                        onClick = { onForwardToFriend(friend) },
                        shape = RoundedCornerShape(14.dp),
                        color = TellmeThemeColors.glassCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TellmeUserAvatar(
                                photoUrl = friend.foto,
                                displayName = friend.username.ifBlank { friend.nama },
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = friend.username,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = friend.nama,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun DialogScreenshotGuard() {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        val activityWindow = context.findActivity()?.window

        val prevDialogSecure = dialogWindow?.let {
            (it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } ?: false
        val prevActivitySecure = activityWindow?.let {
            (it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } ?: false

        dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        onDispose {
            if (!prevDialogSecure) {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            if (!prevActivitySecure) {
                activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

@Composable
fun FriendProfilePhotoDialog(
    friend: TellmeUser,
    onDismiss: () -> Unit,
    onBlockUser: (TellmeUser) -> Unit,
    onOpenChat: ((TellmeUser) -> Unit)? = null
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    var showEdgeToEdgePhoto by remember { mutableStateOf(false) }
    val model = remember(friend.foto) {
        MediaAttachmentHelper.toCoilImageModel(friend.foto)
    }
    val isGifPhoto = remember(friend.foto) {
        MediaAttachmentHelper.isGifPhoto(friend.foto)
    }
    val photoRequest = remember(model, context, isGifPhoto) {
        model?.let {
            ImageRequest.Builder(context)
                .data(it)
                .allowHardware(false)
                .apply { if (isGifPhoto) repeatCount(-1) }
                .crossfade(false)
                .build()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogScreenshotGuard()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.88f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = TellmeThemeColors.glassCard,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .clickable(enabled = false) {}
                    .border(1.5.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                    .testTag("friend_photo_modal")
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))

                        // Compact Square Profile Photo (supports static & animated GIF)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF060E1B),
                            modifier = Modifier
                                .size(164.dp)
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = model != null) { showEdgeToEdgePhoto = true }
                        ) {
                            if (photoRequest != null) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    SubcomposeAsyncImage(
                                        model = photoRequest,
                                        contentDescription = friend.username,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.58f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Fullscreen,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "Full",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = friend.username.firstOrNull()?.uppercaseChar()?.toString() ?: "T",
                                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TellmeThemeColors.accentDarkOrMint
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = friend.nama.ifBlank { friend.username },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        val friendOnline = friend.isVisibleOnline
                        Text(
                            text = formatLastSeenWhatsApp(
                                isOnline = friend.isOnline,
                                lastSeenMillis = friend.lastSeen,
                                stealthMode = friend.stealthMode
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (friendOnline) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (friendOnline) TellmeMintOnline else TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            softWrap = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Mutual Screenshot Restriction Notice
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TellmeThemeColors.softMint.copy(alpha = 0.8f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TellmeThemeColors.borderGreen.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .testTag("friend_screenshot_restricted_badge")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(id = R.string.profile_screenshot_restricted),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // WhatsApp-style Status / Info
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                                .testTag("friend_modal_status_card")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)) {
                                Text(
                                    text = stringResource(id = R.string.status_info_title),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TellmeTealGreen
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = friend.statusText.ifBlank { stringResource(id = R.string.status_info_default) },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = TellmeThemeColors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (friend.statusUpdatedAt > 0L && friend.statusText.isNotBlank()) {
                                    val fmt = remember(friend.statusUpdatedAt) {
                                        java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault())
                                            .format(java.util.Date(friend.statusUpdatedAt))
                                    }
                                    Text(
                                        text = "Diperbarui $fmt",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = TellmeThemeColors.textSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // PIN number clearly visible below compact square photo
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(id = R.string.my_profile_label_pin),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = TellmeThemeColors.textSecondary
                                    )
                                    Text(
                                        text = friend.pin.ifBlank { "-" },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 3.sp
                                        ),
                                        color = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.testTag("friend_modal_pin_text")
                                    )
                                    if (copied) {
                                        Text(
                                            text = stringResource(id = R.string.pin_copied_message),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = TellmeSendGreen
                                        )
                                    }
                                }
                                if (friend.pin.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            copyPinToClipboard(context, friend.pin)
                                            copied = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Salin PIN",
                                            tint = TellmeThemeColors.accentDarkOrMint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { confirmBlock = true },
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = TellmeErrorRed
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("friend_modal_block_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = TellmeErrorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Blokir", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            if (onOpenChat != null) {
                                Button(
                                    onClick = {
                                        onDismiss()
                                        onOpenChat(friend)
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TellmeSendGreen,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("Chat", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Close icon overlaid cleanly at top-end so it wastes zero vertical space
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = TellmeThemeColors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showEdgeToEdgePhoto && photoRequest != null) {
        Dialog(
            onDismissRequest = { showEdgeToEdgePhoto = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            DialogScreenshotGuard()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.96f))
                    .clickable { showEdgeToEdgePhoto = false }
            ) {
                SubcomposeAsyncImage(
                    model = photoRequest,
                    contentDescription = friend.username,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { showEdgeToEdgePhoto = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Tutup",
                        tint = Color.White
                    )
                }
            }
        }
    }

    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text("Blokir ${friend.username}?") },
            text = {
                Text(
                    "Pengguna ini akan dihapus dari daftar teman dan tidak dapat mengirim pesan atau menelepon Anda."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBlock = false
                        onDismiss()
                        onBlockUser(friend)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text("Blokir", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBlock = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun OwnProfilePhotoPreviewDialog(
    user: TellmeUser,
    onDismiss: () -> Unit,
    onChangePhotoClick: () -> Unit
) {
    val context = LocalContext.current
    val model = remember(user.foto) {
        MediaAttachmentHelper.toCoilImageModel(user.foto)
    }
    val isGifPhoto = remember(user.foto) {
        MediaAttachmentHelper.isGifPhoto(user.foto)
    }
    val photoRequest = remember(model, context, isGifPhoto) {
        model?.let {
            ImageRequest.Builder(context)
                .data(it)
                .allowHardware(false)
                .apply { if (isGifPhoto) repeatCount(-1) }
                .crossfade(false)
                .build()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(onClick = onDismiss)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.padding(start = 8.dp)) {
                    Text(
                        text = user.nama.ifBlank { user.username },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = stringResource(id = R.string.profile_photo_preview_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Tutup",
                        tint = Color.White
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 76.dp)
            ) {
                if (photoRequest != null) {
                    SubcomposeAsyncImage(
                        model = photoRequest,
                        contentDescription = user.username,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(enabled = false) {}
                            .testTag("own_photo_full_preview")
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = TellmeSoftMintBg,
                        modifier = Modifier.size(160.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = (user.nama.ifBlank { user.username })
                                    .firstOrNull()?.uppercaseChar()?.toString() ?: "T",
                                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                                color = TellmeDarkGreen
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onDismiss()
                    onChangePhotoClick()
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TellmeSendGreen,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .heightIn(min = 48.dp)
                    .testTag("own_photo_preview_change_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.my_profile_change_photo),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun ProfilePhotoEditorDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirmUpload: (cropSquare: Boolean, zoomScale: Float, panXFraction: Float, panYFraction: Float) -> Unit
) {
    val context = LocalContext.current
    val isGif = remember(uri, context) {
        MediaAttachmentHelper.isGifUri(context, uri)
    }
    var cropSquare by remember(uri, isGif) { mutableStateOf(!isGif) }
    var zoomScale by remember(uri) { mutableFloatStateOf(1f) }
    var panXPx by remember(uri) { mutableFloatStateOf(0f) }
    var panYPx by remember(uri) { mutableFloatStateOf(0f) }
    var frameSize by remember { mutableStateOf(IntSize.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.86f))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = TellmeThemeColors.glassCard,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp)
                    .border(1.5.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(26.dp))
                    .testTag("profile_photo_editor_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(id = R.string.profile_photo_editor_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TellmeThemeColors.textPrimary
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup",
                                tint = TellmeThemeColors.textPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode switcher: Crop vs Full Display
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { cropSquare = true },
                            shape = RoundedCornerShape(14.dp),
                            color = if (cropSquare) TellmeSendGreen else TellmeThemeColors.softMint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(
                                    1.dp,
                                    if (cropSquare) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("photo_mode_crop_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Crop,
                                    contentDescription = null,
                                    tint = if (cropSquare) Color.White else TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(id = R.string.profile_photo_mode_crop),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (cropSquare) Color.White else TellmeThemeColors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            onClick = { cropSquare = false },
                            shape = RoundedCornerShape(14.dp),
                            color = if (!cropSquare) TellmeSendGreen else TellmeThemeColors.softMint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(
                                    1.dp,
                                    if (!cropSquare) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("photo_mode_full_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = null,
                                    tint = if (!cropSquare) Color.White else TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(id = R.string.profile_photo_mode_full),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (!cropSquare) Color.White else TellmeThemeColors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val maxPanRadius = remember(frameSize, zoomScale) {
                        val side = minOf(frameSize.width, frameSize.height).toFloat().coerceAtLeast(1f)
                        (side * (zoomScale - 1f) * 0.5f + side * 0.35f)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF060E1B))
                            .border(1.5.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(20.dp))
                            .onSizeChanged { frameSize = it }
                            .then(
                                if (cropSquare) {
                                    Modifier.pointerInput(zoomScale) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val limit = maxPanRadius.coerceAtLeast(1f)
                                            panXPx = (panXPx + dragAmount.x).coerceIn(-limit, limit)
                                            panYPx = (panYPx + dragAmount.y).coerceIn(-limit, limit)
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(uri)
                                .allowHardware(false)
                                .apply { if (isGif) repeatCount(-1) }
                                .crossfade(false)
                                .build(),
                            contentDescription = "Preview Foto Profil",
                            contentScale = if (cropSquare) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (cropSquare) {
                                        scaleX = zoomScale
                                        scaleY = zoomScale
                                        translationX = panXPx
                                        translationY = panYPx
                                    }
                                }
                        )

                        if (cropSquare) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val gridColor = Color.White.copy(alpha = 0.28f)
                                val thirdW = size.width / 3f
                                val thirdH = size.height / 3f
                                drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), 1.dp.toPx())
                                drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), 1.dp.toPx())
                                drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), 1.dp.toPx())
                                drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), 1.dp.toPx())
                            }
                        }
                    }

                    if (cropSquare) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = "Zoom",
                                tint = TellmeThemeColors.accentDarkOrMint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Slider(
                                value = zoomScale,
                                onValueChange = { zoomScale = it },
                                valueRange = 1f..2.6f,
                                colors = SliderDefaults.colors(
                                    thumbColor = TellmeSendGreen,
                                    activeTrackColor = TellmeSendGreen
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.1fx", zoomScale),
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeThemeColors.textSecondary
                            )
                        }
                        Text(
                            text = if (isGif) {
                                "Geser gambar untuk memotong. Mode Crop mengubah GIF menjadi foto statis."
                            } else {
                                "Geser gambar & atur zoom untuk memotong 1:1"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isGif) {
                                "Animasi GIF akan ditampilkan utuh & tetap bergerak"
                            } else {
                                "Seluruh foto akan disimpan utuh tanpa terpotong"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TellmeThemeColors.accentDarkOrMint,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Batal", color = TellmeThemeColors.textPrimary)
                        }
                        Button(
                            onClick = {
                                val normX = if (cropSquare && maxPanRadius > 0f) {
                                    (panXPx / maxPanRadius).coerceIn(-1f, 1f)
                                } else {
                                    0f
                                }
                                val normY = if (cropSquare && maxPanRadius > 0f) {
                                    (panYPx / maxPanRadius).coerceIn(-1f, 1f)
                                } else {
                                    0f
                                }
                                onConfirmUpload(cropSquare, zoomScale, normX, normY)
                            },
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TellmeSendGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("photo_editor_save_button")
                        ) {
                            Text("Simpan Foto", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TypingIndicatorBubble(
    senderName: String,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val dot1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, delayMillis = 0),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val dot2 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, delayMillis = 160),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val dot3 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, delayMillis = 320),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            color = TellmeThemeColors.incomingBubble,
            shadowElevation = 2.dp,
            modifier = Modifier
                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(16.dp))
                .testTag("typing_indicator_bubble")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "$senderName sedang menulis",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = TellmeThemeColors.textSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                listOf(dot1, dot2, dot3).forEachIndexed { idx, alphaVal ->
                    if (idx > 0) Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .alpha(alphaVal)
                            .clip(CircleShape)
                            .background(TellmeThemeColors.accentDarkOrMint)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceNoteBubblePlayer(
    messageId: String,
    attachment: ChatAttachment,
    label: String = "Voice Note",
    accentColor: Color = TellmeSendGreen,
    isMusic: Boolean = false,
    onOpenExternal: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val playerKey = remember(messageId, isMusic) { "audio_${if (isMusic) "music" else "vn"}_$messageId" }
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember { mutableIntStateOf(attachment.durationSec * 1000) }
    val playerHolder = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(playerKey) {
        TellmeMediaPlaybackCoordinator.register(playerKey) {
            runCatching { playerHolder.value?.pause() }
            isPlaying = false
        }
        onDispose {
            TellmeMediaPlaybackCoordinator.unregister(playerKey)
            runCatching {
                playerHolder.value?.stop()
                playerHolder.value?.release()
            }
            playerHolder.value = null
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val mp = playerHolder.value
            if (mp != null && mp.isPlaying && mp.duration > 0) {
                totalDurationMs = mp.duration
                currentPosMs = mp.currentPosition
                progress = (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
            }
            delay(150L)
        }
    }

    val durationText = remember(currentPosMs, totalDurationMs, attachment.sizeBytes, isMusic) {
        val elapsed = formatMmSs(currentPosMs.toLong())
        val totalSec = (totalDurationMs / 1000).coerceAtLeast(0)
        if (totalSec > 0) {
            "$elapsed / ${formatMmSs(totalDurationMs.toLong())}"
        } else if (isMusic) {
            MediaAttachmentHelper.formatFileSize(attachment.sizeBytes).ifBlank { "Audio" }
        } else {
            "0:00 / 0:01"
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = accentColor,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clip(CircleShape)
                .clickable {
                    if (isPlaying) {
                        runCatching { playerHolder.value?.pause() }
                        isPlaying = false
                        TellmeMediaPlaybackCoordinator.release(playerKey)
                    } else {
                        TellmeMediaPlaybackCoordinator.claim(playerKey)
                        val existing = playerHolder.value
                        if (existing != null) {
                            runCatching {
                                existing.start()
                                isPlaying = true
                            }
                        } else {
                            val existingFile = com.example.data.TellmeLocalMediaStore.findLocalFile(
                                context,
                                messageId,
                                attachment
                            ) ?: MediaAttachmentHelper.writeAttachmentToCache(
                                context,
                                messageId,
                                attachment
                            )
                            if (existingFile != null) {
                                runCatching {
                                    val mp = MediaPlayer().apply {
                                        setDataSource(existingFile.absolutePath)
                                        prepare()
                                        totalDurationMs = duration
                                        setOnCompletionListener {
                                            isPlaying = false
                                            currentPosMs = 0
                                            progress = 0f
                                            TellmeMediaPlaybackCoordinator.release(playerKey)
                                        }
                                        start()
                                    }
                                    playerHolder.value = mp
                                    isPlaying = true
                                }
                            } else {
                                TellmeMediaPlaybackCoordinator.release(playerKey)
                                onOpenExternal?.invoke()
                            }
                        }
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isMusic) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isMusic) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isMusic) TellmeThemeColors.textPrimary else TellmeThemeColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Slider(
                value = progress.coerceIn(0f, 1f),
                onValueChange = { fraction ->
                    progress = fraction
                    val dur = totalDurationMs
                    if (dur > 0) {
                        val targetMs = (fraction * dur).toInt()
                        currentPosMs = targetMs
                        runCatching { playerHolder.value?.seekTo(targetMs) }
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = if (isMusic) accentColor else TellmeThemeColors.accentDarkOrMint,
                    activeTrackColor = if (isMusic) accentColor else TellmeThemeColors.accentDarkOrMint,
                    inactiveTrackColor = accentColor.copy(alpha = 0.22f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .testTag("audio_seekbar_$messageId")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val subText = if (isMusic) {
                    attachment.fileName.substringAfterLast('.', "AUDIO").uppercase()
                } else {
                    "Voice Note"
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeThemeColors.textSecondary
                )
                Text(
                    text = durationText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isMusic) accentColor else TellmeThemeColors.accentDarkOrMint
                )
            }
        }

        if (onOpenExternal != null) {
            IconButton(onClick = onOpenExternal) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = "Buka dengan aplikasi lain",
                    tint = TellmeThemeColors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AttachmentFileCard(
    icon: ImageVector,
    badgeText: String,
    badgeColor: Color,
    fileName: String,
    sizeBytes: Long,
    uploadProgress: Int = -1,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = TellmeThemeColors.glassCard.copy(alpha = 0.85f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TellmeThemeColors.borderGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else if (badgeText.length <= 4) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp
                                ),
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeThemeColors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sizeLabel = MediaAttachmentHelper.formatFileSize(sizeBytes)
                    val subLabel = when {
                        uploadProgress in 0..99 -> "Mengunggah $uploadProgress% • Ketuk untuk batal"
                        isLoading -> "Mengunduh file…"
                        sizeLabel.isNotBlank() -> "$sizeLabel • Ketuk untuk buka"
                        else -> "Ketuk untuk buka"
                    }
                    Text(
                        text = subLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeThemeColors.textSecondary
                    )
                }
            }
            if (uploadProgress in 0..99) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (uploadProgress / 100f).coerceIn(0.03f, 1f) },
                    color = TellmeSendGreen,
                    trackColor = TellmeSendGreen.copy(alpha = 0.2f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoBubblePlayer(
    messageId: String,
    attachment: ChatAttachment,
    onLongClick: () -> Unit = {},
    onPauseResumeUploadClick: () -> Unit = {},
    onCancelUploadClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { com.example.data.TellmeRepository() }
    val playerKey = remember(messageId) { "video_$messageId" }
    val isUploading = attachment.uploadProgress in 0..99 || attachment.isUploadPaused
    val canTryChunkDownload = remember(attachment.isChunkedMedia, attachment.chunkRoomId, attachment.chunkMsgId, attachment.dataBase64, attachment.mediaUrl) {
        attachment.isChunkedMedia || (
            attachment.type == AttachmentType.VIDEO &&
                attachment.dataBase64.isBlank() &&
                !attachment.hasRemoteUrl &&
                attachment.chunkRoomId.isNotBlank() &&
                attachment.chunkMsgId.isNotBlank()
            )
    }
    val canDownloadRemote = attachment.hasRemoteUrl || canTryChunkDownload

    var cachedFile by remember(messageId) { mutableStateOf<File?>(null) }
    var thumbBitmap by remember(messageId, attachment.thumbnailBase64, attachment.dataBase64) { mutableStateOf<Bitmap?>(null) }
    var durationSec by remember(messageId, attachment.durationSec) { mutableIntStateOf(attachment.durationSec) }
    var isPlayingInline by remember(messageId) { mutableStateOf(false) }
    var isInlinePaused by remember(messageId) { mutableStateOf(false) }
    var showFullscreen by remember(messageId) { mutableStateOf(false) }
    var isDownloading by remember(messageId) { mutableStateOf(false) }
    var downloadProgress by remember(messageId) { mutableIntStateOf(0) }
    var inlinePosMs by remember(messageId) { mutableLongStateOf(0L) }
    var inlineDurMs by remember(messageId) { mutableLongStateOf((attachment.durationSec * 1000L).coerceAtLeast(0L)) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    // Load thumbnail ONLY + check if already cached on disk (never auto-download full video!)
    LaunchedEffect(messageId, attachment.thumbnailBase64, attachment.dataBase64, attachment.chunkRoomId, attachment.chunkMsgId, attachment.chunkCount) {
        withContext(Dispatchers.IO) {
            if (thumbBitmap == null && attachment.thumbnailBase64.isNotBlank()) {
                val bytes = MediaAttachmentHelper.decodeBase64Bytes(attachment.thumbnailBase64)
                if (bytes != null && bytes.isNotEmpty()) {
                    runCatching {
                        thumbBitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }
            }
            val permanentVideoFile = com.example.data.TellmeLocalMediaStore.findLocalFile(
                context = context,
                messageId = messageId,
                attachment = attachment
            )
            if (permanentVideoFile != null && permanentVideoFile.exists() && permanentVideoFile.length() > 0L) {
                cachedFile = permanentVideoFile
                if (thumbBitmap == null || durationSec <= 0) {
                    val retriever = MediaMetadataRetriever()
                    runCatching {
                        retriever.setDataSource(permanentVideoFile.absolutePath)
                        if (thumbBitmap == null) {
                            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                                thumbBitmap = it
                            }
                        }
                        if (durationSec <= 0) {
                            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            if (durMs > 0L) {
                                durationSec = (durMs / 1000L).toInt().coerceAtLeast(1)
                                inlineDurMs = durMs
                            }
                        }
                    }
                    runCatching { retriever.release() }
                }
            }
            if (cachedFile == null && attachment.dataBase64.isNotBlank()) {
                val file = MediaAttachmentHelper.writeAttachmentToCache(context, messageId, attachment)
                if (file != null && file.exists()) {
                    val savedPermanent = com.example.data.TellmeLocalMediaStore.saveLocalCopy(
                        context = context,
                        sourceFile = file,
                        messageId = messageId,
                        attachment = attachment
                    ) ?: file
                    cachedFile = savedPermanent
                    if (thumbBitmap == null || durationSec <= 0) {
                        val retriever = MediaMetadataRetriever()
                        runCatching {
                            retriever.setDataSource(savedPermanent.absolutePath)
                            if (thumbBitmap == null) {
                                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let {
                                    thumbBitmap = it
                                }
                            }
                            if (durationSec <= 0) {
                                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                if (durMs > 0L) {
                                    durationSec = (durMs / 1000L).toInt().coerceAtLeast(1)
                                    inlineDurMs = durMs
                                }
                            }
                        }
                        runCatching { retriever.release() }
                    }
                }
            }
        }
    }

    LaunchedEffect(isPlayingInline, isInlinePaused) {
        while (isPlayingInline && !isInlinePaused) {
            val vv = videoViewRef
            if (vv != null && vv.isPlaying) {
                inlinePosMs = vv.currentPosition.toLong().coerceAtLeast(0L)
                if (vv.duration > 0) inlineDurMs = vv.duration.toLong()
            }
            delay(200L)
        }
    }

    DisposableEffect(playerKey) {
        TellmeMediaPlaybackCoordinator.register(playerKey) {
            runCatching { videoViewRef?.pause() }
            isInlinePaused = true
        }
        onDispose {
            TellmeMediaPlaybackCoordinator.unregister(playerKey)
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    val startOrDownloadAndPlay: () -> Unit = {
        if (isUploading) {
            onPauseResumeUploadClick()
        } else {
            val existing = cachedFile
            if (existing != null && existing.exists() && existing.length() > 0L) {
                if (!isPlayingInline) {
                    TellmeMediaPlaybackCoordinator.claim(playerKey)
                    isPlayingInline = true
                    isInlinePaused = false
                } else {
                    val vv = videoViewRef
                    if (vv != null) {
                        if (vv.isPlaying) {
                            vv.pause()
                            isInlinePaused = true
                            TellmeMediaPlaybackCoordinator.release(playerKey)
                        } else {
                            TellmeMediaPlaybackCoordinator.claim(playerKey)
                            vv.start()
                            isInlinePaused = false
                        }
                    }
                }
            } else if (attachment.hasRemoteUrl && !isDownloading) {
                isDownloading = true
                downloadProgress = 1
                scope.launch {
                    val res = com.example.data.TellmeLocalMediaStore.ensureRemoteDownloaded(
                        context = context,
                        messageId = messageId,
                        attachment = attachment,
                        onProgress = { pct -> downloadProgress = pct }
                    )
                    isDownloading = false
                    res.onSuccess { file ->
                        cachedFile = file
                        TellmeMediaPlaybackCoordinator.claim(playerKey)
                        isPlayingInline = true
                        isInlinePaused = false
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Gagal memuat video",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else if (canTryChunkDownload && !isDownloading) {
                isDownloading = true
                downloadProgress = 1
                scope.launch {
                    val res = repo.downloadChunkedMediaToCache(
                        context = context,
                        roomId = attachment.chunkRoomId,
                        msgId = attachment.chunkMsgId,
                        chunkCount = attachment.chunkCount,
                        fileName = attachment.fileName,
                        onProgress = { pct -> downloadProgress = pct }
                    )
                    isDownloading = false
                    res.onSuccess { file ->
                        cachedFile = file
                        TellmeMediaPlaybackCoordinator.claim(playerKey)
                        isPlayingInline = true
                        isInlinePaused = false
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Gagal memuat video",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else if (!isDownloading) {
                Toast.makeText(
                    context,
                    "Video belum tersedia atau masih diunggah",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val durationLabel = remember(durationSec, inlineDurMs, inlinePosMs, isPlayingInline) {
        when {
            isPlayingInline && inlineDurMs > 0L -> "${formatMmSs(inlinePosMs)} / ${formatMmSs(inlineDurMs)}"
            durationSec > 0 -> formatMmSs(durationSec * 1000L)
            else -> "VIDEO"
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0A141D),
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = startOrDownloadAndPlay,
                    onLongClick = onLongClick
                )
                .testTag("video_bubble_$messageId")
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (isPlayingInline && cachedFile != null && !isUploading) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val targetFile = cachedFile!!
                                setVideoURI(Uri.fromFile(targetFile))
                                requestFocus()
                                setOnPreparedListener { mp ->
                                    mp.isLooping = false
                                    inlineDurMs = mp.duration.toLong().coerceAtLeast(inlineDurMs)
                                    start()
                                }
                                setOnCompletionListener {
                                    isPlayingInline = false
                                    isInlinePaused = false
                                    inlinePosMs = 0L
                                    TellmeMediaPlaybackCoordinator.release(playerKey)
                                }
                                setOnErrorListener { _, what, extra ->
                                    isPlayingInline = false
                                    isInlinePaused = false
                                    TellmeMediaPlaybackCoordinator.release(playerKey)
                                    if (canDownloadRemote) {
                                        runCatching { targetFile.delete() }
                                        cachedFile = null
                                    }
                                    Toast.makeText(
                                        ctx,
                                        "Gagal memutar video ($what/$extra). Ketuk untuk memuat ulang.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    true
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isInlinePaused) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier.size(54.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Lanjutkan video",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                } else {
                    val bmp = thumbBitmap
                    val remoteThumbUrl = remember(attachment.mediaUrl) {
                        if (attachment.hasRemoteUrl) com.example.data.CloudinaryUploader.videoThumbnailUrl(attachment.mediaUrl) else null
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = attachment.fileName.ifBlank { "Video" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (!remoteThumbUrl.isNullOrBlank()) {
                        val vThumbReq = remember(remoteThumbUrl, context) {
                            ImageRequest.Builder(context)
                                .data(remoteThumbUrl)
                                .diskCacheKey("vthumb_$remoteThumbUrl")
                                .memoryCacheKey("vthumb_$remoteThumbUrl")
                                .crossfade(false)
                                .build()
                        }
                        SubcomposeAsyncImage(
                            model = vThumbReq,
                            contentDescription = attachment.fileName.ifBlank { "Video" },
                            contentScale = ContentScale.Crop,
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF10202C)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF10202C)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (isUploading || isDownloading) 0.48f else 0.25f))
                    )

                    if (isUploading) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 18.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (attachment.isUploadPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = if (attachment.isUploadPaused) "Lanjutkan upload" else "Jeda upload",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (attachment.isUploadPaused) {
                                    "Upload dijeda ${attachment.uploadProgress.coerceIn(0, 99)}% • Ketuk lanjut"
                                } else {
                                    "Mengirim video ${attachment.uploadProgress.coerceIn(0, 99)}%..."
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            LinearProgressIndicator(
                                progress = { (attachment.uploadProgress.coerceIn(0, 100) / 100f) },
                                color = TellmeSendGreen,
                                trackColor = Color.White.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            if (onCancelUploadClick != null) {
                                TextButton(
                                    onClick = onCancelUploadClick,
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("cancel_upload_$messageId")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFFD32F2F).copy(alpha = 0.9f)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Batal kirim video",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Batal",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isDownloading) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CircularProgressIndicator(
                                progress = { (downloadProgress.coerceIn(1, 100) / 100f) },
                                color = TellmeSendGreen,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Memuat $downloadProgress%...",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.62f),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (cachedFile == null && canDownloadRemote) {
                                        Icons.Rounded.Download
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = "Putar video",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }

                // Duration / Video badge
                if (!isUploading) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = durationLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }

                // Fullscreen toggle button (48dp touch target)
                if (cachedFile != null && !isUploading) {
                    IconButton(
                        onClick = {
                            runCatching { videoViewRef?.pause() }
                            isInlinePaused = true
                            TellmeMediaPlaybackCoordinator.release(playerKey)
                            showFullscreen = true
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("video_fullscreen_$messageId")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = "Layar penuh",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Inline Seekbar while playing inline
        if (isPlayingInline && inlineDurMs > 0L) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                Text(
                    text = formatMmSs(inlinePosMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeThemeColors.textSecondary
                )
                Slider(
                    value = (inlinePosMs.toFloat() / inlineDurMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac ->
                        val target = (frac * inlineDurMs).toLong()
                        inlinePosMs = target
                        runCatching { videoViewRef?.seekTo(target.toInt()) }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = TellmeSendGreen,
                        activeTrackColor = TellmeSendGreen
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .padding(horizontal = 4.dp)
                        .testTag("video_inline_seekbar_$messageId")
                )
                Text(
                    text = formatMmSs(inlineDurMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeThemeColors.textSecondary
                )
            }
        }
    }

    if (showFullscreen && cachedFile != null) {
        FullscreenVideoDialog(
            messageId = messageId,
            file = cachedFile!!,
            onDismiss = { showFullscreen = false }
        )
    }
}

@Composable
private fun FullscreenVideoDialog(
    messageId: String,
    file: File,
    onDismiss: () -> Unit
) {
    var fsVideoView by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val vv = fsVideoView
            if (vv != null && vv.isPlaying) {
                posMs = vv.currentPosition.toLong().coerceAtLeast(0L)
                if (vv.duration > 0) durMs = vv.duration.toLong()
            }
            delay(180L)
        }
    }

    DisposableEffect(messageId) {
        onDispose {
            runCatching { fsVideoView?.stopPlayback() }
            fsVideoView = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(file))
                        requestFocus()
                        setOnPreparedListener { mp ->
                            durMs = mp.duration.toLong().coerceAtLeast(0L)
                            start()
                            isPlaying = true
                        }
                        setOnCompletionListener {
                            isPlaying = false
                            posMs = durMs
                        }
                        setOnErrorListener { _, what, extra ->
                            isPlaying = false
                            Toast.makeText(
                                ctx,
                                "Gagal memutar video layar penuh ($what/$extra)",
                                Toast.LENGTH_SHORT
                            ).show()
                            true
                        }
                        fsVideoView = this
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
            )

            // Explicit Close (X) button at top-right (48dp touch target)
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .testTag("video_fullscreen_close_$messageId")
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Bottom seekbar + Play/Pause + elapsed/total duration
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    IconButton(
                        onClick = {
                            val vv = fsVideoView ?: return@IconButton
                            if (isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                if (durMs > 0L && posMs >= durMs) {
                                    vv.seekTo(0)
                                    posMs = 0L
                                }
                                vv.start()
                                isPlaying = true
                            }
                        },
                        modifier = Modifier.testTag("video_fullscreen_play_$messageId")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda" else "Putar",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = formatMmSs(posMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                    Slider(
                        value = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac ->
                            if (durMs > 0L) {
                                val target = (frac * durMs).toLong()
                                posMs = target
                                runCatching { fsVideoView?.seekTo(target.toInt()) }
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = TellmeSendGreen,
                            activeTrackColor = TellmeSendGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                            .testTag("video_fullscreen_seekbar_$messageId")
                    )
                    Text(
                        text = formatMmSs(durMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
    }
}

class VoiceNoteRecorderState(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startMillis: Long = 0L

    fun startRecording(): Boolean {
        stopAndDiscard()
        return runCatching {
            val file = File(context.cacheDir, "vn_rec_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(48000)
            mr.setAudioSamplingRate(22050)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = file
            startMillis = System.currentTimeMillis()
            true
        }.getOrElse {
            stopAndDiscard()
            false
        }
    }

    fun stopAndGetFile(): Pair<File, Int>? {
        val mr = recorder ?: return null
        val file = outputFile ?: return null
        val durationSec = ((System.currentTimeMillis() - startMillis) / 1000L).toInt().coerceAtLeast(1)
        recorder = null
        outputFile = null
        return runCatching {
            mr.stop()
            mr.release()
            file to durationSec
        }.getOrElse {
            runCatching { mr.release() }
            runCatching { file.delete() }
            null
        }
    }

    fun stopAndDiscard() {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
    }
}

@Composable
fun TellmeRichInputBar(
    value: String,
    isSending: Boolean,
    isEmojiOpen: Boolean,
    isRecordingVoice: Boolean,
    recordingSeconds: Int,
    onValueChange: (String) -> Unit,
    onToggleEmoji: () -> Unit,
    onAttachClick: () -> Unit,
    onStartVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onSendVoiceRecord: () -> Unit,
    onSendTextClick: () -> Unit,
    applyNavigationBarPadding: Boolean = true
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (applyNavigationBarPadding && !isEmojiOpen) {
                        Modifier.navigationBarsPadding()
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            if (isRecordingVoice) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, TellmeErrorRed.copy(alpha = 0.4f), RoundedCornerShape(26.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCancelVoiceRecord,
                            modifier = Modifier.testTag("cancel_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Batal rekam",
                                tint = TellmeErrorRed
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(TellmeErrorRed)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val timerText = String.format(
                            "%02d:%02d",
                            recordingSeconds / 60,
                            recordingSeconds % 60
                        )
                        Text(
                            text = "$timerText  ${stringResource(id = R.string.voice_recording_label)}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = TellmeThemeColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(TellmeThemeColors.actionBrush)
                        .border(1.dp, TellmeThemeColors.glassHighlight, CircleShape)
                        .clickable(onClick = onSendVoiceRecord)
                        .testTag("send_voice_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(id = R.string.chat_send_cd),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(26.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(
                            onClick = onToggleEmoji,
                            modifier = Modifier.testTag("emoji_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isEmojiOpen) {
                                    Icons.Rounded.Keyboard
                                } else {
                                    Icons.Rounded.SentimentSatisfiedAlt
                                },
                                contentDescription = stringResource(id = R.string.chat_emoji_cd),
                                tint = TellmeThemeColors.accentDarkOrMint
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (value.isEmpty()) {
                                Text(
                                    text = stringResource(id = R.string.chat_input_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                            BasicTextField(
                                value = value,
                                onValueChange = onValueChange,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = TellmeThemeColors.textPrimary
                                ),
                                cursorBrush = SolidColor(TellmeThemeColors.accentDarkOrMint),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("message_input")
                            )
                        }

                        IconButton(
                            onClick = onAttachClick,
                            enabled = !isSending,
                            modifier = Modifier.testTag("attach_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = stringResource(id = R.string.chat_attach_cd),
                                tint = TellmeThemeColors.accentDarkOrMint
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                val hasText = value.isNotBlank()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(TellmeThemeColors.actionBrush)
                        .border(1.dp, TellmeThemeColors.glassHighlight, CircleShape)
                        .clickable(enabled = !isSending) {
                            if (hasText) {
                                onSendTextClick()
                            } else {
                                onStartVoiceRecord()
                            }
                        }
                        .testTag(if (hasText) "send_button" else "voice_record_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (hasText) {
                                Icons.AutoMirrored.Rounded.Send
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = stringResource(
                                id = if (hasText) R.string.chat_send_cd else R.string.chat_voice_cd
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentPickerSheet(
    onDismiss: () -> Unit,
    onPickGallery: () -> Unit,
    onCapturePhoto: () -> Unit,
    onCaptureVideo: () -> Unit,
    onPickAudio: () -> Unit = {},
    onPickOfficeDocument: () -> Unit,
    onPickAnyFile: () -> Unit = {}
) {
    var showGalleryChooser by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = TellmeThemeColors.glassCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!showGalleryChooser) {
                Text(
                    text = stringResource(id = R.string.attach_sheet_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TellmeThemeColors.accentDarkOrMint
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(id = R.string.attach_sheet_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeThemeColors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("attach_sheet_subtitle")
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachOptionTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = stringResource(id = R.string.attach_gallery),
                        color = Color(0xFF0EA5E9),
                        testTag = "attach_option_gallery",
                        onClick = { showGalleryChooser = true }
                    )
                    AttachOptionTile(
                        icon = Icons.Rounded.MusicNote,
                        label = stringResource(id = R.string.attach_audio),
                        color = Color(0xFFEC4899),
                        testTag = "attach_option_audio",
                        onClick = {
                            onDismiss()
                            onPickAudio()
                        }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachOptionTile(
                        icon = Icons.Rounded.Description,
                        label = stringResource(id = R.string.attach_office),
                        color = TellmeSendGreen,
                        testTag = "attach_option_office",
                        onClick = {
                            onDismiss()
                            onPickOfficeDocument()
                        }
                    )
                    AttachOptionTile(
                        icon = Icons.Rounded.FolderZip,
                        label = stringResource(id = R.string.attach_any_file),
                        color = Color(0xFFD97706),
                        testTag = "attach_option_any_file",
                        onClick = {
                            onDismiss()
                            onPickAnyFile()
                        }
                    )
                }
            } else {
                Text(
                    text = stringResource(id = R.string.attach_gallery),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TellmeThemeColors.accentDarkOrMint
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(id = R.string.attach_sheet_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeThemeColors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttachOptionTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = stringResource(id = R.string.attach_gallery_choose),
                        color = Color(0xFF0EA5E9),
                        testTag = "attach_option_gallery_picker",
                        onClick = {
                            onDismiss()
                            onPickGallery()
                        }
                    )
                    AttachOptionTile(
                        icon = Icons.Rounded.CameraAlt,
                        label = stringResource(id = R.string.attach_camera_photo),
                        color = TellmeSendGreen,
                        testTag = "attach_option_camera_photo",
                        onClick = {
                            onDismiss()
                            onCapturePhoto()
                        }
                    )
                    AttachOptionTile(
                        icon = Icons.Rounded.Videocam,
                        label = stringResource(id = R.string.attach_camera_video),
                        color = Color(0xFF8B5CF6),
                        testTag = "attach_option_camera_video",
                        onClick = {
                            onDismiss()
                            onCaptureVideo()
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                TextButton(
                    onClick = { showGalleryChooser = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("attach_gallery_back")
                ) {
                    Text(
                        text = stringResource(id = R.string.chat_back_cd),
                        color = TellmeThemeColors.accentDarkOrMint,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AttachOptionTile(
    icon: ImageVector,
    label: String,
    color: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 96.dp, max = 128.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = color,
            shadowElevation = 4.dp,
            modifier = Modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TellmeThemeColors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

fun chatBackgroundDrawableRes(style: ChatBackgroundStyle): Int? {
    return when (style) {
        ChatBackgroundStyle.DEFAULT, ChatBackgroundStyle.PLAIN_WHITE -> null
        ChatBackgroundStyle.CRYSTAL_MIST -> R.drawable.img_chat_bg_crystal_mist_1797542095044
        ChatBackgroundStyle.AURORA_SILK -> R.drawable.img_chat_bg_aurora_silk_1797542095687
        ChatBackgroundStyle.BOTANICAL_DEW -> R.drawable.img_chat_bg_botanical_dew_1797542094559
        ChatBackgroundStyle.SUNSET_PEARL -> R.drawable.img_chat_bg_sunset_pearl_1797542096583
        ChatBackgroundStyle.OBSIDIAN_NEBULA -> R.drawable.img_chat_bg_obsidian_nebula_1797542096321
    }
}

@Composable
fun WhatsAppWallpaperCanvas(
    chatBackground: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,
    modifier: Modifier = Modifier
) {
    if (chatBackground == ChatBackgroundStyle.PLAIN_WHITE) {
        Box(modifier = modifier.background(Color.White))
        return
    }
    val isDark = TellmeThemeColors.isDark
    val bgRes = chatBackgroundDrawableRes(chatBackground)
    if (bgRes != null) {
        Box(modifier = modifier) {
            Image(
                painter = painterResource(id = bgRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Soft adaptive scrim so chat bubbles & timestamps remain crisp and never clash
            val scrimColor = when {
                isDark && chatBackground.isDarkArtwork -> Color(0xFF030812).copy(alpha = 0.28f)
                isDark -> Color(0xFF050B16).copy(alpha = 0.50f)
                chatBackground.isDarkArtwork -> Color(0xFF050B16).copy(alpha = 0.16f)
                else -> Color.White.copy(alpha = 0.22f)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
            )
        }
        return
    }

    Canvas(modifier = modifier) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(TellmeWallpaperGlowTop, Color.Transparent),
                center = Offset(size.width * 0.15f, size.height * 0.2f),
                radius = size.width * 0.65f
            ),
            radius = size.width * 0.65f,
            center = Offset(size.width * 0.15f, size.height * 0.2f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(TellmeWallpaperGlowBottom, Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.8f),
                radius = size.width * 0.7f
            ),
            radius = size.width * 0.7f,
            center = Offset(size.width * 0.85f, size.height * 0.8f)
        )

        val patternColor = if (isDark) {
            Color(0xFF38BDF8).copy(alpha = 0.08f)
        } else {
            TellmeWallpaperPattern.copy(alpha = 0.06f)
        }
        val stepX = 88.dp.toPx()
        val stepY = 88.dp.toPx()
        val stroke = Stroke(width = 1.4.dp.toPx())

        var row = 0
        var y = 16.dp.toPx()
        while (y < size.height + stepY) {
            val offsetX = if (row % 2 == 0) 0f else stepX * 0.5f
            var x = -stepX * 0.5f + offsetX
            while (x < size.width + stepX) {
                drawRoundRect(
                    color = patternColor,
                    topLeft = Offset(x, y),
                    size = Size(20.dp.toPx(), 14.dp.toPx()),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    style = stroke
                )
                drawCircle(
                    color = patternColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(x + 42.dp.toPx(), y + 26.dp.toPx())
                )
                drawCircle(
                    color = patternColor,
                    radius = 6.dp.toPx(),
                    center = Offset(x + 56.dp.toPx(), y + 4.dp.toPx()),
                    style = stroke
                )
                x += stepX
            }
            y += stepY
            row++
        }
    }
}

private data class PaperFlakeSpec(
    val startXFraction: Float,
    val startYFraction: Float,
    val widthDp: Float,
    val heightDp: Float,
    val driftXDp: Float,
    val riseYDp: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val initialAngle: Float,
    val spinDeg: Float,
    val colorIndex: Int,
    val delayFraction: Float
)

/**
 * Plays a crisp, airy paper-flake disintegration animation over the deleted bubble slot
 * while the message vanishes upward into thin air.
 */
@Composable
fun PaperFlakeDisintegrationRow(
    seedKey: String,
    isMine: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember(seedKey) { Animatable(0f) }
    val flakes = remember(seedKey) {
        val rng = kotlin.random.Random(seedKey.hashCode())
        List(28) {
            PaperFlakeSpec(
                startXFraction = 0.04f + rng.nextFloat() * 0.92f,
                startYFraction = 0.15f + rng.nextFloat() * 0.72f,
                widthDp = 4.0f + rng.nextFloat() * 6.0f,
                heightDp = 2.6f + rng.nextFloat() * 4.4f,
                driftXDp = (rng.nextFloat() - 0.5f) * 76f,
                riseYDp = 24f + rng.nextFloat() * 58f,
                swayAmpDp = 4f + rng.nextFloat() * 9f,
                swayFreq = 1.6f + rng.nextFloat() * 2.2f,
                initialAngle = rng.nextFloat() * 360f,
                spinDeg = (rng.nextFloat() - 0.5f) * 420f,
                colorIndex = rng.nextInt(4),
                delayFraction = rng.nextFloat() * 0.22f
            )
        }
    }
    val palette = if (isMine) {
        listOf(
            Color(0xFFFFFFFF),
            Color(0xFFD9FDD3),
            Color(0xFFA7F3D0),
            Color(0xFFE2F5EA)
        )
    } else {
        listOf(
            Color(0xFFFFFFFF),
            Color(0xFFF1F5F9),
            Color(0xFFE2E8F0),
            Color(0xFFDBEAFE)
        )
    }

    LaunchedEffect(seedKey) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    val p = progress.value
    val rowHeightScale = if (p < 0.65f) 1f else (1f - (p - 0.65f) / 0.35f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height((48f * rowHeightScale).dp)
            .testTag("paper_flake_delete_anim"),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(48.dp)
        ) {
            val w = size.width
            val h = size.height
            for (flake in flakes) {
                val localT = ((p - flake.delayFraction) / (1f - flake.delayFraction)).coerceIn(0f, 1f)
                if (localT <= 0f || localT >= 1f) continue

                val alpha = ((1f - localT) * (1f - localT * 0.45f)).coerceIn(0f, 1f)
                val swayPx = kotlin.math.sin(localT * kotlin.math.PI.toFloat() * flake.swayFreq) * flake.swayAmpDp.dp.toPx()
                val cx = w * flake.startXFraction + flake.driftXDp.dp.toPx() * localT + swayPx
                val cy = h * flake.startYFraction - flake.riseYDp.dp.toPx() * localT
                val scale = (1f - localT * 0.55f).coerceAtLeast(0.2f)
                val fw = flake.widthDp.dp.toPx() * scale
                val fh = flake.heightDp.dp.toPx() * scale
                val angle = flake.initialAngle + flake.spinDeg * localT
                val flakeColor = palette[flake.colorIndex].copy(alpha = alpha * 0.96f)

                rotate(degrees = angle, pivot = Offset(cx, cy)) {
                    drawRoundRect(
                        color = flakeColor,
                        topLeft = Offset(cx - fw * 0.5f, cy - fh * 0.5f),
                        size = Size(fw, fh),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.Black.copy(alpha = alpha * 0.10f),
                        topLeft = Offset(cx - fw * 0.5f, cy - fh * 0.5f),
                        size = Size(fw, fh),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                        style = Stroke(width = 0.6.dp.toPx())
                    )
                }
            }
        }
    }
}


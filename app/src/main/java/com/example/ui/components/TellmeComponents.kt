package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.aistudio.tellme.kqmtxz.R
import com.example.data.AttachmentType
import com.example.data.ChatAttachment
import com.example.data.MediaAttachmentHelper
import com.example.ui.theme.SenderNamePalette
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassBorderGreen
import com.example.ui.theme.TellmeGlassBorderLight
import com.example.ui.theme.TellmeGlassCard
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeGlossyActionBrush
import com.example.ui.theme.TellmeGlossyBubbleMineBrush
import com.example.ui.theme.TellmeIncomingBubble
import com.example.ui.theme.TellmeReadTickBlue
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeTextPrimary
import com.example.ui.theme.TellmeTextSecondary
import com.example.ui.theme.TellmeWallpaperGlowBottom
import com.example.ui.theme.TellmeWallpaperGlowTop
import com.example.ui.theme.TellmeWallpaperPattern
import kotlinx.coroutines.delay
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
    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    }
    val model = remember(photoUrl) {
        MediaAttachmentHelper.toCoilImageModel(photoUrl)
    }

    Surface(
        modifier = modifier
            .size(size)
            .border(1.5.dp, TellmeGlassBorderLight, CircleShape),
        shape = CircleShape,
        color = containerColor
    ) {
        if (model != null) {
            SubcomposeAsyncImage(
                model = model,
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

@Composable
fun WhatsAppBubbleItem(
    messageId: String,
    sender: String,
    text: String,
    formattedTime: String,
    isMine: Boolean,
    isPending: Boolean,
    showSenderName: Boolean,
    attachment: ChatAttachment? = null
) {
    val context = LocalContext.current
    var previewImageBytes by remember { mutableStateOf<ByteArray?>(null) }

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

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = bubbleShape,
            color = Color.Transparent,
            shadowElevation = 2.dp,
            modifier = Modifier
                .padding(
                    start = if (isMine) 52.dp else 0.dp,
                    end = if (isMine) 0.dp else 52.dp
                )
                .widthIn(min = 96.dp, max = 316.dp)
                .clip(bubbleShape)
                .then(
                    if (isMine) {
                        Modifier
                            .background(TellmeGlossyBubbleMineBrush, bubbleShape)
                            .border(1.dp, TellmeGlassBorderGreen, bubbleShape)
                    } else {
                        Modifier
                            .background(TellmeIncomingBubble, bubbleShape)
                            .border(1.dp, TellmeGlassBorderLight, bubbleShape)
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

                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    when (attachment.type) {
                        AttachmentType.IMAGE -> {
                            val bytes = remember(attachment.dataBase64) {
                                MediaAttachmentHelper.decodeBase64Bytes(attachment.dataBase64)
                            }
                            if (bytes != null) {
                                SubcomposeAsyncImage(
                                    model = bytes,
                                    contentDescription = attachment.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 140.dp, max = 230.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { previewImageBytes = bytes }
                                )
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
                            AttachmentFileCard(
                                icon = Icons.Rounded.Videocam,
                                badgeText = "VIDEO",
                                badgeColor = TellmeDarkGreen,
                                fileName = attachment.fileName.ifBlank { "Video" },
                                sizeBytes = attachment.sizeBytes,
                                onClick = {
                                    MediaAttachmentHelper.openAttachmentWithViewer(
                                        context,
                                        messageId,
                                        attachment
                                    )
                                }
                            )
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
                            AttachmentFileCard(
                                icon = Icons.Rounded.Description,
                                badgeText = ext.ifBlank { "DOC" },
                                badgeColor = badgeColor,
                                fileName = attachment.fileName.ifBlank { "Dokumen Office" },
                                sizeBytes = attachment.sizeBytes,
                                onClick = {
                                    MediaAttachmentHelper.openAttachmentWithViewer(
                                        context,
                                        messageId,
                                        attachment
                                    )
                                }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        AttachmentType.NONE -> Unit
                    }
                }

                // Show text unless it's just the auto-summary of a voice/image card
                val showTextLine = text.isNotBlank() && !(
                    attachment?.type == AttachmentType.VOICE && text.startsWith("🎤")
                    ) && !(
                    attachment?.type == AttachmentType.IMAGE && text == "📷 Gambar"
                    ) && !(
                    attachment?.type == AttachmentType.VIDEO && text == "🎬 Video"
                    ) && !(
                    attachment?.type == AttachmentType.OFFICE && text.startsWith("📄 ")
                    )

                if (showTextLine) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp
                        ),
                        color = TellmeTextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = TellmeTextSecondary
                    )
                    if (isMine) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isPending) {
                                Icons.Rounded.Schedule
                            } else {
                                Icons.Rounded.DoneAll
                            },
                            contentDescription = null,
                            tint = if (isPending) TellmeTextSecondary else TellmeReadTickBlue,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }

    if (previewImageBytes != null) {
        Dialog(
            onDismissRequest = { previewImageBytes = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { previewImageBytes = null }
            ) {
                SubcomposeAsyncImage(
                    model = previewImageBytes,
                    contentDescription = "Pratinjau gambar",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { previewImageBytes = null },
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
}

@Composable
private fun VoiceNoteBubblePlayer(
    messageId: String,
    attachment: ChatAttachment
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val playerHolder = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(messageId) {
        onDispose {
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
                progress = (mp.currentPosition.toFloat() / mp.duration.toFloat()).coerceIn(0f, 1f)
            }
            delay(150L)
        }
    }

    val durationText = remember(attachment.durationSec) {
        val total = attachment.durationSec.coerceAtLeast(1)
        String.format("%d:%02d", total / 60, total % 60)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = TellmeSendGreen,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable {
                    if (isPlaying) {
                        runCatching { playerHolder.value?.pause() }
                        isPlaying = false
                    } else {
                        val existing = playerHolder.value
                        if (existing != null) {
                            runCatching {
                                existing.start()
                                isPlaying = true
                            }
                        } else {
                            val file = MediaAttachmentHelper.writeAttachmentToCache(
                                context,
                                messageId,
                                attachment
                            )
                            if (file != null) {
                                runCatching {
                                    val mp = MediaPlayer().apply {
                                        setDataSource(file.absolutePath)
                                        prepare()
                                        setOnCompletionListener {
                                            isPlaying = false
                                            progress = 0f
                                        }
                                        start()
                                    }
                                    playerHolder.value = mp
                                    isPlaying = true
                                }
                            }
                        }
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Jeda" else "Putar Voice Note",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            LinearProgressIndicator(
                progress = { progress },
                color = TellmeDarkGreen,
                trackColor = TellmeDarkGreen.copy(alpha = 0.2f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Voice Note",
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeTextSecondary
                )
                Text(
                    text = durationText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TellmeDarkGreen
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
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TellmeGlassBorderGreen.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeColor,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (badgeText.length <= 4) {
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
                    color = TellmeTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeLabel = MediaAttachmentHelper.formatFileSize(sizeBytes)
                if (sizeLabel.isNotBlank()) {
                    Text(
                        text = "$sizeLabel • Ketuk untuk buka",
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeTextSecondary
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
                    color = TellmeGlassCard,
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
                            color = TellmeTextPrimary,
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
                        .background(TellmeGlossyActionBrush)
                        .border(1.dp, TellmeGlassHighlight, CircleShape)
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
                    color = TellmeGlassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(26.dp))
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
                                tint = TellmeDarkGreen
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
                                    color = TellmeTextSecondary
                                )
                            }
                            BasicTextField(
                                value = value,
                                onValueChange = onValueChange,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = TellmeTextPrimary
                                ),
                                cursorBrush = SolidColor(TellmeDarkGreen),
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
                                tint = TellmeDarkGreen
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
                        .background(TellmeGlossyActionBrush)
                        .border(1.dp, TellmeGlassHighlight, CircleShape)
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
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onPickOfficeDocument: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF6FBF8)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(id = R.string.attach_sheet_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TellmeDarkGreen
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttachOptionTile(
                    icon = Icons.Rounded.Image,
                    label = stringResource(id = R.string.attach_image),
                    color = Color(0xFF0EA5E9),
                    testTag = "attach_option_image",
                    onClick = {
                        onDismiss()
                        onPickImage()
                    }
                )
                AttachOptionTile(
                    icon = Icons.Rounded.Videocam,
                    label = stringResource(id = R.string.attach_video),
                    color = Color(0xFF8B5CF6),
                    testTag = "attach_option_video",
                    onClick = {
                        onDismiss()
                        onPickVideo()
                    }
                )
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
            }
            Spacer(modifier = Modifier.height(20.dp))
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
            .widthIn(min = 82.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = color,
            shadowElevation = 4.dp,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TellmeTextPrimary
        )
    }
}

@Composable
fun WhatsAppWallpaperCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        // Modern Glass Glossy Green luminous ambient glows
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

        val patternColor = TellmeWallpaperPattern.copy(alpha = 0.06f)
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

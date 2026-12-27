package com.example.ui.components

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.StatusMediaType
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Composable
fun StatusComposerDialog(
    isUploading: Boolean,
    uploadProgress: Int,
    uploadLabel: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onPublish: (
        mediaUri: Uri,
        mediaType: StatusMediaType,
        caption: String,
        trimStartMs: Long,
        trimEndMs: Long,
        musicUri: Uri?,
        musicTitle: String
    ) -> Unit
) {
    val context = LocalContext.current

    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var mediaType by remember { mutableStateOf(StatusMediaType.PHOTO) }
    var caption by remember { mutableStateOf("") }

    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var musicTitle by remember { mutableStateOf("") }
    var isMusicPlaying by remember { mutableStateOf(false) }
    var musicPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    var srcWidth by remember(mediaUri) { mutableIntStateOf(9) }
    var srcHeight by remember(mediaUri) { mutableIntStateOf(16) }
    var videoDurationMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var trimStartSec by remember(mediaUri) { mutableFloatStateOf(0f) }
    var trimEndSec by remember(mediaUri) { mutableFloatStateOf(15f) }
    var isVideoPlaying by remember(mediaUri) { mutableStateOf(true) }
    var isVideoPrepared by remember(mediaUri) { mutableStateOf(false) }
    var videoPlayer by remember(mediaUri) { mutableStateOf<MediaPlayer?>(null) }
    var latestTrimStartMs by remember { mutableLongStateOf(0L) }
    var latestTrimEndMs by remember { mutableLongStateOf(15_000L) }
    latestTrimStartMs = (trimStartSec * 1000f).toLong().coerceAtLeast(0L)
    latestTrimEndMs = (trimEndSec * 1000f).toLong().coerceAtLeast(latestTrimStartMs + 1000L)

    fun queryName(uri: Uri, fallback: String): String {
        var name = ""
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0).orEmpty()
            }
        }
        return name.ifBlank { fallback }
    }

    fun releaseMusicPlayer() {
        val mp = musicPlayer
        musicPlayer = null
        isMusicPlaying = false
        runCatching {
            if (mp?.isPlaying == true) mp.stop()
            mp?.release()
        }
    }

    fun toggleMusicPreview() {
        val uri = musicUri ?: return
        val existing = musicPlayer
        if (existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    isMusicPlaying = false
                } else {
                    existing.start()
                    isMusicPlaying = true
                }
            }
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                setOnPreparedListener { prepared ->
                    prepared.start()
                    isMusicPlaying = true
                }
                setOnErrorListener { _, _, _ ->
                    isMusicPlaying = false
                    true
                }
                prepareAsync()
            }
            musicPlayer = mp
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            mediaUri = uri
            mediaType = StatusMediaType.PHOTO
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            mediaUri = uri
            mediaType = StatusMediaType.VIDEO
            isVideoPlaying = true
        }
    }

    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            releaseMusicPlayer()
            musicUri = uri
            musicTitle = queryName(uri, "Musik Status.mp3").substringBeforeLast('.').take(48)
        }
    }

    LaunchedEffect(mediaUri, mediaType) {
        val uri = mediaUri ?: return@LaunchedEffect
        if (mediaType != StatusMediaType.VIDEO) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            var w = 0
            var h = 0
            var dur = 0L
            runCatching {
                retriever.setDataSource(context, uri)
                dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) {
                    val tmp = w; w = h; h = tmp
                }
            }
            runCatching { retriever.release() }
            withContext(Dispatchers.Main) {
                if (w > 0 && h > 0) {
                    srcWidth = w
                    srcHeight = h
                }
                videoDurationMs = dur
                val maxSec = max(1f, dur / 1000f)
                trimStartSec = 0f
                trimEndSec = min(maxSec, 30f)
            }
        }
    }

    // Mute original video audio whenever user attaches MP3 music
    LaunchedEffect(videoPlayer, musicUri, isVideoPrepared) {
        val mp = videoPlayer ?: return@LaunchedEffect
        if (!isVideoPrepared) return@LaunchedEffect
        val vol = if (musicUri != null) 0f else 1f
        runCatching { mp.setVolume(vol, vol) }
    }

    // Seek video preview when trim start changes
    LaunchedEffect(trimStartSec, isVideoPrepared) {
        val mp = videoPlayer ?: return@LaunchedEffect
        if (!isVideoPrepared) return@LaunchedEffect
        runCatching { mp.seekTo((trimStartSec * 1000f).toInt().coerceAtLeast(0)) }
    }

    // Loop live video preview smoothly inside [trimStartSec, trimEndSec]
    LaunchedEffect(mediaUri, mediaType, isVideoPrepared, isVideoPlaying, isUploading) {
        if (mediaType != StatusMediaType.VIDEO || !isVideoPrepared) return@LaunchedEffect
        val mp = videoPlayer ?: return@LaunchedEffect
        if (!isVideoPlaying || isUploading) {
            runCatching { if (mp.isPlaying) mp.pause() }
            return@LaunchedEffect
        }
        runCatching {
            val pos = mp.currentPosition.toLong()
            if (pos < latestTrimStartMs || pos >= latestTrimEndMs) {
                mp.seekTo(latestTrimStartMs.toInt())
            }
            if (!mp.isPlaying) mp.start()
        }
        while (true) {
            val active = videoPlayer ?: break
            runCatching {
                val pos = active.currentPosition.toLong()
                if (pos >= latestTrimEndMs || !active.isPlaying) {
                    active.seekTo(latestTrimStartMs.toInt())
                    if (!active.isPlaying) active.start()
                }
            }
            delay(100L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseMusicPlayer()
            val mp = videoPlayer
            videoPlayer = null
            runCatching {
                mp?.setSurface(null)
                mp?.release()
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = TellmeThemeColors.glassCard,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(24.dp))
                .testTag("status_composer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buat Update Status",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { if (!isUploading) onDismiss() },
                        modifier = Modifier.testTag("status_composer_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = TellmeThemeColors.textSecondary
                        )
                    }
                }

                // Media picker buttons: Foto | Video | MP3
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_pick_photo_btn")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, tint = TellmeSendGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Foto", maxLines = 1, color = TellmeThemeColors.accentDarkOrMint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_pick_video_btn")
                    ) {
                        Icon(Icons.Rounded.Movie, null, tint = TellmeSendGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Video", maxLines = 1, color = TellmeThemeColors.accentDarkOrMint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { musicPicker.launch(arrayOf("audio/mpeg", "audio/*")) },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_pick_music_btn")
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = TellmeSendGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("MP3", maxLines = 1, color = TellmeThemeColors.accentDarkOrMint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Selected MP3 Music chip with Play/Pause preview
                if (musicUri != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TellmeThemeColors.softMint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            IconButton(
                                onClick = { toggleMusicPreview() },
                                modifier = Modifier.testTag("status_music_preview_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isMusicPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isMusicPlaying) "Jeda musik" else "Putar musik",
                                    tint = TellmeSendGreen
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = musicTitle.ifBlank { "Musik Status" },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isMusicPlaying) "Memutar pratinjau musik…" else "Musik MP3 akan diputar saat status dibuka",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TellmeThemeColors.textSecondary,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = {
                                    releaseMusicPlayer()
                                    musicUri = null
                                    musicTitle = ""
                                }
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus musik", tint = TellmeThemeColors.textSecondary)
                            }
                        }
                    }
                }

                // Preview Canvas
                val activeUri = mediaUri
                if (activeUri != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.88f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0A141A)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (mediaType == StatusMediaType.PHOTO) {
                            AsyncImage(
                                model = activeUri,
                                contentDescription = "Pratinjau foto status",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                val vw = srcWidth.toFloat().coerceAtLeast(1f)
                                val vh = srcHeight.toFloat().coerceAtLeast(1f)
                                val aspect = vw / vh
                                val fitMod = if (maxWidth / maxHeight > aspect) {
                                    Modifier.height(maxHeight).width(maxHeight * aspect)
                                } else {
                                    Modifier.width(maxWidth).height(maxWidth / aspect)
                                }

                                AndroidView(
                                    factory = { ctx ->
                                        TextureView(ctx).apply {
                                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                                private var surface: Surface? = null
                                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                                    runCatching { videoPlayer?.release() }
                                                    val s = Surface(st)
                                                    surface = s
                                                    val mp = MediaPlayer()
                                                    videoPlayer = mp
                                                    isVideoPrepared = false
                                                    runCatching {
                                                        mp.setDataSource(ctx, activeUri)
                                                        mp.setSurface(s)
                                                        val vol = if (musicUri != null) 0f else 1f
                                                        mp.setVolume(vol, vol)
                                                        mp.setOnPreparedListener { p ->
                                                            isVideoPrepared = true
                                                            if (videoDurationMs <= 0L && p.duration > 0) {
                                                                videoDurationMs = p.duration.toLong()
                                                                trimEndSec = min(max(1f, p.duration / 1000f), 30f)
                                                            }
                                                            p.seekTo(latestTrimStartMs.toInt())
                                                            if (isVideoPlaying && !isUploading) p.start()
                                                        }
                                                        mp.setOnCompletionListener { p ->
                                                            if (isVideoPlaying && !isUploading) {
                                                                runCatching {
                                                                    p.seekTo(latestTrimStartMs.toInt())
                                                                    p.start()
                                                                }
                                                            }
                                                        }
                                                        mp.prepareAsync()
                                                    }
                                                }
                                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                                    val mp = videoPlayer
                                                    videoPlayer = null
                                                    isVideoPrepared = false
                                                    runCatching { mp?.setSurface(null); mp?.release() }
                                                    runCatching { surface?.release() }
                                                    surface = null
                                                    return true
                                                }
                                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                            }
                                        }
                                    },
                                    update = { _ -> },
                                    modifier = fitMod
                                )
                            }

                            // Play / Pause toggle overlay
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                            ) {
                                IconButton(
                                    onClick = { isVideoPlaying = !isVideoPlaying },
                                    modifier = Modifier.testTag("status_video_play_pause_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isVideoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isVideoPlaying) "Jeda video" else "Putar video",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Video trim slider (up to 30 seconds)
                    if (mediaType == StatusMediaType.VIDEO && videoDurationMs > 1000L) {
                        val maxSec = max(1f, videoDurationMs / 1000f)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Potong Video (maks 30 dtk)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textSecondary
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%.1fs – %.1fs (%.0fs)",
                                        trimStartSec,
                                        trimEndSec,
                                        (trimEndSec - trimStartSec).coerceAtLeast(1f)
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeSendGreen
                                )
                            }
                            RangeSlider(
                                value = trimStartSec..trimEndSec,
                                onValueChange = { range ->
                                    val s = range.start.coerceIn(0f, (maxSec - 1f).coerceAtLeast(0f))
                                    val e = range.endInclusive.coerceIn(s + 1f, min(maxSec, s + 30f))
                                    trimStartSec = s
                                    trimEndSec = e
                                },
                                valueRange = 0f..maxSec,
                                enabled = !isUploading,
                                colors = SliderDefaults.colors(
                                    thumbColor = TellmeSendGreen,
                                    activeTrackColor = TellmeSendGreen
                                ),
                                modifier = Modifier.testTag("status_video_trim_slider")
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = TellmeThemeColors.softMint.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, tint = TellmeSendGreen, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Pilih Foto atau Video untuk Status",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tambahkan musik MP3 agar teman bisa mendengarkannya (aktif 24 jam)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeThemeColors.textSecondary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(240) },
                    label = { Text("Keterangan status (opsional)") },
                    maxLines = 3,
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_caption_input")
                )

                if (isUploading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${uploadLabel.ifBlank { "Mengunggah status…" }} $uploadProgress%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TellmeSendGreen
                        )
                        LinearProgressIndicator(
                            progress = { (uploadProgress / 100f).coerceIn(0.04f, 1f) },
                            color = TellmeSendGreen,
                            trackColor = TellmeSendGreen.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp))
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeErrorRed
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isUploading) onDismiss() },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Batal", color = TellmeThemeColors.textSecondary, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            val chosen = mediaUri ?: return@Button
                            releaseMusicPlayer()
                            onPublish(
                                chosen,
                                mediaType,
                                caption.trim(),
                                (trimStartSec * 1000f).toLong(),
                                (trimEndSec * 1000f).toLong(),
                                musicUri,
                                musicTitle
                            )
                        },
                        enabled = mediaUri != null && !isUploading,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_publish_btn")
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.Send, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bagikan", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

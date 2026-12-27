package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.StatusMediaType
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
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
        mediaUri: Uri?,
        mediaType: StatusMediaType,
        caption: String,
        trimStartMs: Long,
        trimEndMs: Long,
        musicUri: Uri?,
        musicTitle: String,
        fitMode: String,
        muteVideoAudio: Boolean
    ) -> Unit
) {
    val context = LocalContext.current

    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var mediaType by remember { mutableStateOf(StatusMediaType.PHOTO) }
    var fitMode by remember { mutableStateOf("FULL") } // "FULL" or "CROP"
    var caption by remember { mutableStateOf("") }
    var showCameraChoices by remember { mutableStateOf(false) }
    var pendingCameraKind by remember { mutableStateOf<String?>(null) } // "PHOTO" or "VIDEO"
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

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
    var muteVideoAudio by remember(mediaUri) { mutableStateOf(false) }
    var isVideoPrepared by remember(mediaUri) { mutableStateOf(false) }
    var videoPlayer by remember(mediaUri) { mutableStateOf<MediaPlayer?>(null) }
    var latestTrimStartMs by remember { mutableLongStateOf(0L) }
    var latestTrimEndMs by remember { mutableLongStateOf(15_000L) }
    latestTrimStartMs = (trimStartSec * 1000f).toLong().coerceAtLeast(0L)
    latestTrimEndMs = (trimEndSec * 1000f).toLong().coerceAtLeast(latestTrimStartMs + 1000L)

    val dialogSurfaceColor = if (TellmeThemeColors.isDark) Color(0xFF0E1D2B) else Color(0xFFF6FBF8)

    fun queryName(uri: Uri, fallback: String): String {
        var name = ""
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0).orEmpty()
            }
        }
        return name.ifBlank { fallback }
    }

    fun createCameraOutputUri(isVideo: Boolean): Uri? {
        return runCatching {
            val dir = File(context.cacheDir, "status_camera").apply { mkdirs() }
            val ext = if (isVideo) "mp4" else "jpg"
            val file = File(dir, "cam_${System.currentTimeMillis()}.$ext")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.onFailure {
            localError = "Gagal menyiapkan kamera: ${it.message}"
        }.getOrNull()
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
        }.onFailure {
            localError = "File audio tidak dapat diputar."
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            localError = null
            showCameraChoices = false
            mediaUri = uri
            mediaType = StatusMediaType.PHOTO
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            localError = null
            showCameraChoices = false
            mediaUri = uri
            mediaType = StatusMediaType.VIDEO
            isVideoPlaying = true
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val outUri = pendingCameraUri
        pendingCameraUri = null
        if (success && outUri != null) {
            localError = null
            showCameraChoices = false
            mediaUri = outUri
            mediaType = StatusMediaType.PHOTO
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val outUri = pendingCameraUri
        pendingCameraUri = null
        if (success && outUri != null) {
            localError = null
            showCameraChoices = false
            mediaUri = outUri
            mediaType = StatusMediaType.VIDEO
            isVideoPlaying = true
        }
    }

    fun launchCamera(isVideo: Boolean) {
        val outUri = createCameraOutputUri(isVideo) ?: return
        pendingCameraUri = outUri
        runCatching {
            if (isVideo) {
                captureVideoLauncher.launch(outUri)
            } else {
                takePictureLauncher.launch(outUri)
            }
        }.onFailure {
            pendingCameraUri = null
            localError = "Tidak dapat membuka kamera: ${it.message}"
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val kind = pendingCameraKind
        pendingCameraKind = null
        if (granted && kind != null) {
            launchCamera(isVideo = kind == "VIDEO")
        } else if (!granted) {
            localError = "Izin kamera diperlukan untuk mengambil foto atau video status."
        }
    }

    fun requestCameraAndLaunch(isVideo: Boolean) {
        localError = null
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCamera(isVideo)
        } else {
            pendingCameraKind = if (isVideo) "VIDEO" else "PHOTO"
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            releaseMusicPlayer()
            localError = null
            showCameraChoices = false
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

    // Mute original video audio whenever user attaches MP3 music or taps Mute toggle
    LaunchedEffect(videoPlayer, musicUri, muteVideoAudio, isVideoPrepared) {
        val mp = videoPlayer ?: return@LaunchedEffect
        if (!isVideoPrepared) return@LaunchedEffect
        val vol = if (musicUri != null || muteVideoAudio) 0f else 1f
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

    val canPublish = (mediaUri != null || musicUri != null) && !isUploading
    val shownError = localError ?: errorMessage

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = dialogSurfaceColor,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .imePadding()
                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(24.dp))
                .testTag("status_composer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buat Update Status",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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

                // 4 compact stacked source buttons so labels never truncate even on large font scale
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComposerSourceTile(
                        icon = Icons.Rounded.AddPhotoAlternate,
                        label = "Foto",
                        selected = mediaUri != null && mediaType == StatusMediaType.PHOTO,
                        enabled = !isUploading,
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("status_pick_photo_btn")
                    )
                    ComposerSourceTile(
                        icon = Icons.Rounded.Movie,
                        label = "Video",
                        selected = mediaUri != null && mediaType == StatusMediaType.VIDEO,
                        enabled = !isUploading,
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("status_pick_video_btn")
                    )
                    ComposerSourceTile(
                        icon = Icons.Rounded.CameraAlt,
                        label = "Kamera",
                        selected = showCameraChoices,
                        enabled = !isUploading,
                        onClick = { showCameraChoices = !showCameraChoices },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("status_pick_camera_btn")
                    )
                    ComposerSourceTile(
                        icon = Icons.Rounded.MusicNote,
                        label = "MP3",
                        selected = musicUri != null,
                        enabled = !isUploading,
                        onClick = { musicPicker.launch(arrayOf("audio/mpeg", "audio/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("status_pick_music_btn")
                    )
                }

                // Inline Camera chooser (Take Photo or Record Video)
                if (showCameraChoices) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { requestCameraAndLaunch(isVideo = false) },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("status_camera_photo_btn")
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, null, tint = TellmeSendGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ambil Foto",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TellmeThemeColors.accentDarkOrMint
                            )
                        }
                        OutlinedButton(
                            onClick = { requestCameraAndLaunch(isVideo = true) },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("status_camera_video_btn")
                        ) {
                            Icon(Icons.Rounded.Videocam, null, tint = TellmeSendGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Rekam Video",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TellmeThemeColors.accentDarkOrMint
                            )
                        }
                    }
                }

                // Selected MP3 Music chip with Play/Pause preview
                if (musicUri != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TellmeThemeColors.softMint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TellmeSendGreen.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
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
                                    text = if (isMusicPlaying) {
                                        "Memutar pratinjau musik…"
                                    } else {
                                        "Musik MP3 siap dibagikan"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TellmeThemeColors.textSecondary,
                                    maxLines = 2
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

                // Preview Canvas (Photo / Video with Crop vs Fullsize toggle, OR MP3-only card)
                val activeUri = mediaUri
                if (activeUri != null) {
                    val isCrop = fitMode == "CROP"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.9f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF070F14)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (mediaType == StatusMediaType.PHOTO) {
                            AsyncImage(
                                model = activeUri,
                                contentDescription = "Pratinjau foto status",
                                contentScale = if (isCrop) ContentScale.Crop else ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clipToBounds(),
                                contentAlignment = Alignment.Center
                            ) {
                                val vw = srcWidth.toFloat().coerceAtLeast(1f)
                                val vh = srcHeight.toFloat().coerceAtLeast(1f)
                                val aspect = vw / vh
                                val fitMod = if (isCrop) {
                                    if (maxWidth / maxHeight > aspect) {
                                        Modifier.requiredWidth(maxWidth).requiredHeight(maxWidth / aspect)
                                    } else {
                                        Modifier.requiredHeight(maxHeight).requiredWidth(maxHeight * aspect)
                                    }
                                } else {
                                    if (maxWidth / maxHeight > aspect) {
                                        Modifier.height(maxHeight).width(maxHeight * aspect)
                                    } else {
                                        Modifier.width(maxWidth).height(maxWidth / aspect)
                                    }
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
                                                        val vol = if (musicUri != null || muteVideoAudio) 0f else 1f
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

                            // Mute / Unmute original video audio toggle overlay (bottom-start)
                            val effectivelyMuted = musicUri != null || muteVideoAudio
                            Surface(
                                shape = CircleShape,
                                color = if (effectivelyMuted) {
                                    TellmeErrorRed.copy(alpha = 0.80f)
                                } else {
                                    Color.Black.copy(alpha = 0.60f)
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (musicUri == null) {
                                            muteVideoAudio = !muteVideoAudio
                                        }
                                    },
                                    enabled = musicUri == null && !isUploading,
                                    modifier = Modifier.testTag("status_video_mute_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = if (effectivelyMuted) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = when {
                                            musicUri != null -> "Audio video dibisukan karena ada musik MP3"
                                            muteVideoAudio -> "Nyalakan audio video"
                                            else -> "Bisukan audio video"
                                        },
                                        tint = Color.White
                                    )
                                }
                            }

                            // Play / Pause toggle overlay
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.60f),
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

                        // Clear media button (top-end) so user can remove photo/video and post MP3-only
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.60f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (!isUploading) {
                                        val mp = videoPlayer
                                        videoPlayer = null
                                        runCatching { mp?.setSurface(null); mp?.release() }
                                        mediaUri = null
                                    }
                                },
                                modifier = Modifier.testTag("status_clear_media_btn")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus media", tint = Color.White)
                            }
                        }
                    }

                    // Crop vs Fullsize selector row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isFull = fitMode == "FULL"
                        Surface(
                            onClick = { fitMode = "FULL" },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(14.dp),
                            color = if (isFull) TellmeSendGreen else TellmeThemeColors.softMint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(
                                    1.dp,
                                    if (isFull) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("status_fit_fullsize_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = null,
                                    tint = if (isFull) Color.White else TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Fullsize",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isFull) Color.White else TellmeThemeColors.textPrimary
                                )
                            }
                        }
                        Surface(
                            onClick = { fitMode = "CROP" },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(14.dp),
                            color = if (!isFull) TellmeSendGreen else TellmeThemeColors.softMint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .border(
                                    1.dp,
                                    if (!isFull) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                    RoundedCornerShape(14.dp)
                                )
                                .testTag("status_fit_crop_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Crop,
                                    contentDescription = null,
                                    tint = if (!isFull) Color.White else TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Crop",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (!isFull) Color.White else TellmeThemeColors.textPrimary
                                )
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
                } else if (musicUri != null) {
                    // Stylish MP3-only preview card!
                    val pulseTransition = rememberInfiniteTransition(label = "mp3_composer_pulse")
                    val pulse by pulseTransition.animateFloat(
                        initialValue = 0.94f,
                        targetValue = 1.06f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(900, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF0A2E25), Color(0xFF145243), Color(0xFF0C2230))
                                )
                            )
                            .border(1.dp, TellmeMintOnline.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                            .clickable { toggleMusicPreview() }
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .scale(if (isMusicPlaying) pulse else 1f)
                                    .clip(CircleShape)
                                    .background(TellmeSendGreen.copy(alpha = 0.25f))
                                    .border(2.dp, TellmeMintOnline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = TellmeMintOnline,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = musicTitle.ifBlank { "Status Musik MP3" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Status MP3 siap dibagikan • Ketuk untuk putar/jeda",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = TellmeThemeColors.softMint.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp)
                            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, tint = TellmeSendGreen, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Pilih Foto, Video, Kamera, atau MP3",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Bisa kirim status MP3 saja atau digabung foto/video (aktif 24 jam)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeThemeColors.textSecondary,
                                textAlign = TextAlign.Center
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                    }
                }

                if (!shownError.isNullOrBlank()) {
                    Text(
                        text = shownError,
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeErrorRed
                    )
                }

                // Bottom action row with compact padding so "Bagikan" never wraps
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isUploading) onDismiss() },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Batal",
                            color = TellmeThemeColors.textSecondary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = {
                            if (!canPublish) return@Button
                            releaseMusicPlayer()
                            val chosenType = if (mediaUri == null && musicUri != null) {
                                StatusMediaType.AUDIO
                            } else {
                                mediaType
                            }
                            onPublish(
                                mediaUri,
                                chosenType,
                                caption.trim(),
                                (trimStartSec * 1000f).toLong(),
                                (trimEndSec * 1000f).toLong(),
                                musicUri,
                                musicTitle,
                                fitMode,
                                muteVideoAudio
                            )
                        },
                        enabled = canPublish,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TellmeSendGreen,
                            contentColor = Color.White,
                            disabledContainerColor = TellmeSendGreen.copy(alpha = 0.35f),
                            disabledContentColor = Color.White.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("status_publish_btn")
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Bagikan",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerSourceTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) TellmeSendGreen.copy(alpha = 0.18f) else TellmeThemeColors.softMint.copy(alpha = 0.65f),
        modifier = modifier
            .heightIn(min = 58.dp)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) TellmeSendGreen else TellmeThemeColors.borderGreen,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) TellmeMintOnline else TellmeSendGreen,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = TellmeThemeColors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

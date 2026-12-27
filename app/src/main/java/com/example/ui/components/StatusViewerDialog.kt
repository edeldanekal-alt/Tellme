package com.example.ui.components

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.example.data.TellmeStatusItem
import com.example.data.UserStatusGroup
import com.example.data.formatStatusTimeAgo
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeMintOnline
import kotlinx.coroutines.delay

@Composable
fun StatusViewerDialog(
    groups: List<UserStatusGroup>,
    initialGroupIndex: Int,
    myUid: String,
    onMarkViewed: (String) -> Unit,
    onDeleteStatus: (TellmeStatusItem) -> Unit,
    onDismiss: () -> Unit
) {
    if (groups.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    var groupIndex by remember(groups.size) {
        mutableIntStateOf(initialGroupIndex.coerceIn(0, (groups.size - 1).coerceAtLeast(0)))
    }
    val safeGroupIndex = groupIndex.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
    val currentGroup = groups[safeGroupIndex]

    var itemIndex by remember(currentGroup.ownerUid) { mutableIntStateOf(0) }
    val safeItemIndex = itemIndex.coerceIn(0, (currentGroup.statuses.size - 1).coerceAtLeast(0))
    val currentItem = currentGroup.statuses.getOrNull(safeItemIndex)

    if (currentItem == null) {
        LaunchedEffect(groups.size) { onDismiss() }
        return
    }

    var isPausedByHold by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isMediaBuffering by remember(currentItem.statusId) {
        mutableStateOf(currentItem.mediaType == StatusMediaType.VIDEO)
    }
    var progress by remember(currentItem.statusId) { mutableFloatStateOf(0f) }
    var videoDurationMs by remember(currentItem.statusId) {
        mutableLongStateOf((currentItem.durationSec.coerceIn(3, 60) * 1000L))
    }
    var videoWidth by remember(currentItem.statusId) { mutableIntStateOf(9) }
    var videoHeight by remember(currentItem.statusId) { mutableIntStateOf(16) }

    var videoPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var musicPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    val isPaused = isPausedByHold || showDeleteConfirm

    fun goNext() {
        if (safeItemIndex < currentGroup.statuses.lastIndex) {
            itemIndex = safeItemIndex + 1
        } else if (safeGroupIndex < groups.lastIndex) {
            groupIndex = safeGroupIndex + 1
            itemIndex = 0
        } else {
            onDismiss()
        }
    }

    fun goPrev() {
        if (safeItemIndex > 0) {
            itemIndex = safeItemIndex - 1
        } else if (safeGroupIndex > 0) {
            val prevGroupIdx = safeGroupIndex - 1
            groupIndex = prevGroupIdx
            itemIndex = groups[prevGroupIdx].statuses.lastIndex.coerceAtLeast(0)
        } else {
            progress = 0f
            runCatching { videoPlayer?.seekTo(0) }
            runCatching { musicPlayer?.seekTo(0) }
        }
    }

    // Mark current status as viewed
    LaunchedEffect(currentItem.statusId) {
        onMarkViewed(currentItem.statusId)
    }

    // Manage background MP3 music player per status item
    DisposableEffect(currentItem.statusId, currentItem.musicUrl) {
        val url = currentItem.musicUrl.trim()
        var created: MediaPlayer? = null
        if (url.isNotBlank()) {
            runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(url)
                    isLooping = true
                    val vol = if (isMuted) 0f else 1f
                    setVolume(vol, vol)
                    setOnPreparedListener { p ->
                        val v = if (isMuted) 0f else 1f
                        p.setVolume(v, v)
                        if (!isPaused) p.start()
                    }
                    setOnErrorListener { _, _, _ -> true }
                    prepareAsync()
                }
                created = mp
                musicPlayer = mp
            }
        }
        onDispose {
            val mp = created
            if (musicPlayer === mp) musicPlayer = null
            runCatching {
                if (mp?.isPlaying == true) mp.stop()
                mp?.release()
            }
        }
    }

    // Sync mute / pause state to video & music players
    LaunchedEffect(isPaused, isMuted, currentItem.hasMusic, videoPlayer, musicPlayer) {
        val vp = videoPlayer
        if (vp != null) {
            runCatching {
                val vVol = if (isMuted || currentItem.hasMusic) 0f else 1f
                vp.setVolume(vVol, vVol)
                if (isPaused) {
                    if (vp.isPlaying) vp.pause()
                } else {
                    if (!vp.isPlaying) vp.start()
                }
            }
        }
        val mp = musicPlayer
        if (mp != null) {
            runCatching {
                val mVol = if (isMuted) 0f else 1f
                mp.setVolume(mVol, mVol)
                if (isPaused) {
                    if (mp.isPlaying) mp.pause()
                } else {
                    if (!mp.isPlaying) mp.start()
                }
            }
        }
    }

    // Clean up video player on exit
    DisposableEffect(Unit) {
        onDispose {
            val vp = videoPlayer
            videoPlayer = null
            runCatching {
                vp?.setSurface(null)
                vp?.release()
            }
        }
    }

    // Auto-advance progress bar ticker
    val effectiveDurationMs = when (currentItem.mediaType) {
        StatusMediaType.PHOTO -> if (currentItem.hasMusic) 15_000L else 6_000L
        StatusMediaType.VIDEO -> videoDurationMs.coerceIn(3_000L, 60_000L)
    }
    LaunchedEffect(currentItem.statusId, isPaused, isMediaBuffering, effectiveDurationMs) {
        if (isPaused) return@LaunchedEffect
        if (currentItem.mediaType == StatusMediaType.VIDEO && isMediaBuffering) return@LaunchedEffect
        val tickMs = 50L
        while (progress < 1f) {
            delay(tickMs)
            val vp = videoPlayer
            if (currentItem.mediaType == StatusMediaType.VIDEO && vp != null) {
                val posOk = runCatching {
                    val dur = vp.duration.toLong().coerceAtLeast(1000L)
                    videoDurationMs = dur
                    progress = (vp.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    true
                }.getOrDefault(false)
                if (!posOk) {
                    progress = (progress + tickMs.toFloat() / effectiveDurationMs.toFloat()).coerceAtMost(1f)
                }
            } else {
                progress = (progress + tickMs.toFloat() / effectiveDurationMs.toFloat()).coerceAtMost(1f)
            }
        }
        goNext()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070E12))
                .pointerInput(currentItem.statusId, safeGroupIndex, safeItemIndex) {
                    detectTapGestures(
                        onPress = {
                            isPausedByHold = true
                            tryAwaitRelease()
                            isPausedByHold = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.30f) {
                                goPrev()
                            } else {
                                goNext()
                            }
                        }
                    )
                }
                .testTag("status_viewer_dialog")
        ) {
            // Media Canvas
            if (currentItem.mediaType == StatusMediaType.PHOTO) {
                AsyncImage(
                    model = currentItem.mediaUrl,
                    contentDescription = currentItem.caption.ifBlank { "Status foto ${currentItem.ownerName}" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val vw = videoWidth.toFloat().coerceAtLeast(1f)
                    val vh = videoHeight.toFloat().coerceAtLeast(1f)
                    val aspect = vw / vh
                    val fitModifier = if (maxWidth / maxHeight > aspect) {
                        Modifier
                            .height(maxHeight)
                            .width(maxHeight * aspect)
                    } else {
                        Modifier
                            .width(maxWidth)
                            .height(maxWidth / aspect)
                    }

                    DisposableEffect(currentItem.statusId) {
                        onDispose {
                            val vp = videoPlayer
                            videoPlayer = null
                            runCatching {
                                vp?.setSurface(null)
                                vp?.release()
                            }
                        }
                    }

                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).apply {
                                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                    private var surface: Surface? = null
                                    override fun onSurfaceTextureAvailable(
                                        st: SurfaceTexture,
                                        width: Int,
                                        height: Int
                                    ) {
                                        val s = Surface(st)
                                        surface = s
                                        val old = videoPlayer
                                        videoPlayer = null
                                        runCatching { old?.setSurface(null); old?.release() }
                                        val mp = MediaPlayer()
                                        videoPlayer = mp
                                        isMediaBuffering = true
                                        runCatching {
                                            mp.setAudioAttributes(
                                                AudioAttributes.Builder()
                                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                                    .build()
                                            )
                                            mp.setDataSource(currentItem.mediaUrl)
                                            mp.setSurface(s)
                                            val vVol = if (isMuted || currentItem.hasMusic) 0f else 1f
                                            mp.setVolume(vVol, vVol)
                                            mp.setOnVideoSizeChangedListener { _, w, h ->
                                                if (w > 0 && h > 0) {
                                                    videoWidth = w
                                                    videoHeight = h
                                                }
                                            }
                                            mp.setOnPreparedListener { p ->
                                                isMediaBuffering = false
                                                if (p.duration > 0) {
                                                    videoDurationMs = p.duration.toLong()
                                                }
                                                if (p.videoWidth > 0 && p.videoHeight > 0) {
                                                    videoWidth = p.videoWidth
                                                    videoHeight = p.videoHeight
                                                }
                                                if (!isPaused) p.start()
                                            }
                                            mp.setOnCompletionListener {
                                                progress = 1f
                                                goNext()
                                            }
                                            mp.setOnErrorListener { _, _, _ ->
                                                isMediaBuffering = false
                                                true
                                            }
                                            mp.prepareAsync()
                                        }
                                    }

                                    override fun onSurfaceTextureSizeChanged(
                                        st: SurfaceTexture,
                                        width: Int,
                                        height: Int
                                    ) = Unit

                                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                        val mp = videoPlayer
                                        videoPlayer = null
                                        runCatching { mp?.setSurface(null); mp?.release() }
                                        runCatching { surface?.release() }
                                        surface = null
                                        return true
                                    }

                                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                                }
                            }
                        },
                        modifier = fitModifier
                    )

                    if (isMediaBuffering) {
                        CircularProgressIndicator(
                            color = TellmeMintOnline,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            // Top gradient scrim
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Bottom gradient scrim + caption
            if (currentItem.caption.isNotBlank() || currentItem.hasMusic) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.80f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (currentItem.hasMusic) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.border(
                                    1.dp,
                                    TellmeMintOnline.copy(alpha = 0.6f),
                                    RoundedCornerShape(99.dp)
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = TellmeMintOnline,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = currentItem.musicTitle.ifBlank { "Musik Status" },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (currentItem.caption.isNotBlank()) {
                            Text(
                                text = currentItem.caption,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = 22.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Segmented progress bars + Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    currentGroup.statuses.forEachIndexed { idx, _ ->
                        val segFill = when {
                            idx < safeItemIndex -> 1f
                            idx == safeItemIndex -> progress.coerceIn(0f, 1f)
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.White.copy(alpha = 0.30f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(segFill)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TellmeUserAvatar(
                        photoUrl = currentGroup.ownerFoto,
                        displayName = currentGroup.ownerName,
                        size = 40.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (currentGroup.ownerUid == myUid) "Status Saya" else currentGroup.ownerName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatStatusTimeAgo(currentItem.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 1
                        )
                    }

                    if (currentItem.hasMusic || currentItem.mediaType == StatusMediaType.VIDEO) {
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("status_viewer_mute_btn")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Nyalakan suara" else "Bisukan suara",
                                tint = Color.White
                            )
                        }
                    }

                    if (currentItem.ownerUid == myUid) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("status_viewer_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus status",
                                tint = Color(0xFFFCA5A5)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("status_viewer_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup status",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Status?") },
            text = { Text("Status ini akan dihapus secara permanen dari profil dan daftar status.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        val toDelete = currentItem
                        onDeleteStatus(toDelete)
                        if (currentGroup.statuses.size <= 1 && groups.size <= 1) {
                            onDismiss()
                        } else if (safeItemIndex >= currentGroup.statuses.lastIndex && safeItemIndex > 0) {
                            itemIndex = safeItemIndex - 1
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text("Hapus", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

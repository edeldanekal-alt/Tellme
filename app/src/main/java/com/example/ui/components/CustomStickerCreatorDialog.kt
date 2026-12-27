package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.CustomStickerItem
import com.example.data.CustomStickerStore
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Composable
fun CustomStickerCreatorDialog(
    onDismiss: () -> Unit,
    onStickerCreated: (CustomStickerItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var isVideo by remember { mutableStateOf(false) }
    var isGif by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var srcWidth by remember { mutableStateOf(0) }
    var srcHeight by remember { mutableStateOf(0) }
    var videoDurationMs by remember { mutableLongStateOf(0L) }
    var trimStartSec by remember { mutableFloatStateOf(0f) }
    var trimEndSec by remember { mutableFloatStateOf(5f) }
    var stickerLabel by remember { mutableStateOf("") }

    // Interactive pan & zoom crop state
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Live video preview state
    var videoPlayer by remember(selectedUri, isVideo) { mutableStateOf<MediaPlayer?>(null) }
    var isVideoPrepared by remember(selectedUri, isVideo) { mutableStateOf(false) }
    var videoPreviewFailed by remember(selectedUri, isVideo) { mutableStateOf(false) }
    var latestTrimStartMs by remember { mutableLongStateOf(0L) }
    var latestTrimEndMs by remember { mutableLongStateOf(5000L) }
    latestTrimStartMs = (trimStartSec * 1000f).toLong().coerceAtLeast(0L)
    latestTrimEndMs = (trimEndSec * 1000f).toLong().coerceAtLeast(latestTrimStartMs + 500L)

    fun resetTransform() {
        zoom = 1f
        panX = 0f
        panY = 0f
    }

    fun handlePickedUri(uri: Uri) {
        selectedUri = uri
        errorMessage = null
        resetTransform()
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        var name = ""
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0).orEmpty()
            }
        }
        val lowerName = name.lowercase(Locale.ROOT)
        isVideo = mime.startsWith("video/") || lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") || lowerName.endsWith(".webm") || lowerName.endsWith(".mov")
        isGif = !isVideo && (mime == "image/gif" || lowerName.endsWith(".gif"))
        if (stickerLabel.isBlank() && name.isNotBlank()) {
            stickerLabel = name.substringBeforeLast('.').take(20)
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    val gifPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    LaunchedEffect(selectedUri, isVideo, isGif) {
        val uri = selectedUri ?: run {
            previewBitmap = null
            srcWidth = 0
            srcHeight = 0
            videoDurationMs = 0L
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            if (isVideo) {
                val retriever = MediaMetadataRetriever()
                var frame: Bitmap? = null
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
                        val t = w; w = h; h = t
                    }
                    frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                runCatching { retriever.release() }
                withContext(Dispatchers.Main) {
                    previewBitmap = frame
                    srcWidth = if (w > 0) w else (frame?.width ?: 0)
                    srcHeight = if (h > 0) h else (frame?.height ?: 0)
                    videoDurationMs = dur
                    val maxSec = max(1f, dur / 1000f)
                    trimStartSec = 0f
                    trimEndSec = min(maxSec, 5f)
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, bounds)
                    }
                }
                val bmp = if (!isGif) {
                    runCatching {
                        var sample = 1
                        val maxDim = max(bounds.outWidth, bounds.outHeight)
                        while (maxDim / sample > 1080) sample *= 2
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        val decoded = context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, opts)
                        }
                        if (decoded != null) {
                            val rot = runCatching {
                                context.contentResolver.openInputStream(uri)?.use { ins ->
                                    when (ExifInterface(ins).getAttributeInt(
                                        ExifInterface.TAG_ORIENTATION,
                                        ExifInterface.ORIENTATION_NORMAL
                                    )) {
                                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                        else -> 0f
                                    }
                                } ?: 0f
                            }.getOrDefault(0f)
                            if (rot != 0f) {
                                val m = Matrix().apply { postRotate(rot) }
                                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also {
                                    if (it !== decoded) decoded.recycle()
                                }
                            } else decoded
                        } else null
                    }.getOrNull()
                } else null
                withContext(Dispatchers.Main) {
                    previewBitmap = bmp
                    srcWidth = if (bmp != null) bmp.width else bounds.outWidth
                    srcHeight = if (bmp != null) bmp.height else bounds.outHeight
                }
            }
        }
    }

    // Refresh fallback frame when trim start changes (only if live MediaPlayer fails)
    LaunchedEffect(trimStartSec, selectedUri, isVideo, videoPreviewFailed) {
        val uri = selectedUri ?: return@LaunchedEffect
        if (!isVideo) return@LaunchedEffect
        val mp = videoPlayer
        if (mp != null && isVideoPrepared && !videoPreviewFailed) {
            runCatching {
                val targetMs = (trimStartSec * 1000f).toInt().coerceAtLeast(0)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    mp.seekTo(targetMs.toLong(), MediaPlayer.SEEK_CLOSEST)
                } else {
                    mp.seekTo(targetMs)
                }
            }
            return@LaunchedEffect
        }
        if (videoPreviewFailed) {
            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                val frame = runCatching {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime((trimStartSec * 1_000_000f).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                runCatching { retriever.release() }
                if (frame != null) {
                    withContext(Dispatchers.Main) { previewBitmap = frame }
                }
            }
        }
    }

    // Loop live video preview smoothly inside [trimStartSec, trimEndSec]
    LaunchedEffect(isVideo, selectedUri, isVideoPrepared, isUploading, videoPreviewFailed) {
        if (!isVideo || !isVideoPrepared || videoPreviewFailed) return@LaunchedEffect
        val mp = videoPlayer ?: return@LaunchedEffect
        if (isUploading) {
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
            delay(90L)
        }
    }

    DisposableEffect(selectedUri, isVideo) {
        onDispose {
            val mp = videoPlayer
            videoPlayer = null
            isVideoPrepared = false
            runCatching {
                mp?.setOnPreparedListener(null)
                mp?.setOnErrorListener(null)
                mp?.setOnCompletionListener(null)
                if (mp?.isPlaying == true) mp.stop()
                mp?.reset()
                mp?.release()
            }
        }
    }

    fun computeCropFractions(): FloatArray {
        val boxW = boxSize.width.toFloat().coerceAtLeast(1f)
        val boxH = boxSize.height.toFloat().coerceAtLeast(1f)
        val imgW = srcWidth.toFloat().coerceAtLeast(1f)
        val imgH = srcHeight.toFloat().coerceAtLeast(1f)

        // ContentScale.Fit base rect inside square box
        val fitScale = min(boxW / imgW, boxH / imgH)
        val drawW = imgW * fitScale * zoom
        val drawH = imgH * fitScale * zoom
        val leftOnBox = (boxW - drawW) / 2f + panX
        val topOnBox = (boxH - drawH) / 2f + panY

        // Square crop window is centered, 82% of box size
        val cropSide = min(boxW, boxH) * 0.82f
        val cropL = (boxW - cropSide) / 2f
        val cropT = (boxH - cropSide) / 2f
        val cropR = cropL + cropSide
        val cropB = cropT + cropSide

        val lFrac = ((cropL - leftOnBox) / drawW).coerceIn(0f, 0.96f)
        val tFrac = ((cropT - topOnBox) / drawH).coerceIn(0f, 0.96f)
        val rFrac = ((cropR - leftOnBox) / drawW).coerceIn(lFrac + 0.04f, 1f)
        val bFrac = ((cropB - topOnBox) / drawH).coerceIn(tFrac + 0.04f, 1f)
        return floatArrayOf(lFrac, tFrac, rFrac, bFrac)
    }

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = TellmeThemeColors.glassCard,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(24.dp))
                .testTag("custom_sticker_creator_dialog")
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
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = TellmeSendGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Buat Stiker Sendiri",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { if (!isUploading) onDismiss() },
                        modifier = Modifier.testTag("custom_sticker_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = TellmeThemeColors.textSecondary
                        )
                    }
                }

                // Picker Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("custom_sticker_pick_media_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = TellmeSendGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Foto / Video",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = TellmeThemeColors.accentDarkOrMint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { gifPicker.launch(arrayOf("image/gif")) },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("custom_sticker_pick_gif_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = null,
                            tint = TellmeSendGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Pilih GIF",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = TellmeThemeColors.accentDarkOrMint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Crop Viewport
                val uri = selectedUri
                if (uri != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E1716))
                            .onSizeChanged { boxSize = it }
                            .pointerInput(uri) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    if (!isUploading) {
                                        zoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                        val maxPan = (boxSize.width * (zoom - 0.5f)).coerceAtLeast(80f)
                                        panX = (panX + pan.x).coerceIn(-maxPan, maxPan)
                                        panY = (panY + pan.y).coerceIn(-maxPan, maxPan)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val imgMod = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoom,
                                scaleY = zoom,
                                translationX = panX,
                                translationY = panY
                            )
                        if (isGif) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Pratinjau GIF",
                                contentScale = ContentScale.Fit,
                                modifier = imgMod
                            )
                        } else if (isVideo && !videoPreviewFailed) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                val vw = srcWidth.toFloat().coerceAtLeast(1f)
                                val vh = srcHeight.toFloat().coerceAtLeast(1f)
                                val boxW = maxWidth
                                val boxH = maxHeight
                                val aspect = vw / vh
                                val fitModifier = if (boxW / boxH > aspect) {
                                    Modifier.height(boxH).width(boxH * aspect)
                                } else {
                                    Modifier.width(boxW).height(boxW / aspect)
                                }

                                AndroidView(
                                    factory = { ctx ->
                                        TextureView(ctx).apply {
                                            isOpaque = false
                                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                                private var attachedSurface: Surface? = null

                                                private fun startPlayer(st: SurfaceTexture) {
                                                    runCatching {
                                                        videoPlayer?.release()
                                                    }
                                                    val surface = Surface(st)
                                                    attachedSurface = surface
                                                    val mp = MediaPlayer()
                                                    videoPlayer = mp
                                                    isVideoPrepared = false
                                                    runCatching {
                                                        mp.setDataSource(ctx, uri)
                                                        mp.setSurface(surface)
                                                        mp.setVolume(0f, 0f)
                                                        mp.isLooping = false
                                                        mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                                                        mp.setOnPreparedListener { prepared ->
                                                            if (srcWidth <= 0 || srcHeight <= 0) {
                                                                if (prepared.videoWidth > 0 && prepared.videoHeight > 0) {
                                                                    srcWidth = prepared.videoWidth
                                                                    srcHeight = prepared.videoHeight
                                                                }
                                                            }
                                                            if (videoDurationMs <= 0L && prepared.duration > 0) {
                                                                videoDurationMs = prepared.duration.toLong()
                                                                val maxS = max(1f, prepared.duration / 1000f)
                                                                trimEndSec = min(maxS, 5f)
                                                            }
                                                            isVideoPrepared = true
                                                            prepared.seekTo(latestTrimStartMs.toInt())
                                                            if (!isUploading) {
                                                                prepared.start()
                                                            }
                                                        }
                                                        mp.setOnCompletionListener { completed ->
                                                            if (!isUploading) {
                                                                runCatching {
                                                                    completed.seekTo(latestTrimStartMs.toInt())
                                                                    completed.start()
                                                                }
                                                            }
                                                        }
                                                        mp.setOnErrorListener { _, _, _ ->
                                                            isVideoPrepared = false
                                                            videoPreviewFailed = true
                                                            true
                                                        }
                                                        mp.prepareAsync()
                                                    }.onFailure {
                                                        isVideoPrepared = false
                                                        videoPreviewFailed = true
                                                    }
                                                }

                                                override fun onSurfaceTextureAvailable(
                                                    surface: SurfaceTexture,
                                                    width: Int,
                                                    height: Int
                                                ) {
                                                    startPlayer(surface)
                                                }

                                                override fun onSurfaceTextureSizeChanged(
                                                    surface: SurfaceTexture,
                                                    width: Int,
                                                    height: Int
                                                ) = Unit

                                                override fun onSurfaceTextureDestroyed(
                                                    surface: SurfaceTexture
                                                ): Boolean {
                                                    val mp = videoPlayer
                                                    videoPlayer = null
                                                    isVideoPrepared = false
                                                    runCatching {
                                                        mp?.setSurface(null)
                                                        mp?.release()
                                                    }
                                                    runCatching { attachedSurface?.release() }
                                                    attachedSurface = null
                                                    return true
                                                }

                                                override fun onSurfaceTextureUpdated(
                                                    surface: SurfaceTexture
                                                ) = Unit
                                            }
                                        }
                                    },
                                    modifier = fitModifier.graphicsLayer(
                                        scaleX = zoom,
                                        scaleY = zoom,
                                        translationX = panX,
                                        translationY = panY
                                    )
                                )
                                if (!isVideoPrepared) {
                                    val bmp = previewBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Pratinjau Video",
                                            contentScale = ContentScale.Fit,
                                            modifier = imgMod
                                        )
                                    } else {
                                        CircularProgressIndicator(color = TellmeSendGreen)
                                    }
                                }
                            }
                        } else {
                            val bmp = previewBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Pratinjau Stiker",
                                    contentScale = ContentScale.Fit,
                                    modifier = imgMod
                                )
                            } else {
                                CircularProgressIndicator(color = TellmeSendGreen)
                            }
                        }

                        // Crop Frame Overlay (82% centered square)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val side = min(size.width, size.height) * 0.82f
                            val left = (size.width - side) / 2f
                            val top = (size.height - side) / 2f
                            val scrim = Color.Black.copy(alpha = 0.45f)
                            drawRect(scrim, Offset.Zero, Size(size.width, top))
                            drawRect(scrim, Offset(0f, top + side), Size(size.width, size.height - (top + side)))
                            drawRect(scrim, Offset(0f, top), Size(left, side))
                            drawRect(scrim, Offset(left + side, top), Size(size.width - (left + side), side))
                            drawRect(
                                color = Color(0xFF5EEAD4),
                                topLeft = Offset(left, top),
                                size = Size(side, side),
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }

                        // Reset crop button
                        Surface(
                            onClick = { resetTransform() },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .testTag("custom_sticker_reset_crop_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset Crop",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Badge type
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TellmeSendGreen.copy(alpha = 0.88f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isVideo) {
                                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = when {
                                        isVideo -> "Video → Stiker Animasi"
                                        isGif -> "GIF Animasi"
                                        else -> "Geser & cubit untuk crop"
                                    },
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Video Trim Slider (max 6 seconds)
                    if (isVideo && videoDurationMs > 500L) {
                        val maxSec = max(1f, videoDurationMs / 1000f)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Potong Durasi (maks 6 dtk)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textSecondary
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1fs – %.1fs", trimStartSec, trimEndSec),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeSendGreen
                                )
                            }
                            RangeSlider(
                                value = trimStartSec..trimEndSec,
                                onValueChange = { range ->
                                    val s = range.start.coerceIn(0f, maxSec - 0.5f)
                                    val e = range.endInclusive.coerceIn(s + 0.5f, min(maxSec, s + 6f))
                                    trimStartSec = s
                                    trimEndSec = e
                                },
                                valueRange = 0f..maxSec,
                                enabled = !isUploading,
                                colors = SliderDefaults.colors(
                                    thumbColor = TellmeSendGreen,
                                    activeTrackColor = TellmeSendGreen
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = stickerLabel,
                        onValueChange = { stickerLabel = it.take(24) },
                        label = { Text("Nama Stiker (opsional)") },
                        singleLine = true,
                        enabled = !isUploading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_sticker_label_input")
                    )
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
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = TellmeSendGreen,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Pilih foto, GIF animasi, atau video",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Mendukung crop kotak 1:1 dan potong video hingga 6 detik",
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeThemeColors.textSecondary
                            )
                        }
                    }
                }

                if (isUploading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Membuat & mengunggah stiker… $uploadProgress%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TellmeSendGreen
                        )
                        LinearProgressIndicator(
                            progress = { (uploadProgress / 100f).coerceIn(0.05f, 1f) },
                            color = TellmeSendGreen,
                            trackColor = TellmeSendGreen.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp))
                        )
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeErrorRed
                    )
                }

                // Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isUploading) onDismiss() },
                        enabled = !isUploading,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Batal", color = TellmeThemeColors.textSecondary, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val activeUri = selectedUri ?: return@Button
                            val fracs = computeCropFractions()
                            isUploading = true
                            uploadProgress = 5
                            errorMessage = null
                            scope.launch {
                                val res = CustomStickerStore.createAndUploadSticker(
                                    context = context,
                                    sourceUri = activeUri,
                                    label = stickerLabel,
                                    cropLeftFrac = fracs[0],
                                    cropTopFrac = fracs[1],
                                    cropRightFrac = fracs[2],
                                    cropBottomFrac = fracs[3],
                                    isVideo = isVideo,
                                    isGif = isGif,
                                    trimStartMs = (trimStartSec * 1000f).toLong(),
                                    trimEndMs = (trimEndSec * 1000f).toLong(),
                                    onProgress = { pct -> uploadProgress = pct }
                                )
                                isUploading = false
                                res.fold(
                                    onSuccess = { created -> onStickerCreated(created) },
                                    onFailure = { err ->
                                        errorMessage = err.message ?: "Gagal membuat stiker."
                                    }
                                )
                            }
                        },
                        enabled = selectedUri != null && !isUploading,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("custom_sticker_save_btn")
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text("Simpan Stiker", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.VideoCompressor
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.delay

/**
 * Lightweight video trim preview dialog:
 * RangeSlider start–end, trimmed duration label, Play/Pause preview, Batal, Kirim.
 * Does NOT load the full video into RAM.
 */
@Composable
fun VideoTrimDialog(
    videoUri: Uri,
    onDismiss: () -> Unit,
    onConfirmTrim: (startMs: Long, endMs: Long) -> Unit
) {
    val context = LocalContext.current
    var totalDurationMs by remember(videoUri) { mutableLongStateOf(0L) }
    var startMs by remember(videoUri) { mutableLongStateOf(0L) }
    var endMs by remember(videoUri) { mutableLongStateOf(0L) }
    var isPlaying by remember(videoUri) { mutableStateOf(false) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(videoUri) {
        val dur = VideoCompressor.getVideoDurationMs(context, videoUri)
        if (dur > 0L) {
            totalDurationMs = dur
            endMs = dur
        }
    }

    LaunchedEffect(isPlaying, startMs, endMs) {
        while (isPlaying) {
            val vv = videoViewRef
            if (vv != null && vv.isPlaying && endMs > startMs && vv.currentPosition >= endMs) {
                vv.pause()
                vv.seekTo(startMs.toInt())
                isPlaying = false
            }
            delay(180L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    val safeMaxMs = totalDurationMs.coerceAtLeast(1000L)
    val selectedDurationSec = ((endMs - startMs).coerceAtLeast(0L) / 1000L).toInt()
    val startLabel = formatMmSs(startMs)
    val endLabel = formatMmSs(endMs)
    val durLabel = formatMmSs((endMs - startMs).coerceAtLeast(0L))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0B141A),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCut,
                            contentDescription = null,
                            tint = TellmeSendGreen
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Potong Video",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("video_trim_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup",
                            tint = Color.White
                        )
                    }
                }

                // Video preview box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(videoUri)
                                setOnPreparedListener { mp ->
                                    if (totalDurationMs <= 0L && mp.duration > 0) {
                                        totalDurationMs = mp.duration.toLong()
                                        endMs = mp.duration.toLong()
                                    }
                                    seekTo(startMs.toInt())
                                }
                                setOnCompletionListener {
                                    isPlaying = false
                                    seekTo(startMs.toInt())
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val vv = videoViewRef ?: return@IconButton
                                if (isPlaying) {
                                    vv.pause()
                                    isPlaying = false
                                } else {
                                    if (vv.currentPosition < startMs || vv.currentPosition >= endMs) {
                                        vv.seekTo(startMs.toInt())
                                    }
                                    vv.start()
                                    isPlaying = true
                                }
                            },
                            modifier = Modifier.testTag("video_trim_play_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Jeda" else "Putar",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                // Trim slider + duration info + actions
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Rentang: $startLabel – $endLabel",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TellmeSendGreen.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "Durasi: $durLabel (${selectedDurationSec}d)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TellmeSendGreen,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    RangeSlider(
                        value = (startMs.toFloat() / safeMaxMs.toFloat()).coerceIn(0f, 1f)..
                            (endMs.toFloat() / safeMaxMs.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { range ->
                            val newStart = (range.start * safeMaxMs).toLong()
                            val newEnd = (range.endInclusive * safeMaxMs).toLong()
                                .coerceAtLeast((newStart + 1000L).coerceAtMost(safeMaxMs))
                            startMs = newStart
                            endMs = newEnd
                            runCatching {
                                if (isPlaying) {
                                    videoViewRef?.pause()
                                    isPlaying = false
                                }
                                videoViewRef?.seekTo(startMs.toInt())
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = TellmeSendGreen,
                            activeTrackColor = TellmeSendGreen,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_trim_slider")
                    )

                    Text(
                        text = "Video hasil potongan otomatis dikompres ringan (streaming, anti force-close).",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("video_trim_cancel_button")
                        ) {
                            Text("Batal", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                onConfirmTrim(startMs, if (endMs > startMs) endMs else safeMaxMs)
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("video_trim_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kirim", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

fun formatMmSs(millis: Long): String {
    val totalSec = (millis.coerceAtLeast(0L) / 1000L).toInt()
    return String.format(java.util.Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
}

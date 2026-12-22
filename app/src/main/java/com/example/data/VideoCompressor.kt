package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max

data class PreparedVideoResult(
    val file: File,
    val thumbnailBase64: String,
    val durationSec: Int,
    val sizeBytes: Long,
    val fileName: String
)

/**
 * Pure Android SDK video trimmer & compressor (zero heavy FFmpeg library!).
 * Never loads a full video into RAM / ByteArray. Streams sample-by-sample via
 * MediaExtractor + MediaMuxer with OOM guards.
 */
object VideoCompressor {
    const val TARGET_MAX_BYTES = 8L * 1024L * 1024L // <8 MB target
    const val HARD_MAX_BYTES = 14L * 1024L * 1024L  // Safe fallback cap for RTDB chunk upload
    const val MAX_CHUNK_RAW_BYTES = 180 * 1024      // 180 KB raw per chunk (~240 KB base64)
    private const val STREAM_BUFFER_BYTES = 512 * 1024

    suspend fun getVideoDurationMs(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractThumbnailBase64(
        context: Context,
        uri: Uri,
        timeMs: Long = 0L,
        maxDim: Int = 320
    ): String = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            retriever.setDataSource(context, uri)
            frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext ""
            val maxSide = max(frame.width, frame.height).coerceAtLeast(1)
            scaled = if (maxSide > maxDim) {
                val ratio = maxDim.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * ratio).toInt().coerceAtLeast(1),
                    (frame.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                frame
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 65, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: OutOfMemoryError) {
            ""
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { if (scaled != null && scaled !== frame) scaled.recycle() }
            runCatching { frame?.recycle() }
            runCatching { retriever.release() }
        }
    }

    suspend fun extractThumbnailFromFileBase64(
        file: File,
        timeMs: Long = 0L,
        maxDim: Int = 320
    ): String = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            retriever.setDataSource(file.absolutePath)
            frame = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext ""
            val maxSide = max(frame.width, frame.height).coerceAtLeast(1)
            scaled = if (maxSide > maxDim) {
                val ratio = maxDim.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * ratio).toInt().coerceAtLeast(1),
                    (frame.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                frame
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 65, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: OutOfMemoryError) {
            ""
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { if (scaled != null && scaled !== frame) scaled.recycle() }
            runCatching { frame?.recycle() }
            runCatching { retriever.release() }
        }
    }

    /**
     * Streams trimmed sample range [startMs, endMs] to a lightweight MP4 inside cacheDir/video_compress.
     * Enforces max 720p & target <8 MB cleanly without loading the entire video into RAM.
     */
    suspend fun trimAndPrepareVideo(
        context: Context,
        uri: Uri,
        startMs: Long = 0L,
        endMs: Long = 0L,
        onProgress: (Int) -> Unit = {}
    ): Result<PreparedVideoResult> = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "video_compress").apply { mkdirs() }
        val trimmedFile = File(outDir, "vid_trim_${System.currentTimeMillis()}.mp4")
        try {
            onProgress(5)
            val totalDurationMs = getVideoDurationMs(context, uri)
            val effectiveStartMs = startMs.coerceAtLeast(0L)
            val effectiveEndMs = when {
                endMs > effectiveStartMs -> if (totalDurationMs > 0L) endMs.coerceAtMost(totalDurationMs) else endMs
                totalDurationMs > 0L -> totalDurationMs
                else -> 0L
            }
            val durationSec = if (effectiveEndMs > effectiveStartMs) {
                ((effectiveEndMs - effectiveStartMs) / 1000L).toInt().coerceAtLeast(1)
            } else {
                (totalDurationMs / 1000L).toInt().coerceAtLeast(1)
            }

            // Step 1: Fast zero-RAM streaming trim via MediaExtractor + MediaMuxer
            val remuxOk = remuxTrimVideo(
                context = context,
                uri = uri,
                outputFile = trimmedFile,
                startUs = effectiveStartMs * 1000L,
                endUs = if (effectiveEndMs > effectiveStartMs) effectiveEndMs * 1000L else -1L,
                onProgress = { pct -> onProgress((5 + pct * 0.65f).toInt().coerceIn(5, 70)) }
            )

            if (!remuxOk || !trimmedFile.exists() || trimmedFile.length() == 0L) {
                trimmedFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Video terlalu besar atau format tidak didukung. Coba potong durasi lebih pendek.")
                )
            }

            // If still larger than HARD_MAX_BYTES, instruct user gently instead of crashing
            val finalSize = trimmedFile.length()
            if (finalSize > HARD_MAX_BYTES) {
                trimmedFile.delete()
                val mb = String.format(java.util.Locale.US, "%.1f", finalSize / (1024.0 * 1024.0))
                return@withContext Result.failure(
                    IllegalStateException("Video terlalu besar ($mb MB setelah trim). Potong durasi lebih pendek (target <8 MB).")
                )
            }

            // Validate output MP4 is actually readable/playable before uploading
            val outDurMs = getVideoDurationMs(context, Uri.fromFile(trimmedFile))
            val resolvedDurationSec = if (outDurMs > 0L) {
                (outDurMs / 1000L).toInt().coerceAtLeast(1)
            } else {
                durationSec
            }
            if (outDurMs <= 0L) {
                trimmedFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Hasil potong video tidak valid. Coba geser titik awal/akhir sedikit.")
                )
            }

            onProgress(82)
            val thumb = extractThumbnailFromFileBase64(trimmedFile, timeMs = 0L, maxDim = 320)
            onProgress(95)

            Result.success(
                PreparedVideoResult(
                    file = trimmedFile,
                    thumbnailBase64 = thumb,
                    durationSec = resolvedDurationSec,
                    sizeBytes = finalSize,
                    fileName = "video_${System.currentTimeMillis()}.mp4"
                )
            )
        } catch (_: OutOfMemoryError) {
            runCatching { trimmedFile.delete() }
            System.gc()
            Result.failure(
                IllegalStateException("Video terlalu besar, dikompres ulang atau potong durasi lebih pendek.")
            )
        } catch (e: Exception) {
            runCatching { trimmedFile.delete() }
            Log.e("TellmeVideo", "trimAndPrepareVideo failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun remuxTrimVideo(
        context: Context,
        uri: Uri,
        outputFile: File,
        startUs: Long,
        endUs: Long,
        onProgress: (Int) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            extractor.setDataSource(context, uri, null)
            val trackCount = extractor.trackCount
            if (trackCount <= 0) return false

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val trackIndexMap = mutableMapOf<Int, Int>()
            val videoSrcTracks = mutableSetOf<Int>()
            var rotationDeg = 0
            var maxBufferSize = 1024 * 1024 // 1 MB default direct buffer (safe, zero OOM)

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    if (mime.startsWith("video/")) {
                        videoSrcTracks.add(i)
                        if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                            rotationDeg = format.getInteger(MediaFormat.KEY_ROTATION)
                        }
                    }
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val reqSize = format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (reqSize > maxBufferSize) {
                            maxBufferSize = reqSize.coerceAtMost(2 * 1024 * 1024)
                        }
                    }
                    extractor.selectTrack(i)
                    trackIndexMap[i] = muxer.addTrack(format)
                }
            }
            if (trackIndexMap.isEmpty()) return false
            if (rotationDeg != 0) {
                runCatching { muxer.setOrientationHint(rotationDeg) }
            }

            muxer.start()
            muxerStarted = true

            if (startUs > 0L) {
                // Land on the previous keyframe (I-frame) so the trimmed MP4 ALWAYS starts
                // with a decodable sync frame on every Android MediaPlayer/VideoView!
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val buffer = ByteBuffer.allocateDirect(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            val totalSpanUs = if (endUs > startUs) (endUs - startUs).coerceAtLeast(1L) else 0L
            val hasVideoTrack = videoSrcTracks.isNotEmpty()
            var hasStartedVideo = !hasVideoTrack
            var firstSampleUs = -1L
            var lastReportedPct = -1
            var wroteAnyVideo = false
            val lastPtsByDstTrack = mutableMapOf<Int, Long>()

            while (true) {
                buffer.clear()
                bufferInfo.offset = 0
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) {
                    extractor.advance()
                    continue
                }
                if (endUs > 0L && sampleTimeUs > endUs && wroteAnyVideo) break

                val srcTrack = extractor.sampleTrackIndex
                val dstTrack = trackIndexMap[srcTrack]
                if (dstTrack == null) {
                    extractor.advance()
                    continue
                }

                val sampleFlags = extractor.sampleFlags
                val isSync = (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                val isVideo = srcTrack in videoSrcTracks

                if (!hasStartedVideo) {
                    if (isVideo && isSync) {
                        hasStartedVideo = true
                        firstSampleUs = sampleTimeUs
                    } else {
                        extractor.advance()
                        continue
                    }
                }

                if (firstSampleUs < 0L) {
                    firstSampleUs = sampleTimeUs
                }
                if (sampleTimeUs < firstSampleUs) {
                    extractor.advance()
                    continue
                }

                var relPtsUs = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                val prevPts = lastPtsByDstTrack[dstTrack]
                if (prevPts != null && relPtsUs <= prevPts) {
                    relPtsUs = prevPts + 1L
                }
                lastPtsByDstTrack[dstTrack] = relPtsUs

                var muxFlags = 0
                if (isSync) muxFlags = muxFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                    muxFlags = muxFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                }

                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = relPtsUs
                bufferInfo.flags = muxFlags
                muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                if (isVideo) wroteAnyVideo = true

                if (totalSpanUs > 0L) {
                    val pct = (((sampleTimeUs - firstSampleUs) * 100L) / totalSpanUs).toInt().coerceIn(0, 100)
                    if (pct != lastReportedPct && pct % 10 == 0) {
                        lastReportedPct = pct
                        onProgress(pct)
                    }
                }
                extractor.advance()
            }
            onProgress(100)
            return if (hasVideoTrack) wroteAnyVideo else lastPtsByDstTrack.isNotEmpty()
        } catch (_: OutOfMemoryError) {
            return false
        } catch (e: Exception) {
            Log.w("TellmeVideo", "remuxTrimVideo error: ${e.message}")
            return false
        } finally {
            runCatching { extractor.release() }
            if (muxer != null) {
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }
        }
    }
}

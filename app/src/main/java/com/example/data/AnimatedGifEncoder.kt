package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin GIF89a encoder with median-cut 256-color palette and NETSCAPE2.0 infinite looping.
 * Used to convert trimmed & cropped video clips into genuine animated stickers locally on-device
 * without relying on fragile server-side video-to-GIF URL transforms.
 */
object AnimatedGifEncoder {

    /**
     * Extracts frames in [trimStartMs, trimEndMs] from [videoUri], crops to the normalized rect,
     * scales to at most [maxSizePx], and encodes a looping animated GIF89a file to [outputFile].
     */
    fun encodeVideoToAnimatedGif(
        context: Context,
        videoUri: Uri,
        outputFile: File,
        cropLeftFrac: Float,
        cropTopFrac: Float,
        cropRightFrac: Float,
        cropBottomFrac: Float,
        trimStartMs: Long,
        trimEndMs: Long,
        maxSizePx: Int = 256,
        fps: Int = 8,
        onProgress: (Int) -> Unit = {}
    ): Result<File> {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        return try {
            retriever.setDataSource(context, videoUri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 3000L
            val startMs = trimStartMs.coerceIn(0L, max(0L, durMs - 400L))
            val rawEndMs = if (trimEndMs > startMs) trimEndMs else min(durMs, startMs + 5000L)
            val endMs = rawEndMs.coerceIn(startMs + 400L, min(durMs, startMs + 6000L))
            val spanMs = (endMs - startMs).coerceAtLeast(400L)

            val safeFps = fps.coerceIn(4, 12)
            val frameCount = ((spanMs / 1000.0) * safeFps).roundToInt().coerceIn(4, 32)
            val stepMs = if (frameCount > 1) spanMs.toDouble() / (frameCount - 1).toDouble() else 0.0
            val delayCs = ((spanMs / frameCount.toDouble()) / 10.0).roundToInt().coerceIn(6, 25)

            val l = cropLeftFrac.coerceIn(0f, 0.96f)
            val t = cropTopFrac.coerceIn(0f, 0.96f)
            val r = cropRightFrac.coerceIn(l + 0.04f, 1f)
            val b = cropBottomFrac.coerceIn(t + 0.04f, 1f)

            val videoW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val videoH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dispW = if (rot == 90 || rot == 270) videoH else videoW
            val dispH = if (rot == 90 || rot == 270) videoW else videoH
            val reqMax = max(maxSizePx * 2, 480)
            val (scaledReqW, scaledReqH) = if (dispW > 0 && dispH > 0) {
                val scale = min(1f, reqMax.toFloat() / max(dispW, dispH).toFloat())
                max(16, (dispW * scale).roundToInt()) to max(16, (dispH * scale).roundToInt())
            } else {
                0 to 0
            }

            for (i in 0 until frameCount) {
                val timeUs = ((startMs + i * stepMs).toLong().coerceIn(startMs, endMs)) * 1000L
                val raw = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && scaledReqW > 0 && scaledReqH > 0) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            scaledReqW,
                            scaledReqH
                        )
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    }
                } catch (_: Throwable) {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } ?: continue

                val cropped = cropAndScaleSquare(raw, l, t, r, b, maxSizePx)
                if (cropped !== raw) raw.recycle()
                frames.add(cropped)
                onProgress((5 + ((i + 1) * 45f / frameCount)).roundToInt().coerceIn(5, 50))
            }

            if (frames.isEmpty()) {
                return Result.failure(IllegalStateException("Tidak dapat mengambil frame dari video."))
            }

            val width = frames[0].width
            val height = frames[0].height
            val normalizedFrames = frames.map { bmp ->
                if (bmp.width == width && bmp.height == height) {
                    bmp
                } else {
                    Bitmap.createScaledBitmap(bmp, width, height, true)
                }
            }

            outputFile.parentFile?.mkdirs()
            val palette = buildMedianCutPalette(normalizedFrames)
            val colorLookup = HashMap<Int, Int>(4096)

            FileOutputStream(outputFile).buffered(32 * 1024).use { out ->
                writeHeaderAndGlobalPalette(out, width, height, palette)
                writeNetscapeLoopExtension(out)
                normalizedFrames.forEachIndexed { idx, bmp ->
                    val pixels = IntArray(width * height)
                    bmp.getPixels(pixels, 0, width, 0, 0, width, height)
                    val indices = ByteArray(width * height)
                    for (p in pixels.indices) {
                        val rgbKey = (pixels[p] and 0x00FFFFFF)
                        val quantKey = ((rgbKey shr 19 and 0x1F) shl 10) or
                            ((rgbKey shr 11 and 0x1F) shl 5) or
                            (rgbKey shr 3 and 0x1F)
                        var ci = colorLookup[quantKey]
                        if (ci == null) {
                            val pr = (rgbKey shr 16) and 0xFF
                            val pg = (rgbKey shr 8) and 0xFF
                            val pb = rgbKey and 0xFF
                            ci = nearestPaletteIndex(palette, pr, pg, pb)
                            colorLookup[quantKey] = ci
                        }
                        indices[p] = ci.toByte()
                    }
                    writeGraphicControlExtension(out, delayCs)
                    writeImageDescriptorAndLzw(out, width, height, indices)
                    onProgress((50 + ((idx + 1) * 20f / normalizedFrames.size)).roundToInt().coerceIn(50, 70))
                }
                out.write(0x3B) // GIF Trailer
                out.flush()
            }

            if (outputFile.length() <= 100L) {
                runCatching { outputFile.delete() }
                return Result.failure(IllegalStateException("Hasil stiker animasi kosong."))
            }
            Result.success(outputFile)
        } catch (e: OutOfMemoryError) {
            System.gc()
            runCatching { outputFile.delete() }
            Result.failure(IllegalStateException("Memori tidak cukup untuk memproses video stiker."))
        } catch (e: Exception) {
            runCatching { outputFile.delete() }
            Result.failure(e)
        } finally {
            frames.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
            runCatching { retriever.release() }
        }
    }

    private fun cropAndScaleSquare(
        src: Bitmap,
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        maxSizePx: Int
    ): Bitmap {
        val x = (l * src.width).roundToInt().coerceIn(0, max(0, src.width - 1))
        val y = (t * src.height).roundToInt().coerceIn(0, max(0, src.height - 1))
        val w = ((r - l) * src.width).roundToInt().coerceIn(1, src.width - x)
        val h = ((b - t) * src.height).roundToInt().coerceIn(1, src.height - y)
        val cropped = if (x == 0 && y == 0 && w == src.width && h == src.height) {
            src
        } else {
            Bitmap.createBitmap(src, x, y, w, h)
        }
        val maxSide = max(cropped.width, cropped.height)
        val scale = maxSizePx.toFloat() / maxSide.toFloat()
        val result = if (scale < 1f) {
            val tw = max(16, (cropped.width * scale).roundToInt())
            val th = max(16, (cropped.height * scale).roundToInt())
            Bitmap.createScaledBitmap(cropped, tw, th, true)
        } else {
            cropped
        }
        if (cropped !== src && cropped !== result) cropped.recycle()
        return result
    }

    private class ColorBox(val samples: IntArray, val start: Int, val end: Int) {
        var rMin = 255; var rMax = 0
        var gMin = 255; var gMax = 0
        var bMin = 255; var bMax = 0

        init {
            for (i in start until end) {
                val c = samples[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                if (r < rMin) rMin = r; if (r > rMax) rMax = r
                if (g < gMin) gMin = g; if (g > gMax) gMax = g
                if (b < bMin) bMin = b; if (b > bMax) bMax = b
            }
        }

        val rRange get() = rMax - rMin
        val gRange get() = gMax - gMin
        val bRange get() = bMax - bMin
        val maxRange get() = max(rRange, max(gRange, bRange))
        val count get() = end - start

        fun averageColor(): Int {
            if (count <= 0) return 0
            var rs = 0L; var gs = 0L; var bs = 0L
            for (i in start until end) {
                val c = samples[i]
                rs += (c shr 16) and 0xFF
                gs += (c shr 8) and 0xFF
                bs += c and 0xFF
            }
            val r = (rs / count).toInt().coerceIn(0, 255)
            val g = (gs / count).toInt().coerceIn(0, 255)
            val b = (bs / count).toInt().coerceIn(0, 255)
            return (r shl 16) or (g shl 8) or b
        }

        fun split(): Pair<ColorBox, ColorBox> {
            val channelShift = when {
                rRange >= gRange && rRange >= bRange -> 16
                gRange >= bRange -> 8
                else -> 0
            }
            // Bucket sort samples along the widest channel (fast O(n) median cut)
            val buckets = IntArray(256)
            for (i in start until end) {
                buckets[(samples[i] shr channelShift) and 0xFF]++
            }
            val half = count / 2
            var acc = 0
            var pivotVal = 127
            for (v in 0..255) {
                acc += buckets[v]
                if (acc >= half) {
                    pivotVal = v
                    break
                }
            }
            var lo = start
            var hi = end - 1
            while (lo <= hi) {
                while (lo <= hi && ((samples[lo] shr channelShift) and 0xFF) <= pivotVal) lo++
                while (lo <= hi && ((samples[hi] shr channelShift) and 0xFF) > pivotVal) hi--
                if (lo < hi) {
                    val tmp = samples[lo]; samples[lo] = samples[hi]; samples[hi] = tmp
                    lo++; hi--
                }
            }
            val mid = lo.coerceIn(start + 1, end - 1)
            return ColorBox(samples, start, mid) to ColorBox(samples, mid, end)
        }
    }

    private fun buildMedianCutPalette(frames: List<Bitmap>): IntArray {
        val sampleFrames = if (frames.size <= 6) {
            frames
        } else {
            val step = frames.size.toFloat() / 6f
            (0 until 6).map { frames[(it * step).toInt().coerceIn(0, frames.lastIndex)] }
        }
        val collected = ArrayList<Int>(16384)
        sampleFrames.forEach { bmp ->
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            val stride = max(1, px.size / 2500)
            var i = 0
            while (i < px.size) {
                collected.add(px[i] and 0x00FFFFFF)
                i += stride
            }
        }
        if (collected.isEmpty()) {
            return IntArray(256) { 0 }
        }
        val arr = collected.toIntArray()
        val boxes = mutableListOf(ColorBox(arr, 0, arr.size))
        while (boxes.size < 256) {
            val idx = boxes.indices.maxByOrNull { i ->
                val b = boxes[i]
                if (b.count < 2 || b.maxRange <= 0) -1 else b.maxRange * 1000 + b.count
            } ?: break
            val target = boxes[idx]
            if (target.count < 2 || target.maxRange <= 0) break
            val (a, b) = target.split()
            boxes[idx] = a
            boxes.add(b)
        }
        val palette = IntArray(256)
        boxes.forEachIndexed { i, box ->
            if (i < 256) palette[i] = box.averageColor()
        }
        return palette
    }

    private fun nearestPaletteIndex(palette: IntArray, r: Int, g: Int, b: Int): Int {
        var bestIdx = 0
        var bestDist = Int.MAX_VALUE
        for (i in palette.indices) {
            val c = palette[i]
            val dr = r - ((c shr 16) and 0xFF)
            val dg = g - ((c shr 8) and 0xFF)
            val db = b - (c and 0xFF)
            val dist = dr * dr + dg * dg + db * db
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
                if (dist == 0) break
            }
        }
        return bestIdx
    }

    private fun writeHeaderAndGlobalPalette(out: OutputStream, width: Int, height: Int, palette: IntArray) {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShortLE(out, width)
        writeShortLE(out, height)
        // GCT flag = 1, Color resolution = 7 (8-bit), Sort = 0, GCT size = 7 (256 colors) -> 0xF7
        out.write(0xF7)
        out.write(0x00) // Background color index
        out.write(0x00) // Pixel aspect ratio
        for (i in 0 until 256) {
            val c = palette[i]
            out.write((c shr 16) and 0xFF)
            out.write((c shr 8) and 0xFF)
            out.write(c and 0xFF)
        }
    }

    private fun writeNetscapeLoopExtension(out: OutputStream) {
        out.write(0x21)
        out.write(0xFF)
        out.write(0x0B)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(0x03)
        out.write(0x01)
        writeShortLE(out, 0) // 0 = loop forever
        out.write(0x00)
    }

    private fun writeGraphicControlExtension(out: OutputStream, delayCs: Int) {
        out.write(0x21)
        out.write(0xF9)
        out.write(0x04)
        out.write(0x04) // disposal = 1 (do not dispose), no user input, no transparency
        writeShortLE(out, delayCs)
        out.write(0x00)
        out.write(0x00)
    }

    private fun writeImageDescriptorAndLzw(out: OutputStream, width: Int, height: Int, pixels: ByteArray) {
        out.write(0x2C)
        writeShortLE(out, 0) // left
        writeShortLE(out, 0) // top
        writeShortLE(out, width)
        writeShortLE(out, height)
        out.write(0x00) // no local color table

        val minCodeSize = 8
        out.write(minCodeSize)
        val compressed = lzwEncode(pixels, minCodeSize)
        var offset = 0
        while (offset < compressed.size) {
            val len = min(255, compressed.size - offset)
            out.write(len)
            out.write(compressed, offset, len)
            offset += len
        }
        out.write(0x00) // Block terminator
    }

    private fun writeShortLE(out: OutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    private fun lzwEncode(pixels: ByteArray, minCodeSize: Int): ByteArray {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = eoiCode + 1
        val maxTableSize = 4096

        val hashKeys = IntArray(8192) { -1 }
        val hashVals = IntArray(8192)

        val outBytes = ByteArrayOutputStream(max(1024, pixels.size / 2))
        var bitAcc = 0
        var bitCount = 0

        fun emit(code: Int) {
            bitAcc = bitAcc or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                outBytes.write(bitAcc and 0xFF)
                bitAcc = bitAcc ushr 8
                bitCount -= 8
            }
        }

        fun resetTable() {
            hashKeys.fill(-1)
            codeSize = minCodeSize + 1
            nextCode = eoiCode + 1
        }

        emit(clearCode)
        var prefix = pixels[0].toInt() and 0xFF
        for (i in 1 until pixels.size) {
            val k = pixels[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            var slot = ((key * 2654435761L).toInt() ushr 19) and 8191
            var found = false
            while (hashKeys[slot] != -1) {
                if (hashKeys[slot] == key) {
                    prefix = hashVals[slot]
                    found = true
                    break
                }
                slot = (slot + 1) and 8191
            }
            if (!found) {
                emit(prefix)
                if (nextCode < maxTableSize) {
                    hashKeys[slot] = key
                    hashVals[slot] = nextCode
                    nextCode++
                    // Increase bit width right after assigning the code that overflows the current width
                    if (nextCode - 1 == (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                    }
                } else {
                    emit(clearCode)
                    resetTable()
                }
                prefix = k
            }
        }
        emit(prefix)
        emit(eoiCode)
        if (bitCount > 0) {
            outBytes.write(bitAcc and 0xFF)
        }
        return outBytes.toByteArray()
    }
}

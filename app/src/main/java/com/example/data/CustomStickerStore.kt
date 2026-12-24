package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class CustomStickerItem(
    val id: String,
    val label: String,
    val mediaUrl: String,
    val localPath: String = "",
    val isAnimated: Boolean = false,
    val isVideoSource: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val displayModel: Any
        get() {
            val local = localPath.takeIf { it.isNotBlank() }?.let { File(it) }
            return when {
                local != null && local.exists() && local.length() > 0L -> local
                mediaUrl.startsWith("https://", ignoreCase = true) || mediaUrl.startsWith("http://", ignoreCase = true) -> mediaUrl
                else -> mediaUrl
            }
        }
}

/**
 * Persists user-created stickers (static cropped images, animated GIFs, and video-to-GIF stickers)
 * locally in filesDir/custom_stickers and uploads them to Cloudinary unsigned storage so both
 * sender and receiver render the exact same cropped/animated sticker.
 */
object CustomStickerStore {
    private const val DIR_NAME = "custom_stickers"
    private const val INDEX_FILE = "stickers.json"
    private const val MAX_IMAGE_STICKER_PX = 384

    val updates = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }
    private fun indexFile(context: Context): File = File(dir(context), INDEX_FILE)

    suspend fun loadAll(context: Context): List<CustomStickerItem> = withContext(Dispatchers.IO) {
        val file = indexFile(context)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val url = obj.optString("mediaUrl").trim()
                    val local = obj.optString("localPath").trim()
                    if (id.isNotBlank() && (url.isNotBlank() || local.isNotBlank())) {
                        add(
                            CustomStickerItem(
                                id = id,
                                label = obj.optString("label").ifBlank { "Stiker" },
                                mediaUrl = url,
                                localPath = local,
                                isAnimated = obj.optBoolean("isAnimated", false),
                                isVideoSource = obj.optBoolean("isVideoSource", false),
                                createdAt = obj.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    private suspend fun saveAll(context: Context, list: List<CustomStickerItem>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("label", item.label)
                    put("mediaUrl", item.mediaUrl)
                    put("localPath", item.localPath)
                    put("isAnimated", item.isAnimated)
                    put("isVideoSource", item.isVideoSource)
                    put("createdAt", item.createdAt)
                }
            )
        }
        indexFile(context).writeText(arr.toString())
        updates.tryEmit(Unit)
    }

    suspend fun deleteSticker(context: Context, stickerId: String): List<CustomStickerItem> =
        withContext(Dispatchers.IO) {
            val current = loadAll(context)
            val removed = current.firstOrNull { it.id == stickerId }
            if (removed != null && removed.localPath.isNotBlank()) {
                runCatching { File(removed.localPath).delete() }
            }
            val updated = current.filterNot { it.id == stickerId }
            saveAll(context, updated)
            updated
        }

    /**
     * Saves a custom sticker sent by another user (or yourself) into this device's permanent
     * Tellme sticker collection (`filesDir/custom_stickers/`). Returns success with the saved item.
     */
    suspend fun saveReceivedSticker(
        context: Context,
        stickerId: String,
        label: String,
        mediaUrl: String,
        isAnimated: Boolean
    ): Result<CustomStickerItem> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = mediaUrl.trim()
            if (cleanUrl.isBlank()) {
                return@withContext Result.failure(IllegalStateException("URL stiker kosong."))
            }
            val existingList = loadAll(context)
            val already = existingList.firstOrNull {
                it.mediaUrl == cleanUrl || (stickerId.isNotBlank() && it.id == stickerId)
            }
            if (already != null) {
                val localOk = already.localPath.isNotBlank() && File(already.localPath).let { it.exists() && it.length() > 0L }
                if (localOk) {
                    return@withContext Result.success(already)
                }
            }
            val urlPath = cleanUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            val ext = when {
                isAnimated || urlPath.endsWith(".gif") -> "gif"
                urlPath.endsWith(".webp") -> "webp"
                urlPath.endsWith(".jpg") || urlPath.endsWith(".jpeg") -> "jpg"
                else -> "png"
            }
            val safeId = stickerId.takeIf { it.isNotBlank() }
                ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                ?.take(48)
                ?: "stk_saved_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}"
            val targetDir = dir(context)
            val downloadRes = CloudinaryUploader.downloadUrlToFile(
                context = context,
                url = cleanUrl,
                targetDir = targetDir,
                cacheKey = safeId,
                fileName = "$safeId.$ext"
            )
            val savedFile = downloadRes.getOrElse { return@withContext Result.failure(it) }
            val safeLabel = label.trim().ifBlank { "Stiker" }.take(24)
            val item = CustomStickerItem(
                id = safeId,
                label = safeLabel,
                mediaUrl = cleanUrl,
                localPath = savedFile.absolutePath,
                isAnimated = isAnimated || ext == "gif",
                isVideoSource = false,
                createdAt = System.currentTimeMillis()
            )
            val updated = listOf(item) + existingList.filterNot { it.id == safeId || it.mediaUrl == cleanUrl }
            saveAll(context, updated)
            Result.success(item)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Copies a selected device audio ringtone (.mp3/.ogg/.wav) permanently into internal storage.
     */
    suspend fun copyRingtoneToInternal(
        context: Context,
        uri: Uri,
        isForCall: Boolean
    ): Result<CustomRingtoneItem> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = "Ringtone"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val raw = c.getString(idx).orEmpty().trim()
                        if (raw.isNotBlank()) displayName = raw
                    }
                }
            }
            val lower = displayName.lowercase(Locale.ROOT)
            val mime = resolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
            val ext = when {
                lower.endsWith(".mp3") || mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                lower.endsWith(".ogg") || mime.contains("ogg") -> "ogg"
                lower.endsWith(".wav") || mime.contains("wav") -> "wav"
                else -> return@withContext Result.failure(
                    IllegalArgumentException("Format harus MP3, OGG, atau WAV.")
                )
            }
            val targetDir = File(context.filesDir, "custom_ringtones").apply { mkdirs() }
            val id = "custom_${if (isForCall) "call" else "msg"}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
            val outFile = File(targetDir, "$id.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > 15L * 1024L * 1024L) {
                            throw IllegalStateException("Ukuran ringtone maksimal 15 MB.")
                        }
                        output.write(buf, 0, n)
                    }
                    output.flush()
                }
            } ?: return@withContext Result.failure(IllegalStateException("File audio tidak dapat dibaca."))
            if (outFile.length() <= 0L) {
                runCatching { outFile.delete() }
                return@withContext Result.failure(IllegalStateException("File audio kosong."))
            }
            val cleanLabel = displayName.substringBeforeLast('.').trim().ifBlank { "Nada Kustom" }.take(28)
            Result.success(
                CustomRingtoneItem(
                    id = id,
                    name = cleanLabel,
                    filePath = outFile.absolutePath,
                    isForCall = isForCall
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Creates a cropped custom sticker from an image, animated GIF, or video URI,
     * uploads it to Cloudinary unsigned storage, persists it locally, and returns it.
     */
    suspend fun createAndUploadSticker(
        context: Context,
        sourceUri: Uri,
        label: String,
        cropLeftFrac: Float,
        cropTopFrac: Float,
        cropRightFrac: Float,
        cropBottomFrac: Float,
        isVideo: Boolean,
        isGif: Boolean,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        onProgress: (Int) -> Unit = {}
    ): Result<CustomStickerItem> = withContext(Dispatchers.IO) {
        val stickerId = "stk_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}"
        val safeLabel = label.trim().ifBlank { "Stiker Kustom" }.take(24)
        var tempUploadFile: File? = null
        try {
            val l = cropLeftFrac.coerceIn(0f, 0.98f)
            val t = cropTopFrac.coerceIn(0f, 0.98f)
            val r = cropRightFrac.coerceIn(l + 0.02f, 1f)
            val b = cropBottomFrac.coerceIn(t + 0.02f, 1f)

            if (isVideo) {
                // Retrieve video dimensions & duration
                var srcW = 0
                var srcH = 0
                var durMs = 0L
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(context, sourceUri)
                    srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rot == 90 || rot == 270) {
                        val tmp = srcW; srcW = srcH; srcH = tmp
                    }
                    durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                }
                runCatching { retriever.release() }

                val rawSize = queryFileSize(context, sourceUri)
                val safeEndMs = if (trimEndMs > trimStartMs) trimEndMs else min(durMs.takeIf { it > 0L } ?: 5000L, 6000L)
                val clippedEndMs = min(safeEndMs, trimStartMs + 6000L)

                val uploadFile: File
                val alreadyTrimmed: Boolean
                if (rawSize > 14L * 1024L * 1024L) {
                    val trimRes = VideoCompressor.trimAndPrepareVideo(context, sourceUri, trimStartMs, clippedEndMs)
                    val prepared = trimRes.getOrElse { return@withContext Result.failure(it) }
                    uploadFile = prepared.file
                    tempUploadFile = prepared.file
                    alreadyTrimmed = true
                } else {
                    val copied = copyUriToFile(context, sourceUri, "$stickerId.mp4")
                        ?: return@withContext Result.failure(IllegalStateException("Video tidak dapat dibaca."))
                    uploadFile = copied
                    tempUploadFile = copied
                    alreadyTrimmed = false
                }

                val upRes = CloudinaryUploader.uploadFile(
                    file = uploadFile,
                    fileName = "$stickerId.mp4",
                    mimeType = "video/mp4",
                    uploadId = stickerId,
                    onProgress = onProgress
                )
                val secureUrl = upRes.getOrElse { return@withContext Result.failure(it) }
                val stickerUrl = buildCloudinaryVideoStickerUrl(
                    secureUrl = secureUrl,
                    srcWidth = srcW,
                    srcHeight = srcH,
                    leftFrac = l,
                    topFrac = t,
                    rightFrac = r,
                    bottomFrac = b,
                    startSec = if (alreadyTrimmed) 0.0 else trimStartMs / 1000.0,
                    endSec = if (alreadyTrimmed) ((clippedEndMs - trimStartMs).coerceAtLeast(500L) / 1000.0) else clippedEndMs / 1000.0
                )
                val localAnimatedPath = runCatching {
                    CloudinaryUploader.downloadUrlToFile(
                        context = context,
                        url = stickerUrl,
                        targetDir = dir(context),
                        cacheKey = stickerId,
                        fileName = "$stickerId.gif"
                    ).getOrNull()?.absolutePath.orEmpty()
                }.getOrDefault("")
                val item = CustomStickerItem(
                    id = stickerId,
                    label = safeLabel,
                    mediaUrl = stickerUrl,
                    localPath = localAnimatedPath,
                    isAnimated = true,
                    isVideoSource = true
                )
                val all = listOf(item) + loadAll(context).filterNot { it.id == stickerId }
                saveAll(context, all)
                return@withContext Result.success(item)
            }

            if (isGif) {
                val copied = copyUriToFile(context, sourceUri, "$stickerId.gif")
                    ?: return@withContext Result.failure(IllegalStateException("File GIF tidak dapat dibaca."))
                tempUploadFile = copied
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(copied.absolutePath, bounds)
                val srcW = bounds.outWidth
                val srcH = bounds.outHeight

                val upRes = CloudinaryUploader.uploadFile(
                    file = copied,
                    fileName = "$stickerId.gif",
                    mimeType = "image/gif",
                    uploadId = stickerId,
                    onProgress = onProgress
                )
                val secureUrl = upRes.getOrElse { return@withContext Result.failure(it) }
                val stickerUrl = buildCloudinaryImageCropUrl(
                    secureUrl = secureUrl,
                    srcWidth = srcW,
                    srcHeight = srcH,
                    leftFrac = l,
                    topFrac = t,
                    rightFrac = r,
                    bottomFrac = b
                )
                val localGifPath = runCatching {
                    CloudinaryUploader.downloadUrlToFile(
                        context = context,
                        url = stickerUrl,
                        targetDir = dir(context),
                        cacheKey = stickerId,
                        fileName = "$stickerId.gif"
                    ).getOrNull()?.absolutePath.orEmpty()
                }.getOrDefault("")
                val item = CustomStickerItem(
                    id = stickerId,
                    label = safeLabel,
                    mediaUrl = stickerUrl,
                    localPath = localGifPath,
                    isAnimated = true,
                    isVideoSource = false
                )
                val all = listOf(item) + loadAll(context).filterNot { it.id == stickerId }
                saveAll(context, all)
                return@withContext Result.success(item)
            }

            // Static image (JPG / PNG / WebP) -> crop locally into crisp 384x384 PNG
            val bitmap = decodeOrientedBitmap(context, sourceUri)
                ?: return@withContext Result.failure(IllegalStateException("Gambar tidak dapat dibaca."))
            val x = (l * bitmap.width).roundToInt().coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
            val y = (t * bitmap.height).roundToInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
            val w = ((r - l) * bitmap.width).roundToInt().coerceIn(1, bitmap.width - x)
            val h = ((b - t) * bitmap.height).roundToInt().coerceIn(1, bitmap.height - y)
            val cropped = Bitmap.createBitmap(bitmap, x, y, w, h)
            if (cropped !== bitmap) bitmap.recycle()

            val scale = MAX_IMAGE_STICKER_PX.toFloat() / max(cropped.width, cropped.height).toFloat()
            val finalBmp = if (scale < 1f) {
                val tw = (cropped.width * scale).roundToInt().coerceAtLeast(1)
                val th = (cropped.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(cropped, tw, th, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            val localFile = File(dir(context), "$stickerId.png")
            FileOutputStream(localFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                fos.flush()
            }
            finalBmp.recycle()

            val upRes = CloudinaryUploader.uploadFile(
                file = localFile,
                fileName = "$stickerId.png",
                mimeType = "image/png",
                uploadId = stickerId,
                onProgress = onProgress
            )
            val secureUrl = upRes.getOrElse {
                runCatching { localFile.delete() }
                return@withContext Result.failure(it)
            }
            val item = CustomStickerItem(
                id = stickerId,
                label = safeLabel,
                mediaUrl = secureUrl,
                localPath = localFile.absolutePath,
                isAnimated = false,
                isVideoSource = false
            )
            val all = listOf(item) + loadAll(context).filterNot { it.id == stickerId }
            saveAll(context, all)
            Result.success(item)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempUploadFile?.let { f ->
                if (f.parentFile?.name != DIR_NAME) {
                    runCatching { f.delete() }
                }
            }
        }
    }

    private fun buildCloudinaryImageCropUrl(
        secureUrl: String,
        srcWidth: Int,
        srcHeight: Int,
        leftFrac: Float,
        topFrac: Float,
        rightFrac: Float,
        bottomFrac: Float
    ): String {
        val marker = "/image/upload/"
        val idx = secureUrl.indexOf(marker)
        if (idx < 0) return secureUrl
        val prefix = secureUrl.substring(0, idx + marker.length)
        val suffix = secureUrl.substring(idx + marker.length)
        val transform = if (srcWidth > 0 && srcHeight > 0) {
            val x = (leftFrac * srcWidth).roundToInt().coerceIn(0, max(0, srcWidth - 1))
            val y = (topFrac * srcHeight).roundToInt().coerceIn(0, max(0, srcHeight - 1))
            val w = ((rightFrac - leftFrac) * srcWidth).roundToInt().coerceIn(1, srcWidth - x)
            val h = ((bottomFrac - topFrac) * srcHeight).roundToInt().coerceIn(1, srcHeight - y)
            "c_crop,x_$x,y_$y,w_$w,h_$h/w_320,h_320,c_limit,q_auto"
        } else {
            val fw = String.format(Locale.US, "%.3f", (rightFrac - leftFrac).coerceIn(0.05f, 1f))
            val fh = String.format(Locale.US, "%.3f", (bottomFrac - topFrac).coerceIn(0.05f, 1f))
            val fx = String.format(Locale.US, "%.3f", leftFrac.coerceIn(0f, 0.95f))
            val fy = String.format(Locale.US, "%.3f", topFrac.coerceIn(0f, 0.95f))
            "c_crop,x_$fx,y_$fy,w_$fw,h_$fh/w_320,h_320,c_limit,q_auto"
        }
        return "$prefix$transform/$suffix"
    }

    private fun buildCloudinaryVideoStickerUrl(
        secureUrl: String,
        srcWidth: Int,
        srcHeight: Int,
        leftFrac: Float,
        topFrac: Float,
        rightFrac: Float,
        bottomFrac: Float,
        startSec: Double,
        endSec: Double
    ): String {
        val marker = "/video/upload/"
        val idx = secureUrl.indexOf(marker)
        if (idx < 0) return secureUrl
        val prefix = secureUrl.substring(0, idx + marker.length)
        val suffixRaw = secureUrl.substring(idx + marker.length).substringBefore('?').substringBefore('#')
        val dotIdx = suffixRaw.lastIndexOf('.')
        val slashIdx = suffixRaw.lastIndexOf('/')
        val withoutExt = if (dotIdx > slashIdx) suffixRaw.substring(0, dotIdx) else suffixRaw
        val so = String.format(Locale.US, "%.2f", startSec.coerceAtLeast(0.0))
        val eo = String.format(Locale.US, "%.2f", endSec.coerceAtLeast(startSec + 0.5))
        val cropPart = if (srcWidth > 0 && srcHeight > 0) {
            val x = (leftFrac * srcWidth).roundToInt().coerceIn(0, max(0, srcWidth - 1))
            val y = (topFrac * srcHeight).roundToInt().coerceIn(0, max(0, srcHeight - 1))
            val w = ((rightFrac - leftFrac) * srcWidth).roundToInt().coerceIn(1, srcWidth - x)
            val h = ((bottomFrac - topFrac) * srcHeight).roundToInt().coerceIn(1, srcHeight - y)
            "c_crop,x_$x,y_$y,w_$w,h_$h"
        } else {
            val fw = String.format(Locale.US, "%.3f", (rightFrac - leftFrac).coerceIn(0.05f, 1f))
            val fh = String.format(Locale.US, "%.3f", (bottomFrac - topFrac).coerceIn(0.05f, 1f))
            val fx = String.format(Locale.US, "%.3f", leftFrac.coerceIn(0f, 0.95f))
            val fy = String.format(Locale.US, "%.3f", topFrac.coerceIn(0f, 0.95f))
            "c_crop,x_$fx,y_$fy,w_$fw,h_$fh"
        }
        return "${prefix}so_$so,eo_$eo/$cropPart/w_288,h_288,c_limit,fps_10,q_auto/$withoutExt.gif"
    }

    private fun copyUriToFile(context: Context, uri: Uri, fileName: String): File? {
        return runCatching {
            val out = File(context.cacheDir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(out).use { fos ->
                    input.copyTo(fos, 32 * 1024)
                    fos.flush()
                }
            } ?: return null
            if (out.length() > 0L) out else null
        }.getOrNull()
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun decodeOrientedBitmap(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            while (maxDim / sample > 1440) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val rotation = runCatching {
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

            if (rotation != 0f) {
                val m = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        }.getOrNull()
    }
}

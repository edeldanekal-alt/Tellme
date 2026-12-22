package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Unsigned Cloudinary uploader/downloader for photos and videos.
 * Streams files directly from disk via OkHttp (zero full-file RAM buffering, no API key/secret)
 * and supports true in-flight HTTP call cancellation.
 */
object CloudinaryUploader {
    const val CLOUD_NAME = "tiheohug"
    const val UPLOAD_PRESET = "tellme_upload"
    const val UPLOAD_URL = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/auto/upload"

    private const val STREAM_BUFFER_BYTES = 32 * 1024

    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Immediately aborts the active OkHttp upload call associated with [uploadId].
     */
    fun cancelUpload(uploadId: String) {
        if (uploadId.isBlank()) return
        activeCalls.remove(uploadId)?.let { call ->
            runCatching { call.cancel() }
        }
    }

    /**
     * Derives a lightweight JPEG thumbnail URL for Cloudinary-hosted videos so Coil can cache it.
     */
    fun videoThumbnailUrl(mediaUrl: String): String? {
        if (!mediaUrl.contains("res.cloudinary.com", ignoreCase = true)) return null
        if (!mediaUrl.contains("/video/upload/", ignoreCase = true)) return null
        val base = mediaUrl.substringBefore('?').substringBefore('#')
        val dotIdx = base.lastIndexOf('.')
        val slashIdx = base.lastIndexOf('/')
        val withoutExt = if (dotIdx > slashIdx) base.substring(0, dotIdx) else base
        return "$withoutExt.jpg"
    }

    suspend fun uploadFile(
        file: File,
        fileName: String,
        mimeType: String,
        uploadId: String = "",
        onProgress: (percent: Int) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): Result<String> = withContext(Dispatchers.IO) {
        var call: Call? = null
        try {
            if (!file.exists() || file.length() <= 0L) {
                return@withContext Result.failure(
                    IllegalStateException("File media kosong atau tidak ditemukan.")
                )
            }
            if (isCancelled()) {
                return@withContext Result.failure(IOException("UPLOAD_PAUSED"))
            }

            val totalBytes = file.length().coerceAtLeast(1L)
            val resolvedMime = mimeType.ifBlank { "application/octet-stream" }
            val mediaType = resolvedMime.toMediaTypeOrNull()

            val streamingBody = object : RequestBody() {
                override fun contentType() = mediaType
                override fun contentLength(): Long = totalBytes

                override fun writeTo(sink: BufferedSink) {
                    var written = 0L
                    var lastPct = -1
                    val buf = ByteArray(STREAM_BUFFER_BYTES)
                    FileInputStream(file).use { input ->
                        while (true) {
                            if (isCancelled() || call?.isCanceled() == true) {
                                throw IOException("UPLOAD_PAUSED")
                            }
                            val read = input.read(buf)
                            if (read <= 0) break
                            sink.write(buf, 0, read)
                            written += read
                            val pct = ((written * 98f) / totalBytes.toFloat()).toInt().coerceIn(1, 98)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }

            val safeName = fileName.ifBlank { file.name }.ifBlank { "media_${System.currentTimeMillis()}" }
            val formBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("upload_preset", UPLOAD_PRESET)
                .addFormDataPart("file", safeName, streamingBody)
                .build()

            val request = Request.Builder()
                .url(UPLOAD_URL)
                .post(formBody)
                .build()

            val createdCall = client.newCall(request)
            call = createdCall
            if (uploadId.isNotBlank()) {
                activeCalls[uploadId] = createdCall
            }
            if (isCancelled()) {
                createdCall.cancel()
                return@withContext Result.failure(IOException("UPLOAD_PAUSED"))
            }

            createdCall.execute().use { response ->
                if (isCancelled() || createdCall.isCanceled()) {
                    return@withContext Result.failure(IOException("UPLOAD_PAUSED"))
                }
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val errText = serverMsg.ifBlank {
                        "Upload Cloudinary gagal (HTTP ${response.code})"
                    }
                    return@withContext Result.failure(IllegalStateException(errText))
                }

                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@withContext Result.failure(
                        IllegalStateException("Respons Cloudinary tidak valid.")
                    )
                val secureUrl = json.optString("secure_url", "").trim()
                if (!secureUrl.startsWith("https://", ignoreCase = true)) {
                    return@withContext Result.failure(
                        IllegalStateException("secure_url tidak ditemukan pada respons Cloudinary.")
                    )
                }
                onProgress(100)
                Result.success(secureUrl)
            }
        } catch (e: IOException) {
            if (e.message == "UPLOAD_PAUSED" || isCancelled() || call?.isCanceled() == true) {
                Result.failure(IOException("UPLOAD_PAUSED"))
            } else {
                Result.failure(e)
            }
        } catch (_: OutOfMemoryError) {
            System.gc()
            Result.failure(IllegalStateException("Memori hampir habis saat mengunggah media."))
        } catch (e: Exception) {
            if (isCancelled() || call?.isCanceled() == true) {
                Result.failure(IOException("UPLOAD_PAUSED"))
            } else {
                Result.failure(e)
            }
        } finally {
            if (uploadId.isNotBlank()) {
                activeCalls.remove(uploadId)
            }
        }
    }

    suspend fun downloadUrlToFile(
        context: Context,
        url: String,
        targetDir: File,
        cacheKey: String,
        fileName: String,
        onProgress: (percent: Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val ext = fileName.substringAfterLast('.', "")
            .ifBlank { url.substringBefore('?').substringAfterLast('.', "bin") }
            .replace(Regex("[^a-zA-Z0-9]"), "")
            .take(8)
            .ifBlank { "mp4" }
        val safeKey = cacheKey.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media_${url.hashCode()}" }
        targetDir.mkdirs()
        val outFile = File(targetDir, "$safeKey.$ext")
        if (outFile.exists() && outFile.length() > 0L) {
            outFile.setLastModified(System.currentTimeMillis())
            onProgress(100)
            return@withContext Result.success(outFile)
        }
        val tmpFile = File(targetDir, "${outFile.name}.part")
        try {
            if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
                return@withContext Result.failure(IllegalArgumentException("URL media tidak valid."))
            }
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Gagal mengunduh media (HTTP ${response.code})")
                    )
                }
                val body = response.body
                    ?: return@withContext Result.failure(IllegalStateException("Respons media kosong."))
                val contentLength = body.contentLength()
                var totalRead = 0L
                var lastPct = -1
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { fos ->
                        val buf = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                            totalRead += n
                            if (contentLength > 0L) {
                                val pct = ((totalRead * 100f) / contentLength.toFloat()).toInt().coerceIn(1, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        fos.flush()
                    }
                }
            }
            if (tmpFile.length() <= 0L) {
                throw IllegalStateException("File media hasil unduhan kosong.")
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            outFile.setLastModified(System.currentTimeMillis())
            TellmeMediaCacheManager.evictToLimit(context)
            onProgress(100)
            Result.success(outFile)
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            Result.failure(e)
        }
    }
}

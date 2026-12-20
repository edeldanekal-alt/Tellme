package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome()
    data class NeedsResolution(val pendingIntent: android.app.PendingIntent) : DriveAuthOutcome()
}

object GoogleDriveBackupHelper {
    private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val BACKUP_FILE_NAME = "tellme_cloud_backup.enc.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun requestDriveAuthorization(activity: Activity): Result<DriveAuthOutcome> {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(activity).authorize(request).awaitResult()
            val pending = result.pendingIntent
            if (result.hasResolution() && pending != null) {
                Result.success(DriveAuthOutcome.NeedsResolution(pending))
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    Result.success(DriveAuthOutcome.Authorized(token))
                } else {
                    Result.failure(IllegalStateException("Token akses Google Drive kosong"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun extractAccessTokenFromIntent(activity: Activity, data: Intent?): Result<String> {
        return try {
            val authResult: AuthorizationResult =
                Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) {
                Result.success(token)
            } else {
                Result.failure(IllegalStateException("Izin akses Google Drive dibatalkan"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearAccessToken(context: Context, accessToken: String?) = withContext(Dispatchers.IO) {
        if (accessToken.isNullOrBlank()) return@withContext
        runCatching { GoogleAuthUtil.clearToken(context, accessToken) }
    }

    private fun parseDriveErrorMessage(code: Int, rawBody: String, fallbackPrefix: String): String {
        val detail = runCatching {
            val errObj = JSONObject(rawBody).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty().trim()
            val reason = errObj?.optJSONArray("errors")
                ?.optJSONObject(0)
                ?.optString("reason")
                .orEmpty()
                .trim()
            when {
                msg.isNotBlank() && reason.isNotBlank() -> "$msg ($reason)"
                msg.isNotBlank() -> msg
                reason.isNotBlank() -> reason
                else -> rawBody.trim().take(200)
            }
        }.getOrElse { rawBody.trim().take(200) }

        return if (detail.isNotBlank()) {
            "$fallbackPrefix (HTTP $code): $detail"
        } else {
            "$fallbackPrefix (HTTP $code)"
        }
    }

    suspend fun uploadEncryptedBackup(
        accessToken: String,
        encryptedPayloadJson: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            onProgress(0.05f, "Memeriksa Google Drive…")
            val existingFileId = findExistingBackupFileId(accessToken)
            val boundary = "tellme_drive_boundary_${System.currentTimeMillis()}"
            val metadataJson = if (existingFileId == null) {
                JSONObject().apply {
                    put("name", BACKUP_FILE_NAME)
                    put("mimeType", "application/json")
                    put("description", "Tellme AES-256 Encrypted Chat Backup")
                }.toString()
            } else {
                JSONObject().apply {
                    put("mimeType", "application/json")
                }.toString()
            }

            val payloadBytes = buildString {
                append("--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadataJson)
                append("\r\n--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(encryptedPayloadJson)
                append("\r\n--$boundary--")
            }.toByteArray(Charsets.UTF_8)

            val mediaType = "multipart/related; boundary=$boundary".toMediaType()
            val totalBytes = payloadBytes.size.toLong().coerceAtLeast(1L)
            val multipartBody = object : okhttp3.RequestBody() {
                override fun contentType() = mediaType
                override fun contentLength() = totalBytes
                override fun writeTo(sink: okio.BufferedSink) {
                    var written = 0L
                    val chunkSize = 8192
                    var offset = 0
                    var lastReportPct = -1
                    while (offset < payloadBytes.size) {
                        val len = minOf(chunkSize, payloadBytes.size - offset)
                        sink.write(payloadBytes, offset, len)
                        offset += len
                        written += len
                        val fraction = written.toFloat() / totalBytes.toFloat()
                        val pct = (fraction * 100f).toInt()
                        if (pct != lastReportPct && (pct % 2 == 0 || written == totalBytes)) {
                            lastReportPct = pct
                            onProgress(fraction.coerceIn(0.08f, 0.96f), "Mengunggah ke Google Drive…")
                        }
                    }
                    sink.flush()
                }
            }

            val url = if (existingFileId == null) {
                "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
            } else {
                "https://www.googleapis.com/upload/drive/v3/files/${URLEncoder.encode(existingFileId, "UTF-8")}?uploadType=multipart"
            }

            val reqBuilder = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $accessToken")
            val request = if (existingFileId == null) {
                reqBuilder.post(multipartBody).build()
            } else {
                reqBuilder.patch(multipartBody).build()
            }

            onProgress(0.10f, "Mengunggah ke Google Drive…")
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty()
                    throw IOException(parseDriveErrorMessage(resp.code, errText, "Gagal mengunggah backup Google Drive"))
                }
            }
            onProgress(1f, "Backup selesai")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadEncryptedBackup(
        accessToken: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                onProgress(0.05f, "Mencari file backup di Google Drive…")
                val fileId = findExistingBackupFileId(accessToken)
                    ?: return@withContext Result.failure(
                        NoSuchElementException("Belum ada file backup Tellme di Google Drive Anda")
                    )

                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/${URLEncoder.encode(fileId, "UTF-8")}?alt=media")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                onProgress(0.15f, "Mengunduh backup terenkripsi…")
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errText = resp.body?.string().orEmpty()
                        throw IOException(parseDriveErrorMessage(resp.code, errText, "Gagal mengunduh backup Google Drive"))
                    }
                    val body = resp.body ?: throw IllegalStateException("File backup Google Drive kosong")
                    val totalBytes = body.contentLength()
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var totalRead = 0L
                    var lastReportPct = -1
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            totalRead += read
                            if (totalBytes > 0L) {
                                val fraction = totalRead.toFloat() / totalBytes.toFloat()
                                val pct = (fraction * 100f).toInt()
                                if (pct != lastReportPct && (pct % 3 == 0 || totalRead >= totalBytes)) {
                                    lastReportPct = pct
                                    onProgress(fraction.coerceIn(0.15f, 0.95f), "Mengunduh backup terenkripsi…")
                                }
                            } else {
                                onProgress(0.55f, "Mengunduh backup terenkripsi…")
                            }
                        }
                    }
                    val content = output.toString(Charsets.UTF_8.name())
                    if (content.isBlank()) {
                        throw IllegalStateException("File backup Google Drive kosong")
                    }
                    onProgress(1f, "Unduhan selesai")
                    Result.success(content)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun findExistingBackupFileId(accessToken: String): String? {
        val query = URLEncoder.encode("name='$BACKUP_FILE_NAME' and trashed=false", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?q=$query&fields=files(id,name,modifiedTime)&orderBy=modifiedTime desc&pageSize=1"
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errText = resp.body?.string().orEmpty()
                throw IOException(parseDriveErrorMessage(resp.code, errText, "Gagal memeriksa Google Drive"))
            }
            val body = resp.body?.string().orEmpty()
            val files = JSONObject(body).optJSONArray("files") ?: return null
            if (files.length() == 0) return null
            return files.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        }
    }
}

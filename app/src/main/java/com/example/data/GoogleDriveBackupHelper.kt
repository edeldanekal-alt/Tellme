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
        encryptedPayloadJson: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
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

            val multipartBody = buildString {
                append("--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadataJson)
                append("\r\n--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(encryptedPayloadJson)
                append("\r\n--$boundary--")
            }.toRequestBody("multipart/related; boundary=$boundary".toMediaType())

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

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty()
                    throw IOException(parseDriveErrorMessage(resp.code, errText, "Gagal mengunggah backup Google Drive"))
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadEncryptedBackup(accessToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val fileId = findExistingBackupFileId(accessToken)
                    ?: return@withContext Result.failure(
                        NoSuchElementException("Belum ada file backup Tellme di Google Drive Anda")
                    )

                val request = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/${URLEncoder.encode(fileId, "UTF-8")}?alt=media")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errText = resp.body?.string().orEmpty()
                        throw IOException(parseDriveErrorMessage(resp.code, errText, "Gagal mengunduh backup Google Drive"))
                    }
                    val content = resp.body?.string().orEmpty()
                    if (content.isBlank()) {
                        throw IllegalStateException("File backup Google Drive kosong")
                    }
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

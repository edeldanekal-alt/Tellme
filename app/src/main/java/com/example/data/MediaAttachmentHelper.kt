package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object MediaAttachmentHelper {
    const val MAX_ATTACHMENT_BYTES = 80L * 1024L * 1024L // 80 MB max per file

    fun toCoilImageModel(photoOrDataUri: String?): Any? {
        if (photoOrDataUri.isNullOrBlank()) return null
        if (photoOrDataUri.startsWith("data:image", ignoreCase = true)) {
            val commaIndex = photoOrDataUri.indexOf(',')
            if (commaIndex > 0) {
                val b64 = photoOrDataUri.substring(commaIndex + 1)
                return runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
            }
        }
        return photoOrDataUri
    }

    fun decodeBase64Bytes(base64: String): ByteArray? {
        if (base64.isBlank()) return null
        val clean = if (base64.startsWith("data:", ignoreCase = true)) {
            base64.substringAfter(',', "")
        } else {
            base64
        }
        if (clean.isBlank()) return null
        return runCatching { Base64.decode(clean, Base64.DEFAULT) }.getOrNull()
    }

    fun isGifPhoto(photoOrDataUri: String?): Boolean {
        if (photoOrDataUri.isNullOrBlank()) return false
        if (photoOrDataUri.contains("image/gif", ignoreCase = true)) return true
        val cleanUrl = photoOrDataUri.substringBefore('?').substringBefore('#')
        if (cleanUrl.endsWith(".gif", ignoreCase = true)) return true
        if (photoOrDataUri.startsWith("data:image", ignoreCase = true)) {
            val b64 = photoOrDataUri.substringAfter(',', "")
            val prefixBytes = runCatching {
                val sample = b64.take(16)
                Base64.decode(sample, Base64.DEFAULT)
            }.getOrNull()
            if (prefixBytes != null && prefixBytes.size >= 6) {
                val sig = String(prefixBytes, 0, 6, Charsets.US_ASCII)
                if (sig == "GIF87a" || sig == "GIF89a") return true
            }
        }
        return false
    }

    private const val MAX_GIF_PROFILE_BYTES = 5L * 1024L * 1024L // 5 MB max for animated GIF avatar

    fun isGifBytes(bytes: ByteArray?): Boolean {
        if (bytes == null || bytes.size < 6) return false
        val sig = String(bytes, 0, 6, Charsets.US_ASCII)
        return sig == "GIF87a" || sig == "GIF89a"
    }

    fun isGifUri(context: Context, uri: Uri): Boolean {
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.equals("image/gif", ignoreCase = true)) return true
        val name = queryDisplayName(context, uri).orEmpty()
        if (name.endsWith(".gif", ignoreCase = true)) return true
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(6)
                val read = input.read(header)
                read >= 6 && String(header, Charsets.US_ASCII).let {
                    it == "GIF87a" || it == "GIF89a"
                }
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun encodeProfileAvatar(context: Context, uri: Uri): Result<String> =
        encodeProfileAvatarWithOptions(
            context = context,
            uri = uri,
            cropSquare = false,
            zoomScale = 1f,
            panXFraction = 0f,
            panYFraction = 0f
        )

    suspend fun encodeProfileAvatarWithOptions(
        context: Context,
        uri: Uri,
        cropSquare: Boolean,
        zoomScale: Float,
        panXFraction: Float,
        panYFraction: Float
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val isGif = isGifUri(context, uri)
            if (isGif && !cropSquare) {
                val gifBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(chunk)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_GIF_PROFILE_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("Ukuran GIF maksimal 5MB")
                            )
                        }
                        buffer.write(chunk, 0, read)
                    }
                    buffer.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca GIF"))

                val b64 = Base64.encodeToString(gifBytes, Base64.NO_WRAP)
                return@withContext Result.success("data:image/gif;base64,$b64")
            }

            if (cropSquare) {
                val bytes = cropAndCompressBitmapFromUri(
                    context = context,
                    uri = uri,
                    targetSize = 480,
                    quality = 84,
                    zoomScale = zoomScale,
                    panXFraction = panXFraction,
                    panYFraction = panYFraction
                ) ?: return@withContext Result.failure(IllegalStateException("Gagal memotong foto"))
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                Result.success("data:image/jpeg;base64,$b64")
            } else {
                val bytes = compressBitmapFromUri(context, uri, maxDim = 720, quality = 84)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membaca foto"))
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                Result.success("data:image/jpeg;base64,$b64")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun encodeImageAttachment(context: Context, uri: Uri): Result<ChatAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val isGif = isGifUri(context, uri)
                if (isGif) {
                    val rawName = queryDisplayName(context, uri) ?: "animasi_${System.currentTimeMillis()}.gif"
                    val name = if (rawName.endsWith(".gif", ignoreCase = true)) rawName else "$rawName.gif"
                    val gifBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArrayOutputStream()
                        val chunk = ByteArray(16 * 1024)
                        var total = 0L
                        while (true) {
                            val read = input.read(chunk)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_ATTACHMENT_BYTES) {
                                return@withContext Result.failure(IllegalArgumentException("max 80mb"))
                            }
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toByteArray()
                    } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca GIF"))
                    val b64 = Base64.encodeToString(gifBytes, Base64.NO_WRAP)
                    return@withContext Result.success(
                        ChatAttachment(
                            type = AttachmentType.IMAGE,
                            fileName = name,
                            mimeType = "image/gif",
                            dataBase64 = b64,
                            sizeBytes = gifBytes.size.toLong()
                        )
                    )
                }

                val name = queryDisplayName(context, uri) ?: "gambar_${System.currentTimeMillis()}.jpg"
                val bytes = compressBitmapFromUri(context, uri, maxDim = 900, quality = 75)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal memproses gambar"))
                if (bytes.size > MAX_ATTACHMENT_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("max 80mb")
                    )
                }
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                Result.success(
                    ChatAttachment(
                        type = AttachmentType.IMAGE,
                        fileName = name,
                        mimeType = "image/jpeg",
                        dataBase64 = b64,
                        sizeBytes = bytes.size.toLong()
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    data class PreparedUploadFile(
        val file: File,
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long
    )

    suspend fun prepareImageFileForUpload(context: Context, uri: Uri): Result<PreparedUploadFile> =
        withContext(Dispatchers.IO) {
            try {
                val uploadDir = File(context.cacheDir, "upload_tmp").apply { mkdirs() }
                val isGif = isGifUri(context, uri)
                if (isGif) {
                    val rawName = queryDisplayName(context, uri) ?: "animasi_${System.currentTimeMillis()}.gif"
                    val name = if (rawName.endsWith(".gif", ignoreCase = true)) rawName else "$rawName.gif"
                    val outFile = File(uploadDir, "img_${System.currentTimeMillis()}_${name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
                    var total = 0L
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { fos ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_ATTACHMENT_BYTES) {
                                    outFile.delete()
                                    return@withContext Result.failure(IllegalArgumentException("Ukuran file maksimal 80 MB"))
                                }
                                fos.write(buf, 0, read)
                            }
                            fos.flush()
                        }
                    } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca GIF"))
                    if (total <= 0L) {
                        outFile.delete()
                        return@withContext Result.failure(IllegalStateException("File GIF kosong"))
                    }
                    return@withContext Result.success(
                        PreparedUploadFile(
                            file = outFile,
                            fileName = name,
                            mimeType = "image/gif",
                            sizeBytes = total
                        )
                    )
                }

                val name = queryDisplayName(context, uri) ?: "gambar_${System.currentTimeMillis()}.jpg"
                val jpgName = if (name.endsWith(".jpg", ignoreCase = true) || name.endsWith(".jpeg", ignoreCase = true)) {
                    name
                } else {
                    "${name.substringBeforeLast('.')}.jpg"
                }
                val bytes = compressBitmapFromUri(context, uri, maxDim = 1920, quality = 86)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal memproses gambar"))
                if (bytes.size > MAX_ATTACHMENT_BYTES) {
                    return@withContext Result.failure(IllegalArgumentException("Ukuran file maksimal 80 MB"))
                }
                val outFile = File(uploadDir, "img_${System.currentTimeMillis()}_${jpgName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
                FileOutputStream(outFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                }
                Result.success(
                    PreparedUploadFile(
                        file = outFile,
                        fileName = jpgName,
                        mimeType = "image/jpeg",
                        sizeBytes = outFile.length()
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun copyUriToTempFile(
        context: Context,
        uri: Uri,
        type: AttachmentType
    ): Result<PreparedUploadFile> = withContext(Dispatchers.IO) {
        var outFile: File? = null
        try {
            val resolver = context.contentResolver
            val fallbackName = when (type) {
                AttachmentType.VIDEO -> "video_${System.currentTimeMillis()}.mp4"
                AttachmentType.IMAGE -> "gambar_${System.currentTimeMillis()}.jpg"
                else -> "media_${System.currentTimeMillis()}"
            }
            val name = queryDisplayName(context, uri) ?: fallbackName
            val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() && it != "*/*" }
                ?: guessMimeType(name, type)
            val uploadDir = File(context.cacheDir, "upload_tmp").apply { mkdirs() }
            val target = File(uploadDir, "vid_${System.currentTimeMillis()}_${name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
            outFile = target
            var total = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { fos ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_ATTACHMENT_BYTES) {
                            target.delete()
                            return@withContext Result.failure(IllegalArgumentException("Ukuran file maksimal 80 MB"))
                        }
                        fos.write(buf, 0, read)
                    }
                    fos.flush()
                }
            } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file"))
            if (total <= 0L) {
                target.delete()
                return@withContext Result.failure(IllegalStateException("File kosong"))
            }
            Result.success(
                PreparedUploadFile(
                    file = target,
                    fileName = name,
                    mimeType = mime,
                    sizeBytes = total
                )
            )
        } catch (e: Exception) {
            runCatching { outFile?.delete() }
            Result.failure(e)
        }
    }

    suspend fun encodeFileAttachment(
        context: Context,
        uri: Uri,
        type: AttachmentType
    ): Result<ChatAttachment> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val name = queryDisplayName(context, uri) ?: when (type) {
                AttachmentType.VIDEO -> "video_${System.currentTimeMillis()}.mp4"
                AttachmentType.AUDIO -> "audio_${System.currentTimeMillis()}.mp3"
                AttachmentType.OFFICE -> "dokumen_${System.currentTimeMillis()}.pdf"
                AttachmentType.FILE -> "file_${System.currentTimeMillis()}"
                else -> "file_${System.currentTimeMillis()}"
            }
            val effectiveType = if (type == AttachmentType.FILE || type == AttachmentType.OFFICE) {
                resolveAttachmentTypeByFileName(name, resolver.getType(uri), fallback = type)
            } else {
                type
            }
            val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() && it != "*/*" }
                ?: guessMimeType(name, effectiveType)
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ATTACHMENT_BYTES) {
                        return@withContext Result.failure(
                            IllegalArgumentException("max 80mb")
                        )
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file"))

            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(
                ChatAttachment(
                    type = effectiveType,
                    fileName = name,
                    mimeType = mime,
                    dataBase64 = b64,
                    sizeBytes = bytes.size.toLong()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun encodeVoiceAttachment(file: File, durationSec: Int): Result<ChatAttachment> =
        withContext(Dispatchers.IO) {
            try {
                if (!file.exists()) {
                    return@withContext Result.failure(IllegalStateException("Rekaman suara tidak ditemukan"))
                }
                val bytes = file.readBytes()
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Rekaman suara kosong"))
                }
                if (bytes.size > MAX_ATTACHMENT_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("max 80mb")
                    )
                }
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                Result.success(
                    ChatAttachment(
                        type = AttachmentType.VOICE,
                        fileName = "voice_${System.currentTimeMillis()}.m4a",
                        mimeType = "audio/mp4",
                        dataBase64 = b64,
                        sizeBytes = bytes.size.toLong(),
                        durationSec = durationSec.coerceAtLeast(1)
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun writeAttachmentToCache(context: Context, id: String, attachment: ChatAttachment): File? {
        val bytes = decodeBase64Bytes(attachment.dataBase64) ?: return null
        val safeName = attachment.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "attachment_${id.hashCode()}" }
        val file = File(context.cacheDir, "att_${id.hashCode()}_$safeName")
        if (!file.exists() || file.length() != bytes.size.toLong()) {
            FileOutputStream(file).use { it.write(bytes) }
        }
        return file
    }

    fun openAttachmentWithViewer(
        context: Context,
        id: String,
        attachment: ChatAttachment
    ): Boolean {
        val localFile = TellmeLocalMediaStore.findLocalFile(context, id, attachment)
            ?: writeAttachmentToCache(context, id, attachment)
            ?: return false
        return openLocalFileWithViewer(context, localFile, attachment)
    }

    fun openLocalFileWithViewer(
        context: Context,
        file: File,
        attachment: ChatAttachment
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = attachment.mimeType.ifBlank { guessMimeType(attachment.fileName, attachment.type) }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Buka dengan"))
            true
        }.getOrDefault(false)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        return if (kb < 1024.0) {
            "${kb.toInt().coerceAtLeast(1)} KB"
        } else {
            String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
        }
    }

    suspend fun saveAttachmentToDevice(
        context: Context,
        id: String,
        attachment: ChatAttachment
    ): Result<String> = saveAttachmentToDeviceWithUri(context, id, attachment).map { it.first }

    suspend fun saveAttachmentToDeviceWithUri(
        context: Context,
        id: String,
        attachment: ChatAttachment
    ): Result<Pair<String, String?>> = withContext(Dispatchers.IO) {
        try {
            val bytes = decodeBase64Bytes(attachment.dataBase64)
                ?: return@withContext Result.failure(IllegalStateException("Data file kosong"))
            val safeName = attachment.fileName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank {
                    when (attachment.type) {
                        AttachmentType.IMAGE -> "tellme_${System.currentTimeMillis()}.jpg"
                        AttachmentType.VIDEO -> "tellme_${System.currentTimeMillis()}.mp4"
                        AttachmentType.VOICE -> "tellme_voice_${System.currentTimeMillis()}.m4a"
                        AttachmentType.AUDIO -> "tellme_audio_${System.currentTimeMillis()}.mp3"
                        AttachmentType.OFFICE -> "tellme_doc_${System.currentTimeMillis()}.pdf"
                        AttachmentType.FILE -> "tellme_file_${System.currentTimeMillis()}"
                        AttachmentType.STICKER -> "tellme_sticker_${System.currentTimeMillis()}.png"
                        AttachmentType.NONE -> "tellme_file_${System.currentTimeMillis()}"
                    }
                }
            val mime = attachment.mimeType.ifBlank { guessMimeType(safeName, attachment.type) }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val (collection, relPath) = when (attachment.type) {
                    AttachmentType.IMAGE ->
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_PICTURES + "/Tellme")
                    AttachmentType.VIDEO ->
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_MOVIES + "/Tellme")
                    AttachmentType.VOICE, AttachmentType.AUDIO ->
                        android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_MUSIC + "/Tellme")
                    else ->
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_DOWNLOADS + "/Tellme")
                }

                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(collection, values)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membuat file tujuan"))
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: return@withContext Result.failure(IllegalStateException("Gagal menulis file"))

                values.clear()
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Tersimpan di $relPath/$safeName" to uri.toString())
            } else {
                val subDir = when (attachment.type) {
                    AttachmentType.IMAGE -> android.os.Environment.DIRECTORY_PICTURES
                    AttachmentType.VIDEO -> android.os.Environment.DIRECTORY_MOVIES
                    AttachmentType.VOICE, AttachmentType.AUDIO -> android.os.Environment.DIRECTORY_MUSIC
                    else -> android.os.Environment.DIRECTORY_DOWNLOADS
                }
                val baseDir = context.getExternalFilesDir(subDir) ?: context.filesDir
                val targetDir = File(baseDir, "Tellme").apply { mkdirs() }
                val targetFile = File(targetDir, safeName)
                FileOutputStream(targetFile).use { it.write(bytes) }
                Result.success("Tersimpan: ${targetFile.name}" to targetFile.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Streams an already-cached local media file (e.g. chunked trimmed video) directly to
     * MediaStore / Downloads without loading the whole file into RAM.
     */
    suspend fun saveLocalFileToDeviceWithUri(
        context: Context,
        sourceFile: File,
        attachment: ChatAttachment
    ): Result<Pair<String, String?>> = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists() || sourceFile.length() <= 0L) {
                return@withContext Result.failure(IllegalStateException("File video lokal tidak ditemukan atau kosong"))
            }
            val safeName = attachment.fileName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank {
                    when (attachment.type) {
                        AttachmentType.VIDEO -> "tellme_${System.currentTimeMillis()}.mp4"
                        AttachmentType.IMAGE -> "tellme_${System.currentTimeMillis()}.jpg"
                        AttachmentType.VOICE -> "tellme_voice_${System.currentTimeMillis()}.m4a"
                        AttachmentType.AUDIO -> "tellme_audio_${System.currentTimeMillis()}.mp3"
                        else -> "tellme_file_${System.currentTimeMillis()}"
                    }
                }
            val mime = attachment.mimeType.ifBlank { guessMimeType(safeName, attachment.type) }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val (collection, relPath) = when (attachment.type) {
                    AttachmentType.IMAGE ->
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_PICTURES + "/Tellme")
                    AttachmentType.VIDEO ->
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_MOVIES + "/Tellme")
                    AttachmentType.VOICE, AttachmentType.AUDIO ->
                        android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_MUSIC + "/Tellme")
                    else ->
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                            (android.os.Environment.DIRECTORY_DOWNLOADS + "/Tellme")
                }

                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val uri = resolver.insert(collection, values)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membuat file tujuan"))
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Gagal menulis file"))

                values.clear()
                values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Tersimpan di $relPath/$safeName" to uri.toString())
            } else {
                val subDir = when (attachment.type) {
                    AttachmentType.IMAGE -> android.os.Environment.DIRECTORY_PICTURES
                    AttachmentType.VIDEO -> android.os.Environment.DIRECTORY_MOVIES
                    AttachmentType.VOICE, AttachmentType.AUDIO -> android.os.Environment.DIRECTORY_MUSIC
                    else -> android.os.Environment.DIRECTORY_DOWNLOADS
                }
                val baseDir = context.getExternalFilesDir(subDir) ?: context.filesDir
                val targetDir = File(baseDir, "Tellme").apply { mkdirs() }
                val targetFile = File(targetDir, safeName)
                sourceFile.copyTo(targetFile, overwrite = true)
                Result.success("Tersimpan: ${targetFile.name}" to targetFile.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSavedMediaUris(context: Context, uriStrings: Set<String>): Int =
        withContext(Dispatchers.IO) {
            var deleted = 0
            val resolver = context.contentResolver
            uriStrings.forEach { raw ->
                if (raw.isBlank()) return@forEach
                runCatching {
                    if (raw.startsWith("content://")) {
                        val rows = resolver.delete(Uri.parse(raw), null, null)
                        if (rows > 0) deleted++
                    } else {
                        val f = File(raw)
                        if (f.exists() && f.delete()) deleted++
                    }
                }
            }
            deleted
        }

    private fun decodeSampledBitmapFromUri(
        context: Context,
        uri: Uri,
        targetMaxDim: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) {
            return context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            }
        }
        var sampleSize = 1
        val desiredMax = (targetMaxDim * 2).coerceAtLeast(targetMaxDim)
        while ((rawW / sampleSize) > desiredMax || (rawH / sampleSize) > desiredMax) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val orientation = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    android.media.ExifInterface(stream).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: android.media.ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
        } else {
            android.media.ExifInterface.ORIENTATION_NORMAL
        }

        val rotationDegrees = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotationDegrees == 0f) return decoded

        val matrix = android.graphics.Matrix().apply { postRotate(rotationDegrees) }
        return runCatching {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        }.getOrDefault(decoded)
    }

    private fun cropAndCompressBitmapFromUri(
        context: Context,
        uri: Uri,
        targetSize: Int,
        quality: Int,
        zoomScale: Float,
        panXFraction: Float,
        panYFraction: Float
    ): ByteArray? {
        val original = decodeSampledBitmapFromUri(context, uri, maxDimForSampling(targetSize, zoomScale))
            ?: return null

        val w = original.width
        val h = original.height
        val zoom = zoomScale.coerceIn(1f, 3f)
        val minSide = kotlin.math.min(w, h)
        val cropSide = (minSide / zoom).toInt().coerceIn(16, minSide)

        val rangeX = ((w - cropSide) / 2f).coerceAtLeast(0f)
        val rangeY = ((h - cropSide) / 2f).coerceAtLeast(0f)
        val centerX = (w / 2f) - (panXFraction.coerceIn(-1f, 1f) * rangeX)
        val centerY = (h / 2f) - (panYFraction.coerceIn(-1f, 1f) * rangeY)

        val left = (centerX - cropSide / 2f).toInt().coerceIn(0, (w - cropSide).coerceAtLeast(0))
        val top = (centerY - cropSide / 2f).toInt().coerceIn(0, (h - cropSide).coerceAtLeast(0))

        val cropped = Bitmap.createBitmap(original, left, top, cropSide, cropSide)
        val scaled = if (cropSide != targetSize) {
            Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        } else {
            cropped
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== cropped) scaled.recycle()
        if (cropped !== original) cropped.recycle()
        original.recycle()
        return out.toByteArray()
    }

    private fun maxDimForSampling(targetSize: Int, zoomScale: Float): Int {
        return (targetSize * zoomScale.coerceIn(1f, 3f)).toInt().coerceAtLeast(targetSize)
    }

    private fun compressBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDim: Int,
        quality: Int
    ): ByteArray? {
        val original = decodeSampledBitmapFromUri(context, uri, maxDim) ?: return null

        val maxSide = max(original.width, original.height)
        val scaled = if (maxSide > maxDim) {
            val scale = maxDim.toFloat() / maxSide.toFloat()
            Bitmap.createScaledBitmap(
                original,
                (original.width * scale).toInt().coerceAtLeast(1),
                (original.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            original
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== original) scaled.recycle()
        original.recycle()
        return out.toByteArray()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    fun resolveAttachmentTypeByFileName(
        fileName: String,
        mimeType: String? = null,
        fallback: AttachmentType = AttachmentType.FILE
    ): AttachmentType {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType.orEmpty().lowercase()
        return when {
            ext in setOf("mp3", "wav", "ogg", "m4a", "aac", "flac", "wma", "opus", "amr", "mid", "midi") ->
                AttachmentType.AUDIO
            mime.startsWith("audio/") -> AttachmentType.AUDIO
            ext in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "pdf") -> AttachmentType.OFFICE
            ext in setOf("apk", "zip", "rar", "7z", "tar", "gz", "exe", "msi") -> AttachmentType.FILE
            ext == "mp4" && fallback == AttachmentType.AUDIO -> AttachmentType.AUDIO
            else -> fallback
        }
    }

    fun guessMimeType(fileName: String, type: AttachmentType): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".doc") -> "application/msword"
            lower.endsWith(".docx") ->
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            lower.endsWith(".xls") -> "application/vnd.ms-excel"
            lower.endsWith(".xlsx") ->
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            lower.endsWith(".ppt") -> "application/vnd.ms-powerpoint"
            lower.endsWith(".pptx") ->
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".opus") -> "audio/opus"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".aac") -> "audio/aac"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".wma") -> "audio/x-ms-wma"
            lower.endsWith(".mp4") -> if (type == AttachmentType.AUDIO) "audio/mp4" else "video/mp4"
            lower.endsWith(".apk") -> "application/vnd.android.package-archive"
            lower.endsWith(".zip") -> "application/zip"
            lower.endsWith(".rar") -> "application/vnd.rar"
            lower.endsWith(".7z") -> "application/x-7z-compressed"
            lower.endsWith(".exe") -> "application/octet-stream"
            type == AttachmentType.VIDEO -> "video/mp4"
            type == AttachmentType.AUDIO -> "audio/mpeg"
            type == AttachmentType.IMAGE -> "image/jpeg"
            type == AttachmentType.VOICE -> "audio/mp4"
            else -> "application/octet-stream"
        }
    }

    fun resolveGalleryMediaType(context: Context, uri: Uri): AttachmentType {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        if (mime.startsWith("video/")) return AttachmentType.VIDEO
        if (mime.startsWith("image/")) return AttachmentType.IMAGE
        val name = queryDisplayName(context, uri).orEmpty().lowercase()
        return if (name.endsWith(".mp4") || name.endsWith(".mov") || name.endsWith(".mkv") || name.endsWith(".webm") || name.endsWith(".3gp")) {
            AttachmentType.VIDEO
        } else {
            AttachmentType.IMAGE
        }
    }

    fun createCameraCaptureUri(context: Context, isVideo: Boolean): Uri? {
        return runCatching {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val ext = if (isVideo) "mp4" else "jpg"
            val prefix = if (isVideo) "vid_" else "img_"
            val file = File(dir, "$prefix${System.currentTimeMillis()}.$ext")
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }
}

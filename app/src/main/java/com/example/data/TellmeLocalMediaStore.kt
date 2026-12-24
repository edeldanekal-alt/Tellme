package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Permanent app-internal media storage under `filesDir/TellmeMedia/<category>/`.
 * All sent, delivered, and received files (photos, videos, audio, voice notes, documents,
 * other files, and custom stickers) are persisted here so subsequent views/replays/saves
 * read directly from device storage without re-downloading from the server/database.
 */
object TellmeLocalMediaStore {
    private const val ROOT_DIR_NAME = "TellmeMedia"

    private fun categoryFolderName(type: AttachmentType): String = when (type) {
        AttachmentType.IMAGE -> "images"
        AttachmentType.VIDEO -> "videos"
        AttachmentType.AUDIO -> "audio"
        AttachmentType.VOICE -> "voice"
        AttachmentType.OFFICE -> "documents"
        AttachmentType.STICKER -> "stickers"
        AttachmentType.FILE -> "files"
        AttachmentType.NONE -> "files"
    }

    fun rootDir(context: Context): File =
        File(context.filesDir, ROOT_DIR_NAME).apply { mkdirs() }

    fun categoryDir(context: Context, type: AttachmentType): File =
        File(rootDir(context), categoryFolderName(type)).apply { mkdirs() }

    private fun defaultExt(type: AttachmentType, mimeType: String = ""): String = when (type) {
        AttachmentType.IMAGE -> if (mimeType.contains("gif", true)) "gif" else "jpg"
        AttachmentType.VIDEO -> "mp4"
        AttachmentType.AUDIO -> "mp3"
        AttachmentType.VOICE -> "m4a"
        AttachmentType.OFFICE -> "pdf"
        AttachmentType.STICKER -> if (mimeType.contains("gif", true)) "gif" else "png"
        else -> "bin"
    }

    private fun sanitizeKey(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
        return cleaned.ifBlank { "media" }
    }

    private fun shortHash(input: String): String {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            md.digest(input.toByteArray(Charsets.UTF_8))
                .take(8)
                .joinToString("") { "%02x".format(it) }
        }.getOrElse { input.hashCode().toUInt().toString(16) }
    }

    fun resolveTargetFile(
        context: Context,
        messageId: String,
        attachment: ChatAttachment
    ): File {
        val dir = categoryDir(context, attachment.type)
        val rawExt = attachment.fileName.substringAfterLast('.', "")
            .ifBlank { attachment.mediaUrl.substringBefore('?').substringAfterLast('.', "") }
            .replace(Regex("[^a-zA-Z0-9]"), "")
            .take(8)
            .lowercase()
            .ifBlank { defaultExt(attachment.type, attachment.mimeType) }
        val keyBase = when {
            attachment.chunkMsgId.isNotBlank() -> sanitizeKey(attachment.chunkMsgId)
            messageId.isNotBlank() -> sanitizeKey(messageId)
            attachment.mediaUrl.isNotBlank() -> "url_${shortHash(attachment.mediaUrl)}"
            else -> "file_${System.currentTimeMillis()}"
        }
        return File(dir, "$keyBase.$rawExt")
    }

    /**
     * Checks permanent TellmeMedia storage (and legacy URL hash match) for an already-saved file.
     */
    fun findLocalFile(
        context: Context,
        messageId: String,
        attachment: ChatAttachment
    ): File? {
        val primary = resolveTargetFile(context, messageId, attachment)
        if (primary.exists() && primary.length() > 0L) return primary

        val dir = categoryDir(context, attachment.type)
        if (attachment.mediaUrl.isNotBlank()) {
            val ext = primary.extension.ifBlank { defaultExt(attachment.type, attachment.mimeType) }
            val byUrl = File(dir, "url_${shortHash(attachment.mediaUrl)}.$ext")
            if (byUrl.exists() && byUrl.length() > 0L) return byUrl
        }
        // Fallback check legacy chunkMsgId inside cacheDir so already-downloaded files stay reusable
        if (attachment.chunkRoomId.isNotBlank() && attachment.chunkMsgId.isNotBlank()) {
            val roomDir = TellmeMediaCacheManager.getRoomMediaCacheDir(context, attachment.chunkRoomId)
            val legacy = File(roomDir, "${sanitizeKey(attachment.chunkMsgId)}.${primary.extension}")
            if (legacy.exists() && legacy.length() > 0L) return legacy
        }
        return null
    }

    /**
     * Copies an existing file (outgoing sent file or freshly downloaded file) permanently
     * into `filesDir/TellmeMedia/<category>/`.
     */
    fun saveLocalCopy(
        context: Context,
        sourceFile: File,
        messageId: String,
        attachment: ChatAttachment
    ): File? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        return runCatching {
            val target = resolveTargetFile(context, messageId, attachment)
            if (sourceFile.canonicalPath != target.canonicalPath) {
                sourceFile.copyTo(target, overwrite = true)
            }
            if (attachment.mediaUrl.isNotBlank()) {
                val byUrl = File(
                    categoryDir(context, attachment.type),
                    "url_${shortHash(attachment.mediaUrl)}.${target.extension}"
                )
                if (byUrl.canonicalPath != target.canonicalPath && (!byUrl.exists() || byUrl.length() == 0L)) {
                    runCatching { target.copyTo(byUrl, overwrite = false) }
                }
            }
            target.setLastModified(System.currentTimeMillis())
            if (target.exists() && target.length() > 0L) target else null
        }.getOrNull()
    }

    /**
     * Saves raw bytes (e.g., legacy Base64 images, voice notes, documents) permanently
     * into `filesDir/TellmeMedia/<category>/`.
     */
    fun saveBytesCopy(
        context: Context,
        bytes: ByteArray,
        messageId: String,
        attachment: ChatAttachment
    ): File? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val target = resolveTargetFile(context, messageId, attachment)
            if (!target.exists() || target.length() != bytes.size.toLong()) {
                target.writeBytes(bytes)
            }
            target.setLastModified(System.currentTimeMillis())
            target
        }.getOrNull()
    }

    /**
     * Ensures a remote URL attachment is downloaded once and persisted in `filesDir/TellmeMedia/`.
     */
    suspend fun ensureRemoteDownloaded(
        context: Context,
        messageId: String,
        attachment: ChatAttachment,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val existing = findLocalFile(context, messageId, attachment)
        if (existing != null) {
            onProgress(100)
            return@withContext Result.success(existing)
        }
        if (!attachment.hasRemoteUrl) {
            return@withContext Result.failure(IllegalStateException("URL media kosong."))
        }
        val dir = categoryDir(context, attachment.type)
        val cacheKey = when {
            attachment.chunkMsgId.isNotBlank() -> sanitizeKey(attachment.chunkMsgId)
            messageId.isNotBlank() -> sanitizeKey(messageId)
            else -> "url_${shortHash(attachment.mediaUrl)}"
        }
        CloudinaryUploader.downloadUrlToFile(
            context = context,
            url = attachment.mediaUrl,
            targetDir = dir,
            cacheKey = cacheKey,
            fileName = attachment.fileName.ifBlank { "tellme.${defaultExt(attachment.type, attachment.mimeType)}" },
            onProgress = onProgress
        ).onSuccess { downloaded ->
            if (attachment.mediaUrl.isNotBlank()) {
                val byUrl = File(dir, "url_${shortHash(attachment.mediaUrl)}.${downloaded.extension}")
                if (byUrl.canonicalPath != downloaded.canonicalPath && (!byUrl.exists() || byUrl.length() == 0L)) {
                    runCatching { downloaded.copyTo(byUrl, overwrite = false) }
                }
            }
        }
    }
}

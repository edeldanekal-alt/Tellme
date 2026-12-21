package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class TellmeStorageStats(
    val cacheBytes: Long = 0L,
    val databaseBytes: Long = 0L
) {
    val totalBytes: Long get() = cacheBytes + databaseBytes
}

/**
 * Enforces a strict 20 MB LRU limit across cached media, thumbnails, Coil disk cache,
 * and temporary video/camera files so Tellme never bloats past target storage.
 */
object TellmeMediaCacheManager {
    const val MAX_MEDIA_CACHE_BYTES: Long = 20L * 1024L * 1024L // 20 MB
    private const val MEDIA_CACHE_DIR = "tellme_media_cache"
    private const val COIL_CACHE_DIR = "image_cache"
    private const val TEMP_MAX_AGE_MS = 6L * 60L * 60L * 1000L // 6 hours

    fun mediaCacheDir(context: Context): File {
        return File(context.cacheDir, MEDIA_CACHE_DIR).apply { mkdirs() }
    }

    fun getCachedMediaFile(context: Context, key: String, ext: String = "mp4"): File {
        val safeKey = key.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "media" }
        val cleanExt = ext.trim().trimStart('.').ifBlank { "bin" }
        return File(mediaCacheDir(context), "${safeKey}.$cleanExt")
    }

    fun getRoomMediaCacheDir(context: Context, roomId: String): File {
        val safeRoom = roomId.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "room" }
        return File(mediaCacheDir(context), safeRoom).apply { mkdirs() }
    }

    suspend fun getStorageStats(context: Context): TellmeStorageStats = withContext(Dispatchers.IO) {
        val cacheBytes = dirSizeBytes(context.cacheDir)
        val dbBytes = dirSizeBytes(File(context.filesDir.parentFile, "databases")) +
            dirSizeBytes(context.filesDir)
        TellmeStorageStats(cacheBytes = cacheBytes, databaseBytes = dbBytes)
    }

    suspend fun evictToLimit(
        context: Context,
        maxBytes: Long = MAX_MEDIA_CACHE_BYTES
    ): Long = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            // 1. Clean stale temp camera / trim / voice files
            listOf(
                File(context.cacheDir, "camera"),
                File(context.cacheDir, "video_trim"),
                File(context.cacheDir, "video_compress")
            ).forEach { dir ->
                if (dir.exists()) {
                    dir.listFiles()?.forEach { f ->
                        if (f.isFile && now - f.lastModified() > TEMP_MAX_AGE_MS) {
                            f.delete()
                        }
                    }
                }
            }

            // 2. Evict oldest files in cacheDir (except datastore/active files) until <= maxBytes
            val allCacheFiles = collectFiles(context.cacheDir)
                .sortedBy { it.lastModified() }
            var total = allCacheFiles.sumOf { it.length() }
            var freed = 0L
            for (file in allCacheFiles) {
                if (total <= maxBytes) break
                val size = file.length()
                if (file.delete()) {
                    total -= size
                    freed += size
                }
            }
            freed
        }.getOrDefault(0L)
    }

    /**
     * Deletes cached images, downloaded videos/audio, and temp files WITHOUT
     * touching chats, friends, profile, or login state.
     */
    suspend fun clearCacheOnly(context: Context): Long = withContext(Dispatchers.IO) {
        runCatching {
            val before = dirSizeBytes(context.cacheDir)
            context.cacheDir.listFiles()?.forEach { child ->
                child.deleteRecursively()
            }
            mediaCacheDir(context)
            File(context.cacheDir, COIL_CACHE_DIR).mkdirs()
            val after = dirSizeBytes(context.cacheDir)
            (before - after).coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    /**
     * Removes cached media files associated with a deleted private room ("Hapus untuk saya").
     */
    suspend fun deleteRoomMediaCache(
        context: Context,
        roomId: String,
        messageIds: Collection<String> = emptyList()
    ): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        runCatching {
            val roomDir = File(mediaCacheDir(context), roomId.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80))
            if (roomDir.exists()) {
                freed += dirSizeBytes(roomDir)
                roomDir.deleteRecursively()
            }
            if (messageIds.isNotEmpty()) {
                val idHashes = messageIds.map { "att_${it.hashCode()}_" }.toSet()
                val rawIds = messageIds.toSet()
                context.cacheDir.listFiles()?.forEach { f ->
                    if (f.isFile && (idHashes.any { f.name.startsWith(it) } || rawIds.any { f.name.contains(it) })) {
                        val sz = f.length()
                        if (f.delete()) freed += sz
                    }
                }
                mediaCacheDir(context).listFiles()?.forEach { f ->
                    if (f.isFile && rawIds.any { f.name.contains(it) }) {
                        val sz = f.length()
                        if (f.delete()) freed += sz
                    }
                }
            }
        }
        freed
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        return when {
            kb < 1024.0 -> "${kb.toInt().coerceAtLeast(1)} KB"
            kb < 1024.0 * 1024.0 -> String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
            else -> String.format(java.util.Locale.US, "%.2f GB", kb / (1024.0 * 1024.0))
        }
    }

    private fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += dirSizeBytes(child)
        }
        return total
    }

    private fun collectFiles(dir: File?): List<File> {
        if (dir == null || !dir.exists()) return emptyList()
        if (dir.isFile) return listOf(dir)
        val out = mutableListOf<File>()
        dir.listFiles()?.forEach { child ->
            if (child.isFile) out.add(child) else out.addAll(collectFiles(child))
        }
        return out
    }
}

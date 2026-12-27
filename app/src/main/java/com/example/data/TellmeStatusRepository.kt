package com.example.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Manages WhatsApp-style 24-hour user status updates stored under `users/{uid}/story_updates/{id}`
 * and viewer read markers under `users/{myUid}/viewed_stories/{id}` so reads/writes work directly
 * with the existing RTDB security rules without requiring any manual rules redeploy.
 */
object TellmeStatusRepository {
    private const val STORY_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours
    private const val STORY_NODE = "story_updates"
    private const val VIEWED_NODE = "viewed_stories"

    private fun parseStatusSnapshot(ownerUidFallback: String, snap: DataSnapshot): TellmeStatusItem? {
        val statusId = snap.key?.trim().orEmpty()
        if (statusId.isBlank()) return null
        val mediaType = StatusMediaType.fromWire(snap.child("mediaType").value?.toString())
        val mediaUrl = snap.child("mediaUrl").value?.toString()?.trim().orEmpty()
        val musicUrl = snap.child("musicUrl").value?.toString()?.trim().orEmpty()
        if (mediaType == StatusMediaType.AUDIO && musicUrl.isBlank()) return null
        if (mediaType != StatusMediaType.AUDIO && mediaUrl.isBlank() && musicUrl.isBlank()) return null
        val createdAt = (snap.child("createdAt").value as? Number)?.toLong() ?: 0L
        val expiresAt = (snap.child("expiresAt").value as? Number)?.toLong()
            ?: if (createdAt > 0L) createdAt + STORY_TTL_MS else 0L
        val rawFit = snap.child("fitMode").value?.toString()?.trim().orEmpty()
        val maxDur = if (mediaType == StatusMediaType.AUDIO) 1800 else 60
        val muteVideoAudio = snap.child("muteVideoAudio").value as? Boolean ?: false
        val item = TellmeStatusItem(
            statusId = statusId,
            ownerUid = snap.child("ownerUid").value?.toString()?.trim().orEmpty().ifBlank { ownerUidFallback },
            ownerName = snap.child("ownerName").value?.toString()?.trim().orEmpty(),
            ownerFoto = snap.child("ownerFoto").value?.toString()?.trim().orEmpty(),
            mediaType = mediaType,
            mediaUrl = mediaUrl,
            caption = snap.child("caption").value?.toString().orEmpty(),
            musicUrl = musicUrl,
            musicTitle = snap.child("musicTitle").value?.toString()?.trim().orEmpty(),
            fitMode = if (rawFit.equals("CROP", ignoreCase = true)) "CROP" else "FULL",
            durationSec = ((snap.child("durationSec").value as? Number)?.toInt() ?: 6).coerceIn(3, maxDur),
            muteVideoAudio = muteVideoAudio,
            createdAt = createdAt,
            expiresAt = expiresAt
        )
        return item.takeIf { it.isActive() }
    }

    suspend fun publishStatus(
        owner: TellmeUser,
        mediaType: StatusMediaType,
        mediaUrl: String,
        caption: String,
        musicUrl: String = "",
        musicTitle: String = "",
        fitMode: String = "FULL",
        durationSec: Int = 6,
        muteVideoAudio: Boolean = false
    ): Result<TellmeStatusItem> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val expiresAt = now + STORY_TTL_MS
            val statusId = "st_${now}_${UUID.randomUUID().toString().take(6)}"
            val maxDur = if (mediaType == StatusMediaType.AUDIO) 1800 else 60
            val safeDuration = durationSec.coerceIn(3, maxDur)
            val safeFitMode = if (fitMode.equals("CROP", ignoreCase = true)) "CROP" else "FULL"
            val ownerName = owner.nama.ifBlank { owner.username }.ifBlank { "Tellme User" }
            val payload = mapOf(
                "ownerUid" to owner.uid,
                "ownerName" to ownerName,
                "ownerFoto" to owner.foto,
                "mediaType" to mediaType.name,
                "mediaUrl" to mediaUrl.trim(),
                "caption" to caption.trim().take(240),
                "musicUrl" to musicUrl.trim(),
                "musicTitle" to musicTitle.trim().take(80),
                "fitMode" to safeFitMode,
                "durationSec" to safeDuration,
                "muteVideoAudio" to muteVideoAudio,
                "createdAt" to now,
                "expiresAt" to expiresAt
            )
            TellmeDatabase.requireDb()
                .getReference("users")
                .child(owner.uid)
                .child(STORY_NODE)
                .child(statusId)
                .setValue(payload)
                .awaitResult()

            Result.success(
                TellmeStatusItem(
                    statusId = statusId,
                    ownerUid = owner.uid,
                    ownerName = ownerName,
                    ownerFoto = owner.foto,
                    mediaType = mediaType,
                    mediaUrl = mediaUrl.trim(),
                    caption = caption.trim().take(240),
                    musicUrl = musicUrl.trim(),
                    musicTitle = musicTitle.trim().take(80),
                    fitMode = safeFitMode,
                    durationSec = safeDuration,
                    muteVideoAudio = muteVideoAudio,
                    createdAt = now,
                    expiresAt = expiresAt
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(ownerUid: String, statusId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (ownerUid.isBlank() || statusId.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("Status tidak valid"))
                }
                TellmeDatabase.requireDb()
                    .getReference("users")
                    .child(ownerUid)
                    .child(STORY_NODE)
                    .child(statusId)
                    .removeValue()
                    .awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun markStatusViewed(myUid: String, statusId: String) = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || statusId.isBlank()) return@withContext
        runCatching {
            TellmeDatabase.dbOrNull()
                ?.getReference("users")
                ?.child(myUid)
                ?.child(VIEWED_NODE)
                ?.child(statusId)
                ?.setValue(true)
                ?.awaitResult()
        }
    }

    fun observeViewedStatusIds(myUid: String): Flow<Set<String>> = callbackFlow {
        val db = TellmeDatabase.dbOrNull()
        if (db == null || myUid.isBlank()) {
            trySend(emptySet())
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users").child(myUid).child(VIEWED_NODE)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val ids = snapshot.children.mapNotNull { it.key?.trim() }.filter { it.isNotBlank() }.toSet()
                trySend(ids)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /**
     * Observes active 24h status updates for the current user and all friends/other users in realtime.
     */
    fun observeStatusesForUsers(
        myUid: String,
        targetUids: Set<String>
    ): Flow<Map<String, List<TellmeStatusItem>>> = callbackFlow {
        val db = TellmeDatabase.dbOrNull()
        val uids = (targetUids + myUid).filter { it.isNotBlank() }.toSet()
        if (db == null || uids.isEmpty()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val byUser = mutableMapOf<String, List<TellmeStatusItem>>()
        val listeners = mutableListOf<Pair<com.google.firebase.database.DatabaseReference, ValueEventListener>>()
        uids.forEach { uid ->
            val ref = db.getReference("users").child(uid).child(STORY_NODE)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val now = System.currentTimeMillis()
                    val items = snapshot.children
                        .mapNotNull { parseStatusSnapshot(uid, it) }
                        .filter { it.isActive(now) }
                        .sortedBy { it.createdAt }
                    if (items.isEmpty()) {
                        byUser.remove(uid)
                    } else {
                        byUser[uid] = items
                    }
                    trySend(byUser.toMap())
                }

                override fun onCancelled(error: DatabaseError) = Unit
            }
            ref.addValueEventListener(listener)
            listeners.add(ref to listener)
        }
        awaitClose {
            listeners.forEach { (ref, l) -> ref.removeEventListener(l) }
        }
    }
}

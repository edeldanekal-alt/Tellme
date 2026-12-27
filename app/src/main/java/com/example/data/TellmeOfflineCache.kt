package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class OfflineSnapshot(
    val user: TellmeUser? = null,
    val friends: List<TellmeUser> = emptyList(),
    val groups: List<TellmeGroup> = emptyList(),
    val callLogs: List<CallLogEntry> = emptyList(),
    val privateChats: Map<String, List<PrivateMessage>> = emptyMap(),
    val groupChats: Map<String, List<PrivateMessage>> = emptyMap(),
    val privateChatTimestamps: Map<String, Long> = emptyMap(),
    val privateChatUnreadCounts: Map<String, Int> = emptyMap(),
    val privateChatClearedBeforeTs: Map<String, Long> = emptyMap()
)

class TellmeOfflineCache(private val context: Context) {

    private fun cacheFileFor(uid: String): File {
        val safeUid = uid.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "tellme_offline_${safeUid}.enc")
    }

    suspend fun loadSnapshot(uid: String): OfflineSnapshot? = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext null
        val file = cacheFileFor(uid)
        if (!file.exists()) return@withContext null
        runCatching {
            val enc = file.readText(Charsets.UTF_8)
            val plain = if (TellmeCrypto.isEncrypted(enc)) {
                TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(uid))
            } else {
                enc
            }
            if (plain.isBlank()) return@withContext null
            val root = JSONObject(plain)
            val user = root.optJSONObject("user")?.let(::userFromJson)
            val friends = buildList {
                val arr = root.optJSONArray("friends") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(::userFromJson)?.let(::add)
                }
            }
            val groups = buildList {
                val arr = root.optJSONArray("groups") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(::groupFromJson)?.let(::add)
                }
            }
            val callLogs = buildList {
                val arr = root.optJSONArray("callLogs") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(::callLogFromJson)?.let(::add)
                }
            }
            val privateChats = buildMap {
                val obj = root.optJSONObject("privateChats") ?: JSONObject()
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val roomId = iter.next()
                    val arr = obj.optJSONArray(roomId) ?: continue
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let(::messageFromJson)?.let(::add)
                        }
                    }
                    put(roomId, list)
                }
            }
            val groupChats = buildMap {
                val obj = root.optJSONObject("groupChats") ?: JSONObject()
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val gid = iter.next()
                    val arr = obj.optJSONArray(gid) ?: continue
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let(::messageFromJson)?.let(::add)
                        }
                    }
                    put(gid, list)
                }
            }
            val privateChatTimestamps = buildMap {
                val obj = root.optJSONObject("privateChatTimestamps") ?: JSONObject()
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    val v = obj.optLong(k, 0L)
                    if (v > 0L) put(k, v)
                }
            }
            val privateChatUnreadCounts = buildMap {
                val obj = root.optJSONObject("privateChatUnreadCounts") ?: JSONObject()
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    val v = obj.optInt(k, 0)
                    if (v > 0) put(k, v)
                }
            }
            val privateChatClearedBeforeTs = buildMap {
                val obj = root.optJSONObject("privateChatClearedBeforeTs") ?: JSONObject()
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val k = iter.next()
                    val v = obj.optLong(k, 0L)
                    if (v > 0L) put(k, v)
                }
            }
            OfflineSnapshot(
                user = user,
                friends = friends,
                groups = groups,
                callLogs = callLogs,
                privateChats = privateChats,
                groupChats = groupChats,
                privateChatTimestamps = privateChatTimestamps,
                privateChatUnreadCounts = privateChatUnreadCounts,
                privateChatClearedBeforeTs = privateChatClearedBeforeTs
            )
        }.getOrNull()
    }

    suspend fun saveUser(user: TellmeUser) {
        updateSnapshot(user.uid) { current -> current.copy(user = user) }
    }

    suspend fun saveFriends(uid: String, friends: List<TellmeUser>) {
        updateSnapshot(uid) { current -> current.copy(friends = friends) }
    }

    suspend fun saveGroups(uid: String, groups: List<TellmeGroup>) {
        updateSnapshot(uid) { current -> current.copy(groups = groups) }
    }

    suspend fun saveCallLogs(uid: String, callLogs: List<CallLogEntry>) {
        updateSnapshot(uid) { current -> current.copy(callLogs = callLogs) }
    }

    suspend fun savePrivateChat(uid: String, roomId: String, messages: List<PrivateMessage>) {
        // Keep pending offline messages on disk so they never disappear after closing the app.
        val cleanMsgs = messages.filterNot { it.isFailed }.takeLast(200)
        updateSnapshot(uid) { current ->
            val updated = current.privateChats.toMutableMap()
            updated[roomId] = cleanMsgs
            current.copy(privateChats = updated)
        }
    }

    suspend fun savePrivateChatTimestamps(uid: String, timestamps: Map<String, Long>) {
        if (timestamps.isEmpty()) return
        updateSnapshot(uid) { current ->
            val merged = current.privateChatTimestamps.toMutableMap()
            timestamps.forEach { (friendUid, ts) ->
                val prev = merged[friendUid] ?: 0L
                if (ts > prev) merged[friendUid] = ts
            }
            current.copy(privateChatTimestamps = merged)
        }
    }

    suspend fun savePrivateChatUnreadCounts(uid: String, counts: Map<String, Int>) {
        updateSnapshot(uid) { current ->
            current.copy(privateChatUnreadCounts = counts.filterValues { it > 0 })
        }
    }

    suspend fun saveGroupChat(uid: String, groupId: String, messages: List<PrivateMessage>) {
        val cleanMsgs = messages.filterNot { it.isPending }.takeLast(200)
        updateSnapshot(uid) { current ->
            val updated = current.groupChats.toMutableMap()
            updated[groupId] = cleanMsgs
            current.copy(groupChats = updated)
        }
    }

    suspend fun deletePrivateChat(uid: String, friendUid: String, roomId: String, clearedAtTs: Long = System.currentTimeMillis()) {
        updateSnapshot(uid) { current ->
            val chats = current.privateChats.toMutableMap().apply { remove(roomId) }
            val timestamps = current.privateChatTimestamps.toMutableMap().apply { remove(friendUid) }
            val unread = current.privateChatUnreadCounts.toMutableMap().apply { remove(friendUid) }
            val cleared = current.privateChatClearedBeforeTs.toMutableMap().apply {
                put(friendUid, maxOf(this[friendUid] ?: 0L, clearedAtTs))
            }
            current.copy(
                privateChats = chats,
                privateChatTimestamps = timestamps,
                privateChatUnreadCounts = unread,
                privateChatClearedBeforeTs = cleared
            )
        }
    }

    suspend fun saveClearedBeforeTimestamps(uid: String, cleared: Map<String, Long>) {
        if (cleared.isEmpty()) return
        updateSnapshot(uid) { current ->
            val merged = current.privateChatClearedBeforeTs.toMutableMap()
            cleared.forEach { (k, v) ->
                if (v > (merged[k] ?: 0L)) merged[k] = v
            }
            current.copy(privateChatClearedBeforeTs = merged)
        }
    }

    private suspend fun updateSnapshot(
        uid: String,
        transform: (OfflineSnapshot) -> OfflineSnapshot
    ) = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext
        synchronized(this@TellmeOfflineCache) {
            runCatching {
                val existing = loadSnapshotSync(uid) ?: OfflineSnapshot()
                val next = transform(existing)
                val root = JSONObject().apply {
                    next.user?.let { put("user", userToJson(it)) }
                    put("friends", JSONArray().apply { next.friends.forEach { put(userToJson(it)) } })
                    put("groups", JSONArray().apply { next.groups.forEach { put(groupToJson(it)) } })
                    put("callLogs", JSONArray().apply { next.callLogs.forEach { put(callLogToJson(it)) } })
                    put(
                        "privateChats",
                        JSONObject().apply {
                            next.privateChats.forEach { (roomId, msgs) ->
                                put(roomId, JSONArray().apply { msgs.forEach { put(messageToJson(it)) } })
                            }
                        }
                    )
                    put(
                        "groupChats",
                        JSONObject().apply {
                            next.groupChats.forEach { (groupId, msgs) ->
                                put(groupId, JSONArray().apply { msgs.forEach { put(messageToJson(it)) } })
                            }
                        }
                    )
                    put(
                        "privateChatTimestamps",
                        JSONObject().apply {
                            next.privateChatTimestamps.forEach { (friendUid, ts) ->
                                if (ts > 0L) put(friendUid, ts)
                            }
                        }
                    )
                    put(
                        "privateChatUnreadCounts",
                        JSONObject().apply {
                            next.privateChatUnreadCounts.forEach { (friendUid, count) ->
                                if (count > 0) put(friendUid, count)
                            }
                        }
                    )
                    put(
                        "privateChatClearedBeforeTs",
                        JSONObject().apply {
                            next.privateChatClearedBeforeTs.forEach { (friendUid, ts) ->
                                if (ts > 0L) put(friendUid, ts)
                            }
                        }
                    )
                }.toString()
                val encrypted = TellmeCrypto.encryptText(root, TellmeCrypto.userProfileScope(uid))
                val target = cacheFileFor(uid)
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(encrypted, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(encrypted, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    private fun loadSnapshotSync(uid: String): OfflineSnapshot? {
        val file = cacheFileFor(uid)
        if (!file.exists()) return null
        return runCatching {
            val enc = file.readText(Charsets.UTF_8)
            val plain = if (TellmeCrypto.isEncrypted(enc)) {
                TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(uid))
            } else {
                enc
            }
            if (plain.isBlank()) return null
            val root = JSONObject(plain)
            OfflineSnapshot(
                user = root.optJSONObject("user")?.let(::userFromJson),
                friends = buildList {
                    val arr = root.optJSONArray("friends") ?: JSONArray()
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(::userFromJson)?.let(::add)
                },
                groups = buildList {
                    val arr = root.optJSONArray("groups") ?: JSONArray()
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(::groupFromJson)?.let(::add)
                },
                callLogs = buildList {
                    val arr = root.optJSONArray("callLogs") ?: JSONArray()
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(::callLogFromJson)?.let(::add)
                },
                privateChats = buildMap {
                    val obj = root.optJSONObject("privateChats") ?: JSONObject()
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        val arr = obj.optJSONArray(k) ?: continue
                        put(k, buildList {
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(::messageFromJson)?.let(::add)
                        })
                    }
                },
                groupChats = buildMap {
                    val obj = root.optJSONObject("groupChats") ?: JSONObject()
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        val arr = obj.optJSONArray(k) ?: continue
                        put(k, buildList {
                            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(::messageFromJson)?.let(::add)
                        })
                    }
                },
                privateChatTimestamps = buildMap {
                    val obj = root.optJSONObject("privateChatTimestamps") ?: JSONObject()
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        val v = obj.optLong(k, 0L)
                        if (v > 0L) put(k, v)
                    }
                },
                privateChatUnreadCounts = buildMap {
                    val obj = root.optJSONObject("privateChatUnreadCounts") ?: JSONObject()
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        val v = obj.optInt(k, 0)
                        if (v > 0) put(k, v)
                    }
                },
                privateChatClearedBeforeTs = buildMap {
                    val obj = root.optJSONObject("privateChatClearedBeforeTs") ?: JSONObject()
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        val v = obj.optLong(k, 0L)
                        if (v > 0L) put(k, v)
                    }
                }
            )
        }.getOrNull()
    }

    private fun userToJson(u: TellmeUser) = JSONObject().apply {
        put("uid", u.uid)
        put("username", u.username)
        put("email", u.email)
        put("nama", u.nama)
        put("foto", u.foto)
        put("pin", u.pin)
        put("createdAt", u.createdAt)
        put("isOnline", u.isOnline)
        put("stealthMode", u.stealthMode)
        put("lastSeen", u.lastSeen)
        put("statusText", u.statusText)
        put("statusUpdatedAt", u.statusUpdatedAt)
    }

    private fun userFromJson(o: JSONObject) = TellmeUser(
        uid = o.optString("uid", ""),
        username = o.optString("username", ""),
        email = o.optString("email", ""),
        nama = o.optString("nama", ""),
        foto = o.optString("foto", ""),
        pin = o.optString("pin", ""),
        createdAt = o.optLong("createdAt", 0L),
        isOnline = o.optBoolean("isOnline", false),
        stealthMode = o.optBoolean("stealthMode", false),
        lastSeen = o.optLong("lastSeen", 0L),
        statusText = o.optString("statusText", ""),
        statusUpdatedAt = o.optLong("statusUpdatedAt", 0L)
    )

    private fun groupToJson(g: TellmeGroup) = JSONObject().apply {
        put("groupId", g.groupId)
        put("name", g.name)
        put("creatorUid", g.creatorUid)
        put("creatorName", g.creatorName)
        put("createdAt", g.createdAt)
        put("memberUids", JSONArray(g.memberUids))
        put("pendingInviteUids", JSONArray(g.pendingInviteUids))
        put("adminUids", JSONArray(g.adminUids))
        put("memberProfiles", JSONArray().apply { g.memberProfiles.forEach { put(userToJson(it)) } })
    }

    private fun groupFromJson(o: JSONObject) = TellmeGroup(
        groupId = o.optString("groupId", ""),
        name = o.optString("name", ""),
        creatorUid = o.optString("creatorUid", ""),
        creatorName = o.optString("creatorName", ""),
        createdAt = o.optLong("createdAt", 0L),
        memberUids = buildList {
            val arr = o.optJSONArray("memberUids") ?: JSONArray()
            for (i in 0 until arr.length()) add(arr.optString(i, ""))
        }.filter { it.isNotBlank() },
        pendingInviteUids = buildList {
            val arr = o.optJSONArray("pendingInviteUids") ?: JSONArray()
            for (i in 0 until arr.length()) add(arr.optString(i, ""))
        }.filter { it.isNotBlank() },
        memberProfiles = buildList {
            val arr = o.optJSONArray("memberProfiles") ?: JSONArray()
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(::userFromJson)?.let(::add)
        },
        adminUids = buildList {
            val arr = o.optJSONArray("adminUids") ?: JSONArray()
            for (i in 0 until arr.length()) add(arr.optString(i, ""))
        }.filter { it.isNotBlank() }
    )

    private fun callLogToJson(c: CallLogEntry) = JSONObject().apply {
        put("id", c.id)
        put("peerUid", c.peerUid)
        put("peerName", c.peerName)
        put("peerFoto", c.peerFoto)
        put("callType", c.callType.name)
        put("direction", c.direction.name)
        put("timestampMillis", c.timestampMillis)
        put("durationSec", c.durationSec)
    }

    private fun callLogFromJson(o: JSONObject) = CallLogEntry(
        id = o.optString("id", ""),
        peerUid = o.optString("peerUid", ""),
        peerName = o.optString("peerName", ""),
        peerFoto = o.optString("peerFoto", ""),
        callType = VoipCallType.fromWire(o.optString("callType", "AUDIO")),
        direction = CallLogDirection.fromWire(o.optString("direction", "OUTGOING")),
        timestampMillis = o.optLong("timestampMillis", 0L),
        durationSec = o.optInt("durationSec", 0)
    )

    private fun messageToJson(m: PrivateMessage) = JSONObject().apply {
        put("id", m.id)
        put("senderUid", m.senderUid)
        put("senderName", m.senderName)
        put("text", m.text)
        put("timestampMillis", m.timestampMillis)
        put("formattedTime", m.formattedTime)
        put("deliveryState", m.deliveryState.name)
        if (m.replyToMessageId.isNotBlank()) put("replyToMessageId", m.replyToMessageId)
        if (m.replyToText.isNotBlank()) put("replyToText", m.replyToText)
        if (m.replyToSender.isNotBlank()) put("replyToSender", m.replyToSender)
        if (m.replyToStatusOwnerUid.isNotBlank()) put("replyToStatusOwnerUid", m.replyToStatusOwnerUid)
        if (m.replyToStatusMediaType.isNotBlank()) put("replyToStatusMediaType", m.replyToStatusMediaType)
        if (m.replyToStatusThumbUrl.isNotBlank()) put("replyToStatusThumbUrl", m.replyToStatusThumbUrl)
        if (m.isEdited) put("isEdited", true)
        if (m.editedAt > 0L) put("editedAt", m.editedAt)
        m.attachment?.let { att ->
            put("attType", att.type.name)
            put("attName", att.fileName)
            put("attMime", att.mimeType)
            // Never cache giant Base64 videos inside the JSON snapshot (prevents 188 MB bloat / OOM).
            val safeData = if (att.type == AttachmentType.VIDEO && att.dataBase64.length > 80_000) {
                ""
            } else {
                att.dataBase64
            }
            put("attData", safeData)
            put("attSize", att.sizeBytes)
            put("attDur", att.durationSec)
            if (att.thumbnailBase64.isNotBlank()) put("attThumb", att.thumbnailBase64)
            if (att.chunkCount > 0) put("attChunkCount", att.chunkCount)
            if (att.chunkRoomId.isNotBlank()) put("attChunkRoomId", att.chunkRoomId)
            if (att.chunkMsgId.isNotBlank()) put("attChunkMsgId", att.chunkMsgId)
            if (att.stickerId.isNotBlank()) put("attStickerId", att.stickerId)
            if (att.mediaUrl.isNotBlank()) put("attMediaUrl", att.mediaUrl)
        }
    }

    private fun messageFromJson(o: JSONObject): PrivateMessage {
        val attType = AttachmentType.fromWire(o.optString("attType", ""))
        val att = if (attType != AttachmentType.NONE) {
            ChatAttachment(
                type = attType,
                fileName = o.optString("attName", ""),
                mimeType = o.optString("attMime", ""),
                dataBase64 = o.optString("attData", ""),
                sizeBytes = o.optLong("attSize", 0L),
                durationSec = o.optInt("attDur", 0),
                thumbnailBase64 = o.optString("attThumb", ""),
                chunkCount = o.optInt("attChunkCount", 0),
                chunkRoomId = o.optString("attChunkRoomId", ""),
                chunkMsgId = o.optString("attChunkMsgId", ""),
                stickerId = o.optString("attStickerId", ""),
                mediaUrl = o.optString("attMediaUrl", "")
            )
        } else {
            null
        }
        val ds = runCatching {
            MessageDeliveryState.valueOf(o.optString("deliveryState", MessageDeliveryState.SENT_OFFLINE_SINGLE.name))
        }.getOrDefault(MessageDeliveryState.SENT_OFFLINE_SINGLE)
        return PrivateMessage(
            id = o.optString("id", ""),
            senderUid = o.optString("senderUid", ""),
            senderName = o.optString("senderName", ""),
            text = o.optString("text", ""),
            timestampMillis = o.optLong("timestampMillis", 0L),
            formattedTime = o.optString("formattedTime", "--:--"),
            isPending = false,
            attachment = att,
            replyToMessageId = o.optString("replyToMessageId", ""),
            replyToText = o.optString("replyToText", ""),
            replyToSender = o.optString("replyToSender", ""),
            replyToStatusOwnerUid = o.optString("replyToStatusOwnerUid", ""),
            replyToStatusMediaType = o.optString("replyToStatusMediaType", ""),
            replyToStatusThumbUrl = o.optString("replyToStatusThumbUrl", ""),
            isEdited = o.optBoolean("isEdited", false),
            editedAt = o.optLong("editedAt", 0L),
            deliveryState = ds
        )
    }
}

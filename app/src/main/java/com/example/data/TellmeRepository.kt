package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class TellmeRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val BASE_URL =
            "https://tellme-a51e3-default-rtdb.asia-southeast1.firebasedatabase.app"
        const val CHAT_ENDPOINT = "$BASE_URL/chat-umum.json"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    // =====================================================================
    // PUBLIC CHAT (chat-umum)
    // =====================================================================

    suspend fun fetchMessages(): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(CHAT_ENDPOINT).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code}: ${response.message}")
                    )
                }
                val body = response.body?.string()?.trim().orEmpty()
                if (body.isEmpty() || body == "null") {
                    return@withContext Result.success(emptyList())
                }

                val jsonObject = JSONObject(body)
                val sortedKeys = buildList {
                    val iter = jsonObject.keys()
                    while (iter.hasNext()) add(iter.next())
                }.sorted()

                val parsed = sortedKeys.mapNotNull { key ->
                    parseEntry(key, jsonObject.opt(key))
                }
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        senderName: String,
        messageText: String,
        attachment: ChatAttachment? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanText = messageText.trim()
            val bodyString = if (attachment == null || attachment.type == AttachmentType.NONE) {
                // Keep exact "Nama : Pesan" format for text messages in chat-umum.json
                JSONObject.quote("${senderName.trim()} : $cleanText")
            } else {
                val summary = cleanText.ifBlank { defaultAttachmentSummary(attachment) }
                JSONObject().apply {
                    put("pesan", "${senderName.trim()} : $summary")
                    put("timestamp", System.currentTimeMillis())
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                }.toString()
            }

            val requestBody = bodyString.toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder().url(CHAT_ENDPOINT).post(requestBody).build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code}: ${response.message}")
                    )
                }
                val respText = response.body?.string().orEmpty()
                val createdKey = runCatching {
                    JSONObject(respText).optString("name", "")
                }.getOrDefault("")
                Result.success(createdKey)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // USER PROFILE, STEALTH PRESENCE, PHOTO & PIN MAPPINGS
    // =====================================================================

    suspend fun fetchUserProfile(uid: String): Result<TellmeUser?> = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE_URL/users/${encodeSegment(uid)}.json"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code}: ${response.message}")
                    )
                }
                val body = response.body?.string()?.trim().orEmpty()
                if (body.isEmpty() || body == "null") {
                    return@withContext Result.success(null)
                }
                val obj = JSONObject(body)
                val user = TellmeUser(
                    uid = uid,
                    username = obj.optString("username", ""),
                    email = obj.optString("email", ""),
                    nama = obj.optString("nama", ""),
                    foto = obj.optString("foto", ""),
                    pin = obj.optString("pin", ""),
                    createdAt = obj.optLong("createdAt", 0L),
                    isOnline = obj.optBoolean("isOnline", false),
                    stealthMode = obj.optBoolean("stealthMode", false),
                    lastSeen = obj.optLong("lastSeen", 0L)
                )
                if (user.username.isBlank()) Result.success(null) else Result.success(user)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun isUsernameAvailable(username: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val target = username.trim()
            if (target.isEmpty()) return@withContext Result.success(false)

            val exactBody = getRawJson("$BASE_URL/usernames/${encodeSegment(target)}.json")
            if (exactBody != null && exactBody != "null") {
                return@withContext Result.success(false)
            }

            val allUsernamesBody = getRawJson("$BASE_URL/usernames.json")
            if (allUsernamesBody != null && allUsernamesBody != "null") {
                val obj = JSONObject(allUsernamesBody)
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val existing = iter.next()
                    if (existing.equals(target, ignoreCase = true) && !obj.isNull(existing)) {
                        return@withContext Result.success(false)
                    }
                }
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateUniquePin(): Result<String> = withContext(Dispatchers.IO) {
        try {
            repeat(20) {
                val candidate = PinGenerator.generateSixCharPin()
                val body = getRawJson("$BASE_URL/pins/${encodeSegment(candidate)}.json")
                if (body == null || body == "null") {
                    return@withContext Result.success(candidate)
                }
            }
            Result.failure(IllegalStateException("Gagal membuat kode PIN unik, silakan coba lagi"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createUserProfile(
        uid: String,
        username: String,
        email: String,
        nama: String,
        foto: String
    ): Result<TellmeUser> = withContext(Dispatchers.IO) {
        try {
            val cleanedUsername = username.trim()
            val available = isUsernameAvailable(cleanedUsername).getOrThrow()
            if (!available) {
                return@withContext Result.failure(
                    IllegalArgumentException("Username \"$cleanedUsername\" sudah digunakan. Pilih username lain.")
                )
            }

            val pin = generateUniquePin().getOrThrow()
            val createdAt = System.currentTimeMillis()

            val userJson = JSONObject().apply {
                put("username", cleanedUsername)
                put("email", email)
                put("nama", nama)
                put("foto", foto)
                put("pin", pin)
                put("createdAt", createdAt)
                put("isOnline", true)
                put("stealthMode", false)
                put("lastSeen", createdAt)
            }

            putJson("$BASE_URL/users/${encodeSegment(uid)}.json", userJson.toString())
            putJson(
                "$BASE_URL/usernames/${encodeSegment(cleanedUsername)}.json",
                JSONObject.quote(uid)
            )
            putJson(
                "$BASE_URL/pins/${encodeSegment(pin)}.json",
                JSONObject.quote(uid)
            )

            Result.success(
                TellmeUser(
                    uid = uid,
                    username = cleanedUsername,
                    email = email,
                    nama = nama,
                    foto = foto,
                    pin = pin,
                    createdAt = createdAt,
                    isOnline = true,
                    stealthMode = false,
                    lastSeen = createdAt
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun regeneratePin(uid: String, oldPin: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val newPin = generateUniquePin().getOrThrow()
                putJson("$BASE_URL/pins/${encodeSegment(newPin)}.json", JSONObject.quote(uid))
                val patchBody = JSONObject().apply { put("pin", newPin) }.toString()
                patchJson("$BASE_URL/users/${encodeSegment(uid)}.json", patchBody)
                if (oldPin.isNotBlank() && oldPin != newPin) {
                    runCatching { deletePath("$BASE_URL/pins/${encodeSegment(oldPin)}.json") }
                }
                Result.success(newPin)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun updateProfilePhoto(uid: String, fotoDataOrUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val patchBody = JSONObject().apply { put("foto", fotoDataOrUrl) }.toString()
                patchJson("$BASE_URL/users/${encodeSegment(uid)}.json", patchBody)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun updateStealthAndPresence(
        uid: String,
        isOnline: Boolean,
        stealthMode: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val patchBody = JSONObject().apply {
                put("isOnline", isOnline)
                put("stealthMode", stealthMode)
                put("lastSeen", System.currentTimeMillis())
            }.toString()
            patchJson("$BASE_URL/users/${encodeSegment(uid)}.json", patchBody)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // FRIENDS (PIN / USERNAME LOOKUP & MUTUAL STORAGE)
    // =====================================================================

    suspend fun addFriendByPinOrUsername(
        myUid: String,
        rawQuery: String
    ): Result<TellmeUser> = withContext(Dispatchers.IO) {
        try {
            val query = rawQuery.trim()
            if (query.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Masukkan Username atau PIN teman terlebih dahulu")
                )
            }

            val upperQuery = query.uppercase()
            var targetUid = parseStringValue(
                getRawJson("$BASE_URL/pins/${encodeSegment(upperQuery)}.json")
            )

            if (targetUid == null) {
                targetUid = parseStringValue(
                    getRawJson("$BASE_URL/usernames/${encodeSegment(query)}.json")
                )
            }

            if (targetUid == null) {
                val allUsernames = getRawJson("$BASE_URL/usernames.json")
                if (allUsernames != null && allUsernames != "null") {
                    val obj = JSONObject(allUsernames)
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val key = iter.next()
                        if (key.equals(query, ignoreCase = true) && !obj.isNull(key)) {
                            targetUid = obj.optString(key, "").takeIf { it.isNotBlank() }
                            if (targetUid != null) break
                        }
                    }
                }
            }

            if (targetUid.isNullOrBlank()) {
                return@withContext Result.failure(
                    NoSuchElementException("Username / PIN tidak ditemukan")
                )
            }

            if (targetUid == myUid) {
                return@withContext Result.failure(
                    IllegalArgumentException("Tidak bisa menambahkan diri sendiri sebagai teman")
                )
            }

            val friendProfile = fetchUserProfile(targetUid).getOrThrow()
                ?: return@withContext Result.failure(
                    NoSuchElementException("Username / PIN tidak ditemukan")
                )

            putJson(
                "$BASE_URL/users/${encodeSegment(myUid)}/friends/${encodeSegment(targetUid)}.json",
                "true"
            )
            putJson(
                "$BASE_URL/users/${encodeSegment(targetUid)}/friends/${encodeSegment(myUid)}.json",
                "true"
            )

            Result.success(friendProfile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchFriends(myUid: String): Result<List<TellmeUser>> = withContext(Dispatchers.IO) {
        try {
            val body = getRawJson("$BASE_URL/users/${encodeSegment(myUid)}/friends.json")
            if (body == null || body == "null") {
                return@withContext Result.success(emptyList())
            }
            val friendsObj = JSONObject(body)
            val friendUids = buildList {
                val iter = friendsObj.keys()
                while (iter.hasNext()) {
                    val key = iter.next()
                    if (friendsObj.optBoolean(key, false) && key != myUid) {
                        add(key)
                    }
                }
            }
            val profiles = coroutineScope {
                friendUids.map { friendUid ->
                    async { fetchUserProfile(friendUid).getOrNull() }
                }.awaitAll()
            }.filterNotNull().sortedBy { it.username.lowercase() }

            Result.success(profiles)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // 1-ON-1 PRIVATE CHAT (private_chat/[uidA_uidB])
    // =====================================================================

    suspend fun fetchPrivateMessages(
        myUid: String,
        friendUid: String
    ): Result<List<PrivateMessage>> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }

            val body = getRawJson("$BASE_URL/private_chat/${encodeSegment(roomId)}.json")
            if (body == null || body == "null") {
                return@withContext Result.success(emptyList())
            }

            val obj = JSONObject(body)
            val sortedKeys = buildList {
                val iter = obj.keys()
                while (iter.hasNext()) add(iter.next())
            }.sorted()

            val messages = sortedKeys.mapNotNull { key ->
                parsePrivateEntry(key, obj.opt(key))
            }
            Result.success(messages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendPrivateMessage(
        myUid: String,
        myUsername: String,
        friendUid: String,
        text: String,
        attachment: ChatAttachment? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }

            val cleanText = text.trim()
            val payload = JSONObject().apply {
                put("senderUid", myUid)
                put("senderName", myUsername)
                put("text", cleanText.ifBlank {
                    attachment?.let { defaultAttachmentSummary(it) }.orEmpty()
                })
                put("timestamp", System.currentTimeMillis())
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                }
            }
            val requestBody = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url("$BASE_URL/private_chat/${encodeSegment(roomId)}.json")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code}: ${response.message}")
                    )
                }
                val respText = response.body?.string().orEmpty()
                val key = runCatching { JSONObject(respText).optString("name", "") }.getOrDefault("")
                Result.success(key)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isParticipant(myUid: String, roomId: String): Boolean {
        if (myUid.isBlank()) return false
        return roomId.startsWith("${myUid}_") || roomId.endsWith("_${myUid}")
    }

    // =====================================================================
    // PARSING & HTTP HELPERS
    // =====================================================================

    private fun defaultAttachmentSummary(attachment: ChatAttachment): String {
        return when (attachment.type) {
            AttachmentType.VOICE -> "🎤 Voice Note (${attachment.durationSec}d)"
            AttachmentType.IMAGE -> "📷 Gambar"
            AttachmentType.VIDEO -> "🎬 Video"
            AttachmentType.OFFICE -> "📄 ${attachment.fileName}"
            AttachmentType.NONE -> ""
        }
    }

    private fun extractAttachment(obj: JSONObject): ChatAttachment? {
        val type = AttachmentType.fromWire(obj.optString("attachmentType", ""))
        if (type == AttachmentType.NONE) return null
        return ChatAttachment(
            type = type,
            fileName = obj.optString("attachmentName", ""),
            mimeType = obj.optString("attachmentMime", ""),
            dataBase64 = obj.optString("attachmentData", ""),
            sizeBytes = obj.optLong("attachmentSize", 0L),
            durationSec = obj.optInt("durationSec", 0)
        )
    }

    private fun getRawJson(url: String): String? {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            return response.body?.string()?.trim()
        }
    }

    private fun putJson(url: String, jsonBody: String) {
        val request = Request.Builder()
            .url(url)
            .put(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
        }
    }

    private fun patchJson(url: String, jsonBody: String) {
        val request = Request.Builder()
            .url(url)
            .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
        }
    }

    private fun deletePath(url: String) {
        val request = Request.Builder().url(url).delete().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
        }
    }

    private fun parseStringValue(rawBody: String?): String? {
        if (rawBody == null || rawBody == "null" || rawBody.isBlank()) return null
        return runCatching {
            if (rawBody.startsWith("\"") && rawBody.endsWith("\"")) {
                JSONObject("{\"v\":$rawBody}").optString("v", "").takeIf { it.isNotBlank() }
            } else {
                rawBody.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun parsePrivateEntry(key: String, rawValue: Any?): PrivateMessage? {
        if (rawValue == null || rawValue == JSONObject.NULL) return null
        val pushTs = FirebasePushIdDecoder.decodeTimestamp(key)
        return when (rawValue) {
            is JSONObject -> {
                val attachment = extractAttachment(rawValue)
                val text = rawValue.optString("text")
                    .ifBlank { rawValue.optString("pesan") }
                    .ifBlank { rawValue.optString("message") }
                if (text.isBlank() && attachment == null) return null
                val senderUid = rawValue.optString("senderUid", "")
                val senderName = rawValue.optString("senderName")
                    .ifBlank { rawValue.optString("sender") }
                    .ifBlank { "Teman" }
                val ts = rawValue.optLong("timestamp", 0L).takeIf { it > 0L } ?: (pushTs ?: 0L)
                val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
                PrivateMessage(
                    id = key,
                    senderUid = senderUid,
                    senderName = senderName,
                    text = text,
                    timestampMillis = ts,
                    formattedTime = timeLabel,
                    attachment = attachment
                )
            }

            is String -> {
                val (sender, content) = splitSenderAndMessage(rawValue)
                if (content.isBlank()) return null
                val ts = pushTs ?: 0L
                val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
                PrivateMessage(
                    id = key,
                    senderUid = "",
                    senderName = sender,
                    text = content,
                    timestampMillis = ts,
                    formattedTime = timeLabel
                )
            }

            else -> null
        }
    }

    internal fun parseEntry(key: String, rawValue: Any?): ChatMessage? {
        if (rawValue == null || rawValue == JSONObject.NULL) return null
        val pushTimestamp = FirebasePushIdDecoder.decodeTimestamp(key)

        return when (rawValue) {
            is String -> {
                val (sender, content) = splitSenderAndMessage(rawValue)
                if (content.isBlank() && sender == "Anonim") return null
                val ts = pushTimestamp ?: 0L
                val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
                ChatMessage(
                    id = key,
                    sender = sender,
                    text = content,
                    timestampMillis = ts,
                    formattedTime = timeLabel
                )
            }

            is JSONObject -> {
                val attachment = extractAttachment(rawValue)
                val rawText = rawValue.optString("pesan")
                    .ifBlank { rawValue.optString("message") }
                    .ifBlank { rawValue.optString("text") }
                    .ifBlank { rawValue.optString("isi") }

                val explicitSender = rawValue.optString("nama")
                    .ifBlank { rawValue.optString("sender") }
                    .ifBlank { rawValue.optString("user") }
                    .ifBlank { rawValue.optString("name") }

                val (sender, content) = if (explicitSender.isNotBlank() && !rawText.contains(" : ")) {
                    explicitSender.trim() to rawText.trim()
                } else {
                    splitSenderAndMessage(rawText)
                }

                if (content.isBlank() && attachment == null) return null

                val objectTs = rawValue.optLong("timestamp", 0L)
                val ts = if (objectTs > 0L) objectTs else (pushTimestamp ?: 0L)
                val explicitTime = rawValue.optString("waktu")
                    .ifBlank { rawValue.optString("time") }
                val timeLabel = when {
                    explicitTime.isNotBlank() -> explicitTime
                    ts > 0L -> FirebasePushIdDecoder.formatHourMinute(ts)
                    else -> "--:--"
                }

                ChatMessage(
                    id = key,
                    sender = sender,
                    text = content,
                    timestampMillis = ts,
                    formattedTime = timeLabel,
                    attachment = attachment
                )
            }

            else -> {
                val str = rawValue.toString()
                val (sender, content) = splitSenderAndMessage(str)
                val ts = pushTimestamp ?: 0L
                val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
                ChatMessage(
                    id = key,
                    sender = sender,
                    text = content,
                    timestampMillis = ts,
                    formattedTime = timeLabel
                )
            }
        }
    }

    internal fun splitSenderAndMessage(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        val spacedColonIndex = trimmed.indexOf(" : ")
        if (spacedColonIndex > 0) {
            val sender = trimmed.substring(0, spacedColonIndex).trim()
            val message = trimmed.substring(spacedColonIndex + 3).trim()
            return sender.ifBlank { "Anonim" } to message
        }
        val colonIndex = trimmed.indexOf(':')
        if (colonIndex > 0) {
            val sender = trimmed.substring(0, colonIndex).trim()
            val message = trimmed.substring(colonIndex + 1).trim()
            return sender.ifBlank { "Anonim" } to message
        }
        return "Anonim" to trimmed
    }
}

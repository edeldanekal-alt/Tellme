package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.messaging.FirebaseMessaging
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

class TellmeRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(22, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val BASE_URL =
            "https://tellme-a51e3-default-rtdb.asia-southeast1.firebasedatabase.app"
        const val CHAT_ENDPOINT = "$BASE_URL/chat-umum.json"
        const val NO_CONNECTION_TEXT = "No connection"
        private const val PROFILE_CACHE_TTL_MS = 20_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun isConnectionError(error: Throwable?): Boolean {
            var cur: Throwable? = error
            var depth = 0
            while (cur != null && depth < 8) {
                if (cur is UnknownHostException ||
                    cur is ConnectException ||
                    cur is SocketTimeoutException ||
                    cur is SSLException
                ) {
                    return true
                }
                val msg = cur.message?.lowercase().orEmpty()
                if (msg.contains("failed to connect") ||
                    msg.contains("unable to resolve host") ||
                    msg.contains("network is unreachable") ||
                    msg.contains("software caused connection abort") ||
                    msg.contains("connection reset") ||
                    msg.contains("connection refused") ||
                    msg.contains("timeout") ||
                    msg.contains("no address associated") ||
                    msg.contains("no connection") ||
                    msg.contains("client is offline")
                ) {
                    return true
                }
                cur = cur.cause
                depth++
            }
            return false
        }

        fun friendlyNetworkMessage(error: Throwable?, fallback: String): String {
            return if (isConnectionError(error)) {
                NO_CONNECTION_TEXT
            } else {
                error?.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
            }
        }
    }

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedTokenUid: String? = null

    @Volatile
    private var cachedTokenFetchedAt: Long = 0L

    private val profileCache = ConcurrentHashMap<String, Pair<TellmeUser, Long>>()

    fun invalidateProfileCache(uid: String? = null) {
        if (uid.isNullOrBlank()) {
            profileCache.clear()
        } else {
            profileCache.remove(uid)
        }
    }

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private fun appendAuthParam(rawUrl: String, token: String?): String {
        if (token.isNullOrBlank()) return rawUrl
        val sep = if ('?' in rawUrl) '&' else '?'
        return "$rawUrl${sep}auth=${encodeSegment(token)}"
    }

    private fun databaseOrNull(): FirebaseDatabase? =
        runCatching { FirebaseDatabase.getInstance(BASE_URL) }.getOrNull()

    private fun invalidateCachedToken() {
        cachedToken = null
        cachedTokenUid = null
        cachedTokenFetchedAt = 0L
    }

    private suspend fun resolveAuthToken(forceRefresh: Boolean = false): String? {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return null
        val now = System.currentTimeMillis()
        if (!forceRefresh &&
            cachedTokenUid == currentUser.uid &&
            !cachedToken.isNullOrBlank() &&
            now - cachedTokenFetchedAt < 35 * 60_000L
        ) {
            return cachedToken
        }
        val fetched = runCatching {
            currentUser.getIdToken(forceRefresh).awaitResult()?.token
        }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: if (!forceRefresh) {
                runCatching {
                    currentUser.getIdToken(true).awaitResult()?.token
                }.getOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        if (!fetched.isNullOrBlank()) {
            cachedToken = fetched
            cachedTokenUid = currentUser.uid
            cachedTokenFetchedAt = System.currentTimeMillis()
        }
        return fetched
    }

    private suspend fun requireLiveIdToken(forceRefresh: Boolean = true): String {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: throw IOException("Sesi login Firebase tidak aktif (401). Silakan login ulang.")
        val token = resolveAuthToken(forceRefresh = forceRefresh)
            ?.takeIf { it.isNotBlank() }
            ?: resolveAuthToken(forceRefresh = true)?.takeIf { it.isNotBlank() }
            ?: throw IOException("Gagal mengambil ID Token Firebase (401). Silakan login ulang.")
        return token
    }

    private fun blockingAuthToken(forceRefresh: Boolean = false): String? {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return null
        val now = System.currentTimeMillis()
        if (!forceRefresh &&
            cachedTokenUid == currentUser.uid &&
            !cachedToken.isNullOrBlank() &&
            now - cachedTokenFetchedAt < 35 * 60_000L
        ) {
            return cachedToken
        }
        return runCatching {
            val fresh = com.google.android.gms.tasks.Tasks.await(
                currentUser.getIdToken(forceRefresh),
                4,
                TimeUnit.SECONDS
            )?.token
            if (!fresh.isNullOrBlank()) {
                cachedToken = fresh
                cachedTokenUid = currentUser.uid
                cachedTokenFetchedAt = System.currentTimeMillis()
            }
            fresh
        }.getOrNull()
    }

    private suspend fun executeAuthedString(
        rawUrl: String,
        forceFreshAuth: Boolean = false,
        requestBuilder: (signedUrl: String) -> Request
    ): String? {
        val initialToken = if (forceFreshAuth) {
            requireLiveIdToken(forceRefresh = true)
        } else {
            resolveAuthToken(forceRefresh = false)
        }
        val signedUrl = appendAuthParam(rawUrl, initialToken)
        client.newCall(requestBuilder(signedUrl)).execute().use { response ->
            if (response.isSuccessful) {
                return response.body?.string()?.trim()
            }
            if (response.code == 401 || response.code == 403) {
                invalidateCachedToken()
                val refreshed = resolveAuthToken(forceRefresh = true)
                if (!refreshed.isNullOrBlank()) {
                    val retryUrl = appendAuthParam(rawUrl, refreshed)
                    client.newCall(requestBuilder(retryUrl)).execute().use { retryResponse ->
                        if (retryResponse.isSuccessful) {
                            return retryResponse.body?.string()?.trim()
                        }
                        throw IOException("HTTP ${retryResponse.code}: ${retryResponse.message}")
                    }
                }
            }
            throw IOException("HTTP ${response.code}: ${response.message}")
        }
    }

    private suspend fun getRawJson(url: String, forceFreshAuth: Boolean = false): String? {
        return executeAuthedString(url, forceFreshAuth) { signedUrl ->
            Request.Builder().url(signedUrl).get().build()
        }
    }

    private suspend fun putJson(
        url: String,
        jsonBody: String,
        forceFreshAuth: Boolean = false
    ) {
        executeAuthedString(url, forceFreshAuth) { signedUrl ->
            Request.Builder()
                .url(signedUrl)
                .put(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
        }
    }

    private suspend fun patchJson(
        url: String,
        jsonBody: String,
        forceFreshAuth: Boolean = false
    ) {
        executeAuthedString(url, forceFreshAuth) { signedUrl ->
            Request.Builder()
                .url(signedUrl)
                .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()
        }
    }

    private suspend fun deletePath(url: String, forceFreshAuth: Boolean = false) {
        executeAuthedString(url, forceFreshAuth) { signedUrl ->
            Request.Builder().url(signedUrl).delete().build()
        }
    }

    // =====================================================================
    // PUBLIC CHAT (chat-umum) - AES-256-GCM ENCRYPTED
    // =====================================================================

    suspend fun fetchMessages(): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        try {
            val body = getRawJson(CHAT_ENDPOINT).orEmpty()
            if (body.isEmpty() || body == "null") {
                return@withContext Result.success(emptyList())
            }

            val deletedPublicIds = runCatching {
                val delRaw = getRawJson("$BASE_URL/deleted_public_msgs.json")
                if (!delRaw.isNullOrBlank() && delRaw != "null") {
                    val delObj = JSONObject(delRaw)
                    buildSet {
                        val iter = delObj.keys()
                        while (iter.hasNext()) {
                            val k = iter.next()
                            if (delObj.optBoolean(k, false) || delObj.optString(k, "") == "true") {
                                add(k)
                            }
                        }
                    }
                } else {
                    emptySet()
                }
            }.getOrDefault(emptySet())

            val jsonObject = JSONObject(body)
            val sortedKeys = buildList {
                val iter = jsonObject.keys()
                while (iter.hasNext()) add(iter.next())
            }.sorted()

            val parsed = sortedKeys.mapNotNull { key ->
                if (key in deletedPublicIds) return@mapNotNull null
                parseEntry(key, jsonObject.opt(key))
            }
            Result.success(parsed)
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
            val summary = cleanText.ifBlank {
                attachment?.let { defaultAttachmentSummary(it) }.orEmpty()
            }
            val innerPayload = JSONObject().apply {
                put("sender", senderName.trim())
                put("pesan", "${senderName.trim()} : $summary")
                put("timestamp", System.currentTimeMillis())
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                }
            }.toString()

            val encryptedEnvelope = JSONObject().apply {
                put("enc", TellmeCrypto.encryptText(innerPayload, TellmeCrypto.publicChatScope()))
                put("v", 2)
            }.toString()

            val respText = executeAuthedString(CHAT_ENDPOINT) { signedUrl ->
                Request.Builder()
                    .url(signedUrl)
                    .post(encryptedEnvelope.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            }.orEmpty()
            val createdKey = runCatching {
                JSONObject(respText).optString("name", "")
            }.getOrDefault("")
            Result.success(createdKey)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePublicMessage(
        messageId: String,
        actorUid: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (messageId.isBlank() || messageId.startsWith("pending_")) {
                return@withContext Result.success(Unit)
            }
            val deleteOutcome = runCatching {
                deletePath("$BASE_URL/chat-umum/${encodeSegment(messageId)}.json")
            }
            val tombstoneOutcome = runCatching {
                putJson("$BASE_URL/deleted_public_msgs/${encodeSegment(messageId)}.json", "true")
            }
            if (actorUid.isNotBlank()) {
                runCatching { hideMessageForUser(actorUid, messageId) }
            }
            if (deleteOutcome.isFailure && tombstoneOutcome.isFailure) {
                throw deleteOutcome.exceptionOrNull()
                    ?: tombstoneOutcome.exceptionOrNull()
                    ?: IOException("Gagal menghapus pesan")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // USER PROFILE (ENCRYPTED PERSONAL FIELDS), PHOTO, NAME & STEALTH
    // =====================================================================

    private fun buildEncryptedProfileBlob(
        email: String,
        nama: String,
        foto: String,
        pin: String,
        createdAt: Long,
        statusText: String = "",
        statusUpdatedAt: Long = 0L
    ): String {
        val personalJson = JSONObject().apply {
            put("email", email)
            put("nama", nama)
            put("foto", foto)
            put("pin", pin)
            put("createdAt", createdAt)
            put("statusText", statusText)
            put("statusUpdatedAt", statusUpdatedAt)
        }.toString()
        return personalJson
    }

    suspend fun fetchUserProfile(
        uid: String,
        useCache: Boolean = false
    ): Result<TellmeUser?> = withContext(Dispatchers.IO) {
        try {
            if (uid.isBlank()) return@withContext Result.success(null)
            if (useCache) {
                val cached = profileCache[uid]
                if (cached != null && System.currentTimeMillis() - cached.second < PROFILE_CACHE_TTL_MS) {
                    return@withContext Result.success(cached.first)
                }
            }
            val body = getRawJson("$BASE_URL/users/${encodeSegment(uid)}.json").orEmpty()
            if (body.isEmpty() || body == "null") {
                return@withContext Result.success(null)
            }
            val obj = JSONObject(body)
            val username = obj.optString("username", "")
            if (username.isBlank()) return@withContext Result.success(null)

            val encProfile = obj.optString("encProfile", "")
            val personalObj = if (TellmeCrypto.isEncrypted(encProfile)) {
                val plain = TellmeCrypto.decryptText(encProfile, TellmeCrypto.userProfileScope(uid))
                runCatching { JSONObject(plain) }.getOrNull() ?: obj
            } else {
                obj
            }

            val user = TellmeUser(
                uid = uid,
                username = username,
                email = personalObj.optString("email", obj.optString("email", "")),
                nama = personalObj.optString("nama", obj.optString("nama", "")),
                foto = personalObj.optString("foto", obj.optString("foto", "")),
                pin = personalObj.optString("pin", obj.optString("pin", "")),
                createdAt = personalObj.optLong("createdAt", obj.optLong("createdAt", 0L)),
                isOnline = obj.optBoolean("isOnline", false),
                stealthMode = obj.optBoolean("stealthMode", false),
                lastSeen = obj.optLong("lastSeen", 0L),
                statusText = personalObj.optString("statusText", obj.optString("statusText", "")),
                statusUpdatedAt = personalObj.optLong("statusUpdatedAt", obj.optLong("statusUpdatedAt", 0L))
            )
            profileCache[uid] = user to System.currentTimeMillis()
            Result.success(user)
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
            val defaultStatus = "Ada di Tellme 💬"
            val personalJson = buildEncryptedProfileBlob(
                email = email,
                nama = nama,
                foto = foto,
                pin = pin,
                createdAt = createdAt,
                statusText = defaultStatus,
                statusUpdatedAt = createdAt
            )
            val encryptedBlob = TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid))

            val userJson = JSONObject().apply {
                put("username", cleanedUsername)
                put("encProfile", encryptedBlob)
                put("pinHash", TellmeCrypto.hashPinIndex(pin))
                put("isOnline", true)
                put("stealthMode", false)
                put("lastSeen", createdAt)
                put("statusText", defaultStatus)
                put("statusUpdatedAt", createdAt)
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

            val created = TellmeUser(
                uid = uid,
                username = cleanedUsername,
                email = email,
                nama = nama,
                foto = foto,
                pin = pin,
                createdAt = createdAt,
                isOnline = true,
                stealthMode = false,
                lastSeen = createdAt,
                statusText = defaultStatus,
                statusUpdatedAt = createdAt
            )
            profileCache[uid] = created to System.currentTimeMillis()
            Result.success(created)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProfileName(uid: String, newNama: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val cleanName = newNama.trim()
                require(cleanName.isNotEmpty()) { "Nama tidak boleh kosong" }
                val current = fetchUserProfile(uid, useCache = false).getOrThrow()
                    ?: throw IllegalStateException("Profil tidak ditemukan")
                val personalJson = buildEncryptedProfileBlob(
                    email = current.email,
                    nama = cleanName,
                    foto = current.foto,
                    pin = current.pin,
                    createdAt = current.createdAt,
                    statusText = current.statusText,
                    statusUpdatedAt = current.statusUpdatedAt
                )
                val patchBody = JSONObject().apply {
                    put(
                        "encProfile",
                        TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid))
                    )
                    put("nama", JSONObject.NULL)
                    put("email", JSONObject.NULL)
                    put("foto", JSONObject.NULL)
                    put("pin", JSONObject.NULL)
                }.toString()
                patchJson("$BASE_URL/users/${encodeSegment(uid)}.json", patchBody)
                invalidateProfileCache(uid)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun updateProfilePhoto(uid: String, fotoDataOrUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val current = fetchUserProfile(uid, useCache = false).getOrThrow()
                    ?: throw IllegalStateException("Profil tidak ditemukan")
                val personalJson = buildEncryptedProfileBlob(
                    email = current.email,
                    nama = current.nama,
                    foto = fotoDataOrUrl,
                    pin = current.pin,
                    createdAt = current.createdAt,
                    statusText = current.statusText,
                    statusUpdatedAt = current.statusUpdatedAt
                )
                val patchBody = JSONObject().apply {
                    put(
                        "encProfile",
                        TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid))
                    )
                    put("nama", JSONObject.NULL)
                    put("email", JSONObject.NULL)
                    put("foto", JSONObject.NULL)
                    put("pin", JSONObject.NULL)
                }.toString()
                patchJson("$BASE_URL/users/${encodeSegment(uid)}.json", patchBody)
                invalidateProfileCache(uid)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun updateProfileStatus(uid: String, newStatus: String): Result<Long> =
        withContext(Dispatchers.IO) {
            try {
                val cleanStatus = newStatus.trim().take(140)
                val updatedAt = System.currentTimeMillis()
                val current = fetchUserProfile(uid, useCache = false).getOrThrow()
                    ?: throw IllegalStateException("Profil tidak ditemukan")
                val personalJson = buildEncryptedProfileBlob(
                    email = current.email,
                    nama = current.nama,
                    foto = current.foto,
                    pin = current.pin,
                    createdAt = current.createdAt,
                    statusText = cleanStatus,
                    statusUpdatedAt = updatedAt
                )
                val patchBody = JSONObject().apply {
                    put(
                        "encProfile",
                        TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid))
                    )
                    put("statusText", cleanStatus)
                    put("statusUpdatedAt", updatedAt)
                }.toString()
                patchJson("$BASE_URL/users/${encodeSegment(uid)}.json", patchBody)
                invalidateProfileCache(uid)
                Result.success(updatedAt)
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
            invalidateProfileCache(uid)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // FRIEND REQUEST APPROVAL FLOW & BLOCK USER
    // =====================================================================

    private suspend fun lookupUidByPinOrUsername(rawQuery: String): String? {
        val query = rawQuery.trim()
        if (query.isEmpty()) return null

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
        return targetUid
    }

    private suspend fun isUserBlocked(ownerUid: String, otherUid: String): Boolean {
        val raw = getRawJson(
            "$BASE_URL/users/${encodeSegment(ownerUid)}/blocked/${encodeSegment(otherUid)}.json"
        )
        return raw == "true"
    }

    suspend fun isBlockedEitherWay(uidA: String, uidB: String): Boolean = withContext(Dispatchers.IO) {
        isUserBlocked(uidA, uidB) || isUserBlocked(uidB, uidA)
    }

    suspend fun sendFriendRequest(
        sender: TellmeUser,
        rawQuery: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val query = rawQuery.trim()
            if (query.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Masukkan Username atau PIN teman terlebih dahulu")
                )
            }

            val targetUid = lookupUidByPinOrUsername(query)
                ?: return@withContext Result.failure(
                    NoSuchElementException("Username / PIN tidak ditemukan")
                )

            if (targetUid == sender.uid) {
                return@withContext Result.failure(
                    IllegalArgumentException("Tidak bisa menambahkan diri sendiri sebagai teman")
                )
            }

            if (isBlockedEitherWay(sender.uid, targetUid)) {
                return@withContext Result.failure(
                    IllegalStateException("Tidak dapat mengirim permintaan ke pengguna ini")
                )
            }

            val targetProfile = fetchUserProfile(targetUid).getOrThrow()
                ?: return@withContext Result.failure(
                    NoSuchElementException("Username / PIN tidak ditemukan")
                )

            // Already mutual friends?
            val alreadyFriend = getRawJson(
                "$BASE_URL/users/${encodeSegment(sender.uid)}/friends/${encodeSegment(targetUid)}.json"
            ) == "true"
            if (alreadyFriend) {
                return@withContext Result.failure(
                    IllegalStateException("Anda sudah berteman dengan ${targetProfile.username}")
                )
            }

            // If target already sent an incoming request to sender, accept mutually right away
            val reverseReq = getRawJson(
                "$BASE_URL/users/${encodeSegment(sender.uid)}/friend_requests_in/${encodeSegment(targetUid)}.json"
            )
            if (reverseReq != null && reverseReq != "null") {
                acceptFriendRequest(sender.uid, targetUid).getOrThrow()
                return@withContext Result.success(
                    "Permintaan dari ${targetProfile.username} disetujui. Sekarang Anda berteman!"
                )
            }

            val reqJson = JSONObject().apply {
                put("fromUid", sender.uid)
                put("fromUsername", sender.username)
                put("fromNama", sender.nama)
                put("fromFoto", sender.foto)
                put("fromPin", sender.pin)
                put("createdAt", System.currentTimeMillis())
            }.toString()

            val encryptedReq = JSONObject().apply {
                put(
                    "enc",
                    TellmeCrypto.encryptText(reqJson, TellmeCrypto.userProfileScope(targetUid))
                )
            }.toString()

            putJson(
                "$BASE_URL/users/${encodeSegment(targetUid)}/friend_requests_in/${encodeSegment(sender.uid)}.json",
                encryptedReq
            )
            putJson(
                "$BASE_URL/users/${encodeSegment(sender.uid)}/friend_requests_out/${encodeSegment(targetUid)}.json",
                "true"
            )

            Result.success(
                "Permintaan pertemanan dikirim ke ${targetProfile.username}. Menunggu persetujuan."
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchIncomingFriendRequests(myUid: String): Result<List<FriendRequest>> =
        withContext(Dispatchers.IO) {
            try {
                val body = getRawJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/friend_requests_in.json"
                )
                if (body == null || body == "null") {
                    return@withContext Result.success(emptyList())
                }
                val root = JSONObject(body)
                val requests = buildList {
                    val iter = root.keys()
                    while (iter.hasNext()) {
                        val fromUid = iter.next()
                        val rawObj = root.optJSONObject(fromUid) ?: continue
                        val enc = rawObj.optString("enc", "")
                        val obj = if (TellmeCrypto.isEncrypted(enc)) {
                            val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(myUid))
                            runCatching { JSONObject(dec) }.getOrNull() ?: rawObj
                        } else {
                            rawObj
                        }
                        val username = obj.optString("fromUsername", "")
                        if (username.isNotBlank()) {
                            add(
                                FriendRequest(
                                    fromUid = fromUid,
                                    fromUsername = username,
                                    fromNama = obj.optString("fromNama", username),
                                    fromFoto = obj.optString("fromFoto", ""),
                                    fromPin = obj.optString("fromPin", ""),
                                    createdAt = obj.optLong("createdAt", 0L)
                                )
                            )
                        }
                    }
                }.sortedByDescending { it.createdAt }
                Result.success(requests)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun acceptFriendRequest(myUid: String, fromUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (isBlockedEitherWay(myUid, fromUid)) {
                    declineFriendRequest(myUid, fromUid)
                    return@withContext Result.failure(
                        IllegalStateException("Pengguna diblokir")
                    )
                }
                putJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/friends/${encodeSegment(fromUid)}.json",
                    "true"
                )
                putJson(
                    "$BASE_URL/users/${encodeSegment(fromUid)}/friends/${encodeSegment(myUid)}.json",
                    "true"
                )
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(myUid)}/friend_requests_in/${encodeSegment(fromUid)}.json"
                    )
                }
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(fromUid)}/friend_requests_out/${encodeSegment(myUid)}.json"
                    )
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun declineFriendRequest(myUid: String, fromUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(myUid)}/friend_requests_in/${encodeSegment(fromUid)}.json"
                    )
                }
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(fromUid)}/friend_requests_out/${encodeSegment(myUid)}.json"
                    )
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun blockUser(myUid: String, targetUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                putJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/blocked/${encodeSegment(targetUid)}.json",
                    "true"
                )
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(myUid)}/friends/${encodeSegment(targetUid)}.json"
                    )
                }
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(targetUid)}/friends/${encodeSegment(myUid)}.json"
                    )
                }
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(myUid)}/friend_requests_in/${encodeSegment(targetUid)}.json"
                    )
                }
                runCatching {
                    deletePath(
                        "$BASE_URL/users/${encodeSegment(targetUid)}/friend_requests_in/${encodeSegment(myUid)}.json"
                    )
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun unblockUser(myUid: String, targetUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                deletePath(
                    "$BASE_URL/users/${encodeSegment(myUid)}/blocked/${encodeSegment(targetUid)}.json"
                )
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun blockUserByUsername(myUid: String, rawUsername: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val targetUid = lookupUidByPinOrUsername(rawUsername.trim())
                    ?: return@withContext Result.failure(
                        NoSuchElementException("Pengguna \"$rawUsername\" tidak ditemukan")
                    )
                if (targetUid == myUid) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Tidak dapat memblokir diri sendiri")
                    )
                }
                blockUser(myUid, targetUid).getOrThrow()
                Result.success(rawUsername.trim())
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun hideMessageForUser(myUid: String, messageId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank() || messageId.isBlank() || messageId.startsWith("pending_")) {
                    return@withContext Result.success(Unit)
                }
                putJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/deleted_msgs/${encodeSegment(messageId)}.json",
                    "true"
                )
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchHiddenMessageIds(myUid: String): Result<Set<String>> =
        withContext(Dispatchers.IO) {
            try {
                val body = getRawJson("$BASE_URL/users/${encodeSegment(myUid)}/deleted_msgs.json")
                if (body == null || body == "null") {
                    return@withContext Result.success(emptySet())
                }
                val obj = JSONObject(body)
                val ids = buildSet {
                    val iter = obj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        if (obj.optBoolean(k, false) || obj.optString(k, "") == "true") {
                            add(k)
                        }
                    }
                }
                Result.success(ids)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchBlockedUsers(myUid: String): Result<List<TellmeUser>> =
        withContext(Dispatchers.IO) {
            try {
                val body = getRawJson("$BASE_URL/users/${encodeSegment(myUid)}/blocked.json")
                if (body == null || body == "null") {
                    return@withContext Result.success(emptyList())
                }
                val blockedObj = JSONObject(body)
                val uids = buildList {
                    val iter = blockedObj.keys()
                    while (iter.hasNext()) {
                        val key = iter.next()
                        if (blockedObj.optBoolean(key, false) && key != myUid) add(key)
                    }
                }
                val profiles = coroutineScope {
                    uids.map { uid -> async { fetchUserProfile(uid).getOrNull() } }.awaitAll()
                }.filterNotNull().sortedBy { it.username.lowercase() }
                Result.success(profiles)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchFriends(
        myUid: String,
        useProfileCache: Boolean = true
    ): Result<List<TellmeUser>> = withContext(Dispatchers.IO) {
        try {
            resolveAuthToken(forceRefresh = false)
            val (blockedBody, friendsBody) = coroutineScope {
                val blockedDeferred = async {
                    runCatching {
                        getRawJson("$BASE_URL/users/${encodeSegment(myUid)}/blocked.json")
                    }.getOrNull()
                }
                val friendsDeferred = async {
                    getRawJson("$BASE_URL/users/${encodeSegment(myUid)}/friends.json")
                }
                blockedDeferred.await() to friendsDeferred.await()
            }

            val blockedSet = if (!blockedBody.isNullOrBlank() && blockedBody != "null") {
                val bObj = JSONObject(blockedBody)
                buildSet {
                    val iter = bObj.keys()
                    while (iter.hasNext()) {
                        val k = iter.next()
                        if (bObj.optBoolean(k, false)) add(k)
                    }
                }
            } else {
                emptySet()
            }

            if (friendsBody == null || friendsBody == "null") {
                return@withContext Result.success(emptyList())
            }
            val friendsObj = JSONObject(friendsBody)
            val friendUids = buildList {
                val iter = friendsObj.keys()
                while (iter.hasNext()) {
                    val key = iter.next()
                    if (friendsObj.optBoolean(key, false) && key != myUid && key !in blockedSet) {
                        add(key)
                    }
                }
            }
            val profiles = coroutineScope {
                friendUids.map { friendUid ->
                    async { fetchUserProfile(friendUid, useCache = useProfileCache).getOrNull() }
                }.awaitAll()
            }.filterNotNull().sortedBy { it.username.lowercase() }

            Result.success(profiles)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // 1-ON-1 PRIVATE CHAT (private_chat/[uidA_uidB]) - AES-256-GCM ENCRYPTED
    // =====================================================================

    suspend fun markPrivateChatDelivered(
        myUid: String,
        friendUid: String,
        upToMillis: Long
    ) = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || friendUid.isBlank() || upToMillis <= 0L) return@withContext
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        runCatching {
            putJson(
                "$BASE_URL/private_chat_meta/${encodeSegment(roomId)}/lastDelivered/${encodeSegment(myUid)}.json",
                upToMillis.toString()
            )
        }
    }

    suspend fun markPrivateChatRead(
        myUid: String,
        friendUid: String,
        upToMillis: Long
    ) = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || friendUid.isBlank() || upToMillis <= 0L) return@withContext
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        runCatching {
            putJson(
                "$BASE_URL/private_chat_meta/${encodeSegment(roomId)}/lastDelivered/${encodeSegment(myUid)}.json",
                upToMillis.toString()
            )
            putJson(
                "$BASE_URL/private_chat_meta/${encodeSegment(roomId)}/lastRead/${encodeSegment(myUid)}.json",
                upToMillis.toString()
            )
        }
    }

    suspend fun setPrivateTypingStatus(
        myUid: String,
        friendUid: String,
        isTyping: Boolean
    ) = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || friendUid.isBlank()) return@withContext
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        runCatching {
            val value = if (isTyping) System.currentTimeMillis().toString() else "0"
            putJson(
                "$BASE_URL/private_chat_meta/${encodeSegment(roomId)}/typing/${encodeSegment(myUid)}.json",
                value
            )
        }
    }

    suspend fun fetchPrivateChatSnapshot(
        myUid: String,
        friendUid: String,
        friendVisibleOnline: Boolean = false
    ): Result<PrivateChatSnapshot> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }

            val metaRaw = runCatching {
                getRawJson("$BASE_URL/private_chat_meta/${encodeSegment(roomId)}.json")
            }.getOrNull()
            val metaObj = if (!metaRaw.isNullOrBlank() && metaRaw != "null") {
                runCatching { JSONObject(metaRaw) }.getOrNull()
            } else {
                null
            }

            val typingTs = metaObj
                ?.optJSONObject("typing")
                ?.optLong(friendUid, 0L) ?: 0L
            val now = System.currentTimeMillis()
            val isFriendTyping = typingTs > 0L && (now - typingTs) in 0L..6_000L

            val body = getRawJson("$BASE_URL/private_chat/${encodeSegment(roomId)}.json")
            if (body == null || body == "null") {
                return@withContext Result.success(
                    PrivateChatSnapshot(messages = emptyList(), isFriendTyping = isFriendTyping)
                )
            }

            val peerLastDeliveredTs = metaObj
                ?.optJSONObject("lastDelivered")
                ?.optLong(friendUid, 0L) ?: 0L
            val peerLastReadTs = metaObj
                ?.optJSONObject("lastRead")
                ?.optLong(friendUid, 0L) ?: 0L
            val deletedForEveryoneObj = metaObj?.optJSONObject("deletedForEveryone")

            val obj = JSONObject(body)
            val sortedKeys = buildList {
                val iter = obj.keys()
                while (iter.hasNext()) add(iter.next())
            }.sorted()

            val messages = sortedKeys.mapNotNull { key ->
                val isTombstoned = deletedForEveryoneObj != null && (
                    deletedForEveryoneObj.optBoolean(key, false) ||
                        deletedForEveryoneObj.optString(key, "") == "true"
                    )
                if (isTombstoned) return@mapNotNull null

                val base = parsePrivateEntry(key, obj.opt(key), roomId) ?: return@mapNotNull null
                val delivery = resolveMessageDeliveryState(
                    isPending = false,
                    messageTs = base.timestampMillis,
                    recipientVisibleOnline = friendVisibleOnline,
                    recipientLastDeliveredTs = peerLastDeliveredTs,
                    recipientLastReadTs = peerLastReadTs
                )
                base.copy(deliveryState = delivery)
            }
            Result.success(
                PrivateChatSnapshot(
                    messages = messages,
                    isFriendTyping = isFriendTyping
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchPrivateMessages(
        myUid: String,
        friendUid: String,
        friendVisibleOnline: Boolean = false
    ): Result<List<PrivateMessage>> {
        return fetchPrivateChatSnapshot(myUid, friendUid, friendVisibleOnline).map { it.messages }
    }

    suspend fun sendPrivateMessage(
        myUid: String,
        myUsername: String,
        friendUid: String,
        text: String,
        attachment: ChatAttachment? = null,
        friendVisibleOnline: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }
            if (isBlockedEitherWay(myUid, friendUid)) {
                return@withContext Result.failure(
                    IllegalStateException("Percakapan diblokir")
                )
            }

            val now = System.currentTimeMillis()
            val cleanText = text.trim()
            val innerPayload = JSONObject().apply {
                put("senderUid", myUid)
                put("senderName", myUsername)
                put(
                    "text",
                    cleanText.ifBlank { attachment?.let { defaultAttachmentSummary(it) }.orEmpty() }
                )
                put("timestamp", now)
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                }
            }.toString()

            val encryptedEnvelope = JSONObject().apply {
                put(
                    "enc",
                    TellmeCrypto.encryptText(innerPayload, TellmeCrypto.privateRoomScope(roomId))
                )
                put("v", 2)
            }.toString()

            val respText = executeAuthedString(
                "$BASE_URL/private_chat/${encodeSegment(roomId)}.json"
            ) { signedUrl ->
                Request.Builder()
                    .url(signedUrl)
                    .post(encryptedEnvelope.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            }.orEmpty()
            val key = runCatching { JSONObject(respText).optString("name", "") }.getOrDefault("")
            if (friendVisibleOnline) {
                runCatching {
                    putJson(
                        "$BASE_URL/private_chat_meta/${encodeSegment(roomId)}/lastDelivered/${encodeSegment(friendUid)}.json",
                        now.toString()
                    )
                }
            }
            Result.success(key)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePrivateMessage(
        myUid: String,
        friendUid: String,
        messageId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (messageId.isBlank() || messageId.startsWith("pending_")) {
                return@withContext Result.success(Unit)
            }
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses ditolak" }
            val deleteOutcome = runCatching {
                deletePath(
                    "$BASE_URL/private_chat/${encodeSegment(roomId)}/${encodeSegment(messageId)}.json"
                )
            }
            val tombstoneOutcome = runCatching {
                putJson(
                    "$BASE_URL/private_chat_meta/${encodeSegment(roomId)}/deletedForEveryone/${encodeSegment(messageId)}.json",
                    "true"
                )
            }
            runCatching { hideMessageForUser(myUid, messageId) }
            if (deleteOutcome.isFailure && tombstoneOutcome.isFailure) {
                throw deleteOutcome.exceptionOrNull()
                    ?: tombstoneOutcome.exceptionOrNull()
                    ?: IOException("Gagal menghapus pesan")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // FCM TOKEN SYNC & REAL-TIME FIREBASE SDK OBSERVERS
    // =====================================================================

    suspend fun refreshAndSyncFcmToken(uid: String): String? = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext null
        val fcmToken = runCatching {
            FirebaseMessaging.getInstance().token.awaitResult()
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext null
        runCatching {
            putJson(
                "$BASE_URL/users/${encodeSegment(uid)}/fcmToken.json",
                JSONObject.quote(fcmToken),
                forceFreshAuth = false
            )
        }
        fcmToken
    }

    suspend fun syncProvidedFcmToken(uid: String, fcmToken: String) = withContext(Dispatchers.IO) {
        if (uid.isBlank() || fcmToken.isBlank()) return@withContext
        runCatching {
            putJson(
                "$BASE_URL/users/${encodeSegment(uid)}/fcmToken.json",
                JSONObject.quote(fcmToken),
                forceFreshAuth = false
            )
        }
    }

    suspend fun fetchUserFcmToken(uid: String): String? = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext null
        runCatching {
            parseStringValue(
                getRawJson("$BASE_URL/users/${encodeSegment(uid)}/fcmToken.json")
            )
        }.getOrNull()
    }

    fun observeIncomingCall(myUid: String): Flow<VoipCallSession?> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }

        val incomingRef = db.getReference("users/$myUid/incoming_call")
        val callsQuery = db.getReference("voip_calls").orderByChild("calleeUid").equalTo(myUid)

        fun handleSessionSnapshot(snapshot: DataSnapshot) {
            val session = parseCallSnapshot(snapshot)
            if (session != null &&
                session.calleeUid == myUid &&
                session.status == VoipCallStatus.RINGING &&
                System.currentTimeMillis() - session.createdAt <= 90_000L
            ) {
                trySend(session)
            }
        }

        val incomingListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val callId = snapshot.getValue(String::class.java)?.trim().orEmpty()
                if (callId.isBlank()) {
                    trySend(null)
                    return
                }
                db.getReference("voip_calls").child(callId).get()
                    .addOnSuccessListener { callSnap ->
                        val session = parseCallSnapshot(callSnap)
                        if (session != null &&
                            session.status == VoipCallStatus.RINGING &&
                            System.currentTimeMillis() - session.createdAt <= 90_000L
                        ) {
                            trySend(session)
                        } else if (session == null ||
                            session.status == VoipCallStatus.ENDED ||
                            session.status == VoipCallStatus.DECLINED
                        ) {
                            trySend(null)
                        }
                    }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }

        val callsChildListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                handleSessionSnapshot(snapshot)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                handleSessionSnapshot(snapshot)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }

        incomingRef.addValueEventListener(incomingListener)
        callsQuery.addChildEventListener(callsChildListener)

        awaitClose {
            runCatching { incomingRef.removeEventListener(incomingListener) }
            runCatching { callsQuery.removeEventListener(callsChildListener) }
        }
    }

    fun observeCallSession(callId: String): Flow<VoipCallSession?> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || callId.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("voip_calls/$callId")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                } else {
                    trySend(parseCallSnapshot(snapshot))
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeIncomingFriendRequestsSignal(myUid: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users/$myUid/friend_requests_in")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(System.currentTimeMillis())
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeFriendsSignal(myUid: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users/$myUid/friends")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(System.currentTimeMillis())
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observePublicChatSignal(): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null) {
            close()
            return@callbackFlow
        }
        val query = db.getReference("chat-umum").limitToLast(1)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                trySend(System.currentTimeMillis())
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                trySend(System.currentTimeMillis())
            }

            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        query.addChildEventListener(listener)
        awaitClose { runCatching { query.removeEventListener(listener) } }
    }

    fun observePrivateRoomSignal(roomId: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || roomId.isBlank()) {
            close()
            return@callbackFlow
        }
        val query = db.getReference("private_chat/$roomId").limitToLast(1)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                trySend(System.currentTimeMillis())
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                trySend(System.currentTimeMillis())
            }

            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        query.addChildEventListener(listener)
        awaitClose { runCatching { query.removeEventListener(listener) } }
    }

    private fun parseCallSnapshot(snapshot: DataSnapshot): VoipCallSession? {
        if (!snapshot.exists()) return null
        val callId = snapshot.child("callId").getValue(String::class.java)
            ?.takeIf { it.isNotBlank() } ?: snapshot.key.orEmpty()
        val callerUid = snapshot.child("callerUid").getValue(String::class.java).orEmpty()
        val calleeUid = snapshot.child("calleeUid").getValue(String::class.java).orEmpty()
        if (callerUid.isBlank() || calleeUid.isBlank()) return null

        val typeRaw = snapshot.child("callType").getValue(String::class.java)
            ?.takeIf { it.isNotBlank() }
            ?: snapshot.child("type").getValue(String::class.java)
            ?: "AUDIO"
        val statusRaw = snapshot.child("status").getValue(String::class.java).orEmpty()
        val createdAtVal = snapshot.child("createdAt").getValue(Long::class.java)
            ?: snapshot.child("createdAt").getValue(Double::class.java)?.toLong()
            ?: 0L

        return VoipCallSession(
            callId = callId,
            roomId = snapshot.child("roomId").getValue(String::class.java).orEmpty()
                .ifBlank { PinGenerator.buildPrivateRoomId(callerUid, calleeUid) },
            callerUid = callerUid,
            callerName = snapshot.child("callerName").getValue(String::class.java)
                ?.takeIf { it.isNotBlank() } ?: "Teman",
            callerFoto = snapshot.child("callerFoto").getValue(String::class.java).orEmpty(),
            calleeUid = calleeUid,
            calleeName = snapshot.child("calleeName").getValue(String::class.java)
                ?.takeIf { it.isNotBlank() } ?: "Teman",
            calleeFoto = snapshot.child("calleeFoto").getValue(String::class.java).orEmpty(),
            callType = VoipCallType.fromWire(typeRaw),
            status = VoipCallStatus.fromWire(statusRaw),
            createdAt = createdAtVal
        )
    }

    // =====================================================================
    // VOIP SIGNALING & ENCRYPTED AUDIO/VIDEO FRAME RELAY (100% FIREBASE SDK)
    // =====================================================================

    private suspend fun isUserBlockedSdk(db: FirebaseDatabase, ownerUid: String, otherUid: String): Boolean {
        val snap = runCatching {
            db.getReference("users").child(ownerUid).child("blocked").child(otherUid).get().awaitResult()
        }.getOrNull() ?: return false
        return snap.getValue(Boolean::class.java) == true
    }

    suspend fun initiateVoipCall(
        caller: TellmeUser,
        callee: TellmeUser,
        callType: VoipCallType = VoipCallType.AUDIO
    ): Result<VoipCallSession> = withContext(Dispatchers.IO) {
        try {
            val firebaseUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                ?: return@withContext Result.failure(
                    IllegalStateException("Sesi login tidak aktif. Silakan login ulang.")
                )
            runCatching { firebaseUser.getIdToken(false).awaitResult() }

            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap."))

            if (isUserBlockedSdk(db, caller.uid, callee.uid) || isUserBlockedSdk(db, callee.uid, caller.uid)) {
                return@withContext Result.failure(
                    IllegalStateException("Tidak dapat melakukan panggilan karena pengguna diblokir")
                )
            }

            val roomId = PinGenerator.buildPrivateRoomId(caller.uid, callee.uid)
            val callId = "call_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            val createdAt = System.currentTimeMillis()

            val callerFcm = runCatching {
                FirebaseMessaging.getInstance().token.awaitResult()
            }.getOrNull()?.takeIf { it.isNotBlank() }.orEmpty()
            if (callerFcm.isNotBlank()) {
                runCatching {
                    db.getReference("users").child(caller.uid).child("fcmToken").setValue(callerFcm)
                }
            }
            val calleeFcm = runCatching {
                db.getReference("users").child(callee.uid).child("fcmToken").get().awaitResult()
                    .getValue(String::class.java)
            }.getOrNull().orEmpty()

            val session = VoipCallSession(
                callId = callId,
                roomId = roomId,
                callerUid = caller.uid,
                callerName = caller.username.ifBlank { caller.nama },
                callerFoto = caller.foto,
                calleeUid = callee.uid,
                calleeName = callee.username.ifBlank { callee.nama },
                calleeFoto = callee.foto,
                callType = callType,
                status = VoipCallStatus.RINGING,
                createdAt = createdAt
            )

            val payload = hashMapOf<String, Any>(
                "callId" to session.callId,
                "roomId" to session.roomId,
                "callerUid" to session.callerUid,
                "callerName" to session.callerName,
                "callerFoto" to session.callerFoto,
                "calleeUid" to session.calleeUid,
                "calleeName" to session.calleeName,
                "calleeFoto" to session.calleeFoto,
                "type" to session.callType.name,
                "callType" to session.callType.name,
                "status" to session.status.name,
                "createdAt" to session.createdAt
            )
            if (callerFcm.isNotBlank()) payload["callerFcmToken"] = callerFcm
            if (calleeFcm.isNotBlank()) payload["calleeFcmToken"] = calleeFcm

            db.getReference("voip_calls").child(callId).setValue(payload).awaitResult()
            db.getReference("users").child(callee.uid).child("incoming_call").setValue(callId).awaitResult()
            Result.success(session)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchIncomingCall(myUid: String): Result<VoipCallSession?> =
        withContext(Dispatchers.IO) {
            try {
                if (runCatching { Firebase.auth.currentUser }.getOrNull() == null) {
                    return@withContext Result.success(null)
                }
                val db = databaseOrNull() ?: return@withContext Result.success(null)
                val incomingSnap = db.getReference("users").child(myUid).child("incoming_call").get().awaitResult()
                val callId = incomingSnap.getValue(String::class.java)?.trim().orEmpty()
                if (callId.isBlank()) return@withContext Result.success(null)

                val session = fetchCallSession(callId).getOrNull()
                if (session == null ||
                    session.status == VoipCallStatus.ENDED ||
                    session.status == VoipCallStatus.DECLINED ||
                    (System.currentTimeMillis() - session.createdAt > 90_000L && session.status == VoipCallStatus.RINGING)
                ) {
                    runCatching {
                        db.getReference("users").child(myUid).child("incoming_call").removeValue()
                    }
                    return@withContext Result.success(null)
                }
                Result.success(session)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchCallSession(callId: String): Result<VoipCallSession?> =
        withContext(Dispatchers.IO) {
            try {
                if (callId.isBlank() || runCatching { Firebase.auth.currentUser }.getOrNull() == null) {
                    return@withContext Result.success(null)
                }
                val db = databaseOrNull() ?: return@withContext Result.success(null)
                val snapshot = db.getReference("voip_calls").child(callId).get().awaitResult()
                Result.success(parseCallSnapshot(snapshot))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun updateCallStatus(
        session: VoipCallSession,
        newStatus: VoipCallStatus
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (runCatching { Firebase.auth.currentUser }.getOrNull() == null) {
                return@withContext Result.failure(IllegalStateException("Sesi login tidak aktif"))
            }
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))

            db.getReference("voip_calls")
                .child(session.callId)
                .updateChildren(mapOf("status" to newStatus.name))
                .awaitResult()

            if (newStatus == VoipCallStatus.ENDED || newStatus == VoipCallStatus.DECLINED) {
                runCatching {
                    db.getReference("users").child(session.calleeUid).child("incoming_call").removeValue()
                }
                runCatching {
                    db.getReference("voip_audio").child(session.callId).removeValue()
                }
                runCatching {
                    db.getReference("voip_video").child(session.callId).removeValue()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun pushVoipAudioFrame(callId: String, senderUid: String, seq: Long, encryptedPayload: String) {
        runCatching {
            if (Firebase.auth.currentUser == null) return
            val db = databaseOrNull() ?: return
            db.getReference("voip_audio")
                .child(callId)
                .child(senderUid)
                .setValue(mapOf("seq" to seq, "data" to encryptedPayload))
        }
    }

    fun fetchVoipAudioFrame(callId: String, peerUid: String): Pair<Long, String>? {
        return runCatching {
            if (Firebase.auth.currentUser == null) return null
            val db = databaseOrNull() ?: return null
            val snap = Tasks.await(
                db.getReference("voip_audio").child(callId).child(peerUid).get(),
                3,
                TimeUnit.SECONDS
            )
            if (!snap.exists()) return null
            val seq = snap.child("seq").getValue(Long::class.java)
                ?: snap.child("seq").getValue(Double::class.java)?.toLong()
                ?: 0L
            val data = snap.child("data").getValue(String::class.java).orEmpty()
            if (seq > 0L && data.isNotBlank()) seq to data else null
        }.getOrNull()
    }

    fun pushVoipVideoFrame(callId: String, senderUid: String, seq: Long, encryptedPayload: String) {
        runCatching {
            if (Firebase.auth.currentUser == null) return
            val db = databaseOrNull() ?: return
            db.getReference("voip_video")
                .child(callId)
                .child(senderUid)
                .setValue(mapOf("seq" to seq, "data" to encryptedPayload))
        }
    }

    fun fetchVoipVideoFrame(callId: String, peerUid: String): Pair<Long, String>? {
        return runCatching {
            if (Firebase.auth.currentUser == null) return null
            val db = databaseOrNull() ?: return null
            val snap = Tasks.await(
                db.getReference("voip_video").child(callId).child(peerUid).get(),
                3,
                TimeUnit.SECONDS
            )
            if (!snap.exists()) return null
            val seq = snap.child("seq").getValue(Long::class.java)
                ?: snap.child("seq").getValue(Double::class.java)?.toLong()
                ?: 0L
            val data = snap.child("data").getValue(String::class.java).orEmpty()
            if (seq > 0L && data.isNotBlank()) seq to data else null
        }.getOrNull()
    }

    // =====================================================================
    // CALL LOGS (INCOMING, OUTGOING, MISSED & VIDEO CALLS) - ENCRYPTED
    // =====================================================================

    suspend fun saveCallLog(myUid: String, entry: CallLogEntry): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank() || entry.id.isBlank()) return@withContext Result.success(Unit)
                val plainJson = JSONObject().apply {
                    put("id", entry.id)
                    put("peerUid", entry.peerUid)
                    put("peerName", entry.peerName)
                    put("peerFoto", entry.peerFoto)
                    put("callType", entry.callType.name)
                    put("direction", entry.direction.name)
                    put("timestampMillis", entry.timestampMillis)
                    put("durationSec", entry.durationSec)
                }.toString()
                val envelope = JSONObject().apply {
                    put("enc", TellmeCrypto.encryptText(plainJson, TellmeCrypto.userProfileScope(myUid)))
                    put("ts", entry.timestampMillis)
                }.toString()
                putJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/call_logs/${encodeSegment(entry.id)}.json",
                    envelope
                )
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchCallLogs(myUid: String): Result<List<CallLogEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val raw = getRawJson("$BASE_URL/users/${encodeSegment(myUid)}/call_logs.json")
                if (raw.isNullOrBlank() || raw == "null") {
                    return@withContext Result.success(emptyList())
                }
                val root = JSONObject(raw)
                val entries = buildList {
                    val iter = root.keys()
                    while (iter.hasNext()) {
                        val key = iter.next()
                        val node = root.optJSONObject(key) ?: continue
                        val parsed = parseCallLogEntry(key, node, myUid)
                        if (parsed != null) add(parsed)
                    }
                }.sortedByDescending { it.timestampMillis }
                Result.success(entries)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteCallLog(myUid: String, logId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank() || logId.isBlank()) return@withContext Result.success(Unit)
                deletePath(
                    "$BASE_URL/users/${encodeSegment(myUid)}/call_logs/${encodeSegment(logId)}.json"
                )
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    internal fun parseCallLogEntry(key: String, node: JSONObject, myUid: String): CallLogEntry? {
        val enc = node.optString("enc", "")
        val obj = if (TellmeCrypto.isEncrypted(enc)) {
            val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(myUid))
            runCatching { JSONObject(dec) }.getOrNull() ?: return null
        } else {
            node
        }
        val peerName = obj.optString("peerName", "").ifBlank { "Teman" }
        val ts = obj.optLong("timestampMillis", node.optLong("ts", 0L))
        return CallLogEntry(
            id = obj.optString("id", key).ifBlank { key },
            peerUid = obj.optString("peerUid", ""),
            peerName = peerName,
            peerFoto = obj.optString("peerFoto", ""),
            callType = VoipCallType.fromWire(obj.optString("callType", "AUDIO")),
            direction = CallLogDirection.fromWire(obj.optString("direction", "OUTGOING")),
            timestampMillis = ts,
            durationSec = obj.optInt("durationSec", 0)
        )
    }

    private fun isParticipant(myUid: String, roomId: String): Boolean {
        if (myUid.isBlank()) return false
        return roomId.startsWith("${myUid}_") || roomId.endsWith("_${myUid}")
    }

    // =====================================================================
    // PARSING & HELPERS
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

    private fun parsePrivateEntry(
        key: String,
        rawValue: Any?,
        roomId: String
    ): PrivateMessage? {
        if (rawValue == null || rawValue == JSONObject.NULL) return null
        val pushTs = FirebasePushIdDecoder.decodeTimestamp(key)
        val obj = when (rawValue) {
            is JSONObject -> {
                val enc = rawValue.optString("enc", "")
                if (TellmeCrypto.isEncrypted(enc)) {
                    val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.privateRoomScope(roomId))
                    runCatching { JSONObject(dec) }.getOrNull() ?: return null
                } else {
                    rawValue
                }
            }

            is String -> {
                val decrypted = if (TellmeCrypto.isEncrypted(rawValue)) {
                    TellmeCrypto.decryptText(rawValue, TellmeCrypto.privateRoomScope(roomId))
                } else {
                    rawValue
                }
                val (sender, content) = splitSenderAndMessage(decrypted)
                if (content.isBlank()) return null
                val ts = pushTs ?: 0L
                val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
                return PrivateMessage(
                    id = key,
                    senderUid = "",
                    senderName = sender,
                    text = content,
                    timestampMillis = ts,
                    formattedTime = timeLabel
                )
            }

            else -> return null
        }

        val attachment = extractAttachment(obj)
        val text = obj.optString("text")
            .ifBlank { obj.optString("pesan") }
            .ifBlank { obj.optString("message") }
        if (text.isBlank() && attachment == null) return null
        val senderUid = obj.optString("senderUid", "")
        val senderName = obj.optString("senderName")
            .ifBlank { obj.optString("sender") }
            .ifBlank { "Teman" }
        val ts = obj.optLong("timestamp", 0L).takeIf { it > 0L } ?: (pushTs ?: 0L)
        val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
        return PrivateMessage(
            id = key,
            senderUid = senderUid,
            senderName = senderName,
            text = text,
            timestampMillis = ts,
            formattedTime = timeLabel,
            attachment = attachment
        )
    }

    internal fun parseEntry(key: String, rawValue: Any?): ChatMessage? {
        if (rawValue == null || rawValue == JSONObject.NULL) return null
        val pushTimestamp = FirebasePushIdDecoder.decodeTimestamp(key)

        return when (rawValue) {
            is String -> {
                val textPayload = if (TellmeCrypto.isEncrypted(rawValue)) {
                    TellmeCrypto.decryptText(rawValue, TellmeCrypto.publicChatScope())
                } else {
                    rawValue
                }
                val (sender, content) = splitSenderAndMessage(textPayload)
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
                val enc = rawValue.optString("enc", "")
                val targetObj = if (TellmeCrypto.isEncrypted(enc)) {
                    val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.publicChatScope())
                    runCatching { JSONObject(dec) }.getOrNull() ?: return null
                } else {
                    rawValue
                }

                val attachment = extractAttachment(targetObj)
                val rawText = targetObj.optString("pesan")
                    .ifBlank { targetObj.optString("message") }
                    .ifBlank { targetObj.optString("text") }
                    .ifBlank { targetObj.optString("isi") }

                val explicitSender = targetObj.optString("nama")
                    .ifBlank { targetObj.optString("sender") }
                    .ifBlank { targetObj.optString("user") }
                    .ifBlank { targetObj.optString("name") }

                val (sender, content) = if (explicitSender.isNotBlank() && !rawText.contains(" : ")) {
                    explicitSender.trim() to rawText.trim()
                } else {
                    splitSenderAndMessage(rawText)
                }

                if (content.isBlank() && attachment == null) return null

                val objectTs = targetObj.optLong("timestamp", 0L)
                val ts = if (objectTs > 0L) objectTs else (pushTimestamp ?: 0L)
                val explicitTime = targetObj.optString("waktu")
                    .ifBlank { targetObj.optString("time") }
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

    // =====================================================================
    // ENCRYPTED CLOUD BACKUP & RESTORE PAYLOAD (FOR GOOGLE DRIVE)
    // =====================================================================

    suspend fun exportCloudBackupPayload(myUid: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                require(myUid.isNotBlank()) { "User belum login" }
                val userRaw = getRawJson("$BASE_URL/users/${encodeSegment(myUid)}.json")
                val userObj = if (!userRaw.isNullOrBlank() && userRaw != "null") {
                    runCatching { JSONObject(userRaw) }.getOrNull() ?: JSONObject()
                } else {
                    JSONObject()
                }

                val publicRaw = getRawJson(CHAT_ENDPOINT)
                val publicObj = if (!publicRaw.isNullOrBlank() && publicRaw != "null") {
                    runCatching { JSONObject(publicRaw) }.getOrNull() ?: JSONObject()
                } else {
                    JSONObject()
                }

                val privateChatsObj = JSONObject()
                val roomKeysRaw = getRawJson("$BASE_URL/private_chat.json?shallow=true")
                if (!roomKeysRaw.isNullOrBlank() && roomKeysRaw != "null") {
                    val keysObj = runCatching { JSONObject(roomKeysRaw) }.getOrNull()
                    if (keysObj != null) {
                        val iter = keysObj.keys()
                        while (iter.hasNext()) {
                            val roomId = iter.next()
                            if (isParticipant(myUid, roomId)) {
                                val roomRaw = getRawJson("$BASE_URL/private_chat/${encodeSegment(roomId)}.json")
                                if (!roomRaw.isNullOrBlank() && roomRaw != "null") {
                                    runCatching { JSONObject(roomRaw) }.getOrNull()?.let { roomJson ->
                                        privateChatsObj.put(roomId, roomJson)
                                    }
                                }
                            }
                        }
                    }
                }

                val plainBackup = JSONObject().apply {
                    put("uid", myUid)
                    put("exportedAt", System.currentTimeMillis())
                    put("friends", userObj.optJSONObject("friends") ?: JSONObject())
                    put("blocked", userObj.optJSONObject("blocked") ?: JSONObject())
                    put("deleted_msgs", userObj.optJSONObject("deleted_msgs") ?: JSONObject())
                    put("call_logs", userObj.optJSONObject("call_logs") ?: JSONObject())
                    put("publicChat", publicObj)
                    put("privateChats", privateChatsObj)
                }.toString()

                val encryptedEnvelope = JSONObject().apply {
                    put("v", 1)
                    put("app", "tellme")
                    put("uid", myUid)
                    put("exportedAt", System.currentTimeMillis())
                    put("enc", TellmeCrypto.encryptText(plainBackup, TellmeCrypto.backupScope(myUid)))
                }.toString()

                Result.success(encryptedEnvelope)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun restoreCloudBackupPayload(
        myUid: String,
        rawEnvelopeJson: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(myUid.isNotBlank()) { "User belum login" }
            val envelope = JSONObject(rawEnvelopeJson)
            val enc = envelope.optString("enc", "")
            if (!TellmeCrypto.isEncrypted(enc)) {
                return@withContext Result.failure(
                    IllegalStateException("Format file backup Google Drive tidak valid")
                )
            }
            val plain = TellmeCrypto.decryptText(enc, TellmeCrypto.backupScope(myUid))
            if (plain.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Backup tidak dapat didekripsi oleh akun Tellme ini")
                )
            }
            val backup = JSONObject(plain)
            val backupUid = backup.optString("uid", "")
            if (backupUid != myUid) {
                return@withContext Result.failure(
                    IllegalStateException("Backup ini milik akun Tellme yang berbeda")
                )
            }

            var restoredPublic = 0
            var restoredPrivateRooms = 0

            val friendsObj = backup.optJSONObject("friends")
            if (friendsObj != null && friendsObj.length() > 0) {
                patchJson("$BASE_URL/users/${encodeSegment(myUid)}/friends.json", friendsObj.toString())
            }
            val blockedObj = backup.optJSONObject("blocked")
            if (blockedObj != null && blockedObj.length() > 0) {
                patchJson("$BASE_URL/users/${encodeSegment(myUid)}/blocked.json", blockedObj.toString())
            }
            val deletedObj = backup.optJSONObject("deleted_msgs")
            val deletedIdSet = mutableSetOf<String>()
            if (deletedObj != null && deletedObj.length() > 0) {
                val delIter = deletedObj.keys()
                while (delIter.hasNext()) {
                    val k = delIter.next()
                    if (deletedObj.optBoolean(k, false) || deletedObj.optString(k, "") == "true") {
                        deletedIdSet.add(k)
                    }
                }
                patchJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/deleted_msgs.json",
                    deletedObj.toString()
                )
            }
            // Merge current server deleted_msgs so previously deleted messages never resurrect
            runCatching { fetchHiddenMessageIds(myUid).getOrNull() }.getOrNull()?.let {
                deletedIdSet.addAll(it)
            }
            val callLogsObj = backup.optJSONObject("call_logs")
            if (callLogsObj != null && callLogsObj.length() > 0) {
                patchJson(
                    "$BASE_URL/users/${encodeSegment(myUid)}/call_logs.json",
                    callLogsObj.toString()
                )
            }

            val publicObj = backup.optJSONObject("publicChat")
            if (publicObj != null && publicObj.length() > 0) {
                val filteredPublic = JSONObject()
                val pubIter = publicObj.keys()
                while (pubIter.hasNext()) {
                    val k = pubIter.next()
                    if (k !in deletedIdSet) {
                        filteredPublic.put(k, publicObj.opt(k))
                    }
                }
                if (filteredPublic.length() > 0) {
                    patchJson(CHAT_ENDPOINT, filteredPublic.toString())
                    restoredPublic = filteredPublic.length()
                }
            }

            val privateChats = backup.optJSONObject("privateChats")
            if (privateChats != null) {
                val iter = privateChats.keys()
                while (iter.hasNext()) {
                    val roomId = iter.next()
                    if (isParticipant(myUid, roomId)) {
                        val roomData = privateChats.optJSONObject(roomId)
                        if (roomData != null && roomData.length() > 0) {
                            val filteredRoom = JSONObject()
                            val msgIter = roomData.keys()
                            while (msgIter.hasNext()) {
                                val mk = msgIter.next()
                                if (mk !in deletedIdSet) {
                                    filteredRoom.put(mk, roomData.opt(mk))
                                }
                            }
                            if (filteredRoom.length() > 0) {
                                patchJson(
                                    "$BASE_URL/private_chat/${encodeSegment(roomId)}.json",
                                    filteredRoom.toString()
                                )
                                restoredPrivateRooms++
                            }
                        }
                    }
                }
            }

            Result.success(
                "Restore berhasil ($restoredPublic data & $restoredPrivateRooms ruang chat pribadi)"
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // GROUPS (INVITE FROM FRIENDLIST, ACCEPTANCE GATE, ENCRYPTED GROUP CHAT)
    // =====================================================================

    fun observeUserGroupsSignal(myUid: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users/$myUid/groups")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(System.currentTimeMillis())
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeGroupInvitesSignal(myUid: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users/$myUid/group_invites")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(System.currentTimeMillis())
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun observeGroupChatSignal(groupId: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || groupId.isBlank()) {
            close()
            return@callbackFlow
        }
        val query = db.getReference("group_chat/$groupId").limitToLast(1)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                trySend(System.currentTimeMillis())
            }
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                trySend(System.currentTimeMillis())
            }
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        query.addChildEventListener(listener)
        awaitClose { runCatching { query.removeEventListener(listener) } }
    }

    suspend fun createGroup(
        creator: TellmeUser,
        groupName: String,
        invitedFriendUids: List<String>
    ): Result<TellmeGroup> = withContext(Dispatchers.IO) {
        try {
            val cleanName = groupName.trim()
            require(cleanName.isNotEmpty()) { "Nama grup wajib diisi" }
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))

            val groupId = "grp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            val createdAt = System.currentTimeMillis()
            val creatorName = creator.username.ifBlank { creator.nama }

            val infoMap = hashMapOf<String, Any>(
                "groupId" to groupId,
                "name" to cleanName,
                "creatorUid" to creator.uid,
                "creatorName" to creatorName,
                "createdAt" to createdAt
            )
            db.getReference("groups/$groupId/info").setValue(infoMap).awaitResult()
            db.getReference("groups/$groupId/members/${creator.uid}").setValue(true).awaitResult()
            db.getReference("users/${creator.uid}/groups/$groupId").setValue(true).awaitResult()

            val distinctInvites = invitedFriendUids.distinct().filter { it.isNotBlank() && it != creator.uid }
            distinctInvites.forEach { targetUid ->
                val invitePlain = JSONObject().apply {
                    put("groupId", groupId)
                    put("groupName", cleanName)
                    put("inviterUid", creator.uid)
                    put("inviterName", creatorName)
                    put("createdAt", createdAt)
                    put("memberCount", 1)
                }.toString()
                val enc = TellmeCrypto.encryptText(invitePlain, TellmeCrypto.userProfileScope(targetUid))
                db.getReference("groups/$groupId/pending_invites/$targetUid").setValue(true).awaitResult()
                db.getReference("users/$targetUid/group_invites/$groupId")
                    .setValue(mapOf("enc" to enc))
                    .awaitResult()
            }

            Result.success(
                TellmeGroup(
                    groupId = groupId,
                    name = cleanName,
                    creatorUid = creator.uid,
                    creatorName = creatorName,
                    createdAt = createdAt,
                    memberUids = listOf(creator.uid),
                    pendingInviteUids = distinctInvites,
                    memberProfiles = listOf(creator)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inviteFriendsToGroup(
        inviter: TellmeUser,
        group: TellmeGroup,
        friendUids: List<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val inviterName = inviter.username.ifBlank { inviter.nama }
            val candidates = friendUids.distinct().filter {
                it.isNotBlank() && it !in group.memberUids && it !in group.pendingInviteUids
            }
            val now = System.currentTimeMillis()
            candidates.forEach { targetUid ->
                val invitePlain = JSONObject().apply {
                    put("groupId", group.groupId)
                    put("groupName", group.name)
                    put("inviterUid", inviter.uid)
                    put("inviterName", inviterName)
                    put("createdAt", now)
                    put("memberCount", group.memberUids.size.coerceAtLeast(1))
                }.toString()
                val enc = TellmeCrypto.encryptText(invitePlain, TellmeCrypto.userProfileScope(targetUid))
                db.getReference("groups/${group.groupId}/pending_invites/$targetUid").setValue(true).awaitResult()
                db.getReference("users/$targetUid/group_invites/${group.groupId}")
                    .setValue(mapOf("enc" to enc))
                    .awaitResult()
            }
            Result.success(candidates.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchIncomingGroupInvites(myUid: String): Result<List<GroupInvite>> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank()) return@withContext Result.success(emptyList())
                val db = databaseOrNull() ?: return@withContext Result.success(emptyList())
                val snap = db.getReference("users/$myUid/group_invites").get().awaitResult()
                if (!snap.exists()) return@withContext Result.success(emptyList())
                val invites = snap.children.mapNotNull { child ->
                    val groupId = child.key.orEmpty()
                    if (groupId.isBlank()) return@mapNotNull null
                    val enc = child.child("enc").getValue(String::class.java).orEmpty()
                    val obj = if (TellmeCrypto.isEncrypted(enc)) {
                        val plain = TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(myUid))
                        runCatching { JSONObject(plain) }.getOrNull()
                    } else {
                        null
                    }
                    if (obj != null) {
                        GroupInvite(
                            groupId = obj.optString("groupId", groupId),
                            groupName = obj.optString("groupName", "Grup Tellme"),
                            inviterUid = obj.optString("inviterUid", ""),
                            inviterName = obj.optString("inviterName", "Teman"),
                            createdAt = obj.optLong("createdAt", 0L),
                            memberCount = obj.optInt("memberCount", 1)
                        )
                    } else {
                        null
                    }
                }.sortedByDescending { it.createdAt }
                Result.success(invites)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun acceptGroupInvite(myUid: String, groupId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val db = databaseOrNull()
                    ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
                db.getReference("groups/$groupId/members/$myUid").setValue(true).awaitResult()
                db.getReference("users/$myUid/groups/$groupId").setValue(true).awaitResult()
                runCatching {
                    db.getReference("groups/$groupId/pending_invites/$myUid").removeValue().awaitResult()
                }
                runCatching {
                    db.getReference("users/$myUid/group_invites/$groupId").removeValue().awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun declineGroupInvite(myUid: String, groupId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val db = databaseOrNull() ?: return@withContext Result.success(Unit)
                runCatching {
                    db.getReference("groups/$groupId/pending_invites/$myUid").removeValue().awaitResult()
                }
                runCatching {
                    db.getReference("users/$myUid/group_invites/$groupId").removeValue().awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchUserGroups(myUid: String): Result<List<TellmeGroup>> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank()) return@withContext Result.success(emptyList())
                val db = databaseOrNull() ?: return@withContext Result.success(emptyList())
                val userGroupsSnap = db.getReference("users/$myUid/groups").get().awaitResult()
                if (!userGroupsSnap.exists()) return@withContext Result.success(emptyList())

                val groupIds = userGroupsSnap.children.mapNotNull { child ->
                    val gid = child.key.orEmpty()
                    val isMember = child.getValue(Boolean::class.java) == true
                    if (gid.isNotBlank() && isMember) gid else null
                }
                if (groupIds.isEmpty()) return@withContext Result.success(emptyList())

                val groups = coroutineScope {
                    groupIds.map { gid ->
                        async {
                            runCatching {
                                val gSnap = db.getReference("groups/$gid").get().awaitResult()
                                val membersNode = gSnap.child("members")
                                // Strict check: user can only load group if officially in members map
                                val officiallyMember = membersNode.child(myUid).getValue(Boolean::class.java) == true
                                if (!officiallyMember) return@runCatching null

                                val info = gSnap.child("info")
                                val name = info.child("name").getValue(String::class.java).orEmpty()
                                if (name.isBlank()) return@runCatching null

                                val memberUids = membersNode.children.mapNotNull { m ->
                                    val uid = m.key.orEmpty()
                                    if (uid.isNotBlank() && m.getValue(Boolean::class.java) == true) uid else null
                                }
                                val pendingUids = gSnap.child("pending_invites").children.mapNotNull { p ->
                                    val uid = p.key.orEmpty()
                                    if (uid.isNotBlank() && p.getValue(Boolean::class.java) == true) uid else null
                                }
                                val memberProfiles = memberUids.map { uid ->
                                    async { fetchUserProfile(uid, useCache = true).getOrNull() }
                                }.awaitAll().filterNotNull()

                                TellmeGroup(
                                    groupId = gid,
                                    name = name,
                                    creatorUid = info.child("creatorUid").getValue(String::class.java).orEmpty(),
                                    creatorName = info.child("creatorName").getValue(String::class.java).orEmpty(),
                                    createdAt = info.child("createdAt").getValue(Long::class.java)
                                        ?: info.child("createdAt").getValue(Double::class.java)?.toLong()
                                        ?: 0L,
                                    memberUids = memberUids,
                                    pendingInviteUids = pendingUids,
                                    memberProfiles = memberProfiles
                                )
                            }.getOrNull()
                        }
                    }.awaitAll()
                }.filterNotNull().sortedByDescending { it.createdAt }

                Result.success(groups)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun leaveGroup(myUid: String, groupId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val db = databaseOrNull()
                    ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
                db.getReference("groups/$groupId/members/$myUid").removeValue().awaitResult()
                db.getReference("users/$myUid/groups/$groupId").removeValue().awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchGroupMessages(
        myUid: String,
        groupId: String
    ): Result<List<PrivateMessage>> = withContext(Dispatchers.IO) {
        try {
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val memberSnap = db.getReference("groups/$groupId/members/$myUid").get().awaitResult()
            if (memberSnap.getValue(Boolean::class.java) != true) {
                return@withContext Result.failure(
                    IllegalStateException("Anda belum bergabung atau belum menerima undangan grup ini")
                )
            }

            val deletedSnap = runCatching {
                db.getReference("group_chat_meta/$groupId/deletedForEveryone").get().awaitResult()
            }.getOrNull()
            val deletedIds = buildSet {
                deletedSnap?.children?.forEach { c ->
                    if (c.getValue(Boolean::class.java) == true) {
                        c.key?.let(::add)
                    }
                }
            }

            val msgsSnap = db.getReference("group_chat/$groupId").get().awaitResult()
            if (!msgsSnap.exists()) return@withContext Result.success(emptyList())

            val scope = TellmeCrypto.groupScope(groupId)
            val parsed = msgsSnap.children.mapNotNull { child ->
                val key = child.key.orEmpty()
                if (key.isBlank() || key in deletedIds) return@mapNotNull null
                val enc = child.child("enc").getValue(String::class.java).orEmpty()
                if (!TellmeCrypto.isEncrypted(enc)) return@mapNotNull null
                val plain = TellmeCrypto.decryptText(enc, scope)
                val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return@mapNotNull null
                val attachment = extractAttachment(obj)
                val text = obj.optString("text").ifBlank { obj.optString("pesan") }
                if (text.isBlank() && attachment == null) return@mapNotNull null
                val ts = obj.optLong("timestamp", 0L).takeIf { it > 0L }
                    ?: (FirebasePushIdDecoder.decodeTimestamp(key) ?: 0L)
                val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
                PrivateMessage(
                    id = key,
                    senderUid = obj.optString("senderUid", ""),
                    senderName = obj.optString("senderName", "Anggota").ifBlank { "Anggota" },
                    text = text,
                    timestampMillis = ts,
                    formattedTime = timeLabel,
                    deliveryState = MessageDeliveryState.DELIVERED_DOUBLE_GRAY,
                    attachment = attachment
                )
            }.sortedBy { it.id }

            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendGroupMessage(
        groupId: String,
        sender: TellmeUser,
        text: String,
        attachment: ChatAttachment? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val memberSnap = db.getReference("groups/$groupId/members/${sender.uid}").get().awaitResult()
            if (memberSnap.getValue(Boolean::class.java) != true) {
                return@withContext Result.failure(
                    IllegalStateException("Anda tidak memiliki akses ke grup ini")
                )
            }
            val now = System.currentTimeMillis()
            val cleanText = text.trim()
            val senderName = sender.username.ifBlank { sender.nama }
            val innerPayload = JSONObject().apply {
                put("senderUid", sender.uid)
                put("senderName", senderName)
                put(
                    "text",
                    cleanText.ifBlank { attachment?.let { defaultAttachmentSummary(it) }.orEmpty() }
                )
                put("timestamp", now)
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                }
            }.toString()

            val enc = TellmeCrypto.encryptText(innerPayload, TellmeCrypto.groupScope(groupId))
            val msgRef = db.getReference("group_chat/$groupId").push()
            val key = msgRef.key.orEmpty()
            msgRef.setValue(mapOf("enc" to enc, "v" to 2)).awaitResult()
            Result.success(key)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteGroupMessageForEveryone(
        myUid: String,
        groupId: String,
        messageId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (messageId.isBlank() || messageId.startsWith("pending_")) {
                return@withContext Result.success(Unit)
            }
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            runCatching {
                db.getReference("group_chat/$groupId/$messageId").removeValue().awaitResult()
            }
            db.getReference("group_chat_meta/$groupId/deletedForEveryone/$messageId")
                .setValue(true)
                .awaitResult()
            runCatching { hideMessageForUser(myUid, messageId) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

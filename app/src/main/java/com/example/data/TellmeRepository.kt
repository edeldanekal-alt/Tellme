package com.example.data

import android.util.Log
import com.aistudio.tellme.kqmtxz.R
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

class BlockedByMeException(
    val targetUser: TellmeUser,
    message: String
) : IllegalStateException(message)

@Suppress("UNUSED_PARAMETER")
class TellmeRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(22, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val BASE_URL = TellmeDatabase.DATABASE_URL
        const val CHAT_ENDPOINT = "$BASE_URL/chat-umum.json"
        const val NO_CONNECTION_TEXT = "No connection"
        const val CALLS_COLLECTION = "calls"
        const val USERS_COLLECTION = "users"
        const val FIELD_CALLER_ID = "callerId"
        const val FIELD_CALLEE_ID = "calleeId"
        const val FIELD_STATUS = "status"
        const val FIELD_IS_RINGING = "isRinging"
        const val FIELD_IS_ONLINE = "isOnline"
        const val FIELD_LAST_SEEN = "lastSeen"
        const val FIELD_STEALTH_MODE = "stealthMode"
        const val STATUS_RINGING = "ringing"
        const val STATUS_CONNECTED = "connected"
        const val STATUS_ENDED = "ended"
        const val STATUS_DECLINED = "declined"
        private const val PROFILE_CACHE_TTL_MS = 20_000L

        private val cancelledCallIds: MutableSet<String> =
            java.util.Collections.synchronizedSet(linkedSetOf())

        fun callStatusToFirestoreWire(status: VoipCallStatus): String = when (status) {
            VoipCallStatus.RINGING -> STATUS_RINGING
            VoipCallStatus.CONNECTED -> STATUS_CONNECTED
            VoipCallStatus.DECLINED -> STATUS_DECLINED
            VoipCallStatus.ENDED -> STATUS_ENDED
            VoipCallStatus.NONE -> STATUS_ENDED
        }

        fun markCallCancelledLocally(callId: String) {
            val clean = callId.trim()
            if (clean.isEmpty()) return
            synchronized(cancelledCallIds) {
                if (cancelledCallIds.size > 200) {
                    val first = cancelledCallIds.firstOrNull()
                    if (first != null) cancelledCallIds.remove(first)
                }
                cancelledCallIds.add(clean)
            }
        }

        fun isCallCancelledLocally(callId: String): Boolean {
            val clean = callId.trim()
            return clean.isNotEmpty() && cancelledCallIds.contains(clean)
        }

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

    private val profileCache = ConcurrentHashMap<String, Pair<TellmeUser, Long>>()

    fun invalidateProfileCache(uid: String? = null) {
        if (uid.isNullOrBlank()) {
            profileCache.clear()
        } else {
            profileCache.remove(uid)
        }
    }

    @Volatile
    private var cachedServerTimeOffsetMs: Long = 0L

    @Volatile
    private var lastFrameErrorLogAtMs: Long = 0L

    private fun databaseOrNull(): FirebaseDatabase? = TellmeDatabase.dbOrNull()

    private fun requireDatabase(): FirebaseDatabase = TellmeDatabase.requireDb()

    fun serverNowMillis(): Long = System.currentTimeMillis() + cachedServerTimeOffsetMs

    fun observeServerTimeOffset(): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null) {
            trySend(0L)
            close()
            return@callbackFlow
        }
        val ref = db.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val offset = (snapshot.value as? Number)?.toLong() ?: 0L
                cachedServerTimeOffsetMs = offset
                trySend(offset)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w("TellmeChat", "serverTimeOffset listener cancelled: ${error.message}")
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    private fun anyToJsonValue(raw: Any?): Any? {
        return when (raw) {
            null -> null
            is Boolean, is Number, is String -> raw
            is Map<*, *> -> JSONObject().apply {
                raw.forEach { (k, v) ->
                    val key = k?.toString() ?: return@forEach
                    val converted = anyToJsonValue(v)
                    if (converted != null) put(key, converted)
                }
            }
            is List<*> -> JSONArray().apply {
                raw.forEach { item ->
                    val converted = anyToJsonValue(item)
                    if (converted != null) put(converted)
                }
            }
            else -> raw.toString()
        }
    }

    private fun snapshotToJsonValue(snapshot: DataSnapshot): Any? {
        if (!snapshot.exists()) return null
        return anyToJsonValue(snapshot.value)
    }

    private fun snapshotToJsonObject(snapshot: DataSnapshot): JSONObject? {
        return snapshotToJsonValue(snapshot) as? JSONObject
    }

    private fun jsonValueToFirebaseValue(raw: Any?): Any? {
        return when (raw) {
            null, JSONObject.NULL -> null
            is JSONObject -> jsonObjectToMap(raw)
            is JSONArray -> buildList {
                for (i in 0 until raw.length()) {
                    add(jsonValueToFirebaseValue(raw.opt(i)))
                }
            }
            else -> raw
        }
    }

    private fun jsonObjectToMap(obj: JSONObject): MutableMap<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        val iter = obj.keys()
        while (iter.hasNext()) {
            val key = iter.next()
            map[key] = jsonValueToFirebaseValue(obj.opt(key))
        }
        return map
    }

    private fun DataSnapshot.readLong(childKey: String, default: Long = 0L): Long {
        val raw = child(childKey).value ?: return default
        return (raw as? Number)?.toLong() ?: raw.toString().toLongOrNull() ?: default
    }

    private fun DataSnapshot.readBool(childKey: String, default: Boolean = false): Boolean {
        val raw = child(childKey).value ?: return default
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toLong() != 0L
            is String -> raw.equals("true", ignoreCase = true)
            else -> default
        }
    }

    private fun DataSnapshot.readStr(childKey: String, default: String = ""): String {
        return child(childKey).value?.toString() ?: default
    }

    // =====================================================================
    // PUBLIC CHAT (chat-umum) - AES-256-GCM ENCRYPTED (FIREBASE SDK)
    // =====================================================================

    suspend fun fetchMessages(): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        try {
            val database = requireDatabase()
            val snap = database.getReference("chat-umum").get().awaitResult()
            if (!snap.exists()) {
                return@withContext Result.success(emptyList())
            }

            val deletedPublicIds = runCatching {
                val delSnap = database.getReference("deleted_public_msgs").get().awaitResult()
                buildSet {
                    delSnap.children.forEach { child ->
                        val k = child.key.orEmpty()
                        val v = child.value
                        if (k.isNotBlank() && (v == true || v?.toString() == "true")) {
                            add(k)
                        }
                    }
                }
            }.getOrDefault(emptySet())

            val parsed = snap.children
                .sortedBy { it.key.orEmpty() }
                .mapNotNull { child ->
                    val key = child.key.orEmpty()
                    if (key.isBlank() || key in deletedPublicIds) return@mapNotNull null
                    parseEntry(key, snapshotToJsonValue(child))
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
            val database = requireDatabase()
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
                    if (attachment.mediaUrl.isNotBlank()) put("mediaUrl", attachment.mediaUrl)
                }
            }.toString()

            val msgRef = database.getReference("chat-umum").push()
            val createdKey = msgRef.key.orEmpty()
            msgRef.setValue(
                mapOf(
                    "enc" to TellmeCrypto.encryptText(innerPayload, TellmeCrypto.publicChatScope()),
                    "v" to 2
                )
            ).awaitResult()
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
            val database = requireDatabase()
            val deleteOutcome = runCatching {
                database.getReference("chat-umum").child(messageId).removeValue().awaitResult()
            }
            val tombstoneOutcome = runCatching {
                database.getReference("deleted_public_msgs").child(messageId).setValue(true).awaitResult()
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
            val database = requireDatabase()
            val snap = withTimeoutOrNull(6_000L) {
                database.getReference("users").child(uid).get().awaitResult()
            } ?: return@withContext Result.failure(SocketTimeoutException("Timeout membaca profil $uid"))
            if (!snap.exists()) {
                return@withContext Result.success(null)
            }
            val username = snap.readStr("username")
            if (username.isBlank()) return@withContext Result.success(null)

            val encProfile = snap.readStr("encProfile")
            val obj = snapshotToJsonObject(snap) ?: JSONObject()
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
                createdAt = personalObj.optLong("createdAt", snap.readLong("createdAt", 0L)),
                isOnline = snap.readBool("isOnline", false),
                stealthMode = snap.readBool("stealthMode", false),
                lastSeen = snap.readLong("lastSeen", 0L),
                statusText = personalObj.optString("statusText", snap.readStr("statusText", "")),
                statusUpdatedAt = personalObj.optLong("statusUpdatedAt", snap.readLong("statusUpdatedAt", 0L))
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
            val database = requireDatabase()

            val exactSnap = database.getReference("usernames").child(target).get().awaitResult()
            if (exactSnap.exists() && exactSnap.value != null) {
                return@withContext Result.success(false)
            }

            val allSnap = database.getReference("usernames").get().awaitResult()
            if (allSnap.exists()) {
                for (child in allSnap.children) {
                    val existing = child.key.orEmpty()
                    if (existing.equals(target, ignoreCase = true) && child.value != null) {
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
            val database = requireDatabase()
            repeat(20) {
                val candidate = PinGenerator.generateSixCharPin()
                val snap = database.getReference("pins").child(candidate).get().awaitResult()
                if (!snap.exists() || snap.value == null) {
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
            val database = requireDatabase()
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

            val userMap = hashMapOf<String, Any>(
                "username" to cleanedUsername,
                "encProfile" to encryptedBlob,
                "pinHash" to TellmeCrypto.hashPinIndex(pin),
                "isOnline" to true,
                "stealthMode" to false,
                "lastSeen" to createdAt,
                "statusText" to defaultStatus,
                "statusUpdatedAt" to createdAt
            )

            database.getReference("users").child(uid).setValue(userMap).awaitResult()
            database.getReference("usernames").child(cleanedUsername).setValue(uid).awaitResult()
            database.getReference("pins").child(pin).setValue(uid).awaitResult()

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
                val updates = hashMapOf<String, Any?>(
                    "encProfile" to TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid)),
                    "nama" to null,
                    "email" to null,
                    "foto" to null,
                    "pin" to null
                )
                requireDatabase().getReference("users").child(uid).updateChildren(updates).awaitResult()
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
                val updates = hashMapOf<String, Any?>(
                    "encProfile" to TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid)),
                    "nama" to null,
                    "email" to null,
                    "foto" to null,
                    "pin" to null
                )
                requireDatabase().getReference("users").child(uid).updateChildren(updates).awaitResult()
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
                val updates = hashMapOf<String, Any?>(
                    "encProfile" to TellmeCrypto.encryptText(personalJson, TellmeCrypto.userProfileScope(uid)),
                    "statusText" to cleanStatus,
                    "statusUpdatedAt" to updatedAt
                )
                requireDatabase().getReference("users").child(uid).updateChildren(updates).awaitResult()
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
            val nowMs = System.currentTimeMillis()
            val rtdbUpdates = hashMapOf<String, Any?>(
                FIELD_IS_ONLINE to isOnline,
                FIELD_STEALTH_MODE to stealthMode,
                FIELD_LAST_SEEN to nowMs
            )
            val userRef = requireDatabase().getReference("users").child(uid)
            userRef.updateChildren(rtdbUpdates).awaitResult()
            if (isOnline) {
                runCatching {
                    userRef.onDisconnect().updateChildren(
                        mapOf(
                            FIELD_IS_ONLINE to false,
                            FIELD_LAST_SEEN to ServerValue.TIMESTAMP
                        )
                    )
                }
            }
            val fs = firestoreOrNull()
            if (fs != null && uid.isNotBlank()) {
                val fsUpdates = hashMapOf<String, Any>(
                    FIELD_IS_ONLINE to isOnline,
                    FIELD_STEALTH_MODE to stealthMode,
                    FIELD_LAST_SEEN to FieldValue.serverTimestamp()
                )
                runCatching {
                    fs.collection(USERS_COLLECTION).document(uid)
                        .set(fsUpdates, SetOptions.merge())
                        .awaitResult()
                }.onFailure { err ->
                    Log.w("TellmePresence", "Firestore presence update failed uid=$uid: ${err.message}")
                }
            }
            invalidateProfileCache(uid)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun touchPresenceLastSeen(uid: String, isOnline: Boolean) = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext
        val nowMs = System.currentTimeMillis()
        runCatching {
            databaseOrNull()?.getReference("users")?.child(uid)?.updateChildren(
                mapOf(
                    FIELD_IS_ONLINE to isOnline,
                    FIELD_LAST_SEEN to nowMs
                )
            )
        }
        val fs = firestoreOrNull()
        if (fs != null) {
            runCatching {
                fs.collection(USERS_COLLECTION).document(uid).set(
                    hashMapOf<String, Any>(
                        FIELD_IS_ONLINE to isOnline,
                        FIELD_LAST_SEEN to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
            }.onFailure { err ->
                Log.w("TellmePresence", "touchPresenceLastSeen failed uid=$uid: ${err.message}")
            }
        }
    }

    data class UserPresence(
        val isOnline: Boolean = false,
        val stealthMode: Boolean = false,
        val lastSeen: Long = 0L
    )

    fun observeUsersPresence(uids: List<String>): Flow<Map<String, UserPresence>> = callbackFlow {
        val cleanUids = uids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanUids.isEmpty()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }
        val stateMap = ConcurrentHashMap<String, UserPresence>()
        val fsRegs = mutableListOf<ListenerRegistration>()
        val rtdbRefs = mutableListOf<Pair<DatabaseReference, ValueEventListener>>()
        val fs = firestoreOrNull()
        val db = databaseOrNull()

        cleanUids.forEach { targetUid ->
            if (fs != null) {
                val reg = fs.collection(USERS_COLLECTION).document(targetUid)
                    .addSnapshotListener { doc, error ->
                        if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                        val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@addSnapshotListener
                        val online = data[FIELD_IS_ONLINE] as? Boolean ?: false
                        val stealth = data[FIELD_STEALTH_MODE] as? Boolean ?: false
                        val rawLastSeen = data[FIELD_LAST_SEEN]
                        val lastSeenMs = when (rawLastSeen) {
                            is com.google.firebase.Timestamp -> rawLastSeen.toDate().time
                            is Number -> rawLastSeen.toLong()
                            else -> rawLastSeen?.toString()?.toLongOrNull() ?: 0L
                        }
                        val prev = stateMap[targetUid]
                        val merged = UserPresence(
                            isOnline = online,
                            stealthMode = stealth,
                            lastSeen = if (lastSeenMs > 0L) lastSeenMs else (prev?.lastSeen ?: 0L)
                        )
                        stateMap[targetUid] = merged
                        trySend(HashMap(stateMap))
                    }
                fsRegs.add(reg)
            }
            if (db != null) {
                val ref = db.getReference("users").child(targetUid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (!snapshot.exists()) return
                        val online = snapshot.readBool(FIELD_IS_ONLINE, false)
                        val stealth = snapshot.readBool(FIELD_STEALTH_MODE, false)
                        val lastSeenMs = snapshot.readLong(FIELD_LAST_SEEN, 0L)
                        val prev = stateMap[targetUid]
                        val useRtdb = prev == null || lastSeenMs >= prev.lastSeen
                        val merged = UserPresence(
                            isOnline = if (useRtdb) online else prev.isOnline,
                            stealthMode = if (useRtdb) stealth else prev.stealthMode,
                            lastSeen = maxOf(lastSeenMs, prev?.lastSeen ?: 0L)
                        )
                        stateMap[targetUid] = merged
                        trySend(HashMap(stateMap))
                    }

                    override fun onCancelled(error: DatabaseError) = Unit
                }
                ref.addValueEventListener(listener)
                rtdbRefs.add(ref to listener)
            }
        }

        awaitClose {
            fsRegs.forEach { runCatching { it.remove() } }
            rtdbRefs.forEach { (ref, listener) -> runCatching { ref.removeEventListener(listener) } }
        }
    }

    // =====================================================================
    // FRIEND REQUEST APPROVAL FLOW & BLOCK USER (FIREBASE SDK)
    // =====================================================================

    private suspend fun lookupUidByPinOrUsername(rawQuery: String): String? {
        val trimmed = rawQuery.trim()
        val query = trimmed.removePrefix("@").trim()
        if (query.isEmpty()) return null
        val database = requireDatabase()

        val upperQuery = query.uppercase()
        var targetUid = database.getReference("pins").child(upperQuery).get().awaitResult()
            .value?.toString()?.takeIf { it.isNotBlank() }

        if (targetUid == null) {
            targetUid = database.getReference("usernames").child(query).get().awaitResult()
                .value?.toString()?.takeIf { it.isNotBlank() }
        }

        if (targetUid == null) {
            val allSnap = database.getReference("usernames").get().awaitResult()
            if (allSnap.exists()) {
                for (child in allSnap.children) {
                    val key = child.key.orEmpty().removePrefix("@").trim()
                    val v = child.value?.toString().orEmpty()
                    if (key.equals(query, ignoreCase = true) && v.isNotBlank()) {
                        targetUid = v
                        break
                    }
                }
            }
        }
        return targetUid
    }

    private suspend fun isUserBlocked(ownerUid: String, otherUid: String): Boolean {
        val snap = runCatching {
            requireDatabase().getReference("users").child(ownerUid).child("blocked").child(otherUid)
                .get().awaitResult()
        }.getOrNull() ?: return false
        return snap.value == true || snap.value?.toString() == "true"
    }

    suspend fun isBlockedEitherWay(uidA: String, uidB: String): Boolean = withContext(Dispatchers.IO) {
        isUserBlocked(uidA, uidB) || isUserBlocked(uidB, uidA)
    }

    suspend fun sendFriendRequest(
        sender: TellmeUser,
        rawQuery: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val query = rawQuery.trim().removePrefix("@").trim()
            if (query.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Masukkan Username atau PIN teman terlebih dahulu")
                )
            }
            val database = requireDatabase()

            val targetUid = lookupUidByPinOrUsername(query)
                ?: return@withContext Result.failure(
                    NoSuchElementException("Username / PIN tidak ditemukan")
                )

            if (targetUid == sender.uid) {
                return@withContext Result.failure(
                    IllegalArgumentException("Tidak bisa menambahkan diri sendiri sebagai teman")
                )
            }

            val targetProfile = fetchUserProfile(targetUid).getOrNull()
                ?: return@withContext Result.failure(
                    NoSuchElementException("Username / PIN tidak ditemukan")
                )

            if (isUserBlocked(sender.uid, targetUid)) {
                return@withContext Result.failure(
                    BlockedByMeException(
                        targetUser = targetProfile,
                        message = "Kamu memblokir ${targetProfile.username.ifBlank { targetProfile.nama }} - Unblock dulu"
                    )
                )
            }

            if (isUserBlocked(targetUid, sender.uid)) {
                return@withContext Result.failure(
                    IllegalStateException("Tidak dapat mengirim permintaan ke pengguna ini")
                )
            }

            val alreadyFriendSnap = database.getReference("users").child(sender.uid)
                .child("friends").child(targetUid).get().awaitResult()
            if (alreadyFriendSnap.value == true || alreadyFriendSnap.value?.toString() == "true") {
                return@withContext Result.failure(
                    IllegalStateException("Sudah Berteman dengan ${targetProfile.username}")
                )
            }

            val reverseReqSnap = database.getReference("users").child(sender.uid)
                .child("friend_requests_in").child(targetUid).get().awaitResult()
            if (reverseReqSnap.exists() && reverseReqSnap.value != null) {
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

            val enc = TellmeCrypto.encryptText(reqJson, TellmeCrypto.userProfileScope(targetUid))
            database.getReference("users").child(targetUid).child("friend_requests_in")
                .child(sender.uid).setValue(mapOf("enc" to enc)).awaitResult()
            database.getReference("users").child(sender.uid).child("friend_requests_out")
                .child(targetUid).setValue(true).awaitResult()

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
                if (myUid.isBlank()) return@withContext Result.success(emptyList())
                val snap = requireDatabase().getReference("users").child(myUid)
                    .child("friend_requests_in").get().awaitResult()
                if (!snap.exists()) {
                    return@withContext Result.success(emptyList())
                }
                val requests = snap.children.mapNotNull { child ->
                    val fromUid = child.key.orEmpty()
                    if (fromUid.isBlank()) return@mapNotNull null
                    val rawObj = snapshotToJsonObject(child) ?: return@mapNotNull null
                    val enc = rawObj.optString("enc", "")
                    val obj = if (TellmeCrypto.isEncrypted(enc)) {
                        val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(myUid))
                        runCatching { JSONObject(dec) }.getOrNull() ?: rawObj
                    } else {
                        rawObj
                    }
                    val username = obj.optString("fromUsername", "")
                    if (username.isNotBlank()) {
                        FriendRequest(
                            fromUid = fromUid,
                            fromUsername = username,
                            fromNama = obj.optString("fromNama", username),
                            fromFoto = obj.optString("fromFoto", ""),
                            fromPin = obj.optString("fromPin", ""),
                            createdAt = obj.optLong("createdAt", 0L)
                        )
                    } else {
                        null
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
                val database = requireDatabase()
                database.getReference("users").child(myUid).child("friends").child(fromUid)
                    .setValue(true).awaitResult()
                database.getReference("users").child(fromUid).child("friends").child(myUid)
                    .setValue(true).awaitResult()
                runCatching {
                    database.getReference("users").child(myUid).child("friend_requests_in")
                        .child(fromUid).removeValue().awaitResult()
                }
                runCatching {
                    database.getReference("users").child(fromUid).child("friend_requests_out")
                        .child(myUid).removeValue().awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun declineFriendRequest(myUid: String, fromUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val database = requireDatabase()
                runCatching {
                    database.getReference("users").child(myUid).child("friend_requests_in")
                        .child(fromUid).removeValue().awaitResult()
                }
                runCatching {
                    database.getReference("users").child(fromUid).child("friend_requests_out")
                        .child(myUid).removeValue().awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchOutgoingFriendRequests(myUid: String): Result<List<OutgoingFriendRequest>> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank()) return@withContext Result.success(emptyList())
                val database = requireDatabase()
                val snap = database.getReference("users").child(myUid)
                    .child("friend_requests_out").get().awaitResult()
                if (!snap.exists()) {
                    return@withContext Result.success(emptyList())
                }
                val friendSnap = runCatching {
                    database.getReference("users").child(myUid).child("friends").get().awaitResult()
                }.getOrNull()
                val alreadyFriendSet = buildSet {
                    friendSnap?.children?.forEach { c ->
                        val k = c.key.orEmpty()
                        if (k.isNotBlank() && (c.value == true || c.value?.toString() == "true")) {
                            add(k)
                        }
                    }
                }
                val pendingEntries = snap.children.mapNotNull { child ->
                    val toUid = child.key.orEmpty()
                    if (toUid.isBlank() || toUid == myUid || child.value == null || toUid in alreadyFriendSet) {
                        null
                    } else {
                        val ts = child.readLong("createdAt", 0L)
                        toUid to ts
                    }
                }
                if (pendingEntries.isEmpty()) {
                    return@withContext Result.success(emptyList())
                }
                val items = coroutineScope {
                    pendingEntries.map { (toUid, ts) ->
                        async {
                            val profile = fetchUserProfile(toUid, useCache = true).getOrNull()
                            OutgoingFriendRequest(
                                toUid = toUid,
                                toUsername = profile?.username?.takeIf { it.isNotBlank() }
                                    ?: "User (${toUid.take(6)})",
                                toNama = profile?.nama.orEmpty(),
                                toFoto = profile?.foto.orEmpty(),
                                toPin = profile?.pin.orEmpty(),
                                createdAt = ts
                            )
                        }
                    }.awaitAll()
                }.sortedBy { it.toUsername.lowercase() }
                Result.success(items)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun cancelOutgoingFriendRequest(myUid: String, targetUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank() || targetUid.isBlank()) return@withContext Result.success(Unit)
                val database = requireDatabase()
                database.getReference("users").child(myUid).child("friend_requests_out")
                    .child(targetUid).removeValue().awaitResult()
                runCatching {
                    database.getReference("users").child(targetUid).child("friend_requests_in")
                        .child(myUid).removeValue().awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun unfriendUser(myUid: String, friendUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank() || friendUid.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("UID tidak valid"))
                }
                val database = requireDatabase()
                val updates = hashMapOf<String, Any?>(
                    "users/$myUid/friends/$friendUid" to null,
                    "users/$friendUid/friends/$myUid" to null,
                    "users/$myUid/friend_requests_in/$friendUid" to null,
                    "users/$myUid/friend_requests_out/$friendUid" to null,
                    "users/$friendUid/friend_requests_in/$myUid" to null,
                    "users/$friendUid/friend_requests_out/$myUid" to null
                )
                database.reference.updateChildren(updates).awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun blockUser(myUid: String, targetUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                // Separate friendship from block status: NEVER delete users/*/friends/* when blocking!
                val database = requireDatabase()
                database.getReference("users").child(myUid).child("blocked").child(targetUid)
                    .setValue(true).awaitResult()
                runCatching {
                    database.getReference("users").child(myUid).child("friend_requests_in")
                        .child(targetUid).removeValue().awaitResult()
                }
                runCatching {
                    database.getReference("users").child(targetUid).child("friend_requests_in")
                        .child(myUid).removeValue().awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun unblockUser(myUid: String, targetUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val database = requireDatabase()
                database.getReference("users").child(myUid).child("blocked")
                    .child(targetUid).removeValue().awaitResult()
                // Ensure both sides stay in friendlist after unblocking
                runCatching {
                    database.getReference("users").child(myUid).child("friends")
                        .child(targetUid).setValue(true).awaitResult()
                }
                runCatching {
                    database.getReference("users").child(targetUid).child("friends")
                        .child(myUid).setValue(true).awaitResult()
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * One-time repair helper: restores friendships that were previously removed by old blockUser
     * bugs or became one-sided after calls, keeping two-way sync intact.
     */
    suspend fun repairFriendshipsOneTime(
        myUid: String,
        knownPeerUids: Set<String>
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            if (myUid.isBlank()) return@withContext Result.success(0)
            val database = requireDatabase()
            val friendsSnap = database.getReference("users").child(myUid).child("friends").get().awaitResult()
            val blockedSnap = runCatching {
                database.getReference("users").child(myUid).child("blocked").get().awaitResult()
            }.getOrNull()
            val currentFriends = buildSet {
                friendsSnap.children.forEach { c ->
                    val k = c.key.orEmpty()
                    if (k.isNotBlank() && (c.value == true || c.value?.toString() == "true")) add(k)
                }
            }
            val blockedSet = buildSet {
                blockedSnap?.children?.forEach { c ->
                    val k = c.key.orEmpty()
                    if (k.isNotBlank() && (c.value == true || c.value?.toString() == "true")) add(k)
                }
            }
            var repaired = 0
            // 1. Ensure existing friends stay two-way synced
            currentFriends.forEach { friendUid ->
                if (friendUid != myUid) {
                    runCatching {
                        database.getReference("users").child(friendUid).child("friends")
                            .child(myUid).setValue(true)
                    }
                }
            }
            // 2. Restore peers from call logs / prior chats that are not blocked either way and missing in friends
            knownPeerUids.forEach { peerUid ->
                if (peerUid.isNotBlank() && peerUid != myUid && peerUid !in blockedSet && peerUid !in currentFriends) {
                    val blockedByPeer = isUserBlocked(peerUid, myUid)
                    if (blockedByPeer) {
                        Log.d("TellmeFriends", "Skip repair for $peerUid (blocked by peer)")
                        return@forEach
                    }
                    runCatching {
                        database.getReference("users").child(myUid).child("friends")
                            .child(peerUid).setValue(true).awaitResult()
                        database.getReference("users").child(peerUid).child("friends")
                            .child(myUid).setValue(true).awaitResult()
                        repaired++
                        Log.i("TellmeFriends", "Repaired 2-way friendship: $myUid <-> $peerUid")
                    }.onFailure { err ->
                        Log.w("TellmeFriends", "Failed to repair friendship $myUid <-> $peerUid: ${err.message}")
                    }
                }
            }
            Result.success(repaired)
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
                requireDatabase().getReference("users").child(myUid).child("deleted_msgs")
                    .child(messageId).setValue(true).awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun hideMessagesForUser(myUid: String, messageIds: Collection<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val clean = messageIds.filter { it.isNotBlank() && !it.startsWith("pending_") }.distinct()
                if (myUid.isBlank() || clean.isEmpty()) {
                    return@withContext Result.success(Unit)
                }
                val updates = HashMap<String, Any>(clean.size)
                clean.forEach { id -> updates[id] = true }
                requireDatabase().getReference("users").child(myUid).child("deleted_msgs")
                    .updateChildren(updates).awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchHiddenMessageIds(myUid: String): Result<Set<String>> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank()) return@withContext Result.success(emptySet())
                val snap = requireDatabase().getReference("users").child(myUid)
                    .child("deleted_msgs").get().awaitResult()
                if (!snap.exists()) {
                    return@withContext Result.success(emptySet())
                }
                val ids = buildSet {
                    snap.children.forEach { child ->
                        val k = child.key.orEmpty()
                        val v = child.value
                        if (k.isNotBlank() && (v == true || v?.toString() == "true")) {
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
                if (myUid.isBlank()) return@withContext Result.success(emptyList())
                val snap = requireDatabase().getReference("users").child(myUid)
                    .child("blocked").get().awaitResult()
                if (!snap.exists()) {
                    return@withContext Result.success(emptyList())
                }
                val uids = snap.children.mapNotNull { child ->
                    val key = child.key.orEmpty()
                    val v = child.value
                    if (key.isNotBlank() && key != myUid && (v == true || v?.toString() == "true")) key else null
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
            if (myUid.isBlank()) return@withContext Result.success(emptyList())
            val database = requireDatabase()
            val (blockedSnap, friendsSnap) = coroutineScope {
                val blockedDeferred = async {
                    withTimeoutOrNull(4_500L) {
                        runCatching {
                            database.getReference("users").child(myUid).child("blocked").get().awaitResult()
                        }.getOrNull()
                    }
                }
                val friendsDeferred = async {
                    withTimeoutOrNull(8_000L) {
                        database.getReference("users").child(myUid).child("friends").get().awaitResult()
                    } ?: throw SocketTimeoutException("Timeout memuat daftar teman")
                }
                blockedDeferred.await() to friendsDeferred.await()
            }

            val blockedSet = buildSet {
                blockedSnap?.children?.forEach { child ->
                    val k = child.key.orEmpty()
                    val v = child.value
                    if (k.isNotBlank() && (v == true || v?.toString() == "true")) add(k)
                }
            }

            if (!friendsSnap.exists()) {
                return@withContext Result.success(emptyList())
            }
            val friendUids = friendsSnap.children.mapNotNull { child ->
                val key = child.key.orEmpty()
                val v = child.value
                if (key.isNotBlank() && key != myUid && key !in blockedSet && (v == true || v?.toString() == "true")) {
                    key
                } else {
                    null
                }
            }
            val profiles = coroutineScope {
                friendUids.map { friendUid ->
                    async {
                        withTimeoutOrNull(6_000L) {
                            fetchUserProfile(friendUid, useCache = useProfileCache).getOrNull()
                        }
                    }
                }.awaitAll()
            }.filterNotNull().sortedBy { it.username.lowercase() }

            Result.success(profiles)
        } catch (e: Exception) {
            Log.w("TellmeFriends", "fetchFriends failed myUid=$myUid: ${e.message}")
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
        val database = databaseOrNull() ?: return@withContext
        runCatching {
            database.getReference("private_chat_meta").child(roomId)
                .child("lastDelivered").child(myUid).setValue(upToMillis).awaitResult()
        }
    }

    suspend fun markPrivateChatRead(
        myUid: String,
        friendUid: String,
        upToMillis: Long
    ) = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || friendUid.isBlank() || upToMillis <= 0L) return@withContext
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        val database = databaseOrNull() ?: return@withContext
        runCatching {
            val metaRef = database.getReference("private_chat_meta").child(roomId)
            metaRef.child("lastDelivered").child(myUid).setValue(upToMillis).awaitResult()
            metaRef.child("lastRead").child(myUid).setValue(upToMillis).awaitResult()
        }
    }

    suspend fun fetchMyLastReadTs(
        myUid: String,
        friendUid: String
    ): Long = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || friendUid.isBlank()) return@withContext 0L
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        val database = databaseOrNull() ?: return@withContext 0L
        withTimeoutOrNull(4_000L) {
            runCatching {
                val metaSnap = database.getReference("private_chat_meta")
                    .child(roomId)
                    .get()
                    .awaitResult()
                readCompatibleReadAckTs(metaSnap, myUid)
            }.getOrDefault(0L)
        } ?: 0L
    }

    private fun readCompatibleDeliveredAckTs(metaSnap: DataSnapshot?, targetUid: String): Long {
        if (metaSnap == null || targetUid.isBlank()) return 0L
        return maxOf(
            metaSnap.child("lastDelivered").readLong(targetUid, 0L),
            metaSnap.child("delivered").readLong(targetUid, 0L),
            metaSnap.child("deliveredAt").readLong(targetUid, 0L),
            metaSnap.child("receipts").child(targetUid).readLong("delivered", 0L)
        )
    }

    private fun readCompatibleReadAckTs(metaSnap: DataSnapshot?, targetUid: String): Long {
        if (metaSnap == null || targetUid.isBlank()) return 0L
        return maxOf(
            metaSnap.child("lastRead").readLong(targetUid, 0L),
            metaSnap.child("read").readLong(targetUid, 0L),
            metaSnap.child("readAt").readLong(targetUid, 0L),
            metaSnap.child("seen").readLong(targetUid, 0L),
            metaSnap.child("receipts").child(targetUid).readLong("read", 0L)
        )
    }

    suspend fun setPrivateTypingStatus(
        myUid: String,
        friendUid: String,
        isTyping: Boolean
    ) = withContext(Dispatchers.IO) {
        if (myUid.isBlank() || friendUid.isBlank()) return@withContext
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        val database = databaseOrNull() ?: return@withContext
        runCatching {
            val value = if (isTyping) System.currentTimeMillis() else 0L
            database.getReference("private_chat_meta").child(roomId)
                .child("typing").child(myUid).setValue(value).awaitResult()
        }
    }

    suspend fun fetchPrivateChatSnapshot(
        myUid: String,
        friendUid: String,
        friendVisibleOnline: Boolean = false,
        friendLastSeenTs: Long = 0L
    ): Result<PrivateChatSnapshot> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }
            val database = requireDatabase()

            val metaSnap = runCatching {
                database.getReference("private_chat_meta").child(roomId).get().awaitResult()
            }.getOrNull()

            val typingTs = metaSnap?.child("typing")?.readLong(friendUid, 0L) ?: 0L
            val now = serverNowMillis()
            val isFriendTyping = typingTs > 0L && (now - typingTs) in 0L..6_000L

            val chatSnap = database.getReference("private_chat").child(roomId).get().awaitResult()
            if (!chatSnap.exists()) {
                return@withContext Result.success(
                    PrivateChatSnapshot(messages = emptyList(), isFriendTyping = isFriendTyping)
                )
            }

            val peerLastDeliveredTs = readCompatibleDeliveredAckTs(metaSnap, friendUid)
            val peerLastReadTs = readCompatibleReadAckTs(metaSnap, friendUid)
            val deletedSnap = metaSnap?.child("deletedForEveryone")

            val messages = chatSnap.children
                .sortedBy { it.key.orEmpty() }
                .mapNotNull { child ->
                    val key = child.key.orEmpty()
                    if (key.isBlank()) return@mapNotNull null
                    val delVal = deletedSnap?.child(key)?.value
                    val isTombstoned = delVal == true || delVal?.toString() == "true"
                    if (isTombstoned) return@mapNotNull null

                    val base = parsePrivateEntry(key, snapshotToJsonValue(child), roomId)
                        ?: return@mapNotNull null
                    val delivery = resolveMessageDeliveryState(
                        isPending = false,
                        messageTs = base.timestampMillis,
                        recipientVisibleOnline = friendVisibleOnline,
                        recipientLastDeliveredTs = peerLastDeliveredTs,
                        recipientLastReadTs = peerLastReadTs,
                        recipientLastSeenTs = friendLastSeenTs,
                        nowMillis = now,
                        onFallbackDelivered = {
                            if (base.senderUid == myUid) {
                                Log.d("TellmeDelivery", "delivered via fallback presence msgId=$key room=$roomId")
                            }
                        }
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
        friendVisibleOnline: Boolean = false,
        friendLastSeenTs: Long = 0L
    ): Result<List<PrivateMessage>> {
        return fetchPrivateChatSnapshot(myUid, friendUid, friendVisibleOnline, friendLastSeenTs).map { it.messages }
    }

    fun preGeneratePrivateMessageId(myUid: String, friendUid: String): String {
        val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
        return databaseOrNull()?.getReference("private_chat")?.child(roomId)?.push()?.key
            ?.takeIf { it.isNotBlank() }
            ?: "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
    }

    suspend fun sendPrivateMessage(
        myUid: String,
        myUsername: String,
        friendUid: String,
        text: String,
        attachment: ChatAttachment? = null,
        friendVisibleOnline: Boolean = false,
        presetMessageId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }
            if (isBlockedEitherWay(myUid, friendUid)) {
                return@withContext Result.failure(
                    IllegalStateException("Percakapan diblokir")
                )
            }
            val database = requireDatabase()

            val cleanText = text.trim()
            val summaryText = cleanText.ifBlank { attachment?.let { defaultAttachmentSummary(it) }.orEmpty() }
            val innerPayload = JSONObject().apply {
                put("senderUid", myUid)
                put("senderName", myUsername)
                put("text", summaryText)
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                    if (attachment.thumbnailBase64.isNotBlank()) put("thumbnailBase64", attachment.thumbnailBase64)
                    if (attachment.chunkCount > 0) put("chunkCount", attachment.chunkCount)
                    if (attachment.chunkRoomId.isNotBlank()) put("chunkRoomId", attachment.chunkRoomId)
                    if (attachment.chunkMsgId.isNotBlank()) put("chunkMsgId", attachment.chunkMsgId)
                    if (attachment.stickerId.isNotBlank()) put("stickerId", attachment.stickerId)
                    if (attachment.mediaUrl.isNotBlank()) put("mediaUrl", attachment.mediaUrl)
                }
            }.toString()

            val roomRef = database.getReference("private_chat").child(roomId)
            val msgRef = if (!presetMessageId.isNullOrBlank()) {
                roomRef.child(presetMessageId)
            } else {
                roomRef.push()
            }
            val key = msgRef.key.orEmpty()
            msgRef.setValue(
                mapOf(
                    "enc" to TellmeCrypto.encryptText(innerPayload, TellmeCrypto.privateRoomScope(roomId)),
                    "timestamp" to ServerValue.TIMESTAMP,
                    "v" to 2
                )
            ).awaitResult()
            Log.d("TellmeChat", "sendPrivateMessage ack OK roomId=$roomId msgId=$key sender=$myUid receiver=$friendUid")

            // Enqueue FCM HTTP v1 notification trigger for backend Cloud Function (no Server Key on client).
            // The Cloud Function immediately deletes /fcm_outbox/{key} after dispatching.
            if (key.isNotBlank() && friendUid != myUid) {
                runCatching {
                    val outboxPayload = mapOf<String, Any>(
                        "roomId" to roomId,
                        "senderUid" to myUid,
                        "receiverUid" to friendUid,
                        "senderName" to myUsername.ifBlank { "Tellme" },
                        "body" to summaryText.ifBlank { "Pesan baru masuk" }.take(240),
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                    database.getReference("fcm_outbox").child(key).setValue(outboxPayload)
                }.onFailure { err ->
                    Log.w("TellmeFCM", "fcm_outbox write failed msgId=$key: ${err.message}")
                }
            }

            Result.success(key)
        } catch (e: Exception) {
            Log.e("TellmeChat", "sendPrivateMessage failed sender=$myUid receiver=$friendUid: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Ultra-fast, offline-safe private message write using Firebase RTDB disk persistence.
     * Queues locally without claiming delivery until the server confirms receipt.
     * Never writes fake `lastDelivered` on behalf of the recipient!
     */
    fun enqueuePrivateMessageOfflineSafe(
        myUid: String,
        myUsername: String,
        friendUid: String,
        text: String,
        attachment: ChatAttachment? = null,
        friendVisibleOnline: Boolean = false,
        presetMessageId: String,
        replyToMessageId: String = "",
        replyToText: String = "",
        replyToSender: String = "",
        replyToStatusOwnerUid: String = "",
        replyToStatusMediaType: String = "",
        replyToStatusThumbUrl: String = "",
        onServerAck: (Boolean) -> Unit,
        onServerResult: ((Boolean, String?) -> Unit)? = null
    ) {
        fun reportResult(ok: Boolean, errorMsg: String? = null) {
            onServerAck(ok)
            onServerResult?.invoke(ok, errorMsg)
        }
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            if (!isParticipant(myUid, roomId)) {
                Log.e("TellmeChat", "enqueue aborted: not participant myUid=$myUid roomId=$roomId")
                reportResult(false, "Akses chat pribadi ditolak")
                return
            }
            val authUid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
            if (authUid.isNullOrBlank() || authUid != myUid) {
                Log.e("TellmeChat", "enqueue aborted: auth mismatch authUid=$authUid myUid=$myUid")
                reportResult(false, "Sesi login tidak aktif. Silakan login ulang.")
                return
            }
            val database = databaseOrNull()
            if (database == null) {
                Log.e("TellmeChat", "enqueue aborted: FirebaseDatabase null")
                reportResult(false, "Database belum siap")
                return
            }
            val cleanText = text.trim()
            val summaryText = cleanText.ifBlank { attachment?.let { defaultAttachmentSummary(it) }.orEmpty() }
            val innerPayload = JSONObject().apply {
                put("senderUid", myUid)
                put("senderName", myUsername)
                put("text", summaryText)
                if (replyToMessageId.isNotBlank()) put("replyToMessageId", replyToMessageId)
                if (replyToText.isNotBlank()) put("replyToText", replyToText)
                if (replyToSender.isNotBlank()) put("replyToSender", replyToSender)
                if (replyToStatusOwnerUid.isNotBlank()) put("replyToStatusOwnerUid", replyToStatusOwnerUid)
                if (replyToStatusMediaType.isNotBlank()) put("replyToStatusMediaType", replyToStatusMediaType)
                if (replyToStatusThumbUrl.isNotBlank()) put("replyToStatusThumbUrl", replyToStatusThumbUrl)
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                    if (attachment.thumbnailBase64.isNotBlank()) put("thumbnailBase64", attachment.thumbnailBase64)
                    if (attachment.chunkCount > 0) put("chunkCount", attachment.chunkCount)
                    if (attachment.chunkRoomId.isNotBlank()) put("chunkRoomId", attachment.chunkRoomId)
                    if (attachment.chunkMsgId.isNotBlank()) put("chunkMsgId", attachment.chunkMsgId)
                    if (attachment.stickerId.isNotBlank()) put("stickerId", attachment.stickerId)
                    if (attachment.mediaUrl.isNotBlank()) put("mediaUrl", attachment.mediaUrl)
                }
            }.toString()

            val msgRef = database.getReference("private_chat").child(roomId).child(presetMessageId)
            val payload = mapOf(
                "enc" to TellmeCrypto.encryptText(innerPayload, TellmeCrypto.privateRoomScope(roomId)),
                "timestamp" to ServerValue.TIMESTAMP,
                "v" to 2
            )
            Log.d("TellmeChat", "enqueuePrivateMessage roomId=$roomId msgId=$presetMessageId sender=$myUid receiver=$friendUid")
            // Firebase RTDB disk persistence queues writes offline automatically and delivers immediately once online.
            msgRef.setValue(payload)
                .addOnSuccessListener {
                    Log.d("TellmeChat", "private_chat ACK OK roomId=$roomId msgId=$presetMessageId")
                    reportResult(true, null)
                }
                .addOnFailureListener { err ->
                    val errMsg = err.message.orEmpty()
                    Log.e("TellmeChat", "private_chat setValue FAILED roomId=$roomId msgId=$presetMessageId err=$errMsg", err)
                    val isPermDenied = errMsg.contains("Permission denied", ignoreCase = true)
                    reportResult(false, if (isPermDenied) "Akses ditolak server" else errMsg.ifBlank { "Gagal mengirim pesan" })
                }

            // Update recent-chat metadata in parallel so Recent Chats reorders instantly on both devices.
            runCatching {
                database.getReference("private_chat_meta").child(roomId)
                    .child("lastMessageTs").setValue(ServerValue.TIMESTAMP)
            }

            if (presetMessageId.isNotBlank() && friendUid != myUid) {
                runCatching {
                    val outboxPayload = mapOf<String, Any>(
                        "roomId" to roomId,
                        "senderUid" to myUid,
                        "receiverUid" to friendUid,
                        "senderName" to myUsername.ifBlank { "Tellme" },
                        "body" to summaryText.ifBlank { "Pesan baru masuk" }.take(240),
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                    database.getReference("fcm_outbox").child(presetMessageId).setValue(outboxPayload)
                        .addOnFailureListener { err ->
                            Log.w("TellmeFCM", "fcm_outbox write failed msgId=$presetMessageId: ${err.message}")
                        }
                }
            }
        } catch (e: Exception) {
            Log.e("TellmeChat", "enqueuePrivateMessageOfflineSafe exception: ${e.message}", e)
            reportResult(false, e.message ?: "Gagal mengirim pesan")
        }
    }

    /**
     * Real-time Firebase RTDB connectivity state from `.info/connected`.
     */
    fun observeConnectionState(): Flow<Boolean> = callbackFlow {
        val db = databaseOrNull()
        if (db == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val ref = db.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) == true)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    suspend fun deletePrivateMessage(
        myUid: String,
        friendUid: String,
        messageId: String
    ): Result<Unit> = deletePrivateMessagesBatch(myUid, friendUid, setOf(messageId))

    suspend fun deletePrivateMessagesBatch(
        myUid: String,
        friendUid: String,
        messageIds: Set<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanIds = messageIds.filter { it.isNotBlank() && !it.startsWith("pending_") }
            if (cleanIds.isEmpty()) {
                return@withContext Result.success(Unit)
            }
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses ditolak" }
            val database = requireDatabase()
            // Atomic single roundtrip: removes message node AND sets tombstone simultaneously
            // so the receiver's ChildEventListener drops the message in < 1 second.
            val updates = HashMap<String, Any?>(cleanIds.size * 2)
            for (msgId in cleanIds) {
                updates["private_chat/$roomId/$msgId"] = null
                updates["private_chat_meta/$roomId/deletedForEveryone/$msgId"] = true
            }
            database.reference.updateChildren(updates).awaitResult()
            runCatching { hideMessagesForUser(myUid, cleanIds.toSet()) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // FCM HTTP v1 TOKEN REGISTRATION (/userTokens/{uid}) & REAL-TIME OBSERVERS
    // =====================================================================

    suspend fun saveUserFcmToken(uid: String, token: String) = withContext(Dispatchers.IO) {
        if (uid.isBlank() || token.isBlank()) return@withContext
        val authUid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (authUid.isNullOrBlank() || authUid != uid) {
            Log.w("TellmeFCM", "Skip saving FCM token: authUid=$authUid != uid=$uid")
            return@withContext
        }
        runCatching {
            databaseOrNull()?.getReference("userTokens")?.child(uid)?.setValue(token)?.awaitResult()
            Log.d("TellmeFCM", "Saved FCM token at /userTokens/$uid (len=${token.length})")
        }.onFailure { err ->
            Log.e("TellmeFCM", "Failed to save FCM token at /userTokens/$uid: ${err.message}", err)
        }
    }

    suspend fun refreshAndSaveUserFcmToken(uid: String) = withContext(Dispatchers.IO) {
        if (uid.isBlank()) return@withContext
        val token = runCatching {
            FirebaseMessaging.getInstance().token.awaitResult()
        }.onFailure { err ->
            Log.e("TellmeFCM", "Failed to fetch FCM token: ${err.message}", err)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext
        saveUserFcmToken(uid, token)
    }

    private fun logCallDebug(ref: DatabaseReference, database: FirebaseDatabase? = databaseOrNull()) {
        val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        val url = database?.databaseURL ?: TellmeDatabase.DATABASE_URL
        val msg = "CALL DEBUG path=${ref.path} uid=${currentUser?.uid} email=${currentUser?.email} dbUrl=$url"
        Log.d("TellmeCall", msg)
    }

    private fun isCallSessionFresh(session: VoipCallSession): Boolean {
        if (session.createdAt <= 0L) return true
        val ageMs = serverNowMillis() - session.createdAt
        return ageMs <= 180_000L && ageMs >= -180_000L
    }

    private fun readIncomingCallId(snapshot: DataSnapshot): String {
        val raw = snapshot.value ?: return ""
        return when (raw) {
            is String -> raw.trim()
            is Map<*, *> -> raw["callId"]?.toString()?.trim().orEmpty()
            else -> ""
        }
    }

    private fun firestoreOrNull(): FirebaseFirestore? {
        return runCatching {
            val app = FirebaseApp.getInstance()
            val dbId = app.applicationContext.getString(R.string.firestore_database_id).trim()
            if (dbId.isBlank()) {
                Log.e("TellmeCall", "firestore_database_id is blank; cannot attach Firestore calls listener")
                return null
            }
            FirebaseFirestore.getInstance(app, dbId)
        }.onFailure { err ->
            Log.e("TellmeCall", "Firestore init failed: ${err.message}", err)
        }.getOrNull()
    }

    private fun parseFirestoreCallDocument(doc: DocumentSnapshot): VoipCallSession? {
        if (!doc.exists()) return null
        val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        val callId = data["callId"]?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: doc.id
        val callerId = data[FIELD_CALLER_ID]?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: data["callerUid"]?.toString()?.trim().orEmpty()
        val calleeId = data[FIELD_CALLEE_ID]?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: data["calleeUid"]?.toString()?.trim().orEmpty()
        if (callerId.isBlank() || calleeId.isBlank()) return null

        val typeRaw = data["callType"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: data["type"]?.toString()?.trim()
            ?: "AUDIO"
        val statusRaw = data[FIELD_STATUS]?.toString()?.trim().orEmpty()
        val serverTsMs = (data["serverCreatedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L
        val localCreatedAt = (data["createdAt"] as? Number)?.toLong()
            ?: data["createdAt"]?.toString()?.toLongOrNull()
            ?: 0L
        val createdAtVal = serverTsMs.takeIf { it > 0L } ?: localCreatedAt
        val endReason = data["endReason"]?.toString().orEmpty()
        val isRinging = data[FIELD_IS_RINGING] as? Boolean ?: false

        return VoipCallSession(
            callId = callId,
            roomId = data["roomId"]?.toString().orEmpty()
                .ifBlank { PinGenerator.buildPrivateRoomId(callerId, calleeId) },
            callerUid = callerId,
            callerName = data["callerName"]?.toString()?.takeIf { it.isNotBlank() } ?: "Teman",
            callerFoto = data["callerFoto"]?.toString().orEmpty(),
            calleeUid = calleeId,
            calleeName = data["calleeName"]?.toString()?.takeIf { it.isNotBlank() } ?: "Teman",
            calleeFoto = data["calleeFoto"]?.toString().orEmpty(),
            callType = VoipCallType.fromWire(typeRaw),
            status = VoipCallStatus.fromWire(statusRaw),
            createdAt = createdAtVal,
            endReason = endReason,
            isRinging = isRinging
        )
    }

    fun observeIncomingCall(myUid: String): Flow<VoipCallSession?> = callbackFlow {
        val cleanUid = myUid.trim()
        val db = databaseOrNull()
        val fs = firestoreOrNull()
        if (cleanUid.isBlank() || (db == null && fs == null)) {
            val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
            Log.w(
                "TellmeCall",
                "Incoming listener skipped: uid=${currentUser?.uid} myUidBlank=${cleanUid.isBlank()} fsNull=${fs == null} dbNull=${db == null}"
            )
            close()
            return@callbackFlow
        }

        var firestoreRegistration: ListenerRegistration? = null
        if (fs != null) {
            val fsQuery = fs.collection(CALLS_COLLECTION)
                .whereEqualTo(FIELD_CALLEE_ID, cleanUid)
                .whereEqualTo(FIELD_STATUS, STATUS_RINGING)
            firestoreRegistration = fsQuery.addSnapshotListener { snapshots, error ->
                if (error != null) {
                    Log.e(
                        "TellmeCall",
                        "Firestore incoming calls listener error uid=$cleanUid code=${error.code}: ${error.message}",
                        error
                    )
                    return@addSnapshotListener
                }
                if (snapshots == null) return@addSnapshotListener
                for (change in snapshots.documentChanges) {
                    if (change.type == DocumentChange.Type.REMOVED) continue
                    val session = parseFirestoreCallDocument(change.document) ?: continue
                    if (session.calleeUid == cleanUid &&
                        session.status == VoipCallStatus.RINGING &&
                        !isCallCancelledLocally(session.callId) &&
                        isCallSessionFresh(session)
                    ) {
                        Log.i(
                            "TellmeCall",
                            "INCOMING_CALL_RECEIVED callId=${session.callId} callerId=${session.callerUid} calleeId=${session.calleeUid} status=$STATUS_RINGING type=${session.callType}"
                        )
                        trySend(session)
                    }
                }
            }
            Log.i("TellmeCall", "INCOMING_LISTENER_ATTACHED uid=$cleanUid collection=$CALLS_COLLECTION source=firestore")
        }

        var incomingRef: DatabaseReference? = null
        var incomingListener: ValueEventListener? = null
        var callsQueryRef: com.google.firebase.database.Query? = null
        var callsChildListener: ChildEventListener? = null

        if (db != null) {
            val callsRef = db.getReference("voip_calls")
            val rtdbIncomingRef = db.getReference("users/$cleanUid/incoming_call")
            val rtdbCallsQuery = callsRef.orderByChild("calleeUid").equalTo(cleanUid)
            incomingRef = rtdbIncomingRef
            callsQueryRef = rtdbCallsQuery

            fun handleSessionSnapshot(snapshot: DataSnapshot) {
                val session = parseCallSnapshot(snapshot)
                if (session != null &&
                    session.calleeUid == cleanUid &&
                    session.status == VoipCallStatus.RINGING &&
                    !isCallCancelledLocally(session.callId) &&
                    isCallSessionFresh(session)
                ) {
                    Log.i(
                        "TellmeCall",
                        "INCOMING_CALL_RECEIVED callId=${session.callId} callerId=${session.callerUid} calleeId=${session.calleeUid} status=$STATUS_RINGING type=${session.callType} source=rtdb"
                    )
                    trySend(session)
                }
            }

            incomingListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val raw = snapshot.value
                    if (raw == null) {
                        trySend(null)
                        return
                    }
                    if (raw is Map<*, *>) {
                        val embedded = parseCallSnapshot(snapshot)
                        if (embedded != null &&
                            embedded.calleeUid == cleanUid &&
                            embedded.status == VoipCallStatus.RINGING &&
                            !isCallCancelledLocally(embedded.callId) &&
                            isCallSessionFresh(embedded)
                        ) {
                            Log.i(
                                "TellmeCall",
                                "INCOMING_CALL_RECEIVED callId=${embedded.callId} callerId=${embedded.callerUid} calleeId=${embedded.calleeUid} status=$STATUS_RINGING type=${embedded.callType} source=rtdb_embedded"
                            )
                            trySend(embedded)
                            return
                        }
                    }
                    val callId = readIncomingCallId(snapshot)
                    if (callId.isBlank()) {
                        trySend(null)
                        return
                    }
                    val sessionRef = callsRef.child(callId)
                    sessionRef.addListenerForSingleValueEvent(object : ValueEventListener {
                        override fun onDataChange(callSnap: DataSnapshot) {
                            val session = parseCallSnapshot(callSnap)
                            if (session != null &&
                                session.status == VoipCallStatus.RINGING &&
                                !isCallCancelledLocally(session.callId) &&
                                isCallSessionFresh(session)
                            ) {
                                Log.i(
                                    "TellmeCall",
                                    "INCOMING_CALL_RECEIVED callId=${session.callId} callerId=${session.callerUid} calleeId=${session.calleeUid} status=$STATUS_RINGING type=${session.callType} source=rtdb_lookup"
                                )
                                trySend(session)
                            } else if (session == null ||
                                session.status == VoipCallStatus.ENDED ||
                                session.status == VoipCallStatus.DECLINED
                            ) {
                                trySend(null)
                            }
                        }

                        override fun onCancelled(error: DatabaseError) {
                            Log.e("TellmeCall", "CALL DEBUG read failed path=${sessionRef.path} error=${error.message}", error.toException())
                        }
                    })
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e("TellmeCall", "CALL DEBUG listener cancelled path=${rtdbIncomingRef.path} code=${error.code} message=${error.message}", error.toException())
                }
            }

            callsChildListener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    handleSessionSnapshot(snapshot)
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                    handleSessionSnapshot(snapshot)
                }

                override fun onChildRemoved(snapshot: DataSnapshot) = Unit
                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
                override fun onCancelled(error: DatabaseError) {
                    Log.e("TellmeCall", "CALL DEBUG listener cancelled path=${callsRef.path} code=${error.code} message=${error.message}", error.toException())
                }
            }

            logCallDebug(callsRef, db)
            logCallDebug(rtdbIncomingRef, db)
            rtdbIncomingRef.addValueEventListener(incomingListener)
            rtdbCallsQuery.addChildEventListener(callsChildListener)
        }

        awaitClose {
            runCatching { firestoreRegistration?.remove() }
            if (incomingRef != null && incomingListener != null) {
                runCatching { incomingRef.removeEventListener(incomingListener) }
            }
            if (callsQueryRef != null && callsChildListener != null) {
                runCatching { callsQueryRef.removeEventListener(callsChildListener) }
            }
        }
    }

    fun observeCallSession(callId: String): Flow<VoipCallSession?> = callbackFlow {
        val cleanId = callId.trim()
        val db = databaseOrNull()
        val fs = firestoreOrNull()
        if (cleanId.isBlank() || (db == null && fs == null)) {
            close()
            return@callbackFlow
        }

        var fsRegistration: ListenerRegistration? = null
        if (fs != null) {
            fsRegistration = fs.collection(CALLS_COLLECTION).document(cleanId)
                .addSnapshotListener { doc, error ->
                    if (error != null) {
                        Log.w("TellmeCall", "Firestore observeCallSession error callId=$cleanId: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (doc == null || !doc.exists()) return@addSnapshotListener
                    val session = parseFirestoreCallDocument(doc)
                    if (session != null) {
                        trySend(session)
                    }
                }
        }

        val ref = db?.getReference("voip_calls/$cleanId")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(null)
                } else {
                    trySend(parseCallSnapshot(snapshot))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                val msg = "CALL DEBUG session listener cancelled path=${ref?.path} code=${error.code} message=${error.message}"
                Log.e("TellmeCall", msg, error.toException())
                println(msg)
            }
        }
        if (ref != null && db != null) {
            logCallDebug(ref, db)
            ref.addValueEventListener(listener)
        }
        awaitClose {
            runCatching { fsRegistration?.remove() }
            if (ref != null) {
                runCatching { ref.removeEventListener(listener) }
            }
        }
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

    fun observeOutgoingFriendRequestsSignal(myUid: String): Flow<Long> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users/$myUid/friend_requests_out")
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

    sealed interface PrivateChatChildEvent {
        data class Added(val message: PrivateMessage) : PrivateChatChildEvent
        data class Changed(val message: PrivateMessage) : PrivateChatChildEvent
        data class Removed(val messageId: String) : PrivateChatChildEvent
    }

    data class PrivateChatMetaUpdate(
        val friendTypingTs: Long = 0L,
        val peerLastDeliveredTs: Long = 0L,
        val peerLastReadTs: Long = 0L,
        val deletedForEveryoneIds: Set<String> = emptySet()
    )

    fun keepSyncedCoreData(myUid: String, friendUids: List<String> = emptyList()) {
        val db = databaseOrNull() ?: return
        if (myUid.isBlank()) return
        runCatching { db.getReference("users").child(myUid).keepSynced(true) }
        runCatching { db.getReference("users").child(myUid).child("friends").keepSynced(true) }
        friendUids.distinct().take(20).forEach { friendUid ->
            if (friendUid.isNotBlank() && friendUid != myUid) {
                runCatching { db.getReference("users").child(friendUid).keepSynced(true) }
                val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
                runCatching { db.getReference("private_chat").child(roomId).keepSynced(true) }
                runCatching { db.getReference("private_chat_meta").child(roomId).keepSynced(true) }
            }
        }
    }

    fun setPrivateChatKeepSynced(roomId: String, enabled: Boolean) {
        val db = databaseOrNull() ?: return
        if (roomId.isBlank()) return
        runCatching { db.getReference("private_chat").child(roomId).keepSynced(enabled) }
        runCatching { db.getReference("private_chat_meta").child(roomId).keepSynced(enabled) }
    }

    /**
     * Real-time ChildEventListener stream for the currently open private chat.
     * Queries only the last [limit] messages ordered by server timestamp so initial
     * load and each incoming message stay instant with zero full-list reloads.
     */
    fun observePrivateChatMessages(
        roomId: String,
        limit: Int = 50
    ): Flow<PrivateChatChildEvent> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || roomId.isBlank()) {
            close()
            return@callbackFlow
        }
        val query = db.getReference("private_chat").child(roomId)
            .orderByChild("timestamp")
            .limitToLast(limit)

        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val key = snapshot.key.orEmpty()
                if (key.isBlank()) return
                val serverTs = snapshot.readLong("timestamp", 0L).takeIf { it > 0L }
                val msg = parsePrivateEntry(key, snapshotToJsonValue(snapshot), roomId, serverTs)
                    ?: return
                trySend(PrivateChatChildEvent.Added(msg))
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                val key = snapshot.key.orEmpty()
                if (key.isBlank()) return
                val serverTs = snapshot.readLong("timestamp", 0L).takeIf { it > 0L }
                val msg = parsePrivateEntry(key, snapshotToJsonValue(snapshot), roomId, serverTs)
                    ?: return
                trySend(PrivateChatChildEvent.Changed(msg))
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val key = snapshot.key.orEmpty()
                if (key.isNotBlank()) {
                    trySend(PrivateChatChildEvent.Removed(key))
                }
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w("TellmeChat", "private_chat listener cancelled: ${error.message}")
            }
        }
        query.addChildEventListener(listener)
        awaitClose { runCatching { query.removeEventListener(listener) } }
    }

    /**
     * Real-time ChildEventListener on private_chat_meta/{roomId} for typing indicator,
     * delivered/read receipts, and deletedForEveryone tombstones.
     */
    fun observePrivateChatMeta(
        roomId: String,
        friendUid: String
    ): Flow<PrivateChatMetaUpdate> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || roomId.isBlank()) {
            close()
            return@callbackFlow
        }
        val metaRef = db.getReference("private_chat_meta").child(roomId)
        var typingTs = 0L
        var deliveredTs = 0L
        var readTs = 0L
        var deletedIds = emptySet<String>()

        fun applyMetaChild(snapshot: DataSnapshot) {
            when (snapshot.key) {
                "typing" -> typingTs = snapshot.readLong(friendUid, 0L)
                "lastDelivered", "delivered", "deliveredAt" -> {
                    deliveredTs = maxOf(deliveredTs, snapshot.readLong(friendUid, 0L))
                }
                "lastRead", "read", "readAt", "seen" -> {
                    readTs = maxOf(readTs, snapshot.readLong(friendUid, 0L))
                }
                "receipts" -> {
                    val fSnap = snapshot.child(friendUid)
                    deliveredTs = maxOf(deliveredTs, fSnap.readLong("delivered", 0L))
                    readTs = maxOf(readTs, fSnap.readLong("read", 0L))
                }
                "deletedForEveryone" -> {
                    deletedIds = snapshot.children.mapNotNull { c ->
                        val v = c.value
                        if (v == true || v?.toString() == "true") c.key else null
                    }.toSet()
                }
            }
            trySend(
                PrivateChatMetaUpdate(
                    friendTypingTs = typingTs,
                    peerLastDeliveredTs = deliveredTs,
                    peerLastReadTs = readTs,
                    deletedForEveryoneIds = deletedIds
                )
            )
        }

        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) = applyMetaChild(snapshot)
            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = applyMetaChild(snapshot)
            override fun onChildRemoved(snapshot: DataSnapshot) = applyMetaChild(snapshot)
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        metaRef.addChildEventListener(listener)
        awaitClose { runCatching { metaRef.removeEventListener(listener) } }
    }

    /**
     * Loads the previous [limit] messages strictly older than [beforeTimestamp] for scroll-up pagination.
     */
    suspend fun loadOlderPrivateMessages(
        myUid: String,
        friendUid: String,
        beforeTimestamp: Long,
        limit: Int = 50
    ): Result<List<PrivateMessage>> = withContext(Dispatchers.IO) {
        try {
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            require(isParticipant(myUid, roomId)) { "Akses chat pribadi ditolak" }
            val database = requireDatabase()
            val snap = database.getReference("private_chat").child(roomId)
                .orderByChild("timestamp")
                .endAt((beforeTimestamp - 1L).coerceAtLeast(0L).toDouble())
                .limitToLast(limit)
                .get()
                .awaitResult()
            val msgs = snap.children.mapNotNull { child ->
                val key = child.key.orEmpty()
                if (key.isBlank()) return@mapNotNull null
                val serverTs = child.readLong("timestamp", 0L).takeIf { it > 0L }
                parsePrivateEntry(key, snapshotToJsonValue(child), roomId, serverTs)
            }.sortedWith(compareBy<PrivateMessage> { it.timestampMillis }.thenBy { it.id })
            Result.success(msgs)
        } catch (e: Exception) {
            Result.failure(e)
        }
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
            override fun onCancelled(error: DatabaseError) {
                Log.e("TellmeChat", "observePrivateRoomSignal cancelled roomId=$roomId code=${error.code} msg=${error.message}")
            }
        }
        query.addChildEventListener(listener)
        awaitClose { runCatching { query.removeEventListener(listener) } }
    }

    /**
     * Lightweight ChildEventListener emitting only the latest private message in [roomId]
     * without re-downloading full room history (zero-delay background notifications).
     */
    fun observeLatestPrivateMessage(roomId: String): Flow<PrivateMessage> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || roomId.isBlank()) {
            close()
            return@callbackFlow
        }
        val query = db.getReference("private_chat/$roomId")
            .orderByChild("timestamp")
            .limitToLast(1)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val key = snapshot.key.orEmpty()
                if (key.isBlank()) return
                val serverTs = snapshot.readLong("timestamp", 0L).takeIf { it > 0L }
                val msg = parsePrivateEntry(key, snapshotToJsonValue(snapshot), roomId, serverTs)
                    ?: return
                trySend(msg)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.e("TellmeChat", "observeLatestPrivateMessage cancelled roomId=$roomId code=${error.code} msg=${error.message}")
            }
        }
        query.addChildEventListener(listener)
        awaitClose { runCatching { query.removeEventListener(listener) } }
    }

    /**
     * Lightweight ChildEventListener emitting each newly added incoming friend request
     * directly from the snapshot (zero .get() roundtrip).
     */
    fun observeIncomingFriendRequestAdded(myUid: String): Flow<FriendRequest> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || myUid.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db.getReference("users/$myUid/friend_requests_in")
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val fromUid = snapshot.key.orEmpty()
                if (fromUid.isBlank()) return
                val rawObj = snapshotToJsonObject(snapshot) ?: return
                val enc = rawObj.optString("enc", "")
                val obj = if (TellmeCrypto.isEncrypted(enc)) {
                    val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.userProfileScope(myUid))
                    runCatching { JSONObject(dec) }.getOrNull() ?: rawObj
                } else {
                    rawObj
                }
                val username = obj.optString("fromUsername", "")
                if (username.isNotBlank()) {
                    trySend(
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

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addChildEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    private fun parseCallSnapshot(snapshot: DataSnapshot): VoipCallSession? {
        if (!snapshot.exists()) return null
        val callId = snapshot.child("callId").getValue(String::class.java)
            ?.takeIf { it.isNotBlank() } ?: snapshot.key.orEmpty()
        val callerUid = snapshot.child(FIELD_CALLER_ID).getValue(String::class.java)
            ?.takeIf { it.isNotBlank() }
            ?: snapshot.child("callerUid").getValue(String::class.java).orEmpty()
        val calleeUid = snapshot.child(FIELD_CALLEE_ID).getValue(String::class.java)
            ?.takeIf { it.isNotBlank() }
            ?: snapshot.child("calleeUid").getValue(String::class.java).orEmpty()
        if (callerUid.isBlank() || calleeUid.isBlank()) return null

        val typeRaw = snapshot.child("callType").getValue(String::class.java)
            ?.takeIf { it.isNotBlank() }
            ?: snapshot.child("type").getValue(String::class.java)
            ?: "AUDIO"
        val statusRaw = snapshot.child("status").getValue(String::class.java).orEmpty()
        val serverCreatedAt = snapshot.readLong("serverCreatedAt", 0L)
        val localCreatedAt = snapshot.readLong("createdAt", 0L)
        val createdAtVal = serverCreatedAt.takeIf { it > 0L } ?: localCreatedAt
        val endReason = snapshot.readStr("endReason")
        val isRinging = snapshot.readBool(FIELD_IS_RINGING, false)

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
            createdAt = createdAtVal,
            endReason = endReason,
            isRinging = isRinging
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
        callType: VoipCallType = VoipCallType.AUDIO,
        presetCallId: String? = null,
        skipServerBlockCheck: Boolean = false
    ): Result<VoipCallSession> = withContext(Dispatchers.IO) {
        try {
            val activeDb = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap."))

            val authUid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
            if (authUid.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Sesi login belum aktif (uid=null). Silakan login terlebih dahulu.")
                )
            }
            val cleanCalleeUid = callee.uid.trim()
            if (cleanCalleeUid.isBlank() || cleanCalleeUid == authUid || cleanCalleeUid.any { it.isWhitespace() }) {
                Log.e("TellmeCall", "initiateVoipCall aborted: invalid calleeId='$cleanCalleeUid' authUid='$authUid'")
                return@withContext Result.failure(
                    IllegalArgumentException("UID tujuan panggilan tidak valid")
                )
            }

            if (!skipServerBlockCheck && isBlockedEitherWay(authUid, cleanCalleeUid)) {
                return@withContext Result.failure(IllegalStateException("Panggilan tidak dapat terhubung (diblokir)"))
            }

            val roomId = PinGenerator.buildPrivateRoomId(authUid, cleanCalleeUid)
            val callId = presetCallId?.takeIf { it.isNotBlank() }
                ?: "call_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"

            if (isCallCancelledLocally(callId)) {
                Log.d("TellmeCall", "initiateVoipCall aborted BEFORE write (caller hung up) callId=$callId")
                return@withContext Result.failure(IllegalStateException("Panggilan dibatalkan"))
            }

            val createdAt = serverNowMillis()

            val session = VoipCallSession(
                callId = callId,
                roomId = roomId,
                callerUid = authUid,
                callerName = caller.username.ifBlank { caller.nama },
                callerFoto = caller.foto,
                calleeUid = cleanCalleeUid,
                calleeName = callee.username.ifBlank { callee.nama },
                calleeFoto = callee.foto,
                callType = callType,
                status = VoipCallStatus.RINGING,
                createdAt = createdAt
            )

            val payload = hashMapOf<String, Any>(
                "callId" to session.callId,
                "roomId" to session.roomId,
                FIELD_CALLER_ID to session.callerUid,
                FIELD_CALLEE_ID to session.calleeUid,
                "callerUid" to session.callerUid,
                "callerName" to session.callerName,
                "callerFoto" to session.callerFoto,
                "calleeUid" to session.calleeUid,
                "calleeName" to session.calleeName,
                "calleeFoto" to session.calleeFoto,
                "type" to session.callType.name,
                "callType" to session.callType.name,
                FIELD_STATUS to STATUS_RINGING,
                FIELD_IS_RINGING to false,
                "createdAt" to session.createdAt,
                "serverCreatedAt" to ServerValue.TIMESTAMP,
                "endReason" to ""
            )

            val firestorePayload = hashMapOf<String, Any>(
                "callId" to session.callId,
                "roomId" to session.roomId,
                FIELD_CALLER_ID to session.callerUid,
                FIELD_CALLEE_ID to session.calleeUid,
                "callerName" to session.callerName,
                "callerFoto" to session.callerFoto,
                "calleeName" to session.calleeName,
                "calleeFoto" to session.calleeFoto,
                "type" to session.callType.name,
                "callType" to session.callType.name,
                FIELD_STATUS to STATUS_RINGING,
                FIELD_IS_RINGING to false,
                "createdAt" to session.createdAt,
                "serverCreatedAt" to FieldValue.serverTimestamp(),
                "endReason" to ""
            )

            val callRef = activeDb.getReference("voip_calls").child(callId)
            val signalRef = activeDb.getReference("calls").child(callId)
            val incomingRef = activeDb.getReference("users").child(cleanCalleeUid).child("incoming_call")
            val fs = firestoreOrNull()
            logCallDebug(callRef, activeDb)
            logCallDebug(incomingRef, activeDb)

            // Write Firestore calls/{callId} (primary 2-way incoming call source)
            // + RTDB voip_calls, calls mirror, and incoming_call in PARALLEL for <1s ring latency.
            var firestoreOk = false
            var rtdbOk = false
            coroutineScope {
                val writeFirestore = async {
                    if (fs != null) {
                        runCatching {
                            fs.collection(CALLS_COLLECTION)
                                .document(callId)
                                .set(firestorePayload, SetOptions.merge())
                                .awaitResult()
                            firestoreOk = true
                            Log.i(
                                "TellmeCall",
                                "CALL_CREATE_FIRESTORE_OK callId=$callId callerId=$authUid calleeId=$cleanCalleeUid status=$STATUS_RINGING"
                            )
                        }.onFailure { err ->
                            Log.e("TellmeCall", "CALL_CREATE_FIRESTORE_FAILED callId=$callId: ${err.message}", err)
                        }
                    }
                }
                val writeVoip = async {
                    runCatching {
                        callRef.setValue(payload).awaitResult()
                        rtdbOk = true
                    }.onFailure { err ->
                        Log.e("TellmeCall", "voip_calls/$callId write failed: ${err.message}", err)
                    }
                }
                val writeSignal = async {
                    runCatching { signalRef.updateChildren(payload).awaitResult() }
                        .onFailure { err -> Log.w("TellmeWebRTC", "calls/$callId metadata mirror failed: ${err.message}") }
                }
                val writeIncoming = async {
                    if (!isCallCancelledLocally(callId)) {
                        runCatching {
                            incomingRef.setValue(payload).awaitResult()
                            rtdbOk = true
                        }.onFailure { err ->
                            Log.e("TellmeCall", "incoming_call/$cleanCalleeUid write failed: ${err.message}", err)
                        }
                    }
                }
                writeFirestore.await()
                writeVoip.await()
                writeSignal.await()
                writeIncoming.await()
            }

            if (!firestoreOk && !rtdbOk) {
                return@withContext Result.failure(IllegalStateException("Gagal membuat panggilan di server"))
            }

            if (isCallCancelledLocally(callId)) {
                Log.d("TellmeCall", "initiateVoipCall cancelled MID-FLIGHT, cleaning up callId=$callId")
                runCatching {
                    fs?.collection(CALLS_COLLECTION)?.document(callId)?.update(
                        mapOf(FIELD_STATUS to STATUS_ENDED, "endReason" to "HANGUP")
                    )
                }
                runCatching { incomingRef.removeValue() }
                runCatching { callRef.updateChildren(mapOf(FIELD_STATUS to STATUS_ENDED, "endReason" to "HANGUP")) }
                runCatching { signalRef.updateChildren(mapOf(FIELD_STATUS to STATUS_ENDED, "endReason" to "HANGUP")) }
                return@withContext Result.failure(IllegalStateException("Panggilan dibatalkan"))
            }

            Log.i("TellmeCall", "initiateVoipCall OK callId=$callId roomId=$roomId callerId=$authUid calleeId=$cleanCalleeUid status=$STATUS_RINGING type=$callType firestoreOk=$firestoreOk rtdbOk=$rtdbOk")
            Result.success(session)
        } catch (e: Exception) {
            val msg = "CALL DEBUG initiateVoipCall failed error=${e.message}"
            Log.e("TellmeCall", msg, e)
            Result.failure(e)
        }
    }

    suspend fun fetchIncomingCall(myUid: String): Result<VoipCallSession?> =
        withContext(Dispatchers.IO) {
            try {
                if (runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() == null) {
                    return@withContext Result.success(null)
                }
                val activeDb = databaseOrNull() ?: return@withContext Result.success(null)
                val incomingSnap = activeDb.getReference("users").child(myUid).child("incoming_call").get().awaitResult()
                val callId = readIncomingCallId(incomingSnap)
                if (callId.isBlank()) return@withContext Result.success(null)

                val session = fetchCallSession(callId).getOrNull()
                if (session == null ||
                    session.status == VoipCallStatus.ENDED ||
                    session.status == VoipCallStatus.DECLINED ||
                    (!isCallSessionFresh(session) && session.status == VoipCallStatus.RINGING)
                ) {
                    runCatching {
                        activeDb.getReference("users").child(myUid).child("incoming_call").removeValue()
                    }
                    return@withContext Result.success(null)
                }
                Result.success(session)
            } catch (e: Exception) {
                Log.e("TellmeCall", "fetchIncomingCall failed uid=$myUid: ${e.message}", e)
                Result.failure(e)
            }
        }

    suspend fun fetchCallSession(callId: String): Result<VoipCallSession?> =
        withContext(Dispatchers.IO) {
            try {
                if (callId.isBlank() || runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() == null) {
                    return@withContext Result.success(null)
                }
                val activeDb = databaseOrNull() ?: return@withContext Result.success(null)
                val snapshot = activeDb.getReference("voip_calls").child(callId).get().awaitResult()
                Result.success(parseCallSnapshot(snapshot))
            } catch (e: Exception) {
                Log.e("TellmeCall", "fetchCallSession failed callId=$callId: ${e.message}", e)
                Result.failure(e)
            }
        }

    suspend fun markCallRinging(callId: String) = withContext(Dispatchers.IO) {
        val cleanId = callId.trim()
        if (cleanId.isBlank()) return@withContext
        val updates = hashMapOf<String, Any>(FIELD_IS_RINGING to true)
        coroutineScope {
            val fsJob = async {
                runCatching {
                    firestoreOrNull()?.collection(CALLS_COLLECTION)?.document(cleanId)
                        ?.update(updates)?.awaitResult()
                }.onFailure { err ->
                    Log.w("TellmeCall", "markCallRinging Firestore failed callId=$cleanId: ${err.message}")
                }
            }
            val rtdbJob = async {
                runCatching {
                    databaseOrNull()?.getReference("voip_calls")?.child(cleanId)
                        ?.updateChildren(updates)?.awaitResult()
                }.onFailure { err ->
                    Log.w("TellmeCall", "markCallRinging RTDB failed callId=$cleanId: ${err.message}")
                }
            }
            fsJob.await()
            rtdbJob.await()
        }
    }

    suspend fun updateCallStatus(
        session: VoipCallSession,
        newStatus: VoipCallStatus,
        endReason: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() == null) {
                return@withContext Result.failure(IllegalStateException("Sesi login tidak aktif"))
            }
            val activeDb = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))

            val wireStatus = callStatusToFirestoreWire(newStatus)
            val updates = hashMapOf<String, Any>(FIELD_STATUS to wireStatus)
            if (endReason.isNotBlank()) {
                updates["endReason"] = endReason
            } else if (newStatus == VoipCallStatus.DECLINED) {
                updates["endReason"] = "DECLINED"
            }

            if (newStatus == VoipCallStatus.ENDED || newStatus == VoipCallStatus.DECLINED) {
                markCallCancelledLocally(session.callId)
                // Remove incoming_call immediately in parallel so callee stops ringing without waiting
                runCatching {
                    activeDb.getReference("users").child(session.calleeUid).child("incoming_call").removeValue()
                }.onFailure { err ->
                    Log.w("TellmeCall", "remove incoming_call failed callId=${session.callId}: ${err.message}")
                }
            }

            val fs = firestoreOrNull()
            coroutineScope {
                val uFs = async {
                    if (fs != null) {
                        runCatching {
                            fs.collection(CALLS_COLLECTION)
                                .document(session.callId)
                                .update(updates)
                                .awaitResult()
                        }.onFailure { err ->
                            Log.w("TellmeCall", "Firestore updateCallStatus failed callId=${session.callId} status=$wireStatus: ${err.message}")
                        }
                    }
                }
                val u1 = async {
                    runCatching {
                        activeDb.getReference("voip_calls")
                            .child(session.callId)
                            .updateChildren(updates)
                            .awaitResult()
                    }
                }
                val u2 = async {
                    runCatching {
                        activeDb.getReference("calls").child(session.callId).updateChildren(updates).awaitResult()
                    }
                }
                uFs.await()
                u1.await()
                u2.await()
            }
            Log.d("TellmeCall", "updateCallStatus OK callId=${session.callId} status=$wireStatus reason=$endReason")

            if (newStatus == VoipCallStatus.ENDED || newStatus == VoipCallStatus.DECLINED) {
                // Clean up ephemeral signaling candidates once call ends
                runCatching {
                    activeDb.getReference("calls").child(session.callId).child("callerCandidates").removeValue()
                    activeDb.getReference("calls").child(session.callId).child("calleeCandidates").removeValue()
                }
                // Legacy cleanup (no longer used for media)
                runCatching { activeDb.getReference("voip_audio").child(session.callId).removeValue() }
                runCatching { activeDb.getReference("voip_video").child(session.callId).removeValue() }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("TellmeCall", "updateCallStatus FAILED callId=${session.callId} status=$newStatus: ${e.message}", e)
            Result.failure(e)
        }
    }

    // =====================================================================
    // WEBRTC P2P SIGNALING ONLY (calls/{callId} — NO MEDIA OVER FIREBASE!)
    // =====================================================================

    data class WebRtcSdpSignal(
        val type: String,
        val sdp: String,
        val version: Long
    )

    data class WebRtcIceSignal(
        val id: String,
        val sdpMid: String,
        val sdpMLineIndex: Int,
        val candidate: String
    )

    suspend fun saveCallOffer(
        callId: String,
        type: String,
        sdp: String,
        version: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val activeDb = databaseOrNull()
            val fs = firestoreOrNull()
            if (activeDb == null && fs == null) {
                return@withContext Result.failure(IllegalStateException("Firebase belum siap"))
            }
            val offerMap = mapOf(
                "type" to type,
                "sdp" to sdp,
                "version" to version,
                "updatedAt" to ServerValue.TIMESTAMP
            )
            val fsOfferMap = mapOf(
                "type" to type,
                "sdp" to sdp,
                "version" to version
            )
            coroutineScope {
                val rtdbJob = async {
                    runCatching {
                        activeDb?.getReference("calls")?.child(callId)?.child("offer")?.setValue(offerMap)?.awaitResult()
                    }.onFailure { err ->
                        Log.w("TellmeWebRTC", "saveCallOffer RTDB failed callId=$callId: ${err.message}")
                    }
                }
                val fsJob = async {
                    if (fs != null) {
                        var lastErr: Throwable? = null
                        for (attempt in 0..8) {
                            val res = runCatching {
                                fs.collection(CALLS_COLLECTION).document(callId).update("offer", fsOfferMap).awaitResult()
                            }
                            if (res.isSuccess) {
                                lastErr = null
                                break
                            }
                            lastErr = res.exceptionOrNull()
                            val msg = lastErr?.message.orEmpty()
                            val retryable = msg.contains("NOT_FOUND", ignoreCase = true) ||
                                msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
                                msg.contains("UNAVAILABLE", ignoreCase = true) ||
                                msg.contains("ABORTED", ignoreCase = true)
                            if (!retryable || attempt == 8) break
                            kotlinx.coroutines.delay(((attempt + 1) * 350L).coerceAtMost(1500L))
                        }
                        if (lastErr != null) {
                            Log.w("TellmeWebRTC", "saveCallOffer Firestore failed callId=$callId: ${lastErr.message}")
                        }
                    }
                }
                rtdbJob.await()
                fsJob.await()
            }
            Log.d("TellmeWebRTC", "saveCallOffer OK callId=$callId v=$version sdpLen=${sdp.length}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("TellmeWebRTC", "saveCallOffer FAILED callId=$callId: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun observeCallOffer(callId: String): Flow<WebRtcSdpSignal> = callbackFlow {
        val db = databaseOrNull()
        val fs = firestoreOrNull()
        if ((db == null && fs == null) || callId.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db?.getReference("calls")?.child(callId)?.child("offer")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val type = snapshot.child("type").getValue(String::class.java).orEmpty()
                val sdp = snapshot.child("sdp").getValue(String::class.java).orEmpty()
                val version = (snapshot.child("version").value as? Number)?.toLong() ?: 1L
                if (type.isNotBlank() && sdp.isNotBlank()) {
                    trySend(WebRtcSdpSignal(type = type, sdp = sdp, version = version))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w("TellmeWebRTC", "observeCallOffer cancelled callId=$callId: ${error.message}")
            }
        }
        ref?.addValueEventListener(listener)

        var fsReg: ListenerRegistration? = null
        var fsClosed = false
        fun attachOfferFs(attempt: Int) {
            if (fs == null || fsClosed) return
            fsReg?.remove()
            fsReg = fs.collection(CALLS_COLLECTION).document(callId)
                .addSnapshotListener { doc, error ->
                    if (fsClosed) return@addSnapshotListener
                    if (error != null) {
                        val code = error.code
                        val retryable = code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                            code == com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND ||
                            code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE ||
                            code == com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED
                        Log.w("TellmeWebRTC", "observeCallOffer Firestore error callId=$callId attempt=$attempt code=$code msg=${error.message}")
                        if (retryable && attempt < 15) {
                            fsReg?.remove()
                            fsReg = null
                            launch {
                                kotlinx.coroutines.delay(((attempt + 1) * 400L).coerceAtMost(2000L))
                                if (!fsClosed) attachOfferFs(attempt + 1)
                            }
                        }
                        return@addSnapshotListener
                    }
                    if (doc == null || !doc.exists()) return@addSnapshotListener
                    val offer = doc.get("offer") as? Map<*, *> ?: return@addSnapshotListener
                    val type = offer["type"]?.toString().orEmpty()
                    val sdp = offer["sdp"]?.toString().orEmpty()
                    val version = (offer["version"] as? Number)?.toLong() ?: 1L
                    if (type.isNotBlank() && sdp.isNotBlank()) {
                        trySend(WebRtcSdpSignal(type = type, sdp = sdp, version = version))
                    }
                }
        }
        attachOfferFs(0)
        awaitClose {
            fsClosed = true
            runCatching { ref?.removeEventListener(listener) }
            runCatching { fsReg?.remove() }
        }
    }

    suspend fun saveCallAnswer(
        callId: String,
        type: String,
        sdp: String,
        version: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val activeDb = databaseOrNull()
            val fs = firestoreOrNull()
            if (activeDb == null && fs == null) {
                return@withContext Result.failure(IllegalStateException("Firebase belum siap"))
            }
            val answerMap = mapOf(
                "type" to type,
                "sdp" to sdp,
                "version" to version,
                "updatedAt" to ServerValue.TIMESTAMP
            )
            val fsAnswerMap = mapOf(
                "type" to type,
                "sdp" to sdp,
                "version" to version
            )
            coroutineScope {
                val rtdbJob = async {
                    runCatching {
                        activeDb?.getReference("calls")?.child(callId)?.child("answer")?.setValue(answerMap)?.awaitResult()
                    }.onFailure { err ->
                        Log.w("TellmeWebRTC", "saveCallAnswer RTDB failed callId=$callId: ${err.message}")
                    }
                }
                val fsJob = async {
                    if (fs != null) {
                        var lastErr: Throwable? = null
                        for (attempt in 0..8) {
                            val res = runCatching {
                                fs.collection(CALLS_COLLECTION).document(callId).update("answer", fsAnswerMap).awaitResult()
                            }
                            if (res.isSuccess) {
                                lastErr = null
                                break
                            }
                            lastErr = res.exceptionOrNull()
                            val msg = lastErr?.message.orEmpty()
                            val retryable = msg.contains("NOT_FOUND", ignoreCase = true) ||
                                msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
                                msg.contains("UNAVAILABLE", ignoreCase = true) ||
                                msg.contains("ABORTED", ignoreCase = true)
                            if (!retryable || attempt == 8) break
                            kotlinx.coroutines.delay(((attempt + 1) * 350L).coerceAtMost(1500L))
                        }
                        if (lastErr != null) {
                            Log.w("TellmeWebRTC", "saveCallAnswer Firestore failed callId=$callId: ${lastErr.message}")
                        }
                    }
                }
                rtdbJob.await()
                fsJob.await()
            }
            Log.d("TellmeWebRTC", "saveCallAnswer OK callId=$callId v=$version sdpLen=${sdp.length}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("TellmeWebRTC", "saveCallAnswer FAILED callId=$callId: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun observeCallAnswer(callId: String): Flow<WebRtcSdpSignal> = callbackFlow {
        val db = databaseOrNull()
        val fs = firestoreOrNull()
        if ((db == null && fs == null) || callId.isBlank()) {
            close()
            return@callbackFlow
        }
        val ref = db?.getReference("calls")?.child(callId)?.child("answer")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val type = snapshot.child("type").getValue(String::class.java).orEmpty()
                val sdp = snapshot.child("sdp").getValue(String::class.java).orEmpty()
                val version = (snapshot.child("version").value as? Number)?.toLong() ?: 1L
                if (type.isNotBlank() && sdp.isNotBlank()) {
                    trySend(WebRtcSdpSignal(type = type, sdp = sdp, version = version))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w("TellmeWebRTC", "observeCallAnswer cancelled callId=$callId: ${error.message}")
            }
        }
        ref?.addValueEventListener(listener)

        var fsReg: ListenerRegistration? = null
        var fsClosed = false
        fun attachAnswerFs(attempt: Int) {
            if (fs == null || fsClosed) return
            fsReg?.remove()
            fsReg = fs.collection(CALLS_COLLECTION).document(callId)
                .addSnapshotListener { doc, error ->
                    if (fsClosed) return@addSnapshotListener
                    if (error != null) {
                        val code = error.code
                        val retryable = code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                            code == com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND ||
                            code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE ||
                            code == com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED
                        Log.w("TellmeWebRTC", "observeCallAnswer Firestore error callId=$callId attempt=$attempt code=$code msg=${error.message}")
                        if (retryable && attempt < 15) {
                            fsReg?.remove()
                            fsReg = null
                            launch {
                                kotlinx.coroutines.delay(((attempt + 1) * 400L).coerceAtMost(2000L))
                                if (!fsClosed) attachAnswerFs(attempt + 1)
                            }
                        }
                        return@addSnapshotListener
                    }
                    if (doc == null || !doc.exists()) return@addSnapshotListener
                    val answer = doc.get("answer") as? Map<*, *> ?: return@addSnapshotListener
                    val type = answer["type"]?.toString().orEmpty()
                    val sdp = answer["sdp"]?.toString().orEmpty()
                    val version = (answer["version"] as? Number)?.toLong() ?: 1L
                    if (type.isNotBlank() && sdp.isNotBlank()) {
                        trySend(WebRtcSdpSignal(type = type, sdp = sdp, version = version))
                    }
                }
        }
        attachAnswerFs(0)
        awaitClose {
            fsClosed = true
            runCatching { ref?.removeEventListener(listener) }
            runCatching { fsReg?.remove() }
        }
    }

    fun pushIceCandidate(
        callId: String,
        isCaller: Boolean,
        sdpMid: String?,
        sdpMLineIndex: Int,
        candidate: String
    ) {
        runCatching {
            val activeDb = databaseOrNull() ?: return
            val bucket = if (isCaller) "callerCandidates" else "calleeCandidates"
            val payload = mapOf(
                "sdpMid" to (sdpMid ?: ""),
                "sdpMLineIndex" to sdpMLineIndex,
                "candidate" to candidate
            )
            activeDb.getReference("calls").child(callId).child(bucket).push().setValue(payload)
                .addOnFailureListener { err ->
                    Log.w("TellmeWebRTC", "pushIceCandidate FAILED callId=$callId bucket=$bucket: ${err.message}")
                }
        }.onFailure { err ->
            Log.w("TellmeWebRTC", "pushIceCandidate exception: ${err.message}")
        }
    }

    fun observeIceCandidates(
        callId: String,
        fromCaller: Boolean
    ): Flow<WebRtcIceSignal> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || callId.isBlank()) {
            close()
            return@callbackFlow
        }
        val bucket = if (fromCaller) "callerCandidates" else "calleeCandidates"
        val ref = db.getReference("calls").child(callId).child(bucket)
        val listener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val id = snapshot.key.orEmpty()
                val sdpMid = snapshot.child("sdpMid").getValue(String::class.java).orEmpty()
                val idx = (snapshot.child("sdpMLineIndex").value as? Number)?.toInt() ?: 0
                val cand = snapshot.child("candidate").getValue(String::class.java).orEmpty()
                if (id.isNotBlank() && cand.isNotBlank()) {
                    trySend(WebRtcIceSignal(id = id, sdpMid = sdpMid, sdpMLineIndex = idx, candidate = cand))
                }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onChildRemoved(snapshot: DataSnapshot) = Unit
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit
            override fun onCancelled(error: DatabaseError) {
                Log.w("TellmeWebRTC", "observeIceCandidates cancelled callId=$callId bucket=$bucket: ${error.message}")
            }
        }
        ref.addChildEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun pushVoipAudioFrame(callId: String, senderUid: String, seq: Long, encryptedPayload: String) {
        runCatching {
            if (FirebaseAuth.getInstance().currentUser == null) return
            val activeDb = databaseOrNull() ?: return
            activeDb.getReference("voip_audio")
                .child(callId)
                .child(senderUid)
                .setValue(mapOf("seq" to seq, "data" to encryptedPayload))
                .addOnFailureListener { err ->
                    val now = System.currentTimeMillis()
                    if (now - lastFrameErrorLogAtMs > 5_000L) {
                        lastFrameErrorLogAtMs = now
                        Log.w("TellmeCall", "pushVoipAudioFrame failed callId=$callId: ${err.message}")
                    }
                }
        }
    }

    fun fetchVoipAudioFrame(callId: String, peerUid: String): Pair<Long, String>? {
        return runCatching {
            if (FirebaseAuth.getInstance().currentUser == null) return null
            val activeDb = databaseOrNull() ?: return null
            val snap = Tasks.await(
                activeDb.getReference("voip_audio").child(callId).child(peerUid).get(),
                3,
                TimeUnit.SECONDS
            )
            if (!snap.exists()) return null
            val seq = snap.readLong("seq", 0L)
            val data = snap.readStr("data")
            if (seq > 0L && data.isNotBlank()) seq to data else null
        }.getOrNull()
    }

    fun observeVoipAudioFrame(callId: String, peerUid: String): Flow<Pair<Long, String>> = callbackFlow {
        val activeDb = databaseOrNull()
        if (activeDb == null || callId.isBlank() || peerUid.isBlank() ||
            runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() == null
        ) {
            close()
            return@callbackFlow
        }
        val ref = activeDb.getReference("voip_audio").child(callId).child(peerUid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return
                val seq = snapshot.readLong("seq", 0L)
                val data = snapshot.readStr("data")
                if (seq > 0L && data.isNotBlank()) {
                    trySend(seq to data)
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }

    fun pushVoipVideoFrame(callId: String, senderUid: String, seq: Long, encryptedPayload: String) {
        runCatching {
            if (FirebaseAuth.getInstance().currentUser == null) return
            val activeDb = databaseOrNull() ?: return
            activeDb.getReference("voip_video")
                .child(callId)
                .child(senderUid)
                .setValue(mapOf("seq" to seq, "data" to encryptedPayload))
        }
    }

    fun fetchVoipVideoFrame(callId: String, peerUid: String): Pair<Long, String>? {
        return runCatching {
            if (FirebaseAuth.getInstance().currentUser == null) return null
            val activeDb = databaseOrNull() ?: return null
            val snap = Tasks.await(
                activeDb.getReference("voip_video").child(callId).child(peerUid).get(),
                3,
                TimeUnit.SECONDS
            )
            if (!snap.exists()) return null
            val seq = snap.readLong("seq", 0L)
            val data = snap.readStr("data")
            if (seq > 0L && data.isNotBlank()) seq to data else null
        }.getOrNull()
    }

    fun observeVoipVideoFrame(callId: String, peerUid: String): Flow<Pair<Long, String>> = callbackFlow {
        val activeDb = databaseOrNull()
        if (activeDb == null || callId.isBlank() || peerUid.isBlank() ||
            runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() == null
        ) {
            close()
            return@callbackFlow
        }
        val ref = activeDb.getReference("voip_video").child(callId).child(peerUid)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return
                val seq = snapshot.readLong("seq", 0L)
                val data = snapshot.readStr("data")
                if (seq > 0L && data.isNotBlank()) {
                    trySend(seq to data)
                }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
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
                val enc = TellmeCrypto.encryptText(plainJson, TellmeCrypto.userProfileScope(myUid))
                requireDatabase().getReference("users").child(myUid)
                    .child("call_logs").child(entry.id)
                    .setValue(mapOf("enc" to enc, "ts" to entry.timestampMillis))
                    .awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchCallLogs(myUid: String): Result<List<CallLogEntry>> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank()) return@withContext Result.success(emptyList())
                val snap = requireDatabase().getReference("users").child(myUid)
                    .child("call_logs").get().awaitResult()
                if (!snap.exists()) {
                    return@withContext Result.success(emptyList())
                }
                val entries = snap.children.mapNotNull { child ->
                    val key = child.key.orEmpty()
                    val node = snapshotToJsonObject(child) ?: return@mapNotNull null
                    parseCallLogEntry(key, node, myUid)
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
                requireDatabase().getReference("users").child(myUid)
                    .child("call_logs").child(logId).removeValue().awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteCallLogs(myUid: String, logIds: Set<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank() || logIds.isEmpty()) return@withContext Result.success(Unit)
                val updates = HashMap<String, Any?>()
                logIds.filter { it.isNotBlank() }.forEach { updates[it] = null }
                if (updates.isEmpty()) return@withContext Result.success(Unit)
                requireDatabase().getReference("users").child(myUid)
                    .child("call_logs").updateChildren(updates).awaitResult()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteAllCallLogs(myUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                if (myUid.isBlank()) return@withContext Result.success(Unit)
                requireDatabase().getReference("users").child(myUid)
                    .child("call_logs").removeValue().awaitResult()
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
            AttachmentType.AUDIO -> "🎵 ${attachment.fileName.ifBlank { "Audio" }}"
            AttachmentType.OFFICE -> "📄 ${attachment.fileName}"
            AttachmentType.FILE -> "📎 ${attachment.fileName.ifBlank { "File" }}"
            AttachmentType.STICKER -> "😊 Stiker"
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
            durationSec = obj.optInt("durationSec", 0),
            thumbnailBase64 = obj.optString("thumbnailBase64", ""),
            chunkCount = obj.optInt("chunkCount", 0),
            chunkRoomId = obj.optString("chunkRoomId", ""),
            chunkMsgId = obj.optString("chunkMsgId", ""),
            stickerId = obj.optString("stickerId", ""),
            mediaUrl = obj.optString("mediaUrl", "")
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
        roomId: String,
        overrideTimestamp: Long? = null
    ): PrivateMessage? {
        if (rawValue == null || rawValue == JSONObject.NULL) return null
        val pushTs = FirebasePushIdDecoder.decodeTimestamp(key)
        val obj = when (rawValue) {
            is JSONObject -> {
                val enc = rawValue.optString("enc", "")
                if (TellmeCrypto.isEncrypted(enc)) {
                    val dec = TellmeCrypto.decryptText(enc, TellmeCrypto.privateRoomScope(roomId))
                    if (dec.isBlank()) {
                        Log.e("TellmeChat", "parsePrivateEntry decrypt FAILED roomId=$roomId msgId=$key")
                        return null
                    }
                    runCatching { JSONObject(dec) }
                        .onFailure { err ->
                            Log.e("TellmeChat", "parsePrivateEntry JSON parse FAILED roomId=$roomId msgId=$key: ${err.message}")
                        }
                        .getOrNull() ?: return null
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
                val ts = overrideTimestamp ?: pushTs ?: 0L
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
        val ts = (overrideTimestamp?.takeIf { it > 0L })
            ?: obj.optLong("timestamp", 0L).takeIf { it > 0L }
            ?: (pushTs ?: 0L)
        val timeLabel = if (ts > 0L) FirebasePushIdDecoder.formatHourMinute(ts) else "--:--"
        return PrivateMessage(
            id = key,
            senderUid = senderUid,
            senderName = senderName,
            text = text,
            timestampMillis = ts,
            formattedTime = timeLabel,
            attachment = attachment,
            replyToMessageId = obj.optString("replyToMessageId", ""),
            replyToText = obj.optString("replyToText", ""),
            replyToSender = obj.optString("replyToSender", ""),
            replyToStatusOwnerUid = obj.optString("replyToStatusOwnerUid", ""),
            replyToStatusMediaType = obj.optString("replyToStatusMediaType", ""),
            replyToStatusThumbUrl = obj.optString("replyToStatusThumbUrl", ""),
            isEdited = obj.optBoolean("isEdited", false),
            editedAt = obj.optLong("editedAt", 0L)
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
    // ENCRYPTED CLOUD BACKUP & RESTORE PAYLOAD (FOR GOOGLE DRIVE - SDK)
    // =====================================================================

    suspend fun exportCloudBackupPayload(
        myUid: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                require(myUid.isNotBlank()) { "User belum login" }
                onProgress(0.05f, "Membaca profil & daftar teman…")
                val database = requireDatabase()
                val userSnap = database.getReference("users").child(myUid).get().awaitResult()
                val userObj = snapshotToJsonObject(userSnap) ?: JSONObject()

                onProgress(0.18f, "Membaca riwayat chat umum…")
                val publicSnap = runCatching {
                    database.getReference("chat-umum").get().awaitResult()
                }.getOrNull()
                val publicObj = publicSnap?.let(::snapshotToJsonObject) ?: JSONObject()

                val friendsObj = userObj.optJSONObject("friends") ?: JSONObject()
                val blockedObj = userObj.optJSONObject("blocked") ?: JSONObject()
                val callLogsObj = userObj.optJSONObject("call_logs") ?: JSONObject()

                val candidatePeerUids = linkedSetOf<String>()
                friendsObj.keys().forEachRemaining { k -> if (k.isNotBlank()) candidatePeerUids.add(k) }
                blockedObj.keys().forEachRemaining { k -> if (k.isNotBlank()) candidatePeerUids.add(k) }
                callLogsObj.keys().forEachRemaining { logKey ->
                    val logNode = callLogsObj.optJSONObject(logKey)
                    if (logNode != null) {
                        parseCallLogEntry(logKey, logNode, myUid)?.peerUid?.takeIf { it.isNotBlank() }?.let {
                            candidatePeerUids.add(it)
                        }
                    }
                }

                val roomIds = candidatePeerUids
                    .filter { it != myUid }
                    .map { peerUid -> PinGenerator.buildPrivateRoomId(myUid, peerUid) }
                    .distinct()

                onProgress(0.32f, "Membaca ${roomIds.size} ruang chat pribadi…")
                val privateChatsObj = JSONObject()
                val doneRooms = java.util.concurrent.atomic.AtomicInteger(0)
                val totalRooms = roomIds.size.coerceAtLeast(1)
                val roomPairs = coroutineScope {
                    roomIds.map { roomId ->
                        async {
                            val roomSnap = runCatching {
                                database.getReference("private_chat").child(roomId).get().awaitResult()
                            }.getOrNull()
                            val completed = doneRooms.incrementAndGet()
                            val frac = 0.32f + 0.45f * (completed.toFloat() / totalRooms.toFloat())
                            onProgress(frac, "Mengumpulkan chat ($completed/${roomIds.size})…")
                            roomId to roomSnap?.let(::snapshotToJsonObject)
                        }
                    }.awaitAll()
                }
                roomPairs.forEach { (roomId, roomJson) ->
                    if (roomJson != null && roomJson.length() > 0) {
                        privateChatsObj.put(roomId, roomJson)
                    }
                }

                onProgress(0.84f, "Mengenkripsi data backup AES-256…")
                val plainBackup = JSONObject().apply {
                    put("uid", myUid)
                    put("exportedAt", System.currentTimeMillis())
                    put("friends", friendsObj)
                    put("blocked", blockedObj)
                    put("deleted_msgs", userObj.optJSONObject("deleted_msgs") ?: JSONObject())
                    put("call_logs", callLogsObj)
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

                onProgress(1f, "Siap diunggah")
                Result.success(encryptedEnvelope)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun restoreCloudBackupPayload(
        myUid: String,
        rawEnvelopeJson: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(myUid.isNotBlank()) { "User belum login" }
            onProgress(0.08f, "Mendekripsi file backup AES-256…")
            val database = requireDatabase()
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
            val userRef = database.getReference("users").child(myUid)

            onProgress(0.24f, "Memulihkan kontak & preferensi…")
            val friendsObj = backup.optJSONObject("friends")
            if (friendsObj != null && friendsObj.length() > 0) {
                userRef.child("friends").updateChildren(jsonObjectToMap(friendsObj)).awaitResult()
            }
            val blockedObj = backup.optJSONObject("blocked")
            if (blockedObj != null && blockedObj.length() > 0) {
                userRef.child("blocked").updateChildren(jsonObjectToMap(blockedObj)).awaitResult()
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
                userRef.child("deleted_msgs").updateChildren(jsonObjectToMap(deletedObj)).awaitResult()
            }
            // Merge current server deleted_msgs so previously deleted messages never resurrect
            runCatching { fetchHiddenMessageIds(myUid).getOrNull() }.getOrNull()?.let {
                deletedIdSet.addAll(it)
            }
            val callLogsObj = backup.optJSONObject("call_logs")
            if (callLogsObj != null && callLogsObj.length() > 0) {
                userRef.child("call_logs").updateChildren(jsonObjectToMap(callLogsObj)).awaitResult()
            }

            onProgress(0.42f, "Memulihkan chat umum…")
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
                    database.getReference("chat-umum")
                        .updateChildren(jsonObjectToMap(filteredPublic))
                        .awaitResult()
                    restoredPublic = filteredPublic.length()
                }
            }

            val privateChats = backup.optJSONObject("privateChats")
            if (privateChats != null) {
                val totalRooms = privateChats.length().coerceAtLeast(1)
                var processed = 0
                val iter = privateChats.keys()
                while (iter.hasNext()) {
                    val roomId = iter.next()
                    processed++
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
                                database.getReference("private_chat").child(roomId)
                                    .updateChildren(jsonObjectToMap(filteredRoom))
                                    .awaitResult()
                                restoredPrivateRooms++
                            }
                        }
                    }
                    val frac = 0.45f + 0.50f * (processed.toFloat() / totalRooms.toFloat())
                    onProgress(frac, "Memulihkan chat ($processed/$totalRooms)…")
                }
            }

            onProgress(1f, "Restore selesai")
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
            db.getReference("groups/$groupId/admins/${creator.uid}").setValue(true).awaitResult()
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
                    memberProfiles = listOf(creator),
                    adminUids = listOf(creator.uid)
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
                                val creatorUid = info.child("creatorUid").getValue(String::class.java).orEmpty()
                                val adminUids = buildSet {
                                    if (creatorUid.isNotBlank()) add(creatorUid)
                                    gSnap.child("admins").children.forEach { a ->
                                        val uid = a.key.orEmpty()
                                        if (uid.isNotBlank() && a.getValue(Boolean::class.java) == true) add(uid)
                                    }
                                }.toList()
                                val memberProfiles = memberUids.map { uid ->
                                    async { fetchUserProfile(uid, useCache = true).getOrNull() }
                                }.awaitAll().filterNotNull()

                                TellmeGroup(
                                    groupId = gid,
                                    name = name,
                                    creatorUid = creatorUid,
                                    creatorName = info.child("creatorName").getValue(String::class.java).orEmpty(),
                                    createdAt = info.child("createdAt").getValue(Long::class.java)
                                        ?: info.child("createdAt").getValue(Double::class.java)?.toLong()
                                        ?: 0L,
                                    memberUids = memberUids,
                                    pendingInviteUids = pendingUids,
                                    memberProfiles = memberProfiles,
                                    adminUids = adminUids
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
        groupId: String,
        limit: Int = 50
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

            val msgsSnap = db.getReference("group_chat/$groupId")
                .orderByKey()
                .limitToLast(limit.coerceAtLeast(1))
                .get()
                .awaitResult()
            if (!msgsSnap.exists()) return@withContext Result.success(emptyList())

            Result.success(parseGroupMessagesSnapshot(groupId, msgsSnap, deletedIds))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadOlderGroupMessages(
        myUid: String,
        groupId: String,
        beforeMessageId: String,
        limit: Int = 50
    ): Result<List<PrivateMessage>> = withContext(Dispatchers.IO) {
        try {
            if (beforeMessageId.isBlank()) return@withContext Result.success(emptyList())
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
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
            val msgsSnap = db.getReference("group_chat/$groupId")
                .orderByKey()
                .endBefore(beforeMessageId)
                .limitToLast(limit.coerceAtLeast(1))
                .get()
                .awaitResult()
            if (!msgsSnap.exists()) return@withContext Result.success(emptyList())
            Result.success(
                parseGroupMessagesSnapshot(groupId, msgsSnap, deletedIds)
                    .filter { it.id != beforeMessageId }
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseGroupMessagesSnapshot(
        groupId: String,
        msgsSnap: com.google.firebase.database.DataSnapshot,
        deletedIds: Set<String>
    ): List<PrivateMessage> {
        val scope = TellmeCrypto.groupScope(groupId)
        return msgsSnap.children.mapNotNull { child ->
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
    }

    suspend fun sendGroupMessage(
        groupId: String,
        sender: TellmeUser,
        text: String,
        attachment: ChatAttachment? = null,
        replyToMessageId: String = "",
        replyToText: String = "",
        replyToSender: String = ""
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
                if (replyToMessageId.isNotBlank()) put("replyToMessageId", replyToMessageId)
                if (replyToText.isNotBlank()) put("replyToText", replyToText)
                if (replyToSender.isNotBlank()) put("replyToSender", replyToSender)
                if (attachment != null && attachment.type != AttachmentType.NONE) {
                    put("attachmentType", attachment.type.name)
                    put("attachmentName", attachment.fileName)
                    put("attachmentMime", attachment.mimeType)
                    put("attachmentData", attachment.dataBase64)
                    put("attachmentSize", attachment.sizeBytes)
                    put("durationSec", attachment.durationSec)
                    if (attachment.thumbnailBase64.isNotBlank()) put("thumbnailBase64", attachment.thumbnailBase64)
                    if (attachment.chunkCount > 0) put("chunkCount", attachment.chunkCount)
                    if (attachment.chunkRoomId.isNotBlank()) put("chunkRoomId", attachment.chunkRoomId)
                    if (attachment.chunkMsgId.isNotBlank()) put("chunkMsgId", attachment.chunkMsgId)
                    if (attachment.stickerId.isNotBlank()) put("stickerId", attachment.stickerId)
                    if (attachment.mediaUrl.isNotBlank()) put("mediaUrl", attachment.mediaUrl)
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

    // =====================================================================
    // EDIT MESSAGE (OWN TEXT MESSAGES — NO TIME LIMIT, REALTIME)
    // =====================================================================

    suspend fun editPrivateMessageText(
        myUid: String,
        friendUid: String,
        original: PrivateMessage,
        newText: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val cleanText = newText.trim()
            require(cleanText.isNotEmpty()) { "Pesan tidak boleh kosong" }
            val roomId = PinGenerator.buildPrivateRoomId(myUid, friendUid)
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val editedAt = serverNowMillis()
            val innerPayload = JSONObject().apply {
                put("senderUid", original.senderUid.ifBlank { myUid })
                put("senderName", original.senderName)
                put("text", cleanText)
                put("timestamp", original.timestampMillis)
                put("isEdited", true)
                put("editedAt", editedAt)
                if (original.replyToMessageId.isNotBlank()) put("replyToMessageId", original.replyToMessageId)
                if (original.replyToText.isNotBlank()) put("replyToText", original.replyToText)
                if (original.replyToSender.isNotBlank()) put("replyToSender", original.replyToSender)
            }.toString()
            val enc = TellmeCrypto.encryptText(innerPayload, TellmeCrypto.privateRoomScope(roomId))
            db.getReference("private_chat/$roomId/${original.id}").updateChildren(
                mapOf(
                    "enc" to enc,
                    "isEdited" to true,
                    "editedAt" to editedAt
                )
            ).awaitResult()
            Result.success(editedAt)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun editGroupMessageText(
        myUid: String,
        groupId: String,
        original: PrivateMessage,
        newText: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val cleanText = newText.trim()
            require(cleanText.isNotEmpty()) { "Pesan tidak boleh kosong" }
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val editedAt = serverNowMillis()
            val innerPayload = JSONObject().apply {
                put("senderUid", original.senderUid.ifBlank { myUid })
                put("senderName", original.senderName)
                put("text", cleanText)
                put("timestamp", original.timestampMillis)
                put("isEdited", true)
                put("editedAt", editedAt)
                if (original.replyToMessageId.isNotBlank()) put("replyToMessageId", original.replyToMessageId)
                if (original.replyToText.isNotBlank()) put("replyToText", original.replyToText)
                if (original.replyToSender.isNotBlank()) put("replyToSender", original.replyToSender)
            }.toString()
            val enc = TellmeCrypto.encryptText(innerPayload, TellmeCrypto.groupScope(groupId))
            db.getReference("group_chat/$groupId/${original.id}").updateChildren(
                mapOf(
                    "enc" to enc,
                    "isEdited" to true,
                    "editedAt" to editedAt
                )
            ).awaitResult()
            Result.success(editedAt)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =====================================================================
    // STREAMING CHUNKED VIDEO/MEDIA UPLOAD & ON-DEMAND DOWNLOAD (ZERO OOM!)
    // =====================================================================

    suspend fun uploadMediaFileChunked(
        roomId: String,
        msgId: String,
        file: java.io.File,
        startChunkIndex: Int = 0,
        isPaused: () -> Boolean = { false },
        onProgress: (percent: Int, uploadedChunks: Int, totalChunks: Int) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val fileSize = file.length()
            if (fileSize <= 0L) {
                return@withContext Result.failure(IllegalStateException("File video kosong"))
            }
            val chunkBytes = VideoCompressor.MAX_CHUNK_RAW_BYTES
            val totalChunks = ((fileSize + chunkBytes - 1L) / chunkBytes).toInt().coerceAtLeast(1)
            val baseRef = db.getReference("media_chunks/$roomId/$msgId")

            java.io.FileInputStream(file).use { input ->
                if (startChunkIndex > 0) {
                    val skipBytes = startChunkIndex.toLong() * chunkBytes.toLong()
                    var skipped = 0L
                    while (skipped < skipBytes) {
                        val s = input.skip(skipBytes - skipped)
                        if (s <= 0) break
                        skipped += s
                    }
                }
                val buf = ByteArray(chunkBytes)
                var chunkIdx = startChunkIndex
                while (chunkIdx < totalChunks) {
                    if (isPaused()) {
                        return@withContext Result.failure(IllegalStateException("PAUSED_AT:$chunkIdx"))
                    }
                    var readTotal = 0
                    while (readTotal < buf.size) {
                        val n = input.read(buf, readTotal, buf.size - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    if (readTotal <= 0) break
                    val encoded = android.util.Base64.encodeToString(buf, 0, readTotal, android.util.Base64.NO_WRAP)
                    baseRef.child(chunkIdx.toString()).setValue(encoded).awaitResult()
                    chunkIdx++
                    val pct = ((chunkIdx * 100f) / totalChunks.toFloat()).toInt().coerceIn(1, 100)
                    onProgress(pct, chunkIdx, totalChunks)
                }
            }
            Result.success(totalChunks)
        } catch (_: OutOfMemoryError) {
            System.gc()
            Result.failure(IllegalStateException("Memori hampir habis saat mengunggah video."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadChunkedMediaToCache(
        context: android.content.Context,
        roomId: String,
        msgId: String,
        chunkCount: Int,
        fileName: String,
        onProgress: (Int) -> Unit = {}
    ): Result<java.io.File> = withContext(Dispatchers.IO) {
        val ext = fileName.substringAfterLast('.', "mp4").ifBlank { "mp4" }
        val roomDir = TellmeMediaCacheManager.getRoomMediaCacheDir(context, roomId)
        val outFile = java.io.File(roomDir, "${msgId.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.$ext")
        if (outFile.exists() && outFile.length() > 0L) {
            outFile.setLastModified(System.currentTimeMillis())
            onProgress(100)
            return@withContext Result.success(outFile)
        }
        val tmpFile = java.io.File(roomDir, "${outFile.name}.part")
        try {
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val baseRef = db.getReference("media_chunks/$roomId/$msgId")
            val effectiveChunkCount = if (chunkCount > 0) {
                chunkCount
            } else {
                val metaSnap = baseRef.get().awaitResult()
                if (!metaSnap.exists() || metaSnap.childrenCount <= 0L) {
                    throw IllegalStateException("Video tidak ditemukan di server atau belum selesai diunggah.")
                }
                val keys = metaSnap.children.mapNotNull { it.key?.toIntOrNull() }.sorted()
                if (keys.isEmpty()) {
                    throw IllegalStateException("Data potongan video kosong di server.")
                }
                java.io.FileOutputStream(tmpFile).use { fos ->
                    keys.forEachIndexed { idx, chunkKey ->
                        val b64 = metaSnap.child(chunkKey.toString()).getValue(String::class.java).orEmpty()
                        if (b64.isBlank()) throw IllegalStateException("Potongan video #$chunkKey kosong")
                        val decoded = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        fos.write(decoded)
                        val pct = (((idx + 1) * 100f) / keys.size.toFloat()).toInt().coerceIn(1, 100)
                        onProgress(pct)
                    }
                    fos.flush()
                }
                if (tmpFile.length() <= 0L) {
                    throw IllegalStateException("File video hasil unduhan kosong.")
                }
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
                TellmeMediaCacheManager.evictToLimit(context)
                return@withContext Result.success(outFile)
            }
            java.io.FileOutputStream(tmpFile).use { fos ->
                for (i in 0 until effectiveChunkCount) {
                    val snap = baseRef.child(i.toString()).get().awaitResult()
                    val b64 = snap.getValue(String::class.java).orEmpty()
                    if (b64.isBlank()) {
                        throw IllegalStateException("Potongan video #$i tidak ditemukan")
                    }
                    val decoded = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    fos.write(decoded)
                    val pct = (((i + 1) * 100f) / effectiveChunkCount.coerceAtLeast(1).toFloat()).toInt().coerceIn(1, 100)
                    onProgress(pct)
                }
                fos.flush()
            }
            if (tmpFile.length() <= 0L) {
                throw IllegalStateException("File video hasil unduhan kosong.")
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            TellmeMediaCacheManager.evictToLimit(context)
            Result.success(outFile)
        } catch (_: OutOfMemoryError) {
            runCatching { tmpFile.delete() }
            System.gc()
            Result.failure(IllegalStateException("Memori hampir habis saat memutar video."))
        } catch (e: Exception) {
            runCatching { tmpFile.delete() }
            Result.failure(e)
        }
    }

    // =====================================================================
    // GROUP ADMIN PRIVILEGES & GROUP VOICE/VIDEO CONFERENCE SIGNALING
    // =====================================================================

    suspend fun toggleGroupAdmin(
        actorUid: String,
        group: TellmeGroup,
        targetUid: String,
        makeAdmin: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(group.isAdmin(actorUid)) { "Hanya admin grup yang dapat mengubah peran admin" }
            require(targetUid != group.creatorUid) { "Pembuat grup selalu menjadi admin" }
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val ref = db.getReference("groups/${group.groupId}/admins/$targetUid")
            if (makeAdmin) ref.setValue(true).awaitResult() else ref.removeValue().awaitResult()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeGroupMember(
        actorUid: String,
        group: TellmeGroup,
        targetUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(group.isAdmin(actorUid)) { "Hanya admin grup yang dapat mengeluarkan anggota" }
            require(targetUid != group.creatorUid) { "Pembuat grup tidak dapat dikeluarkan" }
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            coroutineScope {
                val j1 = async { db.getReference("groups/${group.groupId}/members/$targetUid").removeValue().awaitResult() }
                val j2 = async { db.getReference("groups/${group.groupId}/admins/$targetUid").removeValue().awaitResult() }
                val j3 = async { db.getReference("users/$targetUid/groups/${group.groupId}").removeValue().awaitResult() }
                j1.await(); j2.await(); j3.await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun joinGroupCall(
        groupId: String,
        user: TellmeUser,
        callType: VoipCallType
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val db = databaseOrNull()
                ?: return@withContext Result.failure(IllegalStateException("Firebase Database belum siap"))
            val pRef = db.getReference("group_calls/$groupId/participants/${user.uid}")
            pRef.setValue(
                mapOf(
                    "uid" to user.uid,
                    "name" to user.username.ifBlank { user.nama },
                    "foto" to user.foto,
                    "type" to callType.name,
                    "joinedAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()
            runCatching { pRef.onDisconnect().removeValue() }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveGroupCall(groupId: String, uid: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val db = databaseOrNull() ?: return@withContext Result.success(Unit)
            db.getReference("group_calls/$groupId/participants/$uid").removeValue().awaitResult()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeGroupCallParticipants(groupId: String): Flow<List<TellmeUser>> = callbackFlow {
        val db = databaseOrNull()
        if (db == null || groupId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val ref = db.getReference("group_calls/$groupId/participants")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val list = snapshot.children.mapNotNull { c ->
                    val uid = c.child("uid").getValue(String::class.java).orEmpty()
                    if (uid.isBlank()) return@mapNotNull null
                    TellmeUser(
                        uid = uid,
                        username = c.child("name").getValue(String::class.java).orEmpty(),
                        nama = c.child("name").getValue(String::class.java).orEmpty(),
                        foto = c.child("foto").getValue(String::class.java).orEmpty(),
                        isOnline = true
                    )
                }
                trySend(list)
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref.addValueEventListener(listener)
        awaitClose { runCatching { ref.removeEventListener(listener) } }
    }
}

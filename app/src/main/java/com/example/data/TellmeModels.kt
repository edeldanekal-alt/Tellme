package com.example.data

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TellmeUser(
    val uid: String = "",
    val username: String = "",
    val email: String = "",
    val nama: String = "",
    val foto: String = "",
    val pin: String = "",
    val createdAt: Long = 0L,
    val isOnline: Boolean = false,
    val stealthMode: Boolean = false,
    val lastSeen: Long = 0L,
    val statusText: String = "",
    val statusUpdatedAt: Long = 0L
) {
    val isVisibleOnline: Boolean
        get() = isOnline && !stealthMode
}

private val INDONESIAN_MONTHS_SHORT = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
)

fun formatLastSeenWhatsApp(
    isOnline: Boolean,
    lastSeenMillis: Long,
    stealthMode: Boolean = false,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (isOnline && !stealthMode) return "Online"
    if (lastSeenMillis <= 0L) return "Offline"

    val seenCal = java.util.Calendar.getInstance().apply { timeInMillis = lastSeenMillis }
    val nowCal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }

    val hour = seenCal.get(java.util.Calendar.HOUR_OF_DAY)
    val minute = seenCal.get(java.util.Calendar.MINUTE)
    val timeStr = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)

    val sameYear = seenCal.get(java.util.Calendar.YEAR) == nowCal.get(java.util.Calendar.YEAR)
    val seenDay = seenCal.get(java.util.Calendar.DAY_OF_YEAR)
    val nowDay = nowCal.get(java.util.Calendar.DAY_OF_YEAR)

    val yesterdayCal = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(java.util.Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = seenCal.get(java.util.Calendar.YEAR) == yesterdayCal.get(java.util.Calendar.YEAR) &&
        seenDay == yesterdayCal.get(java.util.Calendar.DAY_OF_YEAR)

    return when {
        sameYear && seenDay == nowDay -> "Terakhir dilihat hari ini pukul $timeStr"
        isYesterday -> "Terakhir dilihat kemarin pukul $timeStr"
        else -> {
            val day = seenCal.get(java.util.Calendar.DAY_OF_MONTH)
            val month = INDONESIAN_MONTHS_SHORT[seenCal.get(java.util.Calendar.MONTH).coerceIn(0, 11)]
            val year = seenCal.get(java.util.Calendar.YEAR)
            "Terakhir dilihat $day $month $year pukul $timeStr"
        }
    }
}

data class FriendRequest(
    val fromUid: String,
    val fromUsername: String,
    val fromNama: String,
    val fromFoto: String,
    val fromPin: String,
    val createdAt: Long = 0L
)

data class OutgoingFriendRequest(
    val toUid: String,
    val toUsername: String,
    val toNama: String = "",
    val toFoto: String = "",
    val toPin: String = "",
    val createdAt: Long = 0L
)

data class TellmeGroup(
    val groupId: String = "",
    val name: String = "",
    val creatorUid: String = "",
    val creatorName: String = "",
    val createdAt: Long = 0L,
    val memberUids: List<String> = emptyList(),
    val pendingInviteUids: List<String> = emptyList(),
    val memberProfiles: List<TellmeUser> = emptyList(),
    val adminUids: List<String> = emptyList()
) {
    fun isAdmin(uid: String): Boolean {
        val clean = uid.trim()
        return clean.isNotEmpty() && (clean == creatorUid || clean in adminUids)
    }
}

data class GroupInvite(
    val groupId: String = "",
    val groupName: String = "",
    val inviterUid: String = "",
    val inviterName: String = "",
    val createdAt: Long = 0L,
    val memberCount: Int = 1
)

enum class VoipCallType {
    AUDIO,
    VIDEO;

    companion object {
        fun fromWire(value: String?): VoipCallType {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: AUDIO
        }
    }
}

enum class VoipCallStatus {
    NONE,
    RINGING,
    CONNECTED,
    DECLINED,
    ENDED;

    companion object {
        fun fromWire(value: String?): VoipCallStatus {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

data class VoipCallSession(
    val callId: String = "",
    val roomId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerFoto: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleeFoto: String = "",
    val callType: VoipCallType = VoipCallType.AUDIO,
    val status: VoipCallStatus = VoipCallStatus.NONE,
    val createdAt: Long = 0L,
    val endReason: String = "",
    val isRinging: Boolean = false
) {
    fun peerUid(myUid: String): String =
        if (myUid.isNotBlank() && myUid == callerUid) calleeUid else callerUid

    fun peerName(myUid: String): String =
        if (myUid.isNotBlank() && myUid == callerUid) {
            calleeName.ifBlank { calleeUid }
        } else {
            callerName.ifBlank { callerUid }
        }

    fun peerFoto(myUid: String): String =
        if (myUid.isNotBlank() && myUid == callerUid) calleeFoto else callerFoto
}

enum class CallLogDirection {
    INCOMING,
    OUTGOING,
    MISSED;

    companion object {
        fun fromWire(value: String?): CallLogDirection {
            return entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: OUTGOING
        }
    }
}

data class CallLogEntry(
    val id: String = "",
    val peerUid: String = "",
    val peerName: String = "",
    val peerFoto: String = "",
    val callType: VoipCallType = VoipCallType.AUDIO,
    val direction: CallLogDirection = CallLogDirection.OUTGOING,
    val timestampMillis: Long = 0L,
    val durationSec: Int = 0
)

enum class MessageDeliveryState {
    PENDING,
    FAILED,
    SENT_OFFLINE_SINGLE,
    DELIVERED_DOUBLE_GRAY,
    READ_DOUBLE_BLUE
}

/**
 * Honest WhatsApp-style delivery state (backward-compatible with older APKs):
 * - FAILED: server rejected write or failed after retry
 * - PENDING: still queued locally / waiting for server ack (clock icon)
 * - SENT_OFFLINE_SINGLE: confirmed saved on Firebase server (1 gray tick)
 * - DELIVERED_DOUBLE_GRAY: recipient ACK (new or legacy format) OR fallback when recipient is
 *   online > 3s after send OR recipient was online (lastSeen >= messageTs) > 10s after send
 * - READ_DOUBLE_BLUE: recipient read ACK / lastRead >= messageTs (new or legacy format)
 */
fun resolveMessageDeliveryState(
    isPending: Boolean,
    messageTs: Long,
    recipientVisibleOnline: Boolean,
    recipientLastDeliveredTs: Long,
    recipientLastReadTs: Long,
    isFailed: Boolean = false,
    recipientLastSeenTs: Long = 0L,
    nowMillis: Long = System.currentTimeMillis(),
    onFallbackDelivered: (() -> Unit)? = null
): MessageDeliveryState {
    if (isFailed) return MessageDeliveryState.FAILED
    if (isPending) return MessageDeliveryState.PENDING
    val effectiveTs = if (messageTs > 0L) messageTs else 1L
    if (recipientLastReadTs > 0L && effectiveTs <= recipientLastReadTs) {
        return MessageDeliveryState.READ_DOUBLE_BLUE
    }
    if (recipientLastDeliveredTs > 0L && effectiveTs <= recipientLastDeliveredTs) {
        return MessageDeliveryState.DELIVERED_DOUBLE_GRAY
    }
    val ageMillis = (nowMillis - effectiveTs).coerceAtLeast(0L)
    if (recipientVisibleOnline && ageMillis >= 3_000L) {
        onFallbackDelivered?.invoke()
        return MessageDeliveryState.DELIVERED_DOUBLE_GRAY
    }
    if (recipientLastSeenTs > 0L && recipientLastSeenTs >= effectiveTs && ageMillis >= 10_000L) {
        onFallbackDelivered?.invoke()
        return MessageDeliveryState.DELIVERED_DOUBLE_GRAY
    }
    return MessageDeliveryState.SENT_OFFLINE_SINGLE
}

data class PrivateMessage(
    val id: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val timestampMillis: Long,
    val formattedTime: String,
    val isPending: Boolean = false,
    val isFailed: Boolean = false,
    val attachment: ChatAttachment? = null,
    val replyToMessageId: String = "",
    val replyToText: String = "",
    val replyToSender: String = "",
    val replyToStatusOwnerUid: String = "",
    val replyToStatusMediaType: String = "",
    val replyToStatusThumbUrl: String = "",
    val isEdited: Boolean = false,
    val editedAt: Long = 0L,
    val deliveryState: MessageDeliveryState = when {
        isFailed -> MessageDeliveryState.FAILED
        isPending -> MessageDeliveryState.PENDING
        else -> MessageDeliveryState.SENT_OFFLINE_SINGLE
    }
)

object PinGenerator {
    private const val LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val ALL_CHARS = LETTERS + DIGITS
    private val random = SecureRandom()

    fun generateSixCharPin(): String {
        val chars = CharArray(6)
        chars[0] = LETTERS[random.nextInt(LETTERS.length)]
        chars[1] = DIGITS[random.nextInt(DIGITS.length)]
        for (i in 2 until 6) {
            chars[i] = ALL_CHARS[random.nextInt(ALL_CHARS.length)]
        }
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    fun buildPrivateRoomId(uidA: String, uidB: String): String {
        return listOf(uidA.trim(), uidB.trim()).sorted().joinToString("_")
    }

    fun extractPeerUid(myUid: String, roomId: String): String? {
        val cleanMy = myUid.trim()
        val cleanRoom = roomId.trim()
        if (cleanMy.isEmpty() || cleanRoom.isEmpty()) return null
        return when {
            cleanRoom.startsWith("${cleanMy}_") ->
                cleanRoom.removePrefix("${cleanMy}_").takeIf { it.isNotBlank() && it != cleanMy }
            cleanRoom.endsWith("_${cleanMy}") ->
                cleanRoom.removeSuffix("_${cleanMy}").takeIf { it.isNotBlank() && it != cleanMy }
            else -> null
        }
    }
}

data class PrivateChatSnapshot(
    val messages: List<PrivateMessage>,
    val isFriendTyping: Boolean
)

fun resolveEnglishGreeting(
    hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
): String {
    return when (hourOfDay) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }
}

suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}

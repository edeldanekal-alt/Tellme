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
    val lastSeen: Long = 0L
) {
    val isVisibleOnline: Boolean
        get() = isOnline && !stealthMode
}

data class PrivateMessage(
    val id: String,
    val senderUid: String,
    val senderName: String,
    val text: String,
    val timestampMillis: Long,
    val formattedTime: String,
    val isPending: Boolean = false,
    val attachment: ChatAttachment? = null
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
        return listOf(uidA, uidB).sorted().joinToString("_")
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

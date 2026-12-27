package com.example.data

import java.util.Calendar
import java.util.Locale

enum class StatusMediaType {
    PHOTO,
    VIDEO,
    AUDIO;

    companion object {
        fun fromWire(raw: String?): StatusMediaType {
            return when {
                raw.equals("VIDEO", ignoreCase = true) -> VIDEO
                raw.equals("AUDIO", ignoreCase = true) -> AUDIO
                else -> PHOTO
            }
        }
    }
}

data class TellmeStatusItem(
    val statusId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerFoto: String = "",
    val mediaType: StatusMediaType = StatusMediaType.PHOTO,
    val mediaUrl: String = "",
    val caption: String = "",
    val musicUrl: String = "",
    val musicTitle: String = "",
    val fitMode: String = "FULL",
    val durationSec: Int = 6,
    val muteVideoAudio: Boolean = false,
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L
) {
    val hasMusic: Boolean
        get() = musicUrl.isNotBlank()

    val isCropMode: Boolean
        get() = fitMode.equals("CROP", ignoreCase = true)

    fun isActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val hasPayload = if (mediaType == StatusMediaType.AUDIO) {
            musicUrl.isNotBlank()
        } else {
            mediaUrl.isNotBlank() || musicUrl.isNotBlank()
        }
        if (!hasPayload) return false
        return expiresAt <= 0L || expiresAt > nowMillis
    }
}

data class UserStatusGroup(
    val ownerUid: String,
    val ownerName: String,
    val ownerFoto: String,
    val statuses: List<TellmeStatusItem>,
    val latestAt: Long,
    val hasUnviewed: Boolean
)

fun formatStatusTimeAgo(
    createdAtMillis: Long,
    nowMillis: Long = System.currentTimeMillis()
): String {
    if (createdAtMillis <= 0L) return "Baru saja"
    val diffMs = (nowMillis - createdAtMillis).coerceAtLeast(0L)
    val diffMin = diffMs / 60_000L
    if (diffMin < 1L) return "Baru saja"
    if (diffMin < 60L) return "$diffMin mnt lalu"

    val cal = Calendar.getInstance().apply { timeInMillis = createdAtMillis }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val timeStr = String.format(
        Locale.US,
        "%02d:%02d",
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE)
    )
    val sameYear = cal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    val isToday = sameYear && cal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = cal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)

    return when {
        isToday -> "Hari ini $timeStr"
        isYesterday -> "Kemarin $timeStr"
        else -> timeStr
    }
}

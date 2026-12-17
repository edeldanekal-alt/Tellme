package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FirebasePushIdDecoder {
    private const val PUSH_CHARS =
        "-0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz"
    private const val MIN_VALID_EPOCH_MS = 1_400_000_000_000L // May 2014

    fun decodeTimestamp(pushId: String): Long? {
        if (pushId.length < 8) return null
        var timestamp = 0L
        for (i in 0 until 8) {
            val idx = PUSH_CHARS.indexOf(pushId[i])
            if (idx == -1) return null
            timestamp = timestamp * 64L + idx.toLong()
        }
        return if (timestamp >= MIN_VALID_EPOCH_MS) timestamp else null
    }

    fun formatHourMinute(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }
}

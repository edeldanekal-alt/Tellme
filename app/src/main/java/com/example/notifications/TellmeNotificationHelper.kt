package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.R
import com.example.MainActivity
import com.example.data.TellmeRingtone

object TellmeNotificationHelper {

    const val CHAT_CHANNEL_ID = "chat_tellme"
    const val CHAT_CHANNEL_NAME = "Chat TellMe"

    private fun messageChannelIdFor(ringtone: TellmeRingtone): String =
        "tellme_messages_${ringtone.id}_v5"

    private fun friendRequestChannelIdFor(ringtone: TellmeRingtone): String =
        "tellme_friend_req_${ringtone.id}_v5"

    private fun callChannelIdFor(ringtone: TellmeRingtone): String =
        "tellme_voip_calls_${ringtone.id}_v5"

    fun ensureChannels(
        context: Context,
        messageRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
        callRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_CALL
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val msgSoundUri = TellmeSoundPlayer.ringtoneUri(context, messageRingtone)

            val existingChat = manager.getNotificationChannel(CHAT_CHANNEL_ID)
            if (existingChat == null) {
                val chatChannel = NotificationChannel(
                    CHAT_CHANNEL_ID,
                    CHAT_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_desc)
                    enableVibration(true)
                    enableLights(true)
                    vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
                    setSound(msgSoundUri, audioAttrs)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setShowBadge(true)
                }
                manager.createNotificationChannel(chatChannel)
            }

            val msgChannelId = messageChannelIdFor(messageRingtone)
            if (manager.getNotificationChannel(msgChannelId) == null) {
                val channel = NotificationChannel(
                    msgChannelId,
                    "${context.getString(R.string.notif_channel_name)} (${messageRingtone.label})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_desc)
                    enableVibration(true)
                    enableLights(true)
                    vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
                    setSound(msgSoundUri, audioAttrs)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }

            val reqChannelId = friendRequestChannelIdFor(messageRingtone)
            if (manager.getNotificationChannel(reqChannelId) == null) {
                val reqChannel = NotificationChannel(
                    reqChannelId,
                    "Permintaan Pertemanan (${messageRingtone.label})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi real-time permintaan & konfirmasi pertemanan"
                    enableVibration(true)
                    enableLights(true)
                    vibrationPattern = longArrayOf(0L, 200L, 120L, 200L)
                    setSound(msgSoundUri, audioAttrs)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setShowBadge(true)
                }
                manager.createNotificationChannel(reqChannel)
            }

            val callChannelId = callChannelIdFor(callRingtone)
            if (manager.getNotificationChannel(callChannelId) == null) {
                val callAudioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val callSoundUri = TellmeSoundPlayer.ringtoneUri(context, callRingtone)
                val callChannel = NotificationChannel(
                    callChannelId,
                    "Panggilan & Video Call Tellme (${callRingtone.label})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi panggilan suara dan video call masuk"
                    enableVibration(true)
                    enableLights(true)
                    vibrationPattern = longArrayOf(0L, 450L, 250L, 450L)
                    setSound(callSoundUri, callAudioAttrs)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setShowBadge(true)
                }
                manager.createNotificationChannel(callChannel)
            }
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    private fun pulseWakeLockForNotification(context: Context, durationMs: Long = 5_000L) {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            // SCREEN_BRIGHT_WAKE_LOCK + ACQUIRE_CAUSES_WAKEUP actually turns the display on from idle/lockscreen.
            val screenWl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "tellme:screen_wake_pulse"
            )
            screenWl.setReferenceCounted(false)
            screenWl.acquire(durationMs)
        }
    }

    fun showIncomingMessageNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int,
        ringtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
        silentInNotification: Boolean = false,
        chatId: String? = null,
        senderUid: String? = null,
        useTellmeChatChannel: Boolean = false
    ) {
        if (!canPostNotifications(context)) return

        ensureChannels(context, messageRingtone = ringtone)

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK
                if (!chatId.isNullOrBlank()) putExtra("chatId", chatId)
                if (!senderUid.isNullOrBlank()) putExtra("senderUid", senderUid)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val targetChannelId = if (useTellmeChatChannel) {
                CHAT_CHANNEL_ID
            } else {
                messageChannelIdFor(ringtone)
            }
            val builder = NotificationCompat.Builder(context, targetChannelId)
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setVibrate(longArrayOf(0L, 180L, 90L, 180L))
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val soundUri = TellmeSoundPlayer.ringtoneUri(context, ringtone)
            if (silentInNotification || soundUri == null) {
                builder.setSilent(true)
            } else {
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            }

            pulseWakeLockForNotification(context)
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun showIncomingFriendRequestNotification(
        context: Context,
        fromUsername: String,
        notificationId: Int,
        ringtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
        silentInNotification: Boolean = false
    ) {
        if (!canPostNotifications(context)) return

        ensureChannels(context, messageRingtone = ringtone)

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra("target_tab", "friends")
                putExtra("open_requests", true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val body = "$fromUsername ingin menambahkan Anda sebagai teman."
            val builder = NotificationCompat.Builder(context, friendRequestChannelIdFor(ringtone))
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle("Permintaan Pertemanan Baru")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setVibrate(longArrayOf(0L, 200L, 120L, 200L))
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val soundUri = TellmeSoundPlayer.ringtoneUri(context, ringtone)
            if (silentInNotification || soundUri == null) {
                builder.setSilent(true)
            } else {
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            }

            pulseWakeLockForNotification(context)
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun showFriendRequestConfirmedNotification(
        context: Context,
        friendUsername: String,
        notificationId: Int,
        ringtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
        silentInNotification: Boolean = false
    ) {
        if (!canPostNotifications(context)) return

        ensureChannels(context, messageRingtone = ringtone)

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra("target_tab", "friends")
                putExtra("open_requests", true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val body = "$friendUsername telah menyetujui permintaan pertemanan Anda."
            val builder = NotificationCompat.Builder(context, friendRequestChannelIdFor(ringtone))
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle("Permintaan Pertemanan Disetujui")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setVibrate(longArrayOf(0L, 200L, 120L, 200L))
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val soundUri = TellmeSoundPlayer.ringtoneUri(context, ringtone)
            if (silentInNotification || soundUri == null) {
                builder.setSilent(true)
            } else {
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            }

            pulseWakeLockForNotification(context)
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callerName: String,
        callRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_CALL,
        isVideoCall: Boolean = false,
        notificationId: Int = 9001,
        silentInNotification: Boolean = false,
        callId: String = ""
    ) {
        if (!canPostNotifications(context)) return
        if (callId.isNotBlank() && CallNotificationDismissReceiver.isDismissed(callId)) return

        ensureChannels(context, callRingtone = callRingtone)

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra("wake_for_call", true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val dismissIntent = Intent(context, CallNotificationDismissReceiver::class.java).apply {
                action = CallNotificationDismissReceiver.ACTION_DISMISS_CALL_NOTIF
                putExtra(CallNotificationDismissReceiver.EXTRA_CALL_ID, callId)
            }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 1,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (isVideoCall) "Video Call Masuk" else "Panggilan Suara Masuk"
            val subtitle = if (isVideoCall) {
                "$callerName mengundang Anda Video Call di Tellme"
            } else {
                "$callerName sedang menelepon Anda di Tellme"
            }

            val builder = NotificationCompat.Builder(context, callChannelIdFor(callRingtone))
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setVibrate(longArrayOf(0L, 450L, 250L, 450L))
                .setOngoing(false)
                .setAutoCancel(true)
                .setDeleteIntent(dismissPendingIntent)
                .setContentIntent(pendingIntent)
                .setFullScreenIntent(pendingIntent, true)

            val soundUri = TellmeSoundPlayer.ringtoneUri(context, callRingtone)
            if (silentInNotification || soundUri == null) {
                builder.setSilent(true)
            } else {
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            }

            pulseWakeLockForNotification(context, durationMs = 15_000L)
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
    }
}

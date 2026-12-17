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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.R
import com.example.MainActivity
import com.example.data.TellmeRingtone

object TellmeNotificationHelper {

    private fun messageChannelIdFor(ringtone: TellmeRingtone): String =
        "tellme_messages_${ringtone.id}_v3"

    private fun callChannelIdFor(ringtone: TellmeRingtone): String =
        "tellme_voip_calls_${ringtone.id}_v3"

    fun ensureChannels(
        context: Context,
        messageRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
        callRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_CALL
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            val msgChannelId = messageChannelIdFor(messageRingtone)
            if (manager.getNotificationChannel(msgChannelId) == null) {
                // Use USAGE_NOTIFICATION (API 21+) — USAGE_NOTIFICATION_COMMUNICATION_INSTANT is API 33+ and crashes Android 9-12!
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val soundUri = TellmeSoundPlayer.ringtoneUri(context, messageRingtone)
                val channel = NotificationChannel(
                    msgChannelId,
                    "${context.getString(R.string.notif_channel_name)} (${messageRingtone.label})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_desc)
                    enableVibration(true)
                    setSound(soundUri, audioAttrs)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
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
                    "Panggilan Suara Tellme (${callRingtone.label})",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi panggilan suara VoIP masuk"
                    enableVibration(true)
                    setSound(callSoundUri, callAudioAttrs)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(callChannel)
            }
        }
    }

    fun showIncomingMessageNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int,
        ringtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context, messageRingtone = ringtone)

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, messageChannelIdFor(ringtone))
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val soundUri = TellmeSoundPlayer.ringtoneUri(context, ringtone)
            if (soundUri != null) {
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            } else {
                builder.setSilent(true)
            }

            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callerName: String,
        callRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_CALL,
        notificationId: Int = 9001
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context, callRingtone = callRingtone)

        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, callChannelIdFor(callRingtone))
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle("Panggilan Suara Masuk")
                .setContentText("$callerName sedang memanggil Anda di Tellme")
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            val soundUri = TellmeSoundPlayer.ringtoneUri(context, callRingtone)
            if (soundUri != null) {
                builder.setSound(soundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            } else {
                builder.setSilent(true)
            }

            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
    }
}

package com.example.notifications

import android.util.Log
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Receives FCM HTTP v1 push notifications (dispatched by backend Cloud Function)
 * and keeps the device token registered at Realtime Database `/userTokens/{uid}`.
 * No Server Key is used or stored on the client.
 */
class TellmeFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        if (!uid.isNullOrBlank()) {
            serviceScope.launch {
                TellmeRepository().saveUserFcmToken(uid, token)
            }
        }
        Log.d("TellmeFCM", "FCM token refreshed (uidPresent=${!uid.isNullOrBlank()})")
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val notif = remoteMessage.notification

        val type = data["type"].orEmpty().ifBlank { "private_chat" }
        if (type != "private_chat") return

        val chatId = data["chatId"] ?: data["roomId"]
        val senderUid = data["senderUid"]
        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: notif?.title?.takeIf { it.isNotBlank() }
            ?: "Chat TellMe"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: notif?.body?.takeIf { it.isNotBlank() }
            ?: "Pesan baru masuk"

        val notifId = 2000 + (senderUid ?: chatId ?: title).hashCode()

        serviceScope.launch {
            val prefs = TellmePreferences(applicationContext)
            val ringtone = runCatching { prefs.selectedRingtoneFlow.firstOrNull() }.getOrNull()
                ?: TellmeRingtone.DEFAULT_MESSAGE

            TellmeNotificationHelper.showIncomingMessageNotification(
                context = applicationContext,
                title = title,
                body = body,
                notificationId = notifId,
                ringtone = ringtone,
                chatId = chatId,
                senderUid = senderUid,
                useTellmeChatChannel = true
            )
        }
    }
}

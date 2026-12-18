package com.example.notifications

import com.example.TellmeFirebaseBootstrap
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TellmeFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val uid = runCatching {
            TellmeFirebaseBootstrap.safeAuth(applicationContext)?.currentUser?.uid
        }.getOrNull().orEmpty()
        if (uid.isNotBlank() && token.isNotBlank()) {
            serviceScope.launch {
                TellmeRepository().syncProvidedFcmToken(uid, token)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"].orEmpty().lowercase()
        val title = data["title"] ?: message.notification?.title ?: "Tellme"
        val body = data["body"] ?: message.notification?.body ?: ""

        serviceScope.launch {
            val prefs = TellmePreferences(applicationContext)
            val msgTone = runCatching { prefs.selectedRingtoneFlow.first() }
                .getOrDefault(TellmeRingtone.DEFAULT_MESSAGE)
            val callTone = runCatching { prefs.selectedCallRingtoneFlow.first() }
                .getOrDefault(TellmeRingtone.DEFAULT_CALL)

            when (type) {
                "voice_call", "video_call", "call" -> {
                    val callerName = data["callerName"] ?: title
                    val isVideo = type == "video_call" ||
                        data["callType"].equals("VIDEO", ignoreCase = true)
                    TellmeNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        callerName = callerName,
                        callRingtone = callTone,
                        isVideoCall = isVideo
                    )
                }

                "friend_request" -> {
                    val fromUser = data["fromUsername"] ?: title
                    TellmeNotificationHelper.showIncomingFriendRequestNotification(
                        context = applicationContext,
                        fromUsername = fromUser,
                        notificationId = 3000 + fromUser.hashCode(),
                        ringtone = msgTone
                    )
                }

                "friend_confirmed" -> {
                    val friendUser = data["friendUsername"] ?: title
                    TellmeNotificationHelper.showFriendRequestConfirmedNotification(
                        context = applicationContext,
                        friendUsername = friendUser,
                        notificationId = 4000 + friendUser.hashCode(),
                        ringtone = msgTone
                    )
                }

                else -> {
                    if (body.isNotBlank() || title.isNotBlank()) {
                        TellmeNotificationHelper.showIncomingMessageNotification(
                            context = applicationContext,
                            title = title,
                            body = body.ifBlank { "Pesan baru masuk di Tellme" },
                            notificationId = 1500 + title.hashCode(),
                            ringtone = msgTone
                        )
                    }
                }
            }
        }
    }
}

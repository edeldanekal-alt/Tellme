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
 * Receives high-priority data-only FCM HTTP v1 push messages (for private chat,
 * incoming voice/video calls, and friend requests) and keeps the device token
 * registered at Realtime Database `/userTokens/{uid}`.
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

        Log.d("TellmeFCM", "onMessageReceived type=$type keys=${data.keys}")

        serviceScope.launch {
            val prefs = TellmePreferences(applicationContext)
            val vibrateEnabled = runCatching { prefs.vibrateEnabledFlow.firstOrNull() }.getOrNull() ?: true

            when (type) {
                "incoming_call" -> {
                    val callId = data["callId"].orEmpty()
                    val callerName = data["callerName"]?.takeIf { it.isNotBlank() }
                        ?: data["title"]?.takeIf { it.isNotBlank() }
                        ?: "Panggilan Masuk"
                    val isVideoCall = data["callType"].equals("VIDEO", ignoreCase = true) ||
                        data["isVideo"].equals("true", ignoreCase = true)
                    val callTone = runCatching { prefs.selectedCallRingtoneFlow.firstOrNull() }.getOrNull()
                        ?: TellmeRingtone.DEFAULT_CALL
                    val customCallPath = runCatching { prefs.getSelectedCustomCallRingtonePath() }.getOrNull()

                    TellmeNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        callerName = callerName,
                        callRingtone = callTone,
                        isVideoCall = isVideoCall,
                        silentInNotification = true,
                        callId = callId,
                        vibrateEnabled = vibrateEnabled
                    )
                    TellmeSoundPlayer.startCallRingTone(
                        context = applicationContext,
                        ringtone = callTone,
                        isIncoming = true,
                        customFilePath = customCallPath
                    )
                }

                "friend_request" -> {
                    val fromUsername = data["fromUsername"]?.takeIf { it.isNotBlank() }
                        ?: data["title"]?.takeIf { it.isNotBlank() }
                        ?: "Pengguna Tellme"
                    val fromUid = data["fromUid"].orEmpty()
                    val msgTone = runCatching { prefs.selectedRingtoneFlow.firstOrNull() }.getOrNull()
                        ?: TellmeRingtone.DEFAULT_MESSAGE

                    TellmeNotificationHelper.showIncomingFriendRequestNotification(
                        context = applicationContext,
                        fromUsername = fromUsername,
                        notificationId = 3000 + fromUid.ifBlank { fromUsername }.hashCode(),
                        ringtone = msgTone,
                        vibrateEnabled = vibrateEnabled
                    )
                }

                "private_chat" -> {
                    val chatId = data["chatId"] ?: data["roomId"]
                    val senderUid = data["senderUid"]
                    val timestamp = data["timestamp"]?.toLongOrNull() ?: 0L
                    val title = data["title"]?.takeIf { it.isNotBlank() }
                        ?: notif?.title?.takeIf { it.isNotBlank() }
                        ?: "Chat TellMe"
                    val body = data["body"]?.takeIf { it.isNotBlank() }
                        ?: notif?.body?.takeIf { it.isNotBlank() }
                        ?: "Pesan baru masuk"
                    val notifId = 2000 + (senderUid ?: chatId ?: title).hashCode()
                    val msgTone = runCatching { prefs.selectedRingtoneFlow.firstOrNull() }.getOrNull()
                        ?: TellmeRingtone.DEFAULT_MESSAGE

                    // Real server-verified delivered ACK from recipient device
                    val myUid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
                    if (!myUid.isNullOrBlank() && !senderUid.isNullOrBlank() && senderUid != myUid) {
                        val ackTs = if (timestamp > 0L) timestamp else System.currentTimeMillis()
                        launch {
                            runCatching {
                                TellmeRepository().markPrivateChatDelivered(myUid, senderUid, ackTs)
                            }.onFailure { err ->
                                Log.w("TellmeFCM", "markPrivateChatDelivered failed: ${err.message}")
                            }
                        }
                    }

                    val customMsgPath = runCatching { prefs.getSelectedCustomMessageRingtonePath() }.getOrNull()
                    TellmeNotificationHelper.showIncomingMessageNotification(
                        context = applicationContext,
                        title = title,
                        body = body,
                        notificationId = notifId,
                        ringtone = msgTone,
                        chatId = chatId,
                        senderUid = senderUid,
                        useTellmeChatChannel = true,
                        silentInNotification = !customMsgPath.isNullOrBlank(),
                        vibrateEnabled = vibrateEnabled
                    )
                    if (!customMsgPath.isNullOrBlank()) {
                        TellmeSoundPlayer.playIncomingMessageTone(
                            context = applicationContext,
                            ringtone = msgTone,
                            customFilePath = customMsgPath
                        )
                    }
                }
            }
        }
    }
}

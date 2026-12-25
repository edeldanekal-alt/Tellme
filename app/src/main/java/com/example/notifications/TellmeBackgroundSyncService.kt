package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.R
import com.example.MainActivity
import com.example.TellmeFirebaseBootstrap
import com.example.data.PinGenerator
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.example.data.VoipCallStatus
import com.example.data.VoipCallType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Play-Policy-compliant dataSync foreground service that keeps
 * Firebase RTDB listeners alive when the app is backgrounded or the phone is idle/screen-off,
 * so incoming messages, friend requests, and calls trigger notifications immediately.
 */
class TellmeBackgroundSyncService : Service() {

    companion object {
        private const val CHANNEL_ID = "tellme_bg_sync_v1"
        private const val NOTIF_ID = 8801
        const val ACTION_START = "com.aistudio.tellme.action.START_SYNC"
        const val ACTION_STOP = "com.aistudio.tellme.action.STOP_SYNC"
        private const val EXTRA_UID = "extra_uid"

        fun start(context: Context, uid: String) {
            if (uid.isBlank()) return
            runCatching {
                val intent = Intent(context, TellmeBackgroundSyncService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_UID, uid)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, TellmeBackgroundSyncService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { TellmeRepository() }
    private val preferences by lazy { TellmePreferences(applicationContext) }

    private var activeUid: String = ""
    private var listenersJob: Job? = null
    private val seenRequestIds = mutableSetOf<String>()
    private var initializedRequests = false
    private val seenMessageIdsByRoom = mutableMapOf<String, MutableSet<String>>()
    private val initializedRooms = mutableSetOf<String>()
    private var lastNotifiedCallId: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val uid = intent?.getStringExtra(EXTRA_UID)
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { TellmeFirebaseBootstrap.safeAuth(applicationContext)?.currentUser?.uid }.getOrNull().orEmpty()

        if (uid.isBlank()) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        promoteToForeground()

        if (activeUid != uid || listenersJob?.isActive != true) {
            activeUid = uid
            startBackgroundObservers(uid)
        }

        return START_STICKY
    }

    override fun onDestroy() {
        listenersJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.sync_service_channel_name),
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = getString(R.string.sync_service_channel_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_dove_logo)
            .setContentTitle(getString(R.string.sync_service_notif_title))
            .setContentText(getString(R.string.sync_service_notif_body))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    private fun startBackgroundObservers(uid: String) {
        listenersJob?.cancel()
        initializedRequests = false
        seenRequestIds.clear()
        initializedRooms.clear()
        seenMessageIdsByRoom.clear()

        listenersJob = serviceScope.launch {
            TellmeFirebaseBootstrap.ensureInitialized(applicationContext)

            // Sync server time offset so call & message freshness checks resist phone clock skew
            launch {
                repository.observeServerTimeOffset()
                    .catch { err -> Log.w("TellmeSync", "serverTimeOffset observer failed: ${err.message}") }
                    .collect { }
            }

            // Keep FCM token fresh while background service starts
            launch {
                repository.refreshAndSaveUserFcmToken(uid)
            }

            // Update lastSeen every 1 minute while app runs in background
            launch {
                while (isActive) {
                    delay(60_000L)
                    runCatching {
                        repository.touchPresenceLastSeen(uid, isOnline = false)
                    }
                }
            }

            // 1. Incoming calls while idle / screen off
            launch {
                repository.observeIncomingCall(uid)
                    .catch { err -> Log.e("TellmeSync", "observeIncomingCall failed: ${err.message}", err) }
                    .collect { call ->
                    if (call != null && call.status == VoipCallStatus.RINGING) {
                        if (call.callId != lastNotifiedCallId &&
                            !CallNotificationDismissReceiver.isDismissed(call.callId)
                        ) {
                            lastNotifiedCallId = call.callId
                            val callTone = runCatching { preferences.selectedCallRingtoneFlow.first() }
                                .getOrDefault(TellmeRingtone.DEFAULT_CALL)
                            val customCallPath = runCatching { preferences.getSelectedCustomCallRingtonePath() }.getOrNull()
                            val vibrate = runCatching { preferences.vibrateEnabledFlow.first() }.getOrDefault(true)
                            TellmeNotificationHelper.showIncomingCallNotification(
                                context = applicationContext,
                                callerName = call.callerName,
                                callRingtone = callTone,
                                isVideoCall = call.callType == VoipCallType.VIDEO,
                                silentInNotification = true,
                                callId = call.callId,
                                vibrateEnabled = vibrate
                            )
                            TellmeSoundPlayer.startCallRingTone(
                                context = applicationContext,
                                ringtone = callTone,
                                isIncoming = true,
                                customFilePath = customCallPath,
                                vibrateEnabled = vibrate
                            )
                        }
                    } else {
                        TellmeSoundPlayer.stopCallRingTone()
                        TellmeNotificationHelper.cancelNotification(applicationContext, 9001)
                        if (lastNotifiedCallId.isNotBlank()) {
                            CallNotificationDismissReceiver.clearDismissed(lastNotifiedCallId)
                            lastNotifiedCallId = ""
                        }
                    }
                }
            }

            // 2. Incoming friend requests while idle / screen off (ChildEventListener, zero .get() delay)
            launch {
                val startedAt = repository.serverNowMillis()
                repository.observeIncomingFriendRequestAdded(uid)
                    .catch { err -> Log.e("TellmeSync", "observeIncomingFriendRequestAdded failed: ${err.message}", err) }
                    .collect { req ->
                        val isNew = req.fromUid !in seenRequestIds && (req.createdAt <= 0L || req.createdAt >= startedAt - 60_000L)
                    if (seenRequestIds.add(req.fromUid) && isNew && initializedRequests) {
                        val msgTone = runCatching { preferences.selectedRingtoneFlow.first() }
                            .getOrDefault(TellmeRingtone.DEFAULT_MESSAGE)
                        val vibrate = runCatching { preferences.vibrateEnabledFlow.first() }.getOrDefault(true)
                        TellmeNotificationHelper.showIncomingFriendRequestNotification(
                            context = applicationContext,
                            fromUsername = req.fromUsername,
                            notificationId = 3000 + req.fromUid.hashCode(),
                            ringtone = msgTone,
                            vibrateEnabled = vibrate
                        )
                    }
                    initializedRequests = true
                }
            }

            // 3. Incoming private messages across all friends (ChildEventListener limitToLast(1), zero .get() delay)
            launch {
                val startedAt = repository.serverNowMillis()
                var activeRoomJobs = mapOf<String, Job>()
                repository.observeFriendsSignal(uid)
                    .catch { err -> Log.e("TellmeSync", "observeFriendsSignal failed: ${err.message}", err) }
                    .collect {
                        val friends = repository.fetchFriends(uid)
                            .onFailure { err -> Log.e("TellmeSync", "fetchFriends failed: ${err.message}", err) }
                            .getOrNull().orEmpty()
                        val desiredRooms = friends.associateBy { PinGenerator.buildPrivateRoomId(uid, it.uid) }

                        // Cancel removed rooms
                        activeRoomJobs.keys.filterNot { it in desiredRooms.keys }.forEach { removed ->
                            activeRoomJobs[removed]?.cancel()
                        }

                        val updatedJobs = activeRoomJobs.filterKeys { it in desiredRooms.keys }.toMutableMap()
                        desiredRooms.forEach { (roomId, friend) ->
                            if (roomId !in updatedJobs) {
                                updatedJobs[roomId] = launch {
                                    repository.observeLatestPrivateMessage(roomId)
                                        .catch { err -> Log.e("TellmeSync", "observeLatestPrivateMessage($roomId) failed: ${err.message}", err) }
                                        .collect { latest ->
                                            val seen = seenMessageIdsByRoom.getOrPut(roomId) { mutableSetOf() }
                                            val added = seen.add(latest.id)
                                            if (latest.senderUid != uid && latest.timestampMillis > 0L) {
                                                // Real recipient-side delivered ACK so sender sees Ceklis 2 honestly
                                                launch {
                                                    repository.markPrivateChatDelivered(uid, friend.uid, latest.timestampMillis)
                                                }
                                            }
                                            val isFresh = latest.timestampMillis >= startedAt - 60_000L
                                            if (added && isFresh && latest.senderUid != uid) {
                                                val msgTone = runCatching { preferences.selectedRingtoneFlow.first() }
                                                    .getOrDefault(TellmeRingtone.DEFAULT_MESSAGE)
                                                val customMsgPath = runCatching { preferences.getSelectedCustomMessageRingtonePath() }.getOrNull()
                                                val vibrate = runCatching { preferences.vibrateEnabledFlow.first() }.getOrDefault(true)
                                                val body = latest.text.ifBlank { "Pesan baru masuk" }
                                                TellmeNotificationHelper.showIncomingMessageNotification(
                                                    context = applicationContext,
                                                    title = "Pesan dari ${friend.username.ifBlank { friend.nama }}",
                                                    body = body,
                                                    notificationId = 2000 + friend.uid.hashCode(),
                                                    ringtone = msgTone,
                                                    chatId = roomId,
                                                    senderUid = friend.uid,
                                                    useTellmeChatChannel = true,
                                                    silentInNotification = !customMsgPath.isNullOrBlank(),
                                                    vibrateEnabled = vibrate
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
                        activeRoomJobs = updatedJobs
                    }
            }
        }
    }
}

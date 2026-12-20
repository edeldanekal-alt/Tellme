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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * App-scoped background transfer executor + foreground progress notification
 * so media uploads, voice notes, call hangup signaling, and Google Drive
 * Backup/Restore finish even when Tellme is minimized, closed, or lockscreened.
 */
class TellmeTransferService : Service() {

    companion object {
        private const val CHANNEL_ID = "tellme_transfers_v1"
        private const val NOTIF_ID = 8842
        private const val ACTION_REFRESH = "com.aistudio.tellme.action.TRANSFER_REFRESH"
        private const val ACTION_STOP = "com.aistudio.tellme.action.TRANSFER_STOP"

        val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val nextTaskId = AtomicInteger(1)
        private val activeTasks = ConcurrentHashMap<Int, TransferProgress>()

        @Volatile
        private var currentTitle: String = "Tellme"

        @Volatile
        private var currentDetail: String = "Memproses…"

        @Volatile
        private var currentPercent: Int = 0

        data class TransferProgress(
            val title: String,
            val detail: String,
            val percent: Int
        )

        fun launchTask(
            context: Context,
            title: String,
            initialDetail: String = "Menyiapkan…",
            block: suspend (updateProgress: (Float, String) -> Unit) -> Unit
        ) {
            val appCtx = context.applicationContext
            val taskId = nextTaskId.getAndIncrement()
            activeTasks[taskId] = TransferProgress(title = title, detail = initialDetail, percent = 0)
            refreshSnapshot()
            startOrUpdateService(appCtx)

            ioScope.launch {
                try {
                    block { fraction, detail ->
                        val pct = (fraction.coerceIn(0f, 1f) * 100f).toInt()
                        activeTasks[taskId] = TransferProgress(
                            title = title,
                            detail = detail.ifBlank { initialDetail },
                            percent = pct
                        )
                        refreshSnapshot()
                        updateNotificationDirectly(appCtx)
                    }
                } catch (e: Exception) {
                    Log.e("TellmeTransfer", "Task '$title' failed: ${e.message}", e)
                } finally {
                    activeTasks.remove(taskId)
                    if (activeTasks.isEmpty()) {
                        stopServiceSafely(appCtx)
                    } else {
                        refreshSnapshot()
                        updateNotificationDirectly(appCtx)
                    }
                }
            }
        }

        private fun refreshSnapshot() {
            val latest = activeTasks.values.lastOrNull() ?: return
            currentTitle = latest.title
            currentDetail = latest.detail
            currentPercent = latest.percent.coerceIn(0, 100)
        }

        private fun startOrUpdateService(appCtx: Context) {
            runCatching {
                val intent = Intent(appCtx, TellmeTransferService::class.java).apply {
                    action = ACTION_REFRESH
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.startService(intent)
                }
            }.onFailure { err ->
                Log.w("TellmeTransfer", "startForegroundService skipped: ${err.message}")
                updateNotificationDirectly(appCtx)
            }
        }

        private fun stopServiceSafely(appCtx: Context) {
            runCatching {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIF_ID)
            }
            runCatching {
                val intent = Intent(appCtx, TellmeTransferService::class.java).apply {
                    action = ACTION_STOP
                }
                appCtx.stopService(intent)
            }
        }

        private fun ensureChannel(context: Context): NotificationManager? {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                nm.getNotificationChannel(CHANNEL_ID) == null
            ) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Transfer & Backup Tellme",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progres unggah media, backup, dan restore di latar belakang"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
            return nm
        }

        private fun buildNotification(context: Context): android.app.Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                NOTIF_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pct = currentPercent.coerceIn(0, 100)
            val text = if (pct > 0) "$currentDetail ($pct%)" else currentDetail
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_dove_logo)
                .setContentTitle(currentTitle)
                .setContentText(text)
                .setProgress(100, pct, pct == 0)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pi)
                .build()
        }

        private fun updateNotificationDirectly(appCtx: Context) {
            if (activeTasks.isEmpty()) return
            runCatching {
                val nm = ensureChannel(appCtx) ?: return
                nm.notify(NOTIF_ID, buildNotification(appCtx))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || activeTasks.isEmpty()) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel(this)
        val notification = buildNotification(this)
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
        return START_NOT_STICKY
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
}

package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.TellmeFirebaseBootstrap
import com.example.data.TellmePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Automatically starts the lightweight Tellme background sync service after device reboot
 * or app update whenever a signed-in user session exists, so messages/calls arrive immediately.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                TellmeFirebaseBootstrap.ensureInitialized(appCtx)
                val prefs = TellmePreferences(appCtx)
                if (prefs.isExplicitlySignedOut()) return@launch
                val uid = runCatching {
                    TellmeFirebaseBootstrap.safeAuth(appCtx)?.currentUser?.uid
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: prefs.getLastActiveUid()
                if (uid.isNotBlank()) {
                    runCatching {
                        TellmeBackgroundSyncService.start(appCtx, uid)
                    }.onFailure { err ->
                        android.util.Log.w("TellmeBoot", "Background sync start skipped: ${err.message}")
                    }
                }
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }
}

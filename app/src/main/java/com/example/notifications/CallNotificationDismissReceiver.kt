package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Collections

/**
 * Handles swipe-dismissal of incoming voice/video call notifications so the ringtone stops
 * immediately and the same cancelled/dismissed call notification never reappears.
 */
class CallNotificationDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val callId = intent?.getStringExtra(EXTRA_CALL_ID).orEmpty()
        if (callId.isNotBlank()) {
            dismissedCallIds.add(callId)
        }
        TellmeSoundPlayer.stopCallRingTone()
        TellmeNotificationHelper.cancelNotification(context, 9001)
    }

    companion object {
        const val ACTION_DISMISS_CALL_NOTIF = "com.aistudio.tellme.kqmtxz.ACTION_DISMISS_CALL_NOTIF"
        const val EXTRA_CALL_ID = "extra_call_id"

        private val dismissedCallIds: MutableSet<String> =
            Collections.synchronizedSet(mutableSetOf<String>())

        fun isDismissed(callId: String): Boolean {
            return callId.isNotBlank() && dismissedCallIds.contains(callId)
        }

        fun clearDismissed(callId: String) {
            if (callId.isNotBlank()) dismissedCallIds.remove(callId)
        }
    }
}

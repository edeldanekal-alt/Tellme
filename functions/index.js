const { onValueCreated } = require("firebase-functions/v2/database");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();

/**
 * Helper to fetch receiver FCM token and prune invalid/stale tokens on error.
 */
async function sendHighPriorityDataPush(receiverUid, dataMap, ttlMs, contextLabel) {
  const tokenSnap = await admin
    .database()
    .ref(`userTokens/${receiverUid}`)
    .get();
  const token = tokenSnap.val();

  if (typeof token !== "string" || !token.trim()) {
    logger.info("Recipient has no registered FCM token", { receiverUid, contextLabel });
    return;
  }

  // Data-only high-priority payload ensures TellmeFirebaseMessagingService.onMessageReceived()
  // runs reliably even when the app is backgrounded or Doze/lockscreen is active.
  const payload = {
    token: token.trim(),
    android: {
      priority: "high",
      ttl: ttlMs,
    },
    data: Object.fromEntries(
      Object.entries(dataMap).map(([k, v]) => [k, String(v == null ? "" : v)])
    ),
  };

  try {
    const response = await admin.messaging().send(payload);
    logger.info("Sent FCM v1 data push", { contextLabel, receiverUid, response });
  } catch (error) {
    const code = error && error.code ? String(error.code) : "";
    if (
      code === "messaging/registration-token-not-registered" ||
      code === "messaging/invalid-registration-token"
    ) {
      await admin.database().ref(`userTokens/${receiverUid}`).remove();
      logger.info("Removed stale FCM token", { receiverUid, code });
    } else {
      logger.error("Failed to send FCM v1 data push", {
        contextLabel,
        receiverUid,
        error: String(error),
      });
    }
  }
}

/**
 * Triggers on every new entry in /fcm_outbox/{messageId} written when a user
 * sends a private chat message. Dispatches a high-priority data-only FCM HTTP v1
 * push to /userTokens/{receiverUid}, then deletes the outbox entry so plaintext
 * previews are never retained.
 */
exports.sendPrivateChatNotification = onValueCreated(
  {
    ref: "/fcm_outbox/{messageId}",
    region: "asia-southeast1",
    instance: "tellme-a51e3-default-rtdb",
  },
  async (event) => {
    const messageId = event.params.messageId;
    const data = event.data.val();
    const outboxRef = event.data.ref;

    try {
      if (!data || typeof data !== "object") {
        logger.warn("Ignoring invalid outbox payload", { messageId });
        return;
      }

      const receiverUid = String(data.receiverUid || "").trim();
      const senderUid = String(data.senderUid || "").trim();
      const roomId = String(data.roomId || "").trim();
      const senderName = String(data.senderName || "Chat TellMe").trim().slice(0, 80);
      const body = String(data.body || "Pesan baru masuk").trim().slice(0, 240);
      const timestamp = String(data.createdAt || Date.now());

      if (!receiverUid || !senderUid || receiverUid === senderUid) {
        return;
      }

      await sendHighPriorityDataPush(
        receiverUid,
        {
          type: "private_chat",
          chatId: roomId,
          roomId,
          senderUid,
          title: senderName,
          body,
          timestamp,
        },
        24 * 60 * 60 * 1000,
        `chat:${messageId}`
      );
    } finally {
      await outboxRef.remove().catch((err) => {
        logger.warn("Failed to remove fcm_outbox entry", { messageId, err: String(err) });
      });
    }
  }
);

/**
 * Triggers on every new VoIP call created at /voip_calls/{callId}.
 * Dispatches an urgent high-priority data-only FCM HTTP v1 wake push (45s TTL)
 * so the callee's device wakes and displays the incoming call screen even when killed.
 */
exports.sendIncomingCallNotification = onValueCreated(
  {
    ref: "/voip_calls/{callId}",
    region: "asia-southeast1",
    instance: "tellme-a51e3-default-rtdb",
  },
  async (event) => {
    const callId = event.params.callId;
    const call = event.data.val();
    if (!call || typeof call !== "object") {
      logger.warn("Ignoring invalid voip_calls payload", { callId });
      return;
    }

    const status = String(call.status || "").toUpperCase();
    const calleeUid = String(call.calleeUid || "").trim();
    const callerUid = String(call.callerUid || "").trim();
    const callerName = String(call.callerName || "Panggilan Masuk").trim().slice(0, 80);
    const callType = String(call.callType || "AUDIO").toUpperCase();

    if (status !== "RINGING" || !calleeUid || !callerUid || calleeUid === callerUid) {
      return;
    }

    await sendHighPriorityDataPush(
      calleeUid,
      {
        type: "incoming_call",
        callId,
        callerUid,
        callerName,
        callType,
        isVideo: callType === "VIDEO" ? "true" : "false",
      },
      45 * 1000,
      `call:${callId}`
    );
  }
);

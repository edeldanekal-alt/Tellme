const { onValueCreated } = require("firebase-functions/v2/database");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();

const CHAT_CHANNEL_ID = "chat_tellme";

/**
 * Triggers on every new entry in /fcm_outbox/{messageId} written when a user
 * sends a private chat message. Dispatches a high-priority heads-up / lockscreen
 * notification via FCM HTTP v1 (using Application Default Credentials — no Server Key
 * or client-side secret needed) to /userTokens/{receiverUid}, then deletes the outbox
 * entry so plaintext notification previews are never retained.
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

      if (!receiverUid || !senderUid || receiverUid === senderUid) {
        return;
      }

      const tokenSnap = await admin
        .database()
        .ref(`userTokens/${receiverUid}`)
        .get();
      const token = tokenSnap.val();

      if (typeof token !== "string" || !token.trim()) {
        logger.info("Recipient has no registered FCM token", { receiverUid, messageId });
        return;
      }

      const payload = {
        token: token.trim(),
        notification: {
          title: senderName,
          body,
        },
        android: {
          priority: "high",
          ttl: 24 * 60 * 60 * 1000,
          notification: {
            channelId: CHAT_CHANNEL_ID,
            sound: "default",
            priority: "max",
            visibility: "public",
            defaultSound: true,
            defaultVibrateTimings: true,
            icon: "ic_dove_logo",
          },
        },
        data: {
          type: "private_chat",
          chatId: roomId,
          roomId,
          senderUid,
          title: senderName,
          body,
        },
      };

      const response = await admin.messaging().send(payload);
      logger.info("Sent FCM v1 chat notification", { messageId, receiverUid, response });
    } catch (error) {
      const code = error && error.code ? String(error.code) : "";
      if (
        code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token"
      ) {
        const receiverUid = data && data.receiverUid ? String(data.receiverUid).trim() : "";
        if (receiverUid) {
          await admin.database().ref(`userTokens/${receiverUid}`).remove();
          logger.info("Removed stale FCM token", { receiverUid, code });
        }
      } else {
        logger.error("Failed to send FCM v1 chat notification", { messageId, error: String(error) });
      }
    } finally {
      // Remove transient outbox item right after processing.
      await outboxRef.remove().catch((err) => {
        logger.warn("Failed to remove fcm_outbox entry", { messageId, err: String(err) });
      });
    }
  }
);

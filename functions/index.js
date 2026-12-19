const { onValueCreated } = require("firebase-functions/v2/database");
const { onRequest } = require("firebase-functions/v2/https");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();

const CHAT_CHANNEL_ID = "chat_tellme";
const DEFAULT_GEMINI_MODEL = "gemini-1.5-flash";
const FALLBACK_GEMINI_MODEL = "gemini-2.0-flash";
const REMOTE_CONFIG_CACHE_MS = 60_000;
const GEMINI_FETCH_TIMEOUT_MS = 25_000;

let cachedRemoteConfig = { fetchedAt: 0, model: DEFAULT_GEMINI_MODEL, apiKey: "" };

async function loadServerGeminiConfig() {
  const now = Date.now();
  if (now - cachedRemoteConfig.fetchedAt < REMOTE_CONFIG_CACHE_MS) {
    return {
      model: cachedRemoteConfig.model || DEFAULT_GEMINI_MODEL,
      apiKey: process.env.GEMINI_API_KEY || cachedRemoteConfig.apiKey || "",
    };
  }

  let model = process.env.GEMINI_MODEL || DEFAULT_GEMINI_MODEL;
  let apiKey = process.env.GEMINI_API_KEY || "";

  try {
    const template = await admin.remoteConfig().getTemplate();
    const params = (template && template.parameters) || {};
    const rcModel = params.gemini_model && params.gemini_model.defaultValue && params.gemini_model.defaultValue.value;
    const rcKey = params.gemini_api_key && params.gemini_api_key.defaultValue && params.gemini_api_key.defaultValue.value;

    if (typeof rcModel === "string" && rcModel.trim()) {
      model = rcModel.trim();
    }
    if (!apiKey && typeof rcKey === "string" && rcKey.trim()) {
      apiKey = rcKey.trim();
    }
  } catch (err) {
    logger.warn("Could not read Firebase Remote Config template; using env/defaults", {
      error: String(err),
    });
  }

  cachedRemoteConfig = { fetchedAt: now, model, apiKey };
  return { model, apiKey };
}

async function requestGoogleAiStudio(model, apiKey, prompt, history) {
  const contents = [];
  if (Array.isArray(history)) {
    for (const item of history.slice(-20)) {
      if (!item || typeof item.text !== "string" || !item.text.trim()) continue;
      contents.push({
        role: item.role === "model" ? "model" : "user",
        parts: [{ text: item.text.trim().slice(0, 4000) }],
      });
    }
  }
  contents.push({
    role: "user",
    parts: [{ text: prompt.slice(0, 4000) }],
  });

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), GEMINI_FETCH_TIMEOUT_MS);

  try {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
      model
    )}:generateContent?key=${encodeURIComponent(apiKey)}`;
    const res = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      signal: controller.signal,
      body: JSON.stringify({
        systemInstruction: {
          parts: [
            {
              text: "You are a helpful, concise, and friendly AI assistant integrated inside the Tellme messaging app. Always reply in the same language the user writes in (Indonesian if they write in Indonesian, English if in English, etc.).",
            },
          ],
        },
        contents,
      }),
    });

    const data = await res.json().catch(() => ({}));
    return { status: res.status, ok: res.ok, data };
  } finally {
    clearTimeout(timer);
  }
}

/**
 * HTTPS endpoint calling Direct Google AI Studio API with ZERO App Check requirement.
 * Requires a valid Firebase Auth ID token in `Authorization: Bearer <idToken>`.
 * Reads `gemini_model` (default "gemini-1.5-flash") and `gemini_api_key` from
 * server environment / Firebase Remote Config so both can be changed without rebuilding the APK.
 */
exports.askGemini = onRequest(
  {
    region: "asia-southeast1",
    timeoutSeconds: 30,
    enforceAppCheck: false,
    cors: false,
  },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ error: "Method Not Allowed" });
      return;
    }

    // Verify Firebase Auth ID token (no App Check required).
    const authHeader = String(req.headers.authorization || "");
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match || !match[1]) {
      res.status(401).json({ error: "Missing Authorization Bearer token" });
      return;
    }
    try {
      await admin.auth().verifyIdToken(match[1].trim());
    } catch (err) {
      logger.warn("Invalid Firebase Auth token on askGemini", { error: String(err) });
      res.status(401).json({ error: "Invalid Authorization token" });
      return;
    }

    const prompt = String((req.body && req.body.prompt) || "").trim();
    const history = (req.body && req.body.history) || [];
    if (!prompt) {
      res.status(400).json({ error: "Prompt is required" });
      return;
    }

    const { model: initialModel, apiKey } = await loadServerGeminiConfig();
    if (!apiKey) {
      logger.error("GEMINI_API_KEY is not configured on server or Remote Config");
      res.status(503).json({ error: "AI service not configured" });
      return;
    }

    try {
      let modelUsed = initialModel;
      let result = await requestGoogleAiStudio(modelUsed, apiKey, prompt, history);

      // Automatic fallback when the configured model returns HTTP 404.
      if (result.status === 404 && modelUsed !== FALLBACK_GEMINI_MODEL) {
        logger.warn("Gemini model returned 404; retrying fallback model", {
          failedModel: modelUsed,
          fallbackModel: FALLBACK_GEMINI_MODEL,
        });
        modelUsed = FALLBACK_GEMINI_MODEL;
        result = await requestGoogleAiStudio(modelUsed, apiKey, prompt, history);
      }

      if (!result.ok) {
        logger.error("Google AI Studio API error", {
          status: result.status,
          modelUsed,
          error: result.data && result.data.error ? result.data.error.message : "unknown",
        });
        res.status(502).json({ error: "Upstream AI error", status: result.status });
        return;
      }

      const candidates = (result.data && result.data.candidates) || [];
      const parts =
        (candidates[0] && candidates[0].content && candidates[0].content.parts) || [];
      const text = parts
        .map((p) => (p && typeof p.text === "string" ? p.text : ""))
        .join("")
        .trim();

      if (!text) {
        res.status(502).json({ error: "Empty response from AI" });
        return;
      }

      res.status(200).json({ text, modelUsed });
    } catch (err) {
      logger.error("askGemini execution error", { error: String(err) });
      res.status(504).json({ error: "AI request failed or timed out" });
    }
  }
);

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
      await outboxRef.remove().catch((err) => {
        logger.warn("Failed to remove fcm_outbox entry", { messageId, err: String(err) });
      });
    }
  }
);

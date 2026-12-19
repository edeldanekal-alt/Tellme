package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.tellme.kqmtxz.BuildConfig
import com.example.data.TellmeDatabase
import com.example.data.awaitResult
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "AskGeminiViewModel"
private const val GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
private const val SYSTEM_PROMPT =
    "You are a helpful, concise, and friendly AI assistant integrated inside the Tellme messaging app. " +
        "Always reply in the same language the user writes in (Indonesian if they write in Indonesian, English if in English, etc.)."
private val PREFERRED_GEMINI_MODELS = listOf(
    "gemini-2.5-flash",
    "gemini-2.0-flash",
    "gemini-1.5-flash"
)
private const val REQUEST_TIMEOUT_MS = 30_000L
private const val MAX_ATTEMPTS = 2 // 1 initial attempt + 1 retry
private const val RTDB_READ_TIMEOUT_MS = 10_000L
private const val RTDB_WRITE_TIMEOUT_MS = 8_000L
private const val MAX_TITLE_LENGTH = 44
private const val MAX_PREVIEW_LENGTH = 72
private const val FRIENDLY_AI_ERROR_MESSAGE = "Maaf, AI lagi gangguan, coba lagi sebentar ya."

data class GeminiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isFromUser: Boolean,
    val text: String,
    val timestamp: Long = 0L,
    val isStreaming: Boolean = false
)

data class GeminiChatSummary(
    val chatId: String,
    val title: String,
    val updatedAt: Long,
    val lastMessagePreview: String
)

sealed interface GeminiChatUiStatus {
    data object Idle : GeminiChatUiStatus
    data object Loading : GeminiChatUiStatus
    data object Streaming : GeminiChatUiStatus
    data class Error(
        val message: String
    ) : GeminiChatUiStatus
}

data class AskGeminiUiState(
    val activeChatId: String? = null,
    val messages: List<GeminiChatMessage> = emptyList(),
    val chatSummaries: List<GeminiChatSummary> = emptyList(),
    val input: String = "",
    val isLoadingHistory: Boolean = false,
    val showHistorySheet: Boolean = false,
    val status: GeminiChatUiStatus = GeminiChatUiStatus.Idle
)

/**
 * Sends Gemini prompts directly to the Google AI Studio REST API using BuildConfig.GEMINI_API_KEY.
 * Does not depend on Firebase Functions, Firebase AI Logic, or App Check.
 */
class AskGeminiViewModel(application: Application) : AndroidViewModel(application) {

    @Volatile
    private var cachedWorkingModel: String? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val cachedMessagesByChat = mutableMapOf<String, List<GeminiChatMessage>>()
    private var activeRequestJob: Job? = null
    private var activeUserId: String? = null
    private var chatsListenerRef: DatabaseReference? = null
    private var chatsValueListener: ValueEventListener? = null
    private var historyLoadTimeoutJob: Job? = null
    private var hasSelectedInitialChat = false

    private val _uiState = MutableStateFlow(AskGeminiUiState())
    val uiState: StateFlow<AskGeminiUiState> = _uiState.asStateFlow()

    private fun chatsRefFor(uid: String): DatabaseReference? =
        TellmeDatabase.dbOrNull()?.getReference("users/$uid/gemini_chats")

    private fun buildChatTitle(rawText: String): String {
        val singleLine = rawText.replace(Regex("\\s+"), " ").trim()
        return if (singleLine.length <= MAX_TITLE_LENGTH) {
            singleLine
        } else {
            singleLine.take(MAX_TITLE_LENGTH - 1).trimEnd() + "…"
        }
    }

    private fun buildPreview(rawText: String): String {
        val singleLine = rawText.replace(Regex("\\s+"), " ").trim()
        return if (singleLine.length <= MAX_PREVIEW_LENGTH) {
            singleLine
        } else {
            singleLine.take(MAX_PREVIEW_LENGTH - 1).trimEnd() + "…"
        }
    }

    private fun parseMessagesSnapshot(messagesSnapshot: DataSnapshot): List<GeminiChatMessage> {
        val list = mutableListOf<GeminiChatMessage>()
        for (child in messagesSnapshot.children) {
            val id = child.key.orEmpty().ifBlank { UUID.randomUUID().toString() }
            val role = child.child("role").getValue(String::class.java).orEmpty().lowercase()
            val text = child.child("text").getValue(String::class.java).orEmpty()
            val timestamp = readLong(child.child("timestamp").value)
            if (text.isBlank()) continue
            list.add(
                GeminiChatMessage(
                    id = id,
                    isFromUser = role == "user",
                    text = text,
                    timestamp = timestamp,
                    isStreaming = false
                )
            )
        }
        return list.sortedWith(compareBy<GeminiChatMessage> { it.timestamp }.thenBy { it.id })
    }

    private fun readLong(raw: Any?): Long = when (raw) {
        is Long -> raw
        is Int -> raw.toLong()
        is Double -> raw.toLong()
        is String -> raw.toLongOrNull() ?: 0L
        else -> 0L
    }

    private fun detachChatsListener() {
        historyLoadTimeoutJob?.cancel()
        historyLoadTimeoutJob = null
        val ref = chatsListenerRef
        val listener = chatsValueListener
        if (ref != null && listener != null) {
            ref.removeEventListener(listener)
        }
        chatsListenerRef = null
        chatsValueListener = null
    }

    fun bindUser(uid: String?) {
        val normalizedUid = uid?.trim().orEmpty()
        if (activeUserId == normalizedUid && (normalizedUid.isBlank() || chatsValueListener != null)) {
            return
        }
        detachChatsListener()
        activeRequestJob?.cancel()
        activeRequestJob = null
        activeUserId = normalizedUid
        hasSelectedInitialChat = false
        cachedMessagesByChat.clear()

        if (normalizedUid.isBlank()) {
            _uiState.value = AskGeminiUiState()
            return
        }

        val ref = chatsRefFor(normalizedUid)
        if (ref == null) {
            _uiState.value = AskGeminiUiState(isLoadingHistory = false)
            return
        }

        runCatching { ref.keepSynced(true) }
        _uiState.value = AskGeminiUiState(isLoadingHistory = true)

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (activeUserId != normalizedUid) return

                val summaries = mutableListOf<GeminiChatSummary>()
                val newCache = mutableMapOf<String, List<GeminiChatMessage>>()

                for (chatNode in snapshot.children) {
                    val chatId = chatNode.key.orEmpty()
                    if (chatId.isBlank()) continue
                    val parsedMessages = parseMessagesSnapshot(chatNode.child("messages"))
                    newCache[chatId] = parsedMessages

                    val rawTitle = chatNode.child("title").getValue(String::class.java).orEmpty().trim()
                    val fallbackTitle = parsedMessages.firstOrNull { it.isFromUser }?.text
                        ?: parsedMessages.firstOrNull()?.text
                        ?: "Gemini Chat"
                    val title = if (rawTitle.isNotBlank()) rawTitle else buildChatTitle(fallbackTitle)

                    val rawUpdatedAt = readLong(chatNode.child("updatedAt").value)
                    val updatedAt = if (rawUpdatedAt > 0L) rawUpdatedAt
                    else parsedMessages.maxOfOrNull { it.timestamp } ?: 0L

                    val lastPreview = parsedMessages.lastOrNull()?.text?.let { buildPreview(it) }.orEmpty()

                    summaries.add(
                        GeminiChatSummary(
                            chatId = chatId,
                            title = title,
                            updatedAt = updatedAt,
                            lastMessagePreview = lastPreview
                        )
                    )
                }

                summaries.sortByDescending { it.updatedAt }
                cachedMessagesByChat.clear()
                cachedMessagesByChat.putAll(newCache)

                val currentState = _uiState.value
                val isBusy = activeRequestJob != null ||
                    currentState.status is GeminiChatUiStatus.Loading ||
                    currentState.status is GeminiChatUiStatus.Streaming

                if (!hasSelectedInitialChat) {
                    hasSelectedInitialChat = true
                    val latestChat = summaries.firstOrNull()
                    if (latestChat != null) {
                        val latestMessages = newCache[latestChat.chatId].orEmpty()
                        _uiState.update { state ->
                            state.copy(
                                activeChatId = latestChat.chatId,
                                messages = latestMessages,
                                chatSummaries = summaries,
                                isLoadingHistory = false
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                activeChatId = null,
                                messages = emptyList(),
                                chatSummaries = summaries,
                                isLoadingHistory = false
                            )
                        }
                    }
                    return
                }

                val activeId = currentState.activeChatId
                if (activeId != null && !newCache.containsKey(activeId) && !isBusy) {
                    val fallback = summaries.firstOrNull()
                    val fallbackMessages = if (fallback != null) newCache[fallback.chatId].orEmpty() else emptyList()
                    _uiState.update { state ->
                        state.copy(
                            activeChatId = fallback?.chatId,
                            messages = fallbackMessages,
                            chatSummaries = summaries,
                            isLoadingHistory = false
                        )
                    }
                    return
                }

                if (activeId != null && !isBusy) {
                    val syncedMessages = newCache[activeId].orEmpty()
                    val localErrorBubbles = currentState.messages.filter { it.id.startsWith("local_err_") }
                    _uiState.update { state ->
                        state.copy(
                            messages = syncedMessages + localErrorBubbles,
                            chatSummaries = summaries,
                            isLoadingHistory = false
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            chatSummaries = summaries,
                            isLoadingHistory = false
                        )
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                if (activeUserId != normalizedUid) return
                Log.e(TAG, "Failed to listen to Gemini chats: ${error.message}", error.toException())
                _uiState.update { state ->
                    state.copy(isLoadingHistory = false)
                }
            }
        }

        chatsListenerRef = ref
        chatsValueListener = listener
        ref.addValueEventListener(listener)
        historyLoadTimeoutJob?.cancel()
        historyLoadTimeoutJob = viewModelScope.launch {
            delay(RTDB_READ_TIMEOUT_MS)
            if (activeUserId == normalizedUid && _uiState.value.isLoadingHistory) {
                Log.w(TAG, "Gemini chat history load timed out after ${RTDB_READ_TIMEOUT_MS}ms")
                _uiState.update { state ->
                    if (state.isLoadingHistory) state.copy(isLoadingHistory = false) else state
                }
            }
        }
    }

    override fun onCleared() {
        detachChatsListener()
        activeRequestJob?.cancel()
        super.onCleared()
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(input = value) }
    }

    fun dismissError() {
        _uiState.update {
            if (it.status is GeminiChatUiStatus.Error) it.copy(status = GeminiChatUiStatus.Idle) else it
        }
    }

    fun openHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = true) }
    }

    fun dismissHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = false) }
    }

    fun startNewChat() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        hasSelectedInitialChat = true
        _uiState.update { state ->
            state.copy(
                activeChatId = null,
                messages = emptyList(),
                input = "",
                isLoadingHistory = false,
                showHistorySheet = false,
                status = GeminiChatUiStatus.Idle
            )
        }
    }

    fun openChat(chatId: String) {
        val uid = activeUserId.orEmpty()
        if (uid.isBlank() || chatId.isBlank()) return
        activeRequestJob?.cancel()
        activeRequestJob = null
        hasSelectedInitialChat = true

        val cached = cachedMessagesByChat[chatId]
        if (cached != null) {
            _uiState.update { state ->
                state.copy(
                    activeChatId = chatId,
                    messages = cached,
                    input = "",
                    isLoadingHistory = false,
                    showHistorySheet = false,
                    status = GeminiChatUiStatus.Idle
                )
            }
            return
        }

        val chatMessagesRef = chatsRefFor(uid)?.child(chatId)?.child("messages")
        if (chatMessagesRef == null) {
            _uiState.update { it.copy(showHistorySheet = false, isLoadingHistory = false) }
            return
        }

        _uiState.update { state ->
            state.copy(
                activeChatId = chatId,
                messages = emptyList(),
                isLoadingHistory = true,
                showHistorySheet = false,
                status = GeminiChatUiStatus.Idle
            )
        }

        viewModelScope.launch {
            runCatching {
                val snapshot = withTimeout(RTDB_READ_TIMEOUT_MS) {
                    chatMessagesRef.get().awaitResult()
                }
                parseMessagesSnapshot(snapshot)
            }.onSuccess { loaded ->
                if (activeUserId != uid || _uiState.value.activeChatId != chatId) return@onSuccess
                cachedMessagesByChat[chatId] = loaded
                _uiState.update { state ->
                    state.copy(
                        messages = loaded,
                        isLoadingHistory = false
                    )
                }
            }.onFailure { err ->
                if (activeUserId != uid || _uiState.value.activeChatId != chatId) return@onFailure
                Log.e(TAG, "Failed to load chat $chatId", err)
                _uiState.update { state ->
                    state.copy(isLoadingHistory = false)
                }
            }
        }
    }

    fun deleteChat(chatId: String) {
        val uid = activeUserId.orEmpty()
        if (uid.isBlank() || chatId.isBlank()) return
        val ref = chatsRefFor(uid)?.child(chatId) ?: return

        val deletingActive = _uiState.value.activeChatId == chatId
        if (deletingActive) {
            activeRequestJob?.cancel()
            activeRequestJob = null
        }

        viewModelScope.launch {
            runCatching {
                ref.removeValue().awaitResult()
            }.onSuccess {
                cachedMessagesByChat.remove(chatId)
                val remainingSummaries = _uiState.value.chatSummaries.filterNot { it.chatId == chatId }
                if (deletingActive) {
                    val nextChat = remainingSummaries.firstOrNull()
                    val nextMessages = if (nextChat != null) cachedMessagesByChat[nextChat.chatId].orEmpty() else emptyList()
                    _uiState.update { state ->
                        state.copy(
                            activeChatId = nextChat?.chatId,
                            messages = nextMessages,
                            chatSummaries = remainingSummaries,
                            isLoadingHistory = false,
                            status = GeminiChatUiStatus.Idle
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(chatSummaries = remainingSummaries)
                    }
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed to delete Gemini chat $chatId", err)
            }
        }
    }

    fun clearConversation() {
        val activeId = _uiState.value.activeChatId
        if (activeId != null) {
            deleteChat(activeId)
        } else {
            startNewChat()
        }
    }

    private fun getConfiguredApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isBlank() || key == "YOUR_GEMINI_API_KEY" || key == "GEMINI_API_KEY_DEFAULT_VALUE") {
            throw IllegalStateException("GEMINI_API_KEY is not configured in BuildConfig")
        }
        return key
    }

    private fun buildGeminiRequestBody(
        prompt: String,
        historySnapshot: List<GeminiChatMessage>
    ): String {
        val turns = mutableListOf<Pair<String, String>>()
        historySnapshot
            .filter { !it.isStreaming && it.text.isNotBlank() && !it.id.startsWith("local_err_") }
            .takeLast(20)
            .forEach { msg ->
                val role = if (msg.isFromUser) "user" else "model"
                val cleanText = msg.text.trim().take(4000)
                if (cleanText.isNotBlank()) {
                    if (turns.isEmpty() && role == "model") return@forEach
                    val prev = turns.lastOrNull()
                    if (prev != null && prev.first == role) {
                        turns[turns.lastIndex] = role to "${prev.second}\n$cleanText"
                    } else {
                        turns.add(role to cleanText)
                    }
                }
            }

        val cleanPrompt = prompt.trim().take(4000)
        val last = turns.lastOrNull()
        if (last != null && last.first == "user") {
            turns[turns.lastIndex] = "user" to "${last.second}\n$cleanPrompt"
        } else {
            turns.add("user" to cleanPrompt)
        }

        val contentsArray = JSONArray()
        for ((role, text) in turns) {
            contentsArray.put(
                JSONObject().apply {
                    put("role", role)
                    put(
                        "parts",
                        JSONArray().put(JSONObject().apply { put("text", text) })
                    )
                }
            )
        }

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().apply { put("text", SYSTEM_PROMPT) }))
                }
            )
            put("contents", contentsArray)
        }.toString()
    }

    private fun extractReplyText(responseText: String): String {
        val root = JSONObject(responseText)
        val candidates = root.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val builder = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val chunk = part.optString("text")
            if (chunk.isNotEmpty()) {
                builder.append(chunk)
            }
        }
        return builder.toString().trim()
    }

    private fun callModelOnce(model: String, apiKey: String, bodyJson: String): Pair<Int, String> {
        val url = "$GEMINI_API_BASE_URL/models/$model:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            return response.code to response.body?.string().orEmpty()
        }
    }

    private fun discoverAvailableFlashModel(apiKey: String): String? {
        val request = Request.Builder()
            .url("$GEMINI_API_BASE_URL/models")
            .addHeader("x-goog-api-key", apiKey)
            .get()
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                val models = JSONObject(body).optJSONArray("models") ?: return@use null
                val supported = mutableListOf<String>()
                for (i in 0 until models.length()) {
                    val obj = models.optJSONObject(i) ?: continue
                    val rawName = obj.optString("name").removePrefix("models/").trim()
                    if (rawName.isBlank()) continue
                    val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                    var canGenerate = false
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            canGenerate = true
                            break
                        }
                    }
                    if (canGenerate && rawName.startsWith("gemini-")) {
                        supported.add(rawName)
                    }
                }
                supported.firstOrNull { it.contains("flash") && !it.contains("tts") && !it.contains("image") && !it.contains("audio") }
                    ?: supported.firstOrNull { !it.contains("tts") && !it.contains("image") && !it.contains("embedding") }
            }
        }.getOrNull()
    }

    private suspend fun callGeminiDirectApi(
        prompt: String,
        historySnapshot: List<GeminiChatMessage>
    ): String = withContext(Dispatchers.IO) {
        val apiKey = getConfiguredApiKey()
        val bodyJson = buildGeminiRequestBody(prompt, historySnapshot)

        val candidates = buildList {
            cachedWorkingModel?.let { add(it) }
            PREFERRED_GEMINI_MODELS.forEach { if (!contains(it)) add(it) }
        }

        var lastStatus = 0
        var lastBody = ""

        for (model in candidates) {
            val (code, responseText) = callModelOnce(model, apiKey, bodyJson)
            if (code in 200..299) {
                val reply = extractReplyText(responseText)
                if (reply.isNotBlank()) {
                    cachedWorkingModel = model
                    return@withContext reply
                }
                throw IOException("Gemini ($model) returned empty text")
            }
            lastStatus = code
            lastBody = responseText
            Log.w(TAG, "Gemini model $model failed HTTP $code: ${responseText.take(240)}")
            // On 404 (model retired/unavailable), automatically try the next model.
            if (code != 404) {
                throw IOException("Gemini HTTP $code: ${responseText.take(300)}")
            }
        }

        // All static preferred models returned 404 — discover an active model for this API key.
        val discovered = discoverAvailableFlashModel(apiKey)
        if (!discovered.isNullOrBlank() && discovered !in candidates) {
            val (code, responseText) = callModelOnce(discovered, apiKey, bodyJson)
            if (code in 200..299) {
                val reply = extractReplyText(responseText)
                if (reply.isNotBlank()) {
                    cachedWorkingModel = discovered
                    return@withContext reply
                }
                throw IOException("Gemini ($discovered) returned empty text")
            }
            lastStatus = code
            lastBody = responseText
        }

        throw IOException("Gemini HTTP $lastStatus: ${lastBody.take(300)}")
    }

    private fun appendLocalErrorBubble() {
        val errBubble = GeminiChatMessage(
            id = "local_err_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
            isFromUser = false,
            text = FRIENDLY_AI_ERROR_MESSAGE,
            timestamp = System.currentTimeMillis(),
            isStreaming = false
        )
        _uiState.update { state ->
            state.copy(
                messages = state.messages + errBubble,
                status = GeminiChatUiStatus.Idle
            )
        }
    }

    fun sendMessage(rawPrompt: String? = null) {
        val prompt = (rawPrompt ?: _uiState.value.input).trim()
        if (prompt.isEmpty()) return
        if (_uiState.value.status is GeminiChatUiStatus.Loading ||
            _uiState.value.status is GeminiChatUiStatus.Streaming
        ) {
            return
        }

        val uid = activeUserId.orEmpty()
        val chatsRef = if (uid.isNotBlank()) chatsRefFor(uid) else null
        if (uid.isBlank() || chatsRef == null) {
            appendLocalErrorBubble()
            return
        }

        hasSelectedInitialChat = true
        val existingChatId = _uiState.value.activeChatId
        val isNewChat = existingChatId.isNullOrBlank()
        val chatId = existingChatId ?: chatsRef.push().key ?: UUID.randomUUID().toString()
        val chatRef = chatsRef.child(chatId)
        val userMsgId = chatRef.child("messages").push().key ?: UUID.randomUUID().toString()
        val assistantMsgId = chatRef.child("messages").push().key ?: UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val userMsg = GeminiChatMessage(
            id = userMsgId,
            isFromUser = true,
            text = prompt,
            timestamp = nowMs,
            isStreaming = false
        )
        val historySnapshot = _uiState.value.messages
            .filterNot { it.id.startsWith("local_err_") || it.isStreaming }
        val shouldSetTitle = isNewChat || historySnapshot.isEmpty()

        _uiState.update { state ->
            state.copy(
                activeChatId = chatId,
                messages = state.messages + userMsg,
                input = "",
                isLoadingHistory = false,
                status = GeminiChatUiStatus.Loading
            )
        }

        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            // 1) Save user message to RTDB without blocking the AI request.
            val userUpdates = mutableMapOf<String, Any>(
                "updatedAt" to ServerValue.TIMESTAMP,
                "messages/$userMsgId" to mapOf(
                    "role" to "user",
                    "text" to prompt,
                    "timestamp" to ServerValue.TIMESTAMP
                )
            )
            if (shouldSetTitle) {
                userUpdates["title"] = buildChatTitle(prompt)
            }
            launch {
                runCatching {
                    withTimeout(RTDB_WRITE_TIMEOUT_MS) {
                        chatRef.updateChildren(userUpdates).awaitResult()
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Failed saving user message to RTDB", err)
                }
            }

            // 2) Call Gemini REST API directly with 30s timeout and 1 automatic retry.
            var replyText: String? = null
            var lastError: Throwable? = null
            try {
                for (attempt in 1..MAX_ATTEMPTS) {
                    try {
                        replyText = withTimeout(REQUEST_TIMEOUT_MS) {
                            callGeminiDirectApi(prompt, historySnapshot)
                        }
                        break
                    } catch (e: TimeoutCancellationException) {
                        lastError = e
                        Log.e(TAG, "Gemini direct attempt $attempt/$MAX_ATTEMPTS timed out after ${REQUEST_TIMEOUT_MS}ms", e)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        lastError = e
                        Log.e(TAG, "Gemini direct attempt $attempt/$MAX_ATTEMPTS failed", e)
                        val msg = e.message.orEmpty()
                        val nonRetryable = msg.contains("is not configured") ||
                            msg.contains("HTTP 400") ||
                            msg.contains("HTTP 401") ||
                            msg.contains("HTTP 403") ||
                            msg.contains("HTTP 404")
                        if (nonRetryable) break
                    }
                }

                val finalReply = replyText?.trim().orEmpty()
                if (finalReply.isNotBlank()) {
                    // Save reply to RTDB asynchronously so UI updates immediately.
                    val modelUpdates = mapOf<String, Any>(
                        "updatedAt" to ServerValue.TIMESTAMP,
                        "messages/$assistantMsgId" to mapOf(
                            "role" to "model",
                            "text" to finalReply,
                            "timestamp" to ServerValue.TIMESTAMP
                        )
                    )
                    launch {
                        runCatching {
                            withTimeout(RTDB_WRITE_TIMEOUT_MS) {
                                chatRef.updateChildren(modelUpdates).awaitResult()
                            }
                        }.onFailure { err ->
                            Log.w(TAG, "Failed saving AI reply to RTDB", err)
                        }
                    }

                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages + GeminiChatMessage(
                                id = assistantMsgId,
                                isFromUser = false,
                                text = finalReply,
                                timestamp = System.currentTimeMillis(),
                                isStreaming = false
                            ),
                            status = GeminiChatUiStatus.Idle
                        )
                    }
                } else {
                    Log.e(TAG, "All Gemini direct attempts failed", lastError)
                    appendLocalErrorBubble()
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                activeRequestJob = null
            }
        }
    }
}

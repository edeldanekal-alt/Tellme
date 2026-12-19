package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TellmeDatabase
import com.example.data.awaitResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

private const val TAG = "AskGeminiViewModel"
private const val TOTAL_GEMINI_TIMEOUT_MS = 30_000L
private const val PRIMARY_TIMEOUT_MS = 18_000L
private const val FALLBACK_TIMEOUT_MS = 12_000L
private const val RTDB_READ_TIMEOUT_MS = 10_000L
private const val RTDB_WRITE_TIMEOUT_MS = 8_000L
private const val MAX_TITLE_LENGTH = 44
private const val MAX_PREVIEW_LENGTH = 72

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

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

class AskGeminiViewModel(application: Application) : AndroidViewModel(application) {

    private val sharedSystemInstruction = content {
        text(
            "You are a helpful, concise, and friendly AI assistant integrated inside the Tellme messaging app. " +
                "Always reply in the same language the user writes in (Indonesian if they write in Indonesian, English if in English, etc.)."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val history = mutableListOf<Content>()
    private val cachedMessagesByChat = mutableMapOf<String, List<GeminiChatMessage>>()
    private var activeStreamJob: Job? = null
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

    private fun rebuildGeminiHistory(messages: List<GeminiChatMessage>) {
        history.clear()
        messages.forEach { msg ->
            if (!msg.isStreaming && msg.text.isNotBlank()) {
                history.add(
                    content(if (msg.isFromUser) "user" else "model") {
                        text(msg.text)
                    }
                )
            }
        }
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
        activeStreamJob?.cancel()
        activeStreamJob = null
        activeUserId = normalizedUid
        hasSelectedInitialChat = false
        cachedMessagesByChat.clear()
        history.clear()

        if (normalizedUid.isBlank()) {
            _uiState.value = AskGeminiUiState()
            return
        }

        val ref = chatsRefFor(normalizedUid)
        if (ref == null) {
            _uiState.value = AskGeminiUiState(
                isLoadingHistory = false,
                status = GeminiChatUiStatus.Error("Firebase Database belum siap.")
            )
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
                val isBusy = activeStreamJob != null ||
                    currentState.status is GeminiChatUiStatus.Loading ||
                    currentState.status is GeminiChatUiStatus.Streaming

                if (!hasSelectedInitialChat) {
                    hasSelectedInitialChat = true
                    val latestChat = summaries.firstOrNull()
                    if (latestChat != null) {
                        val latestMessages = newCache[latestChat.chatId].orEmpty()
                        rebuildGeminiHistory(latestMessages)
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
                    // Active chat was deleted from another device or session
                    val fallback = summaries.firstOrNull()
                    val fallbackMessages = if (fallback != null) newCache[fallback.chatId].orEmpty() else emptyList()
                    rebuildGeminiHistory(fallbackMessages)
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
                    rebuildGeminiHistory(syncedMessages)
                    _uiState.update { state ->
                        state.copy(
                            messages = syncedMessages,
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
                Log.w(TAG, "Failed to listen to Gemini chats: ${error.message}", error.toException())
                _uiState.update { state ->
                    state.copy(
                        isLoadingHistory = false,
                        status = GeminiChatUiStatus.Error(
                            message = error.message.ifBlank { "Gagal memuat riwayat Gemini dari Firebase." }
                        )
                    )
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
                    if (state.isLoadingHistory) {
                        state.copy(isLoadingHistory = false)
                    } else {
                        state
                    }
                }
            }
        }
    }

    override fun onCleared() {
        detachChatsListener()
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
        activeStreamJob?.cancel()
        activeStreamJob = null
        hasSelectedInitialChat = true
        history.clear()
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
        activeStreamJob?.cancel()
        activeStreamJob = null
        hasSelectedInitialChat = true

        val cached = cachedMessagesByChat[chatId]
        if (cached != null) {
            rebuildGeminiHistory(cached)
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
            _uiState.update {
                it.copy(
                    showHistorySheet = false,
                    status = GeminiChatUiStatus.Error("Firebase Database belum siap.")
                )
            }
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
                rebuildGeminiHistory(loaded)
                _uiState.update { state ->
                    state.copy(
                        messages = loaded,
                        isLoadingHistory = false
                    )
                }
            }.onFailure { err ->
                if (activeUserId != uid || _uiState.value.activeChatId != chatId) return@onFailure
                Log.w(TAG, "Failed to load chat $chatId", err)
                _uiState.update { state ->
                    state.copy(
                        isLoadingHistory = false,
                        status = GeminiChatUiStatus.Error(
                            err.localizedMessage ?: "Gagal membuka riwayat chat."
                        )
                    )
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
            activeStreamJob?.cancel()
            activeStreamJob = null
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
                    rebuildGeminiHistory(nextMessages)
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
                Log.w(TAG, "Failed to delete Gemini chat $chatId", err)
                _uiState.update { state ->
                    state.copy(
                        status = GeminiChatUiStatus.Error(
                            err.localizedMessage ?: "Gagal menghapus chat dari Firebase."
                        )
                    )
                }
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T = withTimeout(TOTAL_GEMINI_TIMEOUT_MS) {
        try {
            return@withTimeout withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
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
            _uiState.update { state ->
                state.copy(
                    status = GeminiChatUiStatus.Error("Silakan login terlebih dahulu untuk menyimpan chat Gemini.")
                )
            }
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
        val historySnapshot = history.toList()
        val shouldSetTitle = isNewChat || _uiState.value.messages.isEmpty()

        _uiState.update { state ->
            state.copy(
                activeChatId = chatId,
                messages = state.messages + userMsg,
                input = "",
                isLoadingHistory = false,
                status = GeminiChatUiStatus.Loading
            )
        }

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            try {
                // 1) Persist user message to RTDB immediately without blocking Gemini response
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
                        Log.w(TAG, "Failed saving user Gemini message to RTDB", err)
                    }
                }

                // 2) Send to Gemini using existing model & fallback with hard 30s timeout
                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = historySnapshot)
                    val accumulatedText = StringBuilder()
                    var hasEmittedFirstChunk = false
                    chat.sendMessageStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulatedText.append(delta)
                            val partial = accumulatedText.toString()
                            if (!hasEmittedFirstChunk) {
                                hasEmittedFirstChunk = true
                                _uiState.update { state ->
                                    state.copy(
                                        messages = state.messages + GeminiChatMessage(
                                            id = assistantMsgId,
                                            isFromUser = false,
                                            text = partial,
                                            timestamp = System.currentTimeMillis(),
                                            isStreaming = true
                                        ),
                                        status = GeminiChatUiStatus.Streaming
                                    )
                                }
                            } else {
                                _uiState.update { state ->
                                    state.copy(
                                        messages = state.messages.map { msg ->
                                            if (msg.id == assistantMsgId) msg.copy(text = partial, isStreaming = true)
                                            else msg
                                        },
                                        status = GeminiChatUiStatus.Streaming
                                    )
                                }
                            }
                        }
                    }
                    accumulatedText.toString()
                }

                if (replyText.isNotBlank()) {
                    // 3) Append Gemini reply to RTDB (bounded timeout so UI never hangs)
                    val modelUpdates = mapOf<String, Any>(
                        "updatedAt" to ServerValue.TIMESTAMP,
                        "messages/$assistantMsgId" to mapOf(
                            "role" to "model",
                            "text" to replyText,
                            "timestamp" to ServerValue.TIMESTAMP
                        )
                    )
                    launch {
                        runCatching {
                            withTimeout(RTDB_WRITE_TIMEOUT_MS) {
                                chatRef.updateChildren(modelUpdates).awaitResult()
                            }
                        }.onFailure { err ->
                            Log.w(TAG, "Failed saving model Gemini reply to RTDB", err)
                        }
                    }

                    history.add(content("user") { text(prompt) })
                    history.add(content("model") { text(replyText) })
                    _uiState.update { state ->
                        val exists = state.messages.any { it.id == assistantMsgId }
                        val updatedMessages = if (exists) {
                            state.messages.map { msg ->
                                if (msg.id == assistantMsgId) msg.copy(text = replyText, isStreaming = false)
                                else msg
                            }
                        } else {
                            state.messages + GeminiChatMessage(
                                id = assistantMsgId,
                                isFromUser = false,
                                text = replyText,
                                timestamp = System.currentTimeMillis(),
                                isStreaming = false
                            )
                        }
                        state.copy(
                            messages = updatedMessages,
                            status = GeminiChatUiStatus.Idle
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.filterNot { it.id == assistantMsgId },
                            status = GeminiChatUiStatus.Error("Model returned an empty response.")
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Ask Gemini timed out after ${TOTAL_GEMINI_TIMEOUT_MS}ms", e)
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == assistantMsgId && it.isStreaming },
                        status = GeminiChatUiStatus.Error(
                            "Timeout 30 detik: Gemini tidak merespons. Periksa koneksi atau coba kirim ulang."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ask Gemini generation failed", e)
                val detail = e.localizedMessage?.trim().orEmpty().ifBlank {
                    e.message?.trim().orEmpty().ifBlank { "Failed to reach Gemini." }
                }
                val realError = "${e.javaClass.simpleName}: $detail"
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == assistantMsgId && it.isStreaming },
                        status = GeminiChatUiStatus.Error(message = realError)
                    )
                }
            } finally {
                activeStreamJob = null
            }
        }
    }
}

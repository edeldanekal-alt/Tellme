package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

private const val TAG = "AskGeminiViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    val isStreaming: Boolean = false
)

sealed interface GeminiChatUiStatus {
    data object Idle : GeminiChatUiStatus
    data object Loading : GeminiChatUiStatus
    data object Streaming : GeminiChatUiStatus
    data class Error(
        val message: String,
        val isAppCheckError: Boolean = false
    ) : GeminiChatUiStatus
}

data class AskGeminiUiState(
    val messages: List<GeminiChatMessage> = emptyList(),
    val input: String = "",
    val status: GeminiChatUiStatus = GeminiChatUiStatus.Idle
)

class AskGeminiViewModel : ViewModel() {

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
    private var activeStreamJob: Job? = null

    private val _uiState = MutableStateFlow(AskGeminiUiState())
    val uiState: StateFlow<AskGeminiUiState> = _uiState.asStateFlow()

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(input = value) }
    }

    fun dismissError() {
        _uiState.update {
            if (it.status is GeminiChatUiStatus.Error) it.copy(status = GeminiChatUiStatus.Idle) else it
        }
    }

    fun clearConversation() {
        activeStreamJob?.cancel()
        activeStreamJob = null
        history.clear()
        _uiState.value = AskGeminiUiState()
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
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun sendMessage(rawPrompt: String? = null) {
        val prompt = (rawPrompt ?: _uiState.value.input).trim()
        if (prompt.isEmpty()) return
        if (_uiState.value.status is GeminiChatUiStatus.Loading ||
            _uiState.value.status is GeminiChatUiStatus.Streaming
        ) {
            return
        }

        val userMsg = GeminiChatMessage(isFromUser = true, text = prompt)
        val assistantMsgId = UUID.randomUUID().toString()
        val historySnapshot = history.toList()

        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMsg,
                input = "",
                status = GeminiChatUiStatus.Loading
            )
        }

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            try {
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
                Log.e(TAG, "Ask Gemini timed out after fallback attempt", e)
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == assistantMsgId && it.isStreaming },
                        status = GeminiChatUiStatus.Error("Request timed out. Please try again.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ask Gemini generation failed", e)
                val rawMessage = e.localizedMessage ?: "Failed to reach Gemini."
                val isAppCheck = rawMessage.contains("app check", ignoreCase = true) ||
                    rawMessage.contains("attestation", ignoreCase = true) ||
                    (rawMessage.contains("403") && rawMessage.contains("token", ignoreCase = true))
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.filterNot { it.id == assistantMsgId && it.isStreaming },
                        status = GeminiChatUiStatus.Error(
                            message = rawMessage,
                            isAppCheckError = isAppCheck
                        )
                    )
                }
            } finally {
                activeStreamJob = null
            }
        }
    }
}

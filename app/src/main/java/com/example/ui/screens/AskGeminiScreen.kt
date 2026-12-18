package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.BuildConfig
import com.aistudio.tellme.kqmtxz.R
import com.example.getAppCheckDebugToken
import com.example.ui.AskGeminiUiState
import com.example.ui.GeminiChatMessage
import com.example.ui.GeminiChatSummary
import com.example.ui.GeminiChatUiStatus
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskGeminiScreen(
    uiState: AskGeminiUiState,
    onInputChanged: (String) -> Unit,
    onSendClick: () -> Unit,
    onNewChat: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onDismissHistory: () -> Unit = {},
    onSelectChat: (String) -> Unit = {},
    onDeleteChat: (String) -> Unit = {},
    onClearConversation: () -> Unit = {},
    onDismissError: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var pendingDeleteChatId by remember { mutableStateOf<String?>(null) }
    val isBusy = uiState.status is GeminiChatUiStatus.Loading ||
        uiState.status is GeminiChatUiStatus.Streaming

    BackHandler {
        if (uiState.showHistorySheet) {
            onDismissHistory()
        } else {
            onBackClick()
        }
    }

    LaunchedEffect(uiState.activeChatId, uiState.messages.size, uiState.messages.lastOrNull()?.text?.length) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Header
        Surface(
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(TellmeThemeColors.headerBrush)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.testTag("ask_gemini_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(id = R.string.chat_back_cd),
                        tint = Color.White
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC))
                            ),
                            CircleShape
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.ask_gemini_label),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = stringResource(id = R.string.ask_gemini_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.testTag("ask_gemini_new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = stringResource(id = R.string.ask_gemini_new_chat),
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("ask_gemini_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = stringResource(id = R.string.ask_gemini_history),
                        tint = Color.White
                    )
                }
                if (uiState.activeChatId != null || uiState.messages.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val id = uiState.activeChatId
                            if (id != null) {
                                pendingDeleteChatId = id
                            } else {
                                onClearConversation()
                            }
                        },
                        modifier = Modifier.testTag("ask_gemini_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(id = R.string.ask_gemini_delete_chat),
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Error Banner
        val errorState = uiState.status as? GeminiChatUiStatus.Error
        if (errorState != null && errorState.message.isNotBlank()) {
            val debugToken = if (errorState.isAppCheckError && BuildConfig.DEBUG) {
                getAppCheckDebugToken(context)
            } else {
                null
            }
            Surface(
                color = TellmeErrorRed.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .border(1.dp, TellmeErrorRed.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = if (debugToken != null) 10.dp else 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (debugToken != null) {
                                stringResource(id = R.string.ask_gemini_app_check_debug_hint)
                            } else {
                                errorState.message
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TellmeErrorRed,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(id = R.string.confirm_cancel),
                                tint = TellmeErrorRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (debugToken != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = debugToken,
                            style = MaterialTheme.typography.labelSmall,
                            color = TellmeThemeColors.textSecondary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", debugToken))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ask_gemini_debug_token_copied),
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .heightIn(min = 48.dp)
                                .testTag("ask_gemini_copy_debug_token")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(id = R.string.ask_gemini_copy_debug_token),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // Messages List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (uiState.isLoadingHistory && uiState.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp)
                        .testTag("ask_gemini_history_loading"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF818CF8),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(id = R.string.ask_gemini_loading_history),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TellmeThemeColors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else if (uiState.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(68.dp)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFA855F7))
                                ),
                                CircleShape
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(id = R.string.ask_gemini_label),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(id = R.string.ask_gemini_empty_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(id = R.string.ask_gemini_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TellmeThemeColors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("ask_gemini_messages_list")
                ) {
                    items(items = uiState.messages, key = { it.id }) { msg ->
                        GeminiMessageBubble(
                            message = msg,
                            onCopy = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Gemini", msg.text))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.chat_text_copied),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                    if (uiState.status is GeminiChatUiStatus.Loading) {
                        item(key = "gemini_loading_indicator") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF818CF8)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(id = R.string.ask_gemini_thinking),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Input Bar
        Surface(
            color = TellmeThemeColors.glassCard,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.input,
                    onValueChange = onInputChanged,
                    placeholder = {
                        Text(
                            text = stringResource(id = R.string.ask_gemini_input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF818CF8),
                        unfocusedBorderColor = TellmeThemeColors.borderGreen,
                        focusedTextColor = TellmeThemeColors.textPrimary,
                        unfocusedTextColor = TellmeThemeColors.textPrimary
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { if (!isBusy && uiState.input.isNotBlank()) onSendClick() }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ask_gemini_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onSendClick,
                    enabled = !isBusy && uiState.input.isNotBlank(),
                    shape = CircleShape,
                    color = if (!isBusy && uiState.input.isNotBlank()) Color(0xFF6366F1) else TellmeThemeColors.softMint,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ask_gemini_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(id = R.string.chat_send_cd),
                                tint = if (uiState.input.isNotBlank()) Color.White else TellmeThemeColors.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Chat History Bottom Sheet
    if (uiState.showHistorySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissHistory,
            sheetState = sheetState,
            containerColor = TellmeThemeColors.surfaceScreenBg,
            contentColor = TellmeThemeColors.textPrimary,
            modifier = Modifier.testTag("ask_gemini_history_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(id = R.string.ask_gemini_history),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary
                    )
                    TextButton(
                        onClick = {
                            onDismissHistory()
                            onNewChat()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ask_gemini_sheet_new_chat")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = null,
                            tint = Color(0xFF818CF8),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(id = R.string.ask_gemini_new_chat),
                            color = Color(0xFF818CF8),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.chatSummaries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(id = R.string.ask_gemini_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .testTag("ask_gemini_history_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items = uiState.chatSummaries, key = { it.chatId }) { summary ->
                            val isActive = summary.chatId == uiState.activeChatId
                            GeminiHistoryRow(
                                summary = summary,
                                isActive = isActive,
                                onSelect = { onSelectChat(summary.chatId) },
                                onDelete = { pendingDeleteChatId = summary.chatId }
                            )
                        }
                    }
                }
            }
        }
    }

    // Delete Chat Confirmation Dialog
    val deleteTargetId = pendingDeleteChatId
    if (deleteTargetId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteChatId = null },
            containerColor = TellmeThemeColors.surfaceScreenBg,
            title = {
                Text(
                    text = stringResource(id = R.string.ask_gemini_delete_chat),
                    color = TellmeThemeColors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(id = R.string.ask_gemini_delete_confirm),
                    color = TellmeThemeColors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteChatId = null
                        onDeleteChat(deleteTargetId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ask_gemini_confirm_delete_button")
                ) {
                    Text(
                        text = stringResource(id = R.string.ask_gemini_delete_action),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteChatId = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.confirm_cancel),
                        color = TellmeThemeColors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun GeminiHistoryRow(
    summary: GeminiChatSummary,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    val timeLabel = remember(summary.updatedAt) {
        if (summary.updatedAt <= 0L) ""
        else SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(summary.updatedAt))
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) Color(0xFF6366F1).copy(alpha = 0.16f) else TellmeThemeColors.glassCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isActive) Color(0xFF818CF8) else TellmeThemeColors.borderGreen,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onSelect)
            .testTag("ask_gemini_history_item_${summary.chatId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF6366F1).copy(alpha = 0.2f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF818CF8),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summary.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TellmeThemeColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (timeLabel.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TellmeThemeColors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                if (summary.lastMessagePreview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = summary.lastMessagePreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = TellmeThemeColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("ask_gemini_delete_item_${summary.chatId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(id = R.string.ask_gemini_delete_chat),
                    tint = TellmeErrorRed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun GeminiMessageBubble(
    message: GeminiChatMessage,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                bottomEnd = if (message.isFromUser) 4.dp else 18.dp
            ),
            color = if (message.isFromUser) TellmeSendGreen else TellmeThemeColors.glassCard,
            shadowElevation = 2.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .border(
                    width = 1.dp,
                    color = if (message.isFromUser) Color.Transparent else Color(0xFF818CF8).copy(alpha = 0.35f),
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (message.isFromUser) 18.dp else 4.dp,
                        bottomEnd = if (message.isFromUser) 4.dp else 18.dp
                    )
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                if (!message.isFromUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(bottom = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF818CF8),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Gemini",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = Color(0xFF818CF8)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (!message.isStreaming) {
                            IconButton(onClick = onCopy) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(id = R.string.action_copy_text),
                                    tint = TellmeThemeColors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = if (message.isFromUser) Color.White else TellmeThemeColors.textPrimary
                    )
                }
            }
        }
    }
}

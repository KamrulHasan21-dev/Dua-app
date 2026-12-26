package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.db.UserMemorySource
import com.example.data.local.db.UserMemoryType
import com.example.domain.agent.AppliedAgentChip
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.AiChatUiState
import com.example.ui.viewmodel.ChatMessageUiItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_CHAT_CHIPS = listOf(
    "আজকের দোয়া সুপারিশ",
    "ঘুমের দোয়া",
    "রিফ্রেশ ৩০ মিনিট",
)

/**
 * Full-height swipeable modal bottom sheet for AI chat, reusing existing AiChatViewModel logic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatModalSheet(
    state: AiChatUiState,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryLastMessage: () -> Unit = {},
    onUndoAction: (Long) -> Unit,
    onAddMemory: (type: String, text: String) -> Unit,
    onUpdateMemory: (id: String, type: String, text: String) -> Unit,
    onDeleteMemory: (id: String) -> Unit,
    onClearAllMemories: () -> Unit,
    onClearChat: () -> Unit,
    onClearStatus: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("ai_chat_modal_sheet"),
    ) {
        AiChatSheetBody(
            state = state,
            onClose = onDismiss,
            onOpenSettings = {
                onDismiss()
                onOpenSettings()
            },
            onSendMessage = onSendMessage,
            onRetryLastMessage = onRetryLastMessage,
            onUndoAction = onUndoAction,
            onAddMemory = onAddMemory,
            onUpdateMemory = onUpdateMemory,
            onDeleteMemory = onDeleteMemory,
            onClearAllMemories = onClearAllMemories,
            onClearChat = onClearChat,
            onClearStatus = onClearStatus,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiChatSheetBody(
    state: AiChatUiState,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryLastMessage: () -> Unit,
    onUndoAction: (Long) -> Unit,
    onAddMemory: (String, String) -> Unit,
    onUpdateMemory: (String, String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAllMemories: () -> Unit,
    onClearChat: () -> Unit,
    onClearStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var inputText by rememberSaveable { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showActionLogDialog by remember { mutableStateOf(false) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    LaunchedEffect(state.messages.size, state.isSending) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Header bar with menu: শেখা তথ্য, অ্যাকশন লগ, চ্যাট মুছুন
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI দোয়া সহকারী",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (state.isAiConfigured) "লোকাল মেমোরি ও সেটিংস এজেন্ট" else "API সেট করা নেই",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.testTag("ai_chat_menu_button"),
                ) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "আরও অপশন")
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("শেখা তথ্য (${state.memories.size})") },
                        leadingIcon = { Icon(Icons.Outlined.Psychology, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            showMemorySheet = true
                        },
                        modifier = Modifier.testTag("ai_menu_memories"),
                    )
                    DropdownMenuItem(
                        text = { Text("অ্যাকশন লগ (${state.actionLogs.size})") },
                        leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            showActionLogDialog = true
                        },
                        modifier = Modifier.testTag("ai_menu_action_log"),
                    )
                    DropdownMenuItem(
                        text = { Text("চ্যাট মুছুন") },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                        onClick = {
                            showOverflowMenu = false
                            showClearChatConfirm = true
                        },
                        modifier = Modifier.testTag("ai_menu_clear_chat"),
                    )
                }
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("ai_chat_close_button"),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করুন")
            }
        }

        HorizontalDivider(color = adaptiveColors.border)

        if (!state.isAiConfigured) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "AI চ্যাট চালু করতে সেটিংসে API Key দিন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenSettings) {
                        Text("সেটিংস")
                    }
                }
            }
        }

        // Messages area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp)
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "কীভাবে সাহায্য করতে পারি?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "নিচের যেকোনো দ্রুত চিপে ট্যাপ করুন অথবা আপনার পছন্দ ও সেটিংস নির্দেশনা লিখুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        SheetChatBubble(
                            message = msg,
                            isLatest = msg.id == state.messages.lastOrNull()?.id,
                            isSending = state.isSending,
                            undoneLogIds = state.undoneLogIds,
                            onUndoChip = onUndoAction,
                            onRetry = onRetryLastMessage,
                            onOpenSettings = onOpenSettings,
                        )
                    }
                    if (state.isSending) {
                        item(key = "sheet_typing_indicator") {
                            TypingIndicatorBubble(animationsEnabled = animationsEnabled)
                        }
                    }
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // Quick chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QUICK_CHAT_CHIPS.forEachIndexed { idx, chipText ->
                AssistChip(
                    onClick = {
                        if (state.isAiConfigured && !state.isSending) {
                            onSendMessage(chipText)
                        } else {
                            inputText = chipText
                        }
                    },
                    label = { Text(chipText, maxLines = 1) },
                    modifier = Modifier.testTag("ai_quick_chip_$idx"),
                )
            }
        }

        // Multiline input + send button
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, adaptiveColors.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("লিখুন… (যেমন: রিফ্রেশ ৩০ মিনিট)") },
                    singleLine = false,
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !state.isSending) {
                                onSendMessage(inputText)
                                inputText = ""
                            }
                        },
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input"),
                )
                Surface(
                    onClick = {
                        if (inputText.isNotBlank() && !state.isSending) {
                            onSendMessage(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank() && !state.isSending,
                    shape = CircleShape,
                    color = if (inputText.isNotBlank() && !state.isSending) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_chat_send_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "পাঠান",
                                tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMemorySheet) {
        SheetMemoriesDialog(
            memories = state.memories,
            onDismiss = { showMemorySheet = false },
            onAddMemory = onAddMemory,
            onUpdateMemory = onUpdateMemory,
            onDeleteMemory = onDeleteMemory,
            onClearAllMemories = onClearAllMemories,
        )
    }

    if (showActionLogDialog) {
        SheetActionLogDialog(
            logs = state.actionLogs,
            onDismiss = { showActionLogDialog = false },
            onUndo = onUndoAction,
        )
    }

    if (showClearChatConfirm) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            title = { Text("চ্যাট মুছবেন?") },
            text = { Text("সংরক্ষিত সব চ্যাট বার্তা মুছে যাবে। শেখা তথ্য নিরাপদ থাকবে।") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearChatConfirm = false
                        onClearChat()
                    },
                ) {
                    Text("মুছুন", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatConfirm = false }) { Text("বাতিল") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetChatBubble(
    message: ChatMessageUiItem,
    isLatest: Boolean,
    isSending: Boolean,
    undoneLogIds: Set<Long>,
    onUndoChip: (Long) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val isUser = message.role == "user"
    val adaptiveColors = LocalAdaptiveColors.current
    val isErrorLike = !isUser && isErrorReplyText(message.content)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            color = when {
                isUser -> MaterialTheme.colorScheme.primary
                isErrorLike -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = when {
                isUser -> null
                isErrorLike -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f))
                else -> BorderStroke(1.dp, adaptiveColors.border)
            },
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    isUser -> MaterialTheme.colorScheme.onPrimary
                    isErrorLike -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
        if (isErrorLike && isLatest && !isSending) {
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = onRetry,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("আবার চেষ্টা করুন") },
                    modifier = Modifier.testTag("ai_chat_retry_chip"),
                )
                AssistChip(
                    onClick = onOpenSettings,
                    label = { Text("AI সেটিংস") },
                )
            }
        }
        if (!isUser && (message.usedWebSearch || message.webSources.isNotEmpty())) {
            val uriHandler = LocalUriHandler.current
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (message.usedWebSearch) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "Google সার্চ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                message.webSources.forEach { src ->
                    AssistChip(
                        onClick = {
                            if (src.url.startsWith("https://", ignoreCase = true) ||
                                src.url.startsWith("http://", ignoreCase = true)
                            ) {
                                runCatching { uriHandler.openUri(src.url) }
                            }
                        },
                        label = {
                            Text(
                                text = src.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp),
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = "ওয়েব লিংক খুলুন",
                                modifier = Modifier.size(14.dp),
                            )
                        },
                    )
                }
            }
        }
        if (!isUser && message.chips.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                message.chips.forEach { chip ->
                    SheetAgentConfirmationCard(
                        chip = chip,
                        isUndone = chip.logId in undoneLogIds,
                        onUndo = { onUndoChip(chip.logId) },
                    )
                }
            }
        }
    }
}

private fun isErrorReplyText(content: String): Boolean =
    content.contains("ব্যর্থ") ||
        content.contains("টাইমআউট") ||
        content.contains("পাওয়া যায়নি") ||
        content.contains("পাওয়া যায়নি") ||
        content.contains("নেটওয়ার্ক") ||
        content.contains("নেটওয়ার্ক") ||
        content.contains("সংযোগ") ||
        content.contains("HTTP ") ||
        content.contains("সঠিক উত্তর পড়া যায়নি") ||
        content.contains("খালি ছিল")

@Composable
private fun SheetAgentConfirmationCard(
    chip: AppliedAgentChip,
    isUndone: Boolean,
    onUndo: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isUndone) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(
            1.dp,
            if (isUndone) adaptiveColors.border else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (isUndone) "${chip.label} (বাতিল)" else chip.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isUndone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isUndone) {
                TextButton(
                    onClick = onUndo,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("undo_chip_${chip.logId}"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("পূর্বাবস্থায়", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TypingIndicatorBubble(animationsEnabled: Boolean) {
    val adaptiveColors = LocalAdaptiveColors.current
    val alpha = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "typing_dots")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "typing_alpha",
        )
        anim
    } else {
        0.9f
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(alpha)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "উত্তর তৈরি হচ্ছে…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SheetMemoriesDialog(
    memories: List<UserMemoryEntity>,
    onDismiss: () -> Unit,
    onAddMemory: (String, String) -> Unit,
    onUpdateMemory: (String, String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAllMemories: () -> Unit,
) {
    var editingMemory by remember { mutableStateOf<UserMemoryEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("শেখা তথ্য")
                IconButton(onClick = { editingMemory = null; showEditor = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "যোগ করুন")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("শুধু আপনার ডিভাইসেই সংরক্ষিত।", style = MaterialTheme.typography.bodySmall)
                }
                if (memories.isEmpty()) {
                    Text("এখনও কোনো শেখা তথ্য জমা হয়নি।", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(memories, key = { it.id }) { mem ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${memTypeLabelBn(mem.type)} • ${memSourceLabelBn(mem.source)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(mem.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { editingMemory = mem; showEditor = true }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "সম্পাদনা", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "মুছুন", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } },
        dismissButton = {
            if (memories.isNotEmpty()) {
                TextButton(onClick = onClearAllMemories) { Text("সব মুছুন", color = MaterialTheme.colorScheme.error) }
            }
        },
    )

    if (showEditor) {
        val initial = editingMemory
        val types = listOf(UserMemoryType.LIKE, UserMemoryType.DISLIKE, UserMemoryType.TOPIC, UserMemoryType.ROUTINE, UserMemoryType.STYLE)
        var selectedType by remember { mutableStateOf(initial?.type ?: UserMemoryType.TOPIC) }
        var text by remember { mutableStateOf(initial?.text.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (initial == null) "নতুন তথ্য যোগ" else "তথ্য সম্পাদনা") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { t ->
                            FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(memTypeLabelBn(t)) })
                        }
                    }
                    OutlinedTextField(value = text, onValueChange = { text = it.take(160) }, label = { Text("বিস্তারিত") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (initial == null) onAddMemory(selectedType, text)
                        else onUpdateMemory(initial.id, selectedType, text)
                        showEditor = false
                    },
                    enabled = text.isNotBlank(),
                ) { Text("সংরক্ষণ") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("বাতিল") } },
        )
    }
}

@Composable
private fun SheetActionLogDialog(
    logs: List<AgentActionLogEntity>,
    onDismiss: () -> Unit,
    onUndo: (Long) -> Unit,
) {
    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("অ্যাকশন লগ") },
        text = {
            if (logs.isEmpty()) {
                Text("AI এখনও কোনো সেটিংস পরিবর্তন করেনি।", style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(logs, key = { it.id }) { log ->
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.summaryBn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${formatter.format(Date(log.createdAt))}${if (log.isUndone) " • বাতিল" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!log.isUndone) {
                                    AssistChip(onClick = { onUndo(log.id) }, label = { Text("পূর্বাবস্থায়") })
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("বন্ধ করুন") } },
    )
}

private fun memTypeLabelBn(type: String): String = when (type) {
    UserMemoryType.LIKE -> "পছন্দ"
    UserMemoryType.DISLIKE -> "অপছন্দ"
    UserMemoryType.TOPIC -> "বিষয়"
    UserMemoryType.ROUTINE -> "রুটিন"
    UserMemoryType.STYLE -> "স্টাইল"
    else -> type
}

private fun memSourceLabelBn(source: String): String = when (source) {
    UserMemorySource.CHAT -> "চ্যাট"
    UserMemorySource.FEEDBACK -> "প্রতিক্রিয়া"
    UserMemorySource.MANUAL -> "ম্যানুয়াল"
    else -> source
}

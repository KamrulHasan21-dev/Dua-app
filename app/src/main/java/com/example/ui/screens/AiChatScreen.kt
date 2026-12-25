package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.db.UserMemorySource
import com.example.data.local.db.UserMemoryType
import com.example.domain.agent.AppliedAgentChip
import com.example.ui.components.AppTopBar
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.viewmodel.AiChatUiState
import com.example.ui.viewmodel.ChatMessageUiItem
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class AiSuggestionPrompt(
    val icon: ImageVector,
    val label: String,
    val prompt: String,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiChatScreen(
    state: AiChatUiState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSendMessage: (String) -> Unit,
    onUndoAction: (Long) -> Unit,
    onAddMemory: (type: String, text: String) -> Unit,
    onUpdateMemory: (id: String, type: String, text: String) -> Unit,
    onDeleteMemory: (id: String) -> Unit,
    onClearAllMemories: () -> Unit,
    onClearChat: () -> Unit,
    onClearStatus: () -> Unit,
    onToggleWebSearch: () -> Unit = {},
    inBottomNavTab: Boolean = false,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var inputText by rememberSaveable { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var showActionLogDialog by remember { mutableStateOf(false) }
    var showClearChatConfirm by remember { mutableStateOf(false) }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottomPx > 0

    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.id, state.isSending, imeVisible) {
        if (state.messages.isNotEmpty()) {
            if (imeVisible) {
                kotlinx.coroutines.delay(120)
            }
            // Scroll to the trailing bottom anchor item so even tall assistant bubbles are fully visible
            val totalItems = state.messages.size + (if (state.isSending) 1 else 0) + 1
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val sendCurrent: () -> Unit = {
        if (inputText.isNotBlank() && !state.isSending) {
            onSendMessage(inputText)
            inputText = ""
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(
                    if (inBottomNavTab && !imeVisible) WindowInsets(0, 0, 0, 0)
                    else WindowInsets.navigationBars.union(WindowInsets.ime),
                ),
            )
        },
        topBar = {
            AppTopBar(
                title = "AI চ্যাট",
                onBack = onBack,
                backTestTag = "ai_chat_back_button",
                actions = {
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("ai_chat_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "আরও অপশন",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("AI যা শিখেছে (${state.memories.size})") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Psychology, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showMemorySheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (state.webSearchEnabled) "Google সার্চ: চালু" else "Google সার্চ: বন্ধ")
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Language, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleWebSearch()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("সাম্প্রতিক কাজ (${state.actionLogs.size})") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.History, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showActionLogDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("চ্যাট মুছুন") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showClearChatConfirm = true
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        if (inBottomNavTab && !imeVisible) WindowInsets(0, 0, 0, 0)
                        else WindowInsets.navigationBars.union(WindowInsets.ime),
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Rounded white input pill with trailing mic button
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, adaptiveColors.border),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (inputText.isEmpty()) {
                                    Text(
                                        text = "প্রশ্ন লিখুন...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = inputText,
                                    onValueChange = { inputText = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    maxLines = 3,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { sendCurrent() }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_chat_input"),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                                        )
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "আপনার প্রশ্ন বলুন…")
                                    }
                                    runCatching {
                                        speechLauncher.launch(intent)
                                    }.onFailure {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("এই ডিভাইসে ভয়েস ইনপুট উপলব্ধ নেই।")
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("ai_chat_mic_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = "ভয়েস ইনপুট",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    // Round green send button matching Screen 7
                    Surface(
                        onClick = sendCurrent,
                        enabled = !state.isSending && inputText.isNotBlank(),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ai_chat_send_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "পাঠান",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
            ) {
                if (!state.isAiConfigured) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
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

                if (state.messages.isEmpty()) {
                    AiChatEmptyState(
                        onPickPrompt = { prompt ->
                            if (state.isAiConfigured) {
                                onSendMessage(prompt)
                            } else {
                                inputText = prompt
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.messages, key = { it.id }) { msg ->
                            ChatBubbleItem(
                                message = msg,
                                undoneLogIds = state.undoneLogIds,
                                onUndoChip = onUndoAction,
                            )
                        }
                        if (state.isSending) {
                            item(key = "typing_indicator") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = adaptiveColors.surfaceSubtle,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = if (state.webSearchEnabled) "তথ্য খোঁজা হচ্ছে…" else "উত্তর তৈরি হচ্ছে…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "bottom_anchor") {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }
        }
    }

    if (showMemorySheet) {
        LearnedMemoryBottomSheet(
            memories = state.memories,
            onDismiss = { showMemorySheet = false },
            onAddMemory = onAddMemory,
            onUpdateMemory = onUpdateMemory,
            onDeleteMemory = onDeleteMemory,
            onClearAllMemories = onClearAllMemories,
        )
    }

    if (showActionLogDialog) {
        ActionLogDialog(
            logs = state.actionLogs,
            onDismiss = { showActionLogDialog = false },
            onUndo = onUndoAction,
        )
    }

    if (showClearChatConfirm) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            title = { Text("চ্যাট ইতিহাস মুছবেন?") },
            text = { Text("সংরক্ষিত সব চ্যাট বার্তা মুছে যাবে। আপনার শেখা মেমোরি নিরাপদ থাকবে।") },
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
                TextButton(onClick = { showClearChatConfirm = false }) {
                    Text("বাতিল")
                }
            },
        )
    }
}

@Composable
private fun AiChatEmptyState(
    onPickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val suggestions = remember {
        listOf(
            AiSuggestionPrompt(
                icon = Icons.Outlined.Search,
                label = "মন শান্তির জন্য দোয়া",
                prompt = "মন শান্তির জন্য সহীহ দোয়া ও পরামর্শ দাও",
            ),
            AiSuggestionPrompt(
                icon = Icons.Outlined.FavoriteBorder,
                label = "রিজিক বৃদ্ধির দোয়া",
                prompt = "রিজিক বৃদ্ধি ও বরকতের জন্য দোয়া দাও",
            ),
            AiSuggestionPrompt(
                icon = Icons.AutoMirrored.Outlined.Article,
                label = "পরিবারের জন্য দোয়া",
                prompt = "পরিবার ও পিতা-মাতার জন্য দোয়া দেখাও",
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        // Welcome card with green sparkle avatar (Screen 7)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_welcome_card"),
            shape = RoundedCornerShape(18.dp),
            color = adaptiveColors.surfaceSubtle,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "আসসালামু আলাইকুম!",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "আমি আপনার Adaptive Dua সহকারী। যেকোনো বিষয়ে দোয়া জানতে বা উইজেট সেটিংস পরিবর্তন করতে লিখুন।",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 23.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Three suggestion rows as rounded white chips with outline icons
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            suggestions.forEachIndexed { index, item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, adaptiveColors.border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPickPrompt(item.prompt) }
                        .testTag("ai_suggestion_chip_$index"),
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubbleItem(
    message: ChatMessageUiItem,
    undoneLogIds: Set<Long>,
    onUndoChip: (Long) -> Unit,
) {
    val isUser = message.role == "user"
    val adaptiveColors = LocalAdaptiveColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = if (isUser) null else BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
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
                    AgentConfirmationChip(
                        chip = chip,
                        isUndone = chip.logId in undoneLogIds,
                        onUndo = { onUndoChip(chip.logId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentConfirmationChip(
    chip: AppliedAgentChip,
    isUndone: Boolean,
    onUndo: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isUndone) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isUndone) adaptiveColors.border else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (isUndone) "${chip.label} (বাতিল)" else chip.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isUndone) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isUndone) {
                TextButton(
                    onClick = onUndo,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("undo_chip_${chip.logId}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "পূর্বাবস্থায় ফিরিয়ে আনুন",
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "পূর্বাবস্থায়",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LearnedMemoryBottomSheet(
    memories: List<UserMemoryEntity>,
    onDismiss: () -> Unit,
    onAddMemory: (String, String) -> Unit,
    onUpdateMemory: (String, String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAllMemories: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddOrEditDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<UserMemoryEntity?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AI যা শিখেছে",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = {
                        editingMemory = null
                        showAddOrEditDialog = true
                    },
                    modifier = Modifier.testTag("memory_add_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "নতুন মেমোরি যোগ করুন")
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "এই তথ্য শুধু আপনার ডিভাইসেই সংরক্ষিত থাকে। যেকোনো সময় সম্পাদনা বা মুছে ফেলতে পারেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (memories.isEmpty()) {
                Text(
                    text = "এখনও কোনো মেমোরি জমা হয়নি। চ্যাটে কথা বললে বা দোয়া লাইক/ডিসলাইক করলে AI এখানে আপনার পছন্দ শিখে রাখবে।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(memories, key = { it.id }) { mem ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, LocalAdaptiveColors.current.border),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${memoryTypeLabel(mem.type)} • ${memorySourceLabel(mem.source)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = mem.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingMemory = mem
                                        showAddOrEditDialog = true
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "সম্পাদনা করুন",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "মুছে ফেলুন",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_clear_all_button"),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("সব মুছুন")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAddOrEditDialog) {
        MemoryEditorDialog(
            initial = editingMemory,
            onDismiss = { showAddOrEditDialog = false },
            onSave = { type, text ->
                val target = editingMemory
                if (target == null) {
                    onAddMemory(type, text)
                } else {
                    onUpdateMemory(target.id, type, text)
                }
                showAddOrEditDialog = false
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("সব মেমোরি মুছবেন?") },
            text = { Text("AI এর শেখা সব পছন্দ ও তথ্য এই ডিভাইস থেকে স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAllMemories()
                    },
                ) {
                    Text("সব মুছুন", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("বাতিল")
                }
            },
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: UserMemoryEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    val types = listOf(
        UserMemoryType.LIKE,
        UserMemoryType.DISLIKE,
        UserMemoryType.TOPIC,
        UserMemoryType.ROUTINE,
        UserMemoryType.STYLE,
    )
    var selectedType by remember { mutableStateOf(initial?.type ?: UserMemoryType.TOPIC) }
    var text by remember { mutableStateOf(initial?.text.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন মেমোরি যোগ করুন" else "মেমোরি সম্পাদনা করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    types.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(memoryTypeLabel(t)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(160) },
                    label = { Text("বিস্তারিত") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedType, text) },
                enabled = text.isNotBlank(),
            ) {
                Text("সংরক্ষণ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        },
    )
}

@Composable
private fun ActionLogDialog(
    logs: List<AgentActionLogEntity>,
    onDismiss: () -> Unit,
    onUndo: (Long) -> Unit,
) {
    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI এর সাম্প্রতিক কাজ (সর্বশেষ ২০)") },
        text = {
            if (logs.isEmpty()) {
                Text(
                    text = "AI এখনও কোনো সেটিংস পরিবর্তন করেনি।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(logs, key = { it.id }) { log ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.summaryBn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "${formatter.format(Date(log.createdAt))}${if (log.isUndone) " • বাতিল" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!log.isUndone) {
                                    AssistChip(
                                        onClick = { onUndo(log.id) },
                                        label = { Text("পূর্বাবস্থায়") },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("বন্ধ করুন")
            }
        },
    )
}

private fun memoryTypeLabel(type: String): String = when (type) {
    UserMemoryType.LIKE -> "পছন্দ"
    UserMemoryType.DISLIKE -> "অপছন্দ"
    UserMemoryType.TOPIC -> "বিষয়"
    UserMemoryType.ROUTINE -> "রুটিন"
    UserMemoryType.STYLE -> "স্টাইল"
    else -> type
}

private fun memorySourceLabel(source: String): String = when (source) {
    UserMemorySource.CHAT -> "চ্যাট"
    UserMemorySource.FEEDBACK -> "প্রতিক্রিয়া"
    UserMemorySource.MANUAL -> "ম্যানুয়াল"
    else -> source
}

@Preview(showBackground = true, name = "AI Chat Light")
@Composable
private fun AiChatScreenLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        AiChatScreen(
            state = AiChatUiState(isAiConfigured = true),
            onBack = {},
            onOpenSettings = {},
            onSendMessage = {},
            onUndoAction = {},
            onAddMemory = { _, _ -> },
            onUpdateMemory = { _, _, _ -> },
            onDeleteMemory = {},
            onClearAllMemories = {},
            onClearChat = {},
            onClearStatus = {},
        )
    }
}

@Preview(showBackground = true, name = "AI Chat Dark")
@Composable
private fun AiChatScreenDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        AiChatScreen(
            state = AiChatUiState(isAiConfigured = true),
            onBack = {},
            onOpenSettings = {},
            onSendMessage = {},
            onUndoAction = {},
            onAddMemory = { _, _ -> },
            onUpdateMemory = { _, _, _ -> },
            onDeleteMemory = {},
            onClearAllMemories = {},
            onClearChat = {},
            onClearStatus = {},
        )
    }
}

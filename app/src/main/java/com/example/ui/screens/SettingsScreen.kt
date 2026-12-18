package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.backup.RestoreConflictStrategy
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.viewmodel.SettingsUiState

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onUpdateApiFields: (baseUrl: String, modelName: String, apiKeyInput: String, protocol: String) -> Unit,
    onStartEditingApi: () -> Unit,
    onSaveApi: () -> Unit,
    onTestApi: () -> Unit,
    onDeleteApi: () -> Unit,
    onToggleAiEnabled: (Boolean) -> Unit,
    onTogglePersonalization: (Boolean) -> Unit,
    onToggleChangeDuaOnAppOpen: (Boolean) -> Unit,
    onToggleRefreshOnUnlock: (Boolean) -> Unit,
    onToggleBedtimeProtection: (Boolean) -> Unit,
    onToggleBedtimeOverride: (Boolean) -> Unit,
    onUpdateBedtimeWindow: (Int, Int) -> Unit,
    onApplyRecommendedBedtimeHours: () -> Unit,
    onClearCustomBedtimeSchedule: () -> Unit = {},
    onSelectBedtimeDua: (String) -> Unit,
    onUpdatePersonalContext: (routineNote: String, focusKeywords: String, sleepHour: Int, wakeHour: Int) -> Unit,
    onSavePersonalContext: () -> Unit,
    onClearPersonalContext: () -> Unit,
    onResetLearnedPreferences: () -> Unit,
    onExportBackupToUri: (android.net.Uri, String, Boolean) -> Unit,
    onInspectBackupFromUri: (android.net.Uri, String) -> Unit,
    onConfirmRestoreBackup: (RestoreConflictStrategy) -> Unit,
    onDismissRestoreConfirmation: () -> Unit,
    onSyncUmmahApi: () -> Unit = {},
    onSyncOnlineSource: (String, String) -> Unit = { _, _ -> },
    onImportJsonUri: (android.net.Uri) -> Unit = {},
    onAddUserDua: (String, String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _, _ -> },
    onRestoreVerifiedSeed: () -> Unit = {},
    onClearStatus: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf("") }
    var pendingExportIncludeApi by remember { mutableStateOf(false) }
    var pendingImportPassphrase by remember { mutableStateOf("") }

    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportJsonUri(uri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null && pendingExportPassphrase.isNotEmpty()) {
            onExportBackupToUri(uri, pendingExportPassphrase, pendingExportIncludeApi)
        }
        pendingExportPassphrase = ""
        pendingExportIncludeApi = false
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && pendingImportPassphrase.isNotEmpty()) {
            onInspectBackupFromUri(uri, pendingImportPassphrase)
        }
        pendingImportPassphrase = ""
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "পিছনে যান",
                        )
                    }
                    Text(
                        text = "সেটিংস",
                        style = MaterialTheme.typography.titleLarge,
                    )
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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. AI API Configuration
                SettingsSectionCard(
                    icon = Icons.Outlined.Key,
                    title = "AI API কনফিগারেশন",
                ) {
                    Text(
                        text = "প্রোটোকল: ${state.aiProtocol} (Chat Completions)",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = InterFontFamily,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "API না দিলেও অ্যাপের লোকাল সুপারিশ ইঞ্জিন সম্পূর্ণ অফলাইনে কাজ করবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!state.isEditingApi && state.hasStoredApiKey) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, adaptiveColors.border),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Base URL: ${state.baseUrl}", fontFamily = InterFontFamily, style = MaterialTheme.typography.bodySmall)
                                Text("Model: ${state.modelName}", fontFamily = InterFontFamily, style = MaterialTheme.typography.bodySmall)
                                Text("API Key: •••••••• (Android Keystore এনক্রিপ্টেড)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onStartEditingApi,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("সম্পাদনা")
                            }
                            OutlinedButton(
                                onClick = onTestApi,
                                enabled = !state.isTestingConnection,
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text("টেস্ট")
                            }
                            OutlinedButton(
                                onClick = onDeleteApi,
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "মুছুন", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = state.baseUrl,
                            onValueChange = { onUpdateApiFields(it, state.modelName, state.apiKeyInput, state.aiProtocol) },
                            label = { Text("Base URL (যেমন https://api.openai.com/v1)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_base_url_input"),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.modelName,
                            onValueChange = { onUpdateApiFields(state.baseUrl, it, state.apiKeyInput, state.aiProtocol) },
                            label = { Text("Model Name (যেমন gpt-4o-mini)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_model_input"),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.apiKeyInput,
                            onValueChange = { onUpdateApiFields(state.baseUrl, state.modelName, it, state.aiProtocol) },
                            label = {
                                Text(
                                    if (state.hasStoredApiKey) "নতুন API Key (অপরিবর্তিত রাখতে খালি রাখুন)"
                                    else "API Key",
                                )
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input"),
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onSaveApi,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_api_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Text("সংরক্ষণ করুন")
                            }
                            OutlinedButton(
                                onClick = onTestApi,
                                enabled = !state.isTestingConnection,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("settings_test_api_button"),
                            ) {
                                if (state.isTestingConnection) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("সংযোগ পরীক্ষা")
                                }
                            }
                        }
                    }

                    state.connectionTestMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.connectionTestSuccess == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp).padding(top = 2.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "নিরাপত্তা নোট: API Key Android Keystore (AES-256-GCM) দিয়ে ডিভাইসে এনক্রিপ্টেড থাকে, তবে অনুরোধ পাঠানোর সময় ডিভাইস মেমরিতে ডিক্রিপ্ট হয়—তাই সীমিত খরচের (rate/budget capped) Key ব্যবহার করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // 2. Adaptive AI & Personalization Controls (unified, zero duplicate mode chips)
                SettingsSectionCard(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "অ্যাডাপ্টিভ এআই ও ব্যক্তিগতকরণ",
                ) {
                    SettingsSwitchRow(
                        label = "AI সুপারিশ ও অনুবাদ সহায়তা সক্রিয় করুন",
                        checked = state.aiEnabled,
                        onCheckedChange = onToggleAiEnabled,
                    )
                    HorizontalDivider(color = adaptiveColors.border)
                    SettingsSwitchRow(
                        label = "ব্যক্তিগত পছন্দ লার্নিং (Personalization)",
                        checked = state.personalizationEnabled,
                        onCheckedChange = onTogglePersonalization,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.routineNote,
                        onValueChange = {
                            onUpdatePersonalContext(it, state.focusKeywords, state.preferredSleepHour, state.preferredWakeHour)
                        },
                        label = { Text("দৈনন্দিন রুটিন (যেমন: রাতে পড়াশোনা, সকালে অফিস যাতায়াত)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("settings_routine_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.focusKeywords,
                        onValueChange = {
                            onUpdatePersonalContext(state.routineNote, it, state.preferredSleepHour, state.preferredWakeHour)
                        },
                        label = { Text("আগ্রহের বিষয় (যেমন: ঘুম, ভ্রমণ, জ্ঞান, ক্ষমা)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSavePersonalContext,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_context_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) {
                            Text("প্রসঙ্গ সংরক্ষণ")
                        }
                        OutlinedButton(
                            onClick = onClearPersonalContext,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("মুছুন")
                        }
                    }
                }

                // 3. Auto-Refresh (App Open & Phone Unlock) + Bedtime Protection
                AppBehaviorAndBedtimeSection(
                    behavior = state.appBehavior,
                    isBedtimeActiveNow = state.isCurrentlyInBedtimeProtection,
                    hasLearnedOrConfiguredSchedule = state.hasLearnedOrConfiguredBedtimeSchedule,
                    recommendedHours = state.recommendedBedtimeHours,
                    availableSleepingDuas = state.availableSleepingDuas,
                    onToggleChangeOnAppOpen = onToggleChangeDuaOnAppOpen,
                    onToggleRefreshOnUnlock = onToggleRefreshOnUnlock,
                    onToggleBedtimeProtection = onToggleBedtimeProtection,
                    onToggleBedtimeOverride = onToggleBedtimeOverride,
                    onUpdateBedtimeWindow = onUpdateBedtimeWindow,
                    onApplyRecommendedHours = onApplyRecommendedBedtimeHours,
                    onClearCustomSchedule = onClearCustomBedtimeSchedule,
                    onSelectBedtimeDua = onSelectBedtimeDua,
                )

                // 4. Theme Settings
                SettingsSectionCard(
                    icon = Icons.Outlined.Palette,
                    title = "থিম সেটিংস",
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.labelBn) },
                                modifier = Modifier.testTag("theme_chip_${mode.key}"),
                            )
                        }
                    }
                }

                // 5. Encrypted Backup & Restore
                BackupAndRestoreSection(
                    isBusy = state.isBackupBusy,
                    hasStoredApiKey = state.hasStoredApiKey,
                    onOpenExportDialog = { showExportDialog = true },
                    onOpenRestoreDialog = { showRestoreDialog = true },
                )

                // 6. Learned Preferences Summary & Reset
                SettingsSectionCard(
                    icon = Icons.Outlined.Psychology,
                    title = "শেখা পছন্দ ও লার্নিং রিসেট",
                ) {
                    if (state.learnedProfiles.isEmpty()) {
                        Text(
                            text = "এখনো কোনো ক্যাটাগরি পছন্দ প্রোফাইল তৈরি হয়নি। দোয়ায় লাইক/ডিসলাইক দিলে এখানে দেখাবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.learnedProfiles.forEach { prof ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(prof.category, fontFamily = InterFontFamily, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "স্কোর: ${"%.2f".format(prof.score)} (+${prof.likeCount}/-${prof.dislikeCount})",
                                    fontFamily = InterFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onResetLearnedPreferences,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_reset_learning_button"),
                    ) {
                        Text("লার্নিং প্রোফাইল ও ইতিহাস রিসেট করুন")
                    }
                }

                // 7. Secondary Technical Sync & Catalog Management
                SettingsSectionCard(
                    icon = Icons.Outlined.CloudSync,
                    title = "দোয়া সংগ্রহ ও সিঙ্ক (অ্যাডভান্সড)",
                ) {
                    Text(
                        text = state.ummahSyncSummary
                            ?: "দোয়া লাইব্রেরির জন্য UmmahAPI স্বয়ংক্রিয়ভাবে ব্যাকগ্রাউন্ডে সিঙ্ক হয়। প্রয়োজনে এখান থেকে ম্যানুয়াল সিঙ্ক বা JSON ইম্পোর্ট করতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showSyncDialog = true },
                            enabled = !state.isSyncingOnline,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_sync_sources_button"),
                        ) {
                            Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isSyncingOnline) "সিঙ্ক হচ্ছে..." else "API / সোর্স সিঙ্ক")
                        }
                        OutlinedButton(
                            onClick = { jsonPickerLauncher.launch(arrayOf("application/json", "text/plain")) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_import_json_button"),
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("JSON ইম্পোর্ট")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showAddUserDialog = true },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_add_user_dua_button"),
                        ) {
                            Text("ব্যক্তিগত দোয়া যোগ")
                        }
                        TextButton(
                            onClick = onRestoreVerifiedSeed,
                            modifier = Modifier.height(48.dp).testTag("settings_restore_seed_button"),
                        ) {
                            Text("মূল দোয়া পুনরুদ্ধার")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showSyncDialog) {
        OnlineDuaSyncDialog(
            existingSources = state.syncSources,
            ummahSyncSummary = state.ummahSyncSummary,
            isSyncing = state.isSyncingOnline,
            onDismiss = { showSyncDialog = false },
            onSyncUmmahApi = onSyncUmmahApi,
            onSync = onSyncOnlineSource,
        )
    }

    if (showAddUserDialog) {
        AddUserDuaDialog(
            onDismiss = { showAddUserDialog = false },
            onSubmit = onAddUserDua,
        )
    }

    if (showExportDialog) {
        BackupExportPassphraseDialog(
            hasStoredApiKey = state.hasStoredApiKey,
            onDismiss = { showExportDialog = false },
            onProceedCreateFile = { passphrase, includeKey ->
                pendingExportPassphrase = passphrase
                pendingExportIncludeApi = includeKey
                exportBackupLauncher.launch("adaptive-dua-backup.adbak")
            },
        )
    }

    if (showRestoreDialog) {
        BackupRestorePassphraseDialog(
            onDismiss = { showRestoreDialog = false },
            onPickFileWithPassphrase = { passphrase ->
                pendingImportPassphrase = passphrase
                restoreBackupLauncher.launch(arrayOf("*/*"))
            },
        )
    }

    state.pendingRestoreValidation?.let { valid ->
        RestoreConfirmationDialog(
            validation = valid,
            onDismiss = onDismissRestoreConfirmation,
            onConfirmRestore = onConfirmRestoreBackup,
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

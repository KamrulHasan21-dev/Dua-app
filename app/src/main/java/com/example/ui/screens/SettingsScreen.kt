package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SleepTimerOption
import com.example.data.backup.RestoreConflictStrategy
import com.example.data.local.prefs.BengaliCloudVoiceSettings
import com.example.data.local.prefs.BengaliTranslatorOption
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.VoiceSettings
import com.example.ui.components.AppTopBar
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.viewmodel.SettingsUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsSheetKind {
    NONE,
    NOTIFICATIONS,
    AUDIO,
    AI,
    BACKUP,
    ABOUT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onApplyRefreshInterval: (Int) -> Unit = {},
    onClearIntervalError: () -> Unit = {},
    onResetIntervalDefault: () -> Unit = {},
    onUpdateSleepSchedule: (Boolean, String, String) -> Unit = { _, _, _ -> },
    onResetSleepSchedule: () -> Unit = {},
    onUpdateApiFields: (baseUrl: String, modelName: String, apiKeyInput: String, protocol: String) -> Unit,
    onStartEditingApi: () -> Unit,
    onSaveApi: () -> Unit,
    onTestApi: () -> Unit,
    onDeleteApi: () -> Unit,
    onResetLearnedPreferences: () -> Unit,
    onExportBackupToUri: (Uri, String, Boolean) -> Unit,
    onInspectBackupFromUri: (Uri, String) -> Unit,
    onConfirmRestoreBackup: (RestoreConflictStrategy) -> Unit,
    onDismissRestoreConfirmation: () -> Unit,
    onClearStatus: () -> Unit,
    onUpdateVoiceSettings: ((VoiceSettings) -> VoiceSettings) -> Unit = {},
    onClearAudioCache: () -> Unit = {},
    onSetAiBubbleEnabled: (Boolean) -> Unit = {},
    onSetSleepTimerDefault: (String) -> Unit = {},
    onUpdateCloudVoiceFields: (keyInput: String, regionInput: String, voiceName: String) -> Unit = { _, _, _ -> },
    onSaveCloudVoiceConfig: () -> Unit = {},
    onClearCloudVoiceKey: () -> Unit = {},
    onVerifyCloudVoices: () -> Unit = {},
    onResetCloudVoiceUsage: () -> Unit = {},
    onTestBengaliVoice: () -> Unit = {},
    onUpdateHostedServerUrl: (String) -> Unit = {},
    onSaveHostedServerUrl: () -> Unit = {},
    onTestHostedServer: () -> Unit = {},
    onLoadMp3QuranReciters: () -> Unit = {},
    onOpenWidgetHub: () -> Unit = {},
) {
    val extra = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var activeSheet by remember { mutableStateOf(SettingsSheetKind.NONE) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showSleepEditDialog by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf("") }
    var pendingExportIncludeApi by remember { mutableStateOf(false) }
    var pendingImportPassphrase by remember { mutableStateOf("") }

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
            AppTopBar(
                title = "সেটিংস",
                onBack = onBack,
                backTestTag = "settings_back_button",
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 6.dp, bottom = 24.dp),
            ) {
                SettingsRowItem(
                    icon = Icons.Outlined.Notifications,
                    title = "বিজ্ঞপ্তি",
                    subtitle = "দোয়া, রিমাইন্ডার ও আপডেট",
                    onClick = { activeSheet = SettingsSheetKind.NOTIFICATIONS },
                    testTag = "settings_row_notifications",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))

                SettingsRowItem(
                    icon = Icons.Outlined.VolumeUp,
                    title = "অডিও",
                    subtitle = "তেলাওয়াত, গুণমান ও প্লেয়ার",
                    onClick = { activeSheet = SettingsSheetKind.AUDIO },
                    testTag = "settings_row_audio",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))

                SettingsRowItem(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "AI সেটিংস",
                    subtitle = "মডেল, ভাষা ও আচরণ",
                    onClick = { activeSheet = SettingsSheetKind.AI },
                    testTag = "settings_row_ai",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))

                SettingsRowItem(
                    icon = Icons.Outlined.GridView,
                    title = "উইজেট",
                    subtitle = "ডিজাইন ও কনটেন্ট",
                    onClick = onOpenWidgetHub,
                    testTag = "settings_row_widget",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))

                SettingsRowItem(
                    icon = Icons.Outlined.CloudUpload,
                    title = "ব্যাকআপ ও পুনরুদ্ধার",
                    subtitle = "ডেটা সংরক্ষণ ও রিস্টোর",
                    onClick = { activeSheet = SettingsSheetKind.BACKUP },
                    testTag = "settings_row_backup",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 20.dp))

                SettingsRowItem(
                    icon = Icons.Outlined.Info,
                    title = "অ্যাপ সম্পর্কে",
                    subtitle = "ভার্সন, ক্রেডিট ও নীতিমালা",
                    onClick = { activeSheet = SettingsSheetKind.ABOUT },
                    testTag = "settings_row_about",
                )
            }
        }
    }

    when (activeSheet) {
        SettingsSheetKind.NOTIFICATIONS -> {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = SettingsSheetKind.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                NotificationsSettingsSheetContent(
                    state = state,
                    onEditSleepSchedule = { showSleepEditDialog = true },
                    onResetSleepSchedule = onResetSleepSchedule,
                    onSetSleepTimerDefault = onSetSleepTimerDefault,
                    onOpenWidgetHub = {
                        activeSheet = SettingsSheetKind.NONE
                        onOpenWidgetHub()
                    },
                )
            }
        }

        SettingsSheetKind.AUDIO -> {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = SettingsSheetKind.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                AudioSettingsSheetContent(
                    state = state,
                    onUpdateVoiceSettings = onUpdateVoiceSettings,
                    onClearAudioCache = onClearAudioCache,
                    onUpdateCloudVoiceFields = onUpdateCloudVoiceFields,
                    onSaveCloudVoiceConfig = onSaveCloudVoiceConfig,
                    onClearCloudVoiceKey = onClearCloudVoiceKey,
                    onVerifyCloudVoices = onVerifyCloudVoices,
                    onResetCloudVoiceUsage = onResetCloudVoiceUsage,
                    onTestBengaliVoice = onTestBengaliVoice,
                    onUpdateHostedServerUrl = onUpdateHostedServerUrl,
                    onSaveHostedServerUrl = onSaveHostedServerUrl,
                    onTestHostedServer = onTestHostedServer,
                    onLoadMp3QuranReciters = onLoadMp3QuranReciters,
                )
            }
        }

        SettingsSheetKind.AI -> {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = SettingsSheetKind.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                AiSettingsSheetContent(
                    state = state,
                    onUpdateApiFields = onUpdateApiFields,
                    onStartEditingApi = onStartEditingApi,
                    onSaveApi = onSaveApi,
                    onTestApi = onTestApi,
                    onDeleteApi = onDeleteApi,
                    onSetAiBubbleEnabled = onSetAiBubbleEnabled,
                    onResetLearnedPreferences = onResetLearnedPreferences,
                    onResetIntervalDefault = onResetIntervalDefault,
                )
            }
        }

        SettingsSheetKind.BACKUP -> {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = SettingsSheetKind.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                        .navigationBarsPadding(),
                ) {
                    BackupAndRestoreSection(
                        isBusy = state.isBackupBusy,
                        hasStoredApiKey = state.hasStoredApiKey,
                        onOpenExportDialog = { showExportDialog = true },
                        onOpenRestoreDialog = { showRestoreDialog = true },
                    )
                }
            }
        }

        SettingsSheetKind.ABOUT -> {
            AboutAppDialog(
                lastUpdatedMillis = state.syncSources.maxOfOrNull { it.lastSyncedAt } ?: 0L,
                onDismiss = { activeSheet = SettingsSheetKind.NONE },
            )
        }

        SettingsSheetKind.NONE -> Unit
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

    if (showSleepEditDialog) {
        var startText by remember { mutableStateOf(state.sleepSchedule.startHHmm) }
        var endText by remember { mutableStateOf(state.sleepSchedule.endHHmm) }
        AlertDialog(
            onDismissRequest = { showSleepEditDialog = false },
            title = { Text("ঘুমের সময় সম্পাদনা") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it.take(5) },
                        label = { Text("শুরু (HH:mm)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { endText = it.take(5) },
                        label = { Text("শেষ (HH:mm)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateSleepSchedule(true, startText, endText)
                        showSleepEditDialog = false
                    },
                ) {
                    Text("সংরক্ষণ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSleepEditDialog = false }) {
                    Text("বাতিল")
                }
            },
        )
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun NotificationsSettingsSheetContent(
    state: SettingsUiState,
    onEditSleepSchedule: () -> Unit,
    onResetSleepSchedule: () -> Unit,
    onSetSleepTimerDefault: (String) -> Unit,
    onOpenWidgetHub: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "বিজ্ঞপ্তি ও সময়সূচি",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )

        // Sleep schedule
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = extra.surfaceSubtle,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ঘুমের সময়", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (state.sleepSchedule.enabled) {
                            "${state.sleepSchedule.startHHmm} – ${state.sleepSchedule.endHHmm}"
                        } else {
                            "বন্ধ"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onEditSleepSchedule) { Text("সম্পাদনা") }
                if (state.sleepSchedule.enabled) {
                    TextButton(onClick = onResetSleepSchedule) { Text("রিসেট") }
                }
            }
        }

        // Default Quran Sleep Timer
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("স্লিপ টাইমার ডিফল্ট", style = MaterialTheme.typography.labelLarge)
            val defaultOptions = listOf(
                SleepTimerOption.Off,
                SleepTimerOption.DurationMinutes(15),
                SleepTimerOption.DurationMinutes(30),
                SleepTimerOption.DurationMinutes(45),
                SleepTimerOption.DurationMinutes(60),
                SleepTimerOption.EndOfSurah,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                defaultOptions.forEach { option ->
                    FilterChip(
                        selected = state.sleepTimerDefaultKey == option.key,
                        onClick = { onSetSleepTimerDefault(option.key) },
                        label = { Text(option.labelBn()) },
                        modifier = Modifier.testTag("sleep_default_chip_${option.key}"),
                    )
                }
            }
        }

        // Widget rotation summary link
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = extra.surfaceSubtle,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenWidgetHub),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("উইজেট আপডেট সময়", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "প্রতি ~${state.refreshIntervalMinutes} মিনিটে স্বয়ংক্রিয় পরিবর্তন",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
            }
        }

        // Battery tip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, extra.border),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.BatteryChargingFull,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "সময়মতো রিমাইন্ডার ও উইজেট আপডেট পেতে ফোনের App Info থেকে Battery Usage 'Unrestricted' এবং Autostart চালু রাখুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AudioSettingsSheetContent(
    state: SettingsUiState,
    onUpdateVoiceSettings: ((VoiceSettings) -> VoiceSettings) -> Unit,
    onClearAudioCache: () -> Unit,
    onUpdateCloudVoiceFields: (String, String, String) -> Unit,
    onSaveCloudVoiceConfig: () -> Unit,
    onClearCloudVoiceKey: () -> Unit,
    onVerifyCloudVoices: () -> Unit,
    onResetCloudVoiceUsage: () -> Unit,
    onTestBengaliVoice: () -> Unit,
    onUpdateHostedServerUrl: (String) -> Unit,
    onSaveHostedServerUrl: () -> Unit,
    onTestHostedServer: () -> Unit,
    onLoadMp3QuranReciters: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    val vs = state.voiceSettings
    val cloudCfg = state.cloudVoiceSettings
    val limit = BengaliCloudVoiceSettings.FREE_MONTHLY_CHAR_LIMIT
    val usedFraction = (cloudCfg.monthlyCharsUsed.toFloat() / limit.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "অডিও ও তেলাওয়াত",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )

        // Reciter picker
        Text("ক্বারী নির্বাচন", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReciterOption.AL_QURAN_CLOUD_RECITERS.forEach { reciter ->
                FilterChip(
                    selected = vs.quranReciter == reciter.editionId,
                    onClick = {
                        onUpdateVoiceSettings {
                            it.copy(quranReciter = reciter.editionId, reciterId = reciter.editionId)
                        }
                    },
                    label = { Text(reciter.labelBn, maxLines = 1) },
                    modifier = Modifier.testTag("quran_reciter_chip_${reciter.editionId}"),
                )
            }
        }

        // Quran with Bengali toggle
        SettingsSwitchRow(
            title = "বাংলা অর্থসহ শুনুন",
            subtitle = "আসল বাংলা অডিও থাকলে সেটি, না থাকলে এআই ভয়েস",
            checked = vs.quranWithBengali,
            onCheckedChange = { checked -> onUpdateVoiceSettings { it.copy(quranWithBengali = checked) } },
            testTag = "switch_quran_with_bengali",
        )

        // AI voice fallback for duas
        SettingsSwitchRow(
            title = "আসল অডিও না থাকলে এআই ভয়েস ব্যবহার করুন",
            subtitle = "প্রকৃত তিলাওয়াত না থাকলে ডিভাইস TTS ব্যবহার হবে (কুরআনে নয়)",
            checked = vs.useAiVoiceFallback,
            onCheckedChange = { checked -> onUpdateVoiceSettings { it.copy(useAiVoiceFallback = checked) } },
            testTag = "switch_use_ai_voice_fallback",
        )

        // Last-resort AI voice for Quran Bengali
        SettingsSwitchRow(
            title = "এআই ভয়েস (শেষ উপায়)",
            subtitle = "আসল বাংলা কণ্ঠ না থাকলে তবেই ক্লাউড বা ফোনের AI ভয়েস ব্যবহার হবে",
            checked = vs.quranAiVoiceEnabled,
            onCheckedChange = { checked -> onUpdateVoiceSettings { it.copy(quranAiVoiceEnabled = checked) } },
            testTag = "switch_quran_ai_voice_enabled",
        )

        SettingsSwitchRow(
            title = "অর্থ শুনুন (দোয়া)",
            subtitle = "আরবি শেষ হলে বাংলা অর্থ TTS-এ পাঠ করবে",
            checked = vs.readBengaliMeaning,
            onCheckedChange = { checked -> onUpdateVoiceSettings { it.copy(readBengaliMeaning = checked) } },
            testTag = "switch_read_bengali_meaning",
        )

        SettingsSwitchRow(
            title = "অটো-প্লে",
            subtitle = "হোমে নতুন দোয়া এলে স্বয়ংক্রিয়ভাবে চালু হবে",
            checked = vs.autoPlay,
            onCheckedChange = { checked -> onUpdateVoiceSettings { it.copy(autoPlay = checked) } },
            testTag = "switch_auto_play",
        )

        // Speed & Repeat
        Text("প্লেব্যাক গতি", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceSettings.SPEED_OPTIONS.forEach { speed ->
                val label = when {
                    kotlin.math.abs(speed - 0.75f) < 0.01f -> "0.75x"
                    kotlin.math.abs(speed - 1.25f) < 0.01f -> "1.25x"
                    else -> "1x"
                }
                FilterChip(
                    selected = kotlin.math.abs(vs.playbackSpeed - speed) < 0.01f,
                    onClick = { onUpdateVoiceSettings { it.copy(playbackSpeed = speed) } },
                    label = { Text(label) },
                )
            }
        }

        Text("পুনরাবৃত্তি", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceSettings.REPEAT_OPTIONS.forEach { count ->
                FilterChip(
                    selected = vs.repeatCount == count,
                    onClick = { onUpdateVoiceSettings { it.copy(repeatCount = count) } },
                    label = { Text("$count বার") },
                )
            }
        }

        Text("বাংলা অনুবাদক", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BengaliTranslatorOption.DEFAULTS.forEach { translator ->
                FilterChip(
                    selected = vs.bengaliTranslatorId == translator.id,
                    onClick = { onUpdateVoiceSettings { it.copy(bengaliTranslatorId = translator.id) } },
                    label = { Text(translator.labelBn, maxLines = 1) },
                )
            }
        }

        Text("বাংলা ভয়েস গতি", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceSettings.BN_SPEED_OPTIONS.forEach { bnSpeed ->
                val label = when {
                    bnSpeed < 0.9f -> "০.৮×"
                    bnSpeed > 1.1f -> "১.২×"
                    else -> "১×"
                }
                FilterChip(
                    selected = kotlin.math.abs(vs.bengaliVoiceSpeed - bnSpeed) < 0.05f,
                    onClick = { onUpdateVoiceSettings { it.copy(bengaliVoiceSpeed = bnSpeed) } },
                    label = { Text(label) },
                )
            }
        }

        HorizontalDivider(color = extra.divider)

        // Hosted Bengali audio server
        Text("বাংলা অডিও সার্ভার (ঐচ্ছিক)", style = MaterialTheme.typography.titleSmall)
        Text(
            text = "শুধু নিজস্ব manifest.json বাংলা অডিও সার্ভারের জন্য। quran-json.risanb.com এখন ‘বাংলা অনুবাদক’-এ যুক্ত আছে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = state.hostedServerUrlInput,
            onValueChange = onUpdateHostedServerUrl,
            placeholder = { Text("https://example.com/quran-bn") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("hosted_bn_audio_url_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSaveHostedServerUrl, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("সংরক্ষণ")
            }
            OutlinedButton(
                onClick = onTestHostedServer,
                enabled = !state.hostedServerTesting,
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Text("পরীক্ষা")
            }
        }
        state.hostedServerTestMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.hostedServerTestSuccess == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }

        // MP3Quran mode
        SettingsSwitchRow(
            title = "পুরো সূরা একটানা (শুধু আরবি)",
            subtitle = "MP3Quran — শুধু আরবি তিলাওয়াত",
            checked = vs.mp3QuranFullSurahMode,
            onCheckedChange = { checked ->
                onUpdateVoiceSettings { it.copy(mp3QuranFullSurahMode = checked) }
                if (checked) onLoadMp3QuranReciters()
            },
            testTag = "switch_mp3quran_full_surah_mode",
        )
        if (vs.mp3QuranFullSurahMode && state.mp3QuranReciters.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.mp3QuranReciters.take(40).forEach { reciter ->
                    FilterChip(
                        selected = vs.mp3QuranReciterId == reciter.id,
                        onClick = { onUpdateVoiceSettings { it.copy(mp3QuranReciterId = reciter.id) } },
                        label = { Text(reciter.displayLabel, maxLines = 1) },
                    )
                }
            }
        }

        HorizontalDivider(color = extra.divider)

        // Azure Cloud Bengali voice
        Text("বাংলা ভয়েস (ক্লাউড)", style = MaterialTheme.typography.titleSmall)
        Text(
            text = "বাংলা Neural মডেল: bn-BD (নবনিতা/প্রদ্বীপ) এবং bn-IN (তানিশা/ভাস্কর)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = state.cloudVoiceKeyInput,
            onValueChange = { key -> onUpdateCloudVoiceFields(key, state.cloudVoiceRegionInput, state.cloudVoiceNameInput) },
            label = { Text(if (cloudCfg.isConfigured) "Azure Speech কী (সংরক্ষিত)" else "Azure Speech কী") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.cloudVoiceRegionInput,
            onValueChange = { region -> onUpdateCloudVoiceFields(state.cloudVoiceKeyInput, region, state.cloudVoiceNameInput) },
            label = { Text("Azure রিজিয়ন") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.availableCloudVoices.forEach { voice ->
                FilterChip(
                    selected = state.cloudVoiceNameInput == voice.shortName,
                    onClick = { onUpdateCloudVoiceFields(state.cloudVoiceKeyInput, state.cloudVoiceRegionInput, voice.shortName) },
                    label = { Text(voice.labelBn, maxLines = 1) },
                    modifier = Modifier.testTag("cloud_voice_chip_${voice.shortName}"),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSaveCloudVoiceConfig, modifier = Modifier.weight(1f).height(48.dp)) {
                Text("সংরক্ষণ")
            }
            if (cloudCfg.isConfigured) {
                OutlinedButton(onClick = onClearCloudVoiceKey, modifier = Modifier.height(48.dp)) { Text("মুছুন") }
                OutlinedButton(onClick = onVerifyCloudVoices, enabled = !state.isFetchingCloudVoices, modifier = Modifier.height(48.dp)) {
                    Text("যাচাই")
                }
            }
        }
        LinearProgressIndicator(progress = { usedFraction }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "ব্যবহার: ${cloudCfg.monthlyCharsUsed} / 500,000 অক্ষর",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (cloudCfg.monthlyCharsUsed > 0L) {
                TextButton(onClick = onResetCloudVoiceUsage) { Text("রিসেট") }
            }
        }

        // Diagnostic Bengali voice test
        val vt = state.voiceTestState
        OutlinedButton(
            onClick = onTestBengaliVoice,
            enabled = !vt.isTesting,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_bengali_voice_button"),
        ) {
            if (vt.isTesting) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text("বাংলা ভয়েস পরীক্ষা করুন")
        }
        vt.summaryBn?.let { summary ->
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = when (vt.succeeded) {
                    true -> MaterialTheme.colorScheme.primary
                    false -> MaterialTheme.colorScheme.error
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        val cacheMb = "%.1f".format(state.audioCacheBytes / (1024f * 1024f))
        OutlinedButton(
            onClick = onClearAudioCache,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_clear_audio_cache_button"),
        ) {
            Text("অডিও ক্যাশ মুছুন ($cacheMb MB / 100 MB)")
        }
    }
}

@Composable
private fun AiSettingsSheetContent(
    state: SettingsUiState,
    onUpdateApiFields: (String, String, String, String) -> Unit,
    onStartEditingApi: () -> Unit,
    onSaveApi: () -> Unit,
    onTestApi: () -> Unit,
    onDeleteApi: () -> Unit,
    onSetAiBubbleEnabled: (Boolean) -> Unit,
    onResetLearnedPreferences: () -> Unit,
    onResetIntervalDefault: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "AI সেটিংস",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Text(
            text = "প্রোটোকল: ${state.aiProtocol} • API না দিলেও লোকাল ফিচার অফলাইনে কাজ করবে।",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!state.isEditingApi && state.hasStoredApiKey) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extra.surfaceSubtle,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Base URL: ${state.baseUrl}", fontFamily = InterFontFamily, style = MaterialTheme.typography.bodySmall)
                    Text("Model: ${state.modelName}", fontFamily = InterFontFamily, style = MaterialTheme.typography.bodySmall)
                    Text("API Key: •••••••• (Keystore এনক্রিপ্টেড)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onStartEditingApi, modifier = Modifier.weight(1f).height(48.dp)) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("সম্পাদনা")
                }
                OutlinedButton(onClick = onTestApi, enabled = !state.isTestingConnection, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("টেস্ট")
                }
                OutlinedButton(onClick = onDeleteApi, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "মুছুন", tint = MaterialTheme.colorScheme.error)
                }
            }
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true),
                    onClick = {
                        val nextModel = if (state.modelName.isBlank() || state.modelName.startsWith("gpt-")) {
                            "gemini-2.5-flash"
                        } else {
                            state.modelName
                        }
                        onUpdateApiFields(
                            com.example.data.remote.OpenAiCompatibleProvider.GEMINI_OPENAI_BASE_URL,
                            nextModel,
                            state.apiKeyInput,
                            state.aiProtocol,
                        )
                    },
                    label = { Text("Gemini (OpenAI)") },
                    modifier = Modifier.testTag("settings_preset_gemini"),
                )
                FilterChip(
                    selected = state.baseUrl.contains("api.openai.com", ignoreCase = true),
                    onClick = {
                        val nextModel = if (state.modelName.isBlank() || state.modelName.startsWith("gemini-")) {
                            "gpt-4o-mini"
                        } else {
                            state.modelName
                        }
                        onUpdateApiFields(
                            com.example.data.remote.OpenAiCompatibleProvider.OPENAI_DEFAULT_BASE_URL,
                            nextModel,
                            state.apiKeyInput,
                            state.aiProtocol,
                        )
                    },
                    label = { Text("OpenAI") },
                    modifier = Modifier.testTag("settings_preset_openai"),
                )
            }
            OutlinedTextField(
                value = state.baseUrl,
                onValueChange = { onUpdateApiFields(it, state.modelName, state.apiKeyInput, state.aiProtocol) },
                label = { Text("Base URL") },
                placeholder = { Text("https://generativelanguage.googleapis.com/v1beta/openai") },
                supportingText = if (
                    state.baseUrl.contains("generativelanguage.googleapis.com", ignoreCase = true) &&
                    !state.baseUrl.contains("/openai", ignoreCase = true)
                ) {
                    { Text("Gemini-র জন্য স্বয়ংক্রিয়ভাবে /v1beta/openai ব্যবহার হবে") }
                } else null,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("settings_base_url_input"),
            )
            OutlinedTextField(
                value = state.modelName,
                onValueChange = { onUpdateApiFields(state.baseUrl, it, state.apiKeyInput, state.aiProtocol) },
                label = { Text("Model Name") },
                placeholder = { Text("gemini-2.5-flash") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("settings_model_input"),
            )
            OutlinedTextField(
                value = state.apiKeyInput,
                onValueChange = { onUpdateApiFields(state.baseUrl, state.modelName, it, state.aiProtocol) },
                label = { Text(if (state.hasStoredApiKey) "নতুন API Key" else "API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSaveApi, modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_api_button")) {
                    Text("সংরক্ষণ")
                }
                OutlinedButton(onClick = onTestApi, enabled = !state.isTestingConnection, modifier = Modifier.weight(1f).height(48.dp)) {
                    if (state.isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("টেস্ট")
                    }
                }
            }
        }

        state.connectionTestMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.connectionTestSuccess == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }

        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "API Key Android Keystore (AES-256-GCM) দিয়ে ডিভাইসে এনক্রিপ্টেড থাকে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDivider(color = extra.divider)

        SettingsSwitchRow(
            title = "ভাসমান AI বাবল",
            subtitle = "হোম ও লাইব্রেরি স্ক্রিনে চ্যাট বাবল দেখান",
            checked = state.aiBubbleEnabled,
            onCheckedChange = onSetAiBubbleEnabled,
            testTag = "switch_ai_bubble_enabled",
        )

        if (state.aiManagedMeta.intervalSetByAi) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("AI ইন্টারভাল: ${state.refreshIntervalMinutes} মি.", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onResetIntervalDefault) { Text("রিসেট") }
            }
        }

        OutlinedButton(
            onClick = onResetLearnedPreferences,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_reset_learning_button"),
        ) {
            Text("লার্নিং প্রোফাইল ও ইতিহাস রিসেট করুন")
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun AboutAppDialog(
    lastUpdatedMillis: Long,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }
    val lastUpdatedLabel = remember(lastUpdatedMillis) {
        if (lastUpdatedMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(lastUpdatedMillis))
        } else {
            "অন্তর্ভুক্ত অফলাইন ডেটা"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adaptive Dua") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ভার্সন: $versionName", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "সর্বশেষ আপডেট: $lastUpdatedLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("about_last_updated_text"),
                )
                HorizontalDivider()
                Text(
                    text = "ক্রেডিট: কুরআন ও সহীহ দোয়ার উন্মুক্ত উৎস (Al Quran Cloud, Quran.com, Hisn al-Muslim) ব্যবহার করে নির্মিত।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "গোপনীয়তা নীতি: আপনার প্রিয় দোয়া, সংগ্রহ, মেমোরি ও API Key শুধু এই ডিভাইসেই সংরক্ষিত থাকে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
        },
    )
}

@Preview(showBackground = true, name = "Settings Light")
@Composable
private fun SettingsLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        SettingsScreen(
            state = SettingsUiState(),
            onBack = {},
            onSetThemeMode = {},
            onUpdateApiFields = { _, _, _, _ -> },
            onStartEditingApi = {},
            onSaveApi = {},
            onTestApi = {},
            onDeleteApi = {},
            onResetLearnedPreferences = {},
            onExportBackupToUri = { _, _, _ -> },
            onInspectBackupFromUri = { _, _ -> },
            onConfirmRestoreBackup = {},
            onDismissRestoreConfirmation = {},
            onClearStatus = {},
        )
    }
}

@Preview(showBackground = true, name = "Settings Dark")
@Composable
private fun SettingsDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        SettingsScreen(
            state = SettingsUiState(),
            onBack = {},
            onSetThemeMode = {},
            onUpdateApiFields = { _, _, _, _ -> },
            onStartEditingApi = {},
            onSaveApi = {},
            onTestApi = {},
            onDeleteApi = {},
            onResetLearnedPreferences = {},
            onExportBackupToUri = { _, _, _ -> },
            onInspectBackupFromUri = { _, _ -> },
            onConfirmRestoreBackup = {},
            onDismissRestoreConfirmation = {},
            onClearStatus = {},
        )
    }
}

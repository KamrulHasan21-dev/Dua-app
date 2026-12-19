package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.backup.RestoreConflictStrategy
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.SettingsUiState
import com.example.worker.RotationScheduler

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
    onExportBackupToUri: (android.net.Uri, String, Boolean) -> Unit,
    onInspectBackupFromUri: (android.net.Uri, String) -> Unit,
    onConfirmRestoreBackup: (RestoreConflictStrategy) -> Unit,
    onDismissRestoreConfirmation: () -> Unit,
    onSyncUmmahApi: () -> Unit = {},
    onOpenDuaCollection: () -> Unit = {},
    onSyncOnlineSource: (String, String) -> Unit = { _, _ -> },
    onImportJsonUri: (android.net.Uri) -> Unit = {},
    onAddUserDua: (String, String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _, _ -> },
    onRestoreVerifiedSeed: () -> Unit = {},
    onClearStatus: () -> Unit,
    onUpdateVoiceSettings: ((com.example.data.local.prefs.VoiceSettings) -> com.example.data.local.prefs.VoiceSettings) -> Unit = {},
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
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val animationsEnabled = rememberAnimationsEnabled()
    var showExportDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var showSleepEditDialog by remember { mutableStateOf(false) }
    var customIntervalText by remember(state.refreshIntervalMinutes) {
        mutableStateOf(state.refreshIntervalMinutes.toString())
    }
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
                // 1. Widget Auto-Rotation Schedule & OEM Battery Guidance
                SettingsSectionCard(
                    icon = Icons.Outlined.Schedule,
                    title = "উইজেট স্বয়ংক্রিয় পরিবর্তন",
                ) {
                    Text(
                        text = "প্রতি ~${state.refreshIntervalMinutes} মিনিটে দোয়া পরিবর্তন হয় (সিস্টেম সময় একটু আগে-পরে করতে পারে)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RotationScheduler.PRESET_INTERVALS_MINUTES.forEach { preset ->
                            FilterChip(
                                selected = state.refreshIntervalMinutes == preset,
                                onClick = {
                                    customIntervalText = preset.toString()
                                    onApplyRefreshInterval(preset)
                                },
                                label = { Text("${preset}মি") },
                                modifier = Modifier.testTag("interval_preset_$preset"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customIntervalText,
                            onValueChange = { raw ->
                                customIntervalText = raw.filter { it.isDigit() }.take(4)
                                onClearIntervalError()
                            },
                            label = { Text("কাস্টম মিনিট (১৫–১৪৪০)") },
                            singleLine = true,
                            isError = state.refreshIntervalError != null,
                            supportingText = state.refreshIntervalError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_interval_input"),
                        )
                        Button(
                            onClick = {
                                val parsed = customIntervalText.toIntOrNull() ?: 0
                                onApplyRefreshInterval(parsed)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("custom_interval_apply_button"),
                        ) {
                            Text("প্রয়োগ")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "শুধুমাত্র ব্যাটারি লো না থাকলে অফলাইন যাচাইকৃত দোয়া থেকে স্বয়ংক্রিয়ভাবে পরিবর্তন চলে — এতে নেটওয়ার্ক বা অতিরিক্ত ব্যাটারি খরচ হয় না।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, adaptiveColors.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BatteryChargingFull,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ব্যাটারি সেভার টিপস: কিছু ফোনে (যেমন Flyme, MIUI, ColorOS) ব্যাকগ্রাউন্ড কাজ সীমিত থাকে। সময়মতো উইজেট আপডেট পেতে ফোনের App Info থেকে Autostart চালু রাখুন এবং Battery Usage 'Unrestricted' দিন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 1b. Read-only AI-managed settings summary (interval, sleep schedule)
                if (state.aiManagedMeta.intervalSetByAi || state.aiManagedMeta.sleepSetByAi || state.sleepSchedule.enabled) {
                    SettingsSectionCard(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "AI সেট করা সেটিংস",
                    ) {
                        if (state.aiManagedMeta.intervalSetByAi) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "রিফ্রেশ ইন্টারভাল: ${state.refreshIntervalMinutes} মিনিট",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onResetIntervalDefault,
                                    modifier = Modifier.height(48.dp).testTag("ai_reset_interval_button"),
                                ) {
                                    Text("রিসেট")
                                }
                            }
                        }
                        if (state.aiManagedMeta.sleepSetByAi || state.sleepSchedule.enabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (state.sleepSchedule.enabled) {
                                        "ঘুমের সময়: ${state.sleepSchedule.startHHmm}–${state.sleepSchedule.endHHmm}"
                                    } else {
                                        "ঘুমের সময়: বন্ধ"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { showSleepEditDialog = true },
                                    modifier = Modifier.height(48.dp).testTag("ai_edit_sleep_button"),
                                ) {
                                    Text("সম্পাদনা")
                                }
                                TextButton(
                                    onClick = onResetSleepSchedule,
                                    modifier = Modifier.height(48.dp).testTag("ai_reset_sleep_button"),
                                ) {
                                    Text("রিসেট")
                                }
                            }
                        }
                    }
                }

                // 2. AI API Configuration (for on-demand AI translation & recommendation refresh)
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
                        text = "API না দিলেও অ্যাপের লোকাল সুপারিশ ইঞ্জিন ও উইজেট সম্পূর্ণ অফলাইনে কাজ করবে।",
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
                            val saveInteraction = remember { MutableInteractionSource() }
                            val testInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = onSaveApi,
                                interactionSource = saveInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .pressScale(animationsEnabled, saveInteraction)
                                    .testTag("settings_save_api_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Text("সংরক্ষণ করুন")
                            }
                            OutlinedButton(
                                onClick = onTestApi,
                                enabled = !state.isTestingConnection,
                                interactionSource = testInteraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .pressScale(animationsEnabled, testInteraction)
                                    .testTag("settings_test_api_button"),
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

                // 3. Theme Settings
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

                // 3b. Voice & Audio Playback Settings
                SettingsSectionCard(
                    icon = Icons.Outlined.VolumeUp,
                    title = "ভয়েস ও অডিও প্লেব্যাক",
                ) {
                    val vs = state.voiceSettings
                    Text(
                        text = "কারি নির্বাচন (Al Quran Cloud)",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.example.data.local.prefs.ReciterOption.AL_QURAN_CLOUD_RECITERS.forEach { reciter ->
                            FilterChip(
                                selected = vs.reciterId == reciter.editionId,
                                onClick = { onUpdateVoiceSettings { it.copy(reciterId = reciter.editionId) } },
                                label = { Text(reciter.labelBn) },
                                modifier = Modifier.testTag("reciter_chip_${reciter.editionId}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = "প্লেব্যাক গতি", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.data.local.prefs.VoiceSettings.SPEED_OPTIONS.forEach { speed ->
                            val label = when {
                                kotlin.math.abs(speed - 0.75f) < 0.01f -> "0.75x"
                                kotlin.math.abs(speed - 1.25f) < 0.01f -> "1.25x"
                                else -> "1x"
                            }
                            FilterChip(
                                selected = kotlin.math.abs(vs.playbackSpeed - speed) < 0.01f,
                                onClick = { onUpdateVoiceSettings { it.copy(playbackSpeed = speed) } },
                                label = { Text(label) },
                                modifier = Modifier.testTag("speed_chip_$label"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = "পুনরাবৃত্তি", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.data.local.prefs.VoiceSettings.REPEAT_OPTIONS.forEach { count ->
                            FilterChip(
                                selected = vs.repeatCount == count,
                                onClick = { onUpdateVoiceSettings { it.copy(repeatCount = count) } },
                                label = { Text("${count} বার") },
                                modifier = Modifier.testTag("repeat_chip_$count"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("অর্থ শুনুন", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "আরবি শেষ হলে বাংলা অর্থ TTS-এ পাঠ করবে (bn-BD ভয়েস প্রয়োজন)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vs.readBengaliMeaning,
                            onCheckedChange = { checked ->
                                onUpdateVoiceSettings { it.copy(readBengaliMeaning = checked) }
                            },
                            modifier = Modifier.testTag("switch_read_bengali_meaning"),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("অটো-প্লে", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "হোমে নতুন দোয়া এলে স্বয়ংক্রিয়ভাবে অডিও চালু হবে (ডিফল্ট বন্ধ)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vs.autoPlay,
                            onCheckedChange = { checked ->
                                onUpdateVoiceSettings { it.copy(autoPlay = checked) }
                            },
                            modifier = Modifier.testTag("switch_auto_play"),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("আসল অডিও না থাকলে এআই ভয়েস ব্যবহার করুন", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "প্রকৃত তিলাওয়াত না থাকলে ডিভাইসের মেশিন ভয়েস (TTS) দিয়ে দোয়া শোনাবে — কুরআনের আয়াতে কখনোই নয়",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vs.useAiVoiceFallback,
                            onCheckedChange = { checked ->
                                onUpdateVoiceSettings { it.copy(useAiVoiceFallback = checked) }
                            },
                            modifier = Modifier.testTag("switch_use_ai_voice_fallback"),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val cacheMb = "%.1f".format(state.audioCacheBytes / (1024f * 1024f))
                    OutlinedButton(
                        onClick = onClearAudioCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_clear_audio_cache_button"),
                    ) {
                        Text("অডিও ক্যাশ মুছুন ($cacheMb MB / 100 MB)")
                    }
                }

                // 3b2. Quran Listening Settings ("কুরআন শোনা") — shared single source of truth with Mini-Player sheet
                SettingsSectionCard(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "কুরআন শোনা",
                ) {
                    val vs = state.voiceSettings
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("বাংলা অর্থসহ শুনুন", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "আসল বাংলা অডিও থাকলে সেটি, না থাকলে এআই ভয়েস",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vs.quranWithBengali,
                            onCheckedChange = { checked ->
                                onUpdateVoiceSettings { it.copy(quranWithBengali = checked) }
                            },
                            modifier = Modifier.testTag("switch_quran_with_bengali"),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("ক্বারী (কুরআন তিলাওয়াত)", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.example.data.local.prefs.ReciterOption.AL_QURAN_CLOUD_RECITERS.forEach { reciter ->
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

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("বাংলা অনুবাদক", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.example.data.local.prefs.BengaliTranslatorOption.DEFAULTS.forEach { translator ->
                            FilterChip(
                                selected = vs.bengaliTranslatorId == translator.id,
                                onClick = {
                                    onUpdateVoiceSettings { it.copy(bengaliTranslatorId = translator.id) }
                                },
                                label = { Text("${translator.labelBn} (${translator.providerName})", maxLines = 1) },
                                modifier = Modifier.testTag("bn_translator_chip_${translator.id}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("বাংলা ভয়েস গতি", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.data.local.prefs.VoiceSettings.BN_SPEED_OPTIONS.forEach { bnSpeed ->
                            val label = when {
                                bnSpeed < 0.9f -> "০.৮×"
                                bnSpeed > 1.1f -> "১.২×"
                                else -> "১×"
                            }
                            FilterChip(
                                selected = kotlin.math.abs(vs.bengaliVoiceSpeed - bnSpeed) < 0.05f,
                                onClick = { onUpdateVoiceSettings { it.copy(bengaliVoiceSpeed = bnSpeed) } },
                                label = { Text(label) },
                                modifier = Modifier.testTag("bn_speed_chip_${(bnSpeed * 10).toInt()}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = adaptiveColors.border)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Hosted Bengali audio server (optional human voice, preferred #1)
                    Text(
                        text = "বাংলা অডিও সার্ভার (ঐচ্ছিক)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "নিজস্ব HTTP/HTTPS বেস URL দিন যেখানে manifest.json ও বাংলা অর্থের MP3 আছে। খালি থাকলে এড়িয়ে যাবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.hostedServerUrlInput,
                        onValueChange = onUpdateHostedServerUrl,
                        label = { Text("বাংলা অডিও সার্ভার (ঐচ্ছিক)") },
                        placeholder = { Text("https://example.com/quran-bn") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hosted_bn_audio_url_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onSaveHostedServerUrl,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hosted_bn_audio_save_button"),
                        ) {
                            Text("সংরক্ষণ", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onTestHostedServer,
                            enabled = !state.hostedServerTesting,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("hosted_bn_audio_test_button"),
                        ) {
                            if (state.hostedServerTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("পরীক্ষা করুন", maxLines = 1)
                        }
                    }
                    state.hostedServerTestMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.hostedServerTestSuccess == true) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.testTag("hosted_bn_audio_test_result"),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = adaptiveColors.border)
                    Spacer(modifier = Modifier.height(12.dp))

                    // MP3Quran full-surah continuous Arabic-only mode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("পুরো সূরা একটানা (শুধু আরবি)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "MP3Quran — শুধু আরবি তিলাওয়াত, বাংলা অর্থসহ নয়",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vs.mp3QuranFullSurahMode,
                            onCheckedChange = { checked ->
                                onUpdateVoiceSettings { it.copy(mp3QuranFullSurahMode = checked) }
                                if (checked) onLoadMp3QuranReciters()
                            },
                            modifier = Modifier.testTag("switch_mp3quran_full_surah_mode"),
                        )
                    }
                    if (vs.mp3QuranFullSurahMode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        if (state.isLoadingMp3QuranReciters) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("MP3Quran ক্বারী তালিকা লোড হচ্ছে…", style = MaterialTheme.typography.bodySmall)
                            }
                        } else if (state.mp3QuranReciters.isNotEmpty()) {
                            Text("MP3Quran ক্বারী", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.mp3QuranReciters.take(40).forEach { reciter ->
                                    val selected = vs.mp3QuranReciterId == reciter.id ||
                                        (vs.mp3QuranReciterId.isBlank() && reciter == state.mp3QuranReciters.first())
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            onUpdateVoiceSettings { it.copy(mp3QuranReciterId = reciter.id) }
                                        },
                                        label = { Text(reciter.displayLabel, maxLines = 1) },
                                        modifier = Modifier.testTag("mp3quran_reciter_chip_${reciter.id}"),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = adaptiveColors.border)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Last-resort AI voice switch (default OFF)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("এআই ভয়েস (শেষ উপায়)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "আসল বাংলা কণ্ঠ না থাকলে তবেই ক্লাউড বা ফোনের AI ভয়েস ব্যবহার হবে (ডিফল্ট বন্ধ — বন্ধ থাকলে শুধু লেখা হাইলাইট থাকবে)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = vs.quranAiVoiceEnabled,
                            onCheckedChange = { checked ->
                                onUpdateVoiceSettings { it.copy(quranAiVoiceEnabled = checked) }
                            },
                            modifier = Modifier.testTag("switch_quran_ai_voice_enabled"),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = adaptiveColors.border)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Azure Speech Cloud Bengali Voice subsection
                    val cloudCfg = state.cloudVoiceSettings
                    val limit = com.example.data.local.prefs.BengaliCloudVoiceSettings.FREE_MONTHLY_CHAR_LIMIT
                    val usedFraction = (cloudCfg.monthlyCharsUsed.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                    Text(
                        text = "বাংলা ভয়েস (ক্লাউড)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Azure Speech neural ভয়েস (bn-BD)। শুধুমাত্র আয়াতের বাংলা টেক্সট পাঠানো হয় — কী Keystore-এ এনক্রিপ্ট করে সংরক্ষিত থাকে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.cloudVoiceKeyInput,
                        onValueChange = { key ->
                            onUpdateCloudVoiceFields(key, state.cloudVoiceRegionInput, state.cloudVoiceNameInput)
                        },
                        label = {
                            Text(if (cloudCfg.isConfigured) "Azure Speech কী (সংরক্ষিত — বদলাতে নতুন দিন)" else "Azure Speech কী")
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_voice_key_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.cloudVoiceRegionInput,
                        onValueChange = { region ->
                            onUpdateCloudVoiceFields(state.cloudVoiceKeyInput, region, state.cloudVoiceNameInput)
                        },
                        label = { Text("Azure রিজিয়ন (যেমন southeastasia)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_voice_region_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("ক্লাউড বাংলা কণ্ঠ", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.availableCloudVoices.forEach { voice ->
                            FilterChip(
                                selected = state.cloudVoiceNameInput == voice.shortName,
                                onClick = {
                                    onUpdateCloudVoiceFields(
                                        state.cloudVoiceKeyInput,
                                        state.cloudVoiceRegionInput,
                                        voice.shortName,
                                    )
                                },
                                label = { Text(voice.labelBn, maxLines = 1) },
                                modifier = Modifier.testTag("cloud_voice_chip_${voice.shortName}"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onSaveCloudVoiceConfig,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cloud_voice_save_button"),
                        ) {
                            Text("ক্লাউড কী সংরক্ষণ", maxLines = 1)
                        }
                        if (cloudCfg.isConfigured) {
                            OutlinedButton(
                                onClick = onClearCloudVoiceKey,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("cloud_voice_clear_button"),
                            ) {
                                Text("মুছুন")
                            }
                        }
                    }
                    if (cloudCfg.isConfigured) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onVerifyCloudVoices,
                            enabled = !state.isFetchingCloudVoices,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cloud_voice_verify_list_button"),
                        ) {
                            if (state.isFetchingCloudVoices) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("ভয়েস তালিকা যাচাই করুন")
                        }
                    }

                    // Monthly character usage meter
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            cloudCfg.isOverFreeLimit -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            cloudCfg.isNearFreeLimit -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_voice_usage_card"),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "মাসিক ব্যবহার: ${cloudCfg.monthlyCharsUsed} / 500,000 অক্ষর",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                if (cloudCfg.monthlyCharsUsed > 0L) {
                                    TextButton(
                                        onClick = onResetCloudVoiceUsage,
                                        modifier = Modifier.testTag("cloud_voice_reset_usage_button"),
                                    ) {
                                        Text("রিসেট", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { usedFraction },
                                color = when {
                                    cloudCfg.isOverFreeLimit -> MaterialTheme.colorScheme.error
                                    cloudCfg.isNearFreeLimit -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (cloudCfg.isOverFreeLimit) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "সতর্কতা: Azure ফ্রি মাসিক সীমা (৫০০,০০০ অক্ষর) অতিক্রম করেছে!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            } else if (cloudCfg.isNearFreeLimit) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "সতর্কতা: মাসিক ফ্রি সীমার ৮০% ছাড়িয়েছে — বাকি কোটা সতর্কতার সাথে ব্যবহার করুন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }

                    // Diagnostic test button ("বাংলা ভয়েস পরীক্ষা করুন")
                    Spacer(modifier = Modifier.height(10.dp))
                    val vt = state.voiceTestState
                    OutlinedButton(
                        onClick = onTestBengaliVoice,
                        enabled = !vt.isTesting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_bengali_voice_button"),
                    ) {
                        if (vt.isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("বাংলা ভয়েস পরীক্ষা করুন")
                    }
                    if (!vt.summaryBn.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when (vt.succeeded) {
                                true -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                false -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_bengali_voice_result"),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = vt.summaryBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when (vt.succeeded) {
                                        true -> MaterialTheme.colorScheme.onPrimaryContainer
                                        false -> MaterialTheme.colorScheme.onErrorContainer
                                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                vt.failureDetails.forEach { detail ->
                                    Text(
                                        text = "• $detail",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // 3c. Floating AI Bubble toggle
                SettingsSectionCard(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "ভাসমান AI বাবল",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI বাবল দেখান", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "হোম ও লাইব্রেরি স্ক্রিনে ভাসমান চ্যাট বাবল থাকবে (অ্যাপের ভেতরেই সীমাবদ্ধ)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.aiBubbleEnabled,
                            onCheckedChange = onSetAiBubbleEnabled,
                            modifier = Modifier.testTag("switch_ai_bubble_enabled"),
                        )
                    }
                }

                // 3d. Quran Sleep Timer Default
                SettingsSectionCard(
                    icon = Icons.Outlined.Schedule,
                    title = "ঘুমের টাইমার ডিফল্ট",
                ) {
                    Text(
                        text = "সূরা শোনা শুরু করলে এই টাইমার স্বয়ংক্রিয়ভাবে চালু হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val defaultOptions = listOf(
                        com.example.audio.SleepTimerOption.Off,
                        com.example.audio.SleepTimerOption.DurationMinutes(15),
                        com.example.audio.SleepTimerOption.DurationMinutes(30),
                        com.example.audio.SleepTimerOption.DurationMinutes(45),
                        com.example.audio.SleepTimerOption.DurationMinutes(60),
                        com.example.audio.SleepTimerOption.EndOfSurah,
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

                // 4. Encrypted Backup & Restore
                BackupAndRestoreSection(
                    isBusy = state.isBackupBusy,
                    hasStoredApiKey = state.hasStoredApiKey,
                    onOpenExportDialog = { showExportDialog = true },
                    onOpenRestoreDialog = { showRestoreDialog = true },
                )

                // 5. Learned Preferences Summary & Reset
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
                    val resetInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = onResetLearnedPreferences,
                        interactionSource = resetInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pressScale(animationsEnabled, resetInteraction)
                            .testTag("settings_reset_learning_button"),
                    ) {
                        Text("লার্নিং প্রোফাইল ও ইতিহাস রিসেট করুন")
                    }
                }

                // 6. Secondary Technical Sync & Catalog Management
                SettingsSectionCard(
                    icon = Icons.Outlined.CloudSync,
                    title = "দোয়া সংগ্রহ ও সিঙ্ক (অ্যাডভান্সড)",
                ) {
                    Text(
                        text = state.ummahSyncSummary
                            ?: "Al Quran Cloud, Quran.com v4, Hisn al-Muslim ও UmmahAPI থেকে দোয়া সংগ্রহ ও কভারেজ রিপোর্ট দেখুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenDuaCollection,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_open_dua_collection_button"),
                    ) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("দোয়া সংগ্রহ ও কভারেজ রিপোর্ট")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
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

    if (showSleepEditDialog) {
        var startText by remember { mutableStateOf(state.sleepSchedule.startHHmm) }
        var endText by remember { mutableStateOf(state.sleepSchedule.endHHmm) }
        AlertDialog(
            onDismissRequest = { showSleepEditDialog = false },
            title = { Text("ঘুমের সময় সম্পাদনা") },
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

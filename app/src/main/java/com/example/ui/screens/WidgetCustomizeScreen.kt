package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetLanguageMode
import com.example.data.local.prefs.WidgetSizePreset
import com.example.data.local.prefs.WidgetTextAlign
import androidx.compose.ui.unit.DpSize
import com.example.data.local.db.BackgroundItemEntity
import com.example.ui.components.LiveWidgetPreviewCard
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.WidgetBlue
import com.example.ui.theme.WidgetNavy
import com.example.ui.theme.WidgetPurple
import com.example.ui.viewmodel.CustomizeTab
import com.example.ui.viewmodel.WidgetCustomizeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetCustomizeScreen(
    state: WidgetCustomizeUiState,
    onBack: () -> Unit,
    onSelectTab: (CustomizeTab) -> Unit,
    onSelectLanguage: (WidgetLanguageMode) -> Unit,
    onSelectFontFamily: (String) -> Unit,
    onSetTextSize: (Float) -> Unit,
    onSetArabicTextSize: (Float) -> Unit,
    onSetFontWeight: (WidgetFontWeight) -> Unit,
    onSetTextAlign: (WidgetTextAlign) -> Unit,
    onSetTextColor: (Long) -> Unit,
    onSetBackgroundType: (WidgetBackgroundType) -> Unit,
    onSetGradient: (Long, Long) -> Unit,
    onSetSolidColor: (Long) -> Unit,
    onSetBackgroundAlpha: (Float) -> Unit,
    onSetCornerRadius: (Float) -> Unit,
    onSetSizePreset: (WidgetSizePreset) -> Unit,
    onSetPreviewDimensions: (Float, Float) -> Unit,
    onToggleShowArabic: (Boolean) -> Unit,
    onToggleShowPronunciation: (Boolean) -> Unit,
    onToggleShowMeaning: (Boolean) -> Unit,
    onToggleShowEnglish: (Boolean) -> Unit,
    onToggleShowTitle: (Boolean) -> Unit,
    onSetBackgroundMode: (BackgroundUpdateMode) -> Unit,
    onSetDynamicBackgroundMode: (BackgroundUpdateMode) -> Unit,
    onSetAutoChangeBackgroundWithDua: (Boolean) -> Unit,
    onSetManualCategory: (String) -> Unit,
    onSetRefreshInterval: (Int) -> Unit,
    onToggleAiEnabled: (Boolean) -> Unit,
    onTogglePersonalization: (Boolean) -> Unit,
    onSelectCatalogBackground: (BackgroundItemEntity, Boolean) -> Unit,
    onToggleBackgroundFavorite: (BackgroundItemEntity) -> Unit,
    onPickRandomBackground: () -> Unit,
    onImportOnlineBackground: (url: String, title: String, tags: String, attribution: String, license: String, isManifest: Boolean) -> Unit,
    onPickCustomImageUri: (android.net.Uri) -> Unit,
    onSave: () -> Unit,
    onClearStatus: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showOnlineBgDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onPickCustomImageUri(uri)
        }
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
            SnackbarHost(hostState = snackbarHostState)
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.statusBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("customize_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "পিছনে যান",
                        )
                    }
                    Text(
                        text = "উইজেট কাস্টমাইজ",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Button(
                        onClick = onSave,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .height(54.dp)
                            .testTag("customize_save_button"),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "সংরক্ষণ করুন",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(6.dp))

                // Live Preview Widget Card (supports responsive width/height preview)
                LiveWidgetPreviewCard(
                    dua = state.previewDua,
                    config = state.draftConfig,
                    simulatedSize = DpSize(state.previewWidthDp.dp, state.previewHeightDp.dp),
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 3 Size Preview Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WidgetSizePreset.entries.forEach { preset ->
                        val active = state.draftConfig.sizePreset == preset
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSetSizePreset(preset) }
                                .padding(4.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                                ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Segmented Pill Tabs: কনটেন্ট | ডিজাইন | এআই
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = adaptiveColors.secondaryCard,
                    border = BorderStroke(1.dp, adaptiveColors.border),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SegmentedTabPill(
                            label = "কনটেন্ট",
                            icon = Icons.Outlined.Layers,
                            selected = state.activeTab == CustomizeTab.CONTENT,
                            onClick = { onSelectTab(CustomizeTab.CONTENT) },
                            testTag = "tab_content",
                            modifier = Modifier.weight(1f),
                        )
                        SegmentedTabPill(
                            label = "ডিজাইন",
                            icon = Icons.Outlined.Palette,
                            selected = state.activeTab == CustomizeTab.DESIGN,
                            onClick = { onSelectTab(CustomizeTab.DESIGN) },
                            testTag = "tab_design",
                            modifier = Modifier.weight(1f),
                        )
                        SegmentedTabPill(
                            label = "এআই",
                            icon = Icons.Outlined.AutoAwesome,
                            selected = state.activeTab == CustomizeTab.AI,
                            onClick = { onSelectTab(CustomizeTab.AI) },
                            testTag = "tab_ai",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                when (state.activeTab) {
                    CustomizeTab.CONTENT -> {
                        ContentSettingsSection(
                            state = state,
                            onOpenLanguagePicker = { showLanguageDialog = true },
                            onOpenFontPicker = { showFontDialog = true },
                            onSetTextSize = onSetTextSize,
                            onOpenDesignTab = { onSelectTab(CustomizeTab.DESIGN) },
                            onSetSizePreset = onSetSizePreset,
                            onSetPreviewDimensions = onSetPreviewDimensions,
                            onToggleShowArabic = onToggleShowArabic,
                            onToggleShowPronunciation = onToggleShowPronunciation,
                            onToggleShowMeaning = onToggleShowMeaning,
                            onToggleShowEnglish = onToggleShowEnglish,
                            onToggleShowTitle = onToggleShowTitle,
                        )
                    }

                    CustomizeTab.DESIGN -> {
                        DesignSettingsSection(
                            state = state,
                            onSetArabicTextSize = onSetArabicTextSize,
                            onSetFontWeight = onSetFontWeight,
                            onSetTextAlign = onSetTextAlign,
                            onSetTextColor = onSetTextColor,
                            onSetBackgroundType = onSetBackgroundType,
                            onSetGradient = onSetGradient,
                            onSetSolidColor = onSetSolidColor,
                            onSetBackgroundAlpha = onSetBackgroundAlpha,
                            onSetCornerRadius = onSetCornerRadius,
                            onSelectCatalogBackground = onSelectCatalogBackground,
                            onToggleBackgroundFavorite = onToggleBackgroundFavorite,
                            onPickRandomBackground = onPickRandomBackground,
                            onOpenOnlineBgDialog = { showOnlineBgDialog = true },
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        )
                    }

                    CustomizeTab.AI -> {
                        AiAndScheduleSettingsSection(
                            state = state,
                            onSetBackgroundMode = onSetBackgroundMode,
                            onSetDynamicBackgroundMode = onSetDynamicBackgroundMode,
                            onSetAutoChangeBackgroundWithDua = onSetAutoChangeBackgroundWithDua,
                            onSetManualCategory = onSetManualCategory,
                            onSetRefreshInterval = onSetRefreshInterval,
                            onToggleAiEnabled = onToggleAiEnabled,
                            onTogglePersonalization = onTogglePersonalization,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showOnlineBgDialog) {
        OnlineBackgroundImportDialog(
            onDismiss = { showOnlineBgDialog = false },
            onImport = onImportOnlineBackground,
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("ভাষা প্রদর্শন নির্বাচন") },
            text = {
                Column {
                    WidgetLanguageMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    onSelectLanguage(mode)
                                    showLanguageDialog = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = state.draftConfig.languageMode == mode,
                                onClick = {
                                    onSelectLanguage(mode)
                                    showLanguageDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(mode.labelBn, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text("বন্ধ করুন")
                }
            },
        )
    }

    if (showFontDialog) {
        val fonts = listOf("Noto Sans Bengali", "Inter", "Noto Naskh Arabic")
        AlertDialog(
            onDismissRequest = { showFontDialog = false },
            title = { Text("ফন্ট নির্বাচন করুন") },
            text = {
                Column {
                    fonts.forEach { font ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    onSelectFontFamily(font)
                                    showFontDialog = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = state.draftConfig.fontFamily == font,
                                onClick = {
                                    onSelectFontFamily(font)
                                    showFontDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(font, fontFamily = InterFontFamily)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFontDialog = false }) {
                    Text("বন্ধ করুন")
                }
            },
        )
    }
}

@Composable
private fun SegmentedTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(24.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ContentSettingsSection(
    state: WidgetCustomizeUiState,
    onOpenLanguagePicker: () -> Unit,
    onOpenFontPicker: () -> Unit,
    onSetTextSize: (Float) -> Unit,
    onOpenDesignTab: () -> Unit,
    onSetSizePreset: (WidgetSizePreset) -> Unit,
    onSetPreviewDimensions: (Float, Float) -> Unit,
    onToggleShowArabic: (Boolean) -> Unit,
    onToggleShowPronunciation: (Boolean) -> Unit,
    onToggleShowMeaning: (Boolean) -> Unit,
    onToggleShowEnglish: (Boolean) -> Unit,
    onToggleShowTitle: (Boolean) -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val cfg = state.draftConfig

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Language Row
        SettingNavCardRow(
            icon = Icons.Outlined.Translate,
            title = "ভাষা প্রদর্শন",
            subtitle = cfg.languageMode.labelBn,
            onClick = onOpenLanguagePicker,
            testTag = "row_language_select",
        )

        // Font Row
        SettingNavCardRow(
            icon = Icons.Outlined.FormatSize,
            title = "ফন্ট",
            subtitle = cfg.fontFamily,
            onClick = onOpenFontPicker,
            testTag = "row_font_select",
        )

        // Text Size Slider Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "TT",
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("টেক্সট সাইজ", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "${cfg.textSizeSp.toInt()} sp",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = InterFontFamily,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = cfg.textSizeSp,
                    onValueChange = onSetTextSize,
                    valueRange = 11f..22f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("slider_text_size"),
                )
            }
        }

        // Background Thumbnail Row
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenDesignTab)
                .testTag("row_background_shortcut"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "ব্যাকগ্রাউন্ড",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Image(
                    painter = painterResource(id = R.drawable.img_widget_twilight),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 62.dp, height = 34.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Widget Size & Responsive Resize Simulation Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "উইজেট সাইজ ও রিসাইজ প্রিভিউ",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WidgetSizePreset.entries.forEach { preset ->
                            val selected = cfg.sizePreset == preset
                            Surface(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSetSizePreset(preset) }
                                    .testTag("widget_size_${preset.key}"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) adaptiveColors.primaryLight else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else adaptiveColors.border,
                                ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = preset.labelBn,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "প্রিভিউ মাত্রা: ${state.previewWidthDp.toInt()} × ${state.previewHeightDp.toInt()} dp (লঞ্চারে যেকোনো সাইজে রিসাইজযোগ্য)",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = state.previewWidthDp,
                    onValueChange = { onSetPreviewDimensions(it, state.previewHeightDp) },
                    valueRange = 110f..340f,
                    modifier = Modifier.testTag("slider_preview_width"),
                )
                Slider(
                    value = state.previewHeightDp,
                    onValueChange = { onSetPreviewDimensions(state.previewWidthDp, it) },
                    valueRange = 100f..280f,
                    modifier = Modifier.testTag("slider_preview_height"),
                )
            }
        }

        // Content Visibility Toggles Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "দৃশ্যমান অংশসমূহ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                ToggleRow("আরবি মূল দোয়া", cfg.showArabic, onToggleShowArabic)
                HorizontalDivider(color = adaptiveColors.border)
                ToggleRow("বাংলা উচ্চারণ", cfg.showBengaliPronunciation, onToggleShowPronunciation)
                HorizontalDivider(color = adaptiveColors.border)
                ToggleRow("বাংলা অর্থ", cfg.showBengaliMeaning, onToggleShowMeaning)
                HorizontalDivider(color = adaptiveColors.border)
                ToggleRow("ইংরেজি অনুবাদ", cfg.showEnglishTranslation, onToggleShowEnglish)
                HorizontalDivider(color = adaptiveColors.border)
                ToggleRow("দোয়ার শিরোনাম", cfg.showTitle, onToggleShowTitle)
            }
        }
    }
}

@Composable
private fun DesignSettingsSection(
    state: WidgetCustomizeUiState,
    onSetArabicTextSize: (Float) -> Unit,
    onSetFontWeight: (WidgetFontWeight) -> Unit,
    onSetTextAlign: (WidgetTextAlign) -> Unit,
    onSetTextColor: (Long) -> Unit,
    onSetBackgroundType: (WidgetBackgroundType) -> Unit,
    onSetGradient: (Long, Long) -> Unit,
    onSetSolidColor: (Long) -> Unit,
    onSetBackgroundAlpha: (Float) -> Unit,
    onSetCornerRadius: (Float) -> Unit,
    onSelectCatalogBackground: (BackgroundItemEntity, Boolean) -> Unit,
    onToggleBackgroundFavorite: (BackgroundItemEntity) -> Unit,
    onPickRandomBackground: () -> Unit,
    onOpenOnlineBgDialog: () -> Unit,
    onPickPhoto: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val cfg = state.draftConfig

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DynamicBackgroundCatalogSection(
            backgrounds = state.backgrounds,
            activeBackgroundId = cfg.activeBackgroundId,
            isImportingOnline = state.isImportingOnlineBg,
            onSelectBackground = onSelectCatalogBackground,
            onToggleFavorite = onToggleBackgroundFavorite,
            onPickRandom = onPickRandomBackground,
            onOpenOnlineImport = onOpenOnlineBgDialog,
        )
        // Arabic Typography Size & Weight & Alignment
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("আরবি ফন্ট সাইজ (Noto Naskh)", style = MaterialTheme.typography.titleSmall)
                    Text("${cfg.arabicTextSizeSp.toInt()} sp", color = MaterialTheme.colorScheme.primary, fontFamily = InterFontFamily)
                }
                Slider(
                    value = cfg.arabicTextSizeSp,
                    onValueChange = onSetArabicTextSize,
                    valueRange = 16f..32f,
                )

                Spacer(modifier = Modifier.height(6.dp))
                Text("ফন্টের ওজন", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetFontWeight.entries.forEach { w ->
                        FilterChip(
                            selected = cfg.fontWeight == w,
                            onClick = { onSetFontWeight(w) },
                            label = { Text(w.labelBn) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("টেক্সট অ্যালাইনমেন্ট", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetTextAlign.entries.forEach { align ->
                        FilterChip(
                            selected = cfg.textAlign == align,
                            onClick = { onSetTextAlign(align) },
                            label = { Text(align.labelBn) },
                        )
                    }
                }
            }
        }

        // Text Color Swatches
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("টেক্সটের রঙ", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(10.dp))
                val swatches = listOf(0xFFFFFFFFL, 0xFFF7ECD5L, 0xFFDCEFE8L, 0xFFFFE0B2L)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    swatches.forEach { hex ->
                        val selected = cfg.textColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSetTextColor(hex) }
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else adaptiveColors.border,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
        }

        // Background Type, Gradient & Solid Presets, Custom Image
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("ব্যাকগ্রাউন্ড স্টাইল", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WidgetBackgroundType.entries.forEach { type ->
                        FilterChip(
                            selected = cfg.backgroundType == type,
                            onClick = {
                                if (type == WidgetBackgroundType.CUSTOM_IMAGE && cfg.customImagePath.isNullOrBlank()) {
                                    onPickPhoto()
                                } else {
                                    onSetBackgroundType(type)
                                }
                            },
                            label = { Text(type.labelBn) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("গ্রেডিয়েন্ট ও সলিড প্রিসেট", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
                val gradients = listOf(
                    0xFF123B59L to 0xFF55536EL,
                    0xFF244B68L to 0xFF123B59L,
                    0xFF0B6B52L to 0xFF123B59L,
                    0xFF3E3A5CL to 0xFF1B2438L,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    gradients.forEach { (start, end) ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSetGradient(start, end) }
                                .background(Brush.linearGradient(listOf(Color(start.toInt()), Color(end.toInt()))))
                                .border(
                                    width = if (cfg.backgroundType == WidgetBackgroundType.GRADIENT && cfg.gradientStartHex == start) 2.5.dp else 1.dp,
                                    color = if (cfg.backgroundType == WidgetBackgroundType.GRADIENT && cfg.gradientStartHex == start) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        )
                    }
                    // Solid accent
                    val solids = listOf(WidgetNavy, WidgetBlue, WidgetPurple)
                    solids.forEach { color ->
                        val hex = (color.value shr 32).toLong() and 0xFFFFFFFFL
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSetSolidColor(hex) }
                                .background(color),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onPickPhoto,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = adaptiveColors.primaryLight,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("গ্যালারি থেকে ব্যাকগ্রাউন্ড ছবি বাছুন")
                }
            }
        }

        // Transparency & Corner Radius
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("স্বচ্ছতা (Opacity)", style = MaterialTheme.typography.titleSmall)
                    Text("${(cfg.backgroundAlpha * 100).toInt()}%", fontFamily = InterFontFamily, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = cfg.backgroundAlpha,
                    onValueChange = onSetBackgroundAlpha,
                    valueRange = 0.35f..1.0f,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("কোণার বক্রতা (Corner Radius)", style = MaterialTheme.typography.titleSmall)
                    Text("${cfg.cornerRadiusDp.toInt()} dp", fontFamily = InterFontFamily, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = cfg.cornerRadiusDp,
                    onValueChange = onSetCornerRadius,
                    valueRange = 8f..32f,
                )
            }
        }
    }
}

@Composable
private fun AiAndScheduleSettingsSection(
    state: WidgetCustomizeUiState,
    onSetBackgroundMode: (BackgroundUpdateMode) -> Unit,
    onSetDynamicBackgroundMode: (BackgroundUpdateMode) -> Unit,
    onSetAutoChangeBackgroundWithDua: (Boolean) -> Unit,
    onSetManualCategory: (String) -> Unit,
    onSetRefreshInterval: (Int) -> Unit,
    onToggleAiEnabled: (Boolean) -> Unit,
    onTogglePersonalization: (Boolean) -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val cfg = state.draftConfig

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("দোয়া সুপারিশ মোড", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                BackgroundUpdateMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSetBackgroundMode(mode) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = cfg.backgroundMode == mode,
                            onClick = { onSetBackgroundMode(mode) },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(mode.labelBn, style = MaterialTheme.typography.titleSmall)
                            Text(
                                mode.descriptionBn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (cfg.backgroundMode == BackgroundUpdateMode.CATEGORY_BASED && state.categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("নির্দিষ্ট ক্যাটাগরি", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.categories.forEach { cat ->
                            FilterChip(
                                selected = cfg.manualCategory == cat,
                                onClick = { onSetManualCategory(cat) },
                                label = { Text(cat, fontFamily = InterFontFamily) },
                            )
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("ডায়নামিক ব্যাকগ্রাউন্ড নিয়ন্ত্রণ", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BackgroundUpdateMode.entries.forEach { mode ->
                        FilterChip(
                            selected = cfg.dynamicBackgroundMode == mode,
                            onClick = { onSetDynamicBackgroundMode(mode) },
                            label = { Text(mode.labelBn) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                ToggleRow(
                    label = "দোয়া বদলালে ব্যাকগ্রাউন্ডও পরিবর্তন হবে",
                    checked = cfg.autoChangeBackgroundWithDua,
                    onCheckedChange = onSetAutoChangeBackgroundWithDua,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("র‍্যান্ডম ও পর্যায়ক্রমিক বিরতি", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "অ্যান্ড্রয়েড ব্যাটারি ও ব্যাকগ্রাউন্ড নীতিমালা মেনে সর্বনিম্ন ১৫ মিনিট বিরতিতে কাজ করে (সঠিক মিনিট OS গ্যারান্টি দেয় না)।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val intervals = listOf(15, 30, 60, 120, 180)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    intervals.forEach { min ->
                        FilterChip(
                            selected = cfg.refreshIntervalMinutes == min,
                            onClick = { onSetRefreshInterval(min) },
                            label = { Text("$min মি.", fontFamily = InterFontFamily) },
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, adaptiveColors.border),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                ToggleRow("AI প্রসঙ্গ বিশ্লেষণ সক্রিয়", state.aiEnabled, onToggleAiEnabled)
                HorizontalDivider(color = adaptiveColors.border)
                ToggleRow("লোকাল পছন্দ লার্নিং (Personalization)", state.personalizationEnabled, onTogglePersonalization)
            }
        }
    }
}

@Composable
private fun SettingNavCardRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

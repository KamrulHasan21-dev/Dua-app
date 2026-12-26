package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.domain.model.ContextTimeSlot
import com.example.ui.components.AppTopBar
import com.example.ui.components.MosqueIllustration
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.worker.RotationScheduler

/**
 * Screen 8 — Widget Hub ("উইজেট") matching the attached reference design:
 * top bar "উইজেট", rounded mosque-gradient preview card with Arabic + Bengali and pager dots,
 * 3 clean rows (কনটেন্ট / ডিজাইন / আপডেট সময় opening refresh-interval picker),
 * and full-width green "উইজেট যুক্ত করুন" button with external-link icon.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetHubScreen(
    previewDua: DuaEntity?,
    refreshIntervalMinutes: Int,
    isCurrentDuaPinned: Boolean = false,
    statusMessage: String? = null,
    showManualPinDialog: Boolean = false,
    onBack: () -> Unit,
    onOpenContent: () -> Unit,
    onOpenDesign: () -> Unit,
    onApplyRefreshInterval: (Int) -> Unit,
    onTogglePinCurrentDua: () -> Unit = {},
    onAddWidgetClick: () -> Unit,
    onDismissPinDialog: () -> Unit,
    onClearStatus: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var previewPage by remember { mutableIntStateOf(0) }
    var showIntervalDialog by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatus()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "উইজেট",
                onBack = onBack,
                backTestTag = "widget_hub_back_button",
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Button(
                    onClick = onAddWidgetClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("add_widget_button"),
                ) {
                    Text(
                        text = "উইজেট যুক্ত করুন",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        ),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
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
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Minimalist Widget Preview Card matching the home screen widget redesign
                val currentSlotLabel = remember { ContextTimeSlot.current().labelBn }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(186.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { previewPage = (previewPage + 1) % 4 }
                        .testTag("widget_hub_preview_card"),
                ) {
                    MosqueIllustration(
                        modifier = Modifier.fillMaxSize(),
                        withTextScrim = true,
                    )
                    // Subtle whisper-thin scrim for clean legibility without heavy glass pills
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.14f))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Quiet top row: plain title on left, subtle time label (or tiny gold pin when pinned) on right
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = previewDua?.titleBn?.ifBlank { previewDua.titleEn }
                                        ?: "সকালের দোয়া",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White.copy(alpha = 0.78f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isCurrentDuaPinned) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { onTogglePinCurrentDua() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = "আনপিন করুন",
                                            tint = Color(0xFFFFE082),
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                } else {
                                    Text(
                                        text = currentSlotLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White.copy(alpha = 0.58f),
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }

                            // Center Arabic / Bengali typography with generous negative space
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 6.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (previewDua != null && previewPage % 2 == 0) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = previewDua.arabicText,
                                            fontFamily = NotoNaskhArabicFontFamily,
                                            fontSize = 20.sp,
                                            lineHeight = 30.sp,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = previewDua?.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
                                            ?.ifBlank { previewDua.primaryDisplayPronunciation() }
                                            .orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = Color.White.copy(alpha = 0.94f),
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }

                            // Minimalist bottom row: quiet source on left, 3 bare floating icons on right
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = previewDua?.sourceReference.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        color = Color.White.copy(alpha = 0.56f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = "অডিও চালান",
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = "প্রিয়",
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.MoreHoriz,
                                        contentDescription = "সম্পূর্ণ দোয়া দেখুন",
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 4 Pager Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) { idx ->
                        val active = idx == previewPage
                        Box(
                            modifier = Modifier
                                .size(if (active) 8.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else extra.divider,
                                )
                                .clickable { previewPage = idx },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 3 Rows matching Screen 8 of reference
                WidgetHubRow(
                    icon = Icons.Outlined.Article,
                    title = "কনটেন্ট",
                    subtitle = "কোন দোয়া দেখাবে",
                    onClick = onOpenContent,
                    testTag = "widget_row_content",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 18.dp))
                WidgetHubRow(
                    icon = Icons.Outlined.Palette,
                    title = "ডিজাইন",
                    subtitle = "রং, ফন্ট, স্টাইল",
                    onClick = onOpenDesign,
                    testTag = "widget_row_design",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 18.dp))
                WidgetHubRow(
                    icon = Icons.Outlined.Schedule,
                    title = "আপডেট সময়",
                    subtitle = "প্রতি ${QuranSurahEntity.toBengaliDigits(refreshIntervalMinutes)} মিনিটে পরিবর্তন",
                    onClick = { showIntervalDialog = true },
                    testTag = "widget_row_interval",
                )
                HorizontalDivider(color = extra.divider, modifier = Modifier.padding(horizontal = 18.dp))
                WidgetHubRow(
                    icon = if (isCurrentDuaPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    title = if (isCurrentDuaPinned) "উইজেট থেকে আনপিন করুন" else "বর্তমান দোয়া পিন করুন",
                    subtitle = if (isCurrentDuaPinned) {
                        "এই দোয়াটি লক আছে — অটো পরিবর্তন চালু করতে ট্যাপ করুন"
                    } else {
                        "অটো পরিবর্তন চলছে — এই দোয়াটি স্থির রাখতে ট্যাপ করুন"
                    },
                    onClick = onTogglePinCurrentDua,
                    testTag = "widget_row_pin_toggle",
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showIntervalDialog) {
        val presets = listOf(15, 20, 30, 60, 120, 360)
        var customText by remember(refreshIntervalMinutes) { mutableStateOf(refreshIntervalMinutes.toString()) }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showIntervalDialog = false },
            title = { Text("আপডেট সময় নির্বাচন করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "প্রতি কত মিনিট পরপর উইজেটের দোয়া বদলাবে (সর্বনিম্ন ১৫ মিনিট):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        presets.forEach { min ->
                            FilterChip(
                                selected = customText == min.toString(),
                                onClick = {
                                    customText = min.toString()
                                    errorMsg = null
                                },
                                label = { Text("${QuranSurahEntity.toBengaliDigits(min)} মি.") },
                                modifier = Modifier.testTag("widget_interval_preset_$min"),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { next ->
                            customText = next.filter { it.isDigit() }
                            errorMsg = null
                        },
                        label = { Text("কাস্টম মিনিট (১৫ বা বেশি)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth().testTag("widget_interval_custom_input"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = customText.toIntOrNull()
                        if (parsed == null || parsed < RotationScheduler.MIN_INTERVAL_MINUTES) {
                            errorMsg = "সর্বনিম্ন ১৫ মিনিট লিখুন"
                        } else {
                            showIntervalDialog = false
                            onApplyRefreshInterval(parsed.coerceAtMost(RotationScheduler.MAX_INTERVAL_MINUTES))
                        }
                    },
                    modifier = Modifier.testTag("widget_interval_apply_button"),
                ) {
                    Text("প্রয়োগ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showIntervalDialog = false }) { Text("বাতিল") }
            },
        )
    }

    if (showManualPinDialog) {
        AlertDialog(
            onDismissRequest = onDismissPinDialog,
            title = { Text("হোম স্ক্রিনে উইজেট যোগ করুন") },
            text = {
                Text(
                    "আপনার লঞ্চার সরাসরি উইজেট পিনিং সমর্থন না করলে:\n\n" +
                        "১. হোম স্ক্রিনের খালি জায়গায় কিছুক্ষণ চেপে ধরে রাখুন।\n" +
                        "২. 'Widgets' অপশনে ট্যাপ করুন।\n" +
                        "৩. তালিকা থেকে 'Adaptive Dua' (২×২, ৪×২ বা ৪×৪) খুঁজে হোম স্ক্রিনে টেনে আনুন।",
                )
            },
            confirmButton = {
                TextButton(onClick = onDismissPinDialog) { Text("বুঝেছি") }
            },
        )
    }
}

@Composable
private fun WidgetHubRow(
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
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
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

private fun sampleWidgetDua() = DuaEntity(
    id = "w1",
    titleBn = "সকালের দোয়া",
    titleEn = "Morning Dua",
    arabicText = "رَبِّ زِدْنِي عِلْمًا",
    bengaliPronunciation = "রাব্বি যিদনী ইলমা",
    bengaliMeaning = "হে আমার রব, আমার জ্ঞান বৃদ্ধি করে দিন।",
    englishTranslation = "My Lord, increase me in knowledge.",
    sourceReference = "Quran 20:114",
    category = "জ্ঞান",
    contextTags = "morning",
    isVerified = true,
    verificationNote = "সূরা ত্বাহা ১১৪",
)

@Preview(name = "Widget Hub Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun WidgetHubLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        WidgetHubScreen(
            previewDua = sampleWidgetDua(),
            refreshIntervalMinutes = 20,
            onBack = {},
            onOpenContent = {},
            onOpenDesign = {},
            onApplyRefreshInterval = {},
            onAddWidgetClick = {},
            onDismissPinDialog = {},
            onClearStatus = {},
        )
    }
}

@Preview(name = "Widget Hub Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun WidgetHubDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        WidgetHubScreen(
            previewDua = sampleWidgetDua(),
            refreshIntervalMinutes = 20,
            onBack = {},
            onOpenContent = {},
            onOpenDesign = {},
            onApplyRefreshInterval = {},
            onAddWidgetClick = {},
            onDismissPinDialog = {},
            onClearStatus = {},
        )
    }
}

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.VoiceSettings
import com.example.data.remote.TranslationTargetLanguage
import com.example.domain.model.TimeSceneActionType
import com.example.domain.model.TimeSceneSuggestion
import com.example.ui.components.AppLogoBadge
import com.example.ui.components.AppTopBar
import com.example.ui.components.ChipItem
import com.example.ui.components.MosqueIllustration
import com.example.ui.components.ReferenceFilterChipRow
import com.example.ui.components.TimeSceneCard
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.HomeUiState

/**
 * Screen 2 — Home matching the attached reference design:
 * top bar (logo + "Adaptive Dua", bell, search), filter chips (All/Dua/Quran/AI),
 * "Today's Dua" green gradient hero card with vector MosqueIllustration + circular white play button,
 * and 4 clean navigation rows (Dua Library, Quran, AI Chat, Widget).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onNavigateCustomize: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateFavorites: () -> Unit,
    onNavigateQuran: () -> Unit = {},
    onNavigateSettings: () -> Unit,
    onNavigateAiChat: () -> Unit = {},
    onOpenDuaDetail: (DuaEntity) -> Unit = {},
    onCycleCardPage: () -> Unit = {},
    onSelectCardPage: (Int) -> Unit = {},
    onLike: () -> Unit = {},
    onDislike: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onTranslateWithAi: (TranslationTargetLanguage) -> Unit = {},
    onAddWidgetClick: () -> Unit = {},
    onDismissPinDialog: () -> Unit = {},
    onClearBanner: () -> Unit = {},
    onDetailOpened: (DuaEntity) -> Unit = {},
    onToggleFavoriteDua: (DuaEntity) -> Unit = { onToggleFavorite() },
    onConsumeDeepLinkDua: () -> Unit = {},
    playbackState: DuaPlaybackState = DuaPlaybackState(),
    voiceSettings: VoiceSettings = VoiceSettings(),
    onToggleAudio: (DuaEntity) -> Unit = {},
    onAutoPlayDua: (DuaEntity) -> Unit = {},
    onStopAudio: () -> Unit = {},
    onSelectAudioSpeed: (Float) -> Unit = {},
    onSelectAudioRepeat: (Int) -> Unit = {},
    onDismissAiVoiceNote: () -> Unit = {},
    onRefreshTimeScene: () -> Unit = {},
    onTimeSceneSuggestionClick: (TimeSceneSuggestion) -> Unit = {},
) {
    val extra = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val animationsEnabled = rememberAnimationsEnabled()
    var selectedChip by remember { mutableStateOf("all") }

    val homeChips = remember {
        listOf(
            ChipItem("all", "All", "home_chip_all"),
            ChipItem("dua", "Dua", "home_chip_dua"),
            ChipItem("quran", "Quran", "home_chip_quran"),
            ChipItem("ai", "AI", "home_chip_ai"),
        )
    }

    LaunchedEffect(state.deepLinkedDua) {
        val target = state.deepLinkedDua
        if (target != null) {
            onOpenDuaDetail(target)
            onConsumeDeepLinkDua()
        }
    }

    LaunchedEffect(state.feedbackBanner) {
        val msg = state.feedbackBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearBanner()
        }
    }

    var lastAutoPlayedDuaId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.currentDua?.id, voiceSettings.autoPlay) {
        val d = state.currentDua
        if (voiceSettings.autoPlay && d != null && d.id != lastAutoPlayedDuaId) {
            lastAutoPlayedDuaId = d.id
            onAutoPlayDua(d)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "Adaptive Dua",
                leadingContent = {
                    AppLogoBadge(size = 32.dp, cornerRadius = 9.dp)
                },
                actions = {
                    IconButton(
                        onClick = onNavigateSettings,
                        modifier = Modifier.testTag("home_notifications_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "বিজ্ঞপ্তি ও সেটিংস",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconButton(
                        onClick = onNavigateLibrary,
                        modifier = Modifier.testTag("home_search_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "দোয়া খুঁজুন",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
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
            ) {
                Spacer(modifier = Modifier.height(6.dp))

                // Filter chip row: All / Dua / Quran / AI
                ReferenceFilterChipRow(
                    items = homeChips,
                    selectedId = selectedChip,
                    onSelect = { chip ->
                        selectedChip = chip.id
                        when (chip.id) {
                            "dua" -> onNavigateLibrary()
                            "quran" -> onNavigateQuran()
                            "ai" -> onNavigateAiChat()
                        }
                    },
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Today's Dua hero card with vector MosqueIllustration
                val currentDua = state.currentDua
                val isPlayingCurrent = currentDua != null && playbackState.isPlayingDua(currentDua.id)
                val isBufferingCurrent = currentDua != null &&
                    playbackState.activeDuaId == currentDua.id &&
                    playbackState.status == PlaybackStatus.BUFFERING
                val heroInteraction = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(168.dp)
                        .pressScale(animationsEnabled, heroInteraction)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(
                            interactionSource = heroInteraction,
                            indication = null,
                        ) {
                            if (currentDua != null) {
                                onDetailOpened(currentDua)
                                onOpenDuaDetail(currentDua)
                            }
                        }
                        .testTag("home_recommended_dua_card"),
                ) {
                    MosqueIllustration(
                        modifier = Modifier.fillMaxSize(),
                        withTextScrim = true,
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth(0.68f)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Today's Dua",
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.94f),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = currentDua?.titleBn?.ifBlank { currentDua.titleEn }
                                ?: if (state.isLoading) "লোড হচ্ছে…" else "দোয়া দেখতে ট্যাপ করুন",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 25.sp,
                            ),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Bottom-right white circular play/pause button
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = currentDua != null) {
                                currentDua?.let(onToggleAudio)
                            }
                            .testTag("home_audio_play_pause_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.size(42.dp),
                            shape = CircleShape,
                            color = Color.White,
                            shadowElevation = 2.dp,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isBufferingCurrent) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPlayingCurrent) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlayingCurrent) "বিরতি দিন" else "দোয়া শুনুন",
                                        tint = extra.heroGradientEnd,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                TimeSceneCard(
                    state = state.timeScene,
                    isLoading = state.isTimeSceneLoading,
                    onRefresh = onRefreshTimeScene,
                    onSuggestionClick = { suggestion ->
                        onTimeSceneSuggestionClick(suggestion)
                        when (suggestion.actionType) {
                            TimeSceneActionType.OPEN_DUA -> {
                                val targetId = suggestion.duaId
                                if (!targetId.isNullOrBlank()) {
                                    // Handled via onTimeSceneSuggestionClick in AppNavGraph
                                } else {
                                    onNavigateLibrary()
                                }
                            }
                            TimeSceneActionType.OPEN_LIBRARY -> onNavigateLibrary()
                            TimeSceneActionType.OPEN_QURAN -> onNavigateQuran()
                            TimeSceneActionType.OPEN_AI_CHAT -> onNavigateAiChat()
                        }
                    },
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 4 Clean navigation rows matching reference Screen 2
                HomeMenuRow(
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    title = "Dua Library",
                    subtitle = "বিভিন্ন বিষয়ের দোয়া",
                    onClick = onNavigateLibrary,
                    testTag = "quick_action_library",
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = extra.divider,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                HomeMenuRow(
                    icon = Icons.Outlined.MenuBook,
                    title = "Quran",
                    subtitle = "পবিত্র কুরআন",
                    onClick = onNavigateQuran,
                    testTag = "quick_action_quran",
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = extra.divider,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                HomeMenuRow(
                    icon = Icons.Outlined.AutoAwesome,
                    title = "AI Chat",
                    subtitle = "প্রশ্ন করুন, দোয়া পান",
                    onClick = onNavigateAiChat,
                    testTag = "quick_action_ai",
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = extra.divider,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                HomeMenuRow(
                    icon = Icons.Outlined.GridView,
                    title = "Widget",
                    subtitle = "হোম স্ক্রিনে দোয়া দেখান",
                    onClick = onNavigateCustomize,
                    testTag = "quick_action_customize",
                )

                Spacer(modifier = Modifier.height(84.dp))
            }
        }
    }

    if (state.showManualPinInstructions) {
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
                TextButton(onClick = onDismissPinDialog) {
                    Text("বুঝেছি")
                }
            },
        )
    }
}

@Composable
private fun HomeMenuRow(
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
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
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

private fun sampleHomeDua() = DuaEntity(
    id = "preview_home_1",
    titleBn = "সকালের দোয়া",
    titleEn = "Morning Remembrance",
    arabicText = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
    bengaliPronunciation = "সুবহানাল্লাহি ওয়া বিহামদিহি, সুবহানাল্লাহিল আজীম।",
    bengaliMeaning = "আমি আল্লাহর পবিত্রতা ও প্রশংসা ঘোষণা করছি, মহান আল্লাহর পবিত্রতা ঘোষণা করছি।",
    englishTranslation = "Glory be to Allah and praise Him; glory be to Allah the Supreme.",
    sourceReference = "Sahih al-Bukhari 6406",
    category = "সকালের দোয়া",
    contextTags = "morning,dhikr",
    isVerified = true,
    verificationNote = "সহীহ বুখারী",
)

@Preview(name = "Home Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        HomeScreen(
            state = HomeUiState(isLoading = false, currentDua = sampleHomeDua()),
            onNavigateCustomize = {},
            onNavigateLibrary = {},
            onNavigateFavorites = {},
            onNavigateSettings = {},
        )
    }
}

@Preview(name = "Home Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        HomeScreen(
            state = HomeUiState(isLoading = false, currentDua = sampleHomeDua()),
            onNavigateCustomize = {},
            onNavigateLibrary = {},
            onNavigateFavorites = {},
            onNavigateSettings = {},
        )
    }
}

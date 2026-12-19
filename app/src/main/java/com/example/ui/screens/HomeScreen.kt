package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.remote.TranslationTargetLanguage
import com.example.ui.components.DuaAudioTypeChip
import com.example.ui.components.DuaDetailBottomSheet
import com.example.ui.components.HomeRecommendedDuaCard
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.HomeUiState

@Composable
fun HomeScreen(
    state: HomeUiState,
    onNavigateCustomize: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateFavorites: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateAiChat: () -> Unit = {},
    onCycleCardPage: () -> Unit,
    onSelectCardPage: (Int) -> Unit,
    onLike: () -> Unit,
    onDislike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRefresh: () -> Unit,
    onTranslateWithAi: (TranslationTargetLanguage) -> Unit = {},
    onAddWidgetClick: () -> Unit,
    onDismissPinDialog: () -> Unit,
    onClearBanner: () -> Unit,
    onDetailOpened: (DuaEntity) -> Unit = {},
    onToggleFavoriteDua: (DuaEntity) -> Unit = { onToggleFavorite() },
    onConsumeDeepLinkDua: () -> Unit = {},
    playbackState: com.example.audio.DuaPlaybackState = com.example.audio.DuaPlaybackState(),
    voiceSettings: com.example.data.local.prefs.VoiceSettings = com.example.data.local.prefs.VoiceSettings(),
    onToggleAudio: (DuaEntity) -> Unit = {},
    onAutoPlayDua: (DuaEntity) -> Unit = {},
    onStopAudio: () -> Unit = {},
    onSelectAudioSpeed: (Float) -> Unit = {},
    onSelectAudioRepeat: (Int) -> Unit = {},
    onDismissAiVoiceNote: () -> Unit = {},
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val animationsEnabled = rememberAnimationsEnabled()
    var detailDua by remember { mutableStateOf<DuaEntity?>(null) }

    LaunchedEffect(state.deepLinkedDua) {
        val target = state.deepLinkedDua
        if (target != null) {
            detailDua = target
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
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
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
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Hero Dawn Mosque Header + Transparent Top Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_mosque_dawn),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                                        0.55f to Color.Transparent,
                                        1.0f to MaterialTheme.colorScheme.background,
                                    ),
                                ),
                            ),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_widget_dome),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Adaptive Dua",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 20.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }

                        IconButton(
                            onClick = onNavigateSettings,
                            modifier = Modifier.testTag("home_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "সেটিংস",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                // Greeting & Context Subtitle
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "আসসালামু আলাইকুম",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.timeSlot.greetingSubtitleBn,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Recommended Dua Hero Card
                Box(modifier = Modifier.padding(horizontal = 22.dp)) {
                    HomeRecommendedDuaCard(
                        dua = state.currentDua,
                        config = state.widgetConfig,
                        activePage = state.activeCardPage,
                        reason = state.reason,
                        onNextPage = onCycleCardPage,
                        onOpenDetails = {
                            state.currentDua?.let { d ->
                                onDetailOpened(d)
                                detailDua = d
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 3 Pagination Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { idx ->
                        val active = state.activeCardPage == idx
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onSelectCardPage(idx) }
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

                Spacer(modifier = Modifier.height(8.dp))

                // Minimalist Like / Dislike / Favorite / Refresh Control Row
                val isLiked = state.latestReaction == FeedbackActionType.LIKE
                val isDisliked = state.latestReaction == FeedbackActionType.DISLIKE
                Surface(
                    modifier = Modifier.padding(horizontal = 22.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, adaptiveColors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = onLike,
                            enabled = state.currentDua != null,
                            modifier = Modifier.testTag("home_like_button"),
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = "পছন্দ",
                                tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onDislike,
                            enabled = state.currentDua != null,
                            modifier = Modifier.testTag("home_dislike_button"),
                        ) {
                            Icon(
                                imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = "অপছন্দ",
                                tint = if (isDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onToggleFavorite,
                            enabled = state.currentDua != null,
                            modifier = Modifier.testTag("home_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (state.currentDua?.isFavorite == true) {
                                    Icons.Rounded.Favorite
                                } else {
                                    Icons.Outlined.FavoriteBorder
                                },
                                contentDescription = "পছন্দের তালিকায় রাখুন",
                                tint = if (state.currentDua?.isFavorite == true) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        val currentId = state.currentDua?.id
                        val isPlayingCurrent = currentId != null && playbackState.isPlayingDua(currentId)
                        val isPausedCurrent = currentId != null && playbackState.isPausedDua(currentId)
                        IconButton(
                            onClick = { state.currentDua?.let(onToggleAudio) },
                            enabled = state.currentDua != null,
                            modifier = Modifier.testTag("home_audio_play_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (isPlayingCurrent) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlayingCurrent) "বিরতি দিন" else "দোয়া শুনুন",
                                tint = if (isPlayingCurrent || isPausedCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        if (isPlayingCurrent || isPausedCurrent) {
                            IconButton(
                                onClick = onStopAudio,
                                modifier = Modifier.testTag("home_audio_stop_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Stop,
                                    contentDescription = "অডিও বন্ধ করুন",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !state.isRefreshing,
                            modifier = Modifier.testTag("home_refresh_button"),
                        ) {
                            if (state.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "নতুন দোয়া আনুন",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                state.currentDua?.let { current ->
                    val currentAudioType = current.effectiveAudioType(voiceSettings.useAiVoiceFallback)
                    if (currentAudioType != DuaAudioType.NONE) {
                        Spacer(modifier = Modifier.height(6.dp))
                        DuaAudioTypeChip(audioType = currentAudioType)
                        if (currentAudioType == DuaAudioType.AI_TTS && !voiceSettings.aiVoiceNoteSeen) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = DuaAudioType.AI_VOICE_FIRST_USE_NOTE_BN,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Primary Emerald CTA Button
                val ctaInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onAddWidgetClick,
                    interactionSource = ctaInteraction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .height(54.dp)
                        .pressScale(animationsEnabled, ctaInteraction)
                        .testTag("add_widget_button"),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "হোম স্ক্রিনে উইজেট যোগ করুন",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bottom 3 Quick-Action Square Cards
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HomeQuickActionCard(
                        icon = Icons.Outlined.AutoFixHigh,
                        label = "কাস্টমাইজ",
                        animationsEnabled = animationsEnabled,
                        onClick = onNavigateCustomize,
                        testTag = "quick_action_customize",
                        modifier = Modifier.weight(1f),
                    )
                    HomeQuickActionCard(
                        icon = Icons.Outlined.Layers,
                        label = "দোয়া লাইব্রেরি",
                        animationsEnabled = animationsEnabled,
                        onClick = onNavigateLibrary,
                        testTag = "quick_action_library",
                        modifier = Modifier.weight(1f),
                    )
                    HomeQuickActionCard(
                        icon = Icons.Outlined.FavoriteBorder,
                        label = "পছন্দের দোয়া",
                        animationsEnabled = animationsEnabled,
                        onClick = onNavigateFavorites,
                        testTag = "quick_action_favorites",
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(84.dp))
            }
        }
    }

    if (detailDua != null) {
        val currentLive = state.currentDua?.takeIf { it.id == detailDua?.id } ?: detailDua!!
        DuaDetailBottomSheet(
            dua = currentLive,
            isPinnedToWidget = false,
            isTranslating = state.isTranslating,
            onDismiss = { detailDua = null },
            onToggleFavorite = {
                onToggleFavoriteDua(currentLive)
                detailDua = currentLive.copy(isFavorite = !currentLive.isFavorite)
            },
            onPinToWidget = {
                detailDua = null
                onNavigateCustomize()
            },
            onTranslateWithAi = onTranslateWithAi,
            playbackState = playbackState,
            voiceSettings = voiceSettings,
            onTogglePlayPause = { onToggleAudio(currentLive) },
            onStopAudio = onStopAudio,
            onSelectSpeed = onSelectAudioSpeed,
            onSelectRepeat = onSelectAudioRepeat,
            onDismissAiVoiceNote = onDismissAiVoiceNote,
        )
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
private fun HomeQuickActionCard(
    icon: ImageVector,
    label: String,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .height(92.dp)
            .pressScale(animationsEnabled, interactionSource)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

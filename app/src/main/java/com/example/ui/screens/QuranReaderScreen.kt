package com.example.ui.screens

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AyahPlaybackPhase
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.audio.SleepTimerController
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.BengaliTranslatorOption
import com.example.data.local.prefs.QuranReaderSettings
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.ReciterOption
import com.example.ui.components.AppTopBar
import com.example.ui.components.PrimaryRoundPlayButton
import com.example.ui.components.SurahNumberBadge
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.viewmodel.QuranReaderUiState
import kotlinx.coroutines.launch

private const val BISMILLAH_ARABIC = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"

/**
 * Screen 6 — Surah Reader matching the attached reference design:
 * header (back, surah Bengali name, "n/total আয়াত", bookmark, settings gear),
 * Bismillah banner (hidden for surahs 1 and 9), rounded ayah cards with ornamental rosette badge,
 * large RTL Arabic, directly underneath Bengali meaning (playing card tinted light green),
 * and bottom control bar (list ayah picker, previous, big green play, next, overflow menu).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranReaderScreen(
    surahNumber: Int,
    initialAyahNumber: Int,
    state: QuranReaderUiState,
    playbackState: DuaPlaybackState,
    onBack: () -> Unit,
    onRetryLoadSurah: () -> Unit,
    onPlayFromAyah: (ayahNumber: Int) -> Unit,
    onToggleSurahPlayPause: () -> Unit,
    onRetryAudio: () -> Unit,
    onCycleRepeatMode: (QuranRepeatMode) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleBookmark: (ayahNumber: Int) -> Unit,
    onSaveLastRead: (ayahNumber: Int) -> Unit,
    onUpdateReaderSettings: ((QuranReaderSettings) -> QuranReaderSettings) -> Unit,
    onSelectReciter: (String) -> Unit,
    onSelectBengaliTranslator: (String) -> Unit = {},
    onDownloadAudioOffline: () -> Unit,
    onDismissBnTtsHint: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onDismissNoBnVoiceBanner: () -> Unit = {},
    onDownloadBengaliAudio: () -> Unit = {},
    onClearStatus: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showReadingSettings by remember { mutableStateOf(false) }
    var showAyahPicker by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val isThisSurahPlaying = playbackState.isQuranMode && playbackState.quranSurahNumber == surahNumber
    val activePlayingAyah = if (isThisSurahPlaying) playbackState.quranAyahNumber else -1
    val currentDisplayAyah = when {
        activePlayingAyah > 0 -> activePlayingAyah
        initialAyahNumber > 0 -> initialAyahNumber
        else -> 1
    }
    val totalAyahs = state.surah?.ayahCount ?: state.ayahs.size
    val activeAyahEntity = remember(state.ayahs, currentDisplayAyah) {
        state.ayahs.firstOrNull { it.ayahNumber == currentDisplayAyah } ?: state.ayahs.firstOrNull()
    }
    val isCurrentBookmarked = activeAyahEntity?.isBookmarked == true

    val isBengaliSpeaking = isThisSurahPlaying &&
        (playbackState.quranPhase == AyahPlaybackPhase.BENGALI || playbackState.quranPhase == AyahPlaybackPhase.GAP)
    val withBengaliActive = if (isThisSurahPlaying) playbackState.quranWithBengali else state.voiceSettings.quranWithBengali
    val showAudioError = isThisSurahPlaying && playbackState.audioUnavailable
    val showBismillah = surahNumber != 1 && surahNumber != 9 && state.ayahs.isNotEmpty()
    val headerOffset = if (showBismillah) 1 else 0

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    LaunchedEffect(state.ayahs.size, initialAyahNumber) {
        if (state.ayahs.isNotEmpty() && initialAyahNumber > 1) {
            val targetIdx = state.ayahs.indexOfFirst { it.ayahNumber >= initialAyahNumber }
            if (targetIdx >= 0) {
                listState.scrollToItem(targetIdx + headerOffset)
            }
        }
    }

    LaunchedEffect(activePlayingAyah) {
        if (activePlayingAyah > 0 && state.ayahs.isNotEmpty()) {
            val idx = state.ayahs.indexOfFirst { it.ayahNumber == activePlayingAyah }
            if (idx >= 0) {
                listState.animateScrollToItem(idx + headerOffset)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                AppTopBar(
                    title = state.surah?.bengaliName ?: "সূরা ${QuranSurahEntity.toBengaliDigits(surahNumber)}",
                    subtitle = if (totalAyahs > 0) {
                        "${QuranSurahEntity.toBengaliDigits(currentDisplayAyah.coerceIn(1, totalAyahs))}/${QuranSurahEntity.toBengaliDigits(totalAyahs)} আয়াত"
                    } else null,
                    onBack = onBack,
                    backTestTag = "quran_reader_back_button",
                    actions = {
                        IconButton(
                            onClick = {
                                val target = activeAyahEntity?.ayahNumber ?: 1
                                onSaveLastRead(target)
                                onToggleBookmark(target)
                            },
                            modifier = Modifier.testTag("quran_reader_header_bookmark_button"),
                        ) {
                            Icon(
                                imageVector = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (isCurrentBookmarked) "বুকমার্ক সরান" else "বুকমার্ক করুন",
                                tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(
                            onClick = { showReadingSettings = true },
                            modifier = Modifier.testTag("quran_reader_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "পড়ার সেটিংস",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                )
                if (state.isDownloadingAudio && state.audioDownloadTotal > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (state.audioDownloadDone.toFloat() / state.audioDownloadTotal.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (state.isDownloadingBnAudio && state.bnAudioDownloadTotal > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (state.bnAudioDownloadDone.toFloat() / state.bnAudioDownloadTotal.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        bottomBar = {
            SurahReaderBottomBar(
                isPlaying = isThisSurahPlaying && playbackState.status == PlaybackStatus.PLAYING,
                isBuffering = isThisSurahPlaying && playbackState.status == PlaybackStatus.BUFFERING,
                audioUnavailable = showAudioError,
                hasPrevious = currentDisplayAyah > 1,
                hasNext = totalAyahs > 0 && currentDisplayAyah < totalAyahs,
                repeatMode = playbackState.quranRepeatMode.takeIf { isThisSurahPlaying } ?: state.readerSettings.repeatMode,
                isSleepTimerActive = playbackState.isSleepTimerActive,
                sleepTimerText = SleepTimerController.formatRemainingBn(
                    remainingMs = playbackState.sleepTimerRemainingMs,
                    optionKey = playbackState.sleepTimerOptionKey,
                    surahsRemaining = playbackState.sleepTimerSurahsRemaining,
                ),
                isDownloadingAudio = state.isDownloadingAudio,
                audioDownloaded = state.surah?.audioDownloaded == true,
                isCloudVoiceConfigured = state.isCloudVoiceConfigured,
                showOverflowMenu = showOverflowMenu,
                onToggleOverflow = { showOverflowMenu = !showOverflowMenu },
                onDismissOverflow = { showOverflowMenu = false },
                onOpenAyahPicker = { showAyahPicker = true },
                onPreviousAyah = {
                    val prev = (currentDisplayAyah - 1).coerceAtLeast(1)
                    onSaveLastRead(prev)
                    onPlayFromAyah(prev)
                },
                onTogglePlayPause = onToggleSurahPlayPause,
                onNextAyah = {
                    val next = (currentDisplayAyah + 1).coerceAtMost(totalAyahs.coerceAtLeast(1))
                    onSaveLastRead(next)
                    onPlayFromAyah(next)
                },
                onRetryAudio = onRetryAudio,
                onOpenSleepTimer = {
                    showOverflowMenu = false
                    onOpenSleepTimer()
                },
                onCycleRepeat = {
                    val current = if (isThisSurahPlaying) playbackState.quranRepeatMode else state.readerSettings.repeatMode
                    onCycleRepeatMode(current.next())
                    showOverflowMenu = false
                },
                onDownloadAudioOffline = {
                    showOverflowMenu = false
                    onDownloadAudioOffline()
                },
                onDownloadBengaliAudio = {
                    showOverflowMenu = false
                    onDownloadBengaliAudio()
                },
                onToggleBookmarkCurrent = {
                    showOverflowMenu = false
                    val target = activeAyahEntity?.ayahNumber ?: 1
                    onSaveLastRead(target)
                    onToggleBookmark(target)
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
            when {
                state.isLoading && state.ayahs.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("সূরা লোড হচ্ছে…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                state.errorMessage != null && state.ayahs.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onRetryLoadSurah) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("পুনরায় চেষ্টা করুন")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp)
                            .testTag("quran_ayah_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (isThisSurahPlaying && playbackState.quranNoBengaliVoiceBanner) {
                            item(key = "no_bn_voice_banner") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = extra.playingTint,
                                    border = BorderStroke(1.dp, extra.playingBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("no_bengali_voice_banner"),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(
                                            text = "বাংলা অর্থের আসল কণ্ঠ নেই — সেটিংসে বাংলা অডিও সার্ভার দিন অথবা এআই ভয়েস চালু করুন",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    onDismissNoBnVoiceBanner()
                                                    onOpenSettings()
                                                },
                                                modifier = Modifier.testTag("banner_open_settings_button"),
                                            ) {
                                                Text("সেটিংস")
                                            }
                                            if (state.voiceSettings.quranAiVoiceEnabled) {
                                                TextButton(
                                                    onClick = {
                                                        onDismissNoBnVoiceBanner()
                                                        onDismissBnTtsHint()
                                                        val install = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        val fallback = Intent("com.android.settings.TTS_SETTINGS")
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        runCatching { context.startActivity(install) }
                                                            .onFailure { runCatching { context.startActivity(fallback) } }
                                                    },
                                                    modifier = Modifier.testTag("install_bn_tts_button"),
                                                ) {
                                                    Text("টিটিএস ইনস্টল")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Bismillah banner — hidden for surah 1 (part of ayah 1) and surah 9 (At-Tawbah)
                        if (showBismillah) {
                            item(key = "bismillah_banner") {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = BISMILLAH_ARABIC,
                                        fontFamily = NotoNaskhArabicFontFamily,
                                        fontSize = 26.sp,
                                        lineHeight = 44.sp,
                                        textAlign = TextAlign.Center,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp)
                                            .testTag("quran_bismillah_banner"),
                                    )
                                }
                            }
                        }

                        items(
                            items = state.ayahs,
                            key = { it.ayahNumber },
                        ) { ayah ->
                            val isActive = ayah.ayahNumber == activePlayingAyah
                            AyahCard(
                                ayah = ayah,
                                isActive = isActive,
                                isBengaliSpeaking = isActive && isBengaliSpeaking,
                                isBengaliPreparing = isActive && playbackState.quranBengaliPreparing,
                                forceShowBengali = withBengaliActive,
                                bengaliLabelBn = if (isActive) playbackState.quranBengaliLabelBn else "",
                                readerSettings = state.readerSettings,
                                onTapPlay = {
                                    onSaveLastRead(ayah.ayahNumber)
                                    onPlayFromAyah(ayah.ayahNumber)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showReadingSettings) {
        QuranReadingSettingsDialog(
            settings = state.readerSettings,
            selectedReciterId = state.voiceSettings.reciterId,
            selectedTranslatorId = state.voiceSettings.bengaliTranslatorId,
            onUpdateSettings = onUpdateReaderSettings,
            onSelectReciter = onSelectReciter,
            onSelectTranslator = onSelectBengaliTranslator,
            onDismiss = { showReadingSettings = false },
        )
    }

    if (showAyahPicker && state.ayahs.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showAyahPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
            ) {
                Text(
                    text = "আয়াত নির্বাচন করুন",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(state.ayahs, key = { "pick_${it.ayahNumber}" }) { ayah ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showAyahPicker = false
                                    scope.launch {
                                        val idx = state.ayahs.indexOfFirst { it.ayahNumber == ayah.ayahNumber }
                                        if (idx >= 0) {
                                            listState.animateScrollToItem(idx + headerOffset)
                                        }
                                    }
                                    onSaveLastRead(ayah.ayahNumber)
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SurahNumberBadge(
                                number = ayah.ayahNumber,
                                size = 34.dp,
                                highlighted = ayah.ayahNumber == activePlayingAyah,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = ayah.bengaliText.ifBlank { ayah.arabicText },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        HorizontalDivider(color = extra.divider)
                    }
                }
            }
        }
    }
}

@Composable
private fun AyahCard(
    ayah: QuranAyahEntity,
    isActive: Boolean,
    isBengaliSpeaking: Boolean,
    isBengaliPreparing: Boolean,
    forceShowBengali: Boolean,
    bengaliLabelBn: String,
    readerSettings: QuranReaderSettings,
    onTapPlay: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapPlay)
            .testTag("quran_ayah_item_${ayah.ayahNumber}"),
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) extra.playingTint else extra.surfaceSubtle,
        border = if (isActive) BorderStroke(1.2.dp, extra.playingBorder) else null,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                SurahNumberBadge(
                    number = ayah.ayahNumber,
                    size = 34.dp,
                    highlighted = isActive,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = ayah.arabicText,
                            fontFamily = NotoNaskhArabicFontFamily,
                            fontSize = readerSettings.arabicFontSizeSp.sp,
                            lineHeight = (readerSettings.arabicFontSizeSp * 1.65f).sp,
                            textAlign = TextAlign.Start,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (readerSettings.showBengali || forceShowBengali || isBengaliSpeaking) {
                        Spacer(modifier = Modifier.height(10.dp))
                        if (isBengaliSpeaking && isBengaliPreparing) {
                            Text(
                                text = "বাংলা অডিও তৈরি হচ্ছে…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        } else if (isBengaliSpeaking && bengaliLabelBn.isNotBlank()) {
                            Text(
                                text = bengaliLabelBn,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                        Text(
                            text = ayah.bengaliText.ifBlank { "বাংলা অনুবাদ লোড হচ্ছে…" },
                            fontSize = (readerSettings.translationFontSizeSp - 0.5f).coerceAtLeast(13f).sp,
                            lineHeight = (readerSettings.translationFontSizeSp * 1.48f).sp,
                            color = if (isBengaliSpeaking) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.testTag("quran_ayah_bn_${ayah.ayahNumber}"),
                        )
                    }

                    if (readerSettings.showEnglish && ayah.englishText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = ayah.englishText,
                            fontFamily = InterFontFamily,
                            fontSize = (readerSettings.translationFontSizeSp - 1f).coerceAtLeast(12f).sp,
                            lineHeight = (readerSettings.translationFontSizeSp * 1.4f).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SurahReaderBottomBar(
    isPlaying: Boolean,
    isBuffering: Boolean,
    audioUnavailable: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    repeatMode: QuranRepeatMode,
    isSleepTimerActive: Boolean,
    sleepTimerText: String,
    isDownloadingAudio: Boolean,
    audioDownloaded: Boolean,
    isCloudVoiceConfigured: Boolean,
    showOverflowMenu: Boolean,
    onToggleOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onOpenAyahPicker: () -> Unit,
    onPreviousAyah: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextAyah: () -> Unit,
    onRetryAudio: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onCycleRepeat: () -> Unit,
    onDownloadAudioOffline: () -> Unit,
    onDownloadBengaliAudio: () -> Unit,
    onToggleBookmarkCurrent: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(thickness = 1.dp, color = extra.divider)
            if (audioUnavailable) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "অডিও পাওয়া যায়নি",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRetryAudio,
                        modifier = Modifier.testTag("quran_audio_retry_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("পুনরায় চেষ্টা")
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onOpenAyahPicker,
                    modifier = Modifier.testTag("quran_reader_ayah_list_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "আয়াত তালিকা",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onPreviousAyah,
                    enabled = hasPrevious,
                    modifier = Modifier.testTag("quran_player_prev_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "আগের আয়াত",
                        tint = if (hasPrevious) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(30.dp),
                    )
                }
                PrimaryRoundPlayButton(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    size = 56.dp,
                    onClick = onTogglePlayPause,
                    contentDescription = if (isPlaying) "বিরতি দিন" else "সূরা শুনুন",
                    modifier = Modifier.testTag("quran_player_play_pause_button"),
                )
                IconButton(
                    onClick = onNextAyah,
                    enabled = hasNext,
                    modifier = Modifier.testTag("quran_player_next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "পরের আয়াত",
                        tint = if (hasNext) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(30.dp),
                    )
                }
                Box {
                    IconButton(
                        onClick = onToggleOverflow,
                        modifier = Modifier.testTag("quran_player_overflow_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "আরও অপশন",
                            tint = if (isSleepTimerActive || repeatMode != QuranRepeatMode.NONE) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = onDismissOverflow,
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (sleepTimerText.isNotBlank()) "ঘুমের টাইমার ($sleepTimerText)"
                                    else "ঘুমের টাইমার",
                                )
                            },
                            leadingIcon = { Icon(Icons.Outlined.Bedtime, contentDescription = null) },
                            onClick = onOpenSleepTimer,
                            modifier = Modifier.testTag("quran_player_sleep_timer_button"),
                        )
                        DropdownMenuItem(
                            text = { Text("রিপিট: ${repeatMode.labelBn}") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (repeatMode == QuranRepeatMode.AYAH) {
                                        Icons.Outlined.RepeatOne
                                    } else {
                                        Icons.Outlined.Repeat
                                    },
                                    contentDescription = null,
                                )
                            },
                            onClick = onCycleRepeat,
                            modifier = Modifier.testTag("quran_player_repeat_button"),
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when {
                                        isDownloadingAudio -> "অডিও ডাউনলোড হচ্ছে…"
                                        audioDownloaded -> "অডিও অফলাইনে সংরক্ষিত"
                                        else -> "অডিও অফলাইনে ডাউনলোড"
                                    },
                                )
                            },
                            leadingIcon = { Icon(Icons.Outlined.CloudDownload, contentDescription = null) },
                            enabled = !isDownloadingAudio,
                            onClick = onDownloadAudioOffline,
                            modifier = Modifier.testTag("quran_reader_audio_download_button"),
                        )
                        if (isCloudVoiceConfigured) {
                            DropdownMenuItem(
                                text = { Text("বাংলা অডিও ডাউনলোড") },
                                leadingIcon = { Icon(Icons.Outlined.CloudDownload, contentDescription = null) },
                                onClick = onDownloadBengaliAudio,
                                modifier = Modifier.testTag("download_surah_bn_audio_button"),
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("বর্তমান আয়াত বুকমার্ক") },
                            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, contentDescription = null) },
                            onClick = onToggleBookmarkCurrent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuranReadingSettingsDialog(
    settings: QuranReaderSettings,
    selectedReciterId: String,
    selectedTranslatorId: String,
    onUpdateSettings: ((QuranReaderSettings) -> QuranReaderSettings) -> Unit,
    onSelectReciter: (String) -> Unit,
    onSelectTranslator: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("পড়ার ও অডিও সেটিংস") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("বাংলা অনুবাদ দেখান", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.showBengali,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(showBengali = checked) } },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("ইংরেজি অনুবাদ দেখান", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.showEnglish,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(showEnglish = checked) } },
                    )
                }
                Text("বাংলা অনুবাদক", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BengaliTranslatorOption.DEFAULTS.forEach { tr ->
                        FilterChip(
                            selected = selectedTranslatorId == tr.id,
                            onClick = { onSelectTranslator(tr.id) },
                            label = { Text(tr.labelBn, maxLines = 1) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("আরবি ফন্ট: ${settings.arabicFontSizeSp.toInt()}sp", modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        onUpdateSettings { it.copy(arabicFontSizeSp = (it.arabicFontSizeSp - 2f).coerceAtLeast(18f)) }
                    }) {
                        Icon(Icons.Outlined.Remove, contentDescription = "ছোট করুন")
                    }
                    IconButton(onClick = {
                        onUpdateSettings { it.copy(arabicFontSizeSp = (it.arabicFontSizeSp + 2f).coerceAtMost(40f)) }
                    }) {
                        Icon(Icons.Outlined.Add, contentDescription = "বড় করুন")
                    }
                }
                Text("কারি (Reciter)", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReciterOption.AL_QURAN_CLOUD_RECITERS.forEach { reciter ->
                        FilterChip(
                            selected = selectedReciterId == reciter.editionId,
                            onClick = { onSelectReciter(reciter.editionId) },
                            label = { Text(reciter.labelBn, maxLines = 1) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("সম্পন্ন") }
        },
    )
}

private fun sampleReaderState(): QuranReaderUiState = QuranReaderUiState(
    surah = QuranSurahEntity(1, "الفاتحة", "সূরা আল-ফাতিহা", "Al-Fatihah", "The Opening", 7, "Meccan", 1, isDownloaded = true),
    ayahs = listOf(
        QuranAyahEntity(
            surahNumber = 1,
            ayahNumber = 1,
            arabicText = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
            bengaliText = "শুরু করছি আল্লাহর নামে যিনি পরম করুণাময়, অতি দয়ালু।",
            englishText = "In the name of Allah, the Entirely Merciful, the Especially Merciful.",
            juz = 1,
            page = 1,
        ),
        QuranAyahEntity(
            surahNumber = 1,
            ayahNumber = 2,
            arabicText = "الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ",
            bengaliText = "সমস্ত প্রশংসা আল্লাহর জন্য, যিনি সকল জগতের পালনকর্তা।",
            englishText = "[All] praise is [due] to Allah, Lord of the worlds.",
            juz = 1,
            page = 1,
        ),
        QuranAyahEntity(
            surahNumber = 1,
            ayahNumber = 3,
            arabicText = "الرَّحْمَٰنِ الرَّحِيمِ",
            bengaliText = "যিনি পরম করুণাময়, অতি দয়ালু।",
            englishText = "The Entirely Merciful, the Especially Merciful.",
            juz = 1,
            page = 1,
        ),
    ),
)

@Preview(name = "Surah Reader Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SurahReaderLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        QuranReaderScreen(
            surahNumber = 2,
            initialAyahNumber = 1,
            state = sampleReaderState().copy(
                surah = QuranSurahEntity(2, "البقرة", "সূরা আল-বাকারাহ", "Al-Baqarah", "The Cow", 286, "Medinan", 1),
            ),
            playbackState = DuaPlaybackState(
                isQuranMode = true,
                quranSurahNumber = 2,
                quranAyahNumber = 2,
                status = PlaybackStatus.PLAYING,
            ),
            onBack = {},
            onRetryLoadSurah = {},
            onPlayFromAyah = {},
            onToggleSurahPlayPause = {},
            onRetryAudio = {},
            onCycleRepeatMode = {},
            onOpenSleepTimer = {},
            onToggleBookmark = {},
            onSaveLastRead = {},
            onUpdateReaderSettings = {},
            onSelectReciter = {},
            onDownloadAudioOffline = {},
            onClearStatus = {},
        )
    }
}

@Preview(name = "Surah Reader Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SurahReaderDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        QuranReaderScreen(
            surahNumber = 2,
            initialAyahNumber = 1,
            state = sampleReaderState().copy(
                surah = QuranSurahEntity(2, "البقرة", "সূরা আল-বাকারাহ", "Al-Baqarah", "The Cow", 286, "Medinan", 1),
            ),
            playbackState = DuaPlaybackState(
                isQuranMode = true,
                quranSurahNumber = 2,
                quranAyahNumber = 2,
                status = PlaybackStatus.PLAYING,
            ),
            onBack = {},
            onRetryLoadSurah = {},
            onPlayFromAyah = {},
            onToggleSurahPlayPause = {},
            onRetryAudio = {},
            onCycleRepeatMode = {},
            onOpenSleepTimer = {},
            onToggleBookmark = {},
            onSaveLastRead = {},
            onUpdateReaderSettings = {},
            onSelectReciter = {},
            onDownloadAudioOffline = {},
            onClearStatus = {},
        )
    }
}

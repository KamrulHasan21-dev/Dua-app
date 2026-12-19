package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.speech.tts.TextToSpeech
import com.example.audio.AyahPlaybackPhase
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.audio.SleepTimerController
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranReaderSettings
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.ReciterOption
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.viewmodel.QuranReaderUiState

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
    onDownloadAudioOffline: () -> Unit,
    onDismissBnTtsHint: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onDismissNoBnVoiceBanner: () -> Unit = {},
    onDownloadBengaliAudio: () -> Unit = {},
    onClearStatus: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showReadingSettings by remember { mutableStateOf(false) }

    val isThisSurahPlaying = playbackState.isQuranMode && playbackState.quranSurahNumber == surahNumber
    val activePlayingAyah = if (isThisSurahPlaying) playbackState.quranAyahNumber else -1
    val isBengaliSpeaking = isThisSurahPlaying &&
        (playbackState.quranPhase == AyahPlaybackPhase.BENGALI || playbackState.quranPhase == AyahPlaybackPhase.GAP)
    val withBengaliActive = if (isThisSurahPlaying) playbackState.quranWithBengali else state.voiceSettings.quranWithBengali
    val translatorAttribution = when {
        isThisSurahPlaying && playbackState.quranBengaliAttribution.isNotBlank() -> playbackState.quranBengaliAttribution
        state.bengaliAttribution.isNotBlank() -> state.bengaliAttribution
        else -> com.example.data.local.prefs.BengaliTranslatorOption.byId(state.voiceSettings.bengaliTranslatorId)
            .let { "${it.labelBn} (${it.providerName})" }
    }
    val showAudioError = isThisSurahPlaying && playbackState.audioUnavailable

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    // Scroll to requested initial ayah once loaded
    LaunchedEffect(state.ayahs.size, initialAyahNumber) {
        if (state.ayahs.isNotEmpty() && initialAyahNumber > 1) {
            val targetIdx = state.ayahs.indexOfFirst { it.ayahNumber >= initialAyahNumber }
            if (targetIdx >= 0) {
                listState.scrollToItem(targetIdx)
            }
        }
    }

    // Auto-scroll to the active playing ayah during listening
    LaunchedEffect(activePlayingAyah) {
        if (activePlayingAyah > 0 && state.ayahs.isNotEmpty()) {
            val idx = state.ayahs.indexOfFirst { it.ayahNumber == activePlayingAyah }
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
            }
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
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.statusBarsPadding(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("quran_reader_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "পিছনে যান")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.surah?.bengaliName ?: "সূরা ${QuranSurahEntity.toBengaliDigits(surahNumber)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            state.surah?.let { s ->
                                Text(
                                    text = "${s.revelationLabelBn} • ${QuranSurahEntity.toBengaliDigits(s.ayahCount)} আয়াত • পারা ${QuranSurahEntity.toBengaliDigits(s.startJuz)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (state.readerSettings.showBengali || withBengaliActive) {
                                Text(
                                    text = "অনুবাদ: $translatorAttribution",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("quran_translator_attribution"),
                                )
                            }
                        }
                        IconButton(
                            onClick = onDownloadAudioOffline,
                            enabled = !state.isDownloadingAudio,
                            modifier = Modifier.testTag("quran_reader_audio_download_button"),
                        ) {
                            if (state.isDownloadingAudio) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.CloudDownload,
                                    contentDescription = "অডিও অফলাইনে সংরক্ষণ",
                                    tint = if (state.surah?.audioDownloaded == true) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = { showReadingSettings = true },
                            modifier = Modifier.testTag("quran_reader_settings_button"),
                        ) {
                            Icon(Icons.Outlined.TextFields, contentDescription = "পড়ার সেটিংস")
                        }
                    }
                    if (state.isDownloadingAudio && state.audioDownloadTotal > 0) {
                        LinearProgressIndicator(
                            progress = {
                                (state.audioDownloadDone.toFloat() / state.audioDownloadTotal.toFloat()).coerceIn(0f, 1f)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.isCloudVoiceConfigured && state.ayahs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (state.isDownloadingBnAudio && state.bnAudioDownloadTotal > 0) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "বাংলা অডিও ডাউনলোড: ${state.bnAudioDownloadDone}/${state.bnAudioDownloadTotal}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    LinearProgressIndicator(
                                        progress = {
                                            (state.bnAudioDownloadDone.toFloat() / state.bnAudioDownloadTotal.toFloat()).coerceIn(0f, 1f)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = onDownloadBengaliAudio,
                                    modifier = Modifier.testTag("download_surah_bn_audio_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "এই সূরার বাংলা অডিও ডাউনলোড",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = adaptiveColors.border)
                }
            }
        },
        bottomBar = {
            SurahPlayerBottomBar(
                surahNameBn = state.surah?.bengaliName.orEmpty(),
                isPlaying = isThisSurahPlaying && playbackState.status == PlaybackStatus.PLAYING,
                isBuffering = isThisSurahPlaying && playbackState.status == PlaybackStatus.BUFFERING,
                activeAyah = if (isThisSurahPlaying) playbackState.quranAyahNumber else 0,
                repeatMode = playbackState.quranRepeatMode.takeIf { isThisSurahPlaying } ?: state.readerSettings.repeatMode,
                audioUnavailable = showAudioError,
                quranWithBengali = if (state.voiceSettings.mp3QuranFullSurahMode) false
                    else if (isThisSurahPlaying) playbackState.quranWithBengali else state.voiceSettings.quranWithBengali,
                mp3QuranFullSurahMode = state.voiceSettings.mp3QuranFullSurahMode,
                bengaliLabelBn = if (isThisSurahPlaying) playbackState.quranBengaliLabelBn else "",
                isBengaliPreparing = isThisSurahPlaying && playbackState.quranBengaliPreparing,
                isBengaliSpeaking = isBengaliSpeaking,
                sleepTimerText = SleepTimerController.formatRemainingBn(
                    remainingMs = playbackState.sleepTimerRemainingMs,
                    optionKey = playbackState.sleepTimerOptionKey,
                    surahsRemaining = playbackState.sleepTimerSurahsRemaining,
                ),
                isSleepTimerActive = playbackState.isSleepTimerActive,
                onTogglePlayPause = onToggleSurahPlayPause,
                onRetryAudio = onRetryAudio,
                onCycleRepeat = {
                    val current = if (isThisSurahPlaying) playbackState.quranRepeatMode else state.readerSettings.repeatMode
                    onCycleRepeatMode(current.next())
                },
                onOpenSleepTimer = onOpenSleepTimer,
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
                        CircularProgressIndicator()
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
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isThisSurahPlaying && playbackState.quranNoBengaliVoiceBanner) {
                            item(key = "no_bn_voice_banner") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("no_bengali_voice_banner"),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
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
                                onToggleBookmark = {
                                    onSaveLastRead(ayah.ayahNumber)
                                    onToggleBookmark(ayah.ayahNumber)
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
            onUpdateSettings = onUpdateReaderSettings,
            onSelectReciter = onSelectReciter,
            onDismiss = { showReadingSettings = false },
        )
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
    onToggleBookmark: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTapPlay)
            .testTag("quran_ayah_item_${ayah.ayahNumber}"),
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else adaptiveColors.border,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primaryContainer,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = QuranSurahEntity.toBengaliDigits(ayah.ayahNumber),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActive) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "পারা ${QuranSurahEntity.toBengaliDigits(ayah.juz)} • পৃষ্ঠা ${QuranSurahEntity.toBengaliDigits(ayah.page)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.testTag("quran_bookmark_${ayah.ayahNumber}"),
                ) {
                    Icon(
                        imageVector = if (ayah.isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (ayah.isBookmarked) "বুকমার্ক সরান" else "বুকমার্ক করুন",
                        tint = if (ayah.isBookmarked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = ayah.arabicText,
                    fontFamily = NotoNaskhArabicFontFamily,
                    fontSize = readerSettings.arabicFontSizeSp.sp,
                    lineHeight = (readerSettings.arabicFontSizeSp * 1.65f).sp,
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (readerSettings.showBengali || forceShowBengali || isBengaliSpeaking) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBengaliSpeaking) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    else androidx.compose.ui.graphics.Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quran_ayah_bn_${ayah.ayahNumber}"),
                ) {
                    Column(modifier = if (isBengaliSpeaking) Modifier.padding(8.dp) else Modifier) {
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
                            fontSize = (readerSettings.translationFontSizeSp - 0.5f).coerceAtLeast(12f).sp,
                            lineHeight = (readerSettings.translationFontSizeSp * 1.45f).sp,
                            fontWeight = if (isBengaliSpeaking) FontWeight.Medium else FontWeight.Normal,
                            color = if (isBengaliSpeaking) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }

            if (readerSettings.showEnglish && ayah.englishText.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = ayah.englishText,
                    fontFamily = InterFontFamily,
                    fontSize = (readerSettings.translationFontSizeSp - 0.5f).coerceAtLeast(12f).sp,
                    lineHeight = (readerSettings.translationFontSizeSp * 1.4f).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SurahPlayerBottomBar(
    surahNameBn: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
    activeAyah: Int,
    repeatMode: QuranRepeatMode,
    audioUnavailable: Boolean,
    quranWithBengali: Boolean,
    mp3QuranFullSurahMode: Boolean = false,
    bengaliLabelBn: String,
    isBengaliPreparing: Boolean,
    isBengaliSpeaking: Boolean,
    sleepTimerText: String,
    isSleepTimerActive: Boolean,
    onTogglePlayPause: () -> Unit,
    onRetryAudio: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(0.5.dp, adaptiveColors.border),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            if (audioUnavailable) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "অডিও পাওয়া যায়নি",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRetryAudio,
                        modifier = Modifier.testTag("quran_audio_retry_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("পুনরায় চেষ্টা")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("quran_player_play_pause_button"),
                ) {
                    when {
                        isBuffering -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        isPlaying -> Icon(
                            Icons.Outlined.Pause,
                            contentDescription = "বিরতি",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                        else -> Icon(
                            Icons.Outlined.PlayArrow,
                            contentDescription = "সূরা শুনুন",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = surahNameBn.ifBlank { "কুরআন তেলাওয়াত" },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            mp3QuranFullSurahMode -> "পুরো সূরা একটানা (শুধু আরবি)"
                            isBengaliSpeaking && isBengaliPreparing ->
                                "আয়াত ${QuranSurahEntity.toBengaliDigits(activeAyah)} • বাংলা অডিও তৈরি হচ্ছে…"
                            isBengaliSpeaking && bengaliLabelBn.isNotBlank() ->
                                "আয়াত ${QuranSurahEntity.toBengaliDigits(activeAyah)} • $bengaliLabelBn"
                            activeAyah > 0 && sleepTimerText.isNotBlank() ->
                                "আয়াত ${QuranSurahEntity.toBengaliDigits(activeAyah)} • $sleepTimerText"
                            activeAyah > 0 ->
                                "আয়াত ${QuranSurahEntity.toBengaliDigits(activeAyah)} • ${if (quranWithBengali) "বাংলা সহ" else "শুধু আরবি"}"
                            sleepTimerText.isNotBlank() -> "টাইমার: $sleepTimerText"
                            else -> if (quranWithBengali) "বাংলা অর্থসহ শুনতে ট্যাপ করুন" else "আয়াতে ট্যাপ করে তেলাওয়াত শুরু করুন"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("quran_player_repeat_button"),
                ) {
                    Icon(
                        imageVector = if (repeatMode == QuranRepeatMode.AYAH) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                        contentDescription = repeatMode.labelBn,
                        tint = if (repeatMode == QuranRepeatMode.NONE) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(
                    onClick = onOpenSleepTimer,
                    modifier = Modifier.testTag("quran_player_sleep_timer_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = "ঘুমের টাইমার",
                        tint = if (isSleepTimerActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuranReadingSettingsDialog(
    settings: QuranReaderSettings,
    selectedReciterId: String,
    onUpdateSettings: ((QuranReaderSettings) -> QuranReaderSettings) -> Unit,
    onSelectReciter: (String) -> Unit,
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

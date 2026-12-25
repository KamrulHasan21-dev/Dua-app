package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.VoiceSettings
import com.example.ui.components.AppTopBar
import com.example.ui.components.MosqueIllustration
import com.example.ui.components.PrimaryRoundPlayButton
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import java.util.Locale

@Composable
fun FullPlayerScreen(
    playbackState: DuaPlaybackState,
    voiceSettings: VoiceSettings,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onStop: () -> Unit,
    onSeekFraction: (Float) -> Unit = {},
) {
    val extra = LocalAdaptiveColors.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var shuffleEnabled by remember { mutableStateOf(false) }

    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    val isBuffering = playbackState.status == PlaybackStatus.BUFFERING
    val isQuran = playbackState.isQuranMode

    val displayTitle = when {
        isQuran && playbackState.quranSurahNameBn.isNotBlank() -> playbackState.quranSurahNameBn
        playbackState.activeTitleBn.isNotBlank() -> playbackState.activeTitleBn
        else -> "অডিও প্লেয়ার"
    }

    val displaySubtitle = when {
        isQuran && playbackState.quranAyahCount > 0 ->
            "আয়াত ${QuranSurahEntity.toBengaliDigits(playbackState.quranAyahNumber.coerceAtLeast(1))}/${QuranSurahEntity.toBengaliDigits(playbackState.quranAyahCount)}"
        playbackState.isActive && playbackState.totalRepeats > 1 ->
            "পুনরাবৃত্তি ${QuranSurahEntity.toBengaliDigits(playbackState.currentRepeatIndex)}/${QuranSurahEntity.toBengaliDigits(playbackState.totalRepeats)}"
        playbackState.isActive -> "দোয়া ও তেলাওয়াত"
        else -> "কোনো অডিও চালু নেই"
    }

    val progressFraction = if (isQuran) {
        when {
            playbackState.quranProgressFraction > 0f -> playbackState.quranProgressFraction.coerceIn(0f, 1f)
            playbackState.quranAyahCount > 0 ->
                (playbackState.quranAyahNumber.coerceAtLeast(1).toFloat() / playbackState.quranAyahCount.toFloat())
                    .coerceIn(0f, 1f)
            else -> 0f
        }
    } else {
        if (playbackState.totalRepeats > 0 && playbackState.isActive) {
            (playbackState.currentRepeatIndex.toFloat() / playbackState.totalRepeats.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    val leftCounterText = when {
        isQuran && playbackState.quranAyahCount > 0 ->
            "আয়াত ${QuranSurahEntity.toBengaliDigits(playbackState.quranAyahNumber.coerceAtLeast(1))}"
        playbackState.isActive ->
            "${QuranSurahEntity.toBengaliDigits(playbackState.currentRepeatIndex)}"
        else -> "০:০০"
    }

    val rightCounterText = when {
        isQuran && playbackState.quranAyahCount > 0 ->
            "মোট ${QuranSurahEntity.toBengaliDigits(playbackState.quranAyahCount)}"
        playbackState.isActive ->
            "${QuranSurahEntity.toBengaliDigits(playbackState.totalRepeats)}"
        else -> "০:০০"
    }

    val speedLabel = String.format(Locale.US, "%.2gx", voiceSettings.playbackSpeed)
    val repeatIcon = if (
        (isQuran && playbackState.quranRepeatMode == QuranRepeatMode.AYAH) ||
        (!isQuran && voiceSettings.repeatCount > 1)
    ) {
        Icons.Rounded.RepeatOne
    } else {
        Icons.Rounded.Repeat
    }
    val isRepeatActive = (isQuran && playbackState.quranRepeatMode != QuranRepeatMode.NONE) ||
        (!isQuran && voiceSettings.repeatCount > 1)

    val timerSubtitle = if (playbackState.isSleepTimerActive && playbackState.sleepTimerRemainingMs > 0L) {
        val mins = (playbackState.sleepTimerRemainingMs / 60_000L).coerceAtLeast(1L)
        "${QuranSurahEntity.toBengaliDigits(mins.toInt())} মি."
    } else if (playbackState.isSleepTimerActive) {
        "চালু"
    } else {
        "টাইমার"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = "",
                onBack = onBack,
                backTestTag = "full_player_back_button",
                actions = {
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("full_player_menu_button"),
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
                                text = { Text("প্লেয়ার সেটিংস") },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenPlayerSettings()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("স্লিপ টাইমার") },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenSleepTimer()
                                },
                            )
                            if (playbackState.isActive) {
                                DropdownMenuItem(
                                    text = { Text("বন্ধ করুন") },
                                    onClick = {
                                        showOverflowMenu = false
                                        onStop()
                                        onBack()
                                    },
                                )
                            }
                        }
                    }
                },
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
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Large rounded artwork (vector mosque illustration)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .widthIn(max = 280.dp)
                        .aspectRatio(1f)
                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(26.dp))
                        .clip(RoundedCornerShape(26.dp)),
                ) {
                    MosqueIllustration(
                        modifier = Modifier.fillMaxSize(),
                        withTextScrim = false,
                    )
                }

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("full_player_title"),
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Progress bar + counters
                Slider(
                    value = progressFraction,
                    onValueChange = { if (isQuran && playbackState.quranAyahCount > 1) onSeekFraction(it) },
                    enabled = isQuran && playbackState.quranAyahCount > 1,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = extra.chipTrack,
                        disabledThumbColor = MaterialTheme.colorScheme.primary,
                        disabledActiveTrackColor = MaterialTheme.colorScheme.primary,
                        disabledInactiveTrackColor = extra.chipTrack,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("full_player_progress_slider"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = leftCounterText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = rightCounterText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Transport controls row: Shuffle, Prev, Big green Play/Pause, Next, Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { shuffleEnabled = !shuffleEnabled },
                        modifier = Modifier.testTag("full_player_shuffle_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "শাফল",
                            tint = if (shuffleEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = onPrevious,
                        enabled = playbackState.isActive,
                        modifier = Modifier.testTag("full_player_prev_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "পূর্ববর্তী",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    PrimaryRoundPlayButton(
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        onClick = onTogglePlayPause,
                        size = 64.dp,
                        modifier = Modifier.testTag("full_player_play_pause_button"),
                    )
                    IconButton(
                        onClick = onNext,
                        enabled = playbackState.isActive,
                        modifier = Modifier.testTag("full_player_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "পরবর্তী",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier.testTag("full_player_repeat_button"),
                    ) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = "পুনরাবৃত্তি",
                            tint = if (isRepeatActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(34.dp))

                // Three bottom action tiles: Speed, Sleep timer, Playlist
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlayerActionTile(
                        titleText = speedLabel,
                        label = "গতি",
                        icon = null,
                        highlighted = voiceSettings.playbackSpeed != 1.0f,
                        onClick = onCycleSpeed,
                        testTag = "full_player_speed_tile",
                        modifier = Modifier.weight(1f),
                    )
                    PlayerActionTile(
                        titleText = null,
                        label = timerSubtitle,
                        icon = Icons.Outlined.Timer,
                        highlighted = playbackState.isSleepTimerActive,
                        onClick = onOpenSleepTimer,
                        testTag = "full_player_timer_tile",
                        modifier = Modifier.weight(1f),
                    )
                    PlayerActionTile(
                        titleText = null,
                        label = "প্লেলিস্ট",
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        highlighted = false,
                        onClick = onOpenPlaylist,
                        testTag = "full_player_playlist_tile",
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun PlayerActionTile(
    titleText: String?,
    label: String,
    icon: ImageVector?,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extra = LocalAdaptiveColors.current
    Surface(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else extra.surfaceSubtle,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (titleText != null) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(showBackground = true, name = "Full Player Light")
@Composable
private fun FullPlayerLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        FullPlayerScreen(
            playbackState = DuaPlaybackState(
                activeDuaId = "d1",
                activeTitleBn = "সকালের দোয়া",
                status = PlaybackStatus.PLAYING,
                currentRepeatIndex = 2,
                totalRepeats = 3,
            ),
            voiceSettings = VoiceSettings(),
            onBack = {},
            onTogglePlayPause = {},
            onPrevious = {},
            onNext = {},
            onCycleSpeed = {},
            onCycleRepeat = {},
            onOpenSleepTimer = {},
            onOpenPlaylist = {},
            onOpenPlayerSettings = {},
            onStop = {},
        )
    }
}

@Preview(showBackground = true, name = "Full Player Dark")
@Composable
private fun FullPlayerDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        FullPlayerScreen(
            playbackState = DuaPlaybackState(
                activeDuaId = "d1",
                activeTitleBn = "সকালের দোয়া",
                status = PlaybackStatus.PAUSED,
                currentRepeatIndex = 1,
                totalRepeats = 3,
            ),
            voiceSettings = VoiceSettings(),
            onBack = {},
            onTogglePlayPause = {},
            onPrevious = {},
            onNext = {},
            onCycleSpeed = {},
            onCycleRepeat = {},
            onOpenSleepTimer = {},
            onOpenPlaylist = {},
            onOpenPlayerSettings = {},
            onStop = {},
        )
    }
}

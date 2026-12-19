package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.audio.SleepTimerController
import com.example.data.local.db.QuranSurahEntity
import com.example.ui.theme.LocalAdaptiveColors

/**
 * Persistent compact Quran mini-player docked above the bottom navigation bar.
 * Shows current surah/ayah, play/pause, stop, sleep timer remaining time, and retry on audio error.
 */
@Composable
fun QuranMiniPlayer(
    playbackState: DuaPlaybackState,
    onOpenReader: (surahNumber: Int, ayahNumber: Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!playbackState.isQuranMode || (!playbackState.isActive && !playbackState.audioUnavailable)) return
    val adaptiveColors = LocalAdaptiveColors.current
    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    val isBuffering = playbackState.status == PlaybackStatus.BUFFERING
    val timerText = SleepTimerController.formatRemainingBn(
        remainingMs = playbackState.sleepTimerRemainingMs,
        optionKey = playbackState.sleepTimerOptionKey,
        surahsRemaining = playbackState.sleepTimerSurahsRemaining,
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable {
                onOpenReader(
                    playbackState.quranSurahNumber.coerceIn(1, 114),
                    playbackState.quranAyahNumber.coerceAtLeast(1),
                )
            }
            .testTag("quran_mini_player"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(
            1.dp,
            if (playbackState.audioUnavailable) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playbackState.quranSurahNameBn.ifBlank { "কুরআন তেলাওয়াত" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = if (playbackState.audioUnavailable) {
                    "অডিও পাওয়া যায়নি"
                } else {
                    buildString {
                        append("আয়াত ")
                        append(QuranSurahEntity.toBengaliDigits(playbackState.quranAyahNumber.coerceAtLeast(1)))
                        if (timerText.isNotBlank()) {
                            append(" • ")
                            append(timerText)
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (playbackState.audioUnavailable) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (playbackState.audioUnavailable) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("quran_mini_retry_button"),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("পুনরায়")
                }
            } else {
                IconButton(
                    onClick = onOpenSleepTimer,
                    modifier = Modifier.testTag("quran_mini_sleep_timer_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = "ঘুমের টাইমার",
                        tint = if (playbackState.isSleepTimerActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("quran_mini_play_pause_button"),
                ) {
                    when {
                        isBuffering -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        isPlaying -> Icon(
                            Icons.Outlined.Pause,
                            contentDescription = "বিরতি",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        else -> Icon(
                            Icons.Outlined.PlayArrow,
                            contentDescription = "চালান",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            IconButton(
                onClick = onStop,
                modifier = Modifier.testTag("quran_mini_stop_button"),
            ) {
                Icon(
                    Icons.Outlined.Stop,
                    contentDescription = "বন্ধ করুন",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

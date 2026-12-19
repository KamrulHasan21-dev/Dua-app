package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AudioStepKind
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.VoiceSettings
import com.example.ui.theme.LocalAdaptiveColors

/**
 * Compact play/pause icon button for Dua Library cards (reserves full 48dp touch target).
 */
@Composable
fun DuaAudioMiniButton(
    duaId: String,
    playbackState: DuaPlaybackState,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPlaying = playbackState.isPlayingDua(duaId)
    val isBuffering = playbackState.activeDuaId == duaId && playbackState.status == PlaybackStatus.BUFFERING
    val isPaused = playbackState.isPausedDua(duaId)
    IconButton(
        onClick = onTogglePlayPause,
        modifier = modifier.testTag("audio_mini_button_$duaId"),
    ) {
        when {
            isBuffering -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            isPlaying -> Icon(
                imageVector = Icons.Outlined.Pause,
                contentDescription = "বিরতি দিন",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            else -> Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = if (isPaused) "আবার চালান" else "দোয়া শুনুন",
                tint = if (isPaused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * Full voice bar for the Dua Detail bottom sheet: play/pause/stop, speed 0.75/1/1.25,
 * repeat 1/3/7, active source badge, and Bengali TTS install hint if missing.
 */
@Composable
fun DuaAudioDetailPanel(
    duaId: String,
    hasAudioUrl: Boolean,
    playbackState: DuaPlaybackState,
    voiceSettings: VoiceSettings,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectRepeat: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val isThisDua = playbackState.activeDuaId == duaId
    val isPlaying = playbackState.isPlayingDua(duaId)
    val isPaused = playbackState.isPausedDua(duaId)
    val isBuffering = isThisDua && playbackState.status == PlaybackStatus.BUFFERING

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = when {
                                isThisDua && playbackState.activeSourceKind == AudioStepKind.BENGALI_MEANING_TTS -> "বাংলা অর্থ পাঠ চলছে"
                                isThisDua && playbackState.activeSourceKind == AudioStepKind.ARABIC_TTS -> "আরবি TTS পাঠ"
                                isPlaying -> "তেলাওয়াত চলছে (${playbackState.currentRepeatIndex}/${playbackState.totalRepeats})"
                                hasAudioUrl -> ReciterOption.byId(voiceSettings.reciterId).labelBn
                                else -> "আরবি TTS দিয়ে শুনুন"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (hasAudioUrl) "অডিও ক্যাশ (অফলাইনে পুনরায় চলে)" else "অডিও URL নেই — TTS ফলব্যাক",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("detail_audio_play_pause_button"),
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlaying) "বিরতি" else "চালান",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (isPlaying || isPaused) {
                        IconButton(
                            onClick = onStop,
                            modifier = Modifier.testTag("detail_audio_stop_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = "বন্ধ করুন",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "গতি:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VoiceSettings.SPEED_OPTIONS.forEach { speed ->
                    FilterChip(
                        selected = kotlin.math.abs(voiceSettings.playbackSpeed - speed) < 0.01f,
                        onClick = { onSelectSpeed(speed) },
                        label = { Text("${formatSpeed(speed)}x") },
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "পুনরাবৃত্তি:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VoiceSettings.REPEAT_OPTIONS.forEach { count ->
                    FilterChip(
                        selected = voiceSettings.repeatCount == count,
                        onClick = { onSelectRepeat(count) },
                        label = { Text("${count}বার") },
                    )
                }
            }

            if (playbackState.statusHint != null && (isThisDua || playbackState.isBengaliTtsHint)) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = playbackState.statusHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private fun formatSpeed(speed: Float): String = when {
    kotlin.math.abs(speed - 0.75f) < 0.01f -> "0.75"
    kotlin.math.abs(speed - 1.25f) < 0.01f -> "1.25"
    else -> "1"
}

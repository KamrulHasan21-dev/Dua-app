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
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.example.audio.AudioStepKind
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaAudioType
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.VoiceSettings
import com.example.ui.theme.LocalAdaptiveColors

/**
 * Small clear badge showing whether a dua plays real reciter audio ("প্রকৃত তিলাওয়াত")
 * or device TextToSpeech ("এআই/মেশিন ভয়েস"). Never used for Quran ayahs.
 */
@Composable
fun DuaAudioTypeChip(
    audioType: DuaAudioType,
    modifier: Modifier = Modifier,
) {
    if (audioType == DuaAudioType.NONE) return
    val adaptiveColors = LocalAdaptiveColors.current
    val isReal = audioType == DuaAudioType.REAL
    val containerColor = if (isReal) adaptiveColors.primaryLight else MaterialTheme.colorScheme.secondaryContainer
    val contentColor = if (isReal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        modifier = modifier.testTag("audio_type_chip_${audioType.key.lowercase()}"),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = if (isReal) Icons.Outlined.GraphicEq else Icons.Outlined.SmartToy,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = audioType.labelBn,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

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
 * Full voice bar for the Dua Detail bottom sheet: play/pause/stop, audio type chip
 * ("প্রকৃত তিলাওয়াত" / "এআই/মেশিন ভয়েস"), first-use machine voice note, speed 0.75/1/1.25,
 * repeat 1/3/7, active source badge, and TTS install hint if missing.
 */
@Composable
fun DuaAudioDetailPanel(
    duaId: String,
    hasAudioUrl: Boolean,
    audioType: DuaAudioType = if (hasAudioUrl) DuaAudioType.REAL else DuaAudioType.AI_TTS,
    playbackState: DuaPlaybackState,
    voiceSettings: VoiceSettings,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectRepeat: (Int) -> Unit,
    onDismissAiVoiceNote: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val isThisDua = playbackState.activeDuaId == duaId
    val isPlaying = playbackState.isPlayingDua(duaId)
    val isPaused = playbackState.isPausedDua(duaId)
    val isBuffering = isThisDua && playbackState.status == PlaybackStatus.BUFFERING
    val effectiveType = when {
        isThisDua && playbackState.activeSourceKind == AudioStepKind.ARABIC_TTS -> DuaAudioType.AI_TTS
        isThisDua && playbackState.activeSourceKind == AudioStepKind.BENGALI_MEANING_TTS -> DuaAudioType.AI_TTS
        isThisDua && playbackState.activeSourceKind == AudioStepKind.REMOTE_URL -> DuaAudioType.REAL
        else -> audioType
    }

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = when {
                                    isThisDua && playbackState.activeSourceKind == AudioStepKind.BENGALI_MEANING_TTS -> "বাংলা অর্থ পাঠ চলছে"
                                    isThisDua && playbackState.activeSourceKind == AudioStepKind.ARABIC_TTS -> "আরবি মেশিন ভয়েস চলছে"
                                    isPlaying -> "তেলাওয়াত চলছে (${playbackState.currentRepeatIndex}/${playbackState.totalRepeats})"
                                    hasAudioUrl -> ReciterOption.byId(voiceSettings.reciterId).labelBn
                                    voiceSettings.useAiVoiceFallback -> "আরবি এআই/মেশিন ভয়েস"
                                    else -> "আসল অডিও নেই"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        DuaAudioTypeChip(audioType = effectiveType)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                hasAudioUrl -> "অডিও ক্যাশ (অফলাইনে পুনরায় চলে)"
                                voiceSettings.useAiVoiceFallback -> "আসল অডিও URL নেই — TTS ফলব্যাক"
                                else -> "এআই ভয়েস ফলব্যাক সেটিংস থেকে বন্ধ আছে"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        enabled = effectiveType != DuaAudioType.NONE || hasAudioUrl,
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

            if (effectiveType == DuaAudioType.AI_TTS && !voiceSettings.aiVoiceNoteSeen) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth().testTag("ai_voice_first_use_note"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = DuaAudioType.AI_VOICE_FIRST_USE_NOTE_BN,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        if (onDismissAiVoiceNote != null) {
                            TextButton(onClick = onDismissAiVoiceNote) {
                                Text("বুঝেছি", style = MaterialTheme.typography.labelSmall)
                            }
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

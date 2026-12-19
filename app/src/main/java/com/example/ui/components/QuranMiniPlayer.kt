package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.audio.AyahPlaybackPhase
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.QuranSurahEntity
import com.example.ui.theme.DarkPrimaryContainer
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.LightPrimaryLight
import com.example.ui.theme.LightSurface
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating rounded mini-player card docked above bottom navigation (both Quran & Dua modes).
 * - Subtle light/dark-aware green gradient with soft elevation and 28.dp rounded corners.
 * - Shows title (Surah Bengali + Arabic + "আয়াত ১২/২৮৬" or Dua title), thin progress bar (no timestamps),
 *   mode chip ("বাংলা সহ" / "শুধু আরবি"), AI voice chip when applicable, prev / large play-pause / next,
 *   and a gear icon opening "প্লেয়ার সেটিংস".
 * - Tap card body to expand full player (0.97f press scale).
 * - Swipe down OR left/right to stop and dismiss.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuranMiniPlayer(
    playbackState: DuaPlaybackState,
    onOpenReader: (surahNumber: Int, ayahNumber: Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDua: (duaId: String) -> Unit = {},
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onOpenSettings: () -> Unit = onOpenSleepTimer,
    applyNavBarPadding: Boolean = false,
) {
    if (!playbackState.isActive && !playbackState.audioUnavailable) return

    val animationsEnabled = rememberAnimationsEnabled()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 80.dp.toPx() } }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val interactionSource = remember { MutableInteractionSource() }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val gradientColors = if (isDark) {
        listOf(DarkPrimaryContainer, DarkSurface)
    } else {
        listOf(LightPrimaryLight.copy(alpha = 0.85f), LightSurface)
    }
    val borderColor = if (playbackState.audioUnavailable) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.35f else 0.22f)
    }

    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    val isBuffering = playbackState.status == PlaybackStatus.BUFFERING
    val isQuran = playbackState.isQuranMode

    val primaryTitle = if (isQuran) {
        playbackState.quranSurahNameBn.ifBlank { "কুরআন তিলাওয়াত" }
    } else {
        playbackState.activeTitleBn.ifBlank { "দোয়া অডিও" }
    }
    val arabicName = if (isQuran) playbackState.quranSurahNameAr.trim() else ""
    val ayahLine = if (isQuran) {
        if (playbackState.audioUnavailable) {
            "অডিও পাওয়া যায়নি"
        } else {
            val currentBn = QuranSurahEntity.toBengaliDigits(playbackState.quranAyahNumber.coerceAtLeast(1))
            val totalBn = if (playbackState.quranAyahCount > 0) {
                "/${QuranSurahEntity.toBengaliDigits(playbackState.quranAyahCount)}"
            } else ""
            "আয়াত $currentBn$totalBn"
        }
    } else {
        if (playbackState.audioUnavailable) "অডিও পাওয়া যায়নি" else "দোয়া চলছে"
    }

    val progress = if (isQuran) {
        when {
            playbackState.quranProgressFraction > 0f -> playbackState.quranProgressFraction.coerceIn(0f, 1f)
            playbackState.quranAyahCount > 0 ->
                (playbackState.quranAyahNumber.coerceAtLeast(1).toFloat() / playbackState.quranAyahCount.toFloat())
                    .coerceIn(0f, 1f)
            else -> 0f
        }
    } else {
        if (playbackState.totalRepeats > 0) {
            (playbackState.currentRepeatIndex.coerceAtLeast(1).toFloat() / playbackState.totalRepeats.toFloat())
                .coerceIn(0f, 1f)
        } else 0f
    }

    val aiVoiceChipText = when {
        isQuran && playbackState.quranWithBengali &&
            playbackState.quranBengaliAudioType == DuaAudioType.AI_TTS ->
            if (playbackState.quranPhase == AyahPlaybackPhase.BENGALI) "বাংলা: এআই ভয়েস" else "বাংলা এআই"
        !isQuran && playbackState.activeAudioType == DuaAudioType.AI_TTS -> "এআই/মেশিন ভয়েস"
        else -> null
    }

    val containerModifier = modifier
        .fillMaxWidth()
        .imePadding()
        .then(if (applyNavBarPadding) Modifier.navigationBarsPadding() else Modifier)
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
        .pointerInput(onStop, dismissThresholdPx) {
            detectDragGestures(
                onDragEnd = {
                    val dismissed = abs(offsetX.value) >= dismissThresholdPx || offsetY.value >= dismissThresholdPx
                    if (dismissed) {
                        onStop()
                    } else {
                        scope.launch { offsetX.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                        scope.launch { offsetY.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                    }
                },
                onDragCancel = {
                    scope.launch { offsetX.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                    scope.launch { offsetY.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    val nextX = offsetX.value + dragAmount.x
                    val nextY = (offsetY.value + dragAmount.y).coerceAtLeast(0f)
                    scope.launch {
                        offsetX.snapTo(nextX)
                        offsetY.snapTo(nextY)
                    }
                },
            )
        }
        .pressScale(animationsEnabled = animationsEnabled, interactionSource = interactionSource, pressedScale = 0.97f)
        .testTag("quran_mini_player")

    Surface(
        modifier = containerModifier,
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClickLabel = "পূর্ণ প্লেয়ার খুলুন",
                ) {
                    if (isQuran) {
                        onOpenReader(
                            playbackState.quranSurahNumber.coerceIn(1, 114),
                            playbackState.quranAyahNumber.coerceAtLeast(1),
                        )
                    } else {
                        val duaId = playbackState.activeDuaId
                        if (!duaId.isNullOrBlank()) onOpenDua(duaId)
                    }
                }
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
        ) {
            // Subtle drag handle cue at top center
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 6.dp)
                    .width(32.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Title + ayah counter + mode/voice chips
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = primaryTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (arabicName.isNotBlank()) {
                            Text(
                                text = arabicName,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = NotoNaskhArabicFontFamily,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = ayahLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (playbackState.audioUnavailable) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isQuran) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (playbackState.quranWithBengali) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                },
                                modifier = Modifier.testTag("mini_player_mode_chip"),
                            ) {
                                Text(
                                    text = if (playbackState.quranWithBengali) "বাংলা সহ" else "শুধু আরবি",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (playbackState.quranWithBengali) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }

                        if (!aiVoiceChipText.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier.testTag("mini_player_ai_voice_chip"),
                            ) {
                                Text(
                                    text = aiVoiceChipText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                // Gear icon -> "প্লেয়ার সেটিংস" modal bottom sheet
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_player_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "প্লেয়ার সেটিংস",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Thin progress bar (no time numbers)
            if (isBuffering && progress <= 0f) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (playbackState.audioUnavailable) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Playback controls row: Prev / Large Play-Pause / Next (or Retry + Close on error)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (playbackState.audioUnavailable) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("quran_mini_retry_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("পুনরায় চেষ্টা করুন")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("quran_mini_stop_button"),
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "বন্ধ করুন",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    IconButton(
                        onClick = onPrevious,
                        enabled = isQuran,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_prev_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipPrevious,
                            contentDescription = "পূর্ববর্তী আয়াত",
                            tint = if (isQuran) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Surface(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .semantics {
                                contentDescription = when {
                                    isBuffering -> "লোড হচ্ছে"
                                    isPlaying -> "বিরতি"
                                    else -> "চালান"
                                }
                            }
                            .testTag("quran_mini_play_pause_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                isBuffering -> CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                isPlaying -> Icon(
                                    imageVector = Icons.Outlined.Pause,
                                    contentDescription = "বিরতি",
                                    modifier = Modifier.size(26.dp),
                                )
                                else -> Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = "চালান",
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    IconButton(
                        onClick = onNext,
                        enabled = isQuran,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_player_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipNext,
                            contentDescription = "পরবর্তী আয়াত",
                            tint = if (isQuran) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}

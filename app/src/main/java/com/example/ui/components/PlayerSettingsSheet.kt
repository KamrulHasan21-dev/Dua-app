package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SleepTimerController
import com.example.data.local.prefs.BengaliTranslatorOption
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.VoiceSettings

/**
 * Shared modal bottom sheet ("প্লেয়ার সেটিংস") opened from the Mini Player's gear icon.
 * Uses the exact same DataStore VoiceSettings keys as Settings > "কুরআন শোনা"
 * so changes apply immediately across the app and active playback service.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsModalSheet(
    voiceSettings: VoiceSettings,
    sleepTimerOptionKey: String,
    sleepTimerRemainingMs: Long,
    sleepTimerSurahsRemaining: Int,
    onUpdateVoiceSettings: (VoiceSettings, reciterChanged: Boolean) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onDismiss: () -> Unit,
    currentBengaliLabelBn: String = "",
    onTestBengaliVoice: (() -> Unit)? = null,
    onOpenCloudVoiceSettings: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timerLabel = SleepTimerController.formatRemainingBn(
        remainingMs = sleepTimerRemainingMs,
        optionKey = sleepTimerOptionKey,
        surahsRemaining = sleepTimerSurahsRemaining,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("player_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "প্লেয়ার সেটিংস",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Bengali meaning toggle (single source of truth with Settings > "কুরআন শোনা")
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "বাংলা অর্থসহ শুনুন",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "আসল বাংলা অডিও থাকলে সেটি, না থাকলে এআই ভয়েস",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = voiceSettings.quranWithBengali,
                        onCheckedChange = { checked ->
                            onUpdateVoiceSettings(
                                voiceSettings.copy(quranWithBengali = checked),
                                false,
                            )
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "বাংলা অর্থসহ শুনুন" }
                            .testTag("sheet_switch_quran_with_bengali"),
                    )
                }
            }

            if (currentBengaliLabelBn.isNotBlank()) {
                Text(
                    text = "বর্তমান উৎস: $currentBengaliLabelBn",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("sheet_current_bengali_label"),
                )
            }

            // AI voice last-resort toggle (default OFF)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "এআই ভয়েস (শেষ উপায়)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "আসল কণ্ঠ না থাকলে তবেই ক্লাউড/ফোন ভয়েস ব্যবহার হবে",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = voiceSettings.quranAiVoiceEnabled,
                        onCheckedChange = { checked ->
                            onUpdateVoiceSettings(
                                voiceSettings.copy(quranAiVoiceEnabled = checked),
                                false,
                            )
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "এআই ভয়েস (শেষ উপায়)" }
                            .testTag("sheet_switch_quran_ai_voice"),
                    )
                }
            }

            // MP3Quran full-surah continuous Arabic-only mode
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "পুরো সূরা একটানা (শুধু আরবি)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "MP3Quran — শুধু আরবি তিলাওয়াত, বাংলা ধাপ ছাড়া",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = voiceSettings.mp3QuranFullSurahMode,
                        onCheckedChange = { checked ->
                            onUpdateVoiceSettings(
                                voiceSettings.copy(mp3QuranFullSurahMode = checked),
                                true,
                            )
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "পুরো সূরা একটানা (শুধু আরবি)" }
                            .testTag("sheet_switch_mp3quran_full_surah"),
                    )
                }
            }

            if (onTestBengaliVoice != null || onOpenCloudVoiceSettings != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onTestBengaliVoice != null) {
                        OutlinedButton(
                            onClick = onTestBengaliVoice,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sheet_test_bengali_voice_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("ভয়েস পরীক্ষা", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (onOpenCloudVoiceSettings != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenCloudVoiceSettings()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sheet_open_cloud_voice_settings_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("বাংলা অডিও সেটিংস", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Reciter picker (ক্বারী)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ক্বারী নির্বাচন",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReciterOption.AL_QURAN_CLOUD_RECITERS.forEach { reciter ->
                        val selected = voiceSettings.quranReciter == reciter.editionId
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    onUpdateVoiceSettings(
                                        voiceSettings.copy(
                                            quranReciter = reciter.editionId,
                                            reciterId = reciter.editionId,
                                        ),
                                        true,
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = reciter.labelBn,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sheet_reciter_chip_${reciter.editionId}"),
                        )
                    }
                }
            }

            // Bengali translator picker ("বাংলা অনুবাদক")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "বাংলা অনুবাদক",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BengaliTranslatorOption.DEFAULTS.forEach { translator ->
                        val selected = voiceSettings.bengaliTranslatorId == translator.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    onUpdateVoiceSettings(
                                        voiceSettings.copy(bengaliTranslatorId = translator.id),
                                        false,
                                    )
                                }
                            },
                            label = {
                                Text(
                                    text = translator.labelBn,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sheet_bn_translator_${translator.id}"),
                        )
                    }
                }
            }

            // Bengali voice speed (০.৮× / ১× / ১.২×)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "বাংলা কণ্ঠের গতি",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceSettings.BN_SPEED_OPTIONS.forEach { speed ->
                        val selected = VoiceSettings.sanitizeBengaliSpeed(voiceSettings.bengaliVoiceSpeed) == speed
                        val label = when (speed) {
                            0.8f -> "০.৮×"
                            1.2f -> "১.২×"
                            else -> "১×"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateVoiceSettings(
                                    voiceSettings.copy(bengaliVoiceSpeed = speed),
                                    false,
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sheet_bn_speed_${(speed * 10).toInt()}"),
                        )
                    }
                }
            }

            // Playback speed (০.৭৫× / ১× / ১.২৫×)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "তিলাওয়াতের গতি",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceSettings.SPEED_OPTIONS.forEach { speed ->
                        val selected = VoiceSettings.sanitizeSpeed(voiceSettings.playbackSpeed) == speed
                        val label = when (speed) {
                            0.75f -> "০.৭৫×"
                            1.25f -> "১.২৫×"
                            else -> "১×"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateVoiceSettings(
                                    voiceSettings.copy(playbackSpeed = speed),
                                    false,
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sheet_speed_${(speed * 100).toInt()}"),
                        )
                    }
                }
            }

            // Repeat count (১× / ৩× / ৭×)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "পুনরাবৃত্তি",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceSettings.REPEAT_OPTIONS.forEach { count ->
                        val selected = VoiceSettings.sanitizeRepeat(voiceSettings.repeatCount) == count
                        val label = when (count) {
                            3 -> "৩×"
                            7 -> "৭×"
                            else -> "১×"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateVoiceSettings(
                                    voiceSettings.copy(repeatCount = count),
                                    false,
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sheet_repeat_$count"),
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Sleep timer shortcut
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenSleepTimer()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("sheet_open_sleep_timer_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (timerLabel.isNotBlank()) "ঘুমের টাইমার ($timerLabel)" else "ঘুমের টাইমার",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

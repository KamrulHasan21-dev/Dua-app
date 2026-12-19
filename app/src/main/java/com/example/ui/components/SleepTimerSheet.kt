package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.SleepTimerController
import com.example.audio.SleepTimerOption
import com.example.data.local.db.QuranSurahEntity
import com.example.ui.theme.LocalAdaptiveColors

/**
 * Modal sheet allowing the user to pick a sleep timer option:
 * 15/30/45/60 minutes, "এই সূরা শেষে", "n সূরা পরে", or "বন্ধ".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerModalSheet(
    activeOptionKey: String,
    remainingMs: Long,
    surahsRemaining: Int,
    lastChosenKey: String,
    onSelectOption: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val adaptiveColors = LocalAdaptiveColors.current
    val initialSurahCount = remember(activeOptionKey, lastChosenKey) {
        val activeOpt = SleepTimerOption.fromKey(activeOptionKey)
        val lastOpt = SleepTimerOption.fromKey(lastChosenKey)
        when {
            activeOpt is SleepTimerOption.AfterNSurahs -> activeOpt.count
            lastOpt is SleepTimerOption.AfterNSurahs -> lastOpt.count
            else -> 2
        }
    }
    var customSurahCount by remember { mutableIntStateOf(initialSurahCount) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("sleep_timer_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ঘুমের টাইমার",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (activeOptionKey != "OFF") {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = SleepTimerController.formatRemainingBn(
                                remainingMs = remainingMs,
                                optionKey = activeOptionKey,
                                surahsRemaining = surahsRemaining,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "সময় শেষ হলে ২০ সেকেন্ড ধরে শব্দ ধীরে ধীরে কমে তেলাওয়াত থেমে যাবে। বিরতি দিলে টাইমারও থেমে থাকে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SleepTimerOption.DURATION_PRESETS.forEach { mins ->
                    val option = SleepTimerOption.DurationMinutes(mins)
                    FilterChip(
                        selected = activeOptionKey == option.key,
                        onClick = {
                            onSelectOption(option)
                            onDismiss()
                        },
                        label = { Text(option.labelBn()) },
                        modifier = Modifier.testTag("sleep_timer_option_$mins"),
                    )
                }

                FilterChip(
                    selected = activeOptionKey == SleepTimerOption.EndOfSurah.key,
                    onClick = {
                        onSelectOption(SleepTimerOption.EndOfSurah)
                        onDismiss()
                    },
                    label = { Text("এই সূরা শেষে") },
                    modifier = Modifier.testTag("sleep_timer_option_end_surah"),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, adaptiveColors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${QuranSurahEntity.toBengaliDigits(customSurahCount)} সূরা পরে",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { if (customSurahCount > 1) customSurahCount-- },
                        modifier = Modifier.testTag("sleep_timer_surah_minus"),
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = "কমান")
                    }
                    IconButton(
                        onClick = { if (customSurahCount < 15) customSurahCount++ },
                        modifier = Modifier.testTag("sleep_timer_surah_plus"),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "বাড়ান")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = {
                            onSelectOption(SleepTimerOption.AfterNSurahs(customSurahCount))
                            onDismiss()
                        },
                        modifier = Modifier.testTag("sleep_timer_option_after_n"),
                    ) {
                        Text("চালু")
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = adaptiveColors.border)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onSelectOption(SleepTimerOption.Off)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sleep_timer_option_off"),
                ) {
                    Text("বন্ধ")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("ঠিক আছে")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

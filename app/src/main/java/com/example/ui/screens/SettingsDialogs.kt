package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.RestoreConflictStrategy
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppBehaviorAndBedtimeSection(
    behavior: AppBehaviorConfig,
    isBedtimeActiveNow: Boolean,
    hasLearnedOrConfiguredSchedule: Boolean = false,
    recommendedHours: Pair<Int, Int> = 22 to 5,
    availableSleepingDuas: List<DuaEntity>,
    onToggleChangeOnAppOpen: (Boolean) -> Unit,
    onToggleRefreshOnUnlock: (Boolean) -> Unit = {},
    onToggleBedtimeProtection: (Boolean) -> Unit,
    onToggleBedtimeOverride: (Boolean) -> Unit,
    onUpdateBedtimeWindow: (Int, Int) -> Unit,
    onApplyRecommendedHours: () -> Unit,
    onClearCustomSchedule: () -> Unit = {},
    onSelectBedtimeDua: (String) -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("অ্যাপ ওপেন ও বেডটাইম মোড", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Change Dua When App Opens", style = MaterialTheme.typography.bodyLarge, fontFamily = InterFontFamily)
                    Text(
                        "অ্যাপ খুললে প্রাসঙ্গিক হলে নতুন দোয়া ও ব্যাকগ্রাউন্ড বেছে নেয়",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = behavior.changeDuaOnAppOpen,
                    onCheckedChange = onToggleChangeOnAppOpen,
                    modifier = Modifier.testTag("switch_change_dua_on_open"),
                )
            }

            HorizontalDivider(color = adaptiveColors.border, modifier = Modifier.padding(vertical = 6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("আনলকে উইজেট আপডেট (Unlock Refresh)", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "ফোন আনলক করলে অ্যাপ না খুলেই প্রাসঙ্গিক হলে উইজেট হালনাগাদ হয়",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = behavior.refreshOnDeviceUnlock,
                    onCheckedChange = onToggleRefreshOnUnlock,
                    modifier = Modifier.testTag("switch_refresh_on_unlock"),
                )
            }

            HorizontalDivider(color = adaptiveColors.border, modifier = Modifier.padding(vertical = 6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("বেডটাইম সুরক্ষা (Bedtime Protection)", style = MaterialTheme.typography.bodyLarge)
                    val subtitle = when {
                        isBedtimeActiveNow -> "সক্রিয় — সংরক্ষিত ঘুমের দোয়া রাখা হয়েছে (ঘুমন্ত অবস্থা অনুমান করে না)"
                        behavior.bedtimeHasCustomSchedule ->
                            "কাস্টম সময়: ${formatHour(behavior.bedtimeStartHour)} – ${formatHour(behavior.bedtimeEndHour)}"
                        hasLearnedOrConfiguredSchedule ->
                            "রুটিন/অভ্যাস থেকে শেখা সময়: ${formatHour(recommendedHours.first)} – ${formatHour(recommendedHours.second)}"
                        else -> "নির্দিষ্ট স্থায়ী সময়সীমা নেই — রুটিন/অভ্যাস থেকে শিখবে বা নিচে সময় দিন"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isBedtimeActiveNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = behavior.bedtimeProtectionEnabled,
                    onCheckedChange = onToggleBedtimeProtection,
                    modifier = Modifier.testTag("switch_bedtime_protection"),
                )
            }

            if (behavior.bedtimeProtectionEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HourStepperChip(
                        label = "শুরু: ${formatHour(behavior.bedtimeStartHour)}",
                        onDecrement = { onUpdateBedtimeWindow((behavior.bedtimeStartHour + 23) % 24, behavior.bedtimeEndHour) },
                        onIncrement = { onUpdateBedtimeWindow((behavior.bedtimeStartHour + 1) % 24, behavior.bedtimeEndHour) },
                        modifier = Modifier.weight(1f),
                    )
                    HourStepperChip(
                        label = "শেষ: ${formatHour(behavior.bedtimeEndHour)}",
                        onDecrement = { onUpdateBedtimeWindow(behavior.bedtimeStartHour, (behavior.bedtimeEndHour + 23) % 24) },
                        onIncrement = { onUpdateBedtimeWindow(behavior.bedtimeStartHour, (behavior.bedtimeEndHour + 1) % 24) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onApplyRecommendedHours,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("রুটিন অনুযায়ী সময় সেট")
                    }
                    if (behavior.bedtimeHasCustomSchedule) {
                        TextButton(
                            onClick = onClearCustomSchedule,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("অভ্যাস-ভিত্তিক মোড")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "সাময়িক ওভাররাইড (রাতেও দোয়া বদলান)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = behavior.bedtimeOverrideActive,
                        onCheckedChange = onToggleBedtimeOverride,
                        modifier = Modifier.testTag("switch_bedtime_override"),
                    )
                }

                if (availableSleepingDuas.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("সংরক্ষিত ঘুমের দোয়া", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        availableSleepingDuas.forEach { d ->
                            FilterChip(
                                selected = behavior.bedtimeDuaId == d.id,
                                onClick = { onSelectBedtimeDua(d.id) },
                                label = { Text(d.titleBn) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourStepperChip(
    label: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onDecrement) { Text("-", fontFamily = InterFontFamily) }
            Text(label, style = MaterialTheme.typography.labelMedium, fontFamily = InterFontFamily)
            TextButton(onClick = onIncrement) { Text("+", fontFamily = InterFontFamily) }
        }
    }
}

@Composable
fun BackupAndRestoreSection(
    isBusy: Boolean,
    hasStoredApiKey: Boolean,
    onOpenExportDialog: () -> Unit,
    onOpenRestoreDialog: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("সম্পূর্ণ ব্যাকআপ ও পুনরুদ্ধার", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "দোয়া ডাটাবেস, পছন্দের তালিকা, AI প্রোফাইল, ব্যাকগ্রাউন্ড ও উইজেট কনফিগারেশন AES-256-GCM এনক্রিপ্ট করে (.adbak) সংরক্ষণ করুন। ডিফল্টভাবে API Key বাদ থাকে এবং স্বয়ংক্রিয়ভাবে কোনো ক্লাউডে আপলোড হয় না।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasStoredApiKey) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "নিরাপত্তার জন্য API Key শুধুমাত্র আপনি আলাদাভাবে অনুমতি দিলে ব্যাকআপে যুক্ত হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenExportDialog,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("backup_export_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ব্যাকআপ তৈরি")
                }
                OutlinedButton(
                    onClick = onOpenRestoreDialog,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("backup_restore_button"),
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("পুনরুদ্ধার")
                }
            }
        }
    }
}

@Composable
fun BackupExportPassphraseDialog(
    hasStoredApiKey: Boolean,
    onDismiss: () -> Unit,
    onProceedCreateFile: (passphrase: String, includeApiKey: Boolean) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var includeApiKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("এনক্রিপ্টেড ব্যাকআপ তৈরি করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "কমপক্ষে ৬ অক্ষরের একটি শক্তিশালী পাসফ্রেজ দিন। এটি ছাড়া ব্যাকআপ পুনরুদ্ধার করা যাবে না।",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("ব্যাকআপ পাসফ্রেজ (কমপক্ষে ৬ অক্ষর)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("backup_export_passphrase_input"),
                )
                if (hasStoredApiKey) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable { includeApiKey = !includeApiKey },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = includeApiKey,
                            onCheckedChange = { includeApiKey = it },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "সংরক্ষিত AI API Key ব্যাকআপে যুক্ত করুন (ঐচ্ছিক)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onProceedCreateFile(passphrase, includeApiKey)
                    onDismiss()
                },
                enabled = passphrase.length >= 6,
            ) {
                Text("ফাইল সংরক্ষণ করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}

@Composable
fun BackupRestorePassphraseDialog(
    onDismiss: () -> Unit,
    onPickFileWithPassphrase: (passphrase: String) -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ব্যাকআপ ফাইল যাচাই করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "ব্যাকআপ ফাইল বাছাই করার আগে আপনার এনক্রিপশন পাসফ্রেজ লিখুন।",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("ব্যাকআপ পাসফ্রেজ") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("backup_restore_passphrase_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onPickFileWithPassphrase(passphrase)
                    onDismiss()
                },
                enabled = passphrase.isNotBlank(),
            ) {
                Text("ফাইল নির্বাচন করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}

@Composable
fun RestoreConfirmationDialog(
    validation: BackupValidationResult.Valid,
    onDismiss: () -> Unit,
    onConfirmRestore: (RestoreConflictStrategy) -> Unit,
) {
    var strategy by remember { mutableStateOf(RestoreConflictStrategy.MERGE) }
    val dateStr = remember(validation.manifest.createdAtEpochMs) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            .format(Date(validation.manifest.createdAtEpochMs))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ব্যাকআপ যাচাই সফল — পুনরুদ্ধার নিশ্চিত করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("তারিখ: $dateStr (v${validation.manifest.formatVersion})", style = MaterialTheme.typography.bodySmall, fontFamily = InterFontFamily)
                Text("দোয়া: ${validation.manifest.duaCount}টি (নতুন ${validation.newDuasCount}, বিদ্যমান ${validation.matchingExistingDuas})", style = MaterialTheme.typography.bodySmall)
                Text("ব্যাকগ্রাউন্ড: ${validation.manifest.backgroundCount}টি • ফিডব্যাক: ${validation.manifest.feedbackCount}টি", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = if (validation.manifest.includesApiKey) "API Key: অন্তর্ভুক্ত আছে" else "API Key: সুরক্ষার কারণে বাদ দেওয়া আছে",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                RestoreConflictStrategy.entries.forEach { opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { strategy = opt }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = strategy == opt, onClick = { strategy = opt })
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(opt.labelBn, style = MaterialTheme.typography.titleSmall)
                            Text(opt.descriptionBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRestore(strategy) },
                modifier = Modifier.testTag("confirm_restore_button"),
            ) {
                Text("পুনরুদ্ধার সম্পন্ন করুন")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}

private fun formatHour(hour: Int): String = String.format(Locale.US, "%02d:00", hour.coerceIn(0, 23))

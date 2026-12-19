package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupAndRestoreSection(
    isBusy: Boolean,
    hasStoredApiKey: Boolean,
    onOpenExportDialog: () -> Unit,
    onOpenRestoreDialog: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val exportInteraction = remember { MutableInteractionSource() }
    val restoreInteraction = remember { MutableInteractionSource() }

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
                    interactionSource = exportInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(animationsEnabled, exportInteraction)
                        .testTag("backup_export_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ব্যাকআপ তৈরি")
                }
                OutlinedButton(
                    onClick = onOpenRestoreDialog,
                    enabled = !isBusy,
                    interactionSource = restoreInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressScale(animationsEnabled, restoreInteraction)
                        .testTag("backup_restore_button"),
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

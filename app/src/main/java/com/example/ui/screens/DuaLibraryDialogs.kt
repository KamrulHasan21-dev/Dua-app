package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.db.DuaSyncSourceEntity

@Composable
fun AddUserDuaDialog(
    onDismiss: () -> Unit,
    onSubmit: (
        titleBn: String,
        arabicText: String,
        pronunciation: String,
        meaningBn: String,
        english: String,
        sourceNote: String,
        category: String,
    ) -> Unit,
) {
    var titleBn by remember { mutableStateOf("") }
    var arabicText by remember { mutableStateOf("") }
    var pronunciation by remember { mutableStateOf("") }
    var meaningBn by remember { mutableStateOf("") }
    var english by remember { mutableStateOf("") }
    var sourceNote by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Personal Notes") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ব্যক্তিগত দোয়া যুক্ত করুন") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "নোট: ব্যবহারকারীর নিজস্ব যুক্ত করা দোয়া 'অযাচাইকৃত' হিসেবে চিহ্নিত থাকবে এবং AI বা যাচাইকৃত উইজেট পুলে যুক্ত হবে না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = titleBn,
                    onValueChange = { titleBn = it },
                    label = { Text("শিরোনাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("user_dua_title_input"),
                )
                OutlinedTextField(
                    value = arabicText,
                    onValueChange = { arabicText = it },
                    label = { Text("আরবি পাঠ্য *") },
                    modifier = Modifier.fillMaxWidth().testTag("user_dua_arabic_input"),
                )
                OutlinedTextField(
                    value = pronunciation,
                    onValueChange = { pronunciation = it },
                    label = { Text("বাংলা উচ্চারণ") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = meaningBn,
                    onValueChange = { meaningBn = it },
                    label = { Text("বাংলা অর্থ *") },
                    modifier = Modifier.fillMaxWidth().testTag("user_dua_meaning_input"),
                )
                OutlinedTextField(
                    value = english,
                    onValueChange = { english = it },
                    label = { Text("English Translation (ঐচ্ছিক)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = sourceNote,
                    onValueChange = { sourceNote = it },
                    label = { Text("সূত্র / ব্যক্তিগত নোট") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("ক্যাটাগরি") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(titleBn, arabicText, pronunciation, meaningBn, english, sourceNote, category)
                    onDismiss()
                },
                enabled = arabicText.isNotBlank() && meaningBn.isNotBlank(),
                modifier = Modifier.testTag("user_dua_submit_button"),
            ) {
                Text("সংরক্ষণ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@Composable
fun OnlineDuaSyncDialog(
    existingSources: List<DuaSyncSourceEntity>,
    ummahSyncSummary: String? = null,
    isSyncing: Boolean = false,
    onDismiss: () -> Unit,
    onSyncUmmahApi: () -> Unit = {},
    onSync: (url: String, name: String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("UmmahAPI ও অনলাইন দোয়া সিঙ্ক") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "প্রাথমিক উৎস: UmmahAPI (ummahapi.com) — কোনো API Key ছাড়াই সরকারিভাবে নথিভুক্ত সংগ্রহ (বর্তমানে প্রায় ১২৭টি দোয়া) সিঙ্ক ও অফলাইনে ক্যাশ করুন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!ummahSyncSummary.isNullOrBlank()) {
                    Text(
                        text = "সর্বশেষ অবস্থা: $ummahSyncSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Button(
                    onClick = {
                        onSyncUmmahApi()
                        onDismiss()
                    },
                    enabled = !isSyncing,
                    modifier = Modifier.fillMaxWidth().testTag("sync_ummah_api_button"),
                ) {
                    Text("UmmahAPI সম্পূর্ণ সিঙ্ক করুন")
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "বিকল্প HTTPS JSON প্যাক (isVerified=true ও রেফারেন্সসহ):",
                    style = MaterialTheme.typography.labelMedium,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("HTTPS JSON সোর্স URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sync_source_url_input"),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("সোর্সের নাম (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (existingSources.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("পূর্ববর্তী সিঙ্ক:", style = MaterialTheme.typography.labelMedium)
                    existingSources.take(3).forEach { src ->
                        Text(
                            text = "• ${src.name}: ${src.lastStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSync(url, name)
                    onDismiss()
                },
                enabled = url.trim().startsWith("https://"),
                modifier = Modifier.testTag("sync_source_submit_button"),
            ) {
                Text("কাস্টম সিঙ্ক")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

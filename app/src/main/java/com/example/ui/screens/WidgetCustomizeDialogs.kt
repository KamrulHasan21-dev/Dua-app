package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DynamicBgType
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.WidgetNavy
import java.io.File

@Composable
fun DynamicBackgroundCatalogSection(
    backgrounds: List<BackgroundItemEntity>,
    activeBackgroundId: String,
    isImportingOnline: Boolean,
    onSelectBackground: (BackgroundItemEntity, Boolean) -> Unit,
    onToggleFavorite: (BackgroundItemEntity) -> Unit,
    onPickRandom: () -> Unit,
    onOpenOnlineImport: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "ডায়নামিক ব্যাকগ্রাউন্ড গ্যালারি (${backgrounds.size})",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "সীমাহীন বিল্ট-ইন, ক্যাটাগরি, ইউজার ও অনলাইন ক্যাশড ব্যাকগ্রাউন্ড। লক করলে স্বয়ংক্রিয় পরিবর্তন বন্ধ থাকবে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                backgrounds.forEach { bg ->
                    val isSelected = bg.id == activeBackgroundId
                    Surface(
                        modifier = Modifier
                            .width(156.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectBackground(bg, bg.isLockedManual) }
                            .testTag("bg_catalog_item_${bg.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            width = if (isSelected || bg.isLockedManual) 2.dp else 1.dp,
                            color = if (isSelected || bg.isLockedManual) MaterialTheme.colorScheme.primary else adaptiveColors.border,
                        ),
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp),
                            ) {
                                CatalogBackgroundThumbnail(bg = bg)
                            }
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Text(
                                    text = bg.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = bg.licenseInfo.ifBlank { bg.attribution },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IconButton(onClick = { onToggleFavorite(bg) }) {
                                        Icon(
                                            imageVector = if (bg.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = "পছন্দের ব্যাকগ্রাউন্ড",
                                            tint = if (bg.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(onClick = { onSelectBackground(bg, !bg.isLockedManual) }) {
                                        Icon(
                                            imageVector = if (bg.isLockedManual) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                            contentDescription = if (bg.isLockedManual) "আনলক করুন" else "লক করুন",
                                            tint = if (bg.isLockedManual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onPickRandom,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bg_random_pick_button"),
                ) {
                    Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("র‍্যান্ডম বাছাই")
                }
                Button(
                    onClick = onOpenOnlineImport,
                    enabled = !isImportingOnline,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bg_online_import_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = adaptiveColors.primaryLight,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("অনলাইন ইমপোর্ট")
                }
            }
        }
    }
}

@Composable
private fun CatalogBackgroundThumbnail(bg: BackgroundItemEntity) {
    when (bg.type) {
        DynamicBgType.GRADIENT -> {
            val start = Color((bg.gradientStartHex ?: 0xFF123B59L).toInt())
            val end = Color((bg.gradientEndHex ?: 0xFF55536EL).toInt())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(start, end))),
            )
        }
        DynamicBgType.SOLID -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color((bg.solidColorHex ?: WidgetNavy.value.toLong()).toInt())),
            )
        }
        DynamicBgType.ONLINE_IMPORTED, DynamicBgType.USER_PHOTO -> {
            val file = bg.localCachePath?.let { File(it) }
            if (file != null && file.exists()) {
                AsyncImage(
                    model = file,
                    contentDescription = bg.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_widget_twilight),
                    contentDescription = bg.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        else -> {
            val resId = if (bg.drawableName == "img_hero_mosque_dawn") {
                R.drawable.img_hero_mosque_dawn
            } else {
                R.drawable.img_widget_twilight
            }
            Image(
                painter = painterResource(id = resId),
                contentDescription = bg.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun OnlineBackgroundImportDialog(
    onDismiss: () -> Unit,
    onImport: (url: String, title: String, tags: String, attribution: String, license: String, isManifest: Boolean) -> Unit,
) {
    var isManifest by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("night,calm,scenic") }
    var attribution by remember { mutableStateOf("") }
    var license by remember { mutableStateOf("CC0 / Unsplash License") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("অনলাইন ব্যাকগ্রাউন্ড যুক্ত করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isManifest,
                        onClick = { isManifest = false },
                        label = { Text("একক ইমেজ URL") },
                    )
                    FilterChip(
                        selected = isManifest,
                        onClick = { isManifest = true },
                        label = { Text("JSON ম্যানিফেস্ট") },
                    )
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (isManifest) "HTTPS JSON ম্যানিফেস্ট URL" else "HTTPS ইমেজ URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("online_bg_url_input"),
                )
                if (!isManifest) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("শিরোনাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        label = { Text("ক্যাটাগরি ট্যাগ (যেমন morning,sleep)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = attribution,
                        onValueChange = { attribution = it },
                        label = { Text("সোর্স / ফটোগ্রাফার (Attribution)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = license,
                        onValueChange = { license = it },
                        label = { Text("লাইসেন্স তথ্য (যেমন CC0, CC-BY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onImport(url, title, tags, attribution, license, isManifest)
                    onDismiss()
                },
            ) {
                Text("ডাউনলোড ও ক্যাশ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        },
    )
}

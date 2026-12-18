package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.DuaEntity
import com.example.data.remote.TranslationTargetLanguage
import com.example.ui.components.DuaDetailBottomSheet
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun DuaLibraryScreen(
    state: LibraryUiState,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onToggleFavoritesOnly: (Boolean) -> Unit,
    onToggleVerifiedOnly: (Boolean) -> Unit,
    onLoadNextPage: () -> Unit,
    onOpenDetail: (DuaEntity) -> Unit,
    onCloseDetail: () -> Unit,
    onToggleFavorite: (DuaEntity) -> Unit,
    onPinToWidget: (DuaEntity) -> Unit,
    onTranslateWithAi: (DuaEntity, TranslationTargetLanguage) -> Unit = { _, _ -> },
    onAddUserDua: (String, String, String, String, String, String, String) -> Unit,
    onSyncOnlineSource: (String, String) -> Unit,
    onSyncUmmahApi: () -> Unit = {},
    onSearchUmmahApi: (String) -> Unit = {},
    onFetchRandomUmmahDua: () -> Unit = {},
    onImportJsonUri: (android.net.Uri) -> Unit,
    onRestoreVerifiedSeed: () -> Unit,
    onClearStatus: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddUserDialog by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }

    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportJsonUri(uri)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearStatus()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("library_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "পিছনে যান",
                        )
                    }
                    Text(
                        text = "দোয়া লাইব্রেরি (${state.allDuas.size})",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { showAddUserDialog = true },
                        modifier = Modifier.testTag("library_add_user_dua_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "ব্যক্তিগত দোয়া যোগ করুন",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { showSyncDialog = true },
                        enabled = !state.isSyncingOnline,
                        modifier = Modifier.testTag("library_online_sync_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = "অনলাইন সোর্স সিঙ্ক",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { jsonPickerLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier.testTag("library_import_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FileUpload,
                            contentDescription = "যাচাইকৃত JSON ইম্পোর্ট",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("দোয়া, অর্থ বা হাদিস সূত্র খুঁজুন...") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "মুছুন")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = adaptiveColors.border,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("library_search_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = false,
                        onClick = onSyncUmmahApi,
                        enabled = !state.isSyncingOnline,
                        leadingIcon = {
                            Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(if (state.isSyncingOnline) "সিঙ্ক হচ্ছে..." else "UmmahAPI সিঙ্ক") },
                        modifier = Modifier.testTag("filter_ummah_sync_chip"),
                    )
                    if (state.searchQuery.isNotBlank()) {
                        FilterChip(
                            selected = false,
                            onClick = { onSearchUmmahApi(state.searchQuery) },
                            enabled = !state.isSyncingOnline,
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("UmmahAPI-তে খুঁজুন") },
                            modifier = Modifier.testTag("filter_ummah_remote_search_chip"),
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = onFetchRandomUmmahDua,
                        enabled = !state.isSyncingOnline,
                        label = { Text("র‍্যান্ডম (API)") },
                        modifier = Modifier.testTag("filter_ummah_random_chip"),
                    )
                    FilterChip(
                        selected = state.verifiedOnlyFilter,
                        onClick = { onToggleVerifiedOnly(!state.verifiedOnlyFilter) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("শুধু যাচাইকৃত") },
                        modifier = Modifier.testTag("filter_verified_chip"),
                    )
                    FilterChip(
                        selected = state.favoritesOnly,
                        onClick = { onToggleFavoritesOnly(!state.favoritesOnly) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (state.favoritesOnly) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("পছন্দের") },
                        modifier = Modifier.testTag("filter_favorites_chip"),
                    )
                    FilterChip(
                        selected = state.selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("সব") },
                    )
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = state.selectedCategory == category,
                            onClick = {
                                onSelectCategory(if (state.selectedCategory == category) null else category)
                            },
                            label = { Text(category, fontFamily = InterFontFamily) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (state.filteredDuas.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (state.allDuas.isEmpty()) {
                                    "কোনো দোয়া লোড করা নেই"
                                } else {
                                    "অনুসন্ধানের সাথে মেলে এমন কোনো দোয়া পাওয়া যায়নি"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "যাচাইকৃত JSON, অনলাইন HTTPS সোর্স বা ব্যক্তিগত নোট থেকে সংগ্রহ বাড়াতে পারবেন।",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (state.allDuas.isEmpty()) {
                                    Button(
                                        onClick = onRestoreVerifiedSeed,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    ) {
                                        Text("যাচাইকৃত মূল দোয়া আনুন")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { jsonPickerLauncher.launch(arrayOf("application/json", "text/plain")) },
                                ) {
                                    Text("JSON ইম্পোর্ট")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                    ) {
                        items(state.filteredDuas, key = { it.id }) { dua ->
                            DuaLibraryCard(
                                dua = dua,
                                isPinned = state.manualPinnedDuaId == dua.id,
                                onClick = { onOpenDetail(dua) },
                                onToggleFavorite = { onToggleFavorite(dua) },
                            )
                        }
                        if (state.hasMorePages) {
                            item {
                                OutlinedButton(
                                    onClick = onLoadNextPage,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("library_load_more_button"),
                                ) {
                                    Text("আরও দোয়া লোড করুন")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddUserDialog) {
        AddUserDuaDialog(
            onDismiss = { showAddUserDialog = false },
            onSubmit = onAddUserDua,
        )
    }

    if (showSyncDialog) {
        OnlineDuaSyncDialog(
            existingSources = state.syncSources,
            ummahSyncSummary = state.ummahSyncSummary,
            isSyncing = state.isSyncingOnline,
            onDismiss = { showSyncDialog = false },
            onSyncUmmahApi = onSyncUmmahApi,
            onSync = onSyncOnlineSource,
        )
    }

    state.selectedDuaForDetail?.let { detailDua ->
        DuaDetailBottomSheet(
            dua = detailDua,
            isPinnedToWidget = state.manualPinnedDuaId == detailDua.id,
            isTranslating = state.isTranslating,
            onDismiss = onCloseDetail,
            onToggleFavorite = { onToggleFavorite(detailDua) },
            onPinToWidget = {
                onPinToWidget(detailDua)
                onCloseDetail()
            },
            onTranslateWithAi = { lang -> onTranslateWithAi(detailDua, lang) },
        )
    }
}

@Composable
private fun DuaLibraryCard(
    dua: DuaEntity,
    isPinned: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val verified = dua.isEffectivelyVerified
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("library_item_${dua.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                        imageVector = if (verified) Icons.Outlined.Verified else Icons.Outlined.WarningAmber,
                        contentDescription = if (verified) "যাচাইকৃত" else "অযাচাইকৃত",
                        tint = if (verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = dua.titleBn,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isPinned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.PushPin,
                            contentDescription = "উইজেটে পিন করা",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (dua.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "পছন্দ",
                        tint = if (dua.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = dua.arabicText,
                    fontFamily = NotoNaskhArabicFontFamily,
                    fontSize = 20.sp,
                    lineHeight = 32.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            val (meaningText, meaningIsAi) = dua.primaryMeaningWithAiFlag(preferEnglishIfNoBengali = true)
            Text(
                text = meaningText.ifBlank { "অনুবাদ উপলব্ধ নেই" },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (dua.effectiveBengaliMeaning().first.isNotBlank()) MaterialTheme.typography.bodyMedium.fontFamily else InterFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val translationLabel = when {
                !verified -> "অযাচাইকৃত"
                dua.hasApprovedBengaliTranslation -> "অনুমোদিত বাংলা"
                meaningIsAi -> "✦ AI অনুবাদ (যাচাইকৃত নয়)"
                dua.englishTranslation.isNotBlank() -> "শুধু ইংরেজি"
                else -> "অনুবাদ নেই"
            }
            Text(
                text = "${dua.sourceReference} • ${dua.category} • $translationLabel",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = InterFontFamily,
                color = if (verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.components.DuaAudioMiniButton
import com.example.ui.components.DuaAudioTypeChip
import com.example.ui.components.DuaDetailBottomSheet
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.viewmodel.LibraryUiState

@Composable
fun DuaLibraryScreen(
    state: LibraryUiState,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onToggleFavoritesOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit = {},
    onLoadNextPage: () -> Unit,
    onOpenDetail: (DuaEntity) -> Unit,
    onCloseDetail: () -> Unit,
    onToggleFavorite: (DuaEntity) -> Unit,
    onPinToWidget: (DuaEntity) -> Unit,
    onTranslateWithAi: (DuaEntity, TranslationTargetLanguage) -> Unit = { _, _ -> },
    onTriggerAiSearch: (String) -> Unit = {},
    onClearAiSearch: () -> Unit = {},
    onRestoreVerifiedSeed: () -> Unit,
    onClearStatus: () -> Unit,
    playbackState: com.example.audio.DuaPlaybackState = com.example.audio.DuaPlaybackState(),
    voiceSettings: com.example.data.local.prefs.VoiceSettings = com.example.data.local.prefs.VoiceSettings(),
    onToggleAudio: (DuaEntity) -> Unit = {},
    onStopAudio: () -> Unit = {},
    onSelectAudioSpeed: (Float) -> Unit = {},
    onSelectAudioRepeat: (Int) -> Unit = {},
    onDismissAiVoiceNote: () -> Unit = {},
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val animationsEnabled = rememberAnimationsEnabled()
    // Keep IME composition strictly owned by this local state — never overwrite from debounced state.searchQuery
    var text by rememberSaveable { mutableStateOf("") }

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
                        text = if (state.favoritesOnly) "পছন্দের দোয়া" else "দোয়া লাইব্রেরি",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { onToggleFavoritesOnly(!state.favoritesOnly) },
                        modifier = Modifier.testTag("library_favorites_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (state.favoritesOnly) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (state.favoritesOnly) "সব দোয়া দেখুন" else "শুধু পছন্দের দোয়া দেখুন",
                            tint = if (state.favoritesOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                // Single clean Search Bar (local state prevents Bengali/Indic IME composition reset)
                OutlinedTextField(
                    value = text,
                    onValueChange = { nextText ->
                        text = nextText
                        onSearchQueryChange(nextText)
                    },
                    placeholder = { Text("দোয়া বা অর্থ খুঁজুন...") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (text.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    text = ""
                                    onSearchQueryChange("")
                                },
                                modifier = Modifier.testTag("library_search_clear_button"),
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "মুছুন")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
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

                Spacer(modifier = Modifier.height(8.dp))

                // AI Search chip right below search bar
                if (text.isNotBlank() || state.aiSearchResults.isNotEmpty() || state.isAiSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.aiSearchResults.isNotEmpty(),
                            onClick = { onTriggerAiSearch(text) },
                            enabled = !state.isAiSearching && text.isNotBlank(),
                            leadingIcon = {
                                if (state.isAiSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            },
                            label = { Text(if (state.isAiSearching) "AI খুঁজছে..." else "AI দিয়ে খুঁজুন") },
                            modifier = Modifier.testTag("library_ai_search_chip"),
                        )
                        if (state.aiSearchResults.isNotEmpty() || state.aiSearchError != null) {
                            FilterChip(
                                selected = false,
                                onClick = onClearAiSearch,
                                label = { Text("মুছুন") },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // Simple category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.selectedCategory == null && !state.favoritesOnly,
                        onClick = {
                            onSelectCategory(null)
                            if (state.favoritesOnly) onToggleFavoritesOnly(false)
                        },
                        label = { Text("সব") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = adaptiveColors.primaryLight,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("filter_all_chip"),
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
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = adaptiveColors.primaryLight,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("filter_favorites_chip"),
                    )
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = state.selectedCategory == category,
                            onClick = {
                                onSelectCategory(if (state.selectedCategory == category) null else category)
                            },
                            label = { Text(category, fontFamily = InterFontFamily) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = adaptiveColors.primaryLight,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (state.filteredDuas.isEmpty() && state.aiSearchResults.isEmpty() && !state.isAiSearching) {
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
                                text = when {
                                    state.allDuas.isEmpty() -> "কোনো দোয়া লোড করা নেই"
                                    state.favoritesOnly -> "এখনো কোনো দোয়া পছন্দের তালিকায় যুক্ত করা হয়নি"
                                    else -> "আপনার অনুসন্ধানের সাথে মেলে এমন কোনো দোয়া পাওয়া যায়নি"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            state.aiSearchError?.let { err ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            if (state.allDuas.isEmpty()) {
                                val restoreInteraction = remember { MutableInteractionSource() }
                                Button(
                                    onClick = onRestoreVerifiedSeed,
                                    interactionSource = restoreInteraction,
                                    modifier = Modifier.pressScale(animationsEnabled, restoreInteraction),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                ) {
                                    Text("মূল দোয়া লোড করুন")
                                }
                            } else {
                                if (text.isNotBlank() && !state.favoritesOnly) {
                                    Button(
                                        onClick = { onTriggerAiSearch(text) },
                                        modifier = Modifier.testTag("empty_state_ai_search_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("AI দিয়ে খুঁজুন")
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                val clearInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = {
                                        text = ""
                                        onClearFilters()
                                        onClearAiSearch()
                                    },
                                    interactionSource = clearInteraction,
                                    modifier = Modifier.pressScale(animationsEnabled, clearInteraction),
                                ) {
                                    Text("সব দোয়া দেখুন")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp, top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                    ) {
                        if (state.aiSearchError != null) {
                            item(key = "ai_search_error") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = state.aiSearchError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        }
                        if (state.aiSearchResults.isNotEmpty()) {
                            item(key = "ai_search_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = if (state.aiSearchFromCache) "AI সুপারিশ (ক্যাশ)" else "AI সুপারিশ",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            items(state.aiSearchResults, key = { "ai_${it.dua.id}" }) { item ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    DuaLibraryCard(
                                        dua = item.dua,
                                        isPinned = state.manualPinnedDuaId == item.dua.id,
                                        animationsEnabled = animationsEnabled,
                                        playbackState = playbackState,
                                        useAiVoiceFallback = voiceSettings.useAiVoiceFallback,
                                        onClick = { onOpenDetail(item.dua) },
                                        onToggleFavorite = { onToggleFavorite(item.dua) },
                                        onToggleAudio = { onToggleAudio(item.dua) },
                                    )
                                    Text(
                                        text = "✦ ${item.reason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                }
                            }
                        }
                        items(state.filteredDuas, key = { it.id }) { dua ->
                            DuaLibraryCard(
                                dua = dua,
                                isPinned = state.manualPinnedDuaId == dua.id,
                                animationsEnabled = animationsEnabled,
                                playbackState = playbackState,
                                useAiVoiceFallback = voiceSettings.useAiVoiceFallback,
                                onClick = { onOpenDetail(dua) },
                                onToggleFavorite = { onToggleFavorite(dua) },
                                onToggleAudio = { onToggleAudio(dua) },
                                modifier = if (animationsEnabled) Modifier.animateItem() else Modifier,
                            )
                        }
                        if (state.hasMorePages) {
                            item(key = "load_more_footer") {
                                val loadMoreInteraction = remember { MutableInteractionSource() }
                                OutlinedButton(
                                    onClick = onLoadNextPage,
                                    interactionSource = loadMoreInteraction,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .pressScale(animationsEnabled, loadMoreInteraction)
                                        .testTag("library_load_more_button"),
                                ) {
                                    Text("আরও দোয়া দেখুন")
                                }
                            }
                        }
                    }
                }
            }
        }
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
            playbackState = playbackState,
            voiceSettings = voiceSettings,
            onTogglePlayPause = { onToggleAudio(detailDua) },
            onStopAudio = onStopAudio,
            onSelectSpeed = onSelectAudioSpeed,
            onSelectRepeat = onSelectAudioRepeat,
            onDismissAiVoiceNote = onDismissAiVoiceNote,
        )
    }
}

@Composable
private fun DuaLibraryCard(
    dua: DuaEntity,
    isPinned: Boolean,
    animationsEnabled: Boolean,
    playbackState: com.example.audio.DuaPlaybackState,
    useAiVoiceFallback: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val adaptiveColors = LocalAdaptiveColors.current
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .pressScale(animationsEnabled, interactionSource)
            .testTag("library_item_${dua.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adaptiveColors.border),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = dua.titleBn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isPinned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.PushPin,
                            contentDescription = "উইজেটে পিন করা",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    DuaAudioTypeChip(
                        audioType = dua.effectiveAudioType(useAiVoiceFallback),
                    )
                    DuaAudioMiniButton(
                        duaId = dua.id,
                        playbackState = playbackState,
                        onTogglePlayPause = onToggleAudio,
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("library_favorite_button_${dua.id}"),
                    ) {
                        Icon(
                            imageVector = if (dua.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (dua.isFavorite) "পছন্দের তালিকা থেকে সরান" else "পছন্দের তালিকায় যুক্ত করুন",
                            tint = if (dua.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = dua.arabicText,
                    fontFamily = NotoNaskhArabicFontFamily,
                    fontSize = 21.sp,
                    lineHeight = 34.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val (meaningText, meaningIsAi) = dua.primaryMeaningWithAiFlag(preferEnglishIfNoBengali = true)
            if (meaningText.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = meaningText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = if (dua.effectiveBengaliMeaning().first.isNotBlank()) MaterialTheme.typography.bodyMedium.fontFamily else InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = adaptiveColors.primaryLight,
                ) {
                    Text(
                        text = dua.category,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = InterFontFamily,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!dua.isEffectivelyVerified) {
                        Text(
                            text = "অযাচাইকৃত",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (meaningIsAi) {
                        Text(
                            text = "✦ AI অনুবাদ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    Text(
                        text = dua.sourceReference,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = InterFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val attributionText = dua.effectiveSourceAttribution
            if (attributionText.isNotBlank() && attributionText != dua.sourceReference) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "উৎস: $attributionText",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

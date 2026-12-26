package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.audio.DuaPlaybackState
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.VoiceSettings
import com.example.data.remote.TranslationTargetLanguage
import com.example.ui.components.AppTopBar
import com.example.ui.components.ChipItem
import com.example.ui.components.DuaDetailBottomSheet
import com.example.ui.components.DuaRow
import com.example.ui.components.ReferenceFilterChipRow
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NAV_TRANSITION_DURATION_MS
import com.example.ui.viewmodel.LibraryUiState

/**
 * Screen 4 — Dua Library matching the attached reference design:
 * top bar (back, "দোয়া লাইব্রেরি", search toggle), horizontally scrolling green pill category chips,
 * and clean DuaRow list with colored outline category icons, title, subtitle, round light-green play button,
 * and hairline dividers.
 */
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
    playbackState: DuaPlaybackState = DuaPlaybackState(),
    voiceSettings: VoiceSettings = VoiceSettings(),
    onToggleAudio: (DuaEntity) -> Unit = {},
    onStopAudio: () -> Unit = {},
    onSelectAudioSpeed: (Float) -> Unit = {},
    onSelectAudioRepeat: (Int) -> Unit = {},
    onDismissAiVoiceNote: () -> Unit = {},
) {
    val extra = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    // IME-safe local query ownership so Bengali conjunct typing never resets
    var text by rememberSaveable { mutableStateOf(state.searchQuery) }
    var searchExpanded by rememberSaveable { mutableStateOf(state.searchQuery.isNotBlank()) }

    val chipItems = remember(state.categories) {
        buildList {
            add(ChipItem(id = "__all__", label = "সব", testTag = "filter_all_chip"))
            add(ChipItem(id = "__favorites__", label = "পছন্দের", testTag = "filter_favorites_chip"))
            state.categories.forEach { cat ->
                add(ChipItem(id = cat, label = cat))
            }
        }
    }
    val selectedChipId = when {
        state.favoritesOnly -> "__favorites__"
        state.selectedCategory != null -> state.selectedCategory
        else -> "__all__"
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                title = if (state.favoritesOnly) "পছন্দের দোয়া" else "দোয়া লাইব্রেরি",
                onBack = onBack,
                backTestTag = "library_back_button",
                actions = {
                    IconButton(
                        onClick = {
                            if (searchExpanded && text.isNotEmpty()) {
                                text = ""
                                onSearchQueryChange("")
                                onClearAiSearch()
                            }
                            searchExpanded = !searchExpanded
                        },
                        modifier = Modifier.testTag("library_search_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = if (searchExpanded) "অনুসন্ধান বন্ধ করুন" else "দোয়া খুঁজুন",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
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
                // Collapsible IME-safe Search Bar toggled by top-bar search icon
                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = expandVertically(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)) +
                        fadeIn(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)),
                    exit = shrinkVertically(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)) +
                        fadeOut(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { nextText ->
                                text = nextText
                                onSearchQueryChange(nextText)
                            },
                            placeholder = { Text("দোয়া বা অর্থ খুঁজুন...") },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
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
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = extra.surfaceSubtle,
                                unfocusedContainerColor = extra.surfaceSubtle,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = extra.divider,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_search_input"),
                        )

                        if (text.isNotBlank() || state.aiSearchResults.isNotEmpty() || state.isAiSearching) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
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
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Horizontally scrolling green pill category chips
                ReferenceFilterChipRow(
                    items = chipItems,
                    selectedId = selectedChipId,
                    onSelect = { item ->
                        when (item.id) {
                            "__all__" -> {
                                onSelectCategory(null)
                                if (state.favoritesOnly) onToggleFavoritesOnly(false)
                            }
                            "__favorites__" -> {
                                onSelectCategory(null)
                                onToggleFavoritesOnly(!state.favoritesOnly)
                            }
                            else -> {
                                if (state.favoritesOnly) onToggleFavoritesOnly(false)
                                onSelectCategory(if (state.selectedCategory == item.id) null else item.id)
                            }
                        }
                    },
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (state.filteredDuas.isEmpty() && state.aiSearchResults.isEmpty() && !state.isAiSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 96.dp),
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
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            if (state.allDuas.isEmpty()) {
                                Button(
                                    onClick = onRestoreVerifiedSeed,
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
                                OutlinedButton(
                                    onClick = {
                                        text = ""
                                        onClearFilters()
                                        onClearAiSearch()
                                    },
                                ) {
                                    Text("সব দোয়া দেখুন")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (state.aiSearchError != null) {
                            item(key = "ai_search_error") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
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
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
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
                            itemsIndexed(state.aiSearchResults, key = { _, item -> "ai_${item.dua.id}" }) { index, item ->
                                val subtitle = item.reason.ifBlank {
                                    item.dua.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
                                }
                                DuaRow(
                                    title = item.dua.titleBn.ifBlank { item.dua.titleEn },
                                    subtitle = subtitle,
                                    category = item.dua.category,
                                    isPlaying = playbackState.isPlayingDua(item.dua.id),
                                    onClick = { onOpenDetail(item.dua) },
                                    onTogglePlay = { onToggleAudio(item.dua) },
                                    showDivider = index != state.aiSearchResults.lastIndex || state.filteredDuas.isNotEmpty(),
                                    playButtonTestTag = "library_play_ai_${item.dua.id}",
                                    modifier = Modifier.testTag("library_ai_item_${item.dua.id}"),
                                )
                            }
                        }
                        itemsIndexed(state.filteredDuas, key = { _, dua -> dua.id }) { index, dua ->
                            val subtitle = dua.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
                                .ifBlank { dua.primaryDisplayPronunciation() }
                            DuaRow(
                                title = dua.titleBn.ifBlank { dua.titleEn },
                                subtitle = subtitle,
                                category = dua.category,
                                isPlaying = playbackState.isPlayingDua(dua.id),
                                onClick = { onOpenDetail(dua) },
                                onTogglePlay = { onToggleAudio(dua) },
                                showDivider = index != state.filteredDuas.lastIndex,
                                playButtonTestTag = "library_play_${dua.id}",
                                modifier = Modifier.testTag("library_item_${dua.id}"),
                            )
                        }
                        if (state.hasMorePages) {
                            item(key = "load_more_footer") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onLoadNextPage,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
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

private fun sampleLibraryDuas(): List<DuaEntity> = listOf(
    DuaEntity(
        id = "p1",
        titleBn = "সকালের দোয়া",
        titleEn = "Morning Dua",
        arabicText = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
        bengaliPronunciation = "সুবহানাল্লাহি ওয়া বিহামদিহি",
        bengaliMeaning = "দিনের শুরুতে পড়ার দোয়া",
        englishTranslation = "Morning remembrance",
        sourceReference = "Bukhari 6406",
        category = "সকালের দোয়া",
        contextTags = "morning",
        isVerified = true,
        verificationNote = "সহীহ",
    ),
    DuaEntity(
        id = "p2",
        titleBn = "রাতের দোয়া",
        titleEn = "Night Dua",
        arabicText = "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا",
        bengaliPronunciation = "বিসমিকা আল্লাহুম্মা আমূতু ওয়া আহ্ইয়া",
        bengaliMeaning = "দিনের শেষে পড়ার দোয়া",
        englishTranslation = "Before sleep",
        sourceReference = "Bukhari 6324",
        category = "রাতের দোয়া",
        contextTags = "night",
        isVerified = true,
        verificationNote = "সহীহ",
    ),
    DuaEntity(
        id = "p3",
        titleBn = "খাবারের দোয়া",
        titleEn = "Meal Dua",
        arabicText = "بِسْمِ اللَّهِ",
        bengaliPronunciation = "বিসমিল্লাহ",
        bengaliMeaning = "খাবারের আগে ও পরে",
        englishTranslation = "Before eating",
        sourceReference = "Bukhari 5376",
        category = "খাবারের দোয়া",
        contextTags = "food",
        isVerified = true,
        verificationNote = "সহীহ",
    ),
    DuaEntity(
        id = "p4",
        titleBn = "ভ্রমণের দোয়া",
        titleEn = "Travel Dua",
        arabicText = "سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَٰذَا",
        bengaliPronunciation = "সুবহানাল্লাযী সাখখারা লানা হাযা",
        bengaliMeaning = "ভ্রমণের সময় পড়ার দোয়া",
        englishTranslation = "When travelling",
        sourceReference = "Muslim 1342",
        category = "ভ্রমণের দোয়া",
        contextTags = "travel",
        isVerified = true,
        verificationNote = "সহীহ",
    ),
    DuaEntity(
        id = "p5",
        titleBn = "রোগমুক্তির দোয়া",
        titleEn = "Healing Dua",
        arabicText = "أَذْهِبِ الْبَأْسَ رَبَّ النَّاسِ",
        bengaliPronunciation = "আযহিবিল বাসা রাব্বান্নাস",
        bengaliMeaning = "রোগ থেকে সুস্থতার জন্য",
        englishTranslation = "For healing",
        sourceReference = "Bukhari 5743",
        category = "রোগমুক্তি",
        contextTags = "healing",
        isVerified = true,
        verificationNote = "সহীহ",
    ),
)

@Preview(name = "Dua Library Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DuaLibraryLightPreview() {
    val sample = sampleLibraryDuas()
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        DuaLibraryScreen(
            state = LibraryUiState(
                allDuas = sample,
                filteredDuas = sample,
                categories = listOf("দৈনন্দিন", "নামাজ", "পরিবার", "রিজিক"),
            ),
            onBack = {},
            onSearchQueryChange = {},
            onSelectCategory = {},
            onToggleFavoritesOnly = {},
            onLoadNextPage = {},
            onOpenDetail = {},
            onCloseDetail = {},
            onToggleFavorite = {},
            onPinToWidget = {},
            onRestoreVerifiedSeed = {},
            onClearStatus = {},
        )
    }
}

@Preview(name = "Dua Library Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DuaLibraryDarkPreview() {
    val sample = sampleLibraryDuas()
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        DuaLibraryScreen(
            state = LibraryUiState(
                allDuas = sample,
                filteredDuas = sample,
                categories = listOf("দৈনন্দিন", "নামাজ", "পরিবার", "রিজিক"),
            ),
            onBack = {},
            onSearchQueryChange = {},
            onSelectCategory = {},
            onToggleFavoritesOnly = {},
            onLoadNextPage = {},
            onOpenDetail = {},
            onCloseDetail = {},
            onToggleFavorite = {},
            onPinToWidget = {},
            onRestoreVerifiedSeed = {},
            onClearStatus = {},
        )
    }
}

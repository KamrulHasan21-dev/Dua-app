package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranLastRead
import com.example.data.repository.QuranRepository
import com.example.ui.components.AppTopBar
import com.example.ui.components.SegmentedTabs
import com.example.ui.components.SurahNumberBadge
import com.example.ui.components.SurahRow
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NAV_TRANSITION_DURATION_MS
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.viewmodel.QuranListUiState

/**
 * Screen 5 — Quran Home matching the attached reference design:
 * top bar (back, "কুরআন", search toggle), compact Continue Reading + offline status row above tabs,
 * segmented tabs (সূরা / পারা / বুকমার্ক), and clean SurahRow list with ornamental octagon number badges.
 */
@Composable
fun QuranListScreen(
    state: QuranListUiState,
    onBack: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSelectJuzFilter: (Int?) -> Unit,
    onJumpToJuz: (Int) -> Unit,
    onOpenSurah: (surahNumber: Int, startAyah: Int) -> Unit,
    onStartFullDownload: () -> Unit,
    onCancelFullDownload: () -> Unit,
    onClearStatus: () -> Unit,
) {
    val extra = LocalAdaptiveColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var localQuery by rememberSaveable { mutableStateOf(state.searchQuery) }
    var searchExpanded by rememberSaveable { mutableStateOf(state.searchQuery.isNotBlank()) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = remember { listOf("সূরা", "পারা", "বুকমার্ক") }

    val surahNameByNumber = remember(state.allSurahs) {
        state.allSurahs.associate { it.number to it.bengaliName }
    }
    val groupedByJuz = remember(state.filteredSurahs) {
        state.filteredSurahs.groupBy { it.startJuz }.toSortedMap()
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
                title = "কুরআন",
                onBack = onBack,
                backTestTag = "quran_back_button",
                actions = {
                    IconButton(
                        onClick = {
                            if (searchExpanded && localQuery.isNotEmpty()) {
                                localQuery = ""
                                onSearchQueryChange("")
                            }
                            searchExpanded = !searchExpanded
                        },
                        modifier = Modifier.testTag("quran_search_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = if (searchExpanded) "অনুসন্ধান বন্ধ করুন" else "সূরা খুঁজুন",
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
                    .widthIn(max = 640.dp),
            ) {
                // Collapsible IME-safe search bar toggled by top-bar search icon
                AnimatedVisibility(
                    visible = searchExpanded,
                    enter = expandVertically(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)) +
                        fadeIn(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)),
                    exit = shrinkVertically(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)) +
                        fadeOut(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)),
                ) {
                    OutlinedTextField(
                        value = localQuery,
                        onValueChange = { next ->
                            localQuery = next
                            onSearchQueryChange(next)
                        },
                        placeholder = { Text("সূরা খুঁজুন (বাংলা, English, العربية বা নম্বর)…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (localQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        localQuery = ""
                                        onSearchQueryChange("")
                                    },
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
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("quran_search_input"),
                    )
                }

                // Compact single row ABOVE tabs: Continue Reading + offline status/download
                val allDone = state.downloadedCount >= QuranRepository.TOTAL_SURAHS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.lastRead.hasPosition) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onOpenSurah(state.lastRead.surahNumber, state.lastRead.ayahNumber)
                                }
                                .testTag("quran_continue_reading_card"),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, extra.playingBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "পড়া চালিয়ে যান • ${state.lastRead.surahNameBn.ifBlank { "সূরা ${QuranSurahEntity.toBengaliDigits(state.lastRead.surahNumber)}" }}:${QuranSurahEntity.toBengaliDigits(state.lastRead.ayahNumber)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Surface(
                        modifier = Modifier
                            .clickable {
                                if (state.isFullDownloading) onCancelFullDownload()
                                else if (!allDone) onStartFullDownload()
                            }
                            .testTag("quran_full_download_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = extra.surfaceSubtle,
                        border = BorderStroke(1.dp, extra.divider),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (allDone) Icons.Outlined.CheckCircle else Icons.Outlined.CloudDownload,
                                contentDescription = if (allDone) "অফলাইনে সংরক্ষিত" else "সম্পূর্ণ কুরআন ডাউনলোড",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (state.isFullDownloading) {
                                    "${QuranSurahEntity.toBengaliDigits(state.fullDownloadCompleted)}/১১৪"
                                } else {
                                    "${QuranSurahEntity.toBengaliDigits(state.downloadedCount)}/১১৪"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (state.isFullDownloading) {
                    val frac = (state.fullDownloadCompleted.toFloat() / state.fullDownloadTotal.coerceAtLeast(1).toFloat())
                        .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = extra.chipTrack,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Segmented tabs: সূরা / পারা / বুকমার্ক
                SegmentedTabs(
                    tabs = tabs,
                    selectedIndex = selectedTab,
                    onSelectTab = { selectedTab = it },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    tabTestTagPrefix = "quran_tab",
                )

                Spacer(modifier = Modifier.height(8.dp))

                when (selectedTab) {
                    // সূরা Tab
                    0 -> {
                        if (state.filteredSurahs.isEmpty()) {
                            QuranEmptyPlaceholder(
                                icon = Icons.Outlined.MenuBook,
                                message = "কোনো সূরা পাওয়া যায়নি",
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("quran_surah_list"),
                                contentPadding = PaddingValues(bottom = 28.dp),
                            ) {
                                itemsIndexed(
                                    items = state.filteredSurahs,
                                    key = { _, surah -> surah.number },
                                ) { index, surah ->
                                    SurahRow(
                                        number = surah.number,
                                        bengaliName = surah.bengaliName,
                                        ayahCount = surah.ayahCount,
                                        isDownloaded = surah.isDownloaded,
                                        showDivider = index != state.filteredSurahs.lastIndex,
                                        onClick = { onOpenSurah(surah.number, 1) },
                                        modifier = Modifier.testTag("quran_surah_item_${surah.number}"),
                                    )
                                }
                            }
                        }
                    }

                    // পারা Tab — surahs grouped by Juz 1..30
                    1 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("quran_juz_list"),
                            contentPadding = PaddingValues(bottom = 28.dp),
                        ) {
                            groupedByJuz.forEach { (juz, surahsInJuz) ->
                                item(key = "juz_header_$juz") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelectJuzFilter(juz)
                                                onJumpToJuz(juz)
                                            }
                                            .padding(horizontal = 18.dp, vertical = 10.dp)
                                            .testTag("quran_juz_chip_$juz"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "পারা ${QuranSurahEntity.toBengaliDigits(juz)}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = { onJumpToJuz(juz) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Text(
                                                text = "শুরু করুন",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = extra.divider)
                                }
                                itemsIndexed(
                                    items = surahsInJuz,
                                    key = { _, surah -> "juz_${juz}_s_${surah.number}" },
                                ) { index, surah ->
                                    SurahRow(
                                        number = surah.number,
                                        bengaliName = surah.bengaliName,
                                        ayahCount = surah.ayahCount,
                                        isDownloaded = surah.isDownloaded,
                                        showDivider = index != surahsInJuz.lastIndex,
                                        onClick = { onOpenSurah(surah.number, 1) },
                                    )
                                }
                            }
                        }
                    }

                    // বুকমার্ক Tab — real bookmarked ayahs from Room
                    else -> {
                        if (state.bookmarkedAyahs.isEmpty()) {
                            QuranEmptyPlaceholder(
                                icon = Icons.Outlined.BookmarkBorder,
                                message = "এখনো কোনো আয়াত বুকমার্ক করা হয়নি।\nসূরা পড়ার সময় যেকোনো আয়াত বুকমার্ক করুন।",
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("quran_bookmark_list"),
                                contentPadding = PaddingValues(bottom = 28.dp),
                            ) {
                                itemsIndexed(
                                    items = state.bookmarkedAyahs,
                                    key = { _, ayah -> "bm_${ayah.surahNumber}_${ayah.ayahNumber}" },
                                ) { index, ayah ->
                                    val sName = surahNameByNumber[ayah.surahNumber]
                                        ?: "সূরা ${QuranSurahEntity.toBengaliDigits(ayah.surahNumber)}"
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenSurah(ayah.surahNumber, ayah.ayahNumber) }
                                                .padding(horizontal = 18.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SurahNumberBadge(number = ayah.ayahNumber, size = 38.dp)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "$sName • আয়াত ${QuranSurahEntity.toBengaliDigits(ayah.ayahNumber)}",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = ayah.arabicText,
                                                    fontFamily = NotoNaskhArabicFontFamily,
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (ayah.bengaliText.isNotBlank()) {
                                                    Text(
                                                        text = ayah.bengaliText,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (index != state.bookmarkedAyahs.lastIndex) {
                                            HorizontalDivider(
                                                color = extra.divider,
                                                modifier = Modifier.padding(horizontal = 18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuranEmptyPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun sampleSurahs(): List<QuranSurahEntity> = listOf(
    QuranSurahEntity(1, "الفاتحة", "সূরা আল-ফাতিহা", "Al-Fatihah", "The Opening", 7, "Meccan", 1, isDownloaded = true),
    QuranSurahEntity(2, "البقرة", "সূরা আল-বাকারাহ", "Al-Baqarah", "The Cow", 286, "Medinan", 1),
    QuranSurahEntity(3, "آل عمران", "সূরা আলে-ইমরান", "Ali 'Imran", "Family of Imran", 200, "Medinan", 3),
    QuranSurahEntity(4, "النساء", "সূরা আন-নিসা", "An-Nisa", "The Women", 176, "Medinan", 4),
    QuranSurahEntity(5, "المائدة", "সূরা আল-মায়িদাহ", "Al-Ma'idah", "The Table Spread", 120, "Medinan", 6),
)

@Preview(name = "Quran Home Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun QuranListLightPreview() {
    val list = sampleSurahs()
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        QuranListScreen(
            state = QuranListUiState(
                allSurahs = list,
                filteredSurahs = list,
                downloadedCount = 12,
                lastRead = QuranLastRead(1, 3, "সূরা আল-ফাতিহা"),
            ),
            onSearchQueryChange = {},
            onSelectJuzFilter = {},
            onJumpToJuz = {},
            onOpenSurah = { _, _ -> },
            onStartFullDownload = {},
            onCancelFullDownload = {},
            onClearStatus = {},
        )
    }
}

@Preview(name = "Quran Home Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun QuranListDarkPreview() {
    val list = sampleSurahs()
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        QuranListScreen(
            state = QuranListUiState(
                allSurahs = list,
                filteredSurahs = list,
                downloadedCount = 12,
                lastRead = QuranLastRead(1, 3, "সূরা আল-ফাতিহা"),
            ),
            onSearchQueryChange = {},
            onSelectJuzFilter = {},
            onJumpToJuz = {},
            onOpenSurah = { _, _ -> },
            onStartFullDownload = {},
            onCancelFullDownload = {},
            onClearStatus = {},
        )
    }
}

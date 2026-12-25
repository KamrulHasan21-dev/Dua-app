package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.VoiceSettings
import com.example.data.remote.TranslationTargetLanguage
import com.example.ui.components.AppTopBar
import com.example.ui.components.DuaAudioTypeChip
import com.example.ui.components.GreenPillTag
import com.example.ui.components.PrimaryRoundPlayButton
import com.example.ui.components.SegmentedTabs
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NAV_TRANSITION_DURATION_MS
import com.example.ui.theme.NotoNaskhArabicFontFamily

/**
 * Screen 3 — Full-screen Dua Detail matching the attached reference design:
 * top bar (back, bookmark, share), centered green pill category tag, large centered Arabic text,
 * segmented tabs (উচ্চারণ / অর্থ / তথ্য), content card, and bottom audio control bar.
 */
@Composable
fun DuaDetailScreen(
    dua: DuaEntity,
    playbackState: DuaPlaybackState = DuaPlaybackState(),
    voiceSettings: VoiceSettings = VoiceSettings(),
    hasPrevious: Boolean = false,
    hasNext: Boolean = false,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    isPinnedToWidget: Boolean = false,
    onPinToWidget: () -> Unit = {},
    onTranslateWithAi: (TranslationTargetLanguage) -> Unit = {},
) {
    val context = LocalContext.current
    val extra = LocalAdaptiveColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = remember { listOf("উচ্চারণ", "অর্থ", "তথ্য") }

    val isPlaying = playbackState.isPlayingDua(dua.id)
    val isBuffering = playbackState.activeDuaId == dua.id &&
        playbackState.status == PlaybackStatus.BUFFERING
    val audioType = dua.effectiveAudioType(voiceSettings.useAiVoiceFallback)

    fun shareDua() {
        val shareText = buildString {
            appendLine(dua.titleBn.ifBlank { dua.titleEn })
            appendLine()
            appendLine(dua.arabicText)
            val pron = dua.primaryDisplayPronunciation()
            if (pron.isNotBlank()) {
                appendLine()
                appendLine("উচ্চারণ: $pron")
            }
            val meaning = dua.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
            if (meaning.isNotBlank()) {
                appendLine()
                appendLine("অর্থ: $meaning")
            }
            if (dua.sourceReference.isNotBlank()) {
                appendLine()
                appendLine("সূত্র: ${dua.sourceReference}")
            }
        }.trim()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching { context.startActivity(Intent.createChooser(intent, "দোয়া শেয়ার করুন")) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = "",
                onBack = onBack,
                backTestTag = "dua_detail_back_button",
                actions = {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("dua_detail_bookmark_button"),
                    ) {
                        Icon(
                            imageVector = if (dua.isFavorite) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (dua.isFavorite) "বুকমার্ক সরান" else "বুকমার্ক করুন",
                            tint = if (dua.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconButton(
                        onClick = ::shareDua,
                        modifier = Modifier.testTag("dua_detail_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "শেয়ার করুন",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                    HorizontalDivider(thickness = 1.dp, color = extra.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.testTag("dua_detail_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (dua.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (dua.isFavorite) "পছন্দের তালিকা থেকে সরান" else "পছন্দের তালিকায় যুক্ত করুন",
                                tint = if (dua.isFavorite) extra.heartRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        IconButton(
                            onClick = onPrevious,
                            enabled = hasPrevious,
                            modifier = Modifier.testTag("dua_detail_prev_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "আগের দোয়া",
                                tint = if (hasPrevious) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        PrimaryRoundPlayButton(
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            size = 56.dp,
                            onClick = onTogglePlayPause,
                            contentDescription = if (isPlaying) "বিরতি দিন" else "দোয়া শুনুন",
                            modifier = Modifier.testTag("dua_detail_play_pause_button"),
                        )
                        IconButton(
                            onClick = onNext,
                            enabled = hasNext,
                            modifier = Modifier.testTag("dua_detail_next_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "পরের দোয়া",
                                tint = if (hasNext) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier.testTag("dua_detail_queue_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "দোয়ার তালিকা",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp),
                            )
                        }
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
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(10.dp))

                // Centered green pill category tag
                if (dua.category.isNotBlank()) {
                    GreenPillTag(
                        text = dua.category,
                        modifier = Modifier.testTag("dua_detail_category_tag"),
                    )
                }

                Spacer(modifier = Modifier.height(30.dp))

                // Large centered Arabic text
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = dua.arabicText,
                        fontFamily = NotoNaskhArabicFontFamily,
                        fontSize = 29.sp,
                        lineHeight = 52.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .testTag("dua_detail_arabic_text"),
                    )
                }

                Spacer(modifier = Modifier.height(36.dp))

                // Segmented tabs: উচ্চারণ / অর্থ / তথ্য
                SegmentedTabs(
                    tabs = tabs,
                    selectedIndex = selectedTab,
                    onSelectTab = { selectedTab = it },
                    tabTestTagPrefix = "dua_detail_tab",
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Content card below segmented tabs
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dua_detail_content_card"),
                    shape = RoundedCornerShape(16.dp),
                    color = extra.surfaceSubtle,
                    border = BorderStroke(1.dp, extra.divider),
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing))
                        },
                        label = "dua_detail_tab_content",
                    ) { tab ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (tab) {
                                0 -> {
                                    Text(
                                        text = "উচ্চারণ",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val pron = dua.primaryDisplayPronunciation()
                                    Text(
                                        text = pron.ifBlank { "এই দোয়ার বাংলা উচ্চারণ এখনো যুক্ত করা হয়নি।" },
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 16.sp,
                                            lineHeight = 26.sp,
                                        ),
                                        color = if (pron.isNotBlank()) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (dua.transliteration.isNotBlank() && dua.bengaliPronunciation.isNotBlank()) {
                                        Text(
                                            text = dua.transliteration,
                                            fontFamily = InterFontFamily,
                                            fontSize = 13.sp,
                                            lineHeight = 20.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                1 -> {
                                    Text(
                                        text = "অর্থ",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val (bnMeaning, bnIsAi) = dua.effectiveBengaliMeaning()
                                    val (enMeaning, enIsAi) = dua.effectiveEnglishTranslation()
                                    if (bnMeaning.isNotBlank()) {
                                        Text(
                                            text = bnMeaning,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 16.sp,
                                                lineHeight = 26.sp,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (bnIsAi) {
                                            Text(
                                                text = "✦ AI অনুবাদ",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "বাংলা অর্থ এখনো উপলব্ধ নেই।",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        OutlinedButton(
                                            onClick = { onTranslateWithAi(TranslationTargetLanguage.BENGALI) },
                                            modifier = Modifier.testTag("dua_detail_ai_translate_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("AI দিয়ে বাংলা অনুবাদ")
                                        }
                                    }
                                    if (enMeaning.isNotBlank()) {
                                        HorizontalDivider(color = extra.divider)
                                        Text(
                                            text = enMeaning,
                                            fontFamily = InterFontFamily,
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (enIsAi) {
                                            Text(
                                                text = "✦ AI Translation",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Text(
                                        text = "তথ্য",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = dua.titleBn.ifBlank { dua.titleEn },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (dua.sourceReference.isNotBlank()) {
                                        Text(
                                            text = "সূত্র: ${dua.sourceReference}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (dua.effectiveSourceAttribution.isNotBlank() &&
                                        dua.effectiveSourceAttribution != dua.sourceReference
                                    ) {
                                        Text(
                                            text = "সংগ্রহ: ${dua.effectiveSourceAttribution}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (dua.verificationNote.isNotBlank()) {
                                        Text(
                                            text = dua.verificationNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (audioType != DuaAudioType.NONE) {
                                        DuaAudioTypeChip(audioType = audioType)
                                        if (audioType == DuaAudioType.AI_TTS && !voiceSettings.aiVoiceNoteSeen) {
                                            Text(
                                                text = DuaAudioType.AI_VOICE_FIRST_USE_NOTE_BN,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    if (isPinnedToWidget) {
                                        Button(
                                            onClick = onPinToWidget,
                                            modifier = Modifier.testTag("dua_detail_pin_widget_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PushPin,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("উইজেট থেকে আনপিন করুন")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onPinToWidget,
                                            modifier = Modifier.testTag("dua_detail_pin_widget_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PushPin,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("উইজেটে পিন করুন")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private fun sampleDetailDua() = DuaEntity(
    id = "preview_detail_1",
    titleBn = "সকালের দোয়া",
    titleEn = "Morning Dhikr",
    arabicText = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ\nسُبْحَانَ اللَّهِ الْعَظِيمِ",
    bengaliPronunciation = "সুবহানাল্লাহি ওয়া বিহামদিহি, সুবহানাল্লাহিল আজীম।",
    bengaliMeaning = "আমি আল্লাহর পবিত্রতা ও প্রশংসা ঘোষণা করছি, মহান আল্লাহর পবিত্রতা ঘোষণা করছি।",
    englishTranslation = "Glory be to Allah and praise Him; glory be to Allah the Supreme.",
    sourceReference = "Sahih al-Bukhari 6406",
    category = "সকালের দোয়া",
    contextTags = "morning,dhikr",
    isVerified = true,
    verificationNote = "যাচাইকৃত সহীহ হাদিস",
    isFavorite = true,
)

@Preview(name = "Dua Detail Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DuaDetailLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        DuaDetailScreen(
            dua = sampleDetailDua(),
            hasPrevious = true,
            hasNext = true,
            onBack = {},
            onToggleFavorite = {},
            onTogglePlayPause = {},
        )
    }
}

@Preview(name = "Dua Detail Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DuaDetailDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        DuaDetailScreen(
            dua = sampleDetailDua(),
            hasPrevious = true,
            hasNext = true,
            onBack = {},
            onToggleFavorite = {},
            onTogglePlayPause = {},
        )
    }
}

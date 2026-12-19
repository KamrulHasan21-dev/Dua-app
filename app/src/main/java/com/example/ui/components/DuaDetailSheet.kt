package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.DuaEntity
import com.example.data.remote.TranslationTargetLanguage
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuaDetailBottomSheet(
    dua: DuaEntity,
    isPinnedToWidget: Boolean,
    isTranslating: Boolean = false,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPinToWidget: () -> Unit,
    onTranslateWithAi: ((TranslationTargetLanguage) -> Unit)? = null,
    playbackState: com.example.audio.DuaPlaybackState = com.example.audio.DuaPlaybackState(),
    voiceSettings: com.example.data.local.prefs.VoiceSettings = com.example.data.local.prefs.VoiceSettings(),
    onTogglePlayPause: (() -> Unit)? = null,
    onStopAudio: (() -> Unit)? = null,
    onSelectSpeed: ((Float) -> Unit)? = null,
    onSelectRepeat: ((Int) -> Unit)? = null,
    onDismissAiVoiceNote: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val adaptiveColors = LocalAdaptiveColors.current
    val (bnText, bnIsAi) = dua.effectiveBengaliMeaning()
    val (enText, enIsAi) = dua.effectiveEnglishTranslation()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (dua.isEffectivelyVerified) adaptiveColors.primaryLight else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = if (dua.isEffectivelyVerified) "যাচাইকৃত" else "অযাচাইকৃত",
                            tint = if (dua.isEffectivelyVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (dua.isEffectivelyVerified) {
                                "যাচাইকৃত • ${dua.category}"
                            } else {
                                "অযাচাইকৃত (${dua.sourceType}) • ${dua.category}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (dua.isEffectivelyVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = dua.titleBn,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = dua.titleEn,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = InterFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(18.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, adaptiveColors.border),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = dua.arabicText,
                        fontFamily = NotoNaskhArabicFontFamily,
                        fontSize = 26.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    )
                }
            }

            if (onTogglePlayPause != null) {
                Spacer(modifier = Modifier.height(12.dp))
                DuaAudioDetailPanel(
                    duaId = dua.id,
                    hasAudioUrl = dua.audioUrl.isNotBlank(),
                    audioType = dua.effectiveAudioType(voiceSettings.useAiVoiceFallback),
                    playbackState = playbackState,
                    voiceSettings = voiceSettings,
                    onTogglePlayPause = onTogglePlayPause,
                    onStop = { onStopAudio?.invoke() },
                    onSelectSpeed = { onSelectSpeed?.invoke(it) },
                    onSelectRepeat = { onSelectRepeat?.invoke(it) },
                    onDismissAiVoiceNote = onDismissAiVoiceNote,
                )
            }

            if (dua.bengaliPronunciation.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "বাংলা উচ্চারণ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dua.bengaliPronunciation,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else if (dua.transliteration.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Transliteration (Pronunciation)",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dua.transliteration,
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = when {
                    dua.hasApprovedBengaliTranslation -> "বাংলা অর্থ (অনুমোদিত)"
                    bnIsAi -> "বাংলা অর্থ (✦ AI অনুবাদ — যাচাইকৃত নয়)"
                    else -> "বাংলা অর্থ"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (bnIsAi) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (bnText.isNotBlank()) {
                Text(
                    text = bnText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (bnIsAi) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "AI মডেল (${dua.aiTranslationModel.ifBlank { "Configured AI" }}) দ্বারা অনুবাদকৃত — অনুমোদিত স্কলার অনুবাদ নয়।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = "এই দোয়ার অনুমোদিত বাংলা অনুবাদ এখনো যুক্ত হয়নি।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onTranslateWithAi != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onTranslateWithAi(TranslationTargetLanguage.BENGALI) },
                        enabled = !isTranslating,
                        modifier = Modifier.testTag("detail_ai_translate_bn_button"),
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI দিয়ে বাংলা অনুবাদ তৈরি করুন")
                    }
                }
            }

            if (enText.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = if (enIsAi) "English Translation (✦ AI-generated — unverified)" else "English Translation",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = InterFontFamily,
                    color = if (enIsAi) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = enText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Spacer(modifier = Modifier.height(14.dp))
                if (onTranslateWithAi != null) {
                    OutlinedButton(
                        onClick = { onTranslateWithAi(TranslationTargetLanguage.ENGLISH) },
                        enabled = !isTranslating,
                        modifier = Modifier.testTag("detail_ai_translate_en_button"),
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate English Translation (AI)", fontFamily = InterFontFamily)
                    }
                } else if (!dua.hasApprovedBengaliTranslation) {
                    Text(
                        text = "অনুবাদ অনুপলব্ধ (Translation unavailable)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = adaptiveColors.border)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "সূত্র ও রেফারেন্স: ${dua.sourceReference}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = InterFontFamily,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (dua.effectiveSourceAttribution.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "উৎস: ${dua.effectiveSourceAttribution}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (dua.audioUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "অডিও সংরক্ষিত: ${dua.audioSource.ifBlank { "External Audio URL" }}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (dua.verificationNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dua.verificationNote,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = InterFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("detail_favorite_button"),
                    shape = RoundedCornerShape(25.dp),
                    border = BorderStroke(1.dp, adaptiveColors.border),
                ) {
                    Icon(
                        imageVector = if (dua.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (dua.isFavorite) "প্রিয় করা" else "প্রিয় করুন")
                }

                Button(
                    onClick = onPinToWidget,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("detail_pin_widget_button"),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isPinnedToWidget) "উইজেটে পিন করা" else "উইজেটে সেট করুন")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

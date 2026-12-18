package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.AdaptiveDuaApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetTextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class ResponsiveWidgetTier {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

data class WidgetLayoutSpec(
    val tier: ResponsiveWidgetTier,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val arabicFontSizeSp: Float,
    val bodyFontSizeSp: Float,
    val titleFontSizeSp: Float,
    val arabicMaxLines: Int,
    val bengaliMaxLines: Int,
    val englishMaxLines: Int,
    val pronunciationMaxLines: Int,
    val showArabic: Boolean,
    val showBengaliMeaning: Boolean,
    val showPronunciation: Boolean,
    val showEnglish: Boolean,
    val showSourceReference: Boolean,
    val showDecorativeMoon: Boolean,
    val showBottomActions: Boolean,
    val showLikeDislikeControls: Boolean,
    val isContentOverflowing: Boolean = false,
    val sectionSpacingDp: Int = 3,
) {
    companion object {
        private fun estimateLines(charCount: Int, availWidthDp: Float, fontSizeSp: Float): Int {
            if (charCount <= 0) return 0
            val charsPerLine = max(7f, availWidthDp / (fontSizeSp * 0.54f))
            return ceil(charCount / charsPerLine).toInt().coerceAtLeast(1)
        }

        fun fromSize(
            size: DpSize,
            config: WidgetConfig,
            dua: DuaEntity? = null,
        ): WidgetLayoutSpec {
            val w = size.width.value
            val h = size.height.value
            val tier = when {
                w < 190f || h < 120f -> ResponsiveWidgetTier.COMPACT
                h >= 200f && w >= 220f -> ResponsiveWidgetTier.EXPANDED
                else -> ResponsiveWidgetTier.MEDIUM
            }

            var horizPad = when (tier) {
                ResponsiveWidgetTier.COMPACT -> if (w < 145f) 8 else 10
                ResponsiveWidgetTier.MEDIUM -> 12
                ResponsiveWidgetTier.EXPANDED -> 14
            }
            var vertPad = when (tier) {
                ResponsiveWidgetTier.COMPACT -> if (h < 115f) 5 else 7
                ResponsiveWidgetTier.MEDIUM -> 9
                ResponsiveWidgetTier.EXPANDED -> 11
            }
            var spacing = when (tier) {
                ResponsiveWidgetTier.COMPACT -> 2
                ResponsiveWidgetTier.MEDIUM -> 3
                ResponsiveWidgetTier.EXPANDED -> 4
            }

            // Like & Dislike and compact bottom controls must stay visible in EVERY supported widget size
            val showBottomActions = true
            val showLikeDislike = true

            var arabicSp = when (tier) {
                ResponsiveWidgetTier.COMPACT -> min(config.arabicTextSizeSp, if (w < 145f) 14f else 16.5f)
                ResponsiveWidgetTier.MEDIUM -> min(config.arabicTextSizeSp, if (w >= 280f) 21.5f else 19f)
                ResponsiveWidgetTier.EXPANDED -> if (h >= 250f) config.arabicTextSizeSp else min(config.arabicTextSizeSp, 23f)
            }
            var bodySp = when (tier) {
                ResponsiveWidgetTier.COMPACT -> min(config.textSizeSp, 11f)
                ResponsiveWidgetTier.MEDIUM -> config.textSizeSp.coerceIn(11f, 14.5f)
                ResponsiveWidgetTier.EXPANDED -> config.textSizeSp
            }
            var titleSp = when (tier) {
                ResponsiveWidgetTier.COMPACT -> 10f
                ResponsiveWidgetTier.MEDIUM -> 11.5f
                ResponsiveWidgetTier.EXPANDED -> 12.5f
            }

            // Strictly preserve all four independent user-selected language toggles across all widget sizes
            val showArabic = config.effectiveShowArabic()
            val showBengaliMeaning = config.effectiveShowBengaliMeaning()
            val showPron = config.effectiveShowBengaliPronunciation()
            val showEnglish = config.effectiveShowEnglish()

            var showSource = tier == ResponsiveWidgetTier.EXPANDED
            var showMoon = tier != ResponsiveWidgetTier.COMPACT

            val arabicLen = if (showArabic) (dua?.arabicText?.length ?: 35) else 0
            val pronLen = if (showPron) (dua?.primaryDisplayPronunciation()?.length ?: 0) else 0
            val bnText = dua?.effectiveBengaliMeaning()?.first.orEmpty()
            val enText = dua?.effectiveEnglishTranslation()?.first.orEmpty()
            val bnLen = if (showBengaliMeaning) (if (dua == null) 40 else bnText.length) else 0
            val enLen = if (showEnglish) (if (dua == null) 38 else enText.length) else 0
            val hasAiNotice = (showBengaliMeaning && dua?.effectiveBengaliMeaning()?.second == true) ||
                (showEnglish && dua?.effectiveEnglishTranslation()?.second == true)

            var effectiveLineSpacing = config.lineSpacingMultiplier.coerceIn(1.1f, 1.7f)

            fun estimateContentHeight(): Float {
                val availW = (w - horizPad * 2f).coerceAtLeast(64f)
                var total = 0f
                if (arabicLen > 0) {
                    total += estimateLines(arabicLen, availW, arabicSp) * (arabicSp * effectiveLineSpacing * 1.05f)
                }
                if (pronLen > 0) {
                    val pronSp = max(8.5f, bodySp - 1f)
                    total += spacing + estimateLines(pronLen, availW, pronSp) * (pronSp * effectiveLineSpacing)
                }
                if (bnLen > 0) {
                    total += spacing + estimateLines(bnLen, availW, bodySp) * (bodySp * effectiveLineSpacing)
                }
                if (enLen > 0) {
                    val enSp = max(8.5f, bodySp - 0.5f)
                    total += spacing + estimateLines(enLen, availW, enSp) * (enSp * effectiveLineSpacing)
                }
                if (hasAiNotice) {
                    total += 12f
                }
                if (showSource) {
                    total += spacing + 13f
                }
                return total
            }

            fun availableContentHeight(): Float {
                val headerH = if (config.showTitle) 21f else 18f
                val bottomH = if (tier == ResponsiveWidgetTier.COMPACT) 22f else 24f
                return (h - (vertPad * 2f) - headerH - bottomH - 4f).coerceAtLeast(32f)
            }

            // Iteratively adapt decorative chrome, padding, spacing, and typography—NEVER hide selected languages
            if (estimateContentHeight() > availableContentHeight()) {
                showMoon = false
                if (estimateContentHeight() > availableContentHeight()) {
                    showSource = false
                }
                spacing = max(1, spacing - 2)
                vertPad = max(4, vertPad - 3)
                horizPad = max(6, horizPad - 2)
                effectiveLineSpacing = min(effectiveLineSpacing, 1.18f)
                titleSp = max(9f, titleSp - 1f)

                var steps = 0
                while (estimateContentHeight() > availableContentHeight() && steps < 18) {
                    if (arabicSp > 9.5f) arabicSp = max(9.5f, arabicSp - 1.1f)
                    if (bodySp > 8.5f) bodySp = max(8.5f, bodySp - 0.65f)
                    steps++
                }
            }

            val finalAvailW = (w - horizPad * 2f).coerceAtLeast(64f)
            val neededArabic = estimateLines(arabicLen, finalAvailW, arabicSp)
            val neededPron = estimateLines(pronLen, finalAvailW, max(8.5f, bodySp - 1f))
            val neededBn = estimateLines(bnLen, finalAvailW, bodySp)
            val neededEn = estimateLines(enLen, finalAvailW, max(8.5f, bodySp - 0.5f))

            val overflowing = dua != null && estimateContentHeight() > availableContentHeight()

            val (allocAr, allocPron, allocBn, allocEn) = if (!overflowing) {
                listOf(
                    max(2, neededArabic + 1).coerceAtMost(30),
                    max(1, neededPron + 1).coerceAtMost(18),
                    max(2, neededBn + 1).coerceAtMost(24),
                    max(1, neededEn + 1).coerceAtMost(24),
                )
            } else {
                // Distribute vertical line budget proportionally so every selected language stays visible
                // while leaving room for the "Open full Dua" prompt
                val usableHeight = (availableContentHeight() - 15f - if (hasAiNotice) 12f else 0f).coerceAtLeast(24f)
                val lineHeights = listOf(
                    if (neededArabic > 0) arabicSp * effectiveLineSpacing else 0f,
                    if (neededPron > 0) max(8.5f, bodySp - 1f) * effectiveLineSpacing else 0f,
                    if (neededBn > 0) bodySp * effectiveLineSpacing else 0f,
                    if (neededEn > 0) max(8.5f, bodySp - 0.5f) * effectiveLineSpacing else 0f,
                )
                val activeCount = lineHeights.count { it > 0f }.coerceAtLeast(1)
                val avgLineH = lineHeights.filter { it > 0f }.average().toFloat().coerceAtLeast(10f)
                val totalLineBudget = max(activeCount, (usableHeight / avgLineH).toInt())
                val rawNeeds = listOf(neededArabic, neededPron, neededBn, neededEn)
                val totalNeed = rawNeeds.sum().coerceAtLeast(1)

                val allocated = IntArray(4) { idx ->
                    if (rawNeeds[idx] == 0) 0
                    else max(1, ((rawNeeds[idx].toFloat() / totalNeed) * totalLineBudget).toInt())
                }
                // Trim excess if sum exceeded budget while preserving >=1 line per selected non-empty section
                while (allocated.sum() > totalLineBudget && allocated.any { it > 1 }) {
                    val maxIdx = allocated.indices.maxByOrNull { allocated[it] } ?: break
                    if (allocated[maxIdx] > 1) allocated[maxIdx]-- else break
                }
                listOf(allocated[0], allocated[1], allocated[2], allocated[3])
            }

            return WidgetLayoutSpec(
                tier = tier,
                horizontalPaddingDp = horizPad,
                verticalPaddingDp = vertPad,
                arabicFontSizeSp = arabicSp,
                bodyFontSizeSp = bodySp,
                titleFontSizeSp = titleSp,
                arabicMaxLines = allocAr.coerceAtLeast(if (showArabic) 1 else 0),
                bengaliMaxLines = allocBn.coerceAtLeast(if (showBengaliMeaning) 1 else 0),
                englishMaxLines = allocEn.coerceAtLeast(if (showEnglish) 1 else 0),
                pronunciationMaxLines = allocPron.coerceAtLeast(if (showPron) 1 else 0),
                showArabic = showArabic,
                showBengaliMeaning = showBengaliMeaning,
                showPronunciation = showPron,
                showEnglish = showEnglish,
                showSourceReference = showSource,
                showDecorativeMoon = showMoon,
                showBottomActions = showBottomActions,
                showLikeDislikeControls = showLikeDislike,
                isContentOverflowing = overflowing,
                sectionSpacingDp = spacing,
            )
        }
    }
}

class AdaptiveDuaGlanceWidget : GlanceAppWidget() {

    companion object {
        val COMPACT_SQUARE = DpSize(110.dp, 100.dp)
        val COMPACT_WIDE = DpSize(180.dp, 110.dp)
        val MEDIUM_STANDARD = DpSize(240.dp, 130.dp)
        val MEDIUM_WIDE = DpSize(300.dp, 145.dp)
        val EXPANDED_TALL = DpSize(240.dp, 220.dp)
        val EXPANDED_FULL = DpSize(310.dp, 260.dp)
        val EXPANDED_LARGE = DpSize(360.dp, 360.dp)
    }

    // SizeMode.Exact ensures LocalSize.current reflects the launcher's exact resized dimensions on every resize
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AdaptiveDuaApplication
        val config = app.prefsRepository.getWidgetConfigSnapshot()
        val recommendation = app.recommendationRepository.getOrComputeCurrentDua(
            forceRefresh = false,
            allowAiCall = false,
        )
        val rawDua = recommendation?.dua
        val dua = if (rawDua != null) {
            app.recommendationRepository.ensurePreferredLanguageTranslation(rawDua, config).first
        } else {
            null
        }
        val latestReaction = dua?.let { app.duaRepository.getLatestReactionForDua(it.id) }
        val backgroundBitmap = withContext(Dispatchers.IO) {
            renderDownsampledBackgroundBitmap(context, config)
        }

        provideContent {
            WidgetCardContent(
                dua = dua,
                config = config,
                latestReaction = latestReaction,
                backgroundBitmap = backgroundBitmap,
            )
        }
    }

    private fun glanceFontFamilyForKey(key: String): FontFamily = when (key) {
        "Serif" -> FontFamily.Serif
        "Monospace" -> FontFamily.Monospace
        "Cursive" -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }

    @Composable
    private fun WidgetCardContent(
        dua: DuaEntity?,
        config: WidgetConfig,
        latestReaction: String?,
        backgroundBitmap: Bitmap?,
    ) {
        val size = LocalSize.current
        val spec = WidgetLayoutSpec.fromSize(size, config, dua)
        val isCompact = spec.tier == ResponsiveWidgetTier.COMPACT

        val textColor = Color(config.textColorHex.toInt())
        val secondaryTextColor = textColor.copy(alpha = 0.88f)

        val glanceTextAlign = when (config.textAlign) {
            WidgetTextAlign.START -> TextAlign.Start
            WidgetTextAlign.CENTER -> TextAlign.Center
            WidgetTextAlign.END -> TextAlign.End
        }
        val glanceWeight = when (config.fontWeight) {
            WidgetFontWeight.NORMAL -> FontWeight.Normal
            WidgetFontWeight.MEDIUM -> FontWeight.Medium
            WidgetFontWeight.BOLD -> FontWeight.Bold
        }
        val glanceFontFamily = glanceFontFamilyForKey(config.fontFamily)
        val glanceFontStyle = if (config.isItalic) FontStyle.Italic else FontStyle.Normal

        val rootModifier = GlanceModifier
            .fillMaxSize()
            .let { mod ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    mod.cornerRadius(config.cornerRadiusDp.dp)
                } else {
                    mod
                }
            }

        Box(modifier = rootModifier) {
            if (backgroundBitmap != null) {
                Image(
                    provider = ImageProvider(backgroundBitmap),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = GlanceModifier.fillMaxSize(),
                )
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(
                        horizontal = spec.horizontalPaddingDp.dp,
                        vertical = spec.verticalPaddingDp.dp,
                    ),
                verticalAlignment = Alignment.Vertical.CenterVertically,
                horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
            ) {
                if (dua == null) {
                    Text(
                        text = "যাচাইকৃত দোয়া লোড করুন",
                        style = TextStyle(
                            color = ColorProvider(textColor),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                        modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                    )
                } else {
                    val openFullDuaAction = actionStartActivity<MainActivity>(
                        actionParametersOf(WidgetActionParams.KEY_OPEN_DUA_ID to dua.id),
                    )

                    // Header Row (compact 22dp)
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically,
                    ) {
                        if (config.showTitle) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_dome),
                                contentDescription = null,
                                modifier = GlanceModifier.size(if (isCompact) 12.dp else 15.dp),
                            )
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = dua.titleBn,
                                style = TextStyle(
                                    color = ColorProvider(secondaryTextColor),
                                    fontSize = spec.titleFontSizeSp.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = glanceFontFamily,
                                    fontStyle = glanceFontStyle,
                                ),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight(),
                            )
                        } else {
                            Spacer(modifier = GlanceModifier.defaultWeight())
                        }

                        if (spec.showDecorativeMoon) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_moon),
                                contentDescription = null,
                                modifier = GlanceModifier.size(14.dp),
                            )
                            Spacer(modifier = GlanceModifier.width(6.dp))
                        }

                        Box(
                            modifier = GlanceModifier
                                .size(if (isCompact) 22.dp else 26.dp)
                                .clickable(actionRunCallback<RefreshWidgetAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_refresh),
                                contentDescription = "নতুন দোয়া",
                                modifier = GlanceModifier.size(if (isCompact) 13.dp else 16.dp),
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(2.dp))

                    // Main Dua Content adapted to exact widget bounds
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .clickable(openFullDuaAction),
                        verticalAlignment = Alignment.Vertical.CenterVertically,
                        horizontalAlignment = when (config.textAlign) {
                            WidgetTextAlign.START -> Alignment.Horizontal.Start
                            WidgetTextAlign.CENTER -> Alignment.Horizontal.CenterHorizontally
                            WidgetTextAlign.END -> Alignment.Horizontal.End
                        },
                    ) {
                        if (spec.showArabic && dua.arabicText.isNotBlank()) {
                            Text(
                                text = dua.arabicText,
                                style = TextStyle(
                                    color = ColorProvider(textColor),
                                    fontSize = spec.arabicFontSizeSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = spec.arabicMaxLines,
                            )
                        }

                        val displayPron = dua.primaryDisplayPronunciation()
                        if (spec.showPronunciation && displayPron.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                            Text(
                                text = displayPron,
                                style = TextStyle(
                                    color = ColorProvider(secondaryTextColor),
                                    fontSize = max(8.5f, spec.bodyFontSizeSp - 1f).sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFamily = glanceFontFamily,
                                    fontStyle = glanceFontStyle,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = spec.pronunciationMaxLines,
                            )
                        }

                        val (bnText, bnIsAi) = dua.effectiveBengaliMeaning()
                        val (enText, enIsAi) = dua.effectiveEnglishTranslation()
                        var shownAiNotice = false

                        if (spec.showBengaliMeaning) {
                            if (bnText.isNotBlank()) {
                                Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = bnText,
                                    style = TextStyle(
                                        color = ColorProvider(secondaryTextColor),
                                        fontSize = spec.bodyFontSizeSp.sp,
                                        fontWeight = glanceWeight,
                                        fontFamily = glanceFontFamily,
                                        fontStyle = glanceFontStyle,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = spec.bengaliMaxLines,
                                )
                                if (bnIsAi) shownAiNotice = true
                            } else {
                                Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = "বাংলা অনুবাদ অনুপলব্ধ",
                                    style = TextStyle(
                                        color = ColorProvider(textColor.copy(alpha = 0.7f)),
                                        fontSize = max(8.5f, spec.bodyFontSizeSp - 1.5f).sp,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }

                        if (spec.showEnglish) {
                            if (enText.isNotBlank()) {
                                Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = enText,
                                    style = TextStyle(
                                        color = ColorProvider(secondaryTextColor),
                                        fontSize = max(8.5f, spec.bodyFontSizeSp - 0.5f).sp,
                                        fontWeight = glanceWeight,
                                        fontFamily = glanceFontFamily,
                                        fontStyle = glanceFontStyle,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = spec.englishMaxLines,
                                )
                                if (enIsAi) shownAiNotice = true
                            } else {
                                Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = "English translation unavailable",
                                    style = TextStyle(
                                        color = ColorProvider(textColor.copy(alpha = 0.7f)),
                                        fontSize = max(8.5f, spec.bodyFontSizeSp - 1.5f).sp,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }

                        if (shownAiNotice) {
                            Spacer(modifier = GlanceModifier.height(1.dp))
                            Text(
                                text = "✦ AI অনুবাদ",
                                style = TextStyle(
                                    color = ColorProvider(textColor.copy(alpha = 0.8f)),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = 1,
                            )
                        }

                        if (spec.isContentOverflowing) {
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            Text(
                                text = "সম্পূর্ণ দোয়া দেখুন ↗",
                                style = TextStyle(
                                    color = ColorProvider(textColor),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = 1,
                            )
                        }

                        if (spec.showSourceReference) {
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            Text(
                                text = dua.sourceReference,
                                style = TextStyle(
                                    color = ColorProvider(textColor.copy(alpha = 0.72f)),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(2.dp))

                    // Compact Bottom Action Bar — always visible & functional across ALL widget sizes
                    val params = actionParametersOf(WidgetActionParams.KEY_DUA_ID to dua.id)
                    val isLiked = latestReaction == FeedbackActionType.LIKE
                    val isDisliked = latestReaction == FeedbackActionType.DISLIKE
                    val iconSize = if (isCompact) 13.dp else 15.dp
                    val barHeight = if (isCompact) 22.dp else 24.dp

                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(barHeight),
                        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                        verticalAlignment = Alignment.Vertical.CenterVertically,
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(barHeight)
                                .clickable(actionRunCallback<LikeDuaWidgetAction>(params)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(
                                    if (isLiked) R.drawable.ic_widget_thumb_up_filled
                                    else R.drawable.ic_widget_thumb_up,
                                ),
                                contentDescription = "পছন্দ",
                                modifier = GlanceModifier.size(iconSize),
                            )
                        }
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(barHeight)
                                .clickable(actionRunCallback<DislikeDuaWidgetAction>(params)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(
                                    if (isDisliked) R.drawable.ic_widget_thumb_down_filled
                                    else R.drawable.ic_widget_thumb_down,
                                ),
                                contentDescription = "অপছন্দ",
                                modifier = GlanceModifier.size(iconSize),
                            )
                        }
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(barHeight)
                                .clickable(actionRunCallback<FavoriteDuaWidgetAction>(params)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(
                                    if (dua.isFavorite) R.drawable.ic_widget_heart_filled
                                    else R.drawable.ic_widget_heart_outline,
                                ),
                                contentDescription = "প্রিয়",
                                modifier = GlanceModifier.size(iconSize),
                            )
                        }
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(barHeight)
                                .clickable(openFullDuaAction),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_more),
                                contentDescription = "সম্পূর্ণ দোয়া দেখুন",
                                modifier = GlanceModifier.size(iconSize),
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Safely produces a downsampled background bitmap bounded strictly under RemoteViews bitmap limits.
     */
    private fun renderDownsampledBackgroundBitmap(context: Context, config: WidgetConfig): Bitmap {
        val targetW = 360
        val targetH = 240
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val alphaInt = (config.backgroundAlpha.coerceIn(0.35f, 1.0f) * 255).toInt()
        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())
        val radiusPx = config.cornerRadiusDp * 1.4f

        when (config.backgroundType) {
            WidgetBackgroundType.SOLID -> {
                val base = config.solidColorHex.toInt()
                paint.color = (alphaInt shl 24) or (base and 0x00FFFFFF)
                canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            }
            WidgetBackgroundType.GRADIENT -> {
                val start = (alphaInt shl 24) or (config.gradientStartHex.toInt() and 0x00FFFFFF)
                val end = (alphaInt shl 24) or (config.gradientEndHex.toInt() and 0x00FFFFFF)
                paint.shader = LinearGradient(
                    0f, 0f, targetW.toFloat(), targetH.toFloat(),
                    intArrayOf(start, end),
                    null,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
            }
            WidgetBackgroundType.SCENIC_TWILIGHT,
            WidgetBackgroundType.SCENIC_DAWN,
            WidgetBackgroundType.CUSTOM_IMAGE -> {
                val rawBmp = decodeBoundedSourceBitmap(context, config, targetW, targetH)
                if (rawBmp != null) {
                    val path = android.graphics.Path().apply {
                        addRoundRect(rect, radiusPx, radiusPx, android.graphics.Path.Direction.CW)
                    }
                    canvas.save()
                    canvas.clipPath(path)
                    paint.alpha = alphaInt
                    canvas.drawBitmap(rawBmp, null, rect, paint)
                    rawBmp.recycle()

                    val scrimPaint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, targetH.toFloat(),
                            0x4A0D2235.toInt(),
                            0x80091724.toInt(),
                            Shader.TileMode.CLAMP,
                        )
                    }
                    canvas.drawRect(rect, scrimPaint)
                    canvas.restore()
                } else {
                    paint.shader = LinearGradient(
                        0f, 0f, 0f, targetH.toFloat(),
                        intArrayOf(0xFF123B59.toInt(), 0xFF244B68.toInt(), 0xFF55536E.toInt()),
                        null,
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawRoundRect(rect, radiusPx, radiusPx, paint)
                }
            }
        }
        return out
    }

    private fun decodeBoundedSourceBitmap(
        context: Context,
        config: WidgetConfig,
        reqW: Int,
        reqH: Int,
    ): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (config.backgroundType == WidgetBackgroundType.CUSTOM_IMAGE && !config.customImagePath.isNullOrBlank()) {
                val file = File(config.customImagePath)
                if (file.exists()) {
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
                    opts.inJustDecodeBounds = false
                    opts.inPreferredConfig = Bitmap.Config.RGB_565
                    return BitmapFactory.decodeFile(file.absolutePath, opts)
                }
                val uri = Uri.parse(config.customImagePath)
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
                opts.inJustDecodeBounds = false
                opts.inPreferredConfig = Bitmap.Config.RGB_565
                return context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }

            val resId = when (config.backgroundType) {
                WidgetBackgroundType.SCENIC_DAWN -> R.drawable.img_hero_mosque_dawn
                else -> R.drawable.img_widget_twilight
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)
            opts.inSampleSize = calculateInSampleSize(opts, reqW, reqH)
            opts.inJustDecodeBounds = false
            opts.inPreferredConfig = Bitmap.Config.RGB_565
            BitmapFactory.decodeResource(context.resources, resId, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }
}

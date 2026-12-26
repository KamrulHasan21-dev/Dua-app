package com.example.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristic
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.LruCache
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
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
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetTextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ResponsiveWidgetTier {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

data class MeasuredWidgetSection(
    val key: String,
    val text: String,
    val fontSizeSp: Float,
    val maxLines: Int,
    val neededLines: Int,
    val layout: StaticLayout,
    val colorArgb: Int,
    val topSpacerPx: Int,
)

data class WidgetLayoutSpec(
    val tier: ResponsiveWidgetTier,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val arabicFontSizeSp: Float,
    val bodyFontSizeSp: Float,
    val pronunciationFontSizeSp: Float,
    val englishFontSizeSp: Float,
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
    val lineSpacingMultiplier: Float = 1.32f,
    val availableWidthDp: Float = 0f,
    val availableContentHeightDp: Float = 0f,
    val fittedContentHeightDp: Float = 0f,
    val availableWidthPx: Int = 0,
    val availableContentHeightPx: Int = 0,
    val fittedContentHeightPx: Int = 0,
    val overflowRowHeightDp: Float = 16f,
    val headerHeightDp: Float = 24f,
    val bottomBarHeightDp: Float = 24f,
    val showAiNotice: Boolean = false,
    val showCountdownRow: Boolean = false,
    val countdownRowHeightDp: Float = 15f,
    val showAudioButton: Boolean = false,
) {
    companion object {
        fun fromSize(
            context: Context,
            size: DpSize,
            config: WidgetConfig,
            dua: DuaEntity? = null,
        ): WidgetLayoutSpec = WidgetTextFitter.fit(context, size, config, dua).spec
    }
}

data class WidgetFitResult(
    val spec: WidgetLayoutSpec,
    val sections: List<MeasuredWidgetSection>,
    val accessibleText: String,
)

object WidgetTextFitter {

    private const val MIN_ARABIC_SP = 9f
    private const val MIN_BODY_SP = 9f
    private const val OVERFLOW_CTA_TEXT = "সম্পূর্ণ দোয়া দেখুন ↗"
    private const val AI_NOTICE_TEXT = "✦ AI অনুবাদ"

    private const val SAMPLE_ARABIC = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"
    private const val SAMPLE_PRON = "বিসমিল্লাহির রাহমানির রাহীম"
    private const val SAMPLE_BN = "পরম করুণাময় অসীম দয়ালু আল্লাহর নামে।"
    private const val SAMPLE_EN = "In the name of Allah, the Entirely Merciful."
    private const val SAMPLE_SOURCE = "Quran 1:1"

    private data class CandidateSection(
        val key: String,
        val text: String,
        val fontSizeSp: Float,
        val paint: TextPaint,
        val alignment: Layout.Alignment,
        val textDir: TextDirectionHeuristic,
        val colorArgb: Int,
        val isLanguageSection: Boolean,
        val fullLayout: StaticLayout,
    )

    fun fit(
        context: Context,
        size: DpSize,
        config: WidgetConfig,
        dua: DuaEntity? = null,
    ): WidgetFitResult {
        val dm = context.resources.displayMetrics
        val w = if (size.width.value.isFinite() && size.width.value > 0f) size.width.value else 250f
        val h = if (size.height.value.isFinite() && size.height.value > 0f) size.height.value else 130f

        val tier = when {
            w < 190f || h < 120f -> ResponsiveWidgetTier.COMPACT
            h >= 200f && w >= 220f -> ResponsiveWidgetTier.EXPANDED
            else -> ResponsiveWidgetTier.MEDIUM
        }

        var horizPadDp = when (tier) {
            ResponsiveWidgetTier.COMPACT -> if (w < 145f) 8 else 10
            ResponsiveWidgetTier.MEDIUM -> 12
            ResponsiveWidgetTier.EXPANDED -> 14
        }
        var vertPadDp = when (tier) {
            ResponsiveWidgetTier.COMPACT -> if (h < 115f) 5 else 7
            ResponsiveWidgetTier.MEDIUM -> 8
            ResponsiveWidgetTier.EXPANDED -> 10
        }
        var spacingDp = when (tier) {
            ResponsiveWidgetTier.COMPACT -> 2
            ResponsiveWidgetTier.MEDIUM -> 3
            ResponsiveWidgetTier.EXPANDED -> 4
        }

        val showBottomActions = true
        val showLikeDislike = true
        var titleSp = when (tier) {
            ResponsiveWidgetTier.COMPACT -> 10f
            ResponsiveWidgetTier.MEDIUM -> 11.5f
            ResponsiveWidgetTier.EXPANDED -> 12.5f
        }

        // Preserve all four independent user-selected language toggles across all widget sizes
        val showArabic = config.effectiveShowArabic()
        val showBengaliMeaning = config.effectiveShowBengaliMeaning()
        val showPronunciation = config.effectiveShowBengaliPronunciation()
        val showEnglish = config.effectiveShowEnglish()

        var showMoon = tier != ResponsiveWidgetTier.COMPACT
        var showSource = tier == ResponsiveWidgetTier.EXPANDED

        val arabicText = if (showArabic) (dua?.arabicText ?: SAMPLE_ARABIC) else ""
        val pronText = if (showPronunciation) (dua?.primaryDisplayPronunciation() ?: SAMPLE_PRON) else ""
        val (bnRaw, bnIsAi) = dua?.effectiveBengaliMeaning() ?: (SAMPLE_BN to false)
        val (enRaw, enIsAi) = dua?.effectiveEnglishTranslation() ?: (SAMPLE_EN to false)
        val bnText = if (showBengaliMeaning) bnRaw.ifBlank { "বাংলা অনুবাদ অনুপলব্ধ" } else ""
        val enText = if (showEnglish) enRaw.ifBlank { "English translation unavailable" } else ""
        val showAiNotice = (showBengaliMeaning && bnIsAi) || (showEnglish && enIsAi)
        val sourceRefText = dua?.sourceReference ?: SAMPLE_SOURCE

        val lineSpacingMult = config.lineSpacingMultiplier.coerceIn(1.05f, 1.8f)

        val baseColor = config.textColorHex.toInt()
        val arabicColorArgb = baseColor
        val secondaryColorArgb = applyAlpha(baseColor, 0.90f)
        val pronColorArgb = applyAlpha(baseColor, 0.84f)
        val englishColorArgb = applyAlpha(baseColor, 0.86f)
        val noticeColorArgb = applyAlpha(baseColor, 0.78f)
        val unavailableColorArgb = applyAlpha(baseColor, 0.72f)

        val layoutAlignment = when (config.textAlign) {
            WidgetTextAlign.START -> Layout.Alignment.ALIGN_NORMAL
            WidgetTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            WidgetTextAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val arabicTypeface = resolveTypeface(context, "Noto Naskh Arabic", bold = true, italic = false)
        val bodyBold = config.fontWeight == WidgetFontWeight.BOLD
        val bodyMedium = config.fontWeight == WidgetFontWeight.MEDIUM
        val bodyTypeface = resolveTypeface(
            context = context,
            familyKey = config.fontFamily,
            bold = bodyBold,
            medium = bodyMedium,
            italic = config.isItalic,
        )
        val pronTypeface = resolveTypeface(
            context = context,
            familyKey = config.fontFamily,
            bold = false,
            medium = false,
            italic = config.isItalic,
        )
        val enFamilyKey = if (config.fontFamily in listOf("Serif", "Monospace", "Cursive")) config.fontFamily else "Inter"
        val enTypeface = resolveTypeface(
            context = context,
            familyKey = enFamilyKey,
            bold = bodyBold,
            medium = bodyMedium,
            italic = config.isItalic,
        )
        val noticeTypeface = resolveTypeface(context, "Inter", bold = false, italic = false)

        val widgetWidthPx = dpToPx(w, dm)
        val widgetHeightPx = dpToPx(h, dm)
        val barHeightDp = if (tier == ResponsiveWidgetTier.COMPACT) 22f else 24f
        val bottomBarHeightPx = dpToPx(barHeightDp, dm)
        val showCountdownEffective = config.showCountdown && tier != ResponsiveWidgetTier.COMPACT
        val countdownRowHeightDp = if (showCountdownEffective) 15f else 0f
        val countdownRowHeightPx = if (showCountdownEffective) dpToPx(countdownRowHeightDp, dm) else 0
        val countdownSpacerPx = if (showCountdownEffective) dpToPx(2f, dm) else 0
        // Audio button sits in the bottom action row only when not 2x2 compact and height/width allow it comfortably
        val minAudioButtonWidthDp = 210f
        val minAudioButtonHeightDp = 126f
        val minContentHeightForAudioPx = dpToPx(44f, dm)
        val showAudioButtonCandidate =
            tier != ResponsiveWidgetTier.COMPACT && w >= minAudioButtonWidthDp && h >= minAudioButtonHeightDp
        val headerBtnDp = if (tier == ResponsiveWidgetTier.COMPACT) 22f else 26f
        val headerSpacerPx = dpToPx(2f, dm)
        val bottomBarSpacerPx = dpToPx(2f, dm)

        val ctaPaint = createTextPaint(dm, 9.5f, resolveTypeface(context, config.fontFamily, bold = true, italic = false), baseColor)
        val ctaLayout = buildStaticLayout(
            text = OVERFLOW_CTA_TEXT,
            paint = ctaPaint,
            widthPx = max(dpToPx(48f, dm), widgetWidthPx - dpToPx(16f, dm)),
            alignment = layoutAlignment,
            lineSpacingMultiplier = 1.0f,
            maxLines = 1,
            textDir = TextDirectionHeuristics.LTR,
        )
        val overflowRowHeightPx = max(dpToPx(14f, dm), ctaLayout.height) + dpToPx(2f, dm)

        fun computeHeaderHeightPx(hPadDp: Int, tSp: Float, moon: Boolean): Int {
            val btnPx = dpToPx(headerBtnDp, dm)
            if (!config.showTitle) return btnPx
            val iconsReservePx = dpToPx(if (moon) 48f else 30f, dm)
            val titleAvailW = (widgetWidthPx - 2 * dpToPx(hPadDp.toFloat(), dm) - iconsReservePx).coerceAtLeast(dpToPx(40f, dm))
            val titlePaint = createTextPaint(dm, tSp, bodyTypeface, secondaryColorArgb)
            val titleLayout = buildStaticLayout(
                text = dua?.titleBn?.ifBlank { "দোয়া" } ?: "দোয়া",
                paint = titlePaint,
                widthPx = titleAvailW,
                alignment = Layout.Alignment.ALIGN_NORMAL,
                lineSpacingMultiplier = 1.0f,
                maxLines = 1,
                textDir = TextDirectionHeuristics.FIRSTSTRONG_LTR,
            )
            return max(btnPx, titleLayout.height)
        }

        fun computeAvailWidthPx(hPadDp: Int): Int =
            (widgetWidthPx - 2 * dpToPx(hPadDp.toFloat(), dm)).coerceAtLeast(dpToPx(48f, dm))

        fun computeBaseAvailHeightPx(vPadDp: Int, hdrPx: Int): Int {
            val extraBottomGuardPx = if (showAudioButtonCandidate) dpToPx(2f, dm) else 0
            return (widgetHeightPx - 2 * dpToPx(vPadDp.toFloat(), dm) - hdrPx - headerSpacerPx - countdownSpacerPx - countdownRowHeightPx - bottomBarSpacerPx - bottomBarHeightPx - extraBottomGuardPx)
                .coerceAtLeast(dpToPx(16f, dm))
        }

        fun measureCandidates(
            availW: Int,
            arSp: Float,
            bSp: Float,
            includeSource: Boolean,
        ): List<CandidateSection> {
            val list = mutableListOf<CandidateSection>()
            if (showArabic && arabicText.isNotBlank()) {
                val p = createTextPaint(dm, arSp, arabicTypeface, arabicColorArgb)
                list += CandidateSection(
                    key = "arabic",
                    text = arabicText,
                    fontSizeSp = arSp,
                    paint = p,
                    alignment = layoutAlignment,
                    textDir = TextDirectionHeuristics.FIRSTSTRONG_LTR,
                    colorArgb = arabicColorArgb,
                    isLanguageSection = true,
                    fullLayout = buildStaticLayout(arabicText, p, availW, layoutAlignment, lineSpacingMult, Int.MAX_VALUE, TextDirectionHeuristics.FIRSTSTRONG_LTR),
                )
            }
            if (showPronunciation && pronText.isNotBlank()) {
                val pronSp = max(MIN_BODY_SP, bSp - 1f)
                val p = createTextPaint(dm, pronSp, pronTypeface, pronColorArgb)
                list += CandidateSection(
                    key = "pronunciation",
                    text = pronText,
                    fontSizeSp = pronSp,
                    paint = p,
                    alignment = layoutAlignment,
                    textDir = TextDirectionHeuristics.LTR,
                    colorArgb = pronColorArgb,
                    isLanguageSection = true,
                    fullLayout = buildStaticLayout(pronText, p, availW, layoutAlignment, lineSpacingMult, Int.MAX_VALUE, TextDirectionHeuristics.LTR),
                )
            }
            if (showBengaliMeaning) {
                val col = if (bnRaw.isNotBlank()) secondaryColorArgb else unavailableColorArgb
                val p = createTextPaint(dm, bSp, bodyTypeface, col)
                list += CandidateSection(
                    key = "bengali",
                    text = bnText,
                    fontSizeSp = bSp,
                    paint = p,
                    alignment = layoutAlignment,
                    textDir = TextDirectionHeuristics.LTR,
                    colorArgb = col,
                    isLanguageSection = true,
                    fullLayout = buildStaticLayout(bnText, p, availW, layoutAlignment, lineSpacingMult, Int.MAX_VALUE, TextDirectionHeuristics.LTR),
                )
            }
            if (showEnglish) {
                val enSp = max(MIN_BODY_SP, bSp - 0.5f)
                val col = if (enRaw.isNotBlank()) englishColorArgb else unavailableColorArgb
                val p = createTextPaint(dm, enSp, enTypeface, col)
                list += CandidateSection(
                    key = "english",
                    text = enText,
                    fontSizeSp = enSp,
                    paint = p,
                    alignment = layoutAlignment,
                    textDir = TextDirectionHeuristics.LTR,
                    colorArgb = col,
                    isLanguageSection = true,
                    fullLayout = buildStaticLayout(enText, p, availW, layoutAlignment, lineSpacingMult, Int.MAX_VALUE, TextDirectionHeuristics.LTR),
                )
            }
            if (showAiNotice) {
                val p = createTextPaint(dm, 8.5f, noticeTypeface, noticeColorArgb)
                list += CandidateSection(
                    key = "ai_notice",
                    text = AI_NOTICE_TEXT,
                    fontSizeSp = 8.5f,
                    paint = p,
                    alignment = layoutAlignment,
                    textDir = TextDirectionHeuristics.LTR,
                    colorArgb = noticeColorArgb,
                    isLanguageSection = false,
                    fullLayout = buildStaticLayout(AI_NOTICE_TEXT, p, availW, layoutAlignment, 1.0f, 1, TextDirectionHeuristics.LTR),
                )
            }
            if (includeSource && sourceRefText.isNotBlank()) {
                val p = createTextPaint(dm, 9f, noticeTypeface, unavailableColorArgb)
                list += CandidateSection(
                    key = "source",
                    text = sourceRefText,
                    fontSizeSp = 9f,
                    paint = p,
                    alignment = layoutAlignment,
                    textDir = TextDirectionHeuristics.LTR,
                    colorArgb = unavailableColorArgb,
                    isLanguageSection = false,
                    fullLayout = buildStaticLayout(sourceRefText, p, availW, layoutAlignment, 1.0f, 1, TextDirectionHeuristics.LTR),
                )
            }
            return list
        }

        fun totalCandidatesHeightPx(candidates: List<CandidateSection>, spDp: Int): Int {
            if (candidates.isEmpty()) return 0
            val spacingPx = dpToPx(spDp.toFloat(), dm)
            val minorPx = dpToPx(1f, dm)
            var sum = 0
            candidates.forEachIndexed { idx, sec ->
                if (idx > 0) {
                    sum += if (sec.isLanguageSection) spacingPx else minorPx
                }
                sum += sec.fullLayout.height
            }
            return sum
        }

        // Step 1: Start from user's configured font sizes
        var arabicSp = config.arabicTextSizeSp.coerceAtLeast(MIN_ARABIC_SP)
        var bodySp = config.textSizeSp.coerceAtLeast(MIN_BODY_SP)

        var availW = computeAvailWidthPx(horizPadDp)
        var headerPx = computeHeaderHeightPx(horizPadDp, titleSp, showMoon)
        var baseAvailHeightPx = computeBaseAvailHeightPx(vertPadDp, headerPx)
        var candidates = measureCandidates(availW, arabicSp, bodySp, showSource)

        // Step 2: Reclaim optional chrome/padding only if configured size doesn't fit cleanly
        if (totalCandidatesHeightPx(candidates, spacingDp) > baseAvailHeightPx) {
            showMoon = false
            headerPx = computeHeaderHeightPx(horizPadDp, titleSp, false)
            baseAvailHeightPx = computeBaseAvailHeightPx(vertPadDp, headerPx)

            if (showSource && totalCandidatesHeightPx(candidates, spacingDp) > baseAvailHeightPx) {
                showSource = false
                candidates = measureCandidates(availW, arabicSp, bodySp, false)
            }

            if (totalCandidatesHeightPx(candidates, spacingDp) > baseAvailHeightPx) {
                spacingDp = max(1, spacingDp - 1)
                vertPadDp = max(4, vertPadDp - 2)
                horizPadDp = max(6, horizPadDp - 2)
                titleSp = max(9f, titleSp - 1f)
                availW = computeAvailWidthPx(horizPadDp)
                headerPx = computeHeaderHeightPx(horizPadDp, titleSp, showMoon)
                baseAvailHeightPx = computeBaseAvailHeightPx(vertPadDp, headerPx)
                candidates = measureCandidates(availW, arabicSp, bodySp, showSource)
            }

            // Step 3: Shrink Arabic and body sizes smoothly down to ~9sp until total measured height fits
            var step = 0
            while (
                totalCandidatesHeightPx(candidates, spacingDp) > baseAvailHeightPx &&
                (arabicSp > MIN_ARABIC_SP || bodySp > MIN_BODY_SP) &&
                step < 48
            ) {
                val arRemaining = arabicSp - MIN_ARABIC_SP
                val bodyRemaining = bodySp - MIN_BODY_SP
                if (arRemaining > 0f) {
                    val arStep = if (arRemaining > bodyRemaining * 1.4f) 0.5f else 0.4f
                    arabicSp = max(MIN_ARABIC_SP, arabicSp - arStep)
                }
                if (bodyRemaining > 0f) {
                    val bStep = if (arRemaining > bodyRemaining * 1.8f) 0.25f else 0.4f
                    bodySp = max(MIN_BODY_SP, bodySp - bStep)
                }
                candidates = measureCandidates(availW, arabicSp, bodySp, showSource)
                step++
            }
        }

        val fullMeasuredPx = totalCandidatesHeightPx(candidates, spacingDp)
        val overflowing = dua != null && fullMeasuredPx > baseAvailHeightPx

        val finalAvailableHeightPx: Int
        val finalSections: List<MeasuredWidgetSection>

        if (!overflowing) {
            finalAvailableHeightPx = baseAvailHeightPx
            val spacingPx = dpToPx(spacingDp.toFloat(), dm)
            val minorPx = dpToPx(1f, dm)
            finalSections = candidates.mapIndexed { idx, c ->
                val spacer = if (idx == 0) 0 else if (c.isLanguageSection) spacingPx else minorPx
                MeasuredWidgetSection(
                    key = c.key,
                    text = c.text,
                    fontSizeSp = c.fontSizeSp,
                    maxLines = c.fullLayout.lineCount.coerceAtLeast(1),
                    neededLines = c.fullLayout.lineCount.coerceAtLeast(1),
                    layout = c.fullLayout,
                    colorArgb = c.colorArgb,
                    topSpacerPx = spacer,
                )
            }
        } else {
            // Ensure source reference is excluded on overflow so language text gets all remaining space,
            // and reduce content area by the FIXED overflow CTA row BEFORE fitting/allocating lines.
            if (showSource) {
                showSource = false
                candidates = measureCandidates(availW, arabicSp, bodySp, false)
            }
            finalAvailableHeightPx = (baseAvailHeightPx - overflowRowHeightPx).coerceAtLeast(dpToPx(16f, dm))

            val spacingPx = dpToPx(spacingDp.toFloat(), dm)
            val minorPx = dpToPx(1f, dm)
            val fixedSpacersAndNoticesPx = candidates.mapIndexed { idx, c ->
                val spacer = if (idx == 0) 0 else if (c.isLanguageSection) spacingPx else minorPx
                spacer + if (c.isLanguageSection) 0 else c.fullLayout.height
            }.sum()

            val langIndices = candidates.indices.filter { candidates[it].isLanguageSection }
            val allocatedLines = IntArray(candidates.size) { idx ->
                if (candidates[idx].isLanguageSection) 1 else candidates[idx].fullLayout.lineCount.coerceAtLeast(1)
            }

            fun usedLangPx(): Int = langIndices.sumOf { idx ->
                val layout = candidates[idx].fullLayout
                val lines = allocatedLines[idx].coerceIn(1, layout.lineCount.coerceAtLeast(1))
                layout.getLineBottom(lines - 1)
            }

            val textBudgetPx = (finalAvailableHeightPx - fixedSpacersAndNoticesPx).coerceAtLeast(0)
            while (true) {
                var bestIdx = -1
                var bestRatio = -1f
                for (idx in langIndices) {
                    val layout = candidates[idx].fullLayout
                    val current = allocatedLines[idx]
                    if (current >= layout.lineCount) continue
                    val nextLinePx = layout.getLineBottom(current) - layout.getLineBottom(current - 1)
                    if (usedLangPx() + nextLinePx <= textBudgetPx) {
                        val remainingRatio = (layout.lineCount - current).toFloat() / layout.lineCount.coerceAtLeast(1)
                        if (remainingRatio > bestRatio) {
                            bestRatio = remainingRatio
                            bestIdx = idx
                        }
                    }
                }
                if (bestIdx == -1) break
                allocatedLines[bestIdx]++
            }

            finalSections = candidates.mapIndexed { idx, c ->
                val spacer = if (idx == 0) 0 else if (c.isLanguageSection) spacingPx else minorPx
                val maxLines = allocatedLines[idx].coerceAtLeast(1)
                val boundedLayout = if (maxLines >= c.fullLayout.lineCount) {
                    c.fullLayout
                } else {
                    buildStaticLayout(
                        text = c.text,
                        paint = c.paint,
                        widthPx = availW,
                        alignment = c.alignment,
                        lineSpacingMultiplier = if (c.isLanguageSection) lineSpacingMult else 1.0f,
                        maxLines = maxLines,
                        textDir = c.textDir,
                    )
                }
                MeasuredWidgetSection(
                    key = c.key,
                    text = c.text,
                    fontSizeSp = c.fontSizeSp,
                    maxLines = maxLines,
                    neededLines = c.fullLayout.lineCount.coerceAtLeast(1),
                    layout = boundedLayout,
                    colorArgb = c.colorArgb,
                    topSpacerPx = spacer,
                )
            }
        }

        val fittedHeightPx = finalSections.sumOf { it.topSpacerPx + it.layout.height }
        val sectionByKey = finalSections.associateBy { it.key }
        val density = dm.density.coerceAtLeast(1f)

        val spec = WidgetLayoutSpec(
            tier = tier,
            horizontalPaddingDp = horizPadDp,
            verticalPaddingDp = vertPadDp,
            arabicFontSizeSp = arabicSp,
            bodyFontSizeSp = bodySp,
            pronunciationFontSizeSp = max(MIN_BODY_SP, bodySp - 1f),
            englishFontSizeSp = max(MIN_BODY_SP, bodySp - 0.5f),
            titleFontSizeSp = titleSp,
            arabicMaxLines = sectionByKey["arabic"]?.maxLines ?: 0,
            bengaliMaxLines = sectionByKey["bengali"]?.maxLines ?: 0,
            englishMaxLines = sectionByKey["english"]?.maxLines ?: 0,
            pronunciationMaxLines = sectionByKey["pronunciation"]?.maxLines ?: 0,
            showArabic = showArabic,
            showBengaliMeaning = showBengaliMeaning,
            showPronunciation = showPronunciation,
            showEnglish = showEnglish,
            showSourceReference = showSource && !overflowing && sectionByKey.containsKey("source"),
            showDecorativeMoon = showMoon,
            showBottomActions = showBottomActions,
            showLikeDislikeControls = showLikeDislike,
            isContentOverflowing = overflowing,
            sectionSpacingDp = spacingDp,
            lineSpacingMultiplier = lineSpacingMult,
            availableWidthDp = availW / density,
            availableContentHeightDp = finalAvailableHeightPx / density,
            fittedContentHeightDp = fittedHeightPx / density,
            availableWidthPx = availW,
            availableContentHeightPx = finalAvailableHeightPx,
            fittedContentHeightPx = fittedHeightPx,
            overflowRowHeightDp = overflowRowHeightPx / density,
            headerHeightDp = headerPx / density,
            bottomBarHeightDp = barHeightDp,
            showAiNotice = showAiNotice,
            showCountdownRow = showCountdownEffective,
            countdownRowHeightDp = countdownRowHeightDp,
            showAudioButton = showAudioButtonCandidate && finalAvailableHeightPx >= minContentHeightForAudioPx,
        )

        val accessible = finalSections
            .filter { it.key != "ai_notice" }
            .joinToString(". ") { it.text }
            .ifBlank { dua?.titleBn ?: "দোয়া" }

        return WidgetFitResult(
            spec = spec,
            sections = finalSections,
            accessibleText = accessible,
        )
    }

    private fun dpToPx(dp: Float, dm: DisplayMetrics): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm).roundToInt().coerceAtLeast(0)

    private fun createTextPaint(
        dm: DisplayMetrics,
        sp: Float,
        typeface: Typeface,
        colorArgb: Int,
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, dm)
        this.typeface = typeface
        color = colorArgb
    }

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        alignment: Layout.Alignment,
        lineSpacingMultiplier: Float,
        maxLines: Int,
        textDir: TextDirectionHeuristic,
    ): StaticLayout {
        val safeW = widthPx.coerceAtLeast(1)
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeW)
            .setAlignment(alignment)
            .setLineSpacing(0f, lineSpacingMultiplier)
            .setIncludePad(true)
            .setTextDirection(textDir)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE)
        }
        if (maxLines < Int.MAX_VALUE) {
            builder.setMaxLines(maxLines.coerceAtLeast(1))
            builder.setEllipsize(TextUtils.TruncateAt.END)
        }
        return builder.build()
    }

    private fun resolveTypeface(
        context: Context,
        familyKey: String,
        bold: Boolean,
        medium: Boolean = false,
        italic: Boolean,
    ): Typeface {
        val base = when (familyKey) {
            "Inter" -> runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull() ?: Typeface.SANS_SERIF
            "Noto Naskh Arabic" -> runCatching { ResourcesCompat.getFont(context, R.font.noto_naskh_arabic) }.getOrNull() ?: Typeface.DEFAULT
            "Noto Sans Bengali" -> runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_bengali) }.getOrNull() ?: Typeface.SANS_SERIF
            "Serif" -> Typeface.SERIF
            "Monospace" -> Typeface.MONOSPACE
            "Cursive" -> Typeface.create("cursive", Typeface.NORMAL)
            else -> Typeface.SANS_SERIF
        }
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && medium && !bold) {
            Typeface.create(base, 500, italic)
        } else {
            Typeface.create(base, style)
        }
    }

    private fun applyAlpha(colorArgb: Int, alpha: Float): Int {
        val origA = (colorArgb ushr 24) and 0xFF
        val newA = (origA * alpha.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return (newA shl 24) or (colorArgb and 0x00FFFFFF)
    }
}

class AdaptiveDuaGlanceWidget : GlanceAppWidget() {

    companion object {
        private const val MAX_BG_BITMAP_PIXELS = 180_000 // <= 720 KB ARGB_8888 / <= 360 KB RGB_565
        private const val MAX_TEXT_BITMAP_BYTES = 640_000L // <= 640 KB ARGB_8888
        private const val MAX_BG_CACHE_ENTRIES = 6

        private val bgBitmapCache = LruCache<String, Bitmap>(MAX_BG_CACHE_ENTRIES)
        private val chromeBitmapCache = LruCache<String, Bitmap>(32)

        fun buildBgCacheKey(
            targetW: Int,
            targetH: Int,
            config: WidgetConfig,
            needsBakedCorners: Boolean,
        ): String = listOf(
            "${targetW}x$targetH",
            config.backgroundType.key,
            config.activeBackgroundId.orEmpty(),
            config.gradientStartHex,
            config.gradientEndHex,
            config.solidColorHex,
            config.customImagePath.orEmpty(),
            "%.2f".format(java.util.Locale.US, config.backgroundAlpha),
            config.cornerRadiusDp,
            needsBakedCorners,
        ).joinToString("_")

        fun clearBgBitmapCache() {
            bgBitmapCache.evictAll()
            chromeBitmapCache.evictAll()
        }

        /**
         * Renders a vector drawable resource directly into an ARGB_8888 Bitmap so Glance
         * transmits self-contained pixels via ImageProvider(Bitmap), bypassing launcher
         * RemoteViews numeric R.drawable ID caching/shifting bugs across APK upgrades.
         */
        fun renderIconBitmap(
            context: Context,
            resId: Int,
            sizePx: Int,
        ): Bitmap {
            val safeSize = sizePx.coerceIn(18, 96)
            val key = "ico_${resId}_$safeSize"
            chromeBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

            val out = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
            val drawable = ResourcesCompat.getDrawable(context.resources, resId, context.theme)?.mutate()
            if (drawable != null) {
                val canvas = Canvas(out)
                drawable.setBounds(0, 0, safeSize, safeSize)
                drawable.draw(canvas)
            }
            chromeBitmapCache.put(key, out)
            return out
        }

        /**
         * Renders a single circular frosted-glass button chip with its icon baked in center,
         * avoiding nested RemoteViews background drawables that break on Flyme/MIUI launchers.
         */
        fun renderGlassIconChipBitmap(
            context: Context,
            iconResId: Int,
            chipSizePx: Int,
            iconSizePx: Int,
            density: Float,
            isGoldActive: Boolean,
        ): Bitmap {
            val safeChip = chipSizePx.coerceIn(32, 128)
            val safeIcon = iconSizePx.coerceIn(16, safeChip - 8)
            val key = "chip_${iconResId}_${safeChip}_${safeIcon}_$isGoldActive"
            chromeBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

            val out = Bitmap.createBitmap(safeChip, safeChip, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val center = safeChip / 2f
            val strokePx = (1.1f * density).coerceIn(1f, 3f)
            val radius = (center - strokePx / 2f).coerceAtLeast(1f)

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isGoldActive) 0x42FFD54F else 0x2BFFFFFF
            }
            canvas.drawCircle(center, center, radius, fillPaint)

            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = if (isGoldActive) 0xA6FFE082.toInt() else 0x52FFFFFF
            }
            canvas.drawCircle(center, center, radius, rimPaint)

            val drawable = ResourcesCompat.getDrawable(context.resources, iconResId, context.theme)?.mutate()
            if (drawable != null) {
                val left = ((safeChip - safeIcon) / 2f).roundToInt()
                val top = ((safeChip - safeIcon) / 2f).roundToInt()
                drawable.setBounds(left, top, left + safeIcon, top + safeIcon)
                drawable.draw(canvas)
            }

            chromeBitmapCache.put(key, out)
            return out
        }

        /**
         * Renders a crisp anti-aliased frosted glass pill capsule bitmap for the bottom
         * action bar, guaranteeing identical translucent glass styling on API 24-37 and
         * third-party launchers without XML shape drawables.
         */
        fun renderGlassPillBitmap(
            widthPx: Int,
            heightPx: Int,
            density: Float,
        ): Bitmap {
            val rawW = widthPx.coerceIn(64, 900)
            val rawH = heightPx.coerceIn(24, 140)
            val maxPixels = 36_000f
            val scale = if (rawW.toFloat() * rawH.toFloat() > maxPixels) {
                sqrt(maxPixels / (rawW.toFloat() * rawH.toFloat())).coerceIn(0.35f, 1f)
            } else {
                1f
            }
            val safeW = (rawW * scale).roundToInt().coerceAtLeast(32)
            val safeH = (rawH * scale).roundToInt().coerceAtLeast(16)
            val key = "pill_${safeW}x$safeH"
            chromeBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return it }

            val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val strokePx = (1.1f * density * scale).coerceIn(1f, 3f)
            val inset = strokePx / 2f
            val rect = RectF(inset, inset, safeW - inset, safeH - inset)
            val radius = (safeH - strokePx) / 2f

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    0f, 0f, 0f, safeH.toFloat(),
                    intArrayOf(0x30FFFFFF, 0x1EFFFFFF),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(rect, radius, radius, fillPaint)

            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                shader = LinearGradient(
                    0f, 0f, safeW.toFloat(), safeH.toFloat(),
                    intArrayOf(0x54FFFFFF, 0x26FFFFFF, 0x42FFFFFF),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(rect, radius, radius, rimPaint)

            chromeBitmapCache.put(key, out)
            return out
        }

        val COMPACT_SQUARE = DpSize(110.dp, 100.dp)
        val COMPACT_WIDE = DpSize(180.dp, 110.dp)
        val MEDIUM_STANDARD = DpSize(240.dp, 130.dp)
        val MEDIUM_WIDE = DpSize(300.dp, 145.dp)
        val EXPANDED_TALL = DpSize(240.dp, 220.dp)
        val EXPANDED_FULL = DpSize(310.dp, 260.dp)
        val EXPANDED_LARGE = DpSize(360.dp, 360.dp)

        /**
         * Renders all measured text sections (using exact StaticLayout + lineSpacingMultiplier + bundled fonts)
         * into a memory-bounded Bitmap so Glance displays true line spacing without RemoteViews bloat.
         */
        fun renderTextSectionsBitmap(fitResult: WidgetFitResult): Bitmap? {
            if (fitResult.sections.isEmpty()) return null
            val spec = fitResult.spec
            val logicalW = spec.availableWidthPx.coerceAtLeast(1)
            val logicalH = min(spec.fittedContentHeightPx, spec.availableContentHeightPx).coerceAtLeast(1)
            val rawBytes = logicalW.toLong() * logicalH.toLong() * 4L
            val scale = if (rawBytes > MAX_TEXT_BITMAP_BYTES) {
                sqrt(MAX_TEXT_BITMAP_BYTES.toDouble() / rawBytes.toDouble()).toFloat().coerceIn(0.25f, 1f)
            } else {
                1f
            }
            val bmpW = (logicalW * scale).roundToInt().coerceAtLeast(1)
            val bmpH = (logicalH * scale).roundToInt().coerceAtLeast(1)
            val out = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            if (scale < 0.999f) {
                canvas.scale(scale, scale)
            }
            var y = 0f
            for (sec in fitResult.sections) {
                y += sec.topSpacerPx
                if (y >= logicalH) break
                canvas.save()
                canvas.translate(0f, y)
                sec.layout.draw(canvas)
                canvas.restore()
                y += sec.layout.height
            }
            return out
        }

        /**
         * Draws a background bitmap sized proportionally to LocalSize (in px via displayMetrics),
         * bounded well under RemoteViews limits. Uses RGB_565 when opaque on API >= 31, and never bakes
         * rounded corners on API >= 31 (delegating to GlanceModifier.cornerRadius); on API < 31 bakes corners
         * at the exact final bitmap dimensions so ContentScale never crops them.
         */
        fun renderBackgroundBitmapForSize(
            context: Context,
            config: WidgetConfig,
            widgetSize: DpSize,
            sourcePhotoBitmap: Bitmap? = null,
            sdkInt: Int = Build.VERSION.SDK_INT,
        ): Bitmap {
            val dm = context.resources.displayMetrics
            val wDp = if (widgetSize.width.value.isFinite() && widgetSize.width.value > 0f) widgetSize.width.value else 250f
            val hDp = if (widgetSize.height.value.isFinite() && widgetSize.height.value > 0f) widgetSize.height.value else 130f
            val rawW = (wDp * dm.density).coerceAtLeast(1f)
            val rawH = (hDp * dm.density).coerceAtLeast(1f)
            val rawPixels = rawW * rawH
            val scale = if (rawPixels > MAX_BG_BITMAP_PIXELS) {
                sqrt(MAX_BG_BITMAP_PIXELS.toFloat() / rawPixels).coerceIn(0.15f, 1f)
            } else {
                1f
            }
            val targetW = (rawW * scale).roundToInt().coerceAtLeast(1)
            val targetH = (rawH * scale).roundToInt().coerceAtLeast(1)

            val needsBakedCorners = sdkInt < Build.VERSION_CODES.S
            val cacheKey = buildBgCacheKey(targetW, targetH, config, needsBakedCorners)
            val isPhotoBg = config.backgroundType == WidgetBackgroundType.SCENIC_TWILIGHT ||
                config.backgroundType == WidgetBackgroundType.SCENIC_DAWN ||
                config.backgroundType == WidgetBackgroundType.CUSTOM_IMAGE
            if (!isPhotoBg || sourcePhotoBitmap != null) {
                val cached = bgBitmapCache.get(cacheKey)
                if (cached != null && !cached.isRecycled) {
                    return cached
                }
            }

            val hasTransparency = config.backgroundAlpha < 0.99f
            val needsAlpha = needsBakedCorners || hasTransparency
            val bmpConfig = if (needsAlpha) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565

            val out = Bitmap.createBitmap(targetW, targetH, bmpConfig)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val alphaInt = if (hasTransparency) {
                (config.backgroundAlpha.coerceIn(0.35f, 1.0f) * 255).roundToInt().coerceIn(0, 255)
            } else {
                255
            }
            val dstRect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())
            val radiusPx = if (needsBakedCorners) {
                (config.cornerRadiusDp * dm.density * scale).coerceAtMost(min(targetW, targetH) / 2f)
            } else {
                0f
            }

            if (needsBakedCorners && radiusPx > 0f) {
                val clipPath = Path().apply {
                    addRoundRect(dstRect, radiusPx, radiusPx, Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
            }

            when (config.backgroundType) {
                WidgetBackgroundType.SOLID -> {
                    val base = config.solidColorHex.toInt()
                    paint.color = (alphaInt shl 24) or (base and 0x00FFFFFF)
                    canvas.drawRect(dstRect, paint)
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
                    canvas.drawRect(dstRect, paint)
                }
                WidgetBackgroundType.SCENIC_TWILIGHT,
                WidgetBackgroundType.SCENIC_DAWN,
                WidgetBackgroundType.CUSTOM_IMAGE -> {
                    if (sourcePhotoBitmap != null && !sourcePhotoBitmap.isRecycled) {
                        val srcRect = centerCropRect(
                            srcW = sourcePhotoBitmap.width,
                            srcH = sourcePhotoBitmap.height,
                            dstAspect = targetW.toFloat() / targetH.toFloat(),
                        )
                        paint.alpha = alphaInt
                        canvas.drawBitmap(sourcePhotoBitmap, srcRect, dstRect, paint)
                        val scrimPaint = Paint().apply {
                            shader = LinearGradient(
                                0f, 0f, 0f, targetH.toFloat(),
                                0x3D071F19.toInt(),
                                0x94051512.toInt(),
                                Shader.TileMode.CLAMP,
                            )
                        }
                        canvas.drawRect(dstRect, scrimPaint)
                    } else {
                        paint.shader = LinearGradient(
                            0f, 0f, targetW.toFloat(), targetH.toFloat(),
                            intArrayOf(
                                (alphaInt shl 24) or 0x000A3D31,
                                (alphaInt shl 24) or 0x00114E40,
                                (alphaInt shl 24) or 0x0009262E,
                            ),
                            null,
                            Shader.TileMode.CLAMP,
                        )
                        canvas.drawRect(dstRect, paint)
                    }
                }
            }

            // Frosted Glassmorphism layer: subtle diagonal specular sheen, top-right ambient orb,
            // minimalist Islamic crescent watermark, and luminous hairline inner rim.
            drawGlassSurfaceOverlay(
                canvas = canvas,
                dstRect = dstRect,
                targetW = targetW.toFloat(),
                targetH = targetH.toFloat(),
                cornerRadiusPx = radiusPx,
                densityScaled = dm.density * scale,
            )

            if (!isPhotoBg || sourcePhotoBitmap != null) {
                bgBitmapCache.put(cacheKey, out)
            }
            return out
        }

        private fun drawGlassSurfaceOverlay(
            canvas: Canvas,
            dstRect: RectF,
            targetW: Float,
            targetH: Float,
            cornerRadiusPx: Float,
            densityScaled: Float,
        ) {
            // 1. Diagonal translucent specular light sheen (glass refraction feel)
            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, targetW, targetH,
                    intArrayOf(0x22FFFFFF, 0x06FFFFFF, 0x00FFFFFF, 0x1A000000),
                    floatArrayOf(0f, 0.35f, 0.65f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(dstRect, sheenPaint)

            // 2. Soft ambient light orb in upper-right corner
            val orbRadius = max(targetW, targetH) * 0.48f
            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    targetW * 0.88f,
                    targetH * 0.14f,
                    orbRadius.coerceAtLeast(1f),
                    intArrayOf(0x1EFFFFFF, 0x0AFFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(dstRect, orbPaint)

            // 3. Minimalist geometric arch / crescent watermark (calm-tech low opacity)
            val wmRadius = min(targetW, targetH) * 0.28f
            val wmCx = targetW * 0.88f
            val wmCy = targetH * 0.24f
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (1.2f * densityScaled).coerceAtLeast(1f)
                color = 0x13FFFFFF
            }
            canvas.drawCircle(wmCx, wmCy, wmRadius, wmPaint)
            canvas.drawCircle(wmCx - wmRadius * 0.24f, wmCy - wmRadius * 0.14f, wmRadius * 0.82f, wmPaint)

            // 4. Delicate luminous inner glass rim border
            val strokePx = (1.25f * densityScaled).coerceAtLeast(1f)
            val inset = strokePx / 2f
            val borderRect = RectF(inset, inset, targetW - inset, targetH - inset)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                shader = LinearGradient(
                    0f, 0f, targetW, targetH,
                    intArrayOf(0x47FFFFFF, 0x18FFFFFF, 0x14FFFFFF, 0x2EFFFFFF),
                    floatArrayOf(0f, 0.4f, 0.7f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            if (cornerRadiusPx > 0f) {
                canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
            } else {
                canvas.drawRect(borderRect, borderPaint)
            }
        }

        private fun centerCropRect(srcW: Int, srcH: Int, dstAspect: Float): Rect {
            if (srcW <= 0 || srcH <= 0 || dstAspect <= 0f) return Rect(0, 0, max(1, srcW), max(1, srcH))
            val srcAspect = srcW.toFloat() / srcH.toFloat()
            return if (srcAspect > dstAspect) {
                val cropW = (srcH * dstAspect).roundToInt().coerceIn(1, srcW)
                val left = (srcW - cropW) / 2
                Rect(left, 0, left + cropW, srcH)
            } else {
                val cropH = (srcW / dstAspect).roundToInt().coerceIn(1, srcH)
                val top = (srcH - cropH) / 2
                Rect(0, top, srcW, top + cropH)
            }
        }
    }

    // SizeMode.Exact ensures LocalSize.current reflects the launcher's exact resized dimensions on every resize
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AdaptiveDuaApplication
        val config = app.prefsRepository.getWidgetConfigSnapshot()
        val voiceSettings = app.prefsRepository.getVoiceSettingsSnapshot()
        val recommendation = app.recommendationRepository.getOrComputeCurrentDua(
            forceRefresh = false,
            allowAiCall = false,
        )
        val dua = recommendation?.dua
        val latestReaction = dua?.let { app.duaRepository.getLatestReactionForDua(it.id) }
        val nextRotationAt = app.prefsRepository.getNextRotationAtSnapshot().let { saved ->
            if (saved > 0L) saved else {
                val last = app.prefsRepository.getLastRotationAtSnapshot()
                val base = if (last > 0L) last else System.currentTimeMillis()
                base + config.refreshIntervalMinutes.coerceIn(15, 1440) * 60_000L
            }
        }
        val sourcePhotoBitmap = withContext(Dispatchers.IO) {
            if (config.backgroundType == WidgetBackgroundType.SCENIC_TWILIGHT ||
                config.backgroundType == WidgetBackgroundType.SCENIC_DAWN ||
                config.backgroundType == WidgetBackgroundType.CUSTOM_IMAGE
            ) {
                decodeBoundedSourceBitmap(context, config, 720, 480)
            } else {
                null
            }
        }

        val playingDuaId = app.playbackManager.state.value.let { pState ->
            if (pState.status == com.example.audio.PlaybackStatus.PLAYING || pState.status == com.example.audio.PlaybackStatus.BUFFERING) {
                pState.activeDuaId
            } else {
                null
            }
        }

        val manualPinnedId = app.prefsRepository.getManualPinnedDuaIdSnapshot()
        val isSpecificDuaPinned = dua != null && manualPinnedId == dua.id
        val isManualLocked = config.backgroundMode == BackgroundUpdateMode.MANUAL || manualPinnedId != null
        val manualLockLabel = if (manualPinnedId != null) "পিন করা আছে • আনপিন" else "ম্যানুয়াল মোড"

        provideContent {
            WidgetCardContent(
                dua = dua,
                config = config,
                latestReaction = latestReaction,
                sourcePhotoBitmap = sourcePhotoBitmap,
                nextRotationAtMs = nextRotationAt,
                playingDuaId = playingDuaId,
                useAiVoiceFallback = voiceSettings.useAiVoiceFallback,
                isManualLocked = isManualLocked,
                isSpecificDuaPinned = isSpecificDuaPinned,
                manualLockLabel = manualLockLabel,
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
        sourcePhotoBitmap: Bitmap?,
        nextRotationAtMs: Long = 0L,
        playingDuaId: String? = null,
        useAiVoiceFallback: Boolean = true,
        isManualLocked: Boolean = false,
        isSpecificDuaPinned: Boolean = false,
        manualLockLabel: String = "পিন করা আছে • আনপিন",
    ) {
        val context = LocalContext.current
        val size = LocalSize.current
        val fitResult = remember(size, config, dua) {
            WidgetTextFitter.fit(context, size, config, dua)
        }
        val spec = fitResult.spec
        val isCompact = spec.tier == ResponsiveWidgetTier.COMPACT

        val bgBitmap = remember(size, config, sourcePhotoBitmap) {
            renderBackgroundBitmapForSize(context, config, size, sourcePhotoBitmap)
        }
        val textBitmap = remember(fitResult) {
            if (dua != null) renderTextSectionsBitmap(fitResult) else null
        }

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
        val horizontalGlanceAlignment = when (config.textAlign) {
            WidgetTextAlign.START -> Alignment.Horizontal.Start
            WidgetTextAlign.CENTER -> Alignment.Horizontal.CenterHorizontally
            WidgetTextAlign.END -> Alignment.Horizontal.End
        }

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
            Image(
                provider = ImageProvider(bgBitmap),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(
                        horizontal = spec.horizontalPaddingDp.dp,
                        vertical = spec.verticalPaddingDp.dp,
                    ),
                verticalAlignment = Alignment.Vertical.Top,
                horizontalAlignment = horizontalGlanceAlignment,
            ) {
                if (dua == null) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .clickable(actionStartActivity<MainActivity>()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "যাচাইকৃত দোয়া লোড করুন",
                            style = TextStyle(
                                color = ColorProvider(textColor),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                } else {
                    val openFullDuaAction = actionStartActivity<MainActivity>(
                        actionParametersOf(WidgetActionParams.KEY_OPEN_DUA_ID to dua.id),
                    )

                    val params = actionParametersOf(WidgetActionParams.KEY_DUA_ID to dua.id)
                    val density = context.resources.displayMetrics.density
                    val headerBtnSize = if (isCompact) 22.dp else 26.dp
                    val headerBtnPx = (headerBtnSize.value * density).roundToInt()
                    val headerIconPx = ((if (isCompact) 12f else 14f) * density).roundToInt()
                    val domeIconDp = if (isCompact) 11.dp else 13.dp
                    val domeIconPx = (domeIconDp.value * density).roundToInt()

                    // 1. Modern "Card & Pill" Header Row using pure Color pills & self-contained Bitmaps
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Vertical.CenterVertically,
                    ) {
                        if (config.showTitle) {
                            Row(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .background(Color(0x2BFFFFFF))
                                    .let { mod ->
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            mod.cornerRadius(50.dp)
                                        } else {
                                            mod
                                        }
                                    }
                                    .padding(
                                        horizontal = if (isCompact) 6.dp else 8.dp,
                                        vertical = if (isCompact) 2.dp else 3.dp,
                                    )
                                    .clickable(openFullDuaAction),
                                verticalAlignment = Alignment.Vertical.CenterVertically,
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        renderIconBitmap(context, R.drawable.ic_widget_dome, domeIconPx),
                                    ),
                                    contentDescription = null,
                                    modifier = GlanceModifier.size(domeIconDp),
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
                            }
                            Spacer(modifier = GlanceModifier.width(6.dp))
                        } else {
                            Spacer(modifier = GlanceModifier.defaultWeight())
                        }

                        if (spec.showDecorativeMoon) {
                            val moonPx = (13f * density).roundToInt()
                            Image(
                                provider = ImageProvider(
                                    renderIconBitmap(context, R.drawable.ic_widget_moon, moonPx),
                                ),
                                contentDescription = null,
                                modifier = GlanceModifier.size(13.dp),
                            )
                            Spacer(modifier = GlanceModifier.width(5.dp))
                        }

                        // Pin / Unpin toggle button baked as a single frosted circular Bitmap
                        val pinChipBitmap = remember(isSpecificDuaPinned, headerBtnPx, headerIconPx) {
                            renderGlassIconChipBitmap(
                                context = context,
                                iconResId = if (isSpecificDuaPinned) R.drawable.ic_widget_pin_filled else R.drawable.ic_widget_pin,
                                chipSizePx = headerBtnPx,
                                iconSizePx = headerIconPx,
                                density = density,
                                isGoldActive = isSpecificDuaPinned,
                            )
                        }
                        Box(
                            modifier = GlanceModifier
                                .size(headerBtnSize)
                                .clickable(actionRunCallback<TogglePinDuaWidgetAction>(params)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(pinChipBitmap),
                                contentDescription = if (isSpecificDuaPinned) "আনপিন করুন" else "পিন করুন",
                                modifier = GlanceModifier.size(headerBtnSize),
                            )
                        }

                        Spacer(modifier = GlanceModifier.width(5.dp))

                        // Circular frosted Refresh / Shuffle button baked as a single Bitmap
                        val refreshChipBitmap = remember(headerBtnPx, headerIconPx) {
                            renderGlassIconChipBitmap(
                                context = context,
                                iconResId = R.drawable.ic_widget_refresh,
                                chipSizePx = headerBtnPx,
                                iconSizePx = headerIconPx,
                                density = density,
                                isGoldActive = false,
                            )
                        }
                        Box(
                            modifier = GlanceModifier
                                .size(headerBtnSize)
                                .clickable(actionRunCallback<RefreshWidgetAction>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                provider = ImageProvider(refreshChipBitmap),
                                contentDescription = "নতুন দোয়া",
                                modifier = GlanceModifier.size(headerBtnSize),
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(2.dp))

                    // 2. Main Dua Content — Top-aligned so any overflow only clips at the bottom, never pushing controls
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .clickable(openFullDuaAction),
                        verticalAlignment = Alignment.Vertical.Top,
                        horizontalAlignment = horizontalGlanceAlignment,
                    ) {
                        if (textBitmap != null) {
                            val displayHeightDp = min(
                                spec.fittedContentHeightDp,
                                spec.availableContentHeightDp,
                            ).coerceAtLeast(1f)
                            Image(
                                provider = ImageProvider(textBitmap),
                                contentDescription = fitResult.accessibleText,
                                contentScale = ContentScale.FillBounds,
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .height(displayHeightDp.dp),
                            )
                        } else {
                            // Fallback native Glance Text with measured maxLines (never needed + 1)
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
                                        fontSize = spec.pronunciationFontSizeSp.sp,
                                        fontWeight = FontWeight.Normal,
                                        fontFamily = glanceFontFamily,
                                        fontStyle = glanceFontStyle,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = spec.pronunciationMaxLines,
                                )
                            }

                            val (bnText, _) = dua.effectiveBengaliMeaning()
                            val (enText, _) = dua.effectiveEnglishTranslation()

                            if (spec.showBengaliMeaning) {
                                Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = bnText.ifBlank { "বাংলা অনুবাদ অনুপলব্ধ" },
                                    style = TextStyle(
                                        color = ColorProvider(if (bnText.isNotBlank()) secondaryTextColor else textColor.copy(alpha = 0.7f)),
                                        fontSize = spec.bodyFontSizeSp.sp,
                                        fontWeight = glanceWeight,
                                        fontFamily = glanceFontFamily,
                                        fontStyle = glanceFontStyle,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = spec.bengaliMaxLines,
                                )
                            }

                            if (spec.showEnglish) {
                                Spacer(modifier = GlanceModifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = enText.ifBlank { "English translation unavailable" },
                                    style = TextStyle(
                                        color = ColorProvider(if (enText.isNotBlank()) secondaryTextColor else textColor.copy(alpha = 0.7f)),
                                        fontSize = spec.englishFontSizeSp.sp,
                                        fontWeight = glanceWeight,
                                        fontFamily = glanceFontFamily,
                                        fontStyle = glanceFontStyle,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = spec.englishMaxLines,
                                )
                            }

                            if (spec.showAiNotice) {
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

                            if (spec.showSourceReference) {
                                Spacer(modifier = GlanceModifier.height(1.dp))
                                Text(
                                    text = dua.sourceReference,
                                    style = TextStyle(
                                        color = ColorProvider(textColor.copy(alpha = 0.72f)),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = glanceTextAlign,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // 3. FIXED single-line overflow prompt OUTSIDE the clipped content area
                    if (spec.isContentOverflowing) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Box(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height((spec.overflowRowHeightDp - 2f).coerceAtLeast(13f).dp)
                                .clickable(openFullDuaAction),
                            contentAlignment = when (config.textAlign) {
                                WidgetTextAlign.START -> Alignment.CenterStart
                                WidgetTextAlign.CENTER -> Alignment.Center
                                WidgetTextAlign.END -> Alignment.CenterEnd
                            },
                        ) {
                            Text(
                                text = "সম্পূর্ণ দোয়া দেখুন ↗",
                                style = TextStyle(
                                    color = ColorProvider(textColor),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = glanceFontFamily,
                                    textAlign = glanceTextAlign,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    // 3b. Optional Countdown Footer (hidden automatically on 2x2 COMPACT tier)
                    if (spec.showCountdownRow) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        val nowMs = System.currentTimeMillis()
                        val remainingMs = nextRotationAtMs - nowMs
                        val countdownColor = textColor.copy(alpha = 0.80f)
                        val countdownArgb = android.graphics.Color.argb(
                            (0.82f * 255).roundToInt(),
                            android.graphics.Color.red(config.textColorHex.toInt()),
                            android.graphics.Color.green(config.textColorHex.toInt()),
                            android.graphics.Color.blue(config.textColorHex.toInt()),
                        )
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(spec.countdownRowHeightDp.dp),
                            verticalAlignment = Alignment.Vertical.CenterVertically,
                            horizontalAlignment = horizontalGlanceAlignment,
                        ) {
                            if (isManualLocked) {
                                Row(
                                    modifier = GlanceModifier
                                        .background(
                                            if (isSpecificDuaPinned) Color(0x3DFFCC33)
                                            else Color(0x28FFFFFF),
                                        )
                                        .let { mod ->
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                mod.cornerRadius(50.dp)
                                            } else {
                                                mod
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 1.dp)
                                        .let { mod ->
                                            if (isSpecificDuaPinned) {
                                                mod.clickable(actionRunCallback<TogglePinDuaWidgetAction>(params))
                                            } else {
                                                mod
                                            }
                                        },
                                    verticalAlignment = Alignment.Vertical.CenterVertically,
                                ) {
                                    if (isSpecificDuaPinned) {
                                        val pinSmPx = (9f * density).roundToInt()
                                        Image(
                                            provider = ImageProvider(
                                                renderIconBitmap(context, R.drawable.ic_widget_pin_filled, pinSmPx),
                                            ),
                                            contentDescription = null,
                                            modifier = GlanceModifier.size(9.dp),
                                        )
                                        Spacer(modifier = GlanceModifier.width(3.dp))
                                    }
                                    Text(
                                        text = manualLockLabel,
                                        style = TextStyle(
                                            color = ColorProvider(
                                                if (isSpecificDuaPinned) Color(0xFFFFE082) else countdownColor,
                                            ),
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = glanceFontFamily,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                Text(
                                    text = "পরবর্তী দোয়া • ",
                                    style = TextStyle(
                                        color = ColorProvider(countdownColor),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Normal,
                                        fontFamily = glanceFontFamily,
                                    ),
                                    maxLines = 1,
                                )
                                if (remainingMs > 0L) {
                                    val chronometerViews = RemoteViews(
                                        context.packageName,
                                        R.layout.widget_countdown_chronometer,
                                    ).apply {
                                        setChronometerCountDown(R.id.widget_countdown_chronometer, true)
                                        setChronometer(
                                            R.id.widget_countdown_chronometer,
                                            SystemClock.elapsedRealtime() + remainingMs,
                                            "%s",
                                            true,
                                        )
                                        setTextColor(R.id.widget_countdown_chronometer, countdownArgb)
                                    }
                                    AndroidRemoteViews(remoteViews = chronometerViews)
                                } else {
                                    Text(
                                        text = "শীঘ্রই বদলাবে",
                                        style = TextStyle(
                                            color = ColorProvider(countdownColor),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = glanceFontFamily,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(2.dp))

                    // 4. Floating Frosted Glass Pill Action Bar — rendered as crisp Bitmap + Bitmap icons
                    val isLiked = latestReaction == FeedbackActionType.LIKE
                    val isDisliked = latestReaction == FeedbackActionType.DISLIKE
                    val iconSize = if (isCompact) 13.dp else 15.dp
                    val iconPx = (iconSize.value * density).roundToInt()
                    val badgePx = (10f * density).roundToInt()
                    val barHeight = spec.bottomBarHeightDp.dp
                    val barHeightPx = (spec.bottomBarHeightDp * density).roundToInt()
                    val pillBgBitmap = remember(spec.availableWidthPx, barHeightPx, density) {
                        renderGlassPillBitmap(
                            widthPx = spec.availableWidthPx.coerceAtLeast(120),
                            heightPx = barHeightPx.coerceAtLeast(28),
                            density = density,
                        )
                    }

                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(barHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(pillBgBitmap),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = GlanceModifier.fillMaxSize(),
                        )
                        Row(
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .padding(horizontal = if (isCompact) 4.dp else 6.dp),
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
                                        renderIconBitmap(
                                            context,
                                            if (isLiked) R.drawable.ic_widget_thumb_up_filled
                                            else R.drawable.ic_widget_thumb_up,
                                            iconPx,
                                        ),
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
                                        renderIconBitmap(
                                            context,
                                            if (isDisliked) R.drawable.ic_widget_thumb_down_filled
                                            else R.drawable.ic_widget_thumb_down,
                                            iconPx,
                                        ),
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
                                        renderIconBitmap(
                                            context,
                                            if (dua.isFavorite) R.drawable.ic_widget_heart_filled
                                            else R.drawable.ic_widget_heart_outline,
                                            iconPx,
                                        ),
                                    ),
                                    contentDescription = "প্রিয়",
                                    modifier = GlanceModifier.size(iconSize),
                                )
                            }
                            if (spec.showAudioButton) {
                                val isPlayingThis = playingDuaId == dua.id
                                val audioType = dua.effectiveAudioType(useAiVoiceFallback)
                                Row(
                                    modifier = GlanceModifier
                                        .defaultWeight()
                                        .height(barHeight)
                                        .clickable(actionRunCallback<ToggleDuaAudioWidgetAction>(params)),
                                    horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
                                    verticalAlignment = Alignment.Vertical.CenterVertically,
                                ) {
                                    Image(
                                        provider = ImageProvider(
                                            renderIconBitmap(
                                                context,
                                                if (isPlayingThis) R.drawable.ic_widget_stop
                                                else R.drawable.ic_widget_play,
                                                iconPx,
                                            ),
                                        ),
                                        contentDescription = if (isPlayingThis) "অডিও বন্ধ করুন" else "অডিও চালান",
                                        modifier = GlanceModifier.size(iconSize),
                                    )
                                    if (audioType != DuaAudioType.NONE) {
                                        Spacer(modifier = GlanceModifier.width(2.dp))
                                        Image(
                                            provider = ImageProvider(
                                                renderIconBitmap(
                                                    context,
                                                    if (audioType == DuaAudioType.REAL) R.drawable.ic_widget_real_voice
                                                    else R.drawable.ic_widget_ai_voice,
                                                    badgePx,
                                                ),
                                            ),
                                            contentDescription = audioType.labelBn,
                                            modifier = GlanceModifier.size(10.dp),
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(barHeight)
                                    .clickable(openFullDuaAction),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    provider = ImageProvider(
                                        renderIconBitmap(context, R.drawable.ic_widget_more, iconPx),
                                    ),
                                    contentDescription = "সম্পূর্ণ দোয়া দেখুন",
                                    modifier = GlanceModifier.size(iconSize),
                                )
                            }
                        }
                    }
                }
            }
        }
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

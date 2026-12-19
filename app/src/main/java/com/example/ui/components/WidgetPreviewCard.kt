package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle as ComposeTextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetTextAlign
import com.example.ui.theme.CARD_FADE_SPEC
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.theme.WidgetBlue
import com.example.ui.theme.WidgetNavy
import com.example.ui.theme.WidgetPurple
import com.example.ui.theme.fontFamilyForKey
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.widget.ResponsiveWidgetTier
import com.example.widget.WidgetTextFitter
import java.io.File

@Composable
fun HomeRecommendedDuaCard(
    dua: DuaEntity?,
    config: WidgetConfig,
    activePage: Int,
    reason: String,
    onNextPage: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val textColor = Color(config.textColorHex.toInt())
    val selectedFont = fontFamilyForKey(config.fontFamily)
    val bodyStyle = if (config.isItalic) FontStyle.Italic else FontStyle.Normal
    val bodyWeight = when (config.fontWeight) {
        WidgetFontWeight.NORMAL -> FontWeight.Normal
        WidgetFontWeight.MEDIUM -> FontWeight.Medium
        WidgetFontWeight.BOLD -> FontWeight.Bold
    }
    val animationsEnabled = rememberAnimationsEnabled()
    val cardInteractionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onOpenDetails,
        enabled = dua != null,
        interactionSource = cardInteractionSource,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 188.dp)
            .pressScale(animationsEnabled, cardInteractionSource)
            .testTag("home_recommended_dua_card"),
        shape = shape,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        color = WidgetNavy,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            WidgetCardBackgroundLayer(config = config, modifier = Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_widget_moon),
                            contentDescription = null,
                            tint = textColor.copy(alpha = 0.9f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "এখনকার দোয়া",
                            color = textColor.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = selectedFont,
                        )
                    }

                    IconButton(
                        onClick = onNextPage,
                        modifier = Modifier.testTag("home_card_cycle_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "পরবর্তী তথ্য দেখুন",
                                tint = textColor,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                AnimatedContent(
                    targetState = dua to (activePage % 3),
                    transitionSpec = {
                        if (animationsEnabled) {
                            fadeIn(animationSpec = CARD_FADE_SPEC) togetherWith
                                fadeOut(animationSpec = CARD_FADE_SPEC)
                        } else {
                            EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    contentKey = { (targetDua, targetPage) -> "${targetDua?.id}_$targetPage" },
                    label = "home_recommended_dua_fade",
                ) { (targetDua, page) ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (targetDua == null) {
                            Text(
                                text = "কোনো যাচাইকৃত দোয়া পাওয়া যায়নি",
                                color = textColor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 26.dp),
                            )
                        } else {
                            when (page) {
                                0 -> {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = targetDua.arabicText,
                                            color = textColor,
                                            fontFamily = NotoNaskhArabicFontFamily,
                                            fontSize = config.arabicTextSizeSp.coerceIn(18f, 28f).sp,
                                            lineHeight = (config.arabicTextSizeSp.coerceIn(18f, 28f) * config.lineSpacingMultiplier * 1.12f).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = targetDua.titleBn,
                                        color = textColor.copy(alpha = 0.88f),
                                        fontFamily = selectedFont,
                                        fontStyle = bodyStyle,
                                        fontSize = 14.sp,
                                        fontWeight = bodyWeight,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                1 -> {
                                    val displayPron = targetDua.primaryDisplayPronunciation()
                                    if (displayPron.isNotBlank()) {
                                        Text(
                                            text = displayPron,
                                            color = textColor.copy(alpha = 0.85f),
                                            fontFamily = selectedFont,
                                            fontStyle = bodyStyle,
                                            fontSize = 13.sp,
                                            lineHeight = (13f * config.lineSpacingMultiplier).sp,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    val (bnText, bnIsAi) = targetDua.effectiveBengaliMeaning()
                                    val (enText, enIsAi) = targetDua.effectiveEnglishTranslation()
                                    val (displayMeaning, isAi) = if (bnText.isNotBlank()) bnText to bnIsAi else enText to enIsAi
                                    Text(
                                        text = displayMeaning.ifBlank { "অনুবাদ উপলব্ধ নেই" },
                                        color = textColor,
                                        fontFamily = if (bnText.isNotBlank()) selectedFont else fontFamilyForKey("Inter"),
                                        fontStyle = bodyStyle,
                                        fontSize = config.textSizeSp.coerceIn(12f, 18f).sp,
                                        lineHeight = (config.textSizeSp.coerceIn(12f, 18f) * config.lineSpacingMultiplier).sp,
                                        fontWeight = bodyWeight,
                                        textAlign = TextAlign.Center,
                                    )
                                    if (isAi) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "✦ AI অনুবাদ (যাচাইকৃত নয়)",
                                            color = textColor.copy(alpha = 0.78f),
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                    } else if (!targetDua.hasApprovedBengaliTranslation && enText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "বাংলা অনুবাদ অনুপলব্ধ (ইংরেজি অনুবাদ)",
                                            color = textColor.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                                else -> {
                                    val (enText, enIsAi) = targetDua.effectiveEnglishTranslation()
                                    if (enText.isNotBlank()) {
                                        Text(
                                            text = enText,
                                            color = textColor,
                                            fontFamily = fontFamilyForKey("Inter"),
                                            fontStyle = bodyStyle,
                                            fontSize = 14.sp,
                                            lineHeight = (14f * config.lineSpacingMultiplier).sp,
                                            textAlign = TextAlign.Center,
                                        )
                                        if (enIsAi) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "✦ AI-generated translation",
                                                color = textColor.copy(alpha = 0.78f),
                                                fontFamily = fontFamilyForKey("Inter"),
                                                fontSize = 11.sp,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    Text(
                                        text = "${targetDua.sourceReference} • ${reason.ifBlank { targetDua.category }}",
                                        color = textColor.copy(alpha = 0.78f),
                                        fontFamily = fontFamilyForKey("Inter"),
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun LiveWidgetPreviewCard(
    dua: DuaEntity?,
    config: WidgetConfig,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val textColor = Color(config.textColorHex.toInt())
    val selectedFont = fontFamilyForKey(config.fontFamily)

    val weight = when (config.fontWeight) {
        WidgetFontWeight.NORMAL -> FontWeight.Normal
        WidgetFontWeight.MEDIUM -> FontWeight.Medium
        WidgetFontWeight.BOLD -> FontWeight.Bold
    }
    val fontStyle = if (config.isItalic) FontStyle.Italic else FontStyle.Normal
    val align = when (config.textAlign) {
        WidgetTextAlign.START -> TextAlign.Start
        WidgetTextAlign.CENTER -> TextAlign.Center
        WidgetTextAlign.END -> TextAlign.End
    }
    val horizontalAlign = when (config.textAlign) {
        WidgetTextAlign.START -> Alignment.Start
        WidgetTextAlign.CENTER -> Alignment.CenterHorizontally
        WidgetTextAlign.END -> Alignment.End
    }

    val context = LocalContext.current

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val previewWidth = maxWidth.coerceIn(220.dp, 360.dp)
        val previewHeight = 210.dp
        val fitResult = remember(context, previewWidth, previewHeight, config, dua) {
            WidgetTextFitter.fit(context, DpSize(previewWidth, previewHeight), config, dua)
        }
        val spec = fitResult.spec

        @Suppress("DEPRECATION")
        val includePadPlatformStyle = PlatformTextStyle(includeFontPadding = true)

        Surface(
            modifier = Modifier
                .width(previewWidth)
                .height(previewHeight)
                .testTag("live_widget_preview_card"),
            shape = shape,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            color = WidgetNavy,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                WidgetCardBackgroundLayer(config = config, modifier = Modifier.matchParentSize())

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = spec.horizontalPaddingDp.dp,
                            vertical = spec.verticalPaddingDp.dp,
                        ),
                    horizontalAlignment = horizontalAlign,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spec.headerHeightDp.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (config.showTitle && dua != null) {
                            Text(
                                text = dua.titleBn,
                                color = textColor.copy(alpha = 0.85f),
                                fontFamily = selectedFont,
                                fontStyle = fontStyle,
                                fontSize = spec.titleFontSizeSp.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        } else {
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (spec.showDecorativeMoon) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_widget_moon),
                                    contentDescription = null,
                                    tint = textColor.copy(alpha = 0.9f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(if (spec.tier == ResponsiveWidgetTier.COMPACT) 13.dp else 16.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    // Content area: top-aligned & strictly bounded, matching Glance widget
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds(),
                        verticalArrangement = Arrangement.Top,
                        horizontalAlignment = horizontalAlign,
                    ) {
                        if (dua != null) {
                            if (spec.showArabic && dua.arabicText.isNotBlank()) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = dua.arabicText,
                                        color = textColor,
                                        style = ComposeTextStyle(
                                            fontFamily = NotoNaskhArabicFontFamily,
                                            fontSize = spec.arabicFontSizeSp.sp,
                                            lineHeight = (spec.arabicFontSizeSp * spec.lineSpacingMultiplier).sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = align,
                                            platformStyle = includePadPlatformStyle,
                                        ),
                                        maxLines = spec.arabicMaxLines,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            val displayPron = dua.primaryDisplayPronunciation()
                            if (spec.showPronunciation && displayPron.isNotBlank()) {
                                Spacer(modifier = Modifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = displayPron,
                                    color = textColor.copy(alpha = 0.84f),
                                    style = ComposeTextStyle(
                                        fontFamily = selectedFont,
                                        fontStyle = fontStyle,
                                        fontSize = spec.pronunciationFontSizeSp.sp,
                                        lineHeight = (spec.pronunciationFontSizeSp * spec.lineSpacingMultiplier).sp,
                                        textAlign = align,
                                        platformStyle = includePadPlatformStyle,
                                    ),
                                    maxLines = spec.pronunciationMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            val (bnText, _) = dua.effectiveBengaliMeaning()
                            val (enText, _) = dua.effectiveEnglishTranslation()

                            if (spec.showBengaliMeaning) {
                                val meaningText = bnText.ifBlank { "বাংলা অনুবাদ অনুপলব্ধ" }
                                Spacer(modifier = Modifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = meaningText,
                                    color = textColor.copy(alpha = if (bnText.isNotBlank()) 0.90f else 0.72f),
                                    style = ComposeTextStyle(
                                        fontFamily = selectedFont,
                                        fontStyle = fontStyle,
                                        fontSize = spec.bodyFontSizeSp.sp,
                                        lineHeight = (spec.bodyFontSizeSp * spec.lineSpacingMultiplier).sp,
                                        fontWeight = weight,
                                        textAlign = align,
                                        platformStyle = includePadPlatformStyle,
                                    ),
                                    maxLines = spec.bengaliMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (spec.showEnglish) {
                                val engDisplay = enText.ifBlank { "English translation unavailable" }
                                Spacer(modifier = Modifier.height(spec.sectionSpacingDp.dp))
                                Text(
                                    text = engDisplay,
                                    color = textColor.copy(alpha = if (enText.isNotBlank()) 0.86f else 0.72f),
                                    style = ComposeTextStyle(
                                        fontFamily = if (config.fontFamily in listOf("Serif", "Monospace", "Cursive")) selectedFont else fontFamilyForKey("Inter"),
                                        fontStyle = fontStyle,
                                        fontSize = spec.englishFontSizeSp.sp,
                                        lineHeight = (spec.englishFontSizeSp * spec.lineSpacingMultiplier).sp,
                                        fontWeight = weight,
                                        textAlign = align,
                                        platformStyle = includePadPlatformStyle,
                                    ),
                                    maxLines = spec.englishMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (spec.showAiNotice) {
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = "✦ AI অনুবাদ",
                                    color = textColor.copy(alpha = 0.78f),
                                    fontSize = 8.5.sp,
                                    textAlign = align,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (spec.showSourceReference) {
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = dua.sourceReference,
                                    color = textColor.copy(alpha = 0.72f),
                                    fontFamily = fontFamilyForKey("Inter"),
                                    fontSize = 9.sp,
                                    textAlign = align,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    // Fixed overflow prompt OUTSIDE clipped content column
                    if (spec.isContentOverflowing && dua != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "সম্পূর্ণ দোয়া দেখুন ↗",
                            color = textColor,
                            fontFamily = selectedFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            textAlign = align,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((spec.overflowRowHeightDp - 2f).coerceAtLeast(13f).dp),
                        )
                    }

                    if (spec.showCountdownRow) {
                        Spacer(modifier = Modifier.height(2.dp))
                        val previewMinutes = config.refreshIntervalMinutes.coerceIn(15, 1440)
                        Text(
                            text = "পরবর্তী দোয়া ~ ${previewMinutes}:00",
                            color = textColor.copy(alpha = 0.80f),
                            fontFamily = selectedFont,
                            fontSize = 9.sp,
                            textAlign = align,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(spec.countdownRowHeightDp.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    if (spec.showBottomActions) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(spec.bottomBarHeightDp.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (spec.showLikeDislikeControls) {
                                Icon(Icons.Outlined.ThumbUp, contentDescription = null, tint = textColor.copy(alpha = 0.82f), modifier = Modifier.size(14.dp))
                                Icon(Icons.Outlined.ThumbDown, contentDescription = null, tint = textColor.copy(alpha = 0.82f), modifier = Modifier.size(14.dp))
                            }
                            Icon(
                                if (dua?.isFavorite == true) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                                tint = textColor.copy(alpha = 0.82f),
                                modifier = Modifier.size(14.dp),
                            )
                            Icon(Icons.Outlined.MoreHoriz, contentDescription = null, tint = textColor.copy(alpha = 0.82f), modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WidgetCardBackgroundLayer(
    config: WidgetConfig,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.alpha(config.backgroundAlpha.coerceIn(0.35f, 1f))) {
        when (config.backgroundType) {
            WidgetBackgroundType.SOLID -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(config.solidColorHex.toInt())),
                )
            }
            WidgetBackgroundType.GRADIENT -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(config.gradientStartHex.toInt()),
                                    Color(config.gradientEndHex.toInt()),
                                ),
                            ),
                        ),
                )
            }
            WidgetBackgroundType.SCENIC_DAWN -> {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_mosque_dawn),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    WidgetNavy.copy(alpha = 0.52f),
                                    WidgetBlue.copy(alpha = 0.68f),
                                ),
                            ),
                        ),
                )
            }
            WidgetBackgroundType.CUSTOM_IMAGE -> {
                val file = config.customImagePath?.let { File(it) }
                if (file != null && file.exists()) {
                    AsyncImage(
                        model = file,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_widget_twilight),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.36f)),
                )
            }
            WidgetBackgroundType.SCENIC_TWILIGHT -> {
                Image(
                    painter = painterResource(id = R.drawable.img_widget_twilight),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    WidgetNavy.copy(alpha = 0.28f),
                                    WidgetPurple.copy(alpha = 0.35f),
                                ),
                            ),
                        ),
                )
            }
        }
    }
}

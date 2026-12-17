package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.example.data.local.prefs.WidgetSizePreset
import com.example.data.local.prefs.WidgetTextAlign
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.theme.WidgetBlue
import com.example.ui.theme.WidgetNavy
import com.example.ui.theme.WidgetPurple
import com.example.ui.theme.fontFamilyForKey
import com.example.widget.ResponsiveWidgetTier
import com.example.widget.WidgetLayoutSpec
import java.io.File

@Composable
fun HomeRecommendedDuaCard(
    dua: DuaEntity?,
    config: WidgetConfig,
    activePage: Int,
    reason: String,
    isBedtimeProtected: Boolean = false,
    onNextPage: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val textColor = Color(config.textColorHex.toInt())

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 188.dp)
            .clip(shape)
            .clickable(enabled = dua != null) { onOpenDetails() }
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
                            text = if (isBedtimeProtected) "ঘুমের সুরক্ষা সক্রিয়" else "এখনকার দোয়া",
                            color = textColor.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = fontFamilyForKey(config.fontFamily),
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

                if (dua == null) {
                    Text(
                        text = "কোনো যাচাইকৃত দোয়া পাওয়া যায়নি",
                        color = textColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 26.dp),
                    )
                } else {
                    when (activePage % 3) {
                        0 -> {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = dua.arabicText,
                                    color = textColor,
                                    fontFamily = NotoNaskhArabicFontFamily,
                                    fontSize = 24.sp,
                                    lineHeight = 38.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = dua.titleBn,
                                color = textColor.copy(alpha = 0.88f),
                                fontFamily = fontFamilyForKey(config.fontFamily),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                        }
                        1 -> {
                            val displayPron = dua.primaryDisplayPronunciation()
                            if (displayPron.isNotBlank()) {
                                Text(
                                    text = displayPron,
                                    color = textColor.copy(alpha = 0.85f),
                                    fontFamily = fontFamilyForKey(config.fontFamily),
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            val displayMeaning = dua.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
                            Text(
                                text = displayMeaning.ifBlank { "অনুবাদ উপলব্ধ নেই" },
                                color = textColor,
                                fontFamily = fontFamilyForKey(if (dua.hasApprovedBengaliTranslation) config.fontFamily else "Inter"),
                                fontSize = 15.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            )
                            if (!dua.hasApprovedBengaliTranslation && dua.englishTranslation.isNotBlank()) {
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
                            if (dua.englishTranslation.isNotBlank()) {
                                Text(
                                    text = dua.englishTranslation,
                                    color = textColor,
                                    fontFamily = fontFamilyForKey("Inter"),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            Text(
                                text = "${dua.sourceReference} • ${reason.ifBlank { dua.category }}",
                                color = textColor.copy(alpha = 0.78f),
                                fontFamily = fontFamilyForKey("Inter"),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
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
    simulatedSize: DpSize? = null,
    modifier: Modifier = Modifier,
) {
    val effectiveSize = simulatedSize ?: when (config.sizePreset) {
        WidgetSizePreset.SMALL -> DpSize(165.dp, 115.dp)
        WidgetSizePreset.MEDIUM -> DpSize(290.dp, 165.dp)
        WidgetSizePreset.LARGE -> DpSize(320.dp, 236.dp)
    }
    val spec = WidgetLayoutSpec.fromSize(effectiveSize, config)

    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val textColor = Color(config.textColorHex.toInt())
    val selectedFont = fontFamilyForKey(config.fontFamily)

    val weight = when (config.fontWeight) {
        WidgetFontWeight.NORMAL -> FontWeight.Normal
        WidgetFontWeight.MEDIUM -> FontWeight.Medium
        WidgetFontWeight.BOLD -> FontWeight.Bold
    }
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

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 120.dp, max = effectiveSize.width)
                .fillMaxWidth()
                .heightIn(min = effectiveSize.height)
                .testTag("live_widget_preview_card"),
            shape = shape,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            color = WidgetNavy,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                WidgetCardBackgroundLayer(config = config, modifier = Modifier.matchParentSize())

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = spec.horizontalPaddingDp.dp,
                            vertical = spec.verticalPaddingDp.dp,
                        ),
                    horizontalAlignment = horizontalAlign,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (config.showTitle && dua != null) {
                            Text(
                                text = dua.titleBn,
                                color = textColor.copy(alpha = 0.85f),
                                fontFamily = selectedFont,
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
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(if (spec.tier == ResponsiveWidgetTier.COMPACT) 14.dp else 16.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (dua != null) {
                        if (config.effectiveShowArabic()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = dua.arabicText,
                                    color = textColor,
                                    fontFamily = NotoNaskhArabicFontFamily,
                                    fontSize = spec.arabicFontSizeSp.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = align,
                                    maxLines = spec.arabicMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        val displayPron = dua.primaryDisplayPronunciation()
                        if (spec.showPronunciation && displayPron.isNotBlank()) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = displayPron,
                                color = textColor.copy(alpha = 0.82f),
                                fontFamily = selectedFont,
                                fontSize = (spec.bodyFontSizeSp - 1f).coerceAtLeast(10.5f).sp,
                                textAlign = align,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        val primaryMeaning = dua.primaryDisplayMeaning(preferEnglishIfNoBengali = true)
                        if (config.effectiveShowBengali() && config.showBengaliMeaning && primaryMeaning.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = primaryMeaning,
                                color = textColor.copy(alpha = 0.92f),
                                fontFamily = if (dua.hasApprovedBengaliTranslation) selectedFont else fontFamilyForKey("Inter"),
                                fontSize = spec.bodyFontSizeSp.sp,
                                fontWeight = weight,
                                textAlign = align,
                                maxLines = spec.bengaliMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (spec.showEnglish &&
                            dua.englishTranslation.isNotBlank() &&
                            primaryMeaning != dua.englishTranslation
                        ) {
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = dua.englishTranslation,
                                color = textColor.copy(alpha = 0.82f),
                                fontFamily = fontFamilyForKey("Inter"),
                                fontSize = (spec.bodyFontSizeSp - 1f).coerceAtLeast(10.5f).sp,
                                textAlign = align,
                                maxLines = if (spec.tier == ResponsiveWidgetTier.EXPANDED) 3 else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (spec.showSourceReference) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = dua.sourceReference,
                                color = textColor.copy(alpha = 0.72f),
                                fontFamily = fontFamilyForKey("Inter"),
                                fontSize = 10.sp,
                                textAlign = align,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (spec.showBottomActions) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (spec.showLikeDislikeControls) {
                                Icon(Icons.Outlined.ThumbUp, contentDescription = null, tint = textColor.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                                Icon(Icons.Outlined.ThumbDown, contentDescription = null, tint = textColor.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                            }
                            Icon(
                                if (dua?.isFavorite == true) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                                tint = textColor.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp),
                            )
                            Icon(Icons.Outlined.MoreHoriz, contentDescription = null, tint = textColor.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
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

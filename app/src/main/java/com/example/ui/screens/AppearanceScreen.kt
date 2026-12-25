package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AppTopBar
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppAccentColor
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
import com.example.ui.theme.NotoSansBengaliFontFamily

@Composable
fun AppearanceScreen(
    themeMode: AppThemeMode,
    accentColor: AppAccentColor,
    fontScale: Float,
    onBack: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectAccentColor: (AppAccentColor) -> Unit,
    onChangeFontScale: (Float) -> Unit,
    previewArabic: String? = null,
    previewBengali: String? = null,
) {
    val extra = LocalAdaptiveColors.current
    val isDark = extra.isDark

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppTopBar(
                title = "চেহারার ধরন",
                onBack = onBack,
                backTestTag = "appearance_back_button",
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                // Theme mode section: আলো / অন্ধকার / সিস্টেম
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "থিম",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ThemeOptionCard(
                            label = "আলো",
                            icon = Icons.Outlined.WbSunny,
                            selected = themeMode == AppThemeMode.LIGHT,
                            onClick = { onSelectThemeMode(AppThemeMode.LIGHT) },
                            testTag = "theme_card_light",
                            modifier = Modifier.weight(1f),
                        )
                        ThemeOptionCard(
                            label = "অন্ধকার",
                            icon = Icons.Outlined.Bedtime,
                            selected = themeMode == AppThemeMode.DARK,
                            onClick = { onSelectThemeMode(AppThemeMode.DARK) },
                            testTag = "theme_card_dark",
                            modifier = Modifier.weight(1f),
                        )
                        ThemeOptionCard(
                            label = "সিস্টেম",
                            icon = Icons.Outlined.Smartphone,
                            selected = themeMode == AppThemeMode.SYSTEM,
                            onClick = { onSelectThemeMode(AppThemeMode.SYSTEM) },
                            testTag = "theme_card_system",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Accent color section: 5 circular swatches
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "অ্যাকসেন্ট রং",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppAccentColor.entries.forEach { option ->
                            val swatchColor = if (isDark) option.darkPrimary else option.lightPrimary
                            AccentSwatchCircle(
                                color = swatchColor,
                                label = option.labelBn,
                                selected = option == accentColor,
                                onClick = { onSelectAccentColor(option) },
                                testTag = "accent_circle_${option.key}",
                            )
                        }
                    }
                }

                // Font size section: A -- slider -- A + live preview
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "ফন্ট সাইজ",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "A",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = fontScale.coerceIn(0.85f, 1.35f),
                            onValueChange = onChangeFontScale,
                            valueRange = 0.85f..1.35f,
                            steps = 4,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = extra.chipTrack,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("appearance_font_slider"),
                        )
                        Text(
                            text = "A",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    // Live preview card scaling Arabic and Bengali text
                    if (!previewArabic.isNullOrBlank() || !previewBengali.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appearance_font_preview_card"),
                            shape = RoundedCornerShape(16.dp),
                            color = extra.surfaceSubtle,
                            border = BorderStroke(1.dp, extra.border),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "লাইভ প্রিভিউ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (!previewArabic.isNullOrBlank()) {
                                    Text(
                                        text = previewArabic,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = NotoNaskhArabicFontFamily,
                                            textDirection = TextDirection.Rtl,
                                            lineHeight = 36.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                    )
                                }
                                if (!previewBengali.isNullOrBlank()) {
                                    Text(
                                        text = previewBengali,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = NotoSansBengaliFontFamily,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val extra = LocalAdaptiveColors.current
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.RadioButton, onClick = onClick)
                .testTag(testTag),
            shape = RoundedCornerShape(16.dp),
            color = if (selected) extra.playingTint else extra.surfaceSubtle,
            border = if (selected) {
                BorderStroke(1.6.dp, MaterialTheme.colorScheme.primary)
            } else {
                BorderStroke(1.dp, extra.border)
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-4).dp, y = 4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "নির্বাচিত",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun AccentSwatchCircle(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.5.dp else 0.dp,
                color = if (selected) color else Color.Transparent,
                shape = CircleShape,
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 42.dp else 44.dp)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Preview(showBackground = true, name = "Appearance Light")
@Composable
private fun AppearanceLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        AppearanceScreen(
            themeMode = AppThemeMode.LIGHT,
            accentColor = AppAccentColor.GREEN,
            fontScale = 1.0f,
            onBack = {},
            onSelectThemeMode = {},
            onSelectAccentColor = {},
            onChangeFontScale = {},
            previewArabic = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
            previewBengali = "আল্লাহর পবিত্রতা ও প্রশংসা",
        )
    }
}

@Preview(showBackground = true, name = "Appearance Dark")
@Composable
private fun AppearanceDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK, accentColor = AppAccentColor.BLUE) {
        AppearanceScreen(
            themeMode = AppThemeMode.DARK,
            accentColor = AppAccentColor.BLUE,
            fontScale = 1.1f,
            onBack = {},
            onSelectThemeMode = {},
            onSelectAccentColor = {},
            onChangeFontScale = {},
            previewArabic = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
            previewBengali = "আল্লাহর পবিত্রতা ও প্রশংসা",
        )
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.TimeSceneSource
import com.example.domain.model.TimeSceneState
import com.example.domain.model.TimeSceneSuggestion
import com.example.domain.recommendation.LocalTimeSceneEngine
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAdaptiveColors
import java.util.Calendar

private data class TimeScenePalette(
    val gradientStart: Color,
    val gradientEnd: Color,
    val border: Color,
    val accent: Color,
    val iconContainer: Color,
    val chipBg: Color,
    val sceneIcon: ImageVector,
)

@Composable
private fun rememberTimeScenePalette(scene: ContextTimeSlot, isDark: Boolean): TimeScenePalette =
    when (scene) {
        ContextTimeSlot.MORNING -> if (isDark) {
            TimeScenePalette(
                gradientStart = Color(0xFF2B2212),
                gradientEnd = Color(0xFF1A1E1B),
                border = Color(0xFF5A4320),
                accent = Color(0xFFFBBF24),
                iconContainer = Color(0xFF3E2F14),
                chipBg = Color(0xFF1E221F),
                sceneIcon = Icons.Outlined.WbSunny,
            )
        } else {
            TimeScenePalette(
                gradientStart = Color(0xFFFFF8E8),
                gradientEnd = Color(0xFFF5FBF4),
                border = Color(0xFFF2DFB1),
                accent = Color(0xFFD97706),
                iconContainer = Color(0xFFFEF0C7),
                chipBg = Color.White.copy(alpha = 0.88f),
                sceneIcon = Icons.Outlined.WbSunny,
            )
        }

        ContextTimeSlot.AFTERNOON -> if (isDark) {
            TimeScenePalette(
                gradientStart = Color(0xFF102A22),
                gradientEnd = Color(0xFF14212B),
                border = Color(0xFF1F5443),
                accent = Color(0xFF34D399),
                iconContainer = Color(0xFF163D31),
                chipBg = Color(0xFF14201C),
                sceneIcon = Icons.Outlined.LightMode,
            )
        } else {
            TimeScenePalette(
                gradientStart = Color(0xFFECFDF5),
                gradientEnd = Color(0xFFEFF8FF),
                border = Color(0xFFBBE7D4),
                accent = Color(0xFF047857),
                iconContainer = Color(0xFFD1FAE5),
                chipBg = Color.White.copy(alpha = 0.90f),
                sceneIcon = Icons.Outlined.LightMode,
            )
        }

        ContextTimeSlot.EVENING -> if (isDark) {
            TimeScenePalette(
                gradientStart = Color(0xFF241B35),
                gradientEnd = Color(0xFF2B1C28),
                border = Color(0xFF4C3570),
                accent = Color(0xFFC084FC),
                iconContainer = Color(0xFF35264E),
                chipBg = Color(0xFF1E1929),
                sceneIcon = Icons.Outlined.WbTwilight,
            )
        } else {
            TimeScenePalette(
                gradientStart = Color(0xFFF5F0FF),
                gradientEnd = Color(0xFFFFF1F5),
                border = Color(0xFFD9CCFA),
                accent = Color(0xFF7C3AED),
                iconContainer = Color(0xFFEDE9FE),
                chipBg = Color.White.copy(alpha = 0.88f),
                sceneIcon = Icons.Outlined.WbTwilight,
            )
        }

        ContextTimeSlot.NIGHT -> if (isDark) {
            TimeScenePalette(
                gradientStart = Color(0xFF121B2E),
                gradientEnd = Color(0xFF191D2E),
                border = Color(0xFF2C3E66),
                accent = Color(0xFF93C5FD),
                iconContainer = Color(0xFF1D2C4A),
                chipBg = Color(0xFF151C2B),
                sceneIcon = Icons.Outlined.Bedtime,
            )
        } else {
            TimeScenePalette(
                gradientStart = Color(0xFFEEF2FF),
                gradientEnd = Color(0xFFF1F5F9),
                border = Color(0xFFC7D2FE),
                accent = Color(0xFF3730A3),
                iconContainer = Color(0xFFE0E7FF),
                chipBg = Color.White.copy(alpha = 0.90f),
                sceneIcon = Icons.Outlined.Bedtime,
            )
        }
    }

private fun suggestionIcon(iconKey: String): ImageVector = when (iconKey.lowercase()) {
    "wake" -> Icons.Outlined.WbSunny
    "evening" -> Icons.Outlined.WbTwilight
    "sleep" -> Icons.Outlined.Bedtime
    "quran" -> Icons.AutoMirrored.Outlined.MenuBook
    "ai" -> Icons.Outlined.AutoAwesome
    "library" -> Icons.Outlined.LibraryBooks
    else -> Icons.Outlined.VolunteerActivism
}

/**
 * Atmospheric Home card displaying the active time-of-day scene
 * (MORNING / AFTERNOON / EVENING / NIGHT), whether determined by AI
 * or local device time, and actionable Bengali suggestions.
 */
@Composable
fun TimeSceneCard(
    state: TimeSceneState,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onSuggestionClick: (TimeSceneSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalAdaptiveColors.current
    val palette = rememberTimeScenePalette(state.scene, extra.isDark)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("time_scene_card"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, palette.border),
        color = Color.Transparent,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.gradientStart, palette.gradientEnd),
                    ),
                )
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 14.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header: icon + clock/source badge + refresh button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.iconContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = palette.sceneIcon,
                            contentDescription = state.scene.labelBn,
                            tint = palette.accent,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50.dp),
                                color = palette.accent.copy(alpha = if (extra.isDark) 0.22f else 0.14f),
                                modifier = Modifier.testTag("time_scene_source_badge"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (state.source == TimeSceneSource.AI) {
                                            Icons.Outlined.AutoAwesome
                                        } else {
                                            Icons.Outlined.Schedule
                                        },
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = state.source.badgeLabelBn,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent,
                                        maxLines = 1,
                                    )
                                }
                            }

                            Text(
                                text = state.formattedLocalTime,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }

                        Spacer(modifier = Modifier.height(3.dp))

                        Text(
                            text = state.headlineBn,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 20.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier.testTag("time_scene_refresh_button"),
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "সময় দৃশ্য রিফ্রেশ করুন",
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = state.summaryBn,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.suggestions.forEachIndexed { index, suggestion ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSuggestionClick(suggestion) }
                                .testTag("time_scene_suggestion_$index"),
                            shape = RoundedCornerShape(12.dp),
                            color = palette.chipBg,
                            border = BorderStroke(0.8.dp, palette.border.copy(alpha = 0.7f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = suggestionIcon(suggestion.iconKey),
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suggestion.titleBn,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = suggestion.subtitleBn,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun previewScene(hour: Int): TimeSceneState {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 15)
    }
    return LocalTimeSceneEngine().buildLocalScene(emptyList(), cal)
}

@Preview(name = "TimeScene Morning Light", showBackground = true, widthDp = 390)
@Composable
private fun TimeSceneMorningPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        Box(modifier = Modifier.padding(vertical = 12.dp)) {
            TimeSceneCard(
                state = previewScene(7),
                isLoading = false,
                onRefresh = {},
                onSuggestionClick = {},
            )
        }
    }
}

@Preview(name = "TimeScene Night Dark", showBackground = true, widthDp = 390)
@Composable
private fun TimeSceneNightDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        Box(modifier = Modifier.padding(vertical = 12.dp)) {
            TimeSceneCard(
                state = previewScene(22),
                isLoading = false,
                onRefresh = {},
                onSuggestionClick = {},
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Diversity1
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.db.QuranSurahEntity
import com.example.ui.theme.AdaptiveExtraColors
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.MosqueAccentGold
import com.example.ui.theme.MosqueCloudTint
import com.example.ui.theme.MosqueDomeHighlight
import com.example.ui.theme.MosqueDomeMain
import com.example.ui.theme.MosqueDomeShadow
import com.example.ui.theme.MosqueSkyBottom
import com.example.ui.theme.MosqueSkyMid
import com.example.ui.theme.MosqueSkyTop
import com.example.ui.theme.MosqueWallLight
import com.example.ui.theme.MosqueWallShade
import com.example.ui.theme.NAV_TRANSITION_DURATION_MS
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reusable vector/gradient mosque illustration drawn entirely in Compose Canvas.
 * Replaces photographic mosque imagery in the Home hero card and headers.
 */
@Composable
fun MosqueIllustration(
    modifier: Modifier = Modifier,
    withTextScrim: Boolean = true,
) {
    val extra = LocalAdaptiveColors.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Sky gradient background
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    extra.heroGradientStart,
                    MosqueSkyTop,
                    MosqueSkyMid,
                    MosqueSkyBottom,
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
        )

        // Soft glowing sun haze behind the dome
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    MosqueCloudTint.copy(alpha = 0.65f),
                    MosqueCloudTint.copy(alpha = 0.15f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.72f, h * 0.42f),
                radius = w * 0.36f,
            ),
            radius = w * 0.36f,
            center = Offset(w * 0.72f, h * 0.42f),
        )

        // Distant soft clouds
        val cloudPath = Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.18f, h * 0.56f, w * 0.32f, h * 0.68f, w * 0.48f, h * 0.60f)
            cubicTo(w * 0.60f, h * 0.54f, w * 0.74f, h * 0.66f, w, h * 0.58f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(cloudPath, color = MosqueCloudTint.copy(alpha = 0.34f))

        // Far low green hills
        val hillsPath = Path().apply {
            moveTo(0f, h * 0.88f)
            quadraticTo(w * 0.25f, h * 0.75f, w * 0.52f, h * 0.86f)
            quadraticTo(w * 0.78f, h * 0.76f, w, h * 0.84f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(hillsPath, color = MosqueDomeShadow.copy(alpha = 0.38f))

        // Mosque anchor positioned on the right side
        val cx = w * 0.74f
        val baseY = h * 0.94f

        // Rear left & right slender minarets
        fun drawMinaret(xCenter: Float, shaftWidth: Float, topY: Float, balconyY: Float) {
            val half = shaftWidth / 2f
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(MosqueWallLight, MosqueWallShade),
                    startX = xCenter - half,
                    endX = xCenter + half,
                ),
                topLeft = Offset(xCenter - half, topY + shaftWidth * 2.1f),
                size = Size(shaftWidth, baseY - (topY + shaftWidth * 2.1f)),
            )
            // Balcony ring
            drawRoundRect(
                color = MosqueWallLight,
                topLeft = Offset(xCenter - half * 1.45f, balconyY),
                size = Size(shaftWidth * 1.45f, h * 0.032f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            // Pointed minaret spire cap
            val spire = Path().apply {
                moveTo(xCenter, topY)
                lineTo(xCenter - half * 1.15f, topY + shaftWidth * 2.15f)
                lineTo(xCenter + half * 1.15f, topY + shaftWidth * 2.15f)
                close()
            }
            drawPath(
                spire,
                brush = Brush.horizontalGradient(
                    colors = listOf(MosqueDomeHighlight, MosqueDomeMain, MosqueDomeShadow),
                    startX = xCenter - half,
                    endX = xCenter + half,
                ),
            )
            // Tiny golden finial line
            drawLine(
                color = MosqueAccentGold,
                start = Offset(xCenter, topY - h * 0.05f),
                end = Offset(xCenter, topY + 2f),
                strokeWidth = 2.2f,
                cap = StrokeCap.Round,
            )
        }

        drawMinaret(xCenter = cx - w * 0.21f, shaftWidth = w * 0.028f, topY = h * 0.16f, balconyY = h * 0.42f)
        drawMinaret(xCenter = cx + w * 0.20f, shaftWidth = w * 0.036f, topY = h * 0.10f, balconyY = h * 0.36f)

        // Small flanking domes
        val sideDomeRadius = w * 0.052f
        listOf(cx - w * 0.125f, cx + w * 0.115f).forEach { sx ->
            val sidePath = Path().apply {
                moveTo(sx - sideDomeRadius, h * 0.67f)
                cubicTo(
                    sx - sideDomeRadius,
                    h * 0.50f,
                    sx - sideDomeRadius * 0.2f,
                    h * 0.47f,
                    sx,
                    h * 0.44f,
                )
                cubicTo(
                    sx + sideDomeRadius * 0.2f,
                    h * 0.47f,
                    sx + sideDomeRadius,
                    h * 0.50f,
                    sx + sideDomeRadius,
                    h * 0.67f,
                )
                close()
            }
            drawPath(
                sidePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(MosqueDomeHighlight, MosqueDomeMain, MosqueDomeShadow),
                    startX = sx - sideDomeRadius,
                    endX = sx + sideDomeRadius,
                ),
            )
        }

        // Main central green dome
        val domeHalfW = w * 0.118f
        val domeBottomY = h * 0.65f
        val domeTopY = h * 0.24f
        val domePath = Path().apply {
            moveTo(cx - domeHalfW, domeBottomY)
            cubicTo(
                cx - domeHalfW * 1.15f,
                h * 0.42f,
                cx - domeHalfW * 0.38f,
                h * 0.30f,
                cx,
                domeTopY,
            )
            cubicTo(
                cx + domeHalfW * 0.38f,
                h * 0.30f,
                cx + domeHalfW * 1.15f,
                h * 0.42f,
                cx + domeHalfW,
                domeBottomY,
            )
            close()
        }
        drawPath(
            domePath,
            brush = Brush.linearGradient(
                colors = listOf(MosqueDomeHighlight, MosqueDomeMain, MosqueDomeShadow),
                start = Offset(cx - domeHalfW * 0.8f, domeTopY),
                end = Offset(cx + domeHalfW, domeBottomY),
            ),
        )

        // Subtle curved highlight rib on main dome
        val ribPath = Path().apply {
            moveTo(cx - domeHalfW * 0.22f, domeTopY + h * 0.04f)
            quadraticTo(cx - domeHalfW * 0.62f, h * 0.44f, cx - domeHalfW * 0.55f, domeBottomY)
        }
        drawPath(
            ribPath,
            color = MosqueCloudTint.copy(alpha = 0.24f),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round),
        )

        // Finial + Crescent on main dome
        drawLine(
            color = MosqueAccentGold,
            start = Offset(cx, domeTopY - h * 0.09f),
            end = Offset(cx, domeTopY + 3f),
            strokeWidth = 3f,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = MosqueAccentGold,
            radius = h * 0.025f,
            center = Offset(cx, domeTopY - h * 0.095f),
            style = Stroke(width = 2.6f),
        )

        // Sanctuary main wall facade
        val wallLeft = cx - w * 0.175f
        val wallRight = cx + w * 0.165f
        val wallTop = h * 0.64f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(MosqueWallLight, MosqueWallShade),
                startY = wallTop,
                endY = baseY,
            ),
            topLeft = Offset(wallLeft, wallTop),
            size = Size(wallRight - wallLeft, baseY - wallTop),
            cornerRadius = CornerRadius(6f, 6f),
        )

        // Cornice trim strip
        drawRect(
            color = MosqueDomeMain.copy(alpha = 0.85f),
            topLeft = Offset(wallLeft - 3f, wallTop),
            size = Size(wallRight - wallLeft + 6f, h * 0.03f),
        )

        // Central pointed arch & side arches
        fun drawArch(ax: Float, aw: Float, topY: Float) {
            val arch = Path().apply {
                moveTo(ax - aw / 2f, baseY)
                lineTo(ax - aw / 2f, topY + aw * 0.55f)
                quadraticTo(ax - aw / 2f, topY + aw * 0.12f, ax, topY)
                quadraticTo(ax + aw / 2f, topY + aw * 0.12f, ax + aw / 2f, topY + aw * 0.55f)
                lineTo(ax + aw / 2f, baseY)
                close()
            }
            drawPath(arch, color = MosqueDomeShadow.copy(alpha = 0.78f))
        }
        drawArch(cx, w * 0.072f, h * 0.70f)
        drawArch(cx - w * 0.105f, w * 0.044f, h * 0.74f)
        drawArch(cx + w * 0.105f, w * 0.044f, h * 0.74f)

        // Ground terrace line
        drawRect(
            color = MosqueDomeShadow.copy(alpha = 0.55f),
            topLeft = Offset(0f, baseY),
            size = Size(w, h - baseY),
        )

        // Left-side emerald scrim so white "Today's Dua" text stays crisp and accessible
        if (withTextScrim) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to extra.heroGradientEnd.copy(alpha = 0.94f),
                        0.42f to extra.heroGradientStart.copy(alpha = 0.78f),
                        0.72f to extra.heroGradientStart.copy(alpha = 0.18f),
                        1.0f to Color.Transparent,
                    ),
                ),
            )
        }
    }
}

/**
 * Brand app badge: rounded-square deep green gradient containing crisp white mosque silhouette.
 */
@Composable
fun AppLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    cornerRadius: Dp = 10.dp,
) {
    val extra = LocalAdaptiveColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.verticalGradient(
                    colors = listOf(extra.heroGradientStart, extra.heroGradientEnd),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.76f)) {
            val w = this.size.width
            val h = this.size.height
            val white = Color.White

            // Crescent
            drawCircle(
                color = white,
                radius = w * 0.075f,
                center = Offset(w * 0.5f, h * 0.16f),
            )
            drawCircle(
                color = extra.heroGradientStart,
                radius = w * 0.062f,
                center = Offset(w * 0.535f, h * 0.145f),
            )

            // Main Dome
            val dome = Path().apply {
                moveTo(w * 0.27f, h * 0.56f)
                cubicTo(w * 0.27f, h * 0.36f, w * 0.41f, h * 0.27f, w * 0.5f, h * 0.22f)
                cubicTo(w * 0.59f, h * 0.27f, w * 0.73f, h * 0.36f, w * 0.73f, h * 0.56f)
                close()
            }
            drawPath(dome, color = white)

            // Twin minarets
            fun drawMiniMinaret(cx: Float) {
                val mw = w * 0.07f
                drawRect(
                    color = white,
                    topLeft = Offset(cx - mw / 2f, h * 0.40f),
                    size = Size(mw, h * 0.44f),
                )
                val cap = Path().apply {
                    moveTo(cx, h * 0.30f)
                    lineTo(cx - mw * 0.65f, h * 0.40f)
                    lineTo(cx + mw * 0.65f, h * 0.40f)
                    close()
                }
                drawPath(cap, color = white)
            }
            drawMiniMinaret(w * 0.135f)
            drawMiniMinaret(w * 0.865f)

            // Mosque base with doorway cut
            val body = Path().apply {
                moveTo(w * 0.22f, h * 0.60f)
                lineTo(w * 0.78f, h * 0.60f)
                lineTo(w * 0.78f, h * 0.84f)
                lineTo(w * 0.58f, h * 0.84f)
                lineTo(w * 0.58f, h * 0.73f)
                cubicTo(w * 0.58f, h * 0.66f, w * 0.42f, h * 0.66f, w * 0.42f, h * 0.73f)
                lineTo(w * 0.42f, h * 0.84f)
                lineTo(w * 0.22f, h * 0.84f)
                close()
            }
            drawPath(body, color = white)

            // Subtle base line
            drawRoundRect(
                color = white.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.08f, h * 0.865f),
                size = Size(w * 0.84f, h * 0.055f),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}

/**
 * Shared top app bar matching screens 2-6 of the reference design.
 */
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backTestTag: String = "top_bar_back_button",
    leadingContent: (@Composable () -> Unit)? = null,
    showBottomDivider: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val extra = LocalAdaptiveColors.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingContent != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    leadingContent()
                    Spacer(modifier = Modifier.width(10.dp))
                } else if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag(backTestTag),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "পিছনে যান",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
            if (showBottomDivider) {
                HorizontalDivider(thickness = 1.dp, color = extra.divider)
            }
        }
    }
}

data class ChipItem(
    val id: String,
    val label: String,
    val testTag: String? = null,
)

/**
 * Horizontal pill filter chip row matching Home (Screen 2) and Dua Library (Screen 4).
 * Selected = solid deep green fill with white label; unselected = soft neutral pill.
 */
@Composable
fun ReferenceFilterChipRow(
    items: List<ChipItem>,
    selectedId: String?,
    onSelect: (ChipItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalAdaptiveColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val selected = item.id == selectedId
            val containerColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.primary else extra.chipTrack,
                animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                label = "chip_bg",
            )
            val labelColor by animateColorAsState(
                targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                label = "chip_fg",
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(containerColor)
                    .clickable { onSelect(item) }
                    .let { if (item.testTag != null) it.testTag(item.testTag) else it }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 13.sp,
                    ),
                    color = labelColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Pill segmented control matching Dua Detail (Screen 3) and Quran Home (Screen 5).
 */
@Composable
fun SegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tabTestTagPrefix: String = "segmented_tab",
) {
    val extra = LocalAdaptiveColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(50),
        color = extra.chipTrack,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val bgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "seg_bg",
                )
                val fgColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing),
                    label = "seg_fg",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(bgColor)
                        .clickable { onSelectTab(index) }
                        .testTag("${tabTestTagPrefix}_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Light mint pill tag used above Arabic text in Dua Detail (Screen 3).
 */
@Composable
fun GreenPillTag(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Primary circular green play/pause button (56.dp default) for Screens 3 & 6 bottom bars.
 */
@Composable
fun PrimaryRoundPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    size: Dp = 56.dp,
    contentDescription: String = if (isPlaying) "বিরতি দিন" else "শুনুন",
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(size.coerceAtLeast(48.dp)),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 2.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

/**
 * Compact light-green round play button for DuaRow (Screen 4).
 * Reserves 48.dp interactive target while rendering a clean 36.dp circular visual.
 */
@Composable
fun SoftRoundPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = if (isPlaying) "বিরতি দিন" else "দোয়া শুনুন",
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (isPlaying) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primaryContainer,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = contentDescription,
                tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

data class DuaCategoryVisual(
    val icon: ImageVector,
    val tint: Color,
)

fun duaCategoryVisual(category: String, colors: AdaptiveExtraColors): DuaCategoryVisual {
    val key = category.lowercase()
    return when {
        key.contains("morning") || key.contains("সকাল") || key.contains("fajr") || key.contains("dawn") ->
            DuaCategoryVisual(Icons.Outlined.WbSunny, colors.iconMorning)
        key.contains("night") || key.contains("evening") || key.contains("sleep") || key.contains("রাত") || key.contains("সন্ধ্যা") || key.contains("ঘুম") ->
            DuaCategoryVisual(Icons.Outlined.Bedtime, colors.iconNight)
        key.contains("food") || key.contains("meal") || key.contains("eat") || key.contains("খাবার") ->
            DuaCategoryVisual(Icons.Outlined.Restaurant, colors.iconFood)
        key.contains("travel") || key.contains("journey") || key.contains("ভ্রমণ") || key.contains("সফর") ->
            DuaCategoryVisual(Icons.Outlined.Flight, colors.iconTravel)
        key.contains("heal") || key.contains("health") || key.contains("sick") || key.contains("রোগ") || key.contains("সুস্থ") ->
            DuaCategoryVisual(Icons.Outlined.FavoriteBorder, colors.iconHealing)
        key.contains("prayer") || key.contains("salah") || key.contains("namaz") || key.contains("নামাজ") || key.contains("মসজিদ") ->
            DuaCategoryVisual(Icons.Outlined.Mosque, colors.iconPrayer)
        key.contains("family") || key.contains("parent") || key.contains("child") || key.contains("পরিবার") || key.contains("পিতা") ->
            DuaCategoryVisual(Icons.Outlined.Diversity1, colors.iconFamily)
        key.contains("rizq") || key.contains("provision") || key.contains("wealth") || key.contains("রিজিক") ->
            DuaCategoryVisual(Icons.Outlined.Spa, colors.iconRizq)
        key.contains("protect") || key.contains("safety") || key.contains("নিরাপত্তা") || key.contains("আশ্রয়") ->
            DuaCategoryVisual(Icons.Outlined.Shield, colors.iconProtection)
        key.contains("forgiv") || key.contains("tawba") || key.contains("ক্ষমা") || key.contains("তাওবা") ->
            DuaCategoryVisual(Icons.Outlined.WaterDrop, colors.iconForgiveness)
        key.contains("gratitud") || key.contains("thank") || key.contains("শুকর") || key.contains("দৈনন্দিন") ->
            DuaCategoryVisual(Icons.Outlined.VolunteerActivism, colors.iconGratitude)
        else ->
            DuaCategoryVisual(Icons.Outlined.AutoStories, colors.iconQuran)
    }
}

/**
 * Clean Dua Library row matching Screen 4 of the reference design:
 * colored outline category icon + bold title + muted subtitle + round light-green play button.
 */
@Composable
fun DuaRow(
    title: String,
    subtitle: String,
    category: String,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    playButtonTestTag: String? = null,
) {
    val extra = LocalAdaptiveColors.current
    val visual = duaCategoryVisual(category, extra)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = category,
                    tint = visual.tint,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            SoftRoundPlayButton(
                isPlaying = isPlaying,
                onClick = onTogglePlay,
                modifier = if (playButtonTestTag != null) Modifier.testTag(playButtonTestTag) else Modifier,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = extra.divider,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
    }
}

/**
 * Ornamental 8-point Islamic rosette/octagon number badge matching Screens 5 & 6.
 */
@Composable
fun SurahNumberBadge(
    number: Int,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    highlighted: Boolean = false,
) {
    val strokeColor = MaterialTheme.colorScheme.primary
    val fillColor = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.background
    }
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rOuter = this.size.minDimension / 2f - 2f
            val rInner = rOuter * 0.80f
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val points = 16
            val path = Path()
            for (i in 0 until points) {
                val angle = (i * 2.0 * PI / points) - PI / 2.0
                val radius = if (i % 2 == 0) rOuter else rInner
                val x = cx + (cos(angle) * radius).toFloat()
                val y = cy + (sin(angle) * radius).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color = fillColor, style = Fill)
            drawPath(
                path,
                color = strokeColor,
                style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round),
            )
        }
        Text(
            text = QuranSurahEntity.toBengaliDigits(number),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = (size.value * 0.31f).sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/**
 * Clean Surah row matching Screen 5 of the reference design:
 * ornamental octagon badge + Bengali name + "আয়াত: n" + chevron + hairline divider.
 */
@Composable
fun SurahRow(
    number: Int,
    bengaliName: String,
    ayahCount: Int,
    isDownloaded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    val extra = LocalAdaptiveColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SurahNumberBadge(
                number = number,
                size = 40.dp,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = bengaliName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isDownloaded) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "অফলাইনে সংরক্ষিত",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "আয়াত: ${QuranSurahEntity.toBengaliDigits(ayahCount)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = extra.divider,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
    }
}

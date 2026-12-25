package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NAV_TRANSITION_DURATION_MS
import com.example.ui.theme.rememberAnimationsEnabled
import kotlin.math.roundToInt

/**
 * Pure helper functions for edge-snapping and safe vertical clamping of the floating AI bubble.
 */
object AiBubbleGeometry {
    const val EDGE_MARGIN_DP = 14f
    const val BUBBLE_SIZE_DP = 56f

    fun snapToRightEdge(bubbleCenterX: Float, containerWidthPx: Float): Boolean {
        if (containerWidthPx <= 0f) return true
        return bubbleCenterX >= containerWidthPx / 2f
    }

    fun clampYFraction(rawTopY: Float, maxTopY: Float): Float {
        if (maxTopY <= 0f) return 0.72f
        return (rawTopY / maxTopY).coerceIn(0.04f, 0.96f)
    }
}

/**
 * In-app draggable floating AI chat bubble overlay (NO SYSTEM_ALERT_WINDOW).
 * - 56dp circle with soft green gradient and sparkle icon
 * - Draggable, snaps to nearest horizontal edge, persists position
 * - Respects status bar, navigation bar, and IME insets
 * - Long-press offers "লুকান" (hide until next launch)
 * - Subtle idle breathing scale 1.0..1.04 (disabled when system animations are off)
 * - Small indicator dot when AI has a new suggestion
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingAiBubbleOverlay(
    visible: Boolean,
    initialEdgeRight: Boolean,
    initialYFraction: Float,
    hasNewSuggestion: Boolean,
    onTap: () -> Unit,
    onHideUntilNextLaunch: () -> Unit,
    onPositionCommitted: (edgeRight: Boolean, yFraction: Float) -> Unit,
    modifier: Modifier = Modifier,
    playerBubbleVisible: Boolean = false,
    playerEdgeRight: Boolean = true,
    playerYFraction: Float = 0.56f,
    bottomExclusionDp: Dp = 0.dp,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val adaptiveColors = LocalAdaptiveColors.current
    val density = LocalDensity.current

    var edgeRight by remember(initialEdgeRight) { mutableStateOf(initialEdgeRight) }
    var yFraction by remember(initialYFraction) { mutableFloatStateOf(initialYFraction.coerceIn(0.04f, 0.96f)) }
    var isDragging by remember { mutableStateOf(false) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var showHideMenu by remember { mutableStateOf(false) }

    val idleScale = if (animationsEnabled && visible && !isDragging) {
        val infiniteTransition = rememberInfiniteTransition(label = "ai_bubble_idle")
        val anim by infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ai_bubble_scale",
        )
        anim
    } else {
        1.0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = bottomExclusionDp)
            .imePadding(),
    ) {
        val bubblePx = with(density) { BubbleLayoutManager.AI_BUBBLE_SIZE_DP.dp.toPx() }
        val playerPx = with(density) { BubbleLayoutManager.PLAYER_BUBBLE_SIZE_DP.dp.toPx() }
        val marginPx = with(density) { BubbleLayoutManager.EDGE_MARGIN_DP.dp.toPx() }
        val gapPx = with(density) { BubbleLayoutManager.MIN_VERTICAL_GAP_DP.dp.toPx() }
        val containerWPx = constraints.maxWidth.toFloat()
        val containerHPx = constraints.maxHeight.toFloat()
        val minX = marginPx.coerceAtLeast(0f)
        val maxX = (containerWPx - bubblePx - marginPx).coerceAtLeast(minX)
        val maxY = (containerHPx - bubblePx - marginPx).coerceAtLeast(0f)

        val dual = BubbleLayoutManager.computeDualLayout(
            containerWidthPx = containerWPx,
            containerHeightPx = containerHPx,
            aiSizePx = bubblePx,
            playerSizePx = playerPx,
            marginPx = marginPx,
            gapPx = gapPx,
            aiVisible = visible,
            aiEdgeRight = edgeRight,
            aiYFraction = yFraction,
            playerVisible = playerBubbleVisible,
            playerEdgeRight = playerEdgeRight,
            playerYFraction = playerYFraction,
        )

        val targetX = if (isDragging) dragX.coerceIn(minX, maxX) else dual.ai.xPx
        val targetY = if (isDragging) dragY.coerceIn(0f, maxY) else dual.ai.yPx

        val animatedX by animateFloatAsState(
            targetValue = targetX,
            animationSpec = if (isDragging || !animationsEnabled) {
                tween(durationMillis = 0)
            } else {
                spring(dampingRatio = 0.78f, stiffness = 480f)
            },
            label = "ai_bubble_x",
        )
        val animatedY by animateFloatAsState(
            targetValue = targetY,
            animationSpec = if (isDragging || !animationsEnabled) {
                tween(durationMillis = 0)
            } else {
                spring(dampingRatio = 0.85f, stiffness = 500f)
            },
            label = "ai_bubble_y",
        )

        AnimatedVisibility(
            visible = visible,
            enter = if (animationsEnabled) {
                fadeIn(tween(NAV_TRANSITION_DURATION_MS)) + scaleIn(tween(NAV_TRANSITION_DURATION_MS))
            } else {
                fadeIn(tween(0))
            },
            exit = if (animationsEnabled) {
                fadeOut(tween(NAV_TRANSITION_DURATION_MS)) + scaleOut(tween(NAV_TRANSITION_DURATION_MS))
            } else {
                fadeOut(tween(0))
            },
            modifier = Modifier.offset {
                IntOffset(animatedX.roundToInt(), animatedY.roundToInt())
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                val gradient = Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        adaptiveColors.primaryDark,
                    ),
                )
                Box(
                    modifier = Modifier
                        .size(AiBubbleGeometry.BUBBLE_SIZE_DP.dp)
                        .graphicsLayer {
                            scaleX = idleScale
                            scaleY = idleScale
                        }
                        .shadow(elevation = 8.dp, shape = CircleShape)
                        .clip(CircleShape)
                        .background(gradient)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .pointerInput(containerWPx, containerHPx, maxX, maxY) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    dragX = if (edgeRight) maxX else minX
                                    dragY = (yFraction * maxY).coerceIn(0f, maxY)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragX = (dragX + dragAmount.x).coerceIn(minX, maxX)
                                    dragY = (dragY + dragAmount.y).coerceIn(0f, maxY)
                                },
                                onDragEnd = {
                                    val centerX = dragX + bubblePx / 2f
                                    val snappedRight = AiBubbleGeometry.snapToRightEdge(centerX, containerWPx)
                                    val nextYFrac = AiBubbleGeometry.clampYFraction(dragY, maxY)
                                    edgeRight = snappedRight
                                    yFraction = nextYFrac
                                    isDragging = false
                                    onPositionCommitted(snappedRight, nextYFrac)
                                },
                                onDragCancel = {
                                    isDragging = false
                                },
                            )
                        }
                        .combinedClickable(
                            onClick = onTap,
                            onLongClick = { showHideMenu = true },
                        )
                        .testTag("floating_ai_bubble"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI সহকারী খুলুন",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }

                if (hasNewSuggestion) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-4).dp, y = 4.dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFB300))
                            .border(1.5.dp, Color.White, CircleShape)
                            .testTag("floating_ai_bubble_dot"),
                    )
                }

                DropdownMenu(
                    expanded = showHideMenu,
                    onDismissRequest = { showHideMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("লুকান") },
                        leadingIcon = {
                            Icon(Icons.Outlined.VisibilityOff, contentDescription = null)
                        },
                        onClick = {
                            showHideMenu = false
                            onHideUntilNextLaunch()
                        },
                        modifier = Modifier.testTag("floating_ai_bubble_hide_option"),
                    )
                }
            }
        }
    }
}

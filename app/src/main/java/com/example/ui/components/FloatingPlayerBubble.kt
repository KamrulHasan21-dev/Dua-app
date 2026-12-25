package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AyahPlaybackPhase
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.QuranSurahEntity
import com.example.ui.theme.LocalAdaptiveColors
import com.example.ui.theme.NAV_TRANSITION_DURATION_MS
import com.example.ui.theme.rememberAnimationsEnabled
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Floating Bubble Player replacing the docked card/bar mini-player completely.
 * - Zero background band or scrim behind it — only app content shows behind the bubble.
 * - Collapsed state: 52dp circular green-gradient bubble with thin circular progress ring
 *   and center play/pause icon. No text, no chips, no time. Tiny "AI" dot ONLY when AI_TTS active.
 * - Tap = play/pause (or retry on error).
 * - Long-press or tap expand affordance = expands (220ms) into a compact pill containing ONLY:
 *   previous, next, gear icon, and one small line "সূরার নাম • আয়াত ৭/৭". Auto-collapses after 4s idle.
 * - Drag anywhere, snaps to nearest edge, persisted via DataStore, never overlaps AI bubble (BubbleLayoutManager).
 * - Drag to bottom "×" target or swipe-fling down stops playback & dismisses.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingPlayerBubbleOverlay(
    playbackState: DuaPlaybackState,
    initialEdgeRight: Boolean,
    initialYFraction: Float,
    aiBubbleVisible: Boolean,
    aiEdgeRight: Boolean,
    aiYFraction: Float,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onStop: () -> Unit,
    onPositionCommitted: (edgeRight: Boolean, yFraction: Float) -> Unit,
    modifier: Modifier = Modifier,
    autoCollapseDelayMs: Long = 4_000L,
    overrideVisible: Boolean? = null,
    bottomExclusionDp: Dp = 0.dp,
    onOpenFullPlayer: () -> Unit = {},
) {
    val visible = overrideVisible ?: (playbackState.isActive || playbackState.audioUnavailable)
    val animationsEnabled = rememberAnimationsEnabled()
    val density = LocalDensity.current
    val extraColors = LocalAdaptiveColors.current

    var edgeRight by remember(initialEdgeRight) { mutableStateOf(initialEdgeRight) }
    var yFraction by remember(initialYFraction) { mutableFloatStateOf(initialYFraction.coerceIn(0.06f, 0.94f)) }
    var isDragging by remember { mutableStateOf(false) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var totalDragDown by remember { mutableFloatStateOf(0f) }
    var overDismissTarget by remember { mutableStateOf(false) }
    var isExpanded by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible) {
        if (!visible) {
            isExpanded = false
            isDragging = false
            overDismissTarget = false
        }
    }

    // Auto-collapse expanded pill after 4 s idle
    LaunchedEffect(isExpanded, interactionTick, isDragging) {
        if (isExpanded && !isDragging) {
            delay(autoCollapseDelayMs)
            isExpanded = false
        }
    }

    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    val isBuffering = playbackState.status == PlaybackStatus.BUFFERING
    val isQuran = playbackState.isQuranMode
    val isAiVoiceActive = when {
        isQuran && playbackState.quranWithBengali &&
            playbackState.quranPhase == AyahPlaybackPhase.BENGALI &&
            playbackState.quranBengaliVoiceKind.isAiVoice -> true
        !isQuran && playbackState.activeAudioType == DuaAudioType.AI_TTS -> true
        else -> false
    }

    val progress = if (isQuran) {
        when {
            playbackState.quranProgressFraction > 0f -> playbackState.quranProgressFraction.coerceIn(0f, 1f)
            playbackState.quranAyahCount > 0 ->
                (playbackState.quranAyahNumber.coerceAtLeast(1).toFloat() / playbackState.quranAyahCount.toFloat())
                    .coerceIn(0f, 1f)
            else -> 0f
        }
    } else {
        if (playbackState.totalRepeats > 0) {
            (playbackState.currentRepeatIndex.coerceAtLeast(1).toFloat() / playbackState.totalRepeats.toFloat())
                .coerceIn(0f, 1f)
        } else 0f
    }

    val pillLine = if (isQuran) {
        val name = playbackState.quranSurahNameBn.ifBlank { "কুরআন" }
        val cur = QuranSurahEntity.toBengaliDigits(playbackState.quranAyahNumber.coerceAtLeast(1))
        val tot = if (playbackState.quranAyahCount > 0) {
            "/${QuranSurahEntity.toBengaliDigits(playbackState.quranAyahCount)}"
        } else ""
        "$name • আয়াত $cur$tot"
    } else {
        playbackState.activeTitleBn.ifBlank { "দোয়া চলছে" }
    }

    val gradientColors = listOf(
        MaterialTheme.colorScheme.primary,
        extraColors.primaryDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = bottomExclusionDp)
            .imePadding(),
    ) {
        val bubblePx = with(density) { BubbleLayoutManager.PLAYER_BUBBLE_SIZE_DP.dp.toPx() }
        val aiPx = with(density) { BubbleLayoutManager.AI_BUBBLE_SIZE_DP.dp.toPx() }
        val marginPx = with(density) { BubbleLayoutManager.EDGE_MARGIN_DP.dp.toPx() }
        val gapPx = with(density) { BubbleLayoutManager.MIN_VERTICAL_GAP_DP.dp.toPx() }
        val dismissSizePx = with(density) { BubbleLayoutManager.DISMISS_TARGET_SIZE_DP.dp.toPx() }
        val dismissBottomMarginPx = with(density) { BubbleLayoutManager.DISMISS_BOTTOM_MARGIN_DP.dp.toPx() }
        val flingThresholdPx = with(density) { 140.dp.toPx() }

        val containerWPx = constraints.maxWidth.toFloat()
        val containerHPx = constraints.maxHeight.toFloat()
        val minX = marginPx.coerceAtLeast(0f)
        val maxX = (containerWPx - bubblePx - marginPx).coerceAtLeast(minX)
        val maxY = (containerHPx - bubblePx - marginPx).coerceAtLeast(0f)

        val dismissCenterX = containerWPx / 2f
        val dismissCenterY = (containerHPx - dismissBottomMarginPx - dismissSizePx / 2f).coerceAtLeast(0f)
        val dismissHitRadiusPx = dismissSizePx * 0.95f

        val dual = BubbleLayoutManager.computeDualLayout(
            containerWidthPx = containerWPx,
            containerHeightPx = containerHPx,
            aiSizePx = aiPx,
            playerSizePx = bubblePx,
            marginPx = marginPx,
            gapPx = gapPx,
            aiVisible = aiBubbleVisible,
            aiEdgeRight = aiEdgeRight,
            aiYFraction = aiYFraction,
            playerVisible = visible,
            playerEdgeRight = edgeRight,
            playerYFraction = yFraction,
        )

        val targetX = if (isDragging) dragX.coerceIn(minX, maxX) else dual.player.xPx
        val targetY = if (isDragging) dragY.coerceIn(0f, maxY) else dual.player.yPx

        val animatedX by animateFloatAsState(
            targetValue = targetX,
            animationSpec = if (isDragging || !animationsEnabled) {
                tween(0)
            } else {
                spring(dampingRatio = 0.78f, stiffness = 480f)
            },
            label = "player_bubble_x",
        )
        val animatedY by animateFloatAsState(
            targetValue = targetY,
            animationSpec = if (isDragging || !animationsEnabled) {
                tween(0)
            } else {
                spring(dampingRatio = 0.84f, stiffness = 500f)
            },
            label = "player_bubble_y",
        )

        // Bottom-center "×" dismiss target visible ONLY while dragging the bubble
        AnimatedVisibility(
            visible = visible && isDragging,
            enter = if (animationsEnabled) fadeIn(tween(150)) + scaleIn(tween(150)) else fadeIn(tween(0)),
            exit = if (animationsEnabled) fadeOut(tween(150)) + scaleOut(tween(150)) else fadeOut(tween(0)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = BubbleLayoutManager.DISMISS_BOTTOM_MARGIN_DP.dp),
        ) {
            val scale by animateFloatAsState(
                targetValue = if (overDismissTarget) 1.18f else 1.0f,
                animationSpec = if (animationsEnabled) tween(140) else tween(0),
                label = "dismiss_target_scale",
            )
            Box(
                modifier = Modifier
                    .size((BubbleLayoutManager.DISMISS_TARGET_SIZE_DP * scale).dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        if (overDismissTarget) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (overDismissTarget) Color.White else MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        shape = CircleShape,
                    )
                    .semantics { contentDescription = "বন্ধ করতে এখানে ছেড়ে দিন" }
                    .testTag("player_bubble_dismiss_target"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "বন্ধ করুন",
                    tint = if (overDismissTarget) Color.White else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        // Player bubble (and optional expanded pill)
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
            modifier = Modifier
                .align(if (isExpanded && edgeRight && !isDragging) Alignment.TopEnd else Alignment.TopStart)
                .offset {
                    if (isExpanded && edgeRight && !isDragging) {
                        IntOffset((-marginPx).roundToInt(), animatedY.roundToInt())
                    } else {
                        IntOffset(animatedX.roundToInt(), animatedY.roundToInt())
                    }
                },
        ) {
            // Pill expands inward from whichever edge the bubble is docked on
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isExpanded && edgeRight) {
                    ExpandedPlayerPill(
                        pillLine = pillLine,
                        isQuran = isQuran,
                        animationsEnabled = animationsEnabled,
                        onPrevious = {
                            interactionTick++
                            onPrevious()
                        },
                        onNext = {
                            interactionTick++
                            onNext()
                        },
                        onOpenSettings = {
                            isExpanded = false
                            onOpenSettings()
                        },
                        onOpenFullPlayer = {
                            isExpanded = false
                            onOpenFullPlayer()
                        },
                    )
                }

                // Collapsed 52dp circular bubble with thin progress ring + center play/pause icon
                Box(
                    modifier = Modifier.size(BubbleLayoutManager.PLAYER_BUBBLE_SIZE_DP.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bubbleModifier = Modifier
                        .size(BubbleLayoutManager.PLAYER_BUBBLE_SIZE_DP.dp)
                        .shadow(elevation = 8.dp, shape = CircleShape)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(gradientColors))
                        .pointerInput(containerWPx, containerHPx, maxX, maxY, onStop) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    isExpanded = false
                                    totalDragDown = 0f
                                    dragX = dual.player.xPx
                                    dragY = dual.player.yPx
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragX = (dragX + dragAmount.x).coerceIn(minX, maxX)
                                    dragY = (dragY + dragAmount.y).coerceIn(0f, maxY)
                                    if (dragAmount.y > 0f) totalDragDown += dragAmount.y
                                    overDismissTarget = BubbleLayoutManager.isInsideDismissTarget(
                                        bubbleCenterX = dragX + bubblePx / 2f,
                                        bubbleCenterY = dragY + bubblePx / 2f,
                                        targetCenterX = dismissCenterX,
                                        targetCenterY = dismissCenterY,
                                        hitRadiusPx = dismissHitRadiusPx,
                                    )
                                },
                                onDragEnd = {
                                    val droppedOnDismiss = overDismissTarget ||
                                        BubbleLayoutManager.shouldFlingDismiss(totalDragDown, flingThresholdPx)
                                    overDismissTarget = false
                                    isDragging = false
                                    if (droppedOnDismiss) {
                                        onStop()
                                    } else {
                                        val centerX = dragX + bubblePx / 2f
                                        val snappedRight = BubbleLayoutManager.snapToRightEdge(centerX, containerWPx)
                                        val nextYFrac = BubbleLayoutManager.clampYFraction(dragY, maxY)
                                        edgeRight = snappedRight
                                        yFraction = nextYFrac
                                        onPositionCommitted(snappedRight, nextYFrac)
                                    }
                                },
                                onDragCancel = {
                                    overDismissTarget = false
                                    isDragging = false
                                },
                            )
                        }
                        .combinedClickable(
                            onClick = {
                                if (playbackState.audioUnavailable) {
                                    onRetry()
                                } else {
                                    onTogglePlayPause()
                                }
                            },
                            onLongClick = {
                                isExpanded = !isExpanded
                                interactionTick++
                            },
                        )
                        .semantics {
                            contentDescription = when {
                                playbackState.audioUnavailable -> "অডিও আবার চেষ্টা করুন"
                                isBuffering -> "অডিও লোড হচ্ছে"
                                isPlaying -> "প্লেয়ার বিরতি দিন"
                                else -> "প্লেয়ার চালান"
                            }
                        }
                        .testTag("floating_player_bubble")

                    Box(
                        modifier = bubbleModifier,
                        contentAlignment = Alignment.Center,
                    ) {
                        // Thin circular progress ring around edge
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 3.dp.toPx()
                            val inset = strokeWidth / 2f + 1.dp.toPx()
                            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            drawArc(
                                color = Color.White.copy(alpha = 0.24f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth),
                            )
                            if (progress > 0f) {
                                drawArc(
                                    color = Color.White,
                                    startAngle = -90f,
                                    sweepAngle = progress * 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                                )
                            }
                        }

                        when {
                            playbackState.audioUnavailable -> Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "পুনরায় চেষ্টা",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                            isBuffering -> CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            isPlaying -> Icon(
                                imageVector = Icons.Outlined.Pause,
                                contentDescription = "বিরতি",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = "চালান",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    // Tiny "AI" dot ONLY when the current voice is AI_TTS
                    if (isAiVoiceActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFFFB300))
                                .border(1.dp, Color.White, RoundedCornerShape(50))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                .testTag("player_bubble_ai_dot"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "AI",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF17231F),
                                lineHeight = 9.sp,
                            )
                        }
                    }

                    // Small expand affordance dot on bottom-end corner
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape)
                            .clickable {
                                isExpanded = !isExpanded
                                interactionTick++
                            }
                            .semantics { contentDescription = if (isExpanded) "প্লেয়ার গুটিয়ে নিন" else "প্লেয়ার বড় করুন" }
                            .testTag("player_bubble_expand_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (edgeRight != isExpanded) {
                                Icons.Outlined.ChevronLeft
                            } else {
                                Icons.Outlined.ChevronRight
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                if (isExpanded && !edgeRight) {
                    ExpandedPlayerPill(
                        pillLine = pillLine,
                        isQuran = isQuran,
                        animationsEnabled = animationsEnabled,
                        onPrevious = {
                            interactionTick++
                            onPrevious()
                        },
                        onNext = {
                            interactionTick++
                            onNext()
                        },
                        onOpenSettings = {
                            isExpanded = false
                            onOpenSettings()
                        },
                        onOpenFullPlayer = {
                            isExpanded = false
                            onOpenFullPlayer()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedPlayerPill(
    pillLine: String,
    isQuran: Boolean,
    animationsEnabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFullPlayer: () -> Unit,
) {
    AnimatedVisibility(
        visible = true,
        enter = if (animationsEnabled) {
            fadeIn(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing)) +
                scaleIn(tween(NAV_TRANSITION_DURATION_MS, easing = FastOutSlowInEasing))
        } else {
            fadeIn(tween(0))
        },
        exit = if (animationsEnabled) {
            fadeOut(tween(NAV_TRANSITION_DURATION_MS))
        } else {
            fadeOut(tween(0))
        },
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .height(48.dp)
                .widthIn(max = 264.dp)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(28.dp),
                )
                .testTag("player_bubble_expanded_pill"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = isQuran,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_pill_prev_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipPrevious,
                        contentDescription = "পূর্ববর্তী আয়াত",
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = pillLine,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenFullPlayer)
                        .padding(horizontal = 4.dp, vertical = 10.dp)
                        .testTag("player_pill_open_full_button"),
                )
                IconButton(
                    onClick = onNext,
                    enabled = isQuran,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_pill_next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = "পরবর্তী আয়াত",
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_pill_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "প্লেয়ার সেটিংস",
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

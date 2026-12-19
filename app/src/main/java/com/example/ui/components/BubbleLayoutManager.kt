package com.example.ui.components

import kotlin.math.abs
import kotlin.math.hypot

data class BubblePlacement(
    val xPx: Float,
    val yPx: Float,
    val edgeRight: Boolean,
)

data class DualBubbleLayout(
    val ai: BubblePlacement,
    val player: BubblePlacement,
)

/**
 * Single coordinate manager guaranteeing the AI chat bubble and the floating player bubble
 * NEVER overlap, while staying clear of screen edges, system bars, and keyboard insets.
 *
 * Defaults:
 *  - AI chat bubble: RIGHT edge (edgeRight = true)
 *  - Player bubble: LEFT edge (edgeRight = false)
 * If both are snapped to the same edge and vertically closer than (avgSize + gap),
 * the player bubble shifts vertically (up or down, whichever stays inside bounds) so they never overlap.
 */
object BubbleLayoutManager {
    const val EDGE_MARGIN_DP = 14f
    const val AI_BUBBLE_SIZE_DP = 56f
    const val PLAYER_BUBBLE_SIZE_DP = 52f
    const val MIN_VERTICAL_GAP_DP = 12f
    const val DISMISS_TARGET_SIZE_DP = 56f
    const val DISMISS_BOTTOM_MARGIN_DP = 24f

    fun snapToRightEdge(bubbleCenterX: Float, containerWidthPx: Float): Boolean {
        if (containerWidthPx <= 0f) return true
        return bubbleCenterX >= containerWidthPx / 2f
    }

    fun clampYFraction(rawTopY: Float, maxTopY: Float): Float {
        if (maxTopY <= 0f) return 0.72f
        return (rawTopY / maxTopY).coerceIn(0.06f, 0.94f)
    }

    fun computeDualLayout(
        containerWidthPx: Float,
        containerHeightPx: Float,
        aiSizePx: Float,
        playerSizePx: Float,
        marginPx: Float,
        gapPx: Float,
        aiVisible: Boolean,
        aiEdgeRight: Boolean,
        aiYFraction: Float,
        playerVisible: Boolean,
        playerEdgeRight: Boolean,
        playerYFraction: Float,
    ): DualBubbleLayout {
        val aiMinX = marginPx.coerceAtLeast(0f)
        val aiMaxX = (containerWidthPx - aiSizePx - marginPx).coerceAtLeast(aiMinX)
        val aiMaxY = (containerHeightPx - aiSizePx - marginPx).coerceAtLeast(0f)
        val aiX = if (aiEdgeRight) aiMaxX else aiMinX
        val aiY = (aiYFraction.coerceIn(0.06f, 0.94f) * aiMaxY).coerceIn(0f, aiMaxY)

        val pMinX = marginPx.coerceAtLeast(0f)
        val pMaxX = (containerWidthPx - playerSizePx - marginPx).coerceAtLeast(pMinX)
        val pMaxY = (containerHeightPx - playerSizePx - marginPx).coerceAtLeast(0f)
        val pX = if (playerEdgeRight) pMaxX else pMinX
        var pY = (playerYFraction.coerceIn(0.06f, 0.94f) * pMaxY).coerceIn(0f, pMaxY)

        if (aiVisible && playerVisible && aiEdgeRight == playerEdgeRight) {
            val requiredDistance = (aiSizePx / 2f) + (playerSizePx / 2f) + gapPx
            val aiCenterY = aiY + aiSizePx / 2f
            val pCenterY = pY + playerSizePx / 2f
            if (abs(pCenterY - aiCenterY) < requiredDistance) {
                val aboveY = aiY - playerSizePx - gapPx
                val belowY = aiY + aiSizePx + gapPx
                pY = when {
                    aboveY >= 0f -> aboveY
                    belowY <= pMaxY -> belowY
                    else -> if (aiY > pMaxY / 2f) 0f else pMaxY
                }.coerceIn(0f, pMaxY)
            }
        }

        return DualBubbleLayout(
            ai = BubblePlacement(xPx = aiX, yPx = aiY, edgeRight = aiEdgeRight),
            player = BubblePlacement(xPx = pX, yPx = pY, edgeRight = playerEdgeRight),
        )
    }

    fun isInsideDismissTarget(
        bubbleCenterX: Float,
        bubbleCenterY: Float,
        targetCenterX: Float,
        targetCenterY: Float,
        hitRadiusPx: Float,
    ): Boolean = hypot(bubbleCenterX - targetCenterX, bubbleCenterY - targetCenterY) <= hitRadiusPx

    fun shouldFlingDismiss(totalDragDownPx: Float, dismissThresholdPx: Float): Boolean =
        totalDragDownPx >= dismissThresholdPx
}

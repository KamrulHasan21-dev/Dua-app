package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

const val NAV_TRANSITION_DURATION_MS = 220
const val CARD_FADE_DURATION_MS = 180

val NAV_ENTER_SLIDE_SPEC: FiniteAnimationSpec<IntOffset> = tween(
    durationMillis = NAV_TRANSITION_DURATION_MS,
    easing = FastOutSlowInEasing,
)

val NAV_FADE_SPEC: FiniteAnimationSpec<Float> = tween(
    durationMillis = NAV_TRANSITION_DURATION_MS,
    easing = FastOutSlowInEasing,
)

val CARD_FADE_SPEC: FiniteAnimationSpec<Float> = tween(
    durationMillis = CARD_FADE_DURATION_MS,
    easing = FastOutSlowInEasing,
)

val PRESS_SPRING_SPEC: SpringSpec<Float> = spring(
    dampingRatio = 0.8f,
    stiffness = 800f,
)

@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) != 0f
        } catch (_: Exception) {
            true
        }
    }
}

@Composable
fun Modifier.pressScale(
    animationsEnabled: Boolean,
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    if (!animationsEnabled) return this
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = PRESS_SPRING_SPEC,
        label = "press_scale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

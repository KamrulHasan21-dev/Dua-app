package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AppLogoBadge
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalAdaptiveColors
import kotlinx.coroutines.delay

/**
 * Screen 1 — Splash matching the attached reference design:
 * centered deep-green rounded-square mosque icon, bold "Adaptive Dua",
 * muted "Dua • Quran • AI", small circular loader near bottom, and
 * soft flowing green wave curves.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    autoAdvanceDelayMs: Long = 850L,
) {
    val extra = LocalAdaptiveColors.current

    LaunchedEffect(Unit) {
        if (autoAdvanceDelayMs > 0L) {
            delay(autoAdvanceDelayMs)
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("splash_screen"),
    ) {
        // Subtle flowing green wave curves at bottom
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter),
        ) {
            val w = size.width
            val h = size.height

            val backWave = Path().apply {
                moveTo(0f, h * 0.28f)
                cubicTo(w * 0.30f, h * 0.04f, w * 0.62f, h * 0.56f, w, h * 0.22f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = backWave,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        extra.splashWaveSecondary.copy(alpha = 0.85f),
                        extra.splashWavePrimary.copy(alpha = 0.35f),
                    ),
                ),
            )

            val frontWave = Path().apply {
                moveTo(0f, h * 0.52f)
                cubicTo(w * 0.28f, h * 0.82f, w * 0.72f, h * 0.30f, w, h * 0.62f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = frontWave,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        extra.splashWavePrimary.copy(alpha = 0.75f),
                        extra.splashWaveSecondary.copy(alpha = 0.20f),
                    ),
                ),
            )
        }

        // Centered brand lockup
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppLogoBadge(
                size = 96.dp,
                cornerRadius = 24.dp,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Adaptive Dua",
                fontFamily = InterFontFamily,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Dua • Quran • AI",
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Small circular loader near bottom
        CircularProgressIndicator(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 52.dp)
                .size(30.dp),
            strokeWidth = 3.dp,
            strokeCap = StrokeCap.Round,
            color = MaterialTheme.colorScheme.primary,
            trackColor = extra.playingBorder.copy(alpha = 0.45f),
        )
    }
}

@Preview(name = "Splash Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SplashScreenLightPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.LIGHT) {
        SplashScreen(onFinished = {}, autoAdvanceDelayMs = 0L)
    }
}

@Preview(name = "Splash Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SplashScreenDarkPreview() {
    AdaptiveDuaTheme(themeMode = AppThemeMode.DARK) {
        SplashScreen(onFinished = {}, autoAdvanceDelayMs = 0L)
    }
}

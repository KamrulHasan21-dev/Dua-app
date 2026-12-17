package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val key: String, val labelBn: String) {
    SYSTEM("system", "সিস্টেম ডিফল্ট"),
    LIGHT("light", "হালকা (Light)"),
    DARK("dark", "অন্ধকার (Dark)");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

@Immutable
data class AdaptiveExtraColors(
    val border: Color,
    val primaryDark: Color,
    val primaryLight: Color,
    val secondaryCard: Color,
    val widgetNavy: Color,
    val widgetBlue: Color,
    val widgetPurple: Color,
    val widgetText: Color,
)

val LocalAdaptiveColors = staticCompositionLocalOf {
    AdaptiveExtraColors(
        border = LightBorder,
        primaryDark = LightPrimaryDark,
        primaryLight = LightPrimaryLight,
        secondaryCard = LightSecondary,
        widgetNavy = WidgetNavy,
        widgetBlue = WidgetBlue,
        widgetPurple = WidgetPurple,
        widgetText = WidgetWhiteText,
    )
}

private val AdaptiveLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryLight,
    onPrimaryContainer = LightPrimaryDark,
    secondary = LightSecondary,
    onSecondary = LightText,
    secondaryContainer = LightSecondary,
    onSecondaryContainer = LightText,
    tertiary = WidgetBlue,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSecondary,
    onSurfaceVariant = LightSecondaryText,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = ErrorRed,
    onError = Color.White,
)

private val AdaptiveDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF072B21),
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkPrimary,
    secondary = DarkSecondary,
    onSecondary = DarkText,
    secondaryContainer = DarkSecondary,
    onSecondaryContainer = DarkText,
    tertiary = WidgetBlue,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSecondary,
    onSurfaceVariant = DarkSecondaryText,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = ErrorRedDark,
    onError = Color(0xFF601410),
)

val AdaptiveDuaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AdaptiveDuaTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) AdaptiveDarkColorScheme else AdaptiveLightColorScheme
    val extraColors = AdaptiveExtraColors(
        border = if (isDark) DarkBorder else LightBorder,
        primaryDark = LightPrimaryDark,
        primaryLight = if (isDark) DarkPrimaryContainer else LightPrimaryLight,
        secondaryCard = if (isDark) DarkSecondary else LightSecondary,
        widgetNavy = WidgetNavy,
        widgetBlue = WidgetBlue,
        widgetPurple = WidgetPurple,
        widgetText = WidgetWhiteText,
    )

    androidx.compose.runtime.CompositionLocalProvider(LocalAdaptiveColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AdaptiveDuaTypography,
            shapes = AdaptiveDuaShapes,
            content = content,
        )
    }
}

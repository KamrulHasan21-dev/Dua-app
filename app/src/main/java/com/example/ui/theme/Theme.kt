package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val key: String, val labelBn: String) {
    SYSTEM("system", "সিস্টেম"),
    LIGHT("light", "আলো"),
    DARK("dark", "অন্ধকার");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AppAccentColor(
    val key: String,
    val labelBn: String,
    val lightPrimary: Color,
    val lightPrimaryDark: Color,
    val lightContainer: Color,
    val lightBorder: Color,
    val lightHeroStart: Color,
    val lightHeroEnd: Color,
    val darkPrimary: Color,
    val darkPrimaryDark: Color,
    val darkContainer: Color,
    val darkBorder: Color,
    val darkHeroStart: Color,
    val darkHeroEnd: Color,
) {
    GREEN(
        key = "green",
        labelBn = "সবুজ",
        lightPrimary = LightPrimary,
        lightPrimaryDark = LightPrimaryDark,
        lightContainer = LightPrimaryLight,
        lightBorder = LightPrimaryBorder,
        lightHeroStart = LightHeroGradientStart,
        lightHeroEnd = LightHeroGradientEnd,
        darkPrimary = DarkPrimary,
        darkPrimaryDark = DarkPrimaryDark,
        darkContainer = DarkPrimaryContainer,
        darkBorder = DarkPrimaryBorder,
        darkHeroStart = DarkHeroGradientStart,
        darkHeroEnd = DarkHeroGradientEnd,
    ),
    BLUE(
        key = "blue",
        labelBn = "নীল",
        lightPrimary = Color(0xFF2563EB),
        lightPrimaryDark = Color(0xFF1D4ED8),
        lightContainer = Color(0xFFE8F0FE),
        lightBorder = Color(0xFFBFDBFE),
        lightHeroStart = Color(0xFF3B82F6),
        lightHeroEnd = Color(0xFF1E40AF),
        darkPrimary = Color(0xFF60A5FA),
        darkPrimaryDark = Color(0xFF2563EB),
        darkContainer = Color(0xFF172554),
        darkBorder = Color(0xFF1E3A8A),
        darkHeroStart = Color(0xFF2563EB),
        darkHeroEnd = Color(0xFF172554),
    ),
    PURPLE(
        key = "purple",
        labelBn = "বেগুনি",
        lightPrimary = Color(0xFF7C3AED),
        lightPrimaryDark = Color(0xFF5B21B6),
        lightContainer = Color(0xFFF3E8FF),
        lightBorder = Color(0xFFDDD6FE),
        lightHeroStart = Color(0xFF8B5CF6),
        lightHeroEnd = Color(0xFF5B21B6),
        darkPrimary = Color(0xFFA78BFA),
        darkPrimaryDark = Color(0xFF7C3AED),
        darkContainer = Color(0xFF2E1065),
        darkBorder = Color(0xFF4C1D95),
        darkHeroStart = Color(0xFF6D28D9),
        darkHeroEnd = Color(0xFF2E1065),
    ),
    PINK(
        key = "pink",
        labelBn = "গোলাপি",
        lightPrimary = Color(0xFFDB2777),
        lightPrimaryDark = Color(0xFF9D174D),
        lightContainer = Color(0xFFFCE7F3),
        lightBorder = Color(0xFFFBCFE8),
        lightHeroStart = Color(0xFFEC4899),
        lightHeroEnd = Color(0xFF9D174D),
        darkPrimary = Color(0xFFF472B6),
        darkPrimaryDark = Color(0xFFDB2777),
        darkContainer = Color(0xFF500724),
        darkBorder = Color(0xFF831843),
        darkHeroStart = Color(0xFFBE185D),
        darkHeroEnd = Color(0xFF500724),
    ),
    ORANGE(
        key = "orange",
        labelBn = "কমলা",
        lightPrimary = Color(0xFFEA580C),
        lightPrimaryDark = Color(0xFFC2410C),
        lightContainer = Color(0xFFFFEDD5),
        lightBorder = Color(0xFFFED7AA),
        lightHeroStart = Color(0xFFF97316),
        lightHeroEnd = Color(0xFFC2410C),
        darkPrimary = Color(0xFFFB923C),
        darkPrimaryDark = Color(0xFFEA580C),
        darkContainer = Color(0xFF431407),
        darkBorder = Color(0xFF7C2D12),
        darkHeroStart = Color(0xFFC2410C),
        darkHeroEnd = Color(0xFF431407),
    );

    companion object {
        fun fromKey(key: String?): AppAccentColor =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: GREEN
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
    // Extended reference tokens
    val surfaceSubtle: Color = LightSurfaceSubtle,
    val chipTrack: Color = LightSecondary,
    val divider: Color = LightBorder,
    val heartRed: Color = HeartRed,
    val playingTint: Color = LightPrimaryLight,
    val playingBorder: Color = LightPrimaryBorder,
    val heroGradientStart: Color = LightHeroGradientStart,
    val heroGradientEnd: Color = LightHeroGradientEnd,
    val splashWavePrimary: Color = LightSplashWavePrimary,
    val splashWaveSecondary: Color = LightSplashWaveSecondary,
    val iconMorning: Color = CategorySunAmber,
    val iconNight: Color = CategoryMoonViolet,
    val iconFood: Color = CategoryFoodOrange,
    val iconTravel: Color = CategoryTravelBlue,
    val iconHealing: Color = CategoryHealingRed,
    val iconPrayer: Color = CategoryPrayerGreen,
    val iconFamily: Color = CategoryFamilyPink,
    val iconRizq: Color = CategoryRizqTeal,
    val iconProtection: Color = CategoryProtectionIndigo,
    val iconForgiveness: Color = CategoryForgivenessSky,
    val iconGratitude: Color = CategoryGratitudeEmerald,
    val iconQuran: Color = CategoryQuranJade,
    val accentColor: AppAccentColor = AppAccentColor.GREEN,
    val isDark: Boolean = false,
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

val AdaptiveDuaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AdaptiveDuaTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    accentColor: AppAccentColor = AppAccentColor.GREEN,
    appFontScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentColor.darkPrimary,
            onPrimary = Color(0xFF0B120E),
            primaryContainer = accentColor.darkContainer,
            onPrimaryContainer = accentColor.darkPrimary,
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
            surfaceVariant = DarkSurfaceSubtle,
            onSurfaceVariant = DarkSecondaryText,
            outline = DarkBorder,
            outlineVariant = DarkBorder,
            error = ErrorRedDark,
            onError = Color(0xFF601410),
        )
    } else {
        lightColorScheme(
            primary = accentColor.lightPrimary,
            onPrimary = Color.White,
            primaryContainer = accentColor.lightContainer,
            onPrimaryContainer = accentColor.lightPrimaryDark,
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
            surfaceVariant = LightSurfaceSubtle,
            onSurfaceVariant = LightSecondaryText,
            outline = LightBorder,
            outlineVariant = LightBorder,
            error = ErrorRed,
            onError = Color.White,
        )
    }

    val extraColors = AdaptiveExtraColors(
        border = if (isDark) DarkBorder else LightBorder,
        primaryDark = if (isDark) accentColor.darkPrimaryDark else accentColor.lightPrimaryDark,
        primaryLight = if (isDark) accentColor.darkContainer else accentColor.lightContainer,
        secondaryCard = if (isDark) DarkSecondary else LightSecondary,
        widgetNavy = WidgetNavy,
        widgetBlue = WidgetBlue,
        widgetPurple = WidgetPurple,
        widgetText = WidgetWhiteText,
        surfaceSubtle = if (isDark) DarkSurfaceSubtle else LightSurfaceSubtle,
        chipTrack = if (isDark) DarkSecondary else LightSecondary,
        divider = if (isDark) DarkBorder else LightBorder,
        heartRed = HeartRed,
        playingTint = if (isDark) accentColor.darkContainer else accentColor.lightContainer,
        playingBorder = if (isDark) accentColor.darkBorder else accentColor.lightBorder,
        heroGradientStart = if (isDark) accentColor.darkHeroStart else accentColor.lightHeroStart,
        heroGradientEnd = if (isDark) accentColor.darkHeroEnd else accentColor.lightHeroEnd,
        splashWavePrimary = if (isDark) accentColor.darkContainer else accentColor.lightContainer,
        splashWaveSecondary = if (isDark) DarkSplashWaveSecondary else accentColor.lightContainer.copy(alpha = 0.55f),
        accentColor = accentColor,
        isDark = isDark,
    )

    val baseDensity = LocalDensity.current
    val clampedScale = appFontScale.coerceIn(0.85f, 1.35f)
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * clampedScale).coerceIn(0.75f, 2.2f),
    )

    CompositionLocalProvider(
        LocalAdaptiveColors provides extraColors,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AdaptiveDuaTypography,
            shapes = AdaptiveDuaShapes,
            content = content,
        )
    }
}

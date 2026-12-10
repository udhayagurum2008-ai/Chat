package com.example.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

enum class ChatWallpaper {
    MIDNIGHT_GRID,
    CONSTELLATION,
    MINIMAL,
}

val LocalReduceMotion = staticCompositionLocalOf { false }

private val MidnightDarkColorScheme = darkColorScheme(
    primary = SignalTeal,
    onPrimary = OnSignalTeal,
    primaryContainer = Color(0xFF0E3934),
    onPrimaryContainer = SignalTeal,
    secondary = SentIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF232B5C),
    onSecondaryContainer = Color(0xFFD6DCFF),
    tertiary = CampusGold,
    onTertiary = Color(0xFF2A1E00),
    tertiaryContainer = Color(0xFF3E3010),
    onTertiaryContainer = CampusGold,
    error = AlertRed,
    onError = Color.White,
    errorContainer = Color(0xFF47121A),
    onErrorContainer = Color(0xFFFFB4BC),
    background = MidnightBackground,
    onBackground = MidnightText,
    surface = MidnightSurface,
    onSurface = MidnightText,
    surfaceVariant = MidnightRaised,
    onSurfaceVariant = MidnightMuted,
    outline = MidnightOutline,
    outlineVariant = Color(0xFF1F284D),
    surfaceContainerLowest = MidnightBackground,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightRaised,
    surfaceContainerHighest = Color(0xFF232D56),
)

private val CampusLightColorScheme = lightColorScheme(
    primary = DaylightIndigo,
    onPrimary = Color.White,
    primaryContainer = DaylightSentBubble,
    onPrimaryContainer = Color(0xFF192478),
    secondary = DaylightTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F7F0),
    onSecondaryContainer = Color(0xFF04443B),
    tertiary = DaylightGold,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFF0C7),
    onTertiaryContainer = Color(0xFF4A3300),
    error = DaylightAlertRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF6B0915),
    background = DaylightBackground,
    onBackground = DaylightText,
    surface = DaylightSurface,
    onSurface = DaylightText,
    surfaceVariant = DaylightRaised,
    onSurfaceVariant = DaylightMuted,
    outline = DaylightOutline,
    outlineVariant = Color(0xFFE3E9FA),
    surfaceContainerLowest = DaylightSurface,
    surfaceContainerLow = DaylightBackground,
    surfaceContainer = DaylightSurface,
    surfaceContainerHigh = DaylightRaised,
    surfaceContainerHighest = Color(0xFFE2E8FC),
)

@Composable
fun CampusMeshTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    textSize: ChatTextSize = ChatTextSize.DEFAULT,
    reduceMotionPreference: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val systemReduceMotion = remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
    val reduceMotion = reduceMotionPreference || systemReduceMotion

    val colorScheme = if (useDark) MidnightDarkColorScheme else CampusLightColorScheme
    val extendedColors = if (useDark) DarkCampusExtendedColors else LightCampusExtendedColors
    val typography = remember(textSize) { buildCampusTypography(textSize) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(
        LocalCampusColors provides extendedColors,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = CampusShapes,
            content = content,
        )
    }
}

package com.cinedisc.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.cinedisc.app.data.settings.ThemeMode

// "Archival Gallery" light palette: cool archival canvas with crisp white cards & royal sapphire accent.
private val LightColors = lightColorScheme(
    primary = Color(0xFF3547B0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFE3FF),
    onPrimaryContainer = Color(0xFF091657),
    secondary = Color(0xFF4E5673),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E7F7),
    onSecondaryContainer = Color(0xFF161D35),
    tertiary = Color(0xFF9A5B00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDFB3),
    onTertiaryContainer = Color(0xFF331B00),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF141724),
    surface = Color(0xFFF6F7FB),
    onSurface = Color(0xFF141724),
    surfaceVariant = Color(0xFFE7EAF4),
    onSurfaceVariant = Color(0xFF52586E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFF1F8),
    surfaceContainerHigh = Color(0xFFE7EAF4),
    surfaceContainerHighest = Color(0xFFDFE3F0),
    outline = Color(0xFF7A8199),
    outlineVariant = Color(0xFFD3D8E6),
)

// "Screening Room" dark palette: deep neutral obsidian slipcase surfaces so poster art pops.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FB0FF),
    onPrimary = Color(0xFF0B1A6B),
    primaryContainer = Color(0xFF23338C),
    onPrimaryContainer = Color(0xFFE1E5FF),
    secondary = Color(0xFFBCC3DF),
    onSecondary = Color(0xFF252D47),
    secondaryContainer = Color(0xFF2F364E),
    onSecondaryContainer = Color(0xFFDEE3F9),
    tertiary = Color(0xFFF5B95B),
    onTertiary = Color(0xFF3E2200),
    tertiaryContainer = Color(0xFF5B3700),
    onTertiaryContainer = Color(0xFFFFDFB3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1018),
    onBackground = Color(0xFFE8EBF5),
    surface = Color(0xFF0E1018),
    onSurface = Color(0xFFE8EBF5),
    surfaceVariant = Color(0xFF23283B),
    onSurfaceVariant = Color(0xFFA4ABC2),
    surfaceContainerLowest = Color(0xFF090B11),
    surfaceContainerLow = Color(0xFF151824),
    surfaceContainer = Color(0xFF1B1F2E),
    surfaceContainerHigh = Color(0xFF23283B),
    surfaceContainerHighest = Color(0xFF2C3248),
    outline = Color(0xFF6F768E),
    outlineVariant = Color(0xFF2A3044),
)

@Immutable
data class CinediscSemanticColors(
    val isDark: Boolean,
    val positive: Color,
    val onPositive: Color,
    val positiveContainer: Color,
    val onPositiveContainer: Color,
    val format4kBg: Color,
    val format4kFg: Color,
    val format4kBorder: Color,
    val formatBlurayBg: Color,
    val formatBlurayFg: Color,
    val formatBlurayBorder: Color,
    val formatDvdBg: Color,
    val formatDvdFg: Color,
)

private val LightSemanticColors = CinediscSemanticColors(
    isDark = false,
    positive = Color(0xFF1B6E35),
    onPositive = Color(0xFFFFFFFF),
    positiveContainer = Color(0xFFD6F5DF),
    onPositiveContainer = Color(0xFF0C3D1C),
    format4kBg = Color(0xFF11131B),
    format4kFg = Color(0xFFF5D27A),
    format4kBorder = Color(0x73F5D27A),
    formatBlurayBg = Color(0xFF0D52BD),
    formatBlurayFg = Color(0xFFFFFFFF),
    formatBlurayBorder = Color(0x590D52BD),
    formatDvdBg = Color(0xFF4A5060),
    formatDvdFg = Color(0xFFFFFFFF),
)

private val DarkSemanticColors = CinediscSemanticColors(
    isDark = true,
    positive = Color(0xFF7AE298),
    onPositive = Color(0xFF003917),
    positiveContainer = Color(0xFF133A22),
    onPositiveContainer = Color(0xFFA3F2B9),
    format4kBg = Color(0xFF11131B),
    format4kFg = Color(0xFFF5D27A),
    format4kBorder = Color(0x73F5D27A),
    formatBlurayBg = Color(0xFF0D52BD),
    formatBlurayFg = Color(0xFFFFFFFF),
    formatBlurayBorder = Color(0x5966A3FF),
    formatDvdBg = Color(0xFF4A5060),
    formatDvdFg = Color(0xFFFFFFFF),
)

val LocalCinediscColors = staticCompositionLocalOf { LightSemanticColors }

/** Refined accent colours for rating badges. */
object RatingColors {
    val imdb = Color(0xFFE5B822)
    val rtFresh = Color(0xFFE84225)
    val rtRotten = Color(0xFF4CA64C)
    val metacriticGood = Color(0xFF4CAF50)
    val metacriticMixed = Color(0xFFE6A817)
    val metacriticBad = Color(0xFFD93B3B)
    val tmdb = Color(0xFF01B4E4)
}

@Composable
fun CinediscTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> DarkColors
        else -> LightColors
    }
    val semanticColors = if (dark) DarkSemanticColors else LightSemanticColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalCinediscColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colors,
            typography = CinediscTypography,
            shapes = CinediscShapes,
            content = content,
        )
    }
}

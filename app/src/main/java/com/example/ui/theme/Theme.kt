package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val KromaDarkColorScheme = darkColorScheme(
    primary = EmberCoral,
    onPrimary = OnEmberCoral,
    primaryContainer = EmberCoralContainer,
    onPrimaryContainer = Color(0xFFFFDAD2),
    secondary = PrismMagenta,
    onSecondary = Color(0xFF280033),
    secondaryContainer = PrismMagentaContainer,
    onSecondaryContainer = Color(0xFFFAD8FF),
    tertiary = ElectricCyan,
    onTertiary = Color(0xFF00252C),
    tertiaryContainer = ElectricCyanContainer,
    onTertiaryContainer = Color(0xFFC4F6FF),
    background = ObsidianBg,
    onBackground = AlabasterText,
    surface = ObsidianSurface,
    onSurface = AlabasterText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = PewterMuted,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF27243A),
    error = CoralRoseError,
    onError = Color(0xFF330008)
)

private val KromaLightColorScheme = lightColorScheme(
    primary = EmberCoralDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDFD7),
    onPrimaryContainer = Color(0xFF3E0E03),
    secondary = PrismMagentaDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6D9FF),
    onSecondaryContainer = Color(0xFF350045),
    tertiary = ElectricCyanDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC2F5FF),
    onTertiaryContainer = Color(0xFF00242B),
    background = DaylightBg,
    onBackground = DaylightInk,
    surface = DaylightSurface,
    onSurface = DaylightInk,
    surfaceVariant = DaylightSurfaceHigh,
    onSurfaceVariant = DaylightMuted,
    outline = DaylightOutline,
    outlineVariant = Color(0xFFEBE6F2),
    error = Color(0xFFBA1A2C),
    onError = Color.White
)

val KromaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun KromaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KromaDarkColorScheme else KromaLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KromaTypography,
        shapes = KromaShapes,
        content = content
    )
}

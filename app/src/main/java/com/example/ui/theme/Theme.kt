package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = GoldGlow,
    onPrimary = MidnightVoid,
    primaryContainer = DeepVioletCard,
    onPrimaryContainer = AmberSpark,
    secondary = OrangeFlame,
    onSecondary = MidnightVoid,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = AmberSpark,
    tertiary = VioletAccentLight,
    onTertiary = MidnightVoid,
    tertiaryContainer = DeepVioletGlow,
    onTertiaryContainer = TextDarkPrimary,
    background = MidnightVoid,
    onBackground = TextDarkPrimary,
    surface = MidnightSurface,
    onSurface = TextDarkPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextDarkSecondary,
    surfaceContainerLowest = MidnightVoid,
    surfaceContainerLow = MidnightIndigo,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = ElevatedSlateHigh,
    outline = MidnightOutline,
    outlineVariant = MidnightOutline.copy(alpha = 0.65f),
    error = CrimsonLight,
    errorContainer = CrimsonContainerDark,
    onError = MidnightVoid,
    onErrorContainer = TextDarkPrimary
)

private val LightColorScheme = lightColorScheme(
    primary = GoldPrimaryLightMode,
    onPrimary = Color.White,
    primaryContainer = AmberContainerLight,
    onPrimaryContainer = Color(0xFF78350F),
    secondary = IndigoPrimaryLightMode,
    onSecondary = Color.White,
    secondaryContainer = IndigoContainerLightMode,
    onSecondaryContainer = IndigoPrimaryLightMode,
    tertiary = EmeraldShield,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = Color(0xFF065F46),
    background = LightBg,
    onBackground = TextLightPrimary,
    surface = LightSurface,
    onSurface = TextLightPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextLightSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainerHigh,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.7f),
    error = CrimsonAlert,
    errorContainer = CrimsonContainerLight,
    onError = Color.White,
    onErrorContainer = Color(0xFF7F1D1D)
)

val UniCoreShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp)
)

@Composable
fun UniCoreTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = UniCoreShapes,
        content = content
    )
}

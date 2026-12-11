package com.example.ui.theme

import android.app.Activity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppThemeMode

@Immutable
data class AetherExtendedColors(
    val hairline: Color,
    val userBubble: Color,
    val onUserBubble: Color,
    val codeBackground: Color,
    val groqAccent: Color,
    val geminiAccent: Color
)

val LocalAetherColors = staticCompositionLocalOf {
    AetherExtendedColors(
        hairline = ObsidianHairline,
        userBubble = ObsidianSurfaceVariant,
        onUserBubble = AlabasterInk,
        codeBackground = CodeBlockDarkBg,
        groqAccent = AmberGroq,
        geminiAccent = EmeraldGemini
    )
}

private val LightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = ObsidianInk,
    secondary = CobaltSecondaryLight,
    onSecondary = Color.White,
    background = IvoryBackground,
    onBackground = ObsidianInk,
    surface = IvorySurface,
    onSurface = ObsidianInk,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = ObsidianMuted,
    outline = IvoryHairline,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorLight
)

private val DarkColorScheme = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = ObsidianBackground,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = AlabasterInk,
    secondary = CobaltSecondaryDark,
    onSecondary = ObsidianBackground,
    secondaryContainer = ObsidianSurfaceVariant,
    onSecondaryContainer = AlabasterInk,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceVariant,
    surfaceContainerHighest = ObsidianSurfaceVariant,
    surfaceTint = Color.Transparent,
    outlineVariant = ObsidianHairline,
    background = ObsidianBackground,
    onBackground = AlabasterInk,
    surface = ObsidianSurface,
    onSurface = AlabasterInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = AlabasterMuted,
    outline = ObsidianHairline,
    error = ErrorDark,
    onError = ObsidianBackground,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorDark
)

private val AetherShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AetherAiTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val extendedColors = if (useDark) {
        AetherExtendedColors(
            hairline = ObsidianHairline,
            userBubble = ObsidianSurfaceVariant,
            onUserBubble = AlabasterInk,
            codeBackground = CodeBlockDarkBg,
            groqAccent = AmberGroq,
            geminiAccent = EmeraldGemini
        )
    } else {
        AetherExtendedColors(
            hairline = IvoryHairline,
            userBubble = IvorySurfaceVariant,
            onUserBubble = ObsidianInk,
            codeBackground = CodeBlockLightBg,
            groqAccent = AmberGroq,
            geminiAccent = EmeraldGemini
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !useDark
                isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(LocalAetherColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AetherTypography,
            shapes = AetherShapes,
            content = content
        )
    }
}

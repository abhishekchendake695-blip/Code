package com.example.ui.theme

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

@Immutable
data class CodePocketColors(
    val codeBackground: Color,
    val codeOnBackground: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val accentCyan: Color,
    val borderSubtle: Color
)

val LocalCodePocketColors = staticCompositionLocalOf {
    CodePocketColors(
        codeBackground = ObsidianCodeBg,
        codeOnBackground = SlateTextPrimary,
        success = EmeraldCode,
        successContainer = EmeraldContainer,
        warning = AmberBuild,
        warningContainer = AmberContainer,
        accentCyan = CyanGlow,
        borderSubtle = SlateBorder
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = ObsidianBg,
    primaryContainer = CyanMuted,
    onPrimaryContainer = SlateTextPrimary,
    secondary = EmeraldCode,
    onSecondary = ObsidianBg,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = SlateTextPrimary,
    tertiary = AmberBuild,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = SlateTextPrimary,
    background = ObsidianBg,
    onBackground = SlateTextPrimary,
    surface = ObsidianSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerHigh = ObsidianCardElevated,
    outline = SlateBorder,
    error = CoralError,
    onError = ObsidianBg,
    errorContainer = CoralContainer,
    onErrorContainer = SlateTextPrimary
)

private val LightColorScheme = lightColorScheme(
    primary = CyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

val CodePocketShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CodePocketTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extras = if (darkTheme) {
        CodePocketColors(
            codeBackground = ObsidianCodeBg,
            codeOnBackground = SlateTextPrimary,
            success = EmeraldCode,
            successContainer = EmeraldContainer,
            warning = AmberBuild,
            warningContainer = AmberContainer,
            accentCyan = CyanGlow,
            borderSubtle = SlateBorder
        )
    } else {
        CodePocketColors(
            codeBackground = LightCodeBg,
            codeOnBackground = SlateTextPrimary,
            success = Color(0xFF059669),
            successContainer = Color(0xFFD1FAE5),
            warning = Color(0xFFD97706),
            warningContainer = Color(0xFFFEF3C7),
            accentCyan = CyanDeep,
            borderSubtle = LightBorder
        )
    }

    CompositionLocalProvider(LocalCodePocketColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CodePocketTypography,
            shapes = CodePocketShapes,
            content = content
        )
    }
}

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
data class VaultSurfaceColors(
    val sidebar: Color,
    val border: Color,
    val borderSubtle: Color,
    val subtleSurface: Color,
    val isDark: Boolean
)

val LocalVaultColors = staticCompositionLocalOf {
    VaultSurfaceColors(
        sidebar = LightSidebar,
        border = LightBorder,
        borderSubtle = LightBorderSubtle,
        subtleSurface = LightSurfaceSubtle,
        isDark = false
    )
}

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceSubtle,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorderSubtle,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorderSubtle,
    error = DarkError,
    onError = Color.White,
    errorContainer = DarkErrorContainer
)

val VaultShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun TeleVaultTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val vaultColors = if (darkTheme) {
        VaultSurfaceColors(
            sidebar = DarkSidebar,
            border = DarkBorder,
            borderSubtle = DarkBorderSubtle,
            subtleSurface = DarkSurfaceSubtle,
            isDark = true
        )
    } else {
        VaultSurfaceColors(
            sidebar = LightSidebar,
            border = LightBorder,
            borderSubtle = LightBorderSubtle,
            subtleSurface = LightSurfaceSubtle,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalVaultColors provides vaultColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = VaultShapes,
            content = content
        )
    }
}

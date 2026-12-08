package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val CustomColorScheme = lightColorScheme(
    primary = TextWhite,
    secondary = LotusGold,
    tertiary = LotusCopper,
    background = CalmBackground,
    surface = CalmSurface,
    surfaceVariant = CalmSurfaceVariant,
    onPrimary = CalmBackground,
    onSecondary = TextWhite,
    onTertiary = CalmBackground,
    onBackground = TextWhite,
    onSurface = TextWhite,
    onSurfaceVariant = TextGold
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false, // Use our gorgeous warm light sand theme by default
    content: @Composable () -> Unit,
) {
    // Both map to the same high-contrast Bold Typography Sand theme
    val colorScheme = CustomColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

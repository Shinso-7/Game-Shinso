package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ApocalypseColorScheme = darkColorScheme(
    primary = ChronoCyan,
    onPrimary = Obsidian,
    primaryContainer = SteelSurface,
    onPrimaryContainer = ChronoCyan,
    secondary = AmberBlast,
    onSecondary = Obsidian,
    secondaryContainer = GraphiteCard,
    onSecondaryContainer = SolarGold,
    tertiary = VoidViolet,
    onTertiary = TextPrimary,
    background = Obsidian,
    onBackground = TextPrimary,
    surface = SlateAbyss,
    onSurface = TextPrimary,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = TextSecondary,
    error = CrimsonCore,
    onError = TextPrimary,
    outline = BorderGlass,
)

private val ApocalypseShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun ApocalypseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ApocalypseColorScheme,
        typography = Typography,
        shapes = ApocalypseShapes,
        content = content,
    )
}

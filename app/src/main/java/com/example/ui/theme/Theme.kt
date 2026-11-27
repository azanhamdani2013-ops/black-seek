package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BlackSeekerColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianBlack,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldBright,
    secondary = CyanVwap,
    onSecondary = ObsidianBlack,
    secondaryContainer = TerminalCardElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = AmberNeutral,
    onTertiary = ObsidianBlack,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberNeutral,
    error = CrimsonBearish,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonBearish,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = TerminalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TerminalCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = TerminalSurface,
    surfaceContainer = TerminalCard,
    surfaceContainerHigh = TerminalCardElevated,
    outline = TerminalBorder,
    outlineVariant = TerminalGridLine
)

private val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BlackSeekerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BlackSeekerColorScheme,
        typography = TerminalTypography,
        shapes = TerminalShapes,
        content = content
    )
}

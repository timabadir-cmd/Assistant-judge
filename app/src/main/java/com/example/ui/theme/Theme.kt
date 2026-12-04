package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JudicialDarkColorScheme = darkColorScheme(
    primary = ImperialGold,
    onPrimary = ObsidianMidnight,
    primaryContainer = ImperialGoldSoft,
    onPrimaryContainer = ImperialGoldBright,
    secondary = EmeraldTeal,
    onSecondary = ObsidianMidnight,
    secondaryContainer = EmeraldTealContainer,
    onSecondaryContainer = EmeraldTeal,
    tertiary = VioletIndigo,
    onTertiary = ObsidianMidnight,
    tertiaryContainer = VioletIndigoContainer,
    onTertiaryContainer = VioletIndigo,
    background = ObsidianMidnight,
    onBackground = IvoryParchment,
    surface = JudicialNavyDeep,
    onSurface = IvoryParchment,
    surfaceVariant = JudicialNavyCard,
    onSurfaceVariant = SoftSilver,
    surfaceContainerLowest = ObsidianMidnight,
    surfaceContainerLow = JudicialNavyDeep,
    surfaceContainer = JudicialNavyCard,
    surfaceContainerHigh = JudicialNavyElevated,
    outline = JudicialBorder,
    outlineVariant = JudicialBorder.copy(alpha = 0.55f),
    error = CrimsonCoral,
    onError = ObsidianMidnight,
    errorContainer = CrimsonCoralContainer,
    onErrorContainer = CrimsonCoral
)

val JudicialShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NuhJudicialTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JudicialDarkColorScheme,
        typography = AppTypography,
        shapes = JudicialShapes,
        content = content
    )
}

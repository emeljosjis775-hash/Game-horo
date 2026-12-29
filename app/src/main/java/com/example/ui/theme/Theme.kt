package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DesaKelamColorScheme = darkColorScheme(
    primary = LanternAmber,
    onPrimary = ObsidianBg,
    primaryContainer = LanternAmberDim,
    onPrimaryContainer = LanternAmberBright,
    secondary = SpectralTeal,
    onSecondary = ObsidianBg,
    secondaryContainer = ColorTokens.TealContainer,
    onSecondaryContainer = SpectralTealBright,
    tertiary = RitualCrimson,
    onTertiary = MistText,
    tertiaryContainer = RitualCrimsonDeep,
    onTertiaryContainer = RitualCrimsonBright,
    background = ObsidianBg,
    onBackground = MistText,
    surface = ObsidianSurface,
    onSurface = MistText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = MistTextMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ColorTokens.ElevatedSurface,
    outline = FogBorder,
    outlineVariant = ColorTokens.SubtleBorder,
    error = RitualCrimsonBright,
    onError = ObsidianBg,
    errorContainer = RitualCrimsonDeep,
    onErrorContainer = RitualCrimsonBright
)

private object ColorTokens {
    val TealContainer = androidx.compose.ui.graphics.Color(0xFF132A2E)
    val ElevatedSurface = androidx.compose.ui.graphics.Color(0xFF232E3A)
    val SubtleBorder = androidx.compose.ui.graphics.Color(0xFF1D2732)
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun DesaKelamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DesaKelamColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

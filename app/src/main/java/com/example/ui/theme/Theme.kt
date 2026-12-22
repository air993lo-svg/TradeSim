package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderCompat = androidx.compose.ui.graphics.Color(0xFF28334A)

private val TradeSimDarkColorScheme = darkColorScheme(
    primary = BullEmerald,
    onPrimary = TextOnAccent,
    primaryContainer = BullEmeraldSoft,
    onPrimaryContainer = BullEmerald,
    secondary = AccentCyan,
    onSecondary = TextOnAccent,
    secondaryContainer = AccentCyanSoft,
    onSecondaryContainer = AccentCyan,
    tertiary = WarningAmber,
    onTertiary = TextOnAccent,
    tertiaryContainer = WarningAmberSoft,
    onTertiaryContainer = WarningAmber,
    background = ObsidianCanvas,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = SlateHighlight,
    surfaceContainerHighest = ColorBorderCompat,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = BearRed,
    onError = TextPrimary,
    errorContainer = BearRedSoft,
    onErrorContainer = BearRed
)

private val TradeSimShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TradeSimTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TradeSimDarkColorScheme,
        typography = TradeSimTypography,
        shapes = TradeSimShapes,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TerminalDarkColorScheme = darkColorScheme(
    primary = PurchaseEmerald,
    onPrimary = TerminalBg,
    primaryContainer = PurchaseEmeraldMuted,
    onPrimaryContainer = PurchaseEmeraldText,
    secondary = AwardSky,
    onSecondary = TerminalBg,
    secondaryContainer = AwardSkyBg,
    onSecondaryContainer = AwardSky,
    tertiary = GiftAmber,
    onTertiary = TerminalBg,
    tertiaryContainer = GiftAmberBg,
    onTertiaryContainer = GiftAmber,
    background = TerminalBg,
    onBackground = TextPrimary,
    surface = TerminalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TerminalSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = TerminalSurface,
    surfaceContainer = TerminalSurfaceElevated,
    surfaceContainerHigh = TerminalSurfaceHighest,
    outline = TerminalBorder,
    outlineVariant = TerminalBorderSubtle,
    error = ErrorRed,
    onError = TextPrimary,
    errorContainer = ErrorRedBg,
    onErrorContainer = SaleCrimson
)

private val TerminalLightColorScheme = lightColorScheme(
    primary = LightPurchaseEmerald,
    onPrimary = LightSurface,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = ErrorRed
)

val TerminalShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun SecMonitorTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TerminalDarkColorScheme else TerminalLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = TerminalTypography,
        shapes = TerminalShapes,
        content = content
    )
}

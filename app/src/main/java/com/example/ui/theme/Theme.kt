package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

// Luxury Bubble & Overlay Spacing / Shape Design Tokens (4/8pt grid)
object DiyaTokens {
    val ScreenPadding = 18.dp
    val SectionGap = 24.dp
    val ItemGap = 10.dp
    val CardPadding = 16.dp
    val RowMinHeight = 58.dp
    val IconContainerSize = 38.dp
    val IconContainerRadius = 12.dp
    val IconSize = 20.dp
    val ButtonHeight = 50.dp

    val CardRadius = 22.dp
    val BubbleRadius = 24.dp
    val ButtonRadius = 18.dp
    val InputRadius = 22.dp
    val ChipRadius = 20.dp
    val SheetRadius = 28.dp
    val PillRadius = 999.dp

    val MotionDurationMs = 200
}

val DiyaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(DiyaTokens.ChipRadius),
    medium = RoundedCornerShape(DiyaTokens.InputRadius),
    large = RoundedCornerShape(DiyaTokens.CardRadius),
    extraLarge = RoundedCornerShape(DiyaTokens.SheetRadius),
)

private val DiyaLightScheme = lightColorScheme(
    primary = DiyaGold,
    onPrimary = DiyaOnGold,
    primaryContainer = DiyaGoldTint,
    onPrimaryContainer = DiyaGoldDeep,
    secondary = DiyaObsidian,
    onSecondary = DiyaOnObsidian,
    secondaryContainer = DiyaSurfaceRaised,
    onSecondaryContainer = DiyaTextPrimary,
    tertiary = DiyaSuccess,
    onTertiary = DiyaSurface,
    background = DiyaBackground,
    onBackground = DiyaTextPrimary,
    surface = DiyaSurface,
    onSurface = DiyaTextPrimary,
    surfaceVariant = DiyaSurfaceRaised,
    onSurfaceVariant = DiyaTextSecondary,
    surfaceContainerLowest = DiyaSurface,
    surfaceContainerLow = DiyaBackground,
    surfaceContainer = DiyaSurfaceRaised,
    surfaceContainerHigh = DiyaSurfaceRaised,
    surfaceContainerHighest = DiyaSurfacePressed,
    outline = DiyaBorder,
    outlineVariant = DiyaDividerColor,
    error = DiyaError,
    onError = DiyaSurface,
    errorContainer = DiyaErrorTint,
    onErrorContainer = DiyaError,
    scrim = DiyaScrim,
)

@Composable
fun DiyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DiyaLightScheme,
        typography = DiyaTypography,
        shapes = DiyaShapes,
        content = content,
    )
}

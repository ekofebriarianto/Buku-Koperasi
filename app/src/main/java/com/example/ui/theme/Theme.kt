package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightCooperativeColorScheme = lightColorScheme(
    primary = LeafGreenPrimary,
    onPrimary = LeafGreenOnPrimary,
    primaryContainer = LeafGreenContainer,
    onPrimaryContainer = LeafGreenOnContainer,
    secondary = TobaccoBrownSecondary,
    onSecondary = TobaccoBrownOnSecondary,
    secondaryContainer = TobaccoBrownContainer,
    onSecondaryContainer = TobaccoBrownOnContainer,
    tertiary = HarvestGoldTertiary,
    onTertiary = HarvestGoldOnTertiary,
    tertiaryContainer = HarvestGoldContainer,
    onTertiaryContainer = HarvestGoldOnContainer,
    background = ParchmentBackground,
    onBackground = ParchmentOnBackground,
    surface = PassbookSurface,
    onSurface = PassbookOnSurface,
    surfaceVariant = LedgerStripeSurface,
    onSurfaceVariant = LedgerOnSurfaceVariant,
    outline = LedgerOutline,
    outlineVariant = LedgerOutlineVariant,
    error = LightErrorColor,
    onError = LightOnErrorColor,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

private val DarkCooperativeColorScheme = darkColorScheme(
    primary = DarkLeafGreenPrimary,
    onPrimary = DarkLeafGreenOnPrimary,
    primaryContainer = DarkLeafGreenContainer,
    onPrimaryContainer = DarkLeafGreenOnContainer,
    secondary = DarkTobaccoBrownSecondary,
    onSecondary = DarkTobaccoBrownOnSecondary,
    secondaryContainer = DarkTobaccoBrownContainer,
    onSecondaryContainer = DarkTobaccoBrownOnContainer,
    tertiary = DarkHarvestGoldTertiary,
    onTertiary = DarkHarvestGoldOnTertiary,
    tertiaryContainer = DarkHarvestGoldContainer,
    onTertiaryContainer = DarkHarvestGoldOnContainer,
    background = DarkParchmentBackground,
    onBackground = DarkParchmentOnBackground,
    surface = DarkPassbookSurface,
    onSurface = DarkPassbookOnSurface,
    surfaceVariant = DarkLedgerStripeSurface,
    onSurfaceVariant = DarkLedgerOnSurfaceVariant,
    outline = DarkLedgerOutline,
    outlineVariant = DarkLedgerOutlineVariant,
    error = DarkErrorColor,
    onError = DarkOnErrorColor,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

val CooperativeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BukuKoperasiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkCooperativeColorScheme else LightCooperativeColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = CooperativeShapes,
        content = content
    )
}

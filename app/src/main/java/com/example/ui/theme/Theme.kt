package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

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
    outlineVariant = LedgerOutlineVariant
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
    outlineVariant = DarkLedgerOutlineVariant
)

val CooperativeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun BukuKoperasiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkCooperativeColorScheme
        else -> LightCooperativeColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = CooperativeShapes,
        content = content
    )
}

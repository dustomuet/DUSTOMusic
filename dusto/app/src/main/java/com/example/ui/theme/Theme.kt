package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun buildDustoDarkScheme(amoledPureBlack: Boolean) = darkColorScheme(
    primary = DustoCrimson,
    onPrimary = DustoWhite,
    primaryContainer = DustoCrimsonDeep,
    onPrimaryContainer = DustoWhite,
    secondary = DustoWhite,
    onSecondary = DustoBlack,
    secondaryContainer = DustoSurfaceElevated,
    onSecondaryContainer = DustoMist,
    tertiary = DustoCrimsonGlow,
    onTertiary = DustoWhite,
    background = if (amoledPureBlack) Color.Black else DustoBlack,
    onBackground = DustoWhite,
    surface = if (amoledPureBlack) Color(0xFF050507) else DustoObsidian,
    onSurface = DustoWhite,
    surfaceVariant = DustoSurface,
    onSurfaceVariant = DustoSilver,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = DustoObsidian,
    surfaceContainer = DustoSurface,
    surfaceContainerHigh = DustoSurfaceElevated,
    outline = Color(0x33FFFFFF),
    outlineVariant = Color(0x1AFFFFFF),
    error = Color(0xFFFF4D5A),
    onError = DustoWhite
)

private val DustoLightColorScheme = lightColorScheme(
    primary = DustoCrimson,
    onPrimary = DustoWhite,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = DustoCrimsonDeep,
    secondary = DustoObsidian,
    onSecondary = DustoWhite,
    background = Color(0xFFF6F6F9),
    onBackground = DustoBlack,
    surface = Color.White,
    onSurface = DustoBlack,
    surfaceVariant = Color(0xFFECEEF4),
    onSurfaceVariant = Color(0xFF474A57),
    outline = Color(0x22000000)
)

val DustoShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun DustoTheme(
    darkTheme: Boolean = true,
    amoledPureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        buildDustoDarkScheme(amoledPureBlack)
    } else {
        DustoLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DustoTypography,
        shapes = DustoShapes,
        content = content
    )
}

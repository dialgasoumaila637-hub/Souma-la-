package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KikiDarkColorScheme = darkColorScheme(
    primary = KikiBlueVibrant,
    onPrimary = KikiBlackPitch,
    primaryContainer = KikiBlueTintDark,
    onPrimaryContainer = KikiBlueTintLight,
    secondary = KikiWhite,
    onSecondary = KikiBlackPitch,
    secondaryContainer = KikiObsidianVariant,
    onSecondaryContainer = KikiWhite,
    tertiary = KikiBluePrimary,
    onTertiary = KikiWhite,
    background = KikiBlackPitch,
    onBackground = KikiWhite,
    surface = KikiObsidian,
    onSurface = KikiWhite,
    surfaceVariant = KikiObsidianVariant,
    onSurfaceVariant = KikiSlateLight,
    outline = KikiDarkOutline,
    outlineVariant = KikiDarkOutline,
    error = KikiDanger,
    onError = KikiWhite
)

private val KikiLightColorScheme = lightColorScheme(
    primary = KikiBluePrimary,
    onPrimary = KikiWhite,
    primaryContainer = KikiBlueTintLight,
    onPrimaryContainer = KikiBlueDeep,
    secondary = KikiInkText,
    onSecondary = KikiWhite,
    secondaryContainer = KikiIceSurface,
    onSecondaryContainer = KikiInkText,
    tertiary = KikiBlueDeep,
    onTertiary = KikiWhite,
    background = KikiSnowBg,
    onBackground = KikiInkText,
    surface = KikiWhite,
    onSurface = KikiInkText,
    surfaceVariant = KikiIceSurface,
    onSurfaceVariant = KikiSlateMuted,
    outline = KikiMistOutline,
    outlineVariant = KikiMistOutline,
    error = KikiDanger,
    onError = KikiWhite
)

val KikiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KikiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KikiDarkColorScheme else KikiLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = KikiTypography,
        shapes = KikiShapes,
        content = content
    )
}

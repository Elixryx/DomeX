package com.elixryx.domex.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.model.ReaderFont
import com.elixryx.domex.data.model.ReadingTheme

private val GlassLightColorScheme = lightColorScheme(
    primary = GlassLightPrimary,
    onPrimary = GlassLightOnPrimary,
    primaryContainer = HighlightTint,
    onPrimaryContainer = GlassLightOnSurface,
    secondary = GlassLightSecondary,
    onSecondary = GlassLightOnSecondary,
    secondaryContainer = GlassLightSecondaryContainer,
    onSecondaryContainer = GlassLightOnSecondaryContainer,
    tertiary = EditorialSage,
    onTertiary = Color.White,
    tertiaryContainer = EditorialSageSoft,
    onTertiaryContainer = EditorialSage,
    error = GlassLightError,
    onError = GlassLightOnError,
    background = GlassLightBackground,
    onBackground = GlassLightOnSurface,
    surface = GlassLightSurface,
    onSurface = GlassLightOnSurface,
    surfaceVariant = GlassLightSurfaceContainer,
    onSurfaceVariant = GlassLightOnSurfaceVariant,
    surfaceContainerLowest = GlassLightSurface,
    surfaceContainerLow = GlassLightSurfaceLow,
    surfaceContainer = GlassLightSurfaceContainer,
    surfaceContainerHigh = GlassLightSurfaceHigh,
    outline = GlassLightOutline,
    outlineVariant = GlassLightOutlineVariant,
)

private val SepiaColorScheme = lightColorScheme(
    primary = SepiaAccent,
    onPrimary = Color.White,
    primaryContainer = SepiaAccentSoft,
    onPrimaryContainer = SepiaInk,
    secondary = Color(0xFF4A3D2E),
    onSecondary = Color.White,
    secondaryContainer = SepiaSurfaceVariant,
    onSecondaryContainer = SepiaInk,
    tertiary = Color(0xFF3E634D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9E5DA),
    onTertiaryContainer = Color(0xFF203A2B),
    background = SepiaPaper,
    onBackground = SepiaInk,
    surface = SepiaSurface,
    onSurface = SepiaInk,
    surfaceVariant = SepiaSurfaceVariant,
    onSurfaceVariant = SepiaMutedInk,
    outline = SepiaOutline,
    outlineVariant = Color(0xFFDDD0B5),
)

private val GlassDarkColorScheme = darkColorScheme(
    primary = GlassDarkPrimary,
    onPrimary = GlassDarkOnPrimary,
    primaryContainer = GlassDarkPrimaryContainer,
    onPrimaryContainer = GlassDarkOnPrimaryContainer,
    secondary = GlassDarkSecondary,
    onSecondary = GlassDarkOnSecondary,
    secondaryContainer = GlassDarkSecondaryContainer,
    onSecondaryContainer = GlassDarkOnSecondaryContainer,
    tertiary = MidnightSage,
    onTertiary = Color(0xFF0C241D),
    tertiaryContainer = MidnightSageSoft,
    onTertiaryContainer = Color(0xFFC4ECE0),
    error = GlassDarkError,
    onError = GlassDarkOnError,
    background = GlassDarkBackground,
    onBackground = GlassDarkOnSurface,
    surface = GlassDarkSurface,
    onSurface = GlassDarkOnSurface,
    surfaceVariant = GlassDarkSurfaceContainer,
    onSurfaceVariant = GlassDarkOnSurfaceVariant,
    surfaceContainerLowest = GlassDarkSurface,
    surfaceContainerLow = GlassDarkSurfaceLow,
    surfaceContainer = GlassDarkSurfaceContainer,
    surfaceContainerHigh = GlassDarkSurfaceHigh,
    outline = GlassDarkOutline,
    outlineVariant = GlassDarkOutlineVariant,
)

private val HighContrastColorScheme = darkColorScheme(
    primary = HighContrastAccent,
    onPrimary = Color.Black,
    primaryContainer = HighContrastAccentSoft,
    onPrimaryContainer = HighContrastAccent,
    secondary = Color.White,
    onSecondary = Color.Black,
    secondaryContainer = HighContrastSurfaceVariant,
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF80CBC4),
    onTertiary = Color.Black,
    tertiaryContainer = HighContrastSurfaceVariant,
    onTertiaryContainer = Color(0xFF80CBC4),
    background = HighContrastPaper,
    onBackground = HighContrastInk,
    surface = HighContrastSurface,
    onSurface = HighContrastInk,
    surfaceVariant = HighContrastSurfaceVariant,
    onSurfaceVariant = HighContrastMutedInk,
    outline = HighContrastOutline,
    outlineVariant = Color(0xFFBDBDBD),
)

val FolioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun colorSchemeFor(readingTheme: ReadingTheme): ColorScheme = when (readingTheme) {
    ReadingTheme.EDITORIAL -> GlassLightColorScheme
    ReadingTheme.SEPIA -> SepiaColorScheme
    ReadingTheme.MIDNIGHT -> GlassDarkColorScheme
    ReadingTheme.HIGH_CONTRAST -> HighContrastColorScheme
}

fun fontFamilyFor(readerFont: ReaderFont) = when (readerFont) {
    ReaderFont.SANS -> DmSansFamily
    ReaderFont.SERIF -> LoraFontFamily
    ReaderFont.DYSLEXIA -> LexendFontFamily
    ReaderFont.MONO -> DmMonoFamily
}

@Composable
fun FolioTheme(
    readingTheme: ReadingTheme = if (isSystemInDarkTheme()) ReadingTheme.MIDNIGHT else ReadingTheme.EDITORIAL,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = colorSchemeFor(readingTheme),
        typography = Typography,
        shapes = FolioShapes,
        content = content,
    )
}

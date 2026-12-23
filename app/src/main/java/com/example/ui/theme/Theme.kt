package com.example.ui.theme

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
import com.example.data.model.ReaderFont
import com.example.data.model.ReadingTheme

private val EditorialColorScheme = lightColorScheme(
    primary = EditorialAccent,
    onPrimary = Color.White,
    primaryContainer = EditorialAccentSoft,
    onPrimaryContainer = EditorialInk,
    secondary = EditorialSlate,
    onSecondary = Color.White,
    secondaryContainer = EditorialSlateSoft,
    onSecondaryContainer = EditorialSlate,
    tertiary = EditorialSage,
    onTertiary = Color.White,
    tertiaryContainer = EditorialSageSoft,
    onTertiaryContainer = EditorialSage,
    background = EditorialPaper,
    onBackground = EditorialInk,
    surface = EditorialSurface,
    onSurface = EditorialInk,
    surfaceVariant = EditorialSurfaceVariant,
    onSurfaceVariant = EditorialMutedInk,
    outline = EditorialOutline,
    outlineVariant = Color(0xFFE7E1D7),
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

private val MidnightColorScheme = darkColorScheme(
    primary = MidnightAccent,
    onPrimary = Color(0xFF1F110B),
    primaryContainer = MidnightAccentSoft,
    onPrimaryContainer = Color(0xFFFFD8C8),
    secondary = Color(0xFF91B4CC),
    onSecondary = Color(0xFF0E1D27),
    secondaryContainer = MidnightSlateSoft,
    onSecondaryContainer = Color(0xFFD3E4F0),
    tertiary = MidnightSage,
    onTertiary = Color(0xFF0C241D),
    tertiaryContainer = MidnightSageSoft,
    onTertiaryContainer = Color(0xFFC4ECE0),
    background = MidnightPaper,
    onBackground = MidnightInk,
    surface = MidnightSurface,
    onSurface = MidnightInk,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = MidnightMutedInk,
    outline = MidnightOutline,
    outlineVariant = Color(0xFF283038),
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
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

fun colorSchemeFor(readingTheme: ReadingTheme): ColorScheme = when (readingTheme) {
    ReadingTheme.EDITORIAL -> EditorialColorScheme
    ReadingTheme.SEPIA -> SepiaColorScheme
    ReadingTheme.MIDNIGHT -> MidnightColorScheme
    ReadingTheme.HIGH_CONTRAST -> HighContrastColorScheme
}

fun fontFamilyFor(readerFont: ReaderFont) = when (readerFont) {
    ReaderFont.SANS -> PlusJakartaSansFamily
    ReaderFont.SERIF -> LoraFontFamily
    ReaderFont.DYSLEXIA -> LexendFontFamily
    ReaderFont.MONO -> JetBrainsMonoFamily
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

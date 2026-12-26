package com.elixryx.domex.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elixryx.domex.ui.theme.AccentLime
import com.elixryx.domex.ui.theme.AmbientCobalt
import com.elixryx.domex.ui.theme.AmbientCoral
import com.elixryx.domex.ui.theme.AmbientTangerine
import com.elixryx.domex.ui.theme.DmMonoFamily
import com.elixryx.domex.ui.theme.OnAccentLime

/**
 * Ambient 3D-inspired glassmorphism backdrop reproducing the soft floating
 * cobalt, tangerine, and coral blurred orbs from the DomeX HTML design.
 */
@Composable
fun AmbientGlassBackdrop(
    modifier: Modifier = Modifier,
) {
    val bg = MaterialTheme.colorScheme.background
    val isDark = bg.luminance() < 0.35f
    val cobaltAlpha = if (isDark) 0.24f else 0.28f
    val tangerineAlpha = if (isDark) 0.18f else 0.24f
    val coralAlpha = if (isDark) 0.14f else 0.18f

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = bg)

        // Top-left cobalt ambient glow
        val topLeftCenter = Offset(x = size.width * 0.08f, y = size.height * 0.04f)
        val topLeftRadius = size.width * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AmbientCobalt.copy(alpha = cobaltAlpha), Color.Transparent),
                center = topLeftCenter,
                radius = topLeftRadius,
            ),
            radius = topLeftRadius,
            center = topLeftCenter,
        )

        // Bottom-right tangerine ambient glow
        val bottomRightCenter = Offset(x = size.width * 0.96f, y = size.height * 0.80f)
        val bottomRightRadius = size.width * 0.80f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AmbientTangerine.copy(alpha = tangerineAlpha), Color.Transparent),
                center = bottomRightCenter,
                radius = bottomRightRadius,
            ),
            radius = bottomRightRadius,
            center = bottomRightCenter,
        )

        // Bottom-left coral ambient glow
        val bottomLeftCenter = Offset(x = size.width * 0.18f, y = size.height * 0.90f)
        val bottomLeftRadius = size.width * 0.56f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(AmbientCoral.copy(alpha = coralAlpha), Color.Transparent),
                center = bottomLeftCenter,
                radius = bottomLeftRadius,
            ),
            radius = bottomLeftRadius,
            center = bottomLeftCenter,
        )
    }
}

/**
 * Translucent frosted surface fill paired with a 1.dp hairline border
 * so ambient orbs subtly glow behind cards.
 */
@Composable
fun glassCardColor(alpha: Float = 0.78f): Color =
    MaterialTheme.colorScheme.surface.copy(alpha = alpha)

@Composable
fun glassHeaderColor(): Color =
    MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)

/**
 * Two-tone split headline matching "High<span class='text-light-secondary'>lights</span>".
 */
@Composable
fun SplitHeadline(
    prefix: String,
    accent: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineLarge,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                append(prefix)
            }
            withStyle(SpanStyle(color = accentColor)) {
                append(accent)
            }
        },
        style = style,
        modifier = modifier,
    )
}

/**
 * Uppercase tabular DM Mono metadata label (e.g., "9 SAVED FILES", "P. 14").
 */
@Composable
fun MonoMetaLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = DmMonoFamily,
            fontFeatureSettings = "tnum",
            letterSpacing = 0.4.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = color,
        modifier = modifier,
    )
}

/**
 * Signature Acid Lime pill filter chip matching the HTML design:
 * active = #D2F801 fill + #0B0D12 ink; inactive = frosted pill + hairline outline.
 */
@Composable
fun LimeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeContainerColor: Color = AccentLime,
    activeContentColor: Color = OnAccentLime,
) {
    val bg = if (selected) activeContainerColor else glassCardColor(0.82f)
    val fg = if (selected) activeContentColor else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (selected) activeContainerColor else MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            color = bg,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, borderColor),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

/**
 * Frosted glass pill button matching the HTML header "Export" chip.
 */
@Composable
fun GlassPillButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        onClick = onClick,
        color = glassCardColor(0.82f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
            )
        }
    }
}

/**
 * Soft lime-tinted quote/callout container matching `bg-highlight-tint`.
 */
@Composable
fun highlightTintBackground(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    return if (isDark) AccentLime.copy(alpha = 0.14f) else com.elixryx.domex.ui.theme.HighlightTint.copy(alpha = 0.90f)
}

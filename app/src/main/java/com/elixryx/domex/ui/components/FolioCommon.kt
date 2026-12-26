package com.elixryx.domex.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elixryx.domex.data.model.DocumentFormat
import com.elixryx.domex.ui.theme.BadgeCode
import com.elixryx.domex.ui.theme.BadgeDocx
import com.elixryx.domex.ui.theme.BadgeEpub
import com.elixryx.domex.ui.theme.BadgeImage
import com.elixryx.domex.ui.theme.BadgePdf
import com.elixryx.domex.ui.theme.BadgeSheet
import com.elixryx.domex.ui.theme.BadgeSlide
import com.elixryx.domex.ui.theme.BadgeText
import com.elixryx.domex.ui.theme.JetBrainsMonoFamily
import java.util.Locale

fun formatBadgeColor(format: DocumentFormat): Color = when (format) {
    DocumentFormat.PDF -> BadgePdf
    DocumentFormat.DOCX, DocumentFormat.DOC, DocumentFormat.ODT -> BadgeDocx
    DocumentFormat.XLSX, DocumentFormat.CSV -> BadgeSheet
    DocumentFormat.PPTX -> BadgeSlide
    DocumentFormat.EPUB -> BadgeEpub
    DocumentFormat.JSON, DocumentFormat.XML, DocumentFormat.HTML, DocumentFormat.MD -> BadgeCode
    DocumentFormat.IMAGE -> BadgeImage
    DocumentFormat.TXT, DocumentFormat.RTF, DocumentFormat.UNKNOWN -> BadgeText
}

@Composable
fun FormatBadge(
    format: DocumentFormat,
    modifier: Modifier = Modifier,
) {
    val bg = formatBadgeColor(format)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = format.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
            ),
            color = Color.White,
        )
    }
}

fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576f)
    bytes >= 1_024 -> "${bytes / 1_024} KB"
    else -> "$bytes B"
}

fun formatReadingTime(wordCount: Long): String {
    val minutes = (wordCount / 220L).coerceAtLeast(1L)
    return if (minutes < 60) "$minutes min read" else "${minutes / 60}h ${minutes % 60}m"
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFFFDE68A)): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Exception) {
    fallback
}

fun buildHighlightedText(
    source: String,
    query: String,
    regexMode: Boolean,
    highlightBg: Color,
    highlightFg: Color,
): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(source)
    return buildAnnotatedString {
        append(source)
        try {
            val regex = if (regexMode) {
                Regex(query, RegexOption.IGNORE_CASE)
            } else {
                Regex(Regex.escape(query), RegexOption.IGNORE_CASE)
            }
            var count = 0
            for (match in regex.findAll(source)) {
                if (match.range.first <= match.range.last && count < 120) {
                    addStyle(
                        SpanStyle(
                            background = highlightBg,
                            color = highlightFg,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        start = match.range.first,
                        end = match.range.last + 1,
                    )
                    count++
                }
            }
        } catch (_: Exception) {
            // Invalid partial regex while typing; render plain text cleanly
        }
    }
}

@Composable
fun RichMarkdownText(
    markdown: String,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        markdown.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            when {
                line.startsWith("### ") -> Text(
                    text = stripInlineMd(line.removePrefix("### ")),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                line.startsWith("## ") -> Text(
                    text = stripInlineMd(line.removePrefix("## ")),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                line.startsWith("# ") -> Text(
                    text = stripInlineMd(line.removePrefix("# ")),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                line.startsWith("- ") || line.startsWith("* ") -> Row {
                    Text(
                        text = "•",
                        style = textStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = buildInlineBold(line.drop(2)),
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                else -> Text(
                    text = buildInlineBold(line),
                    style = textStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private fun stripInlineMd(text: String): String =
    text.replace("**", "").replace("`", "")

private fun buildInlineBold(input: String): AnnotatedString = buildAnnotatedString {
    val parts = input.split("**")
    parts.forEachIndexed { idx, part ->
        val clean = part.replace("`", "")
        if (idx % 2 == 1) {
            pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
            append(clean)
            pop()
        } else {
            append(clean)
        }
    }
}

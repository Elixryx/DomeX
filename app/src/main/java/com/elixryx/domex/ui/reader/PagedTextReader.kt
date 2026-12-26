package com.elixryx.domex.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elixryx.domex.data.model.Annotation
import com.elixryx.domex.data.model.BlockKind
import com.elixryx.domex.data.model.DocumentSection
import com.elixryx.domex.data.model.ReadingTheme
import com.elixryx.domex.data.model.UserPreferences
import com.elixryx.domex.ui.components.buildHighlightedText
import com.elixryx.domex.ui.components.parseHexColor
import com.elixryx.domex.ui.theme.JetBrainsMonoFamily
import com.elixryx.domex.ui.theme.LoraFontFamily
import com.elixryx.domex.ui.theme.fontFamilyFor
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Renders reflowed text documents (DOCX, MD, TXT, HTML, EPUB, XLSX, PPTX, CSV, OCR output)
 * as crisp, elevated CamScanner-style paper sheets over a calm desk backdrop.
 */
@Composable
fun PagedTextReader(
    sections: List<DocumentSection>,
    prefs: UserPreferences,
    annotations: List<Annotation>,
    speakingSectionIndex: Int?,
    searchQuery: String,
    regexMode: Boolean,
    listState: LazyListState,
    topContentPaddingDp: Int,
    bottomContentPaddingDp: Int,
    onTapSection: (DocumentSection) -> Unit,
    onTapMarginToggleChrome: () -> Unit,
    onVisiblePageChanged: (pageIndexZeroBased: Int, totalPages: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodyFont = fontFamilyFor(prefs.fontEnum)
    val fontSize = prefs.fontSizeSp.toFloat().sp
    val lineHeight = (prefs.fontSizeSp * prefs.lineSpacingPct / 100f).sp
    val annotationsBySection = remember(annotations) { annotations.groupBy { it.sectionIndex.toInt() } }

    // Group sections into distinct visual paper sheets by pageNumber (fallback chunking for dense docs)
    val pages = remember(sections) {
        if (sections.isEmpty()) {
            emptyList()
        } else {
            val grouped = sections.groupBy { it.pageNumber.coerceAtLeast(1) }.toSortedMap()
            val result = mutableListOf<List<DocumentSection>>()
            grouped.values.forEach { bucket ->
                // Split ultra-long single pages into comfortable scannable sheets (~14 blocks each)
                if (bucket.size > 18) {
                    bucket.chunked(14).forEach { result.add(it) }
                } else {
                    result.add(bucket)
                }
            }
            result
        }
    }

    LaunchedEffect(listState, pages.size) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx ->
                if (pages.isNotEmpty()) {
                    onVisiblePageChanged(idx.coerceIn(0, pages.size - 1), pages.size)
                }
            }
    }

    val deskBackdrop = when (prefs.themeEnum) {
        ReadingTheme.EDITORIAL -> Color(0xFFE4E7EC)
        ReadingTheme.SEPIA -> Color(0xFFDFD1B8)
        ReadingTheme.MIDNIGHT -> Color(0xFF0E1116)
        ReadingTheme.HIGH_CONTRAST -> Color.Black
    }
    val sheetSurface = MaterialTheme.colorScheme.surface
    val sheetBorder = when (prefs.themeEnum) {
        ReadingTheme.HIGH_CONTRAST -> Color.White.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(deskBackdrop)
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onTapMarginToggleChrome,
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = topContentPaddingDp.dp,
                bottom = bottomContentPaddingDp.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(
                items = pages,
                key = { idx, pageSections -> "sheet_${idx}_${pageSections.firstOrNull()?.index ?: 0}" },
            ) { pageIdx, pageSections ->
                Surface(
                    color = sheetSurface,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, sheetBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(elevation = 4.dp, shape = RoundedCornerShape(6.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        pageSections.forEach { sec ->
                            val secAnns = annotationsBySection[sec.index].orEmpty()
                            val tintColor = secAnns.firstOrNull()?.let { parseHexColor(it.colorHex).copy(alpha = 0.30f) }
                            val isSpeaking = speakingSectionIndex == sec.index

                            PaperSectionBlock(
                                section = sec,
                                bodyFont = bodyFont,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                highlightTint = when {
                                    isSpeaking -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
                                    else -> tintColor
                                },
                                hasNote = secAnns.any { !it.noteText.isNullOrBlank() },
                                searchQuery = searchQuery,
                                regexMode = regexMode,
                                onTap = { onTapSection(sec) },
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "DomeX Reader",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            )
                            Text(
                                text = "${pageIdx + 1} / ${pages.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaperSectionBlock(
    section: DocumentSection,
    bodyFont: FontFamily,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    highlightTint: Color?,
    hasNote: Boolean,
    searchQuery: String,
    regexMode: Boolean,
    onTap: () -> Unit,
) {
    val highlightBg = MaterialTheme.colorScheme.primary
    val highlightFg = MaterialTheme.colorScheme.onPrimary
    val renderedText = remember(section.text, searchQuery, regexMode, highlightBg) {
        buildHighlightedText(section.text, searchQuery, regexMode, highlightBg, highlightFg)
    }

    val containerModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .then(if (highlightTint != null) Modifier.background(highlightTint) else Modifier)
        .clickable(onClick = onTap)
        .padding(horizontal = if (highlightTint != null) 10.dp else 0.dp, vertical = if (highlightTint != null) 8.dp else 2.dp)

    Box(modifier = containerModifier) {
        when (section.kind) {
            BlockKind.HEADING_1 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = renderedText,
                    fontFamily = LoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (fontSize.value + 9f).sp,
                    lineHeight = (fontSize.value + 14f).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HorizontalDivider(
                    thickness = 1.5.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                )
            }
            BlockKind.HEADING_2 -> Text(
                text = renderedText,
                fontFamily = LoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (fontSize.value + 4.5f).sp,
                lineHeight = (fontSize.value + 9.5f).sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp),
            )
            BlockKind.HEADING_3 -> Text(
                text = renderedText,
                fontFamily = bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = (fontSize.value + 1.5f).sp,
                lineHeight = lineHeight,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp),
            )
            BlockKind.BULLET -> Row {
                Text("•", fontSize = fontSize, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(renderedText, fontFamily = bodyFont, fontSize = fontSize, lineHeight = lineHeight, color = MaterialTheme.colorScheme.onSurface)
            }
            BlockKind.QUOTE -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(12.dp),
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(34.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = renderedText,
                    fontFamily = LoraFontFamily,
                    fontStyle = FontStyle.Italic,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            BlockKind.CODE -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = section.text,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            BlockKind.TABLE -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
            ) {
                section.tableRows.forEachIndexed { rIdx, row ->
                    Row(
                        modifier = Modifier
                            .background(
                                when {
                                    rIdx == 0 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    rIdx % 2 == 1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    else -> Color.Transparent
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        row.forEach { cell ->
                            Text(
                                text = cell,
                                style = if (rIdx == 0) {
                                    MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.widthIn(min = 72.dp, max = 220.dp),
                            )
                        }
                    }
                }
            }
            else -> Text(
                text = renderedText,
                fontFamily = bodyFont,
                fontSize = fontSize,
                lineHeight = lineHeight,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (hasNote) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

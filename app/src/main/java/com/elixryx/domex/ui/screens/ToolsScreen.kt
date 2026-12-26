package com.elixryx.domex.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.model.DocumentFormat
import com.elixryx.domex.data.model.DocumentRecord
import com.elixryx.domex.ui.components.MonoMetaLabel
import com.elixryx.domex.ui.components.SplitHeadline
import com.elixryx.domex.ui.components.glassCardColor
import com.elixryx.domex.ui.components.highlightTintBackground
import com.elixryx.domex.ui.theme.AccentLime
import com.elixryx.domex.ui.theme.OnAccentLime
import kotlin.math.roundToInt

private enum class ActiveToolDialog {
    NONE, MERGE, SPLIT, ROTATE, COMPRESS, REPAIR, UNLOCK, STAMP, SIGN, REDACT,
    PDF_TO_JPG, DOC_TO_PDF, DOC_TO_HTML, DOC_TO_TXT, BATCH_ZIP
}

private data class ToolTileSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val dialog: ActiveToolDialog,
)

@Composable
fun ToolsScreen(
    documents: List<DocumentRecord>,
    busyTask: String?,
    onPickImagesForPdf: () -> Unit,
    onMergePdfs: (List<DocumentRecord>) -> Unit,
    onSplitPdf: (DocumentRecord, String) -> Unit,
    onRotatePdf: (DocumentRecord, Int) -> Unit,
    onCompressPdf: (DocumentRecord, Int) -> Unit,
    onUnlockPdf: (DocumentRecord, String) -> Unit,
    onRepairPdf: (DocumentRecord) -> Unit,
    onStampPdf: (DocumentRecord, String?, String?, String?, Boolean) -> Unit,
    onSignPdf: (DocumentRecord, Int, Bitmap) -> Unit,
    onRedactPdf: (DocumentRecord, Int, Float, Float) -> Unit,
    onPdfToImagesZip: (DocumentRecord) -> Unit,
    onConvertDocToPdf: (DocumentRecord) -> Unit,
    onExportDocAsHtml: (DocumentRecord) -> Unit,
    onExportDocAsTxt: (DocumentRecord) -> Unit,
    onBatchZip: (List<DocumentRecord>) -> Unit,
    onOpenCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Only unencrypted, non-vaulted docs are shown in normal toolkit pickers
    val usableDocs = remember(documents) { documents.filter { !it.inVault && !it.fileLocked && !it.encrypted } }
    val pdfDocs = remember(usableDocs) { usableDocs.filter { it.formatEnum == DocumentFormat.PDF } }
    val encryptedPdfDocs = remember(documents) {
        documents.filter { !it.inVault && !it.fileLocked && it.formatEnum == DocumentFormat.PDF && it.encrypted }
    }
    val convertibleDocs = remember(usableDocs) {
        usableDocs.filter { it.formatEnum != DocumentFormat.PDF && it.formatEnum != DocumentFormat.IMAGE }
    }

    var activeDialog by remember { mutableStateOf(ActiveToolDialog.NONE) }

    val organizeTools = listOf(
        ToolTileSpec("merge", "Merge PDF", "Lossless vector combine", Icons.Rounded.Merge, Color(0xFFB35638), ActiveToolDialog.MERGE),
        ToolTileSpec("split", "Split / Extract", "Pick exact page ranges", Icons.AutoMirrored.Rounded.CallSplit, Color(0xFF2B6CB0), ActiveToolDialog.SPLIT),
        ToolTileSpec("rotate", "Rotate PDF", "90°, 180°, or 270°", Icons.AutoMirrored.Rounded.RotateRight, Color(0xFF2E6F65), ActiveToolDialog.ROTATE),
        ToolTileSpec("compress", "Compress PDF", "Reduce file size locally", Icons.Rounded.Compress, Color(0xFF8C5328), ActiveToolDialog.COMPRESS),
        ToolTileSpec("unlock", "Unlock PDF", "Remove PDF password", Icons.Rounded.LockOpen, Color(0xFF1E7E34), ActiveToolDialog.UNLOCK),
        ToolTileSpec("repair", "Repair PDF", "Rebuild broken xref", Icons.Rounded.Build, Color(0xFF4A5568), ActiveToolDialog.REPAIR),
    )

    val convertTools = listOf(
        ToolTileSpec("doc_to_pdf", "Doc to PDF", "DOCX, MD, HTML, TXT", Icons.Rounded.PictureAsPdf, Color(0xFFA6342F), ActiveToolDialog.DOC_TO_PDF),
        ToolTileSpec("pdf_to_jpg", "PDF to JPG ZIP", "Export pages as images", Icons.Rounded.Collections, Color(0xFF4A5568), ActiveToolDialog.PDF_TO_JPG),
        ToolTileSpec("doc_to_html", "Export to HTML", "Styled web document", Icons.Rounded.Code, Color(0xFF1D4ED8), ActiveToolDialog.DOC_TO_HTML),
        ToolTileSpec("doc_to_txt", "Export to TXT", "Clean extracted text", Icons.Rounded.Description, Color(0xFF2F5E4E), ActiveToolDialog.DOC_TO_TXT),
    )

    val editTools = listOf(
        ToolTileSpec("sign", "Sign PDF", "Draw signature on page", Icons.Rounded.BorderColor, Color(0xFF6B46C1), ActiveToolDialog.SIGN),
        ToolTileSpec("stamp", "Watermark & Page #", "Headers, footers, stamps", Icons.Rounded.BrandingWatermark, Color(0xFF975A16), ActiveToolDialog.STAMP),
        ToolTileSpec("redact", "Redact PDF", "Flatten opaque black box", Icons.Rounded.VisibilityOff, Color(0xFF1A2A37), ActiveToolDialog.REDACT),
        ToolTileSpec("batch_zip", "Batch ZIP Export", "Bundle selected files", Icons.Rounded.FolderZip, Color(0xFF3A5A40), ActiveToolDialog.BATCH_ZIP),
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SplitHeadline(
                        prefix = "To",
                        accent = "ols",
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    MonoMetaLabel(
                        text = "${organizeTools.size + convertTools.size + editTools.size + 2} LOCAL TOOLS · PRIVATE ON DEVICE",
                    )
                }
            }

            item {
                Surface(
                    onClick = onOpenCompare,
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_open_compare"),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Compare Two Documents", style = MaterialTheme.typography.titleMedium)
                            Text("Side-by-side diff view with AI summary", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Open", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            if (busyTask != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(busyTask, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            item {
                // Fast Images -> PDF Hero Action in signature obsidian + acid lime style
                Surface(
                    onClick = onPickImagesForPdf,
                    color = Color(0xFF0D1017),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, Color(0xFF32394A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_images_to_pdf"),
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(AccentLime),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = OnAccentLime)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Images / Scans → PDF",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(0xFFF5F7FA),
                            )
                            Text(
                                text = "Pick multiple photos with Android's zero-permission Photo Picker and combine into one PDF.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFB8C0D0),
                            )
                        }
                    }
                }
            }

            item { ToolSection("Organize & Optimize", organizeTools) { activeDialog = it } }
            item { ToolSection("Convert Formats", convertTools) { activeDialog = it } }
            item { ToolSection("Edit, Sign & Protect", editTools) { activeDialog = it } }

            item {
                Surface(
                    color = highlightTintBackground(),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Tip: Convert any doc to PDF first", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "Use \"Doc to PDF\" to turn Word, Markdown, HTML, TXT, CSV, or JSON files into PDFs — then merge, watermark, sign, or redact them. Available: ${pdfDocs.size} PDF(s), ${usableDocs.size} total unlocked file(s).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Tool Dialogs
    when (activeDialog) {
        ActiveToolDialog.MERGE -> MultiDocPickerDialog(
            title = "Merge PDFs (select 2+)",
            docs = pdfDocs,
            emptyHint = "Import or create at least two unencrypted PDFs first.",
            confirmLabel = "Merge",
            minCount = 2,
            onConfirm = {
                onMergePdfs(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.BATCH_ZIP -> MultiDocPickerDialog(
            title = "Batch ZIP Export",
            docs = usableDocs,
            emptyHint = "No unlocked documents available to bundle.",
            confirmLabel = "Export ZIP",
            minCount = 1,
            onConfirm = {
                onBatchZip(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.SPLIT -> SplitPdfDialog(
            pdfDocs = pdfDocs,
            onConfirm = { doc, range ->
                onSplitPdf(doc, range)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.ROTATE -> RotatePdfDialog(
            pdfDocs = pdfDocs,
            onConfirm = { doc, deg ->
                onRotatePdf(doc, deg)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.COMPRESS -> CompressPdfDialog(
            pdfDocs = pdfDocs,
            onConfirm = { doc, quality ->
                onCompressPdf(doc, quality)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.UNLOCK -> UnlockPdfToolDialog(
            encryptedPdfs = encryptedPdfDocs,
            onConfirm = { doc, password ->
                onUnlockPdf(doc, password)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.REPAIR -> SingleDocPickerDialog(
            title = "Repair PDF Structure",
            docs = pdfDocs,
            emptyHint = "Import an unencrypted PDF first.",
            onSelect = {
                onRepairPdf(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.STAMP -> StampPdfDialog(
            pdfDocs = pdfDocs,
            onConfirm = { doc, wm, hdr, ftr, num ->
                onStampPdf(doc, wm, hdr, ftr, num)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.SIGN -> SignPdfDialog(
            pdfDocs = pdfDocs,
            onConfirm = { doc, page, bmp ->
                onSignPdf(doc, page, bmp)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.REDACT -> RedactPdfDialog(
            pdfDocs = pdfDocs,
            onConfirm = { doc, page, topF, hF ->
                onRedactPdf(doc, page, topF, hF)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.PDF_TO_JPG -> SingleDocPickerDialog(
            title = "PDF to JPG ZIP",
            docs = pdfDocs,
            emptyHint = "Import an unencrypted PDF first.",
            onSelect = {
                onPdfToImagesZip(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.DOC_TO_PDF -> SingleDocPickerDialog(
            title = "Convert Document to PDF",
            docs = convertibleDocs,
            emptyHint = "Import a DOCX, MD, TXT, HTML, CSV, JSON, or XML file first.",
            onSelect = {
                onConvertDocToPdf(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.DOC_TO_HTML -> SingleDocPickerDialog(
            title = "Export Document as HTML",
            docs = usableDocs,
            emptyHint = "No unlocked documents available.",
            onSelect = {
                onExportDocAsHtml(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.DOC_TO_TXT -> SingleDocPickerDialog(
            title = "Export Document as TXT",
            docs = usableDocs,
            emptyHint = "No unlocked documents available.",
            onSelect = {
                onExportDocAsTxt(it)
                activeDialog = ActiveToolDialog.NONE
            },
            onDismiss = { activeDialog = ActiveToolDialog.NONE },
        )

        ActiveToolDialog.NONE -> Unit
    }
}

@Composable
private fun ToolSection(
    title: String,
    items: List<ToolTileSpec>,
    onSelect: (ActiveToolDialog) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { spec ->
                    Surface(
                        onClick = { onSelect(spec.dialog) },
                        color = glassCardColor(0.78f),
                        tonalElevation = 0.dp,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 104.dp)
                            .testTag("tool_${spec.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(spec.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(spec.icon, contentDescription = spec.title, tint = spec.accent, modifier = Modifier.size(20.dp))
                            }
                            Text(spec.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = spec.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleDocPickerDialog(
    title: String,
    docs: List<DocumentRecord>,
    emptyHint: String,
    onSelect: (DocumentRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (docs.isEmpty()) {
                Text(emptyHint, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    docs.take(10).forEach { doc ->
                        Surface(
                            onClick = { onSelect(doc) },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(doc.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                Text("${doc.format} · ${doc.pageCount}p", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun MultiDocPickerDialog(
    title: String,
    docs: List<DocumentRecord>,
    emptyHint: String,
    confirmLabel: String,
    minCount: Int,
    onConfirm: (List<DocumentRecord>) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedIds = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (docs.isEmpty()) {
                Text(emptyHint, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    docs.take(12).forEach { doc ->
                        val checked = doc.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (checked) selectedIds.remove(doc.id) else selectedIds.add(doc.id)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedIds.add(doc.id) else selectedIds.remove(doc.id)
                                },
                            )
                            Text(
                                text = "${doc.title} (${doc.format})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(docs.filter { it.id in selectedIds }) },
                enabled = selectedIds.size >= minCount,
            ) { Text("$confirmLabel (${selectedIds.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SplitPdfDialog(
    pdfDocs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var rangeSpec by remember { mutableStateOf("1-1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split / Extract PDF Pages") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("Import or convert a PDF first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DocChoiceChips(pdfDocs, selected) { selected = it }
                    OutlinedTextField(
                        value = rangeSpec,
                        onValueChange = { rangeSpec = it },
                        label = { Text("Pages (e.g. 1-3, 5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selected?.let { onConfirm(it, rangeSpec) } },
                enabled = selected != null && rangeSpec.isNotBlank(),
            ) { Text("Extract") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RotatePdfDialog(
    pdfDocs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var degrees by remember { mutableIntStateOf(90) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rotate PDF") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("Import or convert a PDF first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DocChoiceChips(pdfDocs, selected) { selected = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(90, 180, 270).forEach { deg ->
                            FilterChip(selected = degrees == deg, onClick = { degrees = deg }, label = { Text("${deg}°") })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { selected?.let { onConfirm(it, degrees) } }, enabled = selected != null) { Text("Rotate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CompressPdfDialog(
    pdfDocs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var quality by remember { mutableFloatStateOf(55f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compress PDF") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("Import or convert a PDF first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DocChoiceChips(pdfDocs, selected) { selected = it }
                    Text("JPEG Quality: ${quality.roundToInt()}% (lower = smaller file)")
                    Slider(value = quality, onValueChange = { quality = it }, valueRange = 30f..85f)
                }
            }
        },
        confirmButton = {
            Button(onClick = { selected?.let { onConfirm(it, quality.roundToInt()) } }, enabled = selected != null) { Text("Compress") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun StampPdfDialog(
    pdfDocs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, String?, String?, String?, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var watermark by remember { mutableStateOf("CONFIDENTIAL") }
    var header by remember { mutableStateOf("") }
    var footer by remember { mutableStateOf("") }
    var pageNumbers by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watermark & Page Numbers") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("Import or convert a PDF first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DocChoiceChips(pdfDocs, selected) { selected = it }
                    OutlinedTextField(value = watermark, onValueChange = { watermark = it }, label = { Text("Diagonal Watermark") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = header, onValueChange = { header = it }, label = { Text("Header (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("Footer (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Add Page Numbers", modifier = Modifier.weight(1f))
                        Switch(checked = pageNumbers, onCheckedChange = { pageNumbers = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selected?.let {
                        onConfirm(it, watermark.ifBlank { null }, header.ifBlank { null }, footer.ifBlank { null }, pageNumbers)
                    }
                },
                enabled = selected != null,
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SignPdfDialog(
    pdfDocs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, Int, Bitmap) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var pageNum by remember { mutableStateOf("1") }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize(600, 220)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw Signature & Sign PDF") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("Import or convert a PDF first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DocChoiceChips(pdfDocs, selected) { selected = it }
                    OutlinedTextField(
                        value = pageNum,
                        onValueChange = { pageNum = it.filter(Char::isDigit) },
                        label = { Text("Target Page Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Sign below with your finger:", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { padSize = it }
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { start -> currentStroke = listOf(start) },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            currentStroke = currentStroke + change.position
                                        },
                                        onDragEnd = {
                                            if (currentStroke.size > 1) strokes.add(currentStroke)
                                            currentStroke = emptyList()
                                        },
                                    )
                                },
                        ) {
                            val strokeStyle = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            (strokes + listOf(currentStroke)).forEach { pts ->
                                if (pts.size < 2) return@forEach
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                                }
                                drawPath(path, Color(0xFF1A2A37), style = strokeStyle)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            strokes.clear()
                            currentStroke = emptyList()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Clear Signature") }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val doc = selected ?: return@Button
                    val bmp = renderSignatureBitmap(strokes.toList(), padSize)
                    onConfirm(doc, pageNum.toIntOrNull()?.coerceAtLeast(1) ?: 1, bmp)
                },
                enabled = selected != null && strokes.isNotEmpty(),
            ) { Text("Embed Signature") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun renderSignatureBitmap(strokes: List<List<Offset>>, padSize: IntSize): Bitmap {
    val w = padSize.width.coerceAtLeast(320)
    val h = padSize.height.coerceAtLeast(120)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    canvas.drawColor(AndroidColor.TRANSPARENT)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(26, 42, 55)
        style = AndroidPaint.Style.STROKE
        strokeWidth = 7f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { pts ->
        if (pts.size < 2) return@forEach
        val path = AndroidPath().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        }
        canvas.drawPath(path, paint)
    }
    return bmp
}

@Composable
private fun RedactPdfDialog(
    pdfDocs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, Int, Float, Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var pageNum by remember { mutableStateOf("1") }
    var topFraction by remember { mutableFloatStateOf(0.25f) }
    var heightFraction by remember { mutableFloatStateOf(0.12f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permanent Black-Box Redaction") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("Import or convert a PDF first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Flattens the page into a raster image so redacted text cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DocChoiceChips(pdfDocs, selected) { selected = it }
                    OutlinedTextField(
                        value = pageNum,
                        onValueChange = { pageNum = it.filter(Char::isDigit) },
                        label = { Text("Page Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Top Offset: ${(topFraction * 100).roundToInt()}%")
                    Slider(value = topFraction, onValueChange = { topFraction = it }, valueRange = 0.02f..0.88f)
                    Text("Band Height: ${(heightFraction * 100).roundToInt()}%")
                    Slider(value = heightFraction, onValueChange = { heightFraction = it }, valueRange = 0.04f..0.45f)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val doc = selected ?: return@Button
                    onConfirm(doc, pageNum.toIntOrNull()?.coerceAtLeast(1) ?: 1, topFraction, heightFraction)
                },
                enabled = selected != null,
            ) { Text("Redact & Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun UnlockPdfToolDialog(
    encryptedPdfs: List<DocumentRecord>,
    onConfirm: (DocumentRecord, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(encryptedPdfs.firstOrNull()) }
    var pwd by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unlock Password-Protected PDF") },
        text = {
            if (encryptedPdfs.isEmpty()) {
                Text(
                    text = "No password-protected PDFs found in your library. Import a locked PDF first to remove its password.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DocChoiceChips(encryptedPdfs, selected) { selected = it }
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        label = { Text("PDF Password") },
                        singleLine = true,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(
                                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (visible) "Hide password" else "Show password",
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selected?.let { onConfirm(it, pwd) } },
                enabled = selected != null && pwd.isNotEmpty(),
            ) { Text("Unlock & Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DocChoiceChips(
    docs: List<DocumentRecord>,
    selected: DocumentRecord?,
    onSelect: (DocumentRecord) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Document", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
        docs.take(4).forEach { doc ->
            Surface(
                onClick = { onSelect(doc) },
                color = if (selected?.id == doc.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "${doc.title} (${doc.pageCount}p)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

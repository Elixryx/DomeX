package com.elixryx.domex.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.tools.DocumentFilterEngine
import com.elixryx.domex.data.tools.DocumentFilterMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class FilteredPdfQuality(
    val label: String,
    val targetWidth: Int,
    val jpegQuality: Int,
) {
    HIGH("Sharp", 1600, 88),
    BALANCED("Balanced", 1280, 78),
    COMPACT("Compact", 960, 64),
}

enum class FilteredPageScope(val label: String) {
    ALL("All Pages"),
    CURRENT("Current Page"),
    RANGE("Range"),
}

data class SaveFilteredPdfRequest(
    val fileName: String,
    val filter: ScanFilter,
    val strength: Float,
    val rotationDegrees: Int,
    val quality: FilteredPdfQuality,
    val pageScope: FilteredPageScope,
    val pageRangeSpec: String,
    val exportToDevice: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveFilteredPdfSheet(
    documentTitle: String,
    isPdf: Boolean,
    totalPages: Int,
    currentPageIndex: Int,
    initialFilter: ScanFilter,
    initialStrength: Float,
    initialRotation: Int,
    busyText: String?,
    onConfirm: (SaveFilteredPdfRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultSuffix = if (initialFilter == ScanFilter.ORIGINAL) "Copy" else initialFilter.label.replace(" ", "")
    var fileName by remember(documentTitle, initialFilter) {
        val clean = documentTitle.replace(Regex("[^a-zA-Z0-9._ -]+"), "_").trim('_', ' ').ifBlank { "DomeX_Doc" }.take(40)
        mutableStateOf("${clean}_$defaultSuffix")
    }
    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var strength by remember { mutableFloatStateOf(initialStrength.coerceIn(0.6f, 1.4f)) }
    var quality by remember { mutableStateOf(FilteredPdfQuality.HIGH) }
    var pageScope by remember { mutableStateOf(FilteredPageScope.ALL) }
    var rangeSpec by remember { mutableStateOf("1-${totalPages.coerceAtLeast(1)}") }

    val cleanPdfName = remember(fileName) {
        val trimmed = fileName.trim().ifBlank { "DomeX_Filtered" }
        if (trimmed.lowercase().endsWith(".pdf")) trimmed else "$trimmed.pdf"
    }

    ModalBottomSheet(
        onDismissRequest = { if (busyText == null) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1F3B31)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        tint = Color(0xFF7CF0C2),
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Save Filtered PDF",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = if (isPdf) "Combine selected pages into one crisp PDF" else "Save enhanced scan as a crisp PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = busyText == null,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("PDF File Name") },
                suffix = { Text(".pdf", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                singleLine = true,
                enabled = busyText == null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_filtered_pdf_name_input"),
            )

            // Filter picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Enhancement Filter",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScanFilter.entries.forEach { filter ->
                        val selected = selectedFilter == filter
                        Surface(
                            onClick = { if (busyText == null) selectedFilter = filter },
                            color = if (selected) Color(0xFF1F3B31) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) Color(0xFF22A06B) else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(filter.swatchColor),
                                )
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) Color(0xFF7CF0C2) else MaterialTheme.colorScheme.onSurface,
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color(0xFF7CF0C2),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedFilter != ScanFilter.ORIGINAL) {
                val strengthText = when {
                    strength < 0.85f -> "Soft"
                    strength > 1.15f -> "Ultra Pro"
                    else -> "Magic Pro"
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Filter Intensity",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "$strengthText · ${(strength * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF22A06B),
                        )
                    }
                    Slider(
                        value = strength,
                        onValueChange = { strength = it },
                        valueRange = 0.6f..1.4f,
                        enabled = busyText == null,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF22A06B),
                            activeTrackColor = Color(0xFF22A06B),
                        ),
                    )
                }
            }

            // Page scope for multi-page PDFs
            if (isPdf && totalPages > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Pages to Include",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = pageScope == FilteredPageScope.ALL,
                            onClick = { if (busyText == null) pageScope = FilteredPageScope.ALL },
                            label = { Text("All ($totalPages)") },
                        )
                        FilterChip(
                            selected = pageScope == FilteredPageScope.CURRENT,
                            onClick = { if (busyText == null) pageScope = FilteredPageScope.CURRENT },
                            label = { Text("Page ${currentPageIndex + 1}") },
                        )
                        FilterChip(
                            selected = pageScope == FilteredPageScope.RANGE,
                            onClick = { if (busyText == null) pageScope = FilteredPageScope.RANGE },
                            label = { Text("Range") },
                        )
                    }
                    if (pageScope == FilteredPageScope.RANGE) {
                        OutlinedTextField(
                            value = rangeSpec,
                            onValueChange = { rangeSpec = it },
                            label = { Text("Page range (e.g. 1-3, 5)") },
                            singleLine = true,
                            enabled = busyText == null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Output quality selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "PDF Quality",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilteredPdfQuality.entries.forEach { q ->
                        FilterChip(
                            selected = quality == q,
                            onClick = { if (busyText == null) quality = q },
                            label = { Text(q.label) },
                        )
                    }
                }
            }

            if (busyText != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = busyText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                }
            } else {
                Button(
                    onClick = {
                        onConfirm(
                            SaveFilteredPdfRequest(
                                fileName = cleanPdfName,
                                filter = selectedFilter,
                                strength = strength,
                                rotationDegrees = initialRotation,
                                quality = quality,
                                pageScope = pageScope,
                                pageRangeSpec = rangeSpec,
                                exportToDevice = false,
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF22A06B),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_filtered_pdf_library_button"),
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save to DomeX Library", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        onConfirm(
                            SaveFilteredPdfRequest(
                                fileName = cleanPdfName,
                                filter = selectedFilter,
                                strength = strength,
                                rotationDegrees = initialRotation,
                                quality = quality,
                                pageScope = pageScope,
                                pageRangeSpec = rangeSpec,
                                exportToDevice = true,
                            ),
                        )
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_filtered_pdf_device_button"),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Copy to Device / Files", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * Multi-page scanner & filter sheet opened from Tools -> Images to PDF.
 * Defaults to CamScanner-level Magic Pro enhancement and bundles all pages into ONE PDF file.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanToFilteredPdfSheet(
    uris: List<Uri>,
    onAddMore: () -> Unit,
    onUpdateUris: (List<Uri>) -> Unit,
    onSaveToPdf: (
        uris: List<Uri>,
        fileName: String,
        filter: ScanFilter,
        strength: Float,
        rotationDegrees: Int,
        quality: FilteredPdfQuality,
        exportToDevice: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var selectedFilter by remember { mutableStateOf(ScanFilter.MAGIC_COLOR) }
    var strength by remember { mutableFloatStateOf(1.0f) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var quality by remember { mutableStateOf(FilteredPdfQuality.HIGH) }
    var activeIndex by remember(uris.size) { mutableIntStateOf(0) }
    var fileName by remember {
        mutableStateOf("DomeX_Scan_MagicPro")
    }

    val safeIndex = activeIndex.coerceIn(0, (uris.size - 1).coerceAtLeast(0))
    val activeUri = uris.getOrNull(safeIndex)
    var previewBitmap by remember(activeUri, selectedFilter, (strength * 10f).roundToInt(), rotationDegrees) {
        mutableStateOf<Bitmap?>(null)
    }
    var previewLoading by remember(activeUri, selectedFilter, (strength * 10f).roundToInt(), rotationDegrees) {
        mutableStateOf(true)
    }

    LaunchedEffect(activeUri, selectedFilter, (strength * 10f).roundToInt(), rotationDegrees) {
        val target = activeUri ?: return@LaunchedEffect
        previewLoading = true
        previewBitmap = withContext(Dispatchers.IO) {
            try {
                val raw = context.contentResolver.openInputStream(target)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 2 })
                } ?: return@withContext null
                val maxSide = 760
                val longest = maxOf(raw.width, raw.height).coerceAtLeast(1)
                val scaled = if (longest > maxSide) {
                    val ratio = maxSide.toFloat() / longest
                    Bitmap.createScaledBitmap(
                        raw,
                        (raw.width * ratio).toInt().coerceAtLeast(1),
                        (raw.height * ratio).toInt().coerceAtLeast(1),
                        true,
                    ).also { if (it !== raw) raw.recycle() }
                } else {
                    raw
                }
                val rotated = if (rotationDegrees % 360 != 0) {
                    DocumentFilterEngine.rotateBitmapCopy(scaled, rotationDegrees).also {
                        if (it !== scaled) scaled.recycle()
                    }
                } else {
                    scaled
                }
                if (selectedFilter.mode == DocumentFilterMode.ORIGINAL) {
                    rotated
                } else {
                    DocumentFilterEngine.applyFilter(rotated, selectedFilter.mode, strength).also {
                        if (it !== rotated) rotated.recycle()
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
        previewLoading = false
    }

    val cleanPdfName = remember(fileName) {
        val trimmed = fileName.trim().ifBlank { "DomeX_Scan" }
        if (trimmed.lowercase().endsWith(".pdf")) trimmed else "$trimmed.pdf"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.AutoFixHigh,
                    contentDescription = null,
                    tint = Color(0xFF22A06B),
                    modifier = Modifier.size(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Scan & Filter to PDF",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${uris.size} page${if (uris.size == 1) "" else "s"} → 1 combined PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // Live Magic Pro enhanced preview card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1A1F25)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBitmap
                when {
                    previewLoading && bmp == null -> CircularProgressIndicator(color = Color(0xFF36D399))
                    bmp != null && !bmp.isRecycled -> Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Filtered page ${safeIndex + 1} preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                    )
                    else -> Text("Preview unavailable", color = Color.White.copy(alpha = 0.7f))
                }
                Surface(
                    color = Color(0xCC12161B),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = "Page ${safeIndex + 1}/${uris.size} · ${selectedFilter.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF7CF0C2),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                Surface(
                    onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                    color = Color(0xCC12161B),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .testTag("scan_pdf_rotate_button"),
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.RotateRight,
                            contentDescription = "Rotate all pages 90 degrees",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Page switcher, reorder & add/remove strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                uris.forEachIndexed { idx, _ ->
                    val selected = idx == safeIndex
                    Surface(
                        onClick = { activeIndex = idx },
                        color = if (selected) Color(0xFF1F3B31) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) Color(0xFF22A06B) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "P${idx + 1}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) Color(0xFF7CF0C2) else MaterialTheme.colorScheme.onSurface,
                            )
                            if (uris.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val next = uris.toMutableList().apply { removeAt(idx) }
                                            onUpdateUris(next)
                                            if (activeIndex >= next.size) activeIndex = (next.size - 1).coerceAtLeast(0)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove page ${idx + 1}",
                                        tint = if (selected) Color(0xFF7CF0C2) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onAddMore,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (uris.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reorder Page ${safeIndex + 1}:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        enabled = safeIndex > 0,
                        onClick = {
                            val list = uris.toMutableList()
                            val item = list.removeAt(safeIndex)
                            list.add(safeIndex - 1, item)
                            onUpdateUris(list)
                            activeIndex = safeIndex - 1
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move page left")
                    }
                    IconButton(
                        enabled = safeIndex < uris.lastIndex,
                        onClick = {
                            val list = uris.toMutableList()
                            val item = list.removeAt(safeIndex)
                            list.add(safeIndex + 1, item)
                            onUpdateUris(list)
                            activeIndex = safeIndex + 1
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move page right")
                    }
                }
            }

            // Filter selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScanFilter.entries.forEach { filter ->
                    val selected = selectedFilter == filter
                    Surface(
                        onClick = { selectedFilter = filter },
                        color = if (selected) Color(0xFF1F3B31) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) Color(0xFF22A06B) else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(filter.swatchColor),
                            )
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) Color(0xFF7CF0C2) else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            if (selectedFilter != ScanFilter.ORIGINAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = when {
                            strength < 0.85f -> "Soft"
                            strength > 1.15f -> "Ultra"
                            else -> "Pro"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF22A06B),
                        modifier = Modifier.width(38.dp),
                    )
                    Slider(
                        value = strength,
                        onValueChange = { strength = it },
                        valueRange = 0.6f..1.4f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF22A06B),
                            activeTrackColor = Color(0xFF22A06B),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text("Output PDF Name") },
                suffix = { Text(".pdf", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilteredPdfQuality.entries.forEach { q ->
                    FilterChip(
                        selected = quality == q,
                        onClick = { quality = q },
                        label = { Text(q.label) },
                    )
                }
            }

            Button(
                onClick = {
                    onSaveToPdf(uris, cleanPdfName, selectedFilter, strength, rotationDegrees, quality, false)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF22A06B),
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("scan_to_pdf_save_library_button"),
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save ${uris.size} Page${if (uris.size == 1) "" else "s"} as 1 PDF", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    onSaveToPdf(uris, cleanPdfName, selectedFilter, strength, rotationDegrees, quality, true)
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("scan_to_pdf_save_device_button"),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save PDF Copy to Device", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

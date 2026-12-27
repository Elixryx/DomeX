package com.elixryx.domex.ui.reader

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.tools.DocumentFilterEngine
import com.elixryx.domex.data.tools.DocumentFilterMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * CamScanner Magic Pro-grade document enhancement filters.
 * Live viewers render the real pixel-level [DocumentFilterEngine] output (shadow removal,
 * white balance, selective ink vibrance, and edge-safe sharpening) with instant GPU fallback.
 */
enum class ScanFilter(
    val label: String,
    val swatchColor: Color,
    val mode: DocumentFilterMode,
) {
    ORIGINAL("Original", Color(0xFFE5DFD3), DocumentFilterMode.ORIGINAL),
    MAGIC_COLOR("Magic Pro", Color(0xFF22A06B), DocumentFilterMode.MAGIC_COLOR),
    LIGHTEN("Lighten", Color(0xFFF6F7F9), DocumentFilterMode.LIGHTEN),
    GRAYSCALE("Gray", Color(0xFF8C949E), DocumentFilterMode.GRAYSCALE),
    BW("B&W Pro", Color(0xFF22272E), DocumentFilterMode.BW);

    /** Fast GPU placeholder matrix shown briefly while the real pixel-level bitmap finishes. */
    fun toColorFilter(): ColorFilter? = when (this) {
        ORIGINAL -> null
        MAGIC_COLOR -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.34f, 0f, 0f, 0f, -16f,
                    0f, 1.34f, 0f, 0f, -16f,
                    0f, 0f, 1.30f, 0f, -12f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        LIGHTEN -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, 18f,
                    0f, 1.15f, 0f, 0f, 18f,
                    0f, 0f, 1.15f, 0f, 18f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        GRAYSCALE -> ColorFilter.colorMatrix(
            ColorMatrix().apply { setToSaturation(0f) }
        )
        BW -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    0.85f, 1.65f, 0.30f, 0f, -210f,
                    0.85f, 1.65f, 0.30f, 0f, -210f,
                    0.85f, 1.65f, 0.30f, 0f, -210f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
}

val CamScannerDeskColor = Color(0xFF1C2026)

private suspend fun rotateBitmapCopy(source: Bitmap, degrees: Int): Bitmap {
    val norm = ((degrees % 360) + 360) % 360
    if (norm == 0) return source
    return withContext(Dispatchers.Default) {
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
}

/**
 * Continuous vertical scrolling PDF reader styled like CamScanner:
 * - Soft dark desk canvas so white paper sheets pop with crisp depth
 * - Pinch-to-zoom (1x–4x), double-tap zoom (1x ↔ 2.5x), and pan when zoomed
 * - Single-finger scrolling passes seamlessly to LazyColumn at 1x zoom
 * - Live Magic Color / B&W / Grayscale / Lighten filters & rotation
 */
@Composable
fun ContinuousPdfViewer(
    pdfFile: File,
    pageCount: Int,
    listState: LazyListState,
    scanFilter: ScanFilter,
    filterStrength: Float = 1.0f,
    rotationDegrees: Int,
    topContentPaddingDp: Int,
    bottomContentPaddingDp: Int,
    loadPage: suspend (File, Int, Int) -> Bitmap?,
    getCachedPage: (File, Int, Int) -> Bitmap?,
    onVisiblePageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize(1080, 1920)) }

    // Track current centered/visible page
    LaunchedEffect(listState, pageCount) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { idx ->
                if (pageCount > 0) {
                    onVisiblePageChanged(idx.coerceIn(0, pageCount - 1))
                }
            }
    }

    val colorFilter = remember(scanFilter) { scanFilter.toColorFilter() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CamScannerDeskColor)
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (scale > 1.15f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.4f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.size
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        // Intercept only when pinching (2+ fingers) OR already zoomed in
                        if (pointerCount >= 2 || scale > 1.02f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            val maxPanX = ((containerSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                            val maxPanY = ((containerSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                            val newOffset = if (newScale <= 1.02f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                    y = (offset.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                                )
                            }
                            scale = newScale
                            offset = newOffset
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = scale <= 1.02f,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = topContentPaddingDp.dp,
                bottom = bottomContentPaddingDp.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
                .testTag("camscanner_pdf_list"),
        ) {
            items(
                count = pageCount.coerceAtLeast(1),
                key = { idx -> "${pdfFile.absolutePath}_$idx" },
            ) { pageIndex ->
                PdfPaperSheetItem(
                    pdfFile = pdfFile,
                    pageIndex = pageIndex,
                    totalPages = pageCount,
                    rotationDegrees = rotationDegrees,
                    scanFilter = scanFilter,
                    filterStrength = filterStrength,
                    fallbackColorFilter = colorFilter,
                    loadPage = loadPage,
                    getCachedPage = getCachedPage,
                )
            }
        }
    }
}

@Composable
private fun PdfPaperSheetItem(
    pdfFile: File,
    pageIndex: Int,
    totalPages: Int,
    rotationDegrees: Int,
    scanFilter: ScanFilter,
    filterStrength: Float,
    fallbackColorFilter: ColorFilter?,
    loadPage: suspend (File, Int, Int) -> Bitmap?,
    getCachedPage: (File, Int, Int) -> Bitmap?,
) {
    val targetWidth = 1280
    val strengthBucket = (filterStrength * 10f).roundToInt()
    val filterKey = "${pdfFile.absolutePath}|${pdfFile.lastModified()}|$pageIndex|$targetWidth|${scanFilter.name}|$strengthBucket"

    var baseBitmap by remember(pdfFile.absolutePath, pdfFile.lastModified(), pageIndex) {
        mutableStateOf(getCachedPage(pdfFile, pageIndex, targetWidth))
    }
    var enhancedBitmap by remember(filterKey) {
        mutableStateOf(
            if (scanFilter == ScanFilter.ORIGINAL) null
            else DocumentFilterEngine.getCachedFiltered(filterKey),
        )
    }
    var displayBitmap by remember(baseBitmap, enhancedBitmap, rotationDegrees) {
        val active = if (scanFilter == ScanFilter.ORIGINAL) baseBitmap else (enhancedBitmap ?: baseBitmap)
        mutableStateOf(if (rotationDegrees % 360 == 0) active else null)
    }
    val showingRealEnhanced = scanFilter != ScanFilter.ORIGINAL && enhancedBitmap != null && enhancedBitmap?.isRecycled == false

    LaunchedEffect(pdfFile.absolutePath, pdfFile.lastModified(), pageIndex) {
        if (baseBitmap == null || baseBitmap?.isRecycled == true) {
            baseBitmap = loadPage(pdfFile, pageIndex, targetWidth)
        }
    }

    LaunchedEffect(baseBitmap, filterKey, scanFilter, strengthBucket) {
        val src = baseBitmap ?: return@LaunchedEffect
        if (src.isRecycled) return@LaunchedEffect
        if (scanFilter == ScanFilter.ORIGINAL) {
            enhancedBitmap = null
        } else {
            enhancedBitmap = DocumentFilterEngine.getOrApplyFilteredPreview(
                cacheKey = filterKey,
                source = src,
                mode = scanFilter.mode,
                strength = strengthBucket / 10f,
            )
        }
    }

    LaunchedEffect(baseBitmap, enhancedBitmap, rotationDegrees) {
        val src = if (scanFilter == ScanFilter.ORIGINAL) baseBitmap else (enhancedBitmap ?: baseBitmap)
        if (src == null || src.isRecycled) {
            displayBitmap = null
            return@LaunchedEffect
        }
        displayBitmap = if (rotationDegrees % 360 == 0) src else rotateBitmapCopy(src, rotationDegrees)
    }

    val bmp = displayBitmap
    val sheetRatio = remember(bmp) {
        if (bmp != null && bmp.height > 0) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            0.707f // Standard A4 ratio placeholder so scrolling stays steady
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(sheetRatio)
                .shadow(elevation = 8.dp, shape = RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1} of $totalPages",
                    contentScale = ContentScale.Fit,
                    colorFilter = if (showingRealEnhanced) null else fallbackColorFilter,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF22A06B),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = "Page ${pageIndex + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF5C6470),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${pageIndex + 1} / $totalPages",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.55f),
        )
    }
}

/**
 * Full-screen CamScanner scanned image viewer with real-time filters, rotation, pinch & double-tap zoom.
 */
@Composable
fun ScannedImageViewer(
    imageFile: File,
    title: String,
    scanFilter: ScanFilter,
    filterStrength: Float = 1.0f,
    rotationDegrees: Int,
    loadImage: suspend (File) -> Bitmap?,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strengthBucket = (filterStrength * 10f).roundToInt()
    val filterKey = "${imageFile.absolutePath}|${imageFile.lastModified()}|img|${scanFilter.name}|$strengthBucket"

    var rawBitmap by remember(imageFile.absolutePath, imageFile.lastModified()) {
        mutableStateOf<Bitmap?>(null)
    }
    var enhancedBitmap by remember(filterKey) {
        mutableStateOf(
            if (scanFilter == ScanFilter.ORIGINAL) null
            else DocumentFilterEngine.getCachedFiltered(filterKey),
        )
    }
    var displayBitmap by remember(rawBitmap, enhancedBitmap, rotationDegrees) {
        val active = if (scanFilter == ScanFilter.ORIGINAL) rawBitmap else (enhancedBitmap ?: rawBitmap)
        mutableStateOf(if (rotationDegrees % 360 == 0) active else null)
    }
    var loadFailed by remember(imageFile.absolutePath) { mutableStateOf(false) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize(1080, 1920)) }

    LaunchedEffect(imageFile.absolutePath, imageFile.lastModified()) {
        val loaded = loadImage(imageFile)
        rawBitmap = loaded
        loadFailed = loaded == null
    }

    LaunchedEffect(rawBitmap, filterKey, scanFilter, strengthBucket) {
        val src = rawBitmap ?: return@LaunchedEffect
        if (src.isRecycled) return@LaunchedEffect
        enhancedBitmap = if (scanFilter == ScanFilter.ORIGINAL) {
            null
        } else {
            DocumentFilterEngine.getOrApplyFilteredPreview(
                cacheKey = filterKey,
                source = src,
                mode = scanFilter.mode,
                strength = strengthBucket / 10f,
            )
        }
    }

    LaunchedEffect(rawBitmap, enhancedBitmap, rotationDegrees) {
        val src = if (scanFilter == ScanFilter.ORIGINAL) rawBitmap else (enhancedBitmap ?: rawBitmap)
        if (src == null || src.isRecycled) return@LaunchedEffect
        displayBitmap = if (rotationDegrees % 360 == 0) src else rotateBitmapCopy(src, rotationDegrees)
    }

    LaunchedEffect(rotationDegrees) {
        scale = 1f
        offset = Offset.Zero
    }

    val showingRealEnhanced = scanFilter != ScanFilter.ORIGINAL && enhancedBitmap != null && enhancedBitmap?.isRecycled == false
    val colorFilter = remember(scanFilter) { scanFilter.toColorFilter() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CamScannerDeskColor)
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (scale > 1.15f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.6f
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        if (event.changes.size >= 2 || scale > 1.02f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4.5f)
                            val maxPanX = ((containerSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                            val maxPanY = ((containerSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                            scale = newScale
                            offset = if (newScale <= 1.02f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                    y = (offset.y + panChange.y).coerceIn(-maxPanY, maxPanY),
                                )
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val bmp = displayBitmap
        when {
            loadFailed -> Text(
                text = "Unable to display image.",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodyLarge,
            )
            bmp == null -> CircularProgressIndicator(color = Color(0xFF22A06B))
            else -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 68.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    colorFilter = if (showingRealEnhanced) null else colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}

/**
 * Floating CamScanner-style horizontal filter bar (Original, Magic Pro, Lighten, Gray, B&W Pro)
 * with live intensity tuning and a direct "Save PDF" action.
 */
@Composable
fun ScanFilterStrip(
    selected: ScanFilter,
    onSelect: (ScanFilter) -> Unit,
    filterStrength: Float = 1.0f,
    onStrengthChange: (Float) -> Unit = {},
    onSaveFilteredPdf: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0xF2151920),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = "Filters",
                    tint = Color(0xFF36D399),
                    modifier = Modifier.size(18.dp),
                )
                ScanFilter.entries.forEach { filter ->
                    val isSelected = selected == filter
                    val borderColor by animateColorAsState(
                        if (isSelected) Color(0xFF36D399) else Color.White.copy(alpha = 0.2f),
                        label = "filterBorder",
                    )
                    Surface(
                        onClick = { onSelect(filter) },
                        color = if (isSelected) Color(0xFF1F3B31) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier.testTag("scan_filter_${filter.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(filter.swatchColor),
                            )
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isSelected) Color(0xFF7CF0C2) else Color.White.copy(alpha = 0.9f),
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF7CF0C2),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (selected != ScanFilter.ORIGINAL || onSaveFilteredPdf != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (selected != ScanFilter.ORIGINAL) {
                        val levelLabel = when {
                            filterStrength < 0.85f -> "Soft"
                            filterStrength > 1.15f -> "Ultra"
                            else -> "Pro"
                        }
                        Text(
                            text = levelLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF7CF0C2),
                            modifier = Modifier.width(34.dp),
                        )
                        Slider(
                            value = filterStrength,
                            onValueChange = onStrengthChange,
                            valueRange = 0.6f..1.4f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF36D399),
                                activeTrackColor = Color(0xFF36D399),
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .testTag("scan_filter_strength_slider"),
                        )
                    } else {
                        Text(
                            text = "Save document pages into one PDF",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (onSaveFilteredPdf != null) {
                        Surface(
                            onClick = onSaveFilteredPdf,
                            color = Color(0xFF22A06B),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("scan_filter_save_pdf_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = "Save filtered PDF",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Save PDF",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating translucent page counter pill (e.g. "2 / 12") — tapping opens the thumbnail grid.
 */
@Composable
fun FloatingPagePill(
    currentPageOneBased: Int,
    totalPages: Int,
    onClick: () -> Unit,
    showGridIcon: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = Color(0xCC12161B),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier.testTag("reader_page_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showGridIcon) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "All pages",
                    tint = Color(0xFF7CF0C2),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = "$currentPageOneBased / $totalPages",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}

/**
 * CamScanner-style thumbnail grid modal sheet for instant visual page jumping.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageGridSheet(
    pdfFile: File,
    pageCount: Int,
    currentPageIndex: Int,
    scanFilter: ScanFilter,
    loadThumbnail: suspend (File, Int, Int) -> Bitmap?,
    getCachedThumbnail: (File, Int, Int) -> Bitmap?,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorFilter = remember(scanFilter) { scanFilter.toColorFilter() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF1A1E24),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 280.dp, max = 580.dp)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Pages ($pageCount)",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = "Tap any page to jump straight to it",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close page grid", tint = Color.White)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items((0 until pageCount).toList(), key = { it }) { pageIdx ->
                    val isCurrent = pageIdx == currentPageIndex
                    var thumb by remember(pdfFile.absolutePath, pageIdx) {
                        mutableStateOf(getCachedThumbnail(pdfFile, pageIdx, 280))
                    }
                    LaunchedEffect(pdfFile.absolutePath, pageIdx) {
                        if (thumb == null || thumb?.isRecycled == true) {
                            thumb = loadThumbnail(pdfFile, pageIdx, 280)
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectPage(pageIdx)
                                onDismiss()
                            }
                            .padding(2.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = BorderStroke(
                                width = if (isCurrent) 2.5.dp else 1.dp,
                                color = if (isCurrent) Color(0xFF36D399) else Color.White.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val bmp = thumb
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Thumbnail page ${pageIdx + 1}",
                                        contentScale = ContentScale.Crop,
                                        colorFilter = colorFilter,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF22A06B),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${pageIdx + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (isCurrent) Color(0xFF7CF0C2) else Color.White.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}

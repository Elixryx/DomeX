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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.File

/**
 * CamScanner-style real-time document enhancement filters rendered on GPU via ColorMatrix.
 */
enum class ScanFilter(val label: String, val swatchColor: Color) {
    ORIGINAL("Original", Color(0xFFE5DFD3)),
    MAGIC_COLOR("Magic Color", Color(0xFF22A06B)),
    LIGHTEN("Lighten", Color(0xFFF6F7F9)),
    GRAYSCALE("Gray", Color(0xFF8C949E)),
    BW("B&W", Color(0xFF22272E));

    fun toColorFilter(): ColorFilter? = when (this) {
        ORIGINAL -> null
        MAGIC_COLOR -> ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1.28f, 0f, 0f, 0f, -14f,
                    0f, 1.28f, 0f, 0f, -14f,
                    0f, 0f, 1.24f, 0f, -10f,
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
                    colorFilter = colorFilter,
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
    colorFilter: ColorFilter?,
    loadPage: suspend (File, Int, Int) -> Bitmap?,
    getCachedPage: (File, Int, Int) -> Bitmap?,
) {
    val targetWidth = 1440
    var baseBitmap by remember(pdfFile.absolutePath, pdfFile.lastModified(), pageIndex) {
        mutableStateOf(getCachedPage(pdfFile, pageIndex, targetWidth))
    }
    var displayBitmap by remember(baseBitmap, rotationDegrees) {
        mutableStateOf(if (rotationDegrees % 360 == 0) baseBitmap else null)
    }

    LaunchedEffect(pdfFile.absolutePath, pdfFile.lastModified(), pageIndex) {
        if (baseBitmap == null || baseBitmap?.isRecycled == true) {
            baseBitmap = loadPage(pdfFile, pageIndex, targetWidth)
        }
    }

    LaunchedEffect(baseBitmap, rotationDegrees) {
        val src = baseBitmap ?: return@LaunchedEffect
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
                    colorFilter = colorFilter,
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
    rotationDegrees: Int,
    loadImage: suspend (File) -> Bitmap?,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var rawBitmap by remember(imageFile.absolutePath, imageFile.lastModified()) {
        mutableStateOf<Bitmap?>(null)
    }
    var displayBitmap by remember(rawBitmap, rotationDegrees) {
        mutableStateOf(if (rotationDegrees % 360 == 0) rawBitmap else null)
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

    LaunchedEffect(rawBitmap, rotationDegrees) {
        val src = rawBitmap ?: return@LaunchedEffect
        displayBitmap = if (rotationDegrees % 360 == 0) src else rotateBitmapCopy(src, rotationDegrees)
        scale = 1f
        offset = Offset.Zero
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
                    colorFilter = colorFilter,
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
 * Floating CamScanner-style horizontal filter bar (Original, Magic Color, Lighten, Gray, B&W).
 */
@Composable
fun ScanFilterStrip(
    selected: ScanFilter,
    onSelect: (ScanFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color(0xEE181C22),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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

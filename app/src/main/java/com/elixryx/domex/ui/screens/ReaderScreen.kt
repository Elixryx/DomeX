package com.elixryx.domex.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elixryx.domex.R
import com.elixryx.domex.data.model.Annotation
import com.elixryx.domex.data.model.AnnotationKind
import com.elixryx.domex.data.model.DocumentFormat
import com.elixryx.domex.data.model.DocumentSection
import com.elixryx.domex.data.model.DocumentVersion
import com.elixryx.domex.data.model.QaMessage
import com.elixryx.domex.data.model.ReaderFont
import com.elixryx.domex.data.model.ReadingTheme
import com.elixryx.domex.data.model.SummaryLength
import com.elixryx.domex.data.model.UserPreferences
import com.elixryx.domex.data.tts.TtsState
import com.elixryx.domex.ui.ReaderSessionState
import com.elixryx.domex.ui.reader.CamScannerDeskColor
import com.elixryx.domex.ui.reader.ContinuousPdfViewer
import com.elixryx.domex.ui.reader.FloatingPagePill
import com.elixryx.domex.ui.reader.PageGridSheet
import com.elixryx.domex.ui.reader.PagedTextReader
import com.elixryx.domex.ui.reader.SaveFilteredPdfRequest
import com.elixryx.domex.ui.reader.SaveFilteredPdfSheet
import com.elixryx.domex.ui.reader.ScanFilter
import com.elixryx.domex.ui.AiTaskState
import com.elixryx.domex.ui.reader.ScanFilterStrip
import com.elixryx.domex.ui.reader.ScannedImageViewer
import com.elixryx.domex.ui.reader.ShareDocumentSheet
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.io.File

private enum class ActiveReaderSheet { NONE, INSIGHTS, SUMMARY, TRANSLATE, QA, APPEARANCE, AI_HUB, PAGE_GRID, SHARE, SAVE_FILTERED_PDF }

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun ReaderScreen(
    state: ReaderSessionState,
    prefs: UserPreferences,
    annotations: List<Annotation>,
    qaMessages: List<QaMessage>,
    versions: List<DocumentVersion>,
    ttsState: TtsState,
    onBack: () -> Unit,
    onThemeChange: (ReadingTheme) -> Unit,
    onFontChange: (ReaderFont) -> Unit,
    onFontSizeChange: (Long) -> Unit,
    onSearchChange: (String, Boolean) -> Unit,
    onStepSearchMatch: (Int) -> Int?,
    onSetPageViewMode: (Boolean) -> Unit,
    onVisiblePdfPageChanged: (Int) -> Unit,
    loadPdfPageCached: suspend (File, Int, Int) -> Bitmap?,
    getCachedPdfPage: (File, Int, Int) -> Bitmap?,
    loadScannedImage: suspend (File) -> Bitmap?,
    onUnlockEncryptedPdf: (String, Boolean) -> Unit,
    onRunOcr: (Boolean) -> Unit,
    onToggleSpeak: (Int) -> Unit,
    onCycleTtsSpeed: () -> Unit,
    onSaveProgress: (Int) -> Unit,
    onAddAnnotation: (AnnotationKind, String, String?, String, Int, Int) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onRunSummary: (SummaryLength) -> Unit,
    onRunTranslation: (String) -> Unit,
    onAskQuestion: (String) -> Unit,
    onExtractEntities: () -> Unit,
    onExportMarkdown: () -> Unit,
    onExportAudio: () -> Unit,
    onShareText: (String) -> Unit,
    onShareFile: (File, String, String) -> Unit,
    onSaveFilteredPdf: (SaveFilteredPdfRequest, onDone: () -> Unit) -> Unit = { _, done -> done() },
    busyTaskText: String? = null,
    onMoveToVault: (() -> Unit)? = null,
    onPanicLock: (() -> Unit)? = null,
) {
    BackHandler { onBack() }

    val record = state.record
    val parsed = state.parsed
    val scope = rememberCoroutineScope()

    val pdfListState = rememberLazyListState()
    val textListState = rememberLazyListState()

    var chromeVisible by remember { mutableStateOf(true) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showFilterStrip by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActiveReaderSheet.NONE) }
    var selectedSectionForAnn by remember { mutableStateOf<DocumentSection?>(null) }

    var scanFilter by remember(record?.id) { mutableStateOf(ScanFilter.ORIGINAL) }
    var filterStrength by remember(record?.id) { mutableFloatStateOf(1.0f) }
    var rotationDegrees by remember(record?.id) { mutableIntStateOf(0) }
    var textSheetPage by remember { mutableIntStateOf(0) }
    var textSheetCount by remember { mutableIntStateOf(1) }

    val supportsVisualPages = (parsed?.format == DocumentFormat.PDF || parsed?.format == DocumentFormat.IMAGE) &&
        parsed.encrypted == false
    val isVisualPageMode = supportsVisualPages && state.showPdfPageView
    val activeFile = remember(state.activeReadFilePath) {
        state.activeReadFilePath?.let { File(it) }
    }

    // Resume last PDF page when opening PDF in visual mode
    LaunchedEffect(activeFile?.absolutePath, parsed?.pageCount) {
        val targetPage = record?.lastPageIndex?.toInt() ?: 0
        if (parsed?.format == DocumentFormat.PDF && !parsed.encrypted && targetPage > 0 && targetPage < parsed.pageCount) {
            pdfListState.scrollToItem(targetPage)
        }
    }

    // Save reading progress gently as user scrolls text sheets
    LaunchedEffect(textListState, parsed, isVisualPageMode) {
        if (parsed == null || isVisualPageMode) return@LaunchedEffect
        snapshotFlow { textListState.firstVisibleItemIndex }
            .debounce(800L)
            .collect { sheetIdx ->
                val approxSec = (sheetIdx * 10).coerceIn(0, (parsed.sections.size - 1).coerceAtLeast(0))
                onSaveProgress(approxSec)
            }
    }

    val topChromeBg = if (isVisualPageMode) Color(0xEC161A20) else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    val topChromeFg = if (isVisualPageMode) Color.White else MaterialTheme.colorScheme.onSurface
    val topChromeSub = if (isVisualPageMode) Color.White.copy(alpha = 0.68f) else MaterialTheme.colorScheme.onSurfaceVariant
    val bottomChromeBg = if (isVisualPageMode) Color(0xF0161A20) else MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
    val camGreen = Color(0xFF2CC58C)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isVisualPageMode) CamScannerDeskColor else MaterialTheme.colorScheme.background),
    ) {
        // 1. FULL-BLEED DOCUMENT CONTENT LAYER
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = if (isVisualPageMode) camGreen else MaterialTheme.colorScheme.primary)
            }
            !state.error.isNullOrBlank() -> Box(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
            }
            parsed?.encrypted == true -> EncryptedPdfUnlockCard(
                error = state.pdfUnlockError,
                busy = state.pdfUnlockBusy,
                recordKey = record?.id,
                onUnlock = onUnlockEncryptedPdf,
            )
            parsed != null && isVisualPageMode && parsed.format == DocumentFormat.PDF && activeFile != null -> {
                ContinuousPdfViewer(
                    pdfFile = activeFile,
                    pageCount = parsed.pageCount.coerceAtLeast(1),
                    listState = pdfListState,
                    scanFilter = scanFilter,
                    filterStrength = filterStrength,
                    rotationDegrees = rotationDegrees,
                    topContentPaddingDp = 104,
                    bottomContentPaddingDp = 128,
                    loadPage = loadPdfPageCached,
                    getCachedPage = getCachedPdfPage,
                    onVisiblePageChanged = onVisiblePdfPageChanged,
                    onToggleChrome = {
                        chromeVisible = !chromeVisible
                        if (!chromeVisible) showFilterStrip = false
                    },
                )
            }
            parsed != null && isVisualPageMode && parsed.format == DocumentFormat.IMAGE && activeFile != null -> {
                ScannedImageViewer(
                    imageFile = activeFile,
                    title = record?.title ?: parsed.title,
                    scanFilter = scanFilter,
                    filterStrength = filterStrength,
                    rotationDegrees = rotationDegrees,
                    loadImage = loadScannedImage,
                    onToggleChrome = {
                        chromeVisible = !chromeVisible
                        if (!chromeVisible) showFilterStrip = false
                    },
                )
            }
            parsed != null -> {
                PagedTextReader(
                    sections = parsed.sections,
                    prefs = prefs,
                    annotations = annotations,
                    speakingSectionIndex = if (ttsState.speaking) ttsState.activeSectionIndex else null,
                    searchQuery = state.searchQuery,
                    regexMode = state.regexMode,
                    listState = textListState,
                    topContentPaddingDp = if (showSearchBar) 168 else 104,
                    bottomContentPaddingDp = 112,
                    onTapSection = { selectedSectionForAnn = it },
                    onTapMarginToggleChrome = { chromeVisible = !chromeVisible },
                    onVisiblePageChanged = { idx, total ->
                        textSheetPage = idx
                        textSheetCount = total
                    },
                )
            }
        }

        // 2. FLOATING AUTO-HIDING TOP BAR (CamScanner style)
        AnimatedVisibility(
            visible = chromeVisible || showSearchBar || parsed?.encrypted == true,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topChromeBg)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to library",
                            tint = topChromeFg,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record?.title ?: "Reader",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = topChromeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (parsed != null && !parsed.encrypted) {
                            val meta = if (parsed.format == DocumentFormat.PDF) {
                                "PDF · ${parsed.pageCount} page${if (parsed.pageCount == 1) "" else "s"}"
                            } else {
                                "${parsed.format.label} · ${if (parsed.wordCount > 0) "${parsed.wordCount} words" else "${parsed.pageCount}p"}"
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = topChromeSub,
                                maxLines = 1,
                            )
                        }
                    }

                    // 1-tap Page | Text toggle pill for PDFs and scanned images
                    if (supportsVisualPages) {
                        Surface(
                            color = if (isVisualPageMode) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isVisualPageMode) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ViewModePillButton(
                                    label = "Page",
                                    selected = isVisualPageMode,
                                    darkBar = isVisualPageMode,
                                    accent = camGreen,
                                    onClick = { onSetPageViewMode(true) },
                                    testTag = "mode_page_button",
                                )
                                ViewModePillButton(
                                    label = "Text",
                                    selected = !isVisualPageMode,
                                    darkBar = isVisualPageMode,
                                    accent = camGreen,
                                    onClick = {
                                        onSetPageViewMode(false)
                                        if (parsed?.needsOcr == true && !state.ocrBusy) {
                                            onRunOcr(false)
                                        }
                                    },
                                    testTag = "mode_text_button",
                                )
                            }
                        }
                    }

                    if (parsed != null && !parsed.encrypted && !isVisualPageMode) {
                        IconButton(
                            onClick = { showSearchBar = !showSearchBar },
                            modifier = Modifier.testTag("reader_search_toggle"),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search document", tint = topChromeFg)
                        }
                    }

                    if (parsed != null && !parsed.encrypted) {
                        IconButton(
                            onClick = { activeSheet = ActiveReaderSheet.SHARE },
                            modifier = Modifier.testTag("reader_share_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_action),
                                tint = topChromeFg,
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More reader options", tint = topChromeFg)
                        }
                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FormatListBulleted, null) },
                                text = { Text("TOC, Notes & History") },
                                onClick = {
                                    showOverflowMenu = false
                                    activeSheet = ActiveReaderSheet.INSIGHTS
                                },
                            )
                            if (supportsVisualPages) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                    text = { Text("Save Filtered PDF…") },
                                    onClick = {
                                        showOverflowMenu = false
                                        activeSheet = ActiveReaderSheet.SAVE_FILTERED_PDF
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.RotateRight, null) },
                                    text = { Text("Rotate View 90°") },
                                    onClick = {
                                        showOverflowMenu = false
                                        rotationDegrees = (rotationDegrees + 90) % 360
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null) },
                                    text = { Text("Run Offline OCR (Current Page)") },
                                    onClick = {
                                        showOverflowMenu = false
                                        onRunOcr(false)
                                    },
                                )
                                if (parsed?.format == DocumentFormat.PDF && parsed.pageCount > 1) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null) },
                                        text = { Text("OCR All Pages (up to 8)") },
                                        onClick = {
                                            showOverflowMenu = false
                                            onRunOcr(true)
                                        },
                                    )
                                }
                            }
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                text = { Text("Search Document") },
                                onClick = {
                                    showOverflowMenu = false
                                    if (isVisualPageMode) onSetPageViewMode(false)
                                    showSearchBar = true
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                text = { Text("Export Annotated Markdown") },
                                onClick = {
                                    showOverflowMenu = false
                                    onExportMarkdown()
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) },
                                text = { Text("Export Audio (WAV)") },
                                onClick = {
                                    showOverflowMenu = false
                                    onExportAudio()
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                text = { Text("Share Document…") },
                                onClick = {
                                    showOverflowMenu = false
                                    activeSheet = ActiveReaderSheet.SHARE
                                },
                            )
                            if (onMoveToVault != null && record?.inVault == false && record.fileLocked == false) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Shield, null) },
                                    text = { Text("Move to Hidden Vault") },
                                    onClick = {
                                        showOverflowMenu = false
                                        onMoveToVault()
                                    },
                                )
                            }
                            if (onPanicLock != null) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary) },
                                    text = { Text("Lock DomeX", color = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onPanicLock()
                                    },
                                )
                            }
                        }
                    }
                }

                // Inline Search Bar
                AnimatedVisibility(visible = showSearchBar && !isVisualPageMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = { onSearchChange(it, state.regexMode) },
                            placeholder = { Text(if (state.regexMode) "Regex pattern…" else "Find in doc…") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reader_search_input"),
                        )
                        FilterChip(
                            selected = state.regexMode,
                            onClick = { onSearchChange(state.searchQuery, !state.regexMode) },
                            label = { Text(".*") },
                        )
                        if (state.searchMatches.isNotEmpty()) {
                            Text(
                                text = "${state.activeMatchPos + 1}/${state.searchMatches.size}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            IconButton(onClick = {
                                onStepSearchMatch(-1)?.let { idx ->
                                    scope.launch { textListState.animateScrollToItem((idx / 12).coerceAtLeast(0)) }
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous match")
                            }
                            IconButton(onClick = {
                                onStepSearchMatch(1)?.let { idx ->
                                    scope.launch { textListState.animateScrollToItem((idx / 12).coerceAtLeast(0)) }
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next match")
                            }
                        }
                        IconButton(onClick = {
                            onSearchChange("", false)
                            showSearchBar = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close search")
                        }
                    }
                }

                // Compact OCR status pill when extracting or reporting an error
                AnimatedVisibility(visible = state.ocrBusy || !state.ocrError.isNullOrBlank()) {
                    Surface(
                        color = if (!state.ocrError.isNullOrBlank()) MaterialTheme.colorScheme.errorContainer else Color(0xFF1F3B31),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (state.ocrBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF7CF0C2),
                                )
                            } else {
                                Icon(Icons.Rounded.DocumentScanner, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = if (state.ocrBusy) "Extracting searchable text…" else state.ocrError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!state.ocrError.isNullOrBlank()) MaterialTheme.colorScheme.onErrorContainer else Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            if (!state.ocrBusy) {
                                TextButton(onClick = { onRunOcr(false) }) { Text("Retry") }
                            }
                        }
                    }
                }
            }
        }

        // 3. FLOATING PAGE COUNTER PILL (Always accessible in multi-page docs!)
        if (parsed != null && !parsed.encrypted && parsed.format != DocumentFormat.IMAGE) {
            val pillBottomPad = if (chromeVisible) (if (showFilterStrip && isVisualPageMode) 204.dp else 94.dp) else 28.dp
            FloatingPagePill(
                currentPageOneBased = if (isVisualPageMode) (state.currentPdfPage + 1) else (textSheetPage + 1),
                totalPages = if (isVisualPageMode) parsed.pageCount.coerceAtLeast(1) else textSheetCount.coerceAtLeast(1),
                showGridIcon = isVisualPageMode && parsed.format == DocumentFormat.PDF,
                onClick = {
                    if (isVisualPageMode && parsed.format == DocumentFormat.PDF) {
                        activeSheet = ActiveReaderSheet.PAGE_GRID
                    } else {
                        activeSheet = ActiveReaderSheet.INSIGHTS
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = pillBottomPad),
            )
        }

        // 4. FLOATING AUTO-HIDING BOTTOM BAR (CamScanner action strip)
        AnimatedVisibility(
            visible = chromeVisible && parsed != null && !parsed.encrypted,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = showFilterStrip && isVisualPageMode) {
                    ScanFilterStrip(
                        selected = scanFilter,
                        onSelect = { scanFilter = it },
                        filterStrength = filterStrength,
                        onStrengthChange = { filterStrength = it },
                        onSaveFilteredPdf = { activeSheet = ActiveReaderSheet.SAVE_FILTERED_PDF },
                    )
                }

                AnimatedVisibility(visible = ttsState.speaking) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Reading section ${(ttsState.activeSectionIndex + 1).coerceAtLeast(1)}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onCycleTtsSpeed) {
                                Text(String.format("%.2fx", ttsState.speed))
                            }
                            IconButton(onClick = { onToggleSpeak(0) }) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop reading aloud")
                            }
                        }
                    }
                }

                Surface(
                    color = bottomChromeBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isVisualPageMode) {
                            DockButton(
                                icon = Icons.Rounded.DocumentScanner,
                                label = "To Text",
                                active = false,
                                darkBar = true,
                                accent = camGreen,
                                onClick = {
                                    onSetPageViewMode(false)
                                    if (parsed.needsOcr) onRunOcr(false)
                                },
                            )
                            DockButton(
                                icon = Icons.Rounded.AutoFixHigh,
                                label = if (scanFilter == ScanFilter.ORIGINAL) "Filter" else scanFilter.label.take(7),
                                active = showFilterStrip || scanFilter != ScanFilter.ORIGINAL,
                                darkBar = true,
                                accent = camGreen,
                                onClick = { showFilterStrip = !showFilterStrip },
                            )
                            DockButton(
                                icon = Icons.AutoMirrored.Rounded.RotateRight,
                                label = "Rotate",
                                active = rotationDegrees != 0,
                                darkBar = true,
                                accent = camGreen,
                                onClick = { rotationDegrees = (rotationDegrees + 90) % 360 },
                            )
                            if (scanFilter != ScanFilter.ORIGINAL || rotationDegrees != 0) {
                                DockButton(
                                    icon = Icons.Rounded.FileDownload,
                                    label = "Save PDF",
                                    active = true,
                                    darkBar = true,
                                    accent = camGreen,
                                    onClick = { activeSheet = ActiveReaderSheet.SAVE_FILTERED_PDF },
                                )
                            } else if (parsed.format == DocumentFormat.PDF) {
                                DockButton(
                                    icon = Icons.Rounded.GridView,
                                    label = "Pages",
                                    active = false,
                                    darkBar = true,
                                    accent = camGreen,
                                    onClick = { activeSheet = ActiveReaderSheet.PAGE_GRID },
                                )
                            } else {
                                DockButton(
                                    icon = Icons.Rounded.Share,
                                    label = "Share",
                                    active = false,
                                    darkBar = true,
                                    accent = camGreen,
                                    onClick = { activeSheet = ActiveReaderSheet.SHARE },
                                )
                            }
                        } else {
                            DockButton(Icons.Rounded.TextFields, "Style") { activeSheet = ActiveReaderSheet.APPEARANCE }
                            DockButton(
                                icon = if (ttsState.speaking) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver,
                                label = if (ttsState.speaking) "Stop" else "Listen",
                                active = ttsState.speaking,
                                onClick = { onToggleSpeak(textListState.firstVisibleItemIndex * 10) },
                            )
                            DockButton(Icons.Rounded.Search, "Search") { showSearchBar = true }
                            DockButton(Icons.Rounded.Share, "Share") { activeSheet = ActiveReaderSheet.SHARE }
                        }
                    }
                }
            }
        }
    }

    // Bottom sheets & dialogs
    when (activeSheet) {
        ActiveReaderSheet.PAGE_GRID -> if (activeFile != null && parsed?.format == DocumentFormat.PDF) {
            PageGridSheet(
                pdfFile = activeFile,
                pageCount = parsed.pageCount.coerceAtLeast(1),
                currentPageIndex = state.currentPdfPage,
                scanFilter = scanFilter,
                loadThumbnail = loadPdfPageCached,
                getCachedThumbnail = getCachedPdfPage,
                onSelectPage = { pageIdx ->
                    scope.launch { pdfListState.animateScrollToItem(pageIdx) }
                    onVisiblePdfPageChanged(pageIdx)
                },
                onDismiss = { activeSheet = ActiveReaderSheet.NONE },
            )
        }
        ActiveReaderSheet.AI_HUB -> ReaderAiHubSheet(
            onPick = { target -> activeSheet = target },
            onListen = {
                activeSheet = ActiveReaderSheet.NONE
                onToggleSpeak(0)
            },
            onShare = { activeSheet = ActiveReaderSheet.SHARE },
            onRunOcrAll = {
                activeSheet = ActiveReaderSheet.NONE
                onRunOcr(true)
                onSetPageViewMode(false)
            },
            showOcrAll = parsed?.format == DocumentFormat.PDF && parsed.pageCount > 1,
            onDismiss = { activeSheet = ActiveReaderSheet.NONE },
        )
        ActiveReaderSheet.SHARE -> {
            val shareSummaryText = (state.summaryState as? AiTaskState.Done)?.text
                ?.takeIf { it.isNotBlank() }
                ?: record?.summaryMedium?.takeIf { it.isNotBlank() }
                ?: record?.summaryShort?.takeIf { it.isNotBlank() }
                ?: record?.summaryDetailed?.takeIf { it.isNotBlank() }
            val canShareFile = activeFile != null && activeFile.exists() && parsed?.encrypted != true
            val plainText = parsed?.fullPlainText.orEmpty()
            ShareDocumentSheet(
                documentTitle = record?.title ?: parsed?.title ?: "Document",
                formatLabel = parsed?.format?.label ?: record?.formatEnum?.label ?: "File",
                fileAvailable = canShareFile,
                textAvailable = plainText.isNotBlank(),
                summaryAvailable = !shareSummaryText.isNullOrBlank(),
                onShareFile = {
                    activeFile?.let { file ->
                        val fallbackExt = parsed?.format?.extensions?.firstOrNull() ?: "bin"
                        val displayName = record?.fileName?.takeIf { it.isNotBlank() }
                            ?: "${record?.title ?: "document"}.$fallbackExt"
                        val mime = record?.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                            ?: when (parsed?.format) {
                                DocumentFormat.PDF -> "application/pdf"
                                DocumentFormat.IMAGE -> "image/*"
                                DocumentFormat.TXT, DocumentFormat.MD, DocumentFormat.CSV -> "text/plain"
                                DocumentFormat.HTML -> "text/html"
                                DocumentFormat.JSON -> "application/json"
                                DocumentFormat.XML -> "application/xml"
                                else -> "*/*"
                            }
                        onShareFile(file, displayName, mime)
                    }
                },
                onShareText = { onShareText(plainText) },
                onShareSummary = { shareSummaryText?.let(onShareText) },
                onExportMarkdown = onExportMarkdown,
                onDismiss = { activeSheet = ActiveReaderSheet.NONE },
            )
        }
        ActiveReaderSheet.INSIGHTS -> InsightsSheet(
            toc = parsed?.tableOfContents.orEmpty(),
            annotations = annotations,
            entities = state.entities,
            savedEntities = record?.extractedEntities.orEmpty(),
            entitiesBusy = state.entitiesBusy,
            entitiesError = state.entitiesError,
            versions = versions,
            onDismiss = { activeSheet = ActiveReaderSheet.NONE },
            onJumpToSection = { idx ->
                if (isVisualPageMode) onSetPageViewMode(false)
                scope.launch { textListState.animateScrollToItem((idx / 12).coerceAtLeast(0)) }
            },
            onDeleteAnnotation = onDeleteAnnotation,
            onExtractEntities = onExtractEntities,
        )
        ActiveReaderSheet.SUMMARY -> SummarySheet(
            summaryState = state.summaryState,
            cachedShort = record?.summaryShort,
            cachedMedium = record?.summaryMedium,
            cachedDetailed = record?.summaryDetailed,
            onGenerate = onRunSummary,
            onExportText = onShareText,
            onDismiss = { activeSheet = ActiveReaderSheet.NONE },
        )
        ActiveReaderSheet.TRANSLATE -> TranslationSheet(
            translationState = state.translationState,
            initialLanguage = state.translatedLanguage,
            onTranslate = onRunTranslation,
            onExportText = onShareText,
            onDismiss = { activeSheet = ActiveReaderSheet.NONE },
        )
        ActiveReaderSheet.QA -> QaSheet(
            messages = qaMessages,
            busy = state.qaBusy,
            error = state.qaError,
            onAsk = onAskQuestion,
            onJumpToSection = { idx ->
                if (isVisualPageMode) onSetPageViewMode(false)
                scope.launch { textListState.animateScrollToItem((idx / 12).coerceAtLeast(0)) }
            },
            onDismiss = { activeSheet = ActiveReaderSheet.NONE },
        )
        ActiveReaderSheet.APPEARANCE -> ReaderAppearanceSheet(
            prefs = prefs,
            onThemeChange = onThemeChange,
            onFontChange = onFontChange,
            onFontSizeChange = onFontSizeChange,
            onDismiss = { activeSheet = ActiveReaderSheet.NONE },
        )
        ActiveReaderSheet.SAVE_FILTERED_PDF -> if (parsed != null && activeFile != null) {
            SaveFilteredPdfSheet(
                documentTitle = record?.title ?: parsed.title,
                isPdf = parsed.format == DocumentFormat.PDF,
                totalPages = parsed.pageCount.coerceAtLeast(1),
                currentPageIndex = state.currentPdfPage,
                initialFilter = scanFilter,
                initialStrength = filterStrength,
                initialRotation = rotationDegrees,
                busyText = busyTaskText,
                onConfirm = { request ->
                    onSaveFilteredPdf(request) {
                        activeSheet = ActiveReaderSheet.NONE
                    }
                },
                onDismiss = { activeSheet = ActiveReaderSheet.NONE },
            )
        }
        ActiveReaderSheet.NONE -> Unit
    }

    selectedSectionForAnn?.let { sec ->
        AnnotationDialog(
            section = sec,
            onSave = { kind, text, note, hex ->
                onAddAnnotation(kind, text, note, hex, sec.index, sec.pageNumber)
            },
            onSpeakFromHere = { onToggleSpeak(sec.index) },
            onDismiss = { selectedSectionForAnn = null },
        )
    }
}

@Composable
private fun ViewModePillButton(
    label: String,
    selected: Boolean,
    darkBar: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    val bg = when {
        selected && darkBar -> accent
        selected -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val fg = when {
        selected && darkBar -> Color(0xFF0A1D16)
        selected -> MaterialTheme.colorScheme.onPrimary
        darkBar -> Color.White.copy(alpha = 0.85f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
        )
    }
}

@Composable
private fun DockButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    darkBar: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val tint = when {
        active -> if (darkBar) accent else MaterialTheme.colorScheme.primary
        darkBar -> Color.White.copy(alpha = 0.88f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun EncryptedPdfUnlockCard(
    error: String?,
    busy: Boolean,
    recordKey: String?,
    onUnlock: (String, Boolean) -> Unit,
) {
    var pdfPassword by remember(recordKey) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Locked PDF",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.encrypted_pdf_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(R.string.encrypted_pdf_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pdfPassword,
                    onValueChange = { pdfPassword = it },
                    label = { Text("Enter PDF password") },
                    singleLine = true,
                    enabled = !busy,
                    isError = !error.isNullOrBlank(),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_pdf_password_input"),
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Button(
                    onClick = { onUnlock(pdfPassword, false) },
                    enabled = !busy && pdfPassword.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reader_unlock_pdf_button"),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Unlock & Read")
                }
                OutlinedButton(
                    onClick = { onUnlock(pdfPassword, true) },
                    enabled = !busy && pdfPassword.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reader_save_unlocked_pdf_button"),
                ) {
                    Text("Unlock & Save Copy")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderAiHubSheet(
    onPick: (ActiveReaderSheet) -> Unit,
    onListen: () -> Unit,
    onShare: () -> Unit,
    onRunOcrAll: () -> Unit,
    showOcrAll: Boolean,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Smart Reading Tools",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            AiHubTile(Icons.Rounded.AutoAwesome, "Summarize Document", "Short, medium, or detailed") { onPick(ActiveReaderSheet.SUMMARY) }
            AiHubTile(Icons.Rounded.QuestionAnswer, "Ask Q&A", "Get cited answers from the text") { onPick(ActiveReaderSheet.QA) }
            AiHubTile(Icons.Rounded.Translate, "Translate", "Translate into 10+ languages") { onPick(ActiveReaderSheet.TRANSLATE) }
            AiHubTile(Icons.Rounded.RecordVoiceOver, "Read Aloud (TTS)", "Hands-free listening") { onListen() }
            AiHubTile(Icons.Rounded.Share, "Share Document", "Send file, extracted text, or summary") { onShare() }
            if (showOcrAll) {
                AiHubTile(Icons.Rounded.DocumentScanner, "OCR All Pages", "Extract searchable text offline") { onRunOcrAll() }
            }
            AiHubTile(Icons.Rounded.FormatListBulleted, "Notes & Table of Contents", "View highlights, entities & history") { onPick(ActiveReaderSheet.INSIGHTS) }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AiHubTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

package com.elixryx.domex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.cloud.GoogleAccountState
import com.elixryx.domex.data.model.DocumentFormat
import com.elixryx.domex.data.model.DocumentRecord
import com.elixryx.domex.data.model.UiState
import com.elixryx.domex.ui.components.FormatBadge
import com.elixryx.domex.ui.components.GlassPillButton
import com.elixryx.domex.ui.components.LimeFilterChip
import com.elixryx.domex.ui.components.MonoMetaLabel
import com.elixryx.domex.ui.components.SplitHeadline
import com.elixryx.domex.ui.components.formatBadgeColor
import com.elixryx.domex.ui.components.formatFileSize
import com.elixryx.domex.ui.components.formatReadingTime
import com.elixryx.domex.ui.components.glassCardColor
import com.elixryx.domex.ui.components.highlightTintBackground
import com.elixryx.domex.ui.theme.HomeRustAccent
import com.elixryx.domex.ui.theme.OnHomeRustAccent
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults

import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.ViewAgenda
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITES("Starred"),
    PDF("PDF"),
    DOCS("Docs"),
    LOCKED("Locked"),
}

private enum class LibrarySort(val label: String) {
    RECENT("Recent"),
    NAME("Name"),
    SIZE("Size"),
    TYPE("Type"),
}

@Composable
fun LibraryScreen(
    documentsState: UiState<List<DocumentRecord>>,
    importing: Boolean,
    scanningFolders: Boolean,
    scanStatusText: String?,
    hasSavedFolder: Boolean,
    googleAccountState: GoogleAccountState,
    hasPinSet: Boolean,
    vaultCount: Int,
    onImportDocs: () -> Unit,
    onRequestFolderAccess: () -> Unit,
    onOpenGoogleDrive: () -> Unit,
    onBackupDocToDrive: (DocumentRecord) -> Unit,
    onScanImageOcr: () -> Unit,
    onOpenDocument: (DocumentRecord) -> Unit,
    onUnlockAndOpenDocument: (DocumentRecord, String) -> Unit,
    onUnlockEncryptedPdf: (DocumentRecord, String, Boolean, (String?) -> Unit) -> Unit,
    onToggleFavorite: (DocumentRecord) -> Unit,
    onLockDocument: (DocumentRecord, String) -> Unit,
    onMoveToVault: (DocumentRecord) -> Unit,
    onDeleteDocument: (DocumentRecord) -> Unit,
    onPanicLock: () -> Unit,
    onOpenSecurityTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var activeSort by remember { mutableStateOf(LibrarySort.RECENT) }
    var groupByFolder by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var docToLock by remember { mutableStateOf<DocumentRecord?>(null) }
    var docToUnlock by remember { mutableStateOf<DocumentRecord?>(null) }
    var pdfToUnlock by remember { mutableStateOf<DocumentRecord?>(null) }
    var pdfUnlockBusy by remember { mutableStateOf(false) }
    var pdfUnlockError by remember { mutableStateOf<String?>(null) }

    // Home strictly shows DOCUMENTS only (never gallery images or screenshots)
    val visibleDocs = remember(documentsState) {
        (documentsState as? UiState.Success)?.data.orEmpty()
            .filter { !it.inVault && it.formatEnum != DocumentFormat.IMAGE }
    }

    val detectedFolders = remember(visibleDocs) {
        visibleDocs
            .groupBy { it.folderName.ifBlank { "General" } }
            .map { (name, list) -> name to list.size }
            .sortedByDescending { it.second }
    }

    val continueReadingDocs = remember(visibleDocs) {
        visibleDocs
            .filter { it.readingProgressPct in 1..99 && !it.fileLocked }
            .sortedByDescending { it.updatedAtMs }
            .take(3)
    }

    val filteredDocs by remember(visibleDocs, searchQuery, activeFilter, activeSort, selectedFolder) {
        derivedStateOf {
            val base = visibleDocs.filter { doc ->
                val docFolder = doc.folderName.ifBlank { "General" }
                val matchesFolder = selectedFolder == null || docFolder == selectedFolder
                val matchesFilter = when (activeFilter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.FAVORITES -> doc.favorite
                    LibraryFilter.PDF -> doc.formatEnum == DocumentFormat.PDF
                    LibraryFilter.DOCS -> doc.formatEnum != DocumentFormat.PDF
                    LibraryFilter.LOCKED -> doc.fileLocked || doc.encrypted
                }
                val q = searchQuery.trim()
                val matchesSearch = q.isEmpty() ||
                    doc.title.contains(q, true) ||
                    doc.fileName.contains(q, true) ||
                    doc.format.contains(q, true) ||
                    docFolder.contains(q, true)
                matchesFolder && matchesFilter && matchesSearch
            }
            when (activeSort) {
                LibrarySort.RECENT -> base.sortedByDescending { maxOf(it.updatedAtMs, it.createdAtMs) }
                LibrarySort.NAME -> base.sortedBy { it.title.lowercase(Locale.getDefault()) }
                LibrarySort.SIZE -> base.sortedByDescending { it.sizeBytes }
                LibrarySort.TYPE -> base.sortedWith(compareBy({ it.format }, { it.title.lowercase(Locale.getDefault()) }))
            }
        }
    }

    val groupedDocs = remember(filteredDocs, groupByFolder) {
        if (!groupByFolder) {
            emptyList()
        } else {
            filteredDocs
                .groupBy { it.folderName.ifBlank { "General" } }
                .entries
                .sortedByDescending { it.value.size }
                .map { it.key to it.value }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Branded split-tone glassmorphic header matching DomeX HTML design
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        SplitHeadline(
                            prefix = "Dome",
                            accent = "X",
                            style = MaterialTheme.typography.headlineLarge,
                        )
                        MonoMetaLabel(
                            text = "${visibleDocs.size} DOC${if (visibleDocs.size == 1) "" else "S"} · ${detectedFolders.size} FOLDER${if (detectedFolders.size == 1) "" else "S"}",
                        )
                    }
                    IconButton(
                        onClick = onOpenGoogleDrive,
                        modifier = Modifier.testTag("home_google_drive_button"),
                    ) {
                        Icon(
                            imageVector = if (googleAccountState.driveConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                            contentDescription = "Google Drive backup",
                            tint = if (googleAccountState.driveConnected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    GlassPillButton(
                        label = if (hasSavedFolder) "Sync" else "Folder",
                        icon = if (hasSavedFolder) Icons.Rounded.Sync else Icons.Rounded.FolderOpen,
                        tint = HomeRustAccent,
                        onClick = onRequestFolderAccess,
                        modifier = Modifier.testTag("home_scan_folder_button"),
                    )
                    if (vaultCount > 0) {
                        GlassPillButton(
                            label = "$vaultCount",
                            icon = Icons.Rounded.Shield,
                            tint = MaterialTheme.colorScheme.secondary,
                            onClick = onOpenSecurityTab,
                        )
                    }
                    if (hasPinSet) {
                        IconButton(
                            onClick = onPanicLock,
                            modifier = Modifier.testTag("library_panic_lock_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Lock DomeX",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Clean 2-action pill bar matching HTML acid lime + frosted glass aesthetic
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onImportDocs,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HomeRustAccent,
                            contentColor = OnHomeRustAccent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("import_docs_button"),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open File", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onScanImageOcr,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = glassCardColor(0.82f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("scan_ocr_button"),
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan OCR", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (importing || scanningFolders) {
                item(key = "importing_banner") {
                    Surface(
                        color = glassCardColor(0.86f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HomeRustAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = HomeRustAccent,
                            )
                            Text(
                                text = if (scanningFolders) {
                                    scanStatusText ?: "Scanning device folder…"
                                } else {
                                    "Opening document…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Only show search & filters once user has documents
            if (visibleDocs.isNotEmpty()) {
                item(key = "search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search documents") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search documents") },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = glassCardColor(0.88f),
                            unfocusedContainerColor = glassCardColor(0.76f),
                            focusedBorderColor = MaterialTheme.colorScheme.secondary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input"),
                    )
                }

                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LibraryFilter.entries.forEach { filter ->
                            LimeFilterChip(
                                label = filter.label,
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                activeContainerColor = HomeRustAccent,
                                activeContentColor = OnHomeRustAccent,
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }

                item(key = "sort_and_group") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonoMetaLabel(text = "SORT:")
                        LibrarySort.entries.forEach { sortOpt ->
                            FilterChip(
                                selected = activeSort == sortOpt,
                                onClick = { activeSort = sortOpt },
                                label = { Text(sortOpt.label, style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = if (activeSort == sortOpt) {
                                    {
                                        Icon(
                                            imageVector = when (sortOpt) {
                                                LibrarySort.RECENT -> Icons.Rounded.Schedule
                                                LibrarySort.NAME -> Icons.Rounded.SortByAlpha
                                                else -> Icons.Rounded.ViewAgenda
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                } else null,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("sort_${sortOpt.name.lowercase()}"),
                            )
                        }
                        if (detectedFolders.size > 1 && selectedFolder == null) {
                            FilterChip(
                                selected = groupByFolder,
                                onClick = { groupByFolder = !groupByFolder },
                                label = { Text("By Folder", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.FolderCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("group_by_folder_chip"),
                            )
                        }
                    }
                }

                if (detectedFolders.size > 1) {
                    item(key = "folders_strip") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MonoMetaLabel(text = "DEVICE & CLOUD FOLDERS")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FolderChipCard(
                                    name = "All Folders",
                                    count = visibleDocs.size,
                                    selected = selectedFolder == null,
                                    onClick = { selectedFolder = null },
                                )
                                detectedFolders.forEach { (folderName, count) ->
                                    FolderChipCard(
                                        name = folderName,
                                        count = count,
                                        selected = selectedFolder == folderName,
                                        onClick = {
                                            selectedFolder = if (selectedFolder == folderName) null else folderName
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (documentsState) {
                is UiState.Loading -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> item(key = "error") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = documentsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is UiState.Success -> {
                    if (visibleDocs.isEmpty()) {
                        item(key = "empty") {
                            EmptyLibraryCard(
                                onImportDocs = onImportDocs,
                                onRequestFolderAccess = onRequestFolderAccess,
                            )
                        }
                    } else if (filteredDocs.isEmpty()) {
                        item(key = "no_matches") {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "No matching documents found.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp),
                                )
                            }
                        }
                    } else {
                        val showContinueReading = activeFilter == LibraryFilter.ALL &&
                            selectedFolder == null &&
                            searchQuery.isBlank() &&
                            continueReadingDocs.isNotEmpty()

                        if (showContinueReading) {
                            item(key = "continue_header") {
                                MonoMetaLabel(
                                    text = "CONTINUE READING",
                                    color = HomeRustAccent,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            item(key = "continue_strip") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    continueReadingDocs.forEach { rec ->
                                        ContinueReadingMiniCard(
                                            doc = rec,
                                            onClick = { onOpenDocument(rec) },
                                        )
                                    }
                                }
                            }
                        }

                        if (groupByFolder && selectedFolder == null && groupedDocs.isNotEmpty()) {
                            groupedDocs.forEach { (folder, folderDocs) ->
                                item(key = "section_$folder") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = HomeRustAccent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = folder,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        MonoMetaLabel(text = "${folderDocs.size}")
                                    }
                                }
                                items(folderDocs, key = { "${folder}_${it.id}" }) { doc ->
                                    SimpleDocumentCard(
                                        doc = doc,
                                        onClick = {
                                            when {
                                                doc.fileLocked -> docToUnlock = doc
                                                doc.encrypted -> {
                                                    pdfUnlockError = null
                                                    pdfToUnlock = doc
                                                }
                                                else -> onOpenDocument(doc)
                                            }
                                        },
                                        onToggleFavorite = { onToggleFavorite(doc) },
                                        onRequestLock = { docToLock = doc },
                                        onMoveToVault = { onMoveToVault(doc) },
                                        onBackupToDrive = { onBackupDocToDrive(doc) },
                                        onDelete = { onDeleteDocument(doc) },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        } else {
                            item(key = "docs_section_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MonoMetaLabel(
                                        text = when {
                                            selectedFolder != null -> selectedFolder!!.uppercase(Locale.getDefault())
                                            activeFilter == LibraryFilter.ALL -> "ALL DOCUMENTS"
                                            else -> activeFilter.label.uppercase(Locale.getDefault())
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    MonoMetaLabel(text = "${filteredDocs.size} SHOWN")
                                }
                            }
                            items(filteredDocs, key = { it.id }) { doc ->
                                SimpleDocumentCard(
                                    doc = doc,
                                    onClick = {
                                        when {
                                            doc.fileLocked -> docToUnlock = doc
                                            doc.encrypted -> {
                                                pdfUnlockError = null
                                                pdfToUnlock = doc
                                            }
                                            else -> onOpenDocument(doc)
                                        }
                                    },
                                    onToggleFavorite = { onToggleFavorite(doc) },
                                    onRequestLock = { docToLock = doc },
                                    onMoveToVault = { onMoveToVault(doc) },
                                    onBackupToDrive = { onBackupDocToDrive(doc) },
                                    onDelete = { onDeleteDocument(doc) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    docToLock?.let { target ->
        FilePasswordDialog(
            title = "Lock \"${target.title}\"",
            subtitle = "Encrypts this file with AES-256-GCM. Remember this password — it cannot be recovered.",
            confirmLabel = "Lock File",
            onConfirm = { pwd ->
                onLockDocument(target, pwd)
                docToLock = null
            },
            onDismiss = { docToLock = null },
        )
    }

    docToUnlock?.let { target ->
        FilePasswordDialog(
            title = "Unlock \"${target.title}\"",
            subtitle = "Enter the password to open this file.",
            confirmLabel = "Unlock",
            onConfirm = { pwd ->
                onUnlockAndOpenDocument(target, pwd)
                docToUnlock = null
            },
            onDismiss = { docToUnlock = null },
        )
    }

    pdfToUnlock?.let { target ->
        UnlockEncryptedPdfDialog(
            title = target.title,
            busy = pdfUnlockBusy,
            errorMessage = pdfUnlockError,
            onUnlock = { pwd, savePermanent ->
                pdfUnlockBusy = true
                pdfUnlockError = null
                onUnlockEncryptedPdf(target, pwd, savePermanent) { err ->
                    pdfUnlockBusy = false
                    if (err == null) {
                        pdfToUnlock = null
                    } else {
                        pdfUnlockError = err
                    }
                }
            },
            onDismiss = {
                if (!pdfUnlockBusy) {
                    pdfUnlockError = null
                    pdfToUnlock = null
                }
            },
        )
    }
}

@Composable
private fun FolderChipCard(
    name: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) HomeRustAccent else glassCardColor(0.80f)
    val content = if (selected) OnHomeRustAccent else MaterialTheme.colorScheme.onSurface
    val sub = if (selected) OnHomeRustAccent.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) HomeRustAccent else MaterialTheme.colorScheme.outlineVariant

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, border),
        modifier = Modifier.testTag("folder_chip_${name.lowercase().replace(' ', '_')}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (name == "Google Drive") Icons.Rounded.CloudDone else Icons.Rounded.Folder,
                contentDescription = name,
                tint = if (selected) OnHomeRustAccent else HomeRustAccent,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = content,
                    maxLines = 1,
                )
                Text(
                    text = "$count file${if (count == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = sub,
                )
            }
        }
    }
}

@Composable
private fun ContinueReadingMiniCard(
    doc: DocumentRecord,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = glassCardColor(0.84f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, HomeRustAccent.copy(alpha = 0.25f)),
        modifier = Modifier
            .width(196.dp)
            .testTag("continue_card_${doc.format.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FormatBadge(doc.formatEnum)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${doc.readingProgressPct}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = HomeRustAccent,
                )
            }
            Text(
                text = prettyDocTitle(doc.title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LinearProgressIndicator(
                progress = { (doc.readingProgressPct / 100f).coerceIn(0f, 1f) },
                color = HomeRustAccent,
                trackColor = HomeRustAccent.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

private fun prettyDocTitle(raw: String): String {
    return raw
        .replace('_', ' ')
        .replace(Regex("\\s{2,}"), " ")
        .trim()
        .ifBlank { raw }
}

private fun formatRelativeTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val diff = System.currentTimeMillis() - timestampMs
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    return when {
        diff < 2 * minute -> "Just now"
        diff < hour -> "${diff / minute}m ago"
        diff < day -> "${diff / hour}h ago"
        diff < 2 * day -> "Yesterday"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
    }
}

@Composable
private fun SimpleDocumentCard(
    doc: DocumentRecord,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRequestLock: () -> Unit,
    onMoveToVault: () -> Unit,
    onBackupToDrive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = glassCardColor(0.80f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("doc_card_${doc.format.lowercase()}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (doc.fileLocked) MaterialTheme.colorScheme.secondary else formatBadgeColor(doc.formatEnum)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = prettyDocTitle(doc.title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FormatBadge(doc.formatEnum)
                    if (doc.isBackedUpToDrive) {
                        Icon(
                            Icons.Rounded.CloudDone,
                            contentDescription = "Backed up to Google Drive",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (doc.fileLocked || doc.encrypted) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = if (doc.fileLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (!doc.summaryShort.isNullOrBlank() || !doc.summaryMedium.isNullOrBlank()) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "AI summary ready",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = buildString {
                            append(formatFileSize(doc.sizeBytes))
                            if (doc.folderName.isNotBlank()) {
                                append(" · ")
                                append(doc.folderName)
                            }
                            val rel = formatRelativeTime(maxOf(doc.updatedAtMs, doc.createdAtMs))
                            if (rel.isNotBlank()) {
                                append(" · ")
                                append(rel)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (doc.readingProgressPct > 0L) {
                    LinearProgressIndicator(
                        progress = { (doc.readingProgressPct / 100f).coerceIn(0f, 1f) },
                        color = HomeRustAccent,
                        trackColor = HomeRustAccent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("doc_favorite_button"),
            ) {
                Icon(
                    imageVector = if (doc.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (doc.favorite) "Remove star" else "Star document",
                    tint = if (doc.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (!doc.fileLocked) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = if (doc.isBackedUpToDrive) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                )
                            },
                            text = { Text(if (doc.isBackedUpToDrive) "Backed up to Drive" else "Save to Google Drive") },
                            onClick = {
                                menuOpen = false
                                onBackupToDrive()
                            },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.EnhancedEncryption, null) },
                            text = { Text("Lock with Password") },
                            onClick = {
                                menuOpen = false
                                onRequestLock()
                            },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Shield, null) },
                            text = { Text("Move to Vault") },
                            onClick = {
                                menuOpen = false
                                onMoveToVault()
                            },
                        )
                    }
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                        text = {
                            Text(
                                text = if (doc.isExternalDeviceFile) "Remove from Library" else "Delete Securely",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilePasswordDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pwd by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("Password") },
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
        },
        confirmButton = {
            Button(onClick = { onConfirm(pwd) }, enabled = pwd.isNotEmpty()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun UnlockEncryptedPdfDialog(
    title: String,
    busy: Boolean,
    errorMessage: String?,
    onUnlock: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var pwd by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var saveUnlockedCopy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Password-Protected PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the password for \"$title\" to unlock and read it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("PDF Password") },
                    singleLine = true,
                    enabled = !busy,
                    isError = !errorMessage.isNullOrBlank(),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_pdf_password_input"),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Remove password permanently",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = saveUnlockedCopy,
                        enabled = !busy,
                        onCheckedChange = { saveUnlockedCopy = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onUnlock(pwd, saveUnlockedCopy) },
                enabled = !busy && pwd.isNotEmpty(),
                modifier = Modifier.testTag("library_pdf_unlock_confirm"),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        },
    )
}

@Composable
private fun EmptyLibraryCard(
    onImportDocs: () -> Unit,
    onRequestFolderAccess: () -> Unit,
) {
    Surface(
        color = glassCardColor(0.78f),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SplitHeadline(
                prefix = "No doc",
                accent = "uments yet",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Allow access to a folder on your device to import all your PDF, Office, EPUB, and text files automatically.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onRequestFolderAccess,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HomeRustAccent,
                    contentColor = OnHomeRustAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_scan_folder_button"),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Allow Folder Access & Auto-Import", style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = onImportDocs,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = glassCardColor(0.82f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_pick_file_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose Individual Files", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

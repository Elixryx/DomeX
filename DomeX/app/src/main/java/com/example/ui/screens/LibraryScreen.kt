package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StarOutline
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DocumentFormat
import com.example.data.model.DocumentRecord
import com.example.data.model.UiState
import com.example.ui.components.FormatBadge
import com.example.ui.components.formatBadgeColor
import com.example.ui.components.formatFileSize
import com.example.ui.components.formatReadingTime

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITES("Starred"),
    PDF("PDF"),
    DOCS("Docs"),
    LOCKED("Locked"),
}

@Composable
fun LibraryScreen(
    documentsState: UiState<List<DocumentRecord>>,
    importing: Boolean,
    hasPinSet: Boolean,
    vaultCount: Int,
    isDefaultReader: Boolean,
    onRequestDefaultReader: () -> Unit,
    onImportDocs: () -> Unit,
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
    var docToLock by remember { mutableStateOf<DocumentRecord?>(null) }
    var docToUnlock by remember { mutableStateOf<DocumentRecord?>(null) }
    var pdfToUnlock by remember { mutableStateOf<DocumentRecord?>(null) }
    var pdfUnlockBusy by remember { mutableStateOf(false) }
    var pdfUnlockError by remember { mutableStateOf<String?>(null) }

    val visibleDocs = remember(documentsState) {
        (documentsState as? UiState.Success)?.data.orEmpty().filter { !it.inVault }
    }

    val filteredDocs by remember(visibleDocs, searchQuery, activeFilter) {
        derivedStateOf {
            visibleDocs.filter { doc ->
                val matchesFilter = when (activeFilter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.FAVORITES -> doc.favorite
                    LibraryFilter.PDF -> doc.formatEnum == DocumentFormat.PDF
                    LibraryFilter.DOCS -> doc.formatEnum != DocumentFormat.PDF && doc.formatEnum != DocumentFormat.IMAGE
                    LibraryFilter.LOCKED -> doc.fileLocked || doc.encrypted
                }
                val q = searchQuery.trim()
                val matchesSearch = q.isEmpty() ||
                    doc.title.contains(q, true) ||
                    doc.fileName.contains(q, true) ||
                    doc.format.contains(q, true)
                matchesFilter && matchesSearch
            }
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
            // Simple, clean branded DomeX header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_domex_docs_logo),
                        contentDescription = "DomeX logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "DomeX",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${visibleDocs.size} file${if (visibleDocs.size == 1) "" else "s"} · No login needed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (vaultCount > 0) {
                        Surface(
                            onClick = onOpenSecurityTab,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = "Open Vault",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "$vaultCount",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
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

            // Compact Default Reader nudge banner when not yet default
            if (!isDefaultReader) {
                item(key = "default_reader_banner") {
                    Surface(
                        onClick = onRequestDefaultReader,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("default_reader_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.StarOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Make DomeX your default document reader",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Set",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Simple 2-action bar
            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onImportDocs,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_docs_button"),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open File")
                    }
                    OutlinedButton(
                        onClick = onScanImageOcr,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scan_ocr_button"),
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan OCR")
                    }
                }
            }

            if (importing) {
                item(key = "importing_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Opening document…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                        shape = RoundedCornerShape(14.dp),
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
                    ) {
                        LibraryFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                            )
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
                            EmptyLibraryCard(onImportDocs = onImportDocs)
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
                                onDelete = { onDeleteDocument(doc) },
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(16.dp))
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
private fun SimpleDocumentCard(
    doc: DocumentRecord,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRequestLock: () -> Unit,
    onMoveToVault: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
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
                    text = doc.title,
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
                        text = "${formatFileSize(doc.sizeBytes)} · ${if (doc.wordCount > 0) formatReadingTime(doc.wordCount) else "${doc.pageCount}p"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (doc.readingProgressPct > 0L) {
                    LinearProgressIndicator(
                        progress = { (doc.readingProgressPct / 100f).coerceIn(0f, 1f) },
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
                        text = { Text("Delete Securely", color = MaterialTheme.colorScheme.error) },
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
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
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
            Image(
                painter = painterResource(id = R.drawable.ic_domex_docs_logo),
                contentDescription = "DomeX logo",
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "No documents yet",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Open PDF, Word, Excel, PowerPoint, EPUB, Markdown, or image scans in one tap.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onImportDocs,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose File From Device")
            }
        }
    }
}

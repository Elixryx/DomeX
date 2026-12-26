package com.elixryx.domex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.model.Annotation
import com.elixryx.domex.data.model.AnnotationKind
import com.elixryx.domex.data.model.DocumentSection
import com.elixryx.domex.data.model.DocumentVersion
import com.elixryx.domex.data.model.EntityExtractionResult
import com.elixryx.domex.data.model.QaMessage
import com.elixryx.domex.data.model.QaRole
import com.elixryx.domex.data.model.ReaderFont
import com.elixryx.domex.data.model.ReadingTheme
import com.elixryx.domex.ui.components.LimeFilterChip
import com.elixryx.domex.ui.components.MonoMetaLabel
import com.elixryx.domex.ui.components.SplitHeadline
import com.elixryx.domex.ui.components.glassCardColor
import com.elixryx.domex.ui.components.highlightTintBackground
import com.elixryx.domex.data.model.SummaryLength
import com.elixryx.domex.data.model.UserPreferences
import com.elixryx.domex.ui.AiTaskState
import com.elixryx.domex.ui.components.RichMarkdownText
import com.elixryx.domex.ui.components.parseHexColor
import com.elixryx.domex.ui.theme.colorSchemeFor
import com.elixryx.domex.ui.theme.fontFamilyFor
import kotlin.math.roundToInt

private val TRANSLATION_LANGUAGES = listOf(
    "Spanish", "French", "German", "Japanese", "Korean", "Mandarin", "Portuguese", "Italian", "Arabic", "Hindi"
)

private val HIGHLIGHT_HEX_SWATCHES = listOf("#FDE68A", "#BBF7D0", "#BAE6FD", "#FECDD3")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InsightsSheet(
    toc: List<DocumentSection>,
    annotations: List<Annotation>,
    entities: EntityExtractionResult?,
    savedEntities: List<String>,
    entitiesBusy: Boolean,
    entitiesError: String?,
    versions: List<DocumentVersion>,
    onDismiss: () -> Unit,
    onJumpToSection: (Int) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onExtractEntities: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var noteFilter by remember { mutableIntStateOf(0) } // 0=All, 1=With Notes, 2=Bookmarks
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp)
                .navigationBarsPadding(),
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("TOC") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Notes (${annotations.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Entities") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("History") })
            }
            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (toc.isEmpty()) {
                        item {
                            Text(
                                text = "No section headings detected in this document.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(toc, key = { it.index }) { heading ->
                            Surface(
                                onClick = {
                                    onJumpToSection(heading.index)
                                    onDismiss()
                                },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = heading.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "p.${heading.pageNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val filteredNotes = remember(annotations, noteFilter) {
                        when (noteFilter) {
                            1 -> annotations.filter { !it.noteText.isNullOrBlank() }
                            2 -> annotations.filter { it.kindEnum == AnnotationKind.BOOKMARK }
                            else -> annotations
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    SplitHeadline(
                                        prefix = "High",
                                        accent = "lights",
                                        style = MaterialTheme.typography.headlineLarge,
                                    )
                                    MonoMetaLabel(
                                        text = "${annotations.size} SAVED EXCERPT${if (annotations.size == 1) "" else "S"}",
                                    )
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LimeFilterChip("All", noteFilter == 0, { noteFilter = 0 })
                                    LimeFilterChip("With Notes", noteFilter == 1, { noteFilter = 1 })
                                    LimeFilterChip("Bookmarks", noteFilter == 2, { noteFilter = 2 })
                                }
                            }
                        }
                        if (filteredNotes.isEmpty()) {
                            item {
                                Surface(
                                    color = glassCardColor(0.76f),
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (annotations.isEmpty()) {
                                            "Tap any paragraph in the reader to highlight, add a note, or drop a bookmark."
                                        } else {
                                            "No highlights match this filter."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp),
                                    )
                                }
                            }
                        } else {
                            items(filteredNotes, key = { it.id }) { ann ->
                                val isBookmark = ann.kindEnum == AnnotationKind.BOOKMARK
                                Surface(
                                    color = glassCardColor(0.80f),
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onJumpToSection(ann.sectionIndex.toInt())
                                            onDismiss()
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(parseHexColor(ann.colorHex)),
                                                )
                                                Text(
                                                    text = ann.kindEnum.label,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            MonoMetaLabel(
                                                text = "P. ${ann.pageNumber.toString().padStart(2, '0')}",
                                                color = if (isBookmark) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                            )
                                            IconButton(onClick = { onDeleteAnnotation(ann.id) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete annotation",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }

                                        if (ann.selectedText.isNotBlank()) {
                                            Surface(
                                                color = if (isBookmark) {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                } else {
                                                    highlightTintBackground()
                                                },
                                                shape = RoundedCornerShape(16.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = "“${ann.selectedText.trim()}”",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(12.dp),
                                                )
                                            }
                                        }

                                        if (!ann.noteText.isNullOrBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.EditNote,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = ann.noteText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }

                                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            MonoMetaLabel(
                                                text = if (isBookmark) "Bookmarked" else "Sec ${ann.sectionIndex + 1}",
                                            )
                                            Text(
                                                text = "Jump to Page",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        onClick = onExtractEntities,
                        enabled = !entitiesBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extract_entities_button"),
                    ) {
                        if (entitiesBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Extract Entities & Takeaways")
                        }
                    }
                    if (!entitiesError.isNullOrBlank()) {
                        Text(entitiesError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (entities != null) {
                        EntityGroup("People", entities.people)
                        EntityGroup("Organizations", entities.organizations)
                        EntityGroup("Dates & Milestones", entities.dates)
                        EntityGroup("Key Concepts", entities.concepts)
                        if (entities.keyTakeaways.isNotEmpty()) {
                            Text("Key Takeaways", style = MaterialTheme.typography.titleMedium)
                            entities.keyTakeaways.forEach { t ->
                                Text("• $t", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else if (savedEntities.isNotEmpty()) {
                        Text("Previously Extracted", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            savedEntities.forEach { e ->
                                AssistChip(onClick = {}, label = { Text(e) })
                            }
                        }
                    }
                }
                3 -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (versions.isEmpty()) {
                        item {
                            Text(
                                text = "Generated summaries, translations, OCR runs, and exports are logged here as version snapshots.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(versions, key = { it.id }) { ver ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f)) {
                                        Text("${ver.label} · ${ver.kindEnum.label}", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = ver.previewText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntityGroup(label: String, items: List<String>) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { item ->
                AssistChip(onClick = {}, label = { Text(item) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummarySheet(
    summaryState: AiTaskState,
    cachedShort: String?,
    cachedMedium: String?,
    cachedDetailed: String?,
    onGenerate: (SummaryLength) -> Unit,
    onExportText: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedLength by remember { mutableStateOf(SummaryLength.MEDIUM) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("AI Summary", style = MaterialTheme.typography.headlineLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryLength.entries.forEach { len ->
                    FilterChip(
                        selected = selectedLength == len,
                        onClick = { selectedLength = len },
                        label = { Text(len.label) },
                    )
                }
            }
            Button(
                onClick = { onGenerate(selectedLength) },
                enabled = summaryState !is AiTaskState.Running,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_summary_button"),
            ) {
                Text("Generate ${selectedLength.label} Summary")
            }

            val cached = when (selectedLength) {
                SummaryLength.SHORT -> cachedShort
                SummaryLength.MEDIUM -> cachedMedium
                SummaryLength.DETAILED -> cachedDetailed
            }

            when (summaryState) {
                is AiTaskState.Running -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Summarizing (${summaryState.label})…")
                    }
                    if (summaryState.partialText.isNotBlank()) RichMarkdownText(summaryState.partialText)
                }
                is AiTaskState.Done -> {
                    RichMarkdownText(summaryState.text)
                    TextButton(onClick = { onExportText(summaryState.text) }) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Summary")
                    }
                }
                is AiTaskState.Error -> Text(summaryState.message, color = MaterialTheme.colorScheme.error)
                AiTaskState.Idle -> if (!cached.isNullOrBlank()) {
                    RichMarkdownText(cached)
                    TextButton(onClick = { onExportText(cached) }) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Saved Summary")
                    }
                } else {
                    Text(
                        text = "Choose a depth above and tap Generate for a streaming Gemini summary.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSheet(
    translationState: AiTaskState,
    initialLanguage: String,
    onTranslate: (String) -> Unit,
    onExportText: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedLang by remember { mutableStateOf(initialLanguage) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Translate Document", style = MaterialTheme.typography.headlineLarge)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TRANSLATION_LANGUAGES.forEach { lang ->
                    FilterChip(
                        selected = selectedLang == lang,
                        onClick = { selectedLang = lang },
                        label = { Text(lang) },
                    )
                }
            }
            Button(
                onClick = { onTranslate(selectedLang) },
                enabled = translationState !is AiTaskState.Running,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("run_translate_button"),
            ) {
                Text("Translate to $selectedLang")
            }
            when (translationState) {
                is AiTaskState.Running -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Translating to ${translationState.label}…")
                    }
                    if (translationState.partialText.isNotBlank()) RichMarkdownText(translationState.partialText)
                }
                is AiTaskState.Done -> {
                    RichMarkdownText(translationState.text)
                    TextButton(onClick = { onExportText(translationState.text) }) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Translation")
                    }
                }
                is AiTaskState.Error -> Text(translationState.message, color = MaterialTheme.colorScheme.error)
                AiTaskState.Idle -> Text(
                    text = "Select a target language and tap Translate.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QaSheet(
    messages: List<QaMessage>,
    busy: Boolean,
    error: String?,
    onAsk: (String) -> Unit,
    onJumpToSection: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var question by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 600.dp)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
        ) {
            Text("Ask With Citations", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(bottom = 8.dp))
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            text = "Ask any question about this document. DomeX cites exact sections you can tap to jump directly to the source.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("What are the key takeaways?", "Summarize the risks", "List main dates or numbers").forEach { prompt ->
                                AssistChip(onClick = { onAsk(prompt) }, label = { Text(prompt) })
                            }
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val isUser = msg.roleEnum == QaRole.USER
                        Surface(
                            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (isUser) "You" else "DomeX AI",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                                if (msg.citations.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        msg.citations.forEach { cite ->
                                            val secNum = Regex("\\d+").find(cite)?.value?.toIntOrNull()
                                            AssistChip(
                                                onClick = {
                                                    if (secNum != null) {
                                                        onJumpToSection((secNum - 1).coerceAtLeast(0))
                                                        onDismiss()
                                                    }
                                                },
                                                label = { Text(cite) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (busy) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Finding cited answer…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (!error.isNullOrBlank()) {
                    item { Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    placeholder = { Text("Ask a question…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("qa_input"),
                )
                IconButton(
                    onClick = {
                        val trimmed = question.trim()
                        if (trimmed.isNotEmpty()) {
                            onAsk(trimmed)
                            question = ""
                        }
                    },
                    enabled = !busy && question.isNotBlank(),
                    modifier = Modifier.testTag("qa_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send question", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderAppearanceSheet(
    prefs: UserPreferences,
    onThemeChange: (ReadingTheme) -> Unit,
    onFontChange: (ReaderFont) -> Unit,
    onFontSizeChange: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Reading Appearance", style = MaterialTheme.typography.headlineLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ReadingTheme.entries.forEach { theme ->
                    val palette = colorSchemeFor(theme)
                    val selected = prefs.themeEnum == theme
                    Surface(
                        onClick = { onThemeChange(theme) },
                        color = palette.background,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            if (selected) 2.5.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(theme.label, style = MaterialTheme.typography.labelMedium, color = palette.onBackground)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ReaderFont.entries.forEach { font ->
                    val selected = prefs.fontEnum == font
                    Surface(
                        onClick = { onFontChange(font) },
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(font.label, fontFamily = fontFamilyFor(font), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Text("Text Size: ${prefs.fontSizeSp} sp", style = MaterialTheme.typography.titleMedium)
            Slider(
                value = prefs.fontSizeSp.toFloat(),
                onValueChange = { onFontSizeChange(it.roundToInt().toLong()) },
                valueRange = 12f..28f,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun AnnotationDialog(
    section: DocumentSection,
    onSave: (AnnotationKind, String, String?, String) -> Unit,
    onSpeakFromHere: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedKind by remember { mutableStateOf(AnnotationKind.HIGHLIGHT) }
    var selectedColor by remember { mutableStateOf(HIGHLIGHT_HEX_SWATCHES.first()) }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Section ${section.index + 1}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = section.text.take(180) + if (section.text.length > 180) "…" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnnotationKind.entries.forEach { kind ->
                        FilterChip(
                            selected = selectedKind == kind,
                            onClick = { selectedKind = kind },
                            label = { Text(kind.label) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    HIGHLIGHT_HEX_SWATCHES.forEach { hex ->
                        val active = selectedColor == hex
                        Surface(
                            onClick = { selectedColor = hex },
                            color = parseHexColor(hex),
                            shape = CircleShape,
                            border = BorderStroke(if (active) 2.5.dp else 1.dp, if (active) MaterialTheme.colorScheme.onSurface else Color.Gray),
                            modifier = Modifier.size(36.dp),
                        ) {}
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        onSpeakFromHere()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Listen")
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Optional note") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectedKind, section.text.take(600), noteText.trim().ifBlank { null }, selectedColor)
                    onDismiss()
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

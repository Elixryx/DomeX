package com.elixryx.domex.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DocumentFormat(val label: String, val extensions: List<String>) {
    PDF("PDF", listOf("pdf")),
    DOCX("DOCX", listOf("docx")),
    DOC("DOC", listOf("doc")),
    TXT("TXT", listOf("txt", "log")),
    RTF("RTF", listOf("rtf")),
    ODT("ODT", listOf("odt")),
    XLSX("XLSX", listOf("xlsx")),
    CSV("CSV", listOf("csv", "tsv")),
    PPTX("PPTX", listOf("pptx")),
    EPUB("EPUB", listOf("epub")),
    HTML("HTML", listOf("html", "htm")),
    MD("MD", listOf("md", "markdown")),
    JSON("JSON", listOf("json")),
    XML("XML", listOf("xml", "svg")),
    IMAGE("IMAGE", listOf("png", "jpg", "jpeg", "webp", "tif", "tiff", "bmp")),
    UNKNOWN("FILE", emptyList());

    companion object {
        fun fromRaw(raw: String): DocumentFormat =
            entries.firstOrNull { it.name == raw } ?: UNKNOWN

        fun detect(fileName: String, mimeType: String?): DocumentFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext.isNotEmpty()) {
                entries.firstOrNull { ext in it.extensions }?.let { return it }
            }
            val mime = mimeType.orEmpty().lowercase()
            return when {
                "pdf" in mime -> PDF
                "wordprocessingml" in mime -> DOCX
                "msword" in mime -> DOC
                "spreadsheetml" in mime -> XLSX
                "presentationml" in mime -> PPTX
                "opendocument.text" in mime -> ODT
                "epub" in mime -> EPUB
                "html" in mime -> HTML
                "markdown" in mime -> MD
                "csv" in mime -> CSV
                "json" in mime -> JSON
                "xml" in mime -> XML
                "rtf" in mime -> RTF
                mime.startsWith("image/") -> IMAGE
                mime.startsWith("text/") -> TXT
                else -> UNKNOWN
            }
        }
    }
}

enum class ReadingTheme(val label: String) {
    EDITORIAL("Editorial"),
    SEPIA("Sepia"),
    MIDNIGHT("Midnight"),
    HIGH_CONTRAST("Contrast");

    companion object {
        fun fromRaw(raw: String): ReadingTheme =
            entries.firstOrNull { it.name == raw } ?: EDITORIAL
    }
}

enum class ReaderFont(val label: String, val subtitle: String) {
    SANS("Jakarta", "Clean sans-serif"),
    SERIF("Lora", "Classic editorial serif"),
    DYSLEXIA("Lexend", "Dyslexia-friendly spacing"),
    MONO("Mono", "Technical & code view");

    companion object {
        fun fromRaw(raw: String): ReaderFont =
            entries.firstOrNull { it.name == raw } ?: SANS
    }
}

enum class AnnotationKind(val label: String) {
    HIGHLIGHT("Highlight"),
    NOTE("Note"),
    BOOKMARK("Bookmark");

    companion object {
        fun fromRaw(raw: String): AnnotationKind =
            entries.firstOrNull { it.name == raw } ?: HIGHLIGHT
    }
}

enum class SummaryLength(val label: String, val instruction: String) {
    SHORT("Short", "Write a crisp 3-sentence executive summary capturing the core thesis."),
    MEDIUM("Medium", "Write a balanced 1-2 paragraph summary with 3-5 bulleted key points."),
    DETAILED("Detailed", "Write a thorough structured summary covering background, main arguments, data points, conclusions, and action items."),
}

enum class QaRole {
    USER,
    ASSISTANT;

    companion object {
        fun fromRaw(raw: String): QaRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class SnapshotKind(val label: String) {
    SUMMARY("Summary"),
    TRANSLATION("Translation"),
    ANNOTATION_EXPORT("Export"),
    OCR("OCR"),
    TOOLKIT("Toolkit");

    companion object {
        fun fromRaw(raw: String): SnapshotKind =
            entries.firstOrNull { it.name == raw } ?: SUMMARY
    }
}

enum class AutoLockTimeout(val label: String, val millis: Long) {
    IMMEDIATE("Immediate", 0L),
    ONE_MIN("1 min", 60_000L),
    FIVE_MIN("5 min", 300_000L),
    FIFTEEN_MIN("15 min", 900_000L),
    NEVER("Never", Long.MAX_VALUE);

    companion object {
        fun fromRaw(raw: String): AutoLockTimeout =
            entries.firstOrNull { it.name == raw } ?: ONE_MIN
    }
}

@Entity(tableName = "user_preferences")
data class UserPreferences(
    @PrimaryKey val id: Int = 1,
    val readingTheme: String = ReadingTheme.EDITORIAL.name,
    val readerFont: String = ReaderFont.SANS.name,
    val fontSizeSp: Long = 16L,
    val lineSpacingPct: Long = 155L,
    val ttsSpeedPct: Long = 100L,
    val ttsLanguage: String = "en-US",
    val cloudAiConsent: Boolean = true,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockTimeout: String = AutoLockTimeout.ONE_MIN.name,
    val screenshotBlockingEnabled: Boolean = true,
) {
    val themeEnum: ReadingTheme get() = ReadingTheme.fromRaw(readingTheme)
    val fontEnum: ReaderFont get() = ReaderFont.fromRaw(readerFont)
    val timeoutEnum: AutoLockTimeout get() = AutoLockTimeout.fromRaw(autoLockTimeout)
}

@Entity(tableName = "documents")
data class DocumentRecord(
    @PrimaryKey val id: String = "",
    val title: String = "",
    val fileName: String = "",
    val format: String = DocumentFormat.TXT.name,
    val mimeType: String = "text/plain",
    val sizeBytes: Long = 0L,
    val pageCount: Long = 1L,
    val sectionCount: Long = 0L,
    val wordCount: Long = 0L,
    val localFileName: String = "",
    val readingProgressPct: Long = 0L,
    val lastSectionIndex: Long = 0L,
    val lastPageIndex: Long = 0L,
    val favorite: Boolean = false,
    val encrypted: Boolean = false,
    val fileLocked: Boolean = false,
    val inVault: Boolean = false,
    val folderName: String = "General",
    val summaryShort: String? = null,
    val summaryMedium: String? = null,
    val summaryDetailed: String? = null,
    val extractedEntitiesCsv: String = "",
    val excerpt: String? = null,
    val author: String? = null,
    val driveFileId: String? = null,
    val storageSource: String = "LOCAL",
    val folderPath: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val formatEnum: DocumentFormat get() = DocumentFormat.fromRaw(format)
    val isExternalDeviceFile: Boolean get() = localFileName.startsWith("/")
    val isBackedUpToDrive: Boolean get() = !driveFileId.isNullOrBlank()
    val extractedEntities: List<String>
        get() = extractedEntitiesCsv.split("||").filter { it.isNotBlank() }
}

@Entity(tableName = "annotations")
data class Annotation(
    @PrimaryKey val id: String = "",
    val docId: String = "",
    val kind: String = AnnotationKind.HIGHLIGHT.name,
    val selectedText: String = "",
    val noteText: String? = null,
    val colorHex: String = "#FDE68A",
    val sectionIndex: Long = 0L,
    val pageNumber: Long = 1L,
    val authorName: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val kindEnum: AnnotationKind get() = AnnotationKind.fromRaw(kind)
}

@Entity(tableName = "qa_messages")
data class QaMessage(
    @PrimaryKey val id: String = "",
    val docId: String = "",
    val role: String = QaRole.USER.name,
    val content: String = "",
    val citationsCsv: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val roleEnum: QaRole get() = QaRole.fromRaw(role)
    val citations: List<String>
        get() = citationsCsv.split("||").filter { it.isNotBlank() }
}

@Entity(tableName = "document_versions")
data class DocumentVersion(
    @PrimaryKey val id: String = "",
    val docId: String = "",
    val label: String = "",
    val snapshotKind: String = SnapshotKind.SUMMARY.name,
    val previewText: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    val kindEnum: SnapshotKind get() = SnapshotKind.fromRaw(snapshotKind)
}

// Local parsed representation (lazy/cached on device)
enum class BlockKind {
    HEADING_1,
    HEADING_2,
    HEADING_3,
    PARAGRAPH,
    BULLET,
    QUOTE,
    CODE,
    TABLE,
    LINK,
}

data class DocumentSection(
    val index: Int,
    val kind: BlockKind,
    val text: String,
    val pageNumber: Int = 1,
    val tableRows: List<List<String>> = emptyList(),
    val linkUrl: String? = null,
)

data class ParsedDocument(
    val title: String,
    val format: DocumentFormat,
    val mimeType: String,
    val author: String? = null,
    val pageCount: Int = 1,
    val wordCount: Int = 0,
    val sections: List<DocumentSection>,
    val encrypted: Boolean = false,
    val needsOcr: Boolean = false,
) {
    val fullPlainText: String
        get() = buildString {
            sections.forEach { sec ->
                if (sec.kind == BlockKind.TABLE && sec.tableRows.isNotEmpty()) {
                    sec.tableRows.forEach { row -> appendLine(row.joinToString(" | ")) }
                } else {
                    appendLine(sec.text)
                }
                appendLine()
            }
        }.trim()

    val tableOfContents: List<DocumentSection>
        get() = sections.filter {
            it.kind == BlockKind.HEADING_1 || it.kind == BlockKind.HEADING_2 || it.kind == BlockKind.HEADING_3
        }
}

data class EntityExtractionResult(
    val people: List<String> = emptyList(),
    val organizations: List<String> = emptyList(),
    val dates: List<String> = emptyList(),
    val concepts: List<String> = emptyList(),
    val keyTakeaways: List<String> = emptyList(),
)

data class CitationAnswer(
    val answer: String,
    val citations: List<String>,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

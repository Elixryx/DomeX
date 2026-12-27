package com.elixryx.domex.data.parser

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.elixryx.domex.data.model.BlockKind
import com.elixryx.domex.data.model.DocumentFormat
import com.elixryx.domex.data.model.DocumentSection
import com.elixryx.domex.data.model.ParsedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringReader
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

object UniversalDocumentParser {

    suspend fun parseFile(
        file: File,
        displayTitle: String,
        originalFileName: String,
        mimeType: String,
        cachedOcrText: String? = null,
    ): ParsedDocument = withContext(Dispatchers.IO) {
        val format = DocumentFormat.detect(originalFileName, mimeType)
        val cleanTitle = displayTitle.ifBlank {
            originalFileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
        }.trim().ifBlank { "Untitled Document" }

        when (format) {
            DocumentFormat.PDF -> parsePdf(file, cleanTitle, mimeType, cachedOcrText)
            DocumentFormat.DOCX -> parseDocx(file, cleanTitle, mimeType)
            DocumentFormat.XLSX -> parseXlsx(file, cleanTitle, mimeType)
            DocumentFormat.PPTX -> parsePptx(file, cleanTitle, mimeType)
            DocumentFormat.ODT -> parseOdt(file, cleanTitle, mimeType)
            DocumentFormat.EPUB -> parseEpub(file, cleanTitle, mimeType)
            DocumentFormat.HTML -> parseHtml(readTextSmart(file), cleanTitle, format, mimeType)
            DocumentFormat.MD -> parseMarkdown(readTextSmart(file), cleanTitle, mimeType)
            DocumentFormat.CSV -> parseCsv(readTextSmart(file), cleanTitle, originalFileName, mimeType)
            DocumentFormat.JSON -> parseJson(readTextSmart(file), cleanTitle, mimeType)
            DocumentFormat.XML -> parseXmlPretty(readTextSmart(file), cleanTitle, mimeType)
            DocumentFormat.RTF -> parseRtf(readTextSmart(file), cleanTitle, mimeType)
            DocumentFormat.IMAGE -> parseImagePlaceholder(cleanTitle, mimeType, cachedOcrText)
            DocumentFormat.DOC, DocumentFormat.TXT, DocumentFormat.UNKNOWN ->
                parsePlainText(readTextSmart(file), cleanTitle, format, mimeType)
        }
    }

    private fun parsePdf(
        file: File,
        title: String,
        mimeType: String,
        cachedOcrText: String?,
    ): ParsedDocument {
        var pageCount = 1
        var encrypted = false
        var extractedByPdfBox = ""

        // Step 1: Detect password protection & extract real vector text with PDFBox-Android
        try {
            com.tom_roush.pdfbox.pdmodel.PDDocument.load(file).use { pdDoc ->
                if (pdDoc.isEncrypted) {
                    encrypted = true
                } else {
                    pageCount = pdDoc.numberOfPages.coerceAtLeast(1)
                    if (cachedOcrText.isNullOrBlank()) {
                        val stripper = com.tom_roush.pdfbox.text.PDFTextStripper().apply {
                            sortByPosition = true
                            startPage = 1
                            endPage = pageCount.coerceAtMost(150)
                        }
                        extractedByPdfBox = stripper.getText(pdDoc).orEmpty().trim()
                    }
                }
            }
        } catch (_: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
            encrypted = true
        } catch (_: Exception) {
            // Fallback to Android PdfRenderer for page count & encryption detection
            try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = renderer.pageCount.coerceAtLeast(1)
                    }
                }
            } catch (_: SecurityException) {
                encrypted = true
            } catch (_: Exception) {
                pageCount = 1
            }
        }

        if (encrypted) {
            return ParsedDocument(
                title = title,
                format = DocumentFormat.PDF,
                mimeType = mimeType,
                pageCount = 0,
                wordCount = 0,
                sections = listOf(
                    DocumentSection(
                        index = 0,
                        kind = BlockKind.QUOTE,
                        text = "This PDF is password-protected. Enter the password to unlock and read it.",
                        pageNumber = 1,
                    )
                ),
                encrypted = true,
            )
        }

        if (!cachedOcrText.isNullOrBlank()) {
            val mdParsed = parseMarkdown(cachedOcrText, title, mimeType)
            return mdParsed.copy(
                format = DocumentFormat.PDF,
                pageCount = pageCount,
                needsOcr = false,
            )
        }

        if (extractedByPdfBox.isNotBlank() && extractedByPdfBox.split(Regex("\\s+")).size >= 6) {
            val sections = buildTextSections(extractedByPdfBox, pageCount)
            return ParsedDocument(
                title = title,
                format = DocumentFormat.PDF,
                mimeType = mimeType,
                pageCount = pageCount,
                wordCount = countWords(sections),
                sections = sections,
                needsOcr = false,
            )
        }

        // Best-effort lightweight fallback if PDFBox yielded empty text
        val fallbackExtracted = extractBasicPdfText(file)
        if (fallbackExtracted.isNotBlank() && fallbackExtracted.split(Regex("\\s+")).size >= 12) {
            val sections = buildTextSections(fallbackExtracted, pageCount)
            return ParsedDocument(
                title = title,
                format = DocumentFormat.PDF,
                mimeType = mimeType,
                pageCount = pageCount,
                wordCount = countWords(sections),
                sections = sections,
                needsOcr = false,
            )
        }

        return ParsedDocument(
            title = title,
            format = DocumentFormat.PDF,
            mimeType = mimeType,
            pageCount = pageCount,
            wordCount = 0,
            sections = listOf(
                DocumentSection(
                    index = 0,
                    kind = BlockKind.PARAGRAPH,
                    text = "PDF loaded ($pageCount page${if (pageCount == 1) "" else "s"}). Switch to Page View to inspect rendered pages, or tap \"Run OCR\" to extract searchable text from scanned pages.",
                    pageNumber = 1,
                )
            ),
            needsOcr = true,
        )
    }

    private fun extractBasicPdfText(file: File): String {
        return try {
            val bytes = file.readBytes()
            val maxScan = bytes.size.coerceAtMost(2_000_000)
            val content = String(bytes, 0, maxScan, Charsets.ISO_8859_1)
            val matches = Regex("\\(([^()\\\\]{3,200})\\)\\s*Tj").findAll(content)
            val builder = StringBuilder()
            var count = 0
            for (m in matches) {
                val snippet = m.groupValues[1].trim()
                if (snippet.any { it.isLetter() } && !snippet.contains('\u0000')) {
                    builder.append(snippet).append(' ')
                    count++
                    if (count > 500) break
                }
            }
            builder.toString().replace(Regex("\\s+"), " ").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseImagePlaceholder(
        title: String,
        mimeType: String,
        cachedOcrText: String?,
    ): ParsedDocument {
        if (!cachedOcrText.isNullOrBlank()) {
            return parseMarkdown(cachedOcrText, title, mimeType).copy(
                format = DocumentFormat.IMAGE,
                pageCount = 1,
                needsOcr = false,
            )
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.IMAGE,
            mimeType = mimeType,
            pageCount = 1,
            wordCount = 0,
            sections = listOf(
                DocumentSection(
                    index = 0,
                    kind = BlockKind.PARAGRAPH,
                    text = "Image imported and ready for OCR. Tap \"Run OCR\" below to transcribe text, headings, and tables using Gemini multimodal vision.",
                    pageNumber = 1,
                )
            ),
            needsOcr = true,
        )
    }

    private fun parseDocx(file: File, title: String, mimeType: String): ParsedDocument {
        val entries = readZipEntries(file) { it == "word/document.xml" || it == "docProps/core.xml" }
        val docXml = entries["word/document.xml"] ?: return parsePlainText(
            "Unable to locate word/document.xml inside this DOCX archive.",
            title,
            DocumentFormat.DOCX,
            mimeType,
        )
        val author = entries["docProps/core.xml"]?.let { extractSimpleXmlTag(it, "creator") }
        val sections = mutableListOf<DocumentSection>()
        try {
            val parser = newXmlParser(docXml)
            var event = parser.eventType
            var currentText = StringBuilder()
            var currentKind = BlockKind.PARAGRAPH
            var inTable = false
            val tableRows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            var currentCell = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "tbl" -> {
                            inTable = true
                            tableRows.clear()
                        }
                        "tr" -> if (inTable) currentRow = mutableListOf()
                        "tc" -> if (inTable) currentCell = StringBuilder()
                        "p" -> if (!inTable) {
                            currentText = StringBuilder()
                            currentKind = BlockKind.PARAGRAPH
                        }
                        "pStyle" -> if (!inTable) {
                            val style = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val").orEmpty()
                            currentKind = when {
                                style.contains("Heading1", true) || style.equals("Title", true) -> BlockKind.HEADING_1
                                style.contains("Heading2", true) || style.contains("Subtitle", true) -> BlockKind.HEADING_2
                                style.contains("Heading", true) -> BlockKind.HEADING_3
                                style.contains("List", true) -> BlockKind.BULLET
                                style.contains("Quote", true) -> BlockKind.QUOTE
                                else -> currentKind
                            }
                        }
                        "t" -> {
                            val txt = parser.nextText()
                            if (inTable) currentCell.append(txt) else currentText.append(txt)
                        }
                    }
                    XmlPullParser.END_TAG -> when (tag) {
                        "p" -> if (!inTable) {
                            val clean = currentText.toString().trim()
                            if (clean.isNotEmpty()) {
                                sections.add(DocumentSection(sections.size, currentKind, clean, pageNumber = (sections.size / 14) + 1))
                            }
                        } else {
                            currentCell.append(' ')
                        }
                        "tc" -> if (inTable) currentRow.add(currentCell.toString().trim())
                        "tr" -> if (inTable && currentRow.isNotEmpty()) tableRows.add(currentRow.toList())
                        "tbl" -> {
                            inTable = false
                            if (tableRows.isNotEmpty()) {
                                sections.add(
                                    DocumentSection(
                                        index = sections.size,
                                        kind = BlockKind.TABLE,
                                        text = "Table (${tableRows.size} rows)",
                                        pageNumber = (sections.size / 14) + 1,
                                        tableRows = tableRows.toList(),
                                    )
                                )
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            sections.add(DocumentSection(0, BlockKind.PARAGRAPH, stripTags(String(docXml, Charsets.UTF_8))))
        }

        val finalSections = sections.ifEmpty {
            listOf(DocumentSection(0, BlockKind.PARAGRAPH, "No readable text found in document."))
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.DOCX,
            mimeType = mimeType,
            author = author,
            pageCount = (finalSections.size / 14).coerceAtLeast(1),
            wordCount = countWords(finalSections),
            sections = finalSections,
        )
    }

    private fun parseXlsx(file: File, title: String, mimeType: String): ParsedDocument {
        val entries = readZipEntries(file) {
            it == "xl/sharedStrings.xml" || (it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml"))
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetEntries = entries.filterKeys { it.startsWith("xl/worksheets/") }.toSortedMap()
        val sections = mutableListOf<DocumentSection>()

        sheetEntries.entries.forEachIndexed { idx, (_, bytes) ->
            val rows = parseWorksheetRows(bytes, sharedStrings)
            sections.add(DocumentSection(sections.size, BlockKind.HEADING_2, "Sheet ${idx + 1}", pageNumber = idx + 1))
            if (rows.isNotEmpty()) {
                sections.add(
                    DocumentSection(
                        index = sections.size,
                        kind = BlockKind.TABLE,
                        text = "${rows.size} rows",
                        pageNumber = idx + 1,
                        tableRows = rows.take(120),
                    )
                )
            } else {
                sections.add(DocumentSection(sections.size, BlockKind.PARAGRAPH, "Empty worksheet.", pageNumber = idx + 1))
            }
        }

        return ParsedDocument(
            title = title,
            format = DocumentFormat.XLSX,
            mimeType = mimeType,
            pageCount = sheetEntries.size.coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections.ifEmpty { listOf(DocumentSection(0, BlockKind.PARAGRAPH, "No worksheets found.")) },
        )
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = newXmlParser(xmlBytes)
        var event = parser.eventType
        val current = StringBuilder()
        var inSi = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name?.substringAfter(':')) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) current.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> if (parser.name?.substringAfter(':') == "si") {
                    list.add(current.toString())
                    inSi = false
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetRows(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = newXmlParser(xmlBytes)
        var event = parser.eventType
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var cellValue = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.substringAfter(':')
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        cellValue.clear()
                    }
                    "v", "t" -> cellValue.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> when (tag) {
                    "c" -> {
                        val raw = cellValue.toString().trim()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        } else {
                            raw
                        }
                        currentRow.add(resolved)
                    }
                    "row" -> if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parsePptx(file: File, title: String, mimeType: String): ParsedDocument {
        val slides = readZipEntries(file) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .entries
            .sortedBy { entry ->
                Regex("slide(\\d+)\\.xml").find(entry.key)?.groupValues?.get(1)?.toIntOrNull() ?: 999
            }

        val sections = mutableListOf<DocumentSection>()
        slides.forEachIndexed { idx, (_, bytes) ->
            val slideNum = idx + 1
            sections.add(DocumentSection(sections.size, BlockKind.HEADING_2, "Slide $slideNum", pageNumber = slideNum))
            val parser = newXmlParser(bytes)
            var event = parser.eventType
            val currentPara = StringBuilder()
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (tag == "p") currentPara.clear()
                        if (tag == "t") currentPara.append(parser.nextText())
                    }
                    XmlPullParser.END_TAG -> if (tag == "p") {
                        val clean = currentPara.toString().trim()
                        if (clean.isNotEmpty()) {
                            val kind = if (clean.length <= 72 && sections.lastOrNull()?.kind == BlockKind.HEADING_2) {
                                BlockKind.HEADING_3
                            } else {
                                BlockKind.BULLET
                            }
                            sections.add(DocumentSection(sections.size, kind, clean, pageNumber = slideNum))
                        }
                    }
                }
                event = parser.next()
            }
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.PPTX,
            mimeType = mimeType,
            pageCount = slides.size.coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections.ifEmpty { listOf(DocumentSection(0, BlockKind.PARAGRAPH, "No slide content found.")) },
        )
    }

    private fun parseOdt(file: File, title: String, mimeType: String): ParsedDocument {
        val entries = readZipEntries(file) { it == "content.xml" }
        val xmlBytes = entries["content.xml"] ?: return parsePlainText(
            "Unable to locate content.xml inside this ODT archive.",
            title,
            DocumentFormat.ODT,
            mimeType,
        )
        val sections = mutableListOf<DocumentSection>()
        try {
            val parser = newXmlParser(xmlBytes)
            var event = parser.eventType
            val buffer = StringBuilder()
            var activeKind: BlockKind? = null
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "h" -> { activeKind = BlockKind.HEADING_2; buffer.clear() }
                        "p" -> { activeKind = BlockKind.PARAGRAPH; buffer.clear() }
                    }
                    XmlPullParser.TEXT -> if (activeKind != null) buffer.append(parser.text)
                    XmlPullParser.END_TAG -> if (tag == "h" || tag == "p") {
                        val clean = buffer.toString().trim()
                        if (clean.isNotEmpty()) {
                            sections.add(
                                DocumentSection(
                                    sections.size,
                                    activeKind ?: BlockKind.PARAGRAPH,
                                    clean,
                                    pageNumber = (sections.size / 14) + 1,
                                )
                            )
                        }
                        activeKind = null
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            sections.add(DocumentSection(0, BlockKind.PARAGRAPH, stripTags(String(xmlBytes, Charsets.UTF_8))))
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.ODT,
            mimeType = mimeType,
            pageCount = (sections.size / 14).coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections.ifEmpty { listOf(DocumentSection(0, BlockKind.PARAGRAPH, "Empty ODT document.")) },
        )
    }

    private fun parseEpub(file: File, title: String, mimeType: String): ParsedDocument {
        val entries = readZipEntries(file) {
            it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true)
        }.toSortedMap()
        val sections = mutableListOf<DocumentSection>()
        entries.entries.forEachIndexed { idx, (_, bytes) ->
            val chapterHtml = String(bytes, Charsets.UTF_8)
            val chapterParsed = parseHtml(chapterHtml, title, DocumentFormat.EPUB, mimeType)
            chapterParsed.sections.forEach { sec ->
                sections.add(sec.copy(index = sections.size, pageNumber = idx + 1))
            }
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.EPUB,
            mimeType = mimeType,
            pageCount = entries.size.coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections.ifEmpty { listOf(DocumentSection(0, BlockKind.PARAGRAPH, "No EPUB chapters found.")) },
        )
    }

    private fun parseHtml(
        html: String,
        title: String,
        format: DocumentFormat,
        mimeType: String,
    ): ParsedDocument {
        val cleaned = html
            .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), "")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|tr|h[1-6]|blockquote)>"), "\n")
            .replace(Regex("(?i)<h1[^>]*>"), "\n# ")
            .replace(Regex("(?i)<h2[^>]*>"), "\n## ")
            .replace(Regex("(?i)<h3[^>]*>"), "\n### ")
            .replace(Regex("(?i)<li[^>]*>"), "\n- ")
            .replace(Regex("(?i)<blockquote[^>]*>"), "\n> ")
            .replace(Regex("<[^>]+>"), "")
        val decoded = decodeHtmlEntities(cleaned)
        return parseMarkdown(decoded, title, mimeType).copy(format = format)
    }

    private fun parseMarkdown(raw: String, title: String, mimeType: String): ParsedDocument {
        val lines = raw.replace("\r\n", "\n").lines()
        val sections = mutableListOf<DocumentSection>()
        val paraBuffer = mutableListOf<String>()
        val codeBuffer = mutableListOf<String>()
        val tableBuffer = mutableListOf<List<String>>()
        var inCode = false

        fun flushPara() {
            if (paraBuffer.isNotEmpty()) {
                val text = paraBuffer.joinToString(" ").trim()
                if (text.isNotEmpty()) {
                    sections.add(DocumentSection(sections.size, BlockKind.PARAGRAPH, text, pageNumber = (sections.size / 14) + 1))
                }
                paraBuffer.clear()
            }
        }

        fun flushTable() {
            if (tableBuffer.isNotEmpty()) {
                sections.add(
                    DocumentSection(
                        index = sections.size,
                        kind = BlockKind.TABLE,
                        text = "Table (${tableBuffer.size} rows)",
                        pageNumber = (sections.size / 14) + 1,
                        tableRows = tableBuffer.toList(),
                    )
                )
                tableBuffer.clear()
            }
        }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                flushPara()
                flushTable()
                if (inCode) {
                    sections.add(
                        DocumentSection(
                            sections.size,
                            BlockKind.CODE,
                            codeBuffer.joinToString("\n"),
                            pageNumber = (sections.size / 14) + 1,
                        )
                    )
                    codeBuffer.clear()
                }
                inCode = !inCode
                continue
            }
            if (inCode) {
                codeBuffer.add(line)
                continue
            }
            if (trimmed.isEmpty()) {
                flushPara()
                flushTable()
                continue
            }
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                flushPara()
                val cells = trimmed.trim('|').split('|').map { it.trim() }
                val isDivider = cells.all { it.matches(Regex(":?-{2,}:?")) }
                if (!isDivider) tableBuffer.add(cells)
                continue
            } else {
                flushTable()
            }

            when {
                trimmed.startsWith("### ") -> {
                    flushPara()
                    sections.add(DocumentSection(sections.size, BlockKind.HEADING_3, trimmed.removePrefix("### ").trim(), pageNumber = (sections.size / 14) + 1))
                }
                trimmed.startsWith("## ") -> {
                    flushPara()
                    sections.add(DocumentSection(sections.size, BlockKind.HEADING_2, trimmed.removePrefix("## ").trim(), pageNumber = (sections.size / 14) + 1))
                }
                trimmed.startsWith("# ") -> {
                    flushPara()
                    sections.add(DocumentSection(sections.size, BlockKind.HEADING_1, trimmed.removePrefix("# ").trim(), pageNumber = (sections.size / 14) + 1))
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.matches(Regex("^\\d+\\.\\s+.*")) -> {
                    flushPara()
                    val clean = trimmed.replace(Regex("^([-*]|\\d+\\.)\\s+"), "")
                    sections.add(DocumentSection(sections.size, BlockKind.BULLET, clean, pageNumber = (sections.size / 14) + 1))
                }
                trimmed.startsWith("> ") -> {
                    flushPara()
                    sections.add(DocumentSection(sections.size, BlockKind.QUOTE, trimmed.removePrefix("> ").trim(), pageNumber = (sections.size / 14) + 1))
                }
                trimmed.matches(Regex("^-{3,}$")) -> flushPara()
                else -> paraBuffer.add(trimmed)
            }
        }
        flushPara()
        flushTable()
        if (codeBuffer.isNotEmpty()) {
            sections.add(DocumentSection(sections.size, BlockKind.CODE, codeBuffer.joinToString("\n"), pageNumber = (sections.size / 14) + 1))
        }

        val finalSections = sections.ifEmpty { listOf(DocumentSection(0, BlockKind.PARAGRAPH, "Empty document.")) }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.MD,
            mimeType = mimeType,
            pageCount = (finalSections.size / 14).coerceAtLeast(1),
            wordCount = countWords(finalSections),
            sections = finalSections,
        )
    }

    private fun parseCsv(
        raw: String,
        title: String,
        originalFileName: String,
        mimeType: String,
    ): ParsedDocument {
        val delimiter = if (originalFileName.endsWith(".tsv", true)) '\t' else ','
        val rows = raw.replace("\r\n", "\n").lines()
            .filter { it.isNotBlank() }
            .take(200)
            .map { splitCsvLine(it, delimiter) }

        val sections = if (rows.isEmpty()) {
            listOf(DocumentSection(0, BlockKind.PARAGRAPH, "Empty CSV file."))
        } else {
            listOf(
                DocumentSection(0, BlockKind.HEADING_2, "Tabular Data (${rows.size} rows)", pageNumber = 1),
                DocumentSection(1, BlockKind.TABLE, "${rows.size} rows × ${rows.first().size} cols", pageNumber = 1, tableRows = rows),
            )
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.CSV,
            mimeType = mimeType,
            pageCount = 1,
            wordCount = countWords(sections),
            sections = sections,
        )
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun parseJson(raw: String, title: String, mimeType: String): ParsedDocument {
        val pretty = try {
            val trimmed = raw.trim()
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
        val sections = mutableListOf(DocumentSection(0, BlockKind.HEADING_2, "JSON Document", pageNumber = 1))
        pretty.chunked(2400).forEachIndexed { idx, chunk ->
            sections.add(DocumentSection(sections.size, BlockKind.CODE, chunk, pageNumber = idx + 1))
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.JSON,
            mimeType = mimeType,
            pageCount = sections.size.coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections,
        )
    }

    private fun parseXmlPretty(raw: String, title: String, mimeType: String): ParsedDocument {
        val sections = mutableListOf(DocumentSection(0, BlockKind.HEADING_2, "XML Document", pageNumber = 1))
        raw.chunked(2400).forEachIndexed { idx, chunk ->
            sections.add(DocumentSection(sections.size, BlockKind.CODE, chunk, pageNumber = idx + 1))
        }
        return ParsedDocument(
            title = title,
            format = DocumentFormat.XML,
            mimeType = mimeType,
            pageCount = sections.size.coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections,
        )
    }

    private fun parseRtf(raw: String, title: String, mimeType: String): ParsedDocument {
        val cleaned = raw
            .replace(Regex("\\\\par\\b"), "\n")
            .replace(Regex("\\\\'[0-9a-fA-F]{2}"), "")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace("{", "")
            .replace("}", "")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return parsePlainText(cleaned, title, DocumentFormat.RTF, mimeType)
    }

    private fun parsePlainText(
        raw: String,
        title: String,
        format: DocumentFormat,
        mimeType: String,
    ): ParsedDocument {
        val sections = buildTextSections(raw, expectedPages = 1)
        return ParsedDocument(
            title = title,
            format = format,
            mimeType = mimeType,
            pageCount = (sections.size / 14).coerceAtLeast(1),
            wordCount = countWords(sections),
            sections = sections,
        )
    }

    private fun buildTextSections(raw: String, expectedPages: Int): List<DocumentSection> {
        val paragraphs = raw.replace("\r\n", "\n")
            .split(Regex("\n{2,}"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) {
            return listOf(DocumentSection(0, BlockKind.PARAGRAPH, "Empty document."))
        }
        return paragraphs.mapIndexed { idx, p ->
            val kind = if (p.length <= 72 && !p.endsWith('.') && p.lines().size == 1 && p.any { it.isLetter() }) {
                BlockKind.HEADING_2
            } else {
                BlockKind.PARAGRAPH
            }
            val page = if (expectedPages > 1) {
                ((idx * expectedPages) / paragraphs.size) + 1
            } else {
                (idx / 14) + 1
            }
            DocumentSection(idx, kind, p, pageNumber = page)
        }
    }

    private fun readTextSmart(file: File): String {
        val bytes = file.readBytes()
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.count { it == '\uFFFD' } > 8) {
            String(bytes, Charset.forName("ISO-8859-1"))
        } else {
            utf8
        }
    }

    private fun readZipEntries(file: File, predicate: (String) -> Boolean): Map<String, ByteArray> {
        val map = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(file.inputStream().buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && predicate(entry.name)) {
                        map[entry.name] = zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (_: Exception) {
            // Leave empty map so caller emits graceful error block
        }
        return map
    }

    private fun newXmlParser(bytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        return factory.newPullParser().apply { setInput(ByteArrayInputStream(bytes), "UTF-8") }
    }

    private fun extractSimpleXmlTag(bytes: ByteArray, localName: String): String? {
        return try {
            val parser = newXmlParser(bytes)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == localName) {
                    return parser.nextText().trim().ifEmpty { null }
                }
                event = parser.next()
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun stripTags(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    private fun countWords(sections: List<DocumentSection>): Int =
        sections.sumOf { sec ->
            if (sec.kind == BlockKind.TABLE) {
                sec.tableRows.sumOf { row -> row.sumOf { it.split(Regex("\\s+")).count { w -> w.isNotBlank() } } }
            } else {
                sec.text.split(Regex("\\s+")).count { it.isNotBlank() }
            }
        }

    @Suppress("unused")
    private fun unusedReaderHelper(text: String) = StringReader(text)
}

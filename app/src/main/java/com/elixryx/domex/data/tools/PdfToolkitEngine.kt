package com.elixryx.domex.data.tools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.elixryx.domex.data.model.BlockKind
import com.elixryx.domex.data.model.DocumentSection
import com.elixryx.domex.data.model.ParsedDocument
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CompressResult(
    val pageCount: Int,
    val originalBytes: Long,
    val compressedBytes: Long,
)

sealed interface UnlockPdfResult {
    data class Success(val pageCount: Int, val outputFile: File) : UnlockPdfResult
    data object WrongPassword : UnlockPdfResult
    data class Error(val message: String) : UnlockPdfResult
}

/**
 * Pure on-device document conversion and PDF toolkit engine.
 * Combines Apache PDFBox-Android (for true password unlocking, lossless vector merge/split/rotate,
 * repair, and text preservation) with Android's PdfRenderer/PdfDocument for signing, watermarks,
 * compression, permanent raster redaction, and image/ZIP conversions — zero cloud uploads needed.
 */
object PdfToolkitEngine {

    /**
     * Unlocks a password-protected PDF using Apache PDFBox-Android and saves a clean,
     * decrypted copy with security restrictions removed so it can be viewed, searched,
     * annotated, OCR'd, merged, or signed normally.
     */
    suspend fun unlockPdf(source: File, password: String, outFile: File): UnlockPdfResult =
        withContext(Dispatchers.IO) {
            try {
                PDDocument.load(source, password).use { pdDoc ->
                    val pages = pdDoc.numberOfPages.coerceAtLeast(1)
                    pdDoc.isAllSecurityToBeRemoved = true
                    pdDoc.save(outFile)
                    UnlockPdfResult.Success(pageCount = pages, outputFile = outFile)
                }
            } catch (_: InvalidPasswordException) {
                if (outFile.exists()) outFile.delete()
                UnlockPdfResult.WrongPassword
            } catch (e: Exception) {
                if (outFile.exists()) outFile.delete()
                UnlockPdfResult.Error(e.localizedMessage ?: "Unable to unlock this PDF.")
            }
        }

    /**
     * Rewrites a PDF through PDFBox to rebuild xref tables and repair minor structural issues.
     */
    suspend fun repairPdf(source: File, outFile: File): Int = withContext(Dispatchers.IO) {
        try {
            PDDocument.load(source).use { pdDoc ->
                val count = pdDoc.numberOfPages.coerceAtLeast(1)
                pdDoc.save(outFile)
                count
            }
        } catch (_: Exception) {
            // Fallback: re-render every page into a fresh valid PDF
            rotatePdf(source, 0, outFile)
        }
    }

    private fun parsePageSpec(spec: String, totalPages: Int): List<Int> {
        if (totalPages <= 0) return emptyList()
        val trimmed = spec.trim()
        if (trimmed.isEmpty()) return (0 until totalPages).toList()
        val result = linkedSetOf<Int>()
        trimmed.split(',').forEach { token ->
            val part = token.trim()
            if (part.isEmpty()) return@forEach
            if ('-' in part) {
                val bounds = part.split('-').map { it.trim().toIntOrNull() }
                val start = bounds.getOrNull(0)
                val end = bounds.getOrNull(1)
                if (start != null && end != null) {
                    val lo = start.coerceAtMost(end).coerceIn(1, totalPages)
                    val hi = start.coerceAtLeast(end).coerceIn(1, totalPages)
                    for (p in lo..hi) result.add(p - 1)
                }
            } else {
                val page = part.toIntOrNull()
                if (page != null && page in 1..totalPages) {
                    result.add(page - 1)
                }
            }
        }
        return if (result.isEmpty()) listOf(0) else result.toList()
    }

    private fun renderPageBitmap(
        renderer: PdfRenderer,
        pageIndex: Int,
        targetWidth: Int,
        rotateDegrees: Int = 0,
    ): Bitmap {
        renderer.openPage(pageIndex).use { page ->
            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
            val w = targetWidth.coerceAtLeast(1)
            val h = (page.height * scale).toInt().coerceAtLeast(1)
            val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(base).drawColor(Color.WHITE)
            page.render(base, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

            val normRot = ((rotateDegrees % 360) + 360) % 360
            if (normRot == 0) return base

            val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
            val rotated = Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true)
            if (rotated !== base) base.recycle()
            return rotated
        }
    }

    suspend fun mergePdfs(files: List<File>, outFile: File): Int = withContext(Dispatchers.IO) {
        require(files.size >= 2) { "Select at least two PDF files to merge." }
        // Try lossless vector merge via PDFBox first
        try {
            val merger = PDFMergerUtility().apply {
                destinationFileName = outFile.absolutePath
            }
            files.forEach { merger.addSource(it) }
            merger.mergeDocuments(null)
            PDDocument.load(outFile).use { merged ->
                return@withContext merged.numberOfPages.coerceAtLeast(1)
            }
        } catch (_: Exception) {
            // Fallback to PdfRenderer merge for exotic PDFs
        }

        val doc = PdfDocument()
        var outputPageNum = 0
        try {
            files.forEach { file ->
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        for (i in 0 until renderer.pageCount) {
                            val bmp = renderPageBitmap(renderer, i, targetWidth = 1080)
                            outputPageNum++
                            val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, outputPageNum).create()
                            val page = doc.startPage(pageInfo)
                            page.canvas.drawBitmap(bmp, 0f, 0f, null)
                            doc.finishPage(page)
                            bmp.recycle()
                        }
                    }
                }
            }
            if (outputPageNum == 0) error("No renderable pages found in selected PDFs.")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            outputPageNum
        } finally {
            doc.close()
        }
    }

    suspend fun splitPdf(source: File, pageRangeSpec: String, outFile: File): Int = withContext(Dispatchers.IO) {
        // Lossless vector extract via PDFBox first
        try {
            PDDocument.load(source).use { srcDoc ->
                val indices = parsePageSpec(pageRangeSpec, srcDoc.numberOfPages)
                PDDocument().use { dstDoc ->
                    indices.forEach { idx ->
                        dstDoc.importPage(srcDoc.getPage(idx))
                    }
                    dstDoc.save(outFile)
                    return@withContext dstDoc.numberOfPages.coerceAtLeast(1)
                }
            }
        } catch (_: Exception) {
            // Fallback below
        }

        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val indices = parsePageSpec(pageRangeSpec, renderer.pageCount)
                    indices.forEach { idx ->
                        val bmp = renderPageBitmap(renderer, idx, targetWidth = 1080)
                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, written).create()
                        val page = doc.startPage(pageInfo)
                        page.canvas.drawBitmap(bmp, 0f, 0f, null)
                        doc.finishPage(page)
                        bmp.recycle()
                    }
                }
            }
            if (written == 0) error("No valid pages matched \"$pageRangeSpec\".")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    suspend fun rotatePdf(source: File, degrees: Int, outFile: File): Int = withContext(Dispatchers.IO) {
        // Lossless vector rotation via PDFBox first
        try {
            PDDocument.load(source).use { pdDoc ->
                val count = pdDoc.numberOfPages
                for (i in 0 until count) {
                    val page = pdDoc.getPage(i)
                    page.rotation = ((page.rotation + degrees) % 360 + 360) % 360
                }
                pdDoc.save(outFile)
                return@withContext count.coerceAtLeast(1)
            }
        } catch (_: Exception) {
            // Fallback below
        }

        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        val bmp = renderPageBitmap(renderer, i, targetWidth = 1080, rotateDegrees = degrees)
                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, written).create()
                        val page = doc.startPage(pageInfo)
                        page.canvas.drawBitmap(bmp, 0f, 0f, null)
                        doc.finishPage(page)
                        bmp.recycle()
                    }
                }
            }
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    suspend fun compressPdf(
        source: File,
        quality: Int = 55,
        targetWidth: Int = 780,
        outFile: File,
    ): CompressResult = withContext(Dispatchers.IO) {
        val originalBytes = source.length()
        val safeQuality = quality.coerceIn(25, 92)
        val safeWidth = targetWidth.coerceIn(480, 1240)
        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        val raw = renderPageBitmap(renderer, i, targetWidth = safeWidth)
                        val jpegBytes = ByteArrayOutputStream().use { baos ->
                            raw.compress(Bitmap.CompressFormat.JPEG, safeQuality, baos)
                            baos.toByteArray()
                        }
                        val recompressed = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: raw
                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(recompressed.width, recompressed.height, written).create()
                        val page = doc.startPage(pageInfo)
                        page.canvas.drawBitmap(recompressed, 0f, 0f, null)
                        doc.finishPage(page)
                        if (recompressed !== raw) recompressed.recycle()
                        raw.recycle()
                    }
                }
            }
            FileOutputStream(outFile).use { doc.writeTo(it) }
            CompressResult(
                pageCount = written,
                originalBytes = originalBytes,
                compressedBytes = outFile.length(),
            )
        } finally {
            doc.close()
        }
    }

    suspend fun stampPdf(
        source: File,
        watermarkText: String?,
        headerText: String?,
        footerText: String?,
        addPageNumbers: Boolean,
        outFile: File,
    ): Int = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    for (i in 0 until total) {
                        val bmp = renderPageBitmap(renderer, i, targetWidth = 1080)
                        val w = bmp.width
                        val h = bmp.height
                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(w, h, written).create()
                        val page = doc.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawBitmap(bmp, 0f, 0f, null)

                        if (!watermarkText.isNullOrBlank()) {
                            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.argb(56, 179, 86, 56)
                                textSize = (w * 0.08f).coerceAtLeast(36f)
                                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                                textAlign = Paint.Align.CENTER
                            }
                            canvas.save()
                            canvas.rotate(-32f, w / 2f, h / 2f)
                            canvas.drawText(watermarkText.trim(), w / 2f, h / 2f, wmPaint)
                            canvas.restore()
                        }

                        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(200, 36, 46, 56)
                            textSize = (w * 0.022f).coerceAtLeast(18f)
                            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                        }

                        if (!headerText.isNullOrBlank()) {
                            metaPaint.textAlign = Paint.Align.LEFT
                            canvas.drawText(headerText.trim(), 36f, 40f, metaPaint)
                        }

                        if (!footerText.isNullOrBlank()) {
                            metaPaint.textAlign = Paint.Align.LEFT
                            canvas.drawText(footerText.trim(), 36f, h - 24f, metaPaint)
                        }

                        if (addPageNumbers) {
                            metaPaint.textAlign = Paint.Align.RIGHT
                            canvas.drawText("Page ${i + 1} of $total", w - 36f, h - 24f, metaPaint)
                        }

                        doc.finishPage(page)
                        bmp.recycle()
                    }
                }
            }
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    suspend fun signPdf(
        source: File,
        pageIndex: Int,
        signatureBitmap: Bitmap,
        xFraction: Float = 0.56f,
        yFraction: Float = 0.78f,
        outFile: File,
    ): Int = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val targetPage = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                    for (i in 0 until renderer.pageCount) {
                        val bmp = renderPageBitmap(renderer, i, targetWidth = 1080)
                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, written).create()
                        val page = doc.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawBitmap(bmp, 0f, 0f, null)

                        if (i == targetPage) {
                            val sigWidth = (bmp.width * 0.34f).coerceAtLeast(180f)
                            val aspect = signatureBitmap.height.toFloat() / signatureBitmap.width.coerceAtLeast(1)
                            val sigHeight = (sigWidth * aspect).coerceIn(60f, bmp.height * 0.22f)
                            val left = (bmp.width * xFraction.coerceIn(0.05f, 0.9f) - sigWidth / 2f)
                                .coerceIn(16f, bmp.width - sigWidth - 16f)
                            val top = (bmp.height * yFraction.coerceIn(0.05f, 0.95f) - sigHeight / 2f)
                                .coerceIn(16f, bmp.height - sigHeight - 16f)
                            val dest = RectF(left, top, left + sigWidth, top + sigHeight)
                            canvas.drawBitmap(signatureBitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))

                            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.argb(140, 26, 42, 55)
                                strokeWidth = 2f
                            }
                            canvas.drawLine(left, dest.bottom + 4f, dest.right, dest.bottom + 4f, linePaint)
                            val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = Color.argb(170, 26, 42, 55)
                                textSize = 16f
                            }
                            canvas.drawText("Signed with DomeX", left, dest.bottom + 22f, capPaint)
                        }

                        doc.finishPage(page)
                        bmp.recycle()
                    }
                }
            }
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    suspend fun redactPdf(
        source: File,
        pageIndex: Int,
        topFraction: Float,
        heightFraction: Float,
        outFile: File,
    ): Int = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val targetPage = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                    for (i in 0 until renderer.pageCount) {
                        val bmp = renderPageBitmap(renderer, i, targetWidth = 1080)
                        if (i == targetPage) {
                            val mutCanvas = Canvas(bmp)
                            val top = bmp.height * topFraction.coerceIn(0f, 0.96f)
                            val bottom = (top + bmp.height * heightFraction.coerceIn(0.03f, 0.6f))
                                .coerceAtMost(bmp.height.toFloat())
                            val redactPaint = Paint().apply {
                                color = Color.BLACK
                                style = Paint.Style.FILL
                            }
                            mutCanvas.drawRect(36f, top, bmp.width - 36f, bottom, redactPaint)
                        }
                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, written).create()
                        val page = doc.startPage(pageInfo)
                        page.canvas.drawBitmap(bmp, 0f, 0f, null)
                        doc.finishPage(page)
                        bmp.recycle()
                    }
                }
            }
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    suspend fun pdfToImagesZip(source: File, outZip: File, quality: Int = 85): Int = withContext(Dispatchers.IO) {
        var count = 0
        ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                    for (i in 0 until renderer.pageCount) {
                        val bmp = renderPageBitmap(renderer, i, targetWidth = 1240)
                        zos.putNextEntry(ZipEntry("page_${String.format("%03d", i + 1)}.jpg"))
                        bmp.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), zos)
                        zos.closeEntry()
                        bmp.recycle()
                        count++
                    }
                }
            }
        }
        count
    }

    suspend fun imagesToPdf(imageFiles: List<File>, outFile: File): Int = withContext(Dispatchers.IO) {
        require(imageFiles.isNotEmpty()) { "Pick at least one image." }
        val doc = PdfDocument()
        var written = 0
        val pageW = 1080
        val pageH = 1528
        try {
            imageFiles.forEach { file ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1800) sample *= 2
                val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return@forEach

                written++
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, written).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 48f
                val maxW = pageW - margin * 2
                val maxH = pageH - margin * 2
                val scale = minOf(maxW / bmp.width.coerceAtLeast(1), maxH / bmp.height.coerceAtLeast(1))
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val left = (pageW - drawW) / 2f
                val top = (pageH - drawH) / 2f
                canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))

                doc.finishPage(page)
                bmp.recycle()
            }
            if (written == 0) error("None of the selected images could be decoded.")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    suspend fun textToPdf(title: String, sections: List<DocumentSection>, outFile: File): Int = withContext(Dispatchers.IO) {
        val pageW = 595
        val pageH = 842
        val margin = 48
        val contentW = pageW - margin * 2
        val doc = PdfDocument()

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var y = margin.toFloat()

        fun startNewPage() {
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            y = margin.toFloat()
        }

        fun drawWrapped(text: String, sizeSp: Float, bold: Boolean, color: Int, extraBottom: Float, mono: Boolean = false) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = sizeSp
                this.color = color
                typeface = when {
                    mono -> Typeface.MONOSPACE
                    bold -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    else -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, contentW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()

            if (y + layout.height > pageH - margin && y > margin + 20f) {
                startNewPage()
            }
            page.canvas.save()
            page.canvas.translate(margin.toFloat(), y)
            layout.draw(page.canvas)
            page.canvas.restore()
            y += layout.height + extraBottom
        }

        try {
            drawWrapped(title, 20f, bold = true, color = Color.rgb(16, 27, 49), extraBottom = 14f)
            val divider = Paint().apply {
                color = Color.rgb(179, 86, 56)
                strokeWidth = 2f
            }
            page.canvas.drawLine(margin.toFloat(), y - 6f, (pageW - margin).toFloat(), y - 6f, divider)
            y += 6f

            sections.forEach { sec ->
                when (sec.kind) {
                    BlockKind.HEADING_1 -> drawWrapped(sec.text, 16f, true, Color.rgb(16, 27, 49), 8f)
                    BlockKind.HEADING_2 -> drawWrapped(sec.text, 13.5f, true, Color.rgb(179, 86, 56), 6f)
                    BlockKind.HEADING_3 -> drawWrapped(sec.text, 12f, true, Color.rgb(36, 46, 56), 5f)
                    BlockKind.BULLET -> drawWrapped("• ${sec.text}", 10.5f, false, Color.rgb(30, 34, 38), 4f)
                    BlockKind.CODE -> drawWrapped(sec.text, 8.8f, false, Color.rgb(42, 52, 62), 6f, mono = true)
                    BlockKind.TABLE -> {
                        val tableText = sec.tableRows.joinToString("\n") { it.joinToString(" | ") }
                        drawWrapped(tableText, 8.5f, false, Color.rgb(35, 42, 48), 8f, mono = true)
                    }
                    else -> if (sec.text.isNotBlank()) {
                        drawWrapped(sec.text, 10.5f, false, Color.rgb(30, 34, 38), 7f)
                    }
                }
            }
            doc.finishPage(page)
            FileOutputStream(outFile).use { doc.writeTo(it) }
            pageNum
        } finally {
            doc.close()
        }
    }

    fun exportDocumentAsHtml(parsed: ParsedDocument): String {
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        return buildString {
            appendLine("<!DOCTYPE html>")
            appendLine("<html lang=\"en\"><head><meta charset=\"UTF-8\">")
            appendLine("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
            appendLine("<title>${esc(parsed.title)} — DomeX Export</title>")
            appendLine("<style>body{font-family:system-ui,sans-serif;max-width:780px;margin:2rem auto;padding:0 1rem;line-height:1.6;color:#101b31}h1,h2{color:#101b31}h2{border-bottom:1px solid #d7d0c5;padding-bottom:.25rem}pre{background:#f2ece2;padding:1rem;border-radius:8px;overflow:auto}table{border-collapse:collapse;width:100%}th,td{border:1px solid #d7d0c5;padding:.45rem;text-align:left}blockquote{border-left:3px solid #b35638;margin-left:0;padding-left:1rem;color:#4a5560}</style>")
            appendLine("</head><body>")
            appendLine("<h1>${esc(parsed.title)}</h1>")
            parsed.sections.forEach { sec ->
                when (sec.kind) {
                    BlockKind.HEADING_1 -> appendLine("<h1>${esc(sec.text)}</h1>")
                    BlockKind.HEADING_2 -> appendLine("<h2>${esc(sec.text)}</h2>")
                    BlockKind.HEADING_3 -> appendLine("<h3>${esc(sec.text)}</h3>")
                    BlockKind.BULLET -> appendLine("<ul><li>${esc(sec.text)}</li></ul>")
                    BlockKind.QUOTE -> appendLine("<blockquote>${esc(sec.text)}</blockquote>")
                    BlockKind.CODE -> appendLine("<pre><code>${esc(sec.text)}</code></pre>")
                    BlockKind.TABLE -> {
                        appendLine("<table>")
                        sec.tableRows.forEachIndexed { i, row ->
                            val tag = if (i == 0) "th" else "td"
                            appendLine("<tr>" + row.joinToString("") { "<$tag>${esc(it)}</$tag>" } + "</tr>")
                        }
                        appendLine("</table>")
                    }
                    else -> appendLine("<p>${esc(sec.text)}</p>")
                }
            }
            appendLine("<hr><small>Converted locally with DomeX Document Toolkit.</small>")
            appendLine("</body></html>")
        }
    }

    suspend fun createBatchZip(files: List<Pair<String, File>>, outZip: File): Int = withContext(Dispatchers.IO) {
        var count = 0
        val usedNames = mutableSetOf<String>()
        ZipOutputStream(FileOutputStream(outZip)).use { zos ->
            files.forEach { (desiredName, file) ->
                if (!file.exists()) return@forEach
                var safeName = desiredName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "doc_$count" }
                if (!usedNames.add(safeName)) {
                    val base = safeName.substringBeforeLast('.')
                    val ext = safeName.substringAfterLast('.', "")
                    safeName = if (ext.isNotEmpty() && ext != safeName) "${base}_${count + 1}.$ext" else "${safeName}_${count + 1}"
                    usedNames.add(safeName)
                }
                zos.putNextEntry(ZipEntry(safeName))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
                count++
            }
        }
        count
    }

    fun parsePageIndices(spec: String, totalPages: Int): List<Int> = parsePageSpec(spec, totalPages)

    /**
     * Renders selected pages of a PDF, applies the real pixel-level [filterMode] (e.g. Magic Color Pro),
     * rotates if requested, and writes all enhanced pages into a single crisp PDF file.
     */
    suspend fun saveFilteredPdf(
        source: File,
        pageIndices: List<Int>,
        filterMode: DocumentFilterMode,
        strength: Float,
        rotateDegrees: Int,
        targetWidth: Int,
        jpegQuality: Int,
        outFile: File,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        val safeQuality = jpegQuality.coerceIn(45, 95)
        val safeWidth = targetWidth.coerceIn(800, 1800)
        val doc = PdfDocument()
        var written = 0
        try {
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val totalPdfPages = renderer.pageCount
                    require(totalPdfPages > 0) { "This PDF has no renderable pages." }
                    val pages = pageIndices.filter { it in 0 until totalPdfPages }
                        .ifEmpty { (0 until totalPdfPages).toList() }

                    pages.forEachIndexed { idx, pageIndex ->
                        onProgress(idx + 1, pages.size)
                        val raw = renderPageBitmap(renderer, pageIndex, targetWidth = safeWidth, rotateDegrees = rotateDegrees)
                        val enhanced = try {
                            if (filterMode == DocumentFilterMode.ORIGINAL) {
                                raw
                            } else {
                                DocumentFilterEngine.applyFilter(raw, filterMode, strength).also {
                                    if (it !== raw) raw.recycle()
                                }
                            }
                        } catch (e: Exception) {
                            raw.recycle()
                            throw e
                        }

                        val jpegBytes = ByteArrayOutputStream().use { baos ->
                            enhanced.compress(Bitmap.CompressFormat.JPEG, safeQuality, baos)
                            baos.toByteArray()
                        }
                        val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: enhanced

                        written++
                        val pageInfo = PdfDocument.PageInfo.Builder(decoded.width, decoded.height, written).create()
                        val page = doc.startPage(pageInfo)
                        page.canvas.drawColor(Color.WHITE)
                        page.canvas.drawBitmap(decoded, 0f, 0f, null)
                        doc.finishPage(page)

                        if (decoded !== enhanced) decoded.recycle()
                        enhanced.recycle()
                    }
                }
            }
            if (written == 0) error("No pages were written to the filtered PDF.")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }

    /**
     * Enhances one or more scanned/gallery images using [filterMode] (e.g. Magic Color Pro)
     * and bundles every page into ONE crisp multi-page PDF file.
     */
    suspend fun imagesToFilteredPdf(
        imageFiles: List<File>,
        filterMode: DocumentFilterMode,
        strength: Float,
        rotateDegrees: Int = 0,
        targetWidth: Int = 1400,
        jpegQuality: Int = 85,
        outFile: File,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        require(imageFiles.isNotEmpty()) { "Select at least one image." }
        val safeQuality = jpegQuality.coerceIn(45, 95)
        val safeMaxDim = targetWidth.coerceIn(800, 1920)
        val doc = PdfDocument()
        var written = 0
        try {
            imageFiles.forEachIndexed { idx, file ->
                if (!file.exists()) return@forEachIndexed
                onProgress(idx + 1, imageFiles.size)

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > safeMaxDim || bounds.outHeight / sample > safeMaxDim) {
                    sample *= 2
                }
                val decodedRaw = BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: return@forEachIndexed

                val rotated = if (rotateDegrees % 360 != 0) {
                    DocumentFilterEngine.rotateBitmapCopy(decodedRaw, rotateDegrees).also {
                        if (it !== decodedRaw) decodedRaw.recycle()
                    }
                } else {
                    decodedRaw
                }

                // Scale cleanly if decoded bitmap is still slightly larger than targetWidth on longest edge
                val longest = maxOf(rotated.width, rotated.height)
                val sized = if (longest > safeMaxDim) {
                    val ratio = safeMaxDim.toFloat() / longest
                    val sw = (rotated.width * ratio).toInt().coerceAtLeast(1)
                    val sh = (rotated.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(rotated, sw, sh, true).also {
                        if (it !== rotated) rotated.recycle()
                    }
                } else {
                    rotated
                }

                val enhanced = if (filterMode == DocumentFilterMode.ORIGINAL) {
                    sized
                } else {
                    DocumentFilterEngine.applyFilter(sized, filterMode, strength).also {
                        if (it !== sized) sized.recycle()
                    }
                }

                val jpegBytes = ByteArrayOutputStream().use { baos ->
                    enhanced.compress(Bitmap.CompressFormat.JPEG, safeQuality, baos)
                    baos.toByteArray()
                }
                val finalBmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: enhanced

                // Fit page cleanly with balanced CamScanner-style proportions (preserve orientation)
                val isLandscape = finalBmp.width > finalBmp.height
                val pageW = if (isLandscape) 1528 else 1080
                val pageH = if (isLandscape) 1080 else 1528
                written++
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, written).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 24f
                val maxW = pageW - margin * 2
                val maxH = pageH - margin * 2
                val fitScale = minOf(maxW / finalBmp.width.coerceAtLeast(1), maxH / finalBmp.height.coerceAtLeast(1))
                val drawW = finalBmp.width * fitScale
                val drawH = finalBmp.height * fitScale
                val left = (pageW - drawW) / 2f
                val top = (pageH - drawH) / 2f
                canvas.drawBitmap(finalBmp, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))

                doc.finishPage(page)
                if (finalBmp !== enhanced) finalBmp.recycle()
                enhanced.recycle()
            }
            if (written == 0) error("None of the selected images could be processed.")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            written
        } finally {
            doc.close()
        }
    }
}

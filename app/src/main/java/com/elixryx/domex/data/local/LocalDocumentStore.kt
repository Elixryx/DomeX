package com.elixryx.domex.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class ImportedFileMeta(
    val localFileName: String,
    val originalFileName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

class LocalDocumentStore(private val context: Context) {
    val appContext: Context
        get() = context.applicationContext

    private val docsDir: File
        get() = File(context.applicationContext.filesDir, "folio_docs").apply { mkdirs() }

    private val ocrCacheDir: File
        get() = File(context.applicationContext.filesDir, "folio_ocr_cache").apply { mkdirs() }

    private val tempDir: File
        get() = File(context.applicationContext.cacheDir, "domex_temp").apply { mkdirs() }

    fun isExternalPath(localFileName: String): Boolean = localFileName.startsWith("/")

    fun getLocalFile(localFileName: String): File =
        if (isExternalPath(localFileName)) File(localFileName) else File(docsDir, localFileName)

    fun createOutputFile(extension: String): Pair<String, File> {
        val cleanExt = extension.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "pdf" }
        val localFileName = "${UUID.randomUUID()}.$cleanExt"
        return localFileName to File(docsDir, localFileName)
    }

    suspend fun copyFileToPrivateStore(sourceFile: File, fallbackExt: String): Pair<String, File> =
        withContext(Dispatchers.IO) {
            val (name, dest) = createOutputFile(sourceFile.extension.ifBlank { fallbackExt })
            sourceFile.copyTo(dest, overwrite = true)
            name to dest
        }

    fun createTempDecryptedFile(extension: String): File {
        val cleanExt = extension.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "bin" }
        return File(tempDir, "tmp_${UUID.randomUUID()}.$cleanExt")
    }

    fun wipeTempFiles() {
        tempDir.listFiles()?.forEach { f -> f.delete() }
    }

    fun listAllStoredFiles(): List<File> =
        buildList {
            docsDir.listFiles()?.let { addAll(it) }
            ocrCacheDir.listFiles()?.let { addAll(it) }
            tempDir.listFiles()?.let { addAll(it) }
        }

    private fun ocrCacheKey(localFileName: String): String =
        if (isExternalPath(localFileName)) {
            "ext_${localFileName.hashCode().toUInt().toString(16)}.md"
        } else {
            "$localFileName.md"
        }

    fun readOcrCache(localFileName: String): String? {
        val file = File(ocrCacheDir, ocrCacheKey(localFileName))
        return if (file.exists()) file.readText() else null
    }

    fun writeOcrCache(localFileName: String, markdownText: String) {
        val file = File(ocrCacheDir, ocrCacheKey(localFileName))
        file.writeText(markdownText)
    }

    fun deleteLocalFile(localFileName: String) {
        if (!isExternalPath(localFileName)) {
            File(docsDir, localFileName).delete()
        }
        File(ocrCacheDir, ocrCacheKey(localFileName)).delete()
    }

    suspend fun importFromUri(uri: Uri): ImportedFileMeta = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        var originalName = "document"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) originalName = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
            }
        }

        val ext = originalName.substringAfterLast('.', "").lowercase()
            .filter { it.isLetterOrDigit() }
            .take(10)
        val localFileName = if (ext.isNotEmpty()) "${UUID.randomUUID()}.$ext" else UUID.randomUUID().toString()
        val destFile = getLocalFile(localFileName)

        resolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Could not read selected file.")

        if (sizeBytes <= 0L) sizeBytes = destFile.length()

        ImportedFileMeta(
            localFileName = localFileName,
            originalFileName = originalName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
        )
    }

    suspend fun copyUriToTemp(uri: Uri, fallbackExt: String = "img"): File = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val dest = createTempDecryptedFile(fallbackExt)
        resolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Unable to read selected media.")
        dest
    }

    suspend fun writeBundledText(fileName: String, content: String, mimeType: String = "text/markdown"): ImportedFileMeta =
        withContext(Dispatchers.IO) {
            val ext = fileName.substringAfterLast('.', "md")
            val localFileName = "${UUID.randomUUID()}.$ext"
            val destFile = getLocalFile(localFileName)
            destFile.writeText(content)
            ImportedFileMeta(
                localFileName = localFileName,
                originalFileName = fileName,
                mimeType = mimeType,
                sizeBytes = destFile.length(),
            )
        }

    private val pageCacheLock = Any()
    private val pageBitmapCache: android.util.LruCache<String, Bitmap> = object : android.util.LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(8 * 1024, 32 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun getCachedPdfPage(file: File, pageIndex: Int, targetWidth: Int): Bitmap? {
        val key = "${file.absolutePath}|${file.lastModified()}|$pageIndex|$targetWidth"
        return pageBitmapCache.get(key)?.takeIf { !it.isRecycled }
    }

    fun clearPdfCache() {
        pageBitmapCache.evictAll()
    }

    suspend fun renderPdfFilePageCached(file: File, pageIndex: Int, targetWidth: Int = 1440): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            val key = "${file.absolutePath}|${file.lastModified()}|$pageIndex|$targetWidth"
            pageBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }

            val rendered = synchronized(pageCacheLock) {
                pageBitmapCache.get(key)?.takeIf { !it.isRecycled }?.let { return@synchronized it }
                try {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            if (renderer.pageCount == 0) return@synchronized null
                            val safeIdx = pageIndex.coerceIn(0, renderer.pageCount - 1)
                            renderer.openPage(safeIdx).use { page ->
                                val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                                val w = targetWidth.coerceAtLeast(1)
                                val h = (page.height * scale).toInt().coerceIn(1, 3200)
                                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Canvas(bitmap).drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmap
                            }
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (rendered != null) {
                pageBitmapCache.put(key, rendered)
            }
            rendered
        }

    suspend fun renderPdfFilePage(file: File, pageIndex: Int, targetWidth: Int = 1440): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            synchronized(pageCacheLock) {
                try {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            if (renderer.pageCount == 0) return@synchronized null
                            val safeIdx = pageIndex.coerceIn(0, renderer.pageCount - 1)
                            renderer.openPage(safeIdx).use { page ->
                                val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                                val w = targetWidth.coerceAtLeast(1)
                                val h = (page.height * scale).toInt().coerceIn(1, 3200)
                                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Canvas(bitmap).drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmap
                            }
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }

    suspend fun renderPdfPage(localFileName: String, pageIndex: Int, targetWidth: Int = 1440): Bitmap? =
        renderPdfFilePage(getLocalFile(localFileName), pageIndex, targetWidth)

    suspend fun loadScaledImageBitmapFromFile(file: File, maxDimension: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }

    suspend fun loadScaledImageBitmap(localFileName: String, maxDimension: Int = 2048): Bitmap? =
        loadScaledImageBitmapFromFile(getLocalFile(localFileName), maxDimension)

    suspend fun writeExportText(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.applicationContext.contentResolver.openOutputStream(uri)?.use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to write export file.")
    }

    suspend fun writeExportFile(uri: Uri, source: File) = withContext(Dispatchers.IO) {
        context.applicationContext.contentResolver.openOutputStream(uri)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        } ?: error("Unable to export file.")
    }
}

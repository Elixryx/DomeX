package com.example.data.local

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DiscoveredDocument(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val folderName: String = "Imported",
)

data class DiscoveredDeviceFile(
    val file: File,
    val displayName: String,
    val folderName: String,
    val folderPath: String,
    val sizeBytes: Long,
    val mimeType: String,
)

/**
 * Discovers document folders directly on the user's own device storage (in-place,
 * zero duplicate copies) using All-Files Access on Android 11+, with a SAF folder
 * picker fallback for Android 7–10 or users who prefer selecting a single folder.
 */
class DeviceDocumentScanner(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            false
        }

    fun hasShownFolderPrompt(): Boolean = prefs.getBoolean(KEY_PROMPT_SHOWN, false)

    fun markFolderPromptShown() {
        prefs.edit().putBoolean(KEY_PROMPT_SHOWN, true).apply()
    }

    fun getSavedTreeUris(): Set<String> =
        prefs.getStringSet(KEY_SAVED_TREES, emptySet())?.toSet().orEmpty()

    fun addSavedTreeUri(uri: Uri) {
        val current = getSavedTreeUris().toMutableSet()
        current.add(uri.toString())
        prefs.edit()
            .putStringSet(KEY_SAVED_TREES, current)
            .putBoolean(KEY_PROMPT_SHOWN, true)
            .apply()
    }

    fun getValidSavedTreeUris(): List<Uri> {
        val persisted = appContext.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()

        return getSavedTreeUris()
            .filter { it in persisted }
            .map { Uri.parse(it) }
    }

    fun hasValidSavedFolder(): Boolean = hasAllFilesAccess() || getValidSavedTreeUris().isNotEmpty()

    /**
     * Auto-detects document folders across the user's device storage and returns
     * direct [File] references (no copying into app-private storage).
     */
    suspend fun scanDeviceStorage(
        maxDepth: Int = DEFAULT_MAX_DEPTH,
        maxFiles: Int = DEFAULT_MAX_DEVICE_FILES,
    ): List<DiscoveredDeviceFile> = withContext(Dispatchers.IO) {
        if (!hasAllFilesAccess()) return@withContext emptyList()
        val root = Environment.getExternalStorageDirectory()
        if (!root.exists() || !root.canRead()) return@withContext emptyList()

        val rootPath = root.absolutePath.trimEnd('/')
        val results = mutableListOf<DiscoveredDeviceFile>()
        val visitedDirs = mutableSetOf<String>()

        // Scan popular document folders first so the most useful files appear immediately
        val priorityRelPaths = listOf(
            "Download",
            "Documents",
            "Desktop",
            "PDFs",
            "Books",
            "CamScanner",
            "Scan",
            "Scans",
            "WhatsApp/Media/WhatsApp Documents",
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents",
            "Telegram/Telegram Documents",
        )
        for (rel in priorityRelPaths) {
            if (results.size >= maxFiles) break
            val dir = File(root, rel)
            if (dir.exists() && dir.isDirectory && dir.canRead()) {
                walkDeviceDirectory(
                    dir = dir,
                    rootPath = rootPath,
                    depth = 0,
                    maxDepth = maxDepth,
                    maxFiles = maxFiles,
                    visitedDirs = visitedDirs,
                    results = results,
                )
            }
        }

        // Then auto-detect any remaining user folders containing documents
        val topChildren = root.listFiles()?.sortedBy { it.name.lowercase() }.orEmpty()
        for (child in topChildren) {
            if (results.size >= maxFiles) break
            if (!child.isDirectory || !child.canRead()) continue
            val lower = child.name.lowercase()
            if (child.name.startsWith(".") || lower in SKIPPED_TOP_DIRS) continue
            walkDeviceDirectory(
                dir = child,
                rootPath = rootPath,
                depth = 1,
                maxDepth = maxDepth,
                maxFiles = maxFiles,
                visitedDirs = visitedDirs,
                results = results,
            )
        }

        // Also check files placed directly in internal storage root
        root.listFiles()?.filter { it.isFile && it.canRead() }?.forEach { file ->
            if (results.size >= maxFiles) return@forEach
            toDiscoveredDeviceFile(file, rootPath)?.let { results.add(it) }
        }

        results
    }

    private fun walkDeviceDirectory(
        dir: File,
        rootPath: String,
        depth: Int,
        maxDepth: Int,
        maxFiles: Int,
        visitedDirs: MutableSet<String>,
        results: MutableList<DiscoveredDeviceFile>,
    ) {
        if (depth > maxDepth || results.size >= maxFiles) return
        val canonical = try {
            dir.canonicalPath
        } catch (_: Exception) {
            return
        }
        if (!visitedDirs.add(canonical)) return

        val lowerPath = canonical.lowercase()
        if (lowerPath.contains("/android/data") ||
            lowerPath.contains("/android/obb") ||
            lowerPath.contains("/.thumbnails")
        ) {
            return
        }

        val entries = try {
            dir.listFiles()
        } catch (_: Exception) {
            null
        } ?: return

        val subDirs = mutableListOf<File>()
        for (entry in entries) {
            if (results.size >= maxFiles) break
            val name = entry.name
            if (name.startsWith(".")) continue
            if (entry.isDirectory) {
                val lowerName = name.lowercase()
                if (lowerName !in SKIPPED_SUB_DIRS) {
                    subDirs.add(entry)
                }
            } else if (entry.isFile && entry.canRead()) {
                toDiscoveredDeviceFile(entry, rootPath)?.let { results.add(it) }
            }
        }

        for (sub in subDirs) {
            if (results.size >= maxFiles) break
            walkDeviceDirectory(
                dir = sub,
                rootPath = rootPath,
                depth = depth + 1,
                maxDepth = maxDepth,
                maxFiles = maxFiles,
                visitedDirs = visitedDirs,
                results = results,
            )
        }
    }

    private fun toDiscoveredDeviceFile(file: File, rootPath: String): DiscoveredDeviceFile? {
        val name = file.name
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in DOCUMENT_EXTENSIONS && ext !in IMAGE_EXTENSIONS) return null

        val size = file.length()
        if (size <= 0L) return null
        // Skip tiny image assets (icons/thumbnails) so only real scans/photos show up
        if (ext in IMAGE_EXTENSIONS && size < MIN_IMAGE_BYTES) return null

        val parentDir = file.parentFile ?: return null
        val relFolder = parentDir.absolutePath
            .removePrefix(rootPath)
            .trimStart('/')
            .ifBlank { "Internal Storage" }
        val friendlyName = friendlyFolderName(parentDir.name, relFolder)
        val mime = guessMimeType(ext)
        return DiscoveredDeviceFile(
            file = file,
            displayName = name,
            folderName = friendlyName,
            folderPath = "Internal Storage / $relFolder",
            sizeBytes = size,
            mimeType = mime,
        )
    }

    private fun friendlyFolderName(leaf: String, relPath: String): String {
        val lowerRel = relPath.lowercase()
        return when {
            lowerRel.contains("whatsapp documents") -> "WhatsApp Docs"
            lowerRel.contains("telegram documents") -> "Telegram Docs"
            leaf.equals("download", true) -> "Downloads"
            leaf.equals("documents", true) -> "Documents"
            relPath == "Internal Storage" -> "Storage Root"
            else -> leaf
        }
    }

    suspend fun scanTree(
        treeUri: Uri,
        maxDepth: Int = DEFAULT_MAX_DEPTH,
        maxFiles: Int = DEFAULT_MAX_SAF_FILES,
    ): List<DiscoveredDocument> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DiscoveredDocument>()
        val visitedDirs = mutableSetOf<String>()
        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        val rootFolderLabel = rootDocId.substringAfter(':').substringAfterLast('/').ifBlank { "Folder" }

        walkTreeDirectory(
            treeUri = treeUri,
            parentDocId = rootDocId,
            currentFolderName = rootFolderLabel,
            depth = 0,
            maxDepth = maxDepth,
            maxFiles = maxFiles,
            visitedDirs = visitedDirs,
            results = results,
        )
        results
    }

    private fun walkTreeDirectory(
        treeUri: Uri,
        parentDocId: String,
        currentFolderName: String,
        depth: Int,
        maxDepth: Int,
        maxFiles: Int,
        visitedDirs: MutableSet<String>,
        results: MutableList<DiscoveredDocument>,
    ) {
        if (depth > maxDepth || results.size >= maxFiles) return
        if (!visitedDirs.add(parentDocId)) return

        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        } catch (_: Exception) {
            return
        }

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )

        val subDirs = mutableListOf<Pair<String, String>>()
        try {
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext() && results.size < maxFiles) {
                    val docId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else continue
                    val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) cursor.getString(mimeIdx) else ""
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

                    if (name.startsWith(".")) continue

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val lowerId = docId.lowercase()
                        if (!lowerId.contains("android/data") && !lowerId.contains("android/obb")) {
                            subDirs.add(docId to name)
                        }
                        continue
                    }

                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext in DOCUMENT_EXTENSIONS || ext in IMAGE_EXTENSIONS) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        results.add(
                            DiscoveredDocument(
                                uri = docUri,
                                displayName = name,
                                sizeBytes = size,
                                mimeType = mime.ifBlank { guessMimeType(ext) },
                                folderName = currentFolderName,
                            ),
                        )
                    }
                }
            }
        } catch (_: Exception) {
            return
        }

        for ((subId, subName) in subDirs) {
            if (results.size >= maxFiles) break
            walkTreeDirectory(
                treeUri = treeUri,
                parentDocId = subId,
                currentFolderName = subName,
                depth = depth + 1,
                maxDepth = maxDepth,
                maxFiles = maxFiles,
                visitedDirs = visitedDirs,
                results = results,
            )
        }
    }

    private fun guessMimeType(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "csv" -> "text/csv"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "epub" -> "application/epub+zip"
        "html", "htm" -> "text/html"
        "md", "markdown" -> "text/markdown"
        "txt" -> "text/plain"
        "rtf" -> "application/rtf"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "tif", "tiff" -> "image/tiff"
        else -> "application/octet-stream"
    }

    companion object {
        private const val PREFS_NAME = "domex_folder_scan_prefs"
        private const val KEY_PROMPT_SHOWN = "prompted_folder_access"
        private const val KEY_SAVED_TREES = "saved_tree_uris"
        private const val DEFAULT_MAX_DEPTH = 5
        private const val DEFAULT_MAX_SAF_FILES = 150
        private const val DEFAULT_MAX_DEVICE_FILES = 300
        private const val MIN_IMAGE_BYTES = 16_384L

        private val SKIPPED_TOP_DIRS = setOf(
            "android",
            "music",
            "ringtones",
            "notifications",
            "alarms",
            "podcasts",
            "audiobooks",
            "movies",
            "lost+found",
        )

        private val SKIPPED_SUB_DIRS = setOf(
            "cache",
            "thumbnails",
            "stickers",
            "sent",
            "private",
            "databases",
            "backups",
        )

        val DOCUMENT_EXTENSIONS = setOf(
            "pdf",
            "doc", "docx", "odt",
            "xlsx", "csv", "pptx",
            "epub",
            "html", "htm", "md", "markdown", "txt", "rtf",
            "json", "xml",
        )

        val IMAGE_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "webp", "tif", "tiff",
        )
    }
}

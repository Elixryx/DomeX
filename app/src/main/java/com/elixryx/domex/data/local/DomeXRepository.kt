package com.elixryx.domex.data.local

import com.elixryx.domex.data.model.Annotation
import com.elixryx.domex.data.model.AnnotationKind
import com.elixryx.domex.data.model.AutoLockTimeout
import com.elixryx.domex.data.model.DocumentRecord
import com.elixryx.domex.data.model.DocumentVersion
import com.elixryx.domex.data.model.QaMessage
import com.elixryx.domex.data.model.QaRole
import com.elixryx.domex.data.model.ReaderFont
import com.elixryx.domex.data.model.ReadingTheme
import com.elixryx.domex.data.model.SnapshotKind
import com.elixryx.domex.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class DomeXRepository(private val dao: DomeXDao) {

    fun observePreferences(): Flow<UserPreferences?> = dao.observePreferences()
    fun observeDocuments(): Flow<List<DocumentRecord>> = dao.observeAllDocuments()
    fun observeAnnotations(docId: String): Flow<List<Annotation>> = dao.observeAnnotations(docId)
    fun observeQaMessages(docId: String): Flow<List<QaMessage>> = dao.observeQaMessages(docId)
    fun observeVersions(docId: String): Flow<List<DocumentVersion>> = dao.observeVersions(docId)

    suspend fun ensurePreferences(): UserPreferences {
        val existing = dao.getPreferencesOnce()
        if (existing != null) return existing
        val created = UserPreferences()
        dao.upsertPreferences(created)
        return created
    }

    suspend fun updatePreferences(
        readingTheme: ReadingTheme? = null,
        readerFont: ReaderFont? = null,
        fontSizeSp: Long? = null,
        lineSpacingPct: Long? = null,
        ttsSpeedPct: Long? = null,
        ttsLanguage: String? = null,
        cloudAiConsent: Boolean? = null,
        appLockEnabled: Boolean? = null,
        biometricEnabled: Boolean? = null,
        autoLockTimeout: AutoLockTimeout? = null,
        screenshotBlockingEnabled: Boolean? = null,
    ) {
        val base = ensurePreferences()
        dao.upsertPreferences(
            base.copy(
                readingTheme = readingTheme?.name ?: base.readingTheme,
                readerFont = readerFont?.name ?: base.readerFont,
                fontSizeSp = (fontSizeSp ?: base.fontSizeSp).coerceIn(12L, 30L),
                lineSpacingPct = (lineSpacingPct ?: base.lineSpacingPct).coerceIn(120L, 220L),
                ttsSpeedPct = (ttsSpeedPct ?: base.ttsSpeedPct).coerceIn(50L, 200L),
                ttsLanguage = ttsLanguage ?: base.ttsLanguage,
                cloudAiConsent = cloudAiConsent ?: base.cloudAiConsent,
                appLockEnabled = appLockEnabled ?: base.appLockEnabled,
                biometricEnabled = biometricEnabled ?: base.biometricEnabled,
                autoLockTimeout = autoLockTimeout?.name ?: base.autoLockTimeout,
                screenshotBlockingEnabled = screenshotBlockingEnabled ?: base.screenshotBlockingEnabled,
            )
        )
    }

    suspend fun saveDocument(record: DocumentRecord): DocumentRecord {
        val id = record.id.ifBlank { UUID.randomUUID().toString() }
        val now = System.currentTimeMillis()
        val stored = record.copy(id = id, updatedAtMs = now)
        dao.upsertDocument(stored)
        return stored
    }

    suspend fun getDocument(docId: String): DocumentRecord? = dao.getDocumentById(docId)

    suspend fun updateProgress(docId: String, pct: Int, lastSectionIndex: Int, lastPageIndex: Int) {
        val doc = dao.getDocumentById(docId) ?: return
        dao.upsertDocument(
            doc.copy(
                readingProgressPct = pct.toLong().coerceIn(0L, 100L),
                lastSectionIndex = lastSectionIndex.toLong().coerceAtLeast(0L),
                lastPageIndex = lastPageIndex.toLong().coerceAtLeast(0L),
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateDocumentFields(
        docId: String,
        favorite: Boolean? = null,
        encrypted: Boolean? = null,
        fileLocked: Boolean? = null,
        inVault: Boolean? = null,
        folderName: String? = null,
        summaryShort: String? = null,
        summaryMedium: String? = null,
        summaryDetailed: String? = null,
        extractedEntities: List<String>? = null,
        pageCount: Long? = null,
        sectionCount: Long? = null,
        wordCount: Long? = null,
        excerpt: String? = null,
        localFileName: String? = null,
        driveFileId: String? = null,
        storageSource: String? = null,
        folderPath: String? = null,
    ) {
        val doc = dao.getDocumentById(docId) ?: return
        dao.upsertDocument(
            doc.copy(
                favorite = favorite ?: doc.favorite,
                encrypted = encrypted ?: doc.encrypted,
                fileLocked = fileLocked ?: doc.fileLocked,
                inVault = inVault ?: doc.inVault,
                folderName = folderName ?: doc.folderName,
                summaryShort = summaryShort ?: doc.summaryShort,
                summaryMedium = summaryMedium ?: doc.summaryMedium,
                summaryDetailed = summaryDetailed ?: doc.summaryDetailed,
                extractedEntitiesCsv = extractedEntities?.joinToString("||") ?: doc.extractedEntitiesCsv,
                pageCount = pageCount ?: doc.pageCount,
                sectionCount = sectionCount ?: doc.sectionCount,
                wordCount = wordCount ?: doc.wordCount,
                excerpt = excerpt ?: doc.excerpt,
                localFileName = localFileName ?: doc.localFileName,
                driveFileId = driveFileId ?: doc.driveFileId,
                storageSource = storageSource ?: doc.storageSource,
                folderPath = folderPath ?: doc.folderPath,
                updatedAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteDocumentCascade(docId: String) {
        dao.deleteAnnotationsForDoc(docId)
        dao.deleteQaForDoc(docId)
        dao.deleteVersionsForDoc(docId)
        dao.deleteDocument(docId)
    }

    suspend fun addAnnotation(
        docId: String,
        kind: AnnotationKind,
        selectedText: String,
        noteText: String?,
        colorHex: String,
        sectionIndex: Int,
        pageNumber: Int,
    ) {
        dao.insertAnnotation(
            Annotation(
                id = UUID.randomUUID().toString(),
                docId = docId,
                kind = kind.name,
                selectedText = selectedText.take(2000),
                noteText = noteText?.take(2000),
                colorHex = colorHex,
                sectionIndex = sectionIndex.toLong(),
                pageNumber = pageNumber.toLong(),
                authorName = "Local User",
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun deleteAnnotation(id: String) = dao.deleteAnnotation(id)

    suspend fun addQaMessage(
        docId: String,
        role: QaRole,
        content: String,
        citations: List<String> = emptyList(),
    ) {
        dao.insertQaMessage(
            QaMessage(
                id = UUID.randomUUID().toString(),
                docId = docId,
                role = role.name,
                content = content.take(10_000),
                citationsCsv = citations.joinToString("||"),
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun addVersionSnapshot(
        docId: String,
        label: String,
        kind: SnapshotKind,
        previewText: String,
    ) {
        dao.insertVersion(
            DocumentVersion(
                id = UUID.randomUUID().toString(),
                docId = docId,
                label = label.take(120),
                snapshotKind = kind.name,
                previewText = previewText.take(4000),
                createdAtMs = System.currentTimeMillis(),
            )
        )
    }

    suspend fun wipeAllData() {
        dao.deleteAllAnnotations()
        dao.deleteAllQa()
        dao.deleteAllVersions()
        dao.deleteAllDocuments()
    }
}

package com.elixryx.domex.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.elixryx.domex.data.ai.DocumentAiService
import com.elixryx.domex.data.cloud.GoogleAccountState
import com.elixryx.domex.data.cloud.GoogleAccountStore
import com.elixryx.domex.data.cloud.GoogleDriveService
import com.elixryx.domex.data.local.DeviceDocumentScanner
import com.elixryx.domex.data.local.DiscoveredDeviceFile
import com.elixryx.domex.data.local.DomeXRepository
import com.elixryx.domex.data.local.LocalDocumentStore
import com.elixryx.domex.data.model.Annotation
import com.elixryx.domex.data.model.AnnotationKind
import com.elixryx.domex.data.model.AutoLockTimeout
import com.elixryx.domex.data.model.DocumentFormat
import com.elixryx.domex.data.model.DocumentRecord
import com.elixryx.domex.data.model.DocumentVersion
import com.elixryx.domex.data.model.EntityExtractionResult
import com.elixryx.domex.data.model.ParsedDocument
import com.elixryx.domex.data.model.QaMessage
import com.elixryx.domex.data.model.QaRole
import com.elixryx.domex.data.model.ReaderFont
import com.elixryx.domex.data.model.ReadingTheme
import com.elixryx.domex.data.model.SnapshotKind
import com.elixryx.domex.data.model.SummaryLength
import com.elixryx.domex.data.model.UiState
import com.elixryx.domex.data.model.UserPreferences
import com.elixryx.domex.data.ocr.OnDeviceOcrEngine
import com.elixryx.domex.data.parser.UniversalDocumentParser
import com.elixryx.domex.data.security.SecurityVaultManager
import com.elixryx.domex.data.tools.PdfToolkitEngine
import com.elixryx.domex.data.tools.UnlockPdfResult
import com.elixryx.domex.data.tts.TtsManager
import com.elixryx.domex.data.tts.TtsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "DomeXViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val label: String, val partialText: String = "") : AiTaskState
    data class Done(val label: String, val text: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

data class ReaderSessionState(
    val record: DocumentRecord? = null,
    val parsed: ParsedDocument? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val showPdfPageView: Boolean = false,
    val currentPdfPage: Int = 0,
    val currentPdfBitmap: Bitmap? = null,
    val pdfRendering: Boolean = false,
    val summaryState: AiTaskState = AiTaskState.Idle,
    val translationState: AiTaskState = AiTaskState.Idle,
    val translatedLanguage: String = "Spanish",
    val qaBusy: Boolean = false,
    val qaError: String? = null,
    val entities: EntityExtractionResult? = null,
    val entitiesBusy: Boolean = false,
    val entitiesError: String? = null,
    val ocrBusy: Boolean = false,
    val ocrError: String? = null,
    val pdfUnlockBusy: Boolean = false,
    val pdfUnlockError: String? = null,
    val searchQuery: String = "",
    val regexMode: Boolean = false,
    val searchMatches: List<Int> = emptyList(),
    val activeMatchPos: Int = 0,
    val activeReadFilePath: String? = null,
)

class FolioViewModel(
    private val repository: DomeXRepository,
    private val localStore: LocalDocumentStore,
    private val aiService: DocumentAiService,
    val ttsManager: TtsManager,
    val securityManager: SecurityVaultManager,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = repository.observePreferences()
        .map { it ?: UserPreferences() }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing preferences", error)
            emit(UserPreferences())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UserPreferences(),
        )

    val documentsState: StateFlow<UiState<List<DocumentRecord>>> = repository.observeDocuments()
        .map<List<DocumentRecord>, UiState<List<DocumentRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing documents", error)
            emit(UiState.Error(error.message ?: "Unable to load local library."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val ttsState: StateFlow<TtsState> = ttsManager.state

    private val _appLocked = MutableStateFlow(false)
    val appLocked: StateFlow<Boolean> = _appLocked.asStateFlow()

    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val _readerState = MutableStateFlow(ReaderSessionState())
    val readerState: StateFlow<ReaderSessionState> = _readerState.asStateFlow()

    private val _annotations = MutableStateFlow<List<Annotation>>(emptyList())
    val annotations: StateFlow<List<Annotation>> = _annotations.asStateFlow()

    private val _qaMessages = MutableStateFlow<List<QaMessage>>(emptyList())
    val qaMessages: StateFlow<List<QaMessage>> = _qaMessages.asStateFlow()

    private val _versions = MutableStateFlow<List<DocumentVersion>>(emptyList())
    val versions: StateFlow<List<DocumentVersion>> = _versions.asStateFlow()

    private val _busyTask = MutableStateFlow<String?>(null)
    val busyTask: StateFlow<String?> = _busyTask.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _scanningFolders = MutableStateFlow(false)
    val scanningFolders: StateFlow<Boolean> = _scanningFolders.asStateFlow()

    private val _scanStatusText = MutableStateFlow<String?>(null)
    val scanStatusText: StateFlow<String?> = _scanStatusText.asStateFlow()

    val folderScanner: DeviceDocumentScanner = DeviceDocumentScanner(localStore.appContext)
    val googleAccountStore: GoogleAccountStore = GoogleAccountStore(localStore.appContext)
    private var hasAutoScannedFolders = false
    private var driveAccessToken: String? = null

    private val _googleAccountState = MutableStateFlow(
        GoogleAccountState(
            signedIn = googleAccountStore.readEmail().isNotBlank(),
            email = googleAccountStore.readEmail(),
            displayName = googleAccountStore.readDisplayName(),
            autoBackupEnabled = googleAccountStore.isAutoBackupEnabled(),
        ),
    )
    val googleAccountState: StateFlow<GoogleAccountState> = _googleAccountState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _compareDocA = MutableStateFlow<ParsedDocument?>(null)
    val compareDocA: StateFlow<ParsedDocument?> = _compareDocA.asStateFlow()
    private val _compareDocB = MutableStateFlow<ParsedDocument?>(null)
    val compareDocB: StateFlow<ParsedDocument?> = _compareDocB.asStateFlow()
    private val _compareAiState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val compareAiState: StateFlow<AiTaskState> = _compareAiState.asStateFlow()

    private var activeTempDecryptedFile: File? = null
    private var annotationsJob: Job? = null
    private var qaJob: Job? = null
    private var versionsJob: Job? = null
    private var aiJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = repository.ensurePreferences()
            // Sync local device-only fingerprint flag
            if (prefs.biometricEnabled != securityManager.isLocalFingerprintEnabled()) {
                securityManager.setLocalFingerprintEnabled(prefs.biometricEnabled)
            }
            if (prefs.appLockEnabled && securityManager.hasAnyAppLockSet()) {
                _appLocked.value = true
            }
            pruneAutoScannedImages()
        }
    }

    private suspend fun pruneAutoScannedImages() {
        try {
            val docs = repository.observeDocuments().first()
            val imageEntries = docs.filter {
                it.formatEnum == DocumentFormat.IMAGE && it.isExternalDeviceFile && !it.inVault
            }
            imageEntries.forEach { rec ->
                // Safe: only removes the DomeX library entry; never deletes user's original device photos
                repository.deleteDocumentCascade(rec.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Image library cleanup skipped", e)
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearLockError() {
        _lockError.value = null
    }

    private fun ensureAiConsent(): Boolean {
        return if (preferences.value.cloudAiConsent) {
            true
        } else {
            _statusMessage.value = "Enable Cloud AI Processing in Settings to use AI features."
            false
        }
    }

    // --- APP LOCK, AUTO-LOCK & VAULT SECURITY ---
    fun onAppBackgrounded() {
        if (preferences.value.appLockEnabled && securityManager.hasAnyAppLockSet()) {
            securityManager.markBackgrounded()
        }
    }

    fun onAppResumed() {
        val prefs = preferences.value
        if (prefs.appLockEnabled && securityManager.shouldAutoLock(prefs.timeoutEnum.millis)) {
            lockAppNow()
        }
    }

    fun lockAppNow() {
        closeReader()
        _vaultUnlocked.value = false
        wipeActiveTempFile()
        localStore.wipeTempFiles()
        _lockError.value = null
        if (securityManager.hasAnyAppLockSet()) {
            _appLocked.value = true
        } else {
            _statusMessage.value = "Set a PIN or enable Fingerprint Lock in Security first."
        }
    }

    fun unlockAppWithPasscode(passcode: String) {
        if (securityManager.verifyAppPasscode(passcode)) {
            _appLocked.value = false
            _lockError.value = null
            _vaultUnlocked.value = true
        } else {
            _lockError.value = "Incorrect PIN or password. Try again."
        }
    }

    fun unlockAppBiometricSuccess() {
        _appLocked.value = false
        _lockError.value = null
        _vaultUnlocked.value = true
    }

    fun unlockVaultWithPasscode(passcode: String): Boolean {
        if (!securityManager.hasAppPinSet()) {
            _vaultUnlocked.value = true
            return true
        }
        val ok = securityManager.verifyAppPasscode(passcode)
        if (ok) {
            _vaultUnlocked.value = true
        }
        return ok
    }

    fun lockVault() {
        _vaultUnlocked.value = false
        wipeActiveTempFile()
        if (_readerState.value.record?.inVault == true) {
            closeReader()
        }
    }

    fun setAppPasscode(passcode: String) = viewModelScope.launch {
        try {
            securityManager.setAppPasscode(passcode)
            repository.updatePreferences(appLockEnabled = true)
            _vaultUnlocked.value = true
            _statusMessage.value = "App Lock enabled and protected."
        } catch (e: Exception) {
            _statusMessage.value = e.localizedMessage ?: "Passcode must be at least 4 characters."
        }
    }

    fun disableAppLock() = viewModelScope.launch {
        securityManager.clearAppPasscode()
        securityManager.setLocalFingerprintEnabled(false)
        repository.updatePreferences(appLockEnabled = false, biometricEnabled = false)
        _appLocked.value = false
        _statusMessage.value = "App Lock disabled."
    }

    fun toggleBiometric(enabled: Boolean) = viewModelScope.launch {
        securityManager.setLocalFingerprintEnabled(enabled)
        val shouldEnableAppLock = enabled || securityManager.hasAppPinSet()
        repository.updatePreferences(
            biometricEnabled = enabled,
            appLockEnabled = shouldEnableAppLock,
        )
        if (enabled) {
            _vaultUnlocked.value = true
            _statusMessage.value = "Fingerprint lock enabled (stored locally on this device)."
        } else if (!securityManager.hasAppPinSet()) {
            _appLocked.value = false
            _statusMessage.value = "Fingerprint lock disabled."
        }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) = viewModelScope.launch {
        repository.updatePreferences(autoLockTimeout = timeout)
    }

    fun toggleScreenshotBlocking(enabled: Boolean) = viewModelScope.launch {
        repository.updatePreferences(screenshotBlockingEnabled = enabled)
    }

    fun lockDocumentWithPassword(record: DocumentRecord, password: String) {
        if (password.length < 4) {
            _statusMessage.value = "File password must be at least 4 characters."
            return
        }
        viewModelScope.launch {
            val originalFile = localStore.getLocalFile(record.localFileName)
            if (!originalFile.exists()) {
                _statusMessage.value = "Source file is missing."
                return@launch
            }
            if (record.fileLocked || record.inVault) {
                _statusMessage.value = "Document is already encrypted."
                return@launch
            }
            _busyTask.value = "Encrypting with AES-256-GCM…"
            val targetName: String
            val targetFile: File
            if (localStore.isExternalPath(record.localFileName)) {
                // Keep user's original device file untouched; encrypt a private Vault copy
                val copied = localStore.copyFileToPrivateStore(
                    originalFile,
                    record.fileName.substringAfterLast('.', "bin"),
                )
                targetName = copied.first
                targetFile = copied.second
            } else {
                targetName = record.localFileName
                targetFile = originalFile
            }
            val ok = securityManager.encryptFileWithPassword(targetFile, password)
            _busyTask.value = null
            if (ok) {
                repository.updateDocumentFields(
                    record.id,
                    fileLocked = true,
                    folderName = "Protected",
                    localFileName = targetName,
                    storageSource = "LOCAL",
                )
                if (_readerState.value.record?.id == record.id) closeReader()
                _statusMessage.value = "\"${record.title}\" locked with AES-256."
            } else {
                if (targetName != record.localFileName) targetFile.delete()
                _statusMessage.value = "Encryption failed."
            }
        }
    }

    fun moveDocumentToVault(record: DocumentRecord) {
        if (record.inVault) return
        if (record.fileLocked) {
            _statusMessage.value = "Unlock password-locked file before moving to Vault."
            return
        }
        viewModelScope.launch {
            val originalFile = localStore.getLocalFile(record.localFileName)
            if (!originalFile.exists()) {
                _statusMessage.value = "Source file is missing."
                return@launch
            }
            _busyTask.value = "Moving to Hidden Vault…"
            val targetName: String
            val targetFile: File
            if (localStore.isExternalPath(record.localFileName)) {
                // Preserve user's original device file; encrypt a private copy inside Hidden Vault
                val copied = localStore.copyFileToPrivateStore(
                    originalFile,
                    record.fileName.substringAfterLast('.', "bin"),
                )
                targetName = copied.first
                targetFile = copied.second
            } else {
                targetName = record.localFileName
                targetFile = originalFile
            }
            val ok = securityManager.encryptForVault(targetFile)
            _busyTask.value = null
            if (ok) {
                repository.updateDocumentFields(
                    record.id,
                    inVault = true,
                    folderName = "Vault",
                    localFileName = targetName,
                    storageSource = "LOCAL",
                )
                if (_readerState.value.record?.id == record.id) closeReader()
                _statusMessage.value = "Protected copy of \"${record.title}\" saved to Hidden Vault."
            } else {
                if (targetName != record.localFileName) targetFile.delete()
                _statusMessage.value = "Could not encrypt file for Vault."
            }
        }
    }

    fun restoreDocumentFromVault(record: DocumentRecord) {
        if (!record.inVault) return
        viewModelScope.launch {
            val file = localStore.getLocalFile(record.localFileName)
            val ext = record.fileName.substringAfterLast('.', "bin")
            val temp = localStore.createTempDecryptedFile(ext)
            val ok = securityManager.decryptVaultFileToTemp(file, temp)
            if (ok) {
                temp.copyTo(file, overwrite = true)
                securityManager.secureEraseFile(temp)
                repository.updateDocumentFields(record.id, inVault = false, folderName = "General")
                _statusMessage.value = "Restored \"${record.title}\" to Library."
            } else {
                temp.delete()
                _statusMessage.value = "Failed to decrypt vault file."
            }
        }
    }

    fun unlockAndOpenLockedDocument(
        record: DocumentRecord,
        password: String,
        onOpened: () -> Unit,
    ) {
        viewModelScope.launch {
            val source = localStore.getLocalFile(record.localFileName)
            val ext = record.fileName.substringAfterLast('.', "bin")
            val temp = localStore.createTempDecryptedFile(ext)
            val ok = securityManager.decryptFileWithPasswordToTemp(source, password, temp)
            if (ok) {
                openDocumentInternal(record, overrideFile = temp, isTemp = true)
                onOpened()
            } else {
                temp.delete()
                _statusMessage.value = "Incorrect file password."
            }
        }
    }

    fun unlockEncryptedPdf(
        record: DocumentRecord,
        password: String,
        savePermanentCopy: Boolean,
        onResult: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            val isCurrentReader = _readerState.value.record?.id == record.id
            if (isCurrentReader) {
                _readerState.update { it.copy(pdfUnlockBusy = true, pdfUnlockError = null) }
            }
            val source = localStore.getLocalFile(record.localFileName)
            if (!source.exists()) {
                val msg = "PDF file is missing from device storage."
                if (isCurrentReader) _readerState.update { it.copy(pdfUnlockBusy = false, pdfUnlockError = msg) }
                onResult(msg)
                return@launch
            }

            if (savePermanentCopy) {
                val (localName, outFile) = localStore.createOutputFile("pdf")
                when (val res = PdfToolkitEngine.unlockPdf(source, password, outFile)) {
                    is UnlockPdfResult.Success -> {
                        val saved = registerToolkitPdfOutput(
                            title = "${record.title} (Unlocked)",
                            fileName = "${record.title.take(20)}_unlocked.pdf",
                            localFileName = localName,
                            file = outFile,
                            note = "Password removed locally (${res.pageCount} page(s)).",
                            sourceDocId = record.id,
                        )
                        openDocumentInternal(saved, overrideFile = null, isTemp = false)
                        _statusMessage.value = "Unlocked PDF saved to Library."
                        onResult(null)
                    }
                    is UnlockPdfResult.WrongPassword -> {
                        val msg = "Incorrect PDF password. Please try again."
                        if (isCurrentReader) _readerState.update { it.copy(pdfUnlockBusy = false, pdfUnlockError = msg) }
                        onResult(msg)
                    }
                    is UnlockPdfResult.Error -> {
                        if (isCurrentReader) _readerState.update { it.copy(pdfUnlockBusy = false, pdfUnlockError = res.message) }
                        onResult(res.message)
                    }
                }
            } else {
                val temp = localStore.createTempDecryptedFile("pdf")
                when (val res = PdfToolkitEngine.unlockPdf(source, password, temp)) {
                    is UnlockPdfResult.Success -> {
                        openDocumentInternal(
                            record = record.copy(encrypted = false, pageCount = res.pageCount.toLong()),
                            overrideFile = temp,
                            isTemp = true,
                        )
                        _statusMessage.value = "PDF unlocked for reading."
                        onResult(null)
                    }
                    is UnlockPdfResult.WrongPassword -> {
                        val msg = "Incorrect PDF password. Please try again."
                        if (isCurrentReader) _readerState.update { it.copy(pdfUnlockBusy = false, pdfUnlockError = msg) }
                        onResult(msg)
                    }
                    is UnlockPdfResult.Error -> {
                        if (isCurrentReader) _readerState.update { it.copy(pdfUnlockBusy = false, pdfUnlockError = res.message) }
                        onResult(res.message)
                    }
                }
            }
        }
    }

    fun openVaultDocument(record: DocumentRecord, onOpened: () -> Unit) {
        viewModelScope.launch {
            val source = localStore.getLocalFile(record.localFileName)
            val ext = record.fileName.substringAfterLast('.', "bin")
            val temp = localStore.createTempDecryptedFile(ext)
            val ok = securityManager.decryptVaultFileToTemp(source, temp)
            if (ok) {
                openDocumentInternal(record, overrideFile = temp, isTemp = true)
                onOpened()
            } else {
                temp.delete()
                _statusMessage.value = "Unable to decrypt Vault document."
            }
        }
    }

    private fun wipeActiveTempFile() {
        val temp = activeTempDecryptedFile
        activeTempDecryptedFile = null
        if (temp != null && temp.exists()) {
            viewModelScope.launch {
                securityManager.secureEraseFile(temp)
            }
        }
    }

    fun secureDeleteDocument(record: DocumentRecord) = viewModelScope.launch {
        if (localStore.isExternalPath(record.localFileName)) {
            // Never erase the user's original file on device storage — only remove it from DomeX library
            localStore.deleteLocalFile(record.localFileName)
            repository.deleteDocumentCascade(record.id)
            _statusMessage.value = "Removed \"${record.title}\" from Library (device file kept safe)."
        } else {
            val file = localStore.getLocalFile(record.localFileName)
            securityManager.secureEraseFile(file)
            localStore.deleteLocalFile(record.localFileName)
            repository.deleteDocumentCascade(record.id)
            _statusMessage.value = "Securely erased \"${record.title}\"."
        }
    }

    fun wipeAllAppData() = viewModelScope.launch {
        closeReader()
        _busyTask.value = "Securely wiping all DomeX data…"
        localStore.listAllStoredFiles().forEach { f ->
            securityManager.secureEraseFile(f)
        }
        repository.wipeAllData()
        securityManager.clearAppPasscode()
        repository.updatePreferences(appLockEnabled = false, biometricEnabled = false)
        _appLocked.value = false
        _vaultUnlocked.value = false
        _compareDocA.value = null
        _compareDocB.value = null
        _compareAiState.value = AiTaskState.Idle
        _busyTask.value = null
        _statusMessage.value = "All documents, notes, and keys wiped."
    }

    // --- PREFERENCES ---
    fun updateTheme(theme: ReadingTheme) = viewModelScope.launch {
        repository.updatePreferences(readingTheme = theme)
    }

    fun updateFont(font: ReaderFont) = viewModelScope.launch {
        repository.updatePreferences(readerFont = font)
    }

    fun updateFontSize(sp: Long) = viewModelScope.launch {
        repository.updatePreferences(fontSizeSp = sp)
    }

    fun updateLineSpacing(pct: Long) = viewModelScope.launch {
        repository.updatePreferences(lineSpacingPct = pct)
    }

    fun updateTtsSpeed(speed: Float) {
        ttsManager.setSpeed(speed)
        viewModelScope.launch {
            repository.updatePreferences(ttsSpeedPct = (speed * 100).toLong())
        }
    }

    fun updateTtsLanguage(tag: String) {
        ttsManager.setLanguage(tag)
        viewModelScope.launch {
            repository.updatePreferences(ttsLanguage = tag)
        }
    }

    fun updateCloudAiConsent(enabled: Boolean) = viewModelScope.launch {
        repository.updatePreferences(cloudAiConsent = enabled)
    }

    // --- IMPORTING ---
    private suspend fun importSingleUri(
        uri: Uri,
        folderOverride: String? = null,
    ): Boolean {
        val meta = localStore.importFromUri(uri)
        val file = localStore.getLocalFile(meta.localFileName)
        val parsed = UniversalDocumentParser.parseFile(
            file = file,
            displayTitle = meta.originalFileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' '),
            originalFileName = meta.originalFileName,
            mimeType = meta.mimeType,
        )
        val folder = folderOverride?.takeIf { it.isNotBlank() } ?: when (parsed.format) {
            DocumentFormat.PDF -> "PDFs"
            DocumentFormat.DOCX, DocumentFormat.DOC, DocumentFormat.ODT,
            DocumentFormat.XLSX, DocumentFormat.PPTX -> "Office"
            DocumentFormat.IMAGE -> "Scans"
            else -> "General"
        }
        val record = DocumentRecord(
            title = parsed.title,
            fileName = meta.originalFileName,
            format = parsed.format.name,
            mimeType = meta.mimeType,
            sizeBytes = meta.sizeBytes,
            pageCount = parsed.pageCount.toLong(),
            sectionCount = parsed.sections.size.toLong(),
            wordCount = parsed.wordCount.toLong(),
            localFileName = meta.localFileName,
            favorite = false,
            encrypted = parsed.encrypted,
            folderName = folder,
            storageSource = "LOCAL",
            excerpt = parsed.fullPlainText.take(260).replace('\n', ' ').trim().ifBlank { null },
            author = parsed.author,
        )
        val saved = repository.saveDocument(record)
        val token = driveAccessToken
        if (!parsed.encrypted && _googleAccountState.value.autoBackupEnabled && !token.isNullOrBlank()) {
            viewModelScope.launch {
                try {
                    val folderId = GoogleDriveService.ensureDomeXFolder(token, googleAccountStore.readFolderId())
                    googleAccountStore.saveFolderId(folderId)
                    val driveId = GoogleDriveService.uploadFile(
                        accessToken = token,
                        folderId = folderId,
                        file = file,
                        displayName = saved.fileName.ifBlank { "${saved.title}.${saved.format.lowercase()}" },
                        mimeType = saved.mimeType,
                    )
                    repository.updateDocumentFields(saved.id, driveFileId = driveId)
                    refreshDriveQuotaQuietly(token)
                } catch (e: Exception) {
                    Log.w(TAG, "Auto-backup skipped for ${saved.fileName}", e)
                }
            }
        }
        return parsed.encrypted
    }

    private suspend fun registerDeviceFileInPlace(candidate: DiscoveredDeviceFile) {
        val extFormat = DocumentFormat.detect(candidate.displayName, candidate.mimeType)
        val displayTitle = candidate.displayName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { candidate.displayName }

        // Keep bulk auto-detection fast & lightweight: parse metadata immediately for text/small files,
        // and lazily render/parse full PDFs/images when the user opens them in the Reader.
        val isLargeBinary = candidate.sizeBytes > 4L * 1024L * 1024L || extFormat == DocumentFormat.IMAGE
        val pageCount: Long
        val sectionCount: Long
        val wordCount: Long
        val excerpt: String?
        val author: String?
        val encrypted: Boolean

        if (!isLargeBinary && (extFormat == DocumentFormat.TXT || extFormat == DocumentFormat.MD || extFormat == DocumentFormat.CSV || extFormat == DocumentFormat.JSON || extFormat == DocumentFormat.XML)) {
            val parsed = UniversalDocumentParser.parseFile(
                file = candidate.file,
                displayTitle = displayTitle,
                originalFileName = candidate.displayName,
                mimeType = candidate.mimeType,
            )
            pageCount = parsed.pageCount.toLong()
            sectionCount = parsed.sections.size.toLong()
            wordCount = parsed.wordCount.toLong()
            excerpt = parsed.fullPlainText.take(220).replace('\n', ' ').trim().ifBlank { null }
            author = parsed.author
            encrypted = parsed.encrypted
        } else {
            pageCount = 1L
            sectionCount = 0L
            wordCount = 0L
            excerpt = candidate.folderPath
            author = null
            encrypted = false
        }

        val record = DocumentRecord(
            title = displayTitle,
            fileName = candidate.displayName,
            format = extFormat.name,
            mimeType = candidate.mimeType,
            sizeBytes = candidate.sizeBytes,
            pageCount = pageCount,
            sectionCount = sectionCount,
            wordCount = wordCount,
            localFileName = candidate.file.absolutePath,
            favorite = false,
            encrypted = encrypted,
            folderName = candidate.folderName,
            folderPath = candidate.folderPath,
            storageSource = "DEVICE",
            excerpt = excerpt,
            author = author,
        )
        repository.saveDocument(record)
    }

    fun importDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _importing.value = true
            var successCount = 0
            var encryptedCount = 0
            try {
                for (uri in uris) {
                    val isEncrypted = importSingleUri(uri)
                    if (isEncrypted) encryptedCount++
                    successCount++
                }
                _statusMessage.value = when {
                    encryptedCount > 0 -> "Imported $successCount file(s). $encryptedCount password-protected PDF detected."
                    successCount > 0 -> "Imported $successCount document${if (successCount == 1) "" else "s"} locally."
                    else -> "No documents could be imported."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                _statusMessage.value = e.localizedMessage ?: "Import failed."
            } finally {
                _importing.value = false
            }
        }
    }

    /**
     * Auto-detects all document folders on the user's own device storage (zero duplication)
     * and loads them into the Library grouped by real folder name.
     */
    fun scanDeviceStorageFolders(force: Boolean = false) {
        if (_scanningFolders.value) return
        if (!folderScanner.hasAllFilesAccess()) return
        if (!force && hasAutoScannedFolders) return
        hasAutoScannedFolders = true
        viewModelScope.launch {
            _scanningFolders.value = true
            _scanStatusText.value = "Detecting folders on device storage…"
            try {
                pruneAutoScannedImages()
                val discovered = folderScanner.scanDeviceStorage()
                val existingDocs = repository.observeDocuments().first()
                val existingPaths = existingDocs.map { it.localFileName }.toMutableSet()
                val existingKeys = existingDocs.map { docKey(it.fileName, it.sizeBytes) }.toMutableSet()

                val newFiles = discovered.filter { item ->
                    item.file.absolutePath !in existingPaths &&
                        docKey(item.displayName, item.sizeBytes) !in existingKeys
                }

                var added = 0
                for ((idx, item) in newFiles.withIndex()) {
                    if (idx % 5 == 0 || idx == newFiles.lastIndex) {
                        _scanStatusText.value = "Loading ${idx + 1} of ${newFiles.size} from device…"
                    }
                    try {
                        registerDeviceFileInPlace(item)
                        existingPaths.add(item.file.absolutePath)
                        existingKeys.add(docKey(item.displayName, item.sizeBytes))
                        added++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipped ${item.displayName}", e)
                    }
                }

                val folderCount = discovered.map { it.folderName }.toSet().size
                _statusMessage.value = when {
                    added > 0 -> "Loaded $added document${if (added == 1) "" else "s"} from $folderCount folder${if (folderCount == 1) "" else "s"} on device."
                    force -> "All $folderCount device folder${if (folderCount == 1) "" else "s"} are up to date."
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Device storage scan failed", e)
                if (force) {
                    _statusMessage.value = "Storage scan failed: ${e.localizedMessage ?: "unknown error"}"
                }
            } finally {
                _scanningFolders.value = false
                _scanStatusText.value = null
            }
        }
    }

    fun scanAndImportFolder(treeUri: Uri, quietIfEmpty: Boolean = false) {
        if (_scanningFolders.value) return
        folderScanner.addSavedTreeUri(treeUri)
        viewModelScope.launch {
            _scanningFolders.value = true
            _scanStatusText.value = "Scanning selected folder…"
            try {
                val added = scanTreeUrisInternal(listOf(treeUri))
                _statusMessage.value = when {
                    added > 0 -> "Added $added new document${if (added == 1) "" else "s"} from folder."
                    !quietIfEmpty -> "All documents in this folder are already in DomeX."
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Folder scan failed", e)
                if (!quietIfEmpty) {
                    _statusMessage.value = "Could not scan folder: ${e.localizedMessage ?: "access error"}"
                }
            } finally {
                _scanningFolders.value = false
                _scanStatusText.value = null
            }
        }
    }

    fun rescanSavedFolders(force: Boolean = false) {
        if (folderScanner.hasAllFilesAccess()) {
            scanDeviceStorageFolders(force = force)
            return
        }
        if (_scanningFolders.value) return
        if (!force && hasAutoScannedFolders) return
        val savedTrees = folderScanner.getValidSavedTreeUris()
        if (savedTrees.isEmpty()) return
        hasAutoScannedFolders = true
        viewModelScope.launch {
            _scanningFolders.value = true
            _scanStatusText.value = "Checking device folders for new documents…"
            try {
                val added = scanTreeUrisInternal(savedTrees)
                if (added > 0) {
                    _statusMessage.value = "Auto-added $added new document${if (added == 1) "" else "s"} from device."
                } else if (force) {
                    _statusMessage.value = "Library is up to date."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Auto-rescan failed", e)
            } finally {
                _scanningFolders.value = false
                _scanStatusText.value = null
            }
        }
    }

    private suspend fun scanTreeUrisInternal(treeUris: List<Uri>): Int {
        val existingDocs = repository.observeDocuments().first()
        val existingKeys = existingDocs.map { docKey(it.fileName, it.sizeBytes) }.toMutableSet()
        val existingNames = existingDocs.map { it.fileName.lowercase() }.toMutableSet()

        val candidates = treeUris.flatMap { tree ->
            folderScanner.scanTree(tree)
        }.filter { doc ->
            val key = docKey(doc.displayName, doc.sizeBytes)
            val alreadyExists = if (doc.sizeBytes > 0L) {
                key in existingKeys
            } else {
                doc.displayName.lowercase() in existingNames
            }
            !alreadyExists
        }

        if (candidates.isEmpty()) return 0

        var addedCount = 0
        for ((index, candidate) in candidates.withIndex()) {
            _scanStatusText.value = "Importing ${index + 1} of ${candidates.size}…"
            try {
                importSingleUri(candidate.uri, folderOverride = candidate.folderName)
                existingKeys.add(docKey(candidate.displayName, candidate.sizeBytes))
                existingNames.add(candidate.displayName.lowercase())
                addedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Skipped unreadable file ${candidate.displayName}", e)
            }
        }
        return addedCount
    }

    private fun docKey(fileName: String, sizeBytes: Long): String =
        "${fileName.lowercase()}|$sizeBytes"

    // --- GOOGLE SIGN-IN & GOOGLE DRIVE CLOUD STORAGE ---
    fun onGoogleSignedIn(email: String, displayName: String) {
        googleAccountStore.saveAccount(email, displayName)
        _googleAccountState.update {
            it.copy(
                signedIn = true,
                email = email,
                displayName = displayName.ifBlank { email.substringBefore('@') },
                statusText = "Connected as $email",
            )
        }
    }

    fun onDriveAccessTokenReady(accessToken: String) {
        driveAccessToken = accessToken
        viewModelScope.launch {
            _googleAccountState.update { it.copy(backupBusy = true, statusText = "Connecting to Google Drive…") }
            try {
                val quota = GoogleDriveService.fetchQuota(accessToken)
                val folderId = GoogleDriveService.ensureDomeXFolder(accessToken, googleAccountStore.readFolderId())
                googleAccountStore.saveFolderId(folderId)
                val resolvedEmail = quota.email.ifBlank { _googleAccountState.value.email }
                if (resolvedEmail.isNotBlank()) {
                    googleAccountStore.saveAccount(resolvedEmail, _googleAccountState.value.displayName)
                }
                _googleAccountState.update {
                    it.copy(
                        signedIn = true,
                        email = resolvedEmail,
                        driveConnected = true,
                        storageUsedBytes = quota.usedBytes,
                        storageLimitBytes = quota.limitBytes,
                        backupBusy = false,
                        statusText = "Google Drive ready (DomeX Documents folder).",
                    )
                }
                _statusMessage.value = "Google Drive connected! Your documents can be safely backed up."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Drive connect failed", e)
                _googleAccountState.update {
                    it.copy(
                        backupBusy = false,
                        driveConnected = false,
                        statusText = e.localizedMessage ?: "Could not connect to Google Drive.",
                    )
                }
                _statusMessage.value = e.localizedMessage ?: "Could not connect to Google Drive."
            }
        }
    }

    fun signOutGoogle() {
        driveAccessToken = null
        googleAccountStore.clear()
        _googleAccountState.value = GoogleAccountState()
        _statusMessage.value = "Signed out of Google. All device documents remain safe."
    }

    fun toggleDriveAutoBackup(enabled: Boolean) {
        googleAccountStore.setAutoBackupEnabled(enabled)
        _googleAccountState.update { it.copy(autoBackupEnabled = enabled) }
    }

    fun hasDriveAccessToken(): Boolean = !driveAccessToken.isNullOrBlank()

    fun backupSingleDocumentToDrive(record: DocumentRecord, onNeedAuth: () -> Unit) {
        val token = driveAccessToken
        if (token.isNullOrBlank()) {
            onNeedAuth()
            return
        }
        if (record.fileLocked || record.inVault) {
            _statusMessage.value = "Unlock Vault/locked files before uploading to Google Drive."
            return
        }
        viewModelScope.launch {
            _googleAccountState.update { it.copy(backupBusy = true, statusText = "Uploading \"${record.title}\"…") }
            try {
                val file = localStore.getLocalFile(record.localFileName)
                if (!file.exists()) {
                    _statusMessage.value = "File could not be found on device."
                    return@launch
                }
                val folderId = GoogleDriveService.ensureDomeXFolder(token, googleAccountStore.readFolderId())
                googleAccountStore.saveFolderId(folderId)
                val fileId = GoogleDriveService.uploadFile(
                    accessToken = token,
                    folderId = folderId,
                    file = file,
                    displayName = record.fileName.ifBlank { "${record.title}.${record.format.lowercase()}" },
                    mimeType = record.mimeType,
                )
                repository.updateDocumentFields(
                    record.id,
                    driveFileId = fileId,
                )
                refreshDriveQuotaQuietly(token)
                _statusMessage.value = "Backed up \"${record.title}\" to Google Drive."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Drive single upload failed", e)
                _statusMessage.value = e.localizedMessage ?: "Google Drive upload failed."
            } finally {
                _googleAccountState.update { it.copy(backupBusy = false, statusText = null) }
            }
        }
    }

    fun backupAllDocumentsToDrive(onNeedAuth: () -> Unit) {
        val token = driveAccessToken
        if (token.isNullOrBlank()) {
            onNeedAuth()
            return
        }
        viewModelScope.launch {
            _googleAccountState.update { it.copy(backupBusy = true, statusText = "Preparing Google Drive backup…") }
            try {
                val folderId = GoogleDriveService.ensureDomeXFolder(token, googleAccountStore.readFolderId())
                googleAccountStore.saveFolderId(folderId)

                val docs = repository.observeDocuments().first()
                    .filter { !it.inVault && !it.fileLocked && !it.isBackedUpToDrive }
                if (docs.isEmpty()) {
                    _statusMessage.value = "All eligible documents are already backed up to Google Drive."
                    return@launch
                }

                var uploaded = 0
                for ((idx, doc) in docs.withIndex()) {
                    _googleAccountState.update {
                        it.copy(statusText = "Backing up ${idx + 1} of ${docs.size} to Google Drive…")
                    }
                    val file = localStore.getLocalFile(doc.localFileName)
                    if (!file.exists()) continue
                    try {
                        val fileId = GoogleDriveService.uploadFile(
                            accessToken = token,
                            folderId = folderId,
                            file = file,
                            displayName = doc.fileName.ifBlank { "${doc.title}.${doc.format.lowercase()}" },
                            mimeType = doc.mimeType,
                        )
                        repository.updateDocumentFields(doc.id, driveFileId = fileId)
                        uploaded++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipped Drive upload for ${doc.fileName}", e)
                    }
                }
                refreshDriveQuotaQuietly(token)
                _statusMessage.value = "Backed up $uploaded document${if (uploaded == 1) "" else "s"} to Google Drive."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Drive backup failed", e)
                _statusMessage.value = e.localizedMessage ?: "Google Drive backup failed."
            } finally {
                _googleAccountState.update { it.copy(backupBusy = false, statusText = null) }
            }
        }
    }

    fun restoreFromGoogleDrive(onNeedAuth: () -> Unit) {
        val token = driveAccessToken
        if (token.isNullOrBlank()) {
            onNeedAuth()
            return
        }
        viewModelScope.launch {
            _googleAccountState.update { it.copy(backupBusy = true, statusText = "Checking Google Drive backup…") }
            try {
                val folderId = GoogleDriveService.ensureDomeXFolder(token, googleAccountStore.readFolderId())
                googleAccountStore.saveFolderId(folderId)
                val remoteFiles = GoogleDriveService.listFilesInFolder(token, folderId)
                val existingDocs = repository.observeDocuments().first()
                val existingDriveIds = existingDocs.mapNotNull { it.driveFileId }.toSet()
                val existingKeys = existingDocs.map { docKey(it.fileName, it.sizeBytes) }.toSet()

                val toDownload = remoteFiles.filter { remote ->
                    remote.id !in existingDriveIds && docKey(remote.name, remote.sizeBytes) !in existingKeys
                }
                if (toDownload.isEmpty()) {
                    _statusMessage.value = "Your Library already has all files from Google Drive."
                    return@launch
                }

                var restored = 0
                for ((idx, remote) in toDownload.withIndex()) {
                    _googleAccountState.update {
                        it.copy(statusText = "Restoring ${idx + 1} of ${toDownload.size} from Drive…")
                    }
                    try {
                        val ext = remote.name.substringAfterLast('.', "bin")
                        val (localName, destFile) = localStore.createOutputFile(ext)
                        GoogleDriveService.downloadFile(token, remote.id, destFile)
                        val parsed = UniversalDocumentParser.parseFile(
                            file = destFile,
                            displayTitle = remote.name.substringBeforeLast('.').replace('_', ' ').replace('-', ' '),
                            originalFileName = remote.name,
                            mimeType = remote.mimeType,
                        )
                        repository.saveDocument(
                            DocumentRecord(
                                title = parsed.title,
                                fileName = remote.name,
                                format = parsed.format.name,
                                mimeType = remote.mimeType,
                                sizeBytes = if (remote.sizeBytes > 0L) remote.sizeBytes else destFile.length(),
                                pageCount = parsed.pageCount.toLong(),
                                sectionCount = parsed.sections.size.toLong(),
                                wordCount = parsed.wordCount.toLong(),
                                localFileName = localName,
                                folderName = "Google Drive",
                                folderPath = "Google Drive / ${GoogleDriveService.DOMEX_FOLDER_NAME}",
                                driveFileId = remote.id,
                                storageSource = "DRIVE",
                                excerpt = parsed.fullPlainText.take(220).replace('\n', ' ').trim().ifBlank { null },
                                author = parsed.author,
                            ),
                        )
                        restored++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not restore ${remote.name}", e)
                    }
                }
                refreshDriveQuotaQuietly(token)
                _statusMessage.value = "Restored $restored document${if (restored == 1) "" else "s"} from Google Drive."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Drive restore failed", e)
                _statusMessage.value = e.localizedMessage ?: "Google Drive restore failed."
            } finally {
                _googleAccountState.update { it.copy(backupBusy = false, statusText = null) }
            }
        }
    }

    private suspend fun refreshDriveQuotaQuietly(token: String) {
        try {
            val quota = GoogleDriveService.fetchQuota(token)
            _googleAccountState.update {
                it.copy(
                    storageUsedBytes = quota.usedBytes,
                    storageLimitBytes = quota.limitBytes,
                )
            }
        } catch (_: Exception) {
            // Keep previously fetched quota values on transient error
        }
    }

    fun importAndOpenDocument(uri: Uri, onOpened: (DocumentRecord) -> Unit) {
        viewModelScope.launch {
            _importing.value = true
            try {
                val meta = localStore.importFromUri(uri)
                val file = localStore.getLocalFile(meta.localFileName)
                val parsed = UniversalDocumentParser.parseFile(
                    file = file,
                    displayTitle = meta.originalFileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' '),
                    originalFileName = meta.originalFileName,
                    mimeType = meta.mimeType,
                )
                val folder = when (parsed.format) {
                    DocumentFormat.PDF -> "PDFs"
                    DocumentFormat.DOCX, DocumentFormat.DOC, DocumentFormat.ODT,
                    DocumentFormat.XLSX, DocumentFormat.PPTX -> "Office"
                    DocumentFormat.IMAGE -> "Scans"
                    else -> "General"
                }
                val record = repository.saveDocument(
                    DocumentRecord(
                        title = parsed.title,
                        fileName = meta.originalFileName,
                        format = parsed.format.name,
                        mimeType = meta.mimeType,
                        sizeBytes = meta.sizeBytes,
                        pageCount = parsed.pageCount.toLong(),
                        sectionCount = parsed.sections.size.toLong(),
                        wordCount = parsed.wordCount.toLong(),
                        localFileName = meta.localFileName,
                        favorite = false,
                        encrypted = parsed.encrypted,
                        folderName = folder,
                        excerpt = parsed.fullPlainText.take(260).replace('\n', ' ').trim().ifBlank { null },
                        author = parsed.author,
                    )
                )
                openDocument(record)
                onOpened(record)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "External open failed", e)
                _statusMessage.value = e.localizedMessage ?: "Could not open selected document."
            } finally {
                _importing.value = false
            }
        }
    }

    fun toggleFavorite(record: DocumentRecord) = viewModelScope.launch {
        repository.updateDocumentFields(record.id, favorite = !record.favorite)
    }

    // --- READER SESSION ---
    fun openDocument(record: DocumentRecord) {
        openDocumentInternal(record, overrideFile = null, isTemp = false)
    }

    private fun openDocumentInternal(
        record: DocumentRecord,
        overrideFile: File?,
        isTemp: Boolean,
    ) {
        ttsManager.stop()
        annotationsJob?.cancel()
        qaJob?.cancel()
        versionsJob?.cancel()
        aiJob?.cancel()
        wipeActiveTempFile()
        if (isTemp) activeTempDecryptedFile = overrideFile

        val targetFile = overrideFile ?: localStore.getLocalFile(record.localFileName)

        _readerState.value = ReaderSessionState(
            record = record,
            loading = true,
            showPdfPageView = (record.formatEnum == DocumentFormat.PDF || record.formatEnum == DocumentFormat.IMAGE) && !record.encrypted,
            currentPdfPage = record.lastPageIndex.toInt().coerceAtLeast(0),
            activeReadFilePath = targetFile.absolutePath,
        )

        viewModelScope.launch {
            try {
                if (!targetFile.exists()) {
                    _readerState.update {
                        it.copy(
                            loading = false,
                            error = "Document file is missing on this device. Re-import to continue reading.",
                        )
                    }
                    return@launch
                }
                val ocrCache = localStore.readOcrCache(record.localFileName)
                val parsed = UniversalDocumentParser.parseFile(
                    file = targetFile,
                    displayTitle = record.title,
                    originalFileName = record.fileName,
                    mimeType = record.mimeType,
                    cachedOcrText = ocrCache,
                )
                val defaultToVisualPages =
                    (parsed.format == DocumentFormat.PDF || parsed.format == DocumentFormat.IMAGE) && !parsed.encrypted
                _readerState.update {
                    it.copy(
                        parsed = parsed,
                        loading = false,
                        showPdfPageView = defaultToVisualPages,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to parse document", e)
                _readerState.update {
                    it.copy(loading = false, error = e.localizedMessage ?: "Unable to parse document.")
                }
            }
        }

        annotationsJob = viewModelScope.launch {
            repository.observeAnnotations(record.id)
                .catch { if (it is CancellationException) throw it }
                .collect { _annotations.value = it }
        }

        qaJob = viewModelScope.launch {
            repository.observeQaMessages(record.id)
                .catch { if (it is CancellationException) throw it }
                .collect { _qaMessages.value = it }
        }

        versionsJob = viewModelScope.launch {
            repository.observeVersions(record.id)
                .catch { if (it is CancellationException) throw it }
                .collect { _versions.value = it }
        }
    }

    fun closeReader() {
        ttsManager.stop()
        annotationsJob?.cancel()
        qaJob?.cancel()
        versionsJob?.cancel()
        aiJob?.cancel()
        wipeActiveTempFile()
        localStore.clearPdfCache()
        _annotations.value = emptyList()
        _qaMessages.value = emptyList()
        _versions.value = emptyList()
        _readerState.value = ReaderSessionState()
    }

    fun setPageViewMode(showPages: Boolean) {
        _readerState.update { it.copy(showPdfPageView = showPages) }
    }

    fun togglePdfPageView() {
        _readerState.update { it.copy(showPdfPageView = !it.showPdfPageView) }
    }

    fun getCachedPdfPage(file: File, pageIndex: Int, targetWidth: Int): Bitmap? =
        localStore.getCachedPdfPage(file, pageIndex, targetWidth)

    suspend fun loadPdfPageCached(file: File, pageIndex: Int, targetWidth: Int): Bitmap? =
        localStore.renderPdfFilePageCached(file, pageIndex, targetWidth)

    suspend fun loadScannedImage(file: File): Bitmap? =
        localStore.loadScaledImageBitmapFromFile(file, maxDimension = 2048)

    fun updateVisiblePdfPage(pageIndex: Int) {
        val state = _readerState.value
        val totalPages = state.parsed?.pageCount ?: 1
        val safeIdx = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (state.currentPdfPage == safeIdx) return
        _readerState.update { it.copy(currentPdfPage = safeIdx) }
        state.record?.let { rec ->
            val pct = (((safeIdx + 1).toFloat() / totalPages.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
            viewModelScope.launch {
                repository.updateProgress(rec.id, pct, rec.lastSectionIndex.toInt(), safeIdx)
            }
        }
    }

    fun loadPdfPage(localFileName: String, pageIndex: Int) {
        val state = _readerState.value
        val totalPages = state.parsed?.pageCount ?: 1
        val safeIdx = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        _readerState.update { it.copy(pdfRendering = true, currentPdfPage = safeIdx) }
        viewModelScope.launch {
            val file = state.activeReadFilePath?.let { File(it) } ?: localStore.getLocalFile(localFileName)
            val bitmap = localStore.renderPdfFilePageCached(file, safeIdx, 1440)
            _readerState.update { it.copy(currentPdfBitmap = bitmap, pdfRendering = false) }
            _readerState.value.record?.let { rec ->
                val pct = (((safeIdx + 1).toFloat() / totalPages.coerceAtLeast(1)) * 100).toInt()
                repository.updateProgress(rec.id, pct, rec.lastSectionIndex.toInt(), safeIdx)
            }
        }
    }

    fun saveReadingProgress(sectionIndex: Int) {
        val rec = _readerState.value.record ?: return
        val total = _readerState.value.parsed?.sections?.size ?: 1
        val pct = (((sectionIndex + 1).toFloat() / total.coerceAtLeast(1)) * 100).toInt().coerceIn(0, 100)
        viewModelScope.launch {
            repository.updateProgress(rec.id, pct, sectionIndex, _readerState.value.currentPdfPage)
        }
    }

    // --- DOME-X TOOLKIT (iLovePDF-style on-device operations) ---
    private suspend fun registerToolkitPdfOutput(
        title: String,
        fileName: String,
        localFileName: String,
        file: File,
        note: String,
        sourceDocId: String? = null,
    ): DocumentRecord {
        val parsed = UniversalDocumentParser.parseFile(file, title, fileName, "application/pdf")
        val record = repository.saveDocument(
            DocumentRecord(
                title = title,
                fileName = fileName,
                format = DocumentFormat.PDF.name,
                mimeType = "application/pdf",
                sizeBytes = file.length(),
                pageCount = parsed.pageCount.toLong(),
                sectionCount = parsed.sections.size.toLong(),
                wordCount = parsed.wordCount.toLong(),
                localFileName = localFileName,
                folderName = "Toolkit",
                excerpt = note,
                author = "DomeX Toolkit",
            )
        )
        if (sourceDocId != null) {
            repository.addVersionSnapshot(sourceDocId, title, SnapshotKind.TOOLKIT, note)
        }
        return record
    }

    fun runMergePdfs(docs: List<DocumentRecord>) {
        if (docs.size < 2) {
            _statusMessage.value = "Select at least 2 unencrypted PDFs to merge."
            return
        }
        viewModelScope.launch {
            _busyTask.value = "Merging ${docs.size} PDFs…"
            try {
                val files = docs.map { localStore.getLocalFile(it.localFileName) }
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.mergePdfs(files, outFile)
                registerToolkitPdfOutput(
                    title = "Merged (${docs.size} PDFs)",
                    fileName = "domex_merged_${System.currentTimeMillis() % 10000}.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Merged ${docs.size} PDFs into $pages pages on device.",
                )
                _statusMessage.value = "Merged ${docs.size} PDFs ($pages pages) saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Merge failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runSplitPdf(doc: DocumentRecord, pageSpec: String) {
        viewModelScope.launch {
            _busyTask.value = "Extracting pages…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.splitPdf(source, pageSpec, outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (Pages $pageSpec)",
                    fileName = "${doc.title.take(18)}_split.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Extracted $pages page(s) using range \"$pageSpec\".",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Extracted $pages page(s) saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Split failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runRotatePdf(doc: DocumentRecord, degrees: Int) {
        viewModelScope.launch {
            _busyTask.value = "Rotating PDF ${degrees}°…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.rotatePdf(source, degrees, outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (Rotated ${degrees}°)",
                    fileName = "${doc.title.take(18)}_rot${degrees}.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Rotated $pages page(s) by $degrees° clockwise.",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Rotated PDF ($pages pages) saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Rotate failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runCompressPdf(doc: DocumentRecord, quality: Int) {
        viewModelScope.launch {
            _busyTask.value = "Compressing PDF…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val res = PdfToolkitEngine.compressPdf(source, quality = quality, targetWidth = if (quality < 55) 680 else 860, outFile = outFile)
                val pct = if (res.originalBytes > 0) {
                    (((res.originalBytes - res.compressedBytes).toFloat() / res.originalBytes) * 100).toInt()
                } else 0
                val summary = "Compressed ${res.pageCount}p (${if (pct > 0) "-$pct%" else "optimized"})"
                registerToolkitPdfOutput(
                    title = "${doc.title} (Compressed)",
                    fileName = "${doc.title.take(18)}_compressed.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = summary,
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "$summary — saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Compression failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runStampPdf(
        doc: DocumentRecord,
        watermark: String?,
        header: String?,
        footer: String?,
        addPageNumbers: Boolean,
    ) {
        viewModelScope.launch {
            _busyTask.value = "Applying watermark & stamps…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.stampPdf(source, watermark, header, footer, addPageNumbers, outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (Stamped)",
                    fileName = "${doc.title.take(18)}_stamped.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Applied DomeX watermark/page numbering on $pages page(s).",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Stamped PDF ($pages pages) saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Stamp failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runSignPdf(doc: DocumentRecord, pageNumber: Int, signatureBitmap: Bitmap) {
        viewModelScope.launch {
            _busyTask.value = "Embedding signature…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.signPdf(source, (pageNumber - 1).coerceAtLeast(0), signatureBitmap, outFile = outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (Signed)",
                    fileName = "${doc.title.take(18)}_signed.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Signed page $pageNumber ($pages total) with hand-drawn signature.",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Signed PDF saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Sign PDF failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runRedactPdf(doc: DocumentRecord, pageNumber: Int, topFraction: Float, heightFraction: Float) {
        viewModelScope.launch {
            _busyTask.value = "Permanently redacting page $pageNumber…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.redactPdf(source, (pageNumber - 1).coerceAtLeast(0), topFraction, heightFraction, outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (Redacted)",
                    fileName = "${doc.title.take(18)}_redacted.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Flattened permanent black-box redaction on page $pageNumber ($pages total).",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Redacted PDF saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Redaction failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun unlockPdfToLibrary(doc: DocumentRecord, password: String) {
        viewModelScope.launch {
            _busyTask.value = "Unlocking PDF…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                when (val res = PdfToolkitEngine.unlockPdf(source, password, outFile)) {
                    is UnlockPdfResult.Success -> {
                        registerToolkitPdfOutput(
                            title = "${doc.title} (Unlocked)",
                            fileName = "${doc.title.take(20)}_unlocked.pdf",
                            localFileName = localName,
                            file = outFile,
                            note = "Removed password protection (${res.pageCount} page(s)).",
                            sourceDocId = doc.id,
                        )
                        _statusMessage.value = "Unlocked PDF saved to Library."
                    }
                    is UnlockPdfResult.WrongPassword -> {
                        _statusMessage.value = "Incorrect PDF password."
                    }
                    is UnlockPdfResult.Error -> {
                        _statusMessage.value = res.message
                    }
                }
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun repairPdfToLibrary(doc: DocumentRecord) {
        viewModelScope.launch {
            _busyTask.value = "Repairing PDF structure…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.repairPdf(source, outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (Repaired)",
                    fileName = "${doc.title.take(20)}_repaired.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Rebuilt PDF cross-reference table ($pages page(s)).",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Repaired PDF ($pages pages) saved to Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "PDF repair failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runImagesToPdf(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _busyTask.value = "Converting ${uris.size} image(s) to PDF…"
            val temps = mutableListOf<File>()
            try {
                uris.forEach { uri ->
                    temps.add(localStore.copyUriToTemp(uri, "img"))
                }
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.imagesToPdf(temps, outFile)
                registerToolkitPdfOutput(
                    title = "Scanned Images ($pages p)",
                    fileName = "domex_images_${System.currentTimeMillis() % 10000}.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Converted $pages image(s) into a single PDF.",
                )
                _statusMessage.value = "Created $pages-page PDF in Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Images to PDF failed."
            } finally {
                temps.forEach { it.delete() }
                _busyTask.value = null
            }
        }
    }

    fun runConvertDocToPdf(doc: DocumentRecord) {
        viewModelScope.launch {
            _busyTask.value = "Converting ${doc.format} → PDF…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val ocr = localStore.readOcrCache(doc.localFileName)
                val parsed = UniversalDocumentParser.parseFile(source, doc.title, doc.fileName, doc.mimeType, ocr)
                val (localName, outFile) = localStore.createOutputFile("pdf")
                val pages = PdfToolkitEngine.textToPdf(parsed.title, parsed.sections, outFile)
                registerToolkitPdfOutput(
                    title = "${doc.title} (PDF)",
                    fileName = "${doc.title.take(20)}.pdf",
                    localFileName = localName,
                    file = outFile,
                    note = "Converted from ${doc.format} to $pages-page PDF locally.",
                    sourceDocId = doc.id,
                )
                _statusMessage.value = "Converted to $pages-page PDF in Library."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "PDF conversion failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runPdfToImagesZip(doc: DocumentRecord, onZipReady: (File, String) -> Unit) {
        viewModelScope.launch {
            _busyTask.value = "Rendering PDF pages to JPG ZIP…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val zipFile = localStore.createTempDecryptedFile("zip")
                val count = PdfToolkitEngine.pdfToImagesZip(source, zipFile)
                _statusMessage.value = "Rendered $count JPG pages — choose where to save ZIP."
                onZipReady(zipFile, "${doc.title.replace(Regex("[^a-zA-Z0-9]+"), "_").take(20)}_pages.zip")
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "PDF to JPG failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runExportDocAsHtml(doc: DocumentRecord, onReady: (String, String) -> Unit) {
        viewModelScope.launch {
            _busyTask.value = "Converting ${doc.format} → HTML…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val ocr = localStore.readOcrCache(doc.localFileName)
                val parsed = UniversalDocumentParser.parseFile(source, doc.title, doc.fileName, doc.mimeType, ocr)
                val html = PdfToolkitEngine.exportDocumentAsHtml(parsed)
                onReady(html, "${doc.title.replace(Regex("[^a-zA-Z0-9]+"), "_").take(20)}.html")
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "HTML conversion failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runExportDocAsTxt(doc: DocumentRecord, onReady: (String, String) -> Unit) {
        viewModelScope.launch {
            _busyTask.value = "Extracting plain text…"
            try {
                val source = localStore.getLocalFile(doc.localFileName)
                val ocr = localStore.readOcrCache(doc.localFileName)
                val parsed = UniversalDocumentParser.parseFile(source, doc.title, doc.fileName, doc.mimeType, ocr)
                onReady(parsed.fullPlainText, "${doc.title.replace(Regex("[^a-zA-Z0-9]+"), "_").take(20)}.txt")
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Text extraction failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    fun runBatchZip(docs: List<DocumentRecord>, onZipReady: (File, String) -> Unit) {
        if (docs.isEmpty()) {
            _statusMessage.value = "Select documents for batch ZIP export."
            return
        }
        viewModelScope.launch {
            _busyTask.value = "Creating batch ZIP (${docs.size} files)…"
            try {
                val zipFile = localStore.createTempDecryptedFile("zip")
                val entries = docs.map { it.fileName to localStore.getLocalFile(it.localFileName) }
                val count = PdfToolkitEngine.createBatchZip(entries, zipFile)
                _statusMessage.value = "Packaged $count file(s) — choose save location."
                onZipReady(zipFile, "domex_batch_${System.currentTimeMillis() % 10000}.zip")
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "ZIP export failed."
            } finally {
                _busyTask.value = null
            }
        }
    }

    // --- SEARCH (PLAIN + REGEX) ---
    fun updateSearch(query: String, regexMode: Boolean = _readerState.value.regexMode) {
        val sections = _readerState.value.parsed?.sections.orEmpty()
        val matches = if (query.isBlank()) {
            emptyList()
        } else {
            try {
                val matcher = if (regexMode) Regex(query, RegexOption.IGNORE_CASE) else null
                sections.mapNotNull { sec ->
                    val haystack = if (sec.tableRows.isNotEmpty()) {
                        sec.tableRows.joinToString(" ") { it.joinToString(" ") }
                    } else sec.text
                    val hit = if (matcher != null) matcher.containsMatchIn(haystack)
                    else haystack.contains(query, ignoreCase = true)
                    if (hit) sec.index else null
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        _readerState.update {
            it.copy(
                searchQuery = query,
                regexMode = regexMode,
                searchMatches = matches,
                activeMatchPos = 0,
            )
        }
    }

    fun stepSearchMatch(delta: Int): Int? {
        val matches = _readerState.value.searchMatches
        if (matches.isEmpty()) return null
        val next = (_readerState.value.activeMatchPos + delta + matches.size) % matches.size
        _readerState.update { it.copy(activeMatchPos = next) }
        return matches[next]
    }

    // --- TTS ---
    fun toggleSpeakDocument(startSectionIndex: Int = 0) {
        if (ttsManager.state.value.speaking) {
            ttsManager.stop()
            return
        }
        val sections = _readerState.value.parsed?.sections.orEmpty()
        val items = sections.map { sec ->
            val spoken = if (sec.tableRows.isNotEmpty()) {
                "Table: " + sec.tableRows.take(6).joinToString(". ") { it.joinToString(", ") }
            } else {
                sec.text
            }
            sec.index to spoken
        }
        val startPos = items.indexOfFirst { it.first >= startSectionIndex }.coerceAtLeast(0)
        ttsManager.setSpeed(preferences.value.ttsSpeedPct / 100f)
        ttsManager.setLanguage(preferences.value.ttsLanguage)
        ttsManager.speakSections(items, startPos)
    }

    fun exportAudioWav(): File? {
        val parsed = _readerState.value.parsed ?: return null
        return ttsManager.exportToWav(
            text = parsed.fullPlainText,
            fileName = parsed.title.replace(Regex("[^a-zA-Z0-9]+"), "_").take(24),
        )
    }

    // --- ANNOTATIONS ---
    fun addAnnotation(
        kind: AnnotationKind,
        selectedText: String,
        noteText: String?,
        colorHex: String,
        sectionIndex: Int,
        pageNumber: Int,
    ) {
        val rec = _readerState.value.record ?: return
        viewModelScope.launch {
            repository.addAnnotation(rec.id, kind, selectedText, noteText, colorHex, sectionIndex, pageNumber)
            _statusMessage.value = "${kind.label} saved locally."
        }
    }

    fun deleteAnnotation(annotationId: String) = viewModelScope.launch {
        repository.deleteAnnotation(annotationId)
    }

    // --- AI: SUMMARY, TRANSLATION, Q&A, ENTITIES, OCR ---
    fun runSummary(length: SummaryLength) {
        if (!ensureAiConsent()) return
        val state = _readerState.value
        val rec = state.record ?: return
        val text = state.parsed?.fullPlainText ?: return

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _readerState.update { it.copy(summaryState = AiTaskState.Running(length.label)) }
            try {
                var finalResult = ""
                aiService.summarizeStream(rec.title, text, length).collect { partial ->
                    finalResult = partial
                    _readerState.update { it.copy(summaryState = AiTaskState.Running(length.label, partial)) }
                }
                _readerState.update { it.copy(summaryState = AiTaskState.Done(length.label, finalResult)) }
                when (length) {
                    SummaryLength.SHORT -> repository.updateDocumentFields(rec.id, summaryShort = finalResult)
                    SummaryLength.MEDIUM -> repository.updateDocumentFields(rec.id, summaryMedium = finalResult)
                    SummaryLength.DETAILED -> repository.updateDocumentFields(rec.id, summaryDetailed = finalResult)
                }
                repository.addVersionSnapshot(rec.id, "${length.label} Summary", SnapshotKind.SUMMARY, finalResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _readerState.update { it.copy(summaryState = AiTaskState.Error(e.localizedMessage ?: "Summary failed.")) }
            }
        }
    }

    fun runTranslation(language: String) {
        if (!ensureAiConsent()) return
        val state = _readerState.value
        val rec = state.record ?: return
        val text = state.parsed?.fullPlainText ?: return

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _readerState.update { it.copy(translatedLanguage = language, translationState = AiTaskState.Running(language)) }
            try {
                var finalResult = ""
                aiService.translateStream(rec.title, text, language).collect { partial ->
                    finalResult = partial
                    _readerState.update { it.copy(translationState = AiTaskState.Running(language, partial)) }
                }
                _readerState.update { it.copy(translationState = AiTaskState.Done(language, finalResult)) }
                repository.addVersionSnapshot(rec.id, "Translation ($language)", SnapshotKind.TRANSLATION, finalResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _readerState.update { it.copy(translationState = AiTaskState.Error(e.localizedMessage ?: "Translation failed.")) }
            }
        }
    }

    fun askQuestion(question: String) {
        if (question.isBlank() || !ensureAiConsent()) return
        val state = _readerState.value
        val rec = state.record ?: return
        val sections = state.parsed?.sections ?: return

        viewModelScope.launch {
            _readerState.update { it.copy(qaBusy = true, qaError = null) }
            try {
                repository.addQaMessage(rec.id, QaRole.USER, question)
                val result = aiService.askWithCitations(rec.title, question, sections)
                repository.addQaMessage(rec.id, QaRole.ASSISTANT, result.answer, result.citations)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _readerState.update { it.copy(qaError = e.localizedMessage ?: "Unable to answer right now.") }
            } finally {
                _readerState.update { it.copy(qaBusy = false) }
            }
        }
    }

    fun extractEntities() {
        if (!ensureAiConsent()) return
        val state = _readerState.value
        val rec = state.record ?: return
        val text = state.parsed?.fullPlainText ?: return

        viewModelScope.launch {
            _readerState.update { it.copy(entitiesBusy = true, entitiesError = null) }
            try {
                val res = aiService.extractEntities(rec.title, text)
                _readerState.update { it.copy(entities = res, entitiesBusy = false) }
                val combined = (res.people + res.organizations + res.concepts).distinct().take(40)
                repository.updateDocumentFields(rec.id, extractedEntities = combined)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _readerState.update { it.copy(entitiesBusy = false, entitiesError = e.localizedMessage ?: "Entity extraction failed.") }
            }
        }
    }

    fun runOcr(allPages: Boolean = false) {
        val state = _readerState.value
        val rec = state.record ?: return
        viewModelScope.launch {
            _readerState.update { it.copy(ocrBusy = true, ocrError = null) }
            try {
                val file = state.activeReadFilePath?.let { File(it) } ?: localStore.getLocalFile(rec.localFileName)
                val useAiFirst = preferences.value.cloudAiConsent && !allPages
                var usedEngineLabel = "offline ML Kit"

                val markdown: String = when {
                    rec.formatEnum == DocumentFormat.PDF && allPages -> {
                        val totalPages = (state.parsed?.pageCount ?: 1).coerceIn(1, 8)
                        buildString {
                            for (pageIdx in 0 until totalPages) {
                                val bmp = localStore.renderPdfFilePage(file, pageIdx, 1400) ?: continue
                                val pageText = try {
                                    OnDeviceOcrEngine.recognizeBitmap(bmp)
                                } finally {
                                    bmp.recycle()
                                }
                                if (pageText.isNotBlank()) {
                                    appendLine("## Page ${pageIdx + 1}")
                                    appendLine()
                                    appendLine(pageText)
                                    appendLine()
                                }
                            }
                        }.trim()
                    }
                    else -> {
                        val bitmap = when (rec.formatEnum) {
                            DocumentFormat.IMAGE -> localStore.loadScaledImageBitmapFromFile(file)
                            DocumentFormat.PDF -> localStore.renderPdfFilePage(file, state.currentPdfPage, 1400)
                            else -> null
                        } ?: throw IllegalStateException("Could not render image for OCR.")

                        try {
                            if (useAiFirst) {
                                try {
                                    val aiResult = aiService.runOcrOnBitmap(bitmap, rec.formatEnum.label.lowercase())
                                    if (aiResult.isNotBlank()) {
                                        usedEngineLabel = "AI Vision"
                                        aiResult
                                    } else {
                                        OnDeviceOcrEngine.recognizeBitmap(bitmap)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.w(TAG, "AI Vision OCR unavailable, falling back to offline ML Kit", e)
                                    OnDeviceOcrEngine.recognizeBitmap(bitmap)
                                }
                            } else {
                                OnDeviceOcrEngine.recognizeBitmap(bitmap)
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }

                if (markdown.isBlank()) {
                    _readerState.update {
                        it.copy(ocrBusy = false, ocrError = "No readable text detected on this page.")
                    }
                    return@launch
                }

                localStore.writeOcrCache(rec.localFileName, markdown)
                val reparsed = UniversalDocumentParser.parseFile(
                    file = file,
                    displayTitle = rec.title,
                    originalFileName = rec.fileName,
                    mimeType = rec.mimeType,
                    cachedOcrText = markdown,
                )
                _readerState.update {
                    it.copy(parsed = reparsed, ocrBusy = false, ocrError = null, showPdfPageView = false)
                }
                repository.updateDocumentFields(
                    docId = rec.id,
                    sectionCount = reparsed.sections.size.toLong(),
                    wordCount = reparsed.wordCount.toLong(),
                    excerpt = markdown.take(260).replace('\n', ' '),
                )
                val snapshotLabel = if (allPages) "OCR All Pages" else "OCR Page ${state.currentPdfPage + 1}"
                repository.addVersionSnapshot(rec.id, snapshotLabel, SnapshotKind.OCR, markdown)
                _statusMessage.value = "OCR complete ($usedEngineLabel) — text is now searchable."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "OCR failed", e)
                _readerState.update { it.copy(ocrBusy = false, ocrError = e.localizedMessage ?: "OCR failed.") }
            }
        }
    }

    // --- COMPARISON ---
    fun selectCompareDoc(slot: Int, record: DocumentRecord) {
        viewModelScope.launch {
            try {
                val file = localStore.getLocalFile(record.localFileName)
                val ocr = localStore.readOcrCache(record.localFileName)
                val parsed = UniversalDocumentParser.parseFile(file, record.title, record.fileName, record.mimeType, ocr)
                if (slot == 0) _compareDocA.value = parsed else _compareDocB.value = parsed
                _compareAiState.value = AiTaskState.Idle
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Unable to open document for comparison."
            }
        }
    }

    fun runAiComparison() {
        if (!ensureAiConsent()) return
        val docA = _compareDocA.value ?: return
        val docB = _compareDocB.value ?: return
        viewModelScope.launch {
            _compareAiState.value = AiTaskState.Running("Comparing")
            try {
                var finalResult = ""
                aiService.compareDocumentsStream(docA.title, docA.fullPlainText, docB.title, docB.fullPlainText)
                    .collect { partial ->
                        finalResult = partial
                        _compareAiState.value = AiTaskState.Running("Comparing", partial)
                    }
                _compareAiState.value = AiTaskState.Done("Comparison", finalResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _compareAiState.value = AiTaskState.Error(e.localizedMessage ?: "Comparison failed.")
            }
        }
    }

    // --- EXPORTS ---
    fun buildAnnotatedMarkdownExport(): String {
        val state = _readerState.value
        val rec = state.record ?: return ""
        val anns = _annotations.value
        return buildString {
            appendLine("# ${rec.title} — DomeX Annotated Export")
            appendLine()
            appendLine("Format: ${rec.format} | Words: ${state.parsed?.wordCount ?: rec.wordCount}")
            appendLine()
            val summary = (state.summaryState as? AiTaskState.Done)?.text ?: rec.summaryMedium ?: rec.summaryShort
            if (!summary.isNullOrBlank()) {
                appendLine("## Summary")
                appendLine(summary)
                appendLine()
            }
            if (anns.isNotEmpty()) {
                appendLine("## Highlights, Notes & Bookmarks (${anns.size})")
                anns.forEach { ann ->
                    appendLine("- **${ann.kindEnum.label}** (Section ${ann.sectionIndex + 1}, Page ${ann.pageNumber})")
                    if (ann.selectedText.isNotBlank()) appendLine("  > ${ann.selectedText}")
                    if (!ann.noteText.isNullOrBlank()) appendLine("  Note: ${ann.noteText}")
                }
                appendLine()
            }
            appendLine("## Extracted Content")
            appendLine(state.parsed?.fullPlainText.orEmpty())
        }
    }

    fun writeExportToUri(uri: Uri, content: String) = viewModelScope.launch {
        try {
            localStore.writeExportText(uri, content)
            _readerState.value.record?.let { rec ->
                repository.addVersionSnapshot(rec.id, "Exported Copy", SnapshotKind.ANNOTATION_EXPORT, content.take(1500))
            }
            _statusMessage.value = "Export saved successfully."
        } catch (e: Exception) {
            _statusMessage.value = e.localizedMessage ?: "Failed to save export."
        }
    }

    fun writeExportFileToUri(uri: Uri, source: File, deleteAfter: Boolean = true) = viewModelScope.launch {
        try {
            localStore.writeExportFile(uri, source)
            _statusMessage.value = "File exported successfully."
        } catch (e: Exception) {
            _statusMessage.value = e.localizedMessage ?: "Failed to export file."
        } finally {
            if (deleteAfter && source.exists()) source.delete()
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsManager.release()
        localStore.wipeTempFiles()
    }
}

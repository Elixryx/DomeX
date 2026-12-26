package com.elixryx.domex

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import com.elixryx.domex.data.cloud.GoogleDriveService
import com.elixryx.domex.ui.components.formatFileSize
import com.elixryx.domex.ui.components.MonoMetaLabel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import com.elixryx.domex.ui.components.AmbientGlassBackdrop
import com.elixryx.domex.ui.components.glassHeaderColor
import com.elixryx.domex.ui.theme.AccentLime
import com.elixryx.domex.ui.theme.HomeRustAccent
import com.elixryx.domex.ui.theme.OnAccentLime
import com.elixryx.domex.ui.theme.OnHomeRustAccent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.elixryx.domex.core.DefaultReaderHelper
import com.elixryx.domex.core.configureAppCheck
import com.elixryx.domex.data.ai.DocumentAiService
import com.elixryx.domex.data.local.DomeXDatabase
import com.elixryx.domex.data.local.DomeXRepository
import com.elixryx.domex.data.local.LocalDocumentStore
import com.elixryx.domex.data.model.UiState
import com.elixryx.domex.data.security.BiometricStatus
import com.elixryx.domex.data.security.SecurityVaultManager
import com.elixryx.domex.data.tts.TtsManager
import com.elixryx.domex.ui.FolioViewModel
import com.elixryx.domex.ui.screens.CompareScreen
import com.elixryx.domex.ui.screens.LibraryScreen
import com.elixryx.domex.ui.screens.LockOverlayScreen
import com.elixryx.domex.ui.screens.ReaderScreen
import com.elixryx.domex.ui.screens.SecurityScreen
import com.elixryx.domex.ui.screens.SettingsScreen
import com.elixryx.domex.ui.screens.ToolsScreen
import com.elixryx.domex.ui.theme.FolioTheme
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class DomeXTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    LIBRARY("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    TOOLS("Tools", Icons.Rounded.Build, Icons.Outlined.Build),
    SECURITY("Security", Icons.Rounded.Shield, Icons.Outlined.Shield),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
    private val incomingDocumentUri = MutableStateFlow<Uri?>(null)
    private val pendingUpdateInfo = MutableStateFlow<UpdateInfo?>(null)
    private var activeUpdateDownloadId: Long = -1L

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            lifecycleScope.launch(Dispatchers.IO) {
                UpdateChecker.checkForUpdateAndNotify(applicationContext)
            }
        }
    }

    private val updateDownloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (completedId == -1L || completedId != activeUpdateDownloadId) return
            activeUpdateDownloadId = -1L
            installDownloadedUpdate(completedId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Apache PDFBox-Android resources for offline PDF unlock, repair, and text extraction
        PDFBoxResourceLoader.init(applicationContext)

        // Step 1: Configure App Check before Compose UI, ViewModels, or Firebase AI calls
        configureAppCheck(this, intent)

        UpdateChecker.ensureNotificationChannel(applicationContext)
        ContextCompat.registerReceiver(
            this,
            updateDownloadReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED,
        )

        handleDocumentIntent(intent)
        handleUpdateIntent(intent)

        // Request notification permission on Android 13+ on first start if not granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Background GitHub Releases update check once per app start (non-blocking)
        if (savedInstanceState == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                UpdateChecker.checkForUpdateAndNotify(applicationContext)
            }
        }

        enableEdgeToEdge()
        setContent {
            DomeXApp(
                incomingUriFlow = incomingDocumentUri,
                onConsumeIncomingUri = { incomingDocumentUri.value = null },
                pendingUpdateFlow = pendingUpdateInfo,
                onDismissUpdate = { pendingUpdateInfo.value = null },
                onStartUpdate = ::startUpdateOrRequestPermission,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDocumentIntent(intent)
        handleUpdateIntent(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(updateDownloadReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered
        }
    }

    private fun handleDocumentIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        if (uri != null) {
            incomingDocumentUri.value = uri
        }
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent == null) return
        val shouldShow = intent.getBooleanExtra(UpdateChecker.EXTRA_SHOW_UPDATE_DIALOG, false)
        if (!shouldShow) return
        val version = intent.getStringExtra(UpdateChecker.EXTRA_UPDATE_VERSION).orEmpty().trim()
        val changelog = intent.getStringExtra(UpdateChecker.EXTRA_UPDATE_CHANGELOG).orEmpty().trim()
            .ifBlank { "A newer version of DomeX is ready to install." }
        val apkUrl = intent.getStringExtra(UpdateChecker.EXTRA_UPDATE_APK_URL).orEmpty().trim()
        if (version.isNotBlank() && UpdateChecker.isTrustedUpdateUrl(apkUrl)) {
            pendingUpdateInfo.value = UpdateInfo(
                version = version,
                changelog = changelog,
                apkUrl = apkUrl,
            )
        }
        intent.removeExtra(UpdateChecker.EXTRA_SHOW_UPDATE_DIALOG)
    }

    private fun startUpdateOrRequestPermission(info: UpdateInfo) {
        if (!UpdateChecker.isTrustedUpdateUrl(info.apkUrl)) {
            Toast.makeText(this, "Invalid update download URL.", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName"),
            )
            startActivity(settingsIntent)
            Toast.makeText(this, "Allow DomeX to install updates, then tap Update Now again.", Toast.LENGTH_LONG).show()
            return
        }
        enqueueUpdateDownload(info)
    }

    private fun enqueueUpdateDownload(info: UpdateInfo) {
        try {
            val downloadsDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: run {
                    Toast.makeText(this, "Downloads directory unavailable.", Toast.LENGTH_SHORT).show()
                    return
                }
            downloadsDir.mkdirs()
            val targetFile = File(downloadsDir, UPDATE_APK_FILE_NAME)
            if (targetFile.exists()) {
                targetFile.delete()
            }

            val downloadManager = getSystemService(DownloadManager::class.java)
                ?: run {
                    Toast.makeText(this, "DownloadManager unavailable.", Toast.LENGTH_SHORT).show()
                    return
                }
            val request = DownloadManager.Request(Uri.parse(info.apkUrl))
                .setTitle("DomeX ${info.version}")
                .setDescription("Downloading DomeX update…")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, UPDATE_APK_FILE_NAME)

            activeUpdateDownloadId = downloadManager.enqueue(request)
            pendingUpdateInfo.value = null
            Toast.makeText(this, "Downloading DomeX ${info.version}…", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not start update download: ${e.message ?: "unknown error"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun installDownloadedUpdate(downloadId: Long) {
        val downloadManager = getSystemService(DownloadManager::class.java) ?: return
        val query = DownloadManager.Query().setFilterById(downloadId)
        val success = downloadManager.query(query)?.use { cursor ->
            cursor.moveToFirst() &&
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL
        } ?: false
        if (!success) {
            Toast.makeText(this, "Update download failed.", Toast.LENGTH_SHORT).show()
            return
        }

        val downloadsDir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
        val apkFile = File(downloadsDir, UPDATE_APK_FILE_NAME)
        val canonicalBase = downloadsDir.canonicalPath + File.separator
        if (!apkFile.exists() || !apkFile.canonicalPath.startsWith(canonicalBase)) {
            Toast.makeText(this, "Downloaded update file not found.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val apkUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(installIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to launch installer: ${e.message ?: "unknown error"}", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val UPDATE_APK_FILE_NAME = "DomeX-update.apk"
    }
}

@Composable
private fun DomeXApp(
    incomingUriFlow: MutableStateFlow<Uri?>,
    onConsumeIncomingUri: () -> Unit,
    pendingUpdateFlow: MutableStateFlow<UpdateInfo?>,
    onDismissUpdate: () -> Unit,
    onStartUpdate: (UpdateInfo) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: FolioViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = DomeXDatabase.getInstance(app)
                FolioViewModel(
                    repository = DomeXRepository(db.dao()),
                    localStore = LocalDocumentStore(app),
                    aiService = DocumentAiService(),
                    ttsManager = TtsManager(app),
                    securityManager = SecurityVaultManager(app),
                )
            }
        },
    )

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val docsState by viewModel.documentsState.collectAsStateWithLifecycle()
    val appLocked by viewModel.appLocked.collectAsStateWithLifecycle()
    val lockError by viewModel.lockError.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val annotations by viewModel.annotations.collectAsStateWithLifecycle()
    val qaMessages by viewModel.qaMessages.collectAsStateWithLifecycle()
    val versions by viewModel.versions.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val scanningFolders by viewModel.scanningFolders.collectAsStateWithLifecycle()
    val scanStatusText by viewModel.scanStatusText.collectAsStateWithLifecycle()
    val googleAccountState by viewModel.googleAccountState.collectAsStateWithLifecycle()
    val busyTask by viewModel.busyTask.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val compareDocA by viewModel.compareDocA.collectAsStateWithLifecycle()
    val compareDocB by viewModel.compareDocB.collectAsStateWithLifecycle()
    val compareAiState by viewModel.compareAiState.collectAsStateWithLifecycle()
    val incomingUri by incomingUriFlow.collectAsStateWithLifecycle()
    val pendingUpdate by pendingUpdateFlow.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(DomeXTab.LIBRARY) }
    var inReader by rememberSaveable { mutableStateOf(false) }
    var inCompare by rememberSaveable { mutableStateOf(false) }

    // Track default reader & storage access status
    var isDefaultReader by remember { mutableStateOf(DefaultReaderHelper.isDefaultDocumentReader(context)) }
    var hasAllFilesAccess by remember { mutableStateOf(viewModel.folderScanner.hasAllFilesAccess()) }
    var hasSavedFolder by remember { mutableStateOf(viewModel.folderScanner.hasValidSavedFolder()) }
    var showFolderAccessDialog by rememberSaveable { mutableStateOf(false) }
    var showGoogleDriveDialog by rememberSaveable { mutableStateOf(false) }

    var pendingExportText by remember { mutableStateOf("") }
    var pendingExportFile by remember { mutableStateOf<File?>(null) }

    val allDocs = (docsState as? UiState.Success)?.data.orEmpty()
    val vaultDocs = remember(allDocs) { allDocs.filter { it.inVault } }
    val hasPinSet = viewModel.securityManager.hasAppPinSet()
    var biometricStatus by remember { mutableStateOf(viewModel.securityManager.getBiometricStatus()) }
    val biometricAvailable = biometricStatus == BiometricStatus.READY
    val hasAnyLock = hasPinSet || (prefs.biometricEnabled && biometricAvailable)

    // Open incoming document intents directly in the DomeX Reader
    LaunchedEffect(incomingUri) {
        val uri = incomingUri ?: return@LaunchedEffect
        onConsumeIncomingUri()
        viewModel.importAndOpenDocument(uri) {
            inCompare = false
            inReader = true
        }
    }

    // Auto-lock & default reader check on lifecycle transitions
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppResumed()
                    isDefaultReader = DefaultReaderHelper.isDefaultDocumentReader(context)
                    val grantedNow = viewModel.folderScanner.hasAllFilesAccess()
                    val newlyGranted = grantedNow && !hasAllFilesAccess
                    hasAllFilesAccess = grantedNow
                    hasSavedFolder = viewModel.folderScanner.hasValidSavedFolder()
                    biometricStatus = viewModel.securityManager.getBiometricStatus()
                    if (newlyGranted) {
                        viewModel.scanDeviceStorageFolders(force = true)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // FLAG_SECURE screenshot blocking on lock screen, Security tab, and encrypted/vault files
    val shouldProtectScreen = prefs.screenshotBlockingEnabled && (
        appLocked ||
            currentTab == DomeXTab.SECURITY ||
            (inReader && readerState.record?.let { it.fileLocked || it.inVault } == true)
        )
    DisposableEffect(activity, shouldProtectScreen) {
        val window = activity?.window
        if (shouldProtectScreen) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // SAF batch document import (zero broad storage permissions)
    val openDocsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importDocuments(uris)
    }

    // Play-Policy-compliant SAF folder access fallback (Android 7-10 or single-folder choice)
    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Provider may not support persistable grants; still scan for this session
            }
            viewModel.folderScanner.addSavedTreeUri(treeUri)
            hasSavedFolder = true
            viewModel.scanAndImportFolder(treeUri)
        }
    }

    // All-Files Access Settings screen launcher (Android 11+ auto-detect device folders in-place)
    val allFilesSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        val granted = viewModel.folderScanner.hasAllFilesAccess()
        hasAllFilesAccess = granted
        hasSavedFolder = viewModel.folderScanner.hasValidSavedFolder()
        if (granted) {
            viewModel.scanDeviceStorageFolders(force = true)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Storage access not granted. You can also pick a folder manually.")
            }
        }
    }

    fun requestDeviceStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                allFilesSettingsLauncher.launch(intent)
            } catch (_: Exception) {
                try {
                    allFilesSettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (_: Exception) {
                    openFolderLauncher.launch(null)
                }
            }
        } else {
            openFolderLauncher.launch(null)
        }
    }

    // Google Drive OAuth2 Authorization launcher (least-privilege drive.file scope)
    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null && activity != null) {
            try {
                val authResult = Identity.getAuthorizationClient(activity)
                    .getAuthorizationResultFromIntent(result.data!!)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    viewModel.onDriveAccessTokenReady(token)
                } else {
                    scope.launch { snackbarHostState.showSnackbar("Could not retrieve Google Drive access token.") }
                }
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Drive authorization failed: ${e.localizedMessage ?: "unknown error"}") }
            }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Google Drive permission cancelled.") }
        }
    }

    fun authorizeGoogleDrive() {
        val hostActivity = activity ?: return
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GoogleDriveService.DRIVE_FILE_SCOPE)))
            .build()
        Identity.getAuthorizationClient(hostActivity)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent != null) {
                        driveAuthLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                        )
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        viewModel.onDriveAccessTokenReady(token)
                    }
                }
            }
            .addOnFailureListener { e ->
                scope.launch {
                    snackbarHostState.showSnackbar("Drive sign-in unavailable: ${e.localizedMessage ?: "check Google Play services"}")
                }
            }
    }

    fun startGoogleSignIn() {
        val hostActivity = activity ?: return
        scope.launch {
            val webClientIdRes = context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName,
            )
            if (webClientIdRes == 0) {
                authorizeGoogleDrive()
                return@launch
            }
            val serverClientId = context.getString(webClientIdRes)
            val credentialManager = CredentialManager.create(hostActivity)
            val startMs = System.currentTimeMillis()
            try {
                // Prefer standard Google ID Credential flow first (works smoothly across Android 11–16)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setAutoSelectEnabled(false)
                    .setServerClientId(serverClientId)
                    .build()
                val req = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val response = credentialManager.getCredential(hostActivity, req)
                val cred = response.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    viewModel.onGoogleSignedIn(
                        email = googleCred.id,
                        displayName = googleCred.displayName.orEmpty(),
                    )
                }
                authorizeGoogleDrive()
            } catch (_: NoCredentialException) {
                // No credential returned from One Tap — fall back directly to Drive OAuth consent
                authorizeGoogleDrive()
            } catch (_: GetCredentialCancellationException) {
                val elapsedMs = System.currentTimeMillis() - startMs
                if (elapsedMs < 1500L) {
                    // Rapid system dismissal usually indicates Play Services/SHA-1 mismatch on One Tap;
                    // fall back directly to Google Drive OAuth authorization (which also resolves email).
                    authorizeGoogleDrive()
                } else {
                    snackbarHostState.showSnackbar("Google sign-in cancelled.")
                }
            } catch (_: GetCredentialException) {
                // Try explicit Sign-In with Google button option, then fallback to Drive OAuth
                try {
                    val buttonOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
                    val fallbackReq = GetCredentialRequest.Builder()
                        .addCredentialOption(buttonOption)
                        .build()
                    val response = credentialManager.getCredential(hostActivity, fallbackReq)
                    val cred = response.credential
                    if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                        viewModel.onGoogleSignedIn(
                            email = googleCred.id,
                            displayName = googleCred.displayName.orEmpty(),
                        )
                    }
                    authorizeGoogleDrive()
                } catch (_: GetCredentialCancellationException) {
                    authorizeGoogleDrive()
                } catch (_: Exception) {
                    authorizeGoogleDrive()
                }
            } catch (e: Exception) {
                authorizeGoogleDrive()
            }
        }
    }

    fun signOutGoogleAccount() {
        viewModel.signOutGoogle()
        scope.launch {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (_: Exception) {
                // Ignore if Credential Manager state is already empty
            }
        }
    }

    // On launch, auto-detect device folders when granted; otherwise prompt once on first start
    LaunchedEffect(appLocked) {
        if (appLocked) return@LaunchedEffect
        val granted = viewModel.folderScanner.hasAllFilesAccess()
        hasAllFilesAccess = granted
        if (granted) {
            hasSavedFolder = true
            viewModel.scanDeviceStorageFolders()
        } else if (viewModel.folderScanner.hasValidSavedFolder()) {
            hasSavedFolder = true
            viewModel.rescanSavedFolders()
        } else if (!viewModel.folderScanner.hasShownFolderPrompt()) {
            showFolderAccessDialog = true
        }
    }

    // Zero-permission Photo Picker for OCR single scan
    val pickImageOcrLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.importDocuments(listOf(uri))
    }

    // Zero-permission Multi Photo Picker for Images -> PDF
    val pickImagesForPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.runImagesToPdf(uris)
    }

    // SAF text export launchers (Markdown, HTML, TXT)
    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null && pendingExportText.isNotBlank()) {
            viewModel.writeExportToUri(uri, pendingExportText)
        }
    }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html"),
    ) { uri ->
        if (uri != null && pendingExportText.isNotBlank()) {
            viewModel.writeExportToUri(uri, pendingExportText)
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null && pendingExportText.isNotBlank()) {
            viewModel.writeExportToUri(uri, pendingExportText)
        }
    }

    // SAF ZIP export launcher (PDF->JPG ZIP, Batch ZIP)
    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val src = pendingExportFile
        pendingExportFile = null
        if (uri != null && src != null) {
            viewModel.writeExportFileToUri(uri, src, deleteAfter = true)
        } else {
            src?.delete()
        }
    }

    fun sharePlainText(text: String) {
        if (text.isBlank()) return
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share via"))
    }

    fun shareDocumentFile(sourceFile: File, displayName: String, mimeType: String) {
        scope.launch {
            try {
                val shareUri = withContext(Dispatchers.IO) {
                    if (!sourceFile.exists()) error("Document file could not be found.")
                    val shareDir = File(context.cacheDir, "domex_share").apply { mkdirs() }
                    // Clear stale shared copies before creating the new one
                    shareDir.listFiles()?.forEach { it.delete() }
                    val ext = sourceFile.extension.ifBlank { displayName.substringAfterLast('.', "") }
                        .lowercase()
                        .filter { it.isLetterOrDigit() }
                    val rawBase = displayName.substringBeforeLast('.')
                        .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
                        .trim('_', '.')
                        .ifBlank { "DomeX_Document" }
                        .take(64)
                    val safeName = if (ext.isNotBlank()) "$rawBase.$ext" else rawBase
                    val target = File(shareDir, safeName)
                    sourceFile.copyTo(target, overwrite = true)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                }
                val resolvedMime = mimeType.ifBlank { "*/*" }
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = resolvedMime
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_SUBJECT, displayName)
                    clipData = ClipData.newRawUri(displayName, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share document"))
            } catch (e: Exception) {
                snackbarHostState.showSnackbar("Could not share file: ${e.message ?: "unknown error"}")
            }
        }
    }

    FolioTheme(readingTheme = prefs.themeEnum) {
        if (appLocked) {
            LockOverlayScreen(
                errorMessage = lockError,
                hasPinSet = hasPinSet,
                biometricEnabled = prefs.biometricEnabled,
                biometricAvailable = biometricAvailable,
                onSubmitPasscode = viewModel::unlockAppWithPasscode,
                onRequestBiometric = {
                    if (activity != null) {
                        viewModel.securityManager.showBiometricPrompt(
                            activity = activity,
                            onSuccess = viewModel::unlockAppBiometricSuccess,
                            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                    }
                },
                onClearError = viewModel::clearLockError,
            )
        } else if (inReader && readerState.record != null) {
            ReaderScreen(
                state = readerState,
                prefs = prefs,
                annotations = annotations,
                qaMessages = qaMessages,
                versions = versions,
                ttsState = ttsState,
                onBack = {
                    viewModel.closeReader()
                    inReader = false
                },
                onThemeChange = viewModel::updateTheme,
                onFontChange = viewModel::updateFont,
                onFontSizeChange = viewModel::updateFontSize,
                onSearchChange = viewModel::updateSearch,
                onStepSearchMatch = viewModel::stepSearchMatch,
                onSetPageViewMode = viewModel::setPageViewMode,
                onVisiblePdfPageChanged = viewModel::updateVisiblePdfPage,
                loadPdfPageCached = viewModel::loadPdfPageCached,
                getCachedPdfPage = viewModel::getCachedPdfPage,
                loadScannedImage = viewModel::loadScannedImage,
                onUnlockEncryptedPdf = { pwd, savePermanentCopy ->
                    readerState.record?.let { rec ->
                        viewModel.unlockEncryptedPdf(rec, pwd, savePermanentCopy) {}
                    }
                },
                onRunOcr = viewModel::runOcr,
                onToggleSpeak = viewModel::toggleSpeakDocument,
                onCycleTtsSpeed = {
                    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                    val cur = ttsState.speed
                    val next = speeds.firstOrNull { it > cur + 0.05f } ?: speeds.first()
                    viewModel.updateTtsSpeed(next)
                },
                onSaveProgress = viewModel::saveReadingProgress,
                onAddAnnotation = viewModel::addAnnotation,
                onDeleteAnnotation = viewModel::deleteAnnotation,
                onRunSummary = viewModel::runSummary,
                onRunTranslation = viewModel::runTranslation,
                onAskQuestion = viewModel::askQuestion,
                onExtractEntities = viewModel::extractEntities,
                onExportMarkdown = {
                    pendingExportText = viewModel.buildAnnotatedMarkdownExport()
                    val slug = readerState.record?.title?.replace(Regex("[^a-zA-Z0-9]+"), "_")?.take(24) ?: "domex_export"
                    exportMarkdownLauncher.launch("${slug}_annotated.md")
                },
                onExportAudio = {
                    val file = viewModel.exportAudioWav()
                    if (file != null) {
                        scope.launch { snackbarHostState.showSnackbar("Audio synthesis started: ${file.name}") }
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("TTS engine is not ready for audio export yet.") }
                    }
                },
                onShareText = ::sharePlainText,
                onShareFile = ::shareDocumentFile,
                onMoveToVault = {
                    readerState.record?.let {
                        viewModel.moveDocumentToVault(it)
                        inReader = false
                    }
                },
                onPanicLock = if (hasPinSet) {
                    {
                        inReader = false
                        viewModel.lockAppNow()
                    }
                } else null,
            )
        } else {
            val isDarkChrome = MaterialTheme.colorScheme.background.luminance() < 0.35f
            val navBg = glassHeaderColor()
            val isHomeTab = currentTab == DomeXTab.LIBRARY
            val navIndicator = when {
                isHomeTab && isDarkChrome -> HomeRustAccent
                isHomeTab -> HomeRustAccent.copy(alpha = 0.14f)
                isDarkChrome -> AccentLime
                else -> AccentLime.copy(alpha = 0.42f)
            }
            val navSelectedIcon = when {
                isHomeTab && isDarkChrome -> OnHomeRustAccent
                isHomeTab -> HomeRustAccent
                isDarkChrome -> OnAccentLime
                else -> MaterialTheme.colorScheme.secondary
            }
            val navSelectedText = when {
                isHomeTab -> HomeRustAccent
                isDarkChrome -> AccentLime
                else -> MaterialTheme.colorScheme.secondary
            }
            val navUnselected = MaterialTheme.colorScheme.onSurfaceVariant

            Box(modifier = Modifier.fillMaxSize()) {
                AmbientGlassBackdrop()
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                FloatingPillBottomBar(
                                    currentTab = currentTab,
                                    onSelectTab = { tab ->
                                        inCompare = false
                                        currentTab = tab
                                    },
                                )
                            }
                        },
                    ) { padding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding),
                        ) {
                            if (useRail) {
                                NavigationRail(
                                    containerColor = navBg,
                                ) {
                                    DomeXTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                inCompare = false
                                                currentTab = tab
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = navSelectedIcon,
                                                selectedTextColor = navSelectedText,
                                                indicatorColor = navIndicator,
                                                unselectedIconColor = navUnselected,
                                                unselectedTextColor = navUnselected,
                                            ),
                                        )
                                    }
                                }
                                VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        if (inCompare) {
                            CompareScreen(
                                documents = allDocs,
                                docA = compareDocA,
                                docB = compareDocB,
                                compareAiState = compareAiState,
                                onSelectDoc = viewModel::selectCompareDoc,
                                onRunAiComparison = viewModel::runAiComparison,
                                onBack = { inCompare = false },
                            )
                        } else when (currentTab) {
                            DomeXTab.LIBRARY -> LibraryScreen(
                                documentsState = docsState,
                                importing = importing,
                                scanningFolders = scanningFolders,
                                scanStatusText = scanStatusText,
                                hasSavedFolder = hasSavedFolder,
                                googleAccountState = googleAccountState,
                                hasPinSet = hasAnyLock,
                                vaultCount = vaultDocs.size,
                                onImportDocs = { openDocsLauncher.launch(arrayOf("*/*")) },
                                onRequestFolderAccess = {
                                    if (hasAllFilesAccess) {
                                        viewModel.scanDeviceStorageFolders(force = true)
                                    } else {
                                        showFolderAccessDialog = true
                                    }
                                },
                                onOpenGoogleDrive = { showGoogleDriveDialog = true },
                                onBackupDocToDrive = { doc ->
                                    viewModel.backupSingleDocumentToDrive(doc) {
                                        if (googleAccountState.signedIn) authorizeGoogleDrive() else startGoogleSignIn()
                                    }
                                },
                                onScanImageOcr = {
                                    pickImageOcrLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onOpenDocument = { rec ->
                                    viewModel.openDocument(rec)
                                    inReader = true
                                },
                                onUnlockAndOpenDocument = { rec, pwd ->
                                    viewModel.unlockAndOpenLockedDocument(rec, pwd) { inReader = true }
                                },
                                onUnlockEncryptedPdf = { rec, pwd, savePermanentCopy, onResult ->
                                    viewModel.unlockEncryptedPdf(rec, pwd, savePermanentCopy) { err ->
                                        if (err == null) inReader = true
                                        onResult(err)
                                    }
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onLockDocument = viewModel::lockDocumentWithPassword,
                                onMoveToVault = viewModel::moveDocumentToVault,
                                onDeleteDocument = viewModel::secureDeleteDocument,
                                onPanicLock = { viewModel.lockAppNow() },
                                onOpenSecurityTab = { currentTab = DomeXTab.SECURITY },
                            )

                            DomeXTab.TOOLS -> ToolsScreen(
                                documents = allDocs,
                                busyTask = busyTask,
                                onPickImagesForPdf = {
                                    pickImagesForPdfLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onMergePdfs = viewModel::runMergePdfs,
                                onSplitPdf = viewModel::runSplitPdf,
                                onRotatePdf = viewModel::runRotatePdf,
                                onCompressPdf = viewModel::runCompressPdf,
                                onUnlockPdf = viewModel::unlockPdfToLibrary,
                                onRepairPdf = viewModel::repairPdfToLibrary,
                                onStampPdf = viewModel::runStampPdf,
                                onSignPdf = viewModel::runSignPdf,
                                onRedactPdf = viewModel::runRedactPdf,
                                onPdfToImagesZip = { doc ->
                                    viewModel.runPdfToImagesZip(doc) { zip, name ->
                                        pendingExportFile = zip
                                        exportZipLauncher.launch(name)
                                    }
                                },
                                onConvertDocToPdf = viewModel::runConvertDocToPdf,
                                onExportDocAsHtml = { doc ->
                                    viewModel.runExportDocAsHtml(doc) { html, name ->
                                        pendingExportText = html
                                        exportHtmlLauncher.launch(name)
                                    }
                                },
                                onExportDocAsTxt = { doc ->
                                    viewModel.runExportDocAsTxt(doc) { txt, name ->
                                        pendingExportText = txt
                                        exportTxtLauncher.launch(name)
                                    }
                                },
                                onBatchZip = { docs ->
                                    viewModel.runBatchZip(docs) { zip, name ->
                                        pendingExportFile = zip
                                        exportZipLauncher.launch(name)
                                    }
                                },
                                onOpenCompare = { inCompare = true },
                            )

                            DomeXTab.SECURITY -> SecurityScreen(
                                prefs = prefs,
                                hasPinSet = hasPinSet,
                                biometricStatus = biometricStatus,
                                vaultUnlocked = vaultUnlocked,
                                vaultDocuments = vaultDocs,
                                onSetPasscode = viewModel::setAppPasscode,
                                onDisableAppLock = viewModel::disableAppLock,
                                onPanicLock = { viewModel.lockAppNow() },
                                onToggleBiometric = { enable ->
                                    if (enable && activity != null) {
                                        viewModel.securityManager.showBiometricPrompt(
                                            activity = activity,
                                            title = "Enable Fingerprint Lock",
                                            subtitle = "Verify your fingerprint to store lock locally on this device",
                                            negativeButtonLabel = "Cancel",
                                            onSuccess = { viewModel.toggleBiometric(true) },
                                            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                        )
                                    } else {
                                        viewModel.toggleBiometric(false)
                                    }
                                },
                                onRequestEnrollFingerprint = {
                                    try {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            context.startActivity(Intent(Settings.ACTION_BIOMETRIC_ENROLL))
                                        } else {
                                            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                        }
                                    } catch (_: Exception) {
                                        try {
                                            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                        } catch (_: Exception) {
                                            scope.launch { snackbarHostState.showSnackbar("Open device Settings → Security to add a fingerprint.") }
                                        }
                                    }
                                },
                                onRequestBiometricVaultUnlock = {
                                    if (activity != null) {
                                        viewModel.securityManager.showBiometricPrompt(
                                            activity = activity,
                                            title = "Unlock Hidden Vault",
                                            subtitle = "Verify your fingerprint to view vault files",
                                            negativeButtonLabel = if (hasPinSet) "Use PIN" else "Cancel",
                                            onSuccess = { viewModel.unlockAppBiometricSuccess() },
                                            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                        )
                                    }
                                },
                                onSetAutoLockTimeout = viewModel::setAutoLockTimeout,
                                onToggleScreenshotBlocking = viewModel::toggleScreenshotBlocking,
                                onUnlockVault = viewModel::unlockVaultWithPasscode,
                                onLockVault = viewModel::lockVault,
                                onOpenVaultDoc = { rec ->
                                    viewModel.openVaultDocument(rec) { inReader = true }
                                },
                                onRestoreVaultDoc = viewModel::restoreDocumentFromVault,
                                onSecureDeleteDoc = viewModel::secureDeleteDocument,
                                onWipeAllData = viewModel::wipeAllAppData,
                            )

                            DomeXTab.SETTINGS -> SettingsScreen(
                                prefs = prefs,
                                isDefaultReader = isDefaultReader,
                                hasAllFilesAccess = hasAllFilesAccess,
                                googleAccountState = googleAccountState,
                                onSetDefaultReader = { DefaultReaderHelper.openDefaultReaderSettings(context) },
                                onRequestAllFilesAccess = { requestDeviceStorageAccess() },
                                onGoogleSignIn = { startGoogleSignIn() },
                                onGoogleSignOut = { signOutGoogleAccount() },
                                onToggleDriveAutoBackup = viewModel::toggleDriveAutoBackup,
                                onBackupAllToDrive = {
                                    viewModel.backupAllDocumentsToDrive {
                                        if (googleAccountState.signedIn) authorizeGoogleDrive() else startGoogleSignIn()
                                    }
                                },
                                onRestoreFromDrive = {
                                    viewModel.restoreFromGoogleDrive {
                                        if (googleAccountState.signedIn) authorizeGoogleDrive() else startGoogleSignIn()
                                    }
                                },
                                onThemeChange = viewModel::updateTheme,
                                onFontChange = viewModel::updateFont,
                                onFontSizeChange = viewModel::updateFontSize,
                                onLineSpacingChange = viewModel::updateLineSpacing,
                                onTtsSpeedChange = viewModel::updateTtsSpeed,
                                onTtsLanguageChange = viewModel::updateTtsLanguage,
                                onCloudAiConsentChange = viewModel::updateCloudAiConsent,
                            )
                        }
                    }
                }
            }
            }
        }

        if (showFolderAccessDialog) {
            AlertDialog(
                onDismissRequest = {
                    viewModel.folderScanner.markFolderPromptShown()
                    showFolderAccessDialog = false
                },
                title = { Text("Auto-Detect Device Folders?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                "Allow DomeX storage access so it can automatically find and load folders like Downloads, Documents, and WhatsApp Docs directly from your own device storage without duplicating files."
                            } else {
                                "Choose a folder on your device (such as Documents or Downloads) to automatically load your files into DomeX."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.folderScanner.markFolderPromptShown()
                                    showFolderAccessDialog = false
                                    openFolderLauncher.launch(null)
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("folder_access_pick_single_button"),
                            ) {
                                Text("Pick a Single Folder Instead")
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.folderScanner.markFolderPromptShown()
                            showFolderAccessDialog = false
                            requestDeviceStorageAccess()
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HomeRustAccent,
                            contentColor = OnHomeRustAccent,
                        ),
                        modifier = Modifier.testTag("folder_access_allow_button"),
                    ) {
                        Text(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Allow Access" else "Choose Folder")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            viewModel.folderScanner.markFolderPromptShown()
                            showFolderAccessDialog = false
                        },
                        modifier = Modifier.testTag("folder_access_later_button"),
                    ) {
                        Text("Not Now")
                    }
                },
            )
        }

        if (showGoogleDriveDialog) {
            AlertDialog(
                onDismissRequest = { showGoogleDriveDialog = false },
                title = { Text("Google Drive Storage") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!googleAccountState.signedIn) {
                            Text(
                                text = "Sign in with your Google account to safely back up and store your documents inside a private \"DomeX Documents\" folder in your own Google Drive space.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            Text(
                                text = googleAccountState.email.ifBlank { googleAccountState.displayName },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            if (googleAccountState.storageLimitBytes > 0L) {
                                val pct = (googleAccountState.storageUsedBytes.toFloat() / googleAccountState.storageLimitBytes.toFloat()).coerceIn(0f, 1f)
                                MonoMetaLabel(
                                    text = "USED: ${formatFileSize(googleAccountState.storageUsedBytes)} / ${formatFileSize(googleAccountState.storageLimitBytes)}",
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            }
                            if (!googleAccountState.statusText.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (googleAccountState.backupBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    }
                                    Text(
                                        text = googleAccountState.statusText.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.backupAllDocumentsToDrive { authorizeGoogleDrive() }
                                    },
                                    enabled = !googleAccountState.backupBusy,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Backup")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.restoreFromGoogleDrive { authorizeGoogleDrive() }
                                    },
                                    enabled = !googleAccountState.backupBusy,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Restore")
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (!googleAccountState.signedIn) {
                        Button(
                            onClick = {
                                showGoogleDriveDialog = false
                                startGoogleSignIn()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("drive_dialog_signin_button"),
                        ) {
                            Text("Sign in with Google")
                        }
                    } else {
                        TextButton(onClick = { showGoogleDriveDialog = false }) {
                            Text("Done")
                        }
                    }
                },
                dismissButton = {
                    if (googleAccountState.signedIn) {
                        TextButton(
                            onClick = {
                                signOutGoogleAccount()
                                showGoogleDriveDialog = false
                            },
                        ) {
                            Text("Sign Out")
                        }
                    } else {
                        TextButton(onClick = { showGoogleDriveDialog = false }) {
                            Text("Later")
                        }
                    }
                },
            )
        }

        pendingUpdate?.let { info ->
            AlertDialog(
                onDismissRequest = onDismissUpdate,
                title = { Text("New Update Available") },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Version ${info.version}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = info.changelog,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { onStartUpdate(info) },
                        modifier = Modifier.testTag("update_now_button"),
                    ) {
                        Text("Update Now")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismissUpdate,
                        modifier = Modifier.testTag("update_later_button"),
                    ) {
                        Text("Later")
                    }
                },
            )
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    currentTab: DomeXTab,
    onSelectTab: (DomeXTab) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = Color(0xFF14191F),
            shape = RoundedCornerShape(999.dp),
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .height(64.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DomeXTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) Color(0xFF28303A) else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_pill_bg",
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_icon_tint",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 0.96f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "nav_icon_scale",
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillColor)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectTab(tab) },
                            )
                            .semantics { contentDescription = tab.label }
                            .testTag("nav_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = iconTint,
                            modifier = Modifier
                                .size(25.dp)
                                .scale(iconScale),
                        )
                    }
                }
            }
        }
    }
}


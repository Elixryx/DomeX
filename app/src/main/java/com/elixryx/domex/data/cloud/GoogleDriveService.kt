package com.elixryx.domex.data.cloud

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import com.google.api.client.googleapis.json.GoogleJsonResponseException
import com.google.api.client.http.FileContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File as DriveFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val modifiedTimeMs: Long,
)

data class DriveQuota(
    val usedBytes: Long,
    val limitBytes: Long,
)

data class GoogleAccountState(
    val signedIn: Boolean = false,
    val email: String? = null,
    val displayName: String? = null,
    val autoBackup: Boolean = false,
    val backupBusy: Boolean = false,
    val listBusy: Boolean = false,
    val downloadingFileId: String? = null,
    val statusText: String? = null,
    val errorText: String? = null,
    val remoteFiles: List<DriveFileItem> = emptyList(),
    val storageUsedBytes: Long? = null,
    val storageLimitBytes: Long? = null,
    val lastSyncedAtMs: Long? = null,
)

sealed interface DriveResult<out T> {
    data class Success<T>(val data: T) : DriveResult<T>
    data class NeedsPermission(val intent: Intent) : DriveResult<Nothing>
    data class Error(val message: String) : DriveResult<Nothing>
}

class GoogleDriveService(private val context: Context) {

    private val appContext: Context = context.applicationContext

    fun buildSignInClient(): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestScopes(Scope(DRIVE_FILE_SCOPE))
            .build()
        return GoogleSignIn.getClient(appContext, gso)
    }

    fun getLastSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(appContext)

    fun hasDriveScope(account: GoogleSignInAccount?): Boolean =
        account != null && GoogleSignIn.hasPermissions(account, Scope(DRIVE_FILE_SCOPE))

    /**
     * Builds the authenticated Drive REST API v3 client using GoogleAccountCredential.usingOAuth2
     * with the least-privilege drive.file scope.
     */
    fun buildDriveService(account: Account): Drive {
        val credential = GoogleAccountCredential.usingOAuth2(
            appContext,
            listOf(DRIVE_FILE_SCOPE),
        ).apply {
            selectedAccount = account
        }
        return Drive.Builder(
            NetHttpTransport(),
            GsonFactory(),
            credential,
        )
            .setApplicationName(APP_NAME)
            .build()
    }

    suspend fun findOrCreateAppFolder(drive: Drive): String = withContext(Dispatchers.IO) {
        val escapedName = APP_FOLDER_NAME.replace("'", "\\'")
        val query = "mimeType = '$FOLDER_MIME_TYPE' and name = '$escapedName' and trashed = false"
        val existing = drive.files().list()
            .setQ(query)
            .setSpaces("drive")
            .setPageSize(5)
            .setFields("files(id, name)")
            .execute()
            .files
            .orEmpty()
            .firstOrNull()

        if (existing?.id != null) {
            return@withContext existing.id
        }

        val folderMeta = DriveFile().apply {
            name = APP_FOLDER_NAME
            mimeType = FOLDER_MIME_TYPE
        }
        val created = drive.files().create(folderMeta)
            .setFields("id")
            .execute()
        created.id ?: throw IOException("Could not create \"$APP_FOLDER_NAME\" folder in Google Drive.")
    }

    /**
     * Uploads a local file to Google Drive inside the "DomeX Documents" folder.
     * Uses drive.files().create(fileMetadata, contentStream).execute() on Dispatchers.IO
     * for new files, or updates the existing Drive file when [existingDriveFileId] is provided.
     */
    suspend fun uploadFile(
        account: Account,
        localFile: File,
        fileName: String,
        mimeType: String,
        existingDriveFileId: String? = null,
    ): DriveResult<DriveFileItem> = executeDriveCall {
        if (!localFile.exists() || !localFile.canRead()) {
            throw IOException("Local file is missing or unreadable.")
        }
        val resolvedMime = mimeType.ifBlank { DEFAULT_MIME_TYPE }
        val safeName = fileName.trim().ifBlank { localFile.name }
        val drive = buildDriveService(account)
        val contentStream = FileContent(resolvedMime, localFile)

        val remote = if (!existingDriveFileId.isNullOrBlank()) {
            try {
                val updateMeta = DriveFile().apply { name = safeName }
                drive.files().update(existingDriveFileId, updateMeta, contentStream)
                    .setFields(FILE_FIELDS)
                    .execute()
            } catch (e: GoogleJsonResponseException) {
                if (e.statusCode == 404) {
                    val folderId = findOrCreateAppFolder(drive)
                    val fileMetadata = DriveFile().apply {
                        name = safeName
                        parents = listOf(folderId)
                    }
                    drive.files().create(fileMetadata, contentStream)
                        .setFields(FILE_FIELDS)
                        .execute()
                } else {
                    throw e
                }
            }
        } else {
            val folderId = findOrCreateAppFolder(drive)
            val fileMetadata = DriveFile().apply {
                name = safeName
                parents = listOf(folderId)
            }
            drive.files().create(fileMetadata, contentStream)
                .setFields(FILE_FIELDS)
                .execute()
        }

        remote.toItem(fallbackMime = resolvedMime)
    }

    /**
     * Lists files uploaded by DomeX (both inside "DomeX Documents" and any app-created
     * files accessible via the drive.file scope).
     */
    suspend fun listAppFiles(account: Account): DriveResult<List<DriveFileItem>> = executeDriveCall {
        val drive = buildDriveService(account)
        val escapedName = APP_FOLDER_NAME.replace("'", "\\'")
        val folderQuery = "mimeType = '$FOLDER_MIME_TYPE' and name = '$escapedName' and trashed = false"
        val folderId = drive.files().list()
            .setQ(folderQuery)
            .setSpaces("drive")
            .setPageSize(5)
            .setFields("files(id)")
            .execute()
            .files
            .orEmpty()
            .firstOrNull()
            ?.id

        val merged = LinkedHashMap<String, DriveFileItem>()

        if (folderId != null) {
            val folderFiles = drive.files().list()
                .setQ("'$folderId' in parents and trashed = false and mimeType != '$FOLDER_MIME_TYPE'")
                .setSpaces("drive")
                .setPageSize(100)
                .setOrderBy("modifiedTime desc")
                .setFields("files($FILE_FIELDS)")
                .execute()
                .files
                .orEmpty()
            folderFiles.forEach { f ->
                val item = f.toItem(DEFAULT_MIME_TYPE)
                if (item.id.isNotBlank()) merged[item.id] = item
            }
        }

        // Also surface any non-folder files created directly by this app under drive.file scope
        val appFiles = drive.files().list()
            .setQ("trashed = false and mimeType != '$FOLDER_MIME_TYPE'")
            .setSpaces("drive")
            .setPageSize(100)
            .setOrderBy("modifiedTime desc")
            .setFields("files($FILE_FIELDS)")
            .execute()
            .files
            .orEmpty()
        appFiles.forEach { f ->
            val item = f.toItem(DEFAULT_MIME_TYPE)
            if (item.id.isNotBlank()) merged.putIfAbsent(item.id, item)
        }

        merged.values.sortedByDescending { it.modifiedTimeMs }
    }

    /**
     * Downloads a Drive file into [destinationFile] on Dispatchers.IO.
     */
    suspend fun downloadFile(
        account: Account,
        driveFileId: String,
        destinationFile: File,
    ): DriveResult<File> = executeDriveCall {
        val drive = buildDriveService(account)
        destinationFile.parentFile?.mkdirs()
        try {
            FileOutputStream(destinationFile).use { output ->
                drive.files().get(driveFileId).executeMediaAndDownloadTo(output)
            }
            if (!destinationFile.exists() || destinationFile.length() == 0L) {
                throw IOException("Downloaded file was empty.")
            }
            destinationFile
        } catch (e: Exception) {
            if (destinationFile.exists()) destinationFile.delete()
            throw e
        }
    }

    /**
     * Fetches the signed-in user's Google Drive storage quota (optional display metric).
     */
    suspend fun fetchStorageQuota(account: Account): DriveResult<DriveQuota> = executeDriveCall {
        val drive = buildDriveService(account)
        val quota = drive.about().get()
            .setFields("storageQuota")
            .execute()
            .storageQuota
        DriveQuota(
            usedBytes = quota?.usage ?: 0L,
            limitBytes = quota?.limit ?: 0L,
        )
    }

    private suspend fun <T> executeDriveCall(block: suspend () -> T): DriveResult<T> =
        withContext(Dispatchers.IO) {
            try {
                DriveResult.Success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: UserRecoverableAuthIOException) {
                val consentIntent = e.intent
                if (consentIntent != null) {
                    DriveResult.NeedsPermission(consentIntent)
                } else {
                    DriveResult.Error("Google Drive permission is required. Please sign in again.")
                }
            } catch (e: GoogleJsonResponseException) {
                DriveResult.Error(mapHttpError(e))
            } catch (_: UnknownHostException) {
                DriveResult.Error("No internet connection. Check your network and try again.")
            } catch (_: SocketTimeoutException) {
                DriveResult.Error("Google Drive request timed out. Please try again.")
            } catch (e: SecurityException) {
                DriveResult.Error("Drive permission denied: ${e.localizedMessage ?: "re-authenticate and try again."}")
            } catch (e: IOException) {
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "network or file error"
                DriveResult.Error("Google Drive transfer failed: $msg")
            } catch (e: Exception) {
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "unexpected error"
                DriveResult.Error("Google Drive error: $msg")
            }
        }

    private fun mapHttpError(e: GoogleJsonResponseException): String {
        val apiMessage = e.details?.message?.takeIf { it.isNotBlank() }
        return when (e.statusCode) {
            401 -> "Google session expired. Please sign out and sign in again."
            403 -> when {
                apiMessage?.contains("quota", ignoreCase = true) == true ||
                    apiMessage?.contains("storage", ignoreCase = true) == true ->
                    "Google Drive storage quota exceeded or rate limit reached."
                apiMessage?.contains("not been used", ignoreCase = true) == true ||
                    apiMessage?.contains("disabled", ignoreCase = true) == true ->
                    "Google Drive API is not enabled for this project in Google Cloud Console."
                else -> "Permission denied by Google Drive. Grant drive.file access and try again."
            }
            404 -> "File not found in Google Drive. Refresh the list and try again."
            429 -> "Too many requests to Google Drive. Wait a moment and try again."
            in 500..599 -> "Google Drive servers are temporarily unavailable (${e.statusCode})."
            else -> apiMessage ?: "Google Drive returned error ${e.statusCode}."
        }
    }

    private fun DriveFile.toItem(fallbackMime: String): DriveFileItem = DriveFileItem(
        id = id.orEmpty(),
        name = name.orEmpty().ifBlank { "Untitled Document" },
        mimeType = mimeType.orEmpty().ifBlank { fallbackMime },
        sizeBytes = getSize() ?: 0L,
        modifiedTimeMs = modifiedTime?.value ?: 0L,
    )

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val APP_FOLDER_NAME = "DomeX Documents"
        private const val APP_NAME = "DomeX"
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private const val DEFAULT_MIME_TYPE = "application/octet-stream"
        private const val FILE_FIELDS = "id, name, mimeType, size, modifiedTime"
    }
}

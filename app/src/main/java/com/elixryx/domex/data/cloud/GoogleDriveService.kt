package com.elixryx.domex.data.cloud

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class GoogleAccountState(
    val signedIn: Boolean = false,
    val email: String = "",
    val displayName: String = "",
    val autoBackupEnabled: Boolean = false,
    val driveConnected: Boolean = false,
    val storageUsedBytes: Long = 0L,
    val storageLimitBytes: Long = 0L,
    val backupBusy: Boolean = false,
    val statusText: String? = null,
)

data class DriveFileMeta(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
)

data class DriveQuotaInfo(
    val usedBytes: Long,
    val limitBytes: Long,
    val email: String,
)

/**
 * Lightweight SharedPreferences store for non-sensitive Google profile metadata.
 * Short-lived OAuth access tokens are kept strictly in memory only.
 */
class GoogleAccountStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readEmail(): String = prefs.getString(KEY_EMAIL, "").orEmpty()
    fun readDisplayName(): String = prefs.getString(KEY_NAME, "").orEmpty()
    fun isAutoBackupEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_BACKUP, false)
    fun readFolderId(): String? = prefs.getString(KEY_FOLDER_ID, null)?.takeIf { it.isNotBlank() }

    fun saveAccount(email: String, displayName: String) {
        prefs.edit()
            .putString(KEY_EMAIL, email)
            .putString(KEY_NAME, displayName)
            .apply()
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BACKUP, enabled).apply()
    }

    fun saveFolderId(folderId: String) {
        prefs.edit().putString(KEY_FOLDER_ID, folderId).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "domex_google_account"
        private const val KEY_EMAIL = "google_email"
        private const val KEY_NAME = "google_display_name"
        private const val KEY_AUTO_BACKUP = "drive_auto_backup"
        private const val KEY_FOLDER_ID = "drive_domex_folder_id"
    }
}

/**
 * Minimal Google Drive REST API v3 client using built-in HttpURLConnection + org.json.
 * Strictly uses the least-privilege `drive.file` scope (only accesses DomeX-created files)
 * and communicates exclusively over HTTPS with www.googleapis.com.
 */
object GoogleDriveService {
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val DOMEX_FOLDER_NAME = "DomeX Documents"
    private const val API_HOST = "www.googleapis.com"
    private const val MAX_UPLOAD_BYTES = 50L * 1024L * 1024L // 50 MB safety cap
    private const val TIMEOUT_MS = 20_000

    private fun openDriveConnection(urlStr: String, method: String, accessToken: String): HttpURLConnection {
        val url = URL(urlStr)
        require(url.protocol == "https" && url.host == API_HOST) {
            "Untrusted Google Drive endpoint."
        }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
    }

    private fun readBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    suspend fun fetchQuota(accessToken: String): DriveQuotaInfo = withContext(Dispatchers.IO) {
        val conn = openDriveConnection(
            urlStr = "https://www.googleapis.com/drive/v3/about?fields=storageQuota,user",
            method = "GET",
            accessToken = accessToken,
        )
        try {
            val body = readBody(conn)
            if (conn.responseCode !in 200..299) {
                error(parseErrorMessage(body, "Drive quota error (${conn.responseCode})"))
            }
            val json = JSONObject(body)
            val quota = json.optJSONObject("storageQuota")
            val user = json.optJSONObject("user")
            DriveQuotaInfo(
                usedBytes = quota?.optString("usage", "0")?.toLongOrNull() ?: 0L,
                limitBytes = quota?.optString("limit", "0")?.toLongOrNull() ?: 0L,
                email = user?.optString("emailAddress", "").orEmpty(),
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun ensureDomeXFolder(accessToken: String, cachedFolderId: String? = null): String =
        withContext(Dispatchers.IO) {
            if (!cachedFolderId.isNullOrBlank()) {
                // Verify cached folder still exists and is not trashed
                val checkConn = openDriveConnection(
                    urlStr = "https://www.googleapis.com/drive/v3/files/${encode(cachedFolderId)}?fields=id,trashed",
                    method = "GET",
                    accessToken = accessToken,
                )
                try {
                    if (checkConn.responseCode in 200..299) {
                        val json = JSONObject(readBody(checkConn))
                        if (!json.optBoolean("trashed", false)) {
                            return@withContext cachedFolderId
                        }
                    }
                } finally {
                    checkConn.disconnect()
                }
            }

            val query = "mimeType='application/vnd.google-apps.folder' and name='$DOMEX_FOLDER_NAME' and trashed=false"
            val listConn = openDriveConnection(
                urlStr = "https://www.googleapis.com/drive/v3/files?q=${encode(query)}&fields=files(id,name)&pageSize=1",
                method = "GET",
                accessToken = accessToken,
            )
            try {
                if (listConn.responseCode in 200..299) {
                    val files = JSONObject(readBody(listConn)).optJSONArray("files")
                    if (files != null && files.length() > 0) {
                        val id = files.getJSONObject(0).optString("id")
                        if (id.isNotBlank()) return@withContext id
                    }
                }
            } finally {
                listConn.disconnect()
            }

            // Create new folder in user's Google Drive
            val createConn = openDriveConnection(
                urlStr = "https://www.googleapis.com/drive/v3/files?fields=id",
                method = "POST",
                accessToken = accessToken,
            )
            createConn.doOutput = true
            createConn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            try {
                val payload = JSONObject()
                    .put("name", DOMEX_FOLDER_NAME)
                    .put("mimeType", "application/vnd.google-apps.folder")
                    .toString()
                createConn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val body = readBody(createConn)
                if (createConn.responseCode !in 200..299) {
                    error(parseErrorMessage(body, "Could not create DomeX folder on Google Drive."))
                }
                JSONObject(body).getString("id")
            } finally {
                createConn.disconnect()
            }
        }

    suspend fun listFilesInFolder(accessToken: String, folderId: String): List<DriveFileMeta> =
        withContext(Dispatchers.IO) {
            val query = "'$folderId' in parents and trashed=false"
            val conn = openDriveConnection(
                urlStr = "https://www.googleapis.com/drive/v3/files?q=${encode(query)}&fields=files(id,name,mimeType,size)&pageSize=100",
                method = "GET",
                accessToken = accessToken,
            )
            try {
                val body = readBody(conn)
                if (conn.responseCode !in 200..299) {
                    error(parseErrorMessage(body, "Could not list Google Drive files."))
                }
                val arr: JSONArray = JSONObject(body).optJSONArray("files") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val mime = obj.optString("mimeType", "application/octet-stream")
                        if (mime == "application/vnd.google-apps.folder") continue
                        add(
                            DriveFileMeta(
                                id = obj.getString("id"),
                                name = obj.optString("name", "document"),
                                mimeType = mime,
                                sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L,
                            ),
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }

    suspend fun uploadFile(
        accessToken: String,
        folderId: String,
        file: File,
        displayName: String,
        mimeType: String,
    ): String = withContext(Dispatchers.IO) {
        require(file.exists() && file.canRead()) { "File is not accessible for upload." }
        require(file.length() <= MAX_UPLOAD_BYTES) { "File exceeds 50 MB single-upload limit." }

        val boundary = "domex_${UUID.randomUUID().toString().replace("-", "")}"
        val metadata = JSONObject()
            .put("name", displayName)
            .put("parents", JSONArray().put(folderId))
            .toString()

        val conn = openDriveConnection(
            urlStr = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
            method = "POST",
            accessToken = accessToken,
        )
        conn.doOutput = true
        conn.setChunkedStreamingMode(64 * 1024)
        conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")

        try {
            val safeMime = mimeType.ifBlank { "application/octet-stream" }
            conn.outputStream.use { out ->
                val header = buildString {
                    append("--$boundary\r\n")
                    append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                    append(metadata)
                    append("\r\n--$boundary\r\n")
                    append("Content-Type: $safeMime\r\n\r\n")
                }
                out.write(header.toByteArray(Charsets.UTF_8))
                file.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
                out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val body = readBody(conn)
            if (conn.responseCode !in 200..299) {
                error(parseErrorMessage(body, "Google Drive upload failed (${conn.responseCode})."))
            }
            JSONObject(body).getString("id")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadFile(
        accessToken: String,
        fileId: String,
        destFile: File,
    ) = withContext(Dispatchers.IO) {
        val conn = openDriveConnection(
            urlStr = "https://www.googleapis.com/drive/v3/files/${encode(fileId)}?alt=media",
            method = "GET",
            accessToken = accessToken,
        )
        try {
            if (conn.responseCode !in 200..299) {
                val errBody = readBody(conn)
                error(parseErrorMessage(errBody, "Google Drive download failed (${conn.responseCode})."))
            }
            conn.inputStream.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseErrorMessage(raw: String, fallback: String): String {
        return try {
            val errObj = JSONObject(raw).optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty().trim()
            msg.ifBlank { fallback }
        } catch (_: Exception) {
            fallback
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}

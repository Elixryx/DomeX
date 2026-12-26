package com.elixryx.domex

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val changelog: String,
    val apkUrl: String,
)

object UpdateChecker {
    private const val TAG = "UpdateChecker"
    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/Elixryx/DomeX/releases/latest"
    const val CHANNEL_ID = "domex_updates"
    private const val CHANNEL_NAME = "DomeX Updates"
    private const val NOTIFICATION_ID = 4201

    const val EXTRA_SHOW_UPDATE_DIALOG = "show_update_dialog"
    const val EXTRA_UPDATE_VERSION = "update_version"
    const val EXTRA_UPDATE_CHANGELOG = "update_changelog"
    const val EXTRA_UPDATE_APK_URL = "update_apk_url"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun isTrustedUpdateUrl(urlString: String?): Boolean {
        if (urlString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(urlString.trim())
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase() ?: return false
            scheme == "https" && (host in ALLOWED_DOWNLOAD_HOSTS || host.endsWith(".github.com") || host.endsWith(".githubusercontent.com"))
        } catch (_: Exception) {
            false
        }
    }

    fun checkForUpdate(context: Context): UpdateInfo? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(LATEST_RELEASE_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DomeX-Android-Updater")
            }

            if (connection.responseCode !in 200..299) {
                Log.d(TAG, "GitHub release check returned HTTP ${connection.responseCode}")
                return null
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)

            val rawTag = json.optString("tag_name", "").trim()
            if (rawTag.isBlank()) return null
            val latestVersion = rawTag.removePrefix("v").removePrefix("V").trim()
            val currentVersion = getCurrentVersionName(context)

            if (!isNewerVersion(latestVersion, currentVersion)) {
                return null
            }

            val assets = json.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    val candidate = asset.optString("browser_download_url", "").trim()
                    if (isTrustedUpdateUrl(candidate)) {
                        apkUrl = candidate
                        break
                    }
                }
            }

            if (apkUrl.isNullOrBlank()) {
                Log.d(TAG, "No trusted .apk asset found in release $rawTag")
                return null
            }

            val changelog = json.optString("body", "").trim()
                .ifBlank { "A newer version of DomeX is ready to install." }

            UpdateInfo(
                version = latestVersion,
                changelog = changelog,
                apkUrl = apkUrl,
            )
        } catch (e: Exception) {
            Log.d(TAG, "Update check failed: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    fun checkForUpdateAndNotify(context: Context): UpdateInfo? {
        val info = checkForUpdate(context) ?: return null
        showUpdateNotification(context, info)
        return info
    }

    fun showUpdateNotification(context: Context, info: UpdateInfo) {
        ensureNotificationChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SHOW_UPDATE_DIALOG, true)
            putExtra(EXTRA_UPDATE_VERSION, info.version)
            putExtra(EXTRA_UPDATE_CHANGELOG, info.changelog)
            putExtra(EXTRA_UPDATE_APK_URL, info.apkUrl)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = "DomeX ${info.version} is available"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(info.changelog)
            .setStyle(NotificationCompat.BigTextStyle().bigText(info.changelog))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission revoked before posting
        }
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Notifies when a new DomeX release is available on GitHub."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun getCurrentVersionName(context: Context): String {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName ?: BuildConfig.VERSION_NAME
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME
        }
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val latestClean = latest.removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+').trim()
        val currentClean = current.removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+').trim()
        if (latestClean.isBlank() || latestClean == currentClean) return false

        val latestParts = latestClean.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val currentParts = currentClean.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(latestParts.size, currentParts.size)

        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }
}

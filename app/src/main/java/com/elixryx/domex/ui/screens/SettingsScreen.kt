package com.elixryx.domex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elixryx.domex.BuildConfig
import com.elixryx.domex.R
import com.elixryx.domex.data.cloud.GoogleAccountState
import com.elixryx.domex.data.model.ReaderFont
import com.elixryx.domex.data.model.ReadingTheme
import com.elixryx.domex.data.model.UserPreferences
import com.elixryx.domex.ui.components.LimeFilterChip
import com.elixryx.domex.ui.components.MonoMetaLabel
import com.elixryx.domex.ui.components.SplitHeadline
import com.elixryx.domex.ui.components.formatFileSize
import com.elixryx.domex.ui.components.glassCardColor
import com.elixryx.domex.ui.components.highlightTintBackground
import com.elixryx.domex.ui.theme.colorSchemeFor
import com.elixryx.domex.ui.theme.fontFamilyFor
import kotlin.math.roundToInt

private val TTS_LOCALES = listOf(
    "en-US" to "English",
    "es-ES" to "Español",
    "fr-FR" to "Français",
    "de-DE" to "Deutsch",
    "ja-JP" to "日本語",
)

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    isDefaultReader: Boolean,
    hasAllFilesAccess: Boolean,
    googleAccountState: GoogleAccountState,
    onSetDefaultReader: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onToggleDriveAutoBackup: (Boolean) -> Unit,
    onBackupAllToDrive: () -> Unit,
    onRestoreFromDrive: () -> Unit,
    onThemeChange: (ReadingTheme) -> Unit,
    onFontChange: (ReaderFont) -> Unit,
    onFontSizeChange: (Long) -> Unit,
    onLineSpacingChange: (Long) -> Unit,
    onTtsSpeedChange: (Float) -> Unit,
    onTtsLanguageChange: (String) -> Unit,
    onCloudAiConsentChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SplitHeadline(
                        prefix = "Set",
                        accent = "tings",
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    MonoMetaLabel(
                        text = "READING COMFORT · SPEECH · PRIVACY",
                    )
                }
            }

            item {
                Surface(
                    color = if (isDefaultReader) glassCardColor(0.80f) else highlightTintBackground(),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (isDefaultReader) Icons.Rounded.CheckCircle else Icons.Rounded.StarOutline,
                            contentDescription = null,
                            tint = if (isDefaultReader) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (isDefaultReader) "Default Document Reader Active" else "Default Document Reader",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (isDefaultReader) "DomeX opens PDF & office files automatically." else "Tap to set DomeX as your default reader.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isDefaultReader) {
                            Button(
                                onClick = onSetDefaultReader,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("settings_set_default_button"),
                            ) {
                                Text("Set")
                            }
                        }
                    }
                }
            }

            item {
                // Live Typography Preview styled as HTML highlight-tint excerpt card
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MonoMetaLabel(
                            text = "LIVE READER PREVIEW",
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Surface(
                            color = highlightTintBackground(),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = "Clear typography reduces visual fatigue and makes long technical specifications effortless to scan, annotate, and listen to.",
                                fontFamily = fontFamilyFor(prefs.fontEnum),
                                fontSize = prefs.fontSizeSp.toFloat().sp,
                                lineHeight = (prefs.fontSizeSp * prefs.lineSpacingPct / 100f).sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Reading Theme", style = MaterialTheme.typography.titleLarge)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReadingTheme.entries.forEach { theme ->
                                val palette = colorSchemeFor(theme)
                                val selected = prefs.themeEnum == theme
                                Surface(
                                    onClick = { onThemeChange(theme) },
                                    color = palette.background,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp)
                                        .testTag("theme_${theme.name.lowercase()}"),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(palette.primary),
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = theme.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = palette.onBackground,
                                        )
                                    }
                                }
                            }
                        }

                        Text("Typeface", style = MaterialTheme.typography.titleMedium)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderFont.entries.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    pair.forEach { font ->
                                        val selected = prefs.fontEnum == font
                                        Surface(
                                            onClick = { onFontChange(font) },
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(14.dp),
                                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("font_${font.name.lowercase()}"),
                                        ) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(
                                                    text = font.label,
                                                    fontFamily = fontFamilyFor(font),
                                                    style = MaterialTheme.typography.titleMedium,
                                                )
                                                Text(
                                                    text = font.subtitle,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text("Font Size: ${prefs.fontSizeSp} sp", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = prefs.fontSizeSp.toFloat(),
                            onValueChange = { onFontSizeChange(it.roundToInt().toLong()) },
                            valueRange = 12f..28f,
                        )

                        Text("Line Spacing: ${prefs.lineSpacingPct}%", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = prefs.lineSpacingPct.toFloat(),
                            onValueChange = { onLineSpacingChange(it.roundToInt().toLong()) },
                            valueRange = 125f..210f,
                        )
                    }
                }
            }

            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Text-to-Speech", style = MaterialTheme.typography.titleLarge)
                        }
                        Text("Speed: ${String.format("%.2fx", prefs.ttsSpeedPct / 100f)}", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = (prefs.ttsSpeedPct / 100f).coerceIn(0.5f, 2.0f),
                            onValueChange = onTtsSpeedChange,
                            valueRange = 0.5f..2.0f,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TTS_LOCALES.take(4).forEach { (tag, label) ->
                                LimeFilterChip(
                                    label = label,
                                    selected = prefs.ttsLanguage == tag,
                                    onClick = { onTtsLanguageChange(tag) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.consent_cloud_ai_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.consent_cloud_ai_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.cloudAiConsent,
                            onCheckedChange = onCloudAiConsentChange,
                            modifier = Modifier.testTag("cloud_ai_consent_switch"),
                        )
                    }
                }
            }

            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = if (hasAllFilesAccess) Icons.Rounded.CheckCircle else Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = if (hasAllFilesAccess) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (hasAllFilesAccess) "Device Storage Connected" else "Device Storage Access",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (hasAllFilesAccess) {
                                    "Folders are auto-detected and read directly from your own device storage with no duplicate copies."
                                } else {
                                    "Allow access to auto-detect and load document folders straight from your device storage."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!hasAllFilesAccess) {
                            Button(
                                onClick = onRequestAllFilesAccess,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("settings_storage_access_button"),
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (googleAccountState.driveConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Column(Modifier.weight(1f)) {
                                Text("Google Drive Storage", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (googleAccountState.signedIn) {
                                        googleAccountState.email.ifBlank { googleAccountState.displayName }
                                    } else {
                                        "Optional: sign in with Google to safely store & back up documents in your own Google Drive space."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (!googleAccountState.signedIn) {
                            Button(
                                onClick = onGoogleSignIn,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_google_signin_button"),
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign in with Google")
                            }
                        } else {
                            if (googleAccountState.storageLimitBytes > 0L) {
                                val pct = (googleAccountState.storageUsedBytes.toFloat() / googleAccountState.storageLimitBytes.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MonoMetaLabel(
                                        text = "DRIVE SPACE: ${formatFileSize(googleAccountState.storageUsedBytes)} / ${formatFileSize(googleAccountState.storageLimitBytes)}",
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
                                        text = googleAccountState.statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Auto-backup to Drive", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Saves new unencrypted documents inside \"DomeX Documents\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = googleAccountState.autoBackupEnabled,
                                    onCheckedChange = onToggleDriveAutoBackup,
                                    modifier = Modifier.testTag("drive_auto_backup_switch"),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onBackupAllToDrive,
                                    enabled = !googleAccountState.backupBusy,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("drive_backup_now_button"),
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Backup Now")
                                }
                                OutlinedButton(
                                    onClick = onRestoreFromDrive,
                                    enabled = !googleAccountState.backupBusy,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("drive_restore_button"),
                                ) {
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Restore")
                                }
                            }

                            TextButton(
                                onClick = onGoogleSignOut,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("settings_google_signout_button"),
                            ) {
                                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MonoMetaLabel(
                        text = "VERSION ${BuildConfig.VERSION_NAME}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Elixryx",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
    }
}

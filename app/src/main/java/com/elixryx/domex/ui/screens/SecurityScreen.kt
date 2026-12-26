package com.elixryx.domex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.elixryx.domex.data.model.AutoLockTimeout
import com.elixryx.domex.data.model.DocumentRecord
import com.elixryx.domex.data.model.UserPreferences
import com.elixryx.domex.data.security.BiometricStatus
import com.elixryx.domex.ui.components.FormatBadge
import com.elixryx.domex.ui.components.LimeFilterChip
import com.elixryx.domex.ui.components.MonoMetaLabel
import com.elixryx.domex.ui.components.SplitHeadline
import com.elixryx.domex.ui.components.glassCardColor
import com.elixryx.domex.ui.theme.AccentLime
import com.elixryx.domex.ui.theme.OnAccentLime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecurityScreen(
    prefs: UserPreferences,
    hasPinSet: Boolean,
    biometricStatus: BiometricStatus,
    vaultUnlocked: Boolean,
    vaultDocuments: List<DocumentRecord>,
    onSetPasscode: (String) -> Unit,
    onDisableAppLock: () -> Unit,
    onPanicLock: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onRequestEnrollFingerprint: () -> Unit,
    onRequestBiometricVaultUnlock: () -> Unit,
    onSetAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onToggleScreenshotBlocking: (Boolean) -> Unit,
    onUnlockVault: (String) -> Boolean,
    onLockVault: () -> Unit,
    onOpenVaultDoc: (DocumentRecord) -> Unit,
    onRestoreVaultDoc: (DocumentRecord) -> Unit,
    onSecureDeleteDoc: (DocumentRecord) -> Unit,
    onWipeAllData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPinDialog by remember { mutableStateOf(false) }
    var showVaultPrompt by remember { mutableStateOf(false) }
    var showPolicyDialog by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SplitHeadline(
                        prefix = "Secu",
                        accent = "rity",
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    MonoMetaLabel(
                        text = "AES-256-GCM · KEYSTORE VAULT · PLAY PROTECT READY",
                    )
                }
            }

            // Status Banner + Panic Lock
            item {
                Surface(
                    color = Color(0xFF0D1017),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, Color(0xFF32394A)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(AccentLime),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = "Protected", tint = OnAccentLime, modifier = Modifier.size(26.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            val lockActive = hasPinSet || (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY)
                            Text(
                                text = if (lockActive) "Shield Active · AES-256" else "Setup App Lock",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(0xFFF5F7FA),
                            )
                            Text(
                                text = when {
                                    hasPinSet && prefs.biometricEnabled -> "Fingerprint + PIN active · Stored locally on device."
                                    prefs.biometricEnabled && biometricStatus == BiometricStatus.READY -> "Local fingerprint lock active · Never leaves your device."
                                    hasPinSet -> "PBKDF2-SHA256 passcode + Keystore vault ready."
                                    else -> "Enable Fingerprint or add a PIN to lock DomeX."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFB8C0D0),
                            )
                        }
                        if (hasPinSet || (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY)) {
                            Button(
                                onClick = onPanicLock,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentLime,
                                    contentColor = OnAccentLime,
                                ),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("panic_lock_button"),
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Lock")
                            }
                        }
                    }
                }
            }

            // App Lock Controls
            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("App Lock & Auto-Lock", style = MaterialTheme.typography.titleLarge)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { showPinDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("setup_pin_button"),
                            ) {
                                Text(if (hasPinSet) "Change PIN / Password" else "Set PIN / Password")
                            }
                            if (hasPinSet) {
                                OutlinedButton(
                                    onClick = onDisableAppLock,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Disable")
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(
                                Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                tint = if (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Fingerprint Lock (Device-Local)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = when (biometricStatus) {
                                        BiometricStatus.READY -> "Stored only in this device's secure hardware — never uploaded."
                                        BiometricStatus.NOT_ENROLLED -> "Fingerprint sensor detected. Add a fingerprint in device Settings to enable."
                                        BiometricStatus.UNAVAILABLE -> "No fingerprint sensor available on this device."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.biometricEnabled && biometricStatus == BiometricStatus.READY,
                                enabled = biometricStatus == BiometricStatus.READY,
                                onCheckedChange = onToggleBiometric,
                                modifier = Modifier.testTag("biometric_switch"),
                            )
                        }
                        if (biometricStatus == BiometricStatus.NOT_ENROLLED) {
                            OutlinedButton(
                                onClick = onRequestEnrollFingerprint,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("enroll_fingerprint_button"),
                            ) {
                                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Set Up Fingerprint in Settings")
                            }
                        }

                        Text("Auto-Lock After Inactivity", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AutoLockTimeout.entries.forEach { t ->
                                LimeFilterChip(
                                    label = t.label,
                                    selected = prefs.timeoutEnum == t,
                                    onClick = { onSetAutoLockTimeout(t) },
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text("Screenshot Blocking (FLAG_SECURE)", style = MaterialTheme.typography.titleMedium)
                                Text("Blocks screen captures on Lock, Security, and encrypted files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = prefs.screenshotBlockingEnabled,
                                onCheckedChange = onToggleScreenshotBlocking,
                                modifier = Modifier.testTag("flag_secure_switch"),
                            )
                        }
                    }
                }
            }

            // Hidden Vault Folder
            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val vaultProtected = hasPinSet || (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Icon(
                                imageVector = if (vaultUnlocked || !vaultProtected) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Hidden Vault (${vaultDocuments.size})", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Encrypted with Android Keystore AES-256-GCM and hidden from Library & search.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (vaultProtected) {
                                TextButton(onClick = {
                                    when {
                                        vaultUnlocked -> onLockVault()
                                        prefs.biometricEnabled && biometricStatus == BiometricStatus.READY -> onRequestBiometricVaultUnlock()
                                        else -> showVaultPrompt = true
                                    }
                                }) {
                                    Text(if (vaultUnlocked) "Lock" else "Unlock")
                                }
                            }
                        }

                        if (vaultProtected && !vaultUnlocked) {
                            OutlinedButton(
                                onClick = {
                                    if (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY) {
                                        onRequestBiometricVaultUnlock()
                                    } else {
                                        showVaultPrompt = true
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("unlock_vault_button"),
                            ) {
                                Icon(
                                    imageVector = if (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY) Icons.Rounded.Fingerprint else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(if (prefs.biometricEnabled && biometricStatus == BiometricStatus.READY) "Unlock Vault with Fingerprint" else "Unlock Hidden Vault")
                            }
                        } else if (vaultDocuments.isEmpty()) {
                            Text(
                                text = "Your Vault is empty. Tap the options menu on any document in Library to move it here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            vaultDocuments.forEach { doc ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FormatBadge(doc.formatEnum)
                                        Text(
                                            text = doc.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { onOpenVaultDoc(doc) }) { Text("Open") }
                                        IconButton(onClick = { onRestoreVaultDoc(doc) }) {
                                            Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore to Library")
                                        }
                                        IconButton(onClick = { onSecureDeleteDoc(doc) }) {
                                            Icon(Icons.Rounded.DeleteForever, contentDescription = "Secure erase", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Google Play Protect Compliance Checklist
            item {
                Surface(
                    color = glassCardColor(0.78f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text("Google Play Protect Compliance", style = MaterialTheme.typography.titleLarge)
                        }
                        ComplianceRow("No login or account required — local-first Room DB")
                        ComplianceRow("Zero broad storage permissions (SAF & Photo Picker only)")
                        ComplianceRow("No SMS, call logs, contacts, or background location")
                        ComplianceRow("No dynamic code loading (.dex/.jar/.so) or hidden scripts")
                        ComplianceRow("android:allowBackup=\"false\" protects private documents")
                        ComplianceRow("AES-256-GCM + Android Keystore + FLAG_SECURE protection")
                        OutlinedButton(
                            onClick = { showPolicyDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("privacy_policy_button"),
                        ) {
                            Icon(Icons.Rounded.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Data Safety, Privacy Policy & Terms")
                        }
                    }
                }
            }

            // One-Tap Data Wipe
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("One-Tap Delete All App Data", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                        Text(
                            text = "Securely zero-overwrites and deletes every imported document, vault item, annotation, and passcode on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = { showWipeConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wipe_all_data_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Erase All Data")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showPinDialog) {
        SetPasscodeDialog(
            onSave = {
                onSetPasscode(it)
                showPinDialog = false
            },
            onDismiss = { showPinDialog = false },
        )
    }

    if (showVaultPrompt) {
        VaultUnlockDialog(
            onVerify = onUnlockVault,
            onDismiss = { showVaultPrompt = false },
        )
    }

    if (showPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPolicyDialog = false },
            title = { Text("Data Safety & Privacy Policy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No Account Required: DomeX works completely without sign-in or personal profile collection.")
                    Text("On-Device Storage: Documents, PDFs, signatures, redactions, highlights, and vault items live strictly in app-private storage (allowBackup=false).")
                    Text("Offline & Optional Cloud AI: OCR works 100% offline via bundled ML Kit. Only when Cloud AI Processing is enabled in Settings are excerpts sent securely to Gemini via Firebase AI Logic with App Check verification.")
                    Text("No Ads / No Trackers: Zero third-party advertising SDKs, zero analytics profiling, and zero sensitive permissions.")
                    Text("User Control: Delete individual documents with zero-overwrite secure erase, or wipe everything in one tap.")
                }
            },
            confirmButton = { Button(onClick = { showPolicyDialog = false }) { Text("Close") } },
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Erase All DomeX Data?") },
            text = { Text("This action permanently zero-overwrites and deletes all documents, vault items, highlights, AI history, and your passcode. It cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onWipeAllData()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete Everything") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ComplianceRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SetPasscodeDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set DomeX Passcode") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Minimum 4 characters. Stored only as a salted PBKDF2-SHA256 hash.")
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; err = null },
                    label = { Text("New PIN / Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it; err = null },
                    label = { Text("Confirm PIN / Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length < 4 -> err = "Enter at least 4 characters."
                        pin != confirm -> err = "Passcodes do not match."
                        else -> onSave(pin)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun VaultUnlockDialog(onVerify: (String) -> Boolean, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unlock Hidden Vault") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; err = null },
                    label = { Text("App Passcode") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onVerify(pin)) onDismiss() else err = "Incorrect passcode."
                }
            ) { Text("Unlock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

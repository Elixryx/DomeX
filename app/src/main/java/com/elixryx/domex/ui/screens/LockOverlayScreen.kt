package com.elixryx.domex.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elixryx.domex.ui.components.AmbientGlassBackdrop
import com.elixryx.domex.ui.components.SplitHeadline
import com.elixryx.domex.ui.components.glassCardColor

@Composable
fun LockOverlayScreen(
    errorMessage: String?,
    hasPinSet: Boolean,
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    onSubmitPasscode: (String) -> Unit,
    onRequestBiometric: () -> Unit,
    onClearError: () -> Unit,
) {
    var passcode by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(biometricEnabled, biometricAvailable) {
        if (biometricEnabled && biometricAvailable) {
            onRequestBiometric()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientGlassBackdrop()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = glassCardColor(0.80f),
                tonalElevation = 0.dp,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(id = com.elixryx.domex.R.drawable.ic_domex_docs_logo),
                        contentDescription = "DomeX logo",
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SplitHeadline(
                            prefix = "Dome",
                            accent = "X Locked",
                            style = MaterialTheme.typography.headlineLarge,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (hasPinSet) {
                                "Verify with your fingerprint or enter your PIN to unlock DomeX."
                            } else {
                                "Touch your device fingerprint sensor to unlock DomeX."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                if (hasPinSet) {
                    OutlinedTextField(
                        value = passcode,
                        onValueChange = {
                            passcode = it
                            if (errorMessage != null) onClearError()
                        },
                        label = { Text("PIN or Password") },
                        singleLine = true,
                        isError = !errorMessage.isNullOrBlank(),
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { visible = !visible }) {
                                Icon(
                                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (visible) "Hide passcode" else "Show passcode",
                                )
                            }
                        },
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (passcode.isNotEmpty()) {
                                    onSubmitPasscode(passcode)
                                    passcode = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lock_passcode_input"),
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }

                if (hasPinSet) {
                    Button(
                        onClick = {
                            onSubmitPasscode(passcode)
                            passcode = ""
                        },
                        enabled = passcode.length >= 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("lock_unlock_button"),
                    ) {
                        Text("Unlock DomeX")
                    }
                }

                if (biometricEnabled && biometricAvailable) {
                    if (hasPinSet) {
                        OutlinedButton(
                            onClick = onRequestBiometric,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("lock_biometric_button"),
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Use Fingerprint")
                        }
                    } else {
                        Button(
                            onClick = onRequestBiometric,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("lock_biometric_button"),
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock with Fingerprint")
                        }
                    }
                }
            }
        }
    }
    }
}

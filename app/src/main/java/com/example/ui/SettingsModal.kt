package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.SyncState
import com.example.model.TelegramAccountConfig
import com.example.model.TelegramAuthStep
import com.example.ui.theme.LocalVaultColors
import com.example.ui.theme.StatusConnected

@Composable
fun SettingsModal(
    config: TelegramAccountConfig,
    authStep: TelegramAuthStep,
    isAuthLoading: Boolean,
    syncState: SyncState,
    onDismiss: () -> Unit,
    onSendCode: (apiId: String, apiHash: String, phoneNumber: String) -> Unit,
    onVerifyCode: (code: String) -> Unit,
    onVerifyPassword: (password: String) -> Unit,
    onClearAuthError: () -> Unit,
    onSyncSavedMessages: () -> Unit,
    onLogoutTelegram: () -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onResetDemo: () -> Unit
) {
    val vaultColors = LocalVaultColors.current
    var apiId by remember(config.apiId) { mutableStateOf(config.apiId) }
    var apiHash by remember(config.apiHash) { mutableStateOf(config.apiHash) }
    var phoneNumber by remember(config.phoneNumber) { mutableStateOf(config.phoneNumber) }
    var verificationCode by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showHash by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }

    val effectiveStep = when (authStep) {
        is TelegramAuthStep.Error -> authStep.previousStep
        else -> authStep
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .border(1.dp, vaultColors.border, RoundedCornerShape(14.dp)),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Account & Settings", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close account settings")
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Demo Mode Toggle Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(vaultColors.subtleSurface)
                            .border(1.dp, vaultColors.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Demo Mode", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (config.isSessionAuthorized) {
                                    "Toggle off to browse and upload directly to your Saved Messages."
                                } else {
                                    "Active until you sign in with your personal Telegram account."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.demoMode,
                            onCheckedChange = onToggleDemoMode,
                            enabled = config.isSessionAuthorized || !config.demoMode,
                            modifier = Modifier.testTag("demo_mode_switch")
                        )
                    }

                    if (config.demoMode) {
                        TextButton(onClick = onResetDemo) {
                            Text("Restore Default Demo Files")
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)

                    Text(
                        "PERSONAL TELEGRAM ACCOUNT (SAVED MESSAGES)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (authStep is TelegramAuthStep.Error) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(10.dp)
                                .testTag("telegram_auth_error_banner"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ErrorOutline,
                                null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = authStep.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onClearAuthError, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Outlined.Close, "Dismiss error", Modifier.size(14.dp))
                            }
                        }
                    }

                    if (config.isSessionAuthorized || authStep is TelegramAuthStep.Ready) {
                        val ready = authStep as? TelegramAuthStep.Ready
                        val accountDisplay = ready?.let {
                            if (it.username.isNotBlank()) "@${it.username.removePrefix("@")}"
                            else it.phoneNumber.ifBlank { config.accountLabel }
                        } ?: config.accountLabel
                        val fullName = ready?.displayName?.ifBlank { config.displayName } ?: config.displayName

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(vaultColors.subtleSurface)
                                .border(1.dp, vaultColors.border, RoundedCornerShape(10.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(StatusConnected.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.PersonOutline,
                                        contentDescription = null,
                                        tint = StatusConnected
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = accountDisplay,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            fullName.takeIf { it.isNotBlank() },
                                            "Saved Messages · Up to 2 GB/file"
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onSyncSavedMessages,
                                    enabled = syncState !is SyncState.Syncing,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("sync_saved_messages_button")
                                ) {
                                    if (syncState is SyncState.Syncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Syncing…")
                                    } else {
                                        Icon(Icons.Outlined.Sync, null, Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sync Saved Messages")
                                    }
                                }

                                OutlinedButton(
                                    onClick = onLogoutTelegram,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .height(44.dp)
                                        .testTag("logout_telegram_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Logout, null, Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Log Out")
                                }
                            }

                            when (syncState) {
                                is SyncState.Success -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.CheckCircleOutline,
                                            null,
                                            tint = StatusConnected,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Indexed ${syncState.syncedCount} new files (${syncState.skippedCount} already synced).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                is SyncState.Error -> {
                                    Text(
                                        text = syncState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                else -> Unit
                            }
                        }
                    } else {
                        // Multi-step Telegram Login Wizard (never blocks form with fullscreen spinner)
                        when (effectiveStep) {
                            is TelegramAuthStep.WaitCode -> {
                                Text(
                                    text = "Step 2 of 2 · Verification Code",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Enter the 5-digit login code sent to your Telegram app for ${effectiveStep.phoneNumber}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = verificationCode,
                                    onValueChange = { if (it.length <= 8) verificationCode = it.filter(Char::isDigit) },
                                    label = { Text("Verification Code") },
                                    placeholder = { Text("12345") },
                                    enabled = !isAuthLoading,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("telegram_code_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onLogoutTelegram() },
                                        enabled = !isAuthLoading,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Text("Start Over")
                                    }
                                    Button(
                                        onClick = { onVerifyCode(verificationCode) },
                                        enabled = !isAuthLoading && verificationCode.length >= 4,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .testTag("verify_code_button")
                                    ) {
                                        if (isAuthLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Verifying…")
                                        } else {
                                            Text("Verify Code")
                                        }
                                    }
                                }
                            }

                            is TelegramAuthStep.WaitPassword -> {
                                Text(
                                    text = "Step 3 · Two-Step Verification",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (effectiveStep.passwordHint.isNotBlank()) {
                                        "Your Telegram account requires a 2FA password. Hint: ${effectiveStep.passwordHint}"
                                    } else {
                                        "Your Telegram account has Two-Step Verification enabled. Enter your cloud password."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("2FA Password") },
                                    enabled = !isAuthLoading,
                                    singleLine = true,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = "Toggle password visibility"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("telegram_2fa_input")
                                )
                                Button(
                                    onClick = { onVerifyPassword(password) },
                                    enabled = !isAuthLoading && password.isNotBlank(),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("verify_password_button")
                                ) {
                                    if (isAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Unlocking…")
                                    } else {
                                        Text("Unlock Account")
                                    }
                                }
                            }

                            else -> {
                                // Step 1: API ID, API Hash, Phone Number (always visible when not signed in)
                                Text(
                                    text = "Step 1 · Telegram Account Login",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Enter your API ID and API Hash from my.telegram.org along with your phone number. Session credentials stay encrypted locally.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedTextField(
                                    value = apiId,
                                    onValueChange = { apiId = it.filter(Char::isDigit) },
                                    label = { Text("API ID") },
                                    placeholder = { Text("12345678") },
                                    enabled = !isAuthLoading,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("api_id_input")
                                )

                                OutlinedTextField(
                                    value = apiHash,
                                    onValueChange = { apiHash = it },
                                    label = { Text("API Hash") },
                                    placeholder = { Text("0123456789abcdef...") },
                                    enabled = !isAuthLoading,
                                    singleLine = true,
                                    visualTransformation = if (showHash) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showHash = !showHash }) {
                                            Icon(
                                                imageVector = if (showHash) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = "Toggle API hash visibility"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("api_hash_input")
                                )

                                OutlinedTextField(
                                    value = phoneNumber,
                                    onValueChange = { phoneNumber = it },
                                    label = { Text("Phone Number (with country code)") },
                                    placeholder = { Text("+15551234567") },
                                    enabled = !isAuthLoading,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phone_number_input")
                                )

                                Button(
                                    onClick = { onSendCode(apiId, apiHash, phoneNumber) },
                                    enabled = !isAuthLoading && apiId.isNotBlank() && apiHash.isNotBlank() && phoneNumber.isNotBlank(),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("send_code_button")
                                ) {
                                    if (isAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sending Code…")
                                    } else {
                                        Text("Send Code")
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = vaultColors.borderSubtle)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

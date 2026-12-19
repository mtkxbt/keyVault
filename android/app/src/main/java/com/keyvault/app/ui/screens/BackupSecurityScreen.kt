package com.keyvault.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.VaultCrypto
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.SecuritySettings
import com.keyvault.app.ui.components.KeyVaultConfirmDialog
import com.keyvault.app.ui.components.NumericPinField
import com.keyvault.app.ui.components.PrimaryPillButton
import com.keyvault.app.ui.components.SecondaryPillButton
import com.keyvault.app.ui.components.SelectOption
import com.keyvault.app.ui.components.VaultSelectDropdown
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val POLICY_AUTO_LOCK_OPTIONS = listOf(
    SelectOption(1, "1 minute"),
    SelectOption(5, "5 minutes"),
    SelectOption(15, "15 minutes"),
)

private val POLICY_MAX_ATTEMPTS_OPTIONS = listOf(
    SelectOption(3, "3 tries"),
    SelectOption(5, "5 tries"),
    SelectOption(10, "10 tries"),
)

@Composable
fun BackupSecurityScreen(
    envelope: SealedVaultEnvelope,
    isProcessing: Boolean,
    onExportToUri: suspend (Uri) -> Result<Unit>,
    onReadEnvelopeUri: suspend (Uri) -> Result<SealedVaultEnvelope>,
    onImportEnvelope: suspend (SealedVaultEnvelope, String) -> Result<Unit>,
    onRotatePin: suspend (String, String) -> Result<Unit>,
    onUpdateSettings: (SecuritySettings) -> Unit,
    onWipeVault: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    val scope = rememberCoroutineScope()

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var pendingBackup by remember { mutableStateOf<SealedVaultEnvelope?>(null) }
    var backupPin by remember { mutableStateOf("") }

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }

    var autoLockMinutes by remember(envelope.securityState.autoLockMinutes) {
        mutableIntStateOf(envelope.securityState.autoLockMinutes)
    }
    var maxAttempts by remember(envelope.securityState.maxAttempts) {
        mutableIntStateOf(envelope.securityState.maxAttempts)
    }
    var confirmWipe by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(5000L)
            statusMessage = null
        }
    }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            delay(5000L)
            errorMessage = null
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        errorMessage = null
        scope.launch {
            onExportToUri(uri).onSuccess {
                statusMessage = "Encrypted .ksv backup downloaded."
            }.onFailure { err ->
                errorMessage = err.message ?: "Failed to save .ksv backup."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        errorMessage = null
        statusMessage = null
        scope.launch {
            onReadEnvelopeUri(uri).onSuccess { parsed ->
                pendingBackup = parsed
                backupPin = ""
            }.onFailure { err ->
                errorMessage = err.message ?: "Could not parse backup file."
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .widthIn(max = 896.dp)
                    .fillMaxWidth(),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoCol = maxWidth >= 600.dp

                val exportCard: @Composable (Modifier) -> Unit = { mod ->
                    SettingsSectionCard(
                        title = "Export",
                        description = "Save an encrypted .ksv copy of your vault to this device.",
                        modifier = mod,
                    ) {
                        PrimaryPillButton(
                            label = "Download .ksv",
                            onClick = {
                                errorMessage = null
                                val dateStamp = LocalDate.now().toString()
                                exportLauncher.launch("keyvault-backup-$dateStamp.ksv")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                val importCard: @Composable (Modifier) -> Unit = { mod ->
                    SettingsSectionCard(
                        title = "Import",
                        description = "Restore entries from an encrypted .ksv backup using its numeric PIN.",
                        modifier = mod,
                    ) {
                        AnimatedContent(
                            targetState = pendingBackup != null,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "import_panel",
                        ) { hasBackup ->
                            if (!hasBackup) {
                                SecondaryPillButton(
                                    label = "Select .ksv",
                                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    NumericPinField(
                                        value = backupPin,
                                        onValueChange = { backupPin = it },
                                        placeholder = "Enter backup numeric PIN",
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        SecondaryPillButton(
                                            label = "Cancel",
                                            onClick = {
                                                pendingBackup = null
                                                backupPin = ""
                                            },
                                            height = 40.dp,
                                            modifier = Modifier.weight(1f),
                                        )
                                        PrimaryPillButton(
                                            label = "Restore",
                                            onClick = {
                                                val backup = pendingBackup ?: return@PrimaryPillButton
                                                errorMessage = null
                                                if (!VaultCrypto.isValidNumericPin(backupPin)) {
                                                    errorMessage =
                                                        "Backup PIN must contain only numbers (${VaultCrypto.PIN_MIN_LENGTH}–${VaultCrypto.PIN_MAX_LENGTH} digits)."
                                                    return@PrimaryPillButton
                                                }
                                                scope.launch {
                                                    onImportEnvelope(backup, backupPin).onSuccess {
                                                        pendingBackup = null
                                                        backupPin = ""
                                                        statusMessage = "Encrypted backup restored."
                                                    }.onFailure { err ->
                                                        errorMessage =
                                                            err.message ?: "Backup PIN verification failed."
                                                    }
                                                }
                                            },
                                            isBusy = isProcessing,
                                            height = 40.dp,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val pinCard: @Composable (Modifier) -> Unit = { mod ->
                    val canUpdate = !isProcessing &&
                        VaultCrypto.isValidNumericPin(currentPin) &&
                        newPin.isNotEmpty() &&
                        newPin == confirmNewPin
                    SettingsSectionCard(
                        title = "Update Master PIN",
                        description = "Change your numeric PIN and re-encrypt the entire vault with a new salt.",
                        modifier = mod,
                    ) {
                        NumericPinField(
                            value = currentPin,
                            onValueChange = { currentPin = it },
                            placeholder = "Current Master PIN",
                        )
                        NumericPinField(
                            value = newPin,
                            onValueChange = { newPin = it },
                            placeholder = "New Master PIN (4-16)",
                            showVisibilityToggle = true,
                        )
                        NumericPinField(
                            value = confirmNewPin,
                            onValueChange = { confirmNewPin = it },
                            placeholder = "Confirm Master PIN",
                        )
                        PrimaryPillButton(
                            label = "Update",
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                if (!VaultCrypto.isValidNumericPin(currentPin)) {
                                    errorMessage =
                                        "Current PIN must contain only numbers (${VaultCrypto.PIN_MIN_LENGTH}–${VaultCrypto.PIN_MAX_LENGTH} digits)."
                                    return@PrimaryPillButton
                                }
                                if (!VaultCrypto.isValidNumericPin(newPin)) {
                                    errorMessage =
                                        "New PIN must contain only numbers (${VaultCrypto.PIN_MIN_LENGTH}–${VaultCrypto.PIN_MAX_LENGTH} digits)."
                                    return@PrimaryPillButton
                                }
                                if (newPin != confirmNewPin) {
                                    errorMessage = "New PIN confirmation does not match."
                                    return@PrimaryPillButton
                                }
                                val cur = currentPin
                                val nxt = newPin
                                scope.launch {
                                    onRotatePin(cur, nxt).onSuccess {
                                        currentPin = ""
                                        newPin = ""
                                        confirmNewPin = ""
                                        statusMessage = "Master PIN updated and vault re-encrypted."
                                    }.onFailure { err ->
                                        errorMessage = err.message ?: "Current PIN is incorrect."
                                    }
                                }
                            },
                            enabled = canUpdate,
                            isBusy = isProcessing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                val policyCard: @Composable (Modifier) -> Unit = { mod ->
                    SettingsSectionCard(
                        title = "Policy",
                        description = "Configure inactivity auto-lock timing and the failed-attempt wipe limit.",
                        modifier = mod,
                    ) {
                        VaultSelectDropdown(
                            selectedValue = autoLockMinutes,
                            options = POLICY_AUTO_LOCK_OPTIONS,
                            valuePrefix = "Auto Lock",
                            placeholder = "Auto Lock",
                            onSelect = { autoLockMinutes = it },
                        )
                        VaultSelectDropdown(
                            selectedValue = maxAttempts,
                            options = POLICY_MAX_ATTEMPTS_OPTIONS,
                            valuePrefix = "Reset On Failure",
                            placeholder = "Reset On Failure",
                            onSelect = { maxAttempts = it },
                        )
                        SecondaryPillButton(
                            label = "Save",
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                onUpdateSettings(
                                    SecuritySettings(
                                        maxAttempts = maxAttempts,
                                        autoLockMinutes = autoLockMinutes,
                                    ),
                                )
                                statusMessage = "Vault security policy updated."
                            },
                            enabled = !isProcessing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (twoCol) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            exportCard(Modifier.weight(1f))
                            importCard(Modifier.weight(1f))
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            pinCard(Modifier.weight(1f))
                            policyCard(Modifier.weight(1f))
                        }
                    } else {
                        exportCard(Modifier.fillMaxWidth())
                        importCard(Modifier.fillMaxWidth())
                        pinCard(Modifier.fillMaxWidth())
                        policyCard(Modifier.fillMaxWidth())
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.dividerSoft)

            // Danger Zone: Delete Vault
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderHairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                ) {
                    val rowLayout = maxWidth >= 520.dp
                    if (rowLayout) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "Delete Vault",
                                    color = colors.ink,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.37).sp,
                                )
                                Text(
                                    text = "Permanently erase all encrypted vault data from this device.",
                                    color = colors.inkMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 19.5.sp,
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            DeleteVaultButton(onClick = { confirmWipe = true })
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Delete Vault",
                                    color = colors.ink,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.37).sp,
                                )
                                Text(
                                    text = "Permanently erase all encrypted vault data from this device.",
                                    color = colors.inkMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 19.5.sp,
                                )
                            }
                            DeleteVaultButton(
                                onClick = { confirmWipe = true },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        }

        val activeToastMessage = errorMessage ?: statusMessage
        val activeToastIsError = errorMessage != null
        AnimatedVisibility(
            visible = activeToastMessage != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            FloatingAlertToast(
                message = activeToastMessage.orEmpty(),
                isError = activeToastIsError,
                onDismiss = {
                    if (activeToastIsError) {
                        errorMessage = null
                    } else {
                        statusMessage = null
                    }
                },
            )
        }
    }

    KeyVaultConfirmDialog(
        open = confirmWipe,
        title = "Delete Vault",
        description = "Permanently wipe this vault unless you have a .ksv backup?",
        confirmLabel = "Confirm Wipe",
        isBusy = isProcessing,
        onCancel = { confirmWipe = false },
        onConfirm = {
            onWipeVault()
            confirmWipe = false
        },
    )
}

@Composable
private fun SettingsSectionCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderHairline),
        modifier = modifier,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    color = colors.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.37).sp,
                )
                Text(
                    text = description,
                    color = colors.inkMuted,
                    fontSize = 12.sp,
                    lineHeight = 19.5.sp,
                )
            }
            content()
        }
    }
}

@Composable
private fun DeleteVaultButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKeyVaultColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.dangerSoft,
            contentColor = colors.danger,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = modifier
            .height(40.dp)
            .pressScale(interactionSource),
    ) {
        Text(
            text = "Delete",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun FloatingAlertToast(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderHairline),
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 448.dp)
            .fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = if (isError) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = if (isError) colors.danger else colors.accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = message,
                color = if (isError) colors.danger else colors.ink,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontWeight = if (isError) FontWeight.SemiBold else FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = if (isError) "Close error message" else "Close message",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

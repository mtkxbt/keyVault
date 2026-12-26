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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.VaultCrypto
import com.keyvault.app.model.ImportMode
import com.keyvault.app.model.ImportVaultResult
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.SecuritySettings
import com.keyvault.app.ui.components.AUTO_LOCK_OPTIONS
import com.keyvault.app.ui.components.KeyVaultConfirmDialog
import com.keyvault.app.ui.components.MAX_ATTEMPTS_OPTIONS
import com.keyvault.app.ui.components.NumericPinField
import com.keyvault.app.ui.components.PrimaryPillButton
import com.keyvault.app.ui.components.SecondaryPillButton
import com.keyvault.app.ui.UsbSyncUiState
import com.keyvault.app.ui.components.SelectOption
import com.keyvault.app.ui.components.VaultSelectDropdown
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.KeyVaultSpacing
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun BackupSecurityScreen(
    envelope: SealedVaultEnvelope,
    currentSeedCount: Int,
    isProcessing: Boolean,
    onExportToUri: suspend (Uri) -> Result<Unit>,
    onReadEnvelopeUri: suspend (Uri) -> Result<SealedVaultEnvelope>,
    onImportEnvelope: suspend (SealedVaultEnvelope, String, ImportMode) -> Result<ImportVaultResult>,
    onRotatePin: suspend (String, String) -> Result<Unit>,
    onUpdateSettings: suspend (SecuritySettings) -> Result<Unit>,
    onWipeVault: () -> Unit,
    usbSyncState: UsbSyncUiState,
    onStartUsbSync: () -> Unit,
    onVerifyUsbPin: (String) -> Unit,
    onApplyUsbSync: (ImportMode) -> Unit,
    onDismissUsbSync: () -> Unit,
    onUserInteraction: () -> Unit = {},
) {
    val colors = LocalKeyVaultColors.current
    val scope = rememberCoroutineScope()

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var pendingBackup by remember { mutableStateOf<SealedVaultEnvelope?>(null) }
    var backupPin by remember { mutableStateOf("") }
    var importMode by remember { mutableStateOf(ImportMode.MERGE) }
    var confirmReplace by remember { mutableStateOf(false) }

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

    val autoLockOptions = remember(autoLockMinutes) {
        if (AUTO_LOCK_OPTIONS.any { it.value == autoLockMinutes }) {
            AUTO_LOCK_OPTIONS
        } else {
            (AUTO_LOCK_OPTIONS + SelectOption(
                autoLockMinutes,
                if (autoLockMinutes == 1) "1 minute" else "$autoLockMinutes minutes",
            )).sortedBy { it.value }
        }
    }
    val maxAttemptsOptions = remember(maxAttempts) {
        if (MAX_ATTEMPTS_OPTIONS.any { it.value == maxAttempts }) {
            MAX_ATTEMPTS_OPTIONS
        } else {
            (MAX_ATTEMPTS_OPTIONS + SelectOption(
                maxAttempts,
                if (maxAttempts == 1) "1 try" else "$maxAttempts tries",
            )).sortedBy { it.value }
        }
    }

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
                statusMessage = "Backup downloaded."
            }.onFailure { err ->
                errorMessage = err.message ?: "Could not save backup."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null || isProcessing) return@rememberLauncherForActivityResult
        errorMessage = null
        statusMessage = null
        scope.launch {
            onReadEnvelopeUri(uri).onSuccess { parsed ->
                pendingBackup = parsed
                backupPin = ""
                importMode = ImportMode.MERGE
                confirmReplace = false
            }.onFailure { err ->
                errorMessage = err.message ?: "Could not read backup file."
            }
        }
    }

    val executeImport: (ImportMode) -> Unit = { mode ->
        val backup = pendingBackup
        if (backup != null && !isProcessing) {
            errorMessage = null
            scope.launch {
                onImportEnvelope(backup, backupPin, mode).onSuccess { result ->
                    pendingBackup = null
                    backupPin = ""
                    importMode = ImportMode.MERGE
                    confirmReplace = false
                    statusMessage = if (result.mode == ImportMode.MERGE) {
                        if (result.addedCount == 0) {
                            "No new entries found."
                        } else {
                            val addedLabel =
                                if (result.addedCount == 1) "1 seed" else "${result.addedCount} seeds"
                            val skippedSuffix =
                                if (result.skippedCount > 0) " (${result.skippedCount} skipped)" else ""
                            "Merged $addedLabel$skippedSuffix."
                        }
                    } else {
                        "Vault replaced."
                    }
                }.onFailure { err ->
                    confirmReplace = false
                    errorMessage = err.message ?: "Backup PIN failed."
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            val horizontalPadding = when {
                maxWidth >= 1024.dp -> KeyVaultSpacing.gutterDesktop
                maxWidth >= 640.dp -> KeyVaultSpacing.gutterTablet
                else -> KeyVaultSpacing.gutterMobile
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.section),
                modifier = Modifier
                    .widthIn(max = 896.dp)
                    .fillMaxWidth()
                    .padding(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = KeyVaultSpacing.pageYTop,
                        bottom = KeyVaultSpacing.pageYBottom,
                    ),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoCol = maxWidth >= 600.dp

                val exportCard: @Composable (Modifier, Boolean) -> Unit = { mod, nested ->
                    SettingsSectionCard(
                        title = "Export",
                        description = "Save an encrypted .ksv file.",
                        modifier = mod,
                        nested = nested,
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

                val importCard: @Composable (Modifier, Boolean) -> Unit = { mod, nested ->
                    SettingsSectionCard(
                        title = "Import",
                        description = "Merge or replace from a .ksv file.",
                        modifier = mod,
                        nested = nested,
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
                                    enabled = !isProcessing,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(CircleShape)
                                            .background(colors.surfaceSubtle)
                                            .padding(4.dp),
                                    ) {
                                        val isMerge = importMode == ImportMode.MERGE
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isMerge) colors.surface else colors.surfaceSubtle,
                                                )
                                                .clickable(enabled = !isProcessing) { importMode = ImportMode.MERGE },
                                        ) {
                                            Text(
                                                text = "Merge",
                                                color = if (isMerge) colors.ink else colors.inkMuted,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        val isReplace = importMode == ImportMode.REPLACE
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isReplace) colors.dangerSoft else colors.surfaceSubtle,
                                                )
                                                .clickable(enabled = !isProcessing) { importMode = ImportMode.REPLACE },
                                        ) {
                                            Text(
                                                text = "Replace",
                                                color = if (isReplace) colors.danger else colors.inkMuted,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }

                                    Text(
                                        text = if (importMode == ImportMode.MERGE) {
                                            "Adds missing seeds."
                                        } else {
                                            "Replaces vault, PIN, and policy."
                                        },
                                        color = colors.inkMuted,
                                        fontSize = 12.sp,
                                        lineHeight = 19.5.sp,
                                    )

                                    NumericPinField(
                                        value = backupPin,
                                        onValueChange = {
                                            backupPin = it
                                            onUserInteraction()
                                        },
                                        enabled = !isProcessing,
                                        placeholder = "Backup PIN",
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
                                                importMode = ImportMode.MERGE
                                                confirmReplace = false
                                            },
                                            enabled = !isProcessing,
                                            height = 40.dp,
                                            modifier = Modifier.weight(1f),
                                        )
                                        val submitAction: () -> Unit = {
                                            errorMessage = null
                                            if (!VaultCrypto.isValidNumericPin(backupPin)) {
                                                errorMessage =
                                                    "Backup PIN must be ${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits."
                                            } else if (importMode == ImportMode.REPLACE) {
                                                confirmReplace = true
                                            } else {
                                                executeImport(ImportMode.MERGE)
                                            }
                                        }
                                        if (importMode == ImportMode.REPLACE) {
                                            val replaceInteraction = remember { MutableInteractionSource() }
                                            Button(
                                                onClick = submitAction,
                                                enabled = !isProcessing,
                                                interactionSource = replaceInteraction,
                                                shape = CircleShape,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = colors.dangerSoft,
                                                    contentColor = colors.danger,
                                                ),
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .pressScale(replaceInteraction),
                                            ) {
                                                Text(
                                                    text = "Replace",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        } else {
                                            PrimaryPillButton(
                                                label = "Merge",
                                                onClick = submitAction,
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
                }

                val usbCard: @Composable (Modifier) -> Unit = { mod ->
                    SettingsSectionCard(
                        title = "USB Sync",
                        description = "Sync encrypted vaults over USB.",
                        modifier = mod,
                    ) {
                        PrimaryPillButton(
                            label = "Sync over USB",
                            onClick = {
                                onUserInteraction()
                                onStartUsbSync()
                            },
                            enabled = !isProcessing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                val advancedBackupSection: @Composable (Modifier) -> Unit = { mod ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.borderHairline),
                        modifier = mod,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(KeyVaultSpacing.card),
                            verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.section),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Advanced backup (.ksv)",
                                    color = colors.ink,
                                    fontSize = 17.sp,
                                    lineHeight = 23.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.37).sp,
                                )
                                Text(
                                    text = "Works on web, desktop, and Android.",
                                    color = colors.inkMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 19.5.sp,
                                )
                            }
                            if (twoCol) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(KeyVaultSpacing.gridGap),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    exportCard(Modifier.weight(1f), true)
                                    importCard(Modifier.weight(1f), true)
                                }
                            } else {
                                exportCard(Modifier.fillMaxWidth(), true)
                                importCard(Modifier.fillMaxWidth(), true)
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
                        description = "Set a new Master PIN.",
                        modifier = mod,
                    ) {
                        NumericPinField(
                            value = currentPin,
                            onValueChange = {
                                currentPin = it
                                onUserInteraction()
                            },
                            enabled = !isProcessing,
                            placeholder = "Current Master PIN",
                        )
                        NumericPinField(
                            value = newPin,
                            onValueChange = {
                                newPin = it
                                onUserInteraction()
                            },
                            enabled = !isProcessing,
                            placeholder = "New Master PIN (4-16)",
                            showVisibilityToggle = true,
                        )
                        NumericPinField(
                            value = confirmNewPin,
                            onValueChange = {
                                confirmNewPin = it
                                onUserInteraction()
                            },
                            enabled = !isProcessing,
                            placeholder = "Confirm Master PIN",
                        )
                        PrimaryPillButton(
                            label = "Update",
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                if (!VaultCrypto.isValidNumericPin(currentPin)) {
                                    errorMessage =
                                        "Current PIN must be ${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits."
                                    return@PrimaryPillButton
                                }
                                if (!VaultCrypto.isValidNumericPin(newPin)) {
                                    errorMessage =
                                        "New PIN must be ${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits."
                                    return@PrimaryPillButton
                                }
                                if (newPin != confirmNewPin) {
                                    errorMessage = "PINs do not match."
                                    return@PrimaryPillButton
                                }
                                val cur = currentPin
                                val nxt = newPin
                                scope.launch {
                                    onRotatePin(cur, nxt).onSuccess {
                                        currentPin = ""
                                        newPin = ""
                                        confirmNewPin = ""
                                        statusMessage = "Master PIN updated."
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
                        description = "Auto-lock and wipe limit.",
                        modifier = mod,
                    ) {
                        VaultSelectDropdown(
                            selectedValue = autoLockMinutes,
                            options = autoLockOptions,
                            valuePrefix = "Auto Lock",
                            placeholder = "Auto Lock",
                            onSelect = {
                                autoLockMinutes = it
                                onUserInteraction()
                            },
                        )
                        VaultSelectDropdown(
                            selectedValue = maxAttempts,
                            options = maxAttemptsOptions,
                            valuePrefix = "Reset On Failure",
                            placeholder = "Reset On Failure",
                            onSelect = {
                                maxAttempts = it
                                onUserInteraction()
                            },
                        )
                        SecondaryPillButton(
                            label = "Save",
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                scope.launch {
                                    onUpdateSettings(
                                        SecuritySettings(
                                            maxAttempts = maxAttempts,
                                            autoLockMinutes = autoLockMinutes,
                                        ),
                                    ).onSuccess {
                                        statusMessage = "Policy updated."
                                    }.onFailure { err ->
                                        errorMessage =
                                            err.message ?: "Policy update failed."
                                    }
                                }
                            },
                            enabled = !isProcessing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.section)) {
                    usbCard(Modifier.fillMaxWidth())
                    advancedBackupSection(Modifier.fillMaxWidth())
                    if (twoCol) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(KeyVaultSpacing.gridGap),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            pinCard(Modifier.weight(1f))
                            policyCard(Modifier.weight(1f))
                        }
                    } else {
                        pinCard(Modifier.fillMaxWidth())
                        policyCard(Modifier.fillMaxWidth())
                    }
                }
            }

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
                        .padding(KeyVaultSpacing.card),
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
                                    lineHeight = 23.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.37).sp,
                                )
                                Text(
                                    text = "Erases this vault.",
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
                                    lineHeight = 23.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.37).sp,
                                )
                                Text(
                                    text = "Erases this vault.",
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

    UsbSyncDialog(
        state = usbSyncState,
        onClose = onDismissUsbSync,
        onStartExchange = {
            onUserInteraction()
            onStartUsbSync()
        },
        onVerifyPin = onVerifyUsbPin,
        onApply = onApplyUsbSync,
    )

    KeyVaultConfirmDialog(
        open = confirmReplace,
        title = "Replace Vault",
        description = if (currentSeedCount > 0) {
            "Replace $currentSeedCount ${if (currentSeedCount == 1) "seed" else "seeds"}, PIN, and policy?"
        } else {
            "Replace vault, PIN, and policy?"
        },
        confirmLabel = "Replace",
        isBusy = isProcessing,
        onCancel = { confirmReplace = false },
        onConfirm = { executeImport(ImportMode.REPLACE) },
    )

    KeyVaultConfirmDialog(
        open = confirmWipe,
        title = "Delete Vault",
        description = "Delete this vault?",
        confirmLabel = "Delete",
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
    nested: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    val body: @Composable () -> Unit = {
        Column(
            verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.stack),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    color = colors.ink,
                    fontSize = 17.sp,
                    lineHeight = 23.5.sp,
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
    if (nested) {
        Box(modifier = modifier) { body() }
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderHairline),
            modifier = modifier,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(KeyVaultSpacing.card),
            ) {
                body()
            }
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                fontSize = 14.sp,
                lineHeight = 16.sp,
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

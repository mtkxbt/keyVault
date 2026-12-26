package com.keyvault.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.VaultCrypto
import com.keyvault.app.model.ImportMode
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.SecuritySettings
import com.keyvault.app.ui.components.AUTO_LOCK_OPTIONS
import com.keyvault.app.ui.components.ErrorAlertBox
import com.keyvault.app.ui.components.KeyVaultConfirmDialog
import com.keyvault.app.ui.components.MAX_ATTEMPTS_OPTIONS
import com.keyvault.app.ui.components.NumericPinField
import com.keyvault.app.ui.components.PrimaryPillButton
import com.keyvault.app.ui.components.SecondaryPillButton
import com.keyvault.app.ui.components.ThemeToggleIconButton
import com.keyvault.app.ui.components.VaultBrandLogo
import com.keyvault.app.ui.components.VaultSelectDropdown
import com.keyvault.app.ui.UsbSyncUiState
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.JetBrainsMonoFontFamily
import com.keyvault.app.ui.theme.KeyVaultSpacing
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LockSetupScreen(
    hasExistingVault: Boolean,
    envelope: SealedVaultEnvelope?,
    errorMessage: String?,
    isProcessing: Boolean,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onCreateVault: (String, SecuritySettings) -> Unit,
    onUnlockVault: (String) -> Unit,
    onReadEnvelopeUri: suspend (android.net.Uri) -> Result<SealedVaultEnvelope>,
    onImportEnvelope: suspend (SealedVaultEnvelope, String) -> Result<Unit>,
    onWipeVault: () -> Unit,
    usbSyncState: UsbSyncUiState,
    onStartUsbSync: () -> Unit,
    onVerifyUsbPin: (String) -> Unit,
    onApplyUsbSync: (ImportMode) -> Unit,
    onDismissUsbSync: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    val scope = rememberCoroutineScope()

    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var maxAttempts by remember { mutableStateOf<Int?>(null) }
    var autoLockMinutes by remember { mutableStateOf<Int?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    var pendingRestore by remember { mutableStateOf<SealedVaultEnvelope?>(null) }
    var restorePin by remember { mutableStateOf("") }
    var cooldownRemaining by remember { mutableStateOf(0L) }
    var showAdvancedBackup by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        localError = null
        scope.launch {
            val res = onReadEnvelopeUri(uri)
            res.onSuccess { env ->
                pendingRestore = env
                restorePin = ""
            }.onFailure { err ->
                localError = err.message ?: "Could not read backup file."
            }
        }
    }

    LaunchedEffect(envelope?.securityState?.lockedUntilTimestamp) {
        val target = envelope?.securityState?.lockedUntilTimestamp
        if (target == null) {
            cooldownRemaining = 0L
            return@LaunchedEffect
        }
        while (true) {
            val diff = ((target - System.currentTimeMillis() + 999L) / 1000L).coerceAtLeast(0L)
            cooldownRemaining = diff
            if (diff == 0L) break
            delay(1000L)
        }
    }

    val failedAttempts = envelope?.securityState?.failedAttempts ?: 0
    val maxAllowed = envelope?.securityState?.maxAttempts ?: 5
    val remainingAttempts = (maxAllowed - failedAttempts).coerceAtLeast(0)
    val displayError = localError ?: errorMessage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .statusBarsPadding(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
            ) {
                VaultBrandLogo(fontSizeSp = 19)
                ThemeToggleIconButton(isDark = isDark, onToggle = onToggleTheme)
            }
            HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
        }

        // Scrollable centered content
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = KeyVaultSpacing.gutterMobile,
                    vertical = KeyVaultSpacing.pageYTop,
                ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(KeyVaultSpacing.pageYTop),
                modifier = Modifier.widthIn(max = 672.dp),
            ) {
                Text(
                    text = if (hasExistingVault) {
                        "Unlock vault"
                    } else {
                        "Create vault"
                    },
                    color = colors.ink,
                    fontSize = 30.sp,
                    lineHeight = 34.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.66).sp,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderHairline),
                    modifier = Modifier
                        .widthIn(max = 384.dp)
                        .fillMaxWidth(),
                ) {
                    val mode = when {
                        pendingRestore != null -> "restore"
                        hasExistingVault -> "unlock"
                        else -> "setup"
                    }

                    AnimatedContent(
                        targetState = mode,
                        transitionSpec = {
                            val easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                            (fadeIn(tween(200, easing = easing)) +
                                slideInVertically(tween(200, easing = easing)) { 12 }) togetherWith
                                fadeOut(tween(120))
                        },
                        label = "auth_mode",
                    ) { currentMode ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(KeyVaultSpacing.card),
                        ) {
                            when (currentMode) {
                                "restore" -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Restore backup",
                                                color = colors.ink,
                                                fontSize = 17.sp,
                                                lineHeight = 23.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = (-0.37).sp,
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        SecondaryPillButton(
                                            label = "Cancel",
                                            onClick = {
                                                pendingRestore = null
                                                localError = null
                                            },
                                            height = 40.dp,
                                        )
                                    }

                                    NumericPinField(
                                        value = restorePin,
                                        onValueChange = {
                                            restorePin = it
                                            localError = null
                                        },
                                        placeholder = "Master PIN (4-16)",
                                        large = true,
                                    )

                                    if (displayError != null) {
                                        ErrorAlertBox(message = displayError)
                                    }

                                    PrimaryPillButton(
                                        label = "Restore",
                                        onClick = {
                                            val target = pendingRestore ?: return@PrimaryPillButton
                                            localError = null
                                            if (!VaultCrypto.isValidNumericPin(restorePin)) {
                                                localError =
                                                    "Backup PIN must be ${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits."
                                                return@PrimaryPillButton
                                            }
                                            scope.launch {
                                                onImportEnvelope(target, restorePin).onFailure { err ->
                                                    localError = err.message
                                                }
                                            }
                                        },
                                        isBusy = isProcessing,
                                        fontSize = 15.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                "unlock" -> {
                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.accentSoft)
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = "$remainingAttempts/$maxAllowed left",
                                                color = colors.accent,
                                                style = TextStyle(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                            )
                                        }
                                    }

                                    NumericPinField(
                                        value = pin,
                                        onValueChange = {
                                            pin = it
                                            localError = null
                                        },
                                        placeholder = "Master PIN (4-16)",
                                        enabled = cooldownRemaining == 0L && !isProcessing,
                                        showVisibilityToggle = true,
                                        large = true,
                                    )

                                    if (cooldownRemaining > 0L) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(colors.warningSoft)
                                                .padding(12.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.WarningAmber,
                                                contentDescription = null,
                                                tint = colors.warning,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = "Locked for ${cooldownRemaining}s.",
                                                color = colors.warning,
                                                style = TextStyle(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                            )
                                        }
                                    }

                                    if (displayError != null && cooldownRemaining == 0L) {
                                        ErrorAlertBox(message = displayError)
                                    }

                                    PrimaryPillButton(
                                        label = "Unlock",
                                        onClick = {
                                            localError = null
                                            if (!VaultCrypto.isValidNumericPin(pin)) {
                                                localError =
                                                    "PIN must be ${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits."
                                                return@PrimaryPillButton
                                            }
                                            val entered = pin
                                            pin = ""
                                            onUnlockVault(entered)
                                        },
                                        enabled = cooldownRemaining == 0L && VaultCrypto.isValidNumericPin(pin),
                                        isBusy = isProcessing,
                                        fontSize = 15.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = colors.dividerSoft,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        val resetInteraction = remember { MutableInteractionSource() }
                                        Button(
                                            onClick = { showWipeConfirm = true },
                                            interactionSource = resetInteraction,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.dangerSoft,
                                                contentColor = colors.danger,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            modifier = Modifier
                                                .height(36.dp)
                                                .pressScale(resetInteraction),
                                        ) {
                                            Text(
                                                text = "Reset",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }

                                        Text(
                                            text = "Auto-lock: ${envelope?.securityState?.autoLockMinutes ?: 5}m",
                                            color = colors.inkMuted,
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 12.sp,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                }

                                else -> {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            PrimaryPillButton(
                                                label = "Restore over USB",
                                                onClick = {
                                                    localError = null
                                                    onStartUsbSync()
                                                },
                                                enabled = !isProcessing,
                                                height = 40.dp,
                                                fontSize = 12.sp,
                                                modifier = Modifier.weight(1f),
                                            )
                                            SecondaryPillButton(
                                                label = if (showAdvancedBackup) "Hide .ksv" else "Advanced",
                                                onClick = { showAdvancedBackup = !showAdvancedBackup },
                                                enabled = !isProcessing,
                                                height = 40.dp,
                                                fontSize = 12.sp,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (showAdvancedBackup) {
                                            SecondaryPillButton(
                                                label = "Restore .ksv",
                                                onClick = { filePicker.launch(arrayOf("*/*")) },
                                                enabled = !isProcessing,
                                                height = 40.dp,
                                                fontSize = 12.sp,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }

                                    NumericPinField(
                                        value = pin,
                                        onValueChange = {
                                            pin = it
                                            localError = null
                                        },
                                        placeholder = "Master PIN (4-16)",
                                        showVisibilityToggle = true,
                                        large = true,
                                    )

                                    NumericPinField(
                                        value = confirmPin,
                                        onValueChange = {
                                            confirmPin = it
                                            localError = null
                                        },
                                        placeholder = "Confirm Master PIN",
                                        large = true,
                                    )

                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        VaultSelectDropdown(
                                            selectedValue = autoLockMinutes,
                                            options = AUTO_LOCK_OPTIONS,
                                            placeholder = "Auto Lock",
                                            onSelect = { autoLockMinutes = it },
                                        )

                                        VaultSelectDropdown(
                                            selectedValue = maxAttempts,
                                            options = MAX_ATTEMPTS_OPTIONS,
                                            placeholder = "Reset On Failure",
                                            onSelect = { maxAttempts = it },
                                        )
                                    }

                                    if (displayError != null) {
                                        ErrorAlertBox(message = displayError)
                                    }

                                    PrimaryPillButton(
                                        label = "Initialize",
                                        onClick = {
                                            localError = null
                                            if (!VaultCrypto.isValidNumericPin(pin)) {
                                                localError =
                                                    "Master PIN must be ${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits."
                                                return@PrimaryPillButton
                                            }
                                            if (pin != confirmPin) {
                                                localError = "PINs do not match."
                                                return@PrimaryPillButton
                                            }
                                            val chosenPin = pin
                                            pin = ""
                                            confirmPin = ""
                                            onCreateVault(
                                                chosenPin,
                                                SecuritySettings(
                                                    maxAttempts = maxAttempts ?: 5,
                                                    autoLockMinutes = autoLockMinutes ?: 5,
                                                ),
                                            )
                                        },
                                        isBusy = isProcessing,
                                        fontSize = 15.sp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    UsbSyncDialog(
        state = usbSyncState,
        onClose = onDismissUsbSync,
        onStartExchange = onStartUsbSync,
        onVerifyPin = onVerifyUsbPin,
        onApply = onApplyUsbSync,
    )

    KeyVaultConfirmDialog(
        open = showWipeConfirm,
        title = "Reset Vault",
        description = "Delete this vault?",
        confirmLabel = "Reset",
        isBusy = isProcessing,
        onCancel = { showWipeConfirm = false },
        onConfirm = {
            onWipeVault()
            showWipeConfirm = false
        },
    )
}

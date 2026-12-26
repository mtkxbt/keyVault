package com.keyvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.VaultCrypto
import com.keyvault.app.model.ImportMode
import com.keyvault.app.ui.UsbSyncPhase
import com.keyvault.app.ui.UsbSyncUiState
import com.keyvault.app.ui.components.AnimatedModalDialog
import com.keyvault.app.ui.components.ErrorAlertBox
import com.keyvault.app.ui.components.KeyVaultConfirmDialog
import com.keyvault.app.ui.components.NumericPinField
import com.keyvault.app.ui.components.PrimaryPillButton
import com.keyvault.app.ui.components.SecondaryPillButton
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.delay

@Composable
fun UsbSyncDialog(
    state: UsbSyncUiState,
    onClose: () -> Unit,
    onStartExchange: () -> Unit,
    onVerifyPin: (String) -> Unit,
    onApply: (ImportMode) -> Unit,
) {
    val phase = state.phase
    if (phase is UsbSyncPhase.Idle) return

    val colors = LocalKeyVaultColors.current
    var pin by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(ImportMode.MERGE) }
    var confirmReplace by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    val dismissible = phase !is UsbSyncPhase.Verifying && phase !is UsbSyncPhase.Applying

    LaunchedEffect(phase) {
        when (phase) {
            is UsbSyncPhase.EnterPin -> pin = ""
            is UsbSyncPhase.Preview -> {
                mode = if (phase.canMerge) ImportMode.MERGE else ImportMode.REPLACE
                confirmReplace = false
                pin = ""
            }
            else -> {
                if (phase !is UsbSyncPhase.Applying) confirmReplace = false
            }
        }
    }

    LaunchedEffect(state.throttleUntilMs) {
        val until = state.throttleUntilMs
        if (until == null) {
            nowMs = System.currentTimeMillis()
            return@LaunchedEffect
        }
        while (true) {
            nowMs = System.currentTimeMillis()
            if (nowMs >= until) break
            delay(250L)
        }
    }

    val throttleRemaining = state.throttleUntilMs?.let { until ->
        ((until - nowMs + 999L) / 1000L).coerceAtLeast(0L).toInt()
    } ?: 0

    AnimatedModalDialog(
        onDismissRequest = { if (dismissible) onClose() },
        maxWidth = 448.dp,
        scrollable = true,
        useDialogWindow = false,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderHairline),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Usb,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = "Sync over USB",
                        color = colors.ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                    )
                    Text(
                        text = "Only sealed encrypted vault envelopes are exchanged over the cable. No plaintext secrets or PINs are transmitted.",
                        color = colors.inkMuted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                when (phase) {
                    is UsbSyncPhase.Connecting -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.surfaceSubtle)
                                    .padding(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Connecting to your computer over USB...",
                                    color = colors.inkSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            Text(
                                text = "Keep your phone unlocked and the USB data cable connected. On the computer, open keyVault and start USB sync.",
                                color = colors.inkMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                            SecondaryPillButton(
                                label = "Cancel",
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is UsbSyncPhase.EnterPin -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Enter the PIN for the vault on your computer to preview and import its entries.",
                                color = colors.inkMuted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )

                            NumericPinField(
                                value = pin,
                                onValueChange = {
                                    pin = it
                                },
                                enabled = throttleRemaining == 0,
                                placeholder = "Computer vault PIN",
                                showVisibilityToggle = true,
                            )

                            if (throttleRemaining > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                        text = "Too many incorrect incoming PIN attempts. Try again in ${throttleRemaining}s.",
                                        color = colors.warning,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            } else if (state.pinError != null) {
                                ErrorAlertBox(message = state.pinError)
                            }

                            Text(
                                text = "This checks the PIN only against the incoming encrypted vault. Incorrect attempts never change this device's failed-attempt counter or wipe its local vault.",
                                color = colors.inkMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SecondaryPillButton(
                                    label = "Cancel",
                                    onClick = onClose,
                                    modifier = Modifier.weight(1f),
                                )
                                PrimaryPillButton(
                                    label = "Verify PIN",
                                    onClick = {
                                        val submitted = pin
                                        pin = ""
                                        onVerifyPin(submitted)
                                    },
                                    enabled = throttleRemaining == 0 &&
                                        VaultCrypto.isValidNumericPin(pin),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    is UsbSyncPhase.Verifying -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.surfaceSubtle)
                                .padding(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Verifying incoming vault PIN...",
                                color = colors.inkSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    is UsbSyncPhase.Preview -> {
                        PreviewSection(
                            preview = phase,
                            mode = mode,
                            onModeChange = { mode = it },
                        )

                        if (state.actionError != null) {
                            ErrorAlertBox(message = state.actionError)
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SecondaryPillButton(
                                label = "Cancel",
                                onClick = onClose,
                                modifier = Modifier.weight(1f),
                            )
                            PrimaryPillButton(
                                label = when {
                                    !phase.canMerge -> "Restore vault"
                                    mode == ImportMode.REPLACE -> "Replace"
                                    else -> "Add missing"
                                },
                                onClick = {
                                    when {
                                        !phase.canMerge -> onApply(ImportMode.REPLACE)
                                        mode == ImportMode.REPLACE -> confirmReplace = true
                                        else -> onApply(ImportMode.MERGE)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is UsbSyncPhase.Applying -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.surfaceSubtle)
                                    .padding(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Saving encrypted vault...",
                                    color = colors.inkSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            Text(
                                text = "Keep the cable connected until this finishes.",
                                color = colors.inkMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    is UsbSyncPhase.Done -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.verifiedSoft)
                                    .padding(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.verified,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = phase.message,
                                    color = colors.verified,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 18.sp,
                                )
                            }
                            PrimaryPillButton(
                                label = "Close",
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is UsbSyncPhase.Error -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = phase.message,
                                color = colors.danger,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SecondaryPillButton(
                                    label = "Close",
                                    onClick = onClose,
                                    modifier = Modifier.weight(1f),
                                )
                                PrimaryPillButton(
                                    label = "Try again",
                                    onClick = onStartExchange,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    is UsbSyncPhase.Idle -> Unit
                }
            }
        }
    }

    KeyVaultConfirmDialog(
        open = confirmReplace,
        title = "Replace Vault",
        description = if (phase is UsbSyncPhase.Preview) {
            "Overwrite ${countLabel(phase.localCount)}, PIN, and policy with the connected computer's vault?"
        } else {
            "Overwrite current vault, PIN, and policy with the connected computer's vault?"
        },
        confirmLabel = "Replace",
        onCancel = { confirmReplace = false },
        onConfirm = {
            confirmReplace = false
            onApply(ImportMode.REPLACE)
        },
    )
}

private fun countLabel(count: Int): String {
    return if (count == 1) "1 entry" else "$count entries"
}

@Composable
private fun PreviewSection(
    preview: UsbSyncPhase.Preview,
    mode: ImportMode,
    onModeChange: (ImportMode) -> Unit,
) {
    val colors = LocalKeyVaultColors.current

    if (preview.canMerge) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceSubtle)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PreviewRow("On this device", countLabel(preview.localCount))
            PreviewRow("Incoming vault", countLabel(preview.remoteCount))
            PreviewRow("Missing entries to add", "${preview.addedCount}")
            PreviewRow("Duplicates skipped", "${preview.skippedCount}")
            PreviewRow("Total after merge", countLabel(preview.totalCount))
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Sync mode",
                color = colors.inkMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(colors.surfaceSubtle)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val isMerge = mode == ImportMode.MERGE
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(if (isMerge) colors.surface else colors.surfaceSubtle)
                        .clickable(enabled = true) { onModeChange(ImportMode.MERGE) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Add missing",
                        color = if (isMerge) colors.ink else colors.inkMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val isReplace = mode == ImportMode.REPLACE
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(if (isReplace) colors.dangerSoft else colors.surfaceSubtle)
                        .clickable(enabled = true) { onModeChange(ImportMode.REPLACE) },
                    contentAlignment = Alignment.Center,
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
                text = if (mode == ImportMode.MERGE) {
                    "Adds missing entries and keeps your current entries, PIN, and policy. Existing edits and deletions are not propagated in v1."
                } else {
                    "Overwrites your current entries, PIN, and policy with the incoming vault."
                },
                color = colors.inkMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceSubtle)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Incoming vault contains ${countLabel(preview.remoteCount)}.",
                color = colors.inkMuted,
                fontSize = 13.sp,
            )
            Text(
                text = "Restoring will replace the empty local vault and use the incoming vault's PIN and policy.",
                color = colors.inkMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun PreviewRow(label: String, value: String) {
    val colors = LocalKeyVaultColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = colors.inkMuted, fontSize = 12.sp)
        Text(
            text = value,
            color = colors.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
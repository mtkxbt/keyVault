package com.keyvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keyvault.app.crypto.DerivedWalletAddresses
import com.keyvault.app.model.NoteSecret
import com.keyvault.app.model.PasswordSecret
import com.keyvault.app.model.SeedPhraseSecret
import com.keyvault.app.model.VaultSecret
import com.keyvault.app.model.WalletDescriptorSecret
import androidx.compose.ui.text.TextStyle
import com.keyvault.app.ui.components.AnimatedModalDialog
import com.keyvault.app.ui.components.KeyVaultConfirmDialog
import com.keyvault.app.ui.components.PrimaryPillButton
import com.keyvault.app.ui.components.WalletAddressesCard
import com.keyvault.app.ui.components.pressScale
import com.keyvault.app.ui.theme.InterFontFamily
import com.keyvault.app.ui.theme.JetBrainsMonoFontFamily
import com.keyvault.app.ui.theme.LocalKeyVaultColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val REVEAL_DURATION_SEC = 30

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecretInspectorModal(
    secret: VaultSecret,
    isDeleting: Boolean,
    clipboardExpiresAtMs: Long?,
    deriveAddresses: (SeedPhraseSecret) -> DerivedWalletAddresses?,
    onCopySensitive: (String) -> Unit,
    onClearClipboard: () -> Unit,
    onEdit: (VaultSecret) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalKeyVaultColors.current
    var revealSeconds by remember(secret.id) { mutableIntStateOf(0) }
    var clipboardSeconds by remember { mutableIntStateOf(0) }
    var confirmDelete by remember(secret.id) { mutableStateOf(false) }

    LaunchedEffect(revealSeconds) {
        if (revealSeconds > 0) {
            delay(1000L)
            revealSeconds = (revealSeconds - 1).coerceAtLeast(0)
        }
    }

    LaunchedEffect(clipboardExpiresAtMs) {
        if (clipboardExpiresAtMs == null) {
            clipboardSeconds = 0
            return@LaunchedEffect
        }
        while (true) {
            val remaining = ((clipboardExpiresAtMs - System.currentTimeMillis() + 999L) / 1000L)
                .toInt()
                .coerceAtLeast(0)
            clipboardSeconds = remaining
            if (remaining == 0) break
            delay(1000L)
        }
    }

    val isRevealed = revealSeconds > 0
    val copyPayload = when (secret) {
        is SeedPhraseSecret -> secret.words.joinToString(" ")
        is PasswordSecret -> secret.password
        is WalletDescriptorSecret -> secret.descriptor
        is NoteSecret -> secret.body
    }
    val derivedAddresses = remember(secret) {
        if (secret is SeedPhraseSecret) deriveAddresses(secret) else null
    }
    val formattedUpdatedAt = remember(secret.updatedAt) {
        formatShortDateTime(secret.updatedAt)
    }

    fun triggerCopy(value: String) {
        onCopySensitive(value)
    }

    AnimatedModalDialog(
        onDismissRequest = { if (!confirmDelete && !isDeleting) onClose() },
        maxWidth = 672.dp,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderHairline),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = secret.title,
                        color = colors.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.37).sp,
                        lineHeight = 23.sp,
                        modifier = Modifier.weight(1f),
                    )
                    val closeInteraction = remember { MutableInteractionSource() }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale(closeInteraction)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = null,
                                onClick = onClose,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = colors.inkMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Action controls: Reveal & Copy + Timer
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val revealInteraction = remember { MutableInteractionSource() }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .pressScale(revealInteraction)
                                .clip(CircleShape)
                                .background(if (isRevealed) colors.accentSoft else colors.accent)
                                .then(
                                    if (isRevealed) {
                                        Modifier.border(
                                            1.dp,
                                            colors.accent.copy(alpha = 0.35f),
                                            CircleShape,
                                        )
                                    } else if (colors.accentBorder != Color.Transparent) {
                                        Modifier.border(1.dp, colors.accentBorder, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = revealInteraction,
                                    indication = null,
                                    onClick = {
                                        revealSeconds = if (isRevealed) 0 else REVEAL_DURATION_SEC
                                    },
                                ),
                        ) {
                            Icon(
                                imageVector = if (isRevealed) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (isRevealed) {
                                    "Hide secret"
                                } else {
                                    "Reveal secret"
                                },
                                tint = if (isRevealed) colors.accent else colors.onAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        val copyInteraction = remember { MutableInteractionSource() }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .pressScale(copyInteraction)
                                .clip(CircleShape)
                                .background(colors.surface)
                                .border(1.dp, colors.borderHairline, CircleShape)
                                .clickable(
                                    interactionSource = copyInteraction,
                                    indication = null,
                                    onClick = { triggerCopy(copyPayload) },
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy value",
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    if (clipboardSeconds > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "${clipboardSeconds}s",
                                color = colors.accent,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            Text(
                                text = "Clear",
                                color = colors.inkMuted,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier.clickable {
                                    onClearClipboard()
                                    clipboardSeconds = 0
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Type-specific display
                when (secret) {
                    is SeedPhraseSecret -> {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val columns = when {
                                    maxWidth >= 600.dp -> 4
                                    maxWidth >= 420.dp -> 3
                                    else -> 2
                                }
                                val rows = secret.words.chunked(columns)
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rows.forEachIndexed { rowIdx, rowWords ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            rowWords.forEachIndexed { colIdx, word ->
                                                val wordNumber = rowIdx * columns + colIdx + 1
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(11.dp))
                                                        .background(colors.surface)
                                                        .border(
                                                            1.dp,
                                                            colors.borderHairline,
                                                            RoundedCornerShape(11.dp),
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                ) {
                                                    Text(
                                                        text = wordNumber.toString().padStart(2, '0'),
                                                        color = colors.inkMuted,
                                                        style = TextStyle(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 12.sp,
                                                            textAlign = TextAlign.End,
                                                            fontFeatureSettings = "tnum",
                                                        ),
                                                        modifier = Modifier.width(20.dp),
                                                    )
                                                    Text(
                                                        text = if (isRevealed) word else "••••••",
                                                        color = colors.ink,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 14.sp,
                                                        letterSpacing = 0.4.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            repeat(columns - rowWords.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            if (derivedAddresses != null) {
                                WalletAddressesCard(
                                    addresses = derivedAddresses,
                                    masked = !isRevealed,
                                    onCopyAddress = { triggerCopy(it) },
                                )
                            }
                        }
                    }

                    is PasswordSecret -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            InspectorFieldCard(
                                label = "Username / Account",
                                value = secret.username.ifBlank { "Not specified" },
                                monospace = true,
                                trailingCopy = if (secret.username.isNotBlank()) {
                                    { triggerCopy(secret.username) }
                                } else {
                                    null
                                },
                            )
                            InspectorFieldCard(
                                label = "Service / Hostname",
                                value = secret.url.ifBlank { "Not specified" },
                                monospace = true,
                            )
                            InspectorFieldCard(
                                label = "Password",
                                value = if (isRevealed) secret.password else "••••••••••••••••••••",
                                monospace = true,
                            )
                            if (secret.notes.isNotBlank()) {
                                InspectorFieldCard(
                                    label = "Notes",
                                    value = if (isRevealed) secret.notes else "Reveal secret to view notes.",
                                    monospace = false,
                                )
                            }
                        }
                    }

                    is WalletDescriptorSecret -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            InspectorFieldCard(
                                label = "Network",
                                value = secret.network.replaceFirstChar { it.uppercase() },
                                monospace = true,
                            )
                            InspectorFieldCard(
                                label = "Master Fingerprint",
                                value = secret.fingerprint.ifBlank { "Not specified" },
                                monospace = true,
                            )
                            InspectorFieldCard(
                                label = "Output Descriptor",
                                value = if (isRevealed) {
                                    secret.descriptor
                                } else {
                                    "••••••••••••••••••••••••••••••••••••••••••••••••••••••••"
                                },
                                monospace = true,
                            )
                            if (secret.notes.isNotBlank()) {
                                InspectorFieldCard(
                                    label = "Quorum Notes",
                                    value = if (isRevealed) secret.notes else "Reveal secret to view notes.",
                                    monospace = false,
                                )
                            }
                        }
                    }

                    is NoteSecret -> {
                        InspectorFieldCard(
                            label = "Encrypted Note",
                            value = if (isRevealed) secret.body else "••••••••••••••••••••••••••••••••••••••••",
                            monospace = false,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Updated $formattedUpdatedAt",
                    color = colors.inkMuted,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                    ),
                )

                Spacer(Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val deleteInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = { confirmDelete = true },
                        interactionSource = deleteInteraction,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.dangerSoft,
                            contentColor = colors.danger,
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .pressScale(deleteInteraction),
                    ) {
                        Text(
                            text = "Delete",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    PrimaryPillButton(
                        label = "Edit",
                        onClick = { onEdit(secret) },
                        height = 44.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    KeyVaultConfirmDialog(
        open = confirmDelete,
        title = "Delete Secret",
        description = "Permanently delete \"${secret.title}\" from this vault?",
        confirmLabel = "Delete",
        isBusy = isDeleting,
        onCancel = { confirmDelete = false },
        onConfirm = {
            onDelete(secret.id)
            confirmDelete = false
        },
    )
}

@Composable
private fun InspectorFieldCard(
    label: String,
    value: String,
    monospace: Boolean,
    trailingCopy: (() -> Unit)? = null,
) {
    val colors = LocalKeyVaultColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(colors.surface)
            .border(1.dp, colors.borderHairline, RoundedCornerShape(11.dp))
            .padding(14.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = label,
                color = colors.inkMuted,
                fontSize = 12.sp,
            )
            Text(
                text = value,
                color = colors.ink,
                fontFamily = if (monospace) JetBrainsMonoFontFamily else InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
        if (trailingCopy != null) {
            IconButton(
                onClick = trailingCopy,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun formatShortDateTime(isoString: String): String {
    return try {
        val instant = Instant.parse(isoString)
        val local = instant.atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(local)
    } catch (_: Exception) {
        isoString
    }
}

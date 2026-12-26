package com.keyvault.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keyvault.app.model.SeedPhraseSecret
import com.keyvault.app.model.VaultTab
import com.keyvault.app.ui.VaultViewModel
import com.keyvault.app.ui.screens.BackupSecurityScreen
import com.keyvault.app.ui.screens.LockSetupScreen
import com.keyvault.app.ui.screens.SecretComposerModal
import com.keyvault.app.ui.screens.SecretInspectorModal
import com.keyvault.app.ui.screens.UsbSyncDialog
import com.keyvault.app.ui.screens.VaultGridScreen
import com.keyvault.app.ui.screens.VaultHeader
import com.keyvault.app.ui.theme.KeyVaultTheme
import com.keyvault.app.ui.theme.LocalKeyVaultColors

class MainActivity : ComponentActivity() {
    private val viewModel: VaultViewModel by viewModels()
    private var backgroundTimestampMs: Long? = null

    private val processObserver = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            backgroundTimestampMs = System.currentTimeMillis()
            viewModel.onAppBackgrounded()
        }

        override fun onStart(owner: LifecycleOwner) {
            val leftAt = backgroundTimestampMs ?: return
            backgroundTimestampMs = null
            val state = viewModel.uiState.value
            val env = state.envelope ?: return
            if (!state.isUnlocked) return
            val timeoutMs = env.securityState.autoLockMinutes.coerceAtLeast(1) * 60_000L
            if (System.currentTimeMillis() - leftAt >= timeoutMs) {
                viewModel.lockVault()
            } else {
                viewModel.registerUserInteraction()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)

        // Forward any USB accessory intent (e.g. app launched via USB_ACCESSORY_ATTACHED)
        // to the USB sync manager.
        val intent = intent
        if (intent.action == "android.hardware.usb.action.USB_ACCESSORY_ATTACHED") {
            viewModel.onUsbIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            KeyVaultTheme(preference = uiState.themePreference) { isDark ->
                LaunchedEffect(isDark) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                }

                KeyVaultRoot(
                    isDark = isDark,
                    viewModel = viewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "android.hardware.usb.action.USB_ACCESSORY_ATTACHED") {
            viewModel.onUsbIntent(intent)
        }
    }

    override fun onDestroy() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        super.onDestroy()
    }
}

@Composable
private fun KeyVaultRoot(
    isDark: Boolean,
    viewModel: VaultViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val usbSyncState by viewModel.usbSyncState.collectAsStateWithLifecycle()
    val colors = LocalKeyVaultColors.current

    if (uiState.isLoadingStorage) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas),
        ) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(32.dp),
            )
        }
        return
    }

    val envelope = uiState.envelope
    if (envelope == null || !uiState.isUnlocked) {
        LockSetupScreen(
            hasExistingVault = envelope != null,
            envelope = envelope,
            errorMessage = uiState.authError,
            isProcessing = uiState.isProcessing,
            isDark = isDark,
            onToggleTheme = { viewModel.toggleTheme(isDark) },
            onCreateVault = viewModel::createVault,
            onUnlockVault = viewModel::unlockVault,
            onReadEnvelopeUri = viewModel::readEnvelopeFromUri,
            onImportEnvelope = { imported, pin -> viewModel.importEnvelope(imported, pin) },
            onWipeVault = viewModel::wipeVault,
            usbSyncState = usbSyncState,
            onStartUsbSync = viewModel::startUsbSync,
            onVerifyUsbPin = viewModel::verifyUsbRemotePin,
            onApplyUsbSync = viewModel::applyUsbSync,
            onDismissUsbSync = viewModel::dismissUsbSync,
        )
        return
    }

    val seedSecrets = uiState.secrets.filterIsInstance<SeedPhraseSecret>()
    val filteredSeeds = if (uiState.searchQuery.isBlank()) {
        seedSecrets
    } else {
        val needle = uiState.searchQuery.trim().lowercase()
        seedSecrets.filter { secret ->
            if (secret.title.lowercase().contains(needle)) return@filter true
            val derived = viewModel.deriveAddressesFor(secret)
            derived != null && (
                derived.ethAddress.lowercase().contains(needle) ||
                    derived.btcAddress.lowercase().contains(needle)
                )
        }
    }

    val inspectedSecret = uiState.secrets.firstOrNull { it.id == uiState.inspectedSecretId }

    BackHandler(enabled = uiState.activeTab == VaultTab.SETTINGS) {
        viewModel.selectTab(VaultTab.VAULT)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(uiState.isUnlocked) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) {
                            viewModel.registerUserInteraction()
                        }
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            VaultHeader(
                activeTab = uiState.activeTab,
                seedCount = seedSecrets.size,
                isDark = isDark,
                onSelectTab = viewModel::selectTab,
                onToggleTheme = { viewModel.toggleTheme(isDark) },
                onLock = viewModel::lockVault,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = uiState.activeTab,
                    transitionSpec = {
                        val easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                        (fadeIn(tween(200, easing = easing)) +
                            slideInVertically(tween(200, easing = easing)) { 10 }) togetherWith
                            fadeOut(tween(120))
                    },
                    label = "main_tab",
                    modifier = Modifier.fillMaxSize(),
                ) { tab ->
                    when (tab) {
                        VaultTab.VAULT -> {
                            VaultGridScreen(
                                allSeedsCount = seedSecrets.size,
                                filteredSeeds = filteredSeeds,
                                searchQuery = uiState.searchQuery,
                                deriveAddresses = viewModel::deriveAddressesFor,
                                onSearchChange = viewModel::updateSearchQuery,
                                onAddSeed = viewModel::openNewSeedComposer,
                                onSelectSecret = { secret -> viewModel.openInspector(secret.id) },
                            )
                        }

                        VaultTab.SETTINGS -> {
                            BackupSecurityScreen(
                                envelope = envelope,
                                currentSeedCount = seedSecrets.size,
                                isProcessing = uiState.isProcessing,
                                onExportToUri = viewModel::exportEnvelopeToUri,
                                onReadEnvelopeUri = viewModel::readEnvelopeFromUri,
                                onImportEnvelope = { imported, pin, mode ->
                                    viewModel.importEnvelope(imported, pin, mode)
                                },
                                onRotatePin = viewModel::rotatePin,
                                onUpdateSettings = viewModel::updateSettings,
                                onWipeVault = viewModel::wipeVault,
                                usbSyncState = usbSyncState,
                                onStartUsbSync = viewModel::startUsbSync,
                                onVerifyUsbPin = viewModel::verifyUsbRemotePin,
                                onApplyUsbSync = viewModel::applyUsbSync,
                                onDismissUsbSync = viewModel::dismissUsbSync,
                                onUserInteraction = viewModel::registerUserInteraction,
                            )
                        }
                    }
                }
            }
        }

        if (inspectedSecret != null) {
            SecretInspectorModal(
                secret = inspectedSecret,
                isDeleting = uiState.isProcessing,
                clipboardExpiresAtMs = uiState.clipboardExpiresAtMs,
                clipboardTag = uiState.clipboardTag,
                deriveAddresses = viewModel::deriveAddressesFor,
                onCopySensitive = { text, tag ->
                    viewModel.copySensitiveToClipboard(text, tag)
                },
                onClearClipboard = viewModel::clearClipboard,
                onEdit = viewModel::openEditComposer,
                onDelete = viewModel::deleteSecret,
                onClose = viewModel::closeInspector,
            )
        }

        if (uiState.isComposerOpen) {
            SecretComposerModal(
                editingSecret = uiState.editingSecret,
                bip39 = viewModel.bip39,
                isSaving = uiState.isProcessing,
                onCopySensitive = { text -> viewModel.copySensitiveToClipboard(text) },
                onSaveSeed = viewModel::saveSeedSecret,
                onCancel = viewModel::closeComposer,
                onUserInteraction = viewModel::registerUserInteraction,
            )
        }

        if (uiState.activeTab == VaultTab.VAULT) {
            UsbSyncDialog(
                state = usbSyncState,
                onClose = viewModel::dismissUsbSync,
                onStartExchange = viewModel::startUsbSync,
                onVerifyPin = viewModel::verifyUsbRemotePin,
                onApply = viewModel::applyUsbSync,
            )
        }
    }
}

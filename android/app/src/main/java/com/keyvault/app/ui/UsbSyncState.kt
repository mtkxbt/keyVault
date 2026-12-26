package com.keyvault.app.ui

/**
 * UI state for the Android side of the USB sync flow.
 *
 * Sensitive material (the remote sealed envelope and the verified remote PIN) is
 * kept privately in [VaultViewModel] and is never exposed in this UI state.
 */
sealed class UsbSyncPhase {
    object Idle : UsbSyncPhase()
    object Connecting : UsbSyncPhase()
    object EnterPin : UsbSyncPhase()
    object Verifying : UsbSyncPhase()
    data class Preview(
        val remoteCount: Int,
        val localCount: Int,
        val addedCount: Int,
        val skippedCount: Int,
        val totalCount: Int,
        val canMerge: Boolean,
    ) : UsbSyncPhase()
    object Applying : UsbSyncPhase()
    data class Done(val message: String) : UsbSyncPhase()
    data class Error(val message: String) : UsbSyncPhase()
}

data class UsbSyncUiState(
    val phase: UsbSyncPhase = UsbSyncPhase.Idle,
    val pinError: String? = null,
    val actionError: String? = null,
    val throttleUntilMs: Long? = null,
)

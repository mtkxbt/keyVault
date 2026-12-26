package com.keyvault.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keyvault.app.crypto.Bip39Engine
import com.keyvault.app.crypto.DerivedWalletAddresses
import com.keyvault.app.crypto.VaultCorruptionException
import com.keyvault.app.crypto.VaultCrypto
import com.keyvault.app.model.ImportMode
import com.keyvault.app.model.ImportVaultResult
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.SecuritySettings
import com.keyvault.app.model.SeedPhraseSecret
import com.keyvault.app.model.ThemePreference
import com.keyvault.app.model.VaultJson
import com.keyvault.app.model.VaultSecret
import com.keyvault.app.model.VaultTab
import com.keyvault.app.storage.VaultStorage
import com.keyvault.app.usb.SessionState
import com.keyvault.app.usb.USB_ACCESSORY_ACTION
import com.keyvault.app.usb.UsbSyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.crypto.SecretKey
import kotlin.math.pow

data class VaultUiState(
    val isLoadingStorage: Boolean = true,
    val envelope: SealedVaultEnvelope? = null,
    val isUnlocked: Boolean = false,
    val secrets: List<VaultSecret> = emptyList(),
    val authError: String? = null,
    val isProcessing: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val activeTab: VaultTab = VaultTab.VAULT,
    val searchQuery: String = "",
    val inspectedSecretId: String? = null,
    val editingSecret: VaultSecret? = null,
    val isComposerOpen: Boolean = false,
    val clipboardExpiresAtMs: Long? = null,
    val clipboardTag: String? = null,
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = VaultStorage(application)
    val bip39 = Bip39Engine(application)
    private val themePrefs =
        application.getSharedPreferences("keystone_prefs", Context.MODE_PRIVATE)

    private var derivedKey: SecretKey? = null
    private var autoLockJob: Job? = null
    private var clipboardWipeJob: Job? = null
    @Volatile
    private var sessionGeneration: Long = 0L
    private val storageMutex = Mutex()
    private val derivedAddressCache = HashMap<String, DerivedWalletAddresses>()

    private val usbManager = UsbSyncManager(application)
    private val _usbSyncState = MutableStateFlow(UsbSyncUiState())
    val usbSyncState: StateFlow<UsbSyncUiState> = _usbSyncState.asStateFlow()
    private var usbSyncJob: Job? = null
    private var usbRemoteEnvelope: SealedVaultEnvelope? = null
    private var usbVerifiedPin: String? = null
    private var usbFailureCount: Int = 0
    private var usbThrottleUntilMs: Long = 0L
    private var pendingUsbAttachStart: Boolean = false

    private val _uiState = MutableStateFlow(
        VaultUiState(
            themePreference = ThemePreference.fromStorage(
                themePrefs.getString("keystone_theme", null),
            ),
        ),
    )
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { storage.loadVaultEnvelope() }
            _uiState.update {
                it.copy(
                    isLoadingStorage = false,
                    envelope = loaded,
                )
            }
            if (pendingUsbAttachStart || usbManager.hasAttachedAccessory()) {
                pendingUsbAttachStart = false
                maybeAutoStartUsbSync()
            }
        }
        viewModelScope.launch {
            usbManager.sessionState.collect { sessionState ->
                if (sessionState is SessionState.Error &&
                    sessionState.message.contains("disconnected", ignoreCase = true)
                ) {
                    val phase = _usbSyncState.value.phase
                    if (phase is UsbSyncPhase.Connecting ||
                        phase is UsbSyncPhase.EnterPin ||
                        phase is UsbSyncPhase.Preview ||
                        phase is UsbSyncPhase.Verifying
                    ) {
                        usbSyncJob?.cancel()
                        usbSyncJob = null
                        usbManager.cancel()
                        usbRemoteEnvelope = null
                        usbVerifiedPin = null
                        _usbSyncState.value = UsbSyncUiState(
                            phase = UsbSyncPhase.Error(
                                "USB accessory was disconnected. Reconnect the phone and try again.",
                            ),
                        )
                    }
                }
            }
        }
        usbManager.start()
    }

    fun setThemePreference(next: ThemePreference) {
        themePrefs.edit().putString("keystone_theme", next.storageValue).apply()
        _uiState.update { it.copy(themePreference = next) }
    }

    fun toggleTheme(currentlyDark: Boolean) {
        setThemePreference(if (currentlyDark) ThemePreference.LIGHT else ThemePreference.DARK)
    }

    fun registerUserInteraction() {
        val env = _uiState.value.envelope ?: return
        if (!_uiState.value.isUnlocked) return
        val timeoutMs = (env.securityState.autoLockMinutes.coerceAtLeast(1)) * 60_000L
        autoLockJob?.cancel()
        autoLockJob = viewModelScope.launch {
            delay(timeoutMs)
            lockVault()
        }
    }

    fun lockVault() {
        sessionGeneration += 1
        clearUsbSyncSession()
        autoLockJob?.cancel()
        autoLockJob = null
        derivedKey = null
        derivedAddressCache.clear()
        clearClipboard()
        _uiState.update {
            it.copy(
                isUnlocked = false,
                secrets = emptyList(),
                authError = null,
                isProcessing = false,
                inspectedSecretId = null,
                editingSecret = null,
                isComposerOpen = false,
                activeTab = VaultTab.VAULT,
            )
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun selectTab(tab: VaultTab) {
        registerUserInteraction()
        _uiState.update {
            it.copy(
                activeTab = tab,
                inspectedSecretId = if (tab == VaultTab.VAULT) it.inspectedSecretId else null,
                editingSecret = null,
                isComposerOpen = false,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        registerUserInteraction()
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openInspector(secretId: String) {
        registerUserInteraction()
        _uiState.update { it.copy(inspectedSecretId = secretId) }
    }

    fun closeInspector() {
        registerUserInteraction()
        _uiState.update { it.copy(inspectedSecretId = null) }
    }

    fun openNewSeedComposer() {
        registerUserInteraction()
        _uiState.update {
            it.copy(
                inspectedSecretId = null,
                editingSecret = null,
                isComposerOpen = true,
                activeTab = VaultTab.VAULT,
            )
        }
    }

    fun openEditComposer(secret: VaultSecret) {
        registerUserInteraction()
        _uiState.update {
            it.copy(
                inspectedSecretId = null,
                editingSecret = secret,
                isComposerOpen = true,
                activeTab = VaultTab.VAULT,
            )
        }
    }

    fun closeComposer() {
        if (_uiState.value.isProcessing) return
        registerUserInteraction()
        _uiState.update {
            it.copy(
                editingSecret = null,
                isComposerOpen = false,
            )
        }
    }

    fun createVault(pin: String, settings: SecuritySettings) {
        val generation = sessionGeneration
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, authError = null) }
            try {
                val (nextEnv, key) = withContext(Dispatchers.Default) {
                    VaultCrypto.createVaultEnvelope(pin, emptyList(), settings)
                }
                if (!persistEnvelope(nextEnv, generation)) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                if (sessionGeneration != generation) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                sessionGeneration += 1
                derivedKey = key
                _uiState.update {
                    it.copy(
                        envelope = nextEnv,
                        isUnlocked = true,
                        secrets = emptyList(),
                        isProcessing = false,
                        authError = null,
                    )
                }
                registerUserInteraction()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        authError = "Failed to initialize encrypted storage.",
                    )
                }
            }
        }
    }

    fun unlockVault(pin: String) {
        val env = _uiState.value.envelope ?: return
        val lockedUntil = env.securityState.lockedUntilTimestamp
        if (lockedUntil != null && lockedUntil > System.currentTimeMillis()) return
        val generation = sessionGeneration
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, authError = null) }
            try {
                val (decrypted, key) = withContext(Dispatchers.Default) {
                    VaultCrypto.unlockVaultEnvelope(pin, env)
                }
                if (sessionGeneration != generation) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                val resetEnv = env.copy(
                    securityState = env.securityState.copy(
                        failedAttempts = 0,
                        lockedUntilTimestamp = null,
                    ),
                )
                if (!persistEnvelope(resetEnv, generation)) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                sessionGeneration += 1
                derivedKey = key
                _uiState.update {
                    it.copy(
                        envelope = resetEnv,
                        isUnlocked = true,
                        secrets = decrypted,
                        isProcessing = false,
                        inspectedSecretId = null,
                        authError = null,
                    )
                }
                registerUserInteraction()
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultCorruptionException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        authError = e.message
                            ?: "Vault data appears corrupted and could not be decrypted.",
                    )
                }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        authError = "Unable to save vault state. Check device storage and try again.",
                    )
                }
            } catch (_: Exception) {
                if (sessionGeneration != generation) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                val nextFailed = env.securityState.failedAttempts + 1
                val maxAllowed = env.securityState.maxAttempts
                if (nextFailed >= maxAllowed) {
                    sessionGeneration += 1
                    try {
                        withContext(Dispatchers.IO) {
                            storageMutex.withLock { storage.wipeVaultEnvelope() }
                        }
                    } catch (_: Exception) {
                        // Best effort wipe; clear in-memory state regardless.
                    }
                    clearClipboard()
                    derivedKey = null
                    derivedAddressCache.clear()
                    _uiState.update {
                        it.copy(
                            envelope = null,
                            isUnlocked = false,
                            secrets = emptyList(),
                            isProcessing = false,
                            authError = "Maximum failed PIN attempts reached. Local encrypted vault has been wiped.",
                        )
                    }
                } else {
                    val cooldownSeconds =
                        if (nextFailed >= 3) (2.0.pow((nextFailed - 2).toDouble()) * 15).toLong() else 0L
                    val lockedUntil =
                        if (cooldownSeconds > 0) System.currentTimeMillis() + cooldownSeconds * 1000L else null
                    val updatedEnv = env.copy(
                        securityState = env.securityState.copy(
                            failedAttempts = nextFailed,
                            lockedUntilTimestamp = lockedUntil,
                        ),
                    )
                    try {
                        if (!persistEnvelope(updatedEnv, generation)) {
                            _uiState.update { it.copy(isProcessing = false) }
                            return@launch
                        }
                    } catch (_: Exception) {
                        // Keep the in-memory attempt state even if persistence fails.
                    }
                    if (sessionGeneration != generation) {
                        _uiState.update { it.copy(isProcessing = false) }
                        return@launch
                    }
                    val remaining = maxAllowed - nextFailed
                    _uiState.update {
                        it.copy(
                            envelope = updatedEnv,
                            isProcessing = false,
                            authError = "Incorrect PIN. $remaining ${if (remaining == 1) "try" else "tries"} left.",
                        )
                    }
                }
            }
        }
    }

    private fun seedFingerprint(secret: VaultSecret): String? {
        if (secret !is SeedPhraseSecret) return null
        val normalizedWords = secret.words.joinToString(" ") { it.trim().lowercase() }
        return "seedphrase|$normalizedWords|${secret.passphrase}"
    }

    private fun mergeVaultSecrets(
        existing: List<VaultSecret>,
        incoming: List<VaultSecret>,
    ): Triple<List<VaultSecret>, Int, Int> {
        val existingIds = existing.map { it.id }.toMutableSet()
        val existingSeeds = existing.mapNotNull(::seedFingerprint).toMutableSet()
        val toAdd = mutableListOf<VaultSecret>()
        var skipped = 0

        for (candidate in incoming) {
            val fp = seedFingerprint(candidate)
            if (candidate.id in existingIds || (fp != null && fp in existingSeeds)) {
                skipped += 1
                continue
            }
            existingIds.add(candidate.id)
            if (fp != null) existingSeeds.add(fp)
            toAdd.add(candidate)
        }
        return Triple(existing + toAdd, toAdd.size, skipped)
    }

    suspend fun importEnvelope(
        imported: SealedVaultEnvelope,
        pin: String,
    ): Result<Unit> = importEnvelope(imported, pin, ImportMode.REPLACE).map { }

    suspend fun importEnvelope(
        imported: SealedVaultEnvelope,
        pin: String,
        mode: ImportMode,
    ): Result<ImportVaultResult> {
        val currentState = _uiState.value
        val currentKey = derivedKey
        val currentEnv = currentState.envelope
        if (mode == ImportMode.MERGE && (currentKey == null || currentEnv == null)) {
            return Result.failure(
                IllegalArgumentException("Unlock the vault before merging backups."),
            )
        }
        val generation = sessionGeneration
        _uiState.update { it.copy(isProcessing = true, authError = null) }
        return try {
            val (decrypted, key) = withContext(Dispatchers.Default) {
                VaultCrypto.unlockVaultEnvelope(pin, imported)
            }
            if (sessionGeneration != generation) {
                _uiState.update { it.copy(isProcessing = false) }
                return Result.failure(IllegalArgumentException("Vault was locked. Please try again."))
            }
            if (mode == ImportMode.MERGE) {
                val activeKey = currentKey
                val activeEnv = currentEnv
                if (activeKey == null || activeEnv == null) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return Result.failure(
                        IllegalArgumentException("Unlock the vault before merging backups."),
                    )
                }
                val (merged, addedCount, skippedCount) = mergeVaultSecrets(
                    existing = currentState.secrets,
                    incoming = decrypted,
                )
                if (addedCount > 0) {
                    val updatedEnv = withContext(Dispatchers.Default) {
                        VaultCrypto.encryptVaultWithKey(activeKey, merged, activeEnv)
                    }
                    if (!persistEnvelope(updatedEnv, generation)) {
                        _uiState.update { it.copy(isProcessing = false) }
                        return Result.failure(
                            IllegalArgumentException("Vault was locked. Please try again."),
                        )
                    }
                    _uiState.update { state ->
                        if (sessionGeneration == generation) {
                            state.copy(
                                envelope = updatedEnv,
                                secrets = merged,
                                isProcessing = false,
                                authError = null,
                            )
                        } else if (state.envelope == null) {
                            state.copy(isProcessing = false)
                        } else {
                            state.copy(envelope = updatedEnv, isProcessing = false)
                        }
                    }
                } else {
                    _uiState.update { it.copy(isProcessing = false, authError = null) }
                }
                if (sessionGeneration == generation) registerUserInteraction()
                return Result.success(
                    ImportVaultResult(
                        mode = ImportMode.MERGE,
                        addedCount = addedCount,
                        skippedCount = skippedCount,
                        totalCount = merged.size,
                    ),
                )
            }
            if (sessionGeneration != generation) {
                _uiState.update { it.copy(isProcessing = false) }
                return Result.failure(
                    IllegalArgumentException("Vault was locked. Please try again."),
                )
            }
            val cleanEnv = imported.copy(
                securityState = imported.securityState.copy(
                    failedAttempts = 0,
                    lockedUntilTimestamp = null,
                ),
            )
            if (!persistEnvelope(cleanEnv, generation)) {
                _uiState.update { it.copy(isProcessing = false) }
                return Result.failure(
                    IllegalArgumentException("Vault was locked. Please try again."),
                )
            }
            derivedAddressCache.clear()
            if (sessionGeneration != generation) {
                derivedKey = null
                _uiState.update { state ->
                    if (state.envelope == null) {
                        state.copy(
                            isUnlocked = false,
                            secrets = emptyList(),
                            isProcessing = false,
                            inspectedSecretId = null,
                            editingSecret = null,
                            isComposerOpen = false,
                            activeTab = VaultTab.VAULT,
                        )
                    } else {
                        state.copy(
                            envelope = cleanEnv,
                            isUnlocked = false,
                            secrets = emptyList(),
                            isProcessing = false,
                            inspectedSecretId = null,
                            editingSecret = null,
                            isComposerOpen = false,
                            activeTab = VaultTab.VAULT,
                        )
                    }
                }
            } else {
                sessionGeneration += 1
                derivedKey = key
                _uiState.update {
                    it.copy(
                        envelope = cleanEnv,
                        isUnlocked = true,
                        secrets = decrypted,
                        isProcessing = false,
                        inspectedSecretId = null,
                        editingSecret = null,
                        isComposerOpen = false,
                        activeTab = VaultTab.VAULT,
                        authError = null,
                    )
                }
                registerUserInteraction()
            }
            Result.success(
                ImportVaultResult(
                    mode = ImportMode.REPLACE,
                    addedCount = decrypted.size,
                    skippedCount = 0,
                    totalCount = decrypted.size,
                ),
            )
        } catch (e: CancellationException) {
            _uiState.update { it.copy(isProcessing = false) }
            throw e
        } catch (_: IOException) {
            val msg = "Failed to save imported vault."
            _uiState.update { state ->
                state.copy(
                    isProcessing = false,
                    authError = if (state.isUnlocked) state.authError else msg,
                )
            }
            Result.failure(IllegalStateException(msg))
        } catch (_: Exception) {
            val msg = "Backup decryption failed. Verify the backup PIN and try again."
            _uiState.update { state ->
                state.copy(
                    isProcessing = false,
                    authError = if (state.isUnlocked) state.authError else msg,
                )
            }
            Result.failure(IllegalArgumentException(msg))
        }
    }

    fun saveSeedSecret(
        existing: VaultSecret?,
        title: String,
        words: List<String>,
        checksumValid: Boolean,
        passphrase: String,
        derivationHint: String,
    ) {
        val key = derivedKey ?: return
        val env = _uiState.value.envelope ?: return
        val now = Instant.now().toString()
        val newSecret = SeedPhraseSecret(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            words = words,
            wordCount = words.size,
            passphrase = passphrase,
            derivationHint = derivationHint.ifBlank { "m/84'/0'/0'" },
            checksumValid = checksumValid,
        )
        val currentSecrets = _uiState.value.secrets
        val exists = currentSecrets.any { it.id == newSecret.id }
        val nextSecrets = if (exists) {
            currentSecrets.map { if (it.id == newSecret.id) newSecret else it }
        } else {
            listOf(newSecret) + currentSecrets
        }
        val generation = sessionGeneration

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            try {
                val updatedEnv = withContext(Dispatchers.Default) {
                    VaultCrypto.encryptVaultWithKey(key, nextSecrets, env)
                }
                if (sessionGeneration != generation) return@launch
                if (!persistEnvelope(updatedEnv, generation)) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                if (sessionGeneration != generation) {
                    _uiState.update { state ->
                        if (state.envelope == null) {
                            state.copy(isProcessing = false)
                        } else {
                            state.copy(envelope = updatedEnv, isProcessing = false)
                        }
                    }
                    return@launch
                }
                pruneAddressCacheFor(newSecret.id)
                _uiState.update {
                    it.copy(
                        envelope = updatedEnv,
                        secrets = nextSecrets,
                        isProcessing = false,
                        inspectedSecretId = null,
                        editingSecret = null,
                        isComposerOpen = false,
                        activeTab = VaultTab.VAULT,
                    )
                }
                registerUserInteraction()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (sessionGeneration == generation) {
                    _uiState.update { it.copy(isProcessing = false) }
                }
            }
        }
    }

    fun deleteSecret(id: String) {
        val key = derivedKey ?: return
        val env = _uiState.value.envelope ?: return
        val nextSecrets = _uiState.value.secrets.filterNot { it.id == id }
        val generation = sessionGeneration
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            try {
                val updatedEnv = withContext(Dispatchers.Default) {
                    VaultCrypto.encryptVaultWithKey(key, nextSecrets, env)
                }
                if (sessionGeneration != generation) return@launch
                if (!persistEnvelope(updatedEnv, generation)) {
                    _uiState.update { it.copy(isProcessing = false) }
                    return@launch
                }
                if (sessionGeneration != generation) {
                    _uiState.update { state ->
                        if (state.envelope == null) {
                            state.copy(isProcessing = false)
                        } else {
                            state.copy(envelope = updatedEnv, isProcessing = false)
                        }
                    }
                    return@launch
                }
                pruneAddressCacheFor(id)
                _uiState.update {
                    it.copy(
                        envelope = updatedEnv,
                        secrets = nextSecrets,
                        isProcessing = false,
                        inspectedSecretId = if (it.inspectedSecretId == id) null else it.inspectedSecretId,
                    )
                }
                registerUserInteraction()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (sessionGeneration == generation) {
                    _uiState.update { it.copy(isProcessing = false) }
                }
            }
        }
    }

    suspend fun rotatePin(currentPin: String, newPin: String): Result<Unit> {
        val env = _uiState.value.envelope
            ?: return Result.failure(IllegalStateException("No active vault"))
        if (!VaultCrypto.isValidNumericPin(newPin)) {
            return Result.failure(
                IllegalArgumentException("New PIN must contain 4 to 16 numeric digits only."),
            )
        }
        val secrets = _uiState.value.secrets
        val generation = sessionGeneration
        _uiState.update { it.copy(isProcessing = true) }
        return try {
            val (nextEnv, key) = withContext(Dispatchers.Default) {
                try {
                    VaultCrypto.unlockVaultEnvelope(currentPin, env)
                } catch (e: VaultCorruptionException) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    throw IllegalArgumentException("Current PIN is incorrect.")
                }
                if (sessionGeneration != generation) {
                    throw IllegalStateException("Vault was locked. Please try again.")
                }
                VaultCrypto.rotateVaultPin(
                    newPin = newPin,
                    secrets = secrets,
                    settings = SecuritySettings(
                        maxAttempts = env.securityState.maxAttempts,
                        autoLockMinutes = env.securityState.autoLockMinutes,
                    ),
                )
            }
            if (sessionGeneration != generation) {
                _uiState.update { it.copy(isProcessing = false) }
                return Result.failure(IllegalStateException("Vault was locked. Please try again."))
            }
            if (!persistEnvelope(nextEnv, generation)) {
                _uiState.update { it.copy(isProcessing = false) }
                return Result.failure(IllegalStateException("Vault was locked. Please try again."))
            }
            if (sessionGeneration != generation) {
                derivedKey = null
                _uiState.update { state ->
                    if (state.envelope == null) {
                        state.copy(
                            isUnlocked = false,
                            secrets = emptyList(),
                            isProcessing = false,
                        )
                    } else {
                        state.copy(
                            envelope = nextEnv,
                            isUnlocked = false,
                            secrets = emptyList(),
                            isProcessing = false,
                        )
                    }
                }
            } else {
                sessionGeneration += 1
                derivedKey = key
                _uiState.update {
                    it.copy(
                        envelope = nextEnv,
                        isProcessing = false,
                    )
                }
                registerUserInteraction()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(isProcessing = false) }
            val message = when (e) {
                is VaultCorruptionException -> e.message ?: "Vault data appears corrupted."
                is IllegalArgumentException -> e.message ?: "Current PIN is incorrect."
                is IOException -> "Failed to save updated PIN."
                else -> e.message ?: "Failed to update PIN."
            }
            Result.failure(IllegalArgumentException(message))
        }
    }

    suspend fun updateSettings(settings: SecuritySettings): Result<Unit> {
        val env = _uiState.value.envelope
            ?: return Result.failure(IllegalStateException("No active vault"))
        if (settings.maxAttempts !in 1..100 || settings.autoLockMinutes !in 1..120) {
            return Result.failure(IllegalArgumentException("Invalid security policy values."))
        }
        val generation = sessionGeneration
        val updatedEnv = env.copy(
            securityState = env.securityState.copy(
                maxAttempts = settings.maxAttempts,
                autoLockMinutes = settings.autoLockMinutes,
            ),
        )
        return try {
            if (sessionGeneration != generation) {
                return Result.failure(IllegalStateException("Vault was locked. Please try again."))
            }
            if (!persistEnvelope(updatedEnv, generation)) {
                return Result.failure(IllegalStateException("Vault was locked. Please try again."))
            }
            _uiState.update { state ->
                if (state.envelope == null) state else state.copy(envelope = updatedEnv)
            }
            if (sessionGeneration == generation) {
                registerUserInteraction()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val message = "Failed to save security policy."
            _uiState.update { it.copy(authError = message) }
            Result.failure(IllegalStateException(message))
        }
    }

    fun wipeVault() {
        sessionGeneration += 1
        clearUsbSyncSession()
        viewModelScope.launch {
            clearClipboard()
            try {
                withContext(Dispatchers.IO) {
                    storageMutex.withLock { storage.wipeVaultEnvelope() }
                }
            } catch (_: Exception) {
                // Clear in-memory state even if file deletion fails.
            }
            autoLockJob?.cancel()
            autoLockJob = null
            derivedKey = null
            derivedAddressCache.clear()
            _uiState.update {
                it.copy(
                    envelope = null,
                    isUnlocked = false,
                    secrets = emptyList(),
                    authError = null,
                    isProcessing = false,
                    inspectedSecretId = null,
                    editingSecret = null,
                    isComposerOpen = false,
                    activeTab = VaultTab.VAULT,
                )
            }
        }
    }

    private suspend fun persistEnvelope(
        envelope: SealedVaultEnvelope,
        expectedGeneration: Long?
    ): Boolean = withContext(Dispatchers.IO) {
        storageMutex.withLock {
            if (expectedGeneration != null && sessionGeneration != expectedGeneration) {
                return@withLock false
            }
            storage.saveVaultEnvelope(envelope)
            true
        }
    }

    private fun pruneAddressCacheFor(secretId: String) {
        val prefix = "$secretId|"
        val iterator = derivedAddressCache.keys.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().startsWith(prefix)) {
                iterator.remove()
            }
        }
    }

    fun deriveAddressesFor(secret: SeedPhraseSecret): DerivedWalletAddresses? {
        val phrase = secret.words.joinToString(" ")
        val cacheKey = "${secret.id}|$phrase|${secret.passphrase}|${secret.derivationHint}"
        derivedAddressCache[cacheKey]?.let { return it }
        return bip39.deriveWalletAddresses(
            phrase = phrase,
            passphrase = secret.passphrase,
            derivationHint = secret.derivationHint,
        )?.also { derivedAddressCache[cacheKey] = it }
    }

    suspend fun exportEnvelopeToUri(uri: Uri): Result<Unit> {
        val env = _uiState.value.envelope
            ?: return Result.failure(IllegalStateException("No active vault"))
        return try {
            val content = VaultJson.encodeToString(SealedVaultEnvelope.serializer(), env)
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Cannot open destination")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun readEnvelopeFromUri(uri: Uri): Result<SealedVaultEnvelope> {
        return try {
            val raw = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    val maxBytes = VaultStorage.MAX_ENVELOPE_BYTES
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > maxBytes) {
                            throw IllegalArgumentException("Backup file exceeds the 5 MB limit.")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: throw IllegalStateException("Cannot open selected file")
            }
            val parsed = VaultStorage.parseEnvelopeJson(raw)
                ?: return Result.failure(IllegalArgumentException("Invalid .ksv backup format."))
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copySensitiveToClipboard(text: String) {
        copySensitiveToClipboard(text, null)
    }

    fun copySensitiveToClipboard(text: String, tag: String?) {
        val cm =
            getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("keyVault", text).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
            }
        }
        cm.setPrimaryClip(clip)
        val expiresAt = System.currentTimeMillis() + 30_000L
        _uiState.update { it.copy(clipboardExpiresAtMs = expiresAt, clipboardTag = tag) }
        clipboardWipeJob?.cancel()
        clipboardWipeJob = viewModelScope.launch {
            delay(30_000L)
            clearClipboard()
        }
    }

    fun clearClipboard() {
        clipboardWipeJob?.cancel()
        clipboardWipeJob = null
        _uiState.update { it.copy(clipboardExpiresAtMs = null, clipboardTag = null) }
        val cm =
            getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cm.clearPrimaryClip()
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }

    private fun throttledUsbUntil(): Long? {
        val now = System.currentTimeMillis()
        return usbThrottleUntilMs.takeIf { it > now }
    }

    /**
     * Starts an AOA USB sync exchange with the connected Linux desktop. Only
     * sealed encrypted envelopes are exchanged; any remote envelope is kept in
     * memory until the user verifies its PIN locally.
     */
    fun startUsbSync() {
        if (_uiState.value.isProcessing) return
        if (_usbSyncState.value.phase !is UsbSyncPhase.Idle &&
            _usbSyncState.value.phase !is UsbSyncPhase.Error &&
            _usbSyncState.value.phase !is UsbSyncPhase.Done
        ) {
            return
        }
        if (usbSyncJob?.isActive == true) {
            usbManager.cancel()
            usbSyncJob?.cancel()
        }
        usbRemoteEnvelope = null
        usbVerifiedPin = null
        val generation = sessionGeneration
        val throttleUntil = throttledUsbUntil()
        _usbSyncState.value = UsbSyncUiState(
            phase = UsbSyncPhase.Connecting,
            throttleUntilMs = throttleUntil,
        )

        usbSyncJob = viewModelScope.launch {
            try {
                val currentState = _uiState.value
                val localEnvelope = currentState.envelope
                val hasLocalVault = localEnvelope != null && currentState.isUnlocked
                val result = usbManager.exchange(
                    hasLocalVault = hasLocalVault,
                    localEnvelope = if (hasLocalVault) localEnvelope else null,
                )
                if (sessionGeneration != generation) {
                    usbManager.cancel()
                    return@launch
                }
                val remoteJson = result.remoteEnvelopeJson
                if (!result.remoteHasVault || remoteJson == null) {
                    if (hasLocalVault) {
                        _usbSyncState.value = UsbSyncUiState(
                            phase = UsbSyncPhase.Done(
                                "Sent this vault to the computer. Enter this vault’s PIN on the computer to finish restoring it.",
                            ),
                        )
                    } else {
                        _usbSyncState.value = UsbSyncUiState(
                            phase = UsbSyncPhase.Error(
                                "The computer does not have a vault to sync yet. Create or restore a vault on one device first.",
                            ),
                        )
                    }
                    return@launch
                }
                val parsed = VaultStorage.parseEnvelopeJson(remoteJson)
                    ?: throw IOException("Incoming vault envelope failed validation.")
                usbRemoteEnvelope = parsed
                _usbSyncState.value = UsbSyncUiState(
                    phase = UsbSyncPhase.EnterPin,
                    pinError = null,
                    throttleUntilMs = throttledUsbUntil(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (sessionGeneration != generation) return@launch
                if (_usbSyncState.value.phase !is UsbSyncPhase.Connecting) {
                    return@launch
                }
                _usbSyncState.value = UsbSyncUiState(
                    phase = UsbSyncPhase.Error(
                        e.message ?: "USB sync failed. Check the cable and try again.",
                    ),
                )
            }
        }
    }

    fun verifyUsbRemotePin(pin: String) {
        val remoteEnvelope = usbRemoteEnvelope ?: return
        if (_usbSyncState.value.phase !is UsbSyncPhase.EnterPin) return
        val now = System.currentTimeMillis()
        if (now < usbThrottleUntilMs) return
        if (!VaultCrypto.isValidNumericPin(pin)) {
            _usbSyncState.update {
                it.copy(
                    pinError = "Incoming PIN must contain only numbers (${VaultCrypto.PIN_MIN_LENGTH}-${VaultCrypto.PIN_MAX_LENGTH} digits).",
                )
            }
            return
        }
        val generation = sessionGeneration
        _usbSyncState.update {
            it.copy(phase = UsbSyncPhase.Verifying, pinError = null, actionError = null)
        }
        usbSyncJob = viewModelScope.launch {
            try {
                val incoming = withContext(Dispatchers.Default) {
                    VaultCrypto.unlockVaultEnvelope(pin, remoteEnvelope).first
                }
                if (sessionGeneration != generation) return@launch
                val currentState = _uiState.value
                val canMerge = currentState.isUnlocked && currentState.envelope != null
                val merged = if (canMerge) {
                    mergeVaultSecrets(currentState.secrets, incoming)
                } else {
                    null
                }
                usbVerifiedPin = pin
                usbFailureCount = 0
                usbThrottleUntilMs = 0L
                _usbSyncState.value = UsbSyncUiState(
                    phase = UsbSyncPhase.Preview(
                        remoteCount = incoming.size,
                        localCount = currentState.secrets.size,
                        addedCount = merged?.second ?: incoming.size,
                        skippedCount = merged?.third ?: 0,
                        totalCount = merged?.first?.size ?: incoming.size,
                        canMerge = canMerge,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: VaultCorruptionException) {
                if (sessionGeneration != generation) return@launch
                if (_usbSyncState.value.phase !is UsbSyncPhase.Verifying) return@launch
                _usbSyncState.update {
                    it.copy(
                        phase = UsbSyncPhase.EnterPin,
                        pinError = "Incoming vault data is corrupted and could not be decrypted.",
                        throttleUntilMs = throttledUsbUntil(),
                    )
                }
            } catch (_: Exception) {
                if (sessionGeneration != generation) return@launch
                if (_usbSyncState.value.phase !is UsbSyncPhase.Verifying) return@launch
                usbFailureCount += 1
                if (usbFailureCount >= 3) {
                    val delaySeconds = minOf(
                        300.0,
                        15.0 * Math.pow(2.0, (usbFailureCount - 3).toDouble()),
                    )
                    usbThrottleUntilMs = System.currentTimeMillis() + (delaySeconds * 1000).toLong()
                }
                _usbSyncState.update {
                    it.copy(
                        phase = UsbSyncPhase.EnterPin,
                        pinError = "Incorrect incoming vault PIN.",
                        throttleUntilMs = throttledUsbUntil(),
                    )
                }
            }
        }
    }

    fun applyUsbSync(mode: ImportMode) {
        val remoteEnvelope = usbRemoteEnvelope ?: return
        val pin = usbVerifiedPin ?: return
        val state = _usbSyncState.value
        val preview = state.phase as? UsbSyncPhase.Preview ?: return
        if (mode == ImportMode.MERGE && !preview.canMerge) return
        if (_uiState.value.isProcessing) return
        _usbSyncState.value = UsbSyncUiState(phase = UsbSyncPhase.Applying)
        usbSyncJob = viewModelScope.launch {
            try {
                val result = importEnvelope(remoteEnvelope, pin, mode)
                result.onSuccess { importResult ->
                    usbVerifiedPin = null
                    usbRemoteEnvelope = null
                    if (!preview.canMerge) {
                        // Fresh-device restore unlocks the vault and replaces the lock
                        // screen, so there is no dialog left to show a completion state.
                        _usbSyncState.value = UsbSyncUiState()
                        return@onSuccess
                    }
                    val message = if (importResult.mode == ImportMode.MERGE) {
                        if (importResult.addedCount == 0) {
                            "No new entries found. Your vault is already up to date."
                        } else {
                            val addedLabel =
                                if (importResult.addedCount == 1) "1 entry" else "${importResult.addedCount} entries"
                            val skippedSuffix =
                                if (importResult.skippedCount > 0) " (${importResult.skippedCount} skipped)" else ""
                            "Added $addedLabel$skippedSuffix. Total: ${importResult.totalCount} entries."
                        }
                    } else {
                        "Vault replaced from the connected computer."
                    }
                    _usbSyncState.value = UsbSyncUiState(phase = UsbSyncPhase.Done(message))
                }.onFailure { error ->
                    if (_usbSyncState.value.phase is UsbSyncPhase.Applying) {
                        _usbSyncState.value = UsbSyncUiState(
                            phase = preview,
                            actionError = error.message ?: "Unable to apply the incoming vault.",
                        )
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isProcessing = false) }
                throw e
            }
        }
    }

    private fun clearUsbSyncSession() {
        usbSyncJob?.cancel()
        usbSyncJob = null
        usbManager.cancel()
        usbRemoteEnvelope = null
        usbVerifiedPin = null
        _usbSyncState.value = UsbSyncUiState()
    }

    fun dismissUsbSync() {
        clearUsbSyncSession()
    }

    fun cancelUsbSync() {
        clearUsbSyncSession()
    }

    private fun maybeAutoStartUsbSync() {
        val state = _uiState.value
        if (state.isLoadingStorage) {
            pendingUsbAttachStart = true
            return
        }
        // Never restore or expose a vault that is currently locked on this device.
        if (state.envelope != null && !state.isUnlocked) return
        val phase = _usbSyncState.value.phase
        if (phase !is UsbSyncPhase.Idle &&
            phase !is UsbSyncPhase.Error &&
            phase !is UsbSyncPhase.Done
        ) {
            return
        }
        startUsbSync()
    }

    fun onUsbIntent(intent: android.content.Intent) {
        usbManager.onUsbIntent(intent)
        if (intent.action == USB_ACCESSORY_ACTION) {
            maybeAutoStartUsbSync()
        }
    }

    fun onAppBackgrounded() {
        val phase = _usbSyncState.value.phase
        if (phase is UsbSyncPhase.Idle ||
            phase is UsbSyncPhase.Done ||
            phase is UsbSyncPhase.Error
        ) {
            return
        }
        clearUsbSyncSession()
    }

    override fun onCleared() {
        super.onCleared()
        usbSyncJob?.cancel()
        usbManager.stop()
    }
}

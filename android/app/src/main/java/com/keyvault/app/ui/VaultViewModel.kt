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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = VaultStorage(application)
    val bip39 = Bip39Engine(application)
    private val themePrefs =
        application.getSharedPreferences("keystone_prefs", Context.MODE_PRIVATE)

    private var derivedKey: SecretKey? = null
    private var autoLockJob: Job? = null
    private var clipboardWipeJob: Job? = null
    private val derivedAddressCache = HashMap<String, DerivedWalletAddresses>()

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
        }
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
        autoLockJob?.cancel()
        autoLockJob = null
        derivedKey = null
        derivedAddressCache.clear()
        _uiState.update {
            it.copy(
                isUnlocked = false,
                secrets = emptyList(),
                authError = null,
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
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, authError = null) }
            try {
                val (nextEnv, key) = withContext(Dispatchers.Default) {
                    VaultCrypto.createVaultEnvelope(pin, emptyList(), settings)
                }
                withContext(Dispatchers.IO) { storage.saveVaultEnvelope(nextEnv) }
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
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, authError = null) }
            try {
                val (decrypted, key) = withContext(Dispatchers.Default) {
                    VaultCrypto.unlockVaultEnvelope(pin, env)
                }
                val resetEnv = env.copy(
                    securityState = env.securityState.copy(
                        failedAttempts = 0,
                        lockedUntilTimestamp = null,
                    ),
                )
                withContext(Dispatchers.IO) { storage.saveVaultEnvelope(resetEnv) }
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
            } catch (_: Exception) {
                val nextFailed = env.securityState.failedAttempts + 1
                val maxAllowed = env.securityState.maxAttempts
                if (nextFailed >= maxAllowed) {
                    withContext(Dispatchers.IO) { storage.wipeVaultEnvelope() }
                    derivedKey = null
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
                    withContext(Dispatchers.IO) { storage.saveVaultEnvelope(updatedEnv) }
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
        _uiState.update { it.copy(isProcessing = true, authError = null) }
        return try {
            val (decrypted, key) = withContext(Dispatchers.Default) {
                VaultCrypto.unlockVaultEnvelope(pin, imported)
            }
            if (mode == ImportMode.MERGE && currentKey != null && currentEnv != null) {
                val (merged, addedCount, skippedCount) = mergeVaultSecrets(
                    existing = currentState.secrets,
                    incoming = decrypted,
                )
                if (addedCount > 0) {
                    val updatedEnv = withContext(Dispatchers.Default) {
                        VaultCrypto.encryptVaultWithKey(currentKey, merged, currentEnv)
                    }
                    withContext(Dispatchers.IO) { storage.saveVaultEnvelope(updatedEnv) }
                    _uiState.update {
                        it.copy(
                            envelope = updatedEnv,
                            secrets = merged,
                            isProcessing = false,
                            authError = null,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isProcessing = false, authError = null) }
                }
                registerUserInteraction()
                return Result.success(
                    ImportVaultResult(
                        mode = ImportMode.MERGE,
                        addedCount = addedCount,
                        skippedCount = skippedCount,
                        totalCount = merged.size,
                    ),
                )
            }
            val cleanEnv = imported.copy(
                securityState = imported.securityState.copy(
                    failedAttempts = 0,
                    lockedUntilTimestamp = null,
                ),
            )
            withContext(Dispatchers.IO) { storage.saveVaultEnvelope(cleanEnv) }
            derivedKey = key
            derivedAddressCache.clear()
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
            Result.success(
                ImportVaultResult(
                    mode = ImportMode.REPLACE,
                    addedCount = decrypted.size,
                    skippedCount = 0,
                    totalCount = decrypted.size,
                ),
            )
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
    ) {
        val key = derivedKey ?: return
        val env = _uiState.value.envelope ?: return
        val now = Instant.now().toString()
        val prevSeed = existing as? SeedPhraseSecret
        val newSecret = SeedPhraseSecret(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            words = words,
            wordCount = words.size,
            passphrase = prevSeed?.passphrase ?: "",
            derivationHint = prevSeed?.derivationHint ?: "m/84'/0'/0'",
            checksumValid = checksumValid,
        )
        val currentSecrets = _uiState.value.secrets
        val exists = currentSecrets.any { it.id == newSecret.id }
        val nextSecrets = if (exists) {
            currentSecrets.map { if (it.id == newSecret.id) newSecret else it }
        } else {
            listOf(newSecret) + currentSecrets
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            try {
                val updatedEnv = withContext(Dispatchers.Default) {
                    VaultCrypto.encryptVaultWithKey(key, nextSecrets, env)
                }
                withContext(Dispatchers.IO) { storage.saveVaultEnvelope(updatedEnv) }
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
            } catch (_: Exception) {
                _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    fun deleteSecret(id: String) {
        val key = derivedKey ?: return
        val env = _uiState.value.envelope ?: return
        val nextSecrets = _uiState.value.secrets.filterNot { it.id == id }
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true) }
            try {
                val updatedEnv = withContext(Dispatchers.Default) {
                    VaultCrypto.encryptVaultWithKey(key, nextSecrets, env)
                }
                withContext(Dispatchers.IO) { storage.saveVaultEnvelope(updatedEnv) }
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
            } catch (_: Exception) {
                _uiState.update { it.copy(isProcessing = false) }
            }
        }
    }

    suspend fun rotatePin(currentPin: String, newPin: String): Result<Unit> {
        val env = _uiState.value.envelope
            ?: return Result.failure(IllegalStateException("No active vault"))
        val secrets = _uiState.value.secrets
        _uiState.update { it.copy(isProcessing = true) }
        return try {
            val (nextEnv, key) = withContext(Dispatchers.Default) {
                VaultCrypto.unlockVaultEnvelope(currentPin, env)
                VaultCrypto.rotateVaultPin(
                    newPin = newPin,
                    secrets = secrets,
                    settings = SecuritySettings(
                        maxAttempts = env.securityState.maxAttempts,
                        autoLockMinutes = env.securityState.autoLockMinutes,
                    ),
                )
            }
            withContext(Dispatchers.IO) { storage.saveVaultEnvelope(nextEnv) }
            derivedKey = key
            _uiState.update {
                it.copy(
                    envelope = nextEnv,
                    isProcessing = false,
                )
            }
            registerUserInteraction()
            Result.success(Unit)
        } catch (_: Exception) {
            _uiState.update { it.copy(isProcessing = false) }
            Result.failure(IllegalArgumentException("Current PIN is incorrect."))
        }
    }

    fun updateSettings(settings: SecuritySettings) {
        val env = _uiState.value.envelope ?: return
        val updatedEnv = env.copy(
            securityState = env.securityState.copy(
                maxAttempts = settings.maxAttempts,
                autoLockMinutes = settings.autoLockMinutes,
            ),
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { storage.saveVaultEnvelope(updatedEnv) }
            _uiState.update { it.copy(envelope = updatedEnv) }
            registerUserInteraction()
        }
    }

    fun wipeVault() {
        viewModelScope.launch {
            clearClipboard()
            withContext(Dispatchers.IO) { storage.wipeVaultEnvelope() }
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
                    inspectedSecretId = null,
                    editingSecret = null,
                    isComposerOpen = false,
                    activeTab = VaultTab.VAULT,
                )
            }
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
        _uiState.update { it.copy(clipboardExpiresAtMs = expiresAt) }
        clipboardWipeJob?.cancel()
        clipboardWipeJob = viewModelScope.launch {
            delay(30_000L)
            clearClipboard()
        }
    }

    fun clearClipboard() {
        clipboardWipeJob?.cancel()
        clipboardWipeJob = null
        _uiState.update { it.copy(clipboardExpiresAtMs = null) }
        val cm =
            getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cm.clearPrimaryClip()
        } else {
            cm.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }
}

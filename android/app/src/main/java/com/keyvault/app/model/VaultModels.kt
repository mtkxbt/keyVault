@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.keyvault.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val VaultJson = Json {
    classDiscriminator = "type"
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

@Serializable
sealed class VaultSecret {
    abstract val id: String
    abstract val title: String
    abstract val createdAt: String
    abstract val updatedAt: String
}

@Serializable
@SerialName("seedphrase")
data class SeedPhraseSecret(
    override val id: String,
    override val title: String,
    override val createdAt: String,
    override val updatedAt: String,
    val words: List<String>,
    val wordCount: Int,
    val passphrase: String = "",
    val derivationHint: String = "m/84'/0'/0'",
    val checksumValid: Boolean = true,
) : VaultSecret()

@Serializable
@SerialName("password")
data class PasswordSecret(
    override val id: String,
    override val title: String,
    override val createdAt: String,
    override val updatedAt: String,
    val username: String = "",
    val password: String = "",
    val url: String = "",
    val notes: String = "",
) : VaultSecret()

@Serializable
@SerialName("descriptor")
data class WalletDescriptorSecret(
    override val id: String,
    override val title: String,
    override val createdAt: String,
    override val updatedAt: String,
    val descriptor: String = "",
    val network: String = "mainnet",
    val fingerprint: String = "",
    val notes: String = "",
) : VaultSecret()

@Serializable
@SerialName("note")
data class NoteSecret(
    override val id: String,
    override val title: String,
    override val createdAt: String,
    override val updatedAt: String,
    val body: String = "",
) : VaultSecret()

@Serializable
data class SecuritySettings(
    val maxAttempts: Int = 5,
    val autoLockMinutes: Int = 5,
)

@Serializable
data class SecurityState(
    val failedAttempts: Int = 0,
    val maxAttempts: Int = 5,
    val lockedUntilTimestamp: Long? = null,
    val autoLockMinutes: Int = 5,
)

@Serializable
data class KdfSpec(
    val algorithm: String = "PBKDF2",
    val hash: String = "SHA-256",
    val iterations: Int = 310_000,
    val saltBase64: String,
)

@Serializable
data class CipherSpec(
    val algorithm: String = "AES-GCM",
    val ivBase64: String,
    val ciphertextBase64: String,
)

@Serializable
data class SealedVaultEnvelope(
    val version: Int = 1,
    val kdf: KdfSpec,
    val cipher: CipherSpec,
    val securityState: SecurityState = SecurityState(),
)

enum class VaultTab {
    VAULT,
    SETTINGS,
}

enum class ImportMode {
    MERGE,
    REPLACE,
}

data class ImportVaultResult(
    val mode: ImportMode,
    val addedCount: Int,
    val skippedCount: Int,
    val totalCount: Int,
)

enum class ThemePreference(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(raw: String?): ThemePreference {
            return entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
        }
    }
}

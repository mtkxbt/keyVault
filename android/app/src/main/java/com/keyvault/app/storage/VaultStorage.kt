package com.keyvault.app.storage

import android.content.Context
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.VaultJson
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class VaultStorage(context: Context) {
    private val vaultFile = File(context.filesDir, "primary_envelope.ksv")

    @Synchronized
    fun loadVaultEnvelope(): SealedVaultEnvelope? {
        return try {
            if (!vaultFile.exists()) return null
            val text = vaultFile.readText(Charsets.UTF_8)
            val parsed = VaultJson.decodeFromString<SealedVaultEnvelope>(text)
            if (isValidSealedEnvelope(parsed)) parsed else null
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun saveVaultEnvelope(envelope: SealedVaultEnvelope) {
        val serialized = VaultJson.encodeToString(SealedVaultEnvelope.serializer(), envelope)
        val tmpFile = File(vaultFile.parentFile, "${vaultFile.name}.tmp")
        tmpFile.writeText(serialized, Charsets.UTF_8)
        try {
            Files.move(
                tmpFile.toPath(),
                vaultFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            try {
                Files.move(
                    tmpFile.toPath(),
                    vaultFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } finally {
                tmpFile.delete()
            }
        }
    }

    @Synchronized
    fun wipeVaultEnvelope() {
        if (vaultFile.exists()) {
            vaultFile.delete()
        }
    }

    companion object {
        const val MAX_ENVELOPE_BYTES = 5 * 1024 * 1024
        private const val MIN_KDF_ITERATIONS = 310_000
        private const val MAX_KDF_ITERATIONS = 2_000_000

        fun isValidSealedEnvelope(envelope: SealedVaultEnvelope): Boolean {
            return envelope.version == 1 &&
                envelope.kdf.algorithm == "PBKDF2" &&
                envelope.kdf.hash == "SHA-256" &&
                envelope.kdf.iterations in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS &&
                envelope.kdf.saltBase64.isNotBlank() &&
                envelope.cipher.algorithm == "AES-GCM" &&
                envelope.cipher.ivBase64.isNotBlank() &&
                envelope.cipher.ciphertextBase64.isNotBlank() &&
                envelope.securityState.failedAttempts >= 0 &&
                envelope.securityState.maxAttempts in 1..100 &&
                envelope.securityState.autoLockMinutes in 1..120
        }

        fun parseEnvelopeJson(raw: String): SealedVaultEnvelope? {
            return try {
                val parsed = VaultJson.decodeFromString<SealedVaultEnvelope>(raw)
                if (isValidSealedEnvelope(parsed)) parsed else null
            } catch (_: Exception) {
                null
            }
        }
    }
}

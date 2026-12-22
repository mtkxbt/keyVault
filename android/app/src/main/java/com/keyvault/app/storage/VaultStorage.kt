package com.keyvault.app.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.VaultJson
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class VaultStorage(context: Context) {
    private val vaultFile = File(context.filesDir, "primary_envelope.ksv")
    private val keyAlias = "keyvault_local_storage_key"

    fun loadVaultEnvelope(): SealedVaultEnvelope? {
        return try {
            if (!vaultFile.exists()) return null
            val stored = vaultFile.readBytes()
            if (stored.size > MAX_ENVELOPE_BYTES + 64) return null
            val isLocallyWrapped = stored.size >= LOCAL_MAGIC.size && stored.copyOfRange(0, LOCAL_MAGIC.size).contentEquals(LOCAL_MAGIC)
            val text = if (isLocallyWrapped) {
                decryptLocalEnvelope(stored.copyOfRange(LOCAL_MAGIC.size, stored.size)).toString(Charsets.UTF_8)
            } else {
                String(stored, Charsets.UTF_8)
            }
            val parsed = VaultJson.decodeFromString<SealedVaultEnvelope>(text)
            if (isValidSealedEnvelope(parsed)) parsed else null
        } catch (_: Exception) {
            null
        }
    }

    fun saveVaultEnvelope(envelope: SealedVaultEnvelope) {
        val serialized = VaultJson.encodeToString(SealedVaultEnvelope.serializer(), envelope)
        val wrapped = LOCAL_MAGIC + encryptLocalEnvelope(serialized.toByteArray(Charsets.UTF_8))
        val tmpFile = File(vaultFile.parentFile, "${vaultFile.name}.tmp")
        tmpFile.writeBytes(wrapped)
        if (!tmpFile.renameTo(vaultFile)) {
            vaultFile.writeBytes(wrapped)
            tmpFile.delete()
        }
    }

    fun wipeVaultEnvelope() {
        if (vaultFile.exists()) {
            vaultFile.delete()
        }
        runCatching {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            keyStore.deleteEntry(keyAlias)
        }
    }

    private fun localKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encryptLocalEnvelope(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, localKey())
        return cipher.iv + cipher.doFinal(plaintext)
    }

    private fun decryptLocalEnvelope(payload: ByteArray): ByteArray {
        require(payload.size > 12) { "Invalid local vault wrapper." }
        val iv = payload.copyOfRange(0, 12)
        val ciphertext = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, localKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    companion object {
        private val LOCAL_MAGIC = byteArrayOf(0x4b, 0x56, 0x4c, 0x54, 0x01)
        const val MAX_ENVELOPE_BYTES = 5 * 1024 * 1024
        private const val MIN_KDF_ITERATIONS = 310_000
        private const val MAX_KDF_ITERATIONS = 2_000_000

        fun isValidSealedEnvelope(envelope: SealedVaultEnvelope): Boolean {
            return envelope.version == 1 &&
                ((envelope.kdf.algorithm == "PBKDF2" && envelope.kdf.hash == "SHA-256" && envelope.kdf.iterations in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) ||
                    (envelope.kdf.algorithm == "Argon2id" && envelope.kdf.hash == "BLAKE2b-512" && envelope.kdf.iterations in 2..4 && (envelope.kdf.memoryKiB ?: 0) in 19_456..65_536 && envelope.kdf.parallelism == 1)) &&
                hasBase64Length(envelope.kdf.saltBase64, 16) &&
                envelope.cipher.algorithm == "AES-GCM" &&
                hasBase64Length(envelope.cipher.ivBase64, 12) &&
                hasValidCiphertext(envelope.cipher.ciphertextBase64) &&
                envelope.securityState.failedAttempts >= 0 &&
                envelope.securityState.maxAttempts in 1..100 &&
                envelope.securityState.autoLockMinutes in 1..120
        }

        private fun hasBase64Length(value: String, expectedBytes: Int): Boolean {
            return try {
                android.util.Base64.decode(value, android.util.Base64.DEFAULT).size == expectedBytes
            } catch (_: IllegalArgumentException) {
                false
            }
        }

        private fun hasValidCiphertext(value: String): Boolean {
            return try {
                val size = android.util.Base64.decode(value, android.util.Base64.DEFAULT).size
                size in 16..MAX_ENVELOPE_BYTES
            } catch (_: IllegalArgumentException) {
                false
            }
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

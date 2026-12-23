package com.keyvault.app.crypto

import android.util.Base64
import com.keyvault.app.model.CipherSpec
import com.keyvault.app.model.KdfSpec
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.SecuritySettings
import com.keyvault.app.model.SecurityState
import com.keyvault.app.model.VaultJson
import com.keyvault.app.model.VaultSecret
import kotlinx.serialization.builtins.ListSerializer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class VaultCorruptionException(message: String) : Exception(message)

object VaultCrypto {
    private const val PBKDF2_ITERATIONS = 310_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    const val PIN_MIN_LENGTH = 4
    const val PIN_MAX_LENGTH = 16

    private val secureRandom = SecureRandom()

    fun sanitizeNumericPin(value: String): String {
        return value.filter { it in '0'..'9' }.take(PIN_MAX_LENGTH)
    }

    fun isValidNumericPin(pin: String): Boolean {
        return pin.length in PIN_MIN_LENGTH..PIN_MAX_LENGTH && pin.all { it in '0'..'9' }
    }

    private fun randomBytes(length: Int): ByteArray {
        return ByteArray(length).apply { secureRandom.nextBytes(this) }
    }

    private fun toBase64(bytes: ByteArray): String {
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun fromBase64(value: String): ByteArray {
        return Base64.decode(value, Base64.DEFAULT)
    }

    fun deriveVaultKey(
        pin: String,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS,
    ): SecretKey {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        var encoded: ByteArray? = null
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            encoded = factory.generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
            encoded?.fill(0)
        }
    }

    private fun encryptSecrets(
        key: SecretKey,
        secrets: List<VaultSecret>,
    ): Pair<String, String> {
        val iv = randomBytes(IV_BYTES)
        val json = VaultJson.encodeToString(ListSerializer(VaultSecret.serializer()), secrets)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        return toBase64(iv) to toBase64(ciphertext)
    }

    fun createVaultEnvelope(
        pin: String,
        secrets: List<VaultSecret>,
        settings: SecuritySettings,
    ): Pair<SealedVaultEnvelope, SecretKey> {
        require(isValidNumericPin(pin)) {
            "Master PIN must contain 4 to 16 numeric digits only."
        }
        val salt = randomBytes(SALT_BYTES)
        val key = deriveVaultKey(pin, salt, PBKDF2_ITERATIONS)
        val (ivBase64, ciphertextBase64) = encryptSecrets(key, secrets)

        val envelope = SealedVaultEnvelope(
            version = 1,
            kdf = KdfSpec(
                algorithm = "PBKDF2",
                hash = "SHA-256",
                iterations = PBKDF2_ITERATIONS,
                saltBase64 = toBase64(salt),
            ),
            cipher = CipherSpec(
                algorithm = "AES-GCM",
                ivBase64 = ivBase64,
                ciphertextBase64 = ciphertextBase64,
            ),
            securityState = SecurityState(
                failedAttempts = 0,
                maxAttempts = settings.maxAttempts,
                lockedUntilTimestamp = null,
                autoLockMinutes = settings.autoLockMinutes,
            ),
        )
        return envelope to key
    }

    fun unlockVaultEnvelope(
        pin: String,
        envelope: SealedVaultEnvelope,
    ): Pair<List<VaultSecret>, SecretKey> {
        val iterations = envelope.kdf.iterations
        if (iterations !in PBKDF2_ITERATIONS..2_000_000) {
            throw VaultCorruptionException("Invalid KDF iteration count.")
        }
        val salt: ByteArray
        val iv: ByteArray
        val ciphertext: ByteArray
        try {
            salt = fromBase64(envelope.kdf.saltBase64)
            iv = fromBase64(envelope.cipher.ivBase64)
            ciphertext = fromBase64(envelope.cipher.ciphertextBase64)
        } catch (_: IllegalArgumentException) {
            throw VaultCorruptionException("Corrupted vault encryption data.")
        }
        if (salt.isEmpty() || iv.size != IV_BYTES || ciphertext.isEmpty()) {
            throw VaultCorruptionException("Corrupted vault encryption data.")
        }

        val key = deriveVaultKey(pin, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val decryptedBytes = cipher.doFinal(ciphertext)
        val decryptedJson = String(decryptedBytes, Charsets.UTF_8)
        val secrets = try {
            VaultJson.decodeFromString(ListSerializer(VaultSecret.serializer()), decryptedJson)
        } catch (_: Exception) {
            throw VaultCorruptionException("Corrupted vault payload.")
        }
        return secrets to key
    }

    fun encryptVaultWithKey(
        key: SecretKey,
        secrets: List<VaultSecret>,
        existingEnvelope: SealedVaultEnvelope,
    ): SealedVaultEnvelope {
        val (ivBase64, ciphertextBase64) = encryptSecrets(key, secrets)
        return existingEnvelope.copy(
            cipher = CipherSpec(
                algorithm = "AES-GCM",
                ivBase64 = ivBase64,
                ciphertextBase64 = ciphertextBase64,
            ),
        )
    }

    fun rotateVaultPin(
        newPin: String,
        secrets: List<VaultSecret>,
        settings: SecuritySettings,
    ): Pair<SealedVaultEnvelope, SecretKey> {
        return createVaultEnvelope(newPin, secrets, settings)
    }
}

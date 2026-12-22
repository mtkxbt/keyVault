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
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultCrypto {
    private const val PBKDF2_ITERATIONS = 310_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val ARGON2_ITERATIONS = 2
    private const val ARGON2_MEMORY_KIB = 19_456
    private const val ARGON2_PARALLELISM = 1

    const val PIN_MIN_LENGTH = 4
    const val PIN_MAX_LENGTH = 16

    private val secureRandom = SecureRandom()

    fun sanitizeNumericPin(value: String): String {
        return value.filter { it.isDigit() }.take(PIN_MAX_LENGTH)
    }

    fun isValidNumericPin(pin: String): Boolean {
        return pin.length in PIN_MIN_LENGTH..PIN_MAX_LENGTH && pin.all { it.isDigit() }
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

    private fun deriveArgon2VaultKey(pin: String, salt: ByteArray, iterations: Int, memoryKiB: Int, parallelism: Int): SecretKey {
        val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(iterations)
            .withMemoryAsKB(memoryKiB)
            .withParallelism(parallelism)
            .withSalt(salt)
            .build()
        val password = pin.toCharArray()
        val keyBytes = ByteArray(32)
        return try {
            Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password, keyBytes)
            SecretKeySpec(keyBytes, "AES")
        } finally {
            password.fill('\u0000')
            keyBytes.fill(0)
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
        val key = deriveArgon2VaultKey(pin, salt, ARGON2_ITERATIONS, ARGON2_MEMORY_KIB, ARGON2_PARALLELISM)
        val (ivBase64, ciphertextBase64) = encryptSecrets(key, secrets)

        val envelope = SealedVaultEnvelope(
            version = 1,
            kdf = KdfSpec(
                algorithm = "Argon2id",
                hash = "BLAKE2b-512",
                iterations = ARGON2_ITERATIONS,
                saltBase64 = toBase64(salt),
                memoryKiB = ARGON2_MEMORY_KIB,
                parallelism = ARGON2_PARALLELISM,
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
        require(iterations in 1..2_000_000) { "Invalid KDF iteration count." }
        val salt = fromBase64(envelope.kdf.saltBase64)
        val iv = fromBase64(envelope.cipher.ivBase64)
        val ciphertext = fromBase64(envelope.cipher.ciphertextBase64)
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES && ciphertext.size >= GCM_TAG_BITS / 8) {
            "Invalid encrypted vault parameters."
        }

        val key = when (envelope.kdf.algorithm) {
            "Argon2id" -> {
                val memoryKiB = requireNotNull(envelope.kdf.memoryKiB)
                val parallelism = requireNotNull(envelope.kdf.parallelism)
                require(envelope.kdf.hash == "BLAKE2b-512" && iterations in 2..4 && memoryKiB in 19_456..65_536 && parallelism == 1) { "Invalid Argon2id parameters." }
                deriveArgon2VaultKey(pin, salt, iterations, memoryKiB, parallelism)
            }
            "PBKDF2" -> {
                require(envelope.kdf.hash == "SHA-256" && iterations in PBKDF2_ITERATIONS..2_000_000) { "Invalid PBKDF2 parameters." }
                deriveVaultKey(pin, salt, iterations)
            }
            else -> throw IllegalArgumentException("Unsupported KDF algorithm.")
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val decryptedBytes = cipher.doFinal(ciphertext)
        val decryptedJson = String(decryptedBytes, Charsets.UTF_8)
        val secrets = VaultJson.decodeFromString(ListSerializer(VaultSecret.serializer()), decryptedJson)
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

package com.keyvault.app.usb

import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.VaultJson
import com.keyvault.app.storage.VaultStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Result of a USB sync session: whether the remote side has a vault, and its
 * sealed envelope JSON if so. The caller handles decryption/import locally.
 */
data class UsbSyncResult(
    val remoteHasVault: Boolean,
    val remoteEnvelopeJson: String? = null,
)

@Serializable
@SerialName("UsbHello")
private data class UsbHello(
    val app: String,
    val protocol: Int,
    val hasVault: Boolean,
)

@Serializable
@SerialName("UsbError")
private data class UsbError(
    val message: String? = null,
)

/**
 * Runs the keyVault USB sync protocol over an already-opened accessory connection.
 *
 * Phone-side sequence (desktop waits for phone HELLO first):
 *
 *   send HELLO → read HELLO → [desktop has vault? read ENVELOPE, send ACK]
 *                                      [phone has vault? send ENVELOPE, read ACK]
 *   → read DONE → send DONE
 */
class UsbSyncSession(
    private val input: InputStream,
    private val output: OutputStream,
    private val hasLocalVault: Boolean,
    private val localEnvelopeJson: String?,
) {

    private val readScratch = ByteArray(UsbSyncFrame.BULK_CHUNK)
    private var readStart = 0
    private var readEnd = 0

    private fun readFully(buffer: ByteArray, timeoutMs: Int) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var offset = 0
        while (offset < buffer.size) {
            if (readStart == readEnd) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) throw IOException("USB sync timed out.")
                // Read full chunks and consume partial frames from the local buffer. A tiny
                // read request against the USB accessory endpoint can drop trailing bytes.
                val read = input.read(readScratch, 0, readScratch.size)
                if (read < 0) throw IOException("USB connection closed.")
                if (read == 0) continue
                readStart = 0
                readEnd = read
            }
            val take = minOf(buffer.size - offset, readEnd - readStart)
            System.arraycopy(readScratch, readStart, buffer, offset, take)
            readStart += take
            offset += take
        }
    }

    private fun readExactly(len: Int, timeoutMs: Int): ByteArray {
        if (len == 0) return ByteArray(0)
        val buffer = ByteArray(len)
        readFully(buffer, timeoutMs)
        return buffer
    }

    private fun writeFully(data: ByteArray, timeoutMs: Int) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var offset = 0
        while (offset < data.size) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) throw IOException("USB transfer timed out.")
            val chunk = minOf(UsbSyncFrame.BULK_CHUNK, data.size - offset)
            output.write(data, offset, chunk)
            offset += chunk
        }
        output.flush()
    }

    private fun sendFrame(type: Byte, payload: ByteArray, timeoutMs: Int) {
        val frame = encodeFrame(type, payload)
        writeFully(frame, timeoutMs)
    }

    private fun readFrame(timeoutMs: Int): UsbSyncIncomingFrame {
        val header = readExactly(UsbSyncFrame.HEADER_LEN, timeoutMs)
        if (header[0] != UsbSyncFrame.MAGIC[0] ||
            header[1] != UsbSyncFrame.MAGIC[1] ||
            header[2] != UsbSyncFrame.MAGIC[2] ||
            header[3] != UsbSyncFrame.MAGIC[3]
        ) {
            throw IOException("Unexpected USB data. Open keyVault on the computer.")
        }
        if (header[4] != UsbSyncFrame.PROTOCOL_VERSION) {
            throw IOException("Update keyVault on both devices.")
        }
        if (header[6].toInt() != 0 || header[7].toInt() != 0) {
            throw IOException("Invalid USB sync data.")
        }
        val type = header[5]
        val maxPayload = when (type) {
            UsbSyncFrame.TYPE_HELLO -> UsbSyncFrame.MAX_HELLO_BYTES
            UsbSyncFrame.TYPE_ENVELOPE -> UsbSyncFrame.MAX_ENVELOPE_BYTES
            UsbSyncFrame.TYPE_ACK, UsbSyncFrame.TYPE_DONE -> 0
            UsbSyncFrame.TYPE_ERROR -> UsbSyncFrame.MAX_ERROR_BYTES
            else -> throw IOException("Unsupported USB sync frame type: ${type}")
        }
        val len = ((header[8].toInt() and 0xFF) shl 24) or
            ((header[9].toInt() and 0xFF) shl 16) or
            ((header[10].toInt() and 0xFF) shl 8) or
            (header[11].toInt() and 0xFF)
        if (len > maxPayload) {
            throw IOException("USB sync data is too large.")
        }
        val payload = readExactly(len, timeoutMs)
        return UsbSyncIncomingFrame(type, payload)
    }

    private fun readExpected(type: Byte, timeoutMs: Int): ByteArray {
        val frame = readFrame(timeoutMs)
        if (frame.type == UsbSyncFrame.TYPE_ERROR) {
            throw IOException(parseErrorPayload(frame.payload))
        }
        if (frame.type != type) {
            throw IOException("Unexpected USB sync message.")
        }
        return frame.payload
    }

    private fun parseHello(payload: ByteArray): Boolean {
        val text = String(payload, StandardCharsets.UTF_8)
        val hello = VaultJson.decodeFromString(UsbHello.serializer(), text)
        if (hello.app != "keyVault") {
            throw IOException("Open keyVault on the other device.")
        }
        if (hello.protocol != UsbSyncFrame.PROTOCOL_VERSION.toInt()) {
            throw IOException("Update keyVault on both devices.")
        }
        return hello.hasVault
    }

    private fun validateEnvelopeJson(raw: String): String {
        if (raw.toByteArray(StandardCharsets.UTF_8).size > UsbSyncFrame.MAX_ENVELOPE_BYTES) {
            throw IOException("Incoming vault exceeds 5 MB.")
        }
        try {
            VaultJson.parseToJsonElement(raw)
        } catch (_: Exception) {
            throw IOException("Incoming vault is not valid JSON.")
        }
        val envelope = try {
            VaultJson.decodeFromString(SealedVaultEnvelope.serializer(), raw)
        } catch (_: Exception) {
            throw IOException("Incoming vault is invalid.")
        }
        if (!VaultStorage.isValidSealedEnvelope(envelope)) {
            throw IOException("Incoming vault is invalid.")
        }
        val salt: ByteArray
        val iv: ByteArray
        val ciphertext: ByteArray
        try {
            val decoder = Base64.getDecoder()
            salt = decoder.decode(envelope.kdf.saltBase64)
            iv = decoder.decode(envelope.cipher.ivBase64)
            ciphertext = decoder.decode(envelope.cipher.ciphertextBase64)
        } catch (_: IllegalArgumentException) {
            throw IOException("Incoming vault data is invalid.")
        }
        if (salt.isEmpty() || salt.size > 64 || iv.size != 12 || ciphertext.isEmpty()) {
            throw IOException("Invalid vault encryption.")
        }
        return raw
    }

    private fun parseErrorPayload(payload: ByteArray): String {
        val text = String(payload, StandardCharsets.UTF_8)
        return try {
            val error = VaultJson.decodeFromString(UsbError.serializer(), text)
            error.message?.takeIf { it.isNotEmpty() }
                ?: "The computer rejected the USB sync request."
        } catch (_: Exception) {
            "Computer rejected USB sync."
        }
    }

    /**
     * Executes the protocol and returns the remote envelope result.
     */
    suspend fun run(): UsbSyncResult = withContext(Dispatchers.Default) {
        // Phone sends HELLO first so the desktop can unblock its initial read.
        val helloPayload =
            """{"app":"keyVault","protocol":${UsbSyncFrame.PROTOCOL_VERSION.toInt()},"hasVault":$hasLocalVault}"""
                .toByteArray(StandardCharsets.UTF_8)
        sendFrame(UsbSyncFrame.TYPE_HELLO, helloPayload, UsbSyncFrame.SOCKET_TIMEOUT_MS)

        // Read desktop HELLO (desktop waits up to 60s for this).
        val desktopHello = readExpected(UsbSyncFrame.TYPE_HELLO, UsbSyncFrame.HELLO_WAIT_MS)
        val desktopHasVault = parseHello(desktopHello)

        var remoteEnvelope: String? = null

        // If desktop has a vault, receive its envelope, then ACK.
        if (desktopHasVault) {
            val desktopEnvelope = readExpected(UsbSyncFrame.TYPE_ENVELOPE, UsbSyncFrame.SOCKET_TIMEOUT_MS)
            val desktopJson = String(desktopEnvelope, StandardCharsets.UTF_8)
            validateEnvelopeJson(desktopJson)
            sendFrame(UsbSyncFrame.TYPE_ACK, ByteArray(0), UsbSyncFrame.SOCKET_TIMEOUT_MS)
            remoteEnvelope = desktopJson
        }

        // If phone has a vault, send its envelope, then wait for ACK.
        if (hasLocalVault) {
            localEnvelopeJson?.let { envelope ->
                validateEnvelopeJson(envelope)
                sendFrame(UsbSyncFrame.TYPE_ENVELOPE, envelope.toByteArray(StandardCharsets.UTF_8), UsbSyncFrame.SOCKET_TIMEOUT_MS)
                readExpected(UsbSyncFrame.TYPE_ACK, UsbSyncFrame.SOCKET_TIMEOUT_MS)
            } ?: throw IOException("Local vault is missing.")
        }

        // DONE handshake.
        val doneFrame = readFrame(UsbSyncFrame.SOCKET_TIMEOUT_MS)
        if (doneFrame.type == UsbSyncFrame.TYPE_ERROR) {
            throw IOException(parseErrorPayload(doneFrame.payload))
        }
        if (doneFrame.type != UsbSyncFrame.TYPE_DONE) {
            throw IOException("Unexpected USB sync message.")
        }
        sendFrame(UsbSyncFrame.TYPE_DONE, ByteArray(0), UsbSyncFrame.SOCKET_TIMEOUT_MS)

        UsbSyncResult(
            remoteHasVault = desktopHasVault,
            remoteEnvelopeJson = remoteEnvelope,
        )
    }

    fun sendErrorBestEffort(message: String) {
        try {
            val payload = VaultJson.encodeToString(
                UsbError.serializer(),
                UsbError(message.take(200)),
            ).toByteArray(StandardCharsets.UTF_8)
            val truncated =
                if (payload.size > UsbSyncFrame.MAX_ERROR_BYTES) {
                    payload.copyOf(UsbSyncFrame.MAX_ERROR_BYTES)
                } else {
                    payload
                }
            sendFrame(UsbSyncFrame.TYPE_ERROR, truncated, 2_000)
        } catch (_: Exception) {
            // The other side may already have closed the cable.
        }
    }
}

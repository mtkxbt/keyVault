package com.keyvault.app.usb

/**
 * Frame constants for keyVault USB sync protocol.
 *
 * Frame layout (all multi-byte integers big-endian unless noted):
 *
 *   Offset  Size  Field
 *   0       4     Magic "KVUS"
 *   4       1     Protocol version (= 1)
 *   5       1     Frame type (HELLO=1, ENVELOPE=2, ACK=3, DONE=4, ERROR=5)
 *   6       2     Reserved (0x00 0x00)
 *   8       4     Payload length
 *   12      N     Payload
 */
object UsbSyncFrame {
    val MAGIC: ByteArray = byteArrayOf(0x4B, 0x56, 0x55, 0x53) // "KVUS"
    const val PROTOCOL_VERSION: Byte = 1
    const val HEADER_LEN: Int = 12

    const val TYPE_HELLO: Byte = 1
    const val TYPE_ENVELOPE: Byte = 2
    const val TYPE_ACK: Byte = 3
    const val TYPE_DONE: Byte = 4
    const val TYPE_ERROR: Byte = 5

    const val MAX_HELLO_BYTES: Int = 256
    const val MAX_ENVELOPE_BYTES: Int = 5 * 1024 * 1024
    const val MAX_ERROR_BYTES: Int = 512
    const val BULK_CHUNK: Int = 16_384
    const val SOCKET_TIMEOUT_MS: Int = 25_000
    const val HELLO_WAIT_MS: Int = 60_000

    fun typeName(type: Byte): String = when (type) {
        TYPE_HELLO -> "HELLO"
        TYPE_ENVELOPE -> "ENVELOPE"
        TYPE_ACK -> "ACK"
        TYPE_DONE -> "DONE"
        TYPE_ERROR -> "ERROR"
        else -> "UNKNOWN($type)"
    }
}

/**
 * Incoming USB sync frame read from the accessory stream.
 */
data class UsbSyncIncomingFrame(
    val type: Byte,
    val payload: ByteArray,
)

/**
 * Encodes a USB sync frame into a byte array ready to write.
 */
fun encodeFrame(type: Byte, payload: ByteArray): ByteArray {
    val maxPayload = when (type) {
        UsbSyncFrame.TYPE_HELLO -> UsbSyncFrame.MAX_HELLO_BYTES
        UsbSyncFrame.TYPE_ENVELOPE -> UsbSyncFrame.MAX_ENVELOPE_BYTES
        UsbSyncFrame.TYPE_ACK, UsbSyncFrame.TYPE_DONE -> 0
        UsbSyncFrame.TYPE_ERROR -> UsbSyncFrame.MAX_ERROR_BYTES
        else -> throw IllegalArgumentException("Unsupported frame type: ${type}")
    }
    if (payload.size > maxPayload) {
        throw IllegalArgumentException("USB sync payload exceeds the allowed size.")
    }
    val frame = ByteArray(UsbSyncFrame.HEADER_LEN + payload.size)
    frame[0] = UsbSyncFrame.MAGIC[0]
    frame[1] = UsbSyncFrame.MAGIC[1]
    frame[2] = UsbSyncFrame.MAGIC[2]
    frame[3] = UsbSyncFrame.MAGIC[3]
    frame[4] = UsbSyncFrame.PROTOCOL_VERSION
    frame[5] = type
    frame[6] = 0
    frame[7] = 0
    frame[8] = (payload.size shr 24).toByte()
    frame[9] = (payload.size shr 16).toByte()
    frame[10] = (payload.size shr 8).toByte()
    frame[11] = payload.size.toByte()
    System.arraycopy(payload, 0, frame, 12, payload.size)
    return frame
}

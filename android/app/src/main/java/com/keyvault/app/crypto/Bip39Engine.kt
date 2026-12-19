package com.keyvault.app.crypto

import android.content.Context
import org.bouncycastle.crypto.digests.KeccakDigest
import org.bouncycastle.crypto.digests.RIPEMD160Digest
import org.bouncycastle.crypto.digests.SHA512Digest
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.crypto.generators.PKCS5S2ParametersGenerator
import org.bouncycastle.crypto.macs.HMac
import org.bouncycastle.crypto.params.KeyParameter
import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer

data class DerivedWalletAddresses(
    val btcAddress: String,
    val btcPath: String,
    val ethAddress: String,
    val ethPath: String,
)

class Bip39Engine(context: Context) {
    private val wordlist: List<String> by lazy {
        context.assets.open("bip39_english.txt").bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    }

    private val wordToIndex: Map<String, Int> by lazy {
        wordlist.withIndex().associate { (index, word) -> word to index }
    }

    private val secureRandom = SecureRandom()
    private val secp256k1 = CustomNamedCurves.getByName("secp256k1")

    fun normalizeMnemonic(phrase: String): String {
        return phrase.trim().lowercase().replace(Regex("\\s+"), " ")
    }

    fun splitMnemonicWords(phrase: String): List<String> {
        val normalized = normalizeMnemonic(phrase)
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(" ")
    }

    fun isValidBip39Word(word: String): Boolean {
        return wordToIndex.containsKey(word.trim().lowercase())
    }

    fun searchBip39Words(prefix: String, limit: Int = 6): List<String> {
        val clean = prefix.trim().lowercase()
        if (clean.isEmpty()) return emptyList()
        val matches = ArrayList<String>(limit)
        for (word in wordlist) {
            if (word.startsWith(clean)) {
                matches.add(word)
                if (matches.size >= limit) break
            }
        }
        return matches
    }

    fun generateBip39Mnemonic(wordCount: Int): String {
        val entropyBytesLen = if (wordCount == 24) 32 else 16
        val entropy = ByteArray(entropyBytesLen).apply { secureRandom.nextBytes(this) }
        val hash = MessageDigest.getInstance("SHA-256").digest(entropy)

        val entropyBits = entropyBytesLen * 8
        val checksumBits = entropyBits / 32
        val totalBits = entropyBits + checksumBits

        val bits = BooleanArray(totalBits)
        for (i in 0 until entropyBits) {
            val b = entropy[i / 8].toInt() and 0xFF
            bits[i] = ((b ushr (7 - (i % 8))) and 1) == 1
        }
        for (i in 0 until checksumBits) {
            val b = hash[i / 8].toInt() and 0xFF
            bits[entropyBits + i] = ((b ushr (7 - (i % 8))) and 1) == 1
        }

        val words = ArrayList<String>(totalBits / 11)
        for (chunk in 0 until totalBits / 11) {
            var idx = 0
            for (bit in 0 until 11) {
                idx = (idx shl 1) or (if (bits[chunk * 11 + bit]) 1 else 0)
            }
            words.add(wordlist[idx])
        }
        return words.joinToString(" ")
    }

    fun validateBip39Mnemonic(phrase: String): Boolean {
        val words = splitMnemonicWords(phrase)
        if (words.size !in setOf(12, 15, 18, 21, 24)) return false
        val indices = IntArray(words.size)
        for (i in words.indices) {
            val idx = wordToIndex[words[i]] ?: return false
            indices[i] = idx
        }

        val totalBits = words.size * 11
        val entropyBits = (totalBits * 32) / 33
        val checksumBits = totalBits - entropyBits
        val entropyBytesLen = entropyBits / 8

        val bits = BooleanArray(totalBits)
        for (i in indices.indices) {
            val v = indices[i]
            for (bit in 0 until 11) {
                bits[i * 11 + bit] = ((v ushr (10 - bit)) and 1) == 1
            }
        }

        val entropy = ByteArray(entropyBytesLen)
        for (i in 0 until entropyBits) {
            if (bits[i]) {
                entropy[i / 8] = (entropy[i / 8].toInt() or (1 shl (7 - (i % 8)))).toByte()
            }
        }

        val hash = MessageDigest.getInstance("SHA-256").digest(entropy)
        for (i in 0 until checksumBits) {
            val expectedBit = ((hash[i / 8].toInt() and 0xFF) ushr (7 - (i % 8))) and 1 == 1
            if (bits[entropyBits + i] != expectedBit) return false
        }
        return true
    }

    fun deriveWalletAddresses(
        phrase: String,
        passphrase: String = "",
        derivationHint: String? = null,
    ): DerivedWalletAddresses? {
        val normalized = normalizeMnemonic(phrase)
        if (normalized.isEmpty() || !validateBip39Mnemonic(normalized)) return null

        return try {
            val seed = mnemonicToSeed(normalized, passphrase)
            val master = masterKeyFromSeed(seed)

            val btcPath = resolveAccountReceivePath(derivationHint, "m/84'/", DEFAULT_BTC_PATH)
            val btcNode = derivePath(master, btcPath) ?: return null
            val btcPubCompressed = secp256k1.g.multiply(BigInteger(1, btcNode.first)).getEncoded(true)
            val btcHash160 = ripemd160(sha256(btcPubCompressed))
            val hrp = if (btcPath.startsWith("m/84'/1'/")) "tb" else "bc"
            val btcAddress = encodeSegwitAddress(hrp, 0, btcHash160)

            val ethPath = resolveAccountReceivePath(derivationHint, "m/44'/60'/", DEFAULT_ETH_PATH)
            val ethNode = derivePath(master, ethPath) ?: return null
            val ethPubUncompressed = secp256k1.g.multiply(BigInteger(1, ethNode.first)).getEncoded(false)
            val pubNoPrefix = ethPubUncompressed.copyOfRange(1, ethPubUncompressed.size)
            val ethRaw = keccak256(pubNoPrefix).copyOfRange(12, 32)
            val ethAddress = toEip55ChecksumAddress(ethRaw)

            DerivedWalletAddresses(
                btcAddress = btcAddress,
                btcPath = btcPath,
                ethAddress = ethAddress,
                ethPath = ethPath,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveAccountReceivePath(
        hint: String?,
        purposePrefix: String,
        fallbackPath: String,
    ): String {
        val clean = hint?.trim().orEmpty()
        if (!clean.startsWith(purposePrefix)) return fallbackPath
        val parts = clean.split("/").filter { it.isNotEmpty() }
        val validPart: (Int, String) -> Boolean = { idx, p ->
            if (idx == 0) p == "m" else Regex("^\\d+'?$").matches(p)
        }
        if (parts.size == 4 && parts.withIndex().all { (i, p) -> validPart(i, p) }) {
            return "$clean/0/0"
        }
        if (parts.size == 6 && parts.withIndex().all { (i, p) -> validPart(i, p) }) {
            return clean
        }
        return fallbackPath
    }

    private fun mnemonicToSeed(normalizedPhrase: String, passphrase: String): ByteArray {
        val nfkdPhrase = Normalizer.normalize(normalizedPhrase, Normalizer.Form.NFKD)
        val nfkdSalt = Normalizer.normalize("mnemonic$passphrase", Normalizer.Form.NFKD)
        val gen = PKCS5S2ParametersGenerator(SHA512Digest())
        gen.init(
            nfkdPhrase.toByteArray(Charsets.UTF_8),
            nfkdSalt.toByteArray(Charsets.UTF_8),
            2048,
        )
        return (gen.generateDerivedParameters(512) as KeyParameter).key
    }

    private fun hmacSha512(key: ByteArray, data: ByteArray): ByteArray {
        val hmac = HMac(SHA512Digest())
        hmac.init(KeyParameter(key))
        hmac.update(data, 0, data.size)
        val out = ByteArray(64)
        hmac.doFinal(out, 0)
        return out
    }

    private fun masterKeyFromSeed(seed: ByteArray): Pair<ByteArray, ByteArray> {
        val i = hmacSha512("Bitcoin seed".toByteArray(Charsets.UTF_8), seed)
        return i.copyOfRange(0, 32) to i.copyOfRange(32, 64)
    }

    private fun derivePath(
        master: Pair<ByteArray, ByteArray>,
        path: String,
    ): Pair<ByteArray, ByteArray>? {
        val segments = path.split("/").filter { it.isNotEmpty() }
        if (segments.isEmpty() || segments[0] != "m") return null
        var current = master
        for (i in 1 until segments.size) {
            val seg = segments[i]
            val hardened = seg.endsWith("'")
            val rawIndex = seg.removeSuffix("'").toLongOrNull() ?: return null
            val index = if (hardened) rawIndex + 0x80000000L else rawIndex
            current = deriveChild(current.first, current.second, index, hardened) ?: return null
        }
        return current
    }

    private fun deriveChild(
        parentKey: ByteArray,
        parentChain: ByteArray,
        index: Long,
        hardened: Boolean,
    ): Pair<ByteArray, ByteArray>? {
        val kPar = BigInteger(1, parentKey)
        val data = ByteArray(37)
        if (hardened) {
            data[0] = 0
            System.arraycopy(parentKey, 0, data, 1, 32)
        } else {
            val pub = secp256k1.g.multiply(kPar).getEncoded(true)
            System.arraycopy(pub, 0, data, 0, 33)
        }
        data[33] = ((index ushr 24) and 0xFF).toByte()
        data[34] = ((index ushr 16) and 0xFF).toByte()
        data[35] = ((index ushr 8) and 0xFF).toByte()
        data[36] = (index and 0xFF).toByte()

        val i = hmacSha512(parentChain, data)
        val iL = BigInteger(1, i.copyOfRange(0, 32))
        val n = secp256k1.n
        if (iL >= n) return null
        val kChild = iL.add(kPar).mod(n)
        if (kChild == BigInteger.ZERO) return null
        return bigIntTo32Bytes(kChild) to i.copyOfRange(32, 64)
    }

    private fun bigIntTo32Bytes(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32).also { dst ->
                System.arraycopy(raw, 0, dst, 32 - raw.size, raw.size)
            }
        }
    }

    private fun sha256(data: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(data)
    }

    private fun ripemd160(data: ByteArray): ByteArray {
        val digest = RIPEMD160Digest()
        digest.update(data, 0, data.size)
        return ByteArray(digest.digestSize).also { digest.doFinal(it, 0) }
    }

    private fun keccak256(data: ByteArray): ByteArray {
        val digest = KeccakDigest(256)
        digest.update(data, 0, data.size)
        return ByteArray(32).also { digest.doFinal(it, 0) }
    }

    private fun toEip55ChecksumAddress(raw20: ByteArray): String {
        val lower = raw20.joinToString("") { "%02x".format(it) }
        val hashHex = keccak256(lower.toByteArray(Charsets.US_ASCII))
            .joinToString("") { "%02x".format(it) }
        val sb = StringBuilder("0x")
        for (i in 0 until 40) {
            val ch = lower[i]
            val nibble = hashHex[i].digitToInt(16)
            sb.append(if (nibble >= 8) ch.uppercaseChar() else ch)
        }
        return sb.toString()
    }

    private fun encodeSegwitAddress(hrp: String, version: Int, program: ByteArray): String {
        val words5 = convertBits(program, 8, 5, true)
        val data = IntArray(1 + words5.size)
        data[0] = version
        for (i in words5.indices) data[i + 1] = words5[i]
        return bech32Encode(hrp, data)
    }

    private fun convertBits(data: ByteArray, fromBits: Int, toBits: Int, pad: Boolean): IntArray {
        var acc = 0
        var bits = 0
        val out = ArrayList<Int>()
        val maxv = (1 shl toBits) - 1
        for (b in data) {
            val value = b.toInt() and 0xFF
            acc = (acc shl fromBits) or value
            bits += fromBits
            while (bits >= toBits) {
                bits -= toBits
                out.add((acc ushr bits) and maxv)
            }
        }
        if (pad && bits > 0) {
            out.add((acc shl (toBits - bits)) and maxv)
        }
        return out.toIntArray()
    }

    private fun bech32Polymod(values: IntArray): Int {
        val gen = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        var chk = 1
        for (v in values) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0 until 5) {
                if (((top ushr i) and 1) != 0) chk = chk xor gen[i]
            }
        }
        return chk
    }

    private fun bech32HrpExpand(hrp: String): IntArray {
        val out = IntArray(hrp.length * 2 + 1)
        for (i in hrp.indices) out[i] = hrp[i].code ushr 5
        out[hrp.length] = 0
        for (i in hrp.indices) out[hrp.length + 1 + i] = hrp[i].code and 31
        return out
    }

    private fun bech32Encode(hrp: String, data: IntArray): String {
        val hrpExpanded = bech32HrpExpand(hrp)
        val combined = IntArray(hrpExpanded.size + data.size + 6)
        System.arraycopy(hrpExpanded, 0, combined, 0, hrpExpanded.size)
        System.arraycopy(data, 0, combined, hrpExpanded.size, data.size)
        val polymod = bech32Polymod(combined) xor 1
        val sb = StringBuilder(hrp).append('1')
        for (d in data) sb.append(BECH32_CHARSET[d])
        for (i in 0 until 6) {
            sb.append(BECH32_CHARSET[(polymod ushr (5 * (5 - i))) and 31])
        }
        return sb.toString()
    }

    companion object {
        private const val DEFAULT_BTC_PATH = "m/84'/0'/0'/0/0"
        private const val DEFAULT_ETH_PATH = "m/44'/60'/0'/0/0"
        private const val BECH32_CHARSET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"

        fun shortenAddress(address: String): String {
            if (address.length <= 13) return address
            return "${address.take(6)}...${address.takeLast(4)}"
        }
    }
}

package id.localdroid.pro

import java.io.Closeable
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Directional AES-256-GCM record protection for an already-authenticated session.
 * Keys and nonce prefixes MUST come from a reviewed PAKE + KDF key schedule.
 * There is deliberately no PIN-based constructor, socket, or cleartext fallback.
 */
internal class AeadRecordChannel(
    sessionId: ByteArray,
    sendKey: ByteArray,
    receiveKey: ByteArray,
    sendNoncePrefix: ByteArray,
    receiveNoncePrefix: ByteArray,
) : Closeable {
    private val sessionId = sessionId.copyOf()
    private val sendKey = sendKey.copyOf()
    private val receiveKey = receiveKey.copyOf()
    private val sendNoncePrefix = sendNoncePrefix.copyOf()
    private val receiveNoncePrefix = receiveNoncePrefix.copyOf()
    private var sendSequence = 0L
    private var receiveSequence = 0L
    private var closed = false

    init {
        require(this.sessionId.size == SESSION_ID_BYTES)
        require(this.sendKey.size == KEY_BYTES && this.receiveKey.size == KEY_BYTES)
        require(this.sendNoncePrefix.size == NONCE_PREFIX_BYTES)
        require(this.receiveNoncePrefix.size == NONCE_PREFIX_BYTES)
        require(!this.sendNoncePrefix.contentEquals(this.receiveNoncePrefix)) {
            "Directional nonce prefixes must be different"
        }
    }

    @Synchronized
    @Throws(GeneralSecurityException::class)
    fun seal(plaintext: ByteArray): ByteArray {
        checkOpen()
        require(plaintext.size <= MAX_PLAINTEXT_BYTES) { "Record too large" }
        check(sendSequence != Long.MAX_VALUE) { "Send sequence exhausted; start a new session" }
        val sequence = sendSequence
        val header = ByteBuffer.allocate(HEADER_BYTES).put(RECORD_VERSION).putLong(sequence).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(sendKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, nonce(sendNoncePrefix, sequence)))
        cipher.updateAAD(aad(header))
        val encrypted = cipher.doFinal(plaintext)
        sendSequence++
        return header + encrypted
    }

    @Synchronized
    @Throws(GeneralSecurityException::class)
    fun open(record: ByteArray): ByteArray {
        checkOpen()
        require(record.size >= HEADER_BYTES + GCM_TAG_BYTES) { "Truncated record" }
        require(record.size <= HEADER_BYTES + MAX_PLAINTEXT_BYTES + GCM_TAG_BYTES) { "Record too large" }
        val header = record.copyOfRange(0, HEADER_BYTES)
        val parsed = ByteBuffer.wrap(header)
        require(parsed.get() == RECORD_VERSION) { "Unsupported record version" }
        val sequence = parsed.long
        require(sequence == receiveSequence) { "Replay or out-of-order record" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(receiveKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, nonce(receiveNoncePrefix, sequence)))
        cipher.updateAAD(aad(header))
        val plaintext = cipher.doFinal(record, HEADER_BYTES, record.size - HEADER_BYTES)
        receiveSequence++
        return plaintext
    }

    private fun nonce(prefix: ByteArray, sequence: Long): ByteArray =
        ByteBuffer.allocate(NONCE_BYTES).put(prefix).putLong(sequence).array()

    private fun aad(header: ByteArray): ByteArray = sessionId + header

    private fun checkOpen() = check(!closed) { "Secure record channel is closed" }

    @Synchronized
    override fun close() {
        if (closed) return
        sendKey.fill(0)
        receiveKey.fill(0)
        sendNoncePrefix.fill(0)
        receiveNoncePrefix.fill(0)
        sessionId.fill(0)
        closed = true
    }

    companion object {
        private const val RECORD_VERSION: Byte = 1
        private const val SESSION_ID_BYTES = 16
        private const val KEY_BYTES = 32
        private const val NONCE_PREFIX_BYTES = 4
        private const val NONCE_BYTES = 12
        private const val HEADER_BYTES = 9
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val MAX_PLAINTEXT_BYTES = 1_048_576
    }
}

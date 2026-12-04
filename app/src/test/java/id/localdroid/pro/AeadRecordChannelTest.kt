package id.localdroid.pro

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException

class AeadRecordChannelTest {
    private val session = ByteArray(16) { it.toByte() }
    private val keyA = ByteArray(32) { (it + 1).toByte() }
    private val keyB = ByteArray(32) { (it + 65).toByte() }
    private val prefixA = byteArrayOf(1, 2, 3, 4)
    private val prefixB = byteArrayOf(5, 6, 7, 8)

    @Test fun peerDirectionsInteroperateAndPreservePayload() {
        val alice = AeadRecordChannel(session, keyA, keyB, prefixA, prefixB)
        val bob = AeadRecordChannel(session, keyB, keyA, prefixB, prefixA)
        val payload = "frame payload".toByteArray()
        assertArrayEquals(payload, bob.open(alice.seal(payload)))
        alice.close()
        bob.close()
    }

    @Test fun replayIsRejected() {
        val alice = AeadRecordChannel(session, keyA, keyB, prefixA, prefixB)
        val bob = AeadRecordChannel(session, keyB, keyA, prefixB, prefixA)
        val record = alice.seal(byteArrayOf(9))
        assertArrayEquals(byteArrayOf(9), bob.open(record))
        assertThrows(IllegalArgumentException::class.java) { bob.open(record) }
        alice.close()
        bob.close()
    }

    @Test fun tamperingDoesNotAuthenticate() {
        val alice = AeadRecordChannel(session, keyA, keyB, prefixA, prefixB)
        val bob = AeadRecordChannel(session, keyB, keyA, prefixB, prefixA)
        val record = alice.seal("secret".toByteArray())
        record[record.lastIndex] = (record.last() + 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { bob.open(record) }
        alice.close()
        bob.close()
    }

    @Test fun outOfOrderRecordsAreRejected() {
        val alice = AeadRecordChannel(session, keyA, keyB, prefixA, prefixB)
        val bob = AeadRecordChannel(session, keyB, keyA, prefixB, prefixA)
        alice.seal(byteArrayOf(1))
        val second = alice.seal(byteArrayOf(2))
        assertThrows(IllegalArgumentException::class.java) { bob.open(second) }
        alice.close()
        bob.close()
    }
}

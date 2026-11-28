package takagi.ru.monica.repository

import java.io.InputStream
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class MdbxAttachmentInputTest {
    @Test fun exactSizeAndEmptyStreamVerifyTheContent() {
        for (bytes in listOf(byteArrayOf(), ByteArray(131073) { (it % 251).toByte() })) {
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            assertArrayEquals(bytes, bytes.inputStream().readMdbxAttachment(bytes.size.toLong(), 200000, hash) {})
        }
    }
    @Test fun truncatedExtraAndChangedContentAreRejected() {
        assertTrue(runCatching { byteArrayOf(1).inputStream().readMdbxAttachment(2, 10, null) {} }.isFailure)
        assertTrue(runCatching { byteArrayOf(1, 2).inputStream().readMdbxAttachment(1, 10, null) {} }.isFailure)
        assertTrue(runCatching { byteArrayOf(1).inputStream().readMdbxAttachment(1, 10, "0".repeat(64)) {} }.isFailure)
    }
    @Test fun overLimitDoesNotReadAndRevocationWipesTheAllocatedContent() {
        var reads = 0
        var target: ByteArray? = null
        val stream = object : InputStream() {
            override fun read(): Int { reads++; return -1 }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                reads++; target = b; b.fill(7, off, off + len); return len
            }
        }
        assertTrue(runCatching { stream.readMdbxAttachment(11, 10, null) {} }.isFailure)
        assertEquals(0, reads)
        var checks = 0
        assertTrue(runCatching { stream.readMdbxAttachment(131073, 200000, null) {
            check(++checks < 3) { "revoked" }
        } }.isFailure)
        assertNotNull(target)
        assertTrue(target!!.all { it == 0.toByte() })
    }
}

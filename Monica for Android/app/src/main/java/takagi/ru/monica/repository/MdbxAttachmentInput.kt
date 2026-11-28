package takagi.ru.monica.repository

import java.io.InputStream
import java.security.MessageDigest

/** Allocate once using authenticated cache metadata; still consume EOF to verify the stream. */
internal fun InputStream.readMdbxAttachment(
    size: Long,
    maxBytes: Long,
    expectedHash: String?,
    requireCurrent: () -> Unit
): ByteArray {
    require(size in 0..minOf(maxBytes, Int.MAX_VALUE.toLong())) { "MDBX attachment size is unsupported" }
    requireCurrent()
    val bytes = ByteArray(size.toInt())
    try {
        var offset = 0
        while (offset < bytes.size) {
            requireCurrent()
            val count = read(bytes, offset, minOf(64 * 1024, bytes.size - offset))
            require(count >= 0) { "MDBX attachment is truncated" }
            if (count == 0) {
                val single = read()
                require(single >= 0) { "MDBX attachment is truncated" }
                bytes[offset++] = single.toByte()
            } else offset += count
        }
        requireCurrent()
        require(read() == -1) { "MDBX attachment size changed" }
        if (!expectedHash.isNullOrBlank()) {
            val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            require(actual.equals(expectedHash, ignoreCase = true)) { "MDBX attachment content changed" }
        }
        requireCurrent()
        return bytes
    } catch (failure: Throwable) {
        bytes.fill(0)
        throw failure
    }
}

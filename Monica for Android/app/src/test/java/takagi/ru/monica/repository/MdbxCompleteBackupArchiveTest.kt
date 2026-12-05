package takagi.ru.monica.repository

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class MdbxCompleteBackupArchiveTest {
    @Test fun traversalAndUnexpectedEntriesAreRejectedWithoutWritingOutsideExtraction() {
        for (name in listOf("../outside", "/vault.mdbx", "vault.mdbx.blobs/../../outside", "vault.mdbx-wal")) {
            val dir = Files.createTempDirectory("mdbx-archive-test").toFile()
            try {
                val buffer = ByteArrayOutputStream()
                ZipOutputStream(buffer).use { it.putNextEntry(ZipEntry(name)); it.write(byteArrayOf(1)); it.closeEntry() }
                assertTrue(runCatching { MdbxCompleteBackupArchive.read(ByteArrayInputStream(buffer.toByteArray()), dir) {} }.isFailure)
                assertTrue(dir.listFiles()!!.isEmpty())
            } finally { dir.deleteRecursively() }
        }
    }
    @Test fun cancellationBeforeExtractionWritesNothing() {
        val dir = Files.createTempDirectory("mdbx-archive-cancel").toFile()
        try {
            assertTrue(runCatching { MdbxCompleteBackupArchive.read(ByteArrayInputStream(byteArrayOf()), dir) { error("revoked") } }.isFailure)
            assertTrue(dir.listFiles()!!.isEmpty())
        } finally { dir.deleteRecursively() }
    }
}

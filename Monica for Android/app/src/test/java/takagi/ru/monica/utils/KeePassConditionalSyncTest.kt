package takagi.ru.monica.utils

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.keepass.GoogleDriveKeePassRevision
import takagi.ru.monica.keepass.KeePassSourceChangedException

class KeePassConditionalSyncTest {
    private val strings = StringResolver { id, _ -> "resource:$id" }
    private val local = "edited".toByteArray()
    private val base = "original".toByteArray()
    private fun hash(bytes: ByteArray) = GoogleDriveKeePassSupport.sha256Hex(bytes)

    private class Source(val data: ByteArray, val changeOnRead: Boolean = false) : KeePassFileSource {
        val conditions = mutableListOf<String?>()
        var version = "v2"
        var digest: String? = null
        var reads = 0
        override suspend fun stat() = FileSourceStat(versionToken = version, remoteId = "file",
            sizeBytes = data.size.toLong(), sha256Checksum = digest)
        override suspend fun read(): ByteArray {
            reads++
            if (changeOnRead) version = "v3"
            return data
        }
        override suspend fun write(bytes: ByteArray, expectedVersion: String?): FileSourceWriteResult {
            conditions += expectedVersion
            if (expectedVersion != version) throw KeePassSourceChangedException("changed")
            return FileSourceWriteResult(versionToken = "uploaded")
        }
        override suspend fun listChildren() = error("Unexpected listing")
        override suspend fun createFile(name: String) = error("Unexpected create")
        override suspend fun testConnection() = error("Unexpected probe")
    }

    private suspend fun upload(source: Source) = source.writeWorkingCopy(local, hash(local), hash(base), "v1", "file", strings)

    @Test fun driveAttachmentOnlyReusesBytesOfTheConfirmedCreation() = runTest {
        val source = Source(base)
        val before = source.stat()
        suspend fun attach(expected: ByteArray?) =
            GoogleDriveKeePassRevision.readForAttachment(source, before, "file", expected, strings)
        source.digest = hash(base)
        assertSame(base, attach(base))
        source.digest = hash(local)
        assertTrue(runCatching { attach(base) }.exceptionOrNull() is KeePassSourceChangedException)
        source.digest = hash(base)
        source.version = "v3"
        assertTrue(runCatching { attach(base) }.exceptionOrNull() is KeePassSourceChangedException)
        assertEquals(0, source.reads)
        source.version = "v2"
        assertArrayEquals(base, attach(null))
        source.digest = null
        assertArrayEquals(base, attach(base))
        assertEquals(2, source.reads)
    }

    @Test fun parallelConfirmationStillRequiresMatchingRevisionAndCiphertext() = runTest {
        val source = Source(base)
        val before = source.stat()
        val confirmed = before.copy(sha256Checksum = hash(base))
        suspend fun attach(stat: FileSourceStat) =
            GoogleDriveKeePassRevision.readForAttachment(source, before, "file", base, strings, stat)
        assertSame(base, attach(confirmed))
        for (changed in listOf(confirmed.copy(versionToken = "v3"), confirmed.copy(remoteId = "different"),
            confirmed.copy(sha256Checksum = hash(local)), confirmed.copy(sizeBytes = 1), confirmed.copy(isDirectory = true))) {
            assertTrue(runCatching { attach(changed) }.exceptionOrNull() is KeePassSourceChangedException)
        }
        assertEquals(0, source.reads)
        assertArrayEquals(base, attach(before))
        assertEquals(1, source.reads)
    }

    @Test fun creationReadBackRejectsAStableReplacementBeforeRegistration() = runTest {
        val source = Source(base)
        val stat = source.stat()
        assertArrayEquals(base, source.readStable(stat, "file", strings, base.copyOf()))
        val replaced = base.copyOf().apply { this[0] = 0 }
        assertTrue(runCatching { source.readStable(stat, null, strings, replaced) }
            .exceptionOrNull() is KeePassSourceChangedException)
        assertTrue(runCatching { source.readStable(stat, "created-id", strings, base) }
            .exceptionOrNull() is KeePassSourceChangedException)
        assertTrue(source.conditions.isEmpty())
    }

    @Test fun metadataOnlyChangeUsesTheNewCondition() = runTest {
        val source = Source(base)
        assertEquals("uploaded", upload(source).receipt.versionToken)
        assertEquals(listOf("v1", "v2"), source.conditions)
    }

    @Test fun lostSuccessResponseDoesNotCauseASecondWrite() = runTest {
        val source = Source(local)
        val recovered = upload(source)
        assertEquals("v2", recovered.receipt.versionToken)
        assertArrayEquals(local, recovered.readBack)
        assertEquals(listOf("v1"), source.conditions)
    }

    @Test fun peerChangesAndUnstableReadsNeverGetOverwritten() = runTest {
        for (source in listOf(Source("peer".toByteArray()), Source(base, changeOnRead = true))) {
            assertTrue(runCatching { upload(source) }.exceptionOrNull() is KeePassSourceChangedException)
            assertEquals(listOf("v1"), source.conditions)
        }
    }

    @Test fun missingBaselineOrDifferentIdentityCannotGrantWriteAccess() = runTest {
        val source = Source(base)
        assertTrue(runCatching { source.writeWorkingCopy(local, hash(local), null, null, "file", strings) }.isFailure)
        assertTrue(runCatching { source.readStable(source.stat(), "other", strings) }.isFailure)
        assertTrue(source.conditions.isEmpty())
    }
}

package takagi.ru.monica.utils

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.keepass.KeePassSourceChangedException

class KeePassConditionalSyncTest {
    private val strings = StringResolver { id, _ -> "resource:$id" }
    private val local = "edited".toByteArray()
    private val base = "original".toByteArray()
    private fun hash(bytes: ByteArray) = GoogleDriveKeePassSupport.sha256Hex(bytes)

    private class Source(val data: ByteArray, val changeOnRead: Boolean = false) : KeePassFileSource {
        val conditions = mutableListOf<String?>()
        var version = "v2"
        override suspend fun stat() = FileSourceStat(versionToken = version, remoteId = "file", sizeBytes = data.size.toLong())
        override suspend fun read(): ByteArray {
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

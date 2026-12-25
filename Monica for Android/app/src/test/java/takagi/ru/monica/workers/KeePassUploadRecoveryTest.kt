package takagi.ru.monica.workers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.KeepassRemoteSyncState
import takagi.ru.monica.data.LocalKeePassDatabase

class KeePassUploadRecoveryTest {
    @Test fun resumesDirtyFailuresAndLegacyPendingButNeverConflictsOrCleanFailures() {
        val dirty = KeepassRemoteSyncState(1, hasLocalChanges = true, syncPhase = KeePassSyncPhase.FAILED)
        val worker = KeePassRemoteUploadWorker
        assertTrue(worker.hasPendingUpload(KeePassSyncStatus.FAILED, dirty))
        assertTrue(worker.hasPendingUpload(KeePassSyncStatus.PENDING_UPLOAD, null))
        assertFalse(worker.hasPendingUpload(KeePassSyncStatus.FAILED, dirty.copy(hasLocalChanges = false)))
        assertFalse(worker.hasPendingUpload(KeePassSyncStatus.CONFLICT, dirty))
        assertFalse(worker.hasPendingUpload(KeePassSyncStatus.PENDING_UPLOAD, dirty.copy(syncPhase = KeePassSyncPhase.CONFLICT)))
    }

    @Test fun drainSelectsAnotherPendingDatabaseAfterSkippingTheCurrentOne() {
        val first = LocalKeePassDatabase(id = 1, name = "First", filePath = "first.kdbx", lastAccessedAt = 2)
        val second = LocalKeePassDatabase(id = 2, name = "Second", filePath = "second.kdbx", lastAccessedAt = 1)
        assertEquals(2L, KeePassRemoteUploadWorker.nextPendingDatabaseId(listOf(first, second), 1, setOf(1)))
        assertEquals(1L, KeePassRemoteUploadWorker.nextPendingDatabaseId(listOf(first, second), 1, emptySet()))
    }
}

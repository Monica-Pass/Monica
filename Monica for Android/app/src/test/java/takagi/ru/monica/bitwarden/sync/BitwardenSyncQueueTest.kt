package takagi.ru.monica.bitwarden.sync

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.service.*
import takagi.ru.monica.data.bitwarden.BitwardenConflictSummary
import takagi.ru.monica.data.bitwarden.BitwardenSyncQueueRecord

class BitwardenSyncQueueTest {
    @Test fun persistedConflictsReplaceDirtyRowsAndSurviveWithoutAnAttemptReport() {
        val conflicts = listOf(BitwardenConflictSummary(1, 7, "a", "First"), BitwardenConflictSummary(2, 7, "b", "Second"))
        val rows = queueRowsWithConflicts(listOf(
            BitwardenSyncQueueRecord("password:1", "a", "First", "CIPHER", "UPDATE", "PENDING"),
            BitwardenSyncQueueRecord("operation:2", "a", "First", "CIPHER", "UPDATE", "FAILED")), conflicts)
        val snapshot = BitwardenSyncQueueSnapshot(7, locked = false, items = rows, conflicts = conflicts)
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.status == "CONFLICT" })
        assertEquals(BitwardenSyncQueueSummary(conflicts = 2), summarizeBitwardenQueue(listOf(snapshot), emptyMap()))
        val report = BitwardenSyncIssueReport(1, false, listOf(
            BitwardenSyncIssue("a", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.CONFLICT, savedConflict = true),
            BitwardenSyncIssue("b", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.CONFLICT, savedConflict = true),
            BitwardenSyncIssue("a", SyncIssueKind.ATTACHMENT, SyncIssuePhase.UPDATE, SyncIssueReason.ATTACHMENT)))
        assertEquals(BitwardenSyncQueueSummary(conflicts = 2, failed = 1),
            summarizeBitwardenQueue(listOf(snapshot), mapOf(7L to report)))
        assertEquals(BitwardenSyncQueueSummary(), summarizeBitwardenQueue(listOf(snapshot.copy(locked = true)), mapOf(7L to report)))
    }

    @Test fun rejectedUpdateWithoutBothSnapshotsRemainsAFailureAndDoesNotDoubleCountPending() {
        val row = BitwardenSyncQueueRecord("password:1", "a", "First", "CIPHER", "UPDATE", "PENDING")
        val report = BitwardenSyncIssueReport(1, false, listOf(
            BitwardenSyncIssue("a", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.CONFLICT)))
        val snapshot = BitwardenSyncQueueSnapshot(7, locked = false, items = listOf(row))
        assertEquals(BitwardenSyncQueueSummary(failed = 1), summarizeBitwardenQueue(listOf(snapshot), mapOf(7L to report)))
    }

    @Test fun readableDownloadsWithOpaqueFieldsRemainVisibleWithoutBeingCountedAsFailed() {
        val report = BitwardenSyncIssueReport(1, false, listOf(
            BitwardenSyncIssue("readable-1", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.PARTIAL_CUSTOM_FIELDS),
            BitwardenSyncIssue("readable-2", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.PARTIAL_CUSTOM_FIELDS)))
        val result = summarizeBitwardenQueue(listOf(BitwardenSyncQueueSnapshot(1, locked = false)), mapOf(1L to report))
        assertEquals(BitwardenSyncQueueSummary(), result)
        assertEquals(2, report.items.size)
    }

    @Test fun readableDownloadWarningsDoNotHideActualUploadOrCoreDecryptionFailures() {
        val rows = listOf(BitwardenSyncQueueRecord("op:1", "readable", "Local upload", "CIPHER", "UPDATE", "FAILED"))
        val report = BitwardenSyncIssueReport(1, false, listOf(
            BitwardenSyncIssue("readable", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.PARTIAL_CUSTOM_FIELDS),
            BitwardenSyncIssue("readable", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.UNREADABLE_CUSTOM_FIELDS),
            BitwardenSyncIssue("bad-core", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.DECRYPTION)))
        val result = summarizeBitwardenQueue(listOf(BitwardenSyncQueueSnapshot(1, locked = false, items = rows)), mapOf(1L to report))
        assertEquals(BitwardenSyncQueueSummary(failed = 2), result)
    }

    @Test fun namesRequireTheSameAccountAndBothCurrentLockEpochs() {
        val snapshot = BitwardenSyncQueueSnapshot(7, "server/account", 3, 8, locked = false,
            items = listOf(BitwardenSyncQueueRecord("password:1", "cipher", "Private title", "CIPHER", "UPDATE", "PENDING")))
        assertTrue(snapshot.isCurrent("server/account", 3, 8, true))
        assertFalse(snapshot.isCurrent("other/account", 3, 8, true))
        assertFalse(snapshot.isCurrent("server/account", 4, 8, true))
        assertFalse(snapshot.isCurrent("server/account", 3, 9, true))
        assertFalse(snapshot.isCurrent("server/account", 3, 8, false))
        assertFalse(snapshot.copy(locked = true).isCurrent("server/account", 3, 8, true))
    }

    @Test fun summariesIncludeDirtyAndConfirmationRowsAndDeduplicateFailuresWithoutCrossingAccounts() {
        val rows = listOf(
            BitwardenSyncQueueRecord("password:1", "cipher-1", "Pending", "CIPHER", "CREATE", "PENDING"),
            BitwardenSyncQueueRecord("send:2", "send-1", "Awaiting", "SEND", "CONFIRM", "PENDING"),
            BitwardenSyncQueueRecord("op:3", "cipher-2", "Failed", "CIPHER", "DELETE", "FAILED"))
        val report = BitwardenSyncIssueReport(1, false, listOf(
            BitwardenSyncIssue("cipher-2", SyncIssueKind.CIPHER, SyncIssuePhase.DELETE, SyncIssueReason.REJECTED),
            BitwardenSyncIssue("remote-only", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.UNSUPPORTED)))
        val result = summarizeBitwardenQueue(listOf(
            BitwardenSyncQueueSnapshot(1, locked = false, items = rows),
            BitwardenSyncQueueSnapshot(2, locked = true, items = rows)), mapOf(1L to report, 2L to report, 99L to report))
        assertEquals(BitwardenSyncQueueSummary(pending = 2, failed = 2), result)
        assertEquals(BitwardenSyncQueueSummary(), summarizeBitwardenQueue(emptyList(), mapOf(1L to report)))
    }
}

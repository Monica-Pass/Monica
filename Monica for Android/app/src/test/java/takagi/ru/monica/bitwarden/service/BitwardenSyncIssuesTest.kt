package takagi.ru.monica.bitwarden.service

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.domain.entrymapping.BitwardenTarget
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradation

class BitwardenSyncIssuesTest {
    @Test fun conflictReportsDeduplicateAcrossPhasesAndResolutionPreservesIndependentErrors() {
        val store = BitwardenSyncIssues()
        val session = store.begin(1)
        session.recordConflict("a", SyncIssuePhase.UPDATE, "Local")
        session.recordConflict("a", SyncIssuePhase.DOWNLOAD, "Remote")
        session.record("a", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.DECRYPTION)
        session.record("b", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.CONFLICT)
        session.recordConflict("b", SyncIssuePhase.DOWNLOAD, "Confirmed", supersedesUpdate = true)
        session.finish()
        val report = store.reports.value.getValue(1)
        assertEquals(3, report.items.size)
        assertEquals(setOf("a", "b"), report.items.filter { it.savedConflict }.map { it.itemId }.toSet())
        store.clearConflict(1, "a")
        assertEquals(listOf(SyncIssueReason.DECRYPTION, SyncIssueReason.CONFLICT),
            store.reports.value.getValue(1).items.map { it.reason })
        store.clear(1)
        store.clearConflict(1, "b")
        assertTrue(store.reports.value.isEmpty())
    }

    @Test fun forensicsRetainsAppliedCountsForMixedFailuresAndDistinguishesSavedConflicts() {
        val progress = SyncResult.Success(0, 1, 8, 2, 0)
        val completed = BitwardenSyncForensicsLogger.mapSyncOutcome(progress)
        assertEquals("CONFLICT", completed.result)
        val failed = BitwardenSyncForensicsLogger.mapSyncOutcome(SyncResult.Error("incomplete", progress))
        assertEquals("ERROR", failed.result)
        assertEquals(1, failed.ciphersAdded)
        assertEquals(8, failed.ciphersUpdated)
        assertEquals(2, failed.conflictsDetected)
        assertEquals("SUCCESS", BitwardenSyncForensicsLogger.mapSyncOutcome(progress.copy(conflictsDetected = 0)).result)
    }

    @Test fun lockRevokesInFlightReportAndUnlockCannotReviveOldTitles() {
        val store = BitwardenSyncIssues()
        val old = store.begin(1, 100)
        old.record("a", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.DECRYPTION, "Private title")
        store.clear(1)
        val current = store.begin(1, 200)
        old.record("b", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.REJECTED, "Late title")
        old.finish(SyncIssueReason.REJECTED)
        assertTrue(store.reports.value.getValue(1).items.isEmpty())
        assertTrue(store.reports.value.getValue(1).running)
        current.finish()
        assertFalse(store.reports.value.getValue(1).running)
    }

    @Test fun staleAttemptCannotBeginAfterLockOrReplaceNewSessionReport() {
        val store = BitwardenSyncIssues()
        var generation = 1
        val captured = generation
        generation++
        val current = store.begin(1)
        current.record("current", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.REJECTED)
        val stale = store.begin(1, isCurrent = { generation == captured })
        stale.record("old-title", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.REJECTED)
        stale.finish()
        assertEquals("current", store.reports.value.getValue(1).items.single().itemId)
        assertTrue(store.reports.value.getValue(1).running)
    }

    @Test fun accountsAreIsolatedAndSuccessReplacesPriorAttempt() {
        val store = BitwardenSyncIssues()
        val first = store.begin(1)
        val second = store.begin(2)
        first.record("same", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.CONFLICT, "First")
        second.record("same", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.DECRYPTION, "Second")
        first.finish()
        store.begin(1).finish()
        assertTrue(store.reports.value.getValue(1).items.isEmpty())
        assertEquals("Second", store.reports.value.getValue(2).items.single().title)
        store.clearAll()
        second.record("late", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.REJECTED)
        assertTrue(store.reports.value.isEmpty())
    }

    @Test fun oneItemCanFailInDifferentPhasesButDuplicateReportsDoNotMultiply() {
        val store = BitwardenSyncIssues()
        val session = store.begin(7)
        repeat(3) { session.record("item", SyncIssueKind.CIPHER, SyncIssuePhase.UPDATE, SyncIssueReason.CONFLICT) }
        session.record("item", SyncIssueKind.ATTACHMENT, SyncIssuePhase.DOWNLOAD, SyncIssueReason.ATTACHMENT)
        session.finish()
        session.record("late", SyncIssueKind.CIPHER, SyncIssuePhase.DOWNLOAD, SyncIssueReason.REJECTED)
        assertEquals(2, store.reports.value.getValue(7).items.size)
    }

    @Test fun untrustedErrorsBecomeCategoriesWithoutKeepingServerBodies() {
        assertEquals(SyncIssueReason.REJECTED, SyncIssueReason.from("response contains synthetic-secret-value"))
        assertEquals(SyncIssueReason.CONFLICT, SyncIssueReason.from("HTTP 409"))
        assertEquals(SyncIssueReason.AUTHENTICATION, SyncIssueReason.from("HTTP 401"))
        assertEquals(SyncIssueReason.DECRYPTION, SyncIssueReason.from("MAC verification failed"))
        assertEquals(SyncIssueReason.UNSUPPORTED, SyncIssueReason.from("Unsupported or incomplete cipher"))
        assertEquals(SyncIssueReason.NETWORK, SyncIssueReason.from("UnknownHostException"))
    }

    @Test fun mappingDegradationRetainsOnlyIdentityMetadataAndHonorsSessionRevocation() {
        val store = BitwardenSyncIssues()
        store.begin(7)
        val attachment = MappingDegradation(42L, "synthetic card", EntryFieldRole.ATTACHMENT, BitwardenTarget)
        val icon = MappingDegradation(42L, "synthetic card", EntryFieldRole.ICON, BitwardenTarget)
        store.recordDegradation(7, SyncIssuePhase.CREATE, attachment)
        store.recordDegradation(7, SyncIssuePhase.CREATE, icon)
        store.recordDegradation(7, SyncIssuePhase.CREATE, icon)

        val issues = store.reports.value.getValue(7).items
        assertEquals("same item in different roles must not overwrite", 2, issues.size)
        val attachmentIssue = issues.single { it.mappingRole == EntryFieldRole.ATTACHMENT }
        assertEquals("entry-mapping:BitwardenTarget:42", attachmentIssue.itemId)
        assertEquals("synthetic card", attachmentIssue.title)
        assertEquals(SyncIssueKind.ATTACHMENT, attachmentIssue.kind)
        assertEquals(SyncIssuePhase.CREATE, attachmentIssue.phase)
        assertEquals(SyncIssueReason.UNSUPPORTED, attachmentIssue.reason)
        assertEquals(BitwardenTarget, attachmentIssue.mappingTarget)

        store.clear(7)
        store.recordDegradation(7, SyncIssuePhase.UPDATE, attachment)
        assertTrue("late degradation must not revive a cleared report", store.reports.value.isEmpty())
    }
}

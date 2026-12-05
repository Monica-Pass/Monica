package takagi.ru.monica.repository

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*

class MdbxWriteOutcomeJournalTest : MdbxAutofillFixture() {
    @Test fun nativePreflightRejectionClearsOnlyItsJournalAndNextRequestSucceeds() = runBlocking {
        val f = fixture()
        val journal = MdbxOperationJournal(context, security, "password")
        val vault = openVault(f.file.path, vaultPassword, "journal-outcome")
        fun intent() = MdbxOperationJournal.Pending("synthetic", vault.info().vaultId, "synthetic",
            UUID.randomUUID().toString(), emptyList(), "synthetic", "synthetic")
        try {
            val pending = intent(); journal.write(f.databaseId, pending)
            val revision = vault.getVaultRevision()
            val count = vault.diagnosticsSummary().commitCount
            val rejected = runCatching { journal.commit(f.databaseId, pending, true, {}) {
                vault.commitNativeOperation(revision, "journal-preflight", (0..256).map {
                    MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(), "Synthetic")
                }, operationId = pending.operationId)
            } }.exceptionOrNull()
            assertEquals(MdbxNativeWriteFailureCode.RESOURCE_LIMIT, (rejected as? MdbxNativeWriteNotApplied)?.code)
            assertNull(journal.read(f.databaseId))
            assertNull(vault.getOperationReceipt(pending.operationId))
            assertEquals(count, vault.diagnosticsSummary().commitCount)
            val next = intent(); journal.write(f.databaseId, next)
            journal.commit(f.databaseId, next, true, {}) {
                vault.commitNativeOperation(revision, "journal-next",
                    listOf(MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(), "Synthetic")), operationId = next.operationId)
            }
            assertNotNull(vault.getOperationReceipt(next.operationId))
            journal.complete(f.databaseId, next.operationId)
        } finally { vault.close() }
    }

    @Test fun committedResponseLostRetainsJournalAndReadbackFindsOriginalReceipt() = runBlocking {
        val f = fixture(); val journal = MdbxOperationJournal(context, security, "password")
        val operationId = UUID.randomUUID().toString()
        val vault = openVault(f.file.path, vaultPassword, "journal-response")
        try {
            val pending = MdbxOperationJournal.Pending("synthetic", vault.info().vaultId, "synthetic",
                operationId, emptyList(), "synthetic", "synthetic")
            journal.write(f.databaseId, pending)
            assertTrue(runCatching { journal.commit(f.databaseId, pending, true, {}) {
                vault.commitNativeOperation(vault.getVaultRevision(), "journal-response",
                    listOf(MdbxWriteCommand.CreateProject(UUID.randomUUID().toString(), "Synthetic")), operationId = operationId)
                throw java.io.IOException("synthetic lost response")
            } }.isFailure)
            assertEquals(operationId, journal.read(f.databaseId)?.operationId)
        } finally { vault.close() }
        val reopened = openVault(f.file.path, vaultPassword, "journal-reopened")
        try { assertNotNull(reopened.getOperationReceipt(operationId)) }
        finally { reopened.close() }
        journal.complete(f.databaseId, operationId)
    }
}

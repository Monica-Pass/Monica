package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.*
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxNativeTokenJournalTest {
    private val payload = """{"schema":"monica.api-token.v1","provider":"synthetic","api_base":"","token":"synthetic-token","future":{"n":900719925474099312345,"empty":null}}"""

    @Test fun deleteRetryAfterPeerRestoreDoesNotDeleteAgain() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(); val repo = DatabaseManagerRepository(f.context).mdbx
            val saved = repo.saveNativeApiToken(target.databaseId, null, f.prefix, payload)
            val original = repo.readNativeApiToken(saved)
            repo.deleteNativeApiToken(original)
            val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val count = openVault(path, "Synthetic transfer fixture password", "token-restore").use { vault ->
                vault.executeWriteOperation(UUID.randomUUID().toString(), "peer-restore", listOf(
                    MdbxWriteCommand.RestoreEntry(saved.entryId, saved.collectionId)))
                vault.diagnosticsSummary().commitCount
            }
            DatabaseManagerRepository(f.context).mdbx.deleteNativeApiToken(original)
            openVault(path, "Synthetic transfer fixture password", "token-observer").use { vault ->
                assertEquals(count, vault.diagnosticsSummary().commitCount)
                assertFalse(vault.getObjectSummary(saved.entryId)!!.deleted)
            }
        } finally { f.close() }
    }

    @Test fun retryAfterPeerEditReturnsCommittedIdentityWithoutAnotherWrite() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(); val repo = DatabaseManagerRepository(f.context).mdbx
            val identity = UUID.randomUUID().toString()
            val saved = repo.saveNativeApiToken(target.databaseId, null, f.prefix, payload, createdEntryId = identity)
            val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val count = openVault(path, "Synthetic transfer fixture password", "token-peer").use { vault ->
                val objectInfo = vault.getObjectSummary(saved.entryId)!!
                vault.executeWriteOperation(UUID.randomUUID().toString(), "peer-after-save", listOf(
                    MdbxWriteCommand.UpdateEntry(saved.entryId, objectInfo.collectionId, "api-token", "peer title", payload)))
                vault.diagnosticsSummary().commitCount
            }
            val reopened = DatabaseManagerRepository(f.context).mdbx
            val retried = reopened.saveNativeApiToken(target.databaseId, null, f.prefix, payload, createdEntryId = identity)
            assertEquals(identity, retried.entryId); assertEquals("peer title", retried.title)
            openVault(path, "Synthetic transfer fixture password", "token-observer").use { vault ->
                assertEquals(count, vault.diagnosticsSummary().commitCount)
                assertEquals(1, readMdbxNativeBrowser(vault).objects.size)
            }
        } finally { f.close() }
    }

    @Test fun unchangedSaveDoesNotCommitAndEditingRetainsUnknownFields() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx(); val repo = DatabaseManagerRepository(f.context).mdbx
            val saved = repo.saveNativeApiToken(target.databaseId, null, f.prefix, payload)
            val original = repo.readNativeApiToken(saved)
            val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val count = openVault(path, "Synthetic transfer fixture password", "token-observer").use { it.diagnosticsSummary().commitCount }
            repo.saveNativeApiToken(target.databaseId, original, f.prefix, original.payload)
            openVault(path, "Synthetic transfer fixture password", "token-observer").use { assertEquals(count, it.diagnosticsSummary().commitCount) }
            val edited = ApiTokenPayload.update(original.payload, "token", "changed-synthetic-token")
            repo.saveNativeApiToken(target.databaseId, original, f.prefix, edited)
            val readback = repo.readNativeApiToken(target.databaseId, saved.entryId)
            assertTrue(readback.payload.contains("900719925474099312345"))
            assertEquals("changed-synthetic-token", ApiTokenPayload.text(ApiTokenPayload.decode(readback.payload), "token"))
            assertTrue(runCatching { repo.saveNativeApiToken(target.databaseId, original, "stale title", original.payload) }.isFailure)
        } finally { f.close() }
    }

    @Test fun futureNativeSchemaIsReadableAndCannotBeSavedAsVersionOne() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx()
            val path = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!.filePath
            val id = openVault(path, "Synthetic transfer fixture password", "token-future").use { vault ->
                vault.createObject(Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId), "api-token", f.prefix, payload, 9u).objectId
            }
            Mdbx2NativeReadSessions.clear()
            val repo = DatabaseManagerRepository(f.context).mdbx
            val original = repo.readNativeApiToken(target.databaseId, id)
            assertEquals(9u, original.payloadSchemaVersion)
            assertTrue(runCatching { repo.saveNativeApiToken(target.databaseId, original, "changed", original.payload) }.isFailure)
            openVault(path, "Synthetic transfer fixture password", "token-observer").use { vault ->
                assertEquals(9u, vault.getObjectSummary(id)!!.payloadSchemaVersion)
                assertEquals(f.prefix, vault.getObjectSummary(id)!!.title)
            }
        } finally { f.close() }
    }
}

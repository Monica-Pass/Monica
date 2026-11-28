package takagi.ru.monica.credentialexchange

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.transfer.*
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxImportResumeTest {
    private suspend fun <T> native(f: TransferFixture, id: Long, block: (MdbxVault) -> T): T =
        openVault(requireNotNull(f.db.localMdbxDatabaseDao().getDatabaseById(id)).filePath,
            "Synthetic transfer fixture password", "resume-independent-peer").use(block)

    @Test fun cancelledPreparedImportResumesWithOriginalIdentity() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.mdbx()
            val writer = ImportDestinationWriter(f.context, target, f.passwords, f.secureItems,
                TransferProgressReporter { if (it.phase == TransferPhase.WRITING) throw CancellationException("synthetic pre-write cancellation") })
            writer.validate()
            val id = writer.insertPassword(PasswordEntry(title=f.prefix, username="synthetic", website="",
                password=f.security.encryptData("original")))
            val staged = requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(id))
            val before = native(f,target.databaseId) { it.diagnosticsSummary().commitCount }
            assertTrue(runCatching { writer.finish() }.exceptionOrNull() is CancellationException)
            assertEquals(1,MdbxImportResumeStore(f.context).list(target.databaseId).size)
            ImportDestinationWriter.resumePending(f.context,target.databaseId)
            native(f,target.databaseId) {
                assertEquals(before+1uL,it.diagnosticsSummary().commitCount)
                assertNotNull(it.getObjectSummary(mdbx2PhysicalEntryId(it.info().vaultId,mdbxPasswordObjectId(staged))))
            }
            assertTrue(MdbxImportResumeStore(f.context).list(target.databaseId).isEmpty())
            ImportDestinationWriter.resumePending(f.context,target.databaseId)
            assertEquals(before+1uL,native(f,target.databaseId) { it.diagnosticsSummary().commitCount })
        } finally { f.close() }
    }

    @Test fun changedUncommittedRowIsRejectedWithoutOverwritingRecoveryMaterial() = runBlocking {
        val f=TransferFixture()
        try {
            val target=f.mdbx()
            val writer=ImportDestinationWriter(f.context,target,f.passwords,f.secureItems,
                TransferProgressReporter { throw CancellationException("synthetic pre-write cancellation") })
            writer.validate()
            val id=writer.insertPassword(PasswordEntry(title=f.prefix,username="synthetic",website="",password=f.security.encryptData("original")))
            runCatching { writer.finish() }
            val store=MdbxImportResumeStore(f.context)
            val original=store.list(target.databaseId).single()
            val row=requireNotNull(f.db.passwordEntryDao().getPasswordEntryById(id))
            f.db.passwordEntryDao().updatePasswordEntry(row.copy(title="changed after cancellation"))
            val before=native(f,target.databaseId) { it.diagnosticsSummary().commitCount }
            assertTrue(runCatching { ImportDestinationWriter.resumePending(f.context,target.databaseId) }.isFailure)
            assertEquals(original,store.list(target.databaseId).single())
            assertEquals(before,native(f,target.databaseId) { it.diagnosticsSummary().commitCount })
            f.db.passwordEntryDao().updatePasswordEntry(row)
            ImportDestinationWriter.resumePending(f.context,target.databaseId)
            assertTrue(store.list(target.databaseId).isEmpty())
        } finally { f.close() }
    }

    @Test fun committedFirstBatchAndPeerEditSurviveLostAcknowledgement() = runBlocking {
        val f=TransferFixture()
        try {
            val target=f.mdbx()
            val writer=ImportDestinationWriter(f.context,target,f.passwords,f.secureItems,
                TransferProgressReporter { if (it.phase==TransferPhase.WRITING && it.completed>0) throw CancellationException("synthetic after first batch") })
            writer.validate()
            repeat(130) { writer.insertPassword(PasswordEntry(title="${f.prefix}-$it",username="synthetic",website="",password=f.security.encryptData("original"))) }
            val before=native(f,target.databaseId) { it.diagnosticsSummary().commitCount }
            assertTrue(runCatching { writer.finish() }.exceptionOrNull() is CancellationException)
            val store=MdbxImportResumeStore(f.context)
            val intent=store.list(target.databaseId).single()
            assertEquals(64,intent.committedPasswords.size)
            // Recreate the last durable manifest from before the acknowledgement; native receipt stays committed.
            store.write(intent.copy(committedPasswords=emptyList()))
            val objectId=native(f,target.databaseId) { vault ->
                assertEquals(before+1uL,vault.diagnosticsSummary().commitCount)
                val entry=readMdbxNativeBrowser(vault).objects.values.first()
                vault.executeWriteOperation(UUID.randomUUID().toString(),"later peer edit",listOf(
                    MdbxWriteCommand.UpdateEntry(entry.id,entry.collectionId,"login","peer after import",
                        "{\"password_plain\":\"peer\",\"future\":900719925474099312345}")))
                entry.id
            }
            ImportDestinationWriter.resumePending(f.context,target.databaseId)
            native(f,target.databaseId) { vault ->
                assertEquals(130,readMdbxNativeBrowser(vault).objects.size)
                assertEquals(before+4uL,vault.diagnosticsSummary().commitCount)
                assertEquals("peer after import",requireNotNull(vault.getObjectSummary(objectId)).title)
                assertTrue(readMdbxNativeObject(vault,objectId).payload.contains("900719925474099312345"))
            }
            assertTrue(store.list(target.databaseId).isEmpty())
        } finally { f.close() }
    }
}

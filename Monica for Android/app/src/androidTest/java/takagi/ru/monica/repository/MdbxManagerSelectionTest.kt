package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.steam.data.*
import kotlinx.serialization.json.*
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxManagerSelectionTest {
    private suspend fun <T> native(f: TransferFixture,id: Long, block:(MdbxVault)->T): T = openVault(
        requireNotNull(f.db.localMdbxDatabaseDao().getDatabaseById(id)).filePath,
        "Synthetic transfer fixture password","selection-peer").use(block)

    @Test fun hundredCopiesAndSameVaultMovesEachUseOneCommit() = runBlocking {
        val f=TransferFixture()
        try {
            val from=f.mdbx(); val to=f.mdbx(); val manager=DatabaseManagerRepository(f.context)
            val ids=native(f,from.databaseId) { vault ->
                val root=Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val ids=List(100) { UUID.randomUUID().toString() }
                vault.executeWriteOperation(UUID.randomUUID().toString(),"synthetic selection",ids.mapIndexed { index,id ->
                    MdbxWriteCommand.CreateObject(id,root,"example.future","${f.prefix}-$index","{\"exact\":900719925474099312345}",7u) })
                ids.toSet()
            }
            val before=native(f,to.databaseId) { it.diagnosticsSummary().commitCount }
            val report=manager.transfer(DatabaseManagerLocation(from),DatabaseManagerLocation(to),ids,true)
            assertEquals(emptyList<DatabaseManagerFailure>(),report.failures); assertEquals(100,report.completed)
            val copied=native(f,to.databaseId) { vault ->
                assertEquals(before+1uL,vault.diagnosticsSummary().commitCount)
                val objects=readMdbxNativeBrowser(vault).objects
                assertEquals(100,objects.size); assertTrue(objects.values.all { it.version==7u })
                assertTrue(objects.keys.intersect(ids).isEmpty()); objects.keys
            }
            val folder=manager.createFolder(DatabaseManagerLocation(to),"Synthetic destination")
            val moveBefore=native(f,to.databaseId) { it.diagnosticsSummary().commitCount }
            val move=manager.transfer(DatabaseManagerLocation(to),DatabaseManagerLocation(to,folder),copied,false)
            assertEquals(emptyList<DatabaseManagerFailure>(),move.failures); assertEquals(100,move.completed)
            native(f,to.databaseId) { vault ->
                assertEquals(moveBefore+1uL,vault.diagnosticsSummary().commitCount)
                assertTrue(readMdbxNativeBrowser(vault).objects.values.all { it.collectionId==folder })
            }
            manager.transfer(DatabaseManagerLocation(to,folder),DatabaseManagerLocation(to,folder),copied,false)
            assertEquals(moveBefore+1uL,native(f,to.databaseId) { it.diagnosticsSummary().commitCount })
        } finally { f.close() }
    }

    @Test fun crossVaultMoveCommitsTargetAndSourceOnceAndRetainsIdentities() = runBlocking {
        val f=TransferFixture()
        try {
            val from=f.mdbx(); val to=f.mdbx(); val manager=DatabaseManagerRepository(f.context)
            val ids=native(f,from.databaseId) { vault ->
                val root=Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val ids=List(3) { UUID.randomUUID().toString() }
                vault.executeWriteOperation(UUID.randomUUID().toString(),"synthetic selection",ids.map {
                    MdbxWriteCommand.CreateEntry(it,root,"example.future",f.prefix,"{\"exact\":900719925474099312345}") })
                ids.toSet()
            }
            val beforeSource=native(f,from.databaseId) { it.diagnosticsSummary().commitCount }
            val beforeTarget=native(f,to.databaseId) { it.diagnosticsSummary().commitCount }
            val report=manager.transfer(DatabaseManagerLocation(from),DatabaseManagerLocation(to),ids,false)
            assertEquals(emptyList<DatabaseManagerFailure>(),report.failures); assertEquals(3,report.completed)
            native(f,from.databaseId) { vault ->
                assertEquals(beforeSource+1uL,vault.diagnosticsSummary().commitCount)
                assertTrue(ids.all { requireNotNull(vault.getObjectSummary(it)).deleted })
            }
            native(f,to.databaseId) { vault ->
                assertEquals(beforeTarget+1uL,vault.diagnosticsSummary().commitCount)
                assertEquals(ids,readMdbxNativeBrowser(vault).objects.keys)
            }
        } finally { f.close() }
    }

    @Test fun steamTransferPreservesWrapperLabelsAssetsAndRejectsPortableLoss() = runBlocking {
        val f=TransferFixture()
        try {
            val from=f.mdbx(); val to=f.mdbx()
            val raw="""{"steamid":"76561198000000001","account_name":"synthetic-steam","shared_secret":"AAECAwQFBgcICQoLDA0ODxAREhM=","future":[null,900719925474099312345]}"""
            val payload=JsonObject(mapOf("mafile_json" to JsonPrimitive(raw),"future" to JsonNull)).toString()
            val id=native(f,from.databaseId) { vault ->
                val root=Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                val id=vault.createObject(root,"steam-mafile","synthetic-steam",payload,1u).objectId
                val label=vault.createObjectLabel(root,"Synthetic label","{}",1u)
                vault.assignObjectLabel(id,label.labelId)
                vault.executeAttachmentBatch(UUID.randomUUID().toString(),listOf(MdbxAttachmentBatchCommand.Create(
                    UUID.randomUUID().toString(),root,id,"synthetic.bin",null,byteArrayOf(1,2,3))))
                id
            }
            val account=SteamMdbxAccountStore(f.mdbx).loadAccounts(from.databaseId).single().account
            assertTrue(runCatching { requirePortableSteam(f.context,from.databaseId,listOf(account)) }.isFailure)
            transferNativeSteam(f.context,from.databaseId,to.databaseId,listOf(account),null,false)
            native(f,to.databaseId) { vault ->
                val stored=readMdbxNativeObject(vault,id)
                assertEquals(Json.parseToJsonElement(payload),Json.parseToJsonElement(stored.payload))
                assertEquals(1,vault.listAttachments(stored.summary.collectionId,id).size)
                assertEquals(1,vault.listObjectLabelAssignments(id).size)
            }
        } finally { f.close() }
    }

    @Test fun equivalentPasskeysInOneSelectionAreRejectedBeforeEitherCommit() = runBlocking {
        val f = TransferFixture()
        try {
            val from = f.mdbx(); val to = f.mdbx()
            val ids = native(f, from.databaseId) { vault ->
                val root = Mdbx2VaultSessionExecutor.rootProjectId(vault.info().vaultId)
                listOf("AA==", "AA").map { credential ->
                    vault.createObject(root, "passkey", f.prefix, """{"credential_id":"$credential"}""", 1u).objectId
                }.toSet()
            }
            val beforeSource = native(f, from.databaseId) { it.diagnosticsSummary().commitCount }
            val beforeTarget = native(f, to.databaseId) { it.diagnosticsSummary().commitCount }
            val result = DatabaseManagerRepository(f.context).transfer(DatabaseManagerLocation(from), DatabaseManagerLocation(to), ids, false)
            assertEquals(0, result.completed); assertEquals(2, result.failures.size)
            native(f, from.databaseId) { vault ->
                assertEquals(beforeSource, vault.diagnosticsSummary().commitCount)
                assertTrue(ids.all { requireNotNull(vault.getObjectSummary(it)).deleted.not() })
            }
            native(f, to.databaseId) { vault ->
                assertEquals(beforeTarget, vault.diagnosticsSummary().commitCount)
                assertTrue(readMdbxNativeBrowser(vault).objects.isEmpty())
            }
        } finally { f.close() }
    }
}

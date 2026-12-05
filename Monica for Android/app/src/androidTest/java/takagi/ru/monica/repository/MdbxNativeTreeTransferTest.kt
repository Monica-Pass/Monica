package takagi.ru.monica.repository

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxNativeTreeTransferTest : MdbxAutofillFixture() {
    private fun repo() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security)
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    private fun <T> peer(f: Fixture, block: (MdbxVault) -> T): T {
        val v = openVault(f.file.path, vaultPassword, "tree-independent-test")
        return try { block(v) } finally { v.close() }
    }
    private fun head(f: Fixture) = peer(f) { it.getVaultRevision().branches.single { it.branchName == "main" }.headCommitId!! }
    private fun addNested(f: Fixture): String = peer(f) { v ->
        val nested = UUID.randomUUID().toString()
        v.executeWriteOperation(UUID.randomUUID().toString(), "tree-fixture", listOf(
            MdbxWriteCommand.CreateProjectWithParent(nested, "Empty child", f.folderId),
            MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Second child", LOGIN)))
        nested
    }
    private suspend fun execute(source: Fixture, target: Fixture, copy: Boolean,
        step: suspend (String) -> Unit = {}) = repo().managerTree.transfer(source.databaseId,
        source.folderId, head(source), target.databaseId, target.folderId, copy, step)

    @Test fun nestedMoveVerifiesAllChildrenBeforeDeletingSource() = runBlocking {
        unlock(); val source = fixture(); val target = fixture(); val empty = addNested(source)
        execute(source, target, false)
        peer(source) { v -> assertTrue(v.getCollectionSummary(source.folderId)!!.deleted); assertTrue(v.getCollectionSummary(empty)!!.deleted) }
        peer(target) { v ->
            val browser = readMdbxNativeBrowser(v)
            val copied = browser.nodes.single { it.type == MdbxStructureNodeType.FOLDER && it.parentId == target.folderId }
            assertEquals(4, databaseManagerDescendants(browser.nodes, copied).size)
            assertTrue(browser.objects.containsKey(source.objectId))
        }
        assertNull(MdbxOperationJournal(context, security, "manager-tree").read(target.databaseId))
    }

    @Test fun finalTargetLeaseIsHeldUntilSourceDeletionCommits() = runBlocking {
        unlock(); val source = fixture(); val target = fixture()
        val entered = CompletableDeferred<Unit>(); var observer: Deferred<Boolean>? = null
        execute(source, target, false) { stage -> if (stage == "target-verified") {
            observer = async(Dispatchers.IO) {
                entered.complete(Unit)
                Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
                    .withNativeReadVault(target.databaseId) { _, _ ->
                        peer(source) { it.getCollectionSummary(source.folderId)!!.deleted }
                    }
            }
            entered.await(); delay(100)
            assertFalse("Target lease released before source deletion", observer!!.isCompleted)
        } }
        assertTrue(checkNotNull(observer).await())
    }

    @Test fun interruptedTreeResumesWithSameIdsAndNoDuplicateChildren() = runBlocking {
        unlock(); val source = fixture(); val target = fixture(); addNested(source)
        var count = 0
        assertTrue(runCatching { execute(source, target, true) { if (++count == 2) error("Synthetic interruption") } }.isFailure)
        val journal = MdbxOperationJournal(context, security, "manager-tree")
        val pending = checkNotNull(journal.read(target.databaseId)); val ids = pending.targets.map { it.objectId }.toSet()
        Mdbx2NativeReadSessions.clear()
        execute(source, target, true)
        peer(target) { v ->
            val browser = readMdbxNativeBrowser(v)
            assertEquals(ids, browser.nodes.filter { it.id in ids }.map { it.id }.toSet())
            assertEquals(4, ids.size)
            assertEquals(6, browser.nodes.size)
        }
        assertNull(journal.read(target.databaseId))
        assertFalse(peer(source) { it.getCollectionSummary(source.folderId)!!.deleted })
    }

    @Test fun deletedSourceIsRecoverableFromDestinationWithoutSelectingHiddenSource() = runBlocking {
        unlock(); val source = fixture(); val target = fixture(); addNested(source)
        assertTrue(runCatching { execute(source, target, false) { stage ->
            if (stage == "source-deleted") error("Synthetic death before acknowledgement")
        } }.isFailure)
        assertTrue(peer(source) { it.getCollectionSummary(source.folderId)!!.deleted })
        Mdbx2NativeReadSessions.clear()
        assertTrue(repo().managerTree.hasPending(target.databaseId))
        repo().managerTree.resume(target.databaseId)
        assertFalse(repo().managerTree.hasPending(target.databaseId))
        peer(target) { assertNotNull(it.getObjectSummary(source.objectId)) }
    }

    @Test fun changedEarlierTargetPreventsWholeSourceDeletion() = runBlocking {
        unlock(); val source = fixture(); val target = fixture(); addNested(source)
        val result = runCatching { execute(source, target, false) { stage ->
            if (stage == "verify-target-tree") peer(target) { v ->
                val item = v.getObjectSummary(source.objectId)!!
                v.executeWriteOperation(UUID.randomUUID().toString(), "peer-edit", listOf(
                    MdbxWriteCommand.UpdateEntry(source.objectId, item.collectionId, "login", "Changed by peer", LOGIN)))
            }
        } }
        assertTrue(result.isFailure)
        assertFalse(peer(source) { it.getCollectionSummary(source.folderId)!!.deleted })
        assertNotNull(MdbxOperationJournal(context, security, "manager-tree").read(target.databaseId))
    }

    @Test fun missingCopiedChildPreventsWholeSourceDeletion() = runBlocking {
        unlock(); val source = fixture(); val target = fixture(); addNested(source)
        val result = runCatching { execute(source, target, false) { stage ->
            if (stage == "verify-target-tree") peer(target) { v ->
                val item = v.getObjectSummary(source.objectId)!!
                v.executeWriteOperation(UUID.randomUUID().toString(), "peer-delete", listOf(
                    MdbxWriteCommand.DeleteEntry(source.objectId, item.collectionId)))
            }
        } }
        assertTrue(result.isFailure)
        assertFalse(peer(source) { it.getObjectSummary(source.objectId)!!.deleted })
    }
}

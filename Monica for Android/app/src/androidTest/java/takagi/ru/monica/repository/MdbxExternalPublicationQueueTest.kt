package takagi.ru.monica.repository

import android.provider.DocumentsContract
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

class MdbxExternalPublicationQueueTest : MdbxAutofillFixture() {
    private val uri get() = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
    private fun repo() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security)
    private fun queue() = MdbxExternalPublicationQueue(context, database.localMdbxDatabaseDao(), security)
    private fun fault(enabled: Boolean) { context.contentResolver.call(uri, "write-fault", if (enabled) "enabled" else "disabled", null) }
    private suspend fun external(): Fixture {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI); fault(false)
        val temporary = File(context.cacheDir, "queue-fixture-${UUID.randomUUID()}.mdbx")
        try {
            createPortableBackup(f.file.path, temporary.path)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { output -> temporary.inputStream().use { it.copyTo(output) } }
        } finally { temporary.delete() }
        val row = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
        database.localMdbxDatabaseDao().updateDatabase(row.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
            filePath = uri.toString(), workingCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
        return f
    }
    private suspend fun save(f: Fixture, name: String) = repo().saveNativeObjectLocally(f.databaseId,
        null, name, "login", LOGIN, targetCollectionId = f.folderId)
    private suspend fun row(f: Fixture) = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
    private fun published(): Set<String> {
        val temporary = File(context.cacheDir, "queue-readback-${UUID.randomUUID()}.mdbx")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> temporary.outputStream().use { input.copyTo(it) } }
            val vault = openVault(temporary.path, vaultPassword, "queue-readback")
            return try { readMdbxNativeBrowser(vault).objects.keys } finally { vault.close() }
        } finally { temporary.delete() }
    }

    @Test fun savingInCrowdedFolderDoesNotQueryEverySibling() = runBlocking {
        val f = external()
        try {
            val tree = DocumentsContract.buildTreeDocumentUri(uri.authority!!, "crowded")
            database.localMdbxDatabaseDao().updateDatabase(row(f).copy(externalTreeUri = tree.toString()))
            fun siblingQueries() = context.contentResolver.call(uri, "sibling-queries", null, null)!!.getInt("count")
            siblingQueries()
            val id = save(f, "In crowded folder")
            assertTrue(queue().drain(row(f)))
            assertTrue(published().contains(id))
            assertEquals(0, siblingQueries())
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun crowdedFolderStillReadsAndWritesMatchingSidecar() = runBlocking {
        val f = external()
        val tree = DocumentsContract.buildTreeDocumentUri(uri.authority!!, "with-blob")
        val blob = DocumentsContract.buildDocumentUriUsingTree(tree, "blob")
        val directory = File(context.cacheDir, "sidecar-${UUID.randomUUID()}")
        val copy = File(directory, "copy.mdbx")
        val storage = Mdbx2ExternalStorage(context)
        val resolver = context.contentResolver
        try {
            resolver.openOutputStream(blob, "wt")!!.use { it.write(byteArrayOf(1, 2)) }
            storage.copyDocumentToOwnedFile(uri, copy, tree)
            val local = File(directory, "copy.mdbx.blobs/blob")
            assertArrayEquals(byteArrayOf(1, 2), local.readBytes())
            local.writeBytes(byteArrayOf(3, 4))
            storage.publish(row(f).copy(externalTreeUri = tree.toString()), copy)
            assertArrayEquals(byteArrayOf(3, 4), resolver.openInputStream(blob)!!.use { it.readBytes() })
        } finally {
            directory.deleteRecursively()
            resolver.delete(blob, null, null)
            resolver.delete(uri, null, null)
        }
    }

    @Test fun failedExternalWriteDoesNotFailLocalSaveAndRetryPublishesSameObject() = runBlocking {
        val f = external()
        try {
            fault(true)
            val id = save(f, "Local save succeeds")
            assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, row(f).lastSyncStatus)
            assertFalse(published().contains(id))
            assertTrue(runCatching { queue().flush(f.databaseId) }.isFailure)
            val state = MdbxPublicationState(context, security).read(row(f))!!
            assertNotNull(state.batch); assertNull(state.confirmed)
            fault(false)
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
            assertNull(MdbxPublicationState(context, security).read(row(f))!!.batch)
            assertEquals(MdbxSyncStatus.IN_SYNC.name, row(f).lastSyncStatus)
        } finally { fault(false); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun failedOpenRetriesVerifiedSnapshotWithoutMergingUnchangedHistory() = runBlocking {
        val f = external()
        try {
            assertTrue(queue().flush(f.databaseId))
            val id = save(f, "Retry frozen save")
            val states = MdbxPublicationState(context, security)
            val source = row(f)
            context.contentResolver.call(uri, "write-fault", "once", null)
            assertTrue(runCatching { queue().flush(f.databaseId) }.exceptionOrNull() is java.io.FileNotFoundException)
            val frozen = checkNotNull(states.read(source)?.batch)
            assertEquals("prepared", frozen.phase)
            assertFalse(published().contains(id))
            val stages = mutableListOf<String>()
            assertTrue(queue().flush(f.databaseId) { stage ->
                stages += stage
                if (stage == "before-write") {
                    val batch = checkNotNull(states.read(source)?.batch)
                    assertEquals(frozen.id, batch.id)
                    assertEquals(frozen.files.single { it.relative == "snapshot.mdbx" }.sha256, batch.upload?.sha256)
                }
            })
            assertTrue(stages.contains("before-write"))
            assertFalse(stages.contains("merging"))
            assertTrue(published().contains(id))
        } finally { fault(false); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun interruptedMergeResumesWithoutAssumingSnapshotIsStillImmutable() = runBlocking {
        val f = external()
        try {
            assertTrue(queue().flush(f.databaseId))
            val id = save(f, "Interrupted merge")
            val source = row(f)
            val states = MdbxPublicationState(context, security)
            context.contentResolver.call(uri, "write-fault", "once", null)
            assertTrue(runCatching { queue().flush(f.databaseId) }.exceptionOrNull() is java.io.FileNotFoundException)
            MdbxExternalPublicationBaselines.invalidate(MdbxOperationJournal.source(source))
            val interrupted = runCatching {
                queue().flush(f.databaseId) { if (it == "merging") error("interrupt merge") }
            }
            assertEquals("interrupt merge", interrupted.exceptionOrNull()?.message)
            assertEquals("merging", states.read(source)?.batch?.phase)
            assertFalse(published().contains(id))
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
            assertNull(states.read(source)?.batch)
        } finally { fault(false); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun retryAfterFailedOpenMergesNewPeerRevisionAndKeepsLaterSavePending() = runBlocking {
        val f = external()
        val remote = File(context.cacheDir, "retry-peer-${UUID.randomUUID()}.mdbx")
        try {
            assertTrue(queue().flush(f.databaseId))
            val first = save(f, "Frozen")
            context.contentResolver.call(uri, "write-fault", "once", null)
            assertTrue(runCatching { queue().flush(f.databaseId) }.exceptionOrNull() is java.io.FileNotFoundException)
            val later = save(f, "Later")
            val peerId = UUID.randomUUID().toString()
            context.contentResolver.openInputStream(uri)!!.use { input -> remote.outputStream().use { input.copyTo(it) } }
            openVault(remote.path, vaultPassword, "retry-peer").use { peer ->
                peer.executeWriteOperation(UUID.randomUUID().toString(), "peer", listOf(
                    MdbxWriteCommand.CreateEntry(peerId, f.folderId, "login", "Peer", LOGIN)))
            }
            context.contentResolver.openOutputStream(uri, "wt")!!.use { output -> remote.inputStream().use { it.copyTo(output) } }
            val stages = mutableListOf<String>()
            assertFalse(queue().flush(f.databaseId) { stages += it })
            assertTrue(stages.contains("merging"))
            assertTrue(published().containsAll(listOf(first, peerId)))
            assertFalse(published().contains(later))
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().containsAll(listOf(first, peerId, later)))
            assertTrue(repo().nativeBrowser(f.databaseId).objects.keys.containsAll(listOf(first, peerId, later)))
        } finally { fault(false); remote.delete(); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun automaticDrainPublishesFirstPasswordBehindInterruptedRefresh() = runBlocking {
        val f = external()
        try {
            val interrupted = runCatching {
                queue().flush(f.databaseId) { if (it == "published") error("Interrupted refresh") }
            }
            assertTrue(interrupted.isFailure)
            val id = save(f, "First password")
            assertFalse(published().contains(id))
            assertTrue(queue().drain(row(f)))
            assertTrue(published().contains(id))
            assertEquals(MdbxSyncStatus.IN_SYNC.name, row(f).lastSyncStatus)
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun publicationOfBatchNDoesNotAcknowledgeLaterLocalCommit() = runBlocking {
        val f = external()
        try {
            val first = save(f, "First")
            var second = ""
            assertFalse(queue().flush(f.databaseId) { stage -> if (stage == "prepared") second = save(f, "Later") })
            assertTrue(published().contains(first)); assertFalse(published().contains(second))
            assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, row(f).lastSyncStatus)
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().containsAll(listOf(first, second)))
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun nativeInventoryRecoversMissingSchedulerAndIncorrectRoomSyncedFlag() = runBlocking {
        val f = external()
        try {
            assertTrue(queue().flush(f.databaseId))
            val id = UUID.randomUUID().toString()
            Mdbx2NativeReadSessions.clear()
            val native = openVault(f.file.path, vaultPassword, "native-crash-boundary")
            try { native.executeWriteOperation(UUID.randomUUID().toString(), "commit-before-scheduler", listOf(
                MdbxWriteCommand.CreateEntry(id, f.folderId, "login", "Unscheduled", LOGIN))) } finally { native.close() }
            assertEquals(MdbxSyncStatus.IN_SYNC.name, row(f).lastSyncStatus)
            assertFalse(published().contains(id))
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun lostPublicationResponseRetainsMaterialAndRecoversWithoutDuplicateCommit() = runBlocking {
        val f = external()
        try {
            val id = save(f, "Lost response")
            assertTrue(runCatching { queue().flush(f.databaseId) { stage ->
                if (stage == "published") error("Synthetic response loss")
            } }.isFailure)
            assertTrue(published().contains(id))
            assertEquals("published", MdbxPublicationState(context, security).read(row(f))!!.batch!!.phase)
            Mdbx2NativeReadSessions.clear()
            assertTrue(queue().flush(f.databaseId))
            assertEquals(2, published().size)
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun requiredSaveSettlesEarlierFrozenBatchBeforePublishingNewCommit() = runBlocking {
        val f = external()
        try {
            val first = save(f, "Queued")
            assertTrue(runCatching { queue().flush(f.databaseId) { if (it == "published") error("Lost response") } }.isFailure)
            val next = repo().saveNativeObject(f.databaseId, null, "Required", "login", LOGIN, targetCollectionId = f.folderId)
            assertTrue(published().containsAll(listOf(first, next)))
            assertNull(MdbxPublicationState(context, security).read(row(f))!!.batch)
            assertEquals(MdbxSyncStatus.IN_SYNC.name, row(f).lastSyncStatus)
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun refreshRecoversNativeEditEvenWhenRoomClaimsSynced() = runBlocking {
        val f = external()
        try {
            assertTrue(queue().flush(f.databaseId))
            Mdbx2NativeReadSessions.clear()
            val id = UUID.randomUUID().toString()
            val native = openVault(f.file.path, vaultPassword, "refresh-crash-boundary")
            try { native.executeWriteOperation(UUID.randomUUID().toString(), "unscheduled-edit", listOf(
                MdbxWriteCommand.CreateEntry(id, f.folderId, "login", "Retained", LOGIN))) } finally { native.close() }
            repo().refreshExternalWorkingCopy(f.databaseId)
            assertTrue(published().contains(id))
            assertNotNull(repo().nativeObject(f.databaseId, id))
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun lockAfterPreparationRetainsBatchAndPreventsPublication() = runBlocking {
        val f = external()
        try {
            val id = save(f, "Lock test")
            assertTrue(runCatching { queue().flush(f.databaseId) { if (it == "prepared") SessionManager.markLocked() } }.isFailure)
            assertFalse(published().contains(id))
            assertNotNull(MdbxPublicationState(context, security).read(row(f))!!.batch)
            SessionManager.markUnlocked()
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun rolledBackWorkingCopyCannotUsePreparedBaseDeltaShortcut() = runBlocking {
        val f = external()
        val original = File(context.cacheDir, "queue-rollback-${UUID.randomUUID()}.mdbx")
        try {
            createPortableBackup(f.file.path, original.path)
            val first = save(f, "Must survive rollback")
            assertTrue(queue().flush(f.databaseId) { stage -> if (stage == "prepared") {
                Mdbx2NativeReadSessions.clear()
                original.copyTo(f.file, overwrite = true)
            } })
            assertTrue(published().contains(first))
            assertEquals(first, repo().nativeObject(f.databaseId, first).summary.id)
        } finally { original.delete(); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun reconciliationDeltaPagesPreserveAllIndependentRemoteCommits() = runBlocking {
        val f = external(); val remote = File(context.cacheDir, "queue-peer-${UUID.randomUUID()}.mdbx")
        val ids = mutableListOf<String>()
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> remote.outputStream().use { input.copyTo(it) } }
            val peer = openVault(remote.path, vaultPassword, "queue-independent-pages")
            try { repeat(270) {
                val id = UUID.randomUUID().toString(); ids += id
                peer.executeWriteOperation(UUID.randomUUID().toString(), "remote-page", listOf(
                    MdbxWriteCommand.CreateEntry(id, f.folderId, "login", "Remote", LOGIN)))
            } } finally { peer.close() }
            context.contentResolver.openOutputStream(uri, "wt")!!.use { output -> remote.inputStream().use { it.copyTo(output) } }
            ids += save(f, "Local")
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().containsAll(ids))
            assertTrue(repo().nativeBrowser(f.databaseId).objects.keys.containsAll(ids))
        } finally { remote.delete(); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun visibleRefreshPublishesSaveDuringProjection() = runBlocking {
        val f = external()
        try {
            var id = ""
            assertTrue(queue().refresh(row(f), mdbxAttachmentAuthorization()) {
                id = save(f, "During projection")
            })
            assertTrue(published().contains(id))
            assertEquals(MdbxSyncStatus.IN_SYNC.name, row(f).lastSyncStatus)
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun reUnlockDuringProjectionRequiresFreshPublicationRequest() = runBlocking {
        val f = external()
        try {
            var id = ""
            val result = runCatching {
                queue().refresh(row(f), mdbxAttachmentAuthorization()) {
                    id = save(f, "Await unlock recovery")
                    SessionManager.markLocked()
                    SessionManager.markUnlocked()
                }
            }
            assertTrue(result.isFailure)
            assertFalse(published().contains(id))
            assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, row(f).lastSyncStatus)
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun coldRefreshDoesNotRewriteAnUnchangedDocumentBeforeTheFirstEdit() = runBlocking {
        val f = external()
        try {
            assertTrue(queue().flush(f.databaseId))
            val source = MdbxOperationJournal.source(row(f))
            Mdbx2NativeReadSessions.clear()
            MdbxExternalPublicationBaselines.invalidate(source)
            // A read-only provider is sufficient for checking an unchanged document.
            fault(true)
            try {
                assertTrue(queue().refresh(row(f), mdbxAttachmentAuthorization()))
            } finally { fault(false) }
            val first = save(f, "First after cold refresh")
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(first))
        } finally { fault(false); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun damagedDocumentHintFallsBackToReconciliation() = runBlocking {
        val f = external()
        try {
            assertTrue(queue().flush(f.databaseId))
            val hint = File(context.cacheDir, "mdbx-publication/${f.databaseId}.enc")
            assertTrue(hint.isFile)
            val encrypted = hint.readText()
            assertTrue(security.looksLikeMonicaCiphertext(encrypted))
            Mdbx2NativeReadSessions.clear()
            val database = row(f)
            val states = MdbxPublicationState(context, security)
            val state = checkNotNull(states.read(database))
            val checkpoint = checkNotNull(state.confirmed).native()
            MdbxExternalPublicationBaselines.invalidate(state.source)
            hint.writeText(security.decryptData(encrypted))
            states.restoreDocument(database, state, checkpoint)
            assertNull(MdbxExternalPublicationBaselines.matching(state.source, state.vaultId, checkpoint))
            hint.writeText("incomplete")
            val first = save(f, "First with damaged hint")
            assertTrue(queue().refresh(row(f), mdbxAttachmentAuthorization()))
            assertTrue(published().containsAll(listOf(f.objectId, first)))
            assertEquals(MdbxSyncStatus.IN_SYNC.name, row(f).lastSyncStatus)
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun visibleRefreshReadsPeerEditEvenWithConfirmedLocalCheckpoint() = runBlocking {
        val f = external()
        val remote = File(context.cacheDir, "refresh-peer-${UUID.randomUUID()}.mdbx")
        val id = UUID.randomUUID().toString()
        try {
            assertTrue(queue().flush(f.databaseId))
            context.contentResolver.openInputStream(uri)!!.use { input -> remote.outputStream().use { input.copyTo(it) } }
            val peer = openVault(remote.path, vaultPassword, "external-peer")
            try {
                peer.executeWriteOperation(UUID.randomUUID().toString(), "peer", listOf(
                    MdbxWriteCommand.CreateEntry(id, f.folderId, "login", "Peer edit", LOGIN)))
            } finally { peer.close() }
            context.contentResolver.openOutputStream(uri, "wt")!!.use { output -> remote.inputStream().use { it.copyTo(output) } }
            Mdbx2NativeReadSessions.clear()
            MdbxExternalPublicationBaselines.invalidate(MdbxOperationJournal.source(row(f)))
            assertTrue(queue().refresh(row(f), mdbxAttachmentAuthorization()))
            assertTrue(published().contains(id))
            assertTrue(repo().nativeBrowser(f.databaseId).objects.containsKey(id))
        } finally { remote.delete(); context.contentResolver.delete(uri, null, null) }
    }

    @Test fun changedSnapshotIsRejectedAndOriginalCanResume() = runBlocking {
        val f = external()
        try {
            val id = save(f, "Retained")
            val states = MdbxPublicationState(context, security)
            val source = row(f)
            fun flipFirstByte() {
                val batch = checkNotNull(states.read(source)?.batch)
                val snapshot = File(File(states.directory(source), batch.id), "snapshot.mdbx")
                java.io.RandomAccessFile(snapshot, "rw").use { file ->
                    val first = file.readUnsignedByte()
                    file.seek(0)
                    file.write(first xor 1)
                }
            }
            val error = runCatching {
                queue().flush(f.databaseId) { if (it == "prepared") flipFirstByte() }
            }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException)
            assertFalse(published().contains(id))
            assertEquals("prepared", states.read(source)?.batch?.phase)
            flipFirstByte()
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
        } finally { context.contentResolver.delete(uri, null, null) }
    }

    @Test fun switchedSourceCannotReceiveEarlierQueuedMaterial() = runBlocking {
        val f = external(); val original = row(f); val other = fixture()
        try {
            val id = save(f, "Old source")
            assertTrue(runCatching { queue().flush(f.databaseId) { stage ->
                if (stage == "prepared") database.localMdbxDatabaseDao().updateDatabase(original.copy(workingCopyPath = other.file.path))
            } }.isFailure)
            assertFalse(published().contains(id))
            assertNotNull(MdbxPublicationState(context, security).read(original)!!.batch)
            database.localMdbxDatabaseDao().updateDatabase(original)
            assertTrue(queue().flush(f.databaseId))
            assertTrue(published().contains(id))
        } finally { database.localMdbxDatabaseDao().updateDatabase(original); context.contentResolver.delete(uri, null, null) }
    }
}

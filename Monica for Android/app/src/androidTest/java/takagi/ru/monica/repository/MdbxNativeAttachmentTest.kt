package takagi.ru.monica.repository

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import takagi.ru.monica.viewmodel.MdbxViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.attachments.executor.*
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.attachments.model.*
import takagi.ru.monica.attachments.repository.AttachmentRepository
import takagi.ru.monica.attachments.storage.*
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxNativeAttachmentTest : MdbxAutofillFixture() {
    private val paths = mutableSetOf<String>()
    private val ids = mutableSetOf<Long>()
    private val bytes = "synthetic attachment content".toByteArray()
    private fun <T> native(f: Fixture, block: (MdbxVault) -> T): T {
        val v = openVault(f.file.path, vaultPassword, "attachment-peer")
        return try { block(v) } finally { v.close() }
    }
    private fun store() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security,
        database.passwordEntryDao(), database.secureItemDao(), database.customFieldDao())
    private fun facade(): AttachmentFacade {
        val storage = AttachmentStorage(context); val key = AttachmentKeyVault(security)
        return AttachmentFacade(context, AttachmentRepository(database.attachmentDao()),
            LocalAttachmentExecutor(context, storage, key), BitwardenAttachmentExecutor(context, storage, key),
            KeePassAttachmentExecutor(context, { error("Not KeePass") }, storage, key), storage, key,
            AttachmentPreviewCache(context), database.passwordEntryDao(), database.secureItemDao(), store(),
            "${context.packageName}.fileprovider")
    }
    private suspend fun owner(): Pair<Fixture, AttachmentOwner> {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture().also { ids += it.databaseId }
        val id = database.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "Synthetic", website = "https://synthetic.example",
            username = "user", password = "password", mdbxDatabaseId = f.databaseId, replicaGroupId = f.objectId))
        return f to AttachmentOwner.password(id)
    }
    private suspend fun upload(facade: AttachmentFacade, owner: AttachmentOwner): Attachment =
        facade.addInlineAttachment(AttachmentFacade.InlineUploadRequest(owner, AttachmentSource.LOCAL,
            "sample.txt", "text/plain", bytes, true)).also { it.localPath?.let(paths::add) }

    @After fun cleanAttachments(): Unit = runBlocking {
        paths.forEach { AttachmentStorage(context).delete(it) }
        ids.forEach { id -> MdbxOperationJournal(context, security, "attachment").let { j ->
            j.read(id)?.let { j.complete(id, it.operationId) }
        } }
        Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked()
    }

    private fun generatedStream(size: Int) = object : java.io.InputStream() {
        private var position = 0
        override fun read(): Int = if (position >= size) -1 else (position++ % 251)
        override fun read(target: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (position >= size) return -1
            val count = minOf(length, size - position)
            repeat(count) { target[offset + it] = (position++ % 251).toByte() }
            return count
        }
    }

    private fun assertGeneratedContent(f: Fixture, row: Attachment, size: Int) {
        val content = native(f) { it.readAttachmentContent(row.mdbxAttachmentId!!, 64uL * 1024uL * 1024uL) }
        try {
            assertEquals(size, content.size)
            for (index in content.indices) check(content[index] == (index % 251).toByte()) { "Native attachment byte mismatch" }
        } finally { content.fill(0) }
    }

    @Test fun ordinaryAttachmentFacadeAcceptsNineAndSixtyFourMiBAndRejectsSixtyFive() = runBlocking {
        val (f, owner) = owner(); val facade = facade()
        for (mib in listOf(9, 64)) {
            val size = mib * 1024 * 1024
            val before = native(f) { it.diagnosticsSummary().commitCount }
            val row = facade.addStreamAttachment(AttachmentFacade.StreamUploadRequest(owner, AttachmentSource.LOCAL,
                "synthetic-$mib.bin", "application/octet-stream", size.toLong(), { generatedStream(size) }, true))
            row.localPath?.let(paths::add)
            assertEquals(before + 1uL, native(f) { it.diagnosticsSummary().commitCount })
            assertGeneratedContent(f, row, size)
            store().upsertAttachment(f.databaseId, f.objectId, row)
            assertEquals(before + 1uL, native(f) { it.diagnosticsSummary().commitCount })
        }
        val before = native(f) { it.diagnosticsSummary().commitCount }
        val oversized = 65 * 1024 * 1024
        assertTrue(runCatching { facade.addStreamAttachment(AttachmentFacade.StreamUploadRequest(owner,
            AttachmentSource.LOCAL, "too-large.bin", "application/octet-stream", oversized.toLong(),
            { generatedStream(oversized) }, true)) }.isFailure)
        assertEquals(before, native(f) { it.diagnosticsSummary().commitCount })
        assertNull(MdbxOperationJournal(context, security, "attachment").read(f.databaseId))
        upload(facade, owner)
        assertEquals(before + 1uL, native(f) { it.diagnosticsSummary().commitCount })
    }

    private fun projectionModel() = MdbxViewModel(
        context.applicationContext as android.app.Application, database.localMdbxDatabaseDao(),
        database.mdbxRemoteSourceDao(), database.passwordEntryDao(), database.secureItemDao(),
        database.passkeyDao(), database.attachmentDao(), database.customFieldDao(), security, backgroundOnly = true
    )

    @Test fun failedProjectionBatchRollsBackAndCanBeRetried() = runBlocking {
        val (f, owner) = owner()
        val passwords = database.passwordEntryDao()
        val peerId = UUID.randomUUID().toString()
        native(f) { vault ->
            vault.executeWriteOperation(UUID.randomUUID().toString(), "add-peer", listOf(
                MdbxWriteCommand.CreateEntry(peerId, f.folderId, "login", "Peer", LOGIN)
            ))
        }
        val peerRow = passwords.insertPasswordEntry(PasswordEntry(title = "Old peer", website = "",
            username = "", password = "", mdbxDatabaseId = f.databaseId, replicaGroupId = peerId))
        val before = passwords.getByMdbxDatabaseIdSync(f.databaseId).associateBy { it.id }
        val model = projectionModel()
        val sql = database.openHelper.writableDatabase
        try {
            sql.execSQL("CREATE TABLE projection_writes (row_id INTEGER)")
            sql.execSQL("""CREATE TRIGGER fail_second_projection AFTER UPDATE ON password_entries BEGIN
                INSERT INTO projection_writes VALUES (NEW.id);
                SELECT RAISE(ABORT, 'synthetic batch failure') WHERE (SELECT COUNT(*) FROM projection_writes) = 2;
            END""")
            try {
                assertTrue(runCatching { model.refreshManagerProjection(f.databaseId) }.isFailure)
            } finally {
                sql.execSQL("DROP TRIGGER fail_second_projection")
                sql.execSQL("DROP TABLE projection_writes")
            }
            assertEquals(before, passwords.getByMdbxDatabaseIdSync(f.databaseId).associateBy { it.id })
            model.refreshManagerProjection(f.databaseId)
            assertEquals("Native source record", passwords.getPasswordEntryById(owner.id)?.title)
            assertEquals("Peer", passwords.getPasswordEntryById(peerRow)?.title)
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test fun refreshReconcilesAttachmentsByOwnerAndPreservesPendingActions() = runBlocking {
        val (f, owner) = owner()
        native(f) { vault ->
            vault.executeWriteOperation(UUID.randomUUID().toString(), "add-note", listOf(
                MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "note", "Note", "{}")
            ))
        }
        val dao = database.attachmentDao()
        val model = projectionModel()
        try {
            val uploaded = upload(facade(), owner)
            val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
            val reader = sessions.withNativeReadVault(f.databaseId) { _, vault -> vault }
            assertEquals(uploaded.mdbxAttachmentId, store().readStoredAttachments(f.databaseId).single().attachmentId)
            sessions.withNativeReadVault(f.databaseId) { _, vault -> assertSame(reader, vault) }
            dao.deleteById(uploaded.id)
            model.refreshManagerProjection(f.databaseId)
            val restored = dao.getActiveByParent(owner.id).single()
            restored.localPath?.let(paths::add)
            assertEquals(uploaded.mdbxAttachmentId, restored.mdbxAttachmentId)
            assertTrue(AttachmentStorage(context).exists(requireNotNull(restored.localPath)))

            val noteId = database.secureItemDao().getByMdbxDatabaseIdSync(f.databaseId).single().id
            assertEquals(owner.id, noteId)
            val noteRow = restored.copy(id = 0L, parentPasswordId = null, parentSecureItemId = noteId,
                mdbxAttachmentId = UUID.randomUUID().toString(), mdbxPendingAction = "upload")
            val noteRowId = dao.insert(noteRow)
            store().deleteAttachment(f.databaseId, f.objectId, restored)
            dao.update(restored.copy(mdbxPendingAction = "delete"))
            model.refreshManagerProjection(f.databaseId)
            assertEquals("delete", dao.getById(restored.id)?.mdbxPendingAction)
            assertEquals("upload", dao.getById(noteRowId)?.mdbxPendingAction)

            dao.update(restored)
            dao.update(noteRow.copy(id = noteRowId, mdbxPendingAction = null))
            model.refreshManagerProjection(f.databaseId)
            assertTrue(dao.getActiveByParent(owner.id).isEmpty())
            assertTrue(dao.getActiveBySecureItem(noteId).isEmpty())
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test fun uploadAndNativeReadbackDeletionKeepUuidAndNoopCommitCount() = runBlocking {
        val (f, owner) = owner(); val facade = facade()
        val before = native(f) { it.diagnosticsSummary().commitCount }
        val uploaded = upload(facade, owner)
        assertNotNull(uploaded.mdbxAttachmentId); assertNull(uploaded.mdbxPendingAction)
        assertEquals(before + 1uL, native(f) { it.diagnosticsSummary().commitCount })
        store().upsertAttachment(f.databaseId, f.objectId, uploaded)
        assertEquals(before + 1uL, native(f) { it.diagnosticsSummary().commitCount })
        // Simulate imported metadata with a different local cache identity and timestamp.
        val imported = requireNotNull(store().refreshAttachmentProjection(f.databaseId, f.objectId, uploaded))
            .copy(createdAt = 0, updatedAt = 0)
        imported.localPath?.let(paths::add)
        database.attachmentDao().update(imported)
        facade.deleteAttachment(imported.id)
        assertTrue(native(f) { it.getAttachment(uploaded.mdbxAttachmentId!!)!!.deleted })
        assertNull(database.attachmentDao().getById(imported.id))
        assertEquals(before + 2uL, native(f) { it.diagnosticsSummary().commitCount })
    }

    @Test fun committedUploadProjectionFailureRetainsIntentAndRecoversPeerRename() = runBlocking {
        val (f, owner) = owner(); val facade = facade()
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER attachment_publish_fail BEFORE UPDATE ON attachments WHEN NEW.mdbx_pending_action IS NULL BEGIN SELECT RAISE(ABORT, 'synthetic publish failure'); END")
        try { assertTrue(runCatching { upload(facade, owner) }.isFailure) }
        finally { database.openHelper.writableDatabase.execSQL("DROP TRIGGER attachment_publish_fail") }
        val pending = facade.list(owner).single(); pending.localPath?.let(paths::add)
        assertEquals("upload", pending.mdbxPendingAction)
        assertTrue(AttachmentStorage(context).exists(pending.localPath!!))
        native(f) { v ->
            assertNotNull(v.getOperationReceipt(pending.mdbxOperationId!!))
            v.renameAttachment(pending.mdbxAttachmentId!!, "peer-name.txt", "text/plain")
        }
        val count = native(f) { it.diagnosticsSummary().commitCount }
        val recovered = facade.retryFailed(pending.id); recovered.localPath?.let(paths::add)
        assertEquals("peer-name.txt", recovered.fileName)
        assertNull(recovered.mdbxPendingAction)
        assertEquals(count, native(f) { it.diagnosticsSummary().commitCount })
        assertArrayEquals(bytes, native(f) { it.readAttachmentContent(recovered.mdbxAttachmentId!!, 1024uL) })
    }

    @Test fun committedDeletionProjectionFailureDoesNotRestoreNativeOrRepeatCommit() = runBlocking {
        val (f, owner) = owner(); val facade = facade(); val row = upload(facade, owner)
        database.openHelper.writableDatabase.execSQL("CREATE TRIGGER attachment_delete_fail BEFORE DELETE ON attachments BEGIN SELECT RAISE(ABORT, 'synthetic delete failure'); END")
        try { assertTrue(runCatching { facade.deleteAttachment(row.id) }.isFailure) }
        finally { database.openHelper.writableDatabase.execSQL("DROP TRIGGER attachment_delete_fail") }
        assertTrue(native(f) { it.getAttachment(row.mdbxAttachmentId!!)!!.deleted })
        assertEquals("delete", database.attachmentDao().getById(row.id)!!.mdbxPendingAction)
        val count = native(f) { it.diagnosticsSummary().commitCount }
        facade.deleteAttachment(row.id)
        assertEquals(count, native(f) { it.diagnosticsSummary().commitCount })
        assertNull(database.attachmentDao().getById(row.id))
    }

    @Test fun staleDeletionAndBackgroundCannotMutateAttachment() = runBlocking {
        val (f, owner) = owner(); val facade = facade(); val row = upload(facade, owner)
        native(f) { it.renameAttachment(row.mdbxAttachmentId!!, "peer-name.txt", "text/plain") }
        val count = native(f) { it.diagnosticsSummary().commitCount }
        assertTrue(runCatching { facade.deleteAttachment(row.id) }.isFailure)
        assertFalse(native(f) { it.getAttachment(row.mdbxAttachmentId!!)!!.deleted })
        Mdbx2NativeReadSessions.updateForeground(false)
        assertTrue(runCatching { store().upsertAttachment(f.databaseId, f.objectId, row) }.isFailure)
        assertEquals(count, native(f) { it.diagnosticsSummary().commitCount })
    }
}

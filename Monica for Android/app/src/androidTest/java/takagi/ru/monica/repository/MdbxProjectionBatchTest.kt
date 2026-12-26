package takagi.ru.monica.repository

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.attachments.data.AttachmentDao
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.storage.AttachmentKeyVault
import takagi.ru.monica.attachments.storage.AttachmentStorage
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.CustomFieldDao
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordEntryDao
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.MdbxViewModel
import uniffi.mdbx_ffi.MdbxAttachmentBatchCommand
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault
import java.util.UUID

class MdbxProjectionBatchTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    private fun model(
        passwords: PasswordEntryDao = database.passwordEntryDao(),
        fields: CustomFieldDao = database.customFieldDao(),
        attachments: AttachmentDao = database.attachmentDao(),
    ) = MdbxViewModel(
        context.applicationContext as android.app.Application, database.localMdbxDatabaseDao(),
        database.mdbxRemoteSourceDao(), passwords, database.secureItemDao(),
        database.passkeyDao(), attachments, fields, security, backgroundOnly = true
    )

    @After fun lock() {
        Mdbx2NativeReadSessions.updateForeground(false)
        SessionManager.markLocked()
    }

    @Test fun interruptedSecondBatchRetriesWithoutChangingNativeData() = runBlocking<Unit> {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val dao = database.passwordEntryDao()
        val fields = database.customFieldDao()
        fun uuid() = UUID.randomUUID().toString()
        fun body(i: Int) = """{"password_plain":"pw-$i","custom_fields":[{"title":"tag","value":"v-$i","is_protected":true}],"password_history":[{"password":"old-$i","lastUsedAt":123}],"unknown":{"x":$i}}"""
        val vaultFixture = fixture(payload = body(0))
        val ids = listOf(vaultFixture.objectId) + List(202) { uuid() }
        val (rev, before) = openVault(vaultFixture.file.path, vaultPassword, "seed").use { vault ->
            ids.indices.drop(1).chunked(101).forEach { group ->
                vault.executeWriteOperation(uuid(), "seed", group.map { i ->
                    MdbxWriteCommand.CreateEntry(ids[i], vaultFixture.folderId, "login", "row-$i", body(i))
                })
            }
            vault.getVaultRevision() to vault.listEntries(vaultFixture.folderId, null).associate { it.entryId to it.payloadJson }
        }
        ids.forEachIndexed { i, id -> check(org.json.JSONObject(before.getValue(id)).getJSONObject("unknown").getInt("x") == i) }
        var batch = 0
        val viewModel = model(object : PasswordEntryDao by dao {
            override suspend fun insertPasswordEntries(entries: List<PasswordEntry>): List<Long> {
                val inserted = dao.insertPasswordEntries(entries)
                if (++batch == 2) error("audit-second-batch")
                return inserted
            }
        })
        try {
            val error = runCatching { viewModel.refreshManagerProjection(vaultFixture.databaseId) }.exceptionOrNull()
            check(error?.message == "audit-second-batch")
            val partial = dao.getByMdbxDatabaseIdSync(vaultFixture.databaseId)
            check(partial.size == 100)
            Mdbx2NativeReadSessions.invalidate(vaultFixture.databaseId)
            viewModel.refreshManagerProjection(vaultFixture.databaseId)
            val after = dao.getByMdbxDatabaseIdSync(vaultFixture.databaseId)
            check(after.size == ids.size)
            val byId = after.associateBy { it.replicaGroupId }
            ids.forEachIndexed { i, id ->
                val row = byId.getValue(id)
                check(security.decryptData(row.password) == "pw-$i")
                val field = fields.getFieldsByEntryIdSync(row.id).single()
                check(field.isProtected && field.value == "v-$i")
                check(security.decryptData(database.passwordHistoryDao().getHistoryByEntryIdSync(row.id).single().password) == "old-$i")
            }
            viewModel.refreshManagerProjection(vaultFixture.databaseId)
            check(dao.getByMdbxDatabaseIdSync(vaultFixture.databaseId).toSet() == after.toSet())
            openVault(vaultFixture.file.path, vaultPassword, "verify").use { independent ->
                check(rev == independent.getVaultRevision())
                val payloads = independent.listEntries(vaultFixture.folderId, null).associate { it.entryId to it.payloadJson }
                check(payloads.size == ids.size)
                check(payloads == before)
            }
        } finally { viewModel.viewModelScope.cancel() }
    }

    @Test fun passwordAttachmentInsertFailureRollsBackAndRetries() = runBlocking<Unit> {
        verifyInterruptedAttachmentProjection(secureItem = false)
    }

    @Test fun secureItemAttachmentCancellationRollsBackAndRetries() = runBlocking<Unit> {
        verifyInterruptedAttachmentProjection(secureItem = true)
    }

    private suspend fun verifyInterruptedAttachmentProjection(secureItem: Boolean) {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val vault = if (secureItem) fixture(type = "note", payload = "{}") else fixture()
        val contents = mapOf(
            UUID.randomUUID().toString() to ByteArray(4096) { (it % 251).toByte() },
            UUID.randomUUID().toString() to byteArrayOf(1, 2, 3)
        )
        val renamedId = contents.keys.first()
        val mime = "application/octet-stream"
        openVault(vault.file.path, vaultPassword, "seed").use { writer ->
            writer.executeAttachmentBatch(UUID.randomUUID().toString(), contents.map { (id, bytes) ->
                MdbxAttachmentBatchCommand.Create(id, vault.folderId, vault.objectId, "$id.bin", mime, bytes)
            })
        }
        val dao = database.attachmentDao()
        val storage = AttachmentStorage(context)
        val keys = AttachmentKeyVault(security)
        val fixturePaths = mutableSetOf<String>()
        var beforeCommit: (suspend () -> Unit)? = null
        var afterInsert: (() -> Unit)? = null
        val model = model(attachments = object : AttachmentDao by dao {
            override suspend fun commitMdbxAttachmentProjection(block: suspend () -> Unit) {
                beforeCommit?.invoke()
                dao.commitMdbxAttachmentProjection(block)
            }
            override suspend fun insert(attachment: Attachment): Long {
                val path = requireNotNull(attachment.localPath)
                fixturePaths.add(path)
                assertTrue(storage.exists(path))
                val id = dao.insert(attachment)
                afterInsert?.invoke()
                return id
            }
        })
        suspend fun refresh() = model.refreshManagerProjection(vault.databaseId)
        suspend fun checkContents(rows: List<Attachment>) {
            assertEquals(contents.keys, rows.map { it.mdbxAttachmentId }.toSet())
            assertEquals(contents.size, rows.size)
            for (row in rows) {
                val cek = keys.unwrap(requireNotNull(row.wrappedCek))
                try {
                    storage.openDecryptedStream(requireNotNull(row.localPath), cek).use { input ->
                        assertArrayEquals(contents.getValue(requireNotNull(row.mdbxAttachmentId)), input.readBytes())
                    }
                } finally { cek.fill(0) }
            }
        }
        try {
            refresh()
            val owner = if (secureItem) database.secureItemDao().getByMdbxDatabaseIdSync(vault.databaseId).single().id
                else database.passwordEntryDao().getByMdbxDatabaseIdSync(vault.databaseId).single().id
            suspend fun rows() = if (secureItem) dao.getActiveBySecureItem(owner) else dao.getActiveByParent(owner)
            val previous = rows()
            checkContents(previous)
            val beforeFiles = storage.listAllBlobs().toSet()
            Mdbx2NativeReadSessions.invalidate(vault.databaseId)
            val revision = openVault(vault.file.path, vaultPassword, "peer").use { peer ->
                peer.renameAttachment(renamedId, "renamed.bin", mime)
                peer.getVaultRevision()
            }
            fun checkNative() {
                openVault(vault.file.path, vaultPassword, "verify").use { reader ->
                    assertEquals(revision, reader.getVaultRevision())
                    contents.forEach { (id, bytes) ->
                        assertArrayEquals(bytes, reader.readAttachmentContent(id, 8192uL))
                    }
                }
            }
            var inserted = 0
            val failure = if (secureItem) coroutineScope {
                val attempt = async {
                    val request = coroutineContext.job
                    afterInsert = { if (++inserted == 2) request.cancel() }
                    refresh()
                }
                runCatching { attempt.await() }.exceptionOrNull()
            } else {
                afterInsert = { if (++inserted == 2) error("synthetic attachment insert failure") }
                runCatching { refresh() }.exceptionOrNull()
            }
            afterInsert = null
            assertEquals(2, inserted)
            if (secureItem) assertTrue(failure is CancellationException)
            else assertEquals("synthetic attachment insert failure", failure?.message)
            assertEquals(previous, rows())
            assertEquals(beforeFiles, storage.listAllBlobs().toSet())
            checkContents(previous)
            checkNative()

            // Simulate an editor registering a deletion while the replacement blobs are prepared.
            val original = previous.first()
            val pending = original.copy(mdbxPendingAction = "delete", mdbxOperationId = UUID.randomUUID().toString())
            beforeCommit = { assertEquals(1, dao.update(pending)) }
            assertTrue(runCatching { refresh() }.exceptionOrNull() is IllegalStateException)
            beforeCommit = null
            assertEquals(pending, dao.getById(original.id))
            assertEquals(beforeFiles, storage.listAllBlobs().toSet())
            assertEquals(1, dao.update(original))

            refresh()
            val restored = rows()
            assertEquals("renamed.bin", restored.single { it.mdbxAttachmentId == renamedId }.fileName)
            checkContents(restored)
            val oldPaths = previous.map { requireNotNull(it.localPath) }
            val newPaths = restored.map { requireNotNull(it.localPath) }
            assertEquals(beforeFiles - oldPaths.toSet() + newPaths, storage.listAllBlobs().toSet())
            refresh()
            assertEquals(restored, rows())
            checkNative()
        } finally {
            model.viewModelScope.cancel()
            fixturePaths.forEach { storage.delete(it) }
        }
    }

    @Test fun sameRevisionSkipsChildrenAndOneNativeEditOnlyReadsOneLogin() = runBlocking<Unit> {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val payload = """{"password_plain":"initial","custom_fields":[{"title":"tag","value":"old"}]}"""
        val vault = fixture(payload = payload)
        val writer = openVault(vault.file.path, vaultPassword, "delta-fixture")
        try {
            repeat(2) {
                writer.executeWriteOperation(UUID.randomUUID().toString(), "seed", List(150) {
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), vault.folderId, "login", "Other", payload)
                })
            }
        } finally { writer.close() }
        val fields = database.customFieldDao()
        val reads = mutableListOf<Long>()
        val model = model(fields = object : CustomFieldDao by fields {
            override suspend fun getFieldsByEntryIds(entryIds: List<Long>): List<takagi.ru.monica.data.CustomField> {
                reads.addAll(entryIds)
                return fields.getFieldsByEntryIds(entryIds)
            }
        })
        val dao = database.passwordEntryDao()
        try {
            suspend fun refresh(): Long {
                reads.clear()
                return kotlin.system.measureTimeMillis { model.refreshManagerProjection(vault.databaseId) }
            }
            val first = refresh()
            assertEquals(301, reads.size)
            val original = dao.getByMdbxDatabaseIdSync(vault.databaseId).associateBy { it.replicaGroupId }
            val target = original.getValue(vault.objectId)
            val same = refresh()
            assertEquals(0, reads.size)
            Mdbx2NativeReadSessions.invalidate(vault.databaseId)
            replace(vault, payload = payload.replace("initial", "updated").replace("old", "new"))
            val one = refresh()
            assertEquals(listOf(target.id), reads)
            val current = dao.getByMdbxDatabaseIdSync(vault.databaseId).associateBy { it.replicaGroupId }
            assertEquals(original - vault.objectId, current - vault.objectId)
            assertEquals("updated", security.decryptData(current.getValue(vault.objectId).password))
            assertEquals("new", fields.getFieldsByEntryIdSync(target.id).single().value)
            dao.updatePasswordEntry(current.getValue(vault.objectId).copy(title = "Stale Room mirror"))
            val full = refresh()
            assertEquals(301, reads.size)
            assertEquals(target.title, dao.getPasswordEntryById(target.id)?.title)
            android.util.Log.i("P0Projection", "rows=301 first=$first same=$same one=$one roomChanged=$full")
            val field = fields.getFieldsByEntryIdSync(target.id).single()
            fields.update(field.copy(value = "local-only edit"))
            refresh()
            assertEquals(301, reads.size)
            assertEquals("new", fields.getFieldsByEntryIdSync(target.id).single().value)
            Mdbx2NativeReadSessions.updateForeground(false)
            Mdbx2NativeReadSessions.updateForeground(true)
            refresh()
            assertEquals(301, reads.size)
            Mdbx2NativeReadSessions.invalidate(vault.databaseId)
            val deleting = openVault(vault.file.path, vaultPassword, "delete-fixture")
            try {
                deleting.executeWriteOperation(UUID.randomUUID().toString(), "delete", listOf(
                    MdbxWriteCommand.DeleteEntry(vault.objectId, vault.folderId)))
            } finally { deleting.close() }
            refresh()
            assertTrue(reads.size >= 300)
            assertTrue(dao.getByMdbxDatabaseIdSync(vault.databaseId).none { it.id == target.id && !it.isDeleted })
        } finally { model.viewModelScope.cancel() }
    }

    @Test fun editAfterBatchCommitDoesNotBecomeTheBaselineForReuse() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val vault = fixture()
        val dao = database.passwordEntryDao()
        var inject = true
        val model = model(object : PasswordEntryDao by dao {
            override suspend fun commitLocalPasswordSave(block: suspend () -> Unit) {
                dao.commitLocalPasswordSave(block)
                if (inject) {
                    inject = false
                    val row = dao.getByMdbxDatabaseIdSync(vault.databaseId).single()
                    dao.updatePasswordEntry(row.copy(title = "Intervening local edit"))
                }
            }
        })
        try {
            model.refreshManagerProjection(vault.databaseId)
            assertEquals("Intervening local edit", dao.getByMdbxDatabaseIdSync(vault.databaseId).single().title)
            model.refreshManagerProjection(vault.databaseId)
            assertEquals("Native source record", dao.getByMdbxDatabaseIdSync(vault.databaseId).single().title)
        } finally { model.viewModelScope.cancel() }
    }

    @Test fun concurrentRefreshPreservesCiphertextAndReconcilesChildren() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val vault = fixture(payload = """{"password_plain":"same","custom_fields":[{"title":"Field","value":"one"}],
            "password_history":[{"password":"old","lastUsedAt":123}]}""")
        val ciphertext = security.encryptData("same")
        val dao = database.passwordEntryDao()
        val id = dao.insertPasswordEntry(PasswordEntry(title = "Old", website = "", username = "",
            password = ciphertext, mdbxDatabaseId = vault.databaseId, replicaGroupId = vault.objectId))
        val models = listOf(model(), model())
        try {
            models.map { async { it.refreshManagerProjection(vault.databaseId) } }.awaitAll()
            val projected = requireNotNull(dao.getPasswordEntryById(id))
            assertEquals("Native source record", projected.title)
            assertEquals(ciphertext, projected.password)
            assertNotNull(projected.mdbxNativeRef)
            val fields = database.customFieldDao()
            val history = database.passwordHistoryDao()
            val field = fields.getFieldsByEntryIdSync(id).single()
            val previous = history.getHistoryByEntryIdSync(id).single()
            assertEquals("one", field.value)
            assertEquals("old", security.decryptData(previous.password))
            models.first().refreshManagerProjection(vault.databaseId)
            assertEquals(field, fields.getFieldsByEntryIdSync(id).single())
            assertEquals(previous, history.getHistoryByEntryIdSync(id).single())
            assertTrue(runCatching { fields.replaceProjectedFields(id, emptyList(), emptyList()) }.isFailure)
            assertTrue(runCatching { history.replaceProjectedHistory(id, emptyList(), emptyList()) }.isFailure)
            assertEquals(field, fields.getFieldsByEntryIdSync(id).single())
            assertEquals(previous, history.getHistoryByEntryIdSync(id).single())

            Mdbx2NativeReadSessions.invalidate(vault.databaseId)
            replace(vault, type = "login", payload = """{"password_plain":"changed","custom_fields":[],"password_history":[]}""")
            models.last().refreshManagerProjection(vault.databaseId)
            assertEquals("changed", security.decryptData(requireNotNull(dao.getPasswordEntryById(id)).password))
            assertTrue(fields.getFieldsByEntryIdSync(id).isEmpty())
            assertTrue(history.getHistoryByEntryIdSync(id).isEmpty())
        } finally {
            models.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test fun mixedBatchKeepsChildrenOnTheirNativePasswordsAcrossRefreshes() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val vault = fixture()
        val dao = database.passwordEntryDao()
        val original = dao.insertPasswordEntry(PasswordEntry(title = "Old", website = "", username = "",
            password = security.encryptData("old"), mdbxDatabaseId = vault.databaseId, replicaGroupId = vault.objectId))
        val ids = List(3) { UUID.randomUUID().toString() }
        val writer = openVault(vault.file.path, vaultPassword, "mixed-batch")
        try {
            writer.executeWriteOperation(UUID.randomUUID().toString(), "seed", ids.map { id ->
                MdbxWriteCommand.CreateEntry(id, vault.folderId, "login", "Synthetic",
                    """{"password_plain":"$id","custom_fields":[{"title":"Field","value":"$id"}],
                        "password_history":[{"password":"old-$id","lastUsedAt":123}]}""")
            })
        } finally { writer.close() }
        val model = model()
        try {
            model.refreshManagerProjection(vault.databaseId)
            val rows = dao.getByMdbxDatabaseIdSync(vault.databaseId)
            assertEquals(4, rows.size)
            val existing = rows.single { it.replicaGroupId == vault.objectId }
            assertEquals(original, existing.id)
            assertEquals("native-secret", security.decryptData(existing.password))
            for (id in ids) {
                val row = rows.single { it.replicaGroupId == id }
                assertEquals(id, security.decryptData(row.password))
                assertEquals(id, database.customFieldDao().getFieldsByEntryIdSync(row.id).single().value)
                val history = database.passwordHistoryDao().getHistoryByEntryIdSync(row.id).single()
                assertEquals("old-$id", security.decryptData(history.password))
            }
            model.refreshManagerProjection(vault.databaseId)
            assertEquals(rows.sortedBy { it.id }, dao.getByMdbxDatabaseIdSync(vault.databaseId).sortedBy { it.id })
        } finally { model.viewModelScope.cancel() }
    }

    @Test fun editorInsertAfterProjectionScanSurvivesBatchCommit() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val vault = fixture()
        val dao = database.passwordEntryDao()
        val saved = PasswordEntry(
            title = "Saved by editor", website = "", username = "",
            password = security.encryptData("editor"), mdbxDatabaseId = vault.databaseId,
            replicaGroupId = vault.objectId
        )
        var savedId = 0L
        val model = model(object : PasswordEntryDao by dao {
            override suspend fun commitLocalPasswordSave(block: suspend () -> Unit) {
                // Place the competing write deterministically between the scan and the transaction.
                savedId = dao.insertPasswordEntry(saved)
                dao.commitLocalPasswordSave(block)
            }
        })
        try {
            val result = runCatching { model.refreshManagerProjection(vault.databaseId) }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            assertTrue(savedId > 0)
            assertEquals(saved.copy(id = savedId), dao.getByMdbxDatabaseIdSync(vault.databaseId).single())
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test fun lockingAfterInsertRollsBackTheProjectionBeforeCommit() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val vault = fixture()
        val dao = database.passwordEntryDao()
        var inserted = false
        val model = model(object : PasswordEntryDao by dao {
            override suspend fun insertPasswordEntries(entries: List<PasswordEntry>): List<Long> {
                val ids = dao.insertPasswordEntries(entries)
                inserted = ids.isNotEmpty()
                SessionManager.markLocked()
                return ids
            }
        })
        try {
            val result = runCatching { model.refreshManagerProjection(vault.databaseId) }
            assertTrue(inserted)
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            assertTrue(dao.getByMdbxDatabaseIdSync(vault.databaseId).isEmpty())
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test fun projectionEncryptsEachValueIndependentlyAndRejectsRevocation() {
        SessionManager.markUnlocked()
        val generation = SecurityManager.dataReadGeneration.value
        val values = List(100) { if (it % 2 == 0) "重复 🔐" else "" }
        val encrypted = security.encryptProjectionPasswords(values, generation)
        assertTrue(encrypted.all { it.startsWith("MDK|") })
        assertEquals(values.size, encrypted.toSet().size)
        assertEquals(values, encrypted.map(security::decryptData))
        assertThrows(IllegalArgumentException::class.java) {
            security.encryptProjectionPasswords(values + "overflow", generation)
        }
        val revokeOnLastRead = object : AbstractList<String>() {
            override val size = 2
            override fun get(index: Int): String {
                if (index == lastIndex) SessionManager.markLocked()
                return values[index]
            }
        }
        assertThrows(IllegalStateException::class.java) {
            security.encryptProjectionPasswords(revokeOnLastRead, generation)
        }
        assertThrows(IllegalStateException::class.java) {
            security.encryptProjectionPasswords(values, generation)
        }
    }

    @Test fun invalidCiphertextAndRevokedGenerationCannotPassComparison() {
        SessionManager.markUnlocked()
        val generation = SecurityManager.dataReadGeneration.value
        val encrypted = security.encryptData("same")
        val pairs = listOf("  $encrypted " to "same", encrypted to "changed", "plain" to "plain")
        assertArrayEquals(booleanArrayOf(true, false, true), security.matchesStoredPasswords(pairs, generation))
        assertTrue(runCatching { security.matchesStoredPasswords(listOf("MDK|invalid" to "same"), generation) }.isFailure)
        SessionManager.markLocked()
        assertTrue(runCatching { security.matchesStoredPasswords(pairs, generation) }.isFailure)
    }
}

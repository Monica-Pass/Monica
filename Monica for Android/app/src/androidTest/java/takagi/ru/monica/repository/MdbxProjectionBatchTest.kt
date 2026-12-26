package takagi.ru.monica.repository

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordEntryDao
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.MdbxViewModel
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault
import java.util.UUID

class MdbxProjectionBatchTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    private fun model(passwords: PasswordEntryDao = database.passwordEntryDao()) = MdbxViewModel(
        context.applicationContext as android.app.Application, database.localMdbxDatabaseDao(),
        database.mdbxRemoteSourceDao(), passwords, database.secureItemDao(),
        database.passkeyDao(), database.attachmentDao(), database.customFieldDao(), security, backgroundOnly = true
    )

    @After fun lock() {
        Mdbx2NativeReadSessions.updateForeground(false)
        SessionManager.markLocked()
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

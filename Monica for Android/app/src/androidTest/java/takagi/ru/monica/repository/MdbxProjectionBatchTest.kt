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
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.MdbxViewModel

class MdbxProjectionBatchTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true
    private fun model() = MdbxViewModel(
        context.applicationContext as android.app.Application, database.localMdbxDatabaseDao(),
        database.mdbxRemoteSourceDao(), database.passwordEntryDao(), database.secureItemDao(),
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

package takagi.ru.monica.viewmodel

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import uniffi.mdbx_ffi.*
import java.util.UUID

class MdbxListTransferTest {
    private fun model(f: TransferFixture) = PasswordViewModel(f.passwords, f.security, f.secureItems,
        context = f.context, strings = AppLocaleStringResolver(f.context))

    @Test fun passwordListMovesLocalToNativeAndBackThroughVerifiedCopies() = runBlocking {
        val f = TransferFixture(); val vm = model(f)
        try {
            val target = f.mdbx()
            val source = f.passwords.insertPasswordEntry(PasswordEntry(title = f.prefix, website = "", username = "synthetic",
                password = f.security.encryptData("synthetic secret")))
            vm.movePasswordsToMdbxFoldersAwait(target.databaseId, mapOf(source to null))
            assertTrue(f.db.passwordEntryDao().getPasswordEntryById(source)!!.isDeleted)
            val native = f.importedPasswords(target).single()
            assertNotEquals(source, native.id)
            assertEquals("synthetic secret", f.security.decryptData(native.password))
            vm.moveMdbxPasswordsToMonicaCategoryAwait(listOf(native), null)
            assertTrue(DatabaseManagerRepository(f.context).mdbx.nativeBrowser(target.databaseId).objects.isEmpty())
            assertEquals(1, f.importedPasswords(ImportDestination.Local).count { !it.isDeleted })
        } finally { vm.viewModelScope.cancel(); f.close() }
    }

    @Test fun secureNativeCopyPreservesUnknownNestedFieldsAndDoesNotDeleteSource() = runBlocking {
        val f = TransferFixture(); val vm = model(f)
        try {
            val from = f.mdbx(); val to = f.mdbx()
            val id = f.secureItems.insertItem(SecureItem(itemType = ItemType.NOTE, title = f.prefix,
                itemData = "{\"content\":\"original\"}", mdbxDatabaseId = from.databaseId))
            val path = f.db.localMdbxDatabaseDao().getDatabaseById(from.databaseId)!!.filePath
            openVault(path, "Synthetic transfer fixture password", "list-independent-peer").use { vault ->
                val native = readMdbxNativeBrowser(vault).objects.values.single()
                val p = kotlinx.serialization.json.Json.parseToJsonElement(readMdbxNativeObject(vault, native.id).payload)
                    as kotlinx.serialization.json.JsonObject
                val payload = kotlinx.serialization.json.JsonObject(p + ("future" to
                    kotlinx.serialization.json.Json.parseToJsonElement("""{"n":900719925474099312345,"empty":null}"""))).toString()
                vault.executeWriteOperation(UUID.randomUUID().toString(), "peer-fields", listOf(
                    MdbxWriteCommand.UpdateEntry(native.id, native.collectionId, "note", f.prefix, payload)))
            }
            Mdbx2NativeReadSessions.clear()
            val source = f.db.secureItemDao().getItemById(id)!!
            val result = vm.copySecureItemsToMdbxBatch(listOf(source), to.databaseId, null)
            assertEquals(1, result.successCount); assertEquals(0, result.failedCount)
            val repo = DatabaseManagerRepository(f.context)
            val copied = repo.mdbx.nativeBrowser(to.databaseId).objects.values.single()
            assertTrue(repo.mdbx.nativeObject(to.databaseId, copied.id).payload.contains("900719925474099312345"))
            assertEquals(1, repo.mdbx.nativeBrowser(from.databaseId).objects.size)
            assertEquals(1, f.db.secureItemDao().getAllItemsIncludingArchived().first()
                .count { it.mdbxDatabaseId == to.databaseId && !it.isDeleted })
        } finally { vm.viewModelScope.cancel(); f.close() }
    }

    @Test fun failedDestinationNeverQueuesBitwardenSourceDeletion() = runBlocking {
        val f = TransferFixture(); val vm = model(f)
        try {
            val source = f.bitwarden(); val target = f.mdbx()
            val id = f.db.secureItemDao().insertItem(SecureItem(itemType = ItemType.NOTE, title = f.prefix,
                itemData = "{\"content\":\"retained\"}", bitwardenVaultId = source.databaseId, bitwardenCipherId = "synthetic-cipher"))
            val db = f.db.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!
            f.db.localMdbxDatabaseDao().updateDatabase(db.copy(filePath = db.filePath + ".missing"))
            try {
                val result = vm.moveSecureItemsToMdbxBatch(listOf(f.db.secureItemDao().getItemById(id)!!), target.databaseId, null)
                assertEquals(0, result.successCount); assertEquals(1, result.failedCount)
                assertFalse(f.db.secureItemDao().getItemById(id)!!.isDeleted)
                val count = f.db.openHelper.readableDatabase.query("SELECT count(*) FROM bitwarden_pending_operations WHERE vault_id = ? AND operation_type = 'DELETE'", arrayOf(source.databaseId)).use {
                    it.moveToFirst(); it.getInt(0)
                }
                assertEquals(0, count)
            } finally { f.db.localMdbxDatabaseDao().updateDatabase(db) }
        } finally { vm.viewModelScope.cancel(); f.close() }
    }
}

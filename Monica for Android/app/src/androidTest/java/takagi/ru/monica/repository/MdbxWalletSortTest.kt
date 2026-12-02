package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*

class MdbxWalletSortTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true

    @Test fun reorderPreservesDocumentBodyAndProjectsOnlyOrder() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val body = buildJsonObject {
            put("kind", "document")
            put("item_data", "{\"issuer\":\"synthetic\"}")
            put("extensions", Json.parseToJsonElement("[null,900719925474099312345]"))
        }
        val f = fixture(type = "document-ref", payload = body.toString())
        val dao = database.secureItemDao()
        val original = SecureItem(itemType = ItemType.DOCUMENT, title = "cached title", itemData = "opaque cached body",
            replicaGroupId = f.objectId, mdbxDatabaseId = f.databaseId)
        val id = dao.insertItem(original)
        val row = requireNotNull(dao.getItemById(id))
        val repository = SecureItemRepository(dao, MdbxRepositoryFactory.create(context, database, security))
        fun stored() = openVault(f.file.path, vaultPassword, "order-test").use { vault ->
            val detail = readMdbxNativeObject(vault, f.objectId)
            Json.parseToJsonElement(detail.payload).jsonObject to vault.diagnosticsSummary().commitCount
        }
        try {
            val initial = stored()
            repository.updateSortOrders(listOf(id to 3))
            assertEquals(JsonObject(body + ("sort_order" to JsonPrimitive(3))), stored().first)
            assertEquals(initial.second + 1uL, stored().second)
            assertEquals(row.copy(sortOrder = 3), dao.getItemById(id))
            repository.updateSortOrders(listOf(id to 3))
            assertEquals(initial.second + 1uL, stored().second)
            val sql = database.openHelper.writableDatabase
            sql.execSQL("CREATE TRIGGER wallet_order_projection_fail BEFORE UPDATE OF sortOrder ON secure_items BEGIN SELECT RAISE(ABORT, 'fixture'); END")
            try {
                assertTrue(runCatching { repository.updateSortOrders(listOf(id to 4)) }.isFailure)
            } finally {
                sql.execSQL("DROP TRIGGER wallet_order_projection_fail")
            }
            assertEquals(4, stored().first.getValue("sort_order").jsonPrimitive.int)
            assertEquals(3, dao.getItemById(id)?.sortOrder)
            val peerBody = JsonObject(body + mapOf("sort_order" to JsonPrimitive(7), "peer" to JsonPrimitive("kept")))
            replace(f, "document-ref", peerBody.toString())
            val peerCommitCount = stored().second
            assertTrue(runCatching { repository.updateSortOrders(listOf(id to 4)) }.isFailure)
            assertEquals(peerBody to peerCommitCount, stored())
            assertEquals(row.copy(sortOrder = 7), dao.getItemById(id))
            assertNull(MdbxOperationJournal(context, security).read(f.databaseId))
            SessionManager.markLocked()
            assertTrue(runCatching { repository.updateSortOrders(listOf(id to 1)) }.isFailure)
            assertEquals(7, dao.getItemById(id)?.sortOrder)
            assertEquals(peerCommitCount, stored().second)
        } finally {
            Mdbx2NativeReadSessions.updateForeground(false)
            SessionManager.markLocked()
        }
    }
}

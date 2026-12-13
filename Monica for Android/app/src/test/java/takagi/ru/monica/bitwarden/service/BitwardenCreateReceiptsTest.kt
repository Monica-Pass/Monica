package takagi.ru.monica.bitwarden.service

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.SecureItemBitwardenTransitionResolver
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem

class BitwardenCreateReceiptsTest {
    private val note = SecureItem(id = 9, title = "note", itemData = "content", itemType = ItemType.NOTE, bitwardenVaultId = 42)

    @Test fun lateReceiptKeepsNewerEditAndNeverRebindsMovedOrDeletedRow() {
        val changed = note.copy(notes = "new", bitwardenFolderId = "folder")
        val result = BitwardenCreateReceipts.acknowledge(note, changed, "remote", "rev", true)
        assertEquals("new", result.notes)
        assertEquals("folder", result.bitwardenFolderId)
        assertTrue(result.bitwardenLocalModified)
        assertEquals("PENDING", result.syncStatus)
        assertEquals("SYNCED", BitwardenCreateReceipts.acknowledge(note, note, "remote", "rev", true).syncStatus)
        assertEquals("FAILED", BitwardenCreateReceipts.acknowledge(note, note, "remote", "rev", false).syncStatus)
        for (moved in listOf(note.copy(bitwardenVaultId = 43), note.copy(isDeleted = true), note.copy(bitwardenCipherId = "another"))) {
            assertThrows(Exception::class.java) { BitwardenCreateReceipts.acknowledge(note, moved, "remote", "rev", true) }
        }
    }

    @Test fun encryptedRequestMatchesReorderedServerReplyButNotDifferentContents() {
        fun digest(json: String, account: String = "a") = BitwardenCreateReceipts.fingerprint(account, Json.parseToJsonElement(json).jsonObject)
        val request = """{"type":2,"name":"encrypted","notes":"old","secureNote":{"type":0}}"""
        val expected = digest(request)
        assertEquals(expected, digest("""{"Id":"server","RevisionDate":"rev","SecureNote":{"Type":0},"Notes":"old","Name":"encrypted","Type":2,"Fields":[]}"""))
        assertNotEquals(expected, digest(request, "b"))
        assertNotEquals(expected, digest(request.replace("old", "new")))
        assertNotEquals(expected, digest(request.replace("encrypted", "copy")))
    }

    @Test fun planningMoveDoesNotEnqueueDeleteUntilDestinationIsVerified() = runBlocking<Unit> {
        for (type in listOf(ItemType.NOTE, ItemType.TOTP, ItemType.BANK_CARD, ItemType.DOCUMENT)) {
            val source = note.copy(itemType = type, bitwardenCipherId = "remote")
            var queued = 0
            suspend fun plan(target: Long?) = requireNotNull(SecureItemBitwardenTransitionResolver.resolve(
                "test", source, target, null, false) { vault, cipher, row ->
                assertEquals(42L, vault); assertEquals("remote", cipher); assertEquals(9L, row)
                queued++
                Result.success(Unit)
            })
            plan(null) // failed target save
            plan(42).finishAfterSave()
            assertEquals(0, queued)
            val move = plan(null)
            assertEquals(0, queued)
            move.finishAfterSave()
            assertEquals(1, queued)
        }
    }

    @Test fun unrelatedCorruptRowsAreIsolatedOnlyForCreationReadback() {
        val snapshot = Json.parseToJsonElement("""{"profile":{"id":"a"},"ciphers":[],"folders":[{"id":"f","name":null}],"sends":[{"id":"s"}]}""").jsonObject
        assertTrue(BitwardenCipherDocument.decodeCreateReadback(snapshot).ciphers.isEmpty())
        assertThrows(Exception::class.java) { BitwardenCipherDocument.decodeSync(snapshot) }
        for (bad in listOf("""[{"id":"c"}]""", """[{"id":"c","type":1},{"id":"c","type":1}]""")) {
            val document = JsonObject(snapshot + ("ciphers" to Json.parseToJsonElement(bad)))
            assertThrows(Exception::class.java) { BitwardenCipherDocument.decodeCreateReadback(document) }
        }
    }
}

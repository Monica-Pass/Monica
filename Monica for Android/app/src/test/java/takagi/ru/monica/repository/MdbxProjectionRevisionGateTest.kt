package takagi.ru.monica.repository

import org.junit.Assert.*
import org.junit.Test

class MdbxProjectionRevisionGateTest {
    private val revision = MdbxProjectionRevisionGate.Revision("source", "vault",
        MdbxPasswordGroupIndex.Epoch(1, 2, 3), mapOf("branch" to "head"))
    private val stamp = MdbxProjectionRevisionGate.RoomStamp(1, 1, 1)
    private val checkpoint = MdbxProjectionRevisionGate.Checkpoint(revision, stamp, emptyMap(), emptySet())

    @Test fun onlySuccessfulReconciliationCanRearmAConsumedCheckpoint() {
        val gate = MdbxProjectionRevisionGate()
        assertNull(gate.take(7))
        gate.complete(7, checkpoint)
        assertNull(gate.take(8))
        assertEquals(checkpoint, gate.take(7))
        assertNull(gate.take(7))
        assertNotEquals(stamp, stamp.copy(localWrites = 2))
        assertNotEquals(stamp, stamp.copy(externalWrites = 2))
        assertNotEquals(stamp, stamp.copy(connection = 2))
        gate.complete(7, checkpoint)
        gate.clear()
        assertNull(gate.take(7))
    }

    @Test fun rewrittenDuplicateAliasesCannotSeedDelta() {
        fun login(id: String, payload: String): MdbxStoredVaultEntry {
            val ref = MdbxNativeReference(7, "vault", id, "folder", "login", 1, "head")
            return MdbxStoredVaultEntry(id, "login", "", payload, false, "folder", ref.encode())
        }
        val ids = mapOf("a" to 1L, "b" to 2L)
        val collision = """{"monica_entry_id":"shared"}"""
        val rewritten = listOf(login("a", collision), login("b", collision))
        assertNull(MdbxProjectionRevisionGate.logins(emptyMap(), rewritten, ids))

        val native = listOf(login("a", "{}"), login("b", """{"monica_entry_id":" b "}"""))
        assertEquals(2, MdbxProjectionRevisionGate.logins(emptyMap(), native, ids)?.size)
    }

    @Test fun mixedDeletedAmbiguousOrIncompleteRowsCannotSeedDelta() {
        val ref = MdbxNativeReference(7, "vault", "object", "folder", "login", 1, "head")
        val row = MdbxStoredVaultEntry("alias", "login", "", "{}", false, "folder", ref.encode())
        val ids = mapOf("alias" to 1L, "object" to 1L)
        fun index(vararg rows: MdbxStoredVaultEntry) = MdbxProjectionRevisionGate.logins(emptyMap(), rows.toList(), ids)
        assertEquals(1L, index(row)?.get("object")?.roomId)
        assertNull(index(row, row))
        assertNull(index(row.copy(deleted = true)))
        assertNull(index(row.copy(entryType = "note")))
        assertNull(index(row.copy(nativeRef = null)))
        assertNull(index(row.copy(entryId = "missing")))
        assertNull(index(row.copy(nativeRef = ref.copy(schema = 2).encode())))
    }
}

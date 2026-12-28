package takagi.ru.monica.repository

import androidx.room.withTransaction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import takagi.ru.monica.data.PasswordDatabase

/** Only non-secret identities survive a refresh. A failed attempt consumes its checkpoint. */
internal class MdbxProjectionRevisionGate {
    data class Revision(
        val source: String,
        val vault: String,
        val epoch: MdbxPasswordGroupIndex.Epoch,
        val heads: Map<String, String>,
    )
    data class RoomStamp(
        val connection: Long, val localWrites: Long, val externalWrites: Long,
        val insertedPasswordId: Long? = null,
    ) {
        fun singleInsertSince(previous: RoomStamp): Long? = insertedPasswordId?.takeIf {
            connection == previous.connection && externalWrites == previous.externalWrites &&
                localWrites == previous.localWrites + 1
        }
    }
    data class Login(val alias: String, val collection: String, val revision: String, val roomId: Long)
    data class Checkpoint(
        val revision: Revision,
        val room: RoomStamp,
        val logins: Map<String, Login>,
        val folders: Set<String>,
    )

    private val completed = LinkedHashMap<Long, Checkpoint>()

    @Synchronized fun clear() = completed.clear()

    @Synchronized fun take(databaseId: Long): Checkpoint? = completed.remove(databaseId)

    @Synchronized fun complete(databaseId: Long, checkpoint: Checkpoint) {
        completed[databaseId] = checkpoint
        while (completed.size > 4) completed.remove(completed.keys.first())
    }

    companion object {
        fun logins(
            carried: Map<String, Login>,
            entries: List<MdbxStoredVaultEntry>,
            roomIds: Map<String, Long>,
        ): Map<String, Login>? {
            if (entries.size + carried.size !in 1..MdbxPasswordGroupIndex.MAX_OBJECTS) return null
            val result = carried.toMutableMap()
            val ids = carried.values.mapTo(hashSetOf()) { it.roomId }
            for (entry in entries) {
                if (entry.deleted || entry.entryType != "login") return null
                val ref = MdbxNativeReference.decode(entry.nativeRef) ?: return null
                // Full reads replace colliding aliases with native IDs. A delta cannot
                // detect another object reusing the original alias after that rewrite.
                if (entry.entryId == ref.objectId) {
                    val payload = runCatching { Json.parseToJsonElement(entry.payloadJson).jsonObject }.getOrNull()
                        ?: return null
                    payload["monica_entry_id"]?.let { alias ->
                        if (alias !is JsonPrimitive || !alias.isString) return null
                        val originalId = alias.content.trim()
                        if (originalId.isNotEmpty() && originalId != entry.entryId) return null
                    }
                }
                val id = roomIds[entry.entryId] ?: return null
                if (ref.schema != 1 || ref.type != "login" || ref.objectId in result ||
                    roomIds[ref.objectId] != id || !ids.add(id)) return null
                result[ref.objectId] = Login(entry.entryId, ref.collectionId, ref.revision, id)
            }
            return result
        }

        // total_changes() also counts Room's own invalidation bookkeeping after a commit.
        // Track just the projected tables on this writer. The counter rolls back with edits,
        // a new connection gets a new identity, and data_version covers other writers.
        suspend fun stamp(database: PasswordDatabase): RoomStamp = database.withTransaction {
            val writer = database.openHelper.writableDatabase
            fun scalar(sql: String) = writer.query(sql).use { cursor ->
                check(cursor.moveToFirst())
                cursor.getLong(0)
            }
            if (scalar("SELECT COUNT(*) FROM sqlite_temp_master WHERE name='mdbx_projection_clock'") == 0L) {
                writer.execSQL("CREATE TEMP TABLE mdbx_projection_clock (identity INTEGER, edits INTEGER, inserted_id INTEGER)")
                writer.execSQL("INSERT INTO mdbx_projection_clock VALUES (random(), 0, NULL)")
                for (table in listOf("password_entries", "custom_fields", "password_history_entries")) {
                    for (operation in listOf("INSERT", "UPDATE", "DELETE")) {
                        val inserted = if (table == "password_entries" && operation == "INSERT") "NEW.id" else "NULL"
                        writer.execSQL(
                            "CREATE TEMP TRIGGER mdbx_${table}_$operation AFTER $operation ON main.$table " +
                                "BEGIN UPDATE mdbx_projection_clock SET edits = edits + 1, inserted_id = $inserted; END"
                        )
                    }
                }
            }
            val version = scalar("PRAGMA data_version")
            writer.query("SELECT identity, edits, inserted_id FROM mdbx_projection_clock").use { cursor ->
                check(cursor.moveToFirst())
                RoomStamp(cursor.getLong(0), cursor.getLong(1), version,
                    if (cursor.isNull(2)) null else cursor.getLong(2))
            }
        }
    }
}

package takagi.ru.monica.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.security.SessionManager
import java.util.UUID

/** Uses the frozen schema emitted by the real 86 build, not the current create-table code. */
class MdbxSchema88MigrationTest {
    private inline fun <T : androidx.room.RoomDatabase, R> T.use(block: (T) -> R): R = try { block(this) } finally { close() }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val oldIdentity = "f1cc89b0bd71d086b7a81d230b3fe1b7"
    private val identity86 = "8168bf211998eaffafc08075db85265d"

    private fun fixture(name: String, version: Int = 86) {
        val path = context.getDatabasePath(name)
        path.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { sql ->
            val ddl = instrumentation.context.assets.open("compat/schema86.sql").bufferedReader().use { it.readText() }
            ddl.lineSequence().filterNot { it.startsWith("--") }.joinToString("\n").split(';')
                .map(String::trim).filter(String::isNotEmpty).forEach(sql::execSQL)
            val tables = sql.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' ORDER BY name", null).use {
                buildList { while (it.moveToNext()) add(it.getString(0)) }
            }
            // Every legacy table gets a row, including unknown encrypted fields and provider metadata.
            for (table in tables) {
                val row = ContentValues()
                sql.rawQuery("PRAGMA table_info(`$table`)", null).use { columns ->
                    while (columns.moveToNext()) {
                        val column = columns.getString(1)
                        val type = columns.getString(2)
                        if (columns.getInt(3) == 0 && columns.getInt(5) == 0) row.putNull(column)
                        else if (type == "INTEGER") row.put(column, 1L)
                        else row.put(column, "synthetic-preserved-$column")
                    }
                }
                if (table == "timeline_events") {
                    row.put("id", "synthetic-event")
                    row.put("sealedDetails", "opaque-existing-encrypted-material")
                }
                if (table == "timeline_targets") row.put("eventId", "synthetic-event")
                sql.insertOrThrow(table, null, row)
            }
            if (version >= 87) {
                listOf("password_entries", "secure_items", "passkeys").forEach { table ->
                    sql.execSQL("ALTER TABLE $table ADD COLUMN mdbx_native_ref TEXT DEFAULT NULL")
                    sql.execSQL("UPDATE $table SET mdbx_native_ref='opaque-existing-native-reference'")
                }
            }
            if (version >= 88) {
                listOf("mdbx_attachment_id", "mdbx_operation_id", "mdbx_pending_action").forEach {
                    sql.execSQL("ALTER TABLE attachments ADD COLUMN $it TEXT DEFAULT NULL")
                }
            }
            if (version >= 89) {
                sql.execSQL("CREATE TABLE passkey_transfer_states (operation_id TEXT NOT NULL PRIMARY KEY, request_key TEXT NOT NULL, target_database_id INTEGER NOT NULL, completed INTEGER NOT NULL, encrypted_intent TEXT NOT NULL)")
                sql.execSQL("CREATE UNIQUE INDEX index_passkey_transfer_states_request_key ON passkey_transfer_states(request_key)")
            }
            sql.version = version
        }
    }

    private fun rows(sql: SQLiteDatabase, columns: Map<String, List<String>>? = null): Map<String, List<List<String?>>> {
        val names = sql.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name != 'room_master_table' ORDER BY name", null).use {
            buildList { while (it.moveToNext()) add(it.getString(0)) }
        }
        return names.filter { columns == null || it in columns }.associateWith { table ->
            sql.rawQuery("SELECT ${columns?.get(table)?.joinToString(",") { "`$it`" } ?: "*"} FROM `$table` ORDER BY rowid", null).use { cursor ->
                buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).map { column ->
                    when (cursor.getType(column)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_BLOB -> android.util.Base64.encodeToString(cursor.getBlob(column), android.util.Base64.NO_WRAP)
                        else -> "${cursor.getType(column)}:${cursor.getString(column)}"
                    }
                }) }
            }
        }
    }

    private fun raw(name: String) = SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE)
    private fun current(name: String, migration: Boolean = true) = Room.databaseBuilder(context, PasswordDatabase::class.java, name)
        .apply { if (migration) addMigrations(PasswordDatabase.MIGRATION_85_87, PasswordDatabase.MIGRATION_86_87, PasswordDatabase.MIGRATION_87_88, PasswordDatabase.MIGRATION_88_89, PasswordDatabase.MIGRATION_89_90) }.build()
    private fun columns(sql: SQLiteDatabase) = rows(sql).keys.associateWith { table ->
        sql.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor -> buildList { while(cursor.moveToNext()) add(cursor.getString(1)) } }
    }
    private suspend fun migrate(version: Int) {
        val name = "mdbx-schema88-$version-${UUID.randomUUID()}"
        try {
            fixture(name, version)
            val before = raw(name).use { rows(it) }
            val legacyColumns = raw(name).use(::columns)
            assertTrue(before.size >= 30)
            current(name).use { db ->
                val sql = db.openHelper.writableDatabase
                assertEquals(90, sql.version)
                sql.query("SELECT COUNT(*) FROM passkey_transfer_states").use { assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(0)) }
                for (table in listOf("password_entries", "secure_items", "passkeys")) {
                    sql.query("SELECT mdbx_native_ref FROM $table").use {
                        assertTrue(it.moveToFirst())
                        if (version >= 87) assertEquals("opaque-existing-native-reference", it.getString(0)) else assertTrue(it.isNull(0))
                    }
                }
                sql.query("SELECT mdbx_attachment_id,mdbx_operation_id,mdbx_pending_action FROM attachments").use {
                    assertTrue(it.moveToFirst()); (0..2).forEach { column -> assertTrue(it.isNull(column)) }
                }
            }
            assertEquals(before, raw(name).use { rows(it, legacyColumns) })
            val inserted = current(name).use { db -> db.passwordEntryDao().insertPasswordEntry(
                PasswordEntry(title="new88",username="synthetic",password="opaque-new",website="",mdbxNativeRef="opaque-reference")) }
            current(name).use { db ->
                val row = requireNotNull(db.passwordEntryDao().getPasswordEntryById(inserted))
                assertEquals("opaque-new",row.password); assertEquals("opaque-reference",row.mdbxNativeRef)
            }
        } finally { context.deleteDatabase(name) }
    }
    @Test fun schema85PreservesEveryLegacyColumn() = runBlocking { migrate(85) }
    @Test fun schema86PreservesEveryLegacyColumn() = runBlocking { migrate(86) }
    @Test fun schema87PreservesNativeReferences() = runBlocking { migrate(87) }
    @Test fun schema89PreservesEveryLegacyColumn() = runBlocking { migrate(89) }
    @Test fun schema88PreservesEveryLegacyColumn() = runBlocking { migrate(88) }
    @Test fun missingMigrationKeepsOriginal() {
        val name="mdbx-schema88-no-migration-${UUID.randomUUID()}"
        try {
            fixture(name,86); val before=raw(name).use { rows(it) }
            current(name,false).use { assertTrue(runCatching { it.openHelper.writableDatabase }.isFailure) }
            raw(name).use { assertEquals(86,it.version); assertEquals(before,rows(it)) }
        } finally { context.deleteDatabase(name) }
    }
    @Test fun failedValidationRollsBackDdlAndOriginalValues() {
        val name="mdbx-schema88-invalid-${UUID.randomUUID()}"
        try {
            fixture(name,85)
            raw(name).use { it.execSQL("ALTER TABLE password_entries RENAME COLUMN title TO unexpected_title") }
            val before=raw(name).use { rows(it) }; val originalColumns=raw(name).use(::columns)
            current(name).use { assertTrue(runCatching { it.openHelper.writableDatabase }.isFailure) }
            raw(name).use { assertEquals(85,it.version); assertEquals(before,rows(it));assertEquals(originalColumns,columns(it)) }
        } finally { context.deleteDatabase(name) }
    }
    @Test fun futureSchemaRefusesDestructiveDowngrade() {
        val name="mdbx-schema88-future-${UUID.randomUUID()}"
        try {
            fixture(name,91); val before=raw(name).use { rows(it) }
            current(name).use { assertTrue(runCatching { it.openHelper.writableDatabase }.isFailure) }
            raw(name).use { assertEquals(91,it.version); assertEquals(before,rows(it)) }
        } finally { context.deleteDatabase(name) }
    }
}

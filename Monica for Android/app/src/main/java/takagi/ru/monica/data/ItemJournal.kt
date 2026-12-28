package takagi.ru.monica.data

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase

/** Per-database metadata only. Never copy a title, account, credential, OTP or payload into history. */
internal object ItemJournal {
    data class Change(val family: String, val id: Long, val action: String, val time: Long, val sequence: Long)

    val passwordCallback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            prepare(db)
            observe(db, "passkeys", "passkey", "trashedAt IS NOT NULL",
                "rp_name user_name user_display_name notes bound_password_id category_id")
            observe(db, "secure_items", "secure", "isDeleted",
                "title itemData notes categoryId imagePaths isArchived isFavorite")
            observe(db, "password_entries", "password", "isDeleted",
                "title username notes website password categoryId isArchived isFavorite ssh_key_data wifi_metadata",
                "NEW.loginType NOT IN ('PASSWORD','SSO')")
        }
    }

    val steamCallback = object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            prepare(db)
            observe(db, "steam_accounts", "steam", "trashedAt IS NOT NULL",
                "accountName displayName categoryId sharedSecret identitySecret")
        }
    }

    private fun prepare(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS item_activity (
            seq INTEGER PRIMARY KEY AUTOINCREMENT, family TEXT NOT NULL, owner INTEGER NOT NULL,
            action TEXT NOT NULL, stamp INTEGER NOT NULL)""")
        db.execSQL("CREATE INDEX IF NOT EXISTS item_activity_owner ON item_activity(family, owner)")
    }

    private fun observe(db: SupportSQLiteDatabase, table: String, family: String, deleted: String,
                        fields: String, include: String = "1") {
        val edit = fields.split(' ').joinToString(" OR ") { "OLD.$it IS NOT NEW.$it" }
        val changed = "(OLD.$deleted) != (NEW.$deleted)"
        // A replacement import may reuse a primary key. Never inherit the previous item's activity.
        for ((event, row) in listOf("INSERT" to "NEW", "DELETE" to "OLD")) {
            db.execSQL("""CREATE TRIGGER IF NOT EXISTS activity_${family}_$event AFTER $event ON $table
                BEGIN DELETE FROM item_activity WHERE family='$family' AND owner=$row.id; END""")
        }
        db.execSQL("""CREATE TRIGGER IF NOT EXISTS activity_${family}_update AFTER UPDATE ON $table
            WHEN ($include) AND ($changed OR (NOT (NEW.$deleted) AND ($edit)))
            BEGIN INSERT INTO item_activity(family,owner,action,stamp)
            VALUES('$family',NEW.id,CASE WHEN NEW.$deleted THEN 'DELETE' WHEN OLD.$deleted THEN 'RESTORE' ELSE 'EDIT' END,
                CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)); END""")
        if (family == "passkey" || family == "steam") {
            db.execSQL("""CREATE TRIGGER IF NOT EXISTS protect_${family}_archive BEFORE INSERT ON $table
                WHEN NEW.id > 0 AND EXISTS(SELECT 1 FROM $table WHERE id=NEW.id AND trashedAt IS NOT NULL)
                BEGIN SELECT RAISE(ABORT, 'credential in trash'); END""")
        }
    }

    suspend fun read(db: RoomDatabase) = db.withTransaction {
        db.openHelper.readableDatabase.query("SELECT family,owner,action,stamp,seq FROM item_activity ORDER BY seq").use { c ->
            buildList {
                while (c.moveToNext()) add(Change(c.getString(0), c.getLong(1), c.getString(2), c.getLong(3), c.getLong(4)))
            }
        }
    }
}

package takagi.ru.monica.repository

import android.content.Context
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager

/** Repository actions use the same native editor as the full password form. */
internal class MdbxPasswordActions(private val context: Context, private val db: PasswordDatabase,
    private val security: SecurityManager) {
    suspend fun load(row: PasswordEntry): PasswordEntry {
        val editor = MdbxPasswordEditor(context, db, security)
        return editor.begin().use { editor.loadForAction(row) }
    }

    suspend fun save(rows: List<PasswordEntry>,
        newEntryFields: ((PasswordEntry) -> List<CustomFieldDraft>)? = null): List<PasswordEntry> {
        require(rows.isNotEmpty())
        val databaseId = requireNotNull(rows.first().mdbxDatabaseId)
        require(rows.all { it.mdbxDatabaseId == databaseId })
        val editor = MdbxPasswordEditor(context, db, security)
        return editor.begin().use {
            val current = rows.map { row -> if (row.id == 0L) null else editor.loadForAction(row).also { loaded ->
                require(row.mdbxNativeRef != null && row.mdbxNativeRef == loaded.mdbxNativeRef) {
                    "MDBX entry changed; reopen the editor"
                }
            } }
            if (rows.indices.any { current[it]?.isDeleted != null && current[it]!!.isDeleted != rows[it].isDeleted }) {
                require(rows.indices.all { current[it] != null && current[it]!!.isDeleted != rows[it].isDeleted }) {
                    "Restore or delete entries separately from editing their content"
                }
                editor.setDeletedState(rows)
            } else {
                require(rows.none { it.isDeleted })
                editor.save(databaseId, rows.map { row ->
                    row.copy(password = security.decryptDataIfMonicaCiphertext(row.password)) to
                        // A new row has no baseline to read fields from; copies supply their own.
                        (if (row.id == 0L) newEntryFields?.invoke(row).orEmpty()
                        else editor.fields(row.id).orEmpty().map(CustomFieldDraft::fromCustomField))
                })
            }
        }
    }

    suspend fun delete(rows: List<PasswordEntry>) {
        if (rows.isEmpty()) return
        val editor = MdbxPasswordEditor(context, db, security)
        editor.begin().use { editor.setDeletedState(rows.map { it.copy(isDeleted = true) }) }
    }
}

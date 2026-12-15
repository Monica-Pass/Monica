package takagi.ru.monica.viewmodel

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SearchFieldRow

/** Query-independent text only. Positions refer to the caller's exact, ordered list. */
internal class PasswordSearchSnapshot private constructor(private val columns: Array<Array<String>>) {
    companion object {
        suspend fun prepare(rows: List<PasswordEntry>): PasswordSearchSnapshot {
            val context = currentCoroutineContext()
            return PasswordSearchSnapshot(Array(rows.size) { index ->
                if (index % 256 == 0) context.ensureActive()
                val row = rows[index]
                arrayOf(row.title.lowercase(), row.username.lowercase(), row.website.lowercase(),
                    row.appName.lowercase(), row.appPackageName.lowercase())
            })
        }

        suspend fun fields(rows: List<SearchFieldRow>): Map<Long, List<String>> {
            val context = currentCoroutineContext()
            val values = HashMap<Long, MutableList<String>>()
            rows.forEachIndexed { index, row ->
                if (index % 256 == 0) context.ensureActive()
                val text = values.getOrPut(row.entryId) { ArrayList() }
                text.add(row.title.lowercase())
                if (row.value.isNotEmpty()) text.add(row.value.lowercase())
            }
            return values
        }
    }

    suspend fun filter(
        rows: List<PasswordEntry>,
        fields: Map<Long, List<String>>,
        query: String,
    ): List<PasswordEntry> {
        val term = query.trim().lowercase()
        if (term.isEmpty()) return rows
        val context = currentCoroutineContext()
        return rows.filterIndexed { index, row ->
            if (index % 256 == 0) context.ensureActive()
            columns[index].any { term in it } || fields[row.id]?.any { term in it } == true
        }
    }
}

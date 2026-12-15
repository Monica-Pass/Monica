package takagi.ru.monica.viewmodel

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SearchFieldRow

class PasswordSearchSnapshotTest {
    private fun row(id: Long, title: String) = PasswordEntry(id = id, title = title,
        username = "user$id", website = "example.test", password = "secret-never-match")

    @Test fun fieldHitsPreserveVisibleOrderAndAreLiteral() = runBlocking {
        val rows = listOf(row(5, "普通"), row(2, "École"), row(9, "中文"))
        val index = PasswordSearchSnapshot.prepare(rows)
        val fields = PasswordSearchSnapshot.fields(listOf(
            SearchFieldRow(5, "École", "50%"), SearchFieldRow(2, "中文", "a_b"),
            SearchFieldRow(99, "hidden", "école"), SearchFieldRow(5, "école", "copy")))
        suspend fun matches(term: String) = index.filter(rows, fields, term).map { it.id }
        assertEquals(listOf(5L, 2L), matches(" école "))
        assertEquals(listOf(2L, 9L), matches("中文"))
        assertEquals(listOf(5L), matches("%"))
        assertEquals(listOf(2L), matches("_"))
        assertTrue(matches("secret-never-match").isEmpty())
        assertTrue(matches("hidden").isEmpty())
    }

    @Test fun repeatedLargeQueriesAgreeWithLiteralReference() = runBlocking {
        val rows = List(30000) { row(it.toLong(), "Record $it") }
        val fields = List(90000) { SearchFieldRow(it / 3L, "Field", "École $it") }
        val queries = listOf("user999", "école 899", "%", "_", "record 100", "unknown")
        val start = System.nanoTime()
        val index = PasswordSearchSnapshot.prepare(rows)
        val values = PasswordSearchSnapshot.fields(fields)
        val ready = System.nanoTime()
        val results = queries.map { term -> index.filter(rows, values, term).map { it.id } }
        val searched = System.nanoTime()
        val expected = queries.map { term ->
            val hits = fields.filter { term in it.title.lowercase() || term in it.value.lowercase() }.map { it.entryId }.toSet()
            rows.filter { it.id in hits || term in it.title.lowercase() || term in it.username.lowercase() ||
                term in it.website.lowercase() || term in it.appName.lowercase() ||
                term in it.appPackageName.lowercase() }.map { it.id }
        }
        val end = System.nanoTime()
        assertEquals(expected, results)
        println("Synthetic JVM 30k + 90k: prepare=${(ready-start)/1000000}ms, six warm queries=${(searched-ready)/1000000}ms, six reference scans=${(end-searched)/1000000}ms")
    }
}

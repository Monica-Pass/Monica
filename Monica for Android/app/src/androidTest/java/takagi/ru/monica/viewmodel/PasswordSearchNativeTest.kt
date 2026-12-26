package takagi.ru.monica.viewmodel

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SearchFieldRow
import takagi.ru.monica.rustcore.RustPasswordListCore

class PasswordSearchNativeTest {
    @Test fun unpairedSurrogatesUseLiteralKotlinSearchInsteadOfReplacementBytes() = runBlocking {
        val rows = List(256) { index ->
            PasswordEntry(id = index + 1L, title = if (index == 0) "\uD800" else "?",
                username = "", website = "", password = "")
        }
        val snapshot = PasswordSearchSnapshot.prepare(rows)
        val frame = checkNotNull(snapshot.prepareNative(emptyMap()))
        assertNull(RustPasswordListCore.filterNormalized(frame, "?"))
        assertEquals(rows.drop(1), snapshot.filter(rows, emptyMap(), "?", frame))
        val valid = RustPasswordListCore.prepareSearch(listOf(RustPasswordListCore.SearchRow("?", "", "", "", "")))
        assertNull(RustPasswordListCore.filterNormalized(valid, "\uDC00"))
        assertNull(RustPasswordListCore.filterImeTerms(valid, listOf("\uD800")))
    }

    @Test fun frameGrowsAcrossEmptyAndMultibyteFieldsAndRejectsImpossibleCounts() {
        val extra = List(250) { "" } + "结尾🔍"
        val row = RustPasswordListCore.SearchRow("例".repeat(200), "", "", "", "", extra)
        val frame = RustPasswordListCore.prepareSearch(listOf(row, row.copy(extraFields = emptyList())))
        assertArrayEquals(intArrayOf(0), RustPasswordListCore.filterNormalized(frame, "结尾🔍"))
        assertArrayEquals(intArrayOf(0, 1), RustPasswordListCore.filterNormalized(frame, "例例"))
        val oversized = RustPasswordListCore.prepareSearch(Int.MAX_VALUE) { error("Unexpected row read") }
        assertNull(RustPasswordListCore.filterNormalized(oversized, "query"))
    }

    @Test fun mixedVaultRowsKeepSourceOrderAndLiteralFieldBoundaries() = runBlocking {
        val rows = List(4000) { index ->
            val row = PasswordEntry(id = index + 1L, title = "École $index", username = "用户$index",
                website = "demo.example", password = "never-search-this")
            when (index % 4) {
                1 -> row.copy(keepassDatabaseId = 5, id = -row.id)
                2 -> row.copy(mdbxDatabaseId = 5)
                3 -> row.copy(bitwardenVaultId = 5)
                else -> row
            }
        }
        val snapshot = PasswordSearchSnapshot.prepare(rows)
        val fields = PasswordSearchSnapshot.fields(rows.filterIndexed { index, _ -> index % 3 != 0 }.map {
            SearchFieldRow(it.id, "left", "right 你好 %_" + it.id)
        })
        val build = System.nanoTime()
        val native = checkNotNull(snapshot.prepareNative(fields))
        val packed = System.nanoTime() - build
        val terms = listOf("ÉCOLE 12", " 用户39 ", "left right", "never-search-this", "%_-2", "你好 %_3", "absent")
        for (term in terms) {
            val expected = snapshot.filter(rows, fields, term)
            val indices = checkNotNull(RustPasswordListCore.filterNormalized(native, term.trim().lowercase()))
            assertEquals(expected, indices.map(rows::get))
            assertEquals(expected, snapshot.filter(rows, fields, term, native))
        }
        val fallback = checkNotNull(snapshot.prepareNative(mapOf(1L to List(252) { "overflow" })))
        assertNull(RustPasswordListCore.filterNormalized(fallback, "overflow"))
        val samples = Array(2) { mutableListOf<Long>() }
        repeat(11) { round ->
            for (slot in 0..1) {
                val mode = (slot + round) % 2
                val start = System.nanoTime()
                for (term in terms) snapshot.filter(rows, fields, term, if (mode == 1) native else null)
                samples[mode] += (System.nanoTime() - start) / 1000
            }
        }
        android.util.Log.i("P0Search", "rows=4000 sevenQueriesUs kotlin=" + samples[0].sorted()[5] +
            " native=" + samples[1].sorted()[5] + " packingUs=" + packed / 1000)
        Unit
    }
}

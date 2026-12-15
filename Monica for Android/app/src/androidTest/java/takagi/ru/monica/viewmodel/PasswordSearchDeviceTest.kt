package takagi.ru.monica.viewmodel

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.AutofillRoomHint
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.CustomFieldRepository
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult

class PasswordSearchDeviceTest {
    @Test fun scopedSearchHandlesLargeListsAndFieldOnlyEdits() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".localedebug"))
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val db = PasswordDatabase.getDatabase(context)
        val dao = db.passwordEntryDao()
        val fields = db.customFieldDao()
        val repo = CustomFieldRepository(fields)
        val base = PasswordEntry(title = "Synthetic", username = "user", website = "other.test", password = "")
        val entries = List(1005) { i -> when (i) {
            0 -> base.copy(website = "https://accounts.example.org")
            1 -> base.copy(appPackageName = "com.example.demo")
            2 -> base.copy(appName = "École")
            3 -> base.copy(website = "https://例子.测试")
            else -> base
        } }
        val ids = dao.insertPasswordEntries(entries)
        try {
            val data = ids.mapIndexed { i, id -> CustomField(entryId = id, title = "Field", value = "value$i") }
            fields.insertAll(data + listOf(
                CustomField(entryId = ids[4], title = "monica.autofill.url_rules", value = "internal"),
                CustomField(entryId = ids[5], title = "École", value = "do-not-match", isProtected = true)
            ))
            val rows = PasswordRepository(dao).getActivePasswordsByIds(ids)
            assertEquals(1005, rows.size)
            val incoming = repo.observeSearchRows(ids).produceIn(this)
            try {
                val first = withTimeout(10000) { incoming.receive() }
                assertFalse(first.any { it.value == "do-not-match" || it.value == "internal" })
                val snapshot = PasswordSearchSnapshot.prepare(rows)
                val values = PasswordSearchSnapshot.fields(first)
                assertTrue(snapshot.filter(rows, values, "%").isEmpty())
                assertTrue(snapshot.filter(rows, values, "_").isEmpty())
                assertEquals(setOf(ids[2], ids[5]), snapshot.filter(rows, values, "école").map { it.id }.toSet())
                fields.insert(CustomField(entryId = ids.last(), title = "note", value = "25%_done"))
                val next = withTimeout(10000) { incoming.receiveAsFlow().first { list -> list.any { it.value == "25%_done" } } }
                assertEquals(ids.last(), snapshot.filter(rows, PasswordSearchSnapshot.fields(next), "%_").single().id)
                assertEquals(listOf(ids.last()), repo.searchEntryIdsByFieldContent("_"))
            } finally { incoming.cancel() }
            suspend fun candidates(domain: String?): Set<Long> {
                val hint = requireNotNull(AutofillRoomHint.forTarget(domain, "com.example.demo", "École"))
                return dao.getScopedRoomAutofillCandidates("ALL", null, hint.needle, hint.byPackage, hint.label)
                    .map { it.id }.toSet()
            }
            assertEquals(setOf(ids[0], ids[3], ids[4]), candidates("example.org"))
            assertEquals(setOf(ids[1], ids[2], ids[3], ids[4]), candidates(null))
            assertNull(AutofillRoomHint.forTarget("127.0.0.1", "com.example.demo", null))
        } finally {
            dao.deletePasswordEntries(entries.mapIndexed { i, row -> row.copy(id = ids[i]) })
        }
    }
}

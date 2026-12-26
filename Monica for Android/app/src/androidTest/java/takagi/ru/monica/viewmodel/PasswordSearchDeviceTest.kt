package takagi.ru.monica.viewmodel

import androidx.lifecycle.viewModelScope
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
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver

class PasswordSearchDeviceTest {
    @Test fun scopedSearchHandlesLargeListsAndFieldOnlyEdits() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val isolatedLab = context.packageName.matches(Regex("takagi[.]ru[.]monica[.]rustlab[0-9]+[.]pickertest")) &&
            InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".localedebug") || isolatedLab)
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
            val model = PasswordViewModel(PasswordRepository(dao, categoryDao = db.categoryDao()),
                SecurityManager(context), customFieldRepository = repo, strings = AppLocaleStringResolver(context),
                runStartupMaintenance = false)
            SessionManager.markUnlocked()
            try {
                model.updateSearchQuery("25%_")
                val scoped = model.nativeListSearch(rows).produceIn(this)
                val main = model.passwordEntries.produceIn(this)
                try {
                    suspend fun expect(id: Long?) = withTimeout(10_000) {
                        for (results in listOf(main, scoped)) {
                            results.receiveAsFlow().first { matches ->
                                if (id == null) matches.isEmpty() else matches.singleOrNull()?.id == id
                            }
                        }
                    }
                    expect(ids.last())
                    model.updateSearchQuery("value99")
                    model.updateSearchQuery("value998")
                    expect(ids[998])
                    fields.insert(CustomField(entryId = ids[8], title = "new", value = "field-only-edit"))
                    model.updateSearchQuery("field-only-edit")
                    expect(ids[8])
                    fields.deleteByEntryId(ids[8])
                    expect(null)
                    model.updateSearchQuery("25%_")
                    expect(ids.last())
                    SessionManager.markLocked()
                    expect(null)
                } finally {
                    main.cancel()
                    scoped.cancel()
                }
            } finally {
                model.viewModelScope.cancel()
                SessionManager.markLocked()
            }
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

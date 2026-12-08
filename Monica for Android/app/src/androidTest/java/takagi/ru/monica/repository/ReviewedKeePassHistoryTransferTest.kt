package takagi.ru.monica.repository

import app.keemobile.kotpass.models.EntryValue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.keepass.KeePassMonicaPasswordStore
import java.util.Date

class ReviewedKeePassHistoryTransferTest {
    private suspend fun seed(f: TransferFixture): PasswordEntry {
        val dao = f.db.passwordEntryDao()
        val id = dao.insertPasswordEntry(PasswordEntry(title = f.prefix, username = "example", website = "https://example.invalid",
            password = f.security.encryptData("synthetic-current")))
        listOf(1700010000023L, 1700010000051L).forEachIndexed { i, t ->
            f.db.passwordHistoryDao().insert(PasswordHistoryEntry(entryId = id,
                password = f.security.encryptData("synthetic-history-$i"), lastUsedAt = Date(t)))
        }
        return requireNotNull(dao.getPasswordEntryById(id))
    }

    private fun persisted(copy: Boolean) = runBlocking {
        val fixture = TransferFixture()
        try {
            val source = seed(fixture)
            val dest = fixture.keepass().databaseId
            val repo = DatabaseManagerRepository(fixture.context)
            val store = KeePassMonicaPasswordStore(repo.kdbx)
            store.refresh(dest)
            val plan = requireNotNull(ReviewedKeePassHistoryTransfer.prepare(fixture.context, dest, null, null, listOf(source), copy))
            assertTrue(repo.keepass.openNativeBrowser(dest).getOrThrow().entries.isEmpty())
            plan.execute()
            assertEquals(!copy, fixture.db.passwordEntryDao().getPasswordEntryById(source.id)?.isDeleted)
            val refreshed = store.refresh(dest).rows.single()
            val native = repo.keepass.openNativeBrowser(dest).getOrThrow().entries.single()
            assertEquals("synthetic-current", native.field("Password")!!.rawValue)
            assertTrue(native.history.all { it.nativeEntry.fields.password is EntryValue.Encrypted })
            val rows = store.history(refreshed.id).first()
            assertEquals(listOf("synthetic-history-1", "synthetic-history-0"), rows.map { it.password })
            assertEquals(listOf(1700010000051L, 1700010000023L), rows.map { it.lastUsedAt.time })
        } finally { fixture.close() }
    }

    @Test fun copyKeepsSourceAndRestoresProtectedHistoryFromIndependentTarget() = persisted(true)
    @Test fun moveRetiresSourceOnlyAfterProtectedHistoryReadback() = persisted(false)

    @Test fun changingHistoryAfterReviewPreventsAnyWrite() = runBlocking {
        val fixture = TransferFixture()
        try {
            val source = seed(fixture)
            val dest = fixture.keepass().databaseId
            val repo = DatabaseManagerRepository(fixture.context)
            repo.keepass.openNativeBrowser(dest).getOrThrow()
            val before = repo.kdbx.currentNativeSourceRevision(dest)
            val plan = requireNotNull(ReviewedKeePassHistoryTransfer.prepare(fixture.context, dest, null, null, listOf(source), false))
            fixture.db.passwordHistoryDao().insert(PasswordHistoryEntry(entryId = source.id,
                password = fixture.security.encryptData("synthetic-later")))
            assertTrue(runCatching { plan.execute() }.isFailure)
            assertEquals(before, repo.kdbx.currentNativeSourceRevision(dest))
            assertEquals(source, fixture.db.passwordEntryDao().getPasswordEntryById(source.id))
        } finally { fixture.close() }
    }
}

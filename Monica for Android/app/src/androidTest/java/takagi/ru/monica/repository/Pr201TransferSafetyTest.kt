package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.viewModelScope
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.keepass.KeePassFieldChange
import takagi.ru.monica.keepass.KeePassMonicaPasswordStore
import takagi.ru.monica.security.SessionManager

/** Real synthetic KDBX files; no user vault or remote account is accessed. */
class Pr201TransferSafetyTest {
    @Test fun nativeHistoryWithoutPasswordStillReportsLossForLocalAndBitwardenCopies() = runBlocking {
        val fixture = TransferFixture()
        val vm = takagi.ru.monica.viewmodel.PasswordViewModel(fixture.passwords, fixture.security,
            context = fixture.context, localKeePassDatabaseDao = fixture.db.localKeePassDatabaseDao(),
            strings = takagi.ru.monica.utils.AppLocaleStringResolver(fixture.context), runStartupMaintenance = false)
        try {
            val repo = DatabaseManagerRepository(fixture.context)
            val source = fixture.keepass()
            create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix),
                KeePassFieldChange("UserName", "synthetic"), KeePassFieldChange("Password", "", true)))
            val store = requireNotNull(vm.monicaKeePassStore)
            val row = store.refresh(source.databaseId).rows.single()
            val saved = store.save(source.databaseId, listOf(row.copy(notes = "changed note")), emptyMap()).single()
            assertTrue(store.hasOriginalHistory(saved.id))
            assertTrue("The display filters empty-password history", store.history(saved.id).first().isEmpty())
            for (target in listOf(takagi.ru.monica.domain.entrymapping.MonicaLocalTarget,
                takagi.ru.monica.domain.entrymapping.BitwardenTarget)) {
                val report = takagi.ru.monica.ui.password.collectPasswordMappingDegradationReport(vm, target, listOf(saved))
                assertTrue(report.degradations.any { it.entryId == saved.id &&
                    it.role == takagi.ru.monica.domain.entrymapping.EntryFieldRole.PASSWORD_HISTORY })
            }
            assertTrue(vm.getPasswordHistoryRowsForMappingReport(saved.id).all { it.password.isEmpty() })
        } finally {
            withContext(Dispatchers.Main) { vm.viewModelScope.cancel() }
            fixture.close()
        }
    }
    @Test fun sourceRevisionChangeAfterCopyRetainsUnchangedSelectedRow() = runBlocking {
        val fixture = TransferFixture()
        try {
            val repo = DatabaseManagerRepository(fixture.context)
            val source = fixture.keepass()
            create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix + " password"),
                KeePassFieldChange("Password", "synthetic", true)))
            val store = KeePassMonicaPasswordStore(repo.kdbx, fixture.security)
            val row = store.refresh(source.databaseId).rows.single()
            val revisions = store.requireTransfer(listOf(row), removeSource = true)
            // A new consumer can appear without changing the selected password row.
            create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix + " dependent"),
                KeePassFieldChange("Password", "{REF:P@I:${row.keepassEntryUuid!!.replace("-", "")}}", true)))
            store.refresh(source.databaseId)
            val before = fixture.keepassFile(source.databaseId).readBytes()
            try {
                store.delete(listOf(row), recycle = false, transferRevisions = revisions)
                fail("The pre-copy revision must not authorize deleting a newer source")
            } catch (_: IllegalStateException) { }
            assertArrayEquals(before, fixture.keepassFile(source.databaseId).readBytes())
            assertEquals(2, fixture.keepassEntries(source.databaseId).size)
        } finally { fixture.close() }
    }

    @Test fun lockingAfterPreflightPreservesTheOriginalFile() = runBlocking {
        val fixture = TransferFixture()
        try {
            val repo = DatabaseManagerRepository(fixture.context)
            val source = fixture.keepass()
            create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix),
                KeePassFieldChange("Password", "synthetic", true)))
            val store = KeePassMonicaPasswordStore(repo.kdbx, fixture.security)
            val row = store.refresh(source.databaseId).rows.single()
            val revisions = store.requireTransfer(listOf(row), removeSource = true)
            val before = fixture.keepassFile(source.databaseId).readBytes()
            SessionManager.markLocked()
            try {
                store.delete(listOf(row), recycle = false, transferRevisions = revisions)
                fail("A locked session must never delete a source")
            } catch (_: IllegalStateException) { }
            assertArrayEquals(before, fixture.keepassFile(source.databaseId).readBytes())
        } finally { SessionManager.markUnlocked(); fixture.close() }
    }

    @Test fun standardOtpDoesNotBlockAnUnrelatedNativeMove() = runBlocking {
        val fixture = TransferFixture()
        try {
            val repo = DatabaseManagerRepository(fixture.context)
            val source = fixture.keepass()
            val target = fixture.keepass()
            create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix + " otp"),
                KeePassFieldChange("otp", "otpauth://totp/Synthetic?secret=JBSWY3DPEHPK3PXP&issuer=Synthetic", true)))
            val password = create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix + " password"),
                KeePassFieldChange("UserName", "synthetic"), KeePassFieldChange("Password", "synthetic", true)))
            val result = repo.transfer(DatabaseManagerLocation(source), DatabaseManagerLocation(target), setOf(password), false)
            assertEquals(result.failures.toString(), 1, result.completed)
            assertEquals("synthetic", repo.keepass.openNativeBrowser(target.databaseId).getOrThrow()
                .entries.single().field("Password")!!.rawValue)
            assertEquals(1, repo.keepass.openNativeBrowser(source.databaseId).getOrThrow().entries.size)
        } finally { fixture.close() }
    }

    @Test fun incomingNativeUuidReferenceRetainsSourceAndDoesNotWriteTarget() = runBlocking {
        val fixture = TransferFixture()
        try {
            val repo = DatabaseManagerRepository(fixture.context)
            val source = fixture.keepass()
            val target = fixture.keepass()
            val password = create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix + " password"),
                KeePassFieldChange("Password", "synthetic", true)))
            val reference = "{REF:P@I:${password.replace("-", "")}}"
            create(repo, source, listOf(KeePassFieldChange("Title", fixture.prefix + " dependent"),
                KeePassFieldChange("Password", reference, true)))
            val result = repo.transfer(DatabaseManagerLocation(source), DatabaseManagerLocation(target), setOf(password), false)
            assertEquals(result.failures.toString(), 0, result.completed)
            assertTrue(result.failures.isNotEmpty())
            assertTrue(repo.keepass.openNativeBrowser(target.databaseId).getOrThrow().entries.isEmpty())
            val retained = repo.keepass.openNativeBrowser(source.databaseId).getOrThrow().entries
            assertEquals(2, retained.size)
            assertEquals(reference, retained.single { it.identity.entryUuid.toString() != password }.field("Password")!!.rawValue)
        } finally { fixture.close() }
    }

    private suspend fun create(repo: DatabaseManagerRepository, source: ImportDestination,
        fields: List<KeePassFieldChange>): String {
        val native = repo.keepass.openNativeBrowser(source.databaseId).getOrThrow()
        return repo.keepass.createNativeEntry(source.databaseId, native.rootGroup.identity.groupUuid,
            fields, native.sourceRevision.sha256).getOrThrow().identity.entryUuid.toString()
    }
}

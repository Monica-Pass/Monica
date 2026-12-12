package takagi.ru.monica.repository

import android.app.Application
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.*
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.*
import takagi.ru.monica.bitwarden.repository.BitwardenRepository

class Pr201CopyFieldsTest {
    @Test fun listCannotRetireALoginWithAnIndependentFidoCredential() = runBlocking {
        val f = TransferFixture()
        val vm = PasswordViewModel(f.passwords, f.security, f.secureItems, CustomFieldRepository(f.db.customFieldDao()),
            context = f.context, strings = AppLocaleStringResolver(f.context), runStartupMaintenance = false)
        try {
            val cloud = f.bitwarden()
            val cipherId = java.util.UUID.randomUUID().toString()
            f.syncSharedLogin(cloud, cipherId)
            val entry = f.importedPasswords(cloud).single()
            val key = f.db.passkeyDao().getByBitwardenVaultId(cloud.databaseId).single()
            val before = f.remote.created.single().toString()
            assertTrue(vm.moveBitwardenPasswordToMonicaLocal(entry, null).isFailure)
            assertTrue(f.importedPasswords(takagi.ru.monica.credentialexchange.ImportDestination.Local).isEmpty())
            assertEquals(entry, f.db.passwordEntryDao().getPasswordEntryById(entry.id))
            assertEquals(key, f.db.passkeyDao().getPasskeyByRecordId(key.id))
            assertEquals(before, f.remote.created.single().toString())
            assertFalse(f.db.bitwardenPendingOperationDao().hasActiveDeleteByCipher(cloud.databaseId, cipherId))
        } finally {
            withContext(Dispatchers.Main) { vm.viewModelScope.cancel() }
            f.close()
        }
    }
    @Test fun mixedCopyToKeePassWritesProtectedAndEmptyFieldsToTheFile() = runBlocking {
        checkCopy(keepass = true, local = false)
    }
    @Test fun mixedCopyToBitwardenMaterializesFieldsAndHistory() = runBlocking {
        checkCopy(keepass = false, local = false)
    }
    @Test fun mixedCopyToNativeKeePassPreservesFieldsAndPlainPassword() = runBlocking {
        checkCopy(keepass = true, local = false, native = true)
    }
    @Test fun localCopyRetainsEmptyFieldsAndHistory() = runBlocking {
        checkCopy(keepass = false, local = true)
    }
    @Test fun duplicateFieldsRoundTripThroughCompatibilityKeePassAndRetainSource() = runBlocking {
        checkCopy(keepass = true, local = false, duplicateFields = true)
    }
    @Test fun duplicateFieldsRoundTripThroughNativeKeePassAndRetainSource() = runBlocking {
        checkCopy(keepass = true, local = false, native = true, duplicateFields = true)
    }
    private suspend fun checkCopy(keepass: Boolean, local: Boolean, native: Boolean = false, duplicateFields: Boolean = false) {
        val f = TransferFixture()
        val fields = CustomFieldRepository(f.db.customFieldDao())
        val repository = PasswordRepository(f.db.passwordEntryDao(), passwordHistoryDao = f.db.passwordHistoryDao())
        val vm = PasswordViewModel(repository, f.security, f.secureItems, fields,
            context = f.context, localKeePassDatabaseDao = f.db.localKeePassDatabaseDao(),
            strings = AppLocaleStringResolver(f.context), runStartupMaintenance = false)
        val keepassVm = LocalKeePassViewModel(f.context.applicationContext as Application,
            f.db.localKeePassDatabaseDao(), f.security)
        var nativeRead: AutoCloseable? = null
        try {
            val original = PasswordEntry(title = f.prefix, username = "synthetic",
                password = f.security.encryptData("synthetic password"), website = "", notes = "")
            val sourceId = repository.insertPasswordEntry(original)
            val source = requireNotNull(repository.getPasswordEntryById(sourceId))
            val expectedFields = listOf(CustomField(entryId = sourceId, title = "Protected empty", value = "", isProtected = true, sortOrder = 0),
                CustomField(entryId = sourceId, title = if (duplicateFields) "protected empty" else "Second", value = "Synthetic value", sortOrder = 1))
            fields.saveFieldsForEntries(mapOf(sourceId to expectedFields))
            repository.insertPasswordHistory(PasswordHistoryEntry(entryId = sourceId,
                password = f.security.encryptData("synthetic previous"), lastUsedAt = java.util.Date(1700000000000L)))
            val history = repository.getPasswordHistoryByEntryIdSync(sourceId).single()
            val destination = if (keepass) f.keepass() else if (!local) f.bitwarden() else null
            if (keepass) DatabaseManagerRepository(f.context).keepass.openNativeBrowser(requireNotNull(destination).databaseId).getOrThrow()
            if (native) {
                val id = requireNotNull(destination).databaseId
                requireNotNull(vm.monicaKeePassStore).refresh(id)
                nativeRead = vm.holdNativeKeePassRead(id, refresh = false)
            }
            val target = when {
                keepass -> UnifiedMoveCategoryTarget.KeePassDatabaseTarget(requireNotNull(destination).databaseId)
                local -> UnifiedMoveCategoryTarget.Uncategorized
                else -> UnifiedMoveCategoryTarget.BitwardenVaultTarget(requireNotNull(destination).databaseId)
            }
            var mappingReviews = 0
            val gate = takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate(reviewDecision = { report, copy, canPreserve ->
                assertTrue(copy)
                assertTrue(keepass)
                assertFalse(canPreserve) // Custom fields use the original writer; history is explicitly omitted.
                assertTrue(report.degradations.any { it.entryId == sourceId &&
                    it.role == takagi.ru.monica.domain.entrymapping.EntryFieldRole.PASSWORD_HISTORY })
                assertTrue(f.keepassEntries(requireNotNull(destination).databaseId).isEmpty())
                mappingReviews++
                takagi.ru.monica.ui.password.MappingTransferDecision.OMIT
            }) { error("Copy must never request a source deletion") }
            val result = executeMixedPasswordBatchMove(f.context, UnifiedMoveAction.COPY, target,
                listOf(source), PasswordBatchAggregateSelection(), emptyList(), emptyList(), keepassVm,
                f.security, vm, PasswordBatchMoveViewModels(), BitwardenRepository.getInstance(f.context),
                sourceDeleteGate = gate)
            assertEquals(if (keepass) 1 else 0, mappingReviews)
            assertEquals(result.toString(), 1, result.successCount)
            assertEquals(0, result.failedCount)
            val newId = result.copiedPasswordIds.single()
            if (keepass) {
                val native = f.keepassEntries(requireNotNull(destination).databaseId).single()
                assertEquals("synthetic password", native.fields["Password"]!!.content)
                assertNotNull("Stored empty fields must survive the file write", native.fields["Protected empty"])
                assertEquals("", native.fields["Protected empty"]!!.content)
                assertTrue(native.fields["Protected empty"] is app.keemobile.kotpass.models.EntryValue.Encrypted)
                val returned = takagi.ru.monica.utils.extractKeePassCustomFieldsForPasswordEntry(native.fields.map { (key,value) ->
                    takagi.ru.monica.utils.KeePassRawStringField(key,value.content,value is app.keemobile.kotpass.models.EntryValue.Encrypted) })
                assertEquals(expectedFields.map { Triple(it.title, it.value, it.isProtected) },
                    returned.map { Triple(it.title, it.value, it.isProtected) })
                assertEquals("synthetic password", native.fields["Password"]!!.content)
            } else {
                val copied = fields.getFieldsByEntryIdSync(newId)
                assertEquals(expectedFields.map { Triple(it.title, it.value, it.isProtected) },
                    copied.map { Triple(it.title, it.value, it.isProtected) })
                val copiedHistory = repository.getPasswordHistoryByEntryIdSync(newId).single()
                assertEquals(history.password, copiedHistory.password)
                assertEquals(history.lastUsedAt, copiedHistory.lastUsedAt)
            }
            assertEquals(source, repository.getPasswordEntryById(sourceId))
            assertEquals(2, fields.getFieldsByEntryIdSync(sourceId).size)
            assertEquals(history, repository.getPasswordHistoryByEntryIdSync(sourceId).single())
        } finally {
            nativeRead?.close()
            withContext(Dispatchers.Main) { vm.viewModelScope.cancel(); keepassVm.viewModelScope.cancel() }
            f.close()
        }
    }
}

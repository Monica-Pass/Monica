package takagi.ru.monica.repository

import android.app.Application
import android.os.Process
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import app.keemobile.kotpass.models.EntryValue
import java.util.UUID
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenSyncService
import takagi.ru.monica.bitwarden.service.SyncResult
import takagi.ru.monica.credentialexchange.TransferFixture
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.PasswordBatchAggregateSelection
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.ui.requirePortableBitwardenBatchSources
import takagi.ru.monica.ui.reviewPasswordTransferBeforeWrite
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.KeePassRawStringField
import takagi.ru.monica.utils.extractKeePassCustomFieldsForPasswordEntry
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel

/** Regression for the 372-item move reported from the password list. Read the physical file
 * before permitting source retirement, then verify the exact set of soft-deleted wire IDs. */
class BitwardenBulkKeePassListTest {
    private fun vendorFields(i: Int) = buildList {
        add(Triple("Vendor extra", "source-$i", false))
        if (i % 3 == 0 || i == 371) {
            add(Triple("Recovery", "visible-$i", false))
            add(Triple("Recovery", "hidden-$i", true))
            add(Triple("recovery", "", true))
            add(Triple("Password", "not-the-login-password-$i", true))
        }
    }

    @Test fun all372SelectedBitwardenLoginsMoveToTheFileWithTheirOwnFields() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        check(Process.myUid() / 100000 > 0 && args.getString("isolatedPackage") == context.packageName)
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = requireNotNull(args.getString("testMasterPassword"))
        check(if (security.isMasterPasswordSet()) security.unlockVaultWithPassword(master) else security.setMasterPassword(master))
        val f = TransferFixture()
        val vm = PasswordViewModel(PasswordRepository(f.db.passwordEntryDao(), passwordHistoryDao = f.db.passwordHistoryDao()),
            security, f.secureItems, CustomFieldRepository(f.db.customFieldDao()), context = context,
            localKeePassDatabaseDao = f.db.localKeePassDatabaseDao(), strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        val kp = LocalKeePassViewModel(context.applicationContext as Application, f.db.localKeePassDatabaseDao(), security)
        try {
            val cloud = f.bitwarden()
            val file = f.keepass()
            DatabaseManagerRepository(context).keepass.openNativeBrowser(file.databaseId).getOrThrow()
            fun encrypt(s: String) = BitwardenCrypto.encryptString(s, f.vaultKey)
            val records = (0 until 372).map { i ->
                JSONObject().put("id", UUID.randomUUID().toString()).put("type", 1)
                    .put("name", encrypt("${f.prefix}-$i")).put("revisionDate", "2026-12-01T00:00:00Z")
                    .put("login", JSONObject().put("username", encrypt("user-$i")).put("password", encrypt("secret-$i")))
                    .put("fields", JSONArray(vendorFields(i).map { (name, value, hidden) ->
                        JSONObject().put("name", encrypt(name)).put("value", encrypt(value)).put("type", if (hidden) 1 else 0)
                    }))
            }
            // This login is in the same account but was never part of the selection.
            val untouched = JSONObject(records.last().toString()).put("id", UUID.randomUUID().toString())
                .put("name", encrypt("${f.prefix}-unselected"))
            val original = untouched.toString()
            synchronized(f.remote.created) { f.remote.created.addAll(records); f.remote.created.add(untouched) }
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(cloud.databaseId))
            assertTrue(BitwardenSyncService(context).fullSync(vault, f.accessToken, f.vaultKey) is SyncResult.Success)
            val selected = f.importedPasswords(cloud).filter { it.title != "${f.prefix}-unselected" }
            assertEquals(records.map { it.getString("id") }.toSet(), selected.map { it.bitwardenCipherId }.toSet())
            val target = UnifiedMoveCategoryTarget.KeePassDatabaseTarget(file.databaseId)
            requirePortableBitwardenBatchSources(context, UnifiedMoveAction.MOVE, target, selected, PasswordBatchAggregateSelection())
            assertFalse(reviewPasswordTransferBeforeWrite(context, vm, null, target, emptyMap(), selected, UnifiedMoveAction.MOVE, passwordOnly = true))

            val written = kp.movePasswordEntriesToKdbx(file.databaseId, null, entries = selected,
                decryptPassword = { requireNotNull(security.decryptData(it)) }).getOrThrow()
            assertTrue(written.failuresByPasswordId.toString(), written.failuresByPasswordId.isEmpty())
            assertEquals(selected.map { it.id }.toSet(), written.targetEntryUuidsByPasswordId.keys)
            val disk = f.keepassEntries(file.databaseId).associateBy { it.uuid.toString() }
            assertEquals(372, disk.size)
            for (row in selected) {
                val i = row.title.removePrefix("${f.prefix}-").toInt()
                val actual = disk.getValue(written.targetEntryUuidsByPasswordId.getValue(row.id))
                assertEquals(row.title, actual.fields.getValue("Title").content)
                assertEquals("user-$i", actual.fields.getValue("UserName").content)
                assertEquals("secret-$i", actual.fields.getValue("Password").content)
                assertTrue(actual.fields["Password"] is EntryValue.Encrypted)
                val custom = extractKeePassCustomFieldsForPasswordEntry(actual.fields.map { (k, v) ->
                    KeePassRawStringField(k, v.content, v is EntryValue.Encrypted)
                }).filterNot { it.title == PasswordUrlRules.FIELD }
                assertEquals("row $i", vendorFields(i), custom.map { Triple(it.title, it.value, it.isProtected) })
            }
            assertEquals(0, f.remote.trashRequests.get())
            vm.unarchivePasswordsAwait(selected.map { it.id })
            vm.finalizePasswordsWrittenToKeePassAwait(written.targetEntryUuidsByPasswordId, file.databaseId, null)
            assertTrue(BitwardenRepository.getInstance(context).sync(cloud.databaseId) is BitwardenRepository.SyncResult.Success)
            assertEquals(records.map { it.getString("id") }.toSet(),
                f.remote.created.filter { it.has("deletedDate") }.map { it.getString("id") }.toSet())
            assertEquals(original, untouched.toString())
        } finally {
            kp.viewModelScope.cancel()
            vm.viewModelScope.cancel()
            f.close()
        }
    }
}

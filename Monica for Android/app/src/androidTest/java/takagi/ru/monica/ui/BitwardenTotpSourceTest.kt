package takagi.ru.monica.ui

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.api.CipherApiResponse
import takagi.ru.monica.bitwarden.api.CipherLoginApiData
import takagi.ru.monica.bitwarden.mapper.TotpMapper
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.TotpCategoryFilter
import takagi.ru.monica.viewmodel.TotpViewModel

/** Synthetic Room inputs exercise the production merge and source filters, without network writes. */
class BitwardenTotpSourceTest {
    @Test fun delayedPasswordCallbackCannotRestoreAnOlderOtpOrDeleteBindings() = withModel { db, model ->
        val entry = password("Changed", "login").copy(authenticatorKey = "NB2W45DFOIZA")
        val id = db.passwordEntryDao().insertPasswordEntry(entry)
        val local = SecureItem(itemType = ItemType.TOTP, title = "Selected", itemData = Json.encodeToString(
            TotpData(secret = SECRET, boundPasswordId = id)))
        val localId = db.secureItemDao().insertItem(local)
        val otherId = db.secureItemDao().insertItem(local.copy(title = "Other", bitwardenVaultId = 910))
        model.savePasswordBoundTotps(listOf(id), entry.title, totpData = TotpData(secret = SECRET),
            preferredTotpId = localId).join()
        assertEquals(entry.copy(id = id), db.passwordEntryDao().getPasswordEntryById(id))
        assertEquals(setOf(localId, otherId), db.secureItemDao().getAllItems().first().map { it.id }.toSet())
    }

    @Test fun selectedLocalSourceRetainsMetadataAndOtherBindings() = withModel { db, model ->
        val entry = password("Remote", "login")
        val id = db.passwordEntryDao().insertPasswordEntry(entry)
        val data = TotpData(secret = SECRET, issuer = "Custom issuer", associatedApp = "synthetic.app",
            customIconType = "SIMPLE_ICON", customIconValue = "github")
        val local = SecureItem(itemType = ItemType.TOTP, title = "Selected", itemData = Json.encodeToString(data))
        val localId = db.secureItemDao().insertItem(local)
        val other = local.copy(title = "Other", bitwardenVaultId = 910, bitwardenCipherId = "other",
            itemData = Json.encodeToString(data.copy(boundPasswordId = id)))
        val otherId = db.secureItemDao().insertItem(other)
        model.savePasswordBoundTotps(listOf(id), entry.title, totpData = TotpData(secret = SECRET),
            preferredTotpId = localId).join()
        assertEquals(entry.copy(id = id), db.passwordEntryDao().getPasswordEntryById(id))
        assertEquals(other.copy(id = otherId), db.secureItemDao().getItemById(otherId))
        val selected = requireNotNull(db.secureItemDao().getItemById(localId))
        assertTrue(selected.isLocalOnlyItem())
        assertEquals(data.copy(boundPasswordId = id), model.parseTotpDataForDisplay(selected))
    }

    @Test fun legacyShadowGroupsOnlyInAllAndExplicitReplicasStayVisible() = withModel { db, model ->
        val source = password("Login", "existing")
        val id = db.passwordEntryDao().insertPasswordEntry(source)
        val local = SecureItem(itemType = ItemType.TOTP, title = source.title,
            itemData = Json.encodeToString(TotpData(secret = SECRET, boundPasswordId = id)))
        val localId = db.secureItemDao().insertItem(local)
        val independentId = db.secureItemDao().insertItem(local.copy(replicaGroupId = "explicit",
            itemData = Json.encodeToString(TotpData(secret = SECRET))))
        awaitAll(model, setOf(-id, localId, independentId))
        withTimeout(10_000) { model.parsedTotpState.first { state ->
            state.isReady && state.items.map { it.item.id }.toSet() == setOf(-id, independentId)
        } }
        model.setCategoryFilter(TotpCategoryFilter.Local)
        withTimeout(10_000) { model.parsedTotpState.first { state ->
            state.items.map { it.item.id }.toSet() == setOf(localId, independentId)
        } }
        assertEquals(local.copy(id = localId), db.secureItemDao().getItemById(localId))
    }

    @Test fun newerWebRevisionSupersedesOnlyCleanSameCipherProjection() = withModel { db, model ->
        val source = password("Web", "shared").copy(authenticatorKey = "NB2W45DFOIZA")
        val id = db.passwordEntryDao().insertPasswordEntry(source)
        val old = SecureItem(itemType = ItemType.TOTP, title = source.title,
            itemData = Json.encodeToString(TotpData(secret = SECRET)), bitwardenVaultId = 909,
            bitwardenCipherId = "shared", bitwardenRevisionDate = "2026-11-17T00:00:00Z", syncStatus = "SYNCED")
        val oldId = db.secureItemDao().insertItem(old)
        val otherId = db.secureItemDao().insertItem(old.copy(bitwardenVaultId = 910))
        awaitAll(model, setOf(-id, otherId))
        db.passwordEntryDao().update(source.copy(id = id, authenticatorKey = ""))
        awaitAll(model, setOf(otherId))
        assertEquals(old.copy(id = oldId), db.secureItemDao().getItemById(oldId))
        db.secureItemDao().update(old.copy(id = oldId, bitwardenLocalModified = true))
        awaitAll(model, setOf(oldId, otherId))
    }

    @Test fun standaloneCreationAndNewerStandaloneEditKeepTheirOwnSource() = withModel { db, model ->
        val result = kotlinx.coroutines.CompletableDeferred<Boolean>()
        model.saveTotpAcrossTargets(null, "Standalone", "", TotpData(secret = SECRET),
            targets = listOf(takagi.ru.monica.data.model.StorageTarget.Bitwarden(909, null)),
            onComplete = { result.complete(it) })
        assertTrue(withTimeout(10_000) { result.await() })
        val item = db.secureItemDao().getAllItems().first().single()
        assertEquals(909L, item.bitwardenVaultId)
        assertEquals("PENDING", item.syncStatus)
        assertNull(item.bitwardenCipherId)
        assertTrue(db.passwordEntryDao().getActiveEntries().first().isEmpty())
        db.secureItemDao().update(item.copy(bitwardenCipherId = "shared", bitwardenLocalModified = false,
            syncStatus = "SYNCED", bitwardenRevisionDate = "2026-11-19T00:00:00Z"))
        db.passwordEntryDao().insertPasswordEntry(password("Old login", "shared").copy(authenticatorKey = "NB2W45DFOIZA"))
        awaitAll(model, setOf(item.id))
    }

    @Test fun passwordSaveCallbackKeepsOneAuthenticatorBeforeAndAfterUpload() = withModel { db, model ->
        val pending = password("Pending", null).copy(bitwardenRevisionDate = null, bitwardenLocalModified = true)
        val id = db.passwordEntryDao().insertPasswordEntry(pending)
        assertEquals(pending.bitwardenVaultId, model.getTotpItemById(-id)?.bitwardenVaultId)
        assertNull(model.getTotpItemById(-id - 1))
        val uploaded = pending.copy(id = id, bitwardenCipherId = "server-id", bitwardenLocalModified = false,
            bitwardenRevisionDate = "2026-12-24T00:00:00Z")
        for (entry in listOf(pending.copy(id = id), uploaded)) {
            db.passwordEntryDao().update(entry)
            model.savePasswordBoundTotps(listOf(id), entry.title, totpData = TotpData(secret = SECRET)).join()
            assertTrue("A Login already owns the OTP", db.secureItemDao().getAllItems().first().isEmpty())
            assertEquals(entry, db.passwordEntryDao().getPasswordEntryById(id))
            awaitAll(model, setOf(-id))
        }
    }

    @Test fun rootPasswordAuthenticatorIsBitwardenRatherThanLocal() = withModel { db, model ->
        val source = password("Root remote", cipher = "root-cipher")
        val id = db.passwordEntryDao().insertPasswordEntry(source)
        val shown = awaitAll(model, setOf(-id)).single()
        assertEquals(source.copy(id = id).resolveOwnership(),
            shown.resolveOwnership().let { owner ->
                (owner as? SecureItemOwnership.Bitwarden)?.let {
                    PasswordOwnership.Bitwarden(it.vaultId!!, it.cipherId)
                }
            })
        assertFalse("Remote root OTP must not appear as Monica local", shown.isLocalOnlyItem())
        assertEquals(source.bitwardenRevisionDate, shown.bitwardenRevisionDate)
        assertFiltered(model, TotpCategoryFilter.BitwardenVault(909), setOf(-id))
        assertFiltered(model, TotpCategoryFilter.BitwardenVaultUncategorized(909), setOf(-id))
        assertFiltered(model, TotpCategoryFilter.BitwardenVault(910), emptySet())
        assertFiltered(model, TotpCategoryFilter.Local, emptySet())
        assertFiltered(model, TotpCategoryFilter.LocalUncategorized, emptySet())
        assertEquals(listOf(source.copy(id = id)), db.passwordEntryDao().getActiveEntries().first())
        assertTrue(db.secureItemDao().getAllItems().first().isEmpty())
    }

    @Test fun pendingRootPasswordRetainsRemoteOwnershipBeforeCipherIdExists() = withModel { db, model ->
        val source = password("Pending root", cipher = null).copy(
            bitwardenRevisionDate = null, bitwardenLocalModified = true)
        val id = db.passwordEntryDao().insertPasswordEntry(source)
        val shown = awaitAll(model, setOf(-id)).single()
        assertTrue(shown.bitwardenLocalModified)
        assertEquals(SecureItemOwnership.Bitwarden(909, null), shown.resolveOwnership())
        assertFiltered(model, TotpCategoryFilter.BitwardenVaultUncategorized(909), setOf(-id))
        assertFiltered(model, TotpCategoryFilter.Local, emptySet())
    }

    @Test fun folderPasswordRetainsCipherIdentityAndFolderFilter() = withModel { db, model ->
        val source = password("Folder remote", cipher = "folder-cipher").copy(bitwardenFolderId = "folder-a")
        val id = db.passwordEntryDao().insertPasswordEntry(source)
        val shown = awaitAll(model, setOf(-id)).single()
        assertEquals(source.bitwardenCipherId, shown.bitwardenCipherId)
        assertEquals(source.bitwardenRevisionDate, shown.bitwardenRevisionDate)
        assertFiltered(model, TotpCategoryFilter.BitwardenFolderFilter("folder-a", 909), setOf(-id))
        assertFiltered(model, TotpCategoryFilter.BitwardenVaultUncategorized(909), emptySet())
        assertFiltered(model, TotpCategoryFilter.Local, emptySet())
    }

    @Test fun standaloneSyncedRootAuthenticatorAlreadyHasCorrectOwnership() = withModel { db, model ->
        val source = TotpMapper().fromCipherResponse(CipherApiResponse(
            id = "standalone-cipher", type = 1, name = "Standalone root", folderId = null,
            revisionDate = "2026-11-18T00:00:00Z",
            login = CipherLoginApiData(totp = SECRET)), 909)
        val id = db.secureItemDao().insertItem(source)
        assertEquals(SecureItemOwnership.Bitwarden(909, "standalone-cipher"),
            awaitAll(model, setOf(id)).single().resolveOwnership())
        assertFiltered(model, TotpCategoryFilter.BitwardenVaultUncategorized(909), setOf(id))
        assertFiltered(model, TotpCategoryFilter.Local, emptySet())
    }

    @Test fun matchingStoredCipherCollapsesVirtualOtpButKeepsIndependentLocalCopy() = withModel { db, model ->
        val source = password("Matched remote", cipher = "shared-cipher")
        db.passwordEntryDao().insertPasswordEntry(source)
        val data = Json.encodeToString(TotpData(secret = SECRET, issuer = source.website,
            accountName = source.username))
        val stored = SecureItem(itemType = ItemType.TOTP, title = source.title, itemData = data,
            bitwardenVaultId = 909, bitwardenCipherId = "shared-cipher", syncStatus = "SYNCED")
        val remoteId = db.secureItemDao().insertItem(stored)
        val localId = db.secureItemDao().insertItem(stored.asMonicaLocalCopy(null).copy(title = "Local copy"))
        awaitAll(model, setOf(remoteId, localId))
        assertFiltered(model, TotpCategoryFilter.BitwardenVault(909), setOf(remoteId))
        assertFiltered(model, TotpCategoryFilter.Local, setOf(localId))
    }

    @Test fun localAndKeePassPasswordsRemainInTheirOwnSources() = withModel { db, model ->
        val local = password("Local password", null).copy(bitwardenVaultId = null, bitwardenRevisionDate = null)
        val localId = db.passwordEntryDao().insertPasswordEntry(local)
        val keepassId = db.passwordEntryDao().insertPasswordEntry(local.copy(title = "KeePass password",
            keepassDatabaseId = 808, keepassEntryUuid = "native-entry"))
        awaitAll(model, setOf(-localId, -keepassId))
        assertFiltered(model, TotpCategoryFilter.Local, setOf(-localId))
        assertFiltered(model, TotpCategoryFilter.KeePassDatabase(808), setOf(-keepassId))
        assertFiltered(model, TotpCategoryFilter.BitwardenVault(909), emptySet())
    }

    private fun withModel(block: suspend (PasswordDatabase, TotpViewModel) -> Unit) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        // No application context means no persisted filter or Bitwarden singleton mutation.
        val model = TotpViewModel(SecureItemRepository(db.secureItemDao()),
            PasswordRepository(db.passwordEntryDao()), strings = AppLocaleStringResolver(context),
            sensitiveValueEncryptor = takagi.ru.monica.security.SensitiveValueEncryptor { it })
        try { block(db, model) } finally {
            model.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            db.close()
        }
    }

    private suspend fun awaitAll(model: TotpViewModel, ids: Set<Long>): List<SecureItem> =
        withTimeout(10_000) { model.allTotpItems.first { rows -> rows.map { it.id }.toSet() == ids } }

    private suspend fun assertFiltered(model: TotpViewModel, filter: TotpCategoryFilter, ids: Set<Long>) {
        // A nonempty All result is a barrier: an empty assertion cannot accept
        // an old empty emission from the previous source filter.
        val allIds = model.allTotpItems.value.map { it.id }.toSet()
        require(allIds.isNotEmpty())
        model.setCategoryFilter(TotpCategoryFilter.All)
        withTimeout(10_000) {
            model.parsedTotpState.first { it.isReady && it.items.map { row -> row.item.id }.toSet() == allIds }
        }
        model.setCategoryFilter(filter)
        val rows = withTimeout(10_000) {
            model.parsedTotpState.first { state -> state.isReady && state.items.map { it.item.id }.toSet() == ids }
        }.items.map { it.item }
        assertEquals(ids, rows.map { it.id }.toSet())
    }

    private fun password(title: String, cipher: String?) = PasswordEntry(title = title,
        website = "https://fixture.example", username = "fixture@example.test", password = "",
        authenticatorKey = SECRET, bitwardenVaultId = 909, bitwardenCipherId = cipher,
        bitwardenRevisionDate = "2026-11-18T00:00:00Z")

    companion object { private const val SECRET = "JBSWY3DPEHPK3PXP" }
}

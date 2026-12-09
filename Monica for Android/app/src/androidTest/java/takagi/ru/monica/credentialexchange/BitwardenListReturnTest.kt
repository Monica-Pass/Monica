package takagi.ru.monica.credentialexchange

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.service.*
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.EmbeddedWalletContent
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.*
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate
import takagi.ru.monica.ui.password.MappingTransferDecision
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel

class BitwardenListReturnTest {
    private fun scenario(block: suspend TransferFixture.(PasswordViewModel) -> Unit) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val security = SecurityManager(context)
        val master = LocalBitwardenMoveIssue189Test.MASTER
        assertTrue(if (security.isMasterPasswordSet()) security.unlockVaultWithPassword(master) else security.setMasterPassword(master))
        val f = TransferFixture()
        val vm = PasswordViewModel(PasswordRepository(f.db.passwordEntryDao(), passwordHistoryDao = f.db.passwordHistoryDao()),
            security, customFieldRepository = CustomFieldRepository(f.db.customFieldDao()),
            context = context, strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        try { f.block(vm) } finally { vm.viewModelScope.cancel(); f.close() }
    }

    private suspend fun TransferFixture.transfer(vm: PasswordViewModel, source: PasswordEntry, target: UnifiedMoveCategoryTarget,
        action: UnifiedMoveAction, gate: PasswordMoveSourceDeleteGate): Long {
        val selection = listOf(source)
        requirePortableBitwardenBatchSources(context, action, target, selection, PasswordBatchAggregateSelection())
        assertFalse(reviewPasswordTransferBeforeWrite(context, vm, gate, target, emptyMap(), selection, action, passwordOnly = true))
        if (action == UnifiedMoveAction.COPY) {
            val result = executePasswordBatchCopy(context, selection, target, resolvePasswordBatchMoveTargetRouting(target),
                vm::copyPasswordToMonicaLocal, { original, copy ->
                    if (gate.reviewedNotes?.covers(original.id) == true) vm.copyPasswordForBatch(original, target, gate) else {
                        val inserted = kotlinx.coroutines.CompletableDeferred<Long?>()
                        vm.addPasswordEntryWithResult(copy, passwordAlreadyEncrypted = true, skipCategoryBinding = true,
                            onEntryPersisted = { vm.materializeEntryCopySideTables(original.id, it) }) { inserted.complete(it) }
                        inserted.await()
                    }
                }, { error("unexpected MDBX target") }, vm::buildEncryptedPasswordCopy, vm::rollbackPasswordTransferTargetAwait)
            assertEquals(0, result.failedCount)
            return result.copiedEntryIds.single()
        }
        return when (target) {
            is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> {
                vm.movePasswordsToBitwardenFolderAwait(listOf(source.id), target.vaultId, "", gate)
                source.id
            }
            UnifiedMoveCategoryTarget.Uncategorized -> vm.moveBitwardenPasswordToMonicaLocal(source, null).getOrThrow()
            else -> error("unexpected move target")
        }
    }

    private suspend fun TransferFixture.roundTrip(vm: PasswordViewModel, action: UnifiedMoveAction, withNote: Boolean,
        pull: Boolean = false, preserve: Boolean = true, freshDownload: Boolean = false,
        normalizedReply: Boolean = false) {
        val dao = db.passwordEntryDao()
        val notes = db.secureItemDao()
        val note = if (withNote) {
            val id = notes.insertItem(SecureItem(itemType = ItemType.NOTE, title = "$prefix-note",
                itemData = """{"content":"separate note fixture","tags":["private"],"isMarkdown":true,"customFields":[{"label":"Extra","value":"detail","type":"HIDDEN"}]}"""))
            requireNotNull(notes.getItemById(id))
        } else null
        val vault = requireNotNull(db.bitwardenVaultDao().getVaultById(bitwarden().databaseId!!))
        // A real Vaultwarden create reply includes explicit null alternate types, a null root
        // folder, empty collections and a scalar mirror of the first encrypted website.
        val requestAtCreate = kotlinx.coroutines.CompletableDeferred<JSONObject>()
        if (normalizedReply) server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val response = remote.dispatch(request)
                if (request.method == "POST" && request.path == "/ciphers") {
                    val cipher = remote.created.single()
                    requestAtCreate.complete(JSONObject(cipher.toString()))
                    for (key in listOf("folderId", "bankAccount", "driversLicense", "passport", "attachments")) cipher.put(key, JSONObject.NULL)
                    cipher.remove("encryptedFor")
                    cipher.put("collectionIds", org.json.JSONArray()).put("passwordHistory", org.json.JSONArray())
                    val login = cipher.getJSONObject("login")
                    login.put("uri", login.getJSONArray("uris").getJSONObject(0).getString("uri"))
                    response.setBody(cipher.toString())
                }
                return response
            }
        }
        val target = UnifiedMoveCategoryTarget.BitwardenVaultTarget(vault.id)
        val src = dao.insertPasswordEntry(PasswordEntry(title = "$prefix-login", username = "test", website = if (normalizedReply) website else "",
            password = security.encryptData("synthetic password"), notes = "inline fixture", boundNoteId = note?.id))
        suspend fun row(id: Long) = requireNotNull(dao.getPasswordEntryById(id))
        val before = row(src)
        var reviewed = 0
        val gate = PasswordMoveSourceDeleteGate(reviewDecision = { report, isCopy, canPreserve ->
            assertTrue(withNote)
            assertEquals(action == UnifiedMoveAction.COPY, isCopy)
            assertTrue(report.reviewingBoundNotes && canPreserve)
            assertEquals(listOf(src), report.degradations.filter { it.role == EntryFieldRole.LINK_REFS }.map { it.entryId })
            reviewed++
            if (preserve) MappingTransferDecision.PRESERVE else MappingTransferDecision.OMIT
        }) { error("Unexpected second review") }
        if (withNote) {
            val cancel = PasswordMoveSourceDeleteGate { false }
            val failure = runCatching { transfer(vm, before, target, action, cancel) }.exceptionOrNull()
            assertTrue("Cancellation must be offered before any writes: ${failure?.javaClass?.simpleName}", failure is PasswordMoveAbortedSourcesPreservedException)
            assertEquals(before, row(src))
            assertEquals(note, notes.getItemById(note!!.id))
            assertTrue(remote.created.isEmpty())
        }
        val dest = transfer(vm, before, target, action, gate)
        assertEquals(if (withNote) 1 else 0, reviewed)
        if (action == UnifiedMoveAction.COPY) assertEquals(before, row(src))
        val sync = BitwardenSyncService(context)
        assertEquals(UploadResult.Success(1, 0), sync.uploadLocalEntries(vault, accessToken, vaultKey))
        if (normalizedReply) {
            val request = requestAtCreate.await()
            assertTrue("The root folder has no wire ID", request.isNull("folderId"))
            assertEquals(0, java.time.Instant.parse(request.getJSONObject("login").getString("passwordRevisionDate")).nano % 1_000_000)
        }
        val wire = remote.created.single()
        val wireId = wire.getString("id")
        assertEquals("inline fixture", BitwardenCrypto.decryptToString(wire.getString("notes"), vaultKey))
        assertFalse(wire.has("boundNoteId"))
        val fields = wire.optJSONArray("fields")
        assertEquals(if (withNote && preserve) 1 else 0, fields?.length() ?: 0)
        if (withNote && preserve) {
            val field = fields!!.getJSONObject(0)
            assertEquals(1, field.getInt("type"))
            assertEquals(EmbeddedWalletContent.fieldName(EmbeddedWalletContent.Kind.NOTE),
                BitwardenCrypto.decryptToString(field.getString("name"), vaultKey))
            val snapshot = JSONObject(BitwardenCrypto.decryptToString(field.getString("value"), vaultKey))
            assertTrue(snapshot.getBoolean("fromBoundNote"))
            assertFalse(snapshot.has("boundNoteId"))
            assertEquals(note!!.title, snapshot.getString("title"))
            assertEquals("separate note fixture", snapshot.getJSONObject("data").getString("content"))
            assertFalse(wire.toString().contains("separate note fixture"))
        }
        if (freshDownload) dao.deletePasswordEntryById(dest)
        if (pull || freshDownload) assertTrue(sync.fullSync(vault, accessToken, vaultKey) is SyncResult.Success)
        val uploaded = requireNotNull(dao.getByBitwardenCipherIdInVault(vault.id, wireId))
        assertEquals(wireId, uploaded.bitwardenCipherId)
        assertEquals(if (freshDownload) null else note?.id, uploaded.boundNoteId)
        val localId = transfer(vm, uploaded, UnifiedMoveCategoryTarget.Uncategorized, action,
            PasswordMoveSourceDeleteGate { error("unexpected review on return") })
        val local = row(localId)
        assertNull(local.bitwardenVaultId)
        assertEquals("synthetic password", security.decryptData(local.password))
        assertEquals("inline fixture", local.notes)
        if (normalizedReply) assertEquals(before.website, local.website)
        if (freshDownload && preserve && note != null) {
            val restored = requireNotNull(notes.getItemById(requireNotNull(local.boundNoteId)))
            assertNotEquals(note.id, restored.id)
            assertEquals(note.title, restored.title)
            assertEquals(note.itemData, restored.itemData)
        } else assertEquals(note?.id, local.boundNoteId)
        note?.let { assertEquals(it, notes.getItemById(it.id)) }
        val delete = db.bitwardenPendingOperationDao().findActiveDeleteByCipher(vault.id, wireId)
        if (action == UnifiedMoveAction.MOVE) {
            assertNull(dao.getPasswordEntryById(uploaded.id))
            assertNotNull(delete)
        } else {
            assertEquals(uploaded, row(uploaded.id))
            assertNull(delete)
        }
    }

    @Test fun moveBackImmediatelyAfterAcknowledgment() = scenario { roundTrip(it, UnifiedMoveAction.MOVE, false) }
    @Test fun moveBoundNoteAndWebsiteBackFromVaultwardenStyleRootReplyWithoutPull() =
        scenario { roundTrip(it, UnifiedMoveAction.MOVE, true, normalizedReply = true) }
    @Test fun moveBackAfterFullSyncControl() = scenario { roundTrip(it, UnifiedMoveAction.MOVE, false, pull = true) }
    @Test fun confirmedMoveKeepsSeparateNoteOnDevice() = scenario { roundTrip(it, UnifiedMoveAction.MOVE, true, pull = true) }
    @Test fun confirmedCopyRestoresAnIndependentBindingFromTheWire() = scenario { roundTrip(it, UnifiedMoveAction.COPY, true, freshDownload = true) }
    @Test fun omittingOnlyTransfersThePasswordAndKeepsTheOriginalNote() = scenario { roundTrip(it, UnifiedMoveAction.MOVE, true, preserve = false) }

    @Test fun incompleteCreateAcknowledgmentCannotAuthorizeMovingOrDeleting() = scenario { vm ->
        val vault = requireNotNull(db.bitwardenVaultDao().getVaultById(bitwarden().databaseId!!))
        val dao = db.passwordEntryDao()
        val id = dao.insertPasswordEntry(PasswordEntry(title = prefix, username = "fixture", website = "",
            password = security.encryptData("fixture"), bitwardenVaultId = vault.id))
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val response = remote.dispatch(request)
                return if (request.method == "POST" && request.path == "/ciphers") {
                    val ack = JSONObject(remote.created.single().toString()).apply { remove("login") }
                    MockResponse().setBody(ack.toString())
                } else response
            }
        }
        val sync = BitwardenSyncService(context)
        assertEquals(UploadResult.Success(1,0), sync.uploadLocalEntries(vault, accessToken, vaultKey))
        val source = requireNotNull(dao.getPasswordEntryById(id))
        val cipher = requireNotNull(source.bitwardenCipherId)
        val failed = runCatching { transfer(vm, source, UnifiedMoveCategoryTarget.Uncategorized, UnifiedMoveAction.MOVE,
            PasswordMoveSourceDeleteGate { true }) }
        assertEquals(context.getString(takagi.ru.monica.R.string.transfer_sync_before_return), failed.exceptionOrNull()?.message)
        assertEquals(source, dao.getPasswordEntryById(id))
        assertNull(db.bitwardenPendingOperationDao().findActiveDeleteByCipher(vault.id, cipher))
        assertEquals(1, remote.created.size)
    }

    @Test fun staleSelectionFromBeforeCloudIdCannotDeleteAConfirmedUpload() = scenario { vm ->
        val vault = requireNotNull(db.bitwardenVaultDao().getVaultById(bitwarden().databaseId!!))
        val dao = db.passwordEntryDao()
        val id = dao.insertPasswordEntry(PasswordEntry(title = prefix, username = "", website = "",
            password = security.encryptData("fixture"), bitwardenVaultId = vault.id))
        val stale = requireNotNull(dao.getPasswordEntryById(id))
        val sync = BitwardenSyncService(context)
        assertEquals(UploadResult.Success(1, 0), sync.uploadLocalEntries(vault, accessToken, vaultKey))
        val current = requireNotNull(dao.getPasswordEntryById(id))
        assertNull(stale.bitwardenCipherId)
        val cipher = requireNotNull(current.bitwardenCipherId)
        assertTrue(vm.moveBitwardenPasswordToMonicaLocal(stale, null).isFailure)
        assertEquals(current, dao.getPasswordEntryById(id))
        assertNull(db.bitwardenPendingOperationDao().findActiveDeleteByCipher(vault.id, cipher))
    }
}

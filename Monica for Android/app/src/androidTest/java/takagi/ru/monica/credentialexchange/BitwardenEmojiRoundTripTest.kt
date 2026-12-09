package takagi.ru.monica.credentialexchange

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.service.*
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.components.*
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate
import takagi.ru.monica.ui.reviewPasswordTransferBeforeWrite
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.viewmodel.PasswordViewModel

/** Local list transfer -> authenticated Bitwarden create -> discard this synthetic projection
 * -> real full sync. An existing Room icon cannot satisfy the fresh-download assertions. */
class BitwardenEmojiRoundTripTest {
    private val glyph = "👩🏽‍💻"
    private val replacement = "🇯🇵"

    private suspend fun exercise(copy: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
        val manager = SecurityManager(context)
        val master = LocalBitwardenMoveIssue189Test.MASTER
        assertTrue(if (manager.isMasterPasswordSet()) manager.unlockVaultWithPassword(master) else manager.setMasterPassword(master))
        val f = TransferFixture()
        val dao = f.db.passwordEntryDao()
        val vm = PasswordViewModel(PasswordRepository(dao, passwordHistoryDao = f.db.passwordHistoryDao()),
            f.security, customFieldRepository = CustomFieldRepository(f.db.customFieldDao()),
            context = context, strings = AppLocaleStringResolver(context), runStartupMaintenance = false)
        try {
            val target = f.bitwarden()
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(target.databaseId))
            val dest = UnifiedMoveCategoryTarget.BitwardenVaultTarget(vault.id)
            val title = f.prefix + "-emoji"
            val id = dao.insertPasswordEntry(PasswordEntry(title = title, website = "", username = "fixture",
                password = f.security.encryptData("synthetic secret"), customIconType = "EMOJI", customIconValue = glyph))
            val original = requireNotNull(dao.getPasswordEntryById(id))
            // A protected user field deliberately duplicates both the marker name and its value.
            val sameName = BitwardenEmojiIcon.FIELD_PREFIX + glyph
            f.db.customFieldDao().insert(CustomField(entryId = id, title = sameName, value = "true", isProtected = true))
            val sourceFields = f.db.customFieldDao().getFieldsByEntryIdSync(id)
            val gate = PasswordMoveSourceDeleteGate { error("Unexpected loss review for a portable emoji") }
            if (!copy) {
                val imageId = dao.insertPasswordEntry(original.copy(id = 0, title = f.prefix + "-image",
                    customIconType = "UPLOADED", customIconValue = "synthetic.png"))
                val image = requireNotNull(dao.getPasswordEntryById(imageId))
                val cancel = PasswordMoveSourceDeleteGate { report ->
                    assertEquals(listOf(imageId), report.degradations.map { it.entryId }); false
                }
                val result = runCatching { reviewPasswordTransferBeforeWrite(context, vm, cancel, dest, emptyMap(),
                    listOf(original, image), UnifiedMoveAction.MOVE, passwordOnly = true) }
                assertTrue(result.exceptionOrNull() is takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException)
                assertEquals(original, dao.getPasswordEntryById(id))
                assertEquals(image, dao.getPasswordEntryById(imageId))
                assertTrue(f.importedPasswords(target).isEmpty())
            }
            assertFalse(reviewPasswordTransferBeforeWrite(context, vm, gate, dest, emptyMap(), listOf(original),
                if (copy) UnifiedMoveAction.COPY else UnifiedMoveAction.MOVE, passwordOnly = true))
            val targetId = if (copy) requireNotNull(vm.copyPasswordForBatch(original, dest)) else {
                vm.movePasswordsToBitwardenFolderAwait(listOf(id), vault.id, "", gate)
                id
            }
            val sync = BitwardenSyncService(context)
            assertEquals(UploadResult.Success(1, 0), sync.uploadLocalEntries(vault, f.accessToken, f.vaultKey))
            val wire = f.remote.created.single()
            val wireId = wire.getString("id")
            assertFalse(wire.toString().contains(glyph))
            fun plainFields(): List<Triple<String, String, Int>> {
                val fields = wire.getJSONArray("fields")
                return (0 until fields.length()).map { i -> fields.getJSONObject(i).let {
                    Triple(BitwardenCrypto.decryptToString(it.getString("name"), f.vaultKey),
                        BitwardenCrypto.decryptToString(it.getString("value"), f.vaultKey), it.getInt("type"))
                } }
            }
            assertTrue(Triple(sameName, "true", 1) in plainFields())
            assertTrue(Triple(sameName, "true", 2) in plainFields())
            assertEquals(wireId, dao.getPasswordEntryById(targetId)?.bitwardenCipherId)
            dao.deletePasswordEntryById(targetId)
            suspend fun pull() {
                val result = sync.fullSync(vault, f.accessToken, f.vaultKey)
                assertTrue(result.toString(), result is SyncResult.Success)
            }
            suspend fun downloaded() = requireNotNull(dao.getByBitwardenCipherIdInVault(vault.id, wireId))
            suspend fun verify(value: String?) {
                val row = downloaded()
                assertEquals(if (value == null) "NONE" else "EMOJI", row.customIconType)
                assertEquals(value, row.customIconValue)
                assertEquals(title, row.title)
                assertEquals("fixture", row.username)
                assertEquals("synthetic secret", f.security.decryptData(row.password))
                val field = f.db.customFieldDao().getFieldsByEntryIdSync(row.id).single { it.title == sameName }
                assertTrue(field.isProtected)
                assertEquals("true", f.security.decryptDataIfMonicaCiphertext(field.value))
            }
            pull()
            verify(glyph)
            if (copy) {
                assertNotEquals(id, downloaded().id)
                assertEquals(original, dao.getPasswordEntryById(id))
                assertEquals(sourceFields, f.db.customFieldDao().getFieldsByEntryIdSync(id))
            } else {
                var revision = 10
                fun nextRevision() = "2026-11-${revision++}T00:00:00.000Z"
                // The real client GETs the baseline, sends a revision-bound PUT, then verifies a readback.
                f.server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        if (request.method != "PUT" || request.path != "/ciphers/$wireId") return f.remote.dispatch(request)
                        val body = JSONObject(request.body.readUtf8())
                        val r = nextRevision()
                        body.keys().forEach { k -> if (k != "lastKnownRevisionDate") wire.put(k, body.get(k)) }
                        wire.put("revisionDate", r)
                        return MockResponse().setBody(wire.toString())
                    }
                }
                suspend fun edit(value: String?) {
                    dao.update(downloaded().copy(customIconType = if (value == null) "NONE" else "EMOJI",
                        customIconValue = value, bitwardenLocalModified = true))
                    assertEquals(UploadResult.Success(1, 0), sync.uploadModifiedEntries(vault, f.accessToken, f.vaultKey))
                    assertTrue(Triple(sameName, "true", 1) in plainFields())
                }
                edit(replacement)
                assertEquals(listOf(BitwardenEmojiIcon.FIELD_PREFIX + replacement), plainFields().filter { it.third == 2 }.map { it.first })
                // Simulate an older Monica projection: it has not made any local icon choice.
                // Editing its notes must not erase a marker that exists on the server.
                dao.update(downloaded().copy(notes = "Synthetic note edit", customIconType = "NONE",
                    customIconValue = null, customIconUpdatedAt = 0, bitwardenLocalModified = true))
                assertEquals(UploadResult.Success(1, 0), sync.uploadModifiedEntries(vault, f.accessToken, f.vaultKey))
                pull()
                verify(replacement)
                // Simulate removing only the compatibility checkbox in another Bitwarden client.
                val fields = wire.getJSONArray("fields")
                wire.put("fields", JSONArray((0 until fields.length()).map(fields::getJSONObject).filter { it.getInt("type") != 2 }))
                wire.put("revisionDate", nextRevision())
                pull()
                verify(null)
                edit(glyph)
                edit(null)
                assertTrue(plainFields().none { it.third == 2 })
                // An old device-only emoji has no accepted remote marker; unrelated remote edits keep it.
                dao.update(downloaded().copy(customIconType = "EMOJI", customIconValue = glyph))
                wire.put("revisionDate", nextRevision())
                pull()
                verify(glyph)
            }
        } finally { vm.viewModelScope.cancel(); f.close() }
    }

    @Test fun listMoveUploadsRestoresChangesAndClearsOnlyTheEmoji() = runBlocking { exercise(false) }
    @Test fun listCopyRetainsItsSourceAndRestoresTheEmojiFromTheWire() = runBlocking { exercise(true) }
}

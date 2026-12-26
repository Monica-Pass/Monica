package takagi.ru.monica.bitwarden

import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import okhttp3.RequestBody.Companion.toRequestBody
import takagi.ru.monica.bitwarden.api.BitwardenApiFactory
import takagi.ru.monica.bitwarden.crypto.BitwardenV2Registration
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.BitwardenSyncQueueSnapshot
import takagi.ru.monica.bitwarden.sync.queueIdentity
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.service.*
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.data.model.ProjectCredentialGroup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.ServerTransport
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.util.TotpGenerator

/** Production service, actual HTTP and Room, using only synthetic accounts and records. */
@RunWith(AndroidJUnit4::class)
class BitwardenCipherDocumentInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val db get() = PasswordDatabase.getDatabase(context)

    @Test fun modernFieldAndSealedItemKeysSurviveSyncEditAndFreshServiceRead(): Unit = runBlocking {
        scenario {
            for (algorithm in listOf(-70000L, -70010L)) for (sealed in listOf(false, true)) {
                val id = "modern-$algorithm-$sealed"
                val itemKey = SymmetricCryptoKey(ByteArray(32) { (it + 9).toByte() }, byteArrayOf(),
                    algorithm, ByteArray(16) { (it + 1).toByte() }, setOf(3L, 4L))
                try {
                    fun enc(value: String) = JsonPrimitive(BitwardenCrypto.encryptString(value, itemKey))
                    val source = buildJsonObject {
                        put("id", id); put("type", 1); put("revisionDate", revision1)
                        put("key", BitwardenCrypto.wrapSymmetricKey(itemKey, key))
                        put("encryptedByKeyId", BitwardenCipherKeyResolver.legacyWrappingKeyId(key))
                        put("favorite", false); put("reprompt", 0)
                        if (sealed) put("data", BitwardenSealedCipher.seal(modernDocument(), itemKey))
                        else {
                            put("name", enc("Modern login")); put("notes", enc("Original note"))
                            put("login", buildJsonObject { put("username", enc("synthetic-user")); put("password", enc("synthetic-secret")) })
                            put("fields", JsonArray(listOf(buildJsonObject { put("name", enc("custom")); put("value", enc("retained")); put("type", 1) })))
                        }
                    }
                    remote[id] = source
                    assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                    val row = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id))
                    assertEquals("synthetic-secret", security.decryptData(row.password))
                    assertEquals("retained", db.customFieldDao().getFieldsByEntryIdSync(row.id).single { it.title == "custom" }.value)
                    assertEquals(source, BitwardenCipherSourceStore(context).read(vault, id, revision1) { active }?.sourceDocument)
                    db.passwordEntryDao().update(row.copy(notes = "Edited note", bitwardenLocalModified = true))
                    val sent = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                    assertEquals(1, sent.uploaded); assertEquals(0, sent.failed)
                    val stored = remote.getValue(id)
                    assertEquals(source["key"], stored["key"])
                    val projected = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(stored), itemKey)
                    assertEquals("Edited note", BitwardenCrypto.decryptToString(projected.notes!!, itemKey))
                    if (sealed) {
                        assertTrue(BitwardenSealedCipher.isSealedData(stored["data"]))
                        assertEquals("keep", openedModernDocument(stored, itemKey).getValue("content").jsonObject["futureContent"]?.jsonPrimitive?.content)
                        assertTrue(stored["name"] == JsonNull)
                    }
                    val fresh = BitwardenSyncService(context, sessionIsActive = { _, candidate -> active && candidate === key })
                    assertTrue(fresh.fullSync(vault, token, key) is SyncResult.Success)
                    assertEquals("Edited note", db.passwordEntryDao().getPasswordEntryById(row.id)?.notes)
                    assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(row.id)).bitwardenLocalModified)
                    val latest = requireNotNull(db.passwordEntryDao().getPasswordEntryById(row.id))
                    db.passwordEntryDao().update(latest.copy(password = security.encryptData("changed-secret"), bitwardenLocalModified = true))
                    val passwordEdit = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                    assertEquals(1, passwordEdit.uploaded); assertEquals(0, passwordEdit.failed)
                    val changed = BitwardenCipherDocument.project(BitwardenCipherDocument.decode(remote.getValue(id)), itemKey)
                    assertEquals("changed-secret", BitwardenCrypto.decryptToString(changed.login!!.password!!, itemKey))
                    assertEquals(1, changed.passwordHistory!!.jsonArray.size)
                    assertEquals("synthetic-secret", BitwardenPasswordHistory.decode(changed.passwordHistory, itemKey).single().password)
                    assertEquals(1, db.passwordHistoryDao().getHistoryByEntryIdSync(row.id).size)
                    val historyId = db.passwordHistoryDao().getHistoryByEntryIdSync(row.id).single().id
                    assertTrue(fresh.fullSync(vault, token, key) is SyncResult.Success)
                    assertEquals(historyId, db.passwordHistoryDao().getHistoryByEntryIdSync(row.id).single().id)
                    val historyStore = BitwardenPasswordHistoryStore(context)
                    assertTrue(historyStore.deleteHistory(historyId))
                    val deletion = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                    assertEquals(1, deletion.uploaded); assertEquals(0, deletion.failed)
                    assertTrue(BitwardenCipherDocument.project(BitwardenCipherDocument.decode(remote.getValue(id)), itemKey).passwordHistory!!.jsonArray.isEmpty())
                    assertTrue(fresh.fullSync(vault, token, key) is SyncResult.Success)
                    assertTrue(db.passwordHistoryDao().getHistoryByEntryIdSync(row.id).isEmpty())
                    val current = requireNotNull(db.passwordEntryDao().getPasswordEntryById(row.id))
                    db.passwordEntryDao().update(current.copy(password = security.encryptData("third-secret"), bitwardenLocalModified = true))
                    assertEquals(1, (service.uploadModifiedEntries(vault, token, key) as UploadResult.Success).uploaded)
                    assertEquals(1, db.passwordHistoryDao().getHistoryByEntryIdSync(row.id).size)
                    assertTrue(historyStore.clear(row.id))
                    val cleared = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                    assertEquals(1, cleared.uploaded); assertEquals(0, cleared.failed)
                    assertTrue(fresh.fullSync(vault, token, key) is SyncResult.Success)
                    assertTrue(db.passwordHistoryDao().getHistoryByEntryIdSync(row.id).isEmpty())
                } finally { itemKey.clear() }
            }
        }
    }

    @Test fun sealedConflictRevocationAndCorruptEnvelopeRetainSourceAndPendingEdit(): Unit = runBlocking {
        scenario {
            val id = "sealed-protection"
            remote[id] = buildJsonObject {
                put("id", id); put("type", 1); put("revisionDate", revision1)
                put("favorite", false); put("reprompt", 0); put("data", BitwardenSealedCipher.seal(modernDocument(), key))
            }
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val original = remote.getValue(id)
            val before = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id))
            val broken = Json.parseToJsonElement(original.getValue("data").jsonPrimitive.content).jsonObject
            remote[id] = JsonObject(original + ("revisionDate" to JsonPrimitive(revision2)) +
                ("data" to JsonPrimitive(JsonObject(broken + ("envelope" to JsonPrimitive("AA=="))).toString())))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(before, db.passwordEntryDao().getPasswordEntryById(before.id))
            assertEquals(original, BitwardenCipherSourceStore(context).read(vault, id, revision1) { active }?.sourceDocument)
            assertNull(db.bitwardenCipherSourceDao().get(vault.id, id, revision2))
            remote[id] = original
            db.passwordEntryDao().update(before.copy(notes = "Pending sealed note", bitwardenLocalModified = true))
            updateStatus = 409
            val conflict = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(1, conflict.failed); assertEquals(0, conflict.uploaded)
            assertEquals(original, remote.getValue(id))
            assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(before.id)).bitwardenLocalModified)
            bodies.clear(); updateStatus = 200; revokeOnCipherGet = true
            runCatching { service.uploadModifiedEntries(vault, token, key) }
            assertTrue(bodies.isEmpty())
            assertEquals(original, remote.getValue(id))
            assertEquals("Pending sealed note", db.passwordEntryDao().getPasswordEntryById(before.id)?.notes)
        }
    }

    private fun modernDocument() = Json.parseToJsonElement("""{"version":"1","content":{"name":"Modern login","notes":"Original note","futureContent":"keep","typeData":{"type":"login","username":"synthetic-user","password":"synthetic-secret","uris":[],"fido2Credentials":[]},"fields":[{"name":"custom","value":"retained","type":1}],"passwordHistory":[]}}""").jsonObject

    @Test fun sealedCrossVaultCopiesAreBlockedBeforeDestinationWritesAndSameAccountMoveRemainsAllowed(): Unit = runBlocking {
        scenario {
            val id = "sealed-transfer"
            remote[id] = buildJsonObject {
                put("id", id); put("type", 1); put("revisionDate", revision1)
                put("favorite", false); put("reprompt", 0); put("data", BitwardenSealedCipher.seal(modernDocument(), key))
            }
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val source = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id))
            val model = takagi.ru.monica.viewmodel.PasswordViewModel(
                takagi.ru.monica.repository.PasswordRepository(db.passwordEntryDao(), categoryDao = db.categoryDao(), bitwardenFolderDao = db.bitwardenFolderDao()),
                security, customFieldRepository = takagi.ru.monica.repository.CustomFieldRepository(db.customFieldDao()),
                context = context, strings = takagi.ru.monica.utils.AppLocaleStringResolver(context))
            val before = db.passwordEntryDao().getAllPasswordEntriesSync()
            try {
                assertTrue(runCatching {
                    takagi.ru.monica.ui.requirePortableBitwardenBatchSources(context,
                        takagi.ru.monica.ui.components.UnifiedMoveAction.COPY,
                        takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget.KeePassDatabaseTarget(999),
                        listOf(source), takagi.ru.monica.ui.PasswordBatchAggregateSelection())
                }.isFailure)
                assertTrue(runCatching { model.copyPasswordToMonicaLocal(source, null) }.isFailure)
                assertTrue(runCatching { model.buildEncryptedPasswordCopy(source,
                    takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget.BitwardenVaultTarget(vault.id + 1000)) }.isFailure)
                assertTrue(runCatching { BitwardenTransferGuard.requirePortable(context, source, vault.id + 1, copy = false) }.isFailure)
                BitwardenTransferGuard.requirePortable(context, source, vault.id, copy = false)
                val passkey = takagi.ru.monica.data.PasskeyEntry(credentialId = "synthetic", rpId = "example.invalid",
                    rpName = "Synthetic", userId = "synthetic", userName = "synthetic", userDisplayName = "Synthetic",
                    publicKey = "", privateKeyAlias = "", bitwardenVaultId = vault.id, bitwardenCipherId = id)
                assertTrue(runCatching { BitwardenTransferGuard.requirePortable(context, passkey) }.isFailure)
                BitwardenTransferGuard.requirePortable(context, passkey, vault.id, copy = false)
                assertTrue(runCatching { BitwardenTransferGuard.requirePortable(context, source.copy(bitwardenRevisionDate = null)) }.isFailure)
                assertEquals(before, db.passwordEntryDao().getAllPasswordEntriesSync())
                assertTrue(bodies.isEmpty())
                val stored = requireNotNull(db.bitwardenCipherSourceDao().get(vault.id, id, revision1))
                try {
                    db.bitwardenCipherSourceDao().retain(vault.id, id, "absent", "absent")
                    assertTrue(runCatching { model.copyPasswordToMonicaLocal(source, null) }.isFailure)
                } finally { db.bitwardenCipherSourceDao().put(stored) }
                // seed() includes unknown envelope, login and history members. A field-based
                // copy must reject those too, even though the document is not sealed.
                seed("legacy-unknown", 1)
                remote["legacy-transfer"] = buildJsonObject {
                    put("id", "legacy-transfer"); put("type", 1); put("revisionDate", revision1)
                    put("name", BitwardenCrypto.encryptString("Portable login", key))
                    putJsonObject("login") {
                        put("username", BitwardenCrypto.encryptString("synthetic-user", key))
                        put("password", BitwardenCrypto.encryptString("synthetic-secret", key))
                    }
                }
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                val unknown = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "legacy-unknown"))
                val rejection = runCatching { BitwardenTransferGuard.requirePortable(context, unknown) }.exceptionOrNull()
                assertEquals(takagi.ru.monica.R.string.transfer_unsupported_records, (rejection as VaultTransferBlocked).reason)
                val legacy = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "legacy-transfer"))
                BitwardenTransferGuard.requirePortable(context, legacy)
                assertEquals(remote.getValue(id), BitwardenCipherSourceStore(context).read(vault, id, revision1) { active }?.sourceDocument)
                extraFolders = JsonArray(listOf(buildJsonObject { put("id", "modern-folder"); put("name", BitwardenCrypto.encryptString("Folder", key)) }))
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                val originalContent = openedModernDocument(remote.getValue(id), key).getValue("content").jsonObject
                model.movePasswordsToBitwardenFolderAwait(listOf(source.id), vault.id, "modern-folder",
                    sourceDeleteGate = takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate { true })
                assertEquals("modern-folder", db.passwordEntryDao().getPasswordEntryById(source.id)?.bitwardenFolderId)
                val move = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                assertEquals(1, move.uploaded); assertEquals(0, move.failed)
                assertEquals(JsonPrimitive("modern-folder"), remote.getValue(id)["folderId"])
                // The mapper can add Monica system fields and explicit null defaults. Require
                // every original value to survive; randomized resealing need not keep wire bytes.
                val afterContent = openedModernDocument(remote.getValue(id), key).getValue("content").jsonObject
                fun retained(before: JsonElement, after: JsonElement) {
                    when (before) {
                        is JsonObject -> before.forEach { (name, value) -> retained(value, after.jsonObject.getValue(name)) }
                        is JsonArray -> before.forEach { value -> assertTrue(after.jsonArray.any { candidate ->
                            runCatching { retained(value, candidate) }.isSuccess
                        }) }
                        else -> assertEquals(before, after)
                    }
                }
                retained(originalContent, afterContent)
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                assertEquals("modern-folder", db.passwordEntryDao().getPasswordEntryById(source.id)?.bitwardenFolderId)
            } finally { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { androidx.lifecycle.ViewModelStore().apply { put("transfer", model); clear() } } }
        }
    }

    private fun openedModernDocument(source: JsonObject, key: SymmetricCryptoKey): JsonObject {
        val container = Json.parseToJsonElement(source.getValue("data").jsonPrimitive.content).jsonObject
        val cek = BitwardenCrypto.decryptSymmetricKey(container.getValue("wrapped_cek").jsonPrimitive.content, key)
        try {
            val bytes = takagi.ru.monica.bitwarden.crypto.BitwardenCose.open(java.util.Base64.getDecoder().decode(
                container.getValue("envelope").jsonPrimitive.content), cek, document = true).bytes
            try {
                fun json(value: Any?): JsonElement = when (value) {
                    null -> JsonNull
                    is String -> JsonPrimitive(value)
                    is Long -> JsonPrimitive(value)
                    is Boolean -> JsonPrimitive(value)
                    is Map<*, *> -> JsonObject(value.entries.associate { it.key as String to json(it.value) })
                    is List<*> -> JsonArray(value.map(::json))
                    else -> error("Unexpected synthetic document value")
                }
                val tree = takagi.ru.monica.bitwarden.crypto.BitwardenCbor.decode(bytes)
                try { return json(tree).jsonObject } finally { takagi.ru.monica.bitwarden.crypto.BitwardenCbor.wipe(tree) }
            } finally { bytes.fill(0) }
        } finally { cek.clear() }
    }

    @Test fun unreadableFolderAndSendFieldsReportFailureAndRetainPreviousData(): Unit = runBlocking {
        scenario {
            fun enc(s: String) = JsonPrimitive(BitwardenCrypto.encryptString(s, key))
            val folder = JsonObject(mapOf("id" to JsonPrimitive("$account-folder"), "name" to enc("Readable folder")))
            val material = ByteArray(16) { 71 }
            val sendKey = BitwardenCrypto.deriveSendKey(material)
            val send = try {
                fun sendEnc(s: String) = JsonPrimitive(BitwardenCrypto.encryptString(s, sendKey))
                JsonObject(mapOf("id" to JsonPrimitive("$account-send"), "accessId" to JsonPrimitive("synthetic"),
                    "key" to JsonPrimitive(BitwardenCrypto.encrypt(material, key)), "type" to JsonPrimitive(0),
                    "name" to sendEnc("Readable Send"), "notes" to sendEnc("Readable notes"),
                    "text" to JsonObject(mapOf("text" to sendEnc("Readable content"))),
                    "revisionDate" to JsonPrimitive(revision1), "deletionDate" to JsonPrimitive(revision2)))
            } finally { sendKey.clear(); material.fill(0) }
            extraFolders = JsonArray(listOf(folder)); extraSends = JsonArray(listOf(send))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val originalFolder = db.bitwardenFolderDao().getFoldersByVault(vault.id).single()
            val originalSend = db.bitwardenSendDao().getSendsByVault(vault.id).single()
            val wrong = SymmetricCryptoKey(ByteArray(32) { 55 }, ByteArray(32) { 77 })
            val bad = try { JsonPrimitive(BitwardenCrypto.encryptString("corrupt", wrong)) } finally { wrong.clear() }
            extraFolders = JsonArray(listOf(JsonObject(folder + ("name" to bad))))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(originalFolder, db.bitwardenFolderDao().getFoldersByVault(vault.id).single())
            extraFolders = JsonArray(listOf(folder))
            for (field in listOf("name", "notes", "text")) {
                val patch = if (field == "text") JsonObject(mapOf("text" to bad)) else bad
                extraSends = JsonArray(listOf(JsonObject(send + (field to patch) + ("revisionDate" to JsonPrimitive(revision2)))))
                assertTrue(field, service.fullSync(vault, token, key) is SyncResult.Error)
                val actual = db.bitwardenSendDao().getSendsByVault(vault.id).single()
                assertEquals(originalSend.name, actual.name); assertEquals(originalSend.notes, actual.notes)
                assertEquals(originalSend.textContent, actual.textContent); assertEquals(revision1, actual.revisionDate)
            }
            extraSends = JsonArray(listOf(send))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
        }
    }

    @Test fun corruptEncryptedFieldsCannotReplaceReadableDataOrAcceptTheirRevision(): Unit = runBlocking {
        scenario {
            for (type in 1..4) seed("field$type", type)
            fun enc(s: String) = JsonPrimitive(BitwardenCrypto.encryptString(s, key))
            val login = remote.getValue("field1")
            remote["field1"] = JsonObject(login + ("fields" to JsonArray(listOf(JsonObject(mapOf("name" to enc("field"), "value" to enc("value"), "type" to JsonPrimitive(1)))))) +
                ("login" to JsonObject(login["login"]!!.jsonObject + ("uris" to JsonArray(listOf(JsonObject(mapOf("uri" to enc("https://synthetic.invalid"), "uriChecksum" to enc("checksum")))))))))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val originals = remote.toMap()
            val damaged = SymmetricCryptoKey(ByteArray(32) { 99 }, ByteArray(32) { 66 })
            val bad = try { JsonPrimitive(BitwardenCrypto.encryptString("damaged", damaged)) } finally { damaged.clear() }
            fun replace(value: JsonElement, path: List<String>): JsonElement {
                if (path.isEmpty()) return bad
                return if (value is JsonArray) JsonArray(value.mapIndexed { i, child -> if (i == path.first().toInt()) replace(child, path.drop(1)) else child })
                else JsonObject(value.jsonObject + (path.first() to replace(value.jsonObject.getValue(path.first()), path.drop(1))))
            }
            val cases = listOf(1 to "notes", 1 to "login.username", 1 to "login.password", 1 to "login.uris.0.uri",
                1 to "login.uris.0.uriChecksum", 1 to "passwordHistory.0.password",
                2 to "notes", 3 to "card.number", 4 to "identity.firstName")
            for ((type, path) in cases) {
                val id = "field$type"
                remote[id] = JsonObject(replace(originals.getValue(id), path.split('.')).jsonObject + ("revisionDate" to JsonPrimitive(revision2)))
                assertTrue(path, service.fullSync(vault, token, key) is SyncResult.Error)
                val bound = if (type == 1) db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id)?.bitwardenRevisionDate
                    else db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, id)?.bitwardenRevisionDate
                assertEquals(path, revision1, bound)
                assertNull(path, db.bitwardenCipherSourceDao().get(vault.id, id, revision2))
                assertEquals(path, originals[id], BitwardenCipherSourceStore(context).read(vault, id, revision1) { active }?.sourceDocument)
                remote[id] = originals.getValue(id)
            }
            assertEquals("Synthetic notes", db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "field1")?.notes)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
        }
    }

    @Test fun partialCompoundContentRetainsCompleteLocalFieldsAndRevision(): Unit = runBlocking {
        scenario {
            seed("compound-partial", 1)
            val source = remote.getValue("compound-partial")
            val metadata = takagi.ru.monica.data.model.ProjectCredentialGroup.rows(listOf(
                takagi.ru.monica.data.model.ProjectCredentialGroup.Group(username = "synthetic-user")
            )).single().metadata.raw.toString()
            remote["compound-partial"] = JsonObject(source + ("fields" to JsonArray(listOf(buildJsonObject {
                put("name", BitwardenCrypto.encryptString("monica.content.credential", key))
                put("value", BitwardenCrypto.encryptString(metadata, key)); put("type", 1)
            }))))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val before = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "compound-partial"))
            val fieldsBefore = db.customFieldDao().getFieldsByEntryIdSync(before.id)
            val readable = remote.getValue("compound-partial")
            val wrong = SymmetricCryptoKey(ByteArray(32) { 21 }, ByteArray(32) { 43 })
            val bad = try { JsonPrimitive(BitwardenCrypto.encryptString("opaque", wrong)) } finally { wrong.clear() }
            for (revision in listOf(revision1, revision2)) for (opaqueName in listOf(false, true)) {
                val oldField = readable.getValue("fields").jsonArray.single().jsonObject
                val field = JsonObject(oldField + ("value" to bad) +
                    if (opaqueName) mapOf("name" to bad) else emptyMap())
                remote["compound-partial"] = JsonObject(readable + ("revisionDate" to JsonPrimitive(revision)) +
                    ("fields" to JsonArray(listOf(field))))
                assertTrue("Compound credentials must not become ordinary partial logins", service.fullSync(vault, token, key) is SyncResult.Error)
                assertEquals(before, db.passwordEntryDao().getPasswordEntryById(before.id))
                assertEquals(fieldsBefore, db.customFieldDao().getFieldsByEntryIdSync(before.id))
                assertNull(db.bitwardenCipherSourceDao().get(vault.id, "compound-partial", revision2))
                assertEquals(readable, BitwardenCipherSourceStore(context).read(vault, "compound-partial", revision1) { active }?.sourceDocument)
                assertTrue(bodies.isEmpty())
            }
        }
    }

    @Test fun unsupportedCustomFieldFormatRetainsPreviousRecordAndReportsUnsupported(): Unit = runBlocking {
        scenario {
            seed("new-format", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val before = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "new-format"))
            val original = remote.getValue("new-format")
            remote["new-format"] = JsonObject(original + ("revisionDate" to JsonPrimitive(revision2)) +
                ("fields" to JsonArray(listOf(buildJsonObject {
                    put("name", BitwardenCrypto.encryptString("Future format field", key))
                    put("value", "7.ABC"); put("type", 1)
                }))))
            val reports = BitwardenSyncIssues(); val session = reports.begin(vault.id)
            assertTrue("Unsupported encryption must not be a successful partial download", service.fullSync(vault, token, key, session) is SyncResult.Error)
            session.finish()
            assertEquals(SyncIssueReason.UNSUPPORTED, reports.reports.value.getValue(vault.id).items.single().reason)
            assertEquals(before, db.passwordEntryDao().getPasswordEntryById(before.id))
            assertNull(db.bitwardenCipherSourceDao().get(vault.id, "new-format", revision2))
            assertTrue(bodies.isEmpty())
        }
    }

    @Test fun unauthenticatedOrInvalidTextCoreFieldsNeverReachLocalOrRemoteWrites(): Unit = runBlocking {
        scenario {
            seed("authenticated-only", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val before = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "authenticated-only"))
            val original = remote.getValue("authenticated-only")
            val valid = original.getValue("login").jsonObject.getValue("password").jsonPrimitive.content
            val cases = listOf("0." + valid.substringAfter('.').substringBeforeLast('|'),
                valid + "|ignored", BitwardenCrypto.encrypt(byteArrayOf(0xc3.toByte(), 0x28), key))
            for (bad in cases) {
                remote["authenticated-only"] = JsonObject(original + ("revisionDate" to JsonPrimitive(revision2)) +
                    ("login" to JsonObject(original.getValue("login").jsonObject + ("password" to JsonPrimitive(bad)))))
                assertTrue("Invalid authenticated text must not be accepted", service.fullSync(vault, token, key) is SyncResult.Error)
                assertEquals(before, db.passwordEntryDao().getPasswordEntryById(before.id))
                assertNull(db.bitwardenCipherSourceDao().get(vault.id, "authenticated-only", revision2))
                // Match the baseline revision so rejection proves field authentication,
                // rather than only the independent revision-conflict check.
                remote["authenticated-only"] = JsonObject(remote.getValue("authenticated-only") +
                    ("revisionDate" to JsonPrimitive(revision1)))
                db.passwordEntryDao().update(before.copy(notes = "retained local edit", bitwardenLocalModified = true))
                val upload = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                assertEquals(0, upload.uploaded); assertEquals(1, upload.failed)
                assertTrue(bodies.isEmpty())
                assertEquals("retained local edit", db.passwordEntryDao().getPasswordEntryById(before.id)?.notes)
                db.passwordEntryDao().update(before)
            }
        }
    }

    @Test fun partialTypeOneSshRetainsTheCompleteLocalCredentialAndOriginalRevision(): Unit = runBlocking {
        scenario {
            seed("ssh-partial", 1)
            val source = remote.getValue("ssh-partial")
            remote["ssh-partial"] = JsonObject(source + ("fields" to JsonArray(listOf(
                "monica_login_type" to "SSH_KEY", "monica_ssh_algorithm" to "ED25519",
                "monica_ssh_public_key" to "ssh-ed25519 synthetic-public",
                "monica_ssh_private_key" to "-----BEGIN OPENSSH PRIVATE KEY-----\nsynthetic-private\n-----END OPENSSH PRIVATE KEY-----"
            ).map { (name, value) -> buildJsonObject {
                put("name", BitwardenCrypto.encryptString(name, key))
                put("value", BitwardenCrypto.encryptString(value, key)); put("type", 1)
            } })))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val before = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "ssh-partial"))
            assertTrue(before.sshKeyData.contains("synthetic-private"))
            val readable = remote.getValue("ssh-partial")
            val wrong = SymmetricCryptoKey(ByteArray(32) { 23 }, ByteArray(32) { 45 })
            val bad = try { JsonPrimitive(BitwardenCrypto.encryptString("opaque", wrong)) } finally { wrong.clear() }
            // Private-key-only damage must not build a public-key-only replacement. If every field
            // is opaque, the old SSH recovery heuristic must not mark the clean row for re-upload.
            for (revision in listOf(revision2, revision1)) for (damage in listOf("private", "values", "pairs")) {
                remote["ssh-partial"] = JsonObject(readable + ("revisionDate" to JsonPrimitive(revision)) +
                    ("fields" to JsonArray(readable.getValue("fields").jsonArray.mapIndexed { index, field ->
                        when {
                            damage == "pairs" -> JsonObject(field.jsonObject + ("name" to bad) + ("value" to bad))
                            damage == "values" || index == 3 -> JsonObject(field.jsonObject + ("value" to bad))
                            else -> field
                        }
                    })))
                assertTrue("Incomplete SSH credentials must fail without accepting a partial projection", service.fullSync(vault, token, key) is SyncResult.Error)
                assertEquals(before, db.passwordEntryDao().getPasswordEntryById(before.id))
                assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(before.id)).bitwardenLocalModified)
                assertNull(db.bitwardenCipherSourceDao().get(vault.id, "ssh-partial", revision2))
                assertEquals(readable, BitwardenCipherSourceStore(context).read(vault, "ssh-partial", revision1) { active }?.sourceDocument)
                assertTrue(bodies.isEmpty())
            }
            // No prior row: readable credential names must still identify an incomplete SSH
            // item when every value is opaque. Do not create a misleading password projection.
            remote.remove("ssh-partial")
            remote["new-ssh"] = JsonObject(readable + ("id" to JsonPrimitive("new-ssh")) +
                ("fields" to JsonArray(readable.getValue("fields").jsonArray.map { field ->
                    JsonObject(field.jsonObject + ("value" to bad))
                })))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "new-ssh"))
            assertNull(db.bitwardenCipherSourceDao().get(vault.id, "new-ssh", revision1))
            assertTrue(bodies.isEmpty())
        }
    }

    @Test fun unreadableCustomFieldBaselineBlocksUploadWithoutChangingLocalOrRemoteData(): Unit = runBlocking {
        scenario {
            for (part in listOf("name", "value")) {
                seed("custom-$part", 1)
                val original = remote.getValue("custom-$part")
                remote["custom-$part"] = JsonObject(original + ("fields" to JsonArray(listOf(buildJsonObject {
                    put("name", BitwardenCrypto.encryptString("Synthetic custom field", key))
                    put("value", BitwardenCrypto.encryptString("Synthetic retained value", key))
                    put("type", 0)
                }))))
            }
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val readable = remote.toMap()
            val wrong = SymmetricCryptoKey(ByteArray(32) { 55 }, ByteArray(32) { 77 })
            val bad = try { JsonPrimitive(BitwardenCrypto.encryptString("unreadable-synthetic", wrong)) }
                finally { wrong.clear() }
            val localBefore = listOf("name", "value").map { part ->
                val id = "custom-$part"
                val source = remote.getValue(id)
                val field = source.getValue("fields").jsonArray.single().jsonObject
                remote[id] = JsonObject(source + ("fields" to JsonArray(listOf(JsonObject(field + (part to bad))))))
                val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id))
                    .copy(notes = "Local pending edit", bitwardenLocalModified = true)
                db.passwordEntryDao().update(entry)
                entry
            }
            val damaged = remote.toMap()
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded)
            assertEquals(2, result.failed)
            assertTrue("No PUT may send an unreadable baseline", bodies.isEmpty())
            assertEquals(damaged, remote.toMap())
            localBefore.forEach { assertEquals(it, db.passwordEntryDao().getPasswordEntryById(it.id)) }
            remote.putAll(readable)
            val retry = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(2, retry.uploaded)
            assertEquals(0, retry.failed)
            remote.values.forEach { source ->
                val fields = source.getValue("fields").jsonArray.map { field ->
                    BitwardenCrypto.decryptToString(field.jsonObject.getValue("name").jsonPrimitive.content, key) to
                        BitwardenCrypto.decryptToString(field.jsonObject.getValue("value").jsonPrimitive.content, key)
                }
                // Native URI metadata is an existing additional field, not a duplicate user field.
                assertEquals(2, fields.size)
                assertEquals("Synthetic retained value", fields.single { it.first == "Synthetic custom field" }.second)
                assertNotNull(PasswordUrlRules.decode(fields.single { it.first == PasswordUrlRules.FIELD }.second))
            }
        }
    }

    @Test fun personalItemKeyEditKeepsEnvelopeAndEveryCustomFieldReadable(): Unit = runBlocking {
        scenario {
            seed("personal-item-key", 1)
            val itemKey = SymmetricCryptoKey(ByteArray(32) { 67 }, ByteArray(32) { 98 })
            try {
                fun enc(s: String) = JsonPrimitive(BitwardenCrypto.encryptString(s, itemKey))
                val envelope = JsonPrimitive(BitwardenCrypto.encrypt(itemKey.encKey + itemKey.macKey, key))
                val original = remote.getValue("personal-item-key")
                remote["personal-item-key"] = JsonObject(original + mapOf(
                    "name" to enc("Synthetic personal entry"), "notes" to enc("Original note"), "key" to envelope,
                    "login" to buildJsonObject { put("username", enc("synthetic-user")); put("password", enc("synthetic-password")) },
                    "passwordHistory" to JsonArray(emptyList()),
                    "fields" to JsonArray(listOf("Synthetic custom field", "monica_app_package", "appPackageName", "monica_app_name", "appName").map { name ->
                        buildJsonObject { put("name", enc(name)); put("value", enc("synthetic.app")); put("type", 0) }
                    })
                ))
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "personal-item-key"))
                db.passwordEntryDao().update(entry.copy(notes = "Local edit with item key", bitwardenLocalModified = true))
                val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                assertEquals(1, result.uploaded); assertEquals(0, result.failed)
                val written = remote.getValue("personal-item-key")
                assertEquals(envelope, written["key"])
                val fields = written.getValue("fields").jsonArray
                val plain = fields.map { field ->
                    BitwardenCrypto.decryptToString(field.jsonObject.getValue("name").jsonPrimitive.content, itemKey) to
                        BitwardenCrypto.decryptToString(field.jsonObject.getValue("value").jsonPrimitive.content, itemKey)
                }
                val originalNames = setOf("Synthetic custom field", "monica_app_package", "appPackageName", "monica_app_name", "appName")
                assertEquals(6, plain.size)
                assertEquals(originalNames + PasswordUrlRules.FIELD, plain.map { it.first }.toSet())
                plain.filter { it.first in originalNames }.forEach { assertEquals("synthetic.app", it.second) }
                assertEquals(emptyList<PasswordUrlRules.Rule>(), PasswordUrlRules.decode(plain.single { it.first == PasswordUrlRules.FIELD }.second))
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                assertEquals("Local edit with item key", db.passwordEntryDao().getPasswordEntryById(entry.id)?.notes)
            } finally { itemKey.clear() }
        }
    }

    @Test fun serverNormalizingEmptyFieldsAndLegacyPrimaryUriRetiresOnlyConfirmedEdit(): Unit = runBlocking {
        scenario {
            seed("legacy-uri", 1)
            val uri = JsonPrimitive(BitwardenCrypto.encryptString("https://synthetic.example.invalid:30080/login", key))
            val source = remote.getValue("legacy-uri")
            remote["legacy-uri"] = JsonObject(source + ("login" to JsonObject(source["login"]!!.jsonObject +
                ("uri" to uri) + ("uris" to JsonArray(listOf(JsonObject(mapOf("uri" to uri, "match" to JsonPrimitive(3)))))))))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "legacy-uri"))
            assertEquals("https://synthetic.example.invalid:30080/login", entry.website)
            db.passwordEntryDao().update(entry.copy(notes = "Confirmed notes edit", bitwardenLocalModified = true))
            acknowledgmentTransform = { response ->
                val login = response["login"]!!.jsonObject
                JsonObject(response + ("fields" to (response["fields"]?.takeUnless { it == JsonNull } ?: JsonArray(emptyList()))) + ("login" to JsonObject(login +
                    ("uri" to login["uris"]!!.jsonArray.first().jsonObject.getValue("uri")))))
            }
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(1, result.uploaded)
            assertEquals(0, result.failed)
            val actual = remote.getValue("legacy-uri")
            assertEquals(source["FutureEnvelope"], actual["FutureEnvelope"])
            assertEquals(source["passwordHistory"], actual["passwordHistory"])
            assertEquals(actual["login"]!!.jsonObject["uri"], actual["login"]!!.jsonObject["uris"]!!.jsonArray.first().jsonObject["uri"])
            assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            assertEquals("Confirmed notes edit", db.passwordEntryDao().getPasswordEntryById(entry.id)?.notes)
            assertEquals(1, db.passwordEntryDao().getAllByBitwardenCipherIdInVault(vault.id, "legacy-uri").size)
        }
    }

    @Test fun newLegacyLoginWithWrappingKeyIdAndPerItemKeyIsPulled(): Unit = runBlocking {
        scenario {
            val itemKey = SymmetricCryptoKey(ByteArray(32) { 67 }, ByteArray(32) { 98 })
            try {
                fun enc(s: String) = JsonPrimitive(BitwardenCrypto.encryptString(s, itemKey))
                val wrappingId = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(byteArrayOf(0xa2.toByte(), 1, 4, 0x20, 0x58, 0x40) + key.encKey + key.macKey)
                    .take(16).joinToString("") { "%02x".format(it) }
                remote["keyguard"] = JsonObject(mapOf("id" to JsonPrimitive("keyguard"), "type" to JsonPrimitive(1),
                    "name" to enc("Synthetic Keyguard style"), "revisionDate" to JsonPrimitive(revision1),
                    "key" to JsonPrimitive(BitwardenCrypto.encrypt(itemKey.encKey + itemKey.macKey, key)),
                    "encryptedByKeyId" to JsonPrimitive(wrappingId),
                    "login" to JsonObject(mapOf("username" to enc("keyguard-user"), "password" to enc("keyguard-secret")))))
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "keyguard"))
                assertEquals("Synthetic Keyguard style", entry.title)
                assertEquals("keyguard-user", entry.username)
                assertEquals("keyguard-secret", security.decryptData(entry.password))
                assertFalse(entry.bitwardenLocalModified)
                assertNotNull(db.bitwardenCipherSourceDao().get(vault.id, "keyguard", revision1))
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                assertEquals(1, db.passwordEntryDao().getAllByBitwardenCipherIdInVault(vault.id, "keyguard").size)
            } finally { itemKey.clear() }
        }
    }

    @Test fun wrongWrappingKeyIdReportsIncompleteSyncAndRetainsReadableLocalData(): Unit = runBlocking {
        scenario {
            seed("healthy", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val healthy = db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "healthy")
            remote["wrong-key"] = JsonObject(remote.getValue("healthy") +
                ("id" to JsonPrimitive("wrong-key")) + ("encryptedByKeyId" to JsonPrimitive("00000000000000000000000000000000")))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(healthy, db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "healthy"))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "wrong-key"))
            remote.remove("wrong-key")
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
        }
    }

    @Test fun loginEditRetainsArchivedStateHistoryAndUnknownDataThroughColdPull(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val original = remote.getValue("login")
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            assertTrue(entry.isArchived)
            db.passwordEntryDao().update(entry.copy(title = "Edited synthetic login", password = security.encryptData("edited-secret"), bitwardenLocalModified = true))
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(1, result.uploaded)
            assertEquals(0, result.failed)
            val actual = remote.getValue("login")
            for (field in listOf("archivedDate", "FutureEnvelope", "attachments")) assertEquals(field, original[field], actual[field])
            val history = actual.getValue("passwordHistory").jsonArray
            assertEquals(original.getValue("passwordHistory").jsonArray, JsonArray(history.dropLast(1)))
            assertEquals(BitwardenCrypto.decryptToString(original.getValue("login").jsonObject.getValue("password").jsonPrimitive.content, key),
                BitwardenCrypto.decryptToString(history.last().jsonObject.getValue("password").jsonPrimitive.content, key))
            assertEquals(original["login"]!!.jsonObject["FutureLogin"], actual["login"]!!.jsonObject["FutureLogin"])
            assertEquals("edited-secret", BitwardenCrypto.decryptToString(actual["login"]!!.jsonObject["password"]!!.jsonPrimitive.content, key))
            assertEquals(revision1, bodies.single()["lastKnownRevisionDate"]!!.jsonPrimitive.content)
            assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
            db.passwordEntryDao().deleteAllByBitwardenVaultId(vault.id)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val cold = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            assertEquals("Edited synthetic login", cold.title)
            assertTrue(cold.isArchived)
            assertEquals("edited-secret", security.decryptData(cold.password))
        }
    }

    @Test fun noteCardAndIdentityEditsUseSameDocumentLayerAndKeepArchiveAndUnknownSections(): Unit = runBlocking {
        scenario {
            for (type in 2..4) seed("item$type", type)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val originals = remote.toMap()
            for (type in 2..4) {
                val item = requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "item$type"))
                db.secureItemDao().update(item.copy(title = "Edited item $type", bitwardenLocalModified = true))
            }
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(3, result.uploaded)
            assertEquals(0, result.failed)
            for ((id, original) in originals) {
                val actual = remote.getValue(id)
                assertEquals(original["FutureEnvelope"], actual["FutureEnvelope"])
                assertEquals(original["archivedDate"], actual["archivedDate"])
                val section = when (id) { "item2" -> "secureNote"; "item3" -> "card"; else -> "identity" }
                assertEquals(original[section]!!.jsonObject["FutureSection"], actual[section]!!.jsonObject["FutureSection"])
                assertFalse(requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, id)).bitwardenLocalModified == true)
            }
            db.secureItemDao().deleteAllByBitwardenVaultId(vault.id)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            for (type in 2..4) assertEquals("Edited item $type", db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "item$type")?.title)
        }
    }

    @Test fun blobPartialAndFutureTypesNeverReplaceAnExistingProjectionOrCreateEmptyEntries(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            remote["login"] = JsonObject(remote.getValue("login") + ("data" to JsonPrimitive("unsupported-blob")) + ("revisionDate" to JsonPrimitive(revision2)))
            remote["partial"] = JsonObject(remote.getValue("login") + ("id" to JsonPrimitive("partial")) + ("partialData" to JsonObject(mapOf("future" to JsonPrimitive(1)))))
            remote["future"] = JsonObject(remote.getValue("login") + ("id" to JsonPrimitive("future")) + ("type" to JsonPrimitive(8)))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(entry, db.passwordEntryDao().getPasswordEntryById(entry.id))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "partial"))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "future"))
            db.passwordEntryDao().update(entry.copy(title = "Pending local edit", bitwardenLocalModified = true))
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded)
            assertTrue(bodies.isEmpty())
            assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
        }
    }

    @Test fun savedConflictsAreCountedOnceAndOrdinaryFailureKeepsAppliedChanges(): Unit = runBlocking {
        scenario {
            val ids = (1..10).map { "revision-$it" }
            ids.forEach { seed(it, 1) }
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val dirtyIds = ids.take(2).toSet()
            for (id in dirtyIds) {
                val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id))
                db.passwordEntryDao().update(entry.copy(title = "Local $id", bitwardenLocalModified = true))
            }
            for (id in ids) {
                remote[id] = JsonObject(remote.getValue(id) + ("revisionDate" to JsonPrimitive(revision2)) +
                    ("name" to JsonPrimitive(BitwardenCrypto.encryptString("Remote $id", key))))
            }
            val issues = BitwardenSyncIssues()
            val session = issues.begin(vault.id)
            val upload = service.uploadModifiedEntries(vault, token, key, session) as UploadResult.Success
            assertEquals(0, upload.failed)
            assertEquals(dirtyIds, upload.conflictCipherIds)
            val previousSync = db.bitwardenVaultDao().getVaultById(vault.id)?.lastSyncAt
            val failure = service.fullSync(vault, token, key, session, precedingWriteFailures = 1,
                precedingConflictIds = upload.conflictCipherIds) as SyncResult.Error
            session.finish()
            val progress = requireNotNull(failure.partial)
            assertEquals(8, progress.ciphersUpdated)
            assertEquals(2, progress.conflictsDetected)
            assertEquals(previousSync, db.bitwardenVaultDao().getVaultById(vault.id)?.lastSyncAt)
            assertEquals(2, issues.reports.value.getValue(vault.id).items.count { it.savedConflict })
            assertEquals(2, db.bitwardenConflictBackupDao().getUnresolvedConflictsByVault(vault.id).size)

            val completed = repository.sync(vault.id) as takagi.ru.monica.bitwarden.repository.BitwardenRepository.SyncResult.Success
            assertEquals(2, completed.conflictCount)
            assertEquals(0, completed.uploadFailedCount)
            assertEquals(0, completed.uploadedCount)
            assertTrue(bodies.isEmpty())
            for (id in dirtyIds) {
                val local = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, id))
                assertTrue(local.bitwardenLocalModified)
                assertEquals("Local $id", local.title)
            }
        }
    }

    @Test fun rejectedUpdateCountsAsConflictOnlyAfterPullSavesBothSnapshots(): Unit = runBlocking {
        scenario {
            seed("rejected", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "rejected"))
            db.passwordEntryDao().update(entry.copy(title = "Local rejected edit", bitwardenLocalModified = true))
            updateStatus = 409
            val issues = BitwardenSyncIssues()
            val session = issues.begin(vault.id)
            val first = service.uploadModifiedEntries(vault, token, key, session) as UploadResult.Success
            assertEquals(1, first.failed)
            assertEquals(setOf("rejected"), first.revisionRejectedIds)
            assertTrue(first.conflictCipherIds.isEmpty())
            assertTrue(db.bitwardenConflictBackupDao().getUnresolvedConflictsByVault(vault.id).isEmpty())
            remote["rejected"] = JsonObject(remote.getValue("rejected") + ("revisionDate" to JsonPrimitive(revision2)))
            val result = service.fullSync(vault, token, key, session, precedingWriteFailures = first.failed,
                revisionRejectedIds = first.revisionRejectedIds) as SyncResult.Success
            session.finish()
            assertEquals(1, result.conflictsDetected)
            assertEquals(1, result.confirmedWriteConflicts)
            assertTrue(issues.reports.value.getValue(vault.id).items.single().savedConflict)
            assertEquals(1, bodies.size)
            assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
        }
    }

    @Test fun freshRemoteRevisionDoesNotReplaceOriginalEditAuthorizationAndConflictKeepsUnknownData(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            db.passwordEntryDao().update(entry.copy(title = "Local stale edit", bitwardenLocalModified = true))
            remote["login"] = JsonObject(remote.getValue("login") + ("revisionDate" to JsonPrimitive(revision2)))
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded)
            assertEquals(0, result.failed)
            assertEquals(setOf("login"), result.conflictCipherIds)
            revokeOnCipherGet = true
            val retry = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(result.conflictCipherIds, retry.conflictCipherIds)
            assertTrue("Same unresolved local version should skip its individual GET", active)
            assertTrue(bodies.isEmpty())
            val conflict = db.bitwardenConflictBackupDao().getUnresolvedConflictsByVault(vault.id).single()
            val stored = security.decryptData(org.json.JSONObject(requireNotNull(conflict.serverDataJson)).getString("sealed"))
            assertTrue(stored.contains("FutureEnvelope"))
            assertEquals(revision1, db.passwordEntryDao().getPasswordEntryById(entry.id)?.bitwardenRevisionDate)
        }
    }

    @Test fun personalConflictAcceptsBothChoicesWhenOnlySyncIncludesEmptyCollections(): Unit = runBlocking {
        scenario {
            val ids = listOf("local", "server")
            ids.forEach { seed(it, 1) }
            syncTransform = { JsonObject(it + ("collectionIds" to JsonArray(emptyList()))) }
            val entries = db.passwordEntryDao()
            val conflicts = db.bitwardenConflictBackupDao()
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            for (id in ids) {
                val original = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, id))
                entries.update(original.copy(title = "Draft", bitwardenLocalModified = true))
                remote[id] = JsonObject(remote.getValue(id) + ("revisionDate" to JsonPrimitive(revision2)))
            }
            assertEquals(2, (service.fullSync(vault, token, key) as SyncResult.Success).conflictsDetected)
            val reviewed = conflicts.observeConflictSummaries(vault.id).first().associateBy { it.bitwardenCipherId }
            assertEquals(2, reviewed.size)
            for (summary in reviewed.values) assertNotNull(BitwardenConflictReader(context, repository).read(summary))
            acknowledgmentTransform = { JsonObject(it + ("revisionDate" to JsonPrimitive("2026-11-05T01:00:00Z"))) }
            assertTrue(repository.resolveConflictWithLocal(reviewed.getValue("local").id))
            assertTrue(repository.resolveConflictWithServer(reviewed.getValue("server").id))
            repeat(2) {
                val result = repository.sync(vault.id) as takagi.ru.monica.bitwarden.repository.BitwardenRepository.SyncResult.Success
                assertEquals(0, result.conflictCount)
                assertEquals(0, result.uploadFailedCount)
                assertEquals(1, bodies.size)
                assertTrue(conflicts.observeConflictSummaries(vault.id).first().isEmpty())
                assertEquals("Draft", entries.getByBitwardenCipherIdInVault(vault.id, "local")?.title)
                assertEquals("Synthetic server", entries.getByBitwardenCipherIdInVault(vault.id, "server")?.title)
            }
        }
    }

    @Test fun deletingOneConflictedCredentialKeepsSiblingOtpAndDoesNotReopenTrash(): Unit = runBlocking {
        scenario {
            val project = UUID.randomUUID().toString()
            val otp = "JBSWY3DPEHPK3PXP"
            val rows = ProjectCredentialGroup.rows(listOf(ProjectCredentialGroup.Group(username = "first"),
                ProjectCredentialGroup.Group(username = "second", otp = otp, note = "Second account")))
            fun enc(text: String) = JsonPrimitive(BitwardenCrypto.encryptString(text, key))
            for (row in rows) {
                seed(row.username, 1)
                val original = remote.getValue(row.username)
                val login = buildJsonObject {
                    put("username", enc(row.username))
                    put("password", enc("example-password"))
                    if (row.otp.isNotEmpty()) put("totp", enc(row.otp))
                }
                val fields = buildJsonArray {
                    add(buildJsonObject {
                        put("type", 0)
                        put("name", enc(ProjectCredentialGroup.FIELD))
                        put("value", enc(row.metadata.forProject(project).raw.toString()))
                    })
                    add(buildJsonObject {
                        put("type", 2)
                        put("name", enc(BitwardenEmojiIcon.FIELD_PREFIX + "😡"))
                        put("value", enc("true"))
                    })
                }
                remote[row.username] = JsonObject((original - "archivedDate") + mapOf(
                    "login" to login, "name" to enc("Same title"), "fields" to fields))
            }
            syncTransform = { JsonObject(it + ("collectionIds" to JsonArray(emptyList()))) }
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entries = db.passwordEntryDao()
            val conflicts = db.bitwardenConflictBackupDao()
            suspend fun entry(id: String) = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, id))
            for (row in rows) {
                val local = entry(row.username)
                assertEquals(project, local.passwordGroupId)
                assertEquals("😡", local.customIconValue)
                entries.update(local.copy(notes = "Draft", bitwardenLocalModified = true))
                remote[row.username] = JsonObject(remote.getValue(row.username) + ("revisionDate" to JsonPrimitive(revision2)))
            }
            assertEquals(2, (service.fullSync(vault, token, key) as SyncResult.Success).conflictsDetected)
            val initial = conflicts.observeConflictSummaries(vault.id).first()
            assertEquals(2, initial.size)
            for (summary in initial) {
                val comparison = requireNotNull(BitwardenConflictReader(context, repository).read(summary))
                assertFalse(comparison.fields.any { it.label.startsWith(BitwardenEmojiIcon.FIELD_PREFIX) })
            }
            val removed = entry("first")
            repository.queueCipherDelete(vault.id, "first", removed.id).getOrThrow()
            entries.update(removed.copy(isDeleted = true, deletedAt = java.util.Date()))
            val remaining = conflicts.observeConflictSummaries(vault.id).first().single()
            assertEquals("second", remaining.bitwardenCipherId)
            acknowledgmentTransform = { JsonObject(it + ("revisionDate" to JsonPrimitive("2026-11-05T01:00:00Z"))) }
            assertTrue(repository.resolveConflictWithLocal(remaining.id))
            repeat(2) {
                val result = repository.sync(vault.id) as takagi.ru.monica.bitwarden.repository.BitwardenRepository.SyncResult.Success
                assertEquals(0, result.conflictCount)
                assertEquals(0, result.uploadFailedCount)
                assertTrue(conflicts.observeConflictSummaries(vault.id).first().isEmpty())
                assertTrue(entry("first").isDeleted)
                assertEquals("Draft", entry("first").notes)
                assertFalse(entry("first").bitwardenLocalModified)
                assertNotNull(remote.getValue("first")["deletedDate"])
                val survivor = entry("second")
                assertEquals("Draft", survivor.notes)
                assertEquals(project, survivor.passwordGroupId)
                assertEquals("😡", survivor.customIconValue)
                assertEquals(otp, security.decryptDataIfMonicaCiphertext(survivor.authenticatorKey.orEmpty()))
                assertEquals(1, bodies.size)
                val login = remote.getValue("second").getValue("login").jsonObject
                assertEquals(otp, BitwardenCrypto.decryptToString(login.getValue("totp").jsonPrimitive.content, key))
            }
        }
    }

    @Test fun retryRefreshesUnreadableSnapshotsWithoutUploadingOrDiscardingThem(): Unit = runBlocking {
        scenario {
            seed("steam", 1)
            seed("note", 2)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entries = db.passwordEntryDao()
            val items = db.secureItemDao()
            val conflicts = db.bitwardenConflictBackupDao()
            val login = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, "steam"))
                .copy(notes = "Unsaved", bitwardenLocalModified = true)
            val note = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "note"))
                .copy(title = "Unsaved", bitwardenLocalModified = true)
            entries.update(login)
            items.update(note)
            val store = BitwardenConflictStore(context)
            store.record(login, BitwardenCipherDocument.decode(remote.getValue("steam")))
            store.record(note, BitwardenCipherDocument.decode(remote.getValue("note")))
            val damaged = listOf(
                requireNotNull(conflicts.latestUnresolved(vault.id, "steam")).copy(serverDataJson = "invalid"),
                requireNotNull(conflicts.latestUnresolved(vault.id, "note")).copy(localDataJson = "invalid"),
            )
            for (backup in damaged) conflicts.update(backup)
            val result = repository.sync(vault.id) as takagi.ru.monica.bitwarden.repository.BitwardenRepository.SyncResult.Success
            assertEquals(2, result.conflictCount)
            assertEquals(0, result.uploadFailedCount)
            assertTrue(bodies.isEmpty())
            val summaries = conflicts.observeConflictSummaries(vault.id).first()
            assertEquals(2, summaries.size)
            for (backup in damaged) {
                assertEquals(backup, conflicts.getById(backup.id))
                val summary = summaries.single { it.bitwardenCipherId == backup.bitwardenCipherId }
                assertNotEquals(backup.id, summary.id)
                assertNotNull(BitwardenConflictReader(context, repository).read(summary))
                assertTrue(repository.resolveConflictWithServer(summary.id))
            }
            assertTrue(conflicts.observeConflictSummaries(vault.id).first().isEmpty())
            assertTrue(bodies.isEmpty())
        }
    }

    @Test fun historicalConflictWithoutPendingEditStaysBackedUpOutsideDecisionQueue(): Unit = runBlocking {
        scenario {
            seed("steam", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entries = db.passwordEntryDao()
            val conflicts = db.bitwardenConflictBackupDao()
            val original = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, "steam"))
            val draft = original.copy(title = "Old draft", bitwardenLocalModified = true)
            entries.update(draft)
            BitwardenConflictStore(context).record(draft, BitwardenCipherDocument.decode(remote.getValue("steam")))
            val backup = requireNotNull(conflicts.latestUnresolved(vault.id, "steam"))
            assertEquals(backup.id, conflicts.observeConflictSummaries(vault.id).first().single().id)
            entries.update(original)
            assertTrue(conflicts.observeConflictSummaries(vault.id).first().isEmpty())
            assertEquals(backup, conflicts.getById(backup.id))
            assertFalse(repository.resolveConflictWithLocal(backup.id))
            assertTrue(bodies.isEmpty())
        }
    }

    @Test fun conflictLocalChoiceUploadsOnlyReviewedIdAndClearsOnlyItsQueueAfterConfirmation(): Unit = runBlocking {
        scenario {
            seed("left", 1)
            seed("right", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entries = db.passwordEntryDao()
            val conflicts = db.bitwardenConflictBackupDao()
            val queue = db.bitwardenPendingOperationDao()
            val operations = mutableMapOf<String, Long>()
            for (id in listOf("left", "right")) {
                val original = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, id))
                assertTrue(BitwardenPasswordHistoryStore(context).captureSnapshot(original.id, "synthetic-secret"))
                val edited = original.copy(title = "Same local name", notes = "Local $id", bitwardenLocalModified = true,
                    email = "edited-$id@example.invalid",
                    website = "https://$id.example.invalid",
                    password = security.encryptData("Edited $id password"))
                entries.update(edited)
                remote[id] = JsonObject(remote.getValue(id) + ("revisionDate" to JsonPrimitive(revision2)))
                BitwardenConflictStore(context).record(edited, BitwardenCipherDocument.decode(remote.getValue(id)))
                operations[id] = queue.insert(takagi.ru.monica.data.bitwarden.BitwardenPendingOperation(
                    vaultId = vault.id, entryId = edited.id, bitwardenCipherId = id, operationType = "UPDATE",
                    targetType = "CIPHER", payloadJson = "{}", status = "FAILED"))
            }
            val left = requireNotNull(conflicts.latestUnresolved(vault.id, "left"))
            val untouched = remote.getValue("right")
            val summaries = conflicts.observeConflictSummaries(vault.id).first()
            assertEquals(2, summaries.size)
            assertEquals(setOf("Same local name"), summaries.map { it.entryTitle }.toSet())
            val reader = BitwardenConflictReader(context, repository)
            for (summary in summaries) {
                val comparison = requireNotNull(reader.read(summary))
                assertTrue(comparison.canKeepLocal)
                assertFalse(comparison.serverDeleted)
                val id = summary.bitwardenCipherId
                assertTrue(comparison.fields.any { it.local == "Same local name" && it.server == "Synthetic $id" && !it.sensitive })
                assertTrue(comparison.fields.any { it.local == "edited-$id@example.invalid" && it.server.isEmpty() && it.sensitive })
                assertTrue(comparison.fields.any { it.local == "Edited $id password" && it.server == "synthetic-secret" && it.sensitive })
                assertTrue(comparison.fields.any { it.local.contains("old-synthetic-secret") && it.sensitive })
            }
            updateStatus = 503
            assertFalse(repository.resolveConflictWithLocal(left.id))
            assertEquals(left, conflicts.latestUnresolved(vault.id, "left"))
            assertEquals(revision1, entries.getByBitwardenCipherIdInVault(vault.id, "left")?.bitwardenRevisionDate)
            assertEquals("FAILED", queue.getById(operations.getValue("left"))?.status)
            updateStatus = 200
            val confirmed = "2026-11-05T01:00:00Z"
            acknowledgmentTransform = { JsonObject(it + ("revisionDate" to JsonPrimitive(confirmed))) }
            assertTrue(repository.resolveConflictWithLocal(left.id))
            assertFalse(repository.resolveConflictWithLocal(left.id))
            assertEquals(2, bodies.size)
            assertTrue(bodies.all { it["lastKnownRevisionDate"] == JsonPrimitive(revision2) })
            assertEquals("Local left", BitwardenCrypto.decryptToString(remote.getValue("left").getValue("notes").jsonPrimitive.content, key))
            assertEquals(untouched, remote.getValue("right"))
            val accepted = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, "left"))
            assertFalse(accepted.bitwardenLocalModified)
            assertEquals(confirmed, accepted.bitwardenRevisionDate)
            assertEquals("COMPLETED", queue.getById(operations.getValue("left"))?.status)
            assertEquals("FAILED", queue.getById(operations.getValue("right"))?.status)
            assertEquals("right", conflicts.getUnresolvedConflictsByVault(vault.id).single().bitwardenCipherId)
            assertEquals("KEEP_LOCAL", conflicts.getById(left.id)?.resolution)
            val right = summaries.single { it.bitwardenCipherId == "right" }
            assertTrue(repository.resolveConflictWithServer(right.id))
            assertEquals("CANCELLED", queue.getById(operations.getValue("right"))?.status)
            assertNull(reader.read(right))
            repeat(2) {
                val sync = repository.sync(vault.id) as takagi.ru.monica.bitwarden.repository.BitwardenRepository.SyncResult.Success
                assertEquals(0, sync.conflictCount)
                assertEquals(0, sync.uploadedCount)
                assertEquals(0, sync.uploadFailedCount)
                assertTrue(conflicts.getUnresolvedConflictsByVault(vault.id).isEmpty())
                assertEquals(2, bodies.size)
                val storedLeft = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, "left"))
                val storedRight = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, "right"))
                assertEquals("Edited left password", security.decryptData(storedLeft.password))
                assertEquals("synthetic-secret", security.decryptData(storedRight.password))
                assertEquals("https://left.example.invalid", storedLeft.website)
                assertEquals("", storedRight.website)
                assertEquals("", storedRight.email)
                assertEquals("edited-left@example.invalid", storedLeft.email)
                val history = db.passwordHistoryDao()
                assertEquals(setOf("synthetic-secret", "old-synthetic-secret"),
                    history.getHistoryByEntryIdSync(storedLeft.id).map { row -> security.decryptData(row.password) }.toSet())
                assertEquals("old-synthetic-secret", security.decryptData(history.getHistoryByEntryIdSync(storedRight.id).single().password))
            }
        }
    }

    @Test fun conflictStaleDecisionsRefreshBothSnapshotsAndServerChoiceAcceptsTrash(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entries = db.passwordEntryDao()
            val conflicts = db.bitwardenConflictBackupDao()
            val original = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, "login"))
            val local = original.copy(title = "Unsynced", bitwardenLocalModified = true)
            entries.update(local)
            remote["login"] = JsonObject(remote.getValue("login") + ("revisionDate" to JsonPrimitive(revision2)))
            BitwardenConflictStore(context).record(local, BitwardenCipherDocument.decode(remote.getValue("login")))
            val first = requireNotNull(conflicts.latestUnresolved(vault.id, "login"))
            val newer = local.copy(notes = "Newer edit with same revision")
            entries.update(newer)
            assertFalse(repository.resolveConflictWithServer(first.id))
            val second = requireNotNull(conflicts.latestUnresolved(vault.id, "login"))
            assertNotEquals(first.id, second.id)
            assertTrue(BitwardenConflictStore(context).matchesLocal(second, newer))
            remote["login"] = JsonObject(remote.getValue("login") + ("deletedDate" to JsonPrimitive(revision2)))
            assertFalse(repository.resolveConflictWithLocal(second.id))
            val third = requireNotNull(conflicts.latestUnresolved(vault.id, "login"))
            assertNotEquals(second.id, third.id)
            val comparison = requireNotNull(BitwardenConflictReader(context, repository).read(conflicts.observeConflictSummaries(vault.id).first().single()))
            assertTrue(comparison.serverDeleted)
            assertFalse(comparison.canKeepLocal)
            assertFalse(repository.resolveConflictWithLocal(third.id))
            assertEquals(newer, entries.getPasswordEntryById(local.id))
            assertTrue(repository.resolveConflictWithServer(third.id))
            val accepted = requireNotNull(entries.getPasswordEntryById(local.id))
            assertTrue(accepted.isDeleted)
            assertFalse(accepted.bitwardenLocalModified)
            assertEquals("Synthetic login", accepted.title)
            assertTrue(conflicts.getUnresolvedConflictsByVault(vault.id).isEmpty())
            assertTrue(bodies.isEmpty())
            assertEquals(remote.getValue("login"), BitwardenCipherSourceStore(context).read(vault, "login", revision2) { true }?.sourceDocument)
        }
    }

    @Test fun conflictSecureItemRejectsIncompleteEchoAndAppliesCurrentServerDocument(): Unit = runBlocking {
        scenario {
            seed("note", 2)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val items = db.secureItemDao()
            val conflicts = db.bitwardenConflictBackupDao()
            val original = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "note"))
            val local = original.copy(title = "Pending note", bitwardenLocalModified = true, syncStatus = "PENDING")
            items.update(local)
            remote["note"] = JsonObject(remote.getValue("note") + ("revisionDate" to JsonPrimitive(revision2)))
            BitwardenConflictStore(context).record(local, BitwardenCipherDocument.decode(remote.getValue("note")))
            val first = requireNotNull(conflicts.latestUnresolved(vault.id, "note"))
            val comparison = requireNotNull(BitwardenConflictReader(context, repository).read(conflicts.observeConflictSummaries(vault.id).first().single()))
            assertTrue(comparison.fields.any { it.local == "Pending note" && it.server == "Synthetic note" })
            val latest = "2026-11-05T10:00:00Z"
            acknowledgmentTransform = { JsonObject(it + ("revisionDate" to JsonPrimitive(latest)) +
                ("name" to JsonPrimitive(BitwardenCrypto.encryptString("Different note", key)))) }
            assertFalse(repository.resolveConflictWithLocal(first.id))
            assertEquals(local, items.getItemById(original.id))
            val second = requireNotNull(conflicts.latestUnresolved(vault.id, "note"))
            assertNotEquals(first.id, second.id)
            assertTrue(repository.resolveConflictWithServer(second.id))
            val accepted = requireNotNull(items.getItemById(original.id))
            assertEquals("Different note", accepted.title)
            assertEquals("SYNCED", accepted.syncStatus)
            assertEquals(latest, accepted.bitwardenRevisionDate)
            assertEquals(1, bodies.size)
            assertTrue(conflicts.getUnresolvedConflictsByVault(vault.id).isEmpty())
        }
    }

    @Test fun conflictLateAcknowledgmentCannotRetireNewLocalEditOrLockedSession(): Unit = runBlocking {
        scenario {
            seed("note", 2)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val items = db.secureItemDao()
            val conflicts = db.bitwardenConflictBackupDao()
            val original = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "note"))
            val local = original.copy(title = "Local note", bitwardenLocalModified = true, syncStatus = "PENDING")
            items.update(local)
            remote["note"] = JsonObject(remote.getValue("note") + ("revisionDate" to JsonPrimitive(revision2)))
            BitwardenConflictStore(context).record(local, BitwardenCipherDocument.decode(remote.getValue("note")))
            val first = requireNotNull(conflicts.latestUnresolved(vault.id, "note"))
            val newer = local.copy(title = "Newer edit")
            acknowledgmentTransform = {
                runBlocking { items.update(newer) }
                JsonObject(it + ("revisionDate" to JsonPrimitive("2026-11-06T10:00:00Z")))
            }
            assertFalse(repository.resolveConflictWithLocal(first.id))
            assertEquals(newer, items.getItemById(original.id))
            val second = requireNotNull(conflicts.latestUnresolved(vault.id, "note"))
            assertNotEquals(first.id, second.id)
            acknowledgmentTransform = {
                SessionManager.markLocked()
                JsonObject(it + ("revisionDate" to JsonPrimitive("2026-11-07T10:00:00Z")))
            }
            try {
                assertFalse(repository.resolveConflictWithLocal(second.id))
                assertEquals(2, bodies.size)
                assertEquals(newer, items.getItemById(original.id))
                assertEquals(second, conflicts.latestUnresolved(vault.id, "note"))
            } finally {
                SessionManager.markUnlocked()
            }
        }
    }

    @Test fun malformedSyncNeverTriggersDeletionAndFailedPutKeepsLocalChanges(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            syncOverride = """{"profile":{"id":"$account"},"ciphers":[],"ciphers":[]}"""
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(entry, db.passwordEntryDao().getPasswordEntryById(entry.id))
            syncOverride = null
            db.passwordEntryDao().update(entry.copy(title = "Pending after failure", bitwardenLocalModified = true))
            updateStatus = 500
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded)
            assertEquals(1, result.failed)
            assertEquals(1, bodies.size)
            val latest = requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id))
            assertTrue(latest.bitwardenLocalModified)
            assertEquals("Pending after failure", latest.title)
            assertEquals(revision1, latest.bitwardenRevisionDate)
        }
    }


    @Test fun sealedSourcesKeepPendingBaselineAndLatestObservationAndRejectAccountOrEnvelopeSwap(): Unit = runBlocking {
        scenario {
            val schemaBeforeSync = db.openHelper.writableDatabase.version
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            assertEquals(schemaBeforeSync, db.openHelper.writableDatabase.version)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            val original = remote.getValue("login")
            db.passwordEntryDao().update(entry.copy(title = "Pending baseline", bitwardenLocalModified = true))
            remote["login"] = JsonObject(original + ("revisionDate" to JsonPrimitive(revision2)))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val sources = db.bitwardenCipherSourceDao()
            val old = requireNotNull(sources.get(vault.id, "login", revision1))
            assertFalse(old.sealedDocument.contains("FutureEnvelope"))
            val store = BitwardenCipherSourceStore(context)
            assertEquals(original, (store.read(vault, "login", revision1) { active })?.sourceDocument)
            assertEquals(remote["login"], (store.read(vault, "login", revision2) { active })?.sourceDocument)
            try {
                store.read(vault.copy(userId = UUID.randomUUID().toString()), "login", revision1) { active }
                fail("Different account accepted")
            } catch (_: IllegalArgumentException) {}
            // Substitute a valid ciphertext of another revision: envelope binding must reject it.
            sources.put(old.copy(sealedDocument = requireNotNull(sources.get(vault.id, "login", revision2)).sealedDocument))
            try { store.read(vault, "login", revision1) { active }; fail("Swapped envelope accepted") }
            catch (_: IllegalArgumentException) {}
        }
    }

    @Test fun revocationBetweenSourceReadAndPutKeepsLocalEditAndDoesNotSendMutation(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            db.passwordEntryDao().update(entry.copy(title = "Pending revoked", bitwardenLocalModified = true))
            revokeOnCipherGet = true
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded)
            assertTrue(bodies.isEmpty())
            assertEquals(revision1, db.passwordEntryDao().getPasswordEntryById(entry.id)?.bitwardenRevisionDate)
            assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
        }
    }


    @Test fun explicitArchiveAndUnarchiveUseExistingPendingIntentAndPreserveUnknownFields(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val originalUnknown = remote.getValue("login")["FutureEnvelope"]
            val archive = db.passwordArchiveSyncMetaDao()
            for (archived in listOf(false, true)) {
                val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
                db.passwordEntryDao().update(entry.copy(isArchived = archived,
                    archivedAt = if (archived) java.util.Date() else null, bitwardenLocalModified = true))
                archive.upsert(takagi.ru.monica.data.PasswordArchiveSyncMeta(entryId = entry.id,
                    providerType = takagi.ru.monica.data.PasswordArchiveSyncMeta.PROVIDER_BITWARDEN_NATIVE,
                    syncStatus = takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_PENDING))
                val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                assertEquals(1, result.uploaded)
                assertEquals(0, result.failed)
                val actual = remote.getValue("login")["archivedDate"]
                assertEquals(archived, actual != null && actual != JsonNull)
                assertEquals(originalUnknown, remote.getValue("login")["FutureEnvelope"])
                assertEquals(takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_SYNCED, archive.getByEntryId(entry.id)?.syncStatus)
                assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
            }
        }
    }

    @Test fun incompleteLoginAcknowledgmentKeepsPendingArchiveOriginalSourceAndEditUntilRetry(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val original = remote.getValue("login")
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            db.passwordEntryDao().update(entry.copy(title = "Pending full acknowledgment", isArchived = false,
                archivedAt = null, bitwardenLocalModified = true))
            val archive = db.passwordArchiveSyncMetaDao()
            archive.upsert(takagi.ru.monica.data.PasswordArchiveSyncMeta(entryId = entry.id,
                providerType = takagi.ru.monica.data.PasswordArchiveSyncMeta.PROVIDER_BITWARDEN_NATIVE,
                syncStatus = takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_PENDING))
            for (field in listOf("FutureEnvelope", "passwordHistory", "name")) {
                remote["login"] = original
                acknowledgmentTransform = { JsonObject(it - field) }
                val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
                assertEquals(field, 0, result.uploaded)
                assertEquals(1, result.failed)
                assertEquals(revision1, db.passwordEntryDao().getPasswordEntryById(entry.id)?.bitwardenRevisionDate)
                assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
                assertEquals(takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_PENDING, archive.getByEntryId(entry.id)?.syncStatus)
                assertNull(db.bitwardenCipherSourceDao().get(vault.id, "login", revision2))
                assertEquals(original, BitwardenCipherSourceStore(context).read(vault, "login", revision1) { active }?.sourceDocument)
            }
            remote["login"] = original
            acknowledgmentTransform = { it }
            assertEquals(1, (service.uploadModifiedEntries(vault, token, key) as UploadResult.Success).uploaded)
            assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
            assertEquals(takagi.ru.monica.data.PasswordArchiveSyncMeta.STATUS_SYNCED, archive.getByEntryId(entry.id)?.syncStatus)
        }
    }

    @Test fun incompleteSecureItemAcknowledgmentKeepsOriginalSourceAndDirtyState(): Unit = runBlocking {
        scenario {
            for (type in 2..4) seed("item$type", type)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val originals = remote.toMap()
            for (type in 2..4) {
                val item = requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "item$type"))
                db.secureItemDao().update(item.copy(title = "Pending item $type", bitwardenLocalModified = true))
            }
            acknowledgmentTransform = { JsonObject(it - "FutureEnvelope") }
            val failed = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, failed.uploaded)
            assertEquals(3, failed.failed)
            for (type in 2..4) {
                val item = requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "item$type"))
                assertTrue(item.bitwardenLocalModified == true)
                assertEquals(revision1, item.bitwardenRevisionDate)
                assertNull(db.bitwardenCipherSourceDao().get(vault.id, "item$type", revision2))
            }
            originals.forEach { (id, source) -> remote[id] = source }
            acknowledgmentTransform = { it }
            assertEquals(3, (service.uploadModifiedEntries(vault, token, key) as UploadResult.Success).uploaded)
            for (type in 2..4) assertFalse(requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "item$type")).bitwardenLocalModified == true)
        }
    }

    @Test fun sessionRevocationAfterPutCannotPublishAcknowledgmentOrRetirePendingEdit(): Unit = runBlocking {
        scenario {
            seed("login", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val entry = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "login"))
            db.passwordEntryDao().update(entry.copy(title = "Pending revoked response", bitwardenLocalModified = true))
            acknowledgmentTransform = { active = false; it }
            assertEquals(0, (service.uploadModifiedEntries(vault, token, key) as UploadResult.Success).uploaded)
            assertEquals(1, bodies.size)
            assertEquals(revision1, db.passwordEntryDao().getPasswordEntryById(entry.id)?.bitwardenRevisionDate)
            assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(entry.id)).bitwardenLocalModified)
            assertNull(db.bitwardenCipherSourceDao().get(vault.id, "login", revision2))
        }
    }

    @Test fun syncIssuesIdentifyBrokenItemsAndVerifiedTitlesThenClearOnSuccessfulRetry(): Unit = runBlocking {
        scenario {
            seed("readable", 1); seed("broken", 1)
            val original = remote.getValue("broken")
            val wrong = SymmetricCryptoKey(ByteArray(32) { 91 }, ByteArray(32) { 92 })
            val bad = try { JsonPrimitive(BitwardenCrypto.encryptString("private-secret-never-in-report", wrong)) }
                finally { wrong.clear() }
            remote["broken"] = JsonObject(original + ("notes" to bad))
            extraFolders = JsonArray(listOf(JsonObject(mapOf("id" to JsonPrimitive("broken-folder"), "name" to bad))))
            val issues = BitwardenSyncIssues()
            val attempt = issues.begin(vault.id)
            assertTrue(service.fullSync(vault, token, key, attempt) is SyncResult.Error)
            attempt.finish()
            val report = issues.reports.value.getValue(vault.id)
            assertEquals(setOf("broken", "broken-folder"), report.items.map { it.itemId }.toSet())
            assertEquals("Synthetic broken", report.items.single { it.itemId == "broken" }.title)
            assertEquals(SyncIssuePhase.DOWNLOAD, report.items.single { it.itemId == "broken" }.phase)
            assertFalse(report.toString().contains("private-secret-never-in-report"))
            assertFalse(report.toString().contains(bad.jsonPrimitive.content))
            assertNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "readable"))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "broken"))
            remote["broken"] = original; extraFolders = JsonArray(emptyList())
            val retry = issues.begin(vault.id)
            assertTrue(service.fullSync(vault, token, key, retry) is SyncResult.Success)
            retry.finish()
            assertTrue(issues.reports.value.getValue(vault.id).items.isEmpty())
            assertNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "broken"))
        }
    }

    @Test fun syncIssuesIdentifyEachFailedUploadAndKeepPendingEditsUntilRetry(): Unit = runBlocking {
        scenario {
            seed("upload-login", 1); seed("upload-note", 2)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val login = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "upload-login"))
            val note = requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "upload-note"))
            db.passwordEntryDao().update(login.copy(notes = "Pending login note", bitwardenLocalModified = true))
            db.secureItemDao().update(note.copy(title = "Pending note title", bitwardenLocalModified = true))
            updateStatus = 409
            val issues = BitwardenSyncIssues()
            val attempt = issues.begin(vault.id)
            val result = service.uploadModifiedEntries(vault, token, key, attempt) as UploadResult.Success
            attempt.finish()
            assertEquals(2, result.failed)
            val rows = issues.reports.value.getValue(vault.id).items
            assertEquals(setOf("upload-login", "upload-note"), rows.map { it.itemId }.toSet())
            assertTrue(rows.all { it.phase == SyncIssuePhase.UPDATE && it.reason == SyncIssueReason.CONFLICT })
            assertTrue(requireNotNull(db.passwordEntryDao().getPasswordEntryById(login.id)).bitwardenLocalModified)
            assertEquals(true, db.secureItemDao().getItemById(note.id)?.bitwardenLocalModified)
            updateStatus = 200
            val retry = issues.begin(vault.id)
            val saved = service.uploadModifiedEntries(vault, token, key, retry) as UploadResult.Success
            retry.finish()
            assertEquals(2, saved.uploaded); assertEquals(0, saved.failed)
            assertTrue(issues.reports.value.getValue(vault.id).items.isEmpty())
        }
    }

    @Test fun totpTimeoutBeforeBodyAllowsRetryButLostReplyReconcilesWithoutAnotherPost(): Unit = runBlocking {
        scenario {
            val items = db.secureItemDao()
            val row = insertStandaloneOtp()
            val receipts = BitwardenCreateReceipts(db)
            val dao = db.bitwardenPendingOperationDao()
            val local = requireNotNull(items.getItemById(row))
            val request = requireNotNull(CipherUploadProcessor(context).walletRequest(local, key))
            val wire = BitwardenSealedCipher.create(BitwardenCipherUploadProtocol.create(request, account, key), key)
            val http = okhttp3.Request.Builder().url("https://example.invalid/ciphers").post(wire.toString().toRequestBody()).build()
            for (writeBody in listOf(false, true)) {
                val op = receipts.begin(vault, row, "TOTP", wire) { true }
                try {
                    receipts.send(op) {
                        BitwardenApiFactory.sendCipherOnce(http) { outgoing ->
                            if (writeBody) requireNotNull(outgoing.body).writeTo(okio.Buffer())
                            throw java.net.SocketTimeoutException()
                        }
                    }
                    fail("Expected a timeout")
                } catch (_: java.net.SocketTimeoutException) { }
                assertEquals(writeBody, dao.hasCreateReceipt(vault.id, row, "TOTP"))
            }
            acceptLoginCreate = true
            service.uploadLocalEntries(vault, token, key)
            assertEquals(0, attemptedPosts)
            val reply = JsonObject(wire - "encryptedFor" + mapOf("id" to JsonPrimitive("recovered"),
                "revisionDate" to JsonPrimitive(revision1)))
            remote["recovered"] = reply
            items.update(local.copy(title = "New local edit"))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val recovered = requireNotNull(items.getItemById(row))
            assertEquals("recovered", recovered.bitwardenCipherId)
            assertEquals("New local edit", recovered.title)
            assertTrue(recovered.bitwardenLocalModified == true)
            assertTrue(dao.pendingCreateReceipts(vault.id).isEmpty())
            service.uploadLocalEntries(vault, token, key)
            assertEquals(0, attemptedPosts)
        }
    }

    @Test fun explicitTotpRetryChecksAccountAndCompleteReadbackBeforeReleasingOneReceipt(): Unit = runBlocking {
        scenario {
            val row = insertStandaloneOtp()
            val local = requireNotNull(db.secureItemDao().getItemById(row))
            val request = requireNotNull(CipherUploadProcessor(context).walletRequest(local, key))
            val wire = BitwardenSealedCipher.create(BitwardenCipherUploadProtocol.create(request, account, key), key)
            val dao = db.bitwardenPendingOperationDao()
            val op = BitwardenCreateReceipts(db).begin(vault, row, "TOTP", wire) { true }
            val queue = BitwardenSyncQueueSnapshot(vault.id, vault.queueIdentity(), repository.getVaultSessionGeneration(vault.id),
                SessionManager.lockGeneration.value, locked = false, items = dao.observeQueueRecords(vault.id).first())
            assertEquals("local:secure:$row", queue.items.single { it.queueKey == "operation:$op" }.itemId)
            assertFalse(repository.retrySecureCreate(queue.copy(lockGeneration = -1), op, row))
            assertFalse(repository.retrySecureCreate(queue.copy(identity = "another"), op, row))
            remote["broken"] = buildJsonObject { put("id", "broken") }
            assertFalse(repository.retrySecureCreate(queue, op, row))
            remote.clear()
            remote["found"] = JsonObject(wire + mapOf("id" to JsonPrimitive("found"), "revisionDate" to JsonPrimitive(revision1)))
            assertTrue(repository.retrySecureCreate(queue, op, row))
            assertTrue(dao.hasCreateReceipt(vault.id, row, "TOTP"))
            remote.clear()
            assertTrue(repository.retrySecureCreate(queue, op, row))
            assertFalse(dao.hasCreateReceipt(vault.id, row, "TOTP"))
            assertEquals(local, db.secureItemDao().getItemById(row))
            acceptLoginCreate = true
            repeat(2) { service.uploadLocalEntries(vault, token, key) }
            assertEquals(1, attemptedPosts)
            assertEquals("created-1", db.secureItemDao().getItemById(row)?.bitwardenCipherId)
        }
    }

    @Test fun lostTotpReplyIsReconciledInTheSameSync(): Unit = runBlocking {
        scenario {
            val row = insertStandaloneOtp()
            acceptLoginCreate = true
            loseCreateReply = true
            val result = repository.sync(vault.id) as BitwardenRepository.SyncResult.Success
            assertEquals(0, result.uploadFailedCount)
            assertEquals("created-1", db.secureItemDao().getItemById(row)?.bitwardenCipherId)
            assertTrue(db.bitwardenPendingOperationDao().pendingCreateReceipts(vault.id).isEmpty())
            assertEquals(1, attemptedPosts)
        }
    }

    @Test fun sealedTotpRecoversAfterOlderClientDownloadedSeparateCacheRow(): Unit = runBlocking {
        scenario(modern = true) {
            val items = db.secureItemDao()
            val first = insertStandaloneOtp()
            acceptLoginCreate = true
            val uploaded = repository.sync(vault.id) as BitwardenRepository.SyncResult.Success
            assertEquals(0, uploaded.uploadFailedCount)
            assertEquals("created-1", items.getItemById(first)?.bitwardenCipherId)
            assertTrue(remote.getValue("created-1").containsKey("data"))
            assertFalse(remote.getValue("created-1").containsKey("encryptedByKeyId"))

            // Recreate the older client's state: a returned cipher was imported separately
            // before it could be matched to the original offline row by its encrypted digest.
            val row = insertStandaloneOtp()
            val local = requireNotNull(items.getItemById(row))
            val request = requireNotNull(CipherUploadProcessor(context).walletRequest(local, key))
            val wire = BitwardenSealedCipher.create(BitwardenCipherUploadProtocol.create(request, account, key), key)
            remote["older"] = JsonObject(wire - "encryptedByKeyId" - "encryptedFor" + mapOf(
                "id" to JsonPrimitive("older"), "revisionDate" to JsonPrimitive(revision1)))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val cached = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "older"))
            val op = BitwardenCreateReceipts(db).begin(vault, row, "TOTP", wire) { true }
            val dao = db.bitwardenPendingOperationDao()
            val queue = BitwardenSyncQueueSnapshot(vault.id, vault.queueIdentity(), repository.getVaultSessionGeneration(vault.id),
                SessionManager.lockGeneration.value, locked = false, items = dao.observeQueueRecords(vault.id).first())
            val original = remote.getValue("older")
            for (invalid in listOf(original - "key", original + ("encryptedByKeyId" to JsonPrimitive("0".repeat(32))))) {
                remote["older"] = JsonObject(invalid)
                assertFalse(repository.retrySecureCreate(queue, op, row))
                assertTrue(dao.hasCreateReceipt(vault.id, row, "TOTP"))
            }
            remote["older"] = original
            val edited = local.copy(title = "Edited offline")
            items.update(edited)
            assertTrue(repository.sync(vault.id) is BitwardenRepository.SyncResult.Error)
            assertEquals(edited, items.getItemById(row))
            assertEquals(cached, items.getItemById(cached.id))
            assertEquals(1, attemptedPosts)
            assertTrue(repository.getVaultCacheRiskSummary(vault.id).hasRisk)
            repository.clearVaultLocalCache(vault.id, BitwardenRepository.CacheClearMode.SAFE_ONLY_SYNCED)
            assertEquals(edited, items.getItemById(row))
            val recovered = repository.sync(vault.id) as BitwardenRepository.SyncResult.Success
            assertEquals(0, recovered.uploadFailedCount)
            assertEquals(1, attemptedPosts)
            assertTrue(db.bitwardenPendingOperationDao().pendingCreateReceipts(vault.id).isEmpty())
            val bound = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "older"))
            assertEquals(row, bound.id)
            assertEquals(edited.title, bound.title)
            assertTrue(bound.bitwardenLocalModified)
        }
    }

    private suspend fun Fixture.insertStandaloneOtp() = db.secureItemDao().insert(takagi.ru.monica.data.SecureItem(
        itemType = takagi.ru.monica.data.ItemType.TOTP, title = "Synthetic standalone",
        itemData = security.encryptData(buildJsonObject { put("secret", "JBSWY3DPEHPK3PXP") }.toString()),
        bitwardenVaultId = vault.id, syncStatus = "PENDING"))

    @Test fun loginAndStandaloneOtpCreateOnceAndSurviveRepeatedPulls(): Unit = runBlocking {
        scenario {
            val otp = "JBSWY3DPEHPK3PXP"
            val entries = db.passwordEntryDao()
            val items = db.secureItemDao()
            val passwordId = entries.insert(takagi.ru.monica.data.PasswordEntry(
                title = "Synthetic login", website = "", username = "synthetic-user",
                password = security.encryptData("synthetic-password"), authenticatorKey = security.encryptData(otp),
                bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val standaloneId = items.insert(takagi.ru.monica.data.SecureItem(
                itemType = takagi.ru.monica.data.ItemType.TOTP, title = "Synthetic standalone",
                itemData = security.encryptData(buildJsonObject { put("secret", otp) }.toString()),
                bitwardenVaultId = vault.id, bitwardenLocalModified = false, syncStatus = "PENDING"))
            acceptLoginCreate = true
            val upload = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, upload.failed)
            assertEquals(2, attemptedPosts)
            val login = requireNotNull(entries.getPasswordEntryById(passwordId)?.bitwardenCipherId)
            val standalone = requireNotNull(items.getItemById(standaloneId)?.bitwardenCipherId)
            assertNotEquals(login, standalone)
            for (cipherId in listOf(login, standalone)) {
                val wire = remote.getValue(cipherId).getValue("login").jsonObject
                assertEquals(otp, BitwardenCrypto.decryptToString(wire.getValue("totp").jsonPrimitive.content, key))
            }
            repeat(2) {
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                assertEquals(0, (service.uploadLocalEntries(vault, token, key) as UploadResult.Success).failed)
                assertEquals(2, attemptedPosts)
                assertEquals(passwordId, entries.getByBitwardenCipherIdInVault(vault.id, login)?.id)
                assertNull(items.getByBitwardenCipherIdInVault(vault.id, login))
                assertEquals(standaloneId, items.getByBitwardenCipherIdInVault(vault.id, standalone)?.id)
            }

            // The web vault adds a password and later removes the OTP from the same login.
            val document = remote.getValue(standalone)
            val webLogin = document.getValue("login").jsonObject.toMutableMap()
            webLogin["password"] = JsonPrimitive(BitwardenCrypto.encryptString("web-password", key))
            for (day in listOf("05", "06")) {
                if (day == "06") webLogin.remove("totp")
                val revision = "2026-11-${day}T01:00:00Z"
                remote[standalone] = JsonObject(document + mapOf(
                    "login" to JsonObject(webLogin.toMap()), "revisionDate" to JsonPrimitive(revision)))
                assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
                val entry = requireNotNull(entries.getByBitwardenCipherIdInVault(vault.id, standalone))
                assertEquals(revision, entry.bitwardenRevisionDate)
                assertEquals(day == "06", entry.authenticatorKey.isBlank())
                assertEquals(2, attemptedPosts)
            }
        }
    }

    @Test fun steamGuardSyncWritesNativePayloadForLoginAndStandaloneAuthenticator(): Unit = runBlocking {
        scenario {
            val secret = "HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ"
            val legacy = "otpauth://totp/Club%3Asynthetic-user?secret=$secret&issuer=Club&digits=5&encoder=steam"
            fun encrypted(value: String) = JsonPrimitive(BitwardenCrypto.encryptString(value, key))
            for (id in listOf("bound", "standalone")) {
                seed(id, 1)
                val source = remote.getValue(id)
                val login = source.getValue("login").jsonObject.toMutableMap()
                login["totp"] = encrypted(legacy)
                if (id == "standalone") {
                    login.remove("password")
                    login["uris"] = JsonArray(listOf(JsonObject(mapOf("uri" to encrypted("otpauth://totp/Club")))))
                }
                remote[id] = JsonObject(source + ("login" to JsonObject(login)))
            }
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val passwords = db.passwordEntryDao()
            val items = db.secureItemDao()
            val bound = requireNotNull(passwords.getByBitwardenCipherIdInVault(vault.id, "bound"))
            val standalone = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "standalone"))
            passwords.update(bound.copy(title = "Edited login", bitwardenLocalModified = true))
            items.update(standalone.copy(title = "Edited token", bitwardenLocalModified = true))
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.failed)
            assertEquals(2, result.uploaded)
            for (id in listOf("bound", "standalone")) {
                val otp = remote.getValue(id).getValue("login").jsonObject.getValue("totp").jsonPrimitive.content
                assertEquals("steam://$secret", BitwardenCrypto.decryptToString(otp, key))
            }
            passwords.deleteAllByBitwardenVaultId(vault.id)
            items.deleteAllByBitwardenVaultId(vault.id)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val restored = requireNotNull(items.getByBitwardenCipherIdInVault(vault.id, "standalone"))
            val data = requireNotNull(TotpDataResolver.parseStoredItemData(restored.itemData,
                decryptIfNeeded = security::decryptDataIfMonicaCiphertext))
            assertEquals("Club", data.issuer)
            assertEquals("synthetic-user", data.accountName)
            assertEquals("Synthetic notes", restored.notes)
            assertEquals("7W6CJ", TotpGenerator.generateOtp(data, currentSeconds = 1_672_531_200L))
        }
    }

    @Test fun pendingCreateRebindsUsingTheUploadedOtpRepresentation(): Unit = runBlocking {
        val secret = "JBSWY3DPEHPK3PXP"
        val uri = "otpauth://totp/Synthetic?secret=$secret&digits=6&period=30"
        for (values in listOf(listOf(secret), listOf(uri), listOf(secret, uri))) scenario {
            seed("lost-otp", 1)
            val source = remote.getValue("lost-otp")
            for ((index, value) in values.withIndex()) {
                val cipherId = if (index == 0) "lost-otp" else "duplicate"
                val login = source.getValue("login").jsonObject + ("totp" to JsonPrimitive(BitwardenCrypto.encryptString(value, key)))
                remote[cipherId] = JsonObject(source + ("id" to JsonPrimitive(cipherId)) + ("login" to JsonObject(login)))
            }
            val storedOtp = security.encryptData(uri)
            val id = db.passwordEntryDao().insert(takagi.ru.monica.data.PasswordEntry(
                title = "Synthetic lost-otp", website = "", username = "synthetic-user",
                password = security.encryptData("synthetic-secret"), notes = "Synthetic notes", authenticatorKey = storedOtp,
                bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val result = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, attemptedPosts)
            val rebound = requireNotNull(db.passwordEntryDao().getPasswordEntryById(id))
            if (values.size == 1) {
                assertEquals(0, result.failed)
                assertEquals("lost-otp", rebound.bitwardenCipherId)
            } else {
                assertEquals(1, result.failed)
                assertNull(rebound.bitwardenCipherId)
                assertTrue(rebound.bitwardenLocalModified)
            }
            assertEquals(storedOtp, rebound.authenticatorKey)
        }
    }

    @Test fun lostCreateRebindsWithoutPostingAgainAndKeepsExplicitHistoryClear(): Unit = runBlocking {
        scenario {
            seed("lost-create", 1)
            val id = db.passwordEntryDao().insert(takagi.ru.monica.data.PasswordEntry(
                title = "Synthetic lost-create", website = "", username = "synthetic-user",
                password = security.encryptData("synthetic-secret"), notes = "Synthetic notes",
                bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            db.passwordHistoryDao().insert(takagi.ru.monica.data.PasswordHistoryEntry(entryId = id,
                password = security.encryptData("old-synthetic-secret"), lastUsedAt = java.util.Date.from(java.time.Instant.parse(revision1))))
            assertTrue(BitwardenPasswordHistoryStore(context).clear(id))
            // A fresh service/store sees the earlier explicit clear after an uncertain POST.
            val rebound = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, rebound.uploaded); assertEquals(0, rebound.failed)
            val pending = requireNotNull(db.passwordEntryDao().getPasswordEntryById(id))
            assertEquals("lost-create", pending.bitwardenCipherId)
            assertTrue(pending.bitwardenLocalModified)
            assertTrue(db.passwordHistoryDao().getHistoryByEntryIdSync(id).isEmpty())
            assertNotNull(BitwardenCipherSourceStore(context).read(vault, "lost-create", revision1) { active })
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(1, result.uploaded); assertEquals(0, result.failed)
            assertEquals(JsonArray(emptyList()), remote.getValue("lost-create")["passwordHistory"])
            assertEquals(1, bodies.size)
            assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(id)).bitwardenLocalModified)
        }
    }

    @Test fun staleIdsReuseResolvedAccountForLoginNoteCardAndIdentityAcknowledgments(): Unit = runBlocking {
        for (cached in listOf(null, "", "  ", "invalid-account")) scenario {
            for (type in 1..4) seed("identity-$type", type)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            vault = requireNotNull(db.bitwardenVaultDao().getVaultById(vault.id)).copy(userId = cached)
            db.bitwardenVaultDao().update(vault)
            val login = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "identity-1"))
            db.passwordEntryDao().update(login.copy(title = "Edited identity login", bitwardenLocalModified = true))
            for (type in 2..4) {
                val item = requireNotNull(db.secureItemDao().getByBitwardenCipherIdInVault(vault.id, "identity-$type"))
                db.secureItemDao().update(item.copy(title = "Edited identity item $type", bitwardenLocalModified = true))
            }
            val result = service.uploadModifiedEntries(vault, token, key) as UploadResult.Success
            assertEquals(4, result.uploaded); assertEquals(0, result.failed); assertEquals(4, bodies.size)
            assertTrue(bodies.all { it["encryptedFor"]?.jsonPrimitive?.content == account })
            assertFalse(requireNotNull(db.passwordEntryDao().getPasswordEntryById(login.id)).bitwardenLocalModified)
            for (type in 1..4) assertNotNull(BitwardenCipherSourceStore(context).read(
                vault.copy(userId = account), "identity-$type", revision2) { active })
        }
    }

    @Test fun pendingCreateReconciliationValidatesNullBlankAndMalformedCachedIdentity(): Unit = runBlocking {
        for (cached in listOf(null, "", "   ", "invalid-account")) scenario {
            seed("lost-create", 1)
            vault = vault.copy(userId = cached); db.bitwardenVaultDao().update(vault)
            val id = db.passwordEntryDao().insert(takagi.ru.monica.data.PasswordEntry(
                title = "Synthetic lost-create", website = "", username = "synthetic-user",
                password = security.encryptData("synthetic-secret"), notes = "Synthetic notes",
                bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val result = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded); assertEquals(0, result.failed); assertTrue(bodies.isEmpty())
            assertEquals("lost-create", db.passwordEntryDao().getPasswordEntryById(id)?.bitwardenCipherId)
            assertNotNull(BitwardenCipherSourceStore(context).read(vault.copy(userId = account), "lost-create", revision1) { active })
        }
    }

    @Test fun incompletePullPersistsVerifiedIdentityButPreservesSuccessTimeDirtyAndUnreadableRows(): Unit = runBlocking {
        scenario {
            seed("readable", 1); seed("broken", 1); seed("dirty", 1)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Success)
            val broken = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "broken"))
            val originalBroken = remote.getValue("broken")
            val dirty = requireNotNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "dirty"))
                .copy(title = "Preserved pending edit", bitwardenLocalModified = true)
            db.passwordEntryDao().update(dirty)
            remote["readable"] = JsonObject(remote.getValue("readable") + mapOf(
                "name" to JsonPrimitive(BitwardenCrypto.encryptString("Readable update", key)), "revisionDate" to JsonPrimitive(revision2)))
            remote["broken"] = JsonObject(originalBroken + ("name" to JsonPrimitive("2.corrupt|cipher|mac")))
            vault = requireNotNull(db.bitwardenVaultDao().getVaultById(vault.id)).copy(userId = null, lastSyncAt = 123L)
            db.bitwardenVaultDao().update(vault)
            val issues = BitwardenSyncIssues(); val issueSession = issues.begin(vault.id) { active }
            val result = service.fullSync(vault, token, key, issueSession); issueSession.finish()
            assertTrue(result is SyncResult.Error)
            val identified = requireNotNull(db.bitwardenVaultDao().getVaultById(vault.id))
            assertEquals(account, identified.userId); assertEquals(123L, identified.lastSyncAt)
            assertEquals("Readable update", db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "readable")?.title)
            assertEquals(broken, db.passwordEntryDao().getPasswordEntryById(broken.id))
            assertEquals(dirty, db.passwordEntryDao().getPasswordEntryById(dirty.id))
            assertTrue(requireNotNull(issues.reports.value[vault.id]).items.any { it.itemId == "broken" })
            remote["broken"] = originalBroken
            val fresh = BitwardenSyncService(context, sessionIsActive = { _, candidate -> active && candidate === key })
            assertTrue(fresh.fullSync(identified, token, key) is SyncResult.Success)
            assertTrue(requireNotNull(db.bitwardenVaultDao().getVaultById(vault.id)?.lastSyncAt) > 123L)
            assertEquals(dirty, db.passwordEntryDao().getPasswordEntryById(dirty.id))
        }
    }

    @Test fun invalidOrChangedProfileDoesNotPublishIdentityOrProjectRecords(): Unit = runBlocking {
        for (id in listOf("", "   ", "not-a-uuid", UUID.randomUUID().toString())) scenario {
            seed("preserved", 1)
            syncOverride = """{"profile":{"id":"$id","email":"${vault.email}","securityStamp":"synthetic-stamp"},"ciphers":${JsonArray(remote.values.toList())}}"""
            val before = requireNotNull(db.bitwardenVaultDao().getVaultById(vault.id))
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(before, db.bitwardenVaultDao().getVaultById(vault.id))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "preserved"))
        }
    }

    @Test fun brokenTitlesOnlyDeferPossibleMatchesAndKeepOtherCreatesIdempotent(): Unit = runBlocking {
        scenario {
            val entries = db.passwordEntryDao()
            val wrong = SymmetricCryptoKey(ByteArray(32) { 91 }, ByteArray(32) { 92 })
            val invalidTitle = try { JsonPrimitive(BitwardenCrypto.encryptString("private-title", wrong)) }
                finally { wrong.clear() }
            val originals = (1..7).associate { index ->
                val id = "broken-$index"
                seed(id, 1)
                val original = remote.getValue(id)
                remote[id] = JsonObject(original + ("name" to invalidTitle))
                id to original
            }
            seed("lost", 1)
            val lost = remote.getValue("lost")
            val login = lost.getValue("login").jsonObject + ("username" to JsonPrimitive(BitwardenCrypto.encryptString("other-user", key)))
            remote["lost"] = JsonObject(lost + ("login" to JsonObject(login)))
            suspend fun pending(title: String, username: String) = entries.insert(takagi.ru.monica.data.PasswordEntry(
                title = title, website = "", username = username, password = security.encryptData("synthetic-secret"),
                notes = "Synthetic notes", bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val uncertain = pending("Synthetic broken-1", "synthetic-user")
            val before = entries.getPasswordEntryById(uncertain)
            val fresh = pending("New login", "new-user")
            val prior = pending("Synthetic lost", "other-user")
            acceptLoginCreate = true
            val issues = BitwardenSyncIssues()
            val session = issues.begin(vault.id)
            val result = service.uploadLocalEntries(vault, token, key, session) as UploadResult.Success
            session.finish()
            assertEquals(1, result.uploaded)
            assertEquals(1, result.failed)
            assertEquals(1, attemptedPosts)
            assertEquals("created-1", entries.getPasswordEntryById(fresh)?.bitwardenCipherId)
            assertEquals("lost", entries.getPasswordEntryById(prior)?.bitwardenCipherId)
            assertEquals(before, entries.getPasswordEntryById(uncertain))
            val issue = issues.reports.value.getValue(vault.id).items.single()
            assertEquals("password:$uncertain", issue.itemId)
            assertEquals(SyncIssueReason.DECRYPTION, issue.reason)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertNull(entries.getByBitwardenCipherIdInVault(vault.id, "broken-1"))
            assertEquals(before, entries.getPasswordEntryById(uncertain))
            remote.putAll(originals)
            val retry = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, retry.failed)
            assertEquals("broken-1", entries.getPasswordEntryById(uncertain)?.bitwardenCipherId)
            assertEquals(1, attemptedPosts)
        }
    }

    @Test fun interruptedCreateReadbackRetriesOnlyTheGetAndReportsNetworkFailure(): Unit = runBlocking {
        scenario {
            val entries = db.passwordEntryDao()
            val id = entries.insert(takagi.ru.monica.data.PasswordEntry(
                title = "Pending", website = "", username = "synthetic-user", password = security.encryptData("synthetic-secret"),
                bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val before = entries.getPasswordEntryById(id)
            acceptLoginCreate = true
            interruptedSyncReads = 3
            val issues = BitwardenSyncIssues()
            val session = issues.begin(vault.id)
            val failed = service.uploadLocalEntries(vault, token, key, session) as UploadResult.Success
            session.finish()
            assertEquals(1, failed.failed)
            assertEquals(1, interruptedSyncReads)
            assertEquals(0, attemptedPosts)
            assertEquals(before, entries.getPasswordEntryById(id))
            assertEquals(SyncIssueReason.NETWORK, issues.reports.value.getValue(vault.id).items.single().reason)
            val retry = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(1, retry.uploaded)
            assertEquals(1, attemptedPosts)
            assertEquals("created-1", entries.getPasswordEntryById(id)?.bitwardenCipherId)
        }
    }

    @Test fun staleItemKeyOnlyDiagnosesTheTitleAndExcludesUnrelatedCreates(): Unit = runBlocking {
        scenario {
            seed("legacy", 1)
            val original = remote.getValue("legacy")
            val itemKey = SymmetricCryptoKey(ByteArray(32) { 33 }, ByteArray(32) { 44 })
            val wrapped = try { BitwardenCrypto.wrapSymmetricKey(itemKey, key) } finally { itemKey.clear() }
            val stale = JsonObject(original + ("key" to JsonPrimitive(wrapped)))
            remote["legacy"] = stale
            val entries = db.passwordEntryDao()
            suspend fun pending(title: String) = entries.insert(takagi.ru.monica.data.PasswordEntry(
                title = title, website = "", username = "synthetic-user", password = security.encryptData("synthetic-secret"),
                notes = "Synthetic notes", bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val uncertain = pending("Synthetic legacy")
            val before = entries.getPasswordEntryById(uncertain)
            val other = pending("Different title")
            acceptLoginCreate = true
            val result = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(1, result.uploaded)
            assertEquals(1, result.failed)
            assertEquals("created-1", entries.getPasswordEntryById(other)?.bitwardenCipherId)
            val issues = BitwardenSyncIssues()
            val session = issues.begin(vault.id)
            assertTrue(service.fullSync(vault, token, key, session) is SyncResult.Error)
            session.finish()
            val issue = issues.reports.value.getValue(vault.id).items.single { it.itemId == "legacy" }
            assertEquals(SyncIssueReason.ITEM_KEY_MISMATCH, issue.reason)
            assertNull(issue.title)
            assertNull(entries.getByBitwardenCipherIdInVault(vault.id, "legacy"))
            assertEquals(before, entries.getPasswordEntryById(uncertain))
            assertEquals(stale, remote["legacy"])
            assertTrue(bodies.isEmpty())
            remote["legacy"] = original
            assertEquals(0, (service.uploadLocalEntries(vault, token, key) as UploadResult.Success).failed)
            assertEquals("legacy", entries.getPasswordEntryById(uncertain)?.bitwardenCipherId)
            assertEquals(1, attemptedPosts)
        }
    }

    @Test fun missingOrUnreadableFieldsCannotExcludeADuplicateEvenWithAnotherExactMatch(): Unit = runBlocking {
        scenario {
            seed("exact", 1)
            seed("opaque", 1)
            val corrupt = JsonPrimitive("2.corrupt|cipher|mac")
            val opaque = remote.getValue("opaque") - "notes"
            remote["opaque"] = JsonObject(opaque + mapOf("name" to corrupt,
                "login" to JsonObject(mapOf("password" to corrupt))))
            val entries = db.passwordEntryDao()
            val ids = listOf("Synthetic exact", "New login").map { title ->
                entries.insert(takagi.ru.monica.data.PasswordEntry(
                    title = title, website = "", username = "synthetic-user",
                    password = security.encryptData("synthetic-secret"), notes = "Synthetic notes",
                    bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            }
            val before = ids.map { entries.getPasswordEntryById(it) }
            val result = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(2, result.failed)
            assertEquals(0, attemptedPosts)
            assertEquals(before, ids.map { entries.getPasswordEntryById(it) })
        }
    }

    @Test fun unreadableOrAmbiguousCreateReadbackNeverSendsAnotherPost(): Unit = runBlocking {
        for (field in listOf("name", "notes", "username", "password", "totp", "uri", "ambiguous")) scenario {
            seed("lost-create", 1)
            val source = remote.getValue("lost-create")
            val corrupt = JsonPrimitive("2.corrupt|cipher|mac")
            when (field) {
                "ambiguous" -> remote["duplicate"] = JsonObject(source + ("id" to JsonPrimitive("duplicate")))
                "name", "notes" -> remote["lost-create"] = JsonObject(source + (field to corrupt))
                else -> {
                    val login = source.getValue("login").jsonObject
                    val changed = if (field == "uri") mapOf("uris" to JsonArray(listOf(JsonObject(mapOf("uri" to corrupt)))))
                        else mapOf(field to corrupt)
                    remote["lost-create"] = JsonObject(source + ("login" to JsonObject(login + changed)))
                }
            }
            val id = db.passwordEntryDao().insert(takagi.ru.monica.data.PasswordEntry(
                title = "Synthetic lost-create", website = "", username = "synthetic-user",
                password = security.encryptData("synthetic-secret"), notes = "Synthetic notes",
                bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val before = db.passwordEntryDao().getPasswordEntryById(id)
            val result = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
            assertEquals(0, result.uploaded); assertEquals(1, result.failed)
            assertEquals(before, db.passwordEntryDao().getPasswordEntryById(id))
            assertEquals("No POST after $field readback", 0, attemptedPosts); assertTrue(bodies.isEmpty())
        }
    }

    @Test fun queuedLostCreateCannotBypassReadbackOrReplayInImplicitPass(): Unit = runBlocking {
        scenario {
            seed("lost-create", 1)
            val source = remote.getValue("lost-create")
            val entries = db.passwordEntryDao()
            val queue = db.bitwardenPendingOperationDao()
            val id = entries.insert(takagi.ru.monica.data.PasswordEntry(title = "Synthetic lost-create",
                website = "", username = "synthetic-user", password = security.encryptData("synthetic-secret"),
                notes = "Synthetic notes", bitwardenVaultId = vault.id, bitwardenCipherType = 1, bitwardenLocalModified = true))
            val op = takagi.ru.monica.data.bitwarden.BitwardenPendingOperation(vaultId = vault.id,
                entryId = id, operationType = "CREATE", targetType = "CIPHER", payloadJson = "{}")
            val opId = queue.insert(op)
            try {
                remote["lost-create"] = JsonObject(source + ("name" to JsonPrimitive("2.corrupt|cipher|mac")))
                val retained = entries.getPasswordEntryById(id)
                val issues = BitwardenSyncIssues()
                val session = issues.begin(vault.id)
                val partial = service.processPendingOperations(vault, token, key, session)
                session.finish()
                val issue = issues.reports.value.getValue(vault.id).items.single()
                assertEquals(SyncIssuePhase.CREATE, issue.phase)
                assertEquals(SyncIssueReason.DECRYPTION, issue.reason)
                assertEquals(1, partial.failed); assertEquals(setOf(id), partial.attemptedCreates)
                service.uploadLocalEntries(vault, token, key, alreadyAttemptedCreates = partial.attemptedCreates)
                assertEquals(0, attemptedPosts); assertEquals(retained, entries.getPasswordEntryById(id))
                assertEquals("FAILED", queue.getById(opId)?.status)
                remote["lost-create"] = source
                val retried = service.processPendingOperations(vault, token, key)
                assertEquals(0, retried.failed); assertEquals(1, retried.completed)
                assertEquals("lost-create", entries.getPasswordEntryById(id)?.bitwardenCipherId)
                assertEquals("COMPLETED", queue.getById(opId)?.status); assertEquals(0, attemptedPosts)
            } finally { queue.deleteByVault(vault.id) }
        }
    }

    @Test fun unknownExplicitCreateReceiptIsNeitherReplayedNorConsumedByImplicitUpload(): Unit = runBlocking {
        scenario {
            val entries = db.passwordEntryDao()
            val queue = db.bitwardenPendingOperationDao()
            val id = entries.insert(takagi.ru.monica.data.PasswordEntry(title = "Unconfirmed create",
                website = "", username = "pending", password = security.encryptData("retained"),
                bitwardenVaultId = vault.id, bitwardenLocalModified = true))
            val receipt = takagi.ru.monica.data.bitwarden.BitwardenPendingOperation(vaultId = vault.id,
                entryId = id, operationType = "CREATE", targetType = "CIPHER", payloadJson = "{}",
                status = "IN_PROGRESS", lastAttemptAt = 123L)
            val opId = queue.insert(receipt)
            try {
                val original = entries.getPasswordEntryById(id)
                val before = queue.getById(opId)
                val writes = service.processPendingOperations(vault, token, key)
                assertEquals(0, writes.completed); assertEquals(1, writes.failed)
                service.uploadLocalEntries(vault, token, key, alreadyAttemptedCreates = writes.attemptedCreates)
                val direct = service.uploadLocalEntries(vault, token, key) as UploadResult.Success
                assertEquals(0, direct.uploaded); assertEquals(1, direct.failed); assertEquals(0, attemptedPosts)
                assertEquals(before, queue.getById(opId)); assertEquals(original, entries.getPasswordEntryById(id))
            } finally { queue.deleteByVault(vault.id) }
        }
    }

    @Test fun revokedIdentityPublicationRollsBackBeforeAnyRecordMutation(): Unit = runBlocking {
        scenario {
            vault = vault.copy(userId = null); db.bitwardenVaultDao().update(vault)
            seed("unpublished", 1)
            val guarded = BitwardenSyncService(context, sessionIsActive = { _, candidate -> active && candidate === key },
                publication = { _, _, action -> db.withTransaction { action(); active = false; check(active) } })
            assertTrue(guarded.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(vault, db.bitwardenVaultDao().getVaultById(vault.id))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "unpublished"))
        }
    }

    @Test fun changedTransportRejectsLateProfileWithoutReplacingIdentity(): Unit = runBlocking {
        scenario {
            vault = vault.copy(userId = null); db.bitwardenVaultDao().update(vault)
            seed("wrong-transport", 1)
            val changed = vault.copy(transportRevision = UUID.randomUUID().toString())
            db.bitwardenVaultDao().update(changed)
            assertTrue(service.fullSync(vault, token, key) is SyncResult.Error)
            assertEquals(changed, db.bitwardenVaultDao().getVaultById(vault.id))
            assertNull(db.passwordEntryDao().getByBitwardenCipherIdInVault(vault.id, "wrong-transport"))
        }
    }

    @Test fun cancelledIdentityPublicationDoesNotCacheAProfile(): Unit = runBlocking {
        scenario {
            vault = vault.copy(userId = null); db.bitwardenVaultDao().update(vault)
            try {
                service.rememberValidatedIdentity(vault,
                    takagi.ru.monica.bitwarden.api.ProfileResponse(id = account, email = vault.email), key) {
                    throw kotlinx.coroutines.CancellationException("Synthetic cancellation")
                }
                fail("Canceled identity publication returned")
            } catch (_: kotlinx.coroutines.CancellationException) { }
            assertEquals(vault, db.bitwardenVaultDao().getVaultById(vault.id))
        }
    }

    private suspend fun scenario(modern: Boolean = false, block: suspend Fixture.() -> Unit) {
        val enableLoopback = InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName &&
            !ServerTransport.httpAllowed(context)
        val unlocked = SessionManager.isUnlocked.value
        val cache = SecurityManager::class.java.getDeclaredField("processCachedMdk").apply { isAccessible = true }
        val original = cache.get(null)
        val synthetic = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        cache.set(null, synthetic)
        SessionManager.markUnlocked()
        try {
            if (enableLoopback) ServerTransport.setHttp(context, true)
            MockWebServer().use { server ->
                val fixture = Fixture(server, modern)
                try { fixture.initialize(); fixture.block() } finally { fixture.close() }
            }
        } finally {
            cache.set(null, original)
            synthetic.fill(0)
            if (!unlocked) SessionManager.markLocked()
            if (enableLoopback) {
                ServerTransport.setHttp(context, false)
                // Wait for the asynchronous preference write before instrumentation exits.
                val prefs = context.getSharedPreferences("webdav_config", android.content.Context.MODE_PRIVATE)
                check(prefs.edit().commit())
            }
        }
    }

    private inner class Fixture(private val server: MockWebServer, private val modern: Boolean) {
        val account = UUID.randomUUID().toString()
        val token = "synthetic-document-token"
        private var accountKeys: JsonObject? = null
        val key = if (modern) newAccountKey() else
            SymmetricCryptoKey(ByteArray(32) { (it + 1).toByte() }, ByteArray(32) { (it + 33).toByte() })

        private fun newAccountKey(): SymmetricCryptoKey {
            val email = "$account@example.invalid"
            val password = "Synthetic registration only"
            val registration = BitwardenV2Registration.request(email, token, password, null)
            accountKeys = registration.getValue("accountKeys").jsonObject
            val wrapped = registration.getValue("masterPasswordUnlock").jsonObject.getValue("masterKeyWrappedUserKey")
            val master = BitwardenCrypto.deriveMasterKeyArgon2(password, email, 6, 32, 4)
            val stretched = try { BitwardenCrypto.stretchMasterKey(master) } finally { master.fill(0) }
            return try { BitwardenCrypto.decryptSymmetricKey(wrapped.jsonPrimitive.content, stretched) }
            finally { stretched.clear() }
        }
        val security = SecurityManager(context)
        var active = true
        var revokeOnCipherGet = false
        val service = BitwardenSyncService(context, sessionIsActive = { _, candidate -> active && candidate === key })
        val remote = ConcurrentHashMap<String, JsonObject>()
        val bodies = CopyOnWriteArrayList<JsonObject>()
        val revision1 = "2026-11-03T00:00:00Z"
        val revision2 = "2026-11-04T01:00:00Z"
        var attemptedPosts = 0
        var acceptLoginCreate = false
        var loseCreateReply = false
        @Volatile var interruptedSyncReads = 0
        var syncOverride: String? = null
        var syncTransform: (JsonObject) -> JsonObject = { it }
        var extraFolders = JsonArray(emptyList())
        var extraSends = JsonArray(emptyList())
        var updateStatus = 200
        var acknowledgmentTransform: (JsonObject) -> JsonObject = { it }
        lateinit var vault: BitwardenVault
        val repository by lazy { takagi.ru.monica.bitwarden.repository.BitwardenRepository.getInstance(context) }
        @Suppress("UNCHECKED_CAST")
        private fun <T> cache(name: String): MutableMap<Long, T> =
            repository.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(repository) as MutableMap<Long, T>

        suspend fun initialize() {
            val endpoint = server.url("/").toString()
            val id = db.bitwardenVaultDao().insert(BitwardenVault(email = "$account@example.invalid",
                canonicalEmail = "$account@example.invalid", userId = account,
                accountKey = takagi.ru.monica.bitwarden.BitwardenVaultIdentity.buildAccountKey(endpoint, account, "$account@example.invalid"),
                serverUrl = endpoint, identityUrl = endpoint, apiUrl = endpoint, isLocked = false,
                isConnected = true, accessTokenExpiresAt = System.currentTimeMillis() + 3_600_000L))
            vault = requireNotNull(db.bitwardenVaultDao().getVaultById(id))
            cache<SymmetricCryptoKey>("symmetricKeyCache")[id] = key
            cache<String>("accessTokenCache")[id] = token
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.getHeader("Authorization") != "Bearer $token") return MockResponse().setResponseCode(401)
                    val path = request.requestUrl?.encodedPath.orEmpty()
                    if (request.method == "POST" && path == "/ciphers") {
                        attemptedPosts++
                        if (acceptLoginCreate) {
                            val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                            val id = "created-$attemptedPosts"
                            val returned = if (modern) body - "encryptedFor" - "encryptedByKeyId" else body
                            val created = JsonObject(returned + ("id" to JsonPrimitive(id)) + ("revisionDate" to JsonPrimitive(revision2)))
                            remote[id] = created
                            if (loseCreateReply) return ok(created.toString()).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                            return ok(created.toString())
                        }
                    }
                    val profile = buildJsonObject {
                        put("id", account)
                        put("email", vault.email)
                        put("securityStamp", "synthetic-stamp")
                        accountKeys?.let { put("accountKeys", it) }
                    }.toString()
                    if (path == "/accounts/profile") return ok(profile)
                    if (path == "/sync" && interruptedSyncReads > 0) {
                        interruptedSyncReads--
                        return ok("x".repeat(8192)).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
                    }
                    if (path == "/sync") return ok(syncOverride ?: """{"profile":$profile,"ciphers":${JsonArray(remote.values.map(syncTransform))},"folders":$extraFolders,"sends":$extraSends}""")
                    if (request.method == "PUT" && path.endsWith("/delete")) {
                        val id = path.removePrefix("/ciphers/").removeSuffix("/delete")
                        val original = remote[id] ?: return MockResponse().setResponseCode(404)
                        val deleted = JsonPrimitive("2026-11-05T02:00:00Z")
                        remote[id] = JsonObject(original + mapOf("deletedDate" to deleted, "revisionDate" to deleted))
                        return MockResponse().setResponseCode(204)
                    }
                    val original = remote[path.removePrefix("/ciphers/")] ?: return MockResponse().setResponseCode(404)
                    if (request.method == "GET") { if (revokeOnCipherGet) active = false; return ok(original.toString()) }
                    if (request.method == "PUT") {
                        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                        bodies += body
                        if (updateStatus != 200) return MockResponse().setResponseCode(updateStatus)
                        if (body["lastKnownRevisionDate"] != original["revisionDate"] || body["encryptedFor"]?.jsonPrimitive?.content != account)
                            return MockResponse().setResponseCode(409)
                        val actual = acknowledgmentTransform(JsonObject(body + ("id" to original.getValue("id")) + ("revisionDate" to JsonPrimitive(revision2))))
                        remote[original["id"]!!.jsonPrimitive.content] = actual
                        return ok(actual.toString())
                    }
                    return MockResponse().setResponseCode(405)
                }
            }
        }

        fun seed(id: String, type: Int) {
            fun enc(value: String) = JsonPrimitive(BitwardenCrypto.encryptString(value, key))
            val section = when (type) {
                1 -> "login" to JsonObject(mapOf("username" to enc("synthetic-user"), "password" to enc("synthetic-secret"), "FutureLogin" to JsonPrimitive("keep")))
                2 -> "secureNote" to JsonObject(mapOf("type" to JsonPrimitive(0), "FutureSection" to JsonPrimitive("keep")))
                3 -> "card" to JsonObject(mapOf("number" to enc("4242424242424242"), "FutureSection" to JsonPrimitive("keep")))
                else -> "identity" to JsonObject(mapOf("firstName" to enc("Synthetic"), "FutureSection" to JsonPrimitive("keep")))
            }
            remote[id] = JsonObject(mapOf("id" to JsonPrimitive(id), "type" to JsonPrimitive(type), "name" to enc("Synthetic $id"),
                "notes" to enc("Synthetic notes"), "revisionDate" to JsonPrimitive(revision1), "archivedDate" to JsonPrimitive("2026-11-02T00:00:00Z"),
                "FutureEnvelope" to JsonObject(mapOf("keep" to JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(2))))),
                "passwordHistory" to JsonArray(listOf(JsonObject(mapOf("password" to enc("old-synthetic-secret"), "lastUsedDate" to JsonPrimitive(revision1), "FutureHistory" to JsonPrimitive(99))))),
                "attachments" to JsonArray(emptyList()), section))
        }

        private fun ok(value: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(value)
        suspend fun close() {
            if (::vault.isInitialized) {
                cache<SymmetricCryptoKey>("symmetricKeyCache").remove(vault.id)
                cache<String>("accessTokenCache").remove(vault.id)
                db.passwordEntryDao().deleteAllByBitwardenVaultId(vault.id)
                db.secureItemDao().deleteAllByBitwardenVaultId(vault.id)
                db.passkeyDao().deleteAllByBitwardenVaultId(vault.id)
                db.bitwardenConflictBackupDao().deleteByVault(vault.id)
                db.bitwardenPendingOperationDao().deleteByVault(vault.id)
                db.bitwardenSyncRawEntryRecordDao().deleteByVault(vault.id)
                db.bitwardenSendDao().deleteByVault(vault.id)
                db.bitwardenFolderDao().deleteByVault(vault.id)
                db.bitwardenVaultDao().deleteById(vault.id)
            }
            key.clear()
        }
    }
}

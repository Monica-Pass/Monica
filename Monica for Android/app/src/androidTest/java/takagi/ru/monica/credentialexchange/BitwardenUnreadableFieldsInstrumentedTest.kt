package takagi.ru.monica.credentialexchange

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.After
import androidx.test.platform.app.InstrumentationRegistry
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import org.junit.runner.RunWith
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.service.*

/** Exercises real encrypted source retention and Room projection using an isolated fake server. */
@RunWith(AndroidJUnit4::class)
class BitwardenUnreadableFieldsInstrumentedTest {
    private val mdkCache = SecurityManager::class.java.getDeclaredField("processCachedMdk").apply { isAccessible = true }
    private var originalMdk: Any? = null
    private var originallyUnlocked = false
    private var fixtureMdk: ByteArray? = null

    @Before fun authenticateIsolatedFixture() {
        val packageName = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        check(packageName.startsWith("takagi.ru.monica.") &&
            InstrumentationRegistry.getArguments().getString("isolatedPackage") == packageName) {
            "Run only in an explicitly opted-in disposable application ID"
        }
        originalMdk = mdkCache.get(null)
        originallyUnlocked = SessionManager.isUnlocked.value
        fixtureMdk = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        mdkCache.set(null, fixtureMdk)
        SessionManager.markUnlocked()
    }

    @After fun restoreFixtureAuthentication() {
        if (fixtureMdk != null) {
            mdkCache.set(null, originalMdk)
            fixtureMdk?.fill(0)
            if (!originallyUnlocked) SessionManager.markLocked()
        }
    }

    @Test fun freshAndRepeatedSyncImportReadableLoginAndRetainOriginalCiphertext() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.bitwarden()
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(target.databaseId))
            val source = source(f, unreadable = true)
            val wire = source.toString()
            f.remote.created += source
            val service = BitwardenSyncService(f.context)
            val reports = BitwardenSyncIssues()
            val issues = reports.begin(vault.id)
            assertTrue(service.fullSync(vault, f.accessToken, f.vaultKey, issues) is SyncResult.Success)
            assertEquals(SyncIssueReason.PARTIAL_CUSTOM_FIELDS, reports.reports.value.getValue(vault.id).items.single().reason)
            issues.finish()
            var entry = f.importedPasswords(target).single()
            assertEquals("synthetic-user", entry.username)
            assertEquals("synthetic-password", f.security.decryptDataIfMonicaCiphertext(entry.password))
            assertFalse(entry.bitwardenLocalModified)
            val fields = f.db.customFieldDao().getFieldsByEntryIdSync(entry.id)
            assertTrue(fields.any { it.title == "readable" && it.value == "retained" })
            assertFalse(fields.any { it.title == "opaque-value" })
            val sourceStore = BitwardenCipherSourceStore(f.context)
            val retained = requireNotNull(sourceStore.read(vault, source.getString("id"), revision, { true }))
            assertEquals(Json.parseToJsonElement(wire), retained.sourceDocument)
            // Recreating only this synthetic projection exercises a fresh local download.
            f.db.passwordEntryDao().deletePasswordEntryById(entry.id)
            assertTrue(service.fullSync(vault, f.accessToken, f.vaultKey) is SyncResult.Success)
            entry = f.importedPasswords(target).single()
            assertEquals("synthetic-password", f.security.decryptDataIfMonicaCiphertext(entry.password))
            assertEquals(wire, source.toString())
            var rejected = false
            try { sourceStore.read(vault, source.getString("id"), revision, { false }) }
            catch (_: IllegalStateException) { rejected = true }
            assertTrue("A revoked session must not read retained plaintext", rejected)
        } finally { f.close() }
    }

    @Test fun changedRevisionRetainsLocalReadableFieldsAndBlocksAllUploadOfPartialRecord() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.bitwarden()
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(target.databaseId))
            val source = source(f, unreadable = false)
            f.remote.created += source
            val service = BitwardenSyncService(f.context)
            assertTrue(service.fullSync(vault, f.accessToken, f.vaultKey) is SyncResult.Success)
            val before = f.importedPasswords(target).single()
            assertTrue(f.db.customFieldDao().getFieldsByEntryIdSync(before.id).any { it.title == "opaque-value" })
            val other = SymmetricCryptoKey(ByteArray(32) { 31 }, ByteArray(32) { 47 })
            try {
                source.getJSONArray("fields").getJSONObject(1).put("value", BitwardenCrypto.encryptString("unreadable now", other))
            } finally { other.clear() }
            source.put("revisionDate", "2026-12-05T01:00:00Z")
            assertTrue(service.fullSync(vault, f.accessToken, f.vaultKey) is SyncResult.Success)
            val imported = f.importedPasswords(target).single()
            assertTrue(f.db.customFieldDao().getFieldsByEntryIdSync(imported.id).any {
                it.title == "opaque-value" && it.value == "previously readable"
            })
            assertFalse(imported.bitwardenLocalModified)
            f.db.passwordEntryDao().update(imported.copy(notes = "local edit must survive", bitwardenLocalModified = true))
            while (f.server.takeRequest(50, TimeUnit.MILLISECONDS) != null) { /* Drain previous reads. */ }
            val wire = source.toString()
            val reports = BitwardenSyncIssues()
            val issues = reports.begin(vault.id)
            val upload = service.uploadModifiedEntries(vault, f.accessToken, f.vaultKey, issues)
            assertTrue(upload is UploadResult.Success && upload.failed == 1 && upload.uploaded == 0)
            issues.finish()
            assertEquals(SyncIssueReason.UNREADABLE_CUSTOM_FIELDS, reports.reports.value.getValue(vault.id).items.single().reason)
            var request = f.server.takeRequest(100, TimeUnit.MILLISECONDS)
            while (request != null) {
                assertFalse("A partial projection must never reach a mutation endpoint", request.method in listOf("PUT", "POST", "DELETE"))
                request = f.server.takeRequest(100, TimeUnit.MILLISECONDS)
            }
            val retained = f.importedPasswords(target).single()
            assertTrue(retained.bitwardenLocalModified)
            assertEquals("local edit must survive", retained.notes)
            assertEquals(wire, source.toString())
        } finally { f.close() }
    }

    @Test fun badCorePasswordStillFailsAndRetainsThePreviousLocalRecordAndSourceRevision() = runBlocking {
        val f = TransferFixture()
        try {
            val target = f.bitwarden()
            val vault = requireNotNull(f.db.bitwardenVaultDao().getVaultById(target.databaseId))
            val source = source(f, unreadable = true)
            f.remote.created += source
            val service = BitwardenSyncService(f.context)
            assertTrue(service.fullSync(vault, f.accessToken, f.vaultKey) is SyncResult.Success)
            val before = f.importedPasswords(target).single()
            val wire = source.toString()
            val other = SymmetricCryptoKey(ByteArray(32) { 53 }, ByteArray(32) { 59 })
            try {
                source.getJSONObject("login").put("password", BitwardenCrypto.encryptString("bad password", other))
            } finally { other.clear() }
            source.put("revisionDate", "2026-12-05T02:00:00Z")
            assertTrue(service.fullSync(vault, f.accessToken, f.vaultKey) is SyncResult.Error)
            assertEquals(before, f.importedPasswords(target).single())
            val retained = BitwardenCipherSourceStore(f.context).read(vault, source.getString("id"), revision, { true })
            assertEquals(Json.parseToJsonElement(wire), requireNotNull(retained).sourceDocument)
        } finally { f.close() }
    }

    private val revision = "2026-12-05T00:00:00Z"
    private fun source(f: TransferFixture, unreadable: Boolean): JSONObject {
        fun seal(value: String) = BitwardenCrypto.encryptString(value, f.vaultKey)
        val other = SymmetricCryptoKey(ByteArray(32) { 61 }, ByteArray(32) { 67 })
        return try {
            fun opaque(value: String) = if (unreadable) BitwardenCrypto.encryptString(value, other) else seal(value)
            JSONObject().put("id", UUID.randomUUID().toString()).put("type", 1)
                .put("name", seal("${f.prefix}-custom-fields")).put("revisionDate", revision)
                .put("favorite", false).put("reprompt", 0)
                .put("login", JSONObject().put("username", seal("synthetic-user"))
                    .put("password", seal("synthetic-password"))
                    .put("uris", JSONArray().put(JSONObject().put("uri", seal("https://example.invalid")))))
                .put("fields", JSONArray()
                    .put(JSONObject().put("name", seal("readable")).put("value", seal("retained")).put("type", 0))
                    .put(JSONObject().put("name", seal("opaque-value")).put("value", opaque("previously readable")).put("type", 0))
                    .put(JSONObject().put("name", opaque("opaque-name")).put("value", opaque("opaque")).put("type", 1)
                        .put("futureMetadata", JSONObject().put("keep", true))))
                .put("futureEnvelope", JSONObject().put("keep", true))
        } finally { other.clear() }
    }
}

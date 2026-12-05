package takagi.ru.monica.credentialexchange

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import takagi.ru.monica.bitwarden.service.*

/** Opt-in test against a disposable loopback Vaultwarden, with a synthetic account prepared by the host. */
class Issue189LocalServerTest {
    @Test fun uploadsBackupEligiblePasskeyAndKeepsRestrictedKeyLocal() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val sessionFile = java.io.File(ctx.filesDir, "issue189-local.json")
        assumeTrue(android.os.Process.myUid() / 100000 > 0 && sessionFile.exists())
        val account = JSONObject(sessionFile.readText())
        val fixture = TransferFixture()
        try {
            val password = "Monica-Autofill-Test-2026!"
            if (!fixture.security.isMasterPasswordSet()) fixture.security.setMasterPassword(password)
            check(fixture.security.unlockVaultWithPassword(password))
            val target = fixture.bitwarden()
            val endpoint = "http://127.0.0.1:18491"
            val vault = checkNotNull(fixture.db.bitwardenVaultDao().getVaultById(target.databaseId)).copy(
                serverUrl = endpoint, apiUrl = "$endpoint/api/", identityUrl = "$endpoint/identity/",
                userId = account.getString("userId"))
            assertTrue(fixture.importer.importExchange(fixture.decoded(), target).queuedToBitwarden)
            val sync = BitwardenSyncService(fixture.context)
            val issues = BitwardenSyncIssues()
            suspend fun upload(): List<BitwardenSyncIssue> {
                val attempt = issues.begin(vault.id)
                sync.uploadLocalEntries(vault, account.getString("token"), fixture.vaultKey, attempt)
                attempt.finish()
                return issues.reports.value.getValue(vault.id).items
            }
            assertTrue(upload().isEmpty())
            val original = fixture.importedKeys(target).single()
            assertEquals("SYNCED", original.syncStatus)
            assertNotNull(original.bitwardenCipherId)
            val restricted = original.copy(id = 0, credentialId = java.util.UUID.randomUUID().toString(),
                boundPasswordId = null, backupEligible = false, backupState = false,
                bitwardenCipherId = null, syncStatus = "PENDING")
            val id = fixture.db.passkeyDao().insertCopy(restricted)
            val failed = upload().single()
            assertEquals("passkey:$id", failed.itemId)
            assertEquals(SyncIssueReason.REJECTED, failed.reason)
            val retained = fixture.db.passkeyDao().getAllPasskeysSync().single { it.id == id }
            assertEquals(restricted.privateKeyAlias, retained.privateKeyAlias)
            assertNull(retained.bitwardenCipherId)
        } finally {
            fixture.close()
        }
    }
}

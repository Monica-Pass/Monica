package takagi.ru.monica.bitwarden

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto.SymmetricCryptoKey
import takagi.ru.monica.bitwarden.service.BitwardenSyncService
import takagi.ru.monica.bitwarden.service.SyncResult
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import java.util.UUID

/** Run seed and verify in separate instrumentation processes to check actual persisted state. */
@RunWith(AndroidJUnit4::class)
class BitwardenSyncIdentityRestartInstrumentedTest {
    @Test fun identityAndPendingDataSurviveRestart(): Unit = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val arguments = InstrumentationRegistry.getArguments()
        val phase = arguments.getString("identityRestartPhase") ?: "roundtrip"
        require(phase in setOf("seed", "verify", "roundtrip"))
        val prefs = context.getSharedPreferences("pr202_identity_restart_fixture", 0)
        val security = SecurityManager(context)
        val password = arguments.getString("testMasterPassword") ?: "Synthetic-PR202-Master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password)) { "Use the owned synthetic test application" }
        instrumentation.runOnMainSync { SessionManager.markUnlocked() }
        val database = PasswordDatabase.getDatabase(context)
        val vaultDao = database.bitwardenVaultDao()
        val entries = database.passwordEntryDao()
        if (phase != "verify") {
            check(!prefs.contains("vault")) { "Prior restart fixture must be verified before reseeding" }
            MockWebServer().use { server ->
                val account = UUID.randomUUID().toString()
                val endpoint = server.url("/").toString()
                val key = SymmetricCryptoKey(ByteArray(32) { 31 }, ByteArray(32) { 57 })
                try {
                    val candidate = BitwardenVault(email = "$account@example.invalid", serverUrl = endpoint,
                        identityUrl = endpoint, apiUrl = endpoint, isLocked = false, isConnected = true,
                        syncEnabled = false, userId = null, lastSyncAt = 123L, revisionDate = "synthetic-stamp")
                    val vault = candidate.copy(id = vaultDao.insert(candidate))
                    val pendingId = entries.insert(PasswordEntry(title = "Synthetic retained create", website = "",
                        username = "synthetic", password = security.encryptData("synthetic-pending-secret"),
                        bitwardenVaultId = vault.id, bitwardenLocalModified = true))
                    check(prefs.edit().putLong("vault", vault.id).putLong("pending", pendingId)
                        .putString("account", account).putInt("pid", android.os.Process.myPid()).commit())
                    val body = buildJsonObject {
                        putJsonObject("profile") {
                            put("id", account); put("email", vault.email); put("securityStamp", "synthetic-stamp")
                        }
                        putJsonArray("ciphers") {
                            add(buildJsonObject {
                                put("id", "synthetic-unreadable"); put("type", 1)
                                put("name", "2.corrupt|cipher|mac"); put("revisionDate", "2026-12-01T00:00:00Z")
                                putJsonObject("login") { put("password", BitwardenCrypto.encryptString("synthetic", key)) }
                            })
                        }
                    }
                    server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(body.toString()))
                    val service = BitwardenSyncService(context, sessionIsActive = { id, captured -> id == vault.id && captured === key })
                    assertTrue(service.fullSync(vault, "synthetic-restart-token", key) is SyncResult.Error)
                    assertEquals(account, vaultDao.getVaultById(vault.id)?.userId)
                    assertEquals(123L, vaultDao.getVaultById(vault.id)?.lastSyncAt)
                } finally { key.clear() }
            }
        }
        if (phase != "seed") {
            val vaultId = prefs.getLong("vault", -1)
            require(vaultId > 0)
            val row = requireNotNull(vaultDao.getVaultById(vaultId))
            val account = requireNotNull(prefs.getString("account", null))
            require(row.email == "$account@example.invalid")
            if (phase == "verify") assertNotEquals(prefs.getInt("pid", -1), android.os.Process.myPid())
            assertEquals(account, row.userId); assertEquals(123L, row.lastSyncAt)
            val pending = requireNotNull(entries.getPasswordEntryById(prefs.getLong("pending", -1)))
            assertEquals(vaultId, pending.bitwardenVaultId); assertNull(pending.bitwardenCipherId)
            assertTrue(pending.bitwardenLocalModified)
            assertEquals("synthetic-pending-secret", security.decryptData(pending.password))
            entries.deleteAllByBitwardenVaultId(vaultId)
            database.bitwardenSyncRawEntryRecordDao().deleteByVault(vaultId)
            vaultDao.deleteById(vaultId)
            check(prefs.edit().clear().commit())
        }
    }
}

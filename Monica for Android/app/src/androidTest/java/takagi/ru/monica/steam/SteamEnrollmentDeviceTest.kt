package takagi.ru.monica.steam

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamStorageSource
import takagi.ru.monica.steam.network.SteamProtoWriter
import takagi.ru.monica.steam.service.SteamLoginImportService
import takagi.ru.monica.steam.ui.SteamViewModel
import takagi.ru.monica.steam.ui.readSteamStorageSource
import takagi.ru.monica.steam.ui.saveSteamStorageSource
import takagi.ru.monica.utils.AppLocaleStringResolver
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.steam.data.SteamAccountRepository
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.steam.importer.SteamMaFileParser

class SteamEnrollmentDeviceTest {
    @Test fun emailEnrollmentFromExternalVaultCommitsBeforeSendingAndSurvivesLostResponse() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(SecureStorageStartup.prepareForEntry(context, 15000) is SecureStartupResult.Ready)
        val original = readSteamStorageSource(context)
        val unlocked = SessionManager.isUnlocked.value
        val db = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java).build()
        val repo = SteamAccountRepository(db.steamAccountDao(), SecurityManager(context))
        val key = KeyPairGenerator.getInstance("RSA").generateKeyPair().public as RSAPublicKey
        val id = 76561198000000001L
        var attempts = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val method = request.url.pathSegments[1]
            val body = SteamProtoWriter()
            when (method) {
                "GetPasswordRSAPublicKey" -> Unit
                "BeginAuthSessionViaCredentials" -> {
                    body.writeUint64(1, 42)
                    body.writeBytes(2, byteArrayOf(1, 2, 3))
                    body.writeMessage(4, SteamProtoWriter().apply { writeVarint(1, 2) })
                    body.writeUint64(5, id)
                }
                "UpdateAuthSessionWithSteamGuardCode" -> Unit
                "PollAuthSessionStatus" -> {
                    val sub = Base64.getUrlEncoder().encodeToString("""{"sub":"$id"}""".toByteArray())
                    body.writeString(4, "fixture.$sub.test")
                    body.writeString(3, "fixture")
                }
                "AddAuthenticator" -> {
                    body.writeBytes(1, ByteArray(20) { (it + attempts).toByte() })
                    body.writeFixed64(2, 42)
                    body.writeString(3, "fixture-recovery")
                    body.writeVarint(10, 1)
                    body.writeVarint(12, 3)
                }
                "FinalizeAddAuthenticator" -> {
                    val draft = runBlocking { repo.getAccounts().last() }
                    check(draft.revocationCode == "fixture-recovery" && !draft.canApproveLogins)
                    attempts++
                    if (attempts == 1) throw IOException("lost response")
                    body.writeBool(1, true)
                    body.writeBool(2, false)
                    body.writeVarint(4, 2)
                }
                else -> error("Unexpected API")
            }
            val data = if (method == "GetPasswordRSAPublicKey") {
                """{"response":{"publickey_mod":"${key.modulus.toString(16)}","publickey_exp":"10001","timestamp":"1"}}""".toByteArray()
            } else body.toByteArray()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("fixture").body(data.toResponseBody()).build()
        }.build()
        var model: SteamViewModel? = null
        try {
            SessionManager.markUnlocked()
            saveSteamStorageSource(context, SteamStorageSource.Local)
            val vm = withContext(Dispatchers.Main) {
                SteamViewModel(context, repo, loginImportService = SteamLoginImportService(AppLocaleStringResolver(context), client))
            }.also { model = it }
            suspend fun step(block: () -> Unit) {
                withContext(Dispatchers.Main) { block() }
                withTimeout(10000) { vm.uiState.first { !it.loginBusy } }
            }
            for (source in listOf(SteamStorageSource.KeePass(41), SteamStorageSource.Bitwarden(42))) {
                step { vm.selectStorageSource(source) }
                assertEquals(source, vm.uiState.value.storageSource)
                step { vm.beginSteamLogin("demo", "fixture", "remark") }
                assertEquals(SteamStorageSource.Local, vm.uiState.value.storageSource)
                step { vm.submitSteamLoginCode("email") }
                val consent = checkNotNull(vm.uiState.value.pendingLoginChallenge)
                step { vm.confirmSteamAuthenticatorImport(consent.pendingSessionId) }
                step { vm.submitSteamLoginCode("activation") }
                assertTrue(vm.uiState.value.pendingLoginChallenge == null)
                assertEquals(attempts, repo.getAccounts().size)
            }
            val rows = repo.getAccounts()
            assertEquals(2, attempts)
            assertFalse(rows.first().canApproveLogins)
            assertTrue(rows.first().displayName.contains("remark") && rows.first().displayName != "remark")
            assertEquals("remark", rows.last().displayName)
            assertTrue(rows.last().canApproveLogins)
            assertEquals(rows.last().id, vm.uiState.value.lastEnrolledAccountId)
        } finally {
            model?.viewModelScope?.coroutineContext?.get(Job)?.cancelAndJoin()
            db.close()
            saveSteamStorageSource(context, original)
            if (!unlocked) SessionManager.markLocked()
        }
    }

    @Test fun encryptedRecoverySurvivesReopenAndNeverReplacesOlderCopies() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(SecureStorageStartup.prepareForEntry(context, 15000) is SecureStartupResult.Ready)
        val name = "steam-enrollment-" + UUID.randomUUID()
        fun open() = Room.databaseBuilder(context, SteamDatabase::class.java, name).build()
        var db = open()
        fun repository() = SteamAccountRepository(db.steamAccountDao(), SecurityManager(context))
        val id = "76561198000000001"
        val key = "MTIzNDU2Nzg5MDEyMzQ1Njc4OTA="
        val raw = """{"steamid":"$id","shared_secret":"$key","revocation_code":"fixture","fully_enrolled":false}"""
        val draft = SteamMaFileParser().parseSteamGuardJson(id, "fixture-device", raw, null, null, "pending")
        val completed = SteamMaFileParser().parseSteamGuardJson(
            id, "fixture-device", raw.replace("false", "true"), "fixture-session", null, "ready"
        )
        try {
            val repo = repository()
            val oldId = repo.upsertFromMaFile(draft.copy(displayName = "old", sharedSecret = "YWJjZA=="))
            val old = db.steamAccountDao().getById(oldId)
            val pendingId = repo.saveEnrollment(draft, null, true) { true }
            val row = checkNotNull(db.steamAccountDao().getById(pendingId))
            assertTrue(row.id != oldId && row.sharedSecret != key && row.rawSteamGuardJson != raw)
            assertTrue(row.revocationCode != "fixture" && row.accessToken == null)
            db.close()
            db = open()
            val reopened = repository()
            val restored = checkNotNull(reopened.getAccount(pendingId))
            assertTrue(restored.sharedSecret == key && restored.rawSteamGuardJson == raw)
            assertFalse(restored.canApproveLogins)
            assertEquals(pendingId, reopened.saveEnrollment(draft, pendingId, true) { true })
            assertTrue(runCatching { reopened.saveEnrollment(completed, pendingId, false, draft) { false } }.isFailure)
            assertTrue(db.steamAccountDao().getById(pendingId) == row)
            assertEquals(pendingId, reopened.saveEnrollment(completed, pendingId, false, draft) { true })
            assertTrue(checkNotNull(reopened.getAccount(pendingId)).canApproveLogins)
            assertTrue(runCatching { reopened.saveEnrollment(completed, pendingId, false, draft) { true } }.isFailure)
            assertTrue(db.steamAccountDao().getById(oldId) == old)
            val editedId = reopened.saveEnrollment(draft, null, true) { true }
            reopened.updateDisplayName(editedId, "edited")
            assertTrue(runCatching { reopened.saveEnrollment(completed, editedId, false, draft) { true } }.isFailure)
            assertEquals("edited", reopened.getAccount(editedId)?.displayName)
            assertEquals(3, db.steamAccountDao().count())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}

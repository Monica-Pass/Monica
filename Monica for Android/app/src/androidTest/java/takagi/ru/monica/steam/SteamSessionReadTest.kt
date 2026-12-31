package takagi.ru.monica.steam

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.steam.data.*
import takagi.ru.monica.steam.importer.SteamMaFileParser
import takagi.ru.monica.steam.network.*
import takagi.ru.monica.steam.ui.*

class SteamSessionReadTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun withAccount(
        client: OkHttpClient,
        test: suspend (SteamViewModel, SteamAccountRepository, Long) -> Unit
    ) = runBlocking {
        check(SecureStorageStartup.prepareForEntry(context, 15000) is SecureStartupResult.Ready)
        val oldSource = readSteamStorageSource(context)
        val unlocked = SessionManager.isUnlocked.value
        val db = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java).build()
        val repo = SteamAccountRepository(db.steamAccountDao(), SecurityManager(context))
        var model: SteamViewModel? = null
        try {
            saveSteamStorageSource(context, SteamStorageSource.Local)
            SessionManager.markUnlocked()
            val token = "old.eyJleHAiOjQxMDI0NDQ4MDB9.signature"
            val payload = SteamMaFileParser().parse(
                """{"steamid":"76561198000000001","shared_secret":"MTIzNDU2Nzg5MDEyMzQ1Njc4OTA=","access_token":"$token","refresh_token":"initial"}"""
            )
            val id = repo.upsertFromMaFile(payload)
            val api = SteamApiClient(client)
            val vm = withContext(Dispatchers.Main) {
                SteamViewModel(context, repo, loginApprovalService = SteamLoginApprovalService(api),
                    sessionRefreshService = SteamSessionRefreshService(api))
            }.also { model = it }
            withTimeout(10000) { vm.uiState.first { it.accounts.size == 1 } }
            test(vm, repo, id)
            assertTrue(repo.getAccount(id)?.sharedSecret == payload.sharedSecret)
        } finally {
            model?.viewModelScope?.coroutineContext?.get(Job)?.cancelAndJoin()
            db.close()
            saveSteamStorageSource(context, oldSource)
            if (!unlocked) SessionManager.markLocked()
        }
    }

    @Test fun explicitCheckRecoversOnceAndSeparatesTimeoutFromRejection() {
        val attempts = AtomicInteger()
        val renewals = AtomicInteger()
        val mode = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            var status = 200
            val body = when {
                "GenerateAccessTokenForApp" in request.url.encodedPath -> {
                    renewals.incrementAndGet()
                    if (mode.get() == 3) throw SocketTimeoutException()
                    SteamProtoWriter().apply {
                        writeString(1, "fresh.eyJleHAiOjQxMDI0NDQ4MDB9.signature")
                        writeString(2, "rotated")
                    }.toByteArray()
                }
                "GetAuthSessionsForAccount" in request.url.encodedPath -> {
                    val attempt = attempts.incrementAndGet()
                    if (mode.get() == 1) throw SocketTimeoutException()
                    if (attempt == 1 || mode.get() >= 2) status = 401
                    ByteArray(0)
                }
                else -> error("Unexpected API")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                .message("fixture").body(body.toResponseBody()).build()
        }.build()
        withAccount(client) { vm, repo, id ->
            suspend fun checkLogin(nextMode: Int, message: Int) {
                mode.set(nextMode)
                withContext(Dispatchers.Main) { vm.verifyLogin(vm.uiState.value.accounts.single { it.id == id }) }
                withTimeout(10000) { vm.uiState.first { it.message == context.getString(message) } }
            }
            checkLogin(0, R.string.steam_session_verified)
            assertEquals(1, renewals.get())
            assertEquals(2, attempts.get())
            assertTrue(repo.getAccount(id)?.refreshToken == "rotated")
            checkLogin(1, R.string.steam_network_unverified)
            assertEquals(1, renewals.get())
            checkLogin(2, R.string.steam_login_rebind_required)
            assertEquals(2, renewals.get())
            assertEquals(5, attempts.get())
            checkLogin(3, R.string.steam_network_unverified)
            assertEquals(3, renewals.get())
            assertEquals(6, attempts.get())
        }
    }

    @Test fun qrReadsRecoverOnceAndDecisionsAreNeverReplayed() {
        val renewals = AtomicInteger()
        val details = AtomicInteger()
        val decisions = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            var status = 200
            val body = when {
                "GenerateAccessTokenForApp" in request.url.encodedPath -> {
                    val attempt = renewals.incrementAndGet()
                    SteamProtoWriter().apply {
                        // The third renewal has no access token.
                        if (attempt < 3) writeString(1, "fresh$attempt.eyJleHAiOjQxMDI0NDQ4MDB9.signature")
                    }.toByteArray()
                }
                "GetAuthSessionInfo" in request.url.encodedPath -> {
                    // Only the first retry succeeds, with the newly issued credential.
                    val attempt = details.incrementAndGet()
                    val renewed = request.url.queryParameter("access_token")?.startsWith("fresh1.") == true
                    if (attempt != 2 || !renewed) status = 401
                    SteamProtoWriter().apply { writeVarint(8, 1L) }.toByteArray()
                }
                "UpdateAuthSessionWithMobileConfirmation" in request.url.encodedPath -> {
                    decisions.incrementAndGet()
                    status = 429
                    ByteArray(0)
                }
                else -> error("Unexpected API")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                .message("fixture").body(body.toResponseBody()).build()
        }.build()
        withAccount(client) { vm, repo, id ->
            val raw = "https://s.team/q/1/42"
            val qr = requireNotNull(SteamQrChallenge.parse(raw))
            suspend fun readQr() = withContext(Dispatchers.Main) {
                vm.qrLoginInfo(vm.uiState.value.accounts.single(), qr)
            }
            assertEquals(qr.clientId, readQr()?.clientId)
            assertEquals(2, details.get())
            assertEquals(1, renewals.get())

            val rejection = runCatching { readQr() }.exceptionOrNull()
            assertTrue(rejection is SteamApiException)
            assertEquals(4, details.get())
            assertEquals(2, renewals.get())
            assertEquals(0, decisions.get())

            suspend fun respond(approve: Boolean, expected: Int) {
                withContext(Dispatchers.Main) {
                    vm.respondQr(vm.uiState.value.accounts.single(), raw, approve, rememberDevice = false)
                }
                withTimeout(10000) {
                    vm.uiState.first { !it.loading && it.message == context.getString(expected) }
                }
            }
            respond(approve = false, R.string.steam_message_rate_limited)
            assertEquals(1, decisions.get())

            // An empty renewal must block approval with stale credentials.
            repo.updateSessionTokens(id, "expired", "rotated", null)
            withTimeout(10000) { vm.uiState.first { it.accounts.singleOrNull()?.accessToken == "expired" } }
            respond(approve = true, R.string.steam_qr_response_failed)
            assertEquals(3, renewals.get())
            assertEquals(1, decisions.get())
        }
    }
}

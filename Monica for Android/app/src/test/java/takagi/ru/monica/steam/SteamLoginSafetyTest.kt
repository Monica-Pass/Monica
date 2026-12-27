package takagi.ru.monica.steam

import java.io.IOException
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.steam.network.SteamProtoWriter
import takagi.ru.monica.steam.service.SteamLoginImportService
import takagi.ru.monica.steam.service.SteamLoginImportService.LoginResult
import takagi.ru.monica.steam.service.SteamLoginImportService.QrLoginResult
import takagi.ru.monica.utils.StringResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = android.app.Application::class)
class SteamLoginSafetyTest {
    private val calls = CopyOnWriteArrayList<String>()
    private val steamId = 76561198000000001L
    private val key by lazy { KeyPairGenerator.getInstance("RSA").generateKeyPair().public as RSAPublicKey }
    private var beginError = 1
    private var codeError = 1
    private var addError = 29
    private var activationStatus = 2L
    private var activated = true
    private var wantMore = false
    private var onFinalize: () -> Unit = {}
    private val saved = mutableListOf<Pair<Long?, Boolean>>()
    private val enrollment = SteamLoginImportService.Enrollment({ true }) { draft, id, pending ->
        check(draft.payload.steamGuardJson.contains("fixture-recovery"))
        saved += id to pending
        7L
    }
    private var needsCode = false
    private var incomplete = false
    private var offline = false
    private var onBegin: () -> Unit = {}
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val method = request.url.pathSegments[1]
        calls += method
        var result = 1
        val body = SteamProtoWriter()
        when (method) {
            "GetPasswordRSAPublicKey" -> Unit
            "BeginAuthSessionViaCredentials" -> {
                onBegin()
                if (offline) throw IOException("test timeout")
                result = beginError
                body.writeUint64(1, 42)
                if (!incomplete) body.writeBytes(2, byteArrayOf(1, 2, 3))
                if (needsCode) body.writeMessage(4, SteamProtoWriter().apply { writeVarint(1, 3) })
                body.writeUint64(5, steamId)
            }
            "BeginAuthSessionViaQR" -> {
                body.writeUint64(1, 42)
                body.writeString(2, "https://example.invalid/demo")
                body.writeBytes(3, byteArrayOf(1, 2, 3))
            }
            "UpdateAuthSessionWithSteamGuardCode" -> result = codeError
            "PollAuthSessionStatus" -> {
                val sub = java.util.Base64.getUrlEncoder().encodeToString("""{"sub":"$steamId"}""".toByteArray())
                body.writeString(4, "fixture.$sub.test")
                body.writeString(3, "fixture")
            }
            "AddAuthenticator" -> {
                result = addError
                if (result == 1) {
                    body.writeBytes(1, ByteArray(20) { it.toByte() })
                    body.writeFixed64(2, 42)
                    body.writeString(3, "fixture-recovery")
                    body.writeVarint(10, 1)
                    body.writeVarint(12, 3)
                }
            }
            "FinalizeAddAuthenticator" -> {
                onFinalize()
                body.writeBool(1, activated)
                body.writeBool(2, wantMore)
                body.writeVarint(4, activationStatus)
            }
            "RemoveAuthenticatorViaChallengeStart" -> Unit
            "RemoveAuthenticatorViaChallengeContinue" -> result = 84
            else -> error("Unexpected request $method")
        }
        val bytes = if (method == "GetPasswordRSAPublicKey") {
            """{"response":{"publickey_mod":"${key.modulus.toString(16)}","publickey_exp":"10001","timestamp":"1"}}""".toByteArray()
        } else body.toByteArray()
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .header("x-eresult", result.toString()).body(bytes.toResponseBody()).build()
    }.build()
    private val service = SteamLoginImportService(StringResolver { id, _ -> id.toString() }, client)

    @Test fun deniedIncompleteAndAmbiguousRequestsAreNeverReplayed() = runBlocking {
        for (error in listOf(5, 84, 9, 1, 1)) {
            calls.clear()
            beginError = error
            incomplete = error == 1 && !offline
            assertTrue(service.beginLogin("demo", "fixture") is LoginResult.Failure)
            assertEquals(listOf("GetPasswordRSAPublicKey", "BeginAuthSessionViaCredentials"), calls.toList())
            offline = incomplete
        }
    }

    @Test fun simultaneousLoginAndQrRequestsAreDroppedWhileFirstIsPending() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        onBegin = {
            entered.countDown()
            check(release.await(10, TimeUnit.SECONDS))
        }
        val first = async(Dispatchers.Default) { service.beginLogin("demo", "fixture") }
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            assertTrue(service.beginSessionLogin("demo", "fixture") is LoginResult.Failure)
            assertTrue(service.beginQrLogin() is QrLoginResult.Failure)
        } finally {
            release.countDown()
        }
        assertTrue(first.await() is LoginResult.ChallengeRequired)
        assertEquals(1, calls.count { it == "BeginAuthSessionViaCredentials" })
        assertFalse(calls.contains("BeginAuthSessionViaQR"))
    }

    @Test fun manualCodeRetryKeepsSessionOnlyPurpose() = runBlocking {
        needsCode = true
        val pending = service.beginSessionLogin("demo", "fixture") as LoginResult.ChallengeRequired
        codeError = 9
        assertTrue(service.submitSteamGuardCode(pending.pendingSessionId, "demo", 3) is LoginResult.Failure)
        assertEquals(1, calls.count { it == "UpdateAuthSessionWithSteamGuardCode" })
        codeError = 1
        val ready = service.submitSteamGuardCode(pending.pendingSessionId, "new", 3) as LoginResult.ReadyForImport
        assertTrue(ready.payload.sessionOnly)
        assertFalse(calls.contains("AddAuthenticator"))
    }

    @Test fun canceledQrApprovalCannotStartTransfer() = runBlocking {
        val qr = service.beginQrLogin() as QrLoginResult.ChallengeRequired
        val result = service.pollQrLoginSession(qr.pendingSessionId) as QrLoginResult.LoginChallengeRequired
        val id = result.challenge.pendingSessionId
        assertEquals(steamId.toString(), result.challenge.steamId)
        assertTrue(service.submitSteamGuardCode(id, "demo", 3) is LoginResult.Failure)
        service.clearPendingSession(id)
        assertTrue(service.confirmAuthenticatorImport(id) is LoginResult.Failure)
        assertEquals(listOf("BeginAuthSessionViaQR", "PollAuthSessionStatus"), calls.toList())
    }

    @Test fun consentIsConsumedOnceAndFailedTransferIsNotRetried() = runBlocking {
        val pending = service.beginLogin("demo", "fixture") as LoginResult.ChallengeRequired
        assertFalse(calls.contains("AddAuthenticator"))
        val attempts = List(2) { async { service.confirmAuthenticatorImport(pending.pendingSessionId) } }
        val transfer = attempts.map { it.await() }.filterIsInstance<LoginResult.ChallengeRequired>().single()
        assertEquals(1, calls.count { it == "AddAuthenticator" })
        assertEquals(1, calls.count { it == "RemoveAuthenticatorViaChallengeStart" })
        assertTrue(service.submitSteamGuardCode(transfer.pendingSessionId, "demo", transfer.challenges.single().confirmationType, enrollment) is LoginResult.Failure)
        assertEquals(1, calls.count { it == "RemoveAuthenticatorViaChallengeContinue" })
        assertFalse(calls.contains("GenerateAccessTokenForApp"))
    }

    private suspend fun emailActivation(): LoginResult.ChallengeRequired {
        addError = 1
        val consent = service.beginLogin("demo", "fixture") as LoginResult.ChallengeRequired
        val challenge = service.confirmAuthenticatorImport(consent.pendingSessionId) as LoginResult.ChallengeRequired
        check(SteamLoginImportService.isAddAuthenticatorEmailActivationType(challenge.challenges.single().confirmationType))
        return challenge
    }

    @Test fun completedEmailActivationWithStatusTwoIsConsumedOnce() = runBlocking {
        val challenge = emailActivation()
        onFinalize = { check(saved == listOf(null to true)) }
        val ready = submit(challenge)
        assertTrue(ready is LoginResult.ReadyForImport)
        assertTrue((ready as LoginResult.ReadyForImport).payload.steamGuardJson.contains("\"fully_enrolled\":true"))
        assertEquals(7L, ready.localAccountId)
        assertEquals(listOf(null to true, 7L to false), saved)
        assertTrue(submit(challenge) is LoginResult.Failure)
        assertEquals(1, calls.count { it == "FinalizeAddAuthenticator" })
    }

    private suspend fun submit(
        challenge: LoginResult.ChallengeRequired,
        store: SteamLoginImportService.Enrollment? = enrollment
    ) = service.submitSteamGuardCode(
        challenge.pendingSessionId, "fixture", challenge.challenges.single().confirmationType, store
    )

    @Test fun localFailureCancellationAndLockPreventActivation() = runBlocking {
        val missingStore = emailActivation()
        assertTrue(submit(missingStore, null) is LoginResult.Failure)
        assertTrue(submit(missingStore) is LoginResult.Failure)
        val broken = SteamLoginImportService.Enrollment({ true }) { _, _, _ -> error("disk full") }
        assertTrue(submit(emailActivation(), broken) is LoginResult.Failure)
        var unlocked = true
        val locking = SteamLoginImportService.Enrollment({ unlocked }) { _, _, _ -> unlocked = false; 7L }
        assertTrue(submit(emailActivation(), locking) is LoginResult.Failure)
        val challenge = emailActivation()
        val cancelled = SteamLoginImportService.Enrollment({ true }) { _, _, _ ->
            service.clearPendingSession(challenge.pendingSessionId)
            7L
        }
        assertTrue(submit(challenge, cancelled) is LoginResult.Failure)
        assertFalse(calls.contains("FinalizeAddAuthenticator"))
    }

    @Test fun failedOrIncompleteResponseKeepsRecoveryAndCannotReplay() = runBlocking {
        for (scenario in listOf("denied", "more", "timeout", "unknown", "locked", "write")) {
            saved.clear()
            calls.clear()
            val challenge = emailActivation()
            activated = scenario != "denied"
            wantMore = scenario == "more"
            activationStatus = if (scenario == "unknown") 99L else 2L
            var current = true
            onFinalize = {
                if (scenario == "timeout") throw IOException("timeout")
                if (scenario == "locked") current = false
            }
            val writer = SteamLoginImportService.Enrollment({ current }) { result, id, pending ->
                if (!pending && scenario == "write") error("failed completion")
                enrollment.save(result, id, pending)
            }
            val result = submit(challenge, writer) as LoginResult.Failure
            assertFalse(scenario, result.retryable)
            assertTrue(scenario, submit(challenge) is LoginResult.Failure)
            assertEquals(listOf(null to true), saved)
            assertEquals(1, calls.count { it == "FinalizeAddAuthenticator" })
        }
    }

    @Test fun cancellationDuringActivationConsumesChallenge() = runBlocking {
        val challenge = emailActivation()
        onFinalize = { throw kotlinx.coroutines.CancellationException("cancelled") }
        val failure = runCatching { submit(challenge) }.exceptionOrNull()
        assertTrue(failure is kotlinx.coroutines.CancellationException)
        onFinalize = {}
        assertTrue(submit(challenge) is LoginResult.Failure)
        assertEquals(listOf(null to true), saved)
        assertEquals(1, calls.count { it == "FinalizeAddAuthenticator" })
    }

    @Test fun correctedInvalidCodeReusesRecoveryRow() = runBlocking {
        val challenge = emailActivation()
        activationStatus = 89
        assertTrue((submit(challenge) as LoginResult.Failure).retryable)
        activationStatus = 1
        assertTrue(submit(challenge) is LoginResult.ReadyForImport)
        assertEquals(listOf(null to true, 7L to true, 7L to false), saved)
    }

    @Test fun rateLimitedEnrollmentStopsAfterOneAttempt() = runBlocking {
        addError = 84
        val pending = service.beginLogin("demo", "fixture") as LoginResult.ChallengeRequired
        assertTrue(service.confirmAuthenticatorImport(pending.pendingSessionId) is LoginResult.Failure)
        assertEquals(listOf("PollAuthSessionStatus", "AddAuthenticator"), calls.takeLast(2))
        assertEquals(1, calls.count { it == "AddAuthenticator" })
    }
}

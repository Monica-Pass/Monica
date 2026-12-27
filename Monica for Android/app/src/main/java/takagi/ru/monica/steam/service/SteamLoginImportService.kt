package takagi.ru.monica.steam.service

import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.RequestBody
import okio.BufferedSink
import takagi.ru.monica.R
import takagi.ru.monica.utils.StringResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import takagi.ru.monica.steam.core.SteamTotp
import takagi.ru.monica.steam.diagnostics.SteamDiagLogger
import takagi.ru.monica.steam.network.SteamApiClient
import takagi.ru.monica.steam.network.SteamApiException
import takagi.ru.monica.steam.network.SteamProtoReader
import takagi.ru.monica.steam.network.SteamProtoWriter
import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher

class SteamLoginImportService internal constructor(
    private val strings: StringResolver,
    client: OkHttpClient = OkHttpClient.Builder().build(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private const val TAG = "SteamLoginImport"

        private const val URL_RSA_KEY =
            "https://api.steampowered.com/IAuthenticationService/GetPasswordRSAPublicKey/v1"
        private const val URL_POLL_AUTH =
            "https://api.steampowered.com/IAuthenticationService/PollAuthSessionStatus/v1"
        private const val STEAM_WEBSITE_ID = "Mobile"
        private const val DEVICE_FRIENDLY_NAME = "Monica Android"
        private const val MAX_POLL_ATTEMPTS = 10
        private const val POLL_INTERVAL_MS = 900L
        private const val AUTH_CODE_TYPE_EMAIL = 2
        private const val AUTH_CODE_TYPE_DEVICE = 3
        private const val AUTH_CODE_TYPE_DEVICE_CONFIRMATION = 4
        private const val AUTH_CODE_TYPE_EMAIL_CONFIRMATION = 5
        private val UNSIGNED_LONG_MAX = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE)
        private val SIGNED_LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE)
        private val UNSIGNED_LONG_BASE = BigInteger.ONE.shiftLeft(64)

        internal const val AUTHENTICATOR_CONSENT = 2000
        private const val REPLACE_CODE_TYPE_GENERIC = 2001
        private const val ADD_AUTHENTICATOR_SMS_ACTIVATION_CODE = 3001
        private const val ADD_AUTHENTICATOR_EMAIL_ACTIVATION_CODE = 3002
        private val JWT_JSON = Json { ignoreUnknownKeys = true }

        fun isCodeChallengeType(confirmationType: Int): Boolean {
            return confirmationType == AUTH_CODE_TYPE_EMAIL ||
                confirmationType == AUTH_CODE_TYPE_DEVICE ||
                confirmationType == REPLACE_CODE_TYPE_GENERIC ||
                isAddAuthenticatorActivationType(confirmationType)
        }

        fun isSteamGuardCodeChallengeType(confirmationType: Int): Boolean {
            return confirmationType == AUTH_CODE_TYPE_DEVICE
        }

        fun isPollingChallengeType(confirmationType: Int): Boolean {
            return confirmationType == AUTH_CODE_TYPE_DEVICE_CONFIRMATION ||
                confirmationType == AUTH_CODE_TYPE_EMAIL_CONFIRMATION
        }

        fun manualCodeTypeForPollingChallenge(confirmationType: Int): Int? {
            return when (confirmationType) {
                AUTH_CODE_TYPE_DEVICE_CONFIRMATION -> AUTH_CODE_TYPE_DEVICE
                AUTH_CODE_TYPE_EMAIL_CONFIRMATION -> AUTH_CODE_TYPE_EMAIL
                else -> null
            }
        }

        fun isAddAuthenticatorActivationType(confirmationType: Int): Boolean {
            return confirmationType == ADD_AUTHENTICATOR_SMS_ACTIVATION_CODE ||
                confirmationType == ADD_AUTHENTICATOR_EMAIL_ACTIVATION_CODE
        }

        fun isAddAuthenticatorEmailActivationType(confirmationType: Int): Boolean {
            return confirmationType == ADD_AUTHENTICATOR_EMAIL_ACTIVATION_CODE
        }

        fun steamIdFromJwt(jwt: String?): String? {
            val token = jwt?.trim().orEmpty()
            if (token.isBlank()) return null
            val payloadPart = token.split('.').getOrNull(1) ?: return null
            return runCatching {
                var paddedPayload = payloadPart.replace('-', '+').replace('_', '/')
                while (paddedPayload.length % 4 != 0) {
                    paddedPayload += "="
                }
                val payloadJson = Base64.getDecoder()
                    .decode(paddedPayload)
                    .toString(Charsets.UTF_8)
                val payload = JWT_JSON
                    .parseToJsonElement(payloadJson)
                    .jsonObject
                (payload["sub"] as? JsonPrimitive)?.contentOrNull
                    ?.takeIf { it.isNotBlank() && it.toLongOrNull() != null }
            }.getOrNull()
        }
    }

    private enum class AuthFlow {
        AUTH_API,
        AUTH_API_QR,
        AWAITING_CONSENT,
        ADD_AUTHENTICATOR_FINALIZE,
        REPLACE_EXISTING_AUTHENTICATOR
    }

    private enum class LoginPurpose {
        IMPORT_AUTHENTICATOR,
        SESSION_ONLY
    }

    private data class PendingAuthSession(
        val flow: AuthFlow,
        val purpose: LoginPurpose = LoginPurpose.IMPORT_AUTHENTICATOR,
        val userName: String,
        val clientId: String,
        val requestId: String,
        val steamId: String,
        val allowedConfirmations: List<SteamGuardChallenge>,
        val qrChallengeUrl: String? = null,
        val addAccessToken: String? = null,
        val addImportAccessToken: String? = null,
        val addRefreshToken: String? = null,
        val addPayload: SteamGuardPayload? = null,
        val addValidateSmsCode: Boolean = true,
        var pendingLocalId: Long? = null,
        val replaceAccessToken: String? = null,
        val replaceRefreshToken: String? = null
    )

    private val submitting = Mutex()

    private suspend fun submitOnce(block: suspend () -> LoginResult): LoginResult {
        if (!submitting.tryLock()) return LoginResult.Failure(strings.get(R.string.steam_message_duplicate_request))
        return try {
            block()
        } finally {
            submitting.unlock()
        }
    }

    private val pendingSessions = ConcurrentHashMap<String, PendingAuthSession>()
    // Connection recovery, redirects and HTTP follow-ups must never replay a login POST.
    private val client = client.newBuilder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val body = request.body
            if (body == null) {
                chain.proceed(request)
            } else {
                val singleUse = object : RequestBody() {
                    override fun contentType() = body.contentType()
                    override fun contentLength() = body.contentLength()
                    override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
                    override fun isOneShot() = true
                }
                chain.proceed(request.newBuilder().method(request.method, singleUse).build())
            }
        }
        .build()
    private val steamApi = SteamApiClient(this.client, json)

    private fun logDiag(line: String) {
        SteamDiagLogger.append("[SteamLoginImport] $line")
    }

    sealed class LoginResult {
        data class ChallengeRequired(
            val pendingSessionId: String,
            val steamId: String,
            val challenges: List<SteamGuardChallenge>,
            val message: String? = null
        ) : LoginResult()

        data class ReadyForImport(
            val steamId: String,
            val payload: SteamGuardPayload,
            val accessToken: String,
            val refreshToken: String?,
            val localAccountId: Long? = null
        ) : LoginResult()

        data class Failure(
            val message: String,
            val retryable: Boolean = true
        ) : LoginResult()
    }

    sealed class AuthorizedDeviceRevokeResult {
        object Success : AuthorizedDeviceRevokeResult()
        data class Failure(val message: String) : AuthorizedDeviceRevokeResult()
    }

    sealed class QrLoginResult {
        data class ChallengeRequired(
            val pendingSessionId: String,
            val challengeUrl: String
        ) : QrLoginResult()

        data class LoginChallengeRequired(
            val challenge: LoginResult.ChallengeRequired
        ) : QrLoginResult()

        data class ReadyForImport(
            val result: LoginResult.ReadyForImport
        ) : QrLoginResult()

        data class Failure(
            val message: String,
            val retryable: Boolean = true
        ) : QrLoginResult()
    }

    data class SteamGuardChallenge(
        val confirmationType: Int,
        val associatedMessage: String = ""
    )

    data class SteamGuardPayload(
        val deviceId: String,
        val steamGuardJson: String,
        val sessionOnly: Boolean = false,
        val accountName: String? = null
    )

    suspend fun beginLogin(
        userName: String,
        password: String
    ): LoginResult = beginLoginInternal(
        userName = userName,
        password = password,
        purpose = LoginPurpose.IMPORT_AUTHENTICATOR
    )

    suspend fun beginSessionLogin(
        userName: String,
        password: String
    ): LoginResult = beginLoginInternal(
        userName = userName,
        password = password,
        purpose = LoginPurpose.SESSION_ONLY
    )

    suspend fun revokeAuthorizedDevice(
        userName: String,
        password: String,
        sharedSecret: String,
        tokenId: String
    ): AuthorizedDeviceRevokeResult = withContext(Dispatchers.IO) {
        if (userName.isBlank() || password.isBlank() || sharedSecret.isBlank()) {
            return@withContext AuthorizedDeviceRevokeResult.Failure(
                "Steam account name, password, and authenticator secret are required"
            )
        }
        val signedTokenId = parseUnsigned64AsSignedLong(tokenId)
            ?: return@withContext AuthorizedDeviceRevokeResult.Failure(
                "Steam authorized-device token is invalid"
            )

        runCatching {
            val rsaResponse = getWithQuery(
                URL_RSA_KEY,
                mapOf("account_name" to userName.trim())
            ) ?: return@runCatching AuthorizedDeviceRevokeResult.Failure(
                "Could not obtain Steam password encryption key"
            )
            val rsaPayload = rsaResponse.responseObject()
            val publicKeyMod = rsaPayload?.string("publickey_mod").orEmpty()
            val publicKeyExp = rsaPayload?.string("publickey_exp").orEmpty()
            val timeStamp = rsaPayload?.string("timestamp").orEmpty()
            if (publicKeyMod.isBlank() || publicKeyExp.isBlank() || timeStamp.isBlank()) {
                return@runCatching AuthorizedDeviceRevokeResult.Failure(
                    "Steam password encryption response is incomplete"
                )
            }
            val encryptedPassword = encryptPasswordWithRsa(password, publicKeyMod, publicKeyExp)
                ?: return@runCatching AuthorizedDeviceRevokeResult.Failure(
                    "Could not encrypt the Steam password"
                )
            val begin = beginAuthSessionViaCredentialsWithProtobuf(
                userName = userName.trim(),
                encryptedPassword = encryptedPassword,
                encryptionTimestamp = timeStamp
            ) ?: return@runCatching AuthorizedDeviceRevokeResult.Failure(
                "Steam rejected the device-removal authentication request"
            )
            val session = PendingAuthSession(
                flow = AuthFlow.AUTH_API,
                purpose = LoginPurpose.SESSION_ONLY,
                userName = userName.trim(),
                clientId = begin.clientId,
                requestId = begin.requestId,
                steamId = begin.steamId,
                allowedConfirmations = begin.challenges
            )
            val secondsRemaining = SteamTotp.secondsRemaining(System.currentTimeMillis() / 1000L)
            if (secondsRemaining <= 2) delay((secondsRemaining + 1L) * 1000L)
            val code = SteamTotp.generateAuthCode(
                sharedSecret,
                System.currentTimeMillis() / 1000L
            )
            when (
                val submitted = submitSteamGuardCodeWithProtobuf(
                    session = session,
                    code = code,
                    confirmationType = AUTH_CODE_TYPE_DEVICE
                )
            ) {
                SteamGuardSubmitResult.Accepted -> Unit
                is SteamGuardSubmitResult.Failure -> {
                    return@runCatching AuthorizedDeviceRevokeResult.Failure(submitted.message)
                }
                SteamGuardSubmitResult.UnsupportedSession -> {
                    return@runCatching AuthorizedDeviceRevokeResult.Failure(
                        "Steam device-removal authentication is unsupported"
                    )
                }
            }
            val tokens = pollForAuthorizedDeviceRevocation(session, signedTokenId)
                ?: return@runCatching AuthorizedDeviceRevokeResult.Failure(
                    "Steam device removal timed out"
                )
            val cleanupRequest = SteamProtoWriter().apply {
                writeString(1, tokens.refreshToken)
                writeVarint(2, 1L)
            }
            steamApi.callProtobuf(
                iface = "IAuthenticationService",
                method = "RevokeToken",
                request = cleanupRequest,
                accessToken = tokens.accessToken
            )
            AuthorizedDeviceRevokeResult.Success
        }.getOrElse { error ->
            android.util.Log.e(TAG, "revokeAuthorizedDevice failed: ${error.message}", error)
            AuthorizedDeviceRevokeResult.Failure(
                mapEresultToMessage((error as? SteamApiException)?.eResult)
                    ?: error.message
                    ?: "Steam authorized-device removal failed"
            )
        }
    }

    private suspend fun beginLoginInternal(
        userName: String,
        password: String,
        purpose: LoginPurpose
    ): LoginResult = submitOnce {
        withContext(Dispatchers.IO) {
            if (userName.isBlank() || password.isBlank()) {
                return@withContext LoginResult.Failure(strings.get(R.string.steam_message_credentials_required), retryable = false)
            }

            runCatching {
                logDiag("begin login start")
                val rsaResponse = getWithQuery(
                    URL_RSA_KEY,
                    mapOf(
                        "account_name" to userName.trim()
                    )
                ) ?: return@runCatching LoginResult.Failure(strings.get(R.string.steam_message_rsa_failed))

                rsaResponse.eResultInt()?.takeIf { it != 1 }?.let { result ->
                    return@runCatching LoginResult.Failure(
                        mapEresultToMessage(result) ?: strings.get(R.string.steam_message_rsa_failed), false
                    )
                }
                val rsaPayload = rsaResponse.responseObject()
                val rsaSuccess = rsaResponse.successBoolean() ?: (rsaPayload != null)
                if (!rsaSuccess) {
                    val message = rsaPayload?.messageString()
                        ?: rsaResponse.messageString()
                        ?: strings.get(R.string.steam_message_rsa_failed)
                    return@runCatching LoginResult.Failure(message)
                }

                val publicKeyMod = rsaPayload?.string("publickey_mod").orEmpty()
                val publicKeyExp = rsaPayload?.string("publickey_exp").orEmpty()
                val timeStamp = rsaPayload?.string("timestamp").orEmpty()
                if (publicKeyMod.isBlank() || publicKeyExp.isBlank() || timeStamp.isBlank()) {
                    logDiag("begin login rsa incomplete")
                    return@runCatching LoginResult.Failure(strings.get(R.string.steam_message_rsa_incomplete))
                }
                logDiag("begin login rsa ok")

                val encryptedPassword = encryptPasswordWithRsa(password, publicKeyMod, publicKeyExp)
                    ?: return@runCatching LoginResult.Failure(strings.get(R.string.steam_message_password_encrypt))

                currentCoroutineContext().ensureActive()
                val protobufBeginSession = beginAuthSessionViaCredentialsWithProtobuf(
                    userName = userName.trim(),
                    encryptedPassword = encryptedPassword,
                    encryptionTimestamp = timeStamp
                ) ?: return@runCatching LoginResult.Failure(strings.get(R.string.steam_message_login_incomplete))
                currentCoroutineContext().ensureActive()
                logDiag("begin auth protobuf ok challenges=${protobufBeginSession.challenges.map { it.confirmationType }.joinToString(",")}")
                if (protobufBeginSession.challenges.isNotEmpty()) {
                    val pendingSessionId = UUID.randomUUID().toString()
                    pendingSessions[pendingSessionId] = PendingAuthSession(
                        flow = AuthFlow.AUTH_API,
                        purpose = purpose,
                        userName = userName.trim(),
                        clientId = protobufBeginSession.clientId,
                        requestId = protobufBeginSession.requestId,
                        steamId = protobufBeginSession.steamId,
                        allowedConfirmations = protobufBeginSession.challenges
                    )
                    return@runCatching LoginResult.ChallengeRequired(
                        pendingSessionId = pendingSessionId,
                        steamId = protobufBeginSession.steamId,
                        challenges = protobufBeginSession.challenges,
                        message = protobufBeginSession.message
                    )
                }

                return@runCatching pollForToken(
                    protobufBeginSession.clientId,
                    protobufBeginSession.requestId,
                    protobufBeginSession.steamId,
                    purpose = purpose
                )
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                val result = (error as? SteamApiException)?.eResult
                logDiag("begin login failed result=$result type=${error.javaClass.simpleName}")
                LoginResult.Failure(
                    mapEresultToMessage(result) ?: strings.get(R.string.steam_message_login_failed),
                    retryable = result !in listOf(5, 73, 84)
                )
            }
        }
    }

    internal class Enrollment(
        val isCurrent: () -> Boolean,
        val save: suspend (result: LoginResult.ReadyForImport, pendingId: Long?, pending: Boolean) -> Long
    )

    internal suspend fun submitSteamGuardCode(
        pendingSessionId: String,
        code: String,
        confirmationType: Int,
        enrollment: Enrollment? = null
    ): LoginResult = submitOnce {
        withContext(Dispatchers.IO) {
            if (pendingSessionId.isBlank()) {
                return@withContext LoginResult.Failure(strings.get(R.string.steam_message_session_invalid), retryable = false)
            }
            if (code.isBlank()) {
                return@withContext LoginResult.Failure(strings.get(R.string.steam_message_code_required), retryable = false)
            }

            val session = pendingSessions[pendingSessionId]
                ?: return@withContext LoginResult.Failure(strings.get(R.string.steam_message_session_expired), retryable = false)

            runCatching {
                if (session.flow == AuthFlow.AWAITING_CONSENT || session.flow == AuthFlow.AUTH_API_QR) {
                    return@runCatching LoginResult.Failure(strings.get(R.string.steam_message_session_invalid), false)
                }
                if (session.flow == AuthFlow.ADD_AUTHENTICATOR_FINALIZE ||
                    session.flow == AuthFlow.REPLACE_EXISTING_AUTHENTICATOR
                ) {
                    return@runCatching submitEnrollment(pendingSessionId, session, code.trim(), enrollment)
                }

                logDiag("submit guard code flow=auth_api type=$confirmationType")
                when (val updateResult = submitSteamGuardCodeWithProtobuf(session, code.trim(), confirmationType)) {
                    SteamGuardSubmitResult.Accepted -> Unit
                    is SteamGuardSubmitResult.Failure -> return@runCatching LoginResult.Failure(
                        updateResult.message, retryable = updateResult.retryable
                    )
                    SteamGuardSubmitResult.UnsupportedSession -> return@runCatching LoginResult.Failure(
                        strings.get(R.string.steam_message_session_invalid), false
                    )
                }

                pendingSessions.remove(pendingSessionId)
                val pollResult = pollForToken(
                    clientId = session.clientId,
                    requestId = session.requestId,
                    steamId = session.steamId,
                    purpose = session.purpose
                )
                if (pollResult is LoginResult.Failure) pollResult.copy(retryable = false) else pollResult
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                android.util.Log.e(TAG, "submitSteamGuardCode failed: ${error.message}", error)
                LoginResult.Failure(error.message ?: strings.get(R.string.steam_message_verification_failed))
            }
        }
    }

    suspend fun beginQrLogin(): QrLoginResult {
        if (!submitting.tryLock()) return QrLoginResult.Failure(strings.get(R.string.steam_message_duplicate_request))
        return try {
            createQrChallenge()
        } finally {
            submitting.unlock()
        }
    }

    private suspend fun createQrChallenge(): QrLoginResult = withContext(Dispatchers.IO) {
        runCatching {
            logDiag("begin qr login start")
            val qrSession = beginAuthSessionViaQrWithProtobuf()
                ?: return@runCatching QrLoginResult.Failure(strings.get(R.string.steam_message_qr_create))
            currentCoroutineContext().ensureActive()
            val pendingSessionId = UUID.randomUUID().toString()
            pendingSessions[pendingSessionId] = PendingAuthSession(
                flow = AuthFlow.AUTH_API_QR,
                userName = "",
                clientId = qrSession.clientId,
                requestId = qrSession.requestId,
                steamId = "",
                allowedConfirmations = qrSession.challenges,
                qrChallengeUrl = qrSession.challengeUrl
            )
            logDiag("begin qr login ok")
            QrLoginResult.ChallengeRequired(
                pendingSessionId = pendingSessionId,
                challengeUrl = qrSession.challengeUrl
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            QrLoginResult.Failure(
                mapEresultToMessage((error as? SteamApiException)?.eResult)
                    ?: strings.get(R.string.steam_message_qr_failed)
            )
        }
    }

    private sealed class SteamGuardSubmitResult {
        object Accepted : SteamGuardSubmitResult()
        object UnsupportedSession : SteamGuardSubmitResult()
        data class Failure(val message: String, val retryable: Boolean = true) : SteamGuardSubmitResult()
    }

    private data class AuthApiSessionIds(
        val clientId: Long,
        val requestId: ByteArray,
        val steamId: Long?
    )

    private data class BeginAuthSessionData(
        val clientId: String,
        val requestId: String,
        val steamId: String,
        val challenges: List<SteamGuardChallenge>,
        val message: String? = null
    )

    private data class BeginQrAuthSessionData(
        val clientId: String,
        val requestId: String,
        val challengeUrl: String,
        val challenges: List<SteamGuardChallenge>
    )

    private data class AccessTokenRefreshResult(
        val accessToken: String,
        val refreshToken: String?
    )

    private data class TemporaryAuthTokens(
        val accessToken: String,
        val refreshToken: String
    )

    private fun beginAuthSessionViaCredentialsWithProtobuf(
        userName: String,
        encryptedPassword: String,
        encryptionTimestamp: String
    ): BeginAuthSessionData? {
        val timestamp = encryptionTimestamp.toLongOrNull() ?: return null
        val request = SteamProtoWriter().apply {
            writeString(1, DEVICE_FRIENDLY_NAME)
            writeString(2, userName)
            writeString(3, encryptedPassword)
            writeUint64(4, timestamp)
            writeBool(5, false)
            writeVarint(6, 3L)
            writeVarint(7, 1L)
            writeString(8, STEAM_WEBSITE_ID)
            writeMessage(9, buildAuthApiDeviceDetails())
            writeString(10, "")
            writeVarint(11, 0L)
            writeVarint(12, 2L)
        }

        val fields = SteamProtoReader(
            steamApi.callProtobuf(
                iface = "IAuthenticationService",
                method = "BeginAuthSessionViaCredentials",
                request = request
            )
        ).parseAll()

        val clientId = fields.firstOrNull { it.number == 1 }
            ?.asLong
            ?.takeIf { it != 0L }
            ?.let(::unsignedLongToString)
        val requestId = fields.firstOrNull { it.number == 2 }
            ?.bytes
            ?.takeIf { it.isNotEmpty() }
            ?.let { Base64.getEncoder().encodeToString(it) }
        val steamId = fields.firstOrNull { it.number == 5 }
            ?.asLong
            ?.takeIf { it != 0L }
            ?.let(::unsignedLongToString)
        if (clientId.isNullOrBlank() || requestId.isNullOrBlank() || steamId.isNullOrBlank()) {
            android.util.Log.w(
                TAG,
                "BeginAuthSessionViaCredentials protobuf missing fields: fieldNumbers=${
                    fields.joinToString(",") { it.number.toString() }
                }"
            )
            return null
        }

        return BeginAuthSessionData(
            clientId = clientId,
            requestId = requestId,
            steamId = steamId,
            challenges = fields.authApiAllowedConfirmations(),
            message = fields.firstOrNull { it.number == 8 }?.asString?.takeIf { it.isNotBlank() }
        )
    }

    private fun beginAuthSessionViaQrWithProtobuf(): BeginQrAuthSessionData? {
        val request = SteamProtoWriter().apply {
            writeString(1, DEVICE_FRIENDLY_NAME)
            writeVarint(2, 3L)
            writeMessage(3, buildAuthApiDeviceDetails())
            writeString(4, STEAM_WEBSITE_ID)
        }

        val fields = SteamProtoReader(
            steamApi.callProtobuf(
                iface = "IAuthenticationService",
                method = "BeginAuthSessionViaQR",
                request = request
            )
        ).parseAll()

        val clientId = fields.firstOrNull { it.number == 1 }
            ?.asLong
            ?.takeIf { it != 0L }
            ?.let(::unsignedLongToString)
        val challengeUrl = fields.firstOrNull { it.number == 2 }
            ?.asString
            ?.takeIf { it.isNotBlank() }
        val requestId = fields.firstOrNull { it.number == 3 }
            ?.bytes
            ?.takeIf { it.isNotEmpty() }
            ?.let { Base64.getEncoder().encodeToString(it) }

        if (clientId.isNullOrBlank() || challengeUrl.isNullOrBlank() || requestId.isNullOrBlank()) {
            android.util.Log.w(
                TAG,
                "BeginAuthSessionViaQR protobuf missing fields: fieldNumbers=${
                    fields.joinToString(",") { it.number.toString() }
                }"
            )
            return null
        }

        return BeginQrAuthSessionData(
            clientId = clientId,
            requestId = requestId,
            challengeUrl = challengeUrl,
            challenges = fields.authApiAllowedConfirmations(confirmationField = 5)
        )
    }

    private fun buildAuthApiDeviceDetails(): SteamProtoWriter {
        return SteamProtoWriter().apply {
            writeString(1, DEVICE_FRIENDLY_NAME)
            writeVarint(2, 3L)
            writeVarint(3, -500L)
            writeVarint(4, 528L)
        }
    }

    private fun List<takagi.ru.monica.steam.network.SteamProtoField>.authApiAllowedConfirmations():
        List<SteamGuardChallenge> {
        return authApiAllowedConfirmations(confirmationField = 4)
    }

    private fun List<takagi.ru.monica.steam.network.SteamProtoField>.authApiAllowedConfirmations(
        confirmationField: Int
    ): List<SteamGuardChallenge> {
        return filter { it.number == confirmationField && it.bytes != null }.mapNotNull { field ->
            val confirmation = runCatching {
                SteamProtoReader(field.bytes ?: return@mapNotNull null).parse()
            }.getOrNull() ?: return@mapNotNull null
            val type = confirmation[1]?.asInt ?: return@mapNotNull null
            if (type == 0) return@mapNotNull null
            SteamGuardChallenge(
                confirmationType = type,
                associatedMessage = confirmation[2]?.asString.orEmpty()
            )
        }
    }

    private fun submitSteamGuardCodeWithProtobuf(
        session: PendingAuthSession,
        code: String,
        confirmationType: Int
    ): SteamGuardSubmitResult {
        val clientIdLong = parseUnsigned64AsSignedLong(session.clientId)
            ?: return SteamGuardSubmitResult.UnsupportedSession
        val steamIdLong = session.steamId.toLongOrNull()
            ?: return SteamGuardSubmitResult.UnsupportedSession
        val request = SteamProtoWriter().apply {
            writeUint64(1, clientIdLong)
            writeFixed64(2, steamIdLong)
            writeString(3, code.trim())
            writeVarint(4, confirmationType.toLong())
        }

        return try {
            steamApi.callProtobuf(
                iface = "IAuthenticationService",
                method = "UpdateAuthSessionWithSteamGuardCode",
                request = request
            )
            logDiag("submit guard protobuf accepted")
            SteamGuardSubmitResult.Accepted
        } catch (error: SteamApiException) {
            when (error.eResult) {
                29 -> {
                    logDiag("submit guard protobuf duplicate accepted")
                    SteamGuardSubmitResult.Accepted
                }
                else -> {
                    logDiag("submit guard protobuf failed eResult=${error.eResult ?: "unknown"}")
                    SteamGuardSubmitResult.Failure(
                        mapEresultToMessage(error.eResult)
                            ?: error.message
                            ?: strings.get(R.string.steam_message_verification_failed),
                        retryable = error.eResult !in listOf(73, 84)
                    )
                }
            }
        } catch (error: Exception) {
            logDiag("submit guard protobuf exception type=${error.javaClass.simpleName}")
            android.util.Log.e(TAG, "submitSteamGuardCodeWithProtobuf failed: ${error.message}", error)
            SteamGuardSubmitResult.Failure(error.message ?: strings.get(R.string.steam_message_code_submit))
        }
    }

    fun clearPendingSessions() = pendingSessions.clear()

    fun clearPendingSession(sessionId: String) {
        if (sessionId.isNotBlank()) {
            pendingSessions.remove(sessionId)
        }
    }

    suspend fun pollPendingSession(pendingSessionId: String): LoginResult = withContext(Dispatchers.IO) {
        val session = pendingSessions[pendingSessionId]
            ?: return@withContext LoginResult.Failure(strings.get(R.string.steam_message_session_expired), retryable = false)

        if (session.flow != AuthFlow.AUTH_API) {
            return@withContext LoginResult.Failure(strings.get(R.string.steam_message_session_needs_code), retryable = false)
        }

        val pendingResult = LoginResult.ChallengeRequired(
            pendingSessionId = pendingSessionId,
            steamId = session.steamId,
            challenges = session.allowedConfirmations,
            message = null
        )
        val result = pollForToken(
            clientId = session.clientId,
            requestId = session.requestId,
            steamId = session.steamId,
            maxAttempts = 1,
            pendingResult = pendingResult,
            purpose = session.purpose
        )
        if (result !is LoginResult.ChallengeRequired || result.pendingSessionId != pendingSessionId) {
            pendingSessions.remove(pendingSessionId)
        }
        result
    }

    suspend fun pollQrLoginSession(pendingSessionId: String): QrLoginResult = withContext(Dispatchers.IO) {
        val session = pendingSessions[pendingSessionId]
            ?: return@withContext QrLoginResult.Failure(strings.get(R.string.steam_message_qr_expired), retryable = false)

        if (session.flow != AuthFlow.AUTH_API_QR) {
            return@withContext QrLoginResult.Failure(strings.get(R.string.steam_message_not_qr), retryable = false)
        }

        pollQrForToken(pendingSessionId, session)
    }

    private suspend fun pollForToken(
        clientId: String,
        requestId: String,
        steamId: String,
        maxAttempts: Int = MAX_POLL_ATTEMPTS,
        pendingResult: LoginResult? = null,
        purpose: LoginPurpose = LoginPurpose.IMPORT_AUTHENTICATOR
    ): LoginResult {
        val authIds = buildAuthApiSessionIds(clientId, requestId, steamId)
        if (authIds != null) {
            return pollForTokenWithProtobuf(authIds, steamId, maxAttempts, pendingResult, purpose)
        }
        return pollForTokenWithForm(clientId, requestId, steamId, maxAttempts, pendingResult, purpose)
    }

    private suspend fun pollForAuthorizedDeviceRevocation(
        session: PendingAuthSession,
        tokenToRevoke: Long
    ): TemporaryAuthTokens? {
        val authIds = buildAuthApiSessionIds(
            session.clientId,
            session.requestId,
            session.steamId
        ) ?: return null
        var clientId = authIds.clientId
        repeat(MAX_POLL_ATTEMPTS) { attempt ->
            currentCoroutineContext().ensureActive()
            val request = SteamProtoWriter().apply {
                writeUint64(1, clientId)
                writeBytes(2, authIds.requestId)
                writeFixed64(3, tokenToRevoke)
            }
            val fields = SteamProtoReader(
                steamApi.callProtobuf(
                    iface = "IAuthenticationService",
                    method = "PollAuthSessionStatus",
                    request = request
                )
            ).parse()
            fields[1]?.asLong?.takeIf { it != 0L }?.let { clientId = it }
            val refreshToken = fields[3]?.asString
            val accessToken = fields[4]?.asString
            if (!accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank()) {
                return TemporaryAuthTokens(
                    accessToken = accessToken,
                    refreshToken = refreshToken
                )
            }
            if (attempt < MAX_POLL_ATTEMPTS - 1) delay(POLL_INTERVAL_MS)
        }
        return null
    }

    private suspend fun pollForTokenWithProtobuf(
        authIds: AuthApiSessionIds,
        steamId: String,
        maxAttempts: Int,
        pendingResult: LoginResult?,
        purpose: LoginPurpose
    ): LoginResult {
        var clientId = authIds.clientId
        repeat(maxAttempts) { attempt ->
            currentCoroutineContext().ensureActive()
            val request = SteamProtoWriter().apply {
                writeUint64(1, clientId)
                writeBytes(2, authIds.requestId)
            }
            val fields = try {
                SteamProtoReader(
                    steamApi.callProtobuf(
                        iface = "IAuthenticationService",
                        method = "PollAuthSessionStatus",
                        request = request
                    )
                ).parse()
            } catch (error: SteamApiException) {
                return LoginResult.Failure(
                    mapEresultToMessage(error.eResult)
                        ?: error.message
                        ?: strings.get(R.string.steam_message_poll_failed)
                )
            } catch (error: Exception) {
                android.util.Log.e(TAG, "pollForTokenWithProtobuf failed: ${error.message}", error)
                return LoginResult.Failure(error.message ?: strings.get(R.string.steam_message_poll_failed))
            }

            fields[1]?.asLong?.takeIf { it != 0L }?.let { clientId = it }
            val accessToken = fields[4]?.asString
            val refreshToken = fields[3]?.asString
            val resolvedSteamId = resolveSteamIdFromLoginTokens(steamId, accessToken, refreshToken)
            if (!accessToken.isNullOrBlank()) {
                logDiag("poll protobuf tokens access=true refresh=${!refreshToken.isNullOrBlank()}")
                if (resolvedSteamId.isNullOrBlank()) {
                    return LoginResult.Failure(strings.get(R.string.steam_message_steamid_missing))
                }
                val accountName = fields[6]?.asString?.takeIf { it.isNotBlank() } ?: resolvedSteamId
                return resolveLoginPayloadAfterToken(
                    steamId = resolvedSteamId,
                    userName = accountName,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    purpose = purpose
                )
            }
            if (!refreshToken.isNullOrBlank()) {
                logDiag("poll protobuf tokens access=false refresh=true; refreshing access token")
                if (resolvedSteamId.isNullOrBlank()) {
                    return LoginResult.Failure(strings.get(R.string.steam_message_steamid_missing))
                }
                val refreshedTokens = generateAccessTokenForApp(
                    steamId = resolvedSteamId,
                    refreshToken = refreshToken
                ) ?: return LoginResult.Failure(strings.get(R.string.steam_message_token_missing))
                val accountName = fields[6]?.asString?.takeIf { it.isNotBlank() } ?: resolvedSteamId
                return resolveLoginPayloadAfterToken(
                    steamId = resolvedSteamId,
                    userName = accountName,
                    accessToken = refreshedTokens.accessToken,
                    refreshToken = refreshedTokens.refreshToken ?: refreshToken,
                    purpose = purpose
                )
            }

            if (attempt < maxAttempts - 1) {
                delay(POLL_INTERVAL_MS)
            }
        }

        return pendingResult ?: LoginResult.Failure(strings.get(R.string.steam_message_login_timeout))
    }

    private suspend fun pollQrForToken(
        pendingSessionId: String,
        session: PendingAuthSession
    ): QrLoginResult {
        val authIds = buildAuthApiSessionIds(session.clientId, session.requestId, session.steamId)
            ?: return QrLoginResult.Failure(strings.get(R.string.steam_message_qr_parameters))
        val request = SteamProtoWriter().apply {
            writeUint64(1, authIds.clientId)
            writeBytes(2, authIds.requestId)
        }
        val fields = try {
            SteamProtoReader(
                steamApi.callProtobuf(
                    iface = "IAuthenticationService",
                    method = "PollAuthSessionStatus",
                    request = request
                )
            ).parse()
        } catch (error: SteamApiException) {
            return QrLoginResult.Failure(
                mapEresultToMessage(error.eResult)
                    ?: error.message
                    ?: strings.get(R.string.steam_message_poll_failed)
            )
        } catch (error: Exception) {
            android.util.Log.e(TAG, "pollQrForToken failed: ${error.message}", error)
            return QrLoginResult.Failure(error.message ?: strings.get(R.string.steam_message_poll_failed))
        }

        val nextClientId = fields[1]?.asLong?.takeIf { it != 0L }
        val nextChallengeUrl = fields[2]?.asString?.takeIf { it.isNotBlank() }
        val accessToken = fields[4]?.asString
        val refreshToken = fields[3]?.asString
        val currentSession = session.copy(
            clientId = nextClientId?.let(::unsignedLongToString) ?: session.clientId,
            qrChallengeUrl = nextChallengeUrl ?: session.qrChallengeUrl
        )

        if (!accessToken.isNullOrBlank() || !refreshToken.isNullOrBlank()) {
            val resolvedSteamId = resolveSteamIdFromLoginTokens(
                currentSession.steamId,
                accessToken,
                refreshToken
            ) ?: return QrLoginResult.Failure(strings.get(R.string.steam_message_steamid_missing))
            val refreshedTokens = if (accessToken.isNullOrBlank()) {
                generateAccessTokenForApp(
                    steamId = resolvedSteamId,
                    refreshToken = requireNotNull(refreshToken)
                ) ?: return QrLoginResult.Failure(strings.get(R.string.steam_message_token_missing))
            } else {
                null
            }
            val finalAccessToken = accessToken ?: requireNotNull(refreshedTokens).accessToken
            val finalRefreshToken = if (!accessToken.isNullOrBlank()) {
                refreshToken
            } else {
                requireNotNull(refreshedTokens).refreshToken ?: refreshToken
            }
            val accountName = fields[6]?.asString?.takeIf { it.isNotBlank() } ?: resolvedSteamId
            pendingSessions.remove(pendingSessionId)
            return QrLoginResult.LoginChallengeRequired(
                requestAuthenticatorConsent(resolvedSteamId, accountName, finalAccessToken, finalRefreshToken)
            )
        }

        pendingSessions.replace(pendingSessionId, session, currentSession)
        return QrLoginResult.ChallengeRequired(
            pendingSessionId = pendingSessionId,
            challengeUrl = currentSession.qrChallengeUrl.orEmpty()
        )
    }

    private suspend fun pollForTokenWithForm(
        clientId: String,
        requestId: String,
        steamId: String,
        maxAttempts: Int,
        pendingResult: LoginResult?,
        purpose: LoginPurpose
    ): LoginResult {
        repeat(maxAttempts) { attempt ->
            val pollResponse = postForm(
                URL_POLL_AUTH,
                mapOf(
                    "client_id" to clientId,
                    "request_id" to requestId
                )
            ) ?: return LoginResult.Failure(strings.get(R.string.steam_message_poll_failed))

            val payload = pollResponse.responseObject()
            val success = pollResponse.successBoolean() ?: (payload != null)
            if (!success) {
                val message = payload?.messageString()
                    ?: pollResponse.messageString()
                    ?: strings.get(R.string.steam_message_poll_failed)
                return LoginResult.Failure(message)
            }

            val accessToken = payload?.stringAny("access_token", "accessToken")
            val refreshToken = payload?.stringAny("refresh_token", "refreshToken")
            if (!accessToken.isNullOrBlank()) {
                logDiag("poll form tokens access=true refresh=${!refreshToken.isNullOrBlank()}")
                val accountName = payload.stringAny("account_name", "accountName") ?: steamId
                return resolveLoginPayloadAfterToken(
                    steamId = steamId,
                    userName = accountName,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    purpose = purpose
                )
            }
            if (!refreshToken.isNullOrBlank()) {
                logDiag("poll form tokens access=false refresh=true; refreshing access token")
                val refreshedTokens = generateAccessTokenForApp(
                    steamId = steamId,
                    refreshToken = refreshToken
                ) ?: return LoginResult.Failure(strings.get(R.string.steam_message_token_missing))
                val accountName = payload?.stringAny("account_name", "accountName") ?: steamId
                return resolveLoginPayloadAfterToken(
                    steamId = steamId,
                    userName = accountName,
                    accessToken = refreshedTokens.accessToken,
                    refreshToken = refreshedTokens.refreshToken ?: refreshToken,
                    purpose = purpose
                )
            }

            if (attempt < maxAttempts - 1) {
                delay(POLL_INTERVAL_MS)
            }
        }

        return pendingResult ?: LoginResult.Failure(strings.get(R.string.steam_message_login_timeout))
    }

    private fun generateAccessTokenForApp(
        steamId: String,
        refreshToken: String
    ): AccessTokenRefreshResult? {
        val steamIdLong = steamId.toLongOrNull()
        if (steamIdLong == null) {
            logDiag("generate access token skipped steamid_invalid")
            return null
        }
        val request = SteamProtoWriter().apply {
            writeString(1, refreshToken)
            writeFixed64(2, steamIdLong)
        }

        return try {
            val fields = SteamProtoReader(
                steamApi.callProtobuf(
                    iface = "IAuthenticationService",
                    method = "GenerateAccessTokenForApp",
                    request = request
                )
            ).parse()
            val accessToken = fields[1]?.asString
            val newRefreshToken = fields[2]?.asString
            val success = !accessToken.isNullOrBlank()
            logDiag("generate access token result success=$success refresh_rotated=${!newRefreshToken.isNullOrBlank()}")
            if (success) {
                AccessTokenRefreshResult(
                    accessToken = accessToken,
                    refreshToken = newRefreshToken
                )
            } else {
                null
            }
        } catch (error: SteamApiException) {
            logDiag("generate access token failed eResult=${error.eResult ?: "unknown"}")
            android.util.Log.w(TAG, "GenerateAccessTokenForApp failed: eResult=${error.eResult}", error)
            null
        } catch (error: Exception) {
            logDiag("generate access token exception type=${error.javaClass.simpleName}")
            android.util.Log.w(TAG, "GenerateAccessTokenForApp exception: ${error.message}", error)
            null
        }
    }

    private fun resolveSteamIdFromLoginTokens(
        steamId: String,
        accessToken: String?,
        refreshToken: String?
    ): String? {
        return steamId.takeIf { it.isNotBlank() && it.toLongOrNull() != null }
            ?: steamIdFromJwt(refreshToken)
            ?: steamIdFromJwt(accessToken)
    }

    private suspend fun resolveLoginPayloadAfterToken(
        steamId: String,
        userName: String,
        accessToken: String,
        refreshToken: String?,
        purpose: LoginPurpose
    ): LoginResult {
        if (purpose == LoginPurpose.SESSION_ONLY) {
            val resolvedSteamId = steamId.takeIf { it.isNotBlank() && it.toLongOrNull() != null }
                ?: return LoginResult.Failure(strings.get(R.string.steam_message_steamid_missing))
            logDiag("session only login ready")
            return buildSessionOnlyLoginResult(
                steamId = resolvedSteamId,
                userName = userName,
                accessToken = accessToken,
                refreshToken = refreshToken
            )
        }
        return requestAuthenticatorConsent(
            steamId = steamId,
            userName = userName,
            accessToken = accessToken,
            refreshToken = refreshToken
        )
    }

    private fun buildSessionOnlyLoginResult(
        steamId: String,
        userName: String,
        accessToken: String,
        refreshToken: String?
    ): LoginResult.ReadyForImport {
        val accountName = userName.trim().takeIf { it.isNotBlank() } ?: steamId
        val payload = buildJsonObject {
            put("steamid", steamId)
            put("account_name", accountName)
            put("access_token", accessToken)
            refreshToken?.takeIf { it.isNotBlank() }?.let { put("refresh_token", it) }
            put("steamLoginSecure", "$steamId||$accessToken")
            put("monica_session_only_login", true)
        }
        return LoginResult.ReadyForImport(
            steamId = steamId,
            payload = SteamGuardPayload(
                deviceId = "",
                steamGuardJson = payload.toString(),
                sessionOnly = true,
                accountName = accountName
            ),
            accessToken = accessToken,
            refreshToken = refreshToken
        )
    }

    private fun buildAuthApiSessionIds(
        clientId: String,
        requestId: String,
        steamId: String
    ): AuthApiSessionIds? {
        return AuthApiSessionIds(
            clientId = parseUnsigned64AsSignedLong(clientId) ?: return null,
            requestId = decodeAuthApiRequestIdBytes(requestId) ?: return null,
            steamId = steamId.toLongOrNull()
        )
    }

    private fun parseUnsigned64AsSignedLong(value: String): Long? {
        val big = runCatching { BigInteger(value.trim()) }.getOrNull() ?: return null
        if (big < BigInteger.ZERO || big > UNSIGNED_LONG_MAX) return null
        return if (big > SIGNED_LONG_MAX) {
            big.subtract(UNSIGNED_LONG_BASE).longValueExact()
        } else {
            big.longValueExact()
        }
    }

    private fun unsignedLongToString(value: Long): String {
        return if (value >= 0) {
            value.toString()
        } else {
            BigInteger.valueOf(value).add(UNSIGNED_LONG_BASE).toString()
        }
    }

    private fun decodeAuthApiRequestIdBytes(value: String): ByteArray? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return null
        val decoded = listOf(Base64.getDecoder(), Base64.getUrlDecoder()).firstNotNullOfOrNull { decoder ->
            runCatching { decoder.decode(trimmed) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
        }
        if (decoded != null) return decoded
        return decodeHexBytes(trimmed) ?: trimmed.toByteArray(Charsets.UTF_8)
    }

    private fun decodeHexBytes(value: String): ByteArray? {
        if (value.length % 2 != 0 || value.any { !it.isDigit() && it.lowercaseChar() !in 'a'..'f' }) {
            return null
        }
        return value.chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()
            .takeIf { it.isNotEmpty() }
    }

    private sealed class AddAuthenticatorStartResult {
        data class AwaitingFinalization(
            val payload: SteamGuardPayload,
            val confirmType: Int,
            val phoneHint: String
        ) : AddAuthenticatorStartResult()

        object AuthenticatorPresent : AddAuthenticatorStartResult()

        data class Failure(
            val message: String
        ) : AddAuthenticatorStartResult()
    }

    private sealed class ReplaceAuthenticatorStartResult {
        data class Success(
            val challengeType: Int,
            val challengeHint: String,
            val message: String?
        ) : ReplaceAuthenticatorStartResult()

        data class Failure(
            val message: String
        ) : ReplaceAuthenticatorStartResult()
    }

    private suspend fun requestAuthenticatorConsent(
        steamId: String,
        userName: String,
        accessToken: String,
        refreshToken: String?
    ): LoginResult.ChallengeRequired {
        currentCoroutineContext().ensureActive()
        val id = UUID.randomUUID().toString()
        val challenges = listOf(SteamGuardChallenge(AUTHENTICATOR_CONSENT))
        pendingSessions[id] = PendingAuthSession(
            flow = AuthFlow.AWAITING_CONSENT,
            userName = userName,
            clientId = "",
            requestId = "",
            steamId = steamId,
            allowedConfirmations = challenges,
            addAccessToken = accessToken,
            addRefreshToken = refreshToken
        )
        return LoginResult.ChallengeRequired(id, steamId, challenges)
    }

    suspend fun confirmAuthenticatorImport(id: String): LoginResult = withContext(Dispatchers.IO) {
        val session = pendingSessions[id]
        if (session?.flow != AuthFlow.AWAITING_CONSENT || !pendingSessions.remove(id, session)) {
            return@withContext LoginResult.Failure(strings.get(R.string.steam_message_session_expired), false)
        }
        val accessToken = requireNotNull(session.addAccessToken)
        val refreshToken = session.addRefreshToken
        val steamId = session.steamId
        val userName = session.userName
        currentCoroutineContext().ensureActive()
        when (val addResult = beginAddAuthenticator(steamId, userName, accessToken)) {
            is AddAuthenticatorStartResult.AwaitingFinalization -> {
                currentCoroutineContext().ensureActive()
                logDiag("resolve guard payload route=add_finalize")
                createAddAuthenticatorFinalizeChallenge(
                    steamId = steamId,
                    userName = userName,
                    payload = addResult.payload,
                    finalizeAccessToken = accessToken,
                    importAccessToken = accessToken,
                    refreshToken = refreshToken,
                    confirmType = addResult.confirmType
                )
            }

            AddAuthenticatorStartResult.AuthenticatorPresent -> {
                currentCoroutineContext().ensureActive()
                logDiag("resolve guard payload route=replace_existing")
                when (
                    val startResult = startReplaceAuthenticatorChallenge(accessToken)
                ) {
                    is ReplaceAuthenticatorStartResult.Success -> {
                        currentCoroutineContext().ensureActive()
                        val pendingSessionId = UUID.randomUUID().toString()
                        pendingSessions[pendingSessionId] = PendingAuthSession(
                            flow = AuthFlow.REPLACE_EXISTING_AUTHENTICATOR,
                            userName = userName,
                            clientId = "",
                            requestId = "",
                            steamId = steamId,
                            allowedConfirmations = listOf(
                                SteamGuardChallenge(
                                    confirmationType = startResult.challengeType,
                                    associatedMessage = startResult.challengeHint
                                )
                            ),
                            replaceAccessToken = accessToken,
                            replaceRefreshToken = refreshToken
                        )
                        LoginResult.ChallengeRequired(
                            pendingSessionId = pendingSessionId,
                            steamId = steamId,
                            challenges = pendingSessions[pendingSessionId]?.allowedConfirmations.orEmpty(),
                            message = startResult.message ?: strings.get(R.string.steam_message_replacement_code)
                        )
                    }

                    is ReplaceAuthenticatorStartResult.Failure -> {
                        LoginResult.Failure(startResult.message, false)
                    }
                }
            }

            is AddAuthenticatorStartResult.Failure -> {
                logDiag("resolve guard payload route=failed")
                LoginResult.Failure(addResult.message, false)
            }
        }
    }

    private fun createAddAuthenticatorFinalizeChallenge(
        steamId: String,
        userName: String,
        payload: SteamGuardPayload,
        finalizeAccessToken: String,
        importAccessToken: String,
        refreshToken: String?,
        confirmType: Int
    ): LoginResult.ChallengeRequired {
        val pendingSessionId = UUID.randomUUID().toString()
        val challengeType = if (confirmType == 3) {
            ADD_AUTHENTICATOR_EMAIL_ACTIVATION_CODE
        } else {
            ADD_AUTHENTICATOR_SMS_ACTIVATION_CODE
        }
        pendingSessions[pendingSessionId] = PendingAuthSession(
            flow = AuthFlow.ADD_AUTHENTICATOR_FINALIZE,
            userName = userName,
            clientId = "",
            requestId = "",
            steamId = steamId,
            allowedConfirmations = listOf(
                SteamGuardChallenge(
                    confirmationType = challengeType
                )
            ),
            addAccessToken = finalizeAccessToken,
            addImportAccessToken = importAccessToken,
            addRefreshToken = refreshToken,
            addPayload = payload,
            addValidateSmsCode = confirmType != 3
        )
        return LoginResult.ChallengeRequired(
            pendingSessionId = pendingSessionId,
            steamId = steamId,
            challenges = pendingSessions[pendingSessionId]?.allowedConfirmations.orEmpty(),
            message = null
        )
    }

    private fun beginAddAuthenticator(
        steamId: String,
        accountName: String,
        accessToken: String
    ): AddAuthenticatorStartResult {
        val steamIdLong = steamId.toLongOrNull()
            ?: return AddAuthenticatorStartResult.Failure(strings.get(R.string.steam_message_steamid_invalid))
        val deviceId = generateSteamDeviceId()
        val authTime = System.currentTimeMillis() / 1000L
        val request = SteamProtoWriter().apply {
            writeFixed64(1, steamIdLong)
            writeUint64(2, authTime)
            writeVarint(4, 1L)
            writeString(5, deviceId)
            writeString(6, "1")
            writeVarint(8, 2L)
        }

        val fields = try {
            SteamProtoReader(
                steamApi.callProtobuf(
                    iface = "ITwoFactorService",
                    method = "AddAuthenticator",
                    request = request,
                    accessToken = accessToken
                )
            ).parse()
        } catch (error: SteamApiException) {
            logDiag("add authenticator failed eResult=${error.eResult ?: "unknown"}")
            return when (error.eResult) {
                29 -> AddAuthenticatorStartResult.AuthenticatorPresent
                73 -> AddAuthenticatorStartResult.Failure(strings.get(R.string.steam_message_account_restricted))
                84 -> AddAuthenticatorStartResult.Failure(strings.get(R.string.steam_message_rate_limited))
                else -> AddAuthenticatorStartResult.Failure(
                    error.message ?: strings.get(R.string.steam_message_add_failed)
                )
            }
        } catch (error: Exception) {
            logDiag("add authenticator exception type=${error.javaClass.simpleName}")
            android.util.Log.e(TAG, "beginAddAuthenticator failed: ${error.message}", error)
            return AddAuthenticatorStartResult.Failure(error.message ?: strings.get(R.string.steam_message_add_failed))
        }

        val status = fields[10]?.asInt ?: 0
        logDiag("add authenticator response status=$status fields=${fields.keys.sorted().joinToString(",")}")
        if (status == 29) {
            return AddAuthenticatorStartResult.AuthenticatorPresent
        }

        val sharedSecretBytes = fields[1]?.bytes
        if (status == 2 || sharedSecretBytes == null || sharedSecretBytes.isEmpty()) {
            val message = if (status == 2) {
                strings.get(R.string.steam_message_phone_required)
            } else {
                mapTwoFactorStatusToMessage(status)
                    ?: strings.get(R.string.steam_message_response_missing, "shared_secret")
            }
            return AddAuthenticatorStartResult.Failure(message)
        }

        val sharedSecret = Base64.getEncoder().encodeToString(sharedSecretBytes)
        val serialNumber = fields[2]?.asFixed64UnsignedString?.takeIf { it != "0" }
        if (serialNumber.isNullOrBlank()) {
            android.util.Log.w(TAG, "AddAuthenticator missing serial_number, fields=${fields.keys}")
            logDiag("add authenticator missing serial_number fields=${fields.keys.sorted().joinToString(",")}")
            return AddAuthenticatorStartResult.Failure(strings.get(R.string.steam_message_response_missing, "serial_number"))
        }

        val confirmType = fields[12]?.asInt ?: 0
        val phoneHint = fields[11]?.asString.orEmpty()
        val resolvedAccountName = fields[6]?.asString
            ?.takeIf { it.isNotBlank() }
            ?: accountName.takeIf { it.isNotBlank() && it != steamId }
        val canonicalPayload = buildJsonObject {
            put("steamid", JsonPrimitive(steamId))
            put("shared_secret", JsonPrimitive(sharedSecret))
            put("serial_number", JsonPrimitive(serialNumber))
            fields[3]?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("revocation_code", JsonPrimitive(it)) }
            fields[4]?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("uri", JsonPrimitive(it)) }
            put("server_time", JsonPrimitive((fields[5]?.asLong ?: authTime).toString()))
            resolvedAccountName?.let { put("account_name", JsonPrimitive(it)) }
            fields[7]?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("token_gid", JsonPrimitive(it)) }
            fields[8]?.bytes?.takeIf { it.isNotEmpty() }
                ?.let { put("identity_secret", JsonPrimitive(Base64.getEncoder().encodeToString(it))) }
            fields[9]?.bytes?.takeIf { it.isNotEmpty() }
                ?.let { put("secret_1", JsonPrimitive(Base64.getEncoder().encodeToString(it))) }
            put("status", JsonPrimitive(status.toString()))
            put("device_id", JsonPrimitive(deviceId))
            put("fully_enrolled", JsonPrimitive(false))
        }

        android.util.Log.i(
            TAG,
            "AddAuthenticator awaiting finalization: status=$status, confirmType=$confirmType"
        )
        return AddAuthenticatorStartResult.AwaitingFinalization(
            payload = SteamGuardPayload(
                deviceId = deviceId,
                steamGuardJson = canonicalPayload.toString()
            ),
            confirmType = confirmType,
            phoneHint = phoneHint
        )
    }

    private suspend fun submitEnrollment(
        id: String,
        session: PendingAuthSession,
        code: String,
        enrollment: Enrollment?
    ): LoginResult {
        fun expired() = LoginResult.Failure(strings.get(R.string.steam_message_session_expired), false)
        var removeOnExit = true
        val result: LoginResult
        try {
            if (enrollment == null) return expired()
            fun current() = pendingSessions[id] === session && enrollment.isCurrent()
            currentCoroutineContext().ensureActive()
            if (!current()) return expired()
            result = if (session.flow == AuthFlow.ADD_AUTHENTICATOR_FINALIZE) {
                logDiag("submit guard code flow=add_finalize")
                finalizeAddAuthenticator(session, code) { draft ->
                    if (!current()) return@finalizeAddAuthenticator false
                    session.pendingLocalId = enrollment.save(draft, session.pendingLocalId, true)
                    current()
                }
            } else {
                // Transfers only return the new key in the final response.
                logDiag("submit guard code flow=replace_existing")
                continueReplaceAuthenticatorFlow(session, code)
            }
            currentCoroutineContext().ensureActive()
            if (!current()) return expired()
            if (result is LoginResult.Failure && result.retryable) {
                removeOnExit = false
                return result
            }
            if (!pendingSessions.remove(id, session)) return expired()
            removeOnExit = false
        } finally {
            // An interrupted or expired activation cannot be submitted again.
            if (removeOnExit) pendingSessions.remove(id, session)
        }
        if (result !is LoginResult.ReadyForImport) return result
        return try {
            val localId = enrollment.save(result, session.pendingLocalId, false)
            currentCoroutineContext().ensureActive()
            if (enrollment.isCurrent()) result.copy(localAccountId = localId) else expired()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            logDiag("local enrollment completion failed")
            val message = if (session.pendingLocalId != null) R.string.steam_activation_check_local
                else R.string.steam_import_failed
            LoginResult.Failure(strings.get(message), false)
        }
    }

    private suspend fun finalizeAddAuthenticator(
        session: PendingAuthSession,
        activationCode: String,
        persist: suspend (LoginResult.ReadyForImport) -> Boolean
    ): LoginResult {
        if (activationCode.isBlank()) {
            return LoginResult.Failure(strings.get(R.string.steam_message_code_required), retryable = false)
        }
        val accessToken = session.addAccessToken
            ?: return LoginResult.Failure(strings.get(R.string.steam_message_activation_expired), retryable = false)
        val payload = session.addPayload
            ?: return LoginResult.Failure(strings.get(R.string.steam_message_activation_expired), retryable = false)
        val steamIdLong = session.steamId.toLongOrNull()
            ?: return LoginResult.Failure(strings.get(R.string.steam_message_steamid_invalid), retryable = false)
        val sharedSecret = payload.sharedSecretOrNull()
            ?: return LoginResult.Failure(strings.get(R.string.steam_message_activation_data), retryable = false)

        val draft = LoginResult.ReadyForImport(
            session.steamId, payload, session.addImportAccessToken ?: accessToken, session.addRefreshToken
        )
        fun uncertain() = LoginResult.Failure(strings.get(R.string.steam_activation_check_local), false)
        logDiag("finalize add authenticator start validateSms=${session.addValidateSmsCode}")
        repeat(2) { attempt ->
            currentCoroutineContext().ensureActive()
            // Verify the committed encrypted copy before every irreversible request.
            val saved = try {
                persist(draft)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                logDiag("local enrollment verification failed")
                false
            }
            currentCoroutineContext().ensureActive()
            if (!saved) return LoginResult.Failure(strings.get(R.string.steam_activation_save_failed), false)
            val authTime = System.currentTimeMillis() / 1000L
            val authenticatorCode = SteamTotp.generateAuthCode(sharedSecret, authTime)
            val request = SteamProtoWriter().apply {
                writeFixed64(1, steamIdLong)
                writeString(2, authenticatorCode)
                writeUint64(3, authTime)
                writeString(4, activationCode)
                writeBool(6, session.addValidateSmsCode)
            }

            val fields = try {
                SteamProtoReader(
                    steamApi.callProtobuf(
                        iface = "ITwoFactorService",
                        method = "FinalizeAddAuthenticator",
                        request = request,
                        accessToken = accessToken
                    )
                ).parse()
            } catch (error: SteamApiException) {
                logDiag("finalize add authenticator failed eResult=${error.eResult ?: "unknown"}")
                if (error.eResult == 89) return LoginResult.Failure(strings.get(R.string.steam_message_activation_code_invalid))
                return uncertain()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logDiag("finalize add authenticator exception type=${error.javaClass.simpleName}")
                return uncertain()
            }

            val success = fields[1]?.asBool ?: false
            val wantMore = fields[2]?.asBool ?: false
            val status = fields[4]?.asInt ?: 0
            logDiag("finalize add authenticator response success=$success wantMore=$wantMore status=$status attempt=$attempt")
            if (status == 89) {
                return LoginResult.Failure(strings.get(R.string.steam_message_activation_code_invalid))
            }
            // Finalize can report status 2 on completed email activation. AddAuthenticator
            // and the HTTP x-eresult header have separate error semantics.
            if (success && !wantMore && status in 0..2) {
                return draft.copy(payload = payload.markFullyEnrolled())
            }
            if (!wantMore || status !in listOf(0, 1, 88)) return uncertain()
            // Steam may explicitly require the next time step. Never resend the same code in a loop.
            if (attempt == 0) {
                val nextStep = authTime + SteamTotp.secondsRemaining(authTime)
                delay((nextStep * 1000L - System.currentTimeMillis()).coerceAtLeast(0L))
            }
        }

        return uncertain()
    }

    private fun SteamGuardPayload.sharedSecretOrNull(): String? {
        return runCatching {
            json.parseToJsonElement(steamGuardJson)
                .jsonObject
                .stringAny("shared_secret", "sharedSecret")
        }.getOrNull()
    }

    private fun SteamGuardPayload.markFullyEnrolled(): SteamGuardPayload {
        val root = runCatching {
            json.parseToJsonElement(steamGuardJson).jsonObject
        }.getOrNull() ?: return this
        val updatedPayload = buildJsonObject {
            root.forEach { (key, value) -> put(key, value) }
            put("fully_enrolled", JsonPrimitive(true))
        }
        return copy(steamGuardJson = updatedPayload.toString())
    }

    private fun generateSteamDeviceId(): String {
        return "android:${UUID.randomUUID()}"
    }

    private fun startReplaceAuthenticatorChallenge(
        accessToken: String
    ): ReplaceAuthenticatorStartResult {
        try {
            SteamProtoReader(
                steamApi.callProtobuf(
                    iface = "ITwoFactorService",
                    method = "RemoveAuthenticatorViaChallengeStart",
                    request = SteamProtoWriter(),
                    accessToken = accessToken
                )
            ).parse()
        } catch (error: SteamApiException) {
            logDiag("replace start failed eResult=${error.eResult ?: "unknown"}")
            return ReplaceAuthenticatorStartResult.Failure(
                mapReplaceStartEresultToMessage(error.eResult)
                    ?: error.message
                    ?: strings.get(R.string.steam_message_replace_start)
            )
        } catch (error: Exception) {
            logDiag("replace start exception type=${error.javaClass.simpleName}")
            android.util.Log.e(TAG, "startReplaceAuthenticatorChallenge failed: ${error.message}", error)
            return ReplaceAuthenticatorStartResult.Failure(error.message ?: strings.get(R.string.steam_message_replace_start))
        }

        logDiag("replace start success transport=protobuf")
        return ReplaceAuthenticatorStartResult.Success(
            challengeType = REPLACE_CODE_TYPE_GENERIC,
            challengeHint = strings.get(R.string.steam_message_replace_sms),
            message = null
        )
    }

    private fun mapReplaceStartEresultToMessage(eResult: Int?): String? {
        return when (eResult) {
            1 -> null
            2 -> strings.get(R.string.steam_message_replace_denied)
            15 -> strings.get(R.string.steam_message_replace_forbidden)
            84 -> strings.get(R.string.steam_message_replace_limited)
            else -> eResult?.let { strings.get(R.string.steam_message_replace_result, it) }
        }
    }

    private fun continueReplaceAuthenticatorFlow(
        session: PendingAuthSession,
        code: String
    ): LoginResult {
        val accessToken = session.replaceAccessToken
            ?: return LoginResult.Failure(strings.get(R.string.steam_message_replace_session), retryable = false)

        val result = continueReplaceAuthenticatorChallenge(
            steamId = session.steamId,
            accessToken = accessToken,
            code = code
        )
        val payload = result.getOrElse { error ->
            val message = error.message ?: strings.get(R.string.steam_message_replace_failed)
            return LoginResult.Failure(message, retryable = isInvalidCodeError(message))
        }
        return LoginResult.ReadyForImport(
            steamId = session.steamId,
            payload = payload,
            accessToken = accessToken,
            refreshToken = session.replaceRefreshToken
        )
    }

    private fun continueReplaceAuthenticatorChallenge(
        steamId: String,
        accessToken: String,
        code: String
    ): Result<SteamGuardPayload> {
        val request = SteamProtoWriter().apply {
            writeString(1, code.trim())
            writeBool(2, true)
            writeVarint(3, 2L)
        }
        val fields = try {
            SteamProtoReader(
                steamApi.callProtobuf(
                    iface = "ITwoFactorService",
                    method = "RemoveAuthenticatorViaChallengeContinue",
                    request = request,
                    accessToken = accessToken
                )
            ).parse()
        } catch (error: SteamApiException) {
            logDiag("replace continue failed eResult=${error.eResult ?: "unknown"}")
            return Result.failure(
                Exception(
                    mapEresultToMessage(error.eResult)
                        ?: error.message
                        ?: strings.get(R.string.steam_message_replace_failed)
                )
            )
        } catch (error: Exception) {
            logDiag("replace continue exception type=${error.javaClass.simpleName}")
            android.util.Log.e(TAG, "continueReplaceAuthenticatorChallenge failed: ${error.message}", error)
            return Result.failure(Exception(error.message ?: strings.get(R.string.steam_message_replace_failed)))
        }

        val replacementFields = fields[2]?.bytes?.let { bytes ->
            runCatching { SteamProtoReader(bytes).parse() }.getOrNull()
        }
        val sharedSecretBytes = replacementFields?.get(1)?.bytes
        val sharedSecret = sharedSecretBytes
            ?.takeIf { it.isNotEmpty() }
            ?.let { Base64.getEncoder().encodeToString(it) }
        val serialNumber = replacementFields?.get(2)?.asFixed64UnsignedString?.takeIf { it != "0" }
        if (sharedSecret.isNullOrBlank() || serialNumber.isNullOrBlank()) {
            val replacementKeys = replacementFields?.keys?.joinToString(",").orEmpty()
            android.util.Log.w(
                TAG,
                "continueReplaceAuthenticatorChallenge missing token fields, replacementKeys=[$replacementKeys]"
            )
            logDiag("replace continue missing token fields replacementKeys=[$replacementKeys]")
            return Result.failure(
                Exception(strings.get(R.string.steam_message_response_missing, "shared_secret/serial_number"))
            )
        }

        val resolvedDeviceId = generateSteamDeviceId()
        val canonicalPayload = buildJsonObject {
            put("shared_secret", JsonPrimitive(sharedSecret))
            put("serial_number", JsonPrimitive(serialNumber))
            replacementFields?.get(3)?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("revocation_code", JsonPrimitive(it)) }
            replacementFields?.get(4)?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("uri", JsonPrimitive(it)) }
            replacementFields?.get(5)?.asLong?.takeIf { it != 0L }
                ?.let { put("server_time", JsonPrimitive(it.toString())) }
            replacementFields?.get(6)?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("account_name", JsonPrimitive(it)) }
            replacementFields?.get(7)?.asString?.takeIf { it.isNotBlank() }
                ?.let { put("token_gid", JsonPrimitive(it)) }
            replacementFields?.get(8)?.bytes?.takeIf { it.isNotEmpty() }
                ?.let { put("identity_secret", JsonPrimitive(Base64.getEncoder().encodeToString(it))) }
            replacementFields?.get(9)?.bytes?.takeIf { it.isNotEmpty() }
                ?.let { put("secret_1", JsonPrimitive(Base64.getEncoder().encodeToString(it))) }
            replacementFields?.get(10)?.asInt?.takeIf { it != 0 }
                ?.let { put("status", JsonPrimitive(it.toString())) }
            replacementFields?.get(11)?.asInt?.takeIf { it != 0 }
                ?.let { put("steamguard_scheme", JsonPrimitive(it.toString())) }
            replacementFields?.get(12)?.asFixed64UnsignedString?.takeIf { it != "0" }
                ?.let { put("steamid", JsonPrimitive(it)) }
            put("device_id", JsonPrimitive(resolvedDeviceId))
            put("fully_enrolled", JsonPrimitive(true))
        }
        logDiag("replace continue success transport=protobuf fields=${replacementFields?.keys?.sorted()?.joinToString(",").orEmpty()}")
        return Result.success(
            SteamGuardPayload(
                deviceId = resolvedDeviceId,
                steamGuardJson = canonicalPayload.toString()
            )
        )
    }

    internal fun isInvalidCodeError(message: String): Boolean {
        val invalidCodeMessages = listOf(
            R.string.steam_message_code_invalid,
            R.string.steam_message_token_code_invalid,
            R.string.steam_message_sms_email_code_invalid,
            R.string.steam_message_activation_code_invalid
        )
        return invalidCodeMessages.any { message.contains(strings.get(it), ignoreCase = true) } ||
            // Older error messages and raw Steam results remain recognizable.
            message.contains("验证码无效") ||
            message.contains("已过期") ||
            message.contains("status=89", ignoreCase = true) ||
            message.contains("status=65", ignoreCase = true) ||
            message.contains("eResult=65", ignoreCase = true)
    }

    private fun encryptPasswordWithRsa(
        password: String,
        modulusHex: String,
        exponentHex: String
    ): String? {
        return runCatching {
            val modulus = BigInteger(modulusHex, 16)
            val exponent = BigInteger(exponentHex, 16)
            val spec = RSAPublicKeySpec(modulus, exponent)
            val keyFactory = KeyFactory.getInstance("RSA")
            val publicKey = keyFactory.generatePublic(spec)
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, publicKey)
            val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            Base64.getEncoder().encodeToString(encrypted)
        }.onFailure { error ->
            android.util.Log.e(TAG, "encryptPasswordWithRsa failed: ${error.message}", error)
        }.getOrNull()
    }

    private fun postForm(
        url: String,
        params: Map<String, String>
    ): JsonObject? {
        val bodyBuilder = FormBody.Builder()
        params.forEach { (key, value) ->
            bodyBuilder.add(key, value)
        }

        val request = Request.Builder()
            .url(url)
            .post(bodyBuilder.build())
            .header("User-Agent", "Mozilla/5.0 (Monica Android)")
            .header("Accept", "application/json")
            .header("Origin", "https://steamcommunity.com")
            .header("Referer", "https://steamcommunity.com/login/home/")
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    android.util.Log.w(TAG, "postForm failed: $url, code=${response.code}")
                    return null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val parsed = json.parseToJsonElement(body).jsonObject
                val eResultHeader = response.header("X-eresult")
                if (eResultHeader.isNullOrBlank()) {
                    parsed
                } else {
                    buildJsonObject {
                        parsed.forEach { (k, v) -> put(k, v) }
                        put("_x_eresult", JsonPrimitive(eResultHeader))
                    }
                }
            }
        }.onFailure { error ->
            android.util.Log.e(TAG, "postForm exception: $url, error=${error.message}", error)
        }.getOrNull()
    }

    private fun getWithQuery(
        url: String,
        query: Map<String, String>
    ): JsonObject? {
        val httpUrlBuilder = url.toHttpUrlOrNull()?.newBuilder()
            ?: return null
        query.forEach { (key, value) ->
            httpUrlBuilder.addQueryParameter(key, value)
        }

        val request = Request.Builder()
            .url(httpUrlBuilder.build())
            .get()
            .header("User-Agent", "Mozilla/5.0 (Monica Android)")
            .header("Accept", "application/json")
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    android.util.Log.w(TAG, "getWithQuery failed: $url, code=${response.code}")
                    return null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val parsed = json.parseToJsonElement(body).jsonObject
                val eResultHeader = response.header("X-eresult")
                if (eResultHeader.isNullOrBlank()) {
                    parsed
                } else {
                    buildJsonObject {
                        parsed.forEach { (k, v) -> put(k, v) }
                        put("_x_eresult", JsonPrimitive(eResultHeader))
                    }
                }
            }
        }.onFailure { error ->
            android.util.Log.e(TAG, "getWithQuery exception: $url, error=${error.message}", error)
        }.getOrNull()
    }

    private fun JsonObject.successBoolean(): Boolean? {
        val primitive = this["success"] as? JsonPrimitive ?: return null
        return primitive.booleanOrNull ?: when (primitive.contentOrNull?.trim()) {
            "1", "true", "True" -> true
            "0", "false", "False" -> false
            else -> null
        }
    }

    private fun JsonObject.responseObject(): JsonObject? = (this["response"] as? JsonObject)

    private fun JsonObject.messageString(): String? = stringAny(
        "message",
        "extended_error_message",
        "error_message",
        "detail"
    )

    private fun JsonObject.string(key: String): String? {
        return (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.stringAny(vararg keys: String): String? {
        keys.forEach { key ->
            val value = string(key)
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun JsonObject.intAny(vararg keys: String): Int? {
        keys.forEach { key ->
            val primitive = this[key] as? JsonPrimitive ?: return@forEach
            val intValue = primitive.intOrNull ?: primitive.contentOrNull?.toIntOrNull()
            if (intValue != null) return intValue
        }
        return null
    }

    private fun JsonObject.eResultInt(): Int? = intAny("_x_eresult", "eresult", "result")

    internal fun mapTwoFactorStatusToMessage(status: Int?): String? {
        return when (status) {
            null, 1 -> null
            2 -> strings.get(R.string.steam_message_invalid_parameters)
            15 -> strings.get(R.string.steam_message_access_denied)
            29 -> strings.get(R.string.steam_message_already_bound)
            84 -> strings.get(R.string.steam_message_operation_disallowed)
            88 -> strings.get(R.string.steam_message_confirmation_required)
            89 -> strings.get(R.string.steam_message_code_invalid)
            else -> strings.get(R.string.steam_message_request_status, status)
        }
    }

    internal fun mapEresultToMessage(eResult: Int?): String? {
        return when (eResult) {
            1 -> null
            5 -> strings.get(R.string.steam_message_bad_credentials)
            29 -> strings.get(R.string.steam_message_duplicate_request)
            20 -> strings.get(R.string.steam_message_session_conflict)
            63 -> strings.get(R.string.steam_message_extra_verification)
            65 -> strings.get(R.string.steam_message_code_invalid)
            84 -> strings.get(R.string.steam_message_rate_limited)
            88 -> strings.get(R.string.steam_message_token_code_invalid)
            89 -> strings.get(R.string.steam_message_sms_email_code_invalid)
            else -> eResult?.let { strings.get(R.string.steam_message_login_result, it) }
        }
    }
}

package takagi.ru.monica.utils

import takagi.ru.monica.R

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GoogleDriveAccountSession(
    val accountId: String,
    val username: String,
    val displayName: String,
    val accessToken: String? = null
) {
    override fun toString(): String = "GoogleDriveAccountSession(redacted)"
}

sealed interface GoogleDriveAuthorizationStep {
    data class Authorized(val session: GoogleDriveAccountSession) : GoogleDriveAuthorizationStep
    data class ResolutionRequired(val pendingIntent: PendingIntent) : GoogleDriveAuthorizationStep
}

@Serializable
private data class GoogleUserInfoResponse(
    val email: String? = null,
    val name: String? = null
)

class GoogleDriveAuthManager(context: Context) {
    private val strings = AppLocaleStringResolver(context)
    private val appContext = context.applicationContext
    private val authClient by lazy { Identity.getAuthorizationClient(appContext) }
    private val verificationLock = Mutex()
    private val verifiedAccounts = java.util.concurrent.ConcurrentHashMap<String, GoogleDriveAccountSession>()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun beginAuthorization(expectedAccountId: String? = null): GoogleDriveAuthorizationStep =
        withContext(Dispatchers.IO) {
            val requestBuilder = AuthorizationRequest.builder()
                .setRequestedScopes(SCOPES)
            expectedAccountId
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.let { requestBuilder.setAccount(Account(it, GOOGLE_ACCOUNT_TYPE)) }

            val result = authClient.authorize(requestBuilder.build()).await()
            val pendingIntent = result.pendingIntent
            if (pendingIntent != null) {
                GoogleDriveAuthorizationStep.ResolutionRequired(pendingIntent)
            } else {
                GoogleDriveAuthorizationStep.Authorized(
                    result.toSession(expectedAccountId)
                )
            }
        }

    suspend fun completeAuthorization(data: Intent?, expectedAccountId: String? = null): GoogleDriveAccountSession =
        withContext(Dispatchers.IO) {
            val result = authClient.getAuthorizationResultFromIntent(data)
            result.toSession(expectedAccountId)
        }

    suspend fun getCachedSession(expectedAccountId: String? = null): GoogleDriveAccountSession? {
        return when (val step = beginAuthorization(expectedAccountId)) {
            is GoogleDriveAuthorizationStep.Authorized -> step.session
            is GoogleDriveAuthorizationStep.ResolutionRequired -> null
        }
    }

    suspend fun acquireAccessToken(accountId: String): GoogleDriveAccountSession {
        val step = try { beginAuthorization(accountId) } catch (error: GoogleDriveHttpException) {
            if (error.statusCode != 401) throw error
            beginAuthorization(accountId)
        }
        return when (step) {
            is GoogleDriveAuthorizationStep.Authorized -> step.session
            is GoogleDriveAuthorizationStep.ResolutionRequired -> {
                throw IllegalStateException(strings.get(R.string.cloud_message_google_reconnect))
            }
        }
    }

    suspend fun clearAccessToken(accessToken: String) {
        withContext(Dispatchers.IO) {
            verifiedAccounts.remove(accessToken)
            val request = ClearTokenRequest.builder()
                .setToken(accessToken)
                .build()
            authClient.clearToken(request).await()
        }
    }

    private suspend fun AuthorizationResult.toSession(expectedAccountId: String? = null): GoogleDriveAccountSession =
        verificationLock.withLock { verifyAccount(expectedAccountId) }

    private suspend fun AuthorizationResult.verifyAccount(expectedAccountId: String?): GoogleDriveAccountSession {
        val token = accessToken?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException(strings.get(R.string.cloud_message_provider_token_missing, "Google Drive"))
        // GMS supplies the access token for every request. Reuse verification only for that exact token.
        verifiedAccounts[token]?.let { cached ->
            check(expectedAccountId == null || cached.accountId.equals(expectedAccountId, true)) {
                strings.get(R.string.cloud_message_google_account_mismatch, expectedAccountId)
            }; return cached.copy(accessToken = token)
        }
        val userInfo = fetchUserInfo(token)
        val email = userInfo.email?.trim().orEmpty()
        if (email.isBlank()) {
            throw IllegalStateException(strings.get(R.string.cloud_message_google_email_missing))
        }
        if (!expectedAccountId.isNullOrBlank() && !email.equals(expectedAccountId, ignoreCase = true)) {
            throw IllegalStateException(strings.get(R.string.cloud_message_google_account_mismatch, expectedAccountId))
        }
        return GoogleDriveAccountSession(
            accountId = email,
            username = email,
            displayName = userInfo.name?.takeIf { it.isNotBlank() } ?: email,
            accessToken = token
        ).also {
            verifiedAccounts.clear()
            verifiedAccounts[token] = it.copy(accessToken = null)
        }
    }

    private suspend fun fetchUserInfo(accessToken: String): GoogleUserInfoResponse = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(USER_INFO_URL)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == 401) clearAccessToken(accessToken)
                throw GoogleDriveHttpException(response.code, strings.get(R.string.cloud_message_google_account_http, response.code))
            }
            json.decodeFromString(GoogleUserInfoResponse.serializer(), requireNotNull(response.body).string())
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result -> continuation.resume(result) }
        addOnFailureListener { error -> continuation.resumeWithException(error) }
        addOnCanceledListener {
            continuation.resumeWithException(IllegalStateException(strings.get(R.string.cloud_message_google_cancelled)))
        }
    }

    companion object {
        private val httpClient = OkHttpClient.Builder().followRedirects(false).build()
        val SCOPES: List<Scope> = listOf(
            Scope("https://www.googleapis.com/auth/drive.file"),
            Scope("openid"),
            Scope("email"),
            Scope("profile")
        )

        private const val GOOGLE_ACCOUNT_TYPE = "com.google"
        private const val USER_INFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
    }
}

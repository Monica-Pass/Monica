package takagi.ru.monica.passkey

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.credentials.provider.CallingAppInfo
import org.json.JSONObject
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Shared origin resolution for passkey create/get.
 *
 * Resolution order (compat + safety):
 * 1) requestJson.origin
 * 2) CallingAppInfo.origin
 * 3) calling app signing hash -> android:apk-key-hash:...
 * 4) rpId fallback -> https://{rpId}
 * 5) legacy fallback (this app signing hash) to avoid breaking existing users
 */
object PasskeyOriginResolver {

    private const val TAG = "PasskeyOriginResolver"

    enum class Source {
        REQUEST_JSON_ORIGIN,
        CALLING_APP_ORIGIN,
        CALLING_APP_SIGNATURE,
        RP_ID_HTTPS_FALLBACK,
        SELF_SIGNING_FALLBACK,
        INVALID_FALLBACK
    }

    data class ResolvedOrigin(
        val origin: String,
        val source: Source,
        val isDelegatedOrigin: Boolean = (source == Source.CALLING_APP_ORIGIN),
    )

    fun resolveOrigin(
        context: Context,
        requestJson: String,
        callingAppInfo: CallingAppInfo?,
        rpIdFallback: String?,
    ): String {
        return resolveOriginWithMeta(
            context = context,
            requestJson = requestJson,
            callingAppInfo = callingAppInfo,
            rpIdFallback = rpIdFallback
        ).origin
    }

    fun resolveOriginWithMeta(
        context: Context,
        requestJson: String,
        callingAppInfo: CallingAppInfo?,
        rpIdFallback: String?,
    ): ResolvedOrigin {
        val delegated = PasskeyBrowserOrigin.resolve(
            context = context,
            caller = callingAppInfo,
            scope = PasskeyBrowserOrigin.Scope.SOFTWARE,
        )
        return resolveWithCaller(context, requestJson, callingAppInfo, rpIdFallback, delegated)
    }

    /** Re-read consent after user verification and compare with the exact origin shown. */
    internal fun resolveAfterConfirmation(
        context: Context,
        requestJson: String,
        callingAppInfo: CallingAppInfo?,
        rpId: String,
        displayedOrigin: String?,
    ): ResolvedOrigin {
        val current = resolveOriginWithMeta(context, requestJson, callingAppInfo, rpId)
        require(current.source != Source.INVALID_FALLBACK) { "Invalid passkey origin" }
        require(current.origin.takeIf { current.isDelegatedOrigin } == displayedOrigin) {
            "Delegated origin changed during confirmation"
        }
        return current
    }

    internal fun resolveWithCaller(
        context: Context,
        requestJson: String,
        callingAppInfo: CallingAppInfo?,
        rpIdFallback: String?,
        delegated: PasskeyBrowserOrigin.ResolvedDelegatedOrigin?,
    ): ResolvedOrigin {
        val requestOrigin = extractRequestOrigin(requestJson)
        if (!requestOrigin.isNullOrBlank()) {
            if (delegated?.userTrusted == true) {
                val validatedRequest = PasskeyBrowserOrigin.validateUserTrustedOrigin(context, requestOrigin, rpIdFallback)
                val validatedDelegated = PasskeyBrowserOrigin.validateUserTrustedOrigin(context, delegated.origin, rpIdFallback)
                if (validatedRequest == null || validatedDelegated == null || validatedRequest != validatedDelegated) {
                    Log.w(TAG, "Rejected mismatched or invalid user-trusted requestJson origin")
                    return ResolvedOrigin("https://invalid.local", Source.INVALID_FALLBACK, isDelegatedOrigin = false)
                }
                return ResolvedOrigin(validatedRequest, Source.REQUEST_JSON_ORIGIN, isDelegatedOrigin = true)
            }
            return ResolvedOrigin(requestOrigin, Source.REQUEST_JSON_ORIGIN, isDelegatedOrigin = delegated != null)
        }

        if (delegated != null) {
            if (!delegated.userTrusted) {
                return ResolvedOrigin(delegated.origin, Source.CALLING_APP_ORIGIN, isDelegatedOrigin = true)
            }
            val validated = PasskeyBrowserOrigin.validateUserTrustedOrigin(context, delegated.origin, rpIdFallback)
            if (validated != null) {
                return ResolvedOrigin(validated, Source.CALLING_APP_ORIGIN, isDelegatedOrigin = true)
            }
            // Fail closed: never fall back to RP_ID_HTTPS_FALLBACK or CALLING_APP_SIGNATURE when
            // a user-trusted caller supplies an origin that violates HTTPS / PSL / RP ID checks.
            Log.w(TAG, "Rejected invalid user-trusted delegated origin for rpId=$rpIdFallback")
            return ResolvedOrigin("https://invalid.local", Source.INVALID_FALLBACK, isDelegatedOrigin = false)
        }

        val callerSignatureOrigin = getCallingAppSignatureOrigin(callingAppInfo)
        if (!callerSignatureOrigin.isNullOrBlank()) {
            return ResolvedOrigin(callerSignatureOrigin, Source.CALLING_APP_SIGNATURE)
        }

        val normalizedRpId = PasskeyRpIdNormalizer.normalize(rpIdFallback)
        if (!normalizedRpId.isNullOrBlank()) {
            return ResolvedOrigin("https://$normalizedRpId", Source.RP_ID_HTTPS_FALLBACK)
        }

        // Legacy fallback for maximum compatibility with existing edge cases.
        val appHash = getAppSigningHash(context)
        if (!appHash.isNullOrBlank()) {
            Log.w(TAG, "Falling back to self signing hash origin")
            return ResolvedOrigin("android:apk-key-hash:$appHash", Source.SELF_SIGNING_FALLBACK)
        }

        return ResolvedOrigin("https://invalid.local", Source.INVALID_FALLBACK)
    }

    private fun extractRequestOrigin(requestJson: String): String? {
        return runCatching {
            JSONObject(requestJson).optString("origin").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun getCallingAppSignatureOrigin(callingAppInfo: CallingAppInfo?): String? {
        if (callingAppInfo == null) return null
        val hash = getCallingAppSigningHash(callingAppInfo)
        return if (hash.isNullOrBlank()) null else "android:apk-key-hash:$hash"
    }

    private fun getCallingAppSigningHash(callingAppInfo: CallingAppInfo): String? {
        return try {
            val signatures = callingAppInfo.signingInfo.apkContentsSigners
            if (signatures.isNotEmpty()) {
                val certFactory = CertificateFactory.getInstance("X509")
                val cert = certFactory.generateCertificate(
                    signatures[0].toByteArray().inputStream()
                ) as X509Certificate
                val md = MessageDigest.getInstance("SHA-256")
                val hash = md.digest(cert.encoded)
                Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get calling app signing hash", e)
            null
        }
    }

    private fun getAppSigningHash(context: Context): String? {
        return try {
            val packageInfo = context.packageManager.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            )
            val signatures = packageInfo.signingInfo?.apkContentsSigners ?: return null
            if (signatures.isNotEmpty()) {
                val md = MessageDigest.getInstance("SHA-256")
                val hash = md.digest(signatures[0].toByteArray())
                Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get app signing hash", e)
            null
        }
    }
}

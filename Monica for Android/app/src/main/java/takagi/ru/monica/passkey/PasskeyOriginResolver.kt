package takagi.ru.monica.passkey

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.credentials.provider.CallingAppInfo
import org.json.JSONObject
import takagi.ru.monica.passkey.hardware.HardwareRequestOrigin
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** Only the framework caller can establish an app or delegated website origin. */
object PasskeyOriginResolver {

    private const val TAG = "PasskeyOriginResolver"

    enum class Source {
        CALLING_APP_ORIGIN,
        CALLING_APP_SIGNATURE,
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
        suppliedClientDataHash: ByteArray? = null,
    ): ResolvedOrigin {
        val delegated = PasskeyBrowserOrigin.resolve(
            context = context,
            caller = callingAppInfo,
            scope = PasskeyBrowserOrigin.Scope.SOFTWARE,
        )
        return resolveWithCaller(context, requestJson, callingAppInfo, rpIdFallback, delegated, suppliedClientDataHash)
    }

    /** Re-read consent after user verification and compare with the exact origin shown. */
    internal fun resolveAfterConfirmation(
        context: Context,
        requestJson: String,
        callingAppInfo: CallingAppInfo?,
        rpId: String,
        displayedOrigin: String?,
        suppliedClientDataHash: ByteArray? = null,
    ): ResolvedOrigin {
        val current = resolveOriginWithMeta(context, requestJson, callingAppInfo, rpId, suppliedClientDataHash)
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
        suppliedClientDataHash: ByteArray? = null,
    ): ResolvedOrigin {
        val invalid = ResolvedOrigin("https://invalid.local", Source.INVALID_FALLBACK)
        val request = runCatching { JSONObject(requestJson) }.getOrNull() ?: return invalid
        if (callingAppInfo == null) return invalid
        if (!callingAppInfo.isOriginPopulated()) {
            if (suppliedClientDataHash != null) return invalid
            val native = getCallingAppSignatureOrigin(callingAppInfo) ?: return invalid
            if (!HardwareRequestOrigin.matchesRequestOrigin(request, native)) return invalid
            return ResolvedOrigin(native, Source.CALLING_APP_SIGNATURE)
        }

        if (delegated == null || (suppliedClientDataHash != null && suppliedClientDataHash.size != 32)) {
            return invalid
        }
        val origin = PasskeyBrowserOrigin.validateDelegatedOrigin(context, delegated.origin, rpIdFallback)
            ?: return invalid
        if (!HardwareRequestOrigin.matchesRequestOrigin(request, origin)) {
            return invalid
        }
        return ResolvedOrigin(origin, Source.CALLING_APP_ORIGIN)
    }

    private fun getCallingAppSignatureOrigin(callingAppInfo: CallingAppInfo): String? {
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
}

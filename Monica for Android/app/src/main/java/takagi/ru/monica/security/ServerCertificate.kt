package takagi.ru.monica.security

import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import takagi.ru.monica.webdav.WebDavCertificateTrustStore

/** Only display the authority. Never carry URL paths, credentials or server error text to a prompt. */
@ConsistentCopyVisibility
data class ServerApproval internal constructor(val authority: String, val fingerprint: String? = null, val bitwarden: Boolean = false) {
    private val key get() = if (bitwarden) "bitwarden/$authority" else authority

    fun isTrusted(): Boolean = fingerprint != null && ServerTransport.selfSignedAllowed &&
        WebDavCertificateTrustStore.isTrusted(key, fingerprint)

    fun accept(context: android.content.Context) {
        if (fingerprint == null) {
            ServerTransport.setHttp(context, true)
        } else {
            WebDavCertificateTrustStore.trust(key, fingerprint)
            ServerTransport.setSelfSigned(context, true)
        }
    }

    companion object {
        internal fun http(url: HttpUrl) = ServerApproval(serverAuthority(url.host, url.port, 80))
    }
}

internal fun serverAuthority(host: String, port: Int, defaultPort: Int = 443): String {
    val name = if (':' in host) "[$host]" else host
    return if (port == defaultPort) name else "$name:$port"
}

internal class CertificateApprovalRequired(val approval: ServerApproval) : CertificateException("Untrusted server certificate")

internal fun Throwable.certificateApproval(): ServerApproval? = generateSequence(this) { it.cause }
    .take(12).filterIsInstance<CertificateApprovalRequired>().firstOrNull()?.approval

/** Each client owns its own handshake decisions. Recheck on pooled connections before writing a request. */
internal class ServerCertificateGuard(private val bitwarden: Boolean) : Interceptor {
    private val exceptions = ConcurrentHashMap.newKeySet<ServerApproval>()

    fun acceptedDuringHandshake(host: String, leaf: X509Certificate): Boolean {
        if (exceptions.isEmpty()) return false
        val fingerprint = WebDavCertificateTrustStore.fingerprint(leaf)
        val name = serverAuthority(host, 443)
        return exceptions.any {
            (it.authority == name || it.authority.startsWith("$name:")) &&
                it.fingerprint == fingerprint && it.isTrusted()
        }
    }

    fun verify(authority: String, leaf: X509Certificate) {
        leaf.checkValidity()
        leaf.extendedKeyUsage?.let { usages ->
            if ("1.3.6.1.5.5.7.3.1" !in usages && "2.5.29.37.0" !in usages) {
                throw CertificateException("Certificate does not allow server authentication")
            }
        }
        val fingerprint = WebDavCertificateTrustStore.fingerprint(leaf)
        val approval = ServerApproval(authority, fingerprint, bitwarden)
        if (!approval.isTrusted()) throw CertificateApprovalRequired(approval)
        exceptions.add(approval)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        ServerTransport.checkHttp(url, bitwarden)
        if (url.isHttps && exceptions.isNotEmpty()) {
            // OkHttp's cleaned peer chain may be empty for a locally approved certificate.
            val socket = chain.connection()?.socket() as? javax.net.ssl.SSLSocket
            val leaf = socket?.session?.peerCertificates?.firstOrNull() as? X509Certificate
                ?: throw javax.net.ssl.SSLPeerUnverifiedException("Missing server certificate")
            val authority = serverAuthority(url.host, url.port)
            val approval = ServerApproval(authority, WebDavCertificateTrustStore.fingerprint(leaf), bitwarden)
            if (approval in exceptions) {
                try {
                    verify(authority, leaf)
                } catch (error: CertificateException) {
                    throw javax.net.ssl.SSLPeerUnverifiedException("Certificate trust revoked").apply { initCause(error) }
                }
            }
        }
        return chain.proceed(chain.request())
    }
}

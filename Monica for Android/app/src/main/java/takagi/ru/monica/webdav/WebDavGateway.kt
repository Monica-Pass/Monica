package takagi.ru.monica.webdav

import takagi.ru.monica.lansync.LocalServerRoutes
import takagi.ru.monica.security.ServerCertificateGuard
import takagi.ru.monica.security.ServerTransport
import android.content.Context
import com.thegrizzlylabs.sardineandroid.impl.OkHttpSardine
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Response
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import java.util.concurrent.TimeUnit

/**
 * WebDAV 客户端工厂。
 *
 * 统一构造带预置式 Basic Auth、速率限制拦截、User-Agent 注入的
 * [OkHttpSardine] 客户端。调用方（主要是 [takagi.ru.monica.utils.WebDavHelper]）
 * 只需通过该入口构造 sardine 客户端即可获得与 Kazumi (`webdav_client`) 等价的
 * 请求行为。
 */
object WebDavGateway {

    // Some PROPFIND implementations (including WsgiDAV) omit the HTTP quotes.
    // Keep the persisted version unchanged and send exactly one strong entity tag.
    internal fun ifMatchTag(value: String?): String? {
        val tag = value?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("W/") } ?: return null
        val opaque = tag.removeSurrounding("\"")
        if (opaque.any { it == '"' || it.code !in 0x21..0x7e }) return null
        return "\"$opaque\""
    }

    fun attach(context: Context) {
        ServerTransport.attach(context)
        LocalServerRoutes.attach(context.applicationContext)
    }

    private val verifier by lazy { OkHttpClient().hostnameVerifier }
    private const val CONNECT_TIMEOUT_SECONDS: Long = 10L
    private const val READ_TIMEOUT_SECONDS: Long = 12L
    private const val WRITE_TIMEOUT_SECONDS: Long = 12L
    private const val CALL_TIMEOUT_SECONDS: Long = 15L

    /**
     * 构造一个已配置好 OkHttp 拦截器链的 sardine 客户端。
     *
     * 重要：不再调用 `sardine.setCredentials(...)`，因为凭据已由
     * [PreemptiveBasicAuthInterceptor] 预置到每个请求中；双重设置反而会让
     * sardine 走 challenge-response 逻辑，与 OpenList 的速率策略冲突。
     */
    fun buildHttpClient(credentials: WebDavCredentials): OkHttpClient =
        buildHttpClient(credentials, null)

    fun buildHttpClient(credentials: WebDavCredentials, serverUrl: String?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(PreemptiveBasicAuthInterceptor(credentials))
            .addInterceptor(RateLimitInterceptor(credentials.username))
            .addInterceptor(UserAgentInterceptor())
            .addNetworkInterceptor { chain -> chain.proceed(chain.request()).secureCollectionRedirect() }
        return secureBuilder(builder, serverUrl, credentials).build()
    }

    private fun HttpUrl.sameOrigin(other: HttpUrl) =
        scheme == other.scheme && host == other.host && port == other.port

    // Some reverse proxies advertise the collection slash over HTTP. Only repair that
    // exact path change, using the original HTTPS authority and never visiting HTTP.
    private fun Response.secureCollectionRedirect(): Response {
        val source = request.url
        if (request.method != "PROPFIND" || !source.isHttps || source.encodedPath.endsWith('/') ||
            code !in collectionRedirectCodes) return this
        val target = header("Location")?.let(source::resolve) ?: return this
        if (target.isHttps || (target.port != 80 && target.port != source.port)) return this
        val collection = source.newBuilder().addPathSegment("").build()
        if (target.newBuilder().scheme("https").port(source.port).build() != collection) return this
        return newBuilder().header("Location", collection.toString()).build()
    }

    private val collectionRedirectCodes = setOf(301, 302, 307, 308)

    /** KeePass retains its challenge-based authentication and conditional write headers. */
    internal fun secureBuilder(
        builder: OkHttpClient.Builder,
        serverUrl: String?,
        credentials: WebDavCredentials = WebDavCredentials.EMPTY,
    ): OkHttpClient.Builder {
        val origin = serverUrl?.let(WebDavUrlBuilder::normalizeServer)?.toHttpUrlOrNull()
        val guard = ServerCertificateGuard(bitwarden = false)
        builder.eventListener(LocalServerRoutes).followSslRedirects(false).addInterceptor { chain ->
            ServerTransport.checkHttp(chain.request().url)
            chain.proceed(chain.request())
        }.addNetworkInterceptor { chain ->
            val url = chain.request().url
            if (origin != null && !origin.sameOrigin(url)) {
                throw java.io.IOException("WebDAV destination changed")
            }
            guard.intercept(chain)
        }
        if (origin?.isHttps == true && credentials.hasValue) {
            // Only recover a missing Basic header after a redirect. Never replay a
            // rejected credential, a write, or a challenge from a different origin.
            builder.authenticator { _, response ->
                val request = response.request
                val header = PreemptiveBasicAuthInterceptor.HEADER_AUTHORIZATION
                if (response.code != 401 || request.method != "PROPFIND" ||
                    !origin.sameOrigin(request.url) || request.header(header) != null ||
                    response.priorResponse?.isRedirect != true ||
                    response.challenges().none { it.scheme.equals("Basic", ignoreCase = true) } ||
                    generateSequence(response.priorResponse) { it.priorResponse }.any { it.code == 401 }
                ) {
                    null
                } else {
                    request.newBuilder()
                        .header(header, PreemptiveBasicAuthInterceptor.buildHeaderValue(credentials))
                        .build()
                }
            }
        }
        if (origin?.isHttps == true) {
            val authority = takagi.ru.monica.security.serverAuthority(origin.host, origin.port)
            val trustManager = webDavTrustManager(authority, guard)
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf(trustManager), SecureRandom())
            }
            builder.sslSocketFactory(sslContext.socketFactory, trustManager)
            builder.hostnameVerifier { requestedHost, session ->
                if (requestedHost != origin.host) return@hostnameVerifier false
                if (verifier.verify(requestedHost, session)) return@hostnameVerifier true
                val leaf = session.peerCertificates.firstOrNull() as? X509Certificate ?: return@hostnameVerifier false
                try {
                    guard.verify(authority, leaf)
                    true
                } catch (error: java.security.cert.CertificateException) {
                    throw javax.net.ssl.SSLPeerUnverifiedException("WebDAV hostname mismatch").apply { initCause(error) }
                }
            }
        }
        return builder
    }

    fun buildClient(credentials: WebDavCredentials): OkHttpSardine =
        OkHttpSardine(buildHttpClient(credentials))

    fun buildClient(credentials: WebDavCredentials, serverUrl: String): OkHttpSardine =
        OkHttpSardine(buildHttpClient(credentials, serverUrl))

    /** Share server deadlines across paths on the same origin for one account. */
    internal fun retryScope(url: HttpUrl, username: String): String =
        "${url.scheme}://${url.host}:${url.port}/${username.trim()}"

    internal fun retryScope(url: String, username: String): String =
        WebDavUrlBuilder.normalizeServer(url).toHttpUrlOrNull()?.let { retryScope(it, username) }.orEmpty()

    fun hostOf(url: String): String = WebDavUrlBuilder.hostOf(url)

    private fun webDavTrustManager(host: String, guard: ServerCertificateGuard): X509TrustManager {
        val defaults = javax.net.ssl.TrustManagerFactory.getInstance(
            javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()
        ).apply { init(null as java.security.KeyStore?) }
        val delegate = defaults.trustManagers.filterIsInstance<X509TrustManager>().single()
        return object : X509TrustManager {
            override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                delegate.checkClientTrusted(chain, authType)
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                try {
                    delegate.checkServerTrusted(chain, authType)
                } catch (error: java.security.cert.CertificateException) {
                    val certificate = chain.firstOrNull()
                        ?: throw error
                    guard.verify(host, certificate)
                }
            }
        }
    }
}

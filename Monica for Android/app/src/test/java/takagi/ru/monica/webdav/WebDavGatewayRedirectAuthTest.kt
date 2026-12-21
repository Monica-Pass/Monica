package takagi.ru.monica.webdav

import android.app.Application
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Base64
import java.util.Date
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.security.ServerApproval
import takagi.ru.monica.security.ServerTransport

/** Loopback TLS requests exercise redirects without contacting a real WebDAV server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WebDavGatewayRedirectAuthTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val servers = mutableListOf<MockWebServer>()
    private var trustedAuthority: String? = null

    @Before fun setUp() {
        WebDavBackoffState.resetForTest()
        ServerTransport.attach(context)
        ServerTransport.setHttp(context, false)
        WebDavCertificateTrustStore.attach(RuntimeEnvironment.getApplication())
    }

    @After fun tearDown() {
        servers.forEach { runCatching { it.shutdown() } }
        trustedAuthority?.let(WebDavCertificateTrustStore::remove)
        ServerTransport.setSelfSigned(context, false)
        WebDavBackoffState.resetForTest()
    }

    @Test fun proxySlashRedirectStaysOnConfiguredHttpsOriginWithAuthorization() {
        val https = startServer()
        pin(https)
        val origin = https.localUrl("/seafdav").toString()
        https.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "http://localhost/seafdav/"))
        https.enqueue(MockResponse().setResponseCode(207))

        propfind(WebDavGateway.buildHttpClient(CREDENTIALS, origin), origin).use {
            assertEquals(207, it.code)
            assertEquals(https.localUrl("/seafdav/"), it.request.url)
        }
        assertEquals(2, https.requestCount)
        for (path in listOf("/seafdav", "/seafdav/")) {
            val request = https.takeRequest(2, TimeUnit.SECONDS)!!
            assertNotNull(request.handshake)
            assertEquals("PROPFIND", request.method)
            assertEquals(path, request.path)
            assertEquals("1", request.getHeader("Depth"))
            assertEquals(EXPECTED_AUTHORIZATION, request.getHeader("Authorization"))
            assertTrue(request.bodySize > 0)
        }
    }

    @Test fun downgradeToAnotherPathHostOrPortIsNeverFollowed() {
        val https = startServer()
        pin(https)
        val origin = https.localUrl("/dav").toString()
        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        val targets = listOf("http://localhost/other/", "http://other.invalid/dav/",
            "http://localhost:81/dav/", "http://localhost/dav/?extra=1")
        for (target in targets) {
            https.enqueue(MockResponse().setResponseCode(301).setHeader("Location", target))
            propfind(client, origin).use { assertEquals(301, it.code) }
        }
        assertEquals(targets.size, https.requestCount)
    }

    @Test fun crossOriginChallengeDoesNotReceiveCredentials() {
        val originServer = startServer()
        val foreignServer = startServer()
        pin(originServer)
        val origin = originServer.localUrl("/dav").toString()
        originServer.enqueue(MockResponse().setResponseCode(302)
            .setHeader("Location", foreignServer.localUrl("/collect").toString()))
        foreignServer.enqueue(MockResponse().setResponseCode(401).setHeader("WWW-Authenticate", "Basic"))
        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        val failure = runCatching { propfind(client, origin).close() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(EXPECTED_AUTHORIZATION, originServer.takeRequest().getHeader("Authorization"))
        // MockWebServer can record an empty failed read when the peer rejects TLS.
        while (true) {
            val attempt = foreignServer.takeRequest(300, TimeUnit.MILLISECONDS) ?: break
            assertNull("HTTP reached another origin", attempt.method)
            assertNotNull(attempt.failure)
        }
    }

    @Test fun missingHeaderAfterRedirectUsesOneBasicChallengeOverTls() {
        val https = startServer()
        pin(https)
        val origin = https.localUrl("/dav").toString()
        https.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "/dav/"))
        https.enqueue(MockResponse().setResponseCode(401).setHeader("WWW-Authenticate", "Basic realm=\"fixture\""))
        https.enqueue(MockResponse().setResponseCode(207))

        // Simulate a lost header without allowing any cleartext or cross-origin hops.
        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin).newBuilder().apply {
            interceptors().removeAll { it is PreemptiveBasicAuthInterceptor }
            addNetworkInterceptor { chain ->
                val request = chain.request()
                chain.proceed(if (request.url.encodedPath == "/dav") {
                    request.newBuilder().header("Authorization", EXPECTED_AUTHORIZATION).build()
                } else request)
            }
        }.build()
        propfind(client, origin).use { assertEquals(207, it.code) }
        assertEquals(3, https.requestCount)
        for (auth in listOf(EXPECTED_AUTHORIZATION, null, EXPECTED_AUTHORIZATION)) {
            val request = https.takeRequest(2, TimeUnit.SECONDS)!!
            assertEquals(auth, request.getHeader("Authorization"))
            assertEquals("PROPFIND", request.method)
            assertNotNull(request.handshake)
        }
    }

    @Test fun onlyOneMissingBasicHeaderCanBeRestoredAfterAnHttpsRedirect() {
        val origin = "https://example.test/dav"
        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        val request = Request.Builder().url("$origin/").method("PROPFIND", null).build()
        val redirect = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(301).message("Moved").header("Location", "$origin/").build()
        val challenge = redirect.newBuilder().priorResponse(redirect).code(401)
            .header("WWW-Authenticate", "Basic realm=\"fixture\"").build()
        fun authenticate(response: Response) = client.authenticator.authenticate(null, response)
        val retry = requireNotNull(authenticate(challenge))
        assertEquals(EXPECTED_AUTHORIZATION, retry.header("Authorization"))
        assertNull(authenticate(challenge.newBuilder().request(retry).build()))
        assertNull(authenticate(challenge.newBuilder().priorResponse(null).build()))
        assertNull(authenticate(challenge.newBuilder().priorResponse(redirect.newBuilder().priorResponse(challenge).build()).build()))
        assertNull(authenticate(challenge.newBuilder().header("WWW-Authenticate", "Bearer").build()))
        assertNull(authenticate(challenge.newBuilder().request(request.newBuilder().delete().build()).build()))
        for (url in listOf("http://example.test/dav/", "https://example.test:444/dav/", "https://other.test/dav/")) {
            assertNull(authenticate(challenge.newBuilder().request(request.newBuilder().url(url).build()).build()))
        }
        assertNull(WebDavGateway.buildHttpClient(WebDavCredentials.EMPTY, origin).authenticator.authenticate(null, challenge))
    }

    @Test fun directHttpsRequestKeepsPreemptiveAuthentication() {
        val https = startServer()
        pin(https)
        val origin = https.localUrl("/dav").toString()
        https.enqueue(MockResponse().setResponseCode(207))

        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        propfind(client, origin).use { response ->
            assertEquals(207, response.code)
        }

        val request = https.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("PROPFIND", request.method)
        assertEquals(EXPECTED_AUTHORIZATION, request.getHeader("Authorization"))
        assertEquals(1, https.requestCount)
    }

    @Test fun rejectedExistingAuthorizationIsNotRetried() {
        val https = startServer()
        pin(https)
        val origin = https.localUrl("/dav").toString()
        https.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("WWW-Authenticate", "Basic realm=\"fixture\""),
        )
        // Only consumed if an authenticator retries despite the existing header.
        https.enqueue(MockResponse().setResponseCode(207))

        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        propfind(client, origin).use { response ->
            assertEquals(401, response.code)
        }

        val request = https.takeRequest(2, TimeUnit.SECONDS)!!
        assertNotNull(request.getHeader("Authorization"))
        assertEquals(EXPECTED_AUTHORIZATION, request.getHeader("Authorization"))
        assertEquals(1, https.requestCount)
    }

    private fun startServer(): MockWebServer {
        val keyStore = KeyStore.getInstance("JKS").apply {
            load(null)
            setKeyEntry("server", pair.private, CharArray(0), arrayOf(certificate))
        }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, CharArray(0))
        }
        val tls = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
        return MockWebServer().also {
            it.useHttps(tls.socketFactory, false)
            it.protocols = listOf(Protocol.HTTP_1_1)
            it.start(InetAddress.getByName("127.0.0.1"), 0)
            servers += it
        }
    }

    // MockWebServer otherwise derives its hostname from the platform's loopback lookup.
    private fun MockWebServer.localUrl(path: String) = url(path).newBuilder().host("localhost").build()

    private fun pin(httpsServer: MockWebServer) {
        val authority = WebDavUrlBuilder.authorityOf(httpsServer.localUrl("/").toString())
        ServerApproval(authority, WebDavCertificateTrustStore.fingerprint(certificate)).accept(context)
        trustedAuthority = authority
    }

    private fun propfind(client: OkHttpClient, url: String): Response {
        val body = "<propfind xmlns=\"DAV:\"><allprop/></propfind>"
            .toRequestBody("text/xml; charset=utf-8".toMediaType())
        return client.newCall(
            Request.Builder()
                .url(url)
                .header("Depth", "1")
                .method("PROPFIND", body)
                .build(),
        ).execute()
    }

    private companion object {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val certificate by lazy {
            val name = X500Name("CN=localhost")
            val now = System.currentTimeMillis()
            val builder = JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date(now - 60_000),
                Date(now + 3_600_000), name, pair.public)
            builder.addExtension(Extension.subjectAlternativeName, false,
                GeneralNames(GeneralName(GeneralName.dNSName, "localhost")))
            JcaX509CertificateConverter().getCertificate(
                builder.build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private)))
        }

        const val USERNAME = "synthetic-user"
        const val SECRET = "synthetic-secret"
        val CREDENTIALS = WebDavCredentials(USERNAME, SECRET)
        val EXPECTED_AUTHORIZATION = "Basic " + Base64.getEncoder().encodeToString(
            "$USERNAME:$SECRET".toByteArray(StandardCharsets.UTF_8),
        )
    }
}

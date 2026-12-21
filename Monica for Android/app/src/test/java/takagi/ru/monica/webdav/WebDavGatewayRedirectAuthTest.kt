package takagi.ru.monica.webdav

import android.app.Application
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Loopback TLS requests exercise redirects without contacting a real WebDAV server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WebDavGatewayRedirectAuthTest {
    private lateinit var certificate: HeldCertificate
    private val servers = mutableListOf<MockWebServer>()
    private var trustedAuthority: String? = null

    @Before fun setUp() {
        WebDavBackoffState.resetForTest()
        certificate = HeldCertificate.Builder()
            .commonName("localhost")
            .addSubjectAlternativeName("localhost")
            .build()
        WebDavCertificateTrustStore.attach(RuntimeEnvironment.getApplication())
    }

    @After fun tearDown() {
        servers.forEach { runCatching { it.shutdown() } }
        trustedAuthority?.let(WebDavCertificateTrustStore::remove)
        WebDavBackoffState.resetForTest()
    }

    @Test fun redirectChainReauthenticatesAtConfiguredHttpsOrigin() {
        val https = startServer(tls = true)
        val http = startServer(tls = false)
        pin(https)
        val origin = https.url("/seafdav").toString()
        https.enqueue(
            MockResponse()
                .setResponseCode(301)
                .setHeader("Location", http.url("/seafdav/").toString()),
        )
        http.enqueue(
            MockResponse()
                .setResponseCode(301)
                .setHeader("Location", https.url("/seafdav/").toString()),
        )
        https.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("WWW-Authenticate", "Basic realm=\"fixture\""),
        )
        https.enqueue(MockResponse().setResponseCode(207))

        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        propfind(client, origin).use { response ->
            assertEquals(207, response.code)
        }

        val initial = https.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("PROPFIND", initial.method)
        assertEquals("/seafdav", initial.path)
        assertEquals(EXPECTED_AUTHORIZATION, initial.getHeader("Authorization"))

        val insecureHop = http.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("PROPFIND", insecureHop.method)
        assertEquals("/seafdav/", insecureHop.path)
        assertNull(insecureHop.getHeader("Authorization"))

        val challenged = https.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/seafdav/", challenged.path)
        assertNull(challenged.getHeader("Authorization"))

        val retried = https.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("PROPFIND", retried.method)
        assertEquals("/seafdav/", retried.path)
        assertEquals(EXPECTED_AUTHORIZATION, retried.getHeader("Authorization"))
    }

    @Test fun crossOriginChallengeDoesNotReceiveCredentials() {
        val originServer = startServer(tls = true)
        val foreignServer = startServer(tls = true)
        pin(originServer)
        val origin = originServer.url("/dav").toString()
        originServer.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", foreignServer.url("/collect").toString()),
        )
        foreignServer.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("WWW-Authenticate", "Basic realm=\"foreign\""),
        )
        // Only consumed if the wrong client retries against the foreign origin.
        foreignServer.enqueue(MockResponse().setResponseCode(207))

        val client = WebDavGateway.buildHttpClient(CREDENTIALS, origin)
        propfind(client, origin).use { response ->
            assertEquals(401, response.code)
        }

        val initial = originServer.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals(EXPECTED_AUTHORIZATION, initial.getHeader("Authorization"))
        val foreign = foreignServer.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/collect", foreign.path)
        assertNull(foreign.getHeader("Authorization"))
        assertEquals(1, foreignServer.requestCount)
    }

    @Test fun directHttpsRequestKeepsPreemptiveAuthentication() {
        val https = startServer(tls = true)
        pin(https)
        val origin = https.url("/dav").toString()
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
        val https = startServer(tls = true)
        pin(https)
        val origin = https.url("/dav").toString()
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

    private fun startServer(tls: Boolean): MockWebServer {
        val server = MockWebServer()
        if (tls) {
            val serverCertificates = HandshakeCertificates.Builder()
                .heldCertificate(certificate)
                .build()
            server.useHttps(serverCertificates.sslSocketFactory(), false)
        }
        server.start()
        servers += server
        return server
    }

    private fun pin(httpsServer: MockWebServer) {
        val authority = WebDavUrlBuilder.authorityOf(httpsServer.url("/").toString())
        WebDavCertificateTrustStore.trust(
            authority,
            WebDavCertificateTrustStore.fingerprint(certificate.certificate),
        )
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
        const val USERNAME = "synthetic-user"
        const val SECRET = "synthetic-secret"
        val CREDENTIALS = WebDavCredentials(USERNAME, SECRET)
        val EXPECTED_AUTHORIZATION = "Basic " + Base64.getEncoder().encodeToString(
            "$USERNAME:$SECRET".toByteArray(StandardCharsets.UTF_8),
        )
    }
}

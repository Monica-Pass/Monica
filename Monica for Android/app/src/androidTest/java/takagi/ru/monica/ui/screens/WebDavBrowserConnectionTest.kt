package takagi.ru.monica.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.viewmodel.LocalKeePassViewModel

/** Real browser, ViewModel and HTTP transport; synthetic loopback servers only. */
@RunWith(AndroidJUnit4::class)
class WebDavBrowserConnectionTest {
    private var restoreHttp: () -> Unit = {}

    @org.junit.Before fun enableLoopbackFixture() {
        restoreHttp = takagi.ru.monica.repository.Mdbx2RealWebDavInstrumentedTest()
            .configureLoopbackHttpFixture(context, "http://127.0.0.1/", java.util.UUID.randomUUID().toString())
    }

    @org.junit.After fun restoreTransport() = restoreHttp()

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun label(id: Int) = compose.activity.getString(id)
    private fun field(id: Int) = compose.onNode(hasSetTextAction() and hasText(label(id)))
    private fun fill(id: Int, value: String) = field(id).performScrollTo().performTextReplacement(value)
    private fun connect() = compose.onNode(hasClickAction() and hasText(label(R.string.webdav_test_connection))).performClick()
    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
    private fun connected() = waitFor(label(R.string.keepass_webdav_status_connected))
    private fun expandCredentials() = compose.onNodeWithText(label(R.string.keepass_webdav_status_title))
        .performScrollTo().performClick()
    private fun folderButton() = compose.onNodeWithContentDescription(label(R.string.keepass_webdav_create_folder_action))
    private fun folderSubmit() = compose.onNode(hasClickAction() and
        hasText(label(R.string.keepass_webdav_create_folder_confirm)) and hasAnyAncestor(isDialog()))
    private fun captureClick(node: SemanticsNodeInteraction): () -> Boolean =
        requireNotNull(node.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
    private fun captureUrlEdit(): (AnnotatedString) -> Boolean =
        requireNotNull(field(R.string.webdav_server_url).fetchSemanticsNode().config[SemanticsActions.SetText].action)
    // ModalBottomSheet itself is a dialog; only additional confirmation windows must disappear.
    private fun confirmations() = compose.onAllNodes(isDialog() and
        !hasAnyDescendant(hasTestTag("keepass_webdav_fields")))
    private fun assertRevoked() {
        waitFor(label(R.string.keepass_webdav_status_not_connected))
        compose.onNodeWithText("Old.kdbx").assertDoesNotExist()
        compose.onNodeWithText(label(R.string.keepass_webdav_status_connected)).assertDoesNotExist()
        confirmations().assertCountEquals(0)
    }

    private inner class Fixture : AutoCloseable {
        val room: PasswordDatabase
        val model: LocalKeePassViewModel
        init {
            compose.awaitVaultPortraitHost()
            runBlocking {
                assertTrue(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
                SessionManager.markUnlocked()
            }
            room = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
            model = LocalKeePassViewModel(context.applicationContext as Application,
                room.localKeePassDatabaseDao(), SecurityManager(context))
            compose.setContent { MonicaTheme { KeepassWebDavBrowserBottomSheet(model, onDismiss = {}) } }
        }
        fun browse(server: Server) {
            fill(R.string.webdav_server_url, server.url)
            connect()
            connected()
            compose.onNodeWithText("Projects").performScrollTo().performClick()
            waitFor("Old.kdbx")
        }
        override fun close() {
            assertTrue(runBlocking { room.localKeePassDatabaseDao().getAllDatabases().first().isEmpty() })
            runBlocking { model.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
            room.close()
        }
    }

    private class HeldResponse(val matches: (RecordedRequest) -> Boolean, val fail: Boolean = false) {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val returned = CountDownLatch(1)
        private val claimed = AtomicBoolean(false)
        fun claim(request: RecordedRequest) = matches(request) && claimed.compareAndSet(false, true)
    }

    private class Server : AutoCloseable {
        val requests = ConcurrentLinkedQueue<Pair<String?, String?>>()
        @Volatile var held: HeldResponse? = null
        private val server = MockWebServer()
        val url get() = server.url("/").toString()
        init {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    requests += request.method to request.path
                    val gate = held?.takeIf { it.claim(request) }
                    if (gate != null) {
                        gate.started.countDown()
                        check(gate.release.await(15, TimeUnit.SECONDS)) { "Test did not release held response" }
                        gate.returned.countDown()
                        if (gate.fail) return MockResponse().setResponseCode(500)
                    }
                    if (request.method == "MKCOL") return MockResponse().setResponseCode(201)
                    if (request.path.orEmpty().contains("AuditOnly")) return MockResponse().setResponseCode(404)
                    if (request.method == "HEAD") return MockResponse().setResponseCode(200)
                    if (request.method != "PROPFIND") return MockResponse().setResponseCode(405)
                    fun resource(path: String, name: String, folder: Boolean) = """
                        <d:response><d:href>$path</d:href><d:propstat><d:prop>
                        <d:displayname>$name</d:displayname><d:resourcetype>${if (folder) "<d:collection/>" else ""}</d:resourcetype>
                        <d:getcontentlength>0</d:getcontentlength><d:getetag>&quot;synthetic&quot;</d:getetag>
                        </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                    """.trimIndent()
                    val content = if (request.path.orEmpty().contains("Projects"))
                        resource("/Projects/", "Projects", true) + resource("/Projects/Old.kdbx", "Old.kdbx", false)
                    else resource("/", "", true) + resource("/Projects/", "Projects", true)
                    return MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                        .setBody("<?xml version=\"1.0\"?><d:multistatus xmlns:d=\"DAV:\">$content</d:multistatus>")
                }
            }
            server.start()
        }
        override fun close() { held?.release?.countDown(); server.close() }
    }

    @Test fun endpointEditRevokesStaleActionsAndReconnectsAtRoot() {
        Server().use { old -> Server().use { next -> Fixture().use { fixture ->
            fixture.browse(old)
            val staleFolder = captureClick(folderButton())
            val staleFile = captureClick(compose.onNodeWithText("Old.kdbx"))
            val staleCreate = captureClick(compose.onNode(hasClickAction() and hasText(label(R.string.keepass_webdav_create_action))))
            expandCredentials()
            val edit = captureUrlEdit()
            // Deliver queued clicks in the same UI turn, before Compose detaches the old nodes.
            compose.runOnIdle { edit(AnnotatedString(next.url)); staleFolder(); staleFile(); staleCreate() }
            assertRevoked()
            confirmations().assertCountEquals(0)
            assertTrue(next.requests.isEmpty())
            connect()
            connected()
            confirmations().assertCountEquals(0)
            folderButton().performScrollTo().performClick()
            field(R.string.folder_name_label).performTextReplacement("AuditOnly")
            folderSubmit().performClick()
            compose.waitUntil(10_000) { next.requests.any { it.first == "MKCOL" } }
            compose.waitUntil(10_000) { confirmations().fetchSemanticsNodes().isEmpty() }
            assertEquals(listOf("/AuditOnly"), next.requests.filter { it.first == "MKCOL" }.map { it.second })
            assertTrue(next.requests.none { it.second.orEmpty().contains("Projects") })
            assertTrue(old.requests.all { it.first in listOf("HEAD", "PROPFIND") })
        } } }
    }

    private fun credentialEdit(id: Int) {
        Server().use { server -> Fixture().use { fixture ->
            fixture.browse(server)
            expandCredentials()
            val before = server.requests.size
            fill(id, "synthetic-changed")
            assertRevoked()
            assertEquals(before, server.requests.size)
            connect()
            connected()
            compose.onNodeWithText("Old.kdbx").assertDoesNotExist()
            assertTrue(server.requests.drop(before).all { it.second == "/" })
        } }
    }
    @Test fun usernameEditRequiresRootReconnect() = credentialEdit(R.string.webdav_username_optional)
    @Test fun passwordEditRequiresRootReconnect() = credentialEdit(R.string.webdav_password_optional)

    @Test fun changingCredentialsBackDoesNotRestoreOldConnection() {
        Server().use { server -> Fixture().use { fixture ->
            fixture.browse(server)
            expandCredentials()
            fill(R.string.webdav_server_url, "https://invalid.example/")
            fill(R.string.webdav_server_url, server.url)
            assertRevoked()
        } }
    }

    @Test fun lateConnectionFailureCannotOverwriteReconnectionWithSameCredentials() {
        Server().use { server -> Fixture().use {
            val gate = HeldResponse({ true }, fail = true)
            server.held = gate
            fill(R.string.webdav_server_url, server.url)
            connect()
            assertTrue(gate.started.await(5, TimeUnit.SECONDS))
            fill(R.string.webdav_server_url, "https://invalid.example/")
            fill(R.string.webdav_server_url, server.url)
            assertRevoked()
            connect()
            connected()
            gate.release.countDown()
            assertTrue(gate.returned.await(5, TimeUnit.SECONDS))
            // Subsequent navigation also verifies the new connection remains usable.
            compose.onNodeWithText("Projects").performScrollTo().performClick()
            waitFor("Old.kdbx")
            compose.onNodeWithText(label(R.string.keepass_webdav_status_connected)).assertExists()
        } }
    }

    @Test fun lateDirectoryListingCannotRestoreOldPathAfterEndpointEdit() {
        Server().use { old -> Server().use { next -> Fixture().use {
            fill(R.string.webdav_server_url, old.url)
            connect(); connected()
            expandCredentials()
            val edit = captureUrlEdit()
            val gate = HeldResponse({ it.path.orEmpty().contains("Projects") })
            old.held = gate
            compose.onNodeWithText("Projects").performScrollTo().performClick()
            assertTrue(gate.started.await(5, TimeUnit.SECONDS))
            compose.runOnIdle { edit(AnnotatedString(next.url)) }
            assertRevoked()
            connect(); connected()
            gate.release.countDown()
            assertTrue(gate.returned.await(5, TimeUnit.SECONDS))
            compose.onNodeWithContentDescription(label(R.string.refresh)).performScrollTo().performClick()
            compose.waitUntil(10_000) { isEnabled().matches(folderButton().fetchSemanticsNode()) }
            compose.onNodeWithText("Old.kdbx").assertDoesNotExist()
            assertTrue(next.requests.all { it.second == "/" })
        } } }
    }

    @Test fun inFlightFolderCreationStaysOnOriginalServerAndCannotPublishAfterEdit() {
        Server().use { old -> Server().use { next -> Fixture().use { fixture ->
            fixture.browse(old)
            expandCredentials()
            val edit = captureUrlEdit()
            val gate = HeldResponse({ it.method == "MKCOL" })
            old.held = gate
            folderButton().performScrollTo().performClick()
            field(R.string.folder_name_label).performTextReplacement("AuditOnly")
            val staleSubmit = captureClick(folderSubmit())
            folderSubmit().performClick()
            assertTrue(gate.started.await(5, TimeUnit.SECONDS))
            compose.runOnIdle { edit(AnnotatedString(next.url)); staleSubmit() }
            assertRevoked()
            assertTrue(next.requests.isEmpty())
            connect(); connected()
            gate.release.countDown()
            assertTrue(gate.returned.await(5, TimeUnit.SECONDS))
            compose.onNodeWithContentDescription(label(R.string.refresh)).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Old.kdbx").assertDoesNotExist()
            assertEquals(listOf("/Projects/AuditOnly"), old.requests.filter { it.first == "MKCOL" }.map { it.second })
            assertTrue(next.requests.all { it.first in listOf("HEAD", "PROPFIND") && it.second == "/" })
        } } }
    }

    private fun staleDatabaseSubmit(create: Boolean) {
        Server().use { old -> Server().use { next -> Fixture().use { fixture ->
            fixture.browse(old)
            expandCredentials()
            val edit = captureUrlEdit()
            if (create) {
                compose.onNode(hasClickAction() and hasText(label(R.string.keepass_webdav_create_action))).performClick()
                fill(R.string.keepass_webdav_create_name_label, "Synthetic")
                fill(R.string.database_password, "synthetic-password")
                fill(R.string.confirm_password, "synthetic-password")
            } else {
                compose.onNodeWithText("Old.kdbx").performScrollTo().performClick()
                fill(R.string.keepass_webdav_database_password, "synthetic-password")
            }
            val submit = compose.onNode(hasClickAction() and hasText(label(if (create)
                R.string.keepass_webdav_create_confirm else R.string.keepass_webdav_confirm_attach)) and hasAnyAncestor(isDialog()))
            submit.assertIsEnabled()
            val staleSubmit = captureClick(submit)
            compose.runOnIdle { edit(AnnotatedString(next.url)); staleSubmit() }
            assertRevoked()
            assertTrue(next.requests.isEmpty())
            connect(); connected()
            compose.waitForIdle()
            assertTrue(old.requests.all { it.first in listOf("HEAD", "PROPFIND") })
            assertTrue(next.requests.all { it.first in listOf("HEAD", "PROPFIND") && it.second == "/" })
            compose.onNodeWithText(label(R.string.keepass_webdav_status_connected)).assertExists()
        } } }
    }
    @Test fun staleAttachConfirmationCannotUseEditedConnection() = staleDatabaseSubmit(create = false)
    @Test fun staleDatabaseCreationConfirmationCannotUseEditedConnection() = staleDatabaseSubmit(create = true)

    @Test fun dismissedPendingConnectionCannotPublishOrBrowse() {
        Server().use { server -> Fixture().use {
            val gate = HeldResponse({ true })
            server.held = gate
            fill(R.string.webdav_server_url, server.url)
            connect()
            assertTrue(gate.started.await(5, TimeUnit.SECONDS))
            compose.onNode(hasClickAction() and hasText(label(R.string.cancel))).performClick()
            assertRevoked()
            gate.release.countDown()
            assertTrue(gate.returned.await(5, TimeUnit.SECONDS))
            compose.waitForIdle()
            assertRevoked()
            assertEquals(1, server.requests.size)
        } }
    }
}

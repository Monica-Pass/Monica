package takagi.ru.monica.ui.screens

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.net.InetAddress
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.Credentials
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.repository.Mdbx2RealWebDavInstrumentedTest
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.WebDavHelper
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.MdbxViewModel

class BackupWebDavConnectionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun createMdbx() = exercise(keepass = false, create = true)
    @Test fun openMdbx() = exercise(keepass = false, create = false)
    @Test fun createKeePass() = exercise(keepass = true, create = true)
    @Test fun openKeePass() = exercise(keepass = true, create = false)

    private fun exercise(keepass: Boolean, create: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName != "takagi.ru.monica" &&
            InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
        compose.awaitVaultPortraitHost()
        val security = (runBlocking { SecureStorageStartup.prepareWithRetry(context) } as SecureStartupResult.Ready).manager
        val helper = WebDavHelper(context)
        check(!helper.isConfigured() && !helper.isAutoBackupEnabled())
        val app = context.applicationContext as Application
        val room = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val model: androidx.lifecycle.ViewModel = if (keepass) LocalKeePassViewModel(app, room.localKeePassDatabaseDao(), security)
        else MdbxViewModel(app, room.localMdbxDatabaseDao(), room.mdbxRemoteSourceDao(), room.passwordEntryDao(),
            room.secureItemDao(), room.passkeyDao(), room.attachmentDao(), room.customFieldDao(), security, backgroundOnly = true)
        val server = MockWebServer()
        val account = "backup-account"
        val secret = UUID.randomUUID().toString()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.getHeader("Authorization") != Credentials.basic(account, secret)) {
                    return MockResponse().setResponseCode(401)
                }
                if (request.path?.trimEnd('/') != "/dav") return MockResponse().setResponseCode(404)
                if (request.method == "HEAD") return MockResponse().setResponseCode(200)
                if (request.method != "PROPFIND") return MockResponse().setResponseCode(405)
                fun row(path: String, type: String) = """
                    <d:response><d:href>/dav/$path</d:href><d:propstat><d:prop>
                    <d:displayname>$path</d:displayname><d:resourcetype>$type</d:resourcetype>
                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                """
                val files = row("", "<d:collection/>") + row("sample.kdbx", "") + row("sample.mdbx", "")
                return MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                    .setBody("""<d:multistatus xmlns:d="DAV:">$files</d:multistatus>""")
            }
        }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        val url = "http://127.0.0.1:${server.port}/dav/"
        val restore = Mdbx2RealWebDavInstrumentedTest().configureLoopbackHttpFixture(context, url, UUID.randomUUID().toString())
        fun label(id: Int) = compose.activity.getString(id)
        fun waitFor(text: String) = compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        val toggle = label(R.string.webdav_reuse_backup)
        val address = label(if (keepass) R.string.webdav_server_url else R.string.mdbx_webdav_url)
        val field = compose.onNode(hasSetTextAction() and hasText(address))
        val manualUrl = "https://manual.example.invalid/"
        try {
            SessionManager.markUnlocked()
            helper.configure(url, account, secret, useSubfolder = true, folderName = "backups-only")
            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                    MonicaTheme {
                        when (model) {
                            is LocalKeePassViewModel -> KeepassWebDavBrowserBottomSheet(model, create) {}
                            is MdbxViewModel -> if (create) MdbxWebDavCreateScreen(model) {} else MdbxWebDavOpenScreen(model) {}
                        }
                    }
                }
            }
            waitFor(toggle)
            field.performScrollTo().performTextReplacement(manualUrl)
            compose.onNodeWithText(toggle).assertIsOff().performScrollTo().performClick()
            waitFor(account)
            field.assertDoesNotExist()
            compose.onNodeWithText(secret, substring = true).assertDoesNotExist()
            assertEquals(0, server.requestCount)
            val test = label(if (keepass) R.string.webdav_test_connection else R.string.mdbx_test_connection)
            val connect = compose.onNode(hasClickAction() and hasText(test))
            if (!keepass) connect.performScrollTo()
            connect.performClick()
            if (keepass && create) {
                waitFor(label(R.string.keepass_webdav_create_title))
                compose.onNode(hasText(label(R.string.cancel)) and hasClickAction()).performClick()
            }
            val sample = if (keepass) "sample.kdbx" else "sample.mdbx"
            if (!create) waitFor(sample)
            if (keepass) {
                waitFor(label(R.string.keepass_webdav_status_connected))
                compose.onNodeWithText(label(R.string.keepass_webdav_status_title)).performScrollTo().performClick()
            } else waitFor(label(R.string.mdbx_connection_success))
            assertTrue(server.requestCount > 0)
            compose.onNodeWithText(toggle).assertIsOn().performScrollTo().performClick()
            field.assertTextContains(manualUrl)
            compose.onNodeWithText(sample).assertDoesNotExist()
            compose.onNodeWithText(toggle).performScrollTo().performClick()
            waitFor(account)
            compose.runOnIdle { SessionManager.markLocked() }
            compose.onNodeWithText(account).assertDoesNotExist()
            compose.onNodeWithText(toggle).assertDoesNotExist()
            compose.runOnIdle { SessionManager.markUnlocked() }
            val saved = WebDavHelper(context)
            assertEquals("backups-only", saved.getCurrentConfig()?.subfolderName)
            assertTrue(saved.getCurrentPasswordForEdit() == secret)
            assertTrue(!WebDavHelper.savedServerAddress(context).isNullOrBlank())
            waitFor(toggle)
            compose.onNodeWithText(toggle).assertIsOff()
        } finally {
            SessionManager.markLocked()
            runBlocking { model.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
            helper.clearConfig()
            restore()
            server.close()
            room.close()
        }
    }
}

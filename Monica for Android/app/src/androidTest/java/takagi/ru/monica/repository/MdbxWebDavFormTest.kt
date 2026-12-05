package takagi.ru.monica.repository

import android.app.Application
import android.os.Process
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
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
import takagi.ru.monica.localization.LocaleTestActivity
import takagi.ru.monica.security.*
import takagi.ru.monica.ui.screens.MdbxWebDavCreateScreen
import takagi.ru.monica.ui.screens.MdbxWebDavOpenScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.WebDavHelper
import takagi.ru.monica.viewmodel.MdbxViewModel

class MdbxWebDavFormTest {
    @get:Rule val compose = createAndroidComposeRule<LocaleTestActivity>()
    @Test fun testingCreateConnectionDoesNotChangeBackups() = exercise(create = true)
    @Test fun openingListsErrorsAndRetriesWithoutChangingBackups() = exercise(create = false)

    private fun exercise(create: Boolean) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val uid = Process.myUid() / 100000
        assumeTrue(uid > 0 && InstrumentationRegistry.getArguments().getString("autofillBatchUser") == uid.toString())
        val security = (runBlocking { SecureStorageStartup.prepareForEntry(ctx) } as SecureStartupResult.Ready).manager
        val fixturePassword = "Batch328-synthetic-master!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(fixturePassword))
        check(security.unlockVaultWithPassword(fixturePassword))
        SessionManager.attachAppContext(ctx); SessionManager.markUnlocked()
        val room = PasswordDatabase.getDatabase(ctx)
        val vm = MdbxViewModel(ctx.applicationContext as Application, room.localMdbxDatabaseDao(), room.mdbxRemoteSourceDao(),
            room.passwordEntryDao(), room.secureItemDao(), room.passkeyDao(), room.attachmentDao(), room.customFieldDao(), security, backgroundOnly = true)
        val helper = WebDavHelper(ctx)
        check(!helper.isConfigured() && !helper.isAutoBackupEnabled())
        val backupUrl = "https://backup-a.example.invalid/dav"
        val methods = ConcurrentLinkedQueue<String>()
        val denyList = AtomicBoolean(true)
        try {
            MockWebServer().use { server ->
                server.dispatcher = object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        methods.add(request.method.orEmpty())
                        if (request.method != "PROPFIND") return MockResponse().setResponseCode(405)
                        val listing = request.getHeader("Depth") == "1"
                        if (listing && denyList.get()) return MockResponse().setResponseCode(403)
                        fun resource(path: String, type: String) =
                            """<d:response><d:href>$path</d:href><d:propstat><d:prop><d:resourcetype>$type</d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"""
                        val rows = resource("/dav/", "<d:collection/>") + if (listing) resource("/dav/sample.mdbx", "") else ""
                        return MockResponse().setResponseCode(207).setHeader("Content-Type", "application/xml")
                            .setBody("""<d:multistatus xmlns:d="DAV:">$rows</d:multistatus>""")
                    }
                }
                val endpoint = server.url("/dav/").newBuilder().host("127.0.0.1").build().toString()
                val restore = Mdbx2RealWebDavInstrumentedTest().configureLoopbackHttpFixture(ctx, endpoint, UUID.randomUUID().toString())
                try {
                    helper.configure(backupUrl, "backup-account", "backup-secret")
                    check(runBlocking { SecureStorageStartup.prepareForEntry(compose.activity) } is SecureStartupResult.Ready)
                    val open = mutableStateOf(true)
                    compose.setContent { MonicaTheme { if (open.value) {
                        if (create) MdbxWebDavCreateScreen(vm) { open.value = false } else MdbxWebDavOpenScreen(vm) { open.value = false }
                    } } }
                    fun input(id: Int, value: String) = compose.onNode(hasSetTextAction() and hasText(ctx.getString(id)))
                        .performScrollTo().performTextReplacement(value)
                    fun waitText(id: Int) = compose.waitUntil(10_000) {
                        compose.onAllNodesWithText(ctx.getString(id)).fetchSemanticsNodes().isNotEmpty()
                    }
                    compose.onNodeWithText("backup-account").assertDoesNotExist()
                    input(R.string.mdbx_webdav_url, endpoint)
                    input(R.string.mdbx_webdav_username, "vault-account")
                    input(R.string.mdbx_webdav_password, "vault-secret")
                    compose.onNodeWithText(ctx.getString(R.string.mdbx_test_connection)).performScrollTo().performClick()
                    waitText(R.string.mdbx_connection_success)
                    if (!create) {
                        waitText(R.string.webdav_error_auth_failed)
                        compose.onNodeWithText(ctx.getString(R.string.mdbx_no_mdbx_files)).assertDoesNotExist()
                        denyList.set(false)
                        compose.onNodeWithContentDescription(ctx.getString(R.string.mdbx_webdav_refresh)).performScrollTo().performClick()
                        compose.waitUntil(10_000) { compose.onAllNodesWithText("sample.mdbx").fetchSemanticsNodes().isNotEmpty() }
                        compose.onNodeWithText("dav").assertDoesNotExist()
                        compose.onNodeWithText("sample.mdbx").performClick()
                        compose.onNode(hasSetTextAction() and hasText(ctx.getString(R.string.mdbx_master_password))).assertExists()
                        compose.onNode(hasSetTextAction() and hasText(ctx.getString(R.string.mdbx_confirm_password))).assertDoesNotExist()
                    }
                    compose.onNodeWithContentDescription(ctx.getString(R.string.back)).performClick()
                    compose.runOnIdle { assertFalse(open.value) }
                    val actual = WebDavHelper(ctx)
                    assertEquals(backupUrl, actual.getCurrentConfig()!!.serverUrl.trimEnd('/'))
                    assertEquals("backup-account", actual.getCurrentConfig()!!.username)
                    assertEquals("backup-secret", actual.getCurrentPasswordForEdit())
                    assertTrue(methods.isNotEmpty() && methods.all { it == "PROPFIND" })
                } finally { restore() }
            }
        } finally { vm.viewModelScope.cancel(); helper.clearConfig(); SessionManager.markLocked() }
    }
}

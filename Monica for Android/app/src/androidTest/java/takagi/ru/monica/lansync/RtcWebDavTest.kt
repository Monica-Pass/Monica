package takagi.ru.monica.lansync

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.RtcOptions
import takagi.ru.monica.utils.WebDavHelper
import java.util.concurrent.atomic.AtomicReference

class RtcWebDavTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = ui.activity.getString(id)

    @Test fun pickSavedLoginAndResolveOnlyItsCurrentCredentials() {
        Assume.assumeTrue(context.packageName in setOf("takagi.ru.monica.identitymain334.m3e",
            "takagi.ru.monica.fdroid.rustlab010212.pickertest") &&
            InstrumentationRegistry.getArguments().getString("identityTaskPackage") == "true")
        val security = SecurityManager(context)
        SessionManager.attachAppContext(context)
        SessionManager.markUnlocked()
        val db = PasswordDatabase.getDatabase(context)
        val backup = WebDavHelper(context)
        check(!backup.isConfigured())
        val keep = db.keepassRemoteSourceDao()
        val native = db.mdbxRemoteSourceDao()
        val source = MdbxRemoteSource(displayName = "Fixture", remotePath = "/private.mdbx", baseUrl = "https://native.example.test/dav",
            usernameEncrypted = security.encryptData("fixture-user"), passwordEncrypted = security.encryptData("fixture-pass"))
        val k = runBlocking { keep.insertSource(KeepassRemoteSource(providerType = KeePassRemoteProviderType.WEBDAV,
            displayName = "Fixture", remotePath = "/private.kdbx", baseUrl = "https://keep.example.test/dav",
            usernameEncrypted = security.encryptData("other-user"), passwordEncrypted = security.encryptData("other-pass"))) }
        val m = runBlocking { native.insertSource(source) }
        val kd = runBlocking { db.localKeePassDatabaseDao().insertDatabase(LocalKeePassDatabase(name = "Keys", filePath = "/private.kdbx",
            sourceType = KeePassDatabaseSourceType.REMOTE_WEBDAV, sourceId = k)) }
        val md = runBlocking { db.localMdbxDatabaseDao().insertDatabase(LocalMdbxDatabase(name = "Vault", filePath = "/private.mdbx", sourceId = m)) }
        try {
            backup.configure("https://backup.example.test/dav", "backup-user", "backup-pass")
            val saved = AtomicReference<RtcSettings>()
            val store = DeviceSyncPreferenceStore(context, security, "rtc-dav-test")
            ui.setContent { MaterialTheme {
                RtcOptions(RtcSettings(), {}) { config ->
                    withContext(Dispatchers.IO) {
                        RustLanSync.request(JSONObject().put("operation", "rtc_validate").put("rtc", config.transport(context)))
                        store.save(DeviceSyncPreferences().apply { rtc = config })
                        saved.set(store.load().rtc)
                        true
                    }
                }
            } }
            ui.onNodeWithText(text(R.string.rtc_dav)).performClick()
            ui.onNodeWithText(text(R.string.rtc_dav_connection)).performScrollTo().performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("native.example.test", substring = true).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("backup.example.test", substring = true).assertExists()
            ui.onNodeWithText("keep.example.test", substring = true).assertExists()
            ui.onNodeWithText("fixture-pass", substring = true).assertDoesNotExist()
            ui.onNodeWithText("native.example.test", substring = true).performScrollTo().performClick()
            ui.onNodeWithText(text(R.string.webdav_server_url)).assertDoesNotExist()
            ui.onNodeWithText(text(R.string.rtc_enable_save)).performClick()
            ui.waitUntil(10000) { saved.get() != null }
            val config = saved.get()
            assertTrue(config.selectedDav.startsWith("MDBX:"))
            assertTrue(config.endpoint.isEmpty() && config.username.isEmpty() && config.password.isEmpty())
            runBlocking {
                val login = config.transport(context)
                assertEquals(source.baseUrl, login.getString("endpoint"))
                assertEquals("fixture-pass", login.getString("password"))
                val keepKey = RtcWebDav.choices(context).single { it.host == "keep.example.test" }.key
                assertEquals("other-pass", config.selectDav(keepKey).transport(context).getString("password"))
                val old = RtcSettings.from(JSONObject().put("mode", "dav").put("use_backup", true))
                assertEquals("backup-user", old.transport(context).getString("username"))
                native.updateSource(source.copy(id = m, passwordEncrypted = security.encryptData("rotated")))
                assertEquals("rotated", config.transport(context).getString("password"))
                SessionManager.markLocked()
                assertTrue(runCatching { config.transport(context) }.exceptionOrNull() is LanSyncException)
                SessionManager.markUnlocked()
                db.localMdbxDatabaseDao().deleteDatabaseById(md)
                assertTrue(runCatching { config.transport(context) }.exceptionOrNull() is LanSyncException)
                assertFalse(RtcWebDav.choices(context).any { it.key == config.selectedDav })
            }
        } finally {
            runBlocking {
                db.localKeePassDatabaseDao().deleteDatabaseById(kd)
                db.localMdbxDatabaseDao().deleteDatabaseById(md)
                keep.deleteSourceById(k); native.deleteSourceById(m)
            }
            backup.clearConfig()
            context.deleteSharedPreferences("rtc-dav-test")
            SessionManager.markLocked()
        }
    }
}

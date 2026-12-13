package takagi.ru.monica.backup

import androidx.test.platform.app.InstrumentationRegistry
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import takagi.ru.monica.ui.screens.awaitVaultPortraitHost
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.*

class GoogleDriveBackupInstrumentedTest {
    @get:org.junit.Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @org.junit.Before fun foregroundHost() {
        compose.awaitVaultPortraitHost()
        compose.waitUntil(5_000) { FolderBackupRunner.foreground }
    }

    @Test fun presetsAreAccountScopedAndConcurrentWritesDiscardOnlyUnstableCaptures() = runBlocking(Dispatchers.IO) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        check(context.packageName.endsWith(".localedebug") && args.getString("isolatedPackage") == context.packageName)
        val master = checkNotNull(args.getString("syntheticMasterPassword"))
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) assertTrue(security.setMasterPassword(master))
        assertTrue(security.unlockVaultWithPassword(master)); SessionManager.markUnlocked()
        val account = "${java.util.UUID.randomUUID()}@example.invalid"
        val settings = GoogleBackupSettings(context)
        val dao = PasswordDatabase.getDatabase(context).categoryDao()
        val files = mutableListOf<File>()
        val categories = mutableListOf<Category>()
        try {
            settings.setPassword(account, "  synthetic preset  ")
            assertEquals("  synthetic preset  ", GoogleBackupSettings(context).password(account))
            assertNull(settings.password("other-$account"))
            settings.setPassword(account, "replacement")
            assertEquals("replacement", settings.password(account))
            settings.setPassword(account, null)
            assertNull(settings.password(account))
            val helper = GoogleDriveBackup(context, GoogleBackupLocation(account, "folder", "/"))
            suspend fun capture(change: Boolean): Pair<File, Int> {
                if (change) {
                    val row = Category(name = java.util.UUID.randomUUID().toString())
                    categories += row.copy(id = dao.insert(row))
                }
                val file = File.createTempFile("capture", ".tmp", context.cacheDir)
                files += file
                return file to files.size
            }
            val prefs = BackupPreferences(includeAuthenticators = false)
            val accepted = helper.stableArchive(prefs, {}) { capture(files.isEmpty()) }
            assertEquals(2, accepted.second); assertFalse(files.first().exists()); assertTrue(accepted.first.exists())
            val failure = runCatching { helper.stableArchive(prefs, {}) { capture(true) } }.exceptionOrNull()
            assertEquals(context.getString(takagi.ru.monica.R.string.google_drive_backup_local_changed), failure?.message)
            assertEquals(4, files.size); assertTrue(files.drop(2).none { it.exists() })
            var active = true
            val canceled = runCatching {
                helper.stableArchive(prefs, { if (!active) throw kotlinx.coroutines.CancellationException() }) {
                    active = false; capture(false)
                }
            }
            assertTrue(canceled.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertEquals(5, files.size); assertFalse(files.last().exists())
            val external = PasswordDatabase.getDatabase(context).localKeePassDatabaseDao()
            var externalId: Long? = null
            try {
                val result = helper.stableArchive(prefs, {}) {
                    check(externalId == null)
                    externalId = external.insertDatabase(LocalKeePassDatabase(name = "unselected", filePath = "fixture.kdbx"))
                    capture(false)
                }
                assertEquals(6, result.second)
            } finally { externalId?.let { external.deleteDatabaseById(it) } }
        } finally {
            files.forEach { it.delete() }
            categories.forEach { dao.delete(it) }
            settings.setPassword(account, null)
            SessionManager.markLocked()
        }
    }

    @Test fun encryptedArchiveRestoresFromPinnedIdAndRefusesSwitchedAccountAndCorruptContent() = runBlocking(Dispatchers.IO) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        check(context.packageName.endsWith(".localedebug") && args.getString("isolatedPackage") == context.packageName)
        val master = checkNotNull(args.getString("syntheticMasterPassword"))
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) assertTrue(security.setMasterPassword(master))
        assertTrue(security.unlockVaultWithPassword(master)); SessionManager.markUnlocked()
        val account = "owner@example.invalid"
        val location = GoogleBackupLocation(account, "stable-folder-id", "/A")
        val settings = GoogleBackupSettings(context)
        val previous = settings.read()
        val secret = "Synthetic independent backup password"
        val codec = WebDavHelper(context)
        val prefs = BackupPreferences(includeAuthenticators = false, includeNotes = false, includeBankCards = false,
            includeDocuments = false, includePasskeys = false, includeGeneratorHistory = false, includeTrash = false,
            includeTrashAndHistory = false, includeImages = false, includeLocalKeePass = false)
        val fixtureTitle = "synthetic-gdrive-archive"
        var artifact: File? = null
        try {
            settings.save(location)
            val (archive, report) = codec.createBackupZip(listOf(PasswordEntry(title = fixtureTitle, username = "example",
                password = "synthetic-secret", website = "https://example.invalid")), emptyList(), prefs,
                backupEncryptionPassword = secret).getOrThrow()
            artifact = archive
            assertTrue(report.success && EncryptionHelper.hasEncryptedFileHeader(archive))
            val bytes = archive.readBytes()
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val meta = JSONObject().put("id", "stable-file-id").put("name", "archive_permanent.enc.zip")
                .put("size", bytes.size.toString()).put("version", "1").put("sha256Checksum", hash)
                .put("appProperties", JSONObject().put("monicaKind", GoogleBackupIdentity.marker(hash)))
            MockWebServer().use { server ->
                val files = GoogleDriveFiles(account, AppLocaleStringResolver(context), { "synthetic-token" }, {}, server.url("/"))
                val helper = GoogleDriveBackup(context, location, files)
                fun json(obj: JSONObject) = MockResponse().setBody(obj.toString())
                fun listing(vararg entries: JSONObject) = json(JSONObject().put("files", JSONArray(entries.toList())))
                server.enqueue(listing()); server.enqueue(MockResponse().setBody("""{"ids":["stable-file-id"]}"""))
                server.enqueue(MockResponse().setHeader("Location", server.url("/upload/drive/session")))
                server.enqueue(json(meta)); server.enqueue(listing(meta))
                helper.publish(archive) {}
                repeat(3) { server.takeRequest() }
                assertArrayEquals(bytes, server.takeRequest().body.readByteArray()); server.takeRequest()
                server.enqueue(listing(meta, JSONObject().put("id", "unrelated").put("name", meta.getString("name"))))
                val record = helper.history().single(); assertEquals("stable-file-id", record.file.path)
                assertTrue(server.takeRequest().requestUrl!!.queryParameter("q")!!.contains("'stable-folder-id' in parents"))
                fun download(payload: ByteArray) {
                    server.enqueue(json(meta)); server.enqueue(MockResponse().setBody(Buffer().write(payload))); server.enqueue(json(meta))
                }
                val requests = server.requestCount
                assertTrue(helper.read(record, null, false, false).exceptionOrNull() is WebDavHelper.PasswordRequiredException)
                settings.save(location.copy(account = "another@example.invalid"))
                assertTrue(helper.read(record, secret, false, false).isFailure)
                assertEquals(requests, server.requestCount); settings.save(location)
                download(bytes)
                val restored = helper.read(record, secret, false, false).getOrThrow()
                try { assertEquals("synthetic-secret", restored.content.passwords.single { it.title == fixtureTitle }.password) }
                finally { restored.content.portableAttachments.close() }
                download(bytes)
                assertTrue(helper.read(record, "wrong password", false, false).isFailure)
                download(bytes.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() })
                assertTrue(helper.read(record, secret, false, false).isFailure)
            }
        } finally {
            artifact?.delete()
            if (previous == null) security.removeProtectedString("gdrive_backup_location_v1") else settings.save(previous)
            SessionManager.markLocked()
        }
    }
}

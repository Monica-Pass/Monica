package takagi.ru.monica.backup

import androidx.test.platform.app.InstrumentationRegistry
import androidx.activity.ComponentActivity
import android.os.SystemClock.elapsedRealtime
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import takagi.ru.monica.ui.screens.GoogleBackupContent
import takagi.ru.monica.R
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
import takagi.ru.monica.attachments.executor.LocalAttachmentExecutor
import takagi.ru.monica.attachments.model.AttachmentOwner
import takagi.ru.monica.attachments.storage.AttachmentKeyVault
import takagi.ru.monica.attachments.storage.AttachmentStorage
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.*

class GoogleDriveBackupInstrumentedTest {
    private val authenticators = BackupPreferences(includePasswords = false, includeNotes = false,
        includeBankCards = false, includeDocuments = false, includePasskeys = false,
        includeGeneratorHistory = false, includeTrash = false, includeTrashAndHistory = false, includeImages = false)

    private fun unlockFixture(): android.content.Context {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val args = InstrumentationRegistry.getArguments()
        check(context.packageName.endsWith(".localedebug") && args.getString("isolatedPackage") == context.packageName)
        val master = checkNotNull(args.getString("syntheticMasterPassword"))
        val security = SecurityManager(context)
        if (!security.isMasterPasswordSet()) assertTrue(security.setMasterPassword(master))
        assertTrue(security.unlockVaultWithPassword(master))
        SessionManager.markUnlocked()
        return context
    }

    @Test fun automaticBackupRechecksThePlanAndKeepsConcurrentChangesPending() = runBlocking(Dispatchers.IO) {
        val context = unlockFixture()
        val settings = GoogleBackupSettings(context)
        val account = "${java.util.UUID.randomUUID()}@example.invalid"
        val location = GoogleBackupLocation(account, "fixture-folder", "/test")
        val prefs = context.getSharedPreferences("google_drive_schedule", android.content.Context.MODE_PRIVATE)
        val previous = settings.read()
        check(!GoogleBackupScheduler.enabled(context))
        try {
            assertTrue(takagi.ru.monica.security.SecureStorageStartup.prepareForEntry(context) is
                takagi.ru.monica.security.SecureStartupResult.Ready)
            settings.save(location)
            val requested = GoogleBackupPlan(options = authenticators, automatic = true)
            assertTrue(runCatching { settings.configure(location, requested) }.isFailure)
            assertFalse(GoogleBackupScheduler.enabled(context))
            settings.setPassword(account, "synthetic independent password")
            val plan = settings.configure(location, requested)
            assertEquals(plan, GoogleBackupSettings(context).plan(account))
            val initial = GoogleBackupScheduler.revision(context)
            GoogleBackupScheduler.changed(context, setOf("password_entries", "custom_fields", "passkeys"))
            assertEquals(initial, GoogleBackupScheduler.revision(context))
            assertEquals(BackupPreferences(), settings.plan("other-$account").options)
            assertTrue(checkNotNull(GoogleBackupScheduler.dueDelay(context)) > 0)
            // Simulate elapsed quiet time without waiting for a real scheduled upload.
            check(prefs.edit().putLong("changed", 0).commit())
            val incomplete = BackupReport(false, ItemCounts(), ItemCounts(), emptyList(), emptyList(), dataComplete = false)
            val failure = runCatching {
                GoogleBackupScheduler.runIfDue(context, plan.id) { _, _ -> throw IncompleteBackupException(incomplete, "blocked") }
            }
            assertTrue(failure.exceptionOrNull() is IncompleteBackupException)
            assertEquals(plan.id, GoogleBackupScheduler.needsAttention.value)
            assertNull(GoogleBackupScheduler.dueDelay(context))
            assertFalse(prefs.contains("completed"))
            GoogleBackupScheduler.runIfDue(context, plan.id) { _, _ -> fail("same incomplete revision") }
            assertEquals(0L, GoogleBackupScheduler.dueDelay(context, System.currentTimeMillis() + FolderBackupPolicy.PERIOD_MS))
            GoogleBackupScheduler.changed(context, setOf("secure_items"))
            check(prefs.edit().putLong("changed", 0).commit())
            SessionManager.markLocked()
            GoogleBackupScheduler.runIfDue(context, plan.id) { _, _ -> fail("locked") }
            unlockFixture()
            var calls = 0
            GoogleBackupScheduler.runIfDue(context, plan.id) { target, actual ->
                assertEquals(location, target)
                assertEquals(plan, actual)
                val revision = GoogleBackupScheduler.revision(context)
                GoogleBackupScheduler.changed(context, setOf("secure_items"))
                GoogleBackupScheduler.completed(context, actual.id, revision)
                calls++
            }
            assertEquals(1, calls)
            assertNull(GoogleBackupScheduler.needsAttention.value)
            assertTrue(checkNotNull(GoogleBackupScheduler.dueDelay(context)) > FolderBackupPolicy.QUIET_MS)
            GoogleBackupScheduler.completed(context, plan.id, GoogleBackupScheduler.revision(context))
            assertNull(GoogleBackupScheduler.dueDelay(context))
            assertEquals(0L, GoogleBackupScheduler.dueDelay(context, System.currentTimeMillis() + FolderBackupPolicy.PERIOD_MS))
            settings.save(location.copy(folderId = "new-folder"))
            assertFalse(settings.plan(account).automatic)
            assertFalse(GoogleBackupScheduler.enabled(context))
            settings.save(location)
            val next = settings.configure(location, requested.copy(afterChanges = false))
            check(prefs.edit().putLong("changed", 0).commit())
            GoogleBackupScheduler.runIfDue(context, plan.id) { _, _ -> fail("obsolete plan") }
            val revision = GoogleBackupScheduler.revision(context)
            GoogleBackupScheduler.changed(context, setOf("secure_items"))
            assertEquals(revision, GoogleBackupScheduler.revision(context))
            settings.setPassword(account, null)
            assertFalse(GoogleBackupScheduler.enabled(context))
            GoogleBackupScheduler.runIfDue(context, next.id) { _, _ -> fail("password cleared") }
            settings.setPassword(account, "synthetic replacement")
            val empty = settings.configure(location, requested.copy(options = authenticators.copy(includeAuthenticators = false)))
            assertFalse(empty.automatic)
            assertFalse(GoogleBackupScheduler.enabled(context))
        } finally {
            settings.setPassword(account, null)
            val security = SecurityManager(context)
            security.removeProtectedString("gdrive_backup_plan_v1:$account")
            if (previous == null) security.removeProtectedString("gdrive_backup_location_v1") else settings.save(previous)
            SessionManager.markLocked()
        }
    }

    @Test fun selectedArchiveKeepsOnlyItsOwnersAndOnePortableCopy() = runBlocking(Dispatchers.IO) {
        val context = unlockFixture()
        val db = PasswordDatabase.getDatabase(context)
        val dao = db.secureItemDao()
        val passwords = PasswordRepository(db.passwordEntryDao())
        val items = SecureItemRepository(dao)
        val storage = AttachmentStorage(context)
        val writer = LocalAttachmentExecutor(context, storage, AttachmentKeyVault(SecurityManager(context)))
        val helper = GoogleDriveBackup(context, GoogleBackupLocation("test@example.invalid", "folder", "/"))
        val codec = WebDavHelper(context)
        val secret = "independent synthetic fixture"
        val archives = mutableListOf<File>()
        val paths = mutableListOf<String>()
        val ids = mutableListOf<Long>()
        try {
            val note = dao.insertItem(SecureItem(itemType = ItemType.NOTE, title = "unselected",
                itemData = """{"content":"synthetic"}""")).also { ids += it }
            val otp = dao.insertItem(SecureItem(itemType = ItemType.TOTP, title = "selected", notes = "kept",
                isArchived = true, itemData = """{"secret":"JBSWY3DPEHPK3PXP","digits":8,"period":45}""")).also { ids += it }
            suspend fun attach(owner: Long, data: ByteArray) {
                val file = writer.writeFromBytes(AttachmentOwner.secureItem(owner), "fixture.bin", "application/octet-stream", data)
                paths += checkNotNull(file.localPath)
                db.attachmentDao().insert(file)
            }
            attach(note, kotlin.random.Random(42).nextBytes(12 * 1024 * 1024))
            val (otpOnly, otpReport) = codec.createBackupZip(emptyList(), items.getAllLocalItems(), authenticators,
                restrictToSelection = true, allowBackupEncryption = false).getOrThrow()
            archives += otpOnly
            assertTrue(otpReport.dataComplete && otpOnly.length() < 64 * 1024)
            val expected = "selected payload".toByteArray()
            attach(otp, expected)
            val start = elapsedRealtime()
            val legacy = codec.createBackupZip(emptyList(), items.getAllLocalItems(), authenticators,
                backupEncryptionPassword = secret).getOrThrow().first.also { archives += it }
            val legacyDone = elapsedRealtime()
            suspend fun export(options: BackupPreferences): File {
                val (file, report) = helper.archive(passwords, items, options, secret) {}
                archives += file
                assertTrue(report.success && report.dataComplete && report.failedItems.isEmpty())
                return file
            }
            val full = export(BackupPreferences(includePasskeys = false))
            val fullDone = elapsedRealtime()
            val selected = export(authenticators)
            val selectedDone = elapsedRealtime()
            android.util.Log.i("DriveFixture", "pack ms legacy=${legacyDone-start} full=${fullDone-legacyDone} selected=${selectedDone-fullDone}")
            android.util.Log.i("DriveFixture", "bytes legacy=${legacy.length()} full=${full.length()} selected=${selected.length()}")
            assertTrue(legacy.length() > 23 * 1024 * 1024)
            assertTrue(full.length() in (12L * 1024 * 1024)..(13L * 1024 * 1024))
            assertTrue(selected.length() < 64 * 1024)
            val restored = codec.restoreFromBackupFile(selected, secret, restoreMonicaConfig = false).getOrThrow()
            restored.content.portableAttachments.use { plan ->
                assertFalse(restored.monicaConfigDetected)
                assertTrue(restored.content.attachments.isEmpty())
                val record = restored.content.secureItems.single()
                assertEquals("selected", record.title)
                assertEquals("kept", record.notes)
                assertEquals(8, JSONObject(record.itemData).getInt("digits"))
                assertEquals(45, JSONObject(record.itemData).getInt("period"))
                val entry = plan.entries.single()
                assertEquals(otp, entry.parentSecureItemId)
                assertArrayEquals(expected, plan.payloads.getValue(entry.payloadPath).readBytes())
            }
            val deleted = dao.insertItem(SecureItem(itemType = ItemType.NOTE, title = "in trash",
                isDeleted = true, deletedAt = java.util.Date(), itemData = """{"content":"deleted"}""")).also { ids += it }
            attach(deleted, expected)
            val trash = export(authenticators.copy(includeAuthenticators = false, includeTrashAndHistory = true))
            val content = codec.restoreFromBackupFile(trash, secret, restoreMonicaConfig = false).getOrThrow().content
            content.portableAttachments.use { plan ->
                assertTrue(content.secureItems.single().isDeleted)
                assertEquals(deleted, plan.entries.single().parentSecureItemId)
            }
        } finally {
            archives.forEach { it.delete() }
            ids.forEach { dao.deleteItemById(it) }
            paths.forEach { storage.delete(it) }
            SessionManager.markLocked()
        }
    }

    @get:org.junit.Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @org.junit.Before fun foregroundHost() {
        compose.awaitVaultPortraitHost()
        compose.waitUntil(5_000) { FolderBackupRunner.foreground }
    }

    @Test fun drivePageWaitsForConsentBeforeSendingPartialArchive() {
        val context = unlockFixture()
        val db = PasswordDatabase.getDatabase(context)
        val dao = db.passkeyDao()
        val account = "${java.util.UUID.randomUUID()}@example.invalid"
        val location = GoogleBackupLocation(account, "folder", "/test")
        val settings = GoogleBackupSettings(context)
        val previous = settings.read()
        val secret = "synthetic fixture backup password"
        val failed = PasskeyEntry(credentialId = java.util.UUID.randomUUID().toString(), rpId = "example.invalid",
            rpName = "Fixture", userId = "fixture", userName = "fixture", userDisplayName = "Example account",
            publicKey = "fixture", privateKeyAlias = "monica-passkey-key-ref-v1:missing-fixture")
        val passwords = PasswordRepository(db.passwordEntryDao())
        val items = SecureItemRepository(db.secureItemDao())
        val noteId = runBlocking { db.secureItemDao().insertItem(SecureItem(itemType = ItemType.NOTE,
            title = "recoverable", itemData = """{"content":"synthetic"}""")) }
        val payload = File.createTempFile("drive-retry-", ".enc.zip", context.cacheDir)
        try {
            runBlocking { dao.insert(failed) }
            settings.save(location)
            settings.setPassword(account, secret)
            settings.configure(location, GoogleBackupPlan(options = authenticators.copy(includeAuthenticators = false,
                includePasskeys = true, includeNotes = true)))
            MockWebServer().use { server ->
                server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                    override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                        if (request.requestUrl?.encodedPath == "/drive/v3/files/generateIds")
                            return MockResponse().setBody("""{"ids":["fixture"]}""")
                        if (request.method != "POST") return MockResponse().setResponseCode(400)
                        val body = request.body.clone()
                        val boundary = body.readUtf8LineStrict()
                        while (body.readUtf8LineStrict().isNotEmpty()) continue
                        val meta = JSONObject(body.readUtf8LineStrict())
                        check(body.readUtf8LineStrict() == boundary)
                        while (body.readUtf8LineStrict().isNotEmpty()) continue
                        val bytes = body.readByteArray(body.indexOf(okio.ByteString.of(*"\r\n$boundary--".toByteArray())))
                        payload.writeBytes(bytes)
                        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                        return MockResponse().setBody(meta.put("size", bytes.size.toString()).put("sha256Checksum", hash).toString())
                    }
                }
                val files = GoogleDriveFiles(account, AppLocaleStringResolver(context), { "synthetic" }, {}, server.url("/"))
                val drive = GoogleDriveBackup(context, location, files)
                compose.setContent {
                    takagi.ru.monica.ui.theme.MonicaTheme {
                        GoogleBackupContent(account, location, {}, false, null, {}, passwords, items, {}, drive,
                            loadHistory = { emptyList() })
                    }
                }
                compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("cloud_backup_primary") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("cloud_backup_primary").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("backup_skip_passkeys").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Example account").assertIsDisplayed()
                assertEquals(0, server.requestCount)
                File(context.filesDir, "drive-page-failure.png").outputStream().use {
                    compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                compose.onNodeWithTag("backup_skip_passkeys").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText(context.getString(R.string.passkey_partial_saved)).fetchSemanticsNodes().isNotEmpty() }
                assertEquals(2, server.requestCount)
                server.takeRequest()
                assertTrue(server.takeRequest().body.readUtf8().contains("_partial_permanent.enc.zip"))
                assertTrue(EncryptionHelper.hasEncryptedFileHeader(payload))
                val restored = runBlocking { WebDavHelper(context).restoreFromBackupFile(payload, secret,
                    overwrite = false, restoreMonicaConfig = false).getOrThrow() }
                restored.content.portableAttachments.use { assertEquals("recoverable", restored.content.secureItems.single().title) }
                compose.onNodeWithTag("backup_problem_close").performClick()
            }
        } finally {
            payload.delete()
            runBlocking {
                db.secureItemDao().deleteItemById(noteId)
                dao.getPasskeyById(failed.credentialId)?.let { dao.delete(it) }
            }
            settings.setPassword(account, null)
            SecurityManager(context).removeProtectedString("gdrive_backup_plan_v1:$account")
            if (previous == null) SecurityManager(context).removeProtectedString("gdrive_backup_location_v1") else settings.save(previous)
            SessionManager.markLocked()
        }
    }

    @Test fun manualRetryRechecksFailedKeysAndKeepsTheRestRecoverable() = runBlocking(Dispatchers.IO) {
        val context = unlockFixture()
        val db = PasswordDatabase.getDatabase(context)
        val dao = db.passkeyDao()
        val passwords = PasswordRepository(db.passwordEntryDao())
        val items = SecureItemRepository(db.secureItemDao())
        val location = GoogleBackupLocation("fixture@example.invalid", "folder", "/")
        val helper = GoogleDriveBackup(context, location)
        val secret = "independent synthetic fixture"
        val options = authenticators.copy(includePasskeys = true, includeAuthenticators = false)
        val key = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val material = java.util.Base64.getEncoder().encodeToString(key.private.encoded)
        val fixture = PasskeyEntry(credentialId = java.util.UUID.randomUUID().toString(), rpId = "example.invalid",
            rpName = "Fixture", userId = "fixture", userName = "fixture", userDisplayName = "Synthetic key",
            publicKey = "fixture", privateKeyAlias = "monica-passkey-key-ref-v1:missing-fixture")
        val healthy = fixture.copy(credentialId = java.util.UUID.randomUUID().toString(), privateKeyAlias = material)
        val files = mutableListOf<File>()
        val codec = WebDavHelper(context)
        try {
            dao.insertAll(listOf(fixture, healthy))
            val stored = checkNotNull(dao.getPasskeyById(fixture.credentialId))
            suspend fun archive(approved: List<FailedItem>) = helper.archive(passwords, items, options, secret, approved) {}
                .also { files += it.first }
            val failure = archive(emptyList()).second
            assertEquals(stored.id, failure.failedItems.single().id)
            assertTrue(runCatching { failure.requireCloudUpload(emptyList(), "blocked") }.exceptionOrNull() is IncompleteBackupException)
            val approved = failure.failedItems
            assertFalse(archive(listOf(approved.single().copy(passkeyCredentialId = "other"))).second.success)
            val (partial, report) = archive(approved)
            report.requireCloudUpload(approved, "blocked")
            assertEquals(approved, report.skippedItems)
            assertTrue(EncryptionHelper.hasEncryptedFileHeader(partial))
            val replace = codec.restoreFromBackupFile(partial, secret, overwrite = true, restoreMonicaConfig = false)
            assertEquals(context.getString(R.string.passkey_partial_replace_blocked), replace.exceptionOrNull()?.message)
            val restored = codec.restoreFromBackupFile(partial, secret, overwrite = false, restoreMonicaConfig = false).getOrThrow()
            restored.content.portableAttachments.use {
                assertEquals(healthy.credentialId, restored.content.passkeys.single().credentialId)
            }
            assertEquals(stored, dao.getPasskeyById(fixture.credentialId))
            dao.update(stored.copy(privateKeyAlias = material))
            val repaired = archive(approved).second
            assertTrue(repaired.skippedItems.isEmpty())
            assertEquals(2, repaired.successItems.passkeys)
            repaired.requireCloudUpload(emptyList(), "blocked")
        } finally {
            files.forEach { it.delete() }
            for (entry in listOf(fixture, healthy)) dao.getPasskeyById(entry.credentialId)?.let { dao.delete(it) }
            SessionManager.markLocked()
        }
    }

    @Test fun passwordFieldsSurviveAcrossQueryBatches() = runBlocking(Dispatchers.IO) {
        val context = unlockFixture()
        val db = PasswordDatabase.getDatabase(context)
        val dao = db.passwordEntryDao()
        val password = SecurityManager(context).encryptData("synthetic")
        val entries = List(801) { PasswordEntry(title = "entry-$it", username = "test", password = password, website = "") }
        val ids = dao.insertPasswordEntries(entries)
        var archive: File? = null
        try {
            val owners = listOf(ids.first(), ids.last())
            db.customFieldDao().insertAll(owners.flatMap { owner ->
                listOf(CustomField(entryId = owner, title = "last", value = "b", sortOrder = 2),
                    CustomField(entryId = owner, title = "first", value = "v$owner", isProtected = true))
            })
            val helper = GoogleDriveBackup(context, GoogleBackupLocation("test@example.invalid", "folder", "/"))
            val options = authenticators.copy(includePasswords = true, includeAuthenticators = false)
            val secret = "independent synthetic fixture"
            val (file, report) = helper.archive(PasswordRepository(dao), SecureItemRepository(db.secureItemDao()), options, secret) {}
            archive = file
            assertTrue(report.success && report.dataComplete)
            val restored = WebDavHelper(context).restoreFromBackupFile(file, secret, restoreMonicaConfig = false).getOrThrow()
            restored.content.portableAttachments.use {
                assertEquals(entries.size, restored.content.passwords.size)
                for (owner in owners) {
                    val fields = restored.content.customFieldsMap.getValue(owner)
                    assertEquals(listOf("first", "last"), fields.map { it.title })
                    assertTrue(fields.first().isProtected)
                    assertEquals("v$owner", fields.first().value)
                }
            }
        } finally {
            archive?.delete()
            dao.deletePasswordEntries(entries.zip(ids) { entry, id -> entry.copy(id = id) })
            SessionManager.markLocked()
        }
    }

    @Test fun automaticSwitchRequiresPasswordAndClearingSelectionDisablesIt() {
        val context = unlockFixture()
        val db = PasswordDatabase.getDatabase(context)
        val settings = GoogleBackupSettings(context)
        val previous = settings.read()
        val account = "${java.util.UUID.randomUUID()}@example.invalid"
        val location = GoogleBackupLocation(account, "fixture-folder", "/test")
        check(!GoogleBackupScheduler.enabled(context))
        try {
            settings.save(location)
            val passwords = PasswordRepository(db.passwordEntryDao())
            val items = SecureItemRepository(db.secureItemDao())
            val ready = androidx.compose.runtime.mutableStateOf(false)
            compose.setContent {
                androidx.compose.runtime.key(ready.value) {
                    GoogleBackupContent(account, location, {}, false, null, {}, passwords, items, {}, loadHistory = { emptyList() })
                }
            }
            fun openSettings() {
                compose.onNodeWithTag("cloud_backup_tab_1").performClick()
                compose.waitUntil(5000) { compose.onAllNodesWithTag("cloud_backup_content_toggle").fetchSemanticsNodes().isNotEmpty() }
            }
            val toggle = compose.onNodeWithText(context.getString(R.string.folder_backup_automatic))
            val changes = compose.onNodeWithText(context.getString(R.string.folder_backup_changes))
            openSettings()
            toggle.performScrollTo().assertIsNotEnabled()
            changes.performScrollTo().assertIsNotEnabled()
            settings.setPassword(account, "synthetic independent password")
            compose.runOnIdle { ready.value = true }
            openSettings()
            toggle.performScrollTo().assertIsEnabled().performClick()
            compose.waitUntil(5000) { settings.plan(account).automatic }
            changes.performScrollTo().performClick()
            compose.waitUntil(5000) { !settings.plan(account).afterChanges }
            compose.onNodeWithTag("cloud_backup_content_toggle").performScrollTo().performClick()
            compose.onNodeWithText(context.getString(R.string.deselect_all)).performScrollTo().performClick()
            compose.waitUntil(5000) { !GoogleBackupScheduler.enabled(context) && !settings.plan(account).options.hasAnyEnabled() }
            toggle.performScrollTo().assertIsOff().assertIsNotEnabled()
        } finally {
            settings.setPassword(account, null)
            val security = SecurityManager(context)
            security.removeProtectedString("gdrive_backup_plan_v1:$account")
            if (previous == null) security.removeProtectedString("gdrive_backup_location_v1") else settings.save(previous)
            SessionManager.markLocked()
        }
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
            val meta = JSONObject().put("id", "stable-file-id").put("name", archive.name.removeSuffix(".enc.zip") + "_permanent.enc.zip")
                .put("parents", JSONArray().put(location.folderId))
                .put("size", bytes.size.toString()).put("version", "1").put("sha256Checksum", hash)
                .put("appProperties", JSONObject().put("monicaKind", GoogleBackupIdentity.marker(hash)))
            MockWebServer().use { server ->
                val files = GoogleDriveFiles(account, AppLocaleStringResolver(context), { "synthetic-token" }, {}, server.url("/"))
                val helper = GoogleDriveBackup(context, location, files)
                fun json(obj: JSONObject) = MockResponse().setBody(obj.toString())
                fun listing(vararg entries: JSONObject) = json(JSONObject().put("files", JSONArray(entries.toList())))
                server.enqueue(MockResponse().setBody("""{"ids":["stable-file-id"]}"""))
                server.enqueue(json(meta))
                helper.publish(archive) {}
                assertEquals(2, server.requestCount)
                assertEquals("/drive/v3/files/generateIds", server.takeRequest().requestUrl!!.encodedPath)
                val upload = server.takeRequest()
                assertEquals("multipart", upload.requestUrl!!.queryParameter("uploadType"))
                assertTrue(upload.getHeader("Content-Type")!!.startsWith("multipart/related"))
                assertTrue(upload.body.indexOf(okio.ByteString.of(*bytes)) > 0)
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

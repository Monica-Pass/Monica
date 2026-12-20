package takagi.ru.monica.lansync

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Date
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.backup.*
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.transfer.databaseExportErrorMessage
import takagi.ru.monica.ui.icons.PasswordCustomIconStore
import takagi.ru.monica.util.ImageManager
import takagi.ru.monica.utils.*

/** Run only in a dedicated, empty folder-backup instrumentation package on a test device. */
class NearbyWebDavRestoreTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "nearby-restore-${UUID.randomUUID()}"
    private val root = File(context.cacheDir, name)
    private val db by lazy { PasswordDatabase.getDatabase(context) }
    private val security by lazy { SecurityManager(context) }
    private val helper by lazy { WebDavHelper(context) }
    private val items get() = db.secureItemDao()
    private val passwords get() = db.passwordEntryDao()
    private val categories get() = db.categoryDao()
    private val note = SecureItem(itemType = ItemType.NOTE, title = name, itemData = """{"content":"example"}""")
    private val archives = mutableListOf<File>()
    private val png = ByteArrayOutputStream().apply {
        val bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xff1177cc.toInt())
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, this))
        bitmap.recycle()
    }.toByteArray()

    private fun fixture(block: suspend (DevicePasswordSyncProvider, DevicePasswordSyncProvider, PasswordDatabase) -> Unit) = runBlocking(Dispatchers.IO) {
        check(context.packageName.endsWith(".folderbackupwebdav"))
        check(instrumentation.context.packageName == "${context.packageName}.test")
        val master = "Synthetic nearby asset test 208!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(master))
        check(security.unlockVaultWithPassword(master))
        SessionManager.markUnlocked()
        check(root.mkdirs())
        check(items.getDeviceSyncLocalItems().isEmpty() && passwords.getDeviceSyncLocalPasswords().isEmpty())
        check(!helper.isConfigured())
        val peerDb = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val steam = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java).build()
        fun provider(database: PasswordDatabase, key: String): DevicePasswordSyncProvider {
            val store = DeviceSyncPreferenceStore(context, security, key).also { it.save(DeviceSyncPreferences()) }
            return DevicePasswordSyncProvider(context, security, store, database, File(root, key), steam)
        }
        val sender = provider(db, name)
        val peer = provider(peerDb, "$name-peer")
        try {
            block(sender, peer, peerDb)
        } finally {
            sender.pause()
            peer.pause()
            steam.close()
            peerDb.close()
            items.getDeviceSyncLocalItems().filter { it.title == name }.forEach { items.deleteItemById(it.id) }
            passwords.getDeviceSyncLocalPasswords().filter { it.title == name }.forEach { passwords.deletePasswordEntryById(it.id) }
            categories.getDeviceSyncCategories().filter { it.name == name }.forEach { categories.delete(it) }
            context.deleteSharedPreferences(name)
            context.deleteSharedPreferences("$name-peer")
            archives.forEach { it.delete() }
            check(root.canonicalFile.parentFile == context.cacheDir.canonicalFile)
            root.deleteRecursively()
            SessionManager.markLocked()
        }
    }

    @Test fun archivedPasswordAcceptsExactWireMillisAndRejectsInvalidTimes() {
        val row = DevicePasswordShape.normalize(JSONObject().put("is_archived", true), name, "")
        fun wire(token: String) = ExactJson.objectValue(row.toString()).apply {
            put("archived_at", ExactJson.objectValue("""{"time":$token}""").get("time"))
        }
        for (token in listOf("0", "1700000000000", "253402300799999", "null")) {
            DevicePasswordShape.validate(wire(token))
        }
        for (token in listOf("-1", "253402300800000", "9223372036854775808", "1.5", "1e3", "\"42\"", "true")) {
            val error = assertThrows(LanSyncException::class.java) { DevicePasswordShape.validate(wire(token)) }
            assertEquals("password_archived_at_type", error.operation)
        }
    }

    private suspend fun backup(live: List<SecureItem>): File {
        val (file, report) = helper.createBackupZip(emptyList(), live, BackupPreferences(), allowBackupEncryption = false).getOrThrow()
        archives += file
        assertTrue(report.success && report.dataComplete)
        return file
    }

    private suspend fun restore(file: File): RestoreApplyStats {
        val result = helper.restoreFromBackupFile(file, restoreMonicaConfig = false).getOrThrow()
        return BackupRestoreApplier.applyRestoreResult(context, result, PasswordRepository(passwords),
            SecureItemRepository(items), localOnlyDedup = true, logTag = "SyntheticRestore")
    }

    private suspend fun send(sender: DevicePasswordSyncProvider, peer: DevicePasswordSyncProvider) {
        preparingDeviceSync("vault_revision") { sender.revision() }
        val export = sender.prepare(File(root, UUID.randomUUID().toString()))
        val pairing = JSONObject().put("content_key", export.contentKey)
        peer.apply(export.directory, JSONObject().put("pairing", pairing)) { true }
    }

    @Test fun repeatedMergeKeepsOneNoteInOneFolder() = fixture { _, _, _ ->
        val folder = categories.insert(Category(name = name))
        val file = backup(listOf(note.copy(id = 41, categoryId = folder)))
        categories.delete(checkNotNull(categories.getCategoryById(folder)))
        assertEquals(1, restore(file).secureItemImported)
        val retry = restore(file)
        val folders = categories.getDeviceSyncCategories().filter { it.name == name }
        val rows = items.getDeviceSyncLocalItems()
        assertEquals(1, folders.size)
        assertEquals("folders=${folders.size}, notes=${rows.size}, skipped=${retry.secureItemSkipped}", 1, rows.size)
        assertEquals(folders.single().id, rows.single().categoryId)
        assertEquals(1, retry.secureItemSkipped)
    }

    @Test fun restoredFolderSyncsBackToOriginalOnce() = fixture { sender, peer, peerDb ->
        val folder = categories.insert(Category(name = name))
        val row = note.copy(categoryId = folder)
        val id = items.insertItem(row)
        val file = backup(listOf(row.copy(id = id)))
        // Keep the original data and replica on the peer.
        sender.revision()
        val original = sender.prepare(File(root, "original"))
        peer.apply(original.directory, JSONObject().put("pairing", JSONObject().put("content_key", original.contentKey))) { true }
        assertEquals(1, peerDb.categoryDao().getDeviceSyncCategories().count { it.name == name })
        sender.pause()
        // Simulate a fresh installation. Remove only this fixture's two obsolete local mappings.
        db.openHelper.writableDatabase.execSQL(
            "DELETE FROM device_sync_vault_identity WHERE local_id IN (?, ?)",
            arrayOf("folder:$folder", "secure:$id"),
        )
        items.deleteItemById(id)
        categories.delete(checkNotNull(categories.getCategoryById(folder)))
        assertEquals(1, restore(file).secureItemImported)
        val newStore = DeviceSyncPreferenceStore(context, security, "$name-new").also { it.save(DeviceSyncPreferences()) }
        val restored = DevicePasswordSyncProvider(context, security, newStore, db, File(root, "new"))
        try {
            send(restored, peer)
            send(restored, peer)
            val folders = peerDb.categoryDao().getDeviceSyncCategories().filter { it.name == name }
            val rows = peerDb.secureItemDao().getDeviceSyncLocalItems().filter { it.title == name }
            assertEquals("after LAN folders=${folders.size}, notes=${rows.size}", 1, folders.size)
            assertEquals(1, rows.size)
            assertEquals(folders.single().id, rows.single().categoryId)
        } finally {
            restored.pause()
            context.deleteSharedPreferences("$name-new")
        }
    }

    @Test fun uploadedAuthenticatorIconSurvivesRestoreAndLan() = fixture { sender, peer, peerDb ->
        val icon = File(PasswordCustomIconStore.getIconDir(context), "$name.png")
        icon.writeBytes(png)
        val data = JSONObject().put("secret", "JBSWY3DPEHPK3PXP").put("issuer", name)
            .put("customIconType", "UPLOADED").put("customIconValue", icon.name)
        val file = backup(listOf(SecureItem(id = 42, title = name, itemType = ItemType.TOTP, itemData = data.toString())))
        check(icon.delete())
        assertEquals(1, restore(file).secureItemImported)
        val count = ZipFile(file).use { zip -> zip.entries().asSequence().count { it.name.endsWith("password_icons/${icon.name}") } }
        try { send(sender, peer) } catch (e: LanSyncException) {
            throw AssertionError("zipIcons=$count, restored=${icon.exists()}, code=${e.code}, operation=${e.operation}", e)
        }
        assertEquals(1, count)
        assertArrayEquals(png, icon.readBytes())
        val received = peerDb.secureItemDao().getDeviceSyncLocalItems().single()
        val iconName = JSONObject(security.decryptDataIfMonicaCiphertext(received.itemData)).getString("customIconValue")
        assertArrayEquals(png, DeviceVaultShape.readIcon(context, iconName))
        icon.delete()
    }

    @Test fun trashedNoteImageSurvivesRestoreAndLan() = fixture { sender, peer, _ ->
        val image = checkNotNull(ImageManager(context).saveImageBytes(png))
        val source = File(context.filesDir, "secure_images/$image")
        val id = items.insertItem(note.copy(imagePaths = JSONArray().put(image).toString(), isDeleted = true, deletedAt = Date()))
        val file = backup(emptyList())
        items.deleteItemById(id)
        check(source.delete())
        assertEquals(1, restore(file).secureItemImported)
        assertTrue(items.getDeviceSyncLocalItems().single().isDeleted)
        val count = ZipFile(file).use { zip -> zip.entries().asSequence().count { it.name.endsWith("images/$image") } }
        try { send(sender, peer) } catch (e: LanSyncException) {
            throw AssertionError("zipImages=$count, restored=${source.exists()}, code=${e.code}, operation=${e.operation}", e)
        }
        assertEquals(1, count)
        assertArrayEquals(png, ImageManager(context).readImageBytes(image))
        source.delete()
    }

    @Test fun missingIconBlocksFolderAndWebDavAndIdentifiesLanRecord() = fixture { sender, _, _ ->
        val authority = "${instrumentation.context.packageName}.folder-backups"
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "folder332")
        val resolver = context.contentResolver
        resolver.call(Uri.parse("content://$authority-grant"), "grant", null, null)
        resolver.call(Uri.parse("content://$authority"), "fixture", null, Bundle().apply { putBoolean("reset", true) })
        resolver.takePersistableUriPermission(tree, SafBackupDestination.GRANTS)
        FolderBackupRunner.foreground = true
        try {
            val store = FolderBackupStore(context)
            store.configure(tree.toString(), "Synthetic", "Synthetic folder archive 332!", false, true, 2)
            val row = PasswordEntry(title = name, username = "test", password = security.encryptData("example"),
                website = "", customIconType = "UPLOADED", customIconValue = "$name.png")
            val id = passwords.insertPasswordEntry(row)
            val folderFailure = runCatching { FolderBackupRunner.run(context, manual = true) }.exceptionOrNull()
            assertTrue("folder=$folderFailure", folderFailure is FolderBackupIncomplete)
            assertEquals(R.string.folder_backup_incomplete, FolderBackupRunner.status.value)
            assertTrue(store.records().isEmpty())
            val lan = runCatching { preparingDeviceSync("vault_revision") { sender.revision() } }.exceptionOrNull() as LanSyncException
            assertEquals("asset_unavailable", lan.code)
            val error = helper.createAndUploadBackup(listOf(row.copy(id = id, password = "example")), emptyList()).exceptionOrNull()
            assertTrue("folder=incomplete, lan=${lan.code}/${lan.operation}, webdav=$error", error is IncompleteBackupException)
            assertEquals(name, lan.recordName)
            assertFalse(lan.toString().contains(name))
            assertEquals(row.copy(id = id), passwords.getPasswordEntryById(id))
        } finally {
            FolderBackupRunner.foreground = false
            security.removeProtectedString("folder_backup_v1")
            resolver.releasePersistableUriPermission(tree, SafBackupDestination.GRANTS)
        }
    }

    @Test fun lanMakesNestedOtpFieldsPortableAndRetainsMetadata() = fixture { sender, peer, peerDb ->
        val shared = android.util.Base64.encodeToString(ByteArray(20) { it.toByte() }, android.util.Base64.NO_WRAP)
        val secrets = mapOf(
            "secret" to "steam://$shared", "pin" to "0123", "steamSharedSecretBase64" to shared,
            "steamIdentitySecret" to shared, "steamRevocationCode" to "synthetic", "steamRawJson" to "{}",
        )
        val data = JSONObject().put("issuer", "Steam").put("otpType", "STEAM").put("digits", 5)
            .put("period", 30).put("futureField", JSONObject().put("value", "untouched"))
        secrets.forEach { (key, value) -> data.put(key, security.encryptData(value)) }
        val stored = security.encryptData(data.toString())
        items.insertItem(SecureItem(title = name, itemType = ItemType.TOTP, itemData = stored, notes = "keep"))
        repeat(2) { send(sender, peer) }
        assertTrue(stored == items.getDeviceSyncLocalItems().single().itemData)
        val received = peerDb.secureItemDao().getDeviceSyncLocalItems().single()
        assertTrue(security.looksLikeMonicaCiphertext(received.itemData))
        val payload = JSONObject(security.decryptData(received.itemData))
        secrets.forEach { (key, value) -> assertTrue(key, payload.getString(key) == value) }
        assertEquals("keep", received.notes)
        assertEquals("STEAM", payload.getString("otpType"))
        assertEquals(5, payload.getInt("digits"))
        assertEquals(30, payload.getInt("period"))
        assertEquals("untouched", payload.getJSONObject("futureField").getString("value"))
    }

    @Test fun legacyBareSecretSurvivesTwoSyncsAndBackup() = fixture { sender, peer, peerDb ->
        val raw = "JBSWY3DPEHPK3PXP"
        items.insertItem(SecureItem(title = name, itemType = ItemType.TOTP, itemData = security.encryptData(raw)))
        repeat(2) { send(sender, peer) }
        val received = peerDb.secureItemDao().getDeviceSyncLocalItems().single()
        assertTrue(security.decryptData(received.itemData) == raw)
        backup(listOf(received))
    }

    @Test fun unreadableNestedOtpStopsLanBeforeExport() = fixture { sender, _, _ ->
        sender.revision()
        val raw = JSONObject().put("secret", "JBSWY3DPEHPK3PXP").put("steamSharedSecretBase64", "MDK|invalid")
        val stored = security.encryptData(raw.toString())
        val id = items.insertItem(SecureItem(title = name, itemType = ItemType.TOTP, itemData = stored))
        // Receiving forces a fresh scan even before Room dispatches invalidation.
        val first = runCatching { sender.apply(root, JSONObject()) { true } }.exceptionOrNull()
        assertEquals("room_item_$id", (first as LanSyncException).operation)
        val directory = File(root, "rejected")
        val error = runCatching { sender.prepare(directory) }.exceptionOrNull() as LanSyncException
        assertEquals("room_item_$id", error.operation)
        assertEquals(name, error.recordName)
        assertFalse(error.toString().contains(name))
        assertFalse(File(directory, "changes.mdbxsync").exists())
        assertTrue(stored == items.getDeviceSyncLocalItems().single().itemData)
    }

    @Test fun readableSteamFieldsSurviveBackupAndRestore() = fixture { _, _, _ ->
        val shared = android.util.Base64.encodeToString(ByteArray(20) { it.toByte() }, android.util.Base64.NO_WRAP)
        val data = JSONObject().put("issuer", "Steam").put("otpType", "STEAM")
            .put("secret", security.encryptData("JBSWY3DPEHPK3PXP"))
            .put("steamSharedSecretBase64", shared).put("steamIdentitySecret", security.encryptData(shared))
        val row = SecureItem(id = 73, title = name, itemType = ItemType.TOTP, itemData = security.encryptData(data.toString()))
        val file = backup(listOf(row))
        assertEquals(1, restore(file).secureItemImported)
        val result = JSONObject(security.decryptDataIfMonicaCiphertext(items.getDeviceSyncLocalItems().single().itemData))
        assertEquals("STEAM", result.getString("otpType"))
        assertTrue(shared == result.getString("steamSharedSecretBase64"))
        assertTrue(shared == result.getString("steamIdentitySecret"))
    }

    @Test fun sameTitlePasswordAlsoTriggersSensitiveDataFailure() = fixture { _, _, _ ->
        val invalid = security.encryptData("synthetic").dropLast(6) + "AAAAAA"
        val row = PasswordEntry(title = "steam", username = "test", website = "", password = "example", authenticatorKey = invalid)
        val error = helper.createAndUploadBackup(listOf(row), emptyList()).exceptionOrNull()
        assertTrue(error is PortableSecretExportException)
        val message = databaseExportErrorMessage(context, checkNotNull(error))
        assertTrue(message.contains("steam"))
        assertFalse(message.contains(invalid))
        assertTrue("missing password record type", message.contains(AppLocaleStringResolver(context).get(R.string.nav_passwords)))
        assertTrue(message.contains(AppLocaleStringResolver(context).get(R.string.totp_secret)))
    }

    @Test fun repeatedMergeWithEmptyImageListKeepsDifferentPayloads() = fixture { _, _, _ ->
        val folder = categories.insert(Category(name = name))
        val original = note.copy(id = 88, imagePaths = "[]", categoryId = folder)
        val file = backup(listOf(original))
        assertEquals(1, restore(file).secureItemImported)
        assertEquals(1, restore(file).secureItemSkipped)
        val other = original.copy(id = 89, itemData = """{"content":"changed"}""")
        assertEquals(1, restore(backup(listOf(other))).secureItemImported)
        assertEquals(2, items.getDeviceSyncLocalItems().size)
    }

    @Test fun ambiguousCategoryNeverSilentlyDropsAnIncomingNote() = fixture { _, _, _ ->
        val folder = categories.insert(Category(name = name))
        categories.insert(Category(name = name))
        val file = backup(listOf(note.copy(id = 71, categoryId = folder)))
        assertEquals(1, restore(file).secureItemImported)
        assertEquals(1, restore(file).secureItemImported)
        assertEquals(2, items.getDeviceSyncLocalItems().size)
    }

    @Test fun oldArchiveWithoutPortableFolderIdentityCanBeMergedTwice() = fixture { _, _, _ ->
        val archive = File(root, "old.zip")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("folders/local/notes/note_55.json"))
            val entry = JSONObject().put("id", 55).put("title", name).put("categoryName", name)
                .put("itemData", note.itemData).put("createdAt", 1000).put("updatedAt", 2000)
            zip.write(entry.toString().toByteArray())
            zip.closeEntry()
        }
        assertEquals(1, restore(archive).secureItemImported)
        assertEquals(1, restore(archive).secureItemSkipped)
        val folder = categories.getDeviceSyncCategories().single { it.name == name }
        assertEquals(folder.id, items.getDeviceSyncLocalItems().single().categoryId)
    }

    @Test fun existingSameNameFolderKeepsItsOwnIdentity() = fixture { _, _, _ ->
        val original = categories.insert(Category(name = name))
        val file = backup(listOf(note.copy(id = 34, categoryId = original)))
        val uuid = checkNotNull(DeviceRoomVaultMetadata.folderIdentity(db, original))
        categories.delete(checkNotNull(categories.getCategoryById(original)))
        db.openHelper.writableDatabase.execSQL("DELETE FROM device_sync_vault_identity WHERE local_id=?", arrayOf("folder:$original"))
        val local = categories.insert(Category(name = name))
        val localUuid = checkNotNull(DeviceRoomVaultMetadata.folderIdentity(db, local))
        assertNotEquals(uuid, localUuid)
        assertEquals(1, restore(file).secureItemImported)
        assertEquals(localUuid, DeviceRoomVaultMetadata.folderIdentity(db, local))
        assertEquals(local, items.getDeviceSyncLocalItems().single().categoryId)
    }

    @Test fun restoringCannotStealAnotherFoldersIdentity() = fixture { _, _, _ ->
        val original = categories.insert(Category(name = name))
        val file = backup(listOf(note.copy(id = 35, categoryId = original)))
        val uuid = checkNotNull(DeviceRoomVaultMetadata.folderIdentity(db, original))
        categories.update(checkNotNull(categories.getCategoryById(original)).copy(name = "$name-renamed"))
        try {
            assertEquals(1, restore(file).secureItemImported)
            val restored = checkNotNull(items.getDeviceSyncLocalItems().single().categoryId)
            assertNotEquals(original, restored)
            assertNotEquals(uuid, DeviceRoomVaultMetadata.folderIdentity(db, restored))
            assertEquals(uuid, DeviceRoomVaultMetadata.folderIdentity(db, original))
        } finally { categories.delete(checkNotNull(categories.getCategoryById(original))) }
    }

    @Test fun sharedLiveAndTrashedIconsAreStoredOnce() = fixture { _, _, _ ->
        val icon = File(PasswordCustomIconStore.getIconDir(context), "$name.png")
        icon.writeBytes(png)
        try {
            val data = JSONObject().put("secret", "JBSWY3DPEHPK3PXP").put("issuer", name)
                .put("customIconType", "UPLOADED").put("customIconValue", icon.name)
            val auth = SecureItem(title = name, itemType = ItemType.TOTP, itemData = data.toString())
            items.insertItem(auth.copy(isDeleted = true, deletedAt = Date()))
            val file = backup(listOf(auth.copy(id = 5432)))
            ZipFile(file).use { zip ->
                assertEquals(1, zip.entries().asSequence().count { it.name == "password_icons/${icon.name}" })
            }
        } finally { icon.delete() }
    }

    @Test fun missingImageAndUnreadableSteamSecretMakeNoWebDavRequests() = fixture { sender, _, _ ->
        val row = note.copy(imagePaths = JSONArray().put("$name.enc").toString())
        val id = items.insertItem(row)
        val failure = runCatching { preparingDeviceSync("vault_revision") { sender.revision() } }.exceptionOrNull() as LanSyncException
        assertEquals("asset_unavailable", failure.code)
        assertEquals(name, failure.recordName)
        assertFalse(failure.toString().contains(name))
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403))
            server.start()
            try {
                helper.configure(server.url("/dav").toString(), "synthetic", "synthetic", false)
                val incomplete = helper.createAndUploadBackup(emptyList(), listOf(row.copy(id = id))).exceptionOrNull()
                assertTrue(incomplete is IncompleteBackupException)
                val bad = security.encryptData("synthetic").dropLast(6) + "AAAAAA"
                val data = JSONObject().put("secret", "JBSWY3DPEHPK3PXP").put("steamSharedSecretBase64", bad)
                val auth = SecureItem(title = "steam", itemType = ItemType.TOTP, itemData = data.toString())
                val error = helper.createAndUploadBackup(emptyList(), listOf(auth)).exceptionOrNull()
                assertTrue(error is PortableSecretExportException)
                val message = databaseExportErrorMessage(context, checkNotNull(error))
                assertTrue(message.contains(AppLocaleStringResolver(context).get(R.string.steam_key_only_secret_label)))
                assertFalse(message.contains(bad))
                assertEquals(0, server.requestCount)
            } finally { helper.clearConfig() }
        }
    }

    @Test fun unreadableSteamFieldStopsBeforeUploadAndKeepsOriginal() = fixture { _, _, _ ->
        val invalid = security.encryptData("synthetic").dropLast(6) + "AAAAAA"
        val data = JSONObject().put("secret", invalid).put("issuer", "Steam").toString()
        val row = SecureItem(title = "steam", itemType = ItemType.TOTP, itemData = data)
        val id = items.insertItem(row)
        try {
            val error = helper.createAndUploadBackup(emptyList(), listOf(row.copy(id = id))).exceptionOrNull()
            assertTrue("failure=$error", error is PortableSecretExportException)
            assertTrue(databaseExportErrorMessage(context, checkNotNull(error)).contains("steam"))
            assertEquals(data, items.getDeviceSyncLocalItems().single().itemData)
            val message = databaseExportErrorMessage(context, error)
            assertFalse(message.contains(invalid))
            assertTrue("missing authenticator record type", message.contains(AppLocaleStringResolver(context).get(R.string.nav_authenticator)))
            assertTrue(message.contains(AppLocaleStringResolver(context).get(R.string.totp_secret)))
        } finally { items.deleteItemById(id) }
    }
}

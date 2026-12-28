package takagi.ru.monica.lansync

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.attachments.model.Attachment
import takagi.ru.monica.attachments.storage.AttachmentKeyVault
import takagi.ru.monica.attachments.storage.AttachmentStorage
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamDatabase
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NearbyAssetRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val security = SecurityManager(context)
    private val storage = AttachmentStorage(context)
    private val paths = mutableListOf<String>()
    private val db = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
    private val steam = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java).build()
    private val name = "nearby-asset-${UUID.randomUUID()}"
    private val root = File(context.cacheDir, name)
    private val bytes = ByteArray(DeviceAssetInputStream.CHUNK_BYTES + 23) { (it % 241).toByte() }
    private var parent = 0L

    private fun fixture(test: suspend (DevicePasswordSyncProvider) -> Unit) = runBlocking {
        val password = "Synthetic nearby asset test 208!"
        if (!security.isMasterPasswordSet()) check(security.setMasterPassword(password))
        check(security.unlockVaultWithPassword(password))
        SessionManager.markUnlocked()
        check(root.mkdirs())
        val store = DeviceSyncPreferenceStore(context, security, name).also { it.save(DeviceSyncPreferences()) }
        val provider = DevicePasswordSyncProvider(context, security, store, db, File(root, "vault"), steam)
        try {
            parent = db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "Synthetic", website = "",
                username = "fixture", password = security.encryptData("fixture")))
            test(provider)
        } finally {
            provider.pause()
            paths.forEach { storage.delete(it) }
            db.close()
            steam.close()
            context.deleteSharedPreferences(name)
            SessionManager.markLocked()
            check(root.canonicalFile.parentFile == context.cacheDir.canonicalFile)
            root.deleteRecursively()
        }
    }

    private suspend fun attach(fileName: String, content: ByteArray = bytes): Attachment {
        val blob = storage.writeEncrypted(content.inputStream())
        paths += blob.relativePath
        val wrapped = try { AttachmentKeyVault(security).wrap(blob.cek) } finally { blob.cek.fill(0) }
        check(wrapped.startsWith("MDK|"))
        val row = Attachment(parentPasswordId = parent, source = "LOCAL", fileName = fileName,
            mimeType = "application/octet-stream", sizeBytes = blob.sizeBytes, sha256Hex = blob.sha256Hex,
            wrappedCek = wrapped, localPath = blob.relativePath, downloadState = "DOWNLOADED", createdAt = 1, updatedAt = 1)
        return row.copy(id = db.attachmentDao().insert(row))
    }

    private suspend fun corruptKey(row: Attachment): Attachment {
        val key = requireNotNull(row.wrappedCek)
        val damaged = row.copy(wrappedCek = key.replaceRange(25, 26, if (key[25] == 'A') "B" else "A"))
        db.attachmentDao().update(damaged)
        return damaged
    }

    private suspend fun export(provider: DevicePasswordSyncProvider): DevicePasswordExport {
        provider.revision()
        provider.currentPasskeyIssues()
        return preparingDeviceSync("vault_export") { provider.prepare(File(root, UUID.randomUUID().toString())) }
    }

    private suspend fun verify(export: DevicePasswordExport, row: Attachment) {
        val descriptor = JSONObject().put("id", row.sha256Hex).put("size", row.sizeBytes)
        assertArrayEquals(bytes, DeviceAssetTransfer(export.directory, export.contentKey).read(descriptor))
    }

    private suspend fun withReceiver(block: suspend (DevicePasswordSyncProvider, PasswordDatabase) -> Unit) {
        val peerDb = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val peerName = "$name-receiver"
        val store = DeviceSyncPreferenceStore(context, security, peerName).also { it.save(DeviceSyncPreferences()) }
        val receiver = DevicePasswordSyncProvider(context, security, store, peerDb, File(root, "peer"), steam)
        try {
            block(receiver, peerDb)
        } finally {
            receiver.pause()
            peerDb.passwordEntryDao().getDeviceSyncLocalPasswords().forEach { entry ->
                paths += peerDb.attachmentDao().getAllByParent(entry.id).mapNotNull { it.localPath }
            }
            peerDb.close()
            context.deleteSharedPreferences(peerName)
        }
    }

    private suspend fun receive(receiver: DevicePasswordSyncProvider, sent: DevicePasswordExport) =
        receiver.apply(sent.directory, JSONObject().put("pairing", JSONObject().put("content_key", sent.contentKey))) {
            error("Omitted records must not be proposed for deletion")
        }

    @Test fun missingIncomingBytesStayPendingAndRetryAfterReopenWithoutDuplicateOrRelay() = fixture { sender ->
        withReceiver { receiver, peerDb ->
            receive(receiver, export(sender))
            val original = peerDb.passwordEntryDao().getDeviceSyncLocalPasswords().single()
            val local = requireNotNull(db.passwordEntryDao().getPasswordEntryById(parent))
            db.passwordEntryDao().updatePasswordEntry(local.copy(title = "Waiting"))
            val row = attach("waiting.bin")
            db.passwordEntryDao().insertPasswordEntry(local.copy(id = 0, title = "Healthy", isArchived = true,
                archivedAt = java.util.Date(1700000000123L)))
            sender.pause()
            val full = export(sender)
            val incomplete = File(root, "incomplete").also { check(it.mkdir()) }
            File(full.directory, "changes.mdbxsync").copyTo(File(incomplete, "changes.mdbxsync"))
            receive(receiver, full.copy(directory = incomplete))
            val skipped = receiver.incomingSkips.single()
            assertEquals(NearbySkippedItem.Reason.ATTACHMENT, skipped.reason)
            assertTrue(skipped.name.contains("Waiting") && skipped.name.contains("waiting.bin"))
            assertFalse(skipped.toString().contains("waiting.bin"))
            val first = peerDb.passwordEntryDao().getDeviceSyncLocalPasswords()
            assertEquals(2, first.size)
            assertEquals(original, first.single { it.id == original.id })
            assertEquals(1700000000123L, first.single { it.title == "Healthy" }.archivedAt!!.time)
            assertTrue(peerDb.attachmentDao().getAllByParent(original.id).isEmpty())
            receiver.pause()
            val reply = export(receiver)
            assertTrue(reply.revision.endsWith("~pending"))
            assertFalse(File(reply.directory, "assets.monica").exists())
            receive(receiver, full)
            assertTrue(receiver.incomingSkips.isEmpty())
            assertEquals(0, receive(receiver, full))
            val finalRows = peerDb.passwordEntryDao().getDeviceSyncLocalPasswords()
            assertEquals(2, finalRows.size)
            assertEquals("Waiting", finalRows.single { it.id == original.id }.title)
            assertEquals(row.sha256Hex, peerDb.attachmentDao().getAllByParent(original.id).single().sha256Hex)
            verify(export(receiver), row)
        }
    }

    @Test fun unreadableLocalRowsSurvivePeerEditsAndAreRetriedWhenRepaired() = fixture { sender ->
        withReceiver { receiver, peerDb ->
            receive(receiver, export(sender))
            val local = requireNotNull(db.passwordEntryDao().getPasswordEntryById(parent))
            val bad = local.copy(customIconType = "UPLOADED", customIconValue = "$name-missing.png")
            db.passwordEntryDao().updatePasswordEntry(bad)
            db.passwordEntryDao().insertPasswordEntry(local.copy(id = 0, title = "Healthy"))
            val archived = local.copy(id = 0, title = "Invalid time", isArchived = true, archivedAt = java.util.Date(-1))
            db.passwordEntryDao().insertPasswordEntry(archived)
            sender.pause()
            val partial = export(sender)
            assertEquals(setOf(NearbySkippedItem.Reason.ICON, NearbySkippedItem.Reason.ARCHIVE),
                sender.localSkips.map { it.reason }.toSet())
            receive(receiver, partial)
            val rows = peerDb.passwordEntryDao().getDeviceSyncLocalPasswords()
            assertEquals(setOf("Synthetic", "Healthy"), rows.map { it.title }.toSet())
            peerDb.passwordEntryDao().updatePasswordEntry(rows.single { it.title == "Synthetic" }.copy(title = "From peer"))
            receiver.pause()
            receive(sender, export(receiver))
            assertEquals(bad, db.passwordEntryDao().getPasswordEntryById(parent))
            assertEquals(2, sender.localSkips.size)
            db.passwordEntryDao().updatePasswordEntry(local)
            sender.pause()
            receive(sender, export(receiver))
            assertEquals("From peer", db.passwordEntryDao().getPasswordEntryById(parent)!!.title)
        }
    }

    @Test fun missingLocalAttachmentDefersOnlyItsOwnerAndKeepsSource() = fixture { sender ->
        val row = attach("missing.bin")
        db.attachmentDao().update(row.copy(localPath = "missing-$name.enc"))
        db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title = "Unaffected", website = "", username = "fixture",
            password = security.encryptData("fixture")))
        withReceiver { receiver, peerDb ->
            receive(receiver, export(sender))
            assertEquals("Unaffected", peerDb.passwordEntryDao().getDeviceSyncLocalPasswords().single().title)
            assertEquals(NearbySkippedItem.Reason.ATTACHMENT, sender.localSkips.single().reason)
            assertEquals("missing-$name.enc", db.attachmentDao().getById(row.id)!!.localPath)
            db.attachmentDao().update(row)
            sender.pause()
            receive(receiver, export(sender))
            assertEquals(2, peerDb.passwordEntryDao().getDeviceSyncLocalPasswords().size)
            assertTrue(sender.localSkips.isEmpty())
        }
    }

    @Test fun invalidIncomingArchiveIsDeferredButOtherPayloadErrorsAndCancellationAbort() {
        val row = DevicePasswordShape.normalize(JSONObject(), "Synthetic", "")
        row.put("is_archived", true).put("archived_at", "123")
        assertEquals(NearbySkippedItem.Reason.ARCHIVE, nearbyIncomingIssue(row, true) { false }!!.reason)
        assertThrows(LanSyncException::class.java) { nearbyIncomingIssue(row, false) { false } }
        row.put("archived_at", 1L).put("is_archived", 1)
        assertThrows(LanSyncException::class.java) { nearbyIncomingIssue(row, true) { false } }
        row.put("is_archived", true).put("assets", org.json.JSONArray().put(JSONObject()
            .put("id", "a".repeat(64)).put("file_name", "fixture.png").put("media_type", "image/png").put("size", 7)))
        assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            nearbyIncomingIssue(row, true) { throw kotlinx.coroutines.CancellationException() }
        }
        assertThrows(LanSyncException::class.java) { nearbyIncomingIssue(row, true) { throw LanSyncException("invalid_asset") } }
    }

    @Test fun damagedKeyIdentifiesFileAndPreservesOriginalForRetry() = fixture { provider ->
        val row = attach("only.bin")
        val damaged = corruptKey(row)
        val failure = runCatching { export(provider) }.exceptionOrNull() as LanSyncException
        assertEquals("AEADBadTagException", failure.failureKind)
        assertEquals("asset_unavailable", failure.code)
        assertEquals("local_attachment", failure.operation)
        assertEquals(row.fileName, failure.recordName)
        assertFalse(failure.toString().contains(row.fileName))
        assertEquals(damaged, db.attachmentDao().getById(row.id))
        db.attachmentDao().update(row)
        provider.pause()
        verify(export(provider), row)
    }

    @Test fun unreadableFirstCopyUsesVerifiedSecondCopy() = fixture { provider ->
        val damaged = corruptKey(attach("a.bin"))
        val good = attach("b.bin")
        val sent = export(provider)
        verify(sent, good)
        val receiverDb = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val peerName = "$name-receiver"
        val store = DeviceSyncPreferenceStore(context, security, peerName).also { it.save(DeviceSyncPreferences()) }
        val receiver = DevicePasswordSyncProvider(context, security, store, receiverDb, File(root, "peer"), steam)
        fun peer(export: DevicePasswordExport) = JSONObject().put("pairing", JSONObject().put("content_key", export.contentKey))
        try {
            receiver.apply(sent.directory, peer(sent)) { false }
            val receivedId = receiverDb.passwordEntryDao().getDeviceSyncLocalPasswords().single().id
            val rows = receiverDb.attachmentDao().getAllByParent(receivedId)
            paths += rows.mapNotNull { it.localPath }
            assertEquals(listOf("a.bin", "b.bin"), rows.map { it.fileName }.sorted())
            for (row in rows) {
                val cek = AttachmentKeyVault(security).unwrap(requireNotNull(row.wrappedCek))
                try {
                    storage.openDecryptedStream(requireNotNull(row.localPath), cek).use { assertArrayEquals(bytes, it.readBytes()) }
                } finally { cek.fill(0) }
            }
            // Reopen the sender without a prepared transfer to exercise local fallback on apply.
            val reply = export(receiver)
            provider.pause()
            provider.apply(reply.directory, peer(reply)) { false }
        } finally {
            receiver.pause()
            receiverDb.close()
            context.deleteSharedPreferences(peerName)
        }
        assertEquals(damaged, db.attachmentDao().getById(damaged.id))
    }

    @Test fun lateFailurePreservesEarlierCompleteAttachment() = fixture { provider ->
        val prefix = "earlier".toByteArray()
        val earlier = attach("earlier.bin", prefix)
        val bad = attach("a.bin", bytes.copyOf().apply { this[lastIndex]++ })
        val good = attach("b.bin")
        assertTrue(requireNotNull(earlier.sha256Hex) < requireNotNull(good.sha256Hex))
        db.attachmentDao().update(bad.copy(sha256Hex = good.sha256Hex))
        val result = export(provider)
        verify(result, good)
        val descriptor = JSONObject().put("id", earlier.sha256Hex).put("size", earlier.sizeBytes)
        assertArrayEquals(prefix, DeviceAssetTransfer(result.directory, result.contentKey).read(descriptor))
    }

    @Test fun digestFailureAfterFirstChunkDoesNotPolluteTransfer() = fixture { provider ->
        val bad = attach("a.bin", bytes.copyOf().apply { this[lastIndex]++ })
        val good = attach("b.bin")
        db.attachmentDao().update(bad.copy(sha256Hex = good.sha256Hex))
        verify(export(provider), good)
    }
}

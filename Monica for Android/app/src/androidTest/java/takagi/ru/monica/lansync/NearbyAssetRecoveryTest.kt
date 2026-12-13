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

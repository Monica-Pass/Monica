package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.WebDavMdbxRemoteTransport
import takagi.ru.monica.workers.MdbxAutoSyncPreferences

/** Local loopback WebDAV, real native files on both sides, no manual upload. */
class MdbxAutomaticRemoteSyncTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true

    @Test fun remoteRepairUsesNativeLoginIdentityAndPreservesExplicitPlaintext() = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val local = fixture()
        val dao = database.localMdbxDatabaseDao()
        val source = requireNotNull(dao.getDatabaseById(local.databaseId))
        val repo = Mdbx2Repository(context, dao, security)
        val encoded = security.encryptData("legacy-value")
        val explicit = UUID.randomUUID().toString()
        try {
            val legacy = org.json.JSONObject().put("monica_entry_id", explicit).put("password_plain", encoded)
                .put("future", "keep").toString()
            val literal = org.json.JSONObject().put("monica_password_encoding", "plaintext-v1").put("password_plain", encoded).toString()
            uniffi.mdbx_ffi.openVault(local.file.path, vaultPassword, "repair-fixture").use { vault ->
                vault.executeWriteOperation(UUID.randomUUID().toString(), "seed", listOf(
                    uniffi.mdbx_ffi.MdbxWriteCommand.UpdateEntry(local.objectId, local.folderId, "login", "Legacy", legacy),
                    uniffi.mdbx_ffi.MdbxWriteCommand.CreateEntry(explicit, local.folderId, "login", "Literal", literal)))
            }
            dao.updateDatabase(source.copy(sourceType = MdbxSourceType.REMOTE_GOOGLE_DRIVE.name,
                filePath = "vault.mdbx", workingCopyPath = local.file.path, cacheCopyPath = local.file.path))
            assertEquals(1, repo.repairReadablePasswordCiphertexts(local.databaseId))
            assertEquals(0, repo.repairReadablePasswordCiphertexts(local.databaseId))
            uniffi.mdbx_ffi.openVault(local.file.path, vaultPassword, "repair-reader").use { vault ->
                val repaired = org.json.JSONObject(readMdbxNativeObject(vault, local.objectId).payload)
                assertEquals("legacy-value", repaired.getString("password_plain"))
                assertEquals("keep", repaired.getString("future"))
                assertEquals(encoded, org.json.JSONObject(readMdbxNativeObject(vault, explicit).payload).getString("password_plain"))
            }
        } finally { Mdbx2NativeReadSessions.updateForeground(false) }
    }

    @Test fun consecutiveNativeCreatesArriveInIndependentReplica() = runBlocking {
        val url = requireNotNull(InstrumentationRegistry.getArguments().getString("mdbxWebDavUrl"))
        require(java.net.URI(url).host == "127.0.0.1")
        val restore = Mdbx2RealWebDavInstrumentedTest().configureLoopbackHttpFixture(context, url, UUID.randomUUID().toString())
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val local = fixture()
        val peer = fixture()
        val dao = database.localMdbxDatabaseDao()
        val remoteDao = database.mdbxRemoteSourceDao()
        val root = File(context.cacheDir, "automatic-remote-${UUID.randomUUID()}")
        val path = "automatic-${UUID.randomUUID()}/vault.mdbx"
        val source = remoteDao.insertSource(MdbxRemoteSource(displayName = "Synthetic WebDAV", remotePath = path, baseUrl = url,
            usernameEncrypted = security.encryptData("synthetic"), passwordEncrypted = security.encryptData("synthetic")))
        val work = WorkManager.getInstance(context)
        val preferences = MdbxAutoSyncPreferences(context)
        val state = MdbxSyncStateStore(database.mdbxSyncStateDao())
        val repo = Mdbx2Repository(context, dao, security)
        val transport = WebDavMdbxRemoteTransport(url, "synthetic", "synthetic", strings = AppLocaleStringResolver(context))
        fun coordinator(id: String) = Mdbx2RemoteSyncCoordinator(File(root, id), Mdbx2RepositorySyncSessionProvider(repo), state)
        val sender = coordinator("sender")
        val receiver = coordinator("receiver")
        try {
            for (f in listOf(local, peer)) {
                val row = dao.getDatabaseById(f.databaseId)!!
                dao.updateDatabase(row.copy(sourceId = source, sourceType = MdbxSourceType.REMOTE_WEBDAV.name,
                    storageLocation = MdbxStorageLocation.REMOTE_WEBDAV.name, filePath = path,
                    workingCopyPath = f.file.path, cacheCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
            }
            sender.publishBootstrap(local.databaseId, path, transport)
            sender.downloadBootstrapTo(path, transport, peer.file)
            receiver.registerDownloadedBootstrap(peer.databaseId, path)
            // A previous process left a committed edit. A delayed durable job must not
            // prevent the foreground recovery from delivering it without another save.
            val pending = repo.saveNativeObjectLocally(local.databaseId, null, "Before restart", "login", LOGIN,
                targetCollectionId = local.folderId)
            val row = requireNotNull(dao.getDatabaseById(local.databaseId))
            assertEquals(MdbxSyncStatus.PENDING_UPLOAD.name, row.lastSyncStatus)
            val delayed = androidx.work.OneTimeWorkRequestBuilder<takagi.ru.monica.workers.MdbxAutoSyncWorker>()
                .setInitialDelay(2, java.util.concurrent.TimeUnit.MINUTES)
                .setInputData(androidx.work.workDataOf("database" to row.id))
                .build()
            work.enqueueUniqueWork("mdbx-auto-${row.id}", androidx.work.ExistingWorkPolicy.KEEP, delayed).result.get()
            assertTrue(preferences.setEnabled(row.id, true))
            // A process restart may leave the UI without a cached secure store. The delayed
            // worker cannot rescue this attempt, so recovery must prepare it off the main thread.
            takagi.ru.monica.security.PreparedSecureStore.invalidate()
            takagi.ru.monica.workers.MdbxAutoSyncWorker.recover(context, row, visible = true)
            withTimeout(20_000) {
                while (dao.getDatabaseById(row.id)?.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(50)
            }
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, work.getWorkInfoById(delayed.id).get()?.state)
            receiver.synchronize(peer.databaseId, path, transport)
            assertTrue(pending in repo.nativeBrowser(peer.databaseId).objects)
            val expected = mutableSetOf(local.objectId, pending)
            repeat(3) { index ->
                // The second create overlaps an existing manual task. A mutation
                // must replay after it, rather than being merged away as a poll.
                val entered = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                val manual = if (index == 1) launch(kotlinx.coroutines.Dispatchers.Default) {
                    takagi.ru.monica.sync.SyncTaskRunner.requestAndAwait(takagi.ru.monica.sync.SyncRequest(
                        requestId = "manual-fixture-${UUID.randomUUID()}",
                        target = takagi.ru.monica.sync.SyncTarget.MdbxVault(local.databaseId),
                        trigger = takagi.ru.monica.sync.SyncTrigger.MANUAL,
                        createdAtMillis = System.currentTimeMillis(),
                        priority = takagi.ru.monica.sync.SyncPriority.MANUAL,
                        mode = takagi.ru.monica.sync.SyncMode.SILENT
                    )) { entered.complete(Unit); release.await() }
                } else null
                if (manual != null) withTimeout(5_000) { entered.await() }
                val started = android.os.SystemClock.elapsedRealtime()
                try {
                    expected += repo.saveNativeObjectLocally(local.databaseId, null, "Automatic remote $index", "login", LOGIN,
                        targetCollectionId = local.folderId)
                    val localMs = android.os.SystemClock.elapsedRealtime() - started
                    InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                        putString("stream", "MDBX_SAVE index=$index localMs=$localMs\n")
                    })
                    if (manual != null) delay(700)
                } finally { release.complete(Unit); manual?.join() }
                withTimeout(20_000) {
                    while (dao.getDatabaseById(local.databaseId)!!.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(50)
                }
                val total = android.os.SystemClock.elapsedRealtime() - started
                InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply {
                    putString("stream", "MDBX_SYNC index=$index totalMs=$total\n")
                })
                receiver.synchronize(peer.databaseId, path, transport)
                assertTrue("Independent replica must receive every native create", repo.nativeBrowser(peer.databaseId).objects.keys.containsAll(expected))
            }

            // Two independent creates can leave a locally authored merge after the first
            // upload. The foreground task must finish that work even with a delayed worker.
            val fromPeer = repo.saveNativeObjectLocally(peer.databaseId, null, "Peer edit", "login", LOGIN,
                targetCollectionId = local.folderId)
            receiver.synchronize(peer.databaseId, path, transport)
            val fromLocal = repo.saveNativeObjectLocally(local.databaseId, null, "Concurrent local edit", "login", LOGIN,
                targetCollectionId = local.folderId)
            withTimeout(20_000) {
                while (dao.getDatabaseById(row.id)?.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(50)
            }
            val inventory = repo.withReadVaultForSync(row.id) { _, vault ->
                vault.incrementalSyncCheckpoint().commitInventory
            }
            assertEquals(inventory, state.read(row.id).syncedCommitInventory)
            assertEquals(androidx.work.WorkInfo.State.ENQUEUED, work.getWorkInfoById(delayed.id).get()?.state)
            receiver.synchronize(peer.databaseId, path, transport)
            expected += setOf(fromLocal, fromPeer)
            for (id in listOf(row.id, peer.databaseId)) {
                assertEquals(expected, repo.nativeBrowser(id).objects.keys)
            }
        } finally {
            preferences.setEnabled(local.databaseId, false)
            work.cancelUniqueWork("mdbx-auto-${local.databaseId}").result.get()
            for (f in listOf(local, peer)) state.delete(f.databaseId)
            remoteDao.deleteSourceById(source)
            root.deleteRecursively()
            Mdbx2NativeReadSessions.updateForeground(false)
            restore()
        }
    }
}

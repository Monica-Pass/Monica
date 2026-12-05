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
            preferences.setEnabled(local.databaseId, true)
            val expected = mutableSetOf(local.objectId)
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
                    if (manual != null) delay(700)
                } finally { release.complete(Unit); manual?.join() }
                withTimeout(20_000) {
                    while (dao.getDatabaseById(local.databaseId)!!.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(50)
                }
                println("MDBX automatic remote create $index completed in ${android.os.SystemClock.elapsedRealtime() - started}ms")
                receiver.synchronize(peer.databaseId, path, transport)
                assertTrue("Independent replica must receive every native create", repo.nativeBrowser(peer.databaseId).objects.keys.containsAll(expected))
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

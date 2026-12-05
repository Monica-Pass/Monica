package takagi.ru.monica.repository

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*

/** Diagnostic timings, not wall-clock pass thresholds. Synthetic content only. */
class MdbxCreatePathTimingTest : MdbxAutofillFixture() {
    @Test fun measureSmallInternalAndExternal() = measure(0)
    @Test fun measureFiveHundredHistoricalEntries() = measure(500)

    private fun measure(seedCount: Int): Unit = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI)
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        val repo = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security,
            database.passwordEntryDao(), database.secureItemDao(), database.customFieldDao())
        val seed = openVault(f.file.path, vaultPassword, "synthetic-timing-setup")
        try {
            repeat(seedCount) { index ->
                seed.executeWriteOperation(UUID.randomUUID().toString(), "synthetic-seed",
                    listOf(MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Synthetic $index", LOGIN)))
            }
        } finally { seed.close() }
        val rows = JSONArray()
        val ids = mutableListOf<String>()
        fun now() = SystemClock.elapsedRealtimeNanos()
        fun ms(start: Long) = (now() - start) / 1_000_000.0
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val resolver = context.contentResolver
        val snapshot = File(context.cacheDir, "create-timing-${UUID.randomUUID()}.mdbx")
        try {
            for (external in listOf(false, true)) {
                if (external) {
                    Mdbx2NativeReadSessions.invalidate(f.databaseId)
                    resolver.call(uri, "write-fault", "disabled", null)
                    createPortableBackup(f.file.path, snapshot.path)
                    resolver.openOutputStream(uri, "wt")!!.use { out -> snapshot.inputStream().use { it.copyTo(out) } }
                    val source = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
                    database.localMdbxDatabaseDao().updateDatabase(source.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                        filePath = uri.toString(), workingCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
                }
                val sampleCount = InstrumentationRegistry.getArguments().getString("mdbxHotSamples")?.toIntOrNull()?.coerceIn(3, 60) ?: 3
                for (cold in List(sampleCount + 1) { it == 0 }) {
                    if (cold) Mdbx2NativeReadSessions.invalidate(f.databaseId)
                    var beforeBody = 0.0
                    var native = 0.0
                    var endBody = 0L
                    val start = now()
                    sessions.withMutatingVault(f.databaseId) { _, v ->
                        beforeBody = ms(start)
                        val id = UUID.randomUUID().toString()
                        val write = now()
                        v.commitNativeOperation(v.getVaultRevision(), "synthetic-timing-create",
                            listOf(MdbxWriteCommand.CreateEntry(id, f.folderId, "login", "Synthetic measured", LOGIN)))
                        native = ms(write)
                        ids += id
                        endBody = now()
                    }
                    rows.put(JSONObject().put("external", external).put("cold", cold).put("phase", "session")
                        .put("beforeBodyMs", beforeBody).put("nativeMs", native).put("finalizeMs", ms(endBody)).put("totalMs", ms(start)))
                    // Also time the actual generic manager save, including durable intent and receipt confirmation.
                    if (cold) Mdbx2NativeReadSessions.invalidate(f.databaseId)
                    val create = now()
                    val id = repo.saveNativeObject(f.databaseId, null, "Synthetic manager", "login", LOGIN, targetCollectionId = f.folderId)
                    rows.put(JSONObject().put("external", external).put("cold", cold).put("phase", "managerSave").put("totalMs", ms(create)))
                    ids += id
                    val detail = now()
                    assertEquals(id, repo.nativeObject(f.databaseId, id).summary.id)
                    rows.put(JSONObject().put("external", external).put("cold", cold).put("phase", "detail").put("totalMs", ms(detail)))
                    val list = now()
                    assertTrue(repo.nativeBrowser(f.databaseId).objects.keys.containsAll(ids))
                    rows.put(JSONObject().put("external", external).put("cold", cold).put("phase", "browser").put("totalMs", ms(list)))
                }
                // The session and manager above use different executor instances, so each
                // observes an external publication by the other. Separate same-writer saves
                // to avoid attributing remote merge cost to every ordinary save.
                repeat(sampleCount) {
                    val start = now()
                    val id = repo.saveNativeObject(f.databaseId, null, "Synthetic consecutive", "login", LOGIN, targetCollectionId = f.folderId)
                    rows.put(JSONObject().put("external", external).put("cold", false)
                        .put("phase", "managerConsecutiveSave").put("totalMs", ms(start)))
                    ids += id
                }
            }
            // Verify the published file, independently of the retained handle and working copy.
            Mdbx2NativeReadSessions.invalidate(f.databaseId)
            resolver.openInputStream(uri)!!.use { input -> snapshot.outputStream().use { input.copyTo(it) } }
            val peer = openVault(snapshot.path, vaultPassword, "synthetic-timing-readback")
            try { ids.forEach { assertNotNull(peer.getObjectSummary(it)) } }
            finally { peer.close() }
            File(context.filesDir, "mdbx-create-path-$seedCount.json").writeText(JSONObject()
                .put("seedObjects", seedCount + 1).put("seedIndividualCommits", seedCount)
                .put("mode", "MULTI").put("api", android.os.Build.VERSION.SDK_INT).put("samples", rows).toString(2))
        } finally {
            Mdbx2NativeReadSessions.updateForeground(false)
            resolver.delete(uri, null, null)
            listOf(snapshot, File(snapshot.path + "-wal"), File(snapshot.path + "-shm")).forEach { it.delete() }
            SessionManager.markLocked()
        }
    }
}

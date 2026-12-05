package takagi.ru.monica.repository

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

/** Same native history, three writer topologies, separate local and final publication boundaries. */
class MdbxQueuedSaveTimingTest : MdbxAutofillFixture() {
    @Test fun measureThreeWritersAndVerifyPublishedUnion() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val results = JSONArray()
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val resolver = context.contentResolver
        val snapshot = File(context.cacheDir, "queued-timing-${UUID.randomUUID()}.mdbx")
        val sampleCount = InstrumentationRegistry.getArguments().getString("mdbxHotSamples")?.toIntOrNull() ?: 30
        fun now() = SystemClock.elapsedRealtimeNanos()
        fun ms(start: Long) = (now() - start) / 1_000_000.0
        try {
            resolver.call(uri, "write-fault", "disabled", null)
            for (topology in listOf("same-instance", "same-copy-two-instances", "independent-copies")) {
                val f = fixture(mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI)
                val seed = openVault(f.file.path, vaultPassword, "queued-timing-seed")
                try {
                    repeat(500) { seed.executeWriteOperation(UUID.randomUUID().toString(), "seed", listOf(
                        MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Synthetic", LOGIN))) }
                } finally { seed.close() }
                snapshot.delete(); createPortableBackup(f.file.path, snapshot.path)
                resolver.openOutputStream(uri, "wt")!!.use { output -> snapshot.inputStream().use { it.copyTo(output) } }
                val dao = database.localMdbxDatabaseDao()
                val a = dao.getDatabaseById(f.databaseId)!!
                dao.updateDatabase(a.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name, filePath = uri.toString(),
                    workingCopyPath = f.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
                val second = if (topology == "independent-copies") {
                    val other = fixture(mode = uniffi.mdbx_ffi.MdbxTigaMode.MULTI)
                    snapshot.copyTo(other.file, overwrite = true)
                    val b = dao.getDatabaseById(other.databaseId)!!
                    dao.updateDatabase(b.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name, filePath = uri.toString(),
                        workingCopyPath = other.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
                    other.databaseId
                } else f.databaseId
                val firstRepo = Mdbx2Repository(context, dao, security)
                val secondRepo = if (topology == "same-instance") firstRepo else Mdbx2Repository(context, dao, security)
                val queue = MdbxExternalPublicationQueue(context, dao, security)
                val ids = mutableSetOf<String>()
                repeat(sampleCount + 1) { sample ->
                    val databaseId = if (sample % 2 == 0) f.databaseId else second
                    val repo = if (sample % 2 == 0) firstRepo else secondRepo
                    val start = now()
                    val id = repo.saveNativeObjectLocally(databaseId, null, "Measured", "login", LOGIN, targetCollectionId = f.folderId)
                    val local = ms(start)
                    ids += id
                    val stages = JSONObject()
                    assertTrue(queue.flush(databaseId) { stages.put(it, ms(start)) })
                    results.put(JSONObject().put("topology", topology).put("cold", sample == 0)
                        .put("localReturnMs", local).put("totalPublishedMs", ms(start)).put("stages", stages))
                }
                Mdbx2NativeReadSessions.clear()
                resolver.openInputStream(uri)!!.use { input -> snapshot.outputStream().use { input.copyTo(it) } }
                val peer = openVault(snapshot.path, vaultPassword, "independent-queued-readback")
                try { ids.forEach { assertNotNull(peer.getObjectSummary(it)) } }
                finally { peer.close() }
                assertEquals(sampleCount + 1, ids.size)
            }
            File(context.filesDir, "mdbx-queued-save-timings.json").writeText(JSONObject()
                .put("seedIndividualCommits", 500).put("samples", results).toString(2))
        } finally { resolver.delete(uri, null, null); snapshot.delete() }
    }
}

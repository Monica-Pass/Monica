package takagi.ru.monica.repository

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.MdbxTigaMode
import uniffi.mdbx_ffi.MdbxWriteCommand
import uniffi.mdbx_ffi.openVault

/** Real native reads on synthetic data. Reports costs; does not hide slow results with thresholds. */
class MdbxDetailPathTimingTest : MdbxAutofillFixture() {
    @After fun revoke() {
        Mdbx2NativeReadSessions.updateForeground(false)
        SessionManager.markLocked()
    }

    @Test fun measureNoUnrelatedEntries() = measure(0)
    @Test fun measureOneHundredUnrelatedEntries() = measure(100)
    @Test fun measureFiveHundredUnrelatedEntries() = measure(500)

    private fun measure(unrelated: Int): Unit = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(mode = MdbxTigaMode.MULTI)
        val peer = openVault(f.file.path, vaultPassword, "detail-diagnostic-seed")
        try {
            // Fixed-size batches keep history count separate from the number of visible entries.
            (0 until unrelated).chunked(50).forEach { batch ->
                peer.executeWriteOperation(UUID.randomUUID().toString(), "synthetic-detail-seed", batch.map { index ->
                    MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Unrelated $index", LOGIN)
                })
            }
        } finally { peer.close() }
        val owner = PasswordEntry(title = "Stale projection", website = "", username = "", password = "",
            mdbxDatabaseId = f.databaseId, replicaGroupId = f.objectId)
        val row = owner.copy(id = database.passwordEntryDao().insertPasswordEntry(owner))
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        val results = JSONArray()
        fun now() = SystemClock.elapsedRealtimeNanos()
        fun ms(start: Long) = (now() - start) / 1_000_000.0
        for (grouped in listOf(false, true)) {
            if (grouped) {
                Mdbx2NativeReadSessions.invalidate(f.databaseId)
                replace(f, payload = LOGIN.dropLast(1) + ",\"password_group_id\":\"synthetic-single-member-group\"}")
            }
            // Establish the same warm, authorized connection for all compared paths.
            sessions.withNativeReadVault(f.databaseId) { _, vault -> readMdbxNativeObject(vault, f.objectId) }
            repeat(3) { sample ->
                var checkpointMs = 0.0
                var bodyMs = 0.0
                val directAt = now()
                sessions.withNativeReadVault(f.databaseId) { _, vault ->
                    val checkpointAt = now()
                    vault.incrementalSyncCheckpoint()
                    checkpointMs = ms(checkpointAt)
                    val bodyAt = now()
                    assertEquals(f.objectId, readMdbxNativeObject(vault, f.objectId).summary.id)
                    bodyMs = ms(bodyAt)
                }
                val directMs = ms(directAt)
                var reads = 0
                var objectMs = 0.0
                val editor = MdbxPasswordEditor(context, database, security) { vault, id ->
                    val start = now()
                    readMdbxNativeObject(vault, id).also { reads++; objectMs += ms(start) }
                }
                val authorization = editor.begin()
                try {
                    val editorAt = now()
                    val loaded = editor.load(row)
                    val editorMs = ms(editorAt)
                    val editorReads = reads
                    val editorObjectMs = objectMs
                    assertEquals("native-user", loaded.username)
                    assertEquals("native-secret", security.decryptData(loaded.password))
                    assertEquals(1, editor.entries().size)
                    reads = 0; objectMs = 0.0
                    val actionAt = now()
                    val actionLoaded = editor.loadForAction(row)
                    val actionMs = ms(actionAt)
                    assertEquals("native-user", actionLoaded.username)
                    assertEquals("native-secret", security.decryptData(actionLoaded.password))
                    // Records current behavior without treating an O(N) read as an acceptable budget.
                    results.put(JSONObject().put("grouped", grouped).put("sample", sample)
                        .put("unrelated", unrelated).put("directTotalMs", directMs)
                        .put("directObjectMs", bodyMs).put("oneCheckpointMs", checkpointMs)
                        .put("editorTotalMs", editorMs).put("disclosedObjects", editorReads)
                        .put("allObjectReadMs", editorObjectMs).put("retainedGroupMembers", editor.entries().size)
                        .put("actionTotalMs", actionMs).put("actionDisclosedObjects", reads)
                        .put("actionObjectReadMs", objectMs))
                } finally { authorization.close() }
            }
        }
        val output = JSONObject().put("mode", "MULTI").put("unrelated", unrelated)
            .put("samples", results).toString(2)
        File(context.filesDir, "mdbx-detail-path-$unrelated.json").writeText(output)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
            putString("stream", "MDBX_DETAIL_PATH unrelated=$unrelated $results\n")
        })
    }
}

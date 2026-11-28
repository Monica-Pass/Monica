package takagi.ru.monica.repository

import android.os.SystemClock
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*

/** Synthetic stage timings only; never records credentials, payloads or paths. */
class MdbxSaveLatencyTest : MdbxAutofillFixture() {
    @Test fun authorizedEditReusesNativeSessionAndLockDiscardsIt() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture()
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        try {
            val first = sessions.withNativeReadVault(f.databaseId) { _, vault ->
                assertTrue(vault.readSessionRemainingSecs(MdbxTigaScope(MdbxTigaScopeType.VAULT, null)) > 1uL)
                vault
            }
            sessions.flushExternalWorkingCopy(f.databaseId, onlyIfPending = true)
            sessions.withMutatingVault(f.databaseId) { _, vault ->
                assertSame("An authorized edit must not repeat the vault unlock", first, vault)
                vault.commitNativeOperation(vault.getVaultRevision(), "session-fixture",
                    listOf(MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Synthetic", LOGIN)))
            }
            sessions.withNativeReadVault(f.databaseId) { _, vault -> assertSame(first, vault) }
            Mdbx2NativeReadSessions.updateForeground(false)
            Mdbx2NativeReadSessions.updateForeground(true)
            sessions.withNativeReadVault(f.databaseId) { _, vault -> assertNotSame(first, vault) }
        } finally { Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked() }
    }

    @Test fun measureNativeCommitSessionAndEditorSave() = measureSave(MdbxTigaMode.SKY)
    @Test fun measureMultiSave() = measureSave(MdbxTigaMode.MULTI)
    @Test fun powerDisclosurePolicyIsNotRelaxedByReuse() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture(mode = MdbxTigaMode.POWER)
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        try {
            // This fixture has password-only assurance; POWER requires stronger disclosure.
            repeat(2) {
                val failure = runCatching { sessions.withNativeReadVault(f.databaseId) { _, v ->
                    readMdbxNativeObject(v, f.objectId)
                } }.exceptionOrNull()
                assertTrue(failure is IllegalStateException)
                assertEquals("MDBX object disclosure was not authorized", failure?.message)
            }
        } finally { Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked() }
    }

    @Test fun replacementAndChangedCredentialsCannotReuseOldHandle() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture()
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        try {
            val first = sessions.withNativeReadVault(f.databaseId) { _, v -> v }
            val source = requireNotNull(database.localMdbxDatabaseDao().getDatabaseById(f.databaseId))
            database.localMdbxDatabaseDao().updateDatabase(source.copy(encryptedPassword = security.encryptData("wrong-synthetic")))
            var entered = false
            assertTrue(runCatching { sessions.withMutatingVault(f.databaseId) { _, _ -> entered = true } }.isFailure)
            assertFalse(entered)
            database.localMdbxDatabaseDao().updateDatabase(source)
            sessions.withNativeReadVault(f.databaseId) { _, v -> assertNotSame(first, v) }
            val other = fixture()
            database.localMdbxDatabaseDao().updateDatabase(source.copy(filePath = other.file.path))
            sessions.withMutatingVault(f.databaseId) { _, v ->
                assertNotSame(first, v)
                assertNull(v.getObjectSummary(f.objectId))
                assertNotNull(v.getObjectSummary(other.objectId))
            }
        } finally { Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked() }
    }

    @Test fun retainedWriterStillRejectsIndependentRevisionAndDiscardsFailedSession() = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val f = fixture()
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        try {
            val first = sessions.withNativeReadVault(f.databaseId) { _, v -> v }
            val failure = runCatching { sessions.withMutatingVault(f.databaseId) { _, v ->
                assertSame(first, v)
                val revision = v.getVaultRevision()
                replace(f, payload = LOGIN.replace("native-secret", "peer-synthetic"))
                v.commitNativeOperation(revision, "stale-fixture", listOf(MdbxWriteCommand.UpdateEntry(
                    f.objectId, f.folderId, "login", "Stale overwrite", LOGIN)))
            } }.exceptionOrNull()
            assertTrue(failure is MdbxNativeWriteNotApplied)
            assertEquals(MdbxNativeWriteFailureCode.REVISION_CONFLICT, (failure as MdbxNativeWriteNotApplied).code)
            sessions.withNativeReadVault(f.databaseId) { _, v ->
                assertNotSame(first, v)
                assertTrue(readMdbxNativeObject(v, f.objectId).payload.contains("peer-synthetic"))
            }
        } finally { Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked() }
    }

    private fun measureSave(mode: MdbxTigaMode) = runBlocking {
        SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
        val samples = JSONArray()
        val f = fixture(mode = mode)
        val sessions = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
        fun now() = SystemClock.elapsedRealtimeNanos()
        fun ms(start: Long) = (now() - start) / 1_000_000.0
        val editor = MdbxPasswordEditor(context, database, security)
        val lease = editor.begin()
        try {
            repeat(3) { index ->
                var opened = 0.0; var nativeMs = 0.0; var bodyFinished = 0L
                val start = now()
                sessions.withMutatingVault(f.databaseId) { _, vault ->
                    opened = ms(start)
                    val write = now()
                    vault.commitNativeOperation(vault.getVaultRevision(), "latency-fixture",
                        listOf(MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId,
                            "login", "Synthetic timing", LOGIN)))
                    nativeMs = ms(write); bodyFinished = now()
                }
                samples.put(JSONObject().put("phase", "session").put("index", index)
                    .put("beforeBodyMs", opened).put("nativeMs", nativeMs)
                    .put("finalizeMs", ms(bodyFinished)).put("totalMs", ms(start)))
                val draft = PasswordEntry(title = "Synthetic timing", website = "https://synthetic.example",
                    username = "synthetic", password = "synthetic", mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId)
                val createStart = now()
                val created = editor.save(f.databaseId, listOf(draft to emptyList())).single()
                samples.put(JSONObject().put("phase", "create").put("index", index).put("totalMs", ms(createStart)))
                val editStart = now()
                editor.save(f.databaseId, listOf(created.copy(notes = "Synthetic edit") to emptyList()))
                samples.put(JSONObject().put("phase", "edit").put("index", index).put("totalMs", ms(editStart)))
                val store = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security,
                    database.passwordEntryDao(), database.secureItemDao(), database.customFieldDao())
                val nativeEditorStart = now()
                val nativeId = store.saveNativeObject(f.databaseId, null, "Synthetic native editor", "login", LOGIN,
                    targetCollectionId = f.folderId)
                samples.put(JSONObject().put("phase", "nativeEditorCreate").put("index", index).put("totalMs", ms(nativeEditorStart)))
                val refreshStart = now()
                store.nativeBrowser(f.databaseId)
                sessions.withNativeReadVault(f.databaseId) { _, v -> assertEquals(nativeId, readMdbxNativeObject(v, nativeId).summary.id) }
                samples.put(JSONObject().put("phase", "nativeEditorRefresh").put("index", index).put("totalMs", ms(refreshStart)))
            }
            // Independent handle proves the measured saves actually persisted.
            val peer = openVault(f.file.path, vaultPassword, "latency-independent-reader")
            try { assertTrue(peer.listObjectSummaries(f.folderId, null, 100u, null).items.size >= 7) }
            finally { peer.close() }
            val report = JSONObject().put("api", android.os.Build.VERSION.SDK_INT).put("mode", mode.name).put("samples", samples)
            File(context.filesDir, "mdbx-save-latency-${mode.name}.json").writeText(report.toString(2))
            println("MDBX_SYNTHETIC_SAVE_TIMINGS " + report.toString())
        } finally {
            lease.close(); Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked()
        }
    }
}

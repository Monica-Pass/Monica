package takagi.ru.monica.repository

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.autofill_ng.AutofillScope
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

/** Real native commits and isolated synthetic registrations; no production vaults. */
class MdbxClientCompletionTest : MdbxAutofillFixture() {
    private fun unlock() { SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true) }
    private fun repository() = Mdbx2Repository(context, database.localMdbxDatabaseDao(), security,
        database.passwordEntryDao(), database.secureItemDao(), database.customFieldDao())
    private fun sessions() = Mdbx2VaultSessionExecutor(context, database.localMdbxDatabaseDao(), security)
    private fun <T> peer(f: Fixture, action: (MdbxVault) -> T): T {
        val vault = openVault(f.file.path, vaultPassword, "completion-independent")
        return try { action(vault) } finally { vault.close() }
    }

    private suspend fun queuedIntentMustExpire(snapshot: Boolean) = coroutineScope {
        unlock(); val f = fixture(); val repo = repository()
        val before = peer(f) { it.diagnosticsSummary().commitCount }
        val held = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val holder = launch(Dispatchers.IO) {
            sessions().withVault(f.databaseId) { _, _ -> held.complete(Unit); release.await() }
        }
        held.await()
        val started = CompletableDeferred<Unit>()
        val action = async(Dispatchers.IO) {
            started.complete(Unit)
            runCatching {
                if (snapshot) repo.createSnapshot(f.databaseId, "Expired intent", true, false)
                else repo.createFolder(f.databaseId, "Expired intent", null)
            }
        }
        try {
            started.await(); delay(250)
            assertFalse("The request must still be waiting for the native session", action.isCompleted)
            Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked()
            unlock() // An old queued request must not inherit this new authorization.
        } finally { release.complete(Unit) }
        holder.join()
        assertTrue("Queued user intent survived background/lock/reunlock", action.await().isFailure)
        assertEquals(before, peer(f) { it.diagnosticsSummary().commitCount })
        if (snapshot) assertTrue(repo.listSnapshots(f.databaseId).none { it.name == "Expired intent" })
    }

    @Test fun queuedFolderCreateCannotInheritReunlock() = runBlocking { queuedIntentMustExpire(false) }
    @Test fun queuedSnapshotCannotInheritReunlock() = runBlocking { queuedIntentMustExpire(true) }

    @Test fun queuedPasswordCreateCannotInheritNewEditorSession() = runBlocking {
        unlock(); val f = fixture(); val editor = MdbxPasswordEditor(context, database, security)
        val firstSession = editor.begin()
        val before = peer(f) { it.diagnosticsSummary().commitCount }
        val held = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val journal = MdbxOperationJournal(context, security, "password")
        val holder = launch(Dispatchers.IO) { journal.withLock(f.databaseId) { held.complete(Unit); release.await() } }
        held.await()
        val request = async(Dispatchers.IO) { runCatching { editor.saveLocally(f.databaseId, listOf(
            takagi.ru.monica.data.PasswordEntry(title = "Expired typed create", username = "synthetic", password = "synthetic",
                website = "", mdbxDatabaseId = f.databaseId, mdbxFolderId = f.folderId) to emptyList())) } }
        var reopened: AutoCloseable? = null
        try {
            delay(250); assertFalse(request.isCompleted)
            Mdbx2NativeReadSessions.updateForeground(false); SessionManager.markLocked(); unlock()
            reopened = editor.begin()
        } finally { release.complete(Unit) }
        try {
            holder.join(); assertTrue("Old queued create inherited a new editor session", request.await().isFailure)
            assertEquals(before, peer(f) { it.diagnosticsSummary().commitCount })
        } finally { firstSession.close(); reopened?.close() }
    }

    @Test fun managerAcknowledgementAfterSourceSwitchPreservesExactJournal() = runBlocking {
        unlock(); val source = fixture(); val target = fixture(); val replacement = fixture(); val repo = repository()
        val value = repo.managerCapture(source.databaseId, source.objectId)
        val original = database.localMdbxDatabaseDao().getDatabaseById(target.databaseId)!!
        val journalFile = File(context.noBackupFilesDir, "mdbx-operation-journal/manager/${target.databaseId}.json.enc")
        try {
            val id = repo.managerCopy(target.databaseId, value, target.folderId)
            val bytes = journalFile.readBytes()
            database.localMdbxDatabaseDao().updateDatabase(original.copy(filePath = replacement.file.path))
            val result = runCatching { repo.managerCompleteCopy(target.databaseId, id) }
            assertTrue("Acknowledgement must reject another registered source", result.isFailure)
            assertArrayEquals(bytes, journalFile.readBytes())
        } finally {
            database.localMdbxDatabaseDao().updateDatabase(original)
            value.clear(); journalFile.delete(); Mdbx2NativeReadSessions.clear()
        }
    }

    @Test fun unreadableLoginKeepsReadableCandidatesButMarksLibraryIncomplete() = runBlocking {
        val f = fixture()
        peer(f) { it.executeWriteOperation(UUID.randomUUID().toString(), "synthetic-malformed-login", listOf(
            MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), f.folderId, "login", "Unreadable login", "{\"username\":17}"))) }
        val reader = source()
        val rows = reader.load(AutofillScope.Mdbx(f.databaseId))
        assertEquals(1, rows.size)
        assertEquals(setOf(f.databaseId), reader.unavailableMdbxDatabaseIds)
    }

    @Test fun folderRetryAfterPublicationFailureReusesNativeIdentity() = runBlocking {
        unlock(); val f = fixture(); val repo = repository()
        val uri = StaleSizeContentProvider.uriFor(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context, false)
        val backup = File(context.cacheDir, "completion-folder-${UUID.randomUUID()}.mdbx")
        fun fault(enabled: Boolean) { context.contentResolver.call(uri, "write-fault", if (enabled) "enabled" else "disabled", null) }
        try {
            fault(false); createPortableBackup(f.file.path, backup.path)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> backup.inputStream().use { it.copyTo(out) } }
            val original = database.localMdbxDatabaseDao().getDatabaseById(f.databaseId)!!
            database.localMdbxDatabaseDao().updateDatabase(original.copy(
                sourceType = takagi.ru.monica.data.MdbxSourceType.LOCAL_EXTERNAL.name, filePath = uri.toString(),
                workingCopyPath = f.file.path, lastSyncStatus = takagi.ru.monica.data.MdbxSyncStatus.IN_SYNC.name))
            fault(true)
            assertTrue(runCatching { repo.createFolder(f.databaseId, "Retry folder", f.folderId) }.isFailure)
            val first = repo.listFolders(f.databaseId).single { it.name == "Retry folder" }.folderId
            val commits = peer(f) { it.diagnosticsSummary().commitCount }
            fault(false)
            assertEquals(first, repo.createFolder(f.databaseId, "Retry folder", f.folderId).folderId)
            assertEquals(commits, peer(f) { it.diagnosticsSummary().commitCount })
            assertEquals(1, repo.listFolders(f.databaseId).count { it.name == "Retry folder" })
        } finally {
            fault(false); context.contentResolver.delete(uri, null, null); backup.delete()
            File(context.noBackupFilesDir, "mdbx-operation-journal/folder/${f.databaseId}.json.enc").delete()
            Mdbx2NativeReadSessions.clear()
        }
    }
}

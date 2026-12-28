package takagi.ru.monica.repository

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.MdbxViewModel
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

/** Exercises the actual editor -> scheduler -> worker -> SAF bytes, without manual flush. */
class MdbxAutomaticPublicationTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true

    @Test fun consecutiveNativeCreatesPublishWithoutManualSync() = exercise(false)

    @Test fun newSaveAfterProviderRecoversDoesNotWaitForPreviousBackoff() = exercise(true)

    @Test fun transientOpenFailureDuringBackoffRecoversWithoutAnotherSave() = exercise(true, failOnce = true)

    @Test fun lockBeforeQueuedPublicationDefersUntilUnlockRecovery() = exercise(false, "lock")

    @Test fun backgroundBeforeQueuedPublicationDefersUntilForegroundRecovery() = exercise(false, "background")

    @Test fun visibleExternalVaultPublishesInterruptedSave() = exercise(open = Open.INTERRUPTED_SAVE)

    @Test fun firstPasswordDuringColdOpenReachesExternalDocument() = exercise(open = Open.COLD)

    @Test fun firstPasswordAfterReopeningVerifiedDocumentPublishesAutomatically() = exercise(open = Open.REOPEN)

    @Test fun manualSyncAfterReopenDoesNotRewriteUnchangedDocument() = exercise(open = Open.MANUAL)

    private enum class Open { COLD, REOPEN, MANUAL, INTERRUPTED_SAVE }

    private fun exercise(
        recoverFromFailure: Boolean = false,
        revoke: String? = null,
        open: Open? = null,
        failOnce: Boolean = false
    ) = runBlocking {
        SessionManager.markUnlocked()
        Mdbx2NativeReadSessions.updateForeground(true)
        val fixture = fixture(mode = MdbxTigaMode.MULTI)
        val uri = StaleSizeContentProvider.uriFor(InstrumentationRegistry.getInstrumentation().context, false)
        val copy = File(context.cacheDir, "automatic-readback-${UUID.randomUUID()}.mdbx")
        val dao = database.localMdbxDatabaseDao()
        val work = WorkManager.getInstance(context)
        val name = "mdbx-external-${fixture.databaseId}"
        fun readTarget(): Set<String> {
            context.contentResolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { input.copyTo(it) } }
            val native = openVault(copy.path, vaultPassword, "automatic-readback")
            return try { readMdbxNativeBrowser(native).objects.keys } finally { native.close() }
        }
        try {
            context.contentResolver.call(uri, "write-fault", "disabled", null)
            if (open == Open.COLD || open == Open.REOPEN) {
                val seed = openVault(fixture.file.path, vaultPassword, "cold-open-seed")
                try {
                    repeat(152) {
                        seed.executeWriteOperation(UUID.randomUUID().toString(), "seed", List(4) {
                            MdbxWriteCommand.CreateEntry(UUID.randomUUID().toString(), fixture.folderId, "login", "Synthetic", LOGIN)
                        })
                    }
                } finally { seed.close() }
            }
            createPortableBackup(fixture.file.path, copy.path)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> copy.inputStream().use { it.copyTo(out) } }
            val row = dao.getDatabaseById(fixture.databaseId)!!
            dao.updateDatabase(row.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                filePath = uri.toString(), workingCopyPath = fixture.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
            val expected = mutableSetOf(fixture.objectId)
            if (open == Open.REOPEN || open == Open.MANUAL) {
                val queue = MdbxExternalPublicationQueue(context, dao, security)
                assertTrue(queue.flush(row.id))
                Mdbx2NativeReadSessions.clear()
                MdbxExternalPublicationBaselines.invalidate(MdbxOperationJournal.source(dao.getDatabaseById(row.id)!!))
            }
            if (open != null) {
                val model = MdbxViewModel(context.applicationContext as android.app.Application, dao,
                    database.mdbxRemoteSourceDao(), database.passwordEntryDao(), database.secureItemDao(),
                    database.passkeyDao(), database.attachmentDao(), database.customFieldDao(), security, backgroundOnly = true)
                try {
                    val started = android.os.SystemClock.elapsedRealtime()
                    if (open == Open.MANUAL) {
                        context.contentResolver.call(uri, "write-fault", "enabled", null)
                        try {
                            model.syncVault(row.id)
                            withTimeout(15_000) {
                                while (model.operationState.value is MdbxViewModel.OperationState.Idle ||
                                    model.operationState.value is MdbxViewModel.OperationState.Loading) delay(50)
                            }
                            assertTrue(model.operationState.value is MdbxViewModel.OperationState.Success)
                            assertEquals(expected, readTarget())
                        } finally { context.contentResolver.call(uri, "write-fault", "disabled", null) }
                        return@runBlocking
                    }
                    if (open == Open.INTERRUPTED_SAVE) {
                        // A process died after its native commit, before it could enqueue publication.
                        val id = UUID.randomUUID().toString()
                        val writer = openVault(fixture.file.path, vaultPassword, "interrupted-save")
                        try {
                            writer.executeWriteOperation(UUID.randomUUID().toString(), "pending", listOf(
                                MdbxWriteCommand.CreateEntry(id, fixture.folderId, "login", "Pending", LOGIN)))
                        } finally { writer.close() }
                        expected += id
                        dao.updateSyncStatus(row.id, MdbxSyncStatus.PENDING_UPLOAD.name, null)
                        model.autoSyncVisibleVault(row.id)
                    } else {
                        model.activateMdbxDatabase(row.id, fromList = true)
                        model.autoSyncVisibleVault(row.id)
                        delay(350)
                        val editor = MdbxPasswordEditor(context, database, security)
                        val draft = PasswordEntry(title = "First password", website = "", username = "", password = "",
                            mdbxDatabaseId = row.id, mdbxFolderId = fixture.folderId)
                        val saveStarted = android.os.SystemClock.elapsedRealtime()
                        val saved = editor.begin().use { editor.saveLocally(row.id, listOf(draft to emptyList())).single() }
                        expected += requireNotNull(MdbxNativeReference.decode(saved.mdbxNativeRef)).objectId
                        android.util.Log.i("MdbxOpenTest", "firstSaveMs=${android.os.SystemClock.elapsedRealtime() - saveStarted}")
                    }
                    withTimeout(15_000) {
                        while (model.pendingSyncCounts.value[row.id] == null ||
                            dao.getDatabaseById(row.id)?.lastSyncStatus != MdbxSyncStatus.IN_SYNC.name) delay(50)
                    }
                    assertTrue("The selected document must contain the saved password", readTarget().containsAll(expected))
                    android.util.Log.i("MdbxOpenTest", "open=$open readbackMs=${android.os.SystemClock.elapsedRealtime() - started}")
                } finally { model.viewModelScope.cancel() }
                return@runBlocking
            }
            if (recoverFromFailure) {
                context.contentResolver.call(uri, "write-fault", "enabled", null)
                expected += Mdbx2Repository(context, dao, security).saveNativeObjectLocally(fixture.databaseId,
                    null, "While unavailable", "login", LOGIN, targetCollectionId = fixture.folderId)
                // The old provider-open failure loops for 30 seconds before worker backoff.
                withTimeout(45_000) {
                    while (work.getWorkInfosForUniqueWork(name).get().none {
                        it.runAttemptCount > 0 && it.state == androidx.work.WorkInfo.State.ENQUEUED
                    }) delay(100)
                }
                context.contentResolver.call(uri, "write-fault", if (failOnce) "once" else "disabled", null)
            }
            repeat(3) { index ->
                val started = android.os.SystemClock.elapsedRealtime()
                val id = Mdbx2Repository(context, dao, security).saveNativeObjectLocally(fixture.databaseId,
                    null, "Automatic $index", "login", LOGIN, targetCollectionId = fixture.folderId)
                expected += id
                if (index == 0 && revoke != null) {
                    if (revoke == "lock") SessionManager.markLocked() else Mdbx2NativeReadSessions.updateForeground(false)
                    // Let both the foreground debounce and durable job observe revocation.
                    delay(3_500)
                    assertFalse("Revoked request must not publish", readTarget().contains(id))
                    SessionManager.markUnlocked(); Mdbx2NativeReadSessions.updateForeground(true)
                    takagi.ru.monica.workers.MdbxExternalPublishWorker.enqueue(context, fixture.databaseId)
                }
                withTimeout(12_000) {
                    while (true) {
                        if (dao.getDatabaseById(fixture.databaseId)!!.lastSyncStatus == MdbxSyncStatus.IN_SYNC.name) break
                        delay(100)
                    }
                }
                assertEquals("Create $index must be published", MdbxSyncStatus.IN_SYNC.name, dao.getDatabaseById(fixture.databaseId)!!.lastSyncStatus)
                assertTrue("Target file must contain all consecutive creates", readTarget().containsAll(expected))
                println("MDBX automatic external create $index completed in ${android.os.SystemClock.elapsedRealtime() - started}ms; recovery=$recoverFromFailure revoke=$revoke")
            }
        } finally {
            context.contentResolver.call(uri, "write-fault", "disabled", null)
            work.cancelUniqueWork(name).result.get()
            context.contentResolver.delete(uri, null, null)
            copy.delete()
            Mdbx2NativeReadSessions.updateForeground(false)
        }
    }
}

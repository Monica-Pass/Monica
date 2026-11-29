package takagi.ru.monica.repository

import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.autofill_ng.MdbxAutofillFixture
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.MdbxSyncStatus
import takagi.ru.monica.security.SessionManager
import uniffi.mdbx_ffi.*
import java.io.File
import java.util.UUID

/** Exercises the actual editor -> scheduler -> worker -> SAF bytes, without manual flush. */
class MdbxAutomaticPublicationTest : MdbxAutofillFixture() {
    override val useAppDatabaseForNativeWriters = true

    @Test fun consecutiveNativeCreatesPublishWithoutManualSync() = exercise(false)

    @Test fun newSaveAfterProviderRecoversDoesNotWaitForPreviousBackoff() = exercise(true)

    @Test fun lockBeforeQueuedPublicationDefersUntilUnlockRecovery() = exercise(false, "lock")

    @Test fun backgroundBeforeQueuedPublicationDefersUntilForegroundRecovery() = exercise(false, "background")

    private fun exercise(recoverFromFailure: Boolean, revoke: String? = null) = runBlocking {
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
            createPortableBackup(fixture.file.path, copy.path)
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> copy.inputStream().use { it.copyTo(out) } }
            val row = dao.getDatabaseById(fixture.databaseId)!!
            dao.updateDatabase(row.copy(sourceType = MdbxSourceType.LOCAL_EXTERNAL.name,
                filePath = uri.toString(), workingCopyPath = fixture.file.path, lastSyncStatus = MdbxSyncStatus.IN_SYNC.name))
            val expected = mutableSetOf(fixture.objectId)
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
                context.contentResolver.call(uri, "write-fault", "disabled", null)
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

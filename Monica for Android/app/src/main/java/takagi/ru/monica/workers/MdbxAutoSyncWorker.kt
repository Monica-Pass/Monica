package takagi.ru.monica.workers

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.work.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.Mdbx2NativeReadSessions
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.sync.SyncTaskAwaitResult
import takagi.ru.monica.viewmodel.MdbxViewModel

/** Durable delivery; manual and automatic jobs share SyncTaskRunner's per-vault lock. */
class MdbxAutoSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("database", -1)
        val pull = inputData.getBoolean("pull", false)
        // Only the initial visibility request is tied to the screen. Durable retries and
        // local edits that joined the queue still follow the normal worker policy.
        val visible = pull && runAttemptCount == 0 && inputData.getBoolean("visible", false)
        // The durable backup may wake before a slow Drive upload finishes. Let the
        // foreground batch checkpoint first, then re-read authorization and dirty state.
        if (!pull && inputData.getBoolean("awaitDriveSave", false)) foreground.awaitCurrent(id)
        return synchronize(applicationContext, id, pull, runAttemptCount, visible = visible)
    }

    companion object {
        private suspend fun synchronize(
            applicationContext: Context, id: Long, pull: Boolean, attempt: Int,
            localMutation: Boolean = false, visible: Boolean = false,
        ): Result {
            // Dirty state remains in Room; foreground/unlock recovery re-enqueues it.
            // Do not park a retry chain (and delay the next unlock) or open a locked vault.
            if (!SessionManager.isUnlocked.value) return Result.success()
            val generation = SessionManager.lockGeneration.value
            val foregroundGeneration = Mdbx2NativeReadSessions.foregroundGeneration
            if (id <= 0) return Result.failure()
            val preferences = MdbxAutoSyncPreferences(applicationContext)
            if (!preferences.isEnabled(id)) return Result.success()
            val db = PasswordDatabase.getDatabase(applicationContext)
            val row = db.localMdbxDatabaseDao().getDatabaseById(id) ?: return Result.success()
            if (!eligible(row)) return Result.success()
            if (!pull && row.lastSyncStatus == MdbxSyncStatus.IN_SYNC.name) return Result.success()
            val states = MdbxSyncStateStore(db.mdbxSyncStateDao())
            val before = states.read(id).syncedCommitInventory
            // Reuse the existing projection importer; scope is explicitly owned/cleared by this job.
            val store = ViewModelStore()
            return try {
                val vm = withContext(Dispatchers.Main) {
                    ViewModelProvider(store, object : ViewModelProvider.Factory {
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            modelClass.cast(MdbxViewModel(applicationContext as Application, db.localMdbxDatabaseDao(),
                        db.mdbxRemoteSourceDao(), db.passwordEntryDao(), db.secureItemDao(),
                        db.passkeyDao(), db.attachmentDao(), db.customFieldDao(),
                        SecurityManager(applicationContext), backgroundOnly = true))
                    })["sync", MdbxViewModel::class.java]
                }
                fun retryPending() = if (attempt < 6) Result.retry() else Result.failure()
                if (visible && row.lastSyncStatus != MdbxSyncStatus.PENDING_UPLOAD.name &&
                    !stillForeground(generation, foregroundGeneration)) return Result.success()
                when (vm.syncAutomatically(id, localMutation)) {
                    is SyncTaskAwaitResult.Completed -> {
                        val after = db.localMdbxDatabaseDao().getDatabaseById(id)
                        if (after?.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name) retryPending() else {
                            if (after?.lastSyncStatus == MdbxSyncStatus.IN_SYNC.name) {
                                val changed = before != states.read(id).syncedCommitInventory
                                preferences.recordSuccess(id, changed)
                                // A successful Drive edit just scanned this vault. Count it toward the
                                // normal visibility cooldown, never across a lock, resume or rebind.
                                if (takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB && localMutation && changed &&
                                    after.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE && after.sourceId == row.sourceId
                                ) schedulerMutex.withLock {
                                    if (stillForeground(generation, foregroundGeneration)) {
                                        visiblePulls[id] = VisiblePull(generation, foregroundGeneration,
                                            android.os.SystemClock.elapsedRealtime(), retry = false, sourceId = after.sourceId)
                                    }
                                }
                            }
                            Result.success()
                        }
                    }
                    is SyncTaskAwaitResult.Skipped -> {
                        // A concurrent manual sync may have started before the last local edit.
                        val after = db.localMdbxDatabaseDao().getDatabaseById(id)
                        if (SessionManager.isUnlocked.value && preferences.isEnabled(id) &&
                            after?.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name && eligible(after)) retryPending()
                        else Result.success()
                    }
                    else -> retryPending()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (attempt < 6) Result.retry() else Result.failure()
            } finally {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { store.clear() }
            }
        }


        private val schedulerScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        private val foreground = MdbxForegroundSyncQueue(schedulerScope, settleMillis = 40)
        // A visibility event must never replace a pending local edit in the foreground queue.
        private val foregroundPulls = MdbxForegroundSyncQueue(schedulerScope, settleMillis = 0)
        private val schedulerMutex = kotlinx.coroutines.sync.Mutex()
        internal fun eligible(row: LocalMdbxDatabase) = row.isUsable &&
            row.supports(MdbxCapability.REMOTE_SYNC) && row.isRemoteSource()

        internal fun recover(context: Context, row: LocalMdbxDatabase, visible: Boolean) {
            val pending = row.lastSyncStatus == MdbxSyncStatus.PENDING_UPLOAD.name
            enqueue(context, row.id, pull = !pending, visible = visible)
        }

        internal data class VisiblePull(
            val generation: Long, val foreground: Long, val scheduledAt: Long, val retry: Boolean, val sourceId: Long?,
        ) {
            fun covers(lock: Long, session: Long, now: Long, retrying: Boolean, drive: Boolean, source: Long?): Boolean =
                generation == lock && now - scheduledAt in 0L until VISIBLE_INTERVAL_MS && (!retrying || retry) &&
                    (!drive || (foreground == session && sourceId == source))
        }
        private val visiblePulls = mutableMapOf<Long, VisiblePull>() // guarded by schedulerMutex
        private const val VISIBLE_INTERVAL_MS = 10_000L

        private fun stillForeground(generation: Long, foregroundGeneration: Long) =
            SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
                Mdbx2NativeReadSessions.isForeground && Mdbx2NativeReadSessions.foregroundGeneration == foregroundGeneration

        fun enqueue(context: Context, id: Long, pull: Boolean = false, visible: Boolean = false) {
            val app = context.applicationContext
            val preferences = MdbxAutoSyncPreferences(app)
            if (!preferences.isEnabled(id)) return
            val generation = SessionManager.lockGeneration.value
            val foregroundGeneration = Mdbx2NativeReadSessions.foregroundGeneration
            fun isCurrent() = stillForeground(generation, foregroundGeneration)
            if (!pull) {
                preferences.resetIdle(id)
                // Foreground edits should not queue behind an old WorkManager backoff.
                // Keep that durable job intact: never cancel an in-flight publication.
                if (isCurrent()) {
                    foreground.enqueue(id) {
                        if (isCurrent()) {
                            synchronize(app, id, pull = false, attempt = 0, localMutation = true)
                        }
                    }
                }
            }
            schedulerScope.launch {
              try { schedulerMutex.withLock {
                if (!preferences.isEnabled(id)) return@withLock
                if (pull && visible) {
                    if (!isCurrent()) return@withLock
                } else if (pull && !preferences.isPollDue(id)) return@withLock
                val row = PasswordDatabase.getDatabase(app).localMdbxDatabaseDao().getDatabaseById(id)
                    ?: return@withLock
                if (!eligible(row)) return@withLock
                val work = WorkManager.getInstance(app)
                val active = work.getWorkInfosForUniqueWork("mdbx-auto-$id").get().filter { !it.state.isFinished }
                if (pull && visible) {
                    if (!isCurrent() || !preferences.isEnabled(id)) return@withLock
                    val retry = active.none { it.state == WorkInfo.State.RUNNING } &&
                        active.any { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount > 0 }
                    val last = visiblePulls[id]
                    val now = android.os.SystemClock.elapsedRealtime()
                    // A failed first pull can enter backoff inside the normal visibility cooldown.
                    val drive = takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB &&
                        row.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE
                    if (last?.covers(generation, foregroundGeneration, now, retry, drive, row.sourceId) == true) return@withLock
                    if (retry) {
                        visiblePulls[id] = VisiblePull(generation, foregroundGeneration, now, retry = true, sourceId = row.sourceId)
                        foregroundPulls.enqueue(id) {
                            if (isCurrent()) synchronize(app, id, pull = true, attempt = 0, visible = true)
                        }
                        return@withLock
                    }
                }
                // An enqueued successor will read all edits already committed before this call.
                // If only the running job remains, append one successor to cover its final-checkpoint race.
                if (active.any { it.state != WorkInfo.State.RUNNING } || (pull && active.isNotEmpty())) return@withLock
                val request = OneTimeWorkRequestBuilder<MdbxAutoSyncWorker>()
                    .setInputData(workDataOf(
                        "database" to id, "pull" to pull, "visible" to visible,
                        "awaitDriveSave" to (takagi.ru.monica.BuildConfig.DRIVE_SYNC_LAB &&
                            row.sourceTypeEnum == MdbxSourceType.REMOTE_GOOGLE_DRIVE),
                    ))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInitialDelay(if (pull) 0 else 3, TimeUnit.SECONDS)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                work.enqueueUniqueWork("mdbx-auto-$id", ExistingWorkPolicy.APPEND_OR_REPLACE, request).result.get()
                if (pull && visible) visiblePulls[id] = VisiblePull(generation, foregroundGeneration,
                    android.os.SystemClock.elapsedRealtime(), retry = false, sourceId = row.sourceId)
              } } catch (_: Exception) {
                  // A committed save must remain successful. Pending state is recovered on unlock.
              }
            }
        }
    }
}

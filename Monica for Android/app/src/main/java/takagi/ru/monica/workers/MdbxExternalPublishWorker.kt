package takagi.ru.monica.workers

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit

/** SAF does not necessarily need connectivity. Native preparation waits for an authorized foreground. */
class MdbxExternalPublishWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val authorize = runCatching { mdbxAttachmentAuthorization() }.getOrNull() ?: return Result.success()
        val id = inputData.getLong("database", -1)
        val dao = PasswordDatabase.getDatabase(applicationContext).localMdbxDatabaseDao()
        val row = dao.getDatabaseById(id) ?: return Result.success()
        if (!eligible(row) || MdbxOperationJournal.source(row) != inputData.getString("source")) return Result.success()
        runningWorkers.update { it + id }
        return try {
            if (MdbxExternalPublicationQueue(applicationContext, dao, SecurityManager(applicationContext)).drain(row, authorize))
                Result.success() else Result.retry()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { if (runAttemptCount < 6) Result.retry() else Result.failure() }
        finally { runningWorkers.update { it - id } }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val mutex = Mutex()
        private val foreground = MdbxForegroundSyncQueue(scope, settleMillis = 40)
        private val runningWorkers = MutableStateFlow<Set<Long>>(emptySet())
        internal fun isPublishing(id: Long) = id in foreground.activeIds.value || id in runningWorkers.value
        internal fun observePublishing(id: Long) = combine(foreground.activeIds, runningWorkers) { queued, running ->
            id in queued || id in running
        }

        internal fun eligible(row: LocalMdbxDatabase) = row.isUsable &&
            row.engineTypeEnum == MdbxEngineType.RUST_MDBX2 && row.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL
        fun enqueue(context: Context, id: Long) {
            val app = context.applicationContext
            val authorize = runCatching { mdbxAttachmentAuthorization() }.getOrNull()
            if (authorize != null) {
                foreground.enqueue(id) {
                    authorize()
                    val dao = PasswordDatabase.getDatabase(app).localMdbxDatabaseDao()
                    val row = dao.getDatabaseById(id)
                    if (row != null && eligible(row)) {
                        val queue = MdbxExternalPublicationQueue(app, dao, SecurityManager(app))
                        try {
                            queue.drain(row, authorize)
                        } catch (_: FileNotFoundException) {
                            // SAF can temporarily refuse an open while the durable job is in backoff.
                            // Reuse the original session and target. drain revalidates both under lock.
                            delay(250)
                            queue.drain(row, authorize)
                        }
                    }
                }
            }
            scope.launch {
                try { mutex.withLock {
                    val row = PasswordDatabase.getDatabase(app).localMdbxDatabaseDao().getDatabaseById(id) ?: return@withLock
                    if (!eligible(row)) return@withLock
                    val manager = WorkManager.getInstance(app)
                    val name = "mdbx-external-$id"
                    val active = manager.getWorkInfosForUniqueWork(name).get().filterNot { it.state.isFinished }
                    if (active.any { it.state != WorkInfo.State.RUNNING }) return@withLock
                    val request = OneTimeWorkRequestBuilder<MdbxExternalPublishWorker>()
                        .setInputData(workDataOf("database" to id, "source" to MdbxOperationJournal.source(row)))
                        .setInitialDelay(2, TimeUnit.SECONDS)
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
                    manager.enqueueUniqueWork(name, ExistingWorkPolicy.APPEND_OR_REPLACE, request).result.get()
                } } catch (_: Exception) { /* Native inventory + confirmation is recovered on unlock. */ }
            }
        }
    }
}

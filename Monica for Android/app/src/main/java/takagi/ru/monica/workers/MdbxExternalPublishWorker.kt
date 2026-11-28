package takagi.ru.monica.workers

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import java.util.concurrent.TimeUnit

/** SAF does not necessarily need connectivity. Native preparation waits for an authorized foreground. */
class MdbxExternalPublishWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!SessionManager.isUnlocked.value || !Mdbx2NativeReadSessions.isForeground) return Result.success()
        val id = inputData.getLong("database", -1)
        val dao = PasswordDatabase.getDatabase(applicationContext).localMdbxDatabaseDao()
        val row = dao.getDatabaseById(id) ?: return Result.success()
        if (!eligible(row) || MdbxOperationJournal.source(row) != inputData.getString("source")) return Result.success()
        return try {
            if (MdbxExternalPublicationQueue(applicationContext, dao, SecurityManager(applicationContext)).flush(id))
                Result.success() else Result.retry()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { if (runAttemptCount < 6) Result.retry() else Result.failure() }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val mutex = Mutex()
        internal fun eligible(row: LocalMdbxDatabase) = row.isUsable &&
            row.engineTypeEnum == MdbxEngineType.RUST_MDBX2 && row.sourceTypeEnum == MdbxSourceType.LOCAL_EXTERNAL
        fun enqueue(context: Context, id: Long) {
            val app = context.applicationContext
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

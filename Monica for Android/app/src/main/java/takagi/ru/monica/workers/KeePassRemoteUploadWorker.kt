package takagi.ru.monica.workers

import takagi.ru.monica.keepass.hasKeePassSourceChangedCause

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import takagi.ru.monica.data.KeePassSyncPhase
import takagi.ru.monica.data.KeepassRemoteSyncState
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.data.KeePassSyncStatus
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.sync.KEEPASS_REMOTE_SYNC_DEDUPE_KEY
import takagi.ru.monica.sync.SyncDiagnostics
import takagi.ru.monica.sync.SyncKey
import takagi.ru.monica.sync.SyncMode
import takagi.ru.monica.sync.SyncNetworkPolicy
import takagi.ru.monica.sync.SyncPriority
import takagi.ru.monica.sync.SyncRequest
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskAwaitResult
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.sync.SyncTrigger
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.utils.KeePassWorkingCopyJournal
import takagi.ru.monica.utils.isOneDriveAuthTemporarilyUnavailable
import java.util.concurrent.TimeUnit

class KeePassRemoteUploadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        var requestedDatabaseId = inputData.getLong(KEY_DATABASE_ID, -1L).takeIf { it > 0L }
        val skippedDatabaseIds = mutableSetOf<Long>()
        var drainedUploads = 0
        var drainSteps = 0
        var retry = false
        var failure: Result? = null
        val generation = SessionManager.lockGeneration.value

        while (drainSteps < MAX_DRAIN_STEPS) {
            // An unlock scans the durable queue again. Allow one retry for a racing
            // KEEP request without backing off for hours while the app stays locked.
            if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation) {
                return if (runAttemptCount == 0) Result.retry() else Result.success()
            }
            val initialTarget = requestedDatabaseId?.let { "keepass:$it" } ?: "keepass:any_pending"
            val targetDatabaseId = resolveTargetDatabaseId(requestedDatabaseId, skippedDatabaseIds)
            val localSave = requestedDatabaseId != null && targetDatabaseId == requestedDatabaseId
            requestedDatabaseId = null
            if (targetDatabaseId == null) {
                if (drainSteps == 0) {
                    val taskId = SyncDiagnostics.nextTaskId("kp-worker")
                    SyncDiagnostics.queued(
                        taskId = taskId,
                        target = initialTarget,
                        trigger = "REMOTE_UPLOAD_WORKER",
                        detail = "attempt=$runAttemptCount"
                    )
                    SyncDiagnostics.skipped(taskId, initialTarget, "REMOTE_UPLOAD_WORKER", "no_pending")
                }
                Log.d(TAG, "KeePass remote upload worker drained uploads=$drainedUploads steps=$drainSteps")
                return if (retry) Result.retry() else failure ?: Result.success()
            }

            drainSteps += 1
            skippedDatabaseIds += targetDatabaseId
            when (val stepResult = uploadOnePendingDatabase(targetDatabaseId, drainSteps, generation, localSave)) {
                is UploadStepResult.Completed -> {
                    if (stepResult.uploaded) {
                        drainedUploads += 1
                    }
                    Log.d(
                        TAG,
                        "KeePass remote upload step completed db=$targetDatabaseId uploaded=${stepResult.uploaded} drained=$drainedUploads step=$drainSteps"
                    )
                }
                is UploadStepResult.Merged -> {
                    // The active sync may already have captured an older working copy.
                    retry = true
                    Log.d(TAG, "KeePass remote upload worker merged with active sync db=$targetDatabaseId")
                }
                is UploadStepResult.Skipped -> {
                    Log.d(TAG, "KeePass remote upload worker skipped db=$targetDatabaseId reason=${stepResult.reason}")
                }
                is UploadStepResult.Blocked -> {
                    if (stepResult.error.retryable && runAttemptCount < MAX_RETRY_COUNT) {
                        retry = true
                    } else {
                        failure = Result.failure(workDataOf(KEY_ERROR to stepResult.error.kind.name))
                    }
                }
                is UploadStepResult.Canceled -> return Result.retry()
                is UploadStepResult.Failed -> {
                    val error = stepResult.error
                    Log.w(TAG, "KeePass remote upload worker failed db=$targetDatabaseId", error)
                    if (!isRemoteConflict(error)) {
                        if (error.isOneDriveAuthTemporarilyUnavailable() || runAttemptCount < MAX_RETRY_COUNT) {
                            retry = true
                        } else {
                            failure = Result.failure(workDataOf(KEY_ERROR to error.javaClass.simpleName))
                        }
                    }
                }
            }
        }

        val taskId = SyncDiagnostics.nextTaskId("kp-worker")
        SyncDiagnostics.skipped(
            taskId = taskId,
            target = "keepass:any_pending",
            trigger = "REMOTE_UPLOAD_WORKER",
            reason = "drain_limit",
            detail = "steps=$drainSteps uploaded=$drainedUploads"
        )
        return Result.retry()
    }

    private suspend fun uploadOnePendingDatabase(
        targetDatabaseId: Long,
        drainStep: Int,
        generation: Long,
        localSave: Boolean,
    ): UploadStepResult {
        val taskId = SyncDiagnostics.nextTaskId("kp-worker")
        val target = "keepass:$targetDatabaseId"
        SyncDiagnostics.queued(
            taskId = taskId,
            target = target,
            trigger = "REMOTE_UPLOAD_WORKER",
            detail = "attempt=$runAttemptCount step=$drainStep"
        )
        val syncTarget = SyncTarget.KeePassDatabase(targetDatabaseId)
        val syncResult = SyncTaskRunner.requestAndAwait(
            request = SyncRequest(
                requestId = taskId,
                target = syncTarget,
                // A running request may already have captured older bytes. Queue one
                // follow-up for this vault instead of waiting for WorkManager backoff.
                trigger = if (localSave) SyncTrigger.LOCAL_MUTATION else SyncTrigger.WORKER_RECOVERY,
                createdAtMillis = System.currentTimeMillis(),
                priority = SyncPriority.BACKGROUND,
                mode = SyncMode.BACKGROUND,
                dedupeKey = SyncKey(KEEPASS_REMOTE_SYNC_DEDUPE_KEY),
                throttleKey = syncTarget.stableKey,
                networkPolicy = SyncNetworkPolicy.REQUIRED
            )
        ) {
            val startedAt = SyncDiagnostics.start(
                taskId = taskId,
                target = target,
                trigger = "REMOTE_UPLOAD_WORKER",
                detail = "attempt=$runAttemptCount step=$drainStep"
            )
            val database = PasswordDatabase.getDatabase(applicationContext)
            val service = KeePassKdbxService(
                context = applicationContext,
                dao = database.localKeePassDatabaseDao(),
                securityManager = SecurityManager(applicationContext)
            )
            try {
                if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation) {
                    return@requestAndAwait false
                }
                val uploaded = service.flushPendingRemoteUpload(targetDatabaseId)
                SyncDiagnostics.success(
                    taskId = taskId,
                    target = target,
                    trigger = "REMOTE_UPLOAD_WORKER",
                    startedAt = startedAt,
                    detail = "uploaded=$uploaded step=$drainStep"
                )
                uploaded
            } catch (error: Exception) {
                SyncDiagnostics.failed(
                    taskId = taskId,
                    target = target,
                    trigger = "REMOTE_UPLOAD_WORKER",
                    startedAt = startedAt,
                    error = error,
                    detail = "attempt=$runAttemptCount retry=${runAttemptCount < MAX_RETRY_COUNT} step=$drainStep"
                )
                throw error
            }
        }

        return when (syncResult) {
            is SyncTaskAwaitResult.Completed -> UploadStepResult.Completed(syncResult.value)
            is SyncTaskAwaitResult.Merged -> {
                SyncDiagnostics.skipped(
                    taskId = taskId,
                    target = target,
                    trigger = "REMOTE_UPLOAD_WORKER",
                    reason = "merged",
                    detail = "running=${syncResult.status.runningRequestId.orEmpty()} step=$drainStep"
                )
                UploadStepResult.Merged
            }
            is SyncTaskAwaitResult.Skipped -> {
                SyncDiagnostics.skipped(taskId, target, "REMOTE_UPLOAD_WORKER", syncResult.reason)
                UploadStepResult.Skipped(syncResult.reason)
            }
            is SyncTaskAwaitResult.Blocked -> {
                SyncDiagnostics.blocked(
                    taskId = taskId,
                    target = target,
                    trigger = "REMOTE_UPLOAD_WORKER",
                    reason = syncResult.error.redactedMessage ?: syncResult.error.kind.name
                )
                UploadStepResult.Blocked(syncResult.error)
            }
            is SyncTaskAwaitResult.Canceled -> {
                SyncDiagnostics.skipped(
                    taskId = taskId,
                    target = target,
                    trigger = "REMOTE_UPLOAD_WORKER",
                    reason = syncResult.reason ?: "canceled"
                )
                UploadStepResult.Canceled
            }
            is SyncTaskAwaitResult.Failed -> UploadStepResult.Failed(syncResult.error)
        }
    }

    private suspend fun resolveTargetDatabaseId(
        requestedDatabaseId: Long?,
        skippedDatabaseIds: Set<Long>
    ): Long? = withContext(Dispatchers.IO) {
        // An editor already identified its vault. Start that transfer before scanning
        // unrelated registrations and journals. The next drain step still checks them.
        if (requestedDatabaseId != null && requestedDatabaseId !in skippedDatabaseIds) {
            val db = PasswordDatabase.getDatabase(applicationContext)
            val target = db.localKeePassDatabaseDao().getDatabaseById(requestedDatabaseId)
            if (target != null && target.isRemoteSource()) {
                val state = db.keepassRemoteSyncStateDao().getState(requestedDatabaseId)
                if (target.needsUploadOrRecovery(applicationContext, state)) return@withContext target.id
            }
        }
        nextPendingDatabaseId(pendingDatabases(applicationContext), requestedDatabaseId, skippedDatabaseIds)
    }

    companion object {
        internal fun hasPendingUpload(status: KeePassSyncStatus?, state: KeepassRemoteSyncState?): Boolean {
            if (status == KeePassSyncStatus.CONFLICT || state?.syncPhase == KeePassSyncPhase.CONFLICT) return false
            return state?.hasLocalChanges ?: (status == KeePassSyncStatus.PENDING_UPLOAD)
        }

        internal fun nextPendingDatabaseId(
            pendingDatabases: List<LocalKeePassDatabase>,
            requestedDatabaseId: Long?,
            skippedDatabaseIds: Set<Long>,
        ): Long? = pendingDatabases.asSequence()
            .filter { it.id !in skippedDatabaseIds }
            .maxWithOrNull(compareBy<LocalKeePassDatabase> { it.id == requestedDatabaseId }
                .thenBy { it.lastAccessedAt })?.id

        private const val TAG = "KeePassRemoteUploadWorker"
        private const val WORK_NAME = "keepass_remote_upload_queue"
        private const val KEY_DATABASE_ID = "database_id"
        private const val KEY_ERROR = "error"
        private const val MAX_RETRY_COUNT = 3
        private const val MAX_DRAIN_STEPS = 25

        fun enqueue(context: Context, databaseId: Long? = null, keepExisting: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val data = workDataOf(KEY_DATABASE_ID to (databaseId ?: -1L))
            val request = OneTimeWorkRequestBuilder<KeePassRemoteUploadWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    WORK_NAME,
                    if (keepExisting) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE,
                    request
                )
        }

        private suspend fun pendingDatabases(context: Context): List<LocalKeePassDatabase> {
            val database = PasswordDatabase.getDatabase(context.applicationContext)
            val remote = database.localKeePassDatabaseDao().getAllDatabasesSync().filter { it.isRemoteSource() }
            if (remote.isEmpty()) return emptyList()
            val states = database.keepassRemoteSyncStateDao().getAllStates().first().associateBy { it.databaseId }
            return remote.filter { it.needsUploadOrRecovery(context, states[it.id]) }
        }

        private fun LocalKeePassDatabase.needsUploadOrRecovery(context: Context, state: KeepassRemoteSyncState?) =
            hasPendingUpload(lastSyncStatus, state) || KeePassWorkingCopyJournal.exists(context, id)

        suspend fun enqueueIfPending(context: Context) = withContext(Dispatchers.IO) {
            if (!SessionManager.isUnlocked.value) return@withContext
            val generation = SessionManager.lockGeneration.value
            val targets = pendingDatabases(context)
            if (targets.isEmpty()) return@withContext
            // Repair offline too. WorkManager's network constraint only applies to uploading.
            for (target in targets) {
                if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation) return@withContext
                if (!KeePassWorkingCopyJournal.exists(context, target.id)) continue
                try {
                    val dao = PasswordDatabase.getDatabase(context).localKeePassDatabaseDao()
                    KeePassKdbxService(context, dao, SecurityManager(context)).recoverWorkingCopy(target.id)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w(TAG, "KeePass working copy recovery deferred: " + error.javaClass.simpleName)
                }
            }
            if (SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation) {
                enqueue(context.applicationContext)
            }
        }

        private fun isRemoteConflict(error: Throwable): Boolean {
            val message = error.message.orEmpty()
            return error.hasKeePassSourceChangedCause() ||
                message.contains("远端文件已变化", ignoreCase = true) ||
                message.contains("conflict", ignoreCase = true)
        }
    }

    private sealed class UploadStepResult {
        data class Completed(val uploaded: Boolean) : UploadStepResult()
        data object Merged : UploadStepResult()
        data class Skipped(val reason: String) : UploadStepResult()
        data class Blocked(val error: takagi.ru.monica.sync.SyncError) : UploadStepResult()
        data object Canceled : UploadStepResult()
        data class Failed(val error: Exception) : UploadStepResult()
    }
}

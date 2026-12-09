package takagi.ru.monica.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*

internal class PasswordMovePartialSourcesException(
    val completed: Int,
    val total: Int,
    val sourceDeleteFailed: Boolean,
    cause: Exception,
    val sourceDeleted: Int = completed,
    val sourceTotal: Int = total,
) : IllegalStateException(cause.message, cause)

internal class MdbxListTransferCancelledException(
    val completed: Int,
    val total: Int,
    val sourceDeleted: Int,
    val sourceTotal: Int,
    val completedIds: Set<Long>,
    cause: CancellationException,
) : CancellationException(cause.message) {
    init { initCause(cause) }
}

/** List actions share the same verified native/portable transfer as the database manager. */
internal class MdbxListTransfer(context: Context) {
    private val app = context.applicationContext as Application
    private val repo = DatabaseManagerRepository(app)

    private suspend fun nativeId(databaseId: Long, logical: String, reference: String?): String {
        val ref = MdbxNativeReference.decode(reference)
        if (ref != null) { require(ref.databaseId == databaseId); return ref.objectId }
        // Legacy projections carry a logical identity; resolve it against the native source.
        return requireNotNull(MdbxNativeReference.decode(repo.mdbx.readStoredEntries(databaseId)
            .single { it.entryId == logical }.nativeRef)) { "Native source identity is unavailable" }.objectId
    }

    private suspend fun passwordIdentity(source: PasswordEntry): Pair<ImportDestination, String> {
        val from = source(source.keepassDatabaseId, source.mdbxDatabaseId, source.bitwardenVaultId)
        val id = when (from.kind) {
            ImportDestinationKind.MDBX -> nativeId(from.databaseId, mdbxPasswordObjectId(source), source.mdbxNativeRef)
            ImportDestinationKind.KEEPASS -> requireNotNull(source.keepassEntryUuid)
            else -> "password:${source.id}"
        }
        return from to id
    }

    private suspend fun itemIdentity(source: SecureItem): Pair<ImportDestination, String> {
        val from = source(source.keepassDatabaseId, source.mdbxDatabaseId, source.bitwardenVaultId)
        val id = when (from.kind) {
            ImportDestinationKind.MDBX -> nativeId(from.databaseId, mdbxSecureItemObjectId(source), source.mdbxNativeRef)
            ImportDestinationKind.KEEPASS -> requireNotNull(source.keepassEntryUuid)
            else -> "item:${source.id}"
        }
        return from to id
    }

    suspend fun preflight(password: PasswordEntry, target: ImportDestination, folder: String?,
        copy: Boolean = false): DatabaseManagerReport {
        val (from, id) = passwordIdentity(password)
        return repo.preflightTransfer(DatabaseManagerLocation(from), DatabaseManagerLocation(target, folder), setOf(id), copy)
    }

    suspend fun preflight(item: SecureItem, target: ImportDestination, folder: String?,
        copy: Boolean): DatabaseManagerReport {
        val (from, id) = itemIdentity(item)
        return repo.preflightTransfer(DatabaseManagerLocation(from), DatabaseManagerLocation(target, folder), setOf(id), copy)
    }

    /** One closure check per source store; per-entry destination folders stay in the same request. */
    suspend fun preflight(entries: List<PasswordEntry>, target: ImportDestination,
        folderByPasswordId: Map<Long, String?>, copy: Boolean = false): DatabaseManagerReport {
        if (entries.isEmpty()) return DatabaseManagerReport(0, emptyList())
        val requests = entries.map { entry ->
            val (from, id) = passwordIdentity(entry)
            Triple(entry.id, from, id)
        }.groupBy { it.second }
        val failures = mutableListOf<DatabaseManagerFailure>()
        requests.forEach { (from, values) ->
            val selectedFolders = values.associate { it.third to folderByPasswordId[it.first] }
            val report = repo.preflightTransfer(DatabaseManagerLocation(from), DatabaseManagerLocation(target),
                values.map { it.third }.toSet(), copy, folderBySelectedId = selectedFolders)
            failures += report.failures
        }
        return DatabaseManagerReport(0, failures)
    }

    /** One closure check per source store; all selected items keep the same destination folder. */
    suspend fun preflight(items: List<SecureItem>, target: ImportDestination,
        folder: String?, copy: Boolean): DatabaseManagerReport {
        if (items.isEmpty()) return DatabaseManagerReport(0, emptyList())
        val requests = items.map { item ->
            val (from, id) = itemIdentity(item)
            Triple(item.id, from, id)
        }.groupBy { it.second }
        val failures = mutableListOf<DatabaseManagerFailure>()
        requests.forEach { (from, values) ->
            val selectedFolders = values.associate { it.third to folder }
            val report = repo.preflightTransfer(DatabaseManagerLocation(from), DatabaseManagerLocation(target, folder),
                values.map { it.third }.toSet(), copy, folderBySelectedId = selectedFolders)
            failures += report.failures
        }
        return DatabaseManagerReport(0, failures)
    }

    suspend fun password(source: PasswordEntry, target: ImportDestination, folder: String?, copy: Boolean = false) {
        val (from, id) = passwordIdentity(source)
        transfer(from, target, id, folder, copy)
    }

    suspend fun item(source: SecureItem, target: ImportDestination, folder: String?, copy: Boolean) {
        val (from, id) = itemIdentity(source)
        transfer(from, target, id, folder, copy)
    }

    /** Transfer each source closure in one manager request so repeated preflight keeps its bindings. */
    suspend fun transfer(entries: List<PasswordEntry>, target: ImportDestination,
        folderByPasswordId: Map<Long, String?>, copy: Boolean = false,
        onPasswordCommitted: (Long) -> Unit = {},
        onPasswordUncertain: (Long) -> Unit = {}) {
        if (entries.isEmpty()) return
        val requests = entries.map { entry ->
            val (from, id) = passwordIdentity(entry)
            Triple(entry.id, from, id)
        }.groupBy { it.second }
        val sourceTotal = if (copy) 0 else requests.filterKeys { it != target }.values.sumOf { it.size }
        val progress = MdbxListTransferProgress(entries.size, sourceTotal, copy, target, onPasswordCommitted)
        try {
            requests.forEach { (from, values) ->
                val selectedFolders = values.associate { it.third to folderByPasswordId[it.first] }
                val entryIdByNativeId = values.associate { it.third to it.first }
                var committedInRequest = 0
                val report = try {
                    repo.transfer(DatabaseManagerLocation(from), DatabaseManagerLocation(target),
                        values.map { it.third }.toSet(), copy, folderBySelectedId = selectedFolders,
                        onSourceCommitted = { nativeId ->
                            val entryId = requireNotNull(entryIdByNativeId[nativeId]) {
                                "Committed source identity is outside the selection"
                            }
                            val before = progress.completed
                            progress.onSourceCommitted(from, entryId)
                            if (progress.completed > before) committedInRequest++
                        })
                } catch (failure: Exception) {
                    val unknown = when (failure) {
                        is MdbxNativeCommitStateUnknownException -> failure
                        is DatabaseManagerTransferReportedException ->
                            failure.cause as? MdbxNativeCommitStateUnknownException
                        else -> null
                    }
                    if (unknown == null) throw failure
                    val mappedEntryId = unknown.sourceId?.let(entryIdByNativeId::get)
                    val uncertainIds = if (mappedEntryId == null) {
                        values.map { it.first }
                    } else {
                        listOf(mappedEntryId)
                    }
                    uncertainIds.forEach(onPasswordUncertain)
                    throw failure
                }
                progress.onReportCompleted(report.completed, committedInRequest)
                if (report.failures.isNotEmpty() && progress.completed < entries.size) {
                    val sourceDeleteFailed = report.failures.any { it.sourceRetainedAfterCopy }
                    val failure = IllegalStateException(report.failures.joinToString("\n") { it.reason })
                    if (progress.completed <= 0) {
                        if (sourceDeleteFailed) throw takagi.ru.monica.ui.password.PasswordMoveSourceDeleteFailedException(failure.message.orEmpty())
                        throw takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException(
                            "MDBX batch move aborted; originals preserved"
                        )
                    }
                    throw PasswordMovePartialSourcesException(progress.completed, entries.size, sourceDeleteFailed, failure,
                        sourceDeleted = progress.sourceDeleted, sourceTotal = sourceTotal)
                }
            }
            currentCoroutineContext().ensureActive()
            if (progress.completed != entries.size) {
                val failure = IllegalStateException("MDBX batch move completed only ${progress.completed} of ${entries.size} entries")
                if (progress.completed <= 0) throw takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException(failure.message.orEmpty())
                throw PasswordMovePartialSourcesException(progress.completed, entries.size, false, failure,
                    sourceDeleted = progress.sourceDeleted, sourceTotal = sourceTotal)
            }
        } catch (cancelled: CancellationException) {
            if (progress.completed <= 0) throw cancelled
            throw progress.cancelled(cancelled)
        } catch (error: PasswordMovePartialSourcesException) {
            throw error
        } catch (error: MdbxNativeCommitStateUnknownException) {
            throw error
        } catch (error: Exception) {
            if (progress.completed > 0) {
                throw PasswordMovePartialSourcesException(progress.completed, entries.size, false, error,
                    sourceDeleted = progress.sourceDeleted, sourceTotal = sourceTotal)
            }
            throw error
        } finally {
            withContext(NonCancellable) {
                for (databaseId in (requests.keys.mapNotNull { it.mdbxId } + listOfNotNull(target.mdbxId)).distinct()) {
                    refreshAfterCommit(databaseId)
                }
            }
        }
    }

    private suspend fun transfer(from: ImportDestination, to: ImportDestination, id: String, folder: String?, copy: Boolean) {
        var sourceCommitted = false
        try {
            val report = repo.transfer(DatabaseManagerLocation(from), DatabaseManagerLocation(to, folder), setOf(id), copy,
                onSourceCommitted = { committedId ->
                    check(committedId == id)
                    sourceCommitted = true
                })
            // A verified move whose source removal committed is complete even if later
            // publication failed; the native source of truth no longer contains the entry.
            if (!copy && sourceCommitted) return
            // A move whose copy succeeded but whose source removal failed leaves both copies in place.
            report.failures.singleOrNull()?.takeIf { it.sourceRetainedAfterCopy }?.let {
                throw takagi.ru.monica.ui.password.PasswordMoveSourceDeleteFailedException(it.reason)
            }
            check(report.completed == 1 && report.failures.isEmpty()) { report.failures.joinToString("\n") { it.reason } }
        } catch (cancelled: DatabaseManagerTransferCancelledException) {
            if (!sourceCommitted) throw cancelled
        } finally {
            // Projection is always rebuilt from native state, including partial success.
            // It cannot undo a native commit or publish stale Room contents.
            for (databaseId in listOfNotNull(from.mdbxId, to.mdbxId).distinct()) refreshAfterCommit(databaseId)
        }
    }

    internal suspend fun refresh(databaseId: Long) {
        val store = ViewModelStore()
        try {
            val vm = withContext(Dispatchers.Main) {
                val factory = viewModelFactory {
                    initializer {
                        MdbxViewModel(app, repo.db.localMdbxDatabaseDao(), repo.db.mdbxRemoteSourceDao(), repo.db.passwordEntryDao(),
                            repo.db.secureItemDao(), repo.db.passkeyDao(), repo.db.attachmentDao(), repo.db.customFieldDao(),
                            repo.security, backgroundOnly = true)
                    }
                }
                ViewModelProvider.create(store, factory)[MdbxViewModel::class]
            }
            vm.refreshManagerProjection(databaseId)
        } finally { withContext(NonCancellable + Dispatchers.Main) { store.clear() } }
    }

    internal suspend fun refreshAfterCommit(databaseId: Long) {
        val refreshed = refreshMdbxProjectionAfterCommit { refresh(databaseId) }
        if (!refreshed) {
            // Native state is authoritative. A stale rebuildable projection must not turn a
            // committed move into a failed batch or prevent the remaining selections from running.
            Log.w("MdbxListTransfer", "Projection refresh failed after commit")
        }
    }

    private fun source(keepass: Long?, mdbx: Long?, bitwarden: Long?): ImportDestination {
        require(listOfNotNull(keepass, mdbx, bitwarden).size <= 1) { "Ambiguous source ownership" }
        return when {
            mdbx != null -> ImportDestination(ImportDestinationKind.MDBX, mdbx)
            keepass != null -> ImportDestination(ImportDestinationKind.KEEPASS, keepass)
            bitwarden != null -> ImportDestination(ImportDestinationKind.BITWARDEN, bitwarden)
            else -> ImportDestination.Local
        }
    }
}

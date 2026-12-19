package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.NativeApiTokenSummary

/** Only changes to the vault itself invalidate metadata, not access times or UI status. */
internal data class NativeApiTokenSource(val id: Long, val path: String, val syncedAt: Long?)

internal fun LocalMdbxDatabase.nativeApiTokenSource() =
    NativeApiTokenSource(id, filePath, lastSyncedAt)

internal data class NativeApiTokenListState(
    val entries: Map<NativeApiTokenSource, List<NativeApiTokenSummary>> = emptyMap(),
    val loading: Set<NativeApiTokenSource> = emptySet(),
    val failed: Set<NativeApiTokenSource> = emptySet(),
) {
    fun rowsFor(source: NativeApiTokenSource): List<NativeApiTokenSummary> = entries[source]
        ?: entries.entries.firstOrNull { it.key.id == source.id && it.key.path == source.path }?.value.orEmpty()
}

/** Metadata only: survives navigation, coalesces reads and replaces each result atomically. */
internal class NativeApiTokenListStore(
    private val scope: CoroutineScope,
    private val captureAuthorization: () -> (() -> Unit),
    private val read: suspend (Long) -> List<NativeApiTokenSummary>,
) {
    private val mutableState = MutableStateFlow(NativeApiTokenListState())
    val state = mutableState.asStateFlow()
    // Each cold vault open can run a memory-intensive KDF. Leave room for the foreground list.
    private val batchReads = Semaphore(2)
    private class PendingRead(val authorize: () -> Unit, var queued: Boolean) {
        lateinit var job: Job
    }
    private val jobs = mutableMapOf<NativeApiTokenSource, PendingRead>()
    private val refreshAfterRead = mutableSetOf<NativeApiTokenSource>()

    fun request(sources: List<NativeApiTokenSource>, refresh: Boolean = false) {
        scope.launch {
            val batch = sources.size > 1
            for (source in sources) {
                val pending = jobs[source]
                if (pending != null) {
                    // Promote a queued vault immediately when the user selects it.
                    if ((batch || !pending.queued) && runCatching { pending.authorize() }.isSuccess) continue
                } else if (!refresh && (source in state.value.entries || source in state.value.failed)) continue
                load(source, batch)
            }
        }
    }

    fun invalidate(databaseId: Long) {
        scope.launch {
            val sources = (state.value.entries.keys + state.value.failed + state.value.loading)
                .associateBy { it.id }.values.filter { it.id == databaseId }
            for (source in sources) {
                if (source in jobs) refreshAfterRead.add(source) else load(source, batch = false)
            }
        }
    }

    private fun load(source: NativeApiTokenSource, batch: Boolean) {
        val authorize = try {
            captureAuthorization()
        } catch (_: IllegalStateException) {
            // A stopped or locked screen will refresh when it resumes.
            return
        }
        jobs.remove(source)?.job?.cancel()
        // A replaced database must never inherit the previous file's cached rows.
        val staleSources = (state.value.entries.keys + state.value.failed + jobs.keys)
            .filterTo(mutableSetOf()) { it.id == source.id && it != source }
        val replacedFiles = staleSources.filter { it.path != source.path }.toSet()
        staleSources.forEach { jobs.remove(it)?.job?.cancel(); refreshAfterRead.remove(it) }
        mutableState.update {
            it.copy(entries = it.entries - replacedFiles,
                loading = (it.loading - staleSources) + source,
                failed = it.failed - staleSources - source)
        }
        val pending = PendingRead(authorize, queued = batch)
        pending.job = scope.launch(start = CoroutineStart.LAZY) {
            suspend fun readCurrent(): List<NativeApiTokenSummary> {
                pending.queued = false
                refreshAfterRead.remove(source)
                authorize()
                return read(source.id)
            }
            try {
                do {
                    val rows = if (batch) batchReads.withPermit { readCurrent() } else readCurrent()
                    ensureActive()
                    authorize()
                    mutableState.update { it.copy(
                        entries = it.entries.filterKeys { key -> key.id != source.id } + (source to rows),
                        failed = it.failed - source) }
                } while (source in refreshAfterRead)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the last successful snapshot; a transient read error is not an empty vault.
                ensureActive()
                if (runCatching { authorize() }.isSuccess) {
                    mutableState.update { it.copy(failed = it.failed + source) }
                }
            } finally {
                if (jobs[source] === pending) {
                    jobs.remove(source)
                    refreshAfterRead.remove(source)
                    mutableState.update { it.copy(loading = it.loading - source) }
                }
            }
        }
        jobs[source] = pending
        pending.job.start()
    }
}

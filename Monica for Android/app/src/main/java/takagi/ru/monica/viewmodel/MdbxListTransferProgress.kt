package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CancellationException
import takagi.ru.monica.credentialexchange.ImportDestination

/** Tracks durable source-removal milestones independently of later finalization failures. */
internal class MdbxListTransferProgress(
    private val total: Int,
    private val sourceTotal: Int,
    private val copy: Boolean,
    private val target: ImportDestination,
    private val onPasswordCommitted: (Long) -> Unit = {},
) {
    var completed: Int = 0
        private set
    var sourceDeleted: Int = 0
        private set
    private val committedIds = linkedSetOf<Long>()

    fun onSourceCommitted(from: ImportDestination, entryId: Long) {
        if (!committedIds.add(entryId)) return
        completed++
        if (!copy && from != target) sourceDeleted++
        onPasswordCommitted(entryId)
    }

    fun onReportCompleted(reported: Int, committedInRequest: Int) {
        completed += (reported - committedInRequest).coerceAtLeast(0)
    }

    fun cancelled(cause: CancellationException): MdbxListTransferCancelledException =
        MdbxListTransferCancelledException(
            completed = completed,
            total = total,
            sourceDeleted = sourceDeleted,
            sourceTotal = sourceTotal,
            completedIds = committedIds.toSet(),
            cause = cause,
        )
}

package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.credentialexchange.ImportDestinationKind

class MdbxListTransferProgressTest {

    @Test
    fun `committed source milestones survive cancellation without double counting`() {
        val source = ImportDestination(ImportDestinationKind.MDBX, 1L)
        val target = ImportDestination(ImportDestinationKind.MDBX, 2L)
        val notified = mutableListOf<Long>()
        val progress = MdbxListTransferProgress(
            total = 3,
            sourceTotal = 2,
            copy = false,
            target = target,
            onPasswordCommitted = { notified += it },
        )

        progress.onSourceCommitted(source, 10L)
        progress.onSourceCommitted(source, 10L)
        progress.onReportCompleted(reported = 1, committedInRequest = 1)
        progress.onSourceCommitted(target, 11L)
        progress.onReportCompleted(reported = 1, committedInRequest = 1)

        val cancelled = progress.cancelled(CancellationException("synthetic cancellation"))

        assertEquals(2, progress.completed)
        assertEquals(1, progress.sourceDeleted)
        assertEquals(listOf(10L, 11L), notified)
        assertEquals(2, cancelled.completed)
        assertEquals(3, cancelled.total)
        assertEquals(1, cancelled.sourceDeleted)
        assertEquals(2, cancelled.sourceTotal)
        assertEquals(setOf(10L, 11L), cancelled.completedIds)
    }
}

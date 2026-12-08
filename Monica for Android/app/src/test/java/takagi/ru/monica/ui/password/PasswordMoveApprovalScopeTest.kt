package takagi.ru.monica.ui.password

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.domain.entrymapping.*

class PasswordMoveApprovalScopeTest {
    private fun report(id: Long = 1, role: EntryFieldRole = EntryFieldRole.PASSWORD_HISTORY,
        target: VaultWriteTarget = MdbxTarget) = MappingDegradationReport(listOf(
        MappingDegradation(id, "Synthetic entry", role, target)))

    @Test fun approvalDoesNotCoverAnotherEntryRoleOrTarget() = runBlocking {
        val prompts = mutableListOf<MappingDegradationReport>()
        val gate = PasswordMoveSourceDeleteGate { prompts += it; true }
        assertTrue(gate.confirm(report()))
        assertTrue(gate.confirm(report()))
        assertTrue(gate.confirm(report(id = 2)))
        assertTrue(gate.confirm(report(role = EntryFieldRole.ICON)))
        assertTrue(gate.confirm(report(target = KeePassTarget)))
        assertEquals(4, prompts.size)
    }
    @Test fun approvedAggregateCoversOnlyItsSubsets() = runBlocking {
        var prompts = 0
        val gate = PasswordMoveSourceDeleteGate { prompts++; true }
        assertTrue(gate.confirm(report() + report(id = 2)))
        assertTrue(gate.confirm(report(id = 2)))
        assertEquals(1, prompts)
        assertTrue(gate.confirm(report(id = 3)))
        assertEquals(2, prompts)
    }
    @Test fun cancellationCannotBeOverriddenByEarlierApprovalOrAnEmptyReport() = runBlocking {
        var prompts = 0
        val gate = PasswordMoveSourceDeleteGate { ++prompts == 1 }
        assertTrue(gate.confirm(report()))
        assertFalse(gate.confirm(report(id = 2)))
        assertFalse(gate.confirm(report()))
        assertFalse(gate.confirmSourceDeletionOrAbort(MappingDegradationReport.EMPTY))
        assertEquals(2, prompts)
    }
    @Test fun concurrentRequestsWaitForTheirOwnApproval() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Boolean>()
        var prompts = 0
        val gate = PasswordMoveSourceDeleteGate {
            prompts++
            if (prompts == 1) { entered.complete(Unit); release.await() } else false
        }
        val first = async { gate.confirm(report()) }
        entered.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { gate.confirm(report(id = 2)) }
        assertEquals(1, prompts)
        release.complete(true)
        assertTrue(first.await())
        assertFalse(second.await())
        assertEquals(2, prompts)
    }
}

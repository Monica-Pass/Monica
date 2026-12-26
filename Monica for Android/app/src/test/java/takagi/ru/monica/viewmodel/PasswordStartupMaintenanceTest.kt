package takagi.ru.monica.viewmodel

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PasswordStartupMaintenanceTest {
    @Test fun waitsForUnlockedVisibleListAndRestartsInterruptedWorkOnce() = runTest {
        val ready = MutableStateFlow(false)
        val foreground = MutableStateFlow(true)
        val unlocked = MutableStateFlow(false)
        val generation = MutableStateFlow(1L)
        val runs = mutableListOf<Long>()
        var cancelled = false
        val job = launch {
            runPasswordMaintenanceWhenReady(ready, foreground, unlocked, generation) {
                runs += it
                if (runs.size == 1) try { awaitCancellation() } finally { cancelled = true }
            }
        }
        advanceUntilIdle()
        ready.value = true
        advanceUntilIdle()
        assertTrue(runs.isEmpty())
        unlocked.value = true
        advanceTimeBy(1499)
        foreground.value = false
        advanceUntilIdle()
        assertTrue(runs.isEmpty())
        foreground.value = true
        advanceUntilIdle()
        assertEquals(listOf(1L), runs)
        unlocked.value = false
        generation.value++
        runCurrent()
        assertTrue(cancelled)
        unlocked.value = true
        advanceUntilIdle()
        assertTrue(job.isCompleted)
        assertEquals(listOf(1L, 2L), runs)
    }
}

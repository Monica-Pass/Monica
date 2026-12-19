package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.NativeApiTokenSummary

@OptIn(ExperimentalCoroutinesApi::class)
class NativeApiTokenListStoreTest {
    private val source = NativeApiTokenSource(1, "/test/vault.mdbx", null)
    private val first = listOf(NativeApiTokenSummary(1, "entry", "folder", "Work", "gitlab"))

    @Test fun selectedVaultBypassesTheBatchQueueAndIsReadOnlyOnce() = runTest {
        val sources = (1L..16L).map { source.copy(id = it) }
        val gate = CompletableDeferred<Unit>()
        val started = mutableListOf<Long>()
        val store = NativeApiTokenListStore(this, captureAuthorization = { {} }) { id ->
            started.add(id)
            if (id != 16L) gate.await()
            listOf(first.single().copy(databaseId = id))
        }
        store.request(sources)
        runCurrent()
        assertEquals(listOf(1L, 2L), started)
        assertEquals(sources.toSet(), store.state.value.loading)
        store.request(listOf(sources.last()))
        runCurrent()
        assertEquals(16L, store.state.value.rowsFor(sources.last()).single().databaseId)
        gate.complete(Unit)
        runCurrent()
        assertEquals((1L..16L).toList(), started.sorted())
        assertTrue(store.state.value.loading.isEmpty())
    }

    @Test fun revokedSessionDropsLateResultsAndQueuedReadsAndCanRefresh() = runTest {
        var generation = 0
        val gate = CompletableDeferred<Unit>()
        val sources = (1L..5L).map { source.copy(id = it) }
        val started = mutableListOf<Long>()
        val store = NativeApiTokenListStore(this, captureAuthorization = {
            val captured = generation
            return@NativeApiTokenListStore { check(captured == generation) }
        }) { id ->
            started.add(id)
            gate.await()
            first
        }
        store.request(sources)
        runCurrent()
        generation++
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(1L, 2L), started)
        assertEquals(NativeApiTokenListState(), store.state.value)
        store.request(sources, refresh = true)
        runCurrent()
        assertEquals(sources.toSet(), store.state.value.entries.keys)
    }

    @Test fun navigatingBackAndRefreshingNeverEmitsAnEmptyLoadedList() = runTest {
        var reads = 0
        val refreshed = CompletableDeferred<List<NativeApiTokenSummary>>()
        val store = NativeApiTokenListStore(this, captureAuthorization = { {} }) { if (++reads == 1) first else refreshed.await() }
        store.request(listOf(source)); runCurrent()
        assertEquals(first, store.state.value.rowsFor(source))
        store.request(listOf(source)); runCurrent()
        assertEquals(1, reads)
        store.request(listOf(source), refresh = true); runCurrent()
        assertEquals(first, store.state.value.rowsFor(source))
        assertTrue(source in store.state.value.loading)
        val updated = listOf(first.single().copy(title = "github"))
        refreshed.complete(updated); runCurrent()
        assertEquals(updated, store.state.value.rowsFor(source))
        assertTrue(store.state.value.loading.isEmpty())
    }

    @Test fun transientFailureKeepsTheLastSnapshotAndCanBeRetried() = runTest {
        var fail = false
        val store = NativeApiTokenListStore(this, captureAuthorization = { {} }) { if (fail) error("test read failure") else first }
        store.request(listOf(source)); runCurrent()
        fail = true; store.request(listOf(source), refresh = true); runCurrent()
        assertEquals(first, store.state.value.rowsFor(source))
        assertTrue(source in store.state.value.failed)
        fail = false; store.request(listOf(source), refresh = true); runCurrent()
        assertTrue(store.state.value.failed.isEmpty())
    }

    @Test fun accessTimesAndStatusChangesDoNotTriggerNativeReads() = runTest {
        var reads = 0
        val store = NativeApiTokenListStore(this, captureAuthorization = { {} }) { reads++; first }
        val db = LocalMdbxDatabase(id = 1, name = "Work", filePath = source.path, lastAccessedAt = 1)
        store.request(listOf(db.nativeApiTokenSource())); runCurrent()
        store.request(listOf(db.copy(lastAccessedAt = 2, name = "Renamed", lastSyncStatus = "SYNCING").nativeApiTokenSource()))
        runCurrent()
        assertEquals(1, reads)
    }

    @Test fun simultaneousConsumersShareOneReadAndAMutationRequestsOneFollowUp() = runTest {
        var reads = 0
        val pending = CompletableDeferred<List<NativeApiTokenSummary>>()
        val updated = listOf(first.single().copy(title = "updated"))
        val store = NativeApiTokenListStore(this, captureAuthorization = { {} }) { if (++reads == 1) pending.await() else updated }
        store.request(listOf(source)); store.request(listOf(source), refresh = true); runCurrent()
        assertEquals(1, reads)
        store.invalidate(1); store.invalidate(1); runCurrent()
        pending.complete(first); runCurrent()
        assertEquals(2, reads)
        assertEquals(updated, store.state.value.rowsFor(source))
    }

    @Test fun syncRetainsRowsButReplacingTheDatabaseFileDoesNot() = runTest {
        var reads = 0
        val pending = CompletableDeferred<List<NativeApiTokenSummary>>()
        val store = NativeApiTokenListStore(this, captureAuthorization = { {} }) { if (++reads == 1) first else pending.await() }
        store.request(listOf(source)); runCurrent()
        val synced = source.copy(syncedAt = 100)
        store.request(listOf(synced)); runCurrent()
        assertEquals(first, store.state.value.rowsFor(synced))
        val replacement = source.copy(path = "/test/another.mdbx")
        store.request(listOf(replacement)); runCurrent()
        assertTrue(store.state.value.rowsFor(replacement).isEmpty())
        pending.complete(emptyList()); runCurrent()
    }
}

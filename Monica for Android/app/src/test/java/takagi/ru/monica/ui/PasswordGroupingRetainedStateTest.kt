package takagi.ru.monica.ui

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.password.MdbxStackScope
import takagi.ru.monica.ui.password.PasswordAggregateRetainedState
import takagi.ru.monica.ui.password.PasswordGroupingEntryRevision
import takagi.ru.monica.ui.password.PasswordGroupingSnapshotKey
import takagi.ru.monica.ui.password.PasswordManualStackMetadata
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.viewmodel.CategoryFilter

class PasswordGroupingRetainedStateTest {
    @Test fun identicalRowsCannotReuseGroupingFromAnotherNativeRevision() {
        val state = PasswordAggregateRetainedState()
        val config = PasswordGroupingConfig(false, StackCardMode.AUTO, "smart", "strict", emptySet(), emptyMap(), "Untitled")
        val key = PasswordGroupingSnapshotKey(emptyList(), config, nativeRevision = Any())
        assertTrue(state.updateGroupingIfCurrent(state.currentGeneration(), key, emptyMap()))
        assertTrue(state.groupingSeed(key).isExactMatch)
        assertFalse(state.groupingSeed(key.copy(nativeRevision = Any())).hasSnapshot)
        assertFalse(state.groupingSeed(key.copy(nativeRevision = null)).hasSnapshot)
        assertFalse(state.groupingSeed(key.copy(config = config.copy(effectiveNoStackEntryIds = setOf(1)))).hasSnapshot)
    }

    @Test fun searchReusesOnlyCurrentMdbxRowsWithinTheSameUnlockedSource() {
        val state = PasswordAggregateRetainedState()
        val scope = MdbxStackScope(CategoryFilter.MdbxDatabase(7), "source", 10, 11, 12)
        val row = PasswordGroupingEntryRevision(1, 2, "ref")
        val metadata = PasswordManualStackMetadata(listOf(row, row.copy(id = 3)), mapOf(1L to "group"), emptySet(), scope)
        state.updateManualStackMetadata(metadata)
        val subset = listOf(row)
        assertSame(metadata, state.seedManualStackMetadata(subset, scope))
        assertNull(state.seedManualStackMetadata(listOf(row.copy(mdbxNativeRef = "changed")), scope))
        assertNull(state.seedManualStackMetadata(listOf(row.copy(updatedAtMillis = 3)), scope))
        for (other in listOf(scope.copy(filter = CategoryFilter.MdbxDatabase(8)), scope.copy(activePath = "other"),
            scope.copy(syncedAt = 11), scope.copy(lockGeneration = 12), scope.copy(readGeneration = 13), null)) {
            assertNull(state.seedManualStackMetadata(subset, other))
            assertNull(state.seedManualStackMetadata(metadata.revisions, other))
        }
        state.clear()
        assertNull(state.seedManualStackMetadata(subset, scope))
    }

    @Test fun onlyExactSnapshotsMaySkipGroupingAndLockClearsThem() {
        val state = PasswordAggregateRetainedState()
        val entries = listOf(PasswordEntry(id = 1, title = "Example", username = "user", website = "https://example.invalid", password = "synthetic"))
        val config = PasswordGroupingConfig(false, StackCardMode.AUTO, "title", "strict", emptySet(), emptyMap(), "Untitled")
        val key = PasswordGroupingSnapshotKey(entries, config)
        val generation = state.currentGeneration()
        assertTrue(state.updateGroupingIfCurrent(generation, key, mapOf("Example" to entries)))
        assertTrue(state.groupingSeed(key).isExactMatch)
        val changedMetadata = key.copy(config = config.copy(effectiveNoStackEntryIds = setOf(1)))
        assertTrue(state.groupingSeed(changedMetadata).hasSnapshot)
        assertFalse(state.groupingSeed(changedMetadata).isExactMatch)
        assertFalse(state.groupingSeed(key.copy(sourceEntries = entries.map { it.copy(title = "Edited") })).hasSnapshot)
        state.clear()
        assertFalse(state.groupingSeed(key).hasSnapshot)
        assertFalse(state.updateGroupingIfCurrent(generation, key, mapOf("Example" to entries)))
    }
}

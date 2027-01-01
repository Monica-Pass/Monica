package takagi.ru.monica.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.password.PasswordAggregateRetainedState
import takagi.ru.monica.ui.password.PasswordGroupingSnapshotKey
import takagi.ru.monica.ui.password.PasswordGroupingSnapshotSeed

private class CompletedGrouping(
    val inputs: PasswordGroupingSnapshotKey,
    val groups: Map<String, List<PasswordEntry>>,
)

/** A grouping and the inputs it covers advance together. A revoked or replaced
 * native revision must never supply rows to its successor while work is pending. */
@Composable
internal fun rememberPasswordGrouping(
    source: Any,
    inputs: PasswordGroupingSnapshotKey,
    retained: PasswordAggregateRetainedState,
    canRead: Boolean,
    metadataReady: Boolean,
    immediate: Map<String, List<PasswordEntry>>?,
    useExpandedProjects: Boolean,
): PasswordGroupingSnapshotSeed {
    val empty = remember { PasswordGroupingSnapshotSeed(emptyMap(), false) }
    if (!canRead) return empty
    val seed = remember(source, inputs, retained) { retained.groupingSeed(inputs) }
    var completed by remember(source) { mutableStateOf<CompletedGrouping?>(null) }
    val available = immediate ?: seed.groups.takeIf { seed.isExactMatch } ?: remember(inputs, metadataReady) {
        if (metadataReady && (inputs.nativeRevision != null || inputs.scope != null)) {
            immediateExpandedProjects(inputs.sourceEntries, inputs.config)
        } else null
    }
    LaunchedEffect(source, inputs, metadataReady, available != null, useExpandedProjects) {
        if (!metadataReady) return@LaunchedEffect
        val generation = retained.currentGeneration()
        val groups = available ?: if (inputs.sourceEntries.isEmpty()) emptyMap() else withContext(Dispatchers.Default) {
            if (useExpandedProjects) {
                tryGroupExpandedProjects(inputs.sourceEntries, inputs.config)?.let { return@withContext it }
            }
            buildGroupedPasswordsForEntries(inputs.sourceEntries, inputs.config)
        }
        if (retained.updateGroupingIfCurrent(generation, inputs, groups)) completed = CompletedGrouping(inputs, groups)
    }
    if (available != null && metadataReady) return PasswordGroupingSnapshotSeed(available, true, true)
    val result = completed
    if (result != null && result.inputs == inputs && metadataReady) {
        return PasswordGroupingSnapshotSeed(result.groups, true, true)
    }
    if (seed.hasSnapshot) return seed.copy(isExactMatch = false)
    if (result != null && inputs.nativeRevision == null) return PasswordGroupingSnapshotSeed(result.groups, true)
    return empty
}

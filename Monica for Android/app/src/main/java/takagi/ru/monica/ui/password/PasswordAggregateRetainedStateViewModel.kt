package takagi.ru.monica.ui.password

import androidx.lifecycle.ViewModel
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.keepass.KeePassNativeGroupIdentity
import takagi.ru.monica.ui.PasswordGroupingConfig
import takagi.ru.monica.viewmodel.CategoryFilter

internal data class KeePassAggregateSource(
    val presentationId: Any,
    val foreground: Long?,
    val group: KeePassNativeGroupIdentity?,
)

internal data class PasswordAggregateSnapshotKey(
    val displayedContentTypes: Set<PasswordPageContentType>,
    val searchQuery: String,
    val categoryFilter: CategoryFilter,
    val localCategoryIdsInScope: Set<Long>,
    val nativeSource: KeePassAggregateSource? = null,
)

internal data class PasswordAggregateSnapshotSeed(
    val items: List<PasswordAggregateListItemUi>,
    val hasSnapshot: Boolean,
)

internal data class PasswordGroupingSnapshotKey(
    val sourceEntries: List<PasswordEntry>,
    val config: PasswordGroupingConfig,
    val scope: MdbxStackScope? = null,
    val nativeRevision: Any? = null,
)

internal data class PasswordGroupingSnapshotSeed(
    val groups: Map<String, List<PasswordEntry>>,
    val hasSnapshot: Boolean,
    val isExactMatch: Boolean = false,
)

internal data class PasswordGroupingEntryRevision(
    val id: Long,
    val updatedAtMillis: Long,
    val mdbxNativeRef: String? = null,
)

internal data class MdbxStackScope(
    val filter: CategoryFilter,
    val activePath: String,
    val syncedAt: Long?,
    val lockGeneration: Long,
    val readGeneration: Long,
)

internal data class PasswordManualStackMetadata(
    val revisions: List<PasswordGroupingEntryRevision>,
    val manualStackGroupByEntryId: Map<Long, String>,
    val noStackEntryIds: Set<Long>,
    val scope: MdbxStackScope? = null,
) {
    // Built with the field map off the UI thread. A search can use only known, current rows.
    private val indexedRevisions = if (scope != null) revisions.toHashSet() else emptySet()

    fun covers(requested: List<PasswordGroupingEntryRevision>): Boolean =
        requested.size <= indexedRevisions.size && indexedRevisions.containsAll(requested)
}

internal class PasswordAggregateRetainedState {
    private var snapshotKey: PasswordAggregateSnapshotKey? = null
    private var snapshotItems: List<PasswordAggregateListItemUi> = emptyList()
    private var groupingSnapshotKey: PasswordGroupingSnapshotKey? = null
    private var groupingSnapshotGroups: Map<String, List<PasswordEntry>> = emptyMap()
    private var manualStackMetadata: PasswordManualStackMetadata? = null
    private var generation: Long = 0L

    fun currentGeneration(): Long = generation

    fun seed(key: PasswordAggregateSnapshotKey): PasswordAggregateSnapshotSeed {
        val matches = snapshotKey == key
        return PasswordAggregateSnapshotSeed(
            items = if (matches) snapshotItems else emptyList(),
            hasSnapshot = matches,
        )
    }

    fun updateIfCurrent(
        expectedGeneration: Long,
        key: PasswordAggregateSnapshotKey,
        items: List<PasswordAggregateListItemUi>,
    ): Boolean {
        if (generation != expectedGeneration) return false
        snapshotKey = key
        snapshotItems = items
        return true
    }

    fun groupingSeed(key: PasswordGroupingSnapshotKey): PasswordGroupingSnapshotSeed {
        val matches = groupingSnapshotKey == key
        val compatible = groupingSnapshotKey?.isCompatibleWith(key) == true
        return PasswordGroupingSnapshotSeed(
            groups = if (matches || compatible) groupingSnapshotGroups else emptyMap(),
            hasSnapshot = matches || compatible,
            isExactMatch = matches,
        )
    }

    fun updateGroupingIfCurrent(
        expectedGeneration: Long,
        key: PasswordGroupingSnapshotKey,
        groups: Map<String, List<PasswordEntry>>,
    ): Boolean {
        if (generation != expectedGeneration) return false
        groupingSnapshotKey = key
        groupingSnapshotGroups = groups
        return true
    }

    fun seedManualStackMetadata(
        revisions: List<PasswordGroupingEntryRevision>,
        scope: MdbxStackScope? = null,
    ): PasswordManualStackMetadata? = manualStackMetadata?.takeIf {
        it.scope == scope && (it.revisions == revisions || (scope != null && it.covers(revisions)))
    }

    fun updateManualStackMetadata(metadata: PasswordManualStackMetadata) {
        manualStackMetadata = metadata
    }

    fun clear() {
        generation += 1L
        snapshotKey = null
        snapshotItems = emptyList()
        groupingSnapshotKey = null
        groupingSnapshotGroups = emptyMap()
        manualStackMetadata = null
    }
}

private fun PasswordGroupingSnapshotKey.isCompatibleWith(
    other: PasswordGroupingSnapshotKey,
): Boolean {
    if (nativeRevision != null || other.nativeRevision != null) return false
    if (scope != other.scope || sourceEntries != other.sourceEntries) return false
    return config.isStructurallyEqualTo(other.config)
}

private fun PasswordGroupingConfig.isStructurallyEqualTo(
    other: PasswordGroupingConfig,
): Boolean =
    isLocalOnlyView == other.isLocalOnlyView &&
        effectiveStackCardMode == other.effectiveStackCardMode &&
        effectiveGroupMode == other.effectiveGroupMode &&
        websiteStackMatchMode == other.websiteStackMatchMode &&
        untitledLabel == other.untitledLabel

internal class PasswordAggregateRetainedStateViewModel : ViewModel() {
    val retainedState = PasswordAggregateRetainedState()

    override fun onCleared() {
        retainedState.clear()
    }
}

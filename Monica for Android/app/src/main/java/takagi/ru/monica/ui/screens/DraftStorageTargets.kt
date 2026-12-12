package takagi.ru.monica.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.utils.decodeCreateLocation

// Keep only the destinations of an unsaved new item across Activity recreation.
// Existing items continue to take their initial targets from their verified source.
private val DraftTargetsSaver = Saver<SnapshotStateList<StorageTarget>, ArrayList<String>>(
    save = { targets -> targets.mapTo(ArrayList(), StorageTarget::stableKey) },
    restore = { keys -> keys.map { decodeCreateLocation(it) ?: return@Saver null }.toMutableStateList() },
)

@Composable
internal fun rememberDraftStorageTargets(
    creating: Boolean,
    existing: () -> List<StorageTarget> = { emptyList() },
): SnapshotStateList<StorageTarget> = if (creating) {
    rememberSaveable(saver = DraftTargetsSaver) { mutableStateListOf() }
} else {
    remember { existing().toMutableStateList() }
}

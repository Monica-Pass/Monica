package takagi.ru.monica.ui.password

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.keepass.KeePassMonicaPasswordStore
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.KeePassKdbxService

internal val LocalKeePassTags = compositionLocalOf { emptyMap<Long, List<String>>() }

@Composable
internal fun KeePassEntryTags(tags: List<String>, expanded: Boolean = false) {
    if (tags.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Label, stringResource(R.string.keepass_native_tags),
            modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            text = remember(tags) { tags.joinToString(" · ") },
            style = if (expanded) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun rememberKeePassTags(
    databaseId: Long?, id: Long, entryUuid: String? = null, credentialId: String? = null,
    store: KeePassMonicaPasswordStore? = null,
): List<String> {
    if (databaseId == null) return emptyList()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    if (!unlocked) return emptyList()
    val locks by KeePassKdbxService.nativeLockVersions.collectAsState()
    val version = locks[databaseId] ?: 0L
    if (store != null && KeePassMonicaPasswordStore.isUiId(id)) {
        val snapshots by store.presentationSnapshots.collectAsState()
        val snapshot = snapshots[databaseId] ?: return emptyList()
        return if (snapshot.lockVersion == version) snapshot.tagsById[id].orEmpty() else emptyList()
    }
    // Compatibility-index rows may refer to an already open file. Never unlock it for tags.
    val revisions by KeePassKdbxService.nativeIconVersions.collectAsState()
    val revision = revisions[databaseId]
    val generation by SessionManager.lockGeneration.collectAsState()
    return key(databaseId, entryUuid, credentialId, version, revision, generation) {
        val tags by produceState(emptyList<String>()) {
            value = withContext(Dispatchers.Default) {
                KeePassKdbxService.cachedNativeTags(databaseId, entryUuid, credentialId)
            }.takeIf {
                SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation &&
                    (KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L) == version &&
                    KeePassKdbxService.nativeIconVersions.value[databaseId] == revision
            }.orEmpty()
        }
        tags
    }
}

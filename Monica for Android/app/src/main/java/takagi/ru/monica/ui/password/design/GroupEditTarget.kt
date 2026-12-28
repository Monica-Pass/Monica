package takagi.ru.monica.ui.password.design

import androidx.compose.runtime.*
import java.util.UUID
import kotlinx.coroutines.launch
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.viewmodel.LocalKeePassViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel
import takagi.ru.monica.keepass.KeePassNativeGroupIdentity
import takagi.ru.monica.keepass.KeePassNativeGroupRecord
import takagi.ru.monica.ui.password.KeePassFileActions
import takagi.ru.monica.viewmodel.CategoryFilter

internal fun editableFolder(filter: CategoryFilter?, actions: KeePassFileActions?): KeePassNativeGroupRecord? {
    if (filter !is CategoryFilter.KeePassGroupFilter || actions == null ||
        !actions.available || !actions.writable || actions.busy) return null
    val read = actions.listRead ?: return null
    if (read.databaseId != filter.databaseId || !read.visible || read.failed || read.locked) return null
    val browser = read.snapshot?.sourceBrowser ?: return null
    if (browser.databaseId != filter.databaseId) return null
    val identity = if (filter.groupUuid.isNullOrBlank()) {
        browser.groupsByLegacyPath[filter.groupPath]?.singleOrNull()?.identity ?: return null
    } else {
        val uuid = runCatching { UUID.fromString(filter.groupUuid) }.getOrNull() ?: return null
        KeePassNativeGroupIdentity(filter.databaseId, uuid)
    }
    return browser.groupsByIdentity[identity]?.singleOrNull()?.takeUnless { it.isInRecycleBin }
}

internal typealias GroupEditor = (CategoryFilter?) -> (() -> Unit)?

/** Both menu and row actions resolve against the displayed, writable snapshot.
 * A lock or a new revision disposes the sheet and any in-flight image selection. */
@Composable
internal fun rememberGroupEditor(
    actions: KeePassFileActions?,
    passwords: PasswordViewModel,
    databases: LocalKeePassViewModel,
): GroupEditor {
    val read = actions?.listRead
    val snapshot = read?.snapshot
    if (actions == null || read == null || snapshot == null || !read.visible || read.locked ||
        read.failed || !actions.available || !actions.writable || actions.busy) return { null }
    val browser = snapshot.sourceBrowser
    val id = browser.databaseId
    val scope = rememberCoroutineScope()
    var target by remember(id, browser.sourceRevision, read.generation, snapshot.lockVersion) {
        mutableStateOf<CategoryFilter?>(null)
    }
    val group = editableFolder(target, actions)
    if (group != null) key(group.identity, browser.sourceRevision, read.generation, snapshot.lockVersion) {
        GroupSettingsSheet(group, browser.customIcons, { target = null }) { update, result ->
            scope.launch {
                if (!SessionManager.isUnlocked.value || passwords.monicaKeePassStore?.isPublished(snapshot) != true) {
                    target = null
                    return@launch
                }
                databases.updateNativeGroupProperties(id, group.identity.groupUuid, update, browser.sourceRevision.sha256)
                    .onSuccess {
                        target = null
                        result(null)
                        read.retry()
                        databases.refreshGroups(id)
                        passwords.refreshKeePassOverviewAfterNativeRead(id)
                    }.onFailure { result(it.message ?: it.javaClass.simpleName) }
            }
        }
    }
    return { filter -> if (editableFolder(filter, actions) == null) null else ({ target = filter }) }
}

package takagi.ru.monica.ui.password

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.R
import takagi.ru.monica.keepass.KeePassFileState
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.FolderStatusBar
import takagi.ru.monica.ui.components.FolderTone
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.PasswordViewModel

internal data class KeePassFileActions(
    val state: KeePassFileState, val writable: Boolean, val available: Boolean,
    val save: () -> Unit, val merge: () -> Unit, val reload: () -> Unit,
    val dismissStatus: () -> Unit = {},
    val listTransition: KeePassListTransition? = null,
    val listRead: KeePassListRead? = null,
) {
    val busy get() = listTransition != null || state == KeePassFileState.BUSY
    val showStatus get() = listTransition?.visible == true || available && state != KeePassFileState.READY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberKeePassFileActions(
    databaseId: Long?, viewModel: PasswordViewModel, onReloaded: () -> Unit,
): KeePassFileActions? {
    val store = viewModel.monicaKeePassStore ?: return null
    if (databaseId == null) return null
    val states by store.fileStates.collectAsStateWithLifecycle()
    val unlocked by SessionManager.isUnlocked.collectAsStateWithLifecycle()
    val lockVersions by KeePassKdbxService.nativeLockVersions.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val refreshed by rememberUpdatedState(onReloaded)
    var failed by remember(databaseId, unlocked, lockVersions[databaseId]) { mutableStateOf(false) }
    val notice = states[databaseId]
    val state = notice?.state ?: KeePassFileState.READY
    val available = unlocked && store.isDatabaseAvailable(databaseId)
    val writable = available && store.canWriteDatabase(databaseId)
    LaunchedEffect(databaseId, available, notice) {
        if (available && notice != null && state in setOf(KeePassFileState.SAVED,
                KeePassFileState.RELOADED, KeePassFileState.EXTERNAL_RELOADED, KeePassFileState.MERGED)) {
            delay(3000)
            store.dismissFileNotice(databaseId, notice)
        }
    }
    fun runOperation(operation: suspend () -> Unit) {
        scope.launch {
            try { operation(); refreshed() }
            catch (error: Exception) { if (error is CancellationException) throw error; failed = true }
        }
    }
    LaunchedEffect(databaseId, unlocked, lockVersions[databaseId], available, lifecycle) {
        if (!available) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (store.checkForExternalChanges(databaseId)) refreshed()
                delay(5000)
            }
        }
    }
    if (failed && unlocked) AlertDialog(onDismissRequest = { failed = false },
        title = { Text(stringResource(R.string.kp_file_failed)) }, text = { Text(stringResource(R.string.kp_file_failure_help)) },
        confirmButton = { TextButton(onClick = { failed = false }) { Text(stringResource(R.string.ok)) } })
    return KeePassFileActions(state, writable, available,
        save = { runOperation { store.saveDatabase(databaseId) } },
        merge = { runOperation { store.mergeCurrentDatabase(databaseId) } }, reload = { runOperation { viewModel.reloadNativeKeePassFile(databaseId) } },
        dismissStatus = { notice?.let { store.dismissFileNotice(databaseId, it) } })
}

@Composable
internal fun KeePassFileMenuItems(actions: KeePassFileActions, dismiss: () -> Unit) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.kp_file_save)) },
        leadingIcon = { Icon(Icons.Default.Save, null) },
        enabled = actions.writable && !actions.busy,
        onClick = { dismiss(); actions.save() },
        modifier = Modifier.testTag("keepass-file-save"),
    )
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.kp_file_merge)) },
        leadingIcon = { Icon(Icons.Default.Merge, null) },
        enabled = actions.writable && !actions.busy,
        onClick = { dismiss(); actions.merge() },
        modifier = Modifier.testTag("keepass-file-merge"),
    )
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.kp_file_reload)) },
        leadingIcon = { Icon(Icons.Default.Refresh, null) },
        enabled = actions.available && !actions.busy,
        onClick = { dismiss(); actions.reload() },
        modifier = Modifier.testTag("keepass-file-reload"),
    )
}

@Composable
internal fun KeePassFileStatus(actions: KeePassFileActions) {
    actions.listTransition?.let { transition ->
        if (transition.visible) KeePassListStatus(transition)
        return
    }
    val failed = actions.state == KeePassFileState.RELOAD_FAILED || actions.state == KeePassFileState.WRITE_FAILED
    if (!actions.showStatus) return
    val label = when (actions.state) {
        KeePassFileState.READY -> R.string.kp_file_ready
        KeePassFileState.BUSY -> R.string.kp_file_busy
        KeePassFileState.SAVED -> R.string.kp_file_saved
        KeePassFileState.EXTERNAL_RELOADED -> R.string.kp_file_external_reloaded
        KeePassFileState.RELOADED -> R.string.kp_file_reloaded
        KeePassFileState.MERGED -> R.string.kp_file_merged
        KeePassFileState.MERGED_CONFLICTS -> R.string.kp_file_merged_conflicts
        KeePassFileState.RELOAD_FAILED -> R.string.kp_file_reload_failed
        KeePassFileState.WRITE_FAILED -> R.string.kp_file_failed
    }
    val conflicts = actions.state == KeePassFileState.MERGED_CONFLICTS
    FolderStatusBar(
        label = stringResource(label),
        icon = when {
            failed -> Icons.Default.ErrorOutline
            conflicts -> Icons.Default.Warning
            actions.busy -> Icons.Default.HourglassEmpty
            else -> Icons.Default.CheckCircle
        },
        modifier = Modifier.testTag("keepass-file-status"),
        tone = when {
            failed -> FolderTone.Error
            conflicts -> FolderTone.Notice
            else -> FolderTone.Normal
        },
        busy = actions.busy,
    ) {
        if (failed) {
            IconButton(onClick = hapticClick(actions.reload), enabled = actions.available, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Refresh, stringResource(R.string.kp_file_reload), Modifier.size(20.dp))
            }
        }
        if (failed || conflicts) {
            IconButton(onClick = hapticClick(actions.dismissStatus), modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, stringResource(R.string.close), Modifier.size(18.dp))
            }
        }
    }
}

internal fun KeePassFileActions.withListTransition(transition: KeePassListTransition?, read: KeePassListRead? = null) =
    copy(listTransition = transition, listRead = read, writable = writable && transition == null, available = available && transition == null)

@Composable
private fun KeePassListStatus(transition: KeePassListTransition) {
    val action = when {
        transition.locked -> transition.unlock
        transition.failed -> transition.retry
        else -> null
    }
    val actionLabel = when {
        transition.locked -> stringResource(R.string.kp_list_unlock)
        transition.failed -> stringResource(R.string.kp_file_reload)
        else -> null
    }
    // A full-width action keeps the compact status height and a generous horizontal target.
    // clickable retains Compose's expanded minimum touch target without enlarging the layout.
    val actionModifier = if (action != null) Modifier
        .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = hapticClick(action))
        .testTag(if (transition.locked) "keepass-list-unlock" else "keepass-list-retry") else Modifier
    val title = when {
        transition.locked -> stringResource(R.string.kp_list_locked)
        transition.failed -> stringResource(R.string.kp_list_failed)
        else -> stringResource(R.string.kp_list_loading)
    }
    val source = transition.previousSource?.takeUnless { transition.locked }
    // Revocation of a preview must discard even the outgoing label immediately.
    key(source, transition.locked) {
        FolderStatusBar(
            label = title + (source?.let { " · " + stringResource(R.string.kp_list_preview, it.name) } ?: ""),
            icon = when {
                transition.locked -> Icons.Default.Lock
                transition.failed -> Icons.Default.ErrorOutline
                else -> Icons.Default.HourglassEmpty
            },
            modifier = Modifier.testTag("keepass-list-status"),
            tone = when {
                transition.locked -> FolderTone.Locked
                transition.failed -> FolderTone.Error
                else -> FolderTone.Normal
            },
            busy = !transition.locked && !transition.failed,
            action = actionModifier,
        ) {
            if (actionLabel != null) Text(actionLabel, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}

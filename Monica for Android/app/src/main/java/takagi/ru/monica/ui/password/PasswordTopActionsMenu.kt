package takagi.ru.monica.ui.password

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxCapability
import takagi.ru.monica.data.isRemoteSource
import takagi.ru.monica.data.supports
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.mdbxPathShouldFlushPendingUpload
import takagi.ru.monica.ui.screens.displayPath
import takagi.ru.monica.ui.screens.rememberScreenStrings
import takagi.ru.monica.viewmodel.MdbxViewModel

internal val PasswordTopActionsMenuOffset = DpOffset(x = 0.dp, y = 6.dp)

@Composable
internal fun PasswordTopActionsDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    showNearbySync: Boolean = false,
    quickActions: List<TopMenuQuickAction> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    TopActionsMenuPopup(
        expanded = expanded,
        onDismiss = onDismissRequest,
        modifier = modifier,
        quickActions = quickActions,
    ) {
        if (showNearbySync) {
            NearbySyncTopActionsMenuItem(onDismissMenu = onDismissRequest)
        }
        content()
    }
}

@Composable
internal fun passwordTopQuickActions(
    onScan: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null,
    onTrash: (() -> Unit)? = null,
): List<TopMenuQuickAction> = buildList {
    onScan?.let {
        add(
            TopMenuQuickAction(
                label = stringResource(R.string.passkey_scan_qr_menu_title),
                icon = Icons.Default.QrCodeScanner,
                onClick = it,
                preferIconOnly = true,
            )
        )
    }
    onArchive?.let {
        add(
            TopMenuQuickAction(
                label = stringResource(R.string.archive_page_title),
                icon = Icons.Default.Archive,
                onClick = it,
                preferIconOnly = true,
            )
        )
    }
    onTrash?.let {
        add(TopMenuQuickAction(
            label = stringResource(R.string.timeline_trash_title),
            icon = Icons.Default.Delete,
            onClick = it,
            preferIconOnly = true,
        ))
    }
}

@Composable
internal fun PasskeyScanTopActionsMenuItem(
    onDismissMenu: () -> Unit,
    onScanFidoQr: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.passkey_scan_qr_menu_title)) },
        leadingIcon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
        onClick = {
            onDismissMenu()
            onScanFidoQr()
        },
    )
}

@Composable
internal fun CommonPasswordTopActionsMenuItems(
    onDismissMenu: () -> Unit,
    onShowDisplayOptions: () -> Unit,
    onOpenCommonAccountTemplates: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenArchive: () -> Unit,
    showDisplayOptionsEntry: Boolean = true,
    showArchiveEntry: Boolean = true,
    showSettingsEntry: Boolean = false,
    onOpenSettings: (() -> Unit)? = null,
    onScanFidoQr: (() -> Unit)? = null,
    showTrashEntry: Boolean = true,
    onOpenTimeline: () -> Unit = {},
) {
    if (showDisplayOptionsEntry) {
        TopActionsMenuItem(
            text = { Text(stringResource(R.string.display_options_menu_title)) },
            leadingIcon = { Icon(Icons.Default.DashboardCustomize, contentDescription = null) },
            onClick = {
                onDismissMenu()
                onShowDisplayOptions()
            }
        )
    }
    if (onScanFidoQr != null) {
        PasskeyScanTopActionsMenuItem(onDismissMenu = onDismissMenu, onScanFidoQr = onScanFidoQr)
    }
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.common_account_title)) },
        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
        onClick = {
            onDismissMenu()
            onOpenCommonAccountTemplates()
        }
    )
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.tl_ui_title)) },
        leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
        onClick = {
            onDismissMenu()
            onOpenTimeline()
        }
    )
    if (showTrashEntry) TopActionsMenuItem(
        text = { Text(stringResource(R.string.timeline_trash_title)) },
        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
        onClick = {
            onDismissMenu()
            onOpenTrash()
        }
    )
    if (showArchiveEntry) {
        TopActionsMenuItem(
            text = { Text(stringResource(R.string.archive_page_title)) },
            leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
            onClick = {
                onDismissMenu()
                onOpenArchive()
            }
        )
    }
    if (showSettingsEntry && onOpenSettings != null) {
        TopActionsMenuItem(
            text = { Text(stringResource(R.string.nav_settings)) },
            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
            onClick = {
                onDismissMenu()
                onOpenSettings()
            }
        )
    }
}

@Composable
internal fun KeepassRefreshTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = {
            Text(stringResource(R.string.kp_file_reload))
        },
        leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
internal fun KeepassNativeManagerTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.keepass_native_open_manager)) },
        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
internal fun MdbxSyncTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.legacy_ui_sync_mdbx)) },
        leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) },
        onClick = onClick
    )
}

/** An aggregate list has no selected vault. Never infer a target from a search hit. */
@Composable
internal fun AggregateMdbxSyncAction(
    databases: List<LocalMdbxDatabase>,
    model: MdbxViewModel?,
    dismissMenu: (() -> Unit)? = null,
) {
    val unlocked by SessionManager.isUnlocked.collectAsState()
    if (model == null || !unlocked) return
    val targets = remember(databases) {
        databases.filter { it.sourceId != null && it.isRemoteSource() && it.supports(MdbxCapability.REMOTE_SYNC) }
    }
    if (targets.isEmpty()) return
    val generation = SessionManager.lockGeneration.collectAsState().value
    var choosing by remember(generation, targets.map { it.id }) { mutableStateOf(false) }
    fun sync(database: LocalMdbxDatabase) {
        choosing = false
        dismissMenu?.invoke()
        if (!SessionManager.isUnlocked.value || SessionManager.lockGeneration.value != generation) return
        if (database.mdbxPathShouldFlushPendingUpload()) model.flushPendingVaultUpload(database.id)
        else model.syncVault(database.id)
    }
    val open: () -> Unit = {
        val only = targets.singleOrNull()
        if (only != null) sync(only) else choosing = !choosing
    }
    if (dismissMenu != null) {
        MdbxSyncTopActionsMenuItem(onClick = open)
        if (choosing) MdbxSyncChoices(targets, ::sync)
    } else {
        Box {
            IconButton(onClick = hapticClick(open)) {
                Icon(Icons.Default.Sync, stringResource(R.string.legacy_ui_sync_mdbx))
            }
            PasswordTopActionsDropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                MdbxSyncChoices(targets, ::sync)
            }
        }
    }
}

@Composable
private fun MdbxSyncChoices(targets: List<LocalMdbxDatabase>, onChoose: (LocalMdbxDatabase) -> Unit) {
    val context = LocalContext.current
    val strings = rememberScreenStrings()
    val labels = remember(targets, context, strings) {
        val names = targets.groupingBy { it.name }.eachCount()
        val paths = targets.map { if (names[it.name] == 1) it.name else it.displayPath(context, strings) }
        val counts = paths.groupingBy { it }.eachCount()
        paths.mapIndexed { index, path -> if (counts[path] == 1) path else "$path · #${targets[index].id}" }
    }
    targets.forEachIndexed { index, database ->
        TopActionsMenuItem(
            text = { Text(labels[index]) },
            leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
            onClick = { onChoose(database) },
        )
    }
}

@Composable
internal fun MdbxCreateSnapshotTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.mdbx_create_snapshot_menu)) },
        leadingIcon = { Icon(Icons.Default.Restore, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
internal fun MdbxCommitHistoryTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.mdbx_commit_history_menu)) },
        leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
internal fun BitwardenSyncTopActionsMenuItem(
    isSyncing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = {
            Text(
                if (isSyncing) {
                    "${stringResource(R.string.sync_status_syncing_short)}..."
                } else {
                    stringResource(R.string.sync_bitwarden_database_menu)
                }
            )
        },
        leadingIcon = {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(Icons.Default.Sync, contentDescription = null)
            }
        },
        enabled = enabled,
        onClick = onClick
    )
}

@Composable
internal fun BitwardenReunlockTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.reunlock_current_database_menu)) },
        leadingIcon = { Icon(Icons.Default.LockOpen, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
internal fun BitwardenLockTopActionsMenuItem(
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.lock_current_database_menu)) },
        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
internal fun BitwardenClearCacheTopActionsMenuItem(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TopActionsMenuItem(
        text = { Text(stringResource(R.string.clear_bitwarden_cache_menu)) },
        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
        enabled = enabled,
        destructive = true,
        onClick = onClick
    )
}

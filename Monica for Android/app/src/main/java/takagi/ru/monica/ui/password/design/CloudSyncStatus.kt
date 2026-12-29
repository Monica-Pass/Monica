package takagi.ru.monica.ui.password.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.sync.*
import takagi.ru.monica.sync.VaultSyncStep.*
import takagi.ru.monica.ui.MdbxPathSyncState
import takagi.ru.monica.ui.QuickStatusKeePassSyncState
import takagi.ru.monica.ui.keepassQuickSyncStatusLabel

internal fun syncProvider(source: MdbxSourceType): Int? = when (source) {
    MdbxSourceType.REMOTE_WEBDAV -> R.string.keepass_webdav_database_badge
    MdbxSourceType.REMOTE_GOOGLE_DRIVE -> R.string.keepass_gdrive_database_badge
    MdbxSourceType.REMOTE_ONEDRIVE -> R.string.keepass_onedrive_database_badge
    else -> null
}

internal fun syncProvider(source: KeePassDatabaseSourceType): Int? = when (source) {
    KeePassDatabaseSourceType.REMOTE_WEBDAV -> R.string.keepass_webdav_database_badge
    KeePassDatabaseSourceType.REMOTE_GOOGLE_DRIVE -> R.string.keepass_gdrive_database_badge
    KeePassDatabaseSourceType.REMOTE_ONEDRIVE -> R.string.keepass_onedrive_database_badge
    else -> null
}

private fun VaultSyncStep.presentation() = when (this) {
    CONNECT -> R.string.vault_stage_connect to Icons.Rounded.CloudQueue
    SCAN -> R.string.vault_stage_scan to Icons.AutoMirrored.Rounded.ManageSearch
    CHECK_ATTACHMENTS -> R.string.vault_stage_check to Icons.Rounded.AttachFile
    UPLOAD_ATTACHMENT -> R.string.vault_stage_push_file to Icons.Rounded.CloudUpload
    DOWNLOAD_ATTACHMENT -> R.string.vault_stage_pull_file to Icons.Rounded.CloudDownload
    SAVE_ATTACHMENT -> R.string.vault_stage_save_file to Icons.Rounded.AttachFile
    SEND_SEGMENTS -> R.string.vault_stage_sent to Icons.Rounded.ArrowUpward
    RECEIVE_SEGMENTS -> R.string.vault_stage_receive to Icons.Rounded.ArrowDownward
    APPLY -> R.string.vault_stage_apply to Icons.AutoMirrored.Rounded.PlaylistAddCheck
    REFRESH -> R.string.vault_stage_refresh to Icons.Rounded.ViewList
    COMPARE -> R.string.vault_stage_compare to Icons.AutoMirrored.Rounded.CompareArrows
    DOWNLOAD -> R.string.vault_stage_download to Icons.Rounded.CloudDownload
    MERGE -> R.string.vault_stage_merge to Icons.Rounded.Merge
    SAVE -> R.string.vault_stage_save to Icons.Rounded.Save
    UPLOAD -> R.string.vault_stage_upload to Icons.Rounded.CloudUpload
    VERIFY -> R.string.vault_stage_verify to Icons.AutoMirrored.Rounded.FactCheck
}

@Composable
private fun VaultSyncProgress.label(): String {
    val title = step.presentation().first
    return when (step) {
        RECEIVE_SEGMENTS -> if (total != null && total > 0) stringResource(title, completed, total)
            else stringResource(R.string.vault_stage_download)
        SAVE_ATTACHMENT -> stringResource(title, completed)
        SEND_SEGMENTS -> if (completed == 0) stringResource(R.string.vault_stage_upload) else stringResource(title, completed)
        else -> stringResource(title)
    }
}

@Composable
private fun PathSync.running(frame: VaultSyncProgress): PathSync {
    val total = frame.total?.takeIf { it > 0 }
    val description = when (frame.step) {
        RECEIVE_SEGMENTS -> total?.let { stringResource(R.string.vault_stage_segments, frame.completed, it) }
        APPLY -> stringResource(R.string.vault_stage_applied, frame.completed)
        else -> null
    }
    return copy(
        icon = frame.step.presentation().second,
        label = frame.label(),
        busy = true,
        detail = description,
        progress = total?.let { (frame.completed.toFloat() / it).coerceIn(0f, 1f) },
        previous = frame.previous?.let { stringResource(R.string.vault_stage_previous, it.label()) },
    )
}

@Composable
private fun PathSync.failure(kind: SyncErrorKind?): PathSync {
    val (title, glyph) = when (kind) {
        SyncErrorKind.CONFLICT -> R.string.sync_status_conflict_short to Icons.Rounded.SyncProblem
        SyncErrorKind.NETWORK_UNAVAILABLE -> R.string.legacy_ui_network_unavailable to Icons.Rounded.WifiOff
        SyncErrorKind.WIFI_REQUIRED -> R.string.legacy_ui_wifi_required to Icons.Rounded.Wifi
        SyncErrorKind.AUTH_REQUIRED -> R.string.legacy_ui_login_expired to Icons.Rounded.PersonOff
        SyncErrorKind.PERMISSION_DENIED -> R.string.legacy_ui_write_permission_missing to Icons.Rounded.Lock
        SyncErrorKind.TARGET_LOCKED -> R.string.legacy_ui_database_locked to Icons.Rounded.Lock
        else -> R.string.sync_status_failed_short to Icons.Rounded.SyncProblem
    }
    val waiting = kind == SyncErrorKind.NETWORK_UNAVAILABLE || kind == SyncErrorKind.WIFI_REQUIRED
    return copy(label = stringResource(title), icon = glyph, error = !waiting, attention = waiting)
}

@Composable
internal fun remoteKeePassStatus(state: QuickStatusKeePassSyncState, provider: Int): PathSync {
    val base = PathSync(Icons.Rounded.CloudDone, keepassQuickSyncStatusLabel(state),
        stringResource(R.string.legacy_ui_sync_keepass), false, false, false,
        "keepass-sync-emblem", state.onSync, provider, R.string.vault_format_kdbx)
    state.progress?.let { return key(it) { base.running(it.collectAsState().value) } }
    if (state.status == KeePassSyncStatus.CONFLICT || state.coordinatorPhase == SyncPhase.CONFLICT ||
        state.phase == KeePassSyncPhase.CONFLICT) return base.failure(SyncErrorKind.CONFLICT)
    if (state.hasCoordinatorError) return base.failure(state.coordinatorErrorKind)
    if (state.coordinatorPhase == SyncPhase.CANCELED) return base.copy(icon = Icons.Rounded.Refresh, attention = true)
    if (state.isRunning) {
        val step = when (state.phase) {
            KeePassSyncPhase.DOWNLOADING -> DOWNLOAD
            KeePassSyncPhase.UPLOADING -> UPLOAD
            KeePassSyncPhase.COMPARING -> COMPARE
            else -> CONNECT
        }
        return base.running(VaultSyncProgress(step))
    }
    return when (state.status) {
        KeePassSyncStatus.FAILED -> base.failure(null)
        KeePassSyncStatus.PENDING_UPLOAD -> base.copy(icon = Icons.Rounded.CloudUpload, attention = true)
        KeePassSyncStatus.REMOTE_CHANGED -> base.copy(icon = Icons.Rounded.CloudDownload, attention = true)
        else -> base
    }
}

@Composable
internal fun remoteMdbxStatus(state: MdbxPathSyncState, provider: Int): PathSync {
    val task by remember(state.databaseId) {
        SyncTaskRunner.observe(SyncTarget.MdbxVault(state.databaseId))
    }.collectAsState(initial = null)
    val base = PathSync(Icons.Rounded.Sync, stringResource(R.string.sync_status_pending_short),
        stringResource(R.string.legacy_ui_sync_mdbx), false, false, false,
        "mdbx-sync-emblem", state.onSync, provider)
    val current = task
    current?.vaultProgress?.let { return key(it) { base.running(it.collectAsState().value) } }
    if (state.lastSyncStatus == MdbxSyncStatus.CONFLICT.name || current?.phase == SyncPhase.CONFLICT) {
        return base.failure(SyncErrorKind.CONFLICT)
    }
    current?.lastError?.let { return base.failure(it.kind) }
    if (current?.phase == SyncPhase.CANCELED) return base.copy(icon = Icons.Rounded.Refresh,
        label = stringResource(R.string.legacy_ui_sync_cancelled), attention = true)
    return when {
        state.lastSyncStatus == MdbxSyncStatus.FAILED.name -> base.failure(null)
        state.lastSyncStatus == MdbxSyncStatus.REMOTE_CHANGED.name -> base.copy(
            label = stringResource(R.string.legacy_ui_remote_updated), icon = Icons.Rounded.CloudDownload, attention = true)
        state.pendingCount > 0 -> base.copy(label = stringResource(R.string.legacy_ui_unsynced_count, state.pendingCount),
            icon = Icons.Rounded.CloudUpload, attention = true)
        state.lastSyncStatus == MdbxSyncStatus.IN_SYNC.name -> base.copy(
            icon = Icons.Rounded.CloudDone, label = stringResource(R.string.sync_status_synced_short),
            detail = current?.vaultSummary?.let {
                stringResource(R.string.vault_stage_summary, it.uploaded, it.downloaded, it.restoredAttachments)
            })
        else -> base
    }
}

package design.monica.details.sheetlab

import androidx.compose.material.icons.Icons.Rounded
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource as str
import design.monica.details.R.string.*

internal enum class Kind { Plain, Busy, Lock, Retry, Done, Notice, Error, Sync, Bw, Mdbx, Batch }

// Visual fixtures only. Priority and authorization belong to the application.
internal enum class Rail(val label: Int, val icon: ImageVector, val kind: Kind = Kind.Plain) {
    Path(fm_name, Rounded.Folder),
    Loading(rail_kp_list_loading, Rounded.HourglassEmpty, Kind.Busy),
    Previous(rail_kp_list_preview, Rounded.HourglassEmpty, Kind.Busy),
    All(rail_kp_list_loading_databases, Rounded.Layers, Kind.Busy),
    Locked(rail_kp_list_locked, Rounded.Lock, Kind.Lock),
    VaultLocked(rail_legacy_ui_database_locked, Rounded.Lock, Kind.Lock),
    Failed(rail_kp_list_failed, Rounded.ErrorOutline, Kind.Retry),
    Busy(rail_kp_file_busy, Rounded.Save, Kind.Busy),
    Saved(rail_kp_file_saved, Rounded.Check, Kind.Done),
    External(rail_kp_file_external_reloaded, Rounded.Refresh, Kind.Done),
    Reloaded(rail_kp_file_reloaded, Rounded.Check, Kind.Done),
    Merged(rail_kp_file_merged, Rounded.Merge, Kind.Done),
    History(rail_kp_file_merged_conflicts, Rounded.History, Kind.Notice),
    ReadError(rail_kp_file_reload_failed, Rounded.ErrorOutline, Kind.Error),
    WriteError(rail_kp_file_failed, Rounded.ErrorOutline, Kind.Error),
    Local(rail_legacy_ui_local_database, Rounded.Storage, Kind.Sync),
    Syncing(rail_sync_status_syncing_short, Rounded.Sync, Kind.Sync),
    Synced(rail_sync_status_synced_short, Rounded.CloudDone, Kind.Sync),
    Pending(rail_legacy_ui_upload_pending, Rounded.CloudUpload, Kind.Sync),
    Changed(rail_legacy_ui_remote_updated, Rounded.CloudDownload, Kind.Sync),
    Conflict(rail_sync_conflict, Rounded.SyncProblem, Kind.Sync),
    SyncError(rail_sync_status_failed_short, Rounded.CloudOff, Kind.Sync),
    Offline(rail_legacy_ui_network_unavailable, Rounded.WifiOff, Kind.Sync),
    Wifi(rail_legacy_ui_wifi_required, Rounded.Wifi, Kind.Sync),
    Blocked(rail_legacy_ui_sync_blocked, Rounded.Block, Kind.Sync),
    TargetLocked(rail_legacy_ui_database_locked, Rounded.Lock, Kind.Sync),
    Network(rail_legacy_ui_network_connection_failed, Rounded.CloudOff, Kind.Sync),
    Auth(rail_legacy_ui_login_expired, Rounded.PersonOff, Kind.Sync),
    Permission(rail_legacy_ui_write_permission_missing, Rounded.EditOff, Kind.Sync),
    Canceled(rail_legacy_ui_sync_cancelled, Rounded.Cancel, Kind.Sync),
    BwPending(rail_sync_status_pending_short, Rounded.Schedule, Kind.Bw),
    BwSync(rail_sync_status_syncing_short, Rounded.Sync, Kind.Bw),
    Mdbx(fm_name, Rounded.Folder, Kind.Mdbx),
    MdbxPending(rail_legacy_ui_unsynced_count, Rounded.CloudUpload, Kind.Mdbx),
    MdbxSync(rail_sync_status_syncing_short, Rounded.Sync, Kind.Mdbx),
    MdbxConflict(rail_sync_conflict, Rounded.SyncProblem, Kind.Mdbx),
    MdbxError(rail_sync_status_failed_short, Rounded.CloudOff, Kind.Mdbx),
    MdbxChanged(rail_legacy_ui_remote_updated, Rounded.CloudDownload, Kind.Mdbx),
    Move(rail_move, Rounded.DriveFileMove, Kind.Batch),
    Copy(rail_copy, Rounded.ContentCopy, Kind.Batch),
    Moved(rail_legacy_ui_transfer_success, Rounded.Check, Kind.Batch),
    Copied(rail_legacy_ui_transfer_success, Rounded.Check, Kind.Batch),
    Delete(rail_legacy_ui_deleting, Rounded.Delete, Kind.Batch),
    Deleted(rail_legacy_ui_deleted_count, Rounded.Check, Kind.Batch),
    Partial(rail_batch_delete_notification_done_detail_partial, Rounded.ReportProblem, Kind.Batch),
    Incomplete(rail_batch_delete_incomplete_title, Rounded.ErrorOutline, Kind.Batch);

    val locked get() = kind == Kind.Lock || this == TargetLocked
    val path get() = this == Path || kind == Kind.Mdbx
    val busy get() = kind == Kind.Busy || this == Syncing || this == BwSync || this == MdbxSync
    val error get() = kind == Kind.Error || kind == Kind.Retry || when (this) {
        Conflict, SyncError, Network, Permission, Auth, MdbxConflict, MdbxError, Partial, Incomplete -> true
        else -> false
    }
    val attention get() = when (this) {
        History, Pending, Changed, Offline, Wifi, Blocked, MdbxPending, MdbxChanged -> true
        else -> false
    }

    @Composable fun caption(): String {
        val text = when (this) {
            Previous -> str(rail_kp_list_loading) + " · " + str(label, str(fm_root))
            All, MdbxPending -> str(label, 3)
            Moved, Copied -> str(label, str(if (this == Moved) rail_move else rail_copy), 12)
            Deleted -> str(label, 12)
            Partial -> str(label, 9, 3)
            Move, Copy -> str(label) + " · " + str(fm_root) + " → " + str(fm_work)
            else -> str(label)
        }
        return when (kind) {
            Kind.Bw -> "Bitwarden · $text"
            Kind.Sync -> if (locked) "KeePass · $text" else str(fm_root) + " · " + text
            Kind.Mdbx -> if (this == Mdbx) "MDBX" else "MDBX · $text"
            else -> text
        }
    }
}

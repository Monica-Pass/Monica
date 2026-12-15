package takagi.ru.monica.ui.accountsync

import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import takagi.ru.monica.notifications.LoginService

internal enum class SyncPhase { CURRENT, RUNNING, PENDING, FAILED, LOCKED }

internal enum class TargetKind(val extension: String = "") {
    KDBX(".kdbx"), MDBX(".mdbx"), BITWARDEN, BACKUP
}

internal data class SyncItem(
    val name: String,
    val status: Int,
    val route: String,
    val kind: TargetKind = TargetKind.KDBX,
    val id: String = name,
    val lastSuccess: String? = null,
    val issue: String? = null,
    val sync: (() -> Unit)?,
) {
    val backup get() = kind == TargetKind.BACKUP
    val canRun get() = sync != null
    val phase get() = when (status) {
        R.string.sync_status_failed_short, R.string.sync_status_conflict_short -> SyncPhase.FAILED
        R.string.sync_status_syncing_short -> SyncPhase.RUNNING
        R.string.ime_state_locked -> SyncPhase.LOCKED
        R.string.sync_status_synced_short -> SyncPhase.CURRENT
        else -> SyncPhase.PENDING
    }
}

internal data class SyncAccount(
    val provider: Int,
    val identity: String,
    val name: String,
    val route: String,
    val items: List<SyncItem> = emptyList(),
    val needsLogin: Boolean = false,
) {
    val id get() = "$provider:$identity"
    val targets get() = items
    val vaults get() = targets.filterNot { it.backup }
    val busy get() = targets.any { it.phase == SyncPhase.RUNNING }
    val hasBackup get() = targets.any { it.backup }
    val summary: String @Composable get() = listOfNotNull(
        vaults.size.takeIf { it > 0 }?.let { stringResource(R.string.preview_vaults, it) },
        if (hasBackup) stringResource(R.string.preview_full) else null,
    ).joinToString(" · ").ifEmpty { stringResource(R.string.preview_no_vault) }

    val attentionTarget get() = targets.minByOrNull {
        when (it.phase) {
            SyncPhase.FAILED -> 0
            SyncPhase.RUNNING -> 1
            SyncPhase.LOCKED -> 2
            SyncPhase.PENDING -> 3
            SyncPhase.CURRENT -> if (it.backup) 5 else 4
        }
    }
}

internal data class LoginNotice(val service: LoginService, val count: Int, val device: String = "", val account: String = "") {
    val tag get() = if (service == LoginService.Steam) "review_steam" else "review_login"

    @Composable
    fun title() = if (count == 1) stringResource(R.string.sync_dock_request, stringResource(service.label))
        else stringResource(R.string.sync_overview_login_request_multi, stringResource(service.label), count)
}

@Composable
internal fun LoginServiceIcon(service: LoginService, modifier: Modifier) {
    when (service) {
        LoginService.Bitwarden -> ProviderIcon(R.string.filter_bitwarden, modifier)
        LoginService.Steam -> Icon(ApprovalSteamIcon, null, modifier)
    }
}

@Composable
internal fun ProviderIcon(provider: Int, modifier: Modifier = Modifier) {
    val image = when (provider) {
        R.string.filter_bitwarden -> "icons/bitwarden.webp"
        R.string.keepass_onedrive_database_badge -> "extraicons/onedrive.webp"
        R.string.keepass_gdrive_database_badge -> "extraicons/googledrive.webp"
        else -> null
    }
    if (image == null) {
        Icon(Icons.Rounded.Dns, null, modifier, tint = MaterialTheme.colorScheme.primary)
    } else {
        val assets = LocalContext.current.assets
        val bitmap = remember(assets, image) {
            assets.open("stratum_icons/$image").use { android.graphics.BitmapFactory.decodeStream(it).asImageBitmap() }
        }
        Image(bitmap, null, modifier)
    }
}

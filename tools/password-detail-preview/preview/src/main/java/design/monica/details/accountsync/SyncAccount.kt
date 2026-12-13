package design.monica.details.accountsync

import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import design.monica.details.R
import design.monica.details.approvaldesign.ApprovalService
import design.monica.details.approvaldesign.ApprovalSteamIcon

internal enum class Provider(val title: String) {
    BITWARDEN("Bitwarden"), ONEDRIVE("OneDrive"), GOOGLE_DRIVE("Google Drive"), WEBDAV("WebDAV")
}

internal enum class SyncPhase { CURRENT, RUNNING, PENDING, FAILED, LOCKED }

internal enum class TargetKind(val extension: String = "") {
    KDBX(".kdbx"), MDBX(".mdbx"), BITWARDEN, BACKUP
}

internal data class SyncTarget(
    val id: String,
    val name: String,
    val kind: TargetKind,
    val phase: SyncPhase = SyncPhase.PENDING,
    val lastSuccess: String? = null,
    val issue: String? = null,
) {
    val backup get() = kind == TargetKind.BACKUP
    val canRun get() = phase != SyncPhase.RUNNING && phase != SyncPhase.LOCKED
}

internal data class SyncAccount(
    val id: String,
    val provider: Provider,
    val identity: String,
    val targets: List<SyncTarget> = emptyList(),
    val needsLogin: Boolean = false,
) {
    val vaults get() = targets.filterNot { it.backup }
    val busy get() = targets.any { it.phase == SyncPhase.RUNNING }
    val hasBackup get() = targets.any { it.backup }
    val summary: String @Composable get() = listOfNotNull(
        vaults.size.takeIf { it > 0 }?.let { stringResource(R.string.preview_vaults, it) },
        if (hasBackup) stringResource(R.string.preview_full) else null,
    ).joinToString(" · ").ifEmpty { stringResource(R.string.preview_no_vault) }

    // A successful vault must not hide a failed backup or a locked sibling.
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

internal data class LoginNotice(val service: ApprovalService, val account: String, val device: String, val count: Int) {
    val tag get() = if (service == ApprovalService.STEAM) "review_steam" else "review_login"

    @Composable
    fun title() = if (count == 1) stringResource(R.string.sync_dock_request, service.labelZh)
        else stringResource(R.string.sync_overview_login_request_multi, service.labelZh, count)
}

@Composable
internal fun LoginServiceIcon(service: ApprovalService, modifier: Modifier) {
    when (service) {
        ApprovalService.BITWARDEN -> ProviderIcon(Provider.BITWARDEN, modifier)
        ApprovalService.STEAM -> Icon(ApprovalSteamIcon, null, modifier)
    }
}

@Composable
internal fun ProviderIcon(provider: Provider, modifier: Modifier = Modifier) {
    val image = when (provider) {
        Provider.BITWARDEN -> R.drawable.sync_bitwarden
        Provider.ONEDRIVE -> R.drawable.sync_onedrive
        Provider.GOOGLE_DRIVE -> R.drawable.sync_googledrive
        Provider.WEBDAV -> null
    }
    if (image == null) {
        Icon(Icons.Rounded.Dns, null, modifier, tint = MaterialTheme.colorScheme.primary)
    } else {
        Image(painterResource(image), null, modifier)
    }
}

internal fun demoAccounts(resources: android.content.res.Resources) = listOf(
    SyncAccount("bw", Provider.BITWARDEN, "lin@example.com", listOf(
        SyncTarget("personal", resources.getString(R.string.preview_personal), TargetKind.BITWARDEN, SyncPhase.CURRENT, resources.getString(R.string.preview_now)),
    )),
    SyncAccount("one", Provider.ONEDRIVE, "lin@outlook.example", listOf(
        SyncTarget("work", resources.getString(R.string.preview_work), TargetKind.KDBX, SyncPhase.PENDING, resources.getString(R.string.preview_eight)),
        SyncTarget("home", resources.getString(R.string.preview_home), TargetKind.MDBX, SyncPhase.CURRENT, resources.getString(R.string.preview_yesterday_home)),
    )),
    SyncAccount("drive", Provider.GOOGLE_DRIVE, "lin@studio.example", listOf(
        SyncTarget("studio", resources.getString(R.string.preview_studio), TargetKind.MDBX, SyncPhase.CURRENT, resources.getString(R.string.preview_twelve)),
        SyncTarget("drive-backup", resources.getString(R.string.preview_full), TargetKind.BACKUP, SyncPhase.CURRENT, resources.getString(R.string.preview_yesterday_drive)),
    )),
    SyncAccount("dav", Provider.WEBDAV, "nas.example.com", listOf(
        SyncTarget("nas-backup", resources.getString(R.string.preview_full), TargetKind.BACKUP, SyncPhase.FAILED, resources.getString(R.string.preview_yesterday_nas), resources.getString(R.string.preview_connect_error)),
    )),
)

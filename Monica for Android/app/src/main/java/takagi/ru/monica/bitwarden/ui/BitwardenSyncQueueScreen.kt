package takagi.ru.monica.bitwarden.ui

import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.entryGroupShape
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.sync.*
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.bitwarden.BitwardenSyncQueueRecord
import takagi.ru.monica.security.SessionManager

/** Real local work and latest attempt evidence; an empty list is not a remote freshness check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BitwardenSyncQueueScreen(
    viewModel: BitwardenViewModel,
    onNavigateToItem: (String) -> Unit = {},
    onNavigateBack: () -> Unit,
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    val vaults by viewModel.vaults.collectAsState()
    val snapshots by viewModel.syncQueueByVault.collectAsState()
    val statuses by viewModel.syncStatusByVault.collectAsState()
    val reports by viewModel.syncIssueReports.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val lockGeneration by SessionManager.lockGeneration.collectAsState()
    var issueVaultId by remember(lockGeneration, unlocked) { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    var retry by remember(lockGeneration, unlocked) {
        mutableStateOf<Pair<BitwardenSyncQueueSnapshot, BitwardenSyncQueueRecord>?>(null)
    }
    val conflicts by viewModel.conflicts.collectAsState()
    var compareId by remember(lockGeneration, unlocked) { mutableStateOf<Long?>(null) }

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.legacy_ui_sync_queue)) },
            navigationIcon = { IconButton(onClick = onNavigateBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            } })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).testTag("bitwarden_real_sync_queue"),
            contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Text(stringResource(R.string.bitwarden_queue_help),
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp)) }
            if (!unlocked) item { Text(stringResource(R.string.bitwarden_queue_locked)) }
            else if (vaults.isEmpty()) item { Text(stringResource(R.string.legacy_ui_bitwarden_disconnected)) }
            else vaults.forEach { vault ->
                val snapshot = snapshots[vault.id]
                val current = snapshot != null && viewModel.isSyncQueueCurrent(snapshot)
                val status = statuses[vault.id]
                val report = reports[vault.id].takeIf { current }
                val rows = snapshot?.items.orEmpty().takeIf { current }.orEmpty().filterNot { it.status == "CONFLICT" }
                val reviews = conflicts.filter { it.vaultId == vault.id }
                val hasIssues = report != null && (report.items.isNotEmpty() || report.accountFailure != null)
                val summary = summarizeBitwardenQueue(listOfNotNull(snapshot).filter { current },
                    if (report == null) emptyMap() else mapOf(vault.id to report))
                val label = vault.displayLabel(vaultRemarks)
                if (!current) item(key = "locked:${vault.id}") {
                    BitwardenSettingRow(label, Icons.Outlined.Lock,
                        supporting = stringResource(R.string.bitwarden_queue_locked),
                        modifier = Modifier.testTag("bitwarden_queue_locked_${vault.id}"))
                } else {
                    item(key = "status:${vault.id}") {
                        val running = status?.isRunning == true || report?.running == true
                        Surface(shape = entryGroupShape(0, if (hasIssues) 2 else 1),
                            color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(Modifier.fillMaxWidth().animateMonicaContentSize().padding(16.dp)
                                .testTag("bitwarden_queue_status_${vault.id}"),
                                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Cloud, null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(label, style = MaterialTheme.typography.titleMedium)
                                    if (label != vault.email) Text(vault.email, style = MaterialTheme.typography.bodySmall)
                                    Text(queueStatusLabel(status, reviews.size), color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelLarge)
                                    Text(listOf(stringResource(R.string.legacy_ui_pending_count, summary.pending),
                                        stringResource(R.string.legacy_ui_failed_count, summary.failed)).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                FilledTonalIconButton(
                                    enabled = !running,
                                    onClick = { if (viewModel.isSyncQueueCurrent(snapshot!!)) viewModel.requestManualSync(vault.id) },
                                    modifier = Modifier.testTag("bitwarden_queue_retry_${vault.id}"),
                                ) {
                                    if (running) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Outlined.Sync, stringResource(R.string.legacy_ui_sync))
                                }
                            }
                        }
                    }
                    if (hasIssues && report != null) {
                        item(key = "issues:${vault.id}") {
                            BitwardenSettingRow(stringResource(R.string.bitwarden_sync_issues_button, report.items.size),
                                Icons.Outlined.SyncProblem, first = false, last = true,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                onClick = { if (viewModel.isSyncQueueCurrent(snapshot!!)) issueVaultId = vault.id },
                                modifier = Modifier.testTag("bitwarden_queue_issues_${vault.id}"))
                        }
                    }
                    item(key = "networkPermission:${vault.id}") {
                        takagi.ru.monica.ui.screens.LocalServerPermission(
                            vault.serverUrl, vault.apiUrl, vault.identityUrl, vault.webVaultUrl, vault.notificationsUrl
                        )
                    }
                    if (reviews.isNotEmpty()) {
                        item(key = "conflicts:${vault.id}") { BitwardenSectionTitle(stringResource(R.string.bw_conflicts_count, reviews.size)) }
                        itemsIndexed(reviews, key = { _, conflict -> "review:${conflict.id}" }) { index, conflict ->
                            BitwardenSettingRow(conflict.entryTitle.ifBlank { stringResource(R.string.bitwarden_sync_issues_no_title) },
                                Icons.Outlined.SyncProblem, first = index == 0, last = index == reviews.lastIndex,
                                supporting = conflict.bitwardenCipherId, trailingBadge = stringResource(R.string.mdbx_ui_compare_versions),
                                onClick = { if (viewModel.isSyncQueueCurrent(snapshot!!)) compareId = conflict.id },
                                modifier = Modifier.testTag("bw_review_${conflict.id}"))
                        }
                    }
                    if (reviews.isEmpty() || rows.isNotEmpty()) item(key = "pending:${vault.id}") {
                        BitwardenSectionTitle(stringResource(R.string.legacy_ui_pending))
                        when {
                            snapshot!!.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                            snapshot.failed -> Text(stringResource(R.string.bitwarden_queue_loading_error))
                            rows.isEmpty() -> Text(stringResource(R.string.bitwarden_queue_empty_local),
                                modifier = Modifier.padding(16.dp))
                        }
                    }
                    itemsIndexed(rows, key = { _, row -> "${vault.id}:${row.queueKey}" }) { index, row ->
                        val canRetry = row.operation == "CONFIRM_CREATE" && row.status == "IN_PROGRESS" &&
                            row.itemId.startsWith("local:secure:") && status?.isRunning != true && report?.running != true
                        QueueRecordRow(row, first = index == 0, last = index == rows.lastIndex,
                            onRetry = if (canRetry) ({ retry = requireNotNull(snapshot) to row }) else null)
                    }
                }
                item(key = "gap:${vault.id}") { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
    retry?.let { (queue, row) ->
        if (unlocked && viewModel.isSyncQueueCurrent(queue) && snapshots[queue.vaultId]?.items?.contains(row) == true) {
            var running by remember(queue, row) { mutableStateOf(false) }
            var failed by remember(queue, row) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { if (!running) retry = null },
                title = { Text(row.title ?: stringResource(R.string.bitwarden_queue_awaiting_confirmation)) },
                text = { Column {
                    Text(stringResource(R.string.bitwarden_queue_retry_create_warning))
                    if (failed) Text(stringResource(R.string.bitwarden_management_operation_failed), color = MaterialTheme.colorScheme.error)
                } },
                confirmButton = {
                    TextButton(enabled = !running, modifier = Modifier.testTag("bw_confirm_retry_create"), onClick = {
                        running = true
                        scope.launch {
                            if (viewModel.retrySecureCreate(queue, row)) retry = null else failed = true
                            running = false
                        }
                    }) {
                        if (running) CircularProgressIndicator(Modifier.size(20.dp)) else Text(stringResource(R.string.retry))
                    }
                },
                dismissButton = { TextButton(enabled = !running, onClick = { retry = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
    ConflictReview(viewModel, compareId, onNavigateToItem) { compareId = null }
    val selected = issueVaultId?.let { id -> snapshots[id]?.takeIf(viewModel::isSyncQueueCurrent) }
    val selectedVault = selected?.let { s -> vaults.firstOrNull { it.id == s.vaultId } }
    val selectedReport = selected?.let { reports[it.vaultId] }
    if (selected != null && selectedVault != null && selectedReport != null && unlocked) {
        BitwardenSyncIssuesSheet(selectedVault.displayLabel(vaultRemarks), selectedReport,
            onOpenItem = rememberSyncItemOpener(viewModel, selected.vaultId, onNavigateToItem) { issueVaultId = null },
            conflicts = selected.conflicts, onCompare = { issueVaultId = null; compareId = it },
            onDismiss = { issueVaultId = null }, onRetry = {
                if (viewModel.isSyncQueueCurrent(selected)) viewModel.requestManualSync(selected.vaultId)
            })
    }
}

@Composable
private fun QueueRecordRow(row: BitwardenSyncQueueRecord, first: Boolean, last: Boolean, onRetry: (() -> Unit)?) {
    val kind = when (row.kind) {
        "ATTACHMENT" -> R.string.bitwarden_sync_issue_kind_attachment
        "SEND" -> R.string.bitwarden_sync_issue_kind_send
        "PASSKEY" -> R.string.bitwarden_sync_issue_kind_passkey
        "FOLDER" -> R.string.bitwarden_sync_issue_kind_folder
        else -> R.string.bitwarden_sync_issue_kind_cipher
    }
    val operation = when (row.operation) {
        "CREATE" -> R.string.bitwarden_sync_issue_phase_create
        "DELETE" -> R.string.bitwarden_sync_issue_phase_delete
        "RESTORE" -> R.string.bitwarden_sync_issue_phase_restore
        "CONFIRM", "CONFIRM_CREATE" -> R.string.bitwarden_queue_awaiting_confirmation
        else -> R.string.bitwarden_sync_issue_phase_update
    }
    val state = when (row.status) {
        "FAILED" -> R.string.sync_status_failed_short
        "IN_PROGRESS" -> if (row.operation == "CONFIRM_CREATE") R.string.sync_status_pending_short
            else R.string.sync_status_syncing_short
        else -> R.string.sync_status_pending_short
    }
    BitwardenSettingRow(row.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.bitwarden_sync_issues_no_title),
        Icons.Outlined.CloudUpload, first = first, last = last,
        supporting = stringResource(kind) + " · " + stringResource(operation) + " · " + stringResource(state) +
            "\n" + stringResource(R.string.bitwarden_sync_issues_id, row.itemId),
        onClick = onRetry, trailingBadge = if (onRetry != null) stringResource(R.string.retry) else null,
        modifier = Modifier.testTag("bitwarden_queue_item_${row.queueKey}"))
}

@Composable
private fun queueStatusLabel(status: VaultSyncStatus?, conflicts: Int): String {
    if (conflicts > 0 && status?.isRunning != true && status?.blockedReason == null && status?.lastError == null) {
        return stringResource(R.string.bw_conflicts_count, conflicts)
    }
    return stringResource(when {
        status?.isRunning == true -> R.string.sync_status_syncing_short
        status?.blockedReason != null -> when (status.blockedReason) {
            SyncBlockReason.AUTO_SYNC_DISABLED -> R.string.legacy_ui_auto_sync_disabled
            SyncBlockReason.NETWORK_UNAVAILABLE -> R.string.legacy_ui_network_unavailable
            SyncBlockReason.WIFI_REQUIRED -> R.string.legacy_ui_waiting_wifi
            SyncBlockReason.VAULT_LOCKED -> R.string.legacy_ui_vault_locked
            SyncBlockReason.AUTH_REQUIRED -> R.string.legacy_ui_reauthenticate
            null -> R.string.legacy_ui_sync_blocked
        }
        status?.queuedReason != null -> R.string.sync_status_pending_short
        status?.lastError != null -> R.string.sync_status_failed_short
        else -> R.string.bitwarden_queue_idle
    })
}

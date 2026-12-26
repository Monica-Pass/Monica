package takagi.ru.monica.bitwarden.ui

import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import takagi.ru.monica.ui.components.SheetHeading
import takagi.ru.monica.ui.components.MonicaExpansionChevron
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.entryGroupShape
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import kotlinx.coroutines.launch
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.service.*
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy

@Composable
internal fun rememberSyncItemOpener(
    viewModel: BitwardenViewModel,
    vaultId: Long,
    navigate: (String) -> Unit,
    dismiss: () -> Unit,
): (String, Long?, Boolean) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var opening by remember(vaultId) { mutableStateOf(false) }
    return { cipherId, conflictId, edit ->
        if (!opening) {
            opening = true
            scope.launch {
                val route = viewModel.syncItemRoute(vaultId, cipherId, conflictId, edit)
                if (route != null) {
                    dismiss()
                    navigate(route)
                } else {
                    opening = false
                    Toast.makeText(context, R.string.legacy_ui_view_load_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}

@Composable
internal fun SyncItemActions(cipherId: String, open: (Boolean) -> Unit) {
    TextButton({ open(false) }, Modifier.testTag("bw_details_$cipherId")) { Text(stringResource(R.string.details)) }
    TextButton({ open(true) }, Modifier.testTag("bw_edit_$cipherId")) { Text(stringResource(R.string.edit)) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BitwardenSyncIssuesSheet(
    account: String,
    report: BitwardenSyncIssueReport,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    conflicts: List<takagi.ru.monica.data.bitwarden.BitwardenConflictSummary> = emptyList(),
    onCompare: (Long) -> Unit = {},
    onOpenItem: ((String, Long?, Boolean) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val items = report.items.filter {
        query.isBlank() || it.itemId.contains(query, ignoreCase = true) ||
            it.title?.contains(query, ignoreCase = true) == true
    }
    ModalBottomSheet(onDismissRequest = onDismiss,
        properties = ModalBottomSheetProperties(securePolicy = rememberDialogScreenshotPolicy()),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SheetHeading(stringResource(R.string.bitwarden_sync_issues_title), onDismiss)
        LazyColumn(Modifier.fillMaxWidth().testTag("bitwarden_sync_issues"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                Text(account, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.bitwarden_sync_issues_help), style = MaterialTheme.typography.bodySmall)
            }
            item {
                Spacer(Modifier.height(8.dp))
                if (report.running) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.bitwarden_sync_issues_running))
                } else {
                    FilledTonalButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.legacy_ui_sync))
                    }
                }
                report.accountFailure?.let {
                    Text(stringResource(it.label()), color = MaterialTheme.colorScheme.error)
                }
            }
            if (report.items.isNotEmpty()) item {
                OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.bitwarden_sync_issues_search)) },
                    shape = RoundedCornerShape(24.dp), singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("bitwarden_sync_issues_search"))
            }
            if (items.isEmpty()) item {
                Text(stringResource(if (report.items.isEmpty()) R.string.bitwarden_sync_issues_empty
                    else R.string.bitwarden_sync_issues_no_matches))
            }
            itemsIndexed(items) { index, issue ->
                val conflict = conflicts.firstOrNull { it.bitwardenCipherId == issue.itemId }
                val canOpen = onOpenItem != null && issue.kind == SyncIssueKind.CIPHER &&
                    issue.phase in listOf(SyncIssuePhase.DOWNLOAD, SyncIssuePhase.UPDATE)
                var expanded by remember(issue, report.startedAt) { mutableStateOf(true) }
                Card(Modifier.fillMaxWidth(), shape = entryGroupShape(index, items.size),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().animateMonicaContentSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable {
                                if (canOpen) onOpenItem(issue.itemId, conflict?.id, false) else expanded = !expanded
                            }) {
                                Text(issue.title ?: stringResource(R.string.bitwarden_sync_issues_no_title),
                                    style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(issue.kind.label()) + " · " + stringResource(issue.phase.label()),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            IconButton({ expanded = !expanded }) {
                                MonicaExpansionChevron(expanded, stringResource(if (expanded) R.string.collapse else R.string.expand))
                            }
                        }
                        if (expanded) {
                            SelectionContainer {
                                Text(stringResource(R.string.bitwarden_sync_issues_id, issue.itemId),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Text(stringResource(issue.reason.label()), style = MaterialTheme.typography.bodyMedium)
                            if (issue.kind == SyncIssueKind.CIPHER) {
                                FlowRow(verticalArrangement = Arrangement.Center) {
                                    if (conflict != null) {
                                        FilledTonalButton({ onCompare(conflict.id) }, Modifier.testTag("bw_issue_compare_${conflict.id}")) {
                                            Text(stringResource(R.string.mdbx_ui_compare_versions))
                                        }
                                    }
                                    if (canOpen) SyncItemActions(issue.itemId) { onOpenItem(issue.itemId, conflict?.id, it) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun SyncIssueKind.label() = when (this) {
    SyncIssueKind.CIPHER -> R.string.bitwarden_sync_issue_kind_cipher
    SyncIssueKind.FOLDER -> R.string.bitwarden_sync_issue_kind_folder
    SyncIssueKind.SEND -> R.string.bitwarden_sync_issue_kind_send
    SyncIssueKind.ATTACHMENT -> R.string.bitwarden_sync_issue_kind_attachment
    SyncIssueKind.PASSKEY -> R.string.bitwarden_sync_issue_kind_passkey
}
private fun SyncIssuePhase.label() = when (this) {
    SyncIssuePhase.DOWNLOAD -> R.string.bitwarden_sync_issue_phase_download
    SyncIssuePhase.CREATE -> R.string.bitwarden_sync_issue_phase_create
    SyncIssuePhase.UPDATE -> R.string.bitwarden_sync_issue_phase_update
    SyncIssuePhase.DELETE -> R.string.bitwarden_sync_issue_phase_delete
    SyncIssuePhase.RESTORE -> R.string.bitwarden_sync_issue_phase_restore
}
internal fun SyncIssueReason.label() = when (this) {
    SyncIssueReason.AUTHENTICATION -> R.string.bitwarden_sync_issue_reason_authentication
    SyncIssueReason.NETWORK -> R.string.bitwarden_sync_issue_reason_network
    SyncIssueReason.CONFLICT -> R.string.bitwarden_sync_issue_reason_conflict
    SyncIssueReason.UNSUPPORTED -> R.string.bitwarden_sync_issue_reason_unsupported
    SyncIssueReason.DECRYPTION -> R.string.bitwarden_sync_issue_reason_decryption
    SyncIssueReason.ITEM_KEY_MISMATCH -> R.string.bitwarden_sync_issue_reason_item_key_mismatch
    SyncIssueReason.REJECTED -> R.string.bitwarden_sync_issue_reason_rejected
    SyncIssueReason.ATTACHMENT -> R.string.bitwarden_sync_issue_reason_attachment
    SyncIssueReason.PENDING_PARENT -> R.string.bitwarden_sync_issue_reason_pending_parent
    SyncIssueReason.AWAITING_CREATE -> R.string.bitwarden_queue_awaiting_confirmation
    SyncIssueReason.PARTIAL_CUSTOM_FIELDS -> R.string.bitwarden_sync_issue_reason_partial_custom_fields
    SyncIssueReason.UNREADABLE_CUSTOM_FIELDS -> R.string.bitwarden_sync_issue_reason_unreadable_custom_fields
}

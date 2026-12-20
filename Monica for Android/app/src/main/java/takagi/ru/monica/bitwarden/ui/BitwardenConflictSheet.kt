package takagi.ru.monica.bitwarden.ui

import takagi.ru.monica.ui.components.SheetHeading
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.entryGroupShape
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.service.BitwardenConflictComparison
import takagi.ru.monica.bitwarden.service.BitwardenConflictField
import takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel
import takagi.ru.monica.data.bitwarden.BitwardenConflictSummary
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.rememberDialogScreenshotPolicy

/** Keep the write coroutine outside the sheet: Room may remove the row before the call returns. */
@Composable
internal fun ConflictReview(viewModel: BitwardenViewModel, selectedId: Long?, navigate: (String) -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentId by rememberUpdatedState(selectedId)
    if (selectedId == null) return
    val conflicts by viewModel.conflicts.collectAsState()
    val snapshots by viewModel.syncQueueByVault.collectAsState()
    val unlocked by SessionManager.isUnlocked.collectAsState()
    val generation by SessionManager.lockGeneration.collectAsState()
    val selected = conflicts.firstOrNull { it.id == selectedId }
    val snapshot = selected?.let { snapshots[it.vaultId] }
    if (!unlocked || selected == null || snapshot == null || !viewModel.isSyncQueueCurrent(snapshot) || selected !in snapshot.conflicts) {
        LaunchedEffect(selectedId) { close() }
        return
    }
    key(selectedId, generation, snapshot.vaultGeneration) {
        var busy by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        var comparison by remember { mutableStateOf<BitwardenConflictComparison?>(null) }
        LaunchedEffect(selectedId) {
            comparison = viewModel.compareConflict(selectedId)
            loading = false
        }
        val open = rememberSyncItemOpener(viewModel, selected.vaultId, navigate, close)
        ConflictSheet(selected, comparison, loading, busy, close,
            onOpen = { open(selected.bitwardenCipherId, selected.id, it) },
            retry = {
                if (viewModel.isSyncQueueCurrent(snapshot)) viewModel.requestManualSync(selected.vaultId)
                close()
            }) { local ->
            if (!busy && viewModel.isSyncQueueCurrent(snapshot)) {
                busy = true
                scope.launch(Dispatchers.Main.immediate) {
                    val failure = viewModel.resolveConflict(selectedId, local)
                    if (viewModel.isSyncQueueCurrent(snapshot)) {
                        val message = when {
                            failure != null -> failure.label()
                            local -> R.string.legacy_ui_conflict_resolved_local
                            else -> R.string.legacy_ui_conflict_resolved_remote
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                    if (currentId == selectedId) close()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConflictSheet(
    item: BitwardenConflictSummary,
    comparison: BitwardenConflictComparison?,
    loading: Boolean,
    busy: Boolean,
    close: () -> Unit,
    onOpen: (Boolean) -> Unit,
    retry: () -> Unit,
    applyChoice: (Boolean) -> Unit,
) {
    val policy = rememberDialogScreenshotPolicy()
    var keepLocal by remember { mutableStateOf<Boolean?>(null) }
    ModalBottomSheet(onDismissRequest = { if (!busy) close() },
        properties = ModalBottomSheetProperties(securePolicy = policy),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SheetHeading(stringResource(R.string.mdbx_ui_compare_versions), close, enabled = !busy)
        LazyColumn(Modifier.fillMaxWidth().testTag("bw_compare"), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(item.entryTitle.ifBlank { stringResource(R.string.bitwarden_sync_issues_no_title) },
                    modifier = Modifier.clickable(enabled = !busy) { onOpen(false) },
                    style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.bitwarden_sync_issues_id, item.bitwardenCipherId),
                    style = MaterialTheme.typography.bodySmall)
                if (!busy) Row { SyncItemActions(item.bitwardenCipherId, onOpen) }
            }
            if (loading || busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (comparison == null) item {
                Text(stringResource(R.string.bw_conflict_unavailable))
                FilledTonalButton(retry, Modifier.fillMaxWidth().testTag("bw_compare_retry")) {
                    Text(stringResource(R.string.legacy_ui_sync))
                }
            }
            else {
                item {
                    val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                    comparison.localUpdatedAt?.let { Text(stringResource(R.string.bw_conflict_local) + " · " + format.format(Date(it))) }
                    comparison.serverUpdatedAt?.let { Text(stringResource(R.string.bw_conflict_server) + " · " + format.format(Date(it))) }
                }
                if (comparison.fields.isEmpty()) item { Text(stringResource(R.string.bw_conflict_no_changes)) }
                items(comparison.fields) { field -> ConflictField(field, comparison.canReveal) }
                if (!comparison.canKeepLocal) item { Text(stringResource(R.string.bw_conflict_read_only)) }
                item {
                    if (comparison.canKeepLocal) {
                        FilledTonalButton({ keepLocal = true }, Modifier.fillMaxWidth().testTag("bw_keep_local")) {
                            Text(stringResource(R.string.bw_conflict_keep_local))
                        }
                    }
                    FilledTonalButton({ keepLocal = false }, Modifier.fillMaxWidth().testTag("bw_keep_server")) {
                        Text(stringResource(R.string.bw_conflict_keep_server))
                    }
                }
            }
            if (!busy) item {
                TextButton(close, Modifier.fillMaxWidth()) { Text(stringResource(R.string.bw_conflict_later)) }
            }
        }
    }
    keepLocal?.let { local ->
        val prompt = when {
            local -> R.string.bw_conflict_upload_confirm
            comparison?.serverDeleted == true -> R.string.bw_conflict_trash_confirm
            else -> R.string.bw_conflict_download_confirm
        }
        AlertDialog(onDismissRequest = { keepLocal = null }, properties = DialogProperties(securePolicy = policy),
            title = { Text(stringResource(prompt)) },
            text = { Text(item.entryTitle + "\n" + item.bitwardenCipherId) },
            confirmButton = {
                TextButton({ keepLocal = null; applyChoice(local) }, Modifier.testTag("bw_confirm")) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = { TextButton({ keepLocal = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun ConflictField(field: BitwardenConflictField, canReveal: Boolean) {
    var revealed by remember(field, canReveal) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().animateMonicaContentSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(field.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (field.sensitive && canReveal) IconButton({ revealed = !revealed }) {
                Icon(if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(if (revealed) R.string.hide else R.string.show))
            }
        }
        listOf(R.string.bw_conflict_local to field.local, R.string.bw_conflict_server to field.server)
            .forEachIndexed { index, (label, value) ->
                Surface(Modifier.fillMaxWidth(), shape = entryGroupShape(index, 2),
                    color = if (index == 0) colors.surfaceContainerHigh else colors.secondaryContainer) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                        Text(when {
                            value.isEmpty() -> "—"
                            !field.sensitive || (revealed && canReveal) -> value
                            else -> "••••••••"
                        })
                    }
                }
            }
    }
}

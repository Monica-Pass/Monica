package takagi.ru.monica.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.data.HistoryFilterSettings
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordGenerationHistory
import takagi.ru.monica.data.PasswordHistoryManager
import takagi.ru.monica.utils.ClipboardUtils
import takagi.ru.monica.viewmodel.PasswordViewModel
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GeneratorHistorySheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    historyList: List<PasswordGenerationHistory>,
    filterSettings: HistoryFilterSettings,
    onFilterChange: (HistoryFilterSettings) -> Unit,
    historyManager: PasswordHistoryManager,
    scope: CoroutineScope,
    context: Context,
    passwordViewModel: PasswordViewModel
) {
    if (!visible) return
    val filteredHistoryList = remember(historyList, filterSettings) { historyList.filter { filterSettings.shouldShow(it.type) } }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val dateFormat = remember(context.resources.configuration.locales.toLanguageTags()) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    }
    fun dismiss(after: () -> Unit = {}) {
        scope.launch { sheet.hide(); onDismiss(); after() }
    }
    fun mutate(block: suspend () -> Unit) {
        scope.launch {
            try { block() } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) { Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show() }
        }
    }
    ModalBottomSheet(onDismissRequest = { dismiss() }, sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().testTag("generator-history-sheet")) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.history), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = historyList.isNotEmpty()) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.clear_history)) },
                            leadingIcon = { Icon(Icons.Default.DeleteSweep, null) },
                            onClick = { menuOpen = false; confirmClear = true })
                    }
                }
            }
            LazyRow(Modifier.fillMaxWidth().testTag("generator-history-filters"),
                contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = filterSettings.isAll, onClick = { onFilterChange(HistoryFilterSettings()) },
                        label = { Text(stringResource(R.string.generator_history_all)) }, modifier = Modifier.testTag("history-filter-all"))
                }
                for ((type, label) in listOf("AUTOFILL" to R.string.history_type_autofill,
                    "SYMBOL" to R.string.history_type_symbol, "PASSWORD" to R.string.history_type_password,
                    "PASSPHRASE" to R.string.history_type_passphrase, "PIN" to R.string.history_type_pin)) {
                    item(key = type) {
                        FilterChip(selected = !filterSettings.isAll && filterSettings.shouldShow(type),
                            onClick = { onFilterChange(HistoryFilterSettings.only(type)) },
                            label = { Text(stringResource(label)) }, modifier = Modifier.testTag("history-filter-$type"))
                    }
                }
            }
            Text(stringResource(R.string.generator_history_vault_hint),
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (filteredHistoryList.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.History, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(if (historyList.isEmpty()) R.string.no_history else R.string.generator_history_no_matches), style = MaterialTheme.typography.titleMedium)
                    if (historyList.isNotEmpty()) {
                        TextButton(onClick = { onFilterChange(HistoryFilterSettings()) }, modifier = Modifier.testTag("history-reset-filter")) {
                            Text(stringResource(R.string.generator_history_show_all))
                        }
                    }
                    Text(stringResource(R.string.generator_history_description), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("generator-history-list"),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(filteredHistoryList) { index, record ->
                        // Imported older histories may share a timestamp. Bind every disclosure
                        // and action state to the complete record, never to the slot alone.
                        var revealed by remember(record) { mutableStateOf(false) }
                        var copied by remember(record) { mutableStateOf(false) }
                        var actions by remember(record) { mutableStateOf(false) }
                        var saved by remember(record) { mutableStateOf(false) }
                        var saving by remember(record) { mutableStateOf(false) }
                        LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(1800); copied = false } }
                        val origin = if (record.packageName == "generator") {
                            stringResource(when (record.type) {
                                "SYMBOL" -> R.string.history_type_symbol
                                "PASSWORD" -> R.string.history_type_password
                                "PASSPHRASE" -> R.string.history_type_passphrase
                                "PIN" -> R.string.history_type_pin
                                else -> R.string.history_type_autofill
                            })
                        } else record.domain.ifBlank { record.packageName }.ifBlank { stringResource(R.string.history_type_autofill) }
                        Surface(Modifier.fillMaxWidth().testTag("generator-history-row-${record.timestamp}"),
                            shape = RoundedCornerShape(topStart = if (index == 0) 20.dp else 4.dp,
                                topEnd = if (index == 0) 20.dp else 4.dp,
                                bottomStart = if (index == filteredHistoryList.lastIndex) 20.dp else 4.dp,
                                bottomEnd = if (index == filteredHistoryList.lastIndex) 20.dp else 4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SelectionContainer(Modifier.weight(1f)) {
                                        Text(if (revealed) record.password else "••••••••••",
                                            style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
                                    }
                                    IconButton(onClick = { revealed = !revealed }) {
                                        Icon(if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            stringResource(if (revealed) R.string.hide_password else R.string.show_password))
                                    }
                                    IconButton(onClick = {
                                        ClipboardUtils.copyToClipboard(context, record.password, context.getString(R.string.password), sensitive = true)
                                        copied = true
                                    }) { Icon(if (copied) Icons.Default.Done else Icons.Default.ContentCopy, stringResource(R.string.copy_password_desc)) }
                                    Box {
                                        IconButton(onClick = { actions = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_options)) }
                                        DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
                                            DropdownMenuItem(text = { Text(stringResource(if (saved) R.string.saved_to_vault else R.string.save_to_vault)) },
                                                enabled = !saved && !saving, leadingIcon = { Icon(Icons.Default.Save, null) }, onClick = {
                                                    actions = false; saving = true
                                                    val generator = record.packageName == "generator"
                                                    passwordViewModel.addPasswordEntryWithResult(PasswordEntry(title = origin,
                                                        website = if (generator) "" else record.domain, username = record.username,
                                                        password = record.password, appPackageName = if (generator) "" else record.packageName,
                                                        notes = context.getString(R.string.saved_from_generator_history, dateFormat.format(Date(record.timestamp))),
                                                        createdAt = Date(), updatedAt = Date())) { id ->
                                                        saving = false; saved = id != null && id > 0
                                                        Toast.makeText(context, if (saved) R.string.saved_to_vault else R.string.save_failed, Toast.LENGTH_SHORT).show()
                                                    }
                                                })
                                            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) },
                                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                                onClick = { actions = false; mutate { historyManager.deleteHistory(record.timestamp) } })
                                        }
                                    }
                                }
                                Text(listOf(origin, record.username).filter { it.isNotBlank() }.joinToString(" · "),
                                    Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(dateFormat.format(Date(record.timestamp)), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text(stringResource(R.string.clear_history)) },
        confirmButton = { TextButton(onClick = { confirmClear = false; mutate { historyManager.clearHistory() } }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } })
}

package takagi.ru.monica.ui.screens

import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutofillSaveBlockedTargetsScreen(
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { AutofillPreferences(context) }
    val records by preferences.saveBlockedTargetRecords.collectAsState(initial = emptyList())
    val sortedRecords = remember(records) {
        records.sortedWith(
            compareBy<AutofillPreferences.SaveBlockedTargetRecord> { it.webDomain == null }
                .thenBy { it.webDomain ?: it.packageName.orEmpty() }
        )
    }
    val appLabels by produceState<Map<String, String>>(emptyMap(), sortedRecords, context) {
        value = withContext(Dispatchers.IO) {
            sortedRecords.mapNotNull { it.packageName }.distinct().associateWith {
                resolveAutofillBlockedTargetAppLabel(context, it) ?: it
            }
        }
    }
    var showClearAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.autofill_save_blocked_targets_manage)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.autofill_settings_back),
                        )
                    }
                },
                actions = {
                    if (sortedRecords.isNotEmpty()) {
                        TextButton(onClick = { showClearAllDialog = true }) {
                            Text(text = stringResource(R.string.autofill_blocked_fields_clear_all))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            )
        },
    ) { padding ->
        AutofillRuleList(
            padding, stringResource(R.string.autofill_save_blocked_targets_manage_desc, sortedRecords.size), sortedRecords,
            key = { it.key },
            searchText = { listOfNotNull(it.webDomain, it.packageName, appLabels[it.packageName]).joinToString(" ") },
            emptyLabel = stringResource(R.string.autofill_save_blocked_targets_empty),
        ) { index, total, record ->
            Surface(Modifier.fillMaxWidth(), shape = settingsSectionItemShape(index, total),
                color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.heightIn(min = 68.dp).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val title = record.webDomain ?: appLabels[record.packageName] ?: record.packageName.orEmpty()
                    RuleIdentity(title, record.packageName.takeIf { record.webDomain == null })
                    RemoveRule { scope.launch { preferences.removeSaveBlockedTarget(record.key) } }
                }
            }
        }
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(text = stringResource(R.string.autofill_save_blocked_targets_clear_all)) },
            text = { Text(text = stringResource(R.string.autofill_save_blocked_targets_dialog_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        scope.launch { preferences.clearSaveBlockedTargets() }
                    },
                ) {
                    Text(text = stringResource(R.string.autofill_save_blocked_targets_clear_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(text = stringResource(R.string.autofill_blacklist_dialog_done))
                }
            },
        )
    }
}

private fun resolveAutofillBlockedTargetAppLabel(
    context: android.content.Context,
    packageName: String?,
): String? {
    val normalized = packageName?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return runCatching {
        val appInfo = context.packageManager.getApplicationInfo(normalized, 0)
        context.packageManager.getApplicationLabel(appInfo).toString().trim().ifBlank { null }
    }.getOrNull()
}

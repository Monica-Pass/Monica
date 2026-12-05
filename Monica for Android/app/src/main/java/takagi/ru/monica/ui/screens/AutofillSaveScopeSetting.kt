package takagi.ru.monica.ui.screens

import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillSaveScope
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.MonicaModalBottomSheet
import takagi.ru.monica.ui.components.SettingsPanelRow

@Composable
internal fun AutofillSaveScopeSetting(
    value: AutofillSaveScope?,
    keepass: List<LocalKeePassDatabase>?,
    bitwarden: List<BitwardenVault>?,
    mdbx: List<LocalMdbxDatabase>?,
    onSave: (AutofillSaveScope) -> Unit,
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    var open by remember { mutableStateOf(false) }
    val ready = value != null && keepass != null && bitwarden != null && mdbx != null
    val choices = listOf(AutofillSettingsChoice("local", stringResource(R.string.filter_monica))) +
        bitwarden.orEmpty().map { AutofillSettingsChoice("bitwarden:${it.id}",
            "Bitwarden · ${it.displayLabel(vaultRemarks)}", it.serverUrl) } +
        keepass.orEmpty().map { AutofillSettingsChoice("keepass:${it.id}", "KeePass · ${it.name}") } +
        mdbx.orEmpty().map { AutofillSettingsChoice("mdbx:${it.id}", "MDBX · ${it.name}") }
    SettingsPanelRow(
        icon = Icons.Outlined.Storage, setting = Setting.AUTOFILL_SAVE_CHECK_SCOPE,
        subtitle = when {
            value == null -> stringResource(R.string.loading)
            value.followDefault -> stringResource(R.string.autofill_save_scope_follow)
            else -> stringResource(R.string.autofill_save_scope_count, value.sources.size)
        },
        enabled = ready, onClick = { open = true }, modifier = Modifier.testTag("autofill-save-scope-setting"),
    )
    if (open && ready) AutofillSaveScopeSheet(requireNotNull(value), choices,
        onSave = { onSave(it); open = false }, onDismiss = { open = false })
}

/** Edits remain local to the sheet until Save; missing IDs stay explicit and removable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutofillSaveScopeSheet(
    value: AutofillSaveScope,
    choices: List<AutofillSettingsChoice>,
    onSave: (AutofillSaveScope) -> Unit,
    onDismiss: () -> Unit,
) {
    var follow by remember { mutableStateOf(value.followDefault) }
    var selected by remember { mutableStateOf(value.sources) }
    val unavailable = stringResource(R.string.autofill_selected_source_unavailable)
    val rows = choices + (value.sources - choices.map { it.key }.toSet()).sorted().map {
        AutofillSettingsChoice(it, unavailable, it)
    }
    MonicaModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(Setting.AUTOFILL_SAVE_CHECK_SCOPE.titleRes),
            Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Setting.AUTOFILL_SAVE_CHECK_SCOPE.summaryRes),
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.55f)
            .testTag("autofill-save-scope-list"), contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                ScopeModeRow(stringResource(R.string.autofill_save_scope_follow), follow,
                    "autofill-save-scope-follow") { follow = true }
            }
            item {
                ScopeModeRow(stringResource(R.string.autofill_save_scope_custom), !follow,
                    "autofill-save-scope-custom") { follow = false }
            }
            if (!follow) itemsIndexed(rows, key = { _, item -> item.key }) { index, choice ->
                val checked = choice.key in selected
                Surface(shape = settingsSectionItemShape(index, rows.size),
                    color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().testTag("autofill-save-scope-${choice.key}")
                        .toggleable(checked, role = Role.Checkbox) {
                            selected = if (it) selected + choice.key else selected - choice.key
                        }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Checkbox(checked, onCheckedChange = null)
                        Column(Modifier.weight(1f)) {
                            Text(choice.label, style = MaterialTheme.typography.bodyLarge)
                            if (choice.description.isNotBlank()) Text(choice.description,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("autofill-save-scope-cancel")) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = { onSave(AutofillSaveScope(follow, selected)) }, enabled = follow || selected.isNotEmpty(),
                modifier = Modifier.testTag("autofill-save-scope-save")) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
private fun ScopeModeRow(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag).selectable(selected, role = Role.RadioButton, onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioButton(selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

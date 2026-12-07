package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillSaveScope
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.MonicaModalBottomSheet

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
        bitwarden.orEmpty().map {
            AutofillSettingsChoice(
                "bitwarden:${it.id}",
                "Bitwarden · ${it.displayLabel(vaultRemarks)}",
                it.serverUrl,
            )
        } +
        keepass.orEmpty().map { AutofillSettingsChoice("keepass:${it.id}", "KeePass · ${it.name}") } +
        mdbx.orEmpty().map { AutofillSettingsChoice("mdbx:${it.id}", "MDBX · ${it.name}") }

    val scopeBadge = when {
        value == null -> stringResource(R.string.loading)
        value.followDefault -> stringResource(R.string.autofill_save_scope_follow)
        else -> stringResource(R.string.autofill_save_scope_count, value.sources.size)
    }

    AutofillActionRow(
        icon = Icons.Outlined.Storage,
        setting = Setting.AUTOFILL_SAVE_CHECK_SCOPE,
        valueBadge = scopeBadge,
        subtitle = Setting.AUTOFILL_SAVE_CHECK_SCOPE.summary(),
        tone = AutofillSectionTone.SECONDARY,
        enabled = ready,
        onClick = { open = true },
        modifier = Modifier.testTag("autofill-save-scope-setting"),
    )
    if (open && ready) {
        AutofillSaveScopeSheet(
            value = requireNotNull(value),
            choices = choices,
            onSave = {
                onSave(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(Setting.AUTOFILL_SAVE_CHECK_SCOPE.titleRes),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FilledTonalIconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.close),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.55f)
                .testTag("autofill-save-scope-list"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                Text(
                    text = stringResource(Setting.AUTOFILL_SAVE_CHECK_SCOPE.summaryRes),
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                ScopeModeRow(
                    label = stringResource(R.string.autofill_save_scope_follow),
                    selected = follow,
                    tag = "autofill-save-scope-follow",
                    index = 0,
                    total = 2,
                ) { follow = true }
            }
            item {
                ScopeModeRow(
                    label = stringResource(R.string.autofill_save_scope_custom),
                    selected = !follow,
                    tag = "autofill-save-scope-custom",
                    index = 1,
                    total = 2,
                ) { follow = false }
            }
            if (!follow) {
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                }
                itemsIndexed(rows, key = { _, item -> item.key }) { index, choice ->
                    val checked = choice.key in selected
                    val rowBg by autofillSettingColor(
                        targetValue = if (checked) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        label = "saveScopeRowBg",
                    )
                    val rowFg by autofillSettingColor(
                        targetValue = if (checked) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        label = "saveScopeRowFg",
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = settingsSectionItemShape(index, rows.size),
                        color = rowBg,
                        contentColor = rowFg,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autofill-save-scope-${choice.key}")
                                .toggleable(checked, role = Role.Checkbox) {
                                    selected = if (it) selected + choice.key else selected - choice.key
                                }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Checkbox(checked, onCheckedChange = null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = choice.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                                    color = rowFg,
                                )
                                if (choice.description.isNotBlank()) {
                                    Text(
                                        text = choice.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (checked) {
                                            rowFg.copy(alpha = 0.82f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("autofill-save-scope-cancel"),
            ) {
                Text(stringResource(R.string.cancel))
            }
            Button(
                onClick = { onSave(AutofillSaveScope(follow, selected)) },
                enabled = follow || selected.isNotEmpty(),
                modifier = Modifier.testTag("autofill-save-scope-save"),
            ) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

@Composable
private fun ScopeModeRow(
    label: String,
    selected: Boolean,
    tag: String,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    val bg by autofillSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        label = "saveScopeModeBg",
    )
    val fg by autofillSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "saveScopeModeFg",
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = settingsSectionItemShape(index, total),
        color = bg,
        contentColor = fg,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected, onClick = null)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
            )
        }
    }
}

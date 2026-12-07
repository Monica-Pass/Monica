package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.autofill_ng.AutofillPreferences.AutofillDefaultSourceFilter
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.MonicaExpandableContent

private enum class AutofillSourcePicker { SOURCE, KEEPASS, BITWARDEN, MDBX }

@Composable
internal fun AutofillSourceSettings(
    source: AutofillDefaultSourceFilter,
    keepassId: Long?,
    bitwardenId: Long?,
    keepassDatabases: List<LocalKeePassDatabase>?,
    bitwardenVaults: List<BitwardenVault>?,
    onSourceSelected: (AutofillDefaultSourceFilter) -> Unit,
    onKeepassSelected: (Long?) -> Unit,
    onBitwardenSelected: (Long?) -> Unit,
    mdbxId: Long? = null,
    mdbxDatabases: List<LocalMdbxDatabase>? = emptyList(),
    onMdbxSelected: (Long?) -> Unit = {},
    defaultsReady: Boolean = true,
) {
    val vaultRemarks = rememberBitwardenVaultRemarks()
    var picker by remember { mutableStateOf<AutofillSourcePicker?>(null) }
    val allDatabases = stringResource(R.string.password_picker_all_databases)
    val allVaults = stringResource(R.string.password_picker_all_vaults)
    val unavailable = stringResource(R.string.autofill_selected_source_unavailable)
    val loading = stringResource(R.string.loading)
    val sourceLabel = source.label()

    val keepassLabel = when {
        keepassDatabases == null -> loading
        keepassId == null -> allDatabases
        else -> keepassDatabases.firstOrNull { it.id == keepassId }?.name ?: unavailable
    }
    val bitwardenLabel = when {
        bitwardenVaults == null -> loading
        bitwardenId == null -> allVaults
        else -> bitwardenVaults.firstOrNull { it.id == bitwardenId }?.displayLabel(vaultRemarks) ?: unavailable
    }
    val mdbxLabel = when {
        mdbxDatabases == null -> loading
        mdbxId == null -> allDatabases
        else -> mdbxDatabases.firstOrNull { it.id == mdbxId }?.name ?: unavailable
    }

    AutofillExpressiveSection(
        title = stringResource(R.string.autofill_section_sources),
        icon = Icons.Outlined.Storage,
        tone = AutofillSectionTone.PRIMARY,
        summaryBadge = if (defaultsReady) sourceLabel else loading,
        containedSettingTitleRes = setOf(
            Setting.AUTOFILL_V2_DEFAULT_SCOPE_TITLE.titleRes,
            Setting.AUTOFILL_V2_DEFAULT_KEEPASS_TITLE.titleRes,
            Setting.AUTOFILL_V2_DEFAULT_BITWARDEN_TITLE.titleRes,
            Setting.AUTOFILL_V2_DEFAULT_MDBX_TITLE.titleRes,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AutofillActionRow(
                icon = Icons.Outlined.AccountTree,
                setting = Setting.AUTOFILL_V2_DEFAULT_SCOPE_TITLE,
                valueBadge = if (defaultsReady) sourceLabel else loading,
                subtitle = stringResource(R.string.autofill_v2_default_scope_desc),
                tone = AutofillSectionTone.PRIMARY,
                enabled = defaultsReady,
                onClick = { picker = AutofillSourcePicker.SOURCE },
                modifier = Modifier.testTag("autofill-source-setting"),
            )

            MonicaExpandableContent(expanded = source == AutofillDefaultSourceFilter.KEEPASS) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    AutofillActionRow(
                        icon = Icons.Outlined.Storage,
                        setting = Setting.AUTOFILL_V2_DEFAULT_KEEPASS_TITLE,
                        valueBadge = keepassLabel,
                        subtitle = stringResource(R.string.autofill_v2_default_keepass_desc),
                        tone = AutofillSectionTone.PRIMARY,
                        enabled = defaultsReady && keepassDatabases != null,
                        onClick = { picker = AutofillSourcePicker.KEEPASS },
                        modifier = Modifier.testTag("autofill-keepass-setting"),
                    )
                }
            }

            MonicaExpandableContent(expanded = source == AutofillDefaultSourceFilter.BITWARDEN) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    AutofillActionRow(
                        icon = Icons.Outlined.Storage,
                        setting = Setting.AUTOFILL_V2_DEFAULT_BITWARDEN_TITLE,
                        valueBadge = bitwardenLabel,
                        subtitle = stringResource(R.string.autofill_v2_default_bitwarden_desc),
                        tone = AutofillSectionTone.PRIMARY,
                        enabled = defaultsReady && bitwardenVaults != null,
                        onClick = { picker = AutofillSourcePicker.BITWARDEN },
                        modifier = Modifier.testTag("autofill-bitwarden-setting"),
                    )
                }
            }

            MonicaExpandableContent(expanded = source == AutofillDefaultSourceFilter.MDBX) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    AutofillActionRow(
                        icon = Icons.Outlined.Storage,
                        setting = Setting.AUTOFILL_V2_DEFAULT_MDBX_TITLE,
                        valueBadge = mdbxLabel,
                        subtitle = stringResource(R.string.autofill_v2_default_mdbx_desc),
                        tone = AutofillSectionTone.PRIMARY,
                        enabled = defaultsReady && mdbxDatabases != null,
                        onClick = { picker = AutofillSourcePicker.MDBX },
                        modifier = Modifier.testTag("autofill-mdbx-setting"),
                    )
                }
            }
        }
    }

    when (picker) {
        AutofillSourcePicker.SOURCE -> AutofillSettingsChoiceSheet(
            title = stringResource(R.string.autofill_v2_default_scope_title),
            description = stringResource(R.string.autofill_v2_default_scope_desc),
            choices = AutofillDefaultSourceFilter.entries.map { AutofillSettingsChoice(it.name, it.label()) },
            selectedKey = source.name,
            onSelect = { key -> onSourceSelected(AutofillDefaultSourceFilter.valueOf(key)); picker = null },
            onDismiss = { picker = null },
        )
        AutofillSourcePicker.KEEPASS -> AutofillSettingsChoiceSheet(
            title = stringResource(R.string.autofill_v2_default_keepass_title),
            description = stringResource(R.string.autofill_v2_default_keepass_desc),
            choices = listOf(AutofillSettingsChoice("all", allDatabases)) +
                keepassDatabases.orEmpty().map { AutofillSettingsChoice(it.id.toString(), it.name) },
            selectedKey = keepassId?.toString() ?: "all",
            onSelect = { key -> onKeepassSelected(if (key == "all") null else key.toLong()); picker = null },
            onDismiss = { picker = null },
        )
        AutofillSourcePicker.BITWARDEN -> AutofillSettingsChoiceSheet(
            title = stringResource(R.string.autofill_v2_default_bitwarden_title),
            description = stringResource(R.string.autofill_v2_default_bitwarden_desc),
            choices = listOf(AutofillSettingsChoice("all", allVaults)) +
                bitwardenVaults.orEmpty().map { AutofillSettingsChoice(it.id.toString(), it.displayLabel(vaultRemarks)) },
            selectedKey = bitwardenId?.toString() ?: "all",
            onSelect = { key -> onBitwardenSelected(if (key == "all") null else key.toLong()); picker = null },
            onDismiss = { picker = null },
        )
        AutofillSourcePicker.MDBX -> AutofillSettingsChoiceSheet(
            title = stringResource(R.string.autofill_v2_default_mdbx_title),
            description = stringResource(R.string.autofill_v2_default_mdbx_desc),
            choices = listOf(AutofillSettingsChoice("all", allDatabases)) +
                mdbxDatabases.orEmpty().map { AutofillSettingsChoice(it.id.toString(), it.name) },
            selectedKey = mdbxId?.toString() ?: "all",
            onSelect = { key -> onMdbxSelected(if (key == "all") null else key.toLong()); picker = null },
            onDismiss = { picker = null },
        )
        null -> Unit
    }
}

@Composable
private fun AutofillDefaultSourceFilter.label(): String = stringResource(
    when (this) {
        AutofillDefaultSourceFilter.ALL -> R.string.filter_all
        AutofillDefaultSourceFilter.LOCAL -> R.string.filter_monica
        AutofillDefaultSourceFilter.KEEPASS -> R.string.filter_keepass
        AutofillDefaultSourceFilter.BITWARDEN -> R.string.filter_bitwarden
        AutofillDefaultSourceFilter.MDBX -> R.string.filter_mdbx
    },
)

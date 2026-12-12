package takagi.ru.monica.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.displayLabel
import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.uncategorizedPeer
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.ui.components.MonicaModalBottomSheet
import takagi.ru.monica.ui.components.animateMonicaContentSize
import takagi.ru.monica.ui.components.settingsPanelSurface
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.utils.SettingsManager

private sealed interface AllCreateDefaultTargetState {
    data object Loading : AllCreateDefaultTargetState
    data class Loaded(val target: StorageTarget?) : AllCreateDefaultTargetState
}

internal enum class AllCreateDefaultSourceTone {
    LOADING,
    REMEMBER,
    MONICA_LOCAL,
    MDBX,
    KEEPASS,
    BITWARDEN,
    UNAVAILABLE,
}

internal data class AllCreateDefaultDisplay(
    val label: String,
    val icon: ImageVector?,
    val tone: AllCreateDefaultSourceTone,
    val isUnavailable: Boolean = false,
)

internal data class AllCreateDefaultDatabaseOption(
    val key: String,
    val target: StorageTarget,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tone: AllCreateDefaultSourceTone,
)

@Composable
internal fun AllCreateDefaultDatabaseSettingItem(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val scope = rememberCoroutineScope()
    val settingsManager = remember(appContext) { SettingsManager(appContext) }
    val database = remember(appContext) { PasswordDatabase.getDatabase(appContext) }

    val targetStateFlow = remember(settingsManager) {
        settingsManager.allCreateDefaultDatabaseFlow.map<StorageTarget?, AllCreateDefaultTargetState> {
            AllCreateDefaultTargetState.Loaded(it)
        }
    }
    val targetState by targetStateFlow.collectAsState(initial = AllCreateDefaultTargetState.Loading)

    val mdbxFlow = remember(database) { database.localMdbxDatabaseDao().getAvailableDatabases() }
    val keepassFlow = remember(database) { database.localKeePassDatabaseDao().getAllDatabases() }
    val bitwardenFlow = remember(database) { database.bitwardenVaultDao().getAllVaultsFlow() }

    val mdbxRegistrations by mdbxFlow.collectAsState(initial = null)
    val mdbxDatabases = remember(mdbxRegistrations) { mdbxRegistrations?.filter { it.isUsable } }
    val keepassDatabases by keepassFlow.collectAsState(initial = null)
    val bitwardenVaults by bitwardenFlow.collectAsState(initial = null)
    val vaultRemarks = rememberBitwardenVaultRemarks()

    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val ready = targetState is AllCreateDefaultTargetState.Loaded &&
        mdbxDatabases != null &&
        keepassDatabases != null &&
        bitwardenVaults != null

    val currentTarget = (targetState as? AllCreateDefaultTargetState.Loaded)?.target
    val display = resolveAllCreateDefaultDisplay(
        ready = ready,
        selectedTarget = currentTarget,
        mdbxDatabases = mdbxDatabases.orEmpty(),
        keepassDatabases = keepassDatabases.orEmpty(),
        bitwardenVaults = bitwardenVaults.orEmpty(),
        vaultRemarks = vaultRemarks,
    )

    AllCreateDefaultDatabaseSettingRow(
        display = display,
        enabled = ready,
        onClick = { if (ready) sheetOpen = true },
        modifier = modifier,
    )

    if (sheetOpen && ready) {
        val options = buildAllCreateDefaultOptions(
            mdbxDatabases = mdbxDatabases.orEmpty(),
            keepassDatabases = keepassDatabases.orEmpty(),
            bitwardenVaults = bitwardenVaults.orEmpty(),
            vaultRemarks = vaultRemarks,
        )
        AllCreateDefaultDatabaseSheet(
            selectedTarget = currentTarget,
            unavailableSelection = display.isUnavailable,
            options = options,
            saving = saving,
            onSelect = { chosenTarget ->
                if (saving) return@AllCreateDefaultDatabaseSheet
                val rootTarget = chosenTarget?.uncategorizedPeer()
                if (rootTarget == currentTarget) {
                    sheetOpen = false
                    return@AllCreateDefaultDatabaseSheet
                }
                saving = true
                scope.launch {
                    try {
                        settingsManager.setAllCreateDefaultDatabase(rootTarget)
                        sheetOpen = false
                    } catch (_: java.io.IOException) {
                        android.widget.Toast.makeText(context, R.string.save_failed, android.widget.Toast.LENGTH_SHORT).show()
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { if (!saving) sheetOpen = false },
        )
    }
}

@Composable
internal fun AllCreateDefaultDatabaseSettingRow(
    display: AllCreateDefaultDisplay,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val setting = Setting.ALL_CREATE_DEFAULT_DATABASE
    val title = setting.title()
    val pillColors = defaultDatabasePillColors(display.tone)

    Row(
        modifier = modifier
            .settingsPanelSurface()
            .settingsSearchAnchor(title)
            .testTag("all_create_default_database_setting")
            .clickable(enabled = enabled, role = Role.Button, onClick = hapticClick(onClick))
            .animateMonicaContentSize()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Default.AccountTree,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
            )
            Surface(
                modifier = Modifier.testTag("all_create_default_database_value"),
                shape = RoundedCornerShape(10.dp),
                color = pillColors.first,
                contentColor = pillColors.second,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (display.icon != null) {
                        Icon(
                            imageVector = display.icon,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = display.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
        )
    }
}

/** Dismissal never commits a selection; only explicit user choice updates the stored root target. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AllCreateDefaultDatabaseSheet(
    selectedTarget: StorageTarget?,
    unavailableSelection: Boolean,
    options: List<AllCreateDefaultDatabaseOption>,
    saving: Boolean,
    onSelect: (StorageTarget?) -> Unit,
    onDismiss: () -> Unit,
) {
    val normalizedSelected = selectedTarget?.uncategorizedPeer()
    val rememberSelected = normalizedSelected == null

    MonicaModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = MaterialShapes.Clover4Leaf.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = Setting.ALL_CREATE_DEFAULT_DATABASE.title(),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FilledTonalIconButton(
                onClick = onDismiss,
                enabled = !saving,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("all_create_default_database_close"),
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

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.66f)
                .selectableGroup()
                .testTag("all_create_default_database_sheet"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (unavailableSelection) {
                item(key = "unavailable_notice") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("all_create_default_database_unavailable_notice"),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.all_create_default_database_unavailable_notice),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            item(key = "remember_mode") {
                RememberLastLocationCard(
                    selected = rememberSelected,
                    enabled = !saving,
                    onClick = { onSelect(null) },
                )
            }

            item(key = "fixed_section_header") {
                Text(
                    text = stringResource(R.string.all_create_default_database_fixed_section),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)
                        .semantics { heading() },
                )
            }

            itemsIndexed(options, key = { _, option -> option.key }) { index, option ->
                val selected = normalizedSelected == option.target
                FixedDatabaseChoiceRow(
                    option = option,
                    selected = selected,
                    enabled = !saving,
                    index = index,
                    total = options.size,
                    onClick = { onSelect(option.target) },
                )
            }


        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RememberLastLocationCard(
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by expressiveSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "rememberDefaultDbContainer",
    )
    val contentColor by expressiveSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "rememberDefaultDbContent",
    )
    val iconContainer by expressiveSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        label = "rememberDefaultDbIconBg",
    )
    val iconTint by expressiveSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        label = "rememberDefaultDbIconFg",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("all_create_default_database_option_remember")
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = hapticClick(onClick),
                )
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = if (selected) MaterialShapes.Clover4Leaf.toShape() else RoundedCornerShape(14.dp),
                color = iconContainer,
                contentColor = iconTint,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.all_create_default_database_remember),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                )
                Text(
                    text = stringResource(R.string.all_create_default_database_remember_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        contentColor.copy(alpha = 0.84f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FixedDatabaseChoiceRow(
    option: AllCreateDefaultDatabaseOption,
    selected: Boolean,
    enabled: Boolean,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    val containerColor by expressiveSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        label = "fixedDefaultDbContainer",
    )
    val contentColor by expressiveSettingColor(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "fixedDefaultDbContent",
    )
    val (targetBadgeBg, targetBadgeFg) = sourceIconBadgeColors(option.tone, selected)
    val badgeBg by expressiveSettingColor(targetBadgeBg, label = "fixedDefaultDbIconBg")
    val badgeFg by expressiveSettingColor(targetBadgeFg, label = "fixedDefaultDbIconFg")

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = settingsSectionItemShape(index, total),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("all_create_default_database_option_${option.key}")
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = hapticClick(onClick),
                )
                .heightIn(min = 66.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = if (selected) MaterialShapes.Clover4Leaf.toShape() else RoundedCornerShape(14.dp),
                color = badgeBg,
                contentColor = badgeFg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (option.subtitle.isNotBlank()) {
                    Text(
                        text = option.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) {
                            contentColor.copy(alpha = 0.82f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.primary,
                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
internal fun resolveAllCreateDefaultDisplay(
    ready: Boolean,
    selectedTarget: StorageTarget?,
    mdbxDatabases: List<LocalMdbxDatabase>,
    keepassDatabases: List<LocalKeePassDatabase>,
    bitwardenVaults: List<BitwardenVault>,
    vaultRemarks: Map<String, String>,
): AllCreateDefaultDisplay {
    if (!ready) {
        return AllCreateDefaultDisplay(
            label = stringResource(R.string.loading),
            icon = null,
            tone = AllCreateDefaultSourceTone.LOADING,
        )
    }
    return when (val root = selectedTarget?.uncategorizedPeer()) {
        null -> AllCreateDefaultDisplay(
            label = stringResource(R.string.all_create_default_database_remember),
            icon = Icons.Default.History,
            tone = AllCreateDefaultSourceTone.REMEMBER,
        )
        is StorageTarget.MonicaLocal -> AllCreateDefaultDisplay(
            label = stringResource(R.string.create_target_local),
            icon = Icons.Default.Shield,
            tone = AllCreateDefaultSourceTone.MONICA_LOCAL,
        )
        is StorageTarget.Mdbx -> {
            val match = mdbxDatabases.firstOrNull { it.id == root.databaseId }
            if (match != null) {
                AllCreateDefaultDisplay(
                    label = "MDBX · ${match.name}",
                    icon = Icons.Default.Storage,
                    tone = AllCreateDefaultSourceTone.MDBX,
                )
            } else {
                AllCreateDefaultDisplay(
                    label = stringResource(R.string.all_create_default_database_unavailable_typed, "MDBX"),
                    icon = Icons.Default.WarningAmber,
                    tone = AllCreateDefaultSourceTone.UNAVAILABLE,
                    isUnavailable = true,
                )
            }
        }
        is StorageTarget.KeePass -> {
            val keepassLabel = stringResource(R.string.create_target_keepass)
            val match = keepassDatabases.firstOrNull { it.id == root.databaseId }
            if (match != null) {
                AllCreateDefaultDisplay(
                    label = "$keepassLabel · ${match.name}",
                    icon = Icons.Default.Key,
                    tone = AllCreateDefaultSourceTone.KEEPASS,
                )
            } else {
                AllCreateDefaultDisplay(
                    label = stringResource(R.string.all_create_default_database_unavailable_typed, keepassLabel),
                    icon = Icons.Default.WarningAmber,
                    tone = AllCreateDefaultSourceTone.UNAVAILABLE,
                    isUnavailable = true,
                )
            }
        }
        is StorageTarget.Bitwarden -> {
            val bitwardenLabel = stringResource(R.string.create_target_bitwarden)
            val match = bitwardenVaults.firstOrNull { it.id == root.vaultId }
            if (match != null) {
                AllCreateDefaultDisplay(
                    label = "$bitwardenLabel · ${match.displayLabel(vaultRemarks)}",
                    icon = Icons.Default.Cloud,
                    tone = AllCreateDefaultSourceTone.BITWARDEN,
                )
            } else {
                AllCreateDefaultDisplay(
                    label = stringResource(R.string.all_create_default_database_unavailable_typed, bitwardenLabel),
                    icon = Icons.Default.WarningAmber,
                    tone = AllCreateDefaultSourceTone.UNAVAILABLE,
                    isUnavailable = true,
                )
            }
        }
    }
}

@Composable
internal fun buildAllCreateDefaultOptions(
    mdbxDatabases: List<LocalMdbxDatabase>,
    keepassDatabases: List<LocalKeePassDatabase>,
    bitwardenVaults: List<BitwardenVault>,
    vaultRemarks: Map<String, String>,
): List<AllCreateDefaultDatabaseOption> {
    val monicaLocalTitle = stringResource(R.string.create_target_local)
    val monicaLocalDesc = stringResource(R.string.vault_monica_only_desc)
    val mdbxDesc = stringResource(R.string.filter_mdbx)
    val keepassDesc = stringResource(R.string.create_target_keepass)
    val bitwardenType = stringResource(R.string.create_target_bitwarden)

    return buildList {
        add(
            AllCreateDefaultDatabaseOption(
                key = "local",
                target = StorageTarget.MonicaLocal(null),
                title = monicaLocalTitle,
                subtitle = monicaLocalDesc,
                icon = Icons.Default.Shield,
                tone = AllCreateDefaultSourceTone.MONICA_LOCAL,
            )
        )
        mdbxDatabases.forEach { db ->
            add(
                AllCreateDefaultDatabaseOption(
                    key = "mdbx_${db.id}",
                    target = StorageTarget.Mdbx(databaseId = db.id, folderId = null),
                    title = db.name,
                    subtitle = mdbxDesc,
                    icon = Icons.Default.Storage,
                    tone = AllCreateDefaultSourceTone.MDBX,
                )
            )
        }
        keepassDatabases.forEach { db ->
            add(
                AllCreateDefaultDatabaseOption(
                    key = "keepass_${db.id}",
                    target = StorageTarget.KeePass(databaseId = db.id, groupPath = null),
                    title = db.name,
                    subtitle = keepassDesc,
                    icon = Icons.Default.Key,
                    tone = AllCreateDefaultSourceTone.KEEPASS,
                )
            )
        }
        bitwardenVaults.forEach { vault ->
            val label = vault.displayLabel(vaultRemarks)
            add(
                AllCreateDefaultDatabaseOption(
                    key = "bitwarden_${vault.id}",
                    target = StorageTarget.Bitwarden(vaultId = vault.id, folderId = null),
                    title = label,
                    subtitle = formatBitwardenDefaultSecondaryLabel(vault, label, bitwardenType),
                    icon = Icons.Default.Cloud,
                    tone = AllCreateDefaultSourceTone.BITWARDEN,
                )
            )
        }
    }
}

private fun formatBitwardenDefaultSecondaryLabel(
    vault: BitwardenVault,
    displayLabel: String,
    typeLabel: String,
): String {
    val email = vault.email.trim()
    if (email.isNotEmpty() && !email.equals(displayLabel, ignoreCase = true)) {
        return "$typeLabel · $email"
    }
    val host = vault.serverUrl.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .trim()
    return if (host.isNotEmpty()) "$typeLabel · $host" else typeLabel
}

@Composable
private fun defaultDatabasePillColors(tone: AllCreateDefaultSourceTone): Pair<Color, Color> = when (tone) {
    AllCreateDefaultSourceTone.LOADING ->
        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    AllCreateDefaultSourceTone.REMEMBER ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    AllCreateDefaultSourceTone.MONICA_LOCAL ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    AllCreateDefaultSourceTone.MDBX ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    AllCreateDefaultSourceTone.KEEPASS ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    AllCreateDefaultSourceTone.BITWARDEN ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    AllCreateDefaultSourceTone.UNAVAILABLE ->
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
}

@Composable
private fun sourceIconBadgeColors(
    tone: AllCreateDefaultSourceTone,
    selected: Boolean,
): Pair<Color, Color> = when (tone) {
    AllCreateDefaultSourceTone.MONICA_LOCAL -> if (selected) {
        MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary
    } else {
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    AllCreateDefaultSourceTone.MDBX,
    AllCreateDefaultSourceTone.KEEPASS -> if (selected) {
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    AllCreateDefaultSourceTone.BITWARDEN -> if (selected) {
        MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.onTertiary
    } else {
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    }
    else -> if (selected) {
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
private fun expressiveSettingColor(targetValue: Color, label: String): State<Color> =
    if (LocalExpansionAnimationsEnabled.current) {
        animateColorAsState(targetValue = targetValue, label = label)
    } else {
        rememberUpdatedState(targetValue)
    }

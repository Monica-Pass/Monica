package takagi.ru.monica.ui.components


import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

import androidx.compose.runtime.setValue

import androidx.compose.foundation.lazy.rememberLazyListState

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.R
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.isMonicaLocalCategory
import takagi.ru.monica.data.KeePassOperationBlockReason
import takagi.ru.monica.data.KeePassStorageLocation
import takagi.ru.monica.data.writeOperationAvailability
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.utils.KeePassGroupInfo

sealed interface UnifiedMoveCategoryTarget {
    data object Uncategorized : UnifiedMoveCategoryTarget
    data class MonicaCategory(val categoryId: Long) : UnifiedMoveCategoryTarget
    data class BitwardenVaultTarget(val vaultId: Long) : UnifiedMoveCategoryTarget
    data class BitwardenFolderTarget(val vaultId: Long, val folderId: String) : UnifiedMoveCategoryTarget
    data class KeePassDatabaseTarget(val databaseId: Long) : UnifiedMoveCategoryTarget
    data class KeePassGroupTarget(
        val databaseId: Long,
        val groupPath: String,
        val groupUuid: String? = null,
    ) : UnifiedMoveCategoryTarget
    data class MdbxDatabaseTarget(val databaseId: Long) : UnifiedMoveCategoryTarget
    data class MdbxFolderTarget(val databaseId: Long, val folderId: String) : UnifiedMoveCategoryTarget
}

private sealed interface MovePickerSource {
    val key: String
    val icon: ImageVector

    data object MonicaLocal : MovePickerSource {
        override val key: String = "monica"
        override val icon: ImageVector = Icons.Default.Smartphone
    }

    data class KeePassDatabase(val database: LocalKeePassDatabase) : MovePickerSource {
        override val key: String = "keepass:${database.id}"
        override val icon: ImageVector = Icons.Default.Key
    }

    data class MdbxDatabase(val database: LocalMdbxDatabase) : MovePickerSource {
        override val key: String = "mdbx:${database.id}"
        override val icon: ImageVector = Icons.Default.Storage
    }

    data class BitwardenVaultSource(val vault: BitwardenVault) : MovePickerSource {
        override val key: String = "bitwarden:${vault.id}"
        override val icon: ImageVector = Icons.Default.CloudSync
    }
}

private data class MovePickerTarget(
    val target: UnifiedMoveCategoryTarget,
    val label: String,
    val address: FolderAddress,
    val icon: ImageVector,
)

// Sentinel target id for "Archive" in move sheet without introducing a new persisted category.
const val UNIFIED_MOVE_ARCHIVE_SENTINEL_CATEGORY_ID: Long = -9_223_372_036_854_775_000L

enum class UnifiedMoveAction {
    MOVE,
    COPY
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnifiedMoveToCategoryBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    initialSource: UnifiedMoveInitialSource = UnifiedMoveInitialSource.MonicaLocal,
    categories: List<Category>,
    keepassDatabases: List<LocalKeePassDatabase>,
    mdbxDatabases: List<LocalMdbxDatabase> = emptyList(),
    bitwardenVaults: List<BitwardenVault>,
    getBitwardenFolders: (Long) -> Flow<List<BitwardenFolder>>,
    getKeePassGroups: (Long) -> Flow<List<KeePassGroupInfo>>,
    getMdbxFolders: (Long) -> Flow<List<MdbxStoredFolderEntry>> = { flowOf(emptyList()) },
    refreshMdbxFolders: (Long) -> Unit = {},
    showBitwardenFolderTargets: Boolean = true,
    allowCopy: Boolean = false,
    allowMove: Boolean = true,
    allowArchiveTarget: Boolean = false,
    allowLocalTarget: Boolean = true,
    onBeforeTargetSelected: ((
        target: UnifiedMoveCategoryTarget,
        action: UnifiedMoveAction,
        proceed: () -> Unit
    ) -> Unit)? = null,
    onTargetSelected: (UnifiedMoveCategoryTarget, UnifiedMoveAction) -> Unit
) {
    if (!visible) return
    val vaultRemarks = rememberBitwardenVaultRemarks()

    val selectedAction = remember { mutableStateOf(if (allowMove) UnifiedMoveAction.MOVE else UnifiedMoveAction.COPY) }
    val blockedKeePassOperation = remember { mutableStateOf<KeePassUnavailableMoveState?>(null) }
    val selectedTarget = remember { mutableStateOf<UnifiedMoveCategoryTarget?>(null) }
    val selectedTargetLabel = remember { mutableStateOf<String?>(null) }
    val pendingConfirmation = remember { mutableStateOf<Any?>(null) }
    DisposableEffect(Unit) {
        onDispose { pendingConfirmation.value = null }
    }
    LaunchedEffect(allowMove, allowCopy) {
        pendingConfirmation.value = null
    }
    LaunchedEffect(allowMove) {
        if (!allowMove && selectedAction.value == UnifiedMoveAction.MOVE) {
            selectedAction.value = UnifiedMoveAction.COPY
        }
    }

    val sources = remember(vaultRemarks, keepassDatabases, mdbxDatabases, bitwardenVaults, allowLocalTarget) {
        buildList {
            if (allowLocalTarget) add(MovePickerSource.MonicaLocal)
            keepassDatabases.forEach { add(MovePickerSource.KeePassDatabase(it)) }
            mdbxDatabases.forEach { add(MovePickerSource.MdbxDatabase(it)) }
            bitwardenVaults.forEach { add(MovePickerSource.BitwardenVaultSource(it)) }
        }
    }
    val sourceKeys = sources.mapTo(linkedSetOf()) { it.key }
    val activeSourceKey = remember(initialSource) {
        mutableStateOf(resolveUnifiedMoveInitialSourceKey(initialSource, sourceKeys))
    }
    val hasManualSourceSelection = remember(initialSource) { mutableStateOf(false) }
    LaunchedEffect(initialSource, sourceKeys) {
        val resolvedInitialSourceKey = resolveUnifiedMoveInitialSourceKey(initialSource, sourceKeys)
        if (!hasManualSourceSelection.value && activeSourceKey.value != resolvedInitialSourceKey) {
            activeSourceKey.value = resolvedInitialSourceKey
            selectedTarget.value = null
            selectedTargetLabel.value = null
        } else if (activeSourceKey.value !in sourceKeys) {
            activeSourceKey.value = sources.firstOrNull()?.key ?: MovePickerSource.MonicaLocal.key
            selectedTarget.value = null
            selectedTargetLabel.value = null
        }
    }

    val currentKeePassDatabases by rememberUpdatedState(keepassDatabases)
    val localCategories = remember(categories) {
        categories.filter(Category::isMonicaLocalCategory).sortedBy { it.name.lowercase() }
    }
    val categoryNoneLabel = stringResource(R.string.category_none)
    val bitwardenRootLabel = stringResource(R.string.folder_no_folder_root)
    val keepassRootLabel = stringResource(R.string.storage_picker_keepass_root)
    val monicaLabel = stringResource(R.string.filter_monica)
    val archiveLabel = stringResource(R.string.archive_page_title)
    val confirmLabel = stringResource(R.string.confirm)
    val externalStorageLabel = stringResource(R.string.external_storage)
    val internalStorageLabel = stringResource(R.string.internal_storage)
    val defaultLabel = stringResource(R.string.default_label)
    val keepassUnavailableFormat = stringResource(R.string.keepass_connection_status_unavailable_format)
    val keepassMissingLabel = stringResource(R.string.keepass_connection_status_missing)
    val keepassNeedsRefreshLabel = stringResource(R.string.keepass_connection_status_needs_refresh)
    val keepassSyncingLabel = stringResource(R.string.keepass_connection_status_syncing)
    val keepassConflictLabel = stringResource(R.string.keepass_connection_status_conflict)
    val keepassFailedLabel = stringResource(R.string.keepass_connection_status_failed)
    val actionLabel = if (selectedAction.value == UnifiedMoveAction.COPY) {
        stringResource(R.string.copy)
    } else {
        stringResource(R.string.move)
    }

    fun labelForSource(source: MovePickerSource): String {
        return when (source) {
            MovePickerSource.MonicaLocal -> monicaLabel
            is MovePickerSource.KeePassDatabase -> source.database.name
            is MovePickerSource.MdbxDatabase -> source.database.name
            is MovePickerSource.BitwardenVaultSource -> source.vault.displayLabel(vaultRemarks)
        }
    }

    fun keepassReasonLabel(reason: KeePassOperationBlockReason?): String {
        return when (reason) {
            KeePassOperationBlockReason.MISSING_DATABASE -> keepassMissingLabel
            KeePassOperationBlockReason.NEEDS_REFRESH -> keepassNeedsRefreshLabel
            KeePassOperationBlockReason.SYNCING -> keepassSyncingLabel
            KeePassOperationBlockReason.CONFLICT -> keepassConflictLabel
            KeePassOperationBlockReason.FAILED -> keepassFailedLabel
            null -> keepassNeedsRefreshLabel
        }
    }

    fun supportingLabelForSource(source: MovePickerSource): String? {
        return when (source) {
            MovePickerSource.MonicaLocal -> null
            is MovePickerSource.KeePassDatabase -> {
                val availability = source.database.writeOperationAvailability()
                if (availability.canOperate) {
                    if (source.database.storageLocation == KeePassStorageLocation.EXTERNAL) {
                        externalStorageLabel
                    } else {
                        internalStorageLabel
                    }
                } else {
                    keepassUnavailableFormat.format(keepassReasonLabel(availability.reason))
                }
            }
            is MovePickerSource.MdbxDatabase -> when (source.database.sourceTypeEnum) {
                MdbxSourceType.LOCAL_INTERNAL -> internalStorageLabel
                MdbxSourceType.LOCAL_EXTERNAL -> externalStorageLabel
                MdbxSourceType.REMOTE_WEBDAV -> "WebDAV"
                MdbxSourceType.REMOTE_ONEDRIVE -> "OneDrive"
                MdbxSourceType.REMOTE_GOOGLE_DRIVE -> "Google Drive"
            }
            is MovePickerSource.BitwardenVaultSource -> if (source.vault.isDefault) defaultLabel else source.vault.serverUrl
        }
    }

    fun stageTarget(
        target: UnifiedMoveCategoryTarget,
        label: String
    ) {
        pendingConfirmation.value = null
        selectedTarget.value = target
        selectedTargetLabel.value = label
    }
    fun selectKeePassTarget(
        database: LocalKeePassDatabase,
        target: UnifiedMoveCategoryTarget,
        label: String
    ) {
        val availability = database.writeOperationAvailability()
        if (availability.canOperate) {
            stageTarget(target, label)
        } else {
            blockedKeePassOperation.value = KeePassUnavailableMoveState(
                databaseName = database.name,
                reason = availability.reason ?: KeePassOperationBlockReason.NEEDS_REFRESH
            )
        }
    }
    fun stageRootTargetForSource(source: MovePickerSource) {
        when (source) {
            MovePickerSource.MonicaLocal -> stageTarget(
                target = UnifiedMoveCategoryTarget.Uncategorized,
                label = "$monicaLabel / $categoryNoneLabel"
            )
            is MovePickerSource.KeePassDatabase -> selectKeePassTarget(
                database = source.database,
                target = UnifiedMoveCategoryTarget.KeePassDatabaseTarget(source.database.id),
                label = "${source.database.name} / $keepassRootLabel"
            )
            is MovePickerSource.MdbxDatabase -> stageTarget(
                target = UnifiedMoveCategoryTarget.MdbxDatabaseTarget(source.database.id),
                label = "${source.database.name} / $categoryNoneLabel"
            )
            is MovePickerSource.BitwardenVaultSource -> stageTarget(
                target = UnifiedMoveCategoryTarget.BitwardenVaultTarget(source.vault.id),
                label = "${source.vault.displayLabel(vaultRemarks)} / $bitwardenRootLabel"
            )
        }
    }

    val activeSource = sources.firstOrNull { it.key == activeSourceKey.value }
        ?: sources.firstOrNull()
        ?: MovePickerSource.MonicaLocal
    val activeMdbxDatabaseId = (activeSource as? MovePickerSource.MdbxDatabase)?.database?.id
    LaunchedEffect(activeMdbxDatabaseId) {
        activeMdbxDatabaseId?.let(refreshMdbxFolders)
    }
    val bitwardenFolders by key(activeSource.key, showBitwardenFolderTargets) {
        remember {
            if (activeSource is MovePickerSource.BitwardenVaultSource && showBitwardenFolderTargets) {
                getBitwardenFolders(activeSource.vault.id)
            } else {
                flowOf(emptyList())
            }
        }.collectAsState(initial = emptyList())
    }
    val keepassGroups by key(activeSource.key, showBitwardenFolderTargets) {
        remember {
            if (activeSource is MovePickerSource.KeePassDatabase) {
                getKeePassGroups(activeSource.database.id)
            } else {
                flowOf(emptyList())
            }
        }.collectAsState(initial = emptyList())
    }
    val mdbxFolders by key(activeSource.key, showBitwardenFolderTargets) {
        remember {
            if (activeSource is MovePickerSource.MdbxDatabase) {
                getMdbxFolders(activeSource.database.id)
            } else {
                flowOf(emptyList())
            }
        }.collectAsState(initial = emptyList())
    }
    val keepassGroupNodes = remember(keepassGroups) {
        keepassAddresses(keepassGroups.sortedBy { it.displayPath.lowercase() })
    }
    val mdbxFolderNodes = remember(mdbxFolders) { mdbxAddresses(mdbxFolders) }

    fun buildTargetsForSource(source: MovePickerSource): List<MovePickerTarget> {
        return when (source) {
            MovePickerSource.MonicaLocal -> buildList {
                if (allowArchiveTarget) {
                    add(
                        MovePickerTarget(
                            target = UnifiedMoveCategoryTarget.MonicaCategory(UNIFIED_MOVE_ARCHIVE_SENTINEL_CATEGORY_ID),
                            label = "$monicaLabel / $archiveLabel",
                            address = FolderAddress(archiveLabel),
                            icon = Icons.Default.Archive
                        )
                    )
                }
                add(
                    MovePickerTarget(
                        target = UnifiedMoveCategoryTarget.Uncategorized,
                        label = "$monicaLabel / $categoryNoneLabel",
                        address = FolderAddress(categoryNoneLabel),
                        icon = Icons.Default.FolderOff
                    )
                )
                localCategories.forEach { category ->
                    val address = pathAddress(category.name, splitPathSegments(category.name))
                    add(
                        MovePickerTarget(
                            target = UnifiedMoveCategoryTarget.MonicaCategory(category.id),
                            label = "$monicaLabel / ${address.path}",
                            address = address,
                            icon = Icons.Default.Folder,
                        )
                    )
                }
            }

            is MovePickerSource.KeePassDatabase -> buildList {
                add(
                    MovePickerTarget(
                        target = UnifiedMoveCategoryTarget.KeePassDatabaseTarget(source.database.id),
                        label = "${source.database.name} / $keepassRootLabel",
                        address = FolderAddress(keepassRootLabel),
                        icon = Icons.Default.FolderOff
                    )
                )
                keepassGroupNodes.forEach { address ->
                    val group = requireNotNull(address.group)
                    add(
                        MovePickerTarget(
                            target = UnifiedMoveCategoryTarget.KeePassGroupTarget(source.database.id, group.path, group.uuid),
                            label = "${source.database.name} / ${address.path}",
                            address = address,
                            icon = Icons.Default.Folder,
                        )
                    )
                }
            }

            is MovePickerSource.MdbxDatabase -> buildList {
                add(
                    MovePickerTarget(
                        target = UnifiedMoveCategoryTarget.MdbxDatabaseTarget(source.database.id),
                        label = "${source.database.name} / $categoryNoneLabel",
                        address = FolderAddress(categoryNoneLabel),
                        icon = Icons.Default.FolderOff
                    )
                )
                mdbxFolderNodes.forEach { (id, address) ->
                    add(
                        MovePickerTarget(
                            target = UnifiedMoveCategoryTarget.MdbxFolderTarget(source.database.id, id),
                            label = "${source.database.name} / ${address.path}",
                            address = address,
                            icon = Icons.Default.Folder,
                        )
                    )
                }
            }

            is MovePickerSource.BitwardenVaultSource -> buildList {
                add(
                    MovePickerTarget(
                        target = UnifiedMoveCategoryTarget.BitwardenVaultTarget(source.vault.id),
                        label = "${source.vault.displayLabel(vaultRemarks)} / $bitwardenRootLabel",
                        address = FolderAddress(bitwardenRootLabel),
                        icon = Icons.Default.FolderOff
                    )
                )
                if (showBitwardenFolderTargets) {
                    bitwardenFolders.forEach { folder ->
                        add(
                            MovePickerTarget(
                                target = UnifiedMoveCategoryTarget.BitwardenFolderTarget(
                                    vaultId = source.vault.id,
                                    folderId = folder.bitwardenFolderId
                                ),
                                label = "${source.vault.displayLabel(vaultRemarks)} / ${folder.name}",
                                address = pathAddress(folder.name),
                                icon = Icons.Default.Folder
                            )
                        )
                    }
                }
            }
        }
    }

    val activeTargets = if (activeSource.key in sourceKeys) {
        buildTargetsForSource(activeSource)
    } else {
        emptyList()
    }
    val availableTargets = activeTargets.mapTo(mutableSetOf()) { it.target }
    val currentAvailableTargets by rememberUpdatedState(availableTargets)
    val currentAllowedActions by rememberUpdatedState(allowMove to allowCopy)
    LaunchedEffect(availableTargets) {
        if (selectedTarget.value !in availableTargets) {
            pendingConfirmation.value = null
            selectedTarget.value = null
            selectedTargetLabel.value = null
        }
    }

    fun canConfirmTarget(target: UnifiedMoveCategoryTarget): Boolean {
        if (target !in currentAvailableTargets) return false
        val keepassDatabaseId = when (target) {
            is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> target.databaseId
            is UnifiedMoveCategoryTarget.KeePassGroupTarget -> target.databaseId
            else -> null
        }
        if (keepassDatabaseId != null) {
            val database = currentKeePassDatabases.firstOrNull { it.id == keepassDatabaseId }
            val availability = database?.writeOperationAvailability()
            if (database == null || availability?.canOperate != true) {
                blockedKeePassOperation.value = KeePassUnavailableMoveState(
                    databaseName = database?.name ?: keepassRootLabel,
                    reason = availability?.reason ?: KeePassOperationBlockReason.NEEDS_REFRESH
                )
                return false
            }
        }
        return true
    }

    fun confirmSelectedTarget() {
        val target = selectedTarget.value ?: return
        if (!canConfirmTarget(target)) return
        val action = selectedAction.value
        val confirmedOnTargetSelected = onTargetSelected
        if (action == UnifiedMoveAction.MOVE && !currentAllowedActions.first ||
            action == UnifiedMoveAction.COPY && !currentAllowedActions.second
        ) return
        val request = Any()
        pendingConfirmation.value = request
        val proceed = {
            // A dismissed sheet, replaced selection or stale preflight must never resume a transfer.
            if (pendingConfirmation.value === request) {
                pendingConfirmation.value = null
                if (selectedTarget.value == target && selectedAction.value == action &&
                    (if (action == UnifiedMoveAction.MOVE) currentAllowedActions.first else currentAllowedActions.second) &&
                    canConfirmTarget(target)
                ) {
                    confirmedOnTargetSelected(target, action)
                }
            }
        }
        onBeforeTargetSelected?.invoke(target, action, proceed) ?: proceed()
    }

    blockedKeePassOperation.value?.let { blocked ->
        val reason = keepassBlockReasonLabel(blocked.reason)
        AlertDialog(
            onDismissRequest = { blockedKeePassOperation.value = null },
            title = { Text(stringResource(R.string.keepass_operation_unavailable_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.keepass_operation_unavailable_message,
                        blocked.databaseName,
                        reason
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { blockedKeePassOperation.value = null }) {
                    Text(stringResource(R.string.keepass_operation_refresh_hint))
                }
            }
        )
    }

    var browsingSources by remember { mutableStateOf(false) }
    var sourceQuery by remember { mutableStateOf("") }
    var folderQuery by remember { mutableStateOf("") }
    val sourceListState = rememberLazyListState()
    val folderListState = rememberLazyListState()
    val activeQuery = if (browsingSources) sourceQuery else folderQuery
    val matchingSources = sources.filter { labelForSource(it).contains(sourceQuery.trim(), ignoreCase = true) }
    val expansion = remember { mutableStateMapOf<String, Boolean>() }
    val rows = visibleFolders(
        entries = activeTargets,
        keyOf = { activeSource.key + ":" + it.target },
        address = { it.address },
        isSelected = { it.target == selectedTarget.value },
        expansion = expansion,
        query = folderQuery,
    )
    LaunchedEffect(browsingSources, activeQuery, activeSourceKey.value) {
        (if (browsingSources) sourceListState else folderListState).scrollToItem(0)
    }
    val callerDensity = LocalDensity.current
    val callerDirection = LocalLayoutDirection.current
    MonicaModalBottomSheet(
        onDismissRequest = { pendingConfirmation.value = null; onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        fun browseSources(showSources: Boolean) {
            if (browsingSources == showSources) return
            focusManager.clearFocus()
            keyboard?.hide()
            browsingSources = showSources
        }
        CompositionLocalProvider(LocalDensity provides callerDensity, LocalLayoutDirection provides callerDirection) {
            StoragePickerBrowserBackHandler(enabled = browsingSources) { browseSources(false) }
            Column(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.90f)
                    .navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (selectedAction.value == UnifiedMoveAction.COPY) {
                        stringResource(R.string.copy)
                    } else stringResource(R.string.move_to_category),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (allowCopy) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (allowMove) {
                            StoragePickerModeButton(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.move),
                                selected = selectedAction.value == UnifiedMoveAction.MOVE,
                                enabled = true, position = 0, lastIndex = 1,
                                onClick = {
                                    pendingConfirmation.value = null
                                    selectedAction.value = UnifiedMoveAction.MOVE
                                }
                            )
                        }
                        StoragePickerModeButton(
                            modifier = Modifier.weight(1f).testTag("transfer_action_copy"),
                            label = stringResource(R.string.copy),
                            selected = selectedAction.value == UnifiedMoveAction.COPY,
                            enabled = true, position = if (allowMove) 1 else 0, lastIndex = if (allowMove) 1 else 0,
                            onClick = {
                                pendingConfirmation.value = null
                                selectedAction.value = UnifiedMoveAction.COPY
                            }
                        )
                    }
                }
                StoragePickerBrowserContent(
                    browsingSources = browsingSources,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    header = { revealProgress ->
                        if (sources.isNotEmpty()) {
                            StoragePickerBrowserBar(
                                sourceLabel = labelForSource(activeSource),
                                sourceIcon = activeSource.icon,
                                browsingSources = browsingSources,
                                revealProgress = revealProgress,
                                onBrowseSources = ::browseSources,
                                query = activeQuery,
                                onQueryChange = { if (browsingSources) sourceQuery = it else folderQuery = it },
                            )
                        }
                    },
                ) { showSources ->
                    LazyColumn(
                        state = if (showSources) sourceListState else folderListState,
                        modifier = Modifier.fillMaxSize().testTag("storage_picker_list"),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (showSources) {
                            item(key = "databases_title") {
                                StoragePickerSectionTitle(stringResource(R.string.category_selection_menu_databases))
                            }
                            if (matchingSources.isEmpty()) item(key = "no_sources") {
                                Text(stringResource(R.string.no_results), modifier = Modifier.padding(16.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            itemsIndexed(matchingSources, key = { _, source -> "source:${source.key}" }) { index, source ->
                                StoragePickerRow(
                                    selected = source.key == activeSourceKey.value,
                                    onClick = {
                                        if (!browsingSources) return@StoragePickerRow
                                        hasManualSourceSelection.value = true
                                        activeSourceKey.value = source.key
                                        selectedTarget.value = null
                                        selectedTargetLabel.value = null
                                        stageRootTargetForSource(source)
                                        folderQuery = ""
                                        browseSources(false)
                                    },
                                    label = labelForSource(source), icon = source.icon,
                                    supportingText = supportingLabelForSource(source),
                                    position = index, lastIndex = matchingSources.lastIndex
                                )
                            }
                        } else {
                            item(key = "folders_title") {
                                StoragePickerSectionTitle(stringResource(R.string.category_selection_menu_folders))
                            }
                            if (rows.isEmpty()) {
                                item(key = "empty") {
                                    Text(if (folderQuery.isNotBlank()) stringResource(R.string.no_results) else categoryNoneLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp))
                                }
                            } else {
                                folderTree(rows, folderQuery.isNotBlank()) { entry, first, last, rowModifier ->
                                    val target = entry.item
                                    FolderTreeRow(entry, first, last, rowModifier,
                                        icon = target.icon,
                                        databaseId = (activeSource as? MovePickerSource.KeePassDatabase)?.database?.id,
                                        selected = selectedTarget.value == target.target,
                                        onClick = {
                                            if (browsingSources) return@FolderTreeRow
                                            if (activeSource is MovePickerSource.KeePassDatabase) {
                                                selectKeePassTarget(
                                                    database = activeSource.database,
                                                    target = target.target,
                                                    label = target.label
                                                )
                                            } else {
                                                stageTarget(target.target, target.label)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.legacy_ui_target_label,
                            selectedTargetLabel.value ?: stringResource(R.string.legacy_ui_choose_folder)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Button(
                        onClick = hapticClick(::confirmSelectedTarget),
                        enabled = selectedTarget.value in availableTargets,
                        modifier = Modifier.testTag("transfer_confirm").fillMaxWidth().heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("$confirmLabel$actionLabel")
                    }
                }
            }
        }
    }
}

private data class KeePassUnavailableMoveState(
    val databaseName: String,
    val reason: KeePassOperationBlockReason
)

private fun splitPathSegments(path: String): List<String> {
    return path
        .split('/')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map(::decodePathSegmentForDisplay)
}

private fun decodePathSegmentForDisplay(segment: String): String {
    val decoded = runCatching { Uri.decode(segment).trim() }
        .getOrNull()
        .orEmpty()
    return decoded.ifBlank { segment }
}

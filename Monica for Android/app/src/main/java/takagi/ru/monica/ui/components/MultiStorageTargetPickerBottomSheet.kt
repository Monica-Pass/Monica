package takagi.ru.monica.ui.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import kotlin.math.roundToInt
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion

import takagi.ru.monica.bitwarden.rememberBitwardenVaultRemarks
import takagi.ru.monica.bitwarden.displayLabel
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.KeePassOperationBlockReason
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.LocalMdbxDatabase
import takagi.ru.monica.data.MdbxTigaMode
import takagi.ru.monica.data.isUsable
import takagi.ru.monica.data.isMonicaLocalCategory
import takagi.ru.monica.data.writeOperationAvailability
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.data.model.normalizedStorageTargets
import takagi.ru.monica.data.model.withStorageTargetSelected
import takagi.ru.monica.data.model.withoutStorageTarget
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.buildLocalCategoryPathOptions
import takagi.ru.monica.R
import kotlinx.coroutines.flow.first
import takagi.ru.monica.ui.haptic.hapticClick

private enum class StoragePickerSelectionMode {
    SINGLE,
    MULTI
}

private sealed interface StoragePickerSource {
    val key: String
    val icon: ImageVector

    data object MonicaLocal : StoragePickerSource {
        override val key: String = "monica"
        override val icon: ImageVector = Icons.Default.Shield
    }

    data class KeePassDatabase(val database: LocalKeePassDatabase) : StoragePickerSource {
        override val key: String = "keepass:${database.id}"
        override val icon: ImageVector = Icons.Default.Key
    }

    data class MdbxDatabase(val database: LocalMdbxDatabase) : StoragePickerSource {
        override val key: String = "mdbx:${database.id}"
        override val icon: ImageVector = Icons.Default.Storage
    }

    data class BitwardenVaultSource(val vault: BitwardenVault) : StoragePickerSource {
        override val key: String = "bitwarden:${vault.id}"
        override val icon: ImageVector = Icons.Default.Cloud
    }
}

private data class StorageTargetChip(
    val target: StorageTarget,
    val address: FolderAddress,
    val icon: ImageVector,
    val sourceKey: String,
)

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun MultiStorageTargetPickerBottomSheet(
    visible: Boolean,
    selectedTargets: List<StorageTarget>,
    lockedTargetKeys: Set<String>,
    categories: List<Category>,
    keepassDatabases: List<LocalKeePassDatabase>,
    mdbxDatabases: List<LocalMdbxDatabase> = emptyList(),
    bitwardenVaults: List<BitwardenVault>,
    getBitwardenFolders: (Long) -> Flow<List<BitwardenFolder>>,
    getKeePassGroups: (Long) -> Flow<List<KeePassGroupInfo>>,
    getMdbxFolders: (Long) -> Flow<List<MdbxStoredFolderEntry>> = { flowOf(emptyList()) },
    onDismiss: () -> Unit,
    onSelectedTargetsChange: (List<StorageTarget>) -> Unit,
    onTargetClicked: ((StorageTarget) -> Unit)? = null,
    forceMultiSelectionMode: Boolean = false,
    showSelectionModeToggle: Boolean = true,
    showBitwardenFolderTargets: Boolean = true,
    confirmButtonText: String? = null,
    onConfirmSelection: ((List<StorageTarget>) -> Unit)? = null,
    showMonicaLocal: Boolean = true,
) {
    if (!visible) return
    val vaultRemarks = rememberBitwardenVaultRemarks()

    val sources = remember(vaultRemarks, keepassDatabases, mdbxDatabases, bitwardenVaults, showMonicaLocal) {
        buildList {
            if (showMonicaLocal) add(StoragePickerSource.MonicaLocal)
            keepassDatabases.forEach { add(StoragePickerSource.KeePassDatabase(it)) }
            mdbxDatabases.filter { it.isUsable && it.tigaModeEnum != MdbxTigaMode.GLITTER &&
                !takagi.ru.monica.repository.MdbxClientModePolicy.isEnvelope(it.encryptedPassword) }
                .forEach { add(StoragePickerSource.MdbxDatabase(it)) }
            bitwardenVaults.forEach { add(StoragePickerSource.BitwardenVaultSource(it)) }
        }
    }
    if (sources.isEmpty()) return
    val monicaOnlyLabel = stringResource(R.string.vault_monica_only)
    val categoryNoneLabel = stringResource(R.string.category_none)
    val bitwardenRootLabel = stringResource(R.string.folder_no_folder_root)
    val keepassRootLabel = stringResource(R.string.storage_picker_keepass_root)
    val keepassUnavailableFormat = stringResource(R.string.keepass_connection_status_unavailable_format)
    val keepassMissingLabel = stringResource(R.string.keepass_connection_status_missing)
    val keepassNeedsRefreshLabel = stringResource(R.string.keepass_connection_status_needs_refresh)
    val keepassSyncingLabel = stringResource(R.string.keepass_connection_status_syncing)
    val keepassConflictLabel = stringResource(R.string.keepass_connection_status_conflict)
    val keepassFailedLabel = stringResource(R.string.keepass_connection_status_failed)
    val selectedKeys = selectedTargets.map(StorageTarget::stableKey).toSet()
    val selectedSourceKeys = remember(selectedTargets) {
        selectedTargets.map { it.toSourceKey() }.toSet()
    }
    val bitwardenFoldersByVault = mutableMapOf<Long, List<BitwardenFolder>>()
    bitwardenVaults.forEach { vault ->
        val folders by getBitwardenFolders(vault.id).collectAsState(initial = emptyList())
        bitwardenFoldersByVault[vault.id] = folders
    }
    val keepassGroupsByDatabase = mutableMapOf<Long, List<KeePassGroupInfo>>()
    keepassDatabases.forEach { database ->
        val groups by getKeePassGroups(database.id).collectAsState(initial = emptyList())
        keepassGroupsByDatabase[database.id] = groups
    }
    val mdbxFoldersByDatabase = mutableMapOf<Long, List<MdbxStoredFolderEntry>>()
    mdbxDatabases.filter { it.isUsable && it.tigaModeEnum != MdbxTigaMode.GLITTER &&
        !takagi.ru.monica.repository.MdbxClientModePolicy.isEnvelope(it.encryptedPassword) }.forEach { database ->
        val folders by getMdbxFolders(database.id).collectAsState(initial = emptyList())
        mdbxFoldersByDatabase[database.id] = folders
    }
    val primaryTarget = selectedTargets.firstOrNull() ?: StorageTarget.MonicaLocal(null)
    val primarySourceKey = primaryTarget.toSourceKey().takeIf { key -> sources.any { it.key == key } }
        ?: sources.first().key
    // Existing targets are protected only while editing in multi-select mode.
    // Single-select is the explicit "move" workflow and replaces the target.
    val singleModeAllowed = true
    var selectionMode by remember(visible, forceMultiSelectionMode, singleModeAllowed) {
        mutableStateOf(
            if (forceMultiSelectionMode) {
                StoragePickerSelectionMode.MULTI
            } else if (!singleModeAllowed) {
                StoragePickerSelectionMode.MULTI
            } else if (selectedTargets.size > 1) {
                StoragePickerSelectionMode.MULTI
            } else {
                StoragePickerSelectionMode.SINGLE
            }
        )
    }
    var singleSourceKey by remember(visible, primarySourceKey) { mutableStateOf(primarySourceKey) }
    val activeSourceKeys = remember(visible, selectedTargets) {
        mutableStateListOf<String>().apply {
            addAll(selectedSourceKeys)
        }
    }

    fun rootTargetForSource(source: StoragePickerSource): StorageTarget {
        return when (source) {
            StoragePickerSource.MonicaLocal -> StorageTarget.MonicaLocal(null)
            is StoragePickerSource.KeePassDatabase -> StorageTarget.KeePass(source.database.id, null)
            is StoragePickerSource.MdbxDatabase -> StorageTarget.Mdbx(source.database.id)
            is StoragePickerSource.BitwardenVaultSource -> StorageTarget.Bitwarden(source.vault.id, null)
        }
    }

    fun labelForSource(source: StoragePickerSource): String {
        return when (source) {
            StoragePickerSource.MonicaLocal -> monicaOnlyLabel
            is StoragePickerSource.KeePassDatabase -> {
                val availability = source.database.writeOperationAvailability()
                if (availability.canOperate) {
                    source.database.name
                } else {
                    val reason = when (availability.reason) {
                        KeePassOperationBlockReason.MISSING_DATABASE -> keepassMissingLabel
                        KeePassOperationBlockReason.NEEDS_REFRESH -> keepassNeedsRefreshLabel
                        KeePassOperationBlockReason.SYNCING -> keepassSyncingLabel
                        KeePassOperationBlockReason.CONFLICT -> keepassConflictLabel
                        KeePassOperationBlockReason.FAILED -> keepassFailedLabel
                        null -> keepassNeedsRefreshLabel
                    }
                    "${source.database.name} · ${keepassUnavailableFormat.format(reason)}"
                }
            }
            is StoragePickerSource.MdbxDatabase -> source.database.name
            is StoragePickerSource.BitwardenVaultSource -> source.vault.displayLabel(vaultRemarks)
        }
    }

    fun statusDotColorForSource(source: StoragePickerSource): Color? {
        return when (source) {
            StoragePickerSource.MonicaLocal -> null
            is StoragePickerSource.KeePassDatabase -> {
                if (source.database.writeOperationAvailability().canOperate) StorageHealthyGreen else null
            }
            is StoragePickerSource.MdbxDatabase -> StorageHealthyGreen
            is StoragePickerSource.BitwardenVaultSource -> {
                if (source.vault.hasHealthyConnection()) StorageHealthyGreen else null
            }
        }
    }

    fun sourceByKey(key: String): StoragePickerSource {
        return sources.firstOrNull { it.key == key } ?: sources.first()
    }

    fun buildTargetsForSource(source: StoragePickerSource): List<StorageTargetChip> {
        return when (source) {
            StoragePickerSource.MonicaLocal -> buildList {
                add(
                    StorageTargetChip(
                        target = StorageTarget.MonicaLocal(null),
                        address = FolderAddress(categoryNoneLabel),
                        icon = Icons.Default.FolderOff,
                        sourceKey = source.key
                    )
                )
                buildLocalCategoryPathOptions(
                    categories.filter(Category::isMonicaLocalCategory),
                    includeVirtualParents = false
                ).forEach { option ->
                    val category = option.category ?: return@forEach
                    add(
                        StorageTargetChip(
                            target = StorageTarget.MonicaLocal(category.id),
                            address = pathAddress(option.path),
                            icon = Icons.Default.Folder,
                            sourceKey = source.key
                        )
                    )
                }
            }

            is StoragePickerSource.KeePassDatabase -> buildList {
                add(
                    StorageTargetChip(
                        target = StorageTarget.KeePass(source.database.id, null),
                        address = FolderAddress(keepassRootLabel),
                        icon = Icons.Default.FolderOff,
                        sourceKey = source.key
                    )
                )
                keepassAddresses(keepassGroupsByDatabase[source.database.id].orEmpty()).forEach { address ->
                    add(
                        StorageTargetChip(
                            target = StorageTarget.KeePass(source.database.id, requireNotNull(address.group).path),
                            address = address,
                            icon = Icons.Default.Folder,
                            sourceKey = source.key
                        )
                    )
                }
            }

            is StoragePickerSource.MdbxDatabase -> buildList {
                add(
                    StorageTargetChip(
                        target = StorageTarget.Mdbx(source.database.id),
                        address = FolderAddress(categoryNoneLabel),
                        icon = Icons.Default.FolderOff,
                        sourceKey = source.key
                    )
                )
                mdbxAddresses(mdbxFoldersByDatabase[source.database.id].orEmpty()).forEach { (id, address) ->
                    add(
                        StorageTargetChip(
                            target = StorageTarget.Mdbx(source.database.id, id),
                            address = address,
                            icon = Icons.Default.Folder,
                            sourceKey = source.key
                        )
                    )
                }
            }

            is StoragePickerSource.BitwardenVaultSource -> buildList {
                add(
                    StorageTargetChip(
                        target = StorageTarget.Bitwarden(source.vault.id, null),
                        address = FolderAddress(bitwardenRootLabel),
                        icon = Icons.Default.FolderOff,
                        sourceKey = source.key
                    )
                )
                if (showBitwardenFolderTargets) {
                    bitwardenFoldersByVault[source.vault.id].orEmpty().forEach { folder ->
                        add(
                            StorageTargetChip(
                                target = StorageTarget.Bitwarden(source.vault.id, folder.bitwardenFolderId),
                                address = pathAddress(folder.name),
                                icon = Icons.Default.Folder,
                                sourceKey = source.key
                            )
                        )
                    }
                }
            }
        }
    }

    fun updateSingleSource(sourceKey: String) {
        if (!singleModeAllowed) return
        singleSourceKey = sourceKey
        val source = sourceByKey(sourceKey)
        onSelectedTargetsChange(listOf(rootTargetForSource(source)))
    }

    fun toggleMultiSource(sourceKey: String) {
        val source = sourceByKey(sourceKey)
        val rootTarget = rootTargetForSource(source)
        if (sourceKey in activeSourceKeys) {
            if (selectedTargets.any { it.toSourceKey() == sourceKey && it.stableKey in lockedTargetKeys }) {
                return
            }
            activeSourceKeys.remove(sourceKey)
            onSelectedTargetsChange(
                selectedTargets
                    .filterNot { it.toSourceKey() == sourceKey }
                    .normalizedStorageTargets()
            )
        } else {
            activeSourceKeys.add(sourceKey)
            onSelectedTargetsChange(
                selectedTargets.withStorageTargetSelected(rootTarget)
            )
        }
    }

    fun updateSelectionMode(newMode: StoragePickerSelectionMode) {
        if (forceMultiSelectionMode) return
        if (selectionMode == newMode) return
        if (newMode == StoragePickerSelectionMode.SINGLE && !singleModeAllowed) return
        selectionMode = newMode
        if (newMode == StoragePickerSelectionMode.SINGLE) {
            val retained = selectedTargets.firstOrNull { target -> sources.any { it.key == target.toSourceKey() } }
                ?: rootTargetForSource(sourceByKey(primarySourceKey))
            singleSourceKey = retained.toSourceKey()
            onSelectedTargetsChange(listOf(retained))
        } else {
            activeSourceKeys.clear()
            activeSourceKeys.addAll(selectedSourceKeys)
        }
    }

    val folderTargets = remember(
        vaultRemarks,
        selectionMode,
        singleSourceKey,
        activeSourceKeys.toList(),
        categories,
        keepassDatabases,
        mdbxDatabases,
        bitwardenVaults,
        showBitwardenFolderTargets,
        bitwardenFoldersByVault,
        keepassGroupsByDatabase,
        mdbxFoldersByDatabase
    ) {
        if (selectionMode == StoragePickerSelectionMode.SINGLE) {
            buildTargetsForSource(sourceByKey(singleSourceKey))
        } else emptyList()
    }
    val groupedFolderTargets = remember(
        selectionMode,
        vaultRemarks,
        sources,
        activeSourceKeys.toList(),
        categories,
        keepassDatabases,
        mdbxDatabases,
        bitwardenVaults,
        showBitwardenFolderTargets,
        bitwardenFoldersByVault,
        keepassGroupsByDatabase,
        mdbxFoldersByDatabase
    ) {
        if (selectionMode == StoragePickerSelectionMode.SINGLE) return@remember emptyMap()
        val activeSourceKeySet = activeSourceKeys.toSet()
        sources
            .filter { it.key in activeSourceKeySet }
            .associateWith(::buildTargetsForSource)
    }

    var browsingSources by remember(visible) { mutableStateOf(false) }
    var sourceQuery by remember(visible) { mutableStateOf("") }
    var folderQuery by remember(visible) { mutableStateOf("") }
    val sourceListState = rememberLazyListState()
    val folderListState = rememberLazyListState()
    val activeQuery = if (browsingSources) sourceQuery else folderQuery
    val activeSingleSourceKey = if (selectionMode == StoragePickerSelectionMode.SINGLE) singleSourceKey else null
    LaunchedEffect(browsingSources, activeQuery, activeSingleSourceKey) {
        if (browsingSources) sourceListState.scrollToItem(0)
        else folderListState.requestScrollToItem(0)
    }
    val activeSources = sources.filter { it.key in activeSourceKeys }
    val browserSourceLabel = if (selectionMode == StoragePickerSelectionMode.SINGLE) {
        labelForSource(sourceByKey(singleSourceKey))
    } else if (activeSources.size == 1) {
        labelForSource(activeSources.first())
    } else {
        stringResource(R.string.selected_items, activeSources.size)
    }
    val browserSourceIcon = if (selectionMode == StoragePickerSelectionMode.SINGLE) {
        sourceByKey(singleSourceKey).icon
    } else if (activeSources.size == 1) {
        activeSources.first().icon
    } else {
        Icons.Default.Storage
    }
    val normalizedSourceQuery = sourceQuery.trim()
    val filteredSources = if (normalizedSourceQuery.isEmpty()) {
        sources
    } else {
        sources.filter { labelForSource(it).contains(normalizedSourceQuery, ignoreCase = true) }
    }
    val expansion = remember { mutableStateMapOf<String, Boolean>() }
    val initiallySelected = remember { selectedKeys }
    val searching = folderQuery.isNotBlank()
    fun rowsFor(chips: List<StorageTargetChip>) = visibleFolders(
        entries = chips,
        keyOf = { it.target.stableKey },
        address = { it.address },
        isSelected = { it.target.stableKey in selectedKeys },
        expansion = expansion,
        query = folderQuery,
    )
    val singleRows = if (selectionMode == StoragePickerSelectionMode.SINGLE) rowsFor(folderTargets) else emptyList()
    val groups = if (selectionMode == StoragePickerSelectionMode.MULTI) {
        groupedFolderTargets.mapValues { rowsFor(it.value) }.filterValues { it.isNotEmpty() }
    } else emptyMap()
    val initialIndex = singleRows.indexOfFirst { it.item.target.stableKey in initiallySelected }
    var located by remember { mutableStateOf(false) }
    val callerDensity = LocalDensity.current
    val callerDirection = LocalLayoutDirection.current
    MonicaModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        fun browseSources(showSources: Boolean) {
            if (browsingSources == showSources) return
            focusManager.clearFocus()
            keyboard?.hide()
            browsingSources = showSources
        }
        StoragePickerBrowserBackHandler(enabled = browsingSources) { browseSources(false) }
        CompositionLocalProvider(LocalDensity provides callerDensity, LocalLayoutDirection provides callerDirection) {
            Column(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.90f)
                    .navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.vault_select_storage),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (showSelectionModeToggle && !forceMultiSelectionMode) {
                    StoragePickerModeToggleGroup(selectionMode, singleModeAllowed, ::updateSelectionMode)
                }
                StoragePickerBrowserContent(
                    browsingSources = browsingSources,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    header = { revealProgress ->
                        StoragePickerBrowserBar(
                            sourceLabel = browserSourceLabel,
                            sourceIcon = browserSourceIcon,
                            browsingSources = browsingSources,
                            revealProgress = revealProgress,
                            onBrowseSources = ::browseSources,
                            query = activeQuery,
                            onQueryChange = { newQuery ->
                                if (browsingSources) sourceQuery = newQuery else folderQuery = newQuery
                            },
                        )
                    },
                ) { showSources ->
                    val changeFolderSelection: (List<StorageTarget>) -> Unit = {
                        if (!browsingSources) onSelectedTargetsChange(it)
                    }
                    val selectFolder: ((StorageTarget) -> Unit)? = onTargetClicked?.let { onClick ->
                        { target -> if (!browsingSources) onClick(target) }
                    }
                    if (!showSources && !browsingSources && !located && initialIndex >= 0 && activeQuery.isEmpty()) {
                        LaunchedEffect(initialIndex) {
                            val headers = if (lockedTargetKeys.isEmpty()) 1 else 2
                            val target = headers + initialIndex
                            androidx.compose.runtime.snapshotFlow { folderListState.layoutInfo.totalItemsCount }
                                .first { it > target }
                            if (initialIndex >= 4 && singleRows[initialIndex].rails.isNotEmpty()) {
                                androidx.compose.runtime.withFrameNanos { }
                                folderListState.scrollToItem((target - 3).coerceAtLeast(headers))
                            }
                            located = true
                        }
                    }
                    LazyColumn(
                        state = if (showSources) sourceListState else folderListState,
                        modifier = Modifier.fillMaxSize().testTag("storage_picker_list"),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (lockedTargetKeys.isNotEmpty()) {
                            item(key = "edit_hint") {
                                Text(
                                    text = stringResource(if (selectionMode == StoragePickerSelectionMode.SINGLE) {
                                        R.string.storage_picker_edit_single_move_hint
                                    } else R.string.storage_picker_edit_multi_copy_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                )
                            }
                        }
                        if (showSources) {
                            item(key = "databases_title") {
                                StoragePickerSectionTitle(stringResource(R.string.category_selection_menu_databases))
                            }
                            if (filteredSources.isEmpty()) {
                                item(key = "sources_empty") {
                                    Text(
                                        text = stringResource(R.string.no_results),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 16.dp)
                                    )
                                }
                            } else {
                                itemsIndexed(filteredSources, key = { _, source -> "source:${source.key}" }) { index, source ->
                                    val selected = if (selectionMode == StoragePickerSelectionMode.SINGLE) {
                                        source.key == singleSourceKey
                                    } else source.key in activeSourceKeys
                                    StoragePickerRow(
                                        selected = selected,
                                        onClick = {
                                            if (!browsingSources) return@StoragePickerRow
                                            if (selectionMode == StoragePickerSelectionMode.SINGLE) {
                                                updateSingleSource(source.key)
                                                folderQuery = ""
                                                browseSources(false)
                                            } else {
                                                toggleMultiSource(source.key)
                                            }
                                        },
                                        label = labelForSource(source), icon = source.icon,
                                        statusDotColor = statusDotColorForSource(source),
                                        multiSelect = selectionMode == StoragePickerSelectionMode.MULTI,
                                        position = index, lastIndex = filteredSources.lastIndex,
                                    )
                                }
                            }
                        } else {
                            item(key = "folders_title") {
                                StoragePickerSectionTitle(stringResource(R.string.category_selection_menu_folders))
                            }
                            if (selectionMode == StoragePickerSelectionMode.SINGLE) {
                                if (singleRows.isEmpty()) {
                                    item(key = "folders_empty") {
                                        Text(
                                            text = stringResource(R.string.no_results),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 16.dp)
                                        )
                                    }
                                } else {
                                    folderTree(singleRows, searching) { entry, first, last, rowModifier ->
                                        val chip = entry.item
                                        FolderTargetRow(
                                            chip = chip, selectedTargets = selectedTargets, selectedKeys = selectedKeys,
                                            targetLocked = chip.target.stableKey in lockedTargetKeys,
                                            sourceHasLockedTarget = selectedTargets.any {
                                                it.toSourceKey() == chip.sourceKey && it.stableKey in lockedTargetKeys
                                            },
                                            singleMode = true, onSelectedTargetsChange = changeFolderSelection,
                                            onTargetClicked = selectFolder, entry = entry, first = first, last = last, modifier = rowModifier
                                        )
                                    }
                                }
                            } else {
                                if (groups.isEmpty()) {
                                    item(key = "folders_empty") {
                                        Text(
                                            text = stringResource(R.string.no_results),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 16.dp)
                                        )
                                    }
                                } else {
                                    groups.forEach { (source, chips) ->
                                        item(key = "group:${source.key}") {
                                            StoragePickerSectionTitle(labelForSource(source), source.icon)
                                        }
                                        folderTree(chips, searching) { entry, first, last, rowModifier ->
                                            val chip = entry.item
                                            FolderTargetRow(
                                                chip = chip, selectedTargets = selectedTargets, selectedKeys = selectedKeys,
                                                targetLocked = chip.target.stableKey in lockedTargetKeys,
                                                sourceHasLockedTarget = selectedTargets.any {
                                                    it.toSourceKey() == chip.sourceKey && it.stableKey in lockedTargetKeys
                                                },
                                                singleMode = false, onSelectedTargetsChange = changeFolderSelection,
                                                onTargetClicked = selectFolder, entry = entry, first = first, last = last, modifier = rowModifier
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (onConfirmSelection != null) {
                    Button(
                        onClick = hapticClick { onConfirmSelection.invoke(selectedTargets) },
                        enabled = selectedTargets.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("storage_picker_confirm")
                    ) {
                        Text(confirmButtonText ?: stringResource(R.string.confirm))
                    }
                }
            }
        }
    }
}

// Match the Bitwarden vault card's spatial spring, including its stop threshold.
private val StorageBrowserRevealSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 410f,
    visibilityThreshold = 0.001f,
)

@Composable
internal fun StoragePickerBrowserContent(
    browsingSources: Boolean,
    modifier: Modifier,
    header: @Composable (revealProgress: () -> Float) -> Unit,
    content: @Composable (Boolean) -> Unit,
) {
    // Local expansion follows the user preference, not the shared-transition safeguard.
    val animate = localExpressiveMotionEnabled()
    val visibility = remember(animate) { MutableTransitionState(browsingSources) }
    visibility.targetState = browsingSources
    val transition = rememberTransition(visibility, label = "storagePickerBrowser")
    val progress = transition.animateFloat(
        transitionSpec = { if (animate) StorageBrowserRevealSpec else snap() },
        label = "storagePickerRevealHeight",
    ) { open -> if (open) 1f else 0f }
    val moving = animate && !visibility.isIdle
    val showFolders = !browsingSources || moving
    val showDatabases = browsingSources || moving
    val fraction: () -> Float = {
        if (animate) progress.value.coerceIn(0f, 1f) else if (browsingSources) 1f else 0f
    }
    HighRefreshDuringMotion(active = moving, enabled = animate)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        header(fraction)
        Layout(
            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
            content = {
                val outgoing = Modifier.storagePickerOutgoingPage()
                if (showFolders) {
                    Box(Modifier.fillMaxSize().testTag("storage_picker_folder_viewport")
                        .then(if (browsingSources) outgoing else Modifier)) { content(false) }
                }
                if (showDatabases) {
                    Layout(
                        modifier = Modifier.fillMaxWidth()
                            .testTag("storage_picker_database_viewport").clipToBounds()
                            .then(if (!browsingSources) outgoing else Modifier),
                        content = { content(true) },
                    ) { measurables, constraints ->
                        // Keep list measurement stable; only its clipped viewport grows.
                        val pane = measurables.single().measure(constraints)
                        val height = (pane.height * fraction()).roundToInt()
                        layout(pane.width, height) { pane.placeRelative(0, 0) }
                    }
                }
            },
        ) { measurables, constraints ->
            val paneConstraints = constraints.copy(minHeight = 0)
            val folders = if (showFolders) measurables.first().measure(paneConstraints) else null
            val databases = if (showDatabases) measurables.last().measure(paneConstraints) else null
            layout(constraints.maxWidth, constraints.maxHeight) {
                folders?.placeRelative(0, databases?.height ?: 0)
                databases?.placeRelative(0, 0)
            }
        }
    }
}

/** The exiting list is visible for the transition only; it cannot be operated. */
private fun Modifier.storagePickerOutgoingPage(): Modifier =
    clearAndSetSemantics { hideFromAccessibility() }
        .focusProperties { canFocus = false }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StoragePickerModeToggleGroup(
    selectionMode: StoragePickerSelectionMode,
    singleEnabled: Boolean,
    onModeSelected: (StoragePickerSelectionMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        StoragePickerModeButton(
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.single_select),
            selected = selectionMode == StoragePickerSelectionMode.SINGLE,
            enabled = singleEnabled,
            position = 0,
            lastIndex = 1,
            onClick = { onModeSelected(StoragePickerSelectionMode.SINGLE) }
        )
        StoragePickerModeButton(
            modifier = Modifier.weight(1f),
            label = stringResource(R.string.multi_select),
            selected = selectionMode == StoragePickerSelectionMode.MULTI,
            enabled = true,
            position = 1,
            lastIndex = 1,
            onClick = { onModeSelected(StoragePickerSelectionMode.MULTI) }
        )
    }
}

@Composable
private fun FolderTargetRow(
    chip: StorageTargetChip,
    selectedTargets: List<StorageTarget>,
    selectedKeys: Set<String>,
    targetLocked: Boolean,
    sourceHasLockedTarget: Boolean,
    singleMode: Boolean,
    onSelectedTargetsChange: (List<StorageTarget>) -> Unit,
    onTargetClicked: ((StorageTarget) -> Unit)?,
    entry: TreeEntry<StorageTargetChip>, first: Boolean, last: Boolean, modifier: Modifier,
) {
    val targetKey = chip.target.stableKey
    val selected = if (singleMode) {
        selectedTargets.firstOrNull()?.stableKey == targetKey
    } else {
        targetKey in selectedKeys
    }

    FolderTreeRow(
        entry, first, last, modifier, selected = selected,
        enabled = singleMode || !(targetLocked || (!selected && sourceHasLockedTarget)),
        onClick = {
            if (singleMode) {
                onSelectedTargetsChange(listOf(chip.target))
                onTargetClicked?.invoke(chip.target)
            } else {
                val updatedTargets = if (selected) {
                    if (targetLocked) {
                        selectedTargets
                    } else {
                        selectedTargets.withoutStorageTarget(chip.target)
                    }
                } else if (sourceHasLockedTarget) {
                    selectedTargets
                } else {
                    selectedTargets.withStorageTargetSelected(chip.target)
                }
                onSelectedTargetsChange(updatedTargets)
                if (!selected) {
                    onTargetClicked?.invoke(chip.target)
                }
            }
        },
        icon = chip.icon,
        databaseId = (chip.target as? StorageTarget.KeePass)?.databaseId,
        multiSelect = !singleMode,
    )
}

private fun StorageTarget.toSourceKey(): String {
    return when (this) {
        is StorageTarget.MonicaLocal -> "monica"
        is StorageTarget.KeePass -> "keepass:$databaseId"
        is StorageTarget.Mdbx -> "mdbx:$databaseId"
        is StorageTarget.Bitwarden -> "bitwarden:$vaultId"
    }
}

private val StorageHealthyGreen = Color(0xFF22C55E)

private fun BitwardenVault.hasHealthyConnection(): Boolean {
    return isConnected && !encryptedRefreshToken.isNullOrBlank()
}

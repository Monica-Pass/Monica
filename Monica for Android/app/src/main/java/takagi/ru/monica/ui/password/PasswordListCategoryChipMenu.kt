package takagi.ru.monica.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import takagi.ru.monica.repository.ExternalFolderTarget
import androidx.compose.runtime.*
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.ui.graphics.luminance
import takagi.ru.monica.ui.category.externalFolder
import takagi.ru.monica.ui.category.ManagedExternalFolderActions
import takagi.ru.monica.ui.password.stableSoftTone
import takagi.ru.monica.ui.password.design.*
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.data.PasswordListTopModule
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.ui.components.rememberUnifiedCategoryFilterChipMenuWidth
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.viewmodel.CategoryFilter

@Composable
internal fun PasswordListCategoryChipMenu(
    currentFilter: CategoryFilter,
    keepassDatabases: List<takagi.ru.monica.data.LocalKeePassDatabase>,
    mdbxDatabases: List<takagi.ru.monica.data.LocalMdbxDatabase>,
    bitwardenVaults: List<takagi.ru.monica.data.bitwarden.BitwardenVault>,
    configuredQuickFilterItems: List<takagi.ru.monica.data.PasswordListQuickFilterItem>,
    quickFilterFavorite: Boolean,
    onQuickFilterFavoriteChange: (Boolean) -> Unit,
    quickFilter2fa: Boolean,
    onQuickFilter2faChange: (Boolean) -> Unit,
    quickFilterNotes: Boolean,
    onQuickFilterNotesChange: (Boolean) -> Unit,
    quickFilterPasskey: Boolean,
    onQuickFilterPasskeyChange: (Boolean) -> Unit,
    quickFilterBoundNote: Boolean,
    onQuickFilterBoundNoteChange: (Boolean) -> Unit,
    quickFilterAttachments: Boolean,
    onQuickFilterAttachmentsChange: (Boolean) -> Unit,
    quickFilterUncategorized: Boolean,
    onQuickFilterUncategorizedChange: (Boolean) -> Unit,
    quickFilterLocalOnly: Boolean,
    onQuickFilterLocalOnlyChange: (Boolean) -> Unit,
    quickFilterManualStackOnly: Boolean,
    onQuickFilterManualStackOnlyChange: (Boolean) -> Unit,
    quickFilterNeverStack: Boolean,
    onQuickFilterNeverStackChange: (Boolean) -> Unit,
    quickFilterUnstacked: Boolean,
    onQuickFilterUnstackedChange: (Boolean) -> Unit,
    aggregateSelectedTypes: Set<PasswordPageContentType>,
    aggregateVisibleTypes: List<PasswordPageContentType>,
    onToggleAggregateType: (PasswordPageContentType) -> Unit,
    quickFolderShortcuts: List<PasswordQuickFolderShortcut>,
    topModulesOrder: List<PasswordListTopModule>,
    onTopModulesOrderChange: (List<PasswordListTopModule>) -> Unit,
    onQuickFilterItemsOrderChange: (List<takagi.ru.monica.data.PasswordListQuickFilterItem>) -> Unit,
    launchAnchorBounds: Rect?,
    onDismiss: () -> Unit,
    onSelectFilter: (CategoryFilter) -> Unit,
    categories: List<Category> = emptyList(),
    onCreateCategory: (() -> Unit)? = null,
    onMoveCategory: ((Category, Long?) -> Unit)? = null,
    onMoveCategoryToStorageTarget: ((Category, StorageTarget) -> Unit)? = null,
    onTransferCategory: ((Category, UnifiedMoveCategoryTarget, UnifiedMoveAction) -> Unit)? = null,
    getBitwardenFolders: (Long) -> Flow<List<BitwardenFolder>> = { flowOf(emptyList()) },
    getMdbxFolders: (Long) -> Flow<List<MdbxStoredFolderEntry>> = { flowOf(emptyList()) },
    getKeePassGroups: (Long) -> Flow<List<KeePassGroupInfo>> = { flowOf(emptyList()) },
    onRenameCategory: ((Category, String) -> Unit)? = null,
    onExternalFolderChanged: (ExternalFolderTarget) -> Unit = {},
    onDeleteCategory: ((Category) -> Unit)? = null,
    compact: Boolean = false,
    groupEditor: GroupEditor = { null },
    hideFolderData: Boolean = false,
    tagMenu: () -> takagi.ru.monica.ui.password.PasswordTagMenu? = { null },
) {
    val coroutineScope = rememberCoroutineScope()
    val menuWidth = rememberUnifiedCategoryFilterChipMenuWidth()
    val uiState = rememberCategoryMenuUiState()

    val quickFilterState = rememberCategoryMenuQuickFilterState(configuredQuickFilterItems)
    val tagOptions = if (hideFolderData) null else tagMenu()
    Column(Modifier.fillMaxWidth().padding(horizontal = if (compact) 0.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 8.dp)) {
        if (compact) {
            val databases = PasswordDatabaseFiltersSectionParams(currentFilter, keepassDatabases,
                mdbxDatabases, bitwardenVaults, onSelectFilter)
            val visible = quickFilterState.order.filter { shouldShowQuickFilterItem(it, aggregateVisibleTypes) }
            val choices = visible.mapNotNull { item ->
                passwordQuickChoice(
                    item = item,
                    categoryEditMode = false,
                    quickFilterFavorite = quickFilterFavorite,
                    onQuickFilterFavoriteChange = onQuickFilterFavoriteChange,
                    quickFilter2fa = quickFilter2fa,
                    onQuickFilter2faChange = onQuickFilter2faChange,
                    quickFilterNotes = quickFilterNotes,
                    onQuickFilterNotesChange = onQuickFilterNotesChange,
                    quickFilterPasskey = quickFilterPasskey,
                    onQuickFilterPasskeyChange = onQuickFilterPasskeyChange,
                    quickFilterBoundNote = quickFilterBoundNote,
                    onQuickFilterBoundNoteChange = onQuickFilterBoundNoteChange,
                    quickFilterAttachments = quickFilterAttachments,
                    onQuickFilterAttachmentsChange = onQuickFilterAttachmentsChange,
                    quickFilterUncategorized = quickFilterUncategorized,
                    onQuickFilterUncategorizedChange = onQuickFilterUncategorizedChange,
                    quickFilterLocalOnly = quickFilterLocalOnly,
                    onQuickFilterLocalOnlyChange = onQuickFilterLocalOnlyChange,
                    quickFilterManualStackOnly = quickFilterManualStackOnly,
                    onQuickFilterManualStackOnlyChange = onQuickFilterManualStackOnlyChange,
                    quickFilterNeverStack = quickFilterNeverStack,
                    onQuickFilterNeverStackChange = onQuickFilterNeverStackChange,
                    quickFilterUnstacked = quickFilterUnstacked,
                    onQuickFilterUnstackedChange = onQuickFilterUnstackedChange,
                    aggregateSelectedTypes = aggregateSelectedTypes,
                    aggregateVisibleTypes = aggregateVisibleTypes,
                    onToggleAggregateType = onToggleAggregateType,
                )?.let { item to it }
            }
            CompactPasswordFilters(databases, categories, if (hideFolderData) emptyList() else quickFolderShortcuts,
                choices, tagOptions, groupEditor, onDismiss,
                uiState, onExternalFolderChanged, hideFolderData,
                onCreate = onCreateCategory?.let { create -> { onDismiss(); create() } },
                onMove = { from, to ->
                    val items = choices.map { it.first }
                    val reordered = mergeVisibleQuickFilterOrder(quickFilterState.order, reorderList(items, from, to))
                    quickFilterState.onOrderChange(reordered)
                    onQuickFilterItemsOrderChange(reordered)
                })
        } else {
            val moduleDragState = rememberCategoryMenuModuleDragState(topModulesOrder)
            BindCategoryMenuModuleDragState(
                topModulesOrder = topModulesOrder,
                categoryEditMode = uiState.categoryEditMode,
                moduleDragState = moduleDragState,
                coroutineScope = coroutineScope
            )

            val availableModules = remember(uiState.showDeferredFolderSection, quickFolderShortcuts, quickFilterState.order) {
                buildCategoryMenuAvailableModules(
                    showDeferredFolderSection = uiState.showDeferredFolderSection,
                    quickFolderShortcuts = quickFolderShortcuts,
                    quickFilterOrder = quickFilterState.order
                )
            }
            val orderedModules = remember(moduleDragState.moduleOrder, availableModules) {
                resolveCategoryMenuOrderedModules(
                    moduleOrder = moduleDragState.moduleOrder,
                    availableModules = availableModules
                )
            }

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).then(Modifier.testTag("filter_scroll_body")),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordDatabaseFiltersSection(
                    params = PasswordDatabaseFiltersSectionParams(
                        currentFilter = currentFilter,
                        keepassDatabases = keepassDatabases,
                        mdbxDatabases = mdbxDatabases,
                        bitwardenVaults = bitwardenVaults,
                        onSelectFilter = onSelectFilter
                    )
                )

                PasswordListCategoryChipMenuModulesSection(
                    orderedModules = orderedModules,
                    quickFiltersExpanded = uiState.quickFiltersExpanded,
                    onQuickFiltersExpandedChange = uiState.onQuickFiltersExpandedChange,
                    foldersExpanded = uiState.foldersExpanded,
                    onFoldersExpandedChange = uiState.onFoldersExpandedChange,
                    categoryEditMode = uiState.categoryEditMode,
                    menuWidth = menuWidth,
                    quickFilterOrder = quickFilterState.order,
                    quickFilterMeasuredSizes = quickFilterState.measuredSizes,
                    quickFilterFavorite = quickFilterFavorite,
                    onQuickFilterFavoriteChange = onQuickFilterFavoriteChange,
                    quickFilter2fa = quickFilter2fa,
                    onQuickFilter2faChange = onQuickFilter2faChange,
                    quickFilterNotes = quickFilterNotes,
                    onQuickFilterNotesChange = onQuickFilterNotesChange,
                    quickFilterPasskey = quickFilterPasskey,
                    onQuickFilterPasskeyChange = onQuickFilterPasskeyChange,
                    quickFilterBoundNote = quickFilterBoundNote,
                    onQuickFilterBoundNoteChange = onQuickFilterBoundNoteChange,
                    quickFilterAttachments = quickFilterAttachments,
                    onQuickFilterAttachmentsChange = onQuickFilterAttachmentsChange,
                    quickFilterUncategorized = quickFilterUncategorized,
                    onQuickFilterUncategorizedChange = onQuickFilterUncategorizedChange,
                    quickFilterLocalOnly = quickFilterLocalOnly,
                    onQuickFilterLocalOnlyChange = onQuickFilterLocalOnlyChange,
                    quickFilterManualStackOnly = quickFilterManualStackOnly,
                    onQuickFilterManualStackOnlyChange = onQuickFilterManualStackOnlyChange,
                    quickFilterNeverStack = quickFilterNeverStack,
                    onQuickFilterNeverStackChange = onQuickFilterNeverStackChange,
                    quickFilterUnstacked = quickFilterUnstacked,
                    onQuickFilterUnstackedChange = onQuickFilterUnstackedChange,
                    aggregateSelectedTypes = aggregateSelectedTypes,
                    aggregateVisibleTypes = aggregateVisibleTypes,
                    onToggleAggregateType = onToggleAggregateType,
                    onQuickFilterItemsOrderChange = { reordered ->
                        quickFilterState.onOrderChange(reordered)
                        onQuickFilterItemsOrderChange(reordered)
                    },
                    currentFilter = currentFilter,
                    quickFolderShortcuts = quickFolderShortcuts,
                    categories = categories,
                    onCategoryActionTargetChange = uiState.onCategoryActionTargetChange,
                    onExternalFolderChanged = onExternalFolderChanged,
                    onSelectFilter = onSelectFilter,
                    modulePlacementOffsets = moduleDragState.modulePlacementOffsets,
                    draggingModule = moduleDragState.draggingModule,
                    settlingModule = moduleDragState.settlingModule,
                    moduleDragOffset = moduleDragState.moduleDragOffset,
                    moduleSettleOffset = moduleDragState.moduleSettleOffset,
                    moduleBounds = moduleDragState.moduleBounds,
                    previousModuleBounds = moduleDragState.previousModuleBounds,
                    moduleReorderEpoch = moduleDragState.moduleReorderEpoch,
                    lastModuleAnimatedEpoch = moduleDragState.lastModuleAnimatedEpoch,
                    moduleOrder = moduleDragState.moduleOrder,
                    onModuleOrderChange = moduleDragState.onModuleOrderChange,
                    onModuleDragOffsetChange = moduleDragState.onModuleDragOffsetChange,
                    onModuleReorderEpochChange = moduleDragState.onModuleReorderEpochChange,
                    onDraggingModuleChange = moduleDragState.onDraggingModuleChange,
                    onSettlingModuleChange = moduleDragState.onSettlingModuleChange,
                    coroutineScope = coroutineScope,
                    onTopModulesOrderChange = onTopModulesOrderChange,
                    isExpandedStateLoaded = uiState.isExpandedStateLoaded,
                )
                tagOptions?.Render()
            }
        }
        PasswordListCategoryChipMenuBottomActions(
            showButtons = !compact,
            categories = categories,
            keepassDatabases = keepassDatabases,
            mdbxDatabases = mdbxDatabases,
            bitwardenVaults = bitwardenVaults,
            getBitwardenFolders = getBitwardenFolders,
            getKeePassGroups = getKeePassGroups,
            getMdbxFolders = getMdbxFolders,
            categoryEditMode = uiState.categoryEditMode,
            onCategoryEditModeChange = uiState.onCategoryEditModeChange,
            onDismiss = onDismiss,
            onCreateCategory = onCreateCategory,
            onMoveCategory = onMoveCategory,
            onMoveCategoryToStorageTarget = onMoveCategoryToStorageTarget,
            onTransferCategory = onTransferCategory,
            onRenameCategory = onRenameCategory,
            onDeleteCategory = onDeleteCategory,
            categoryActionTarget = uiState.categoryActionTarget,
            onCategoryActionTargetChange = uiState.onCategoryActionTargetChange,
            renameCategoryTarget = uiState.renameCategoryTarget,
            onRenameCategoryTargetChange = uiState.onRenameCategoryTargetChange,
            renameCategoryInput = uiState.renameCategoryInput,
            onRenameCategoryInputChange = uiState.onRenameCategoryInputChange
        )
    }
}

internal const val FilterMenuPreferences = "password_filter_menu"
internal const val OpenFilterGroupKey = "open_group"
private const val CollapsedFilterMenu = "collapsed"

@Composable
private fun CompactPasswordFilters(
    params: PasswordDatabaseFiltersSectionParams,
    categories: List<Category>,
    shortcuts: List<PasswordQuickFolderShortcut>,
    choices: List<Pair<PasswordListQuickFilterItem, PasswordQuickChoice>>,
    tags: takagi.ru.monica.ui.password.PasswordTagMenu?,
    groupEditor: GroupEditor,
    onDismiss: () -> Unit,
    uiState: PasswordCategoryMenuUiState,
    onExternalFolderChanged: (ExternalFolderTarget) -> Unit,
    hideFolderData: Boolean,
    onCreate: (() -> Unit)?,
    onMove: (Int, Int) -> Unit,
) {
    val (databases, selected) = passwordDatabaseChoices(params)
    val selectedDb = databases.indexOfFirst { selected(it.value) }.coerceAtLeast(0)
    val root = databases[selectedDb].value
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val tagNames = tags?.tags.orEmpty()
    val active = tags?.selection?.value.orEmpty()
    val folders = listOf(FilterOption(stringResource(R.string.password_picker_all_folders),
        Icons.Rounded.Folder, target = root)) + shortcuts.map { shortcut ->
        val local = shortcut.resolveEditableCategory(categories)
        FilterOption(shortcut.title, shortcut.resolveLeadingIcon(false, local), target = shortcut.targetFilter,
            editable = !shortcut.isBack && (local != null || shortcut.targetFilter.externalFolder(shortcut.title) != null))
    }
    val selectedFolder = folders.indexOfFirst { it.target == params.currentFilter }
    val sections = listOf(
        FilterSection(FilterGroup.Database, databases.map { FilterOption(it.label, it.icon, status = it.statusDotColor) },
            listOf(selectedDb)),
        FilterSection(FilterGroup.Folders, folders, listOfNotNull(selectedFolder.takeIf { it >= 0 })),
        FilterSection(FilterGroup.Quick, choices.map { (item, choice) ->
            FilterOption(choice.label, choice.leadingIcon, key = item.name)
        }, choices.indices.filter { choices[it].second.selected }),
        FilterSection(FilterGroup.Tags, listOf(FilterOption(stringResource(R.string.note_all_tags),
            Icons.AutoMirrored.Rounded.Label)) + tagNames.map {
                FilterOption(it, Icons.AutoMirrored.Rounded.Label, stableSoftTone(it, colors, dark))
            }, if (active.isEmpty()) listOf(0) else tagNames.indices.filter { tagNames[it] in active }.map { it + 1 }),
    )
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) {
        context.getSharedPreferences(FilterMenuPreferences, android.content.Context.MODE_PRIVATE)
    }
    var open by remember(preferences) {
        val saved = preferences.getString(OpenFilterGroupKey, null)
        mutableStateOf(
            if (saved == CollapsedFilterMenu) null
            else FilterGroup.entries.firstOrNull { it.name == saved } ?: FilterGroup.Quick
        )
    }
    // Discard folder actions on lock without recreating the database row when loading finishes.
    var external by remember(root, hideFolderData) { mutableStateOf<ExternalFolderTarget?>(null) }
    val properties = (external as? ExternalFolderTarget.KeePass)?.let {
        groupEditor(CategoryFilter.KeePassGroupFilter(it.databaseId, it.path, it.uuid))
    }
    ManagedExternalFolderActions(external, { external = null }, onExternalFolderChanged,
        onProperties = properties?.let { edit -> { external = null; onDismiss(); edit() } },
        onDeleted = { target ->
            val current = params.currentFilter
            val matches = when (target) {
                is ExternalFolderTarget.KeePass -> (current as? CategoryFilter.KeePassGroupFilter)?.databaseId == target.databaseId
                is ExternalFolderTarget.Mdbx -> (current as? CategoryFilter.MdbxFolderFilter)?.databaseId == target.databaseId
                is ExternalFolderTarget.Bitwarden -> current is CategoryFilter.BitwardenFolderFilter &&
                    current.vaultId == target.databaseId && current.folderId == target.folderId
            }
            if (matches) params.onSelectFilter(root)
    })
    FilterMenuBody(sections, onChoose = { group, index ->
        when (group) {
            FilterGroup.Database -> params.onSelectFilter(databases[index].value)
            FilterGroup.Folders -> folders[index].target?.let(params.onSelectFilter)
            FilterGroup.Quick -> choices[index].second.onClick()
            FilterGroup.Tags -> if (tags != null) {
                val tag = tagNames.getOrNull(index - 1)
                tags.selection.value = when {
                    tag == null -> emptySet()
                    tag in active -> active - tag
                    else -> active + tag
                }
            }
        }
    }, open = open, onOpen = { group ->
        open = group
        preferences.edit().putString(OpenFilterGroupKey, group?.name ?: CollapsedFilterMenu).apply()
    }, onCreate = onCreate, editing = uiState.categoryEditMode,
        onEdit = { uiState.onCategoryEditModeChange(!uiState.categoryEditMode) },
        onRename = { index ->
            val shortcut = shortcuts.filterIndexed { i, _ -> folders[i + 1].editable }[index]
            val local = shortcut.resolveEditableCategory(categories)
            if (local != null) uiState.onCategoryActionTargetChange(local)
            else external = shortcut.targetFilter.externalFolder(shortcut.title)
        }, onMove = onMove)
}

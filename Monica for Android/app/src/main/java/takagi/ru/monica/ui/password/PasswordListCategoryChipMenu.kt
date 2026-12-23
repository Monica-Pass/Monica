package takagi.ru.monica.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.R
import takagi.ru.monica.repository.ExternalFolderTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import takagi.ru.monica.data.Category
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
    tagMenu: @Composable () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val menuWidth = rememberUnifiedCategoryFilterChipMenuWidth()
    val uiState = rememberCategoryMenuUiState()

    val quickFilterState = rememberCategoryMenuQuickFilterState(configuredQuickFilterItems)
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
        tagMenu()
        }
        PasswordListCategoryChipMenuBottomActions(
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

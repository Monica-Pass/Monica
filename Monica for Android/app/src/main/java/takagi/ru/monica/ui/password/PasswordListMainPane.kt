package takagi.ru.monica.ui

import takagi.ru.monica.ui.password.design.GroupEditor
import takagi.ru.monica.ui.password.AllVaultLoadingState
import takagi.ru.monica.ui.password.AllVaultLoadingStatus
import takagi.ru.monica.ui.password.KeePassListContent
import takagi.ru.monica.ui.password.KeePassRetainedList
import takagi.ru.monica.ui.password.KeePassFileActions

import takagi.ru.monica.ui.screens.NativeTokenListUi
import takagi.ru.monica.ui.screens.NativeTokenFilterChip
import takagi.ru.monica.ui.screens.rememberNativeTokenList


import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.PasswordListQuickFilterItem
import takagi.ru.monica.data.PasswordListQuickFolderStyle
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.ui.common.pull.PullActionStateHandle
import takagi.ru.monica.ui.common.pull.PullSearchHint
import takagi.ru.monica.ui.components.PullActionVisualState
import takagi.ru.monica.ui.haptic.hapticClick
import takagi.ru.monica.ui.password.PasswordBatchDeleteGlobalProgressState
import takagi.ru.monica.ui.password.PasswordBatchTransferGlobalProgressState
import takagi.ru.monica.viewmodel.CategoryFilter

@Composable
internal fun PasswordListMainPane(
    nativeTokens: NativeTokenListUi? = null,
    canCollapseExpandedGroups: Boolean,
    outsideTapInteractionSource: MutableInteractionSource,
    onCollapseExpandedGroups: () -> Unit,
    isBitwardenDatabaseView: Boolean,
    pullAction: PullActionStateHandle,
    triggerDistance: Float,
    syncTriggerDistance: Float,
    density: Density,
    showPinnedQuickFolderPathBanner: Boolean,
    quickFolderBreadcrumbs: List<PasswordQuickFolderBreadcrumb>,
    mdbxPathSyncState: MdbxPathSyncState? = null,
    quickStatusTransferState: PasswordBatchTransferGlobalProgressState? = null,
    onQuickStatusTransferClick: (() -> Unit)? = null,
    quickStatusDeleteState: PasswordBatchDeleteGlobalProgressState? = null,
    onQuickStatusDeleteClick: (() -> Unit)? = null,
    quickStatusBitwardenSyncState: QuickStatusBitwardenSyncState? = null,
    quickStatusKeePassSyncState: QuickStatusKeePassSyncState? = null,
    keePassFileActions: KeePassFileActions? = null,
    databaseLockStatus: takagi.ru.monica.ui.password.DatabaseLockStatus? = null,
    allVaultLoadingState: AllVaultLoadingState? = null,
    currentFilter: CategoryFilter,
    onNavigateFilter: (CategoryFilter) -> Unit,
    shouldGateInitialPasswordFirstFrame: Boolean,
    searchQuery: String,
    isPasswordPageListModelReady: Boolean,
    hasVisibleListItems: Boolean,
    showEmptyState: Boolean,
    hasScrollableHeaderContent: Boolean,
    hasVisibleQuickFilters: Boolean,
    hasVisibleCategoryQuickFilters: Boolean,
    aggregateUiState: PasswordListAggregateUiState,
    emptyStateMessage: PasswordListEmptyStateMessage,
    listState: LazyListState,
    appSettings: AppSettings,
    configuredQuickFilterItems: List<PasswordListQuickFilterItem>,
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
    quickFilterWifi: Boolean,
    onQuickFilterWifiChange: (Boolean) -> Unit,
    wifiQuickFilterVisible: Boolean,
    quickFilterSshKey: Boolean = false,
    onQuickFilterSshKeyChange: (Boolean) -> Unit = {},
    sshKeyQuickFilterVisible: Boolean = false,
    quickFilterBarcode: Boolean = false,
    onQuickFilterBarcodeChange: (Boolean) -> Unit = {},
    barcodeQuickFilterVisible: Boolean = false,
    onToggleAggregateType: ((PasswordPageContentType) -> Unit)?,
    categoryQuickFilterShortcuts: List<PasswordQuickFolderShortcut>,
    quickFolderShortcuts: List<PasswordQuickFolderShortcut>,
    groupEditor: GroupEditor,
    quickFolderStyle: PasswordListQuickFolderStyle,
    renderPasswordRows: LazyListScope.(() -> Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                enabled = canCollapseExpandedGroups && keePassFileActions?.listTransition == null,
                interactionSource = outsideTapInteractionSource,
                indication = null,
                onClick = hapticClick(onCollapseExpandedGroups)
            )
    ) {
        val contentPullOffset = pullAction.currentOffset.toInt()

        Column(modifier = Modifier.fillMaxSize()) {
            PasswordQuickFolderBreadcrumbBanner(
                visible = showPinnedQuickFolderPathBanner,
                breadcrumbs = quickFolderBreadcrumbs,
                currentFilter = currentFilter,
                onNavigate = onNavigateFilter,
                mdbxSyncState = mdbxPathSyncState,
                transferState = quickStatusTransferState,
                onTransferStatusClick = onQuickStatusTransferClick,
                deleteState = quickStatusDeleteState,
                onDeleteStatusClick = onQuickStatusDeleteClick,
                bitwardenSyncState = quickStatusBitwardenSyncState,
                keePassSyncState = quickStatusKeePassSyncState,
                allVaultLoadingState = allVaultLoadingState,
                keePassFileActions = keePassFileActions,
                databaseLockStatus = databaseLockStatus
            )

            Box(Modifier.weight(1f).fillMaxWidth().then(LocalDockListMotion.current)) {
                val transition = keePassFileActions?.listTransition
                if (transition == null) PullSearchHint(currentOffset = pullAction.currentOffset, triggerDistance = triggerDistance)
                KeePassRetainedList(keePassFileActions?.listRead, transition,
                    content = object : KeePassListContent {
                        @Composable override fun Render() {
                            val canInteract = takagi.ru.monica.ui.password.LocalKeePassListInteraction.current
                if (shouldGateInitialPasswordFirstFrame && searchQuery.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(0, contentPullOffset) },
                        contentAlignment = Alignment.Center
                    ) {
                        PasswordListInitialLoadingIndicator()
                    }
                } else if (showEmptyState && !hasScrollableHeaderContent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(0, contentPullOffset) }
                            .pointerInput(isBitwardenDatabaseView) {
                                detectDragGesturesAfterLongPress(
                                    onDrag = { _, _ -> }
                                )
                            }
                            .pointerInput(isBitwardenDatabaseView) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { _, dragAmount ->
                                        pullAction.onVerticalDrag(dragAmount)
                                    },
                                    onDragEnd = { pullAction.onDragEnd() },
                                    onDragCancel = { pullAction.onDragCancel() }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PasswordListEmptyState(
                            message = if (searchQuery.isNotEmpty() || aggregateUiState.hasActiveContentTypeFilter || nativeTokens?.onlyTokens == true) {
                                PasswordListEmptyStateMessage(
                                    titleRes = R.string.no_results,
                                    subtitleRes = R.string.passkey_no_search_results_hint.takeIf { searchQuery.isNotEmpty() }
                                )
                            } else {
                                emptyStateMessage
                            }
                        )
                    }
                } else {
                    PasswordListScrollableContent(
                        nativeTokens = nativeTokens,
                        listState = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(0, contentPullOffset) }
                            .then(pullAction.gestureModifier),
                        isPasswordPageListModelReady = isPasswordPageListModelReady,
                        hasVisibleQuickFilters = hasVisibleQuickFilters,
                        hasVisibleCategoryQuickFilters = hasVisibleCategoryQuickFilters,
                        appSettings = appSettings,
                        configuredQuickFilterItems = configuredQuickFilterItems,
                        aggregateUiState = aggregateUiState,
                        quickFilterFavorite = quickFilterFavorite,
                        onQuickFilterFavoriteChange = { value -> if (canInteract()) onQuickFilterFavoriteChange(value) },
                        quickFilter2fa = quickFilter2fa,
                        onQuickFilter2faChange = { value -> if (canInteract()) onQuickFilter2faChange(value) },
                        quickFilterNotes = quickFilterNotes,
                        onQuickFilterNotesChange = { value -> if (canInteract()) onQuickFilterNotesChange(value) },
                        quickFilterPasskey = quickFilterPasskey,
                        onQuickFilterPasskeyChange = { value -> if (canInteract()) onQuickFilterPasskeyChange(value) },
                        quickFilterBoundNote = quickFilterBoundNote,
                        onQuickFilterBoundNoteChange = { value -> if (canInteract()) onQuickFilterBoundNoteChange(value) },
                        quickFilterAttachments = quickFilterAttachments,
                        onQuickFilterAttachmentsChange = { value -> if (canInteract()) onQuickFilterAttachmentsChange(value) },
                        quickFilterUncategorized = quickFilterUncategorized,
                        onQuickFilterUncategorizedChange = { value -> if (canInteract()) onQuickFilterUncategorizedChange(value) },
                        quickFilterLocalOnly = quickFilterLocalOnly,
                        onQuickFilterLocalOnlyChange = { value -> if (canInteract()) onQuickFilterLocalOnlyChange(value) },
                        quickFilterManualStackOnly = quickFilterManualStackOnly,
                        onQuickFilterManualStackOnlyChange = { value -> if (canInteract()) onQuickFilterManualStackOnlyChange(value) },
                        quickFilterNeverStack = quickFilterNeverStack,
                        onQuickFilterNeverStackChange = { value -> if (canInteract()) onQuickFilterNeverStackChange(value) },
                        quickFilterUnstacked = quickFilterUnstacked,
                        onQuickFilterUnstackedChange = { value -> if (canInteract()) onQuickFilterUnstackedChange(value) },
                        quickFilterWifi = quickFilterWifi,
                        onQuickFilterWifiChange = { value -> if (canInteract()) onQuickFilterWifiChange(value) },
                        wifiQuickFilterVisible = wifiQuickFilterVisible,
                        quickFilterSshKey = quickFilterSshKey,
                        onQuickFilterSshKeyChange = { value -> if (canInteract()) onQuickFilterSshKeyChange(value) },
                        sshKeyQuickFilterVisible = sshKeyQuickFilterVisible,
                        quickFilterBarcode = quickFilterBarcode,
                        onQuickFilterBarcodeChange = { value -> if (canInteract()) onQuickFilterBarcodeChange(value) },
                        barcodeQuickFilterVisible = barcodeQuickFilterVisible,
                        onToggleAggregateType = onToggleAggregateType?.let { action -> { value -> if (canInteract()) action(value) } },
                        categoryQuickFilterShortcuts = categoryQuickFilterShortcuts,
                        quickFolderShortcuts = quickFolderShortcuts,
                        groupEditor = groupEditor,
                        quickFolderStyle = quickFolderStyle,
                        currentFilter = currentFilter,
                        onNavigateFilter = { value -> if (canInteract()) onNavigateFilter(value) },
                        hasVisibleListItems = hasVisibleListItems,
                        showEmptyState = showEmptyState,
                        searchQuery = searchQuery,
                        emptyStateMessage = emptyStateMessage,
                        renderPasswordRows = { renderPasswordRows(canInteract) }
                    )
                }
                        }
                    })
            }
        }
    }
}

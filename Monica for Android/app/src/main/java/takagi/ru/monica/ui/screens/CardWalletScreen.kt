package takagi.ru.monica.ui.screens

import takagi.ru.monica.ui.password.TopActionsMenuItem
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.DpOffset
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.cardwallet.toBillingAddressWalletListItem
import takagi.ru.monica.ui.cardwallet.toBankCardWalletListItem
import takagi.ru.monica.ui.cardwallet.toDocumentWalletListItem
import takagi.ru.monica.ui.components.CreateCategoryDialog
import takagi.ru.monica.ui.components.CreateDialogTarget
import takagi.ru.monica.ui.PasswordListCategoryChipMenuBottomActions
import takagi.ru.monica.ui.components.PullActionVisualState
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.planLocalCategoryMove

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.Animatable
import takagi.ru.monica.ui.cardwallet.rememberWalletReveals
import takagi.ru.monica.ui.cardwallet.walletDragLift
import takagi.ru.monica.ui.cardwallet.walletMemberReveal
import takagi.ru.monica.ui.animation.HighRefreshDuringMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.sync.isUserVisibleSyncInProgress
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.VaultSyncStatus
import takagi.ru.monica.bitwarden.ui.BitwardenAutoSyncEffect
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.WalletStack
import takagi.ru.monica.repository.WalletStackRepository
import takagi.ru.monica.ui.cardwallet.WalletStackBrowser
import takagi.ru.monica.ui.cardwallet.WalletStackCard
import takagi.ru.monica.ui.cardwallet.WalletStackCreateDialog
import takagi.ru.monica.ui.cardwallet.WalletStackManageDialog
import takagi.ru.monica.ui.cardwallet.WalletStackListEntry
import takagi.ru.monica.ui.cardwallet.WalletSelectionCardFrame
import takagi.ru.monica.ui.cardwallet.WalletSelectionSectionHeader
import takagi.ru.monica.ui.cardwallet.rememberWalletSelectionScrollAnchor
import takagi.ru.monica.ui.cardwallet.rememberWalletStackEntries
import takagi.ru.monica.ui.cardwallet.rememberWalletStackPreview
import takagi.ru.monica.ui.cardwallet.orderWalletIndependentEntries
import takagi.ru.monica.ui.cardwallet.prepareWalletSelectionEntries
import takagi.ru.monica.ui.cardwallet.reorderWalletSelectionCards
import takagi.ru.monica.ui.components.rememberDirectReorderScroller
import takagi.ru.monica.ui.components.SecondaryPasswordVerificationDialog
import takagi.ru.monica.ui.cardwallet.toggleWalletSelectionGroup
import takagi.ru.monica.data.isKeePassOwned
import takagi.ru.monica.data.isLocalOnlyItem
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.repository.KeePassCompatibilityBridge
import takagi.ru.monica.repository.KeePassWorkspaceRepository
import takagi.ru.monica.ui.cardwallet.WalletListItem
import takagi.ru.monica.ui.cardwallet.rememberPreparedWallet
import takagi.ru.monica.ui.cardwallet.rememberWalletActionItems
import takagi.ru.monica.ui.cardwallet.rememberFilteredWallet
import takagi.ru.monica.ui.cardwallet.WalletListItemType
import takagi.ru.monica.ui.cardwallet.bitwardenVaultIdForWalletSync
import takagi.ru.monica.ui.cardwallet.isBitwardenWalletScope
import takagi.ru.monica.ui.cardwallet.mergeVisibleWalletOrder
import takagi.ru.monica.ui.cardwallet.orderItemsByIds
import takagi.ru.monica.ui.components.BankCardCard
import takagi.ru.monica.ui.components.BillingAddressCard
import takagi.ru.monica.ui.components.DocumentCard
import takagi.ru.monica.ui.components.EmptyState
import takagi.ru.monica.ui.components.ExpressiveTopBar
import takagi.ru.monica.ui.components.LoadingIndicator
import takagi.ru.monica.ui.components.M3IdentityVerifyDialog
import takagi.ru.monica.ui.components.MonicaItemCardShape
import takagi.ru.monica.ui.category.CategoryManagementTrailingContent
import takagi.ru.monica.ui.category.CategoryManagementCreateDialog
import takagi.ru.monica.ui.category.rememberCategoryManagementState
import takagi.ru.monica.ui.common.state.InitialListRenderState
import takagi.ru.monica.ui.common.state.resolveMergedListRenderState
import takagi.ru.monica.ui.components.UnifiedCategoryFilterChipMenu
import takagi.ru.monica.ui.components.UnifiedCategoryFilterChipMenuDropdown
import takagi.ru.monica.ui.components.UnifiedCategoryFilterChipMenuOffset
import takagi.ru.monica.ui.components.UnifiedCategoryFilterSelection
import takagi.ru.monica.ui.components.UnifiedTypeQuickFilter
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.ui.components.UnifiedMoveToCategoryBottomSheet
import takagi.ru.monica.ui.components.toUnifiedMoveInitialSource
import takagi.ru.monica.ui.gestures.SwipeActions
import takagi.ru.monica.ui.password.showsNearbySyncMenu
import takagi.ru.monica.ui.password.PasswordTopActionsDropdownMenu
import takagi.ru.monica.sync.SyncDiagnostics
import takagi.ru.monica.sync.SyncItemKind
import takagi.ru.monica.sync.SyncMode
import takagi.ru.monica.sync.SyncPriority
import takagi.ru.monica.sync.SyncRequest
import takagi.ru.monica.sync.SyncTarget
import takagi.ru.monica.sync.SyncTaskRunner
import takagi.ru.monica.sync.SyncTrigger
import takagi.ru.monica.utils.BiometricHelper
import takagi.ru.monica.utils.KeePassGroupInfo
import takagi.ru.monica.utils.decodeKeePassPathForDisplay
import takagi.ru.monica.utils.SavedCategoryFilterState
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.BillingAddressViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel
import takagi.ru.monica.viewmodel.PasswordViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import takagi.ru.monica.ui.common.pull.rememberPullActionState
import takagi.ru.monica.ui.common.pull.PullSearchDefaults
import takagi.ru.monica.ui.common.pull.PullSearchHint

enum class CardWalletTab {
    ALL,
    BANK_CARDS,
    DOCUMENTS,
    BILLING_ADDRESSES,
    MEMBERSHIP_CARDS, REWARDS_CARDS, TRAVEL_PASSES
}

private data class CardWalletListFilterKey(
    val tab: CardWalletTab,
    val query: String,
    val categoryFilter: UnifiedCategoryFilterSelection
)

private fun cardWalletTypeQuickFilters(
    currentTab: CardWalletTab,
    onTabSelected: (CardWalletTab) -> Unit
): List<UnifiedTypeQuickFilter> = listOf(
    UnifiedTypeQuickFilter(
        labelRes = R.string.filter_all,
        icon = Icons.Default.FilterList,
        isSelected = currentTab == CardWalletTab.ALL,
        onSelect = { onTabSelected(CardWalletTab.ALL) }
    ),
    UnifiedTypeQuickFilter(
        labelRes = R.string.nav_bank_cards_short,
        icon = Icons.Default.CreditCard,
        isSelected = currentTab == CardWalletTab.BANK_CARDS,
        onSelect = { onTabSelected(CardWalletTab.BANK_CARDS) }
    ),
    UnifiedTypeQuickFilter(
        labelRes = R.string.nav_documents_short,
        icon = Icons.Default.Description,
        isSelected = currentTab == CardWalletTab.DOCUMENTS,
        onSelect = { onTabSelected(CardWalletTab.DOCUMENTS) }
    ),
    UnifiedTypeQuickFilter(
        labelRes = R.string.billing_address,
        icon = Icons.Default.Home,
        isSelected = currentTab == CardWalletTab.BILLING_ADDRESSES,
        onSelect = { onTabSelected(CardWalletTab.BILLING_ADDRESSES) }
    )
) + listOf(
    Triple(CardWalletTab.MEMBERSHIP_CARDS, R.string.wallet_membership_card, Icons.Default.Badge),
    Triple(CardWalletTab.REWARDS_CARDS, R.string.wallet_rewards_card, Icons.Default.Star),
    Triple(CardWalletTab.TRAVEL_PASSES, R.string.wallet_travel_pass, Icons.Default.FlightTakeoff)
).map { (tab, label, icon) -> UnifiedTypeQuickFilter(labelRes = label, icon = icon, isSelected = currentTab == tab, onSelect = { onTabSelected(tab) }) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardWalletScreen(
    bankCardViewModel: BankCardViewModel,
    documentViewModel: DocumentViewModel,
    billingAddressViewModel: BillingAddressViewModel,
    passwordViewModel: PasswordViewModel,
    onCardClick: (Long) -> Unit,
    onDocumentClick: (Long) -> Unit,
    onBillingAddressClick: (Long) -> Unit,
    currentTab: CardWalletTab,
    onTabSelected: (CardWalletTab) -> Unit,
    onSelectionModeChange: (Boolean, Int, () -> Unit, () -> Unit, () -> Unit, () -> Unit) -> Unit,
    onBankCardSelectionModeChange: (Boolean, Int, () -> Unit, () -> Unit, () -> Unit, () -> Unit, () -> Unit) -> Unit,
    onStackActionChange: ((() -> Unit)?) -> Unit = {},
    isWalletDetailVisible: Boolean = false,
    onStackDetailOpened: (WalletListItem) -> Unit = {},
    onEditStackCard: ((WalletListItem) -> Unit)? = null,
    showStandaloneSettingsEntry: Boolean = false,
    onOpenStandaloneSettings: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onBitwardenScopeChanged: (Long?) -> Unit = {},
    bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val screenStrings = rememberScreenStrings()
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val securityManager = takagi.ru.monica.ui.rememberUiSecurityManager()
    val biometricHelper = remember { BiometricHelper(context) }
    val settingsManager = remember { SettingsManager(context) }
    val appSettings by settingsManager.settingsFlow.collectAsState(
        initial = AppSettings(biometricEnabled = false)
    )
    val savedCategoryFilterState by settingsManager
        .categoryFilterStateFlow(SettingsManager.CategoryFilterScope.CARD_WALLET)
        .collectAsState(initial = null)
    val database = remember { PasswordDatabase.getDatabase(context) }
    val categories by database.categoryDao().getAllCategories().collectAsState(initial = emptyList<Category>())
    val keepassDatabases by database.localKeePassDatabaseDao().getAllDatabases().collectAsState(initial = emptyList())
    val mdbxDatabases by database.localMdbxDatabaseDao().getAvailableDatabases().collectAsState(initial = emptyList())
    val bitwardenRepository = remember { BitwardenRepository.getInstance(context) }
    val keepassBridge = remember {
        KeePassCompatibilityBridge(
            KeePassWorkspaceRepository(
                context,
                database.localKeePassDatabaseDao(),
                securityManager
            )
        )
    }
    val keepassGroupFlows = remember {
        mutableMapOf<Long, MutableStateFlow<List<KeePassGroupInfo>>>()
    }
    val getKeePassGroups: (Long) -> Flow<List<KeePassGroupInfo>> = remember {
        { databaseId ->
            val flow = keepassGroupFlows.getOrPut(databaseId) {
                MutableStateFlow(emptyList())
            }
            if (flow.value.isEmpty()) {
                scope.launch {
                    flow.value = keepassBridge.listLegacyGroups(databaseId).getOrDefault(emptyList())
                }
            }
            flow
        }
    }

    val parsedCardsState by bankCardViewModel.parsedCardsState.collectAsState()
    val parsedDocumentsState by documentViewModel.parsedDocumentsState.collectAsState()
    val parsedBillingAddressesState by billingAddressViewModel.parsedBillingAddressesState.collectAsState()
    val parsedCards = parsedCardsState.items
    val parsedDocuments = parsedDocumentsState.items
    val parsedBillingAddresses = parsedBillingAddressesState.items
    val walletItemsReady = parsedCardsState.isReady &&
        parsedDocumentsState.isReady &&
        parsedBillingAddressesState.isReady
    val cards = remember(parsedCards) { parsedCards.map { it.item } }
    val documents = remember(parsedDocuments) { parsedDocuments.map { it.item } }
    val billingAddresses = remember(parsedBillingAddresses) { parsedBillingAddresses.map { it.item } }
    val preparedWalletState by rememberPreparedWallet(
        parsedCardsState, parsedDocumentsState, parsedBillingAddressesState
    )
    val bitwardenVaults by database.bitwardenVaultDao().getAllVaultsFlow().collectAsState(initial = emptyList())

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var showTopActionsMenu by remember { mutableStateOf(false) }
    var showCategoryFilterDialog by remember { mutableStateOf(false) }
    var categoryPillBoundsInWindow by remember { mutableStateOf<Rect?>(null) }
    var selectedCategoryFilter by rememberSaveable(stateSaver = cardWalletCategoryFilterSaver) {
        mutableStateOf<UnifiedCategoryFilterSelection>(UnifiedCategoryFilterSelection.All)
    }
    var hasRestoredCategoryFilter by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var expandedSelectionStackIds by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(isSelectionMode) {
        if (!isSelectionMode) expandedSelectionStackIds = emptySet()
    }
    val walletStackRepository = remember { WalletStackRepository.get(context) }
    val walletStacks by produceState<List<WalletStack>?>(null) {
        walletStackRepository.stacks.collect { value = it }
    }
    var showCreateStackDialog by rememberSaveable { mutableStateOf(false) }
    var managedStackId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedStackId by rememberSaveable { mutableStateOf<String?>(null) }
    val layeredStack = rememberSaveable { mutableStateOf(false) }
    var focusedStackCardId by rememberSaveable { mutableStateOf<Long?>(null) }
    var animateStackEntrance by rememberSaveable { mutableStateOf(true) }
    var hasOpenedStackDetail by rememberSaveable { mutableStateOf(false) }
    var stackCoverRevealed by remember { mutableStateOf(false) }
    var isSavingStack by remember { mutableStateOf(false) }
    val stackCoverBounds = remember { mutableStateMapOf<String, Rect>() }
    val stackCoverOverrides = remember { mutableStateMapOf<String, Long>() }
    LaunchedEffect(isWalletDetailVisible) {
        if (!isWalletDetailVisible) hasOpenedStackDetail = false
    }
    LaunchedEffect(walletStacks) {
        walletStacks?.let { stacks ->
            val byId = stacks.associateBy(WalletStack::id)
            stackCoverOverrides.keys.toList().forEach { id ->
                val stack = byId[id]
                // The list projection is prepared asynchronously. Keep the optimistic cover
                // until it is invalidated, even after storage confirms it, to avoid one old frame.
                if (stack == null || stackCoverOverrides[id] !in stack.memberIds) stackCoverOverrides.remove(id)
            }
            stackCoverBounds.keys.toList().filterNot(byId::containsKey).forEach(stackCoverBounds::remove)
        }
    }
    var itemToDelete by remember { mutableStateOf<SecureItem?>(null) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showVerifyDialog by remember { mutableStateOf(false) }

    var verifyDeleteIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchMoveCategoryDialog by remember { mutableStateOf(false) }
    val categoryMgmt = takagi.ru.monica.ui.category.rememberCategoryManagementState()
    val listState = rememberLazyListState()
    val isBitwardenDatabaseView = selectedCategoryFilter.isBitwardenWalletScope()
    val selectedBitwardenVaultId = selectedCategoryFilter.bitwardenVaultIdForWalletSync()
    val bitwardenSyncStatusByVault: Map<Long, VaultSyncStatus> = if (bitwardenViewModel != null) {
        bitwardenViewModel.syncStatusByVault.collectAsState().value
    } else {
        emptyMap()
    }
    val isTopBarSyncing = selectedBitwardenVaultId?.let { vaultId ->
        bitwardenSyncStatusByVault[vaultId].isUserVisibleSyncInProgress()
    } == true
    val searchTriggerDistance = remember(density, isBitwardenDatabaseView) {
        with(density) { (if (isBitwardenDatabaseView) 40.dp else PullSearchDefaults.TriggerDistance).toPx() }
    }
    val syncTriggerDistance = remember(density) { with(density) { 72.dp.toPx() } }
    val maxDragDistance = remember(density) { with(density) { 100.dp.toPx() } }
    val pullAction = rememberPullActionState(
        isBitwardenDatabaseView = isBitwardenDatabaseView,
        isSearchExpanded = isSearchExpanded,
        searchTriggerDistance = searchTriggerDistance,
        syncTriggerDistance = syncTriggerDistance,
        maxDragDistance = maxDragDistance,
        bitwardenRepository = bitwardenRepository,
        bitwardenVaultId = selectedBitwardenVaultId,
        onSearchTriggered = { isSearchExpanded = true },
    )
    val currentOffset = pullAction.currentOffset

    // Keep compatibility scans off the critical first-render path. The parsed
    // streams are already collected above; wait until all three have emitted
    // before scheduling the background refresh.
    LaunchedEffect(walletItemsReady) {
        if (!walletItemsReady) return@LaunchedEffect
        delay(1_200L)
        SyncTaskRunner.request(
            request = SyncRequest(
                requestId = SyncDiagnostics.nextTaskId("kp-card-wallet"),
                target = SyncTarget.KeePassCompatibilityIndex(
                    databaseId = null,
                    itemTypes = setOf(SyncItemKind.BANK_CARD, SyncItemKind.DOCUMENT)
                ),
                trigger = SyncTrigger.PAGE_VISIBLE,
                createdAtMillis = System.currentTimeMillis(),
                priority = SyncPriority.PAGE_VISIBLE,
                mode = SyncMode.SILENT,
                throttleMs = 30_000L
            )
        ) {
            bankCardViewModel.syncAllKeePassCardsNow()
            documentViewModel.syncAllKeePassDocumentsNow()
        }
    }

    LaunchedEffect(savedCategoryFilterState, hasRestoredCategoryFilter) {
        if (hasRestoredCategoryFilter) return@LaunchedEffect
        // If state was already restored from SaveableStateRegistry, do not override it.
        if (selectedCategoryFilter != UnifiedCategoryFilterSelection.All) {
            hasRestoredCategoryFilter = true
            return@LaunchedEffect
        }
        val persisted = savedCategoryFilterState ?: return@LaunchedEffect
        selectedCategoryFilter = decodeCardWalletCategoryFilter(persisted)
        hasRestoredCategoryFilter = true
    }

    LaunchedEffect(selectedCategoryFilter, hasRestoredCategoryFilter) {
        if (!hasRestoredCategoryFilter) return@LaunchedEffect
        settingsManager.updateCategoryFilterState(
            scope = SettingsManager.CategoryFilterScope.CARD_WALLET,
            state = encodeCardWalletCategoryFilter(selectedCategoryFilter)
        )
    }

    LaunchedEffect(selectedBitwardenVaultId) {
        onBitwardenScopeChanged(selectedBitwardenVaultId)
    }
    BitwardenAutoSyncEffect(
        viewModel = bitwardenViewModel,
        selectedVaultId = selectedBitwardenVaultId,
        isAllView = selectedCategoryFilter is UnifiedCategoryFilterSelection.All,
        enabled = hasRestoredCategoryFilter && walletItemsReady
    )
    DisposableEffect(Unit) {
        onDispose {
            onBitwardenScopeChanged(null)
            onStackActionChange(null)
        }
    }

    val allItems by rememberWalletActionItems(cards, documents, billingAddresses)
    val allWalletItems = preparedWalletState.items

    val performDelete: (Set<Long>) -> Unit = { ids ->
        val itemsToDelete = allItems.filter { it.id in ids }
        val affectedVaultIds = itemsToDelete.mapNotNull { it.bitwardenVaultId }.toSet()
        itemsToDelete.forEach { item ->
            when (item.itemType) {
                ItemType.BANK_CARD -> bankCardViewModel.deleteCard(item.id)
                ItemType.DOCUMENT -> documentViewModel.deleteDocument(item.id)
                ItemType.BILLING_ADDRESS -> billingAddressViewModel.deleteAddress(item.id)
                else -> Unit
            }
        }
        affectedVaultIds.forEach(bitwardenRepository::requestLocalMutationSync)
        isSelectionMode = false
        selectedIds = emptySet()
    }

    val requestDeleteVerification: (Set<Long>) -> Unit = requestDeleteVerification@{ ids ->
        if (ids.isEmpty()) return@requestDeleteVerification
        verifyDeleteIds = ids
        showVerifyDialog = true
    }

    fun performBatchMove(target: UnifiedMoveCategoryTarget, action: UnifiedMoveAction) {
        scope.launch {
            val targetCategoryId: Long? = when (target) {
                UnifiedMoveCategoryTarget.Uncategorized -> null
                is UnifiedMoveCategoryTarget.MonicaCategory -> target.categoryId
                else -> null
            }
            val targetKeepassDatabaseId: Long? = when (target) {
                is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> target.databaseId
                is UnifiedMoveCategoryTarget.KeePassGroupTarget -> target.databaseId
                else -> null
            }
            val targetKeepassGroupPath: String? = when (target) {
                is UnifiedMoveCategoryTarget.KeePassGroupTarget -> target.groupPath
                else -> null
            }
            val targetBitwardenVaultId: Long? = when (target) {
                is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> target.vaultId
                is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.vaultId
                else -> null
            }
            val targetBitwardenFolderId: String? = when (target) {
                is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.folderId
                else -> null
            }
            val targetMdbxDatabaseId: Long? = when (target) {
                is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> target.databaseId
                is UnifiedMoveCategoryTarget.MdbxFolderTarget -> target.databaseId
                else -> null
            }
            val targetMdbxFolderId: String? = when (target) {
                is UnifiedMoveCategoryTarget.MdbxFolderTarget -> target.folderId
                else -> null
            }
            val isMonicaLocalTarget = target == UnifiedMoveCategoryTarget.Uncategorized ||
                target is UnifiedMoveCategoryTarget.MonicaCategory

            val selectedItems = allItems.filter { selectedIds.contains(it.id) }
            val effectiveAction = if (action == UnifiedMoveAction.MOVE && selectedItems.any { it.isKeePassOwned() }) {
                android.widget.Toast.makeText(
                    context,
                    screenStrings.get(R.string.keepass_copy_only_hint),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                UnifiedMoveAction.COPY
            } else {
                action
            }
            var successCount = 0
            var failedCount = 0

            selectedItems.forEach { item ->
                when {
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.BANK_CARD && isMonicaLocalTarget -> {
                        if (bankCardViewModel.copyCardToMonicaLocal(item, targetCategoryId) != null) successCount++ else failedCount++
                    }
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.BANK_CARD -> {
                        val cardData = bankCardViewModel.parseCardData(item.itemData) ?: run {
                            failedCount++
                            return@forEach
                        }
                        val copiedId = bankCardViewModel.copyCardToStorage(
                            item = item,
                            target = when {
                                targetBitwardenVaultId != null -> takagi.ru.monica.data.model.StorageTarget.Bitwarden(targetBitwardenVaultId, targetBitwardenFolderId)
                                targetKeepassDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.KeePass(targetKeepassDatabaseId, targetKeepassGroupPath)
                                targetMdbxDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.Mdbx(targetMdbxDatabaseId, targetMdbxFolderId)
                                else -> takagi.ru.monica.data.model.StorageTarget.MonicaLocal(targetCategoryId)
                            }
                        )
                        if (copiedId != null) successCount++ else failedCount++
                    }
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.DOCUMENT && isMonicaLocalTarget -> {
                        if (documentViewModel.copyDocumentToMonicaLocal(item, targetCategoryId) != null) successCount++ else failedCount++
                    }
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.DOCUMENT -> {
                        val documentData = documentViewModel.parseDocumentData(item.itemData) ?: run {
                            failedCount++
                            return@forEach
                        }
                        val copiedId = documentViewModel.copyDocumentToStorage(
                            item = item,
                            target = when {
                                targetBitwardenVaultId != null -> takagi.ru.monica.data.model.StorageTarget.Bitwarden(targetBitwardenVaultId, targetBitwardenFolderId)
                                targetKeepassDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.KeePass(targetKeepassDatabaseId, targetKeepassGroupPath)
                                targetMdbxDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.Mdbx(targetMdbxDatabaseId, targetMdbxFolderId)
                                else -> takagi.ru.monica.data.model.StorageTarget.MonicaLocal(targetCategoryId)
                            }
                        )
                        if (copiedId != null) successCount++ else failedCount++
                    }
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.BILLING_ADDRESS && isMonicaLocalTarget -> {
                        if (billingAddressViewModel.copyAddressToMonicaLocal(item, targetCategoryId) != null) successCount++ else failedCount++
                    }
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.BILLING_ADDRESS && targetMdbxDatabaseId != null -> {
                        if (
                            billingAddressViewModel.copyAddressToStorage(
                                item = item,
                                categoryId = null,
                                mdbxDatabaseId = targetMdbxDatabaseId,
                                mdbxFolderId = targetMdbxFolderId
                            ) != null
                        ) {
                            successCount++
                        } else {
                            failedCount++
                        }
                    }
                    effectiveAction == UnifiedMoveAction.COPY && item.itemType == ItemType.BILLING_ADDRESS -> {
                        failedCount++
                    }
                    item.itemType == ItemType.BANK_CARD && isMonicaLocalTarget -> {
                        val moved = if (item.isLocalOnlyItem()) {
                            bankCardViewModel.moveCardToStorage(
                                id = item.id,
                                categoryId = targetCategoryId,
                                keepassDatabaseId = null,
                                keepassGroupPath = null,
                                bitwardenVaultId = null,
                                bitwardenFolderId = null,
                                mdbxDatabaseId = null,
                                mdbxFolderId = null
                            )
                        } else {
                            bankCardViewModel.moveCardToMonicaLocal(item, targetCategoryId).isSuccess
                        }
                        if (moved) successCount++ else failedCount++
                    }
                    item.itemType == ItemType.BANK_CARD -> {
                        val moved = bankCardViewModel.moveCardToStorage(
                            id = item.id,
                            categoryId = targetCategoryId,
                            keepassDatabaseId = targetKeepassDatabaseId,
                            keepassGroupPath = targetKeepassGroupPath,
                            bitwardenVaultId = targetBitwardenVaultId,
                            bitwardenFolderId = targetBitwardenFolderId,
                            mdbxDatabaseId = targetMdbxDatabaseId,
                            mdbxFolderId = targetMdbxFolderId
                        )
                        if (moved) successCount++ else failedCount++
                    }
                    item.itemType == ItemType.DOCUMENT && isMonicaLocalTarget -> {
                        val moved = if (item.isLocalOnlyItem()) {
                            documentViewModel.moveDocumentToStorage(
                                id = item.id,
                                categoryId = targetCategoryId,
                                keepassDatabaseId = null,
                                keepassGroupPath = null,
                                bitwardenVaultId = null,
                                bitwardenFolderId = null,
                                mdbxDatabaseId = null,
                                mdbxFolderId = null
                            )
                        } else {
                            documentViewModel.moveDocumentToMonicaLocal(item, targetCategoryId).isSuccess
                        }
                        if (moved) successCount++ else failedCount++
                    }
                    item.itemType == ItemType.DOCUMENT -> {
                        val moved = documentViewModel.moveDocumentToStorage(
                            id = item.id,
                            categoryId = targetCategoryId,
                            keepassDatabaseId = targetKeepassDatabaseId,
                            keepassGroupPath = targetKeepassGroupPath,
                            bitwardenVaultId = targetBitwardenVaultId,
                            bitwardenFolderId = targetBitwardenFolderId,
                            mdbxDatabaseId = targetMdbxDatabaseId,
                            mdbxFolderId = targetMdbxFolderId
                        )
                        if (moved) successCount++ else failedCount++
                    }
                    item.itemType == ItemType.BILLING_ADDRESS && isMonicaLocalTarget -> {
                        val moved = billingAddressViewModel.moveAddressToStorage(
                            id = item.id,
                            categoryId = targetCategoryId,
                            mdbxDatabaseId = null,
                            mdbxFolderId = null
                        )
                        if (moved) successCount++ else failedCount++
                    }
                    item.itemType == ItemType.BILLING_ADDRESS && targetMdbxDatabaseId != null -> {
                        val moved = billingAddressViewModel.moveAddressToStorage(
                            id = item.id,
                            categoryId = null,
                            mdbxDatabaseId = targetMdbxDatabaseId,
                            mdbxFolderId = targetMdbxFolderId
                        )
                        if (moved) successCount++ else failedCount++
                    }
                    item.itemType == ItemType.BILLING_ADDRESS -> {
                        failedCount++
                    }
                }
            }

            buildSet {
                selectedItems.mapNotNullTo(this) { it.bitwardenVaultId }
                targetBitwardenVaultId?.let { add(it) }
            }.forEach(bitwardenRepository::requestLocalMutationSync)

            val baseMessage = screenStrings.get(R.string.selected_items, successCount)
            val toastMessage = if (failedCount > 0) screenStrings.get(R.string.legacy_ui_result_with_failed, baseMessage, failedCount) else baseMessage
            android.widget.Toast.makeText(
                context,
                toastMessage,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            showBatchMoveCategoryDialog = false
            isSelectionMode = false
            selectedIds = emptySet()
        }
    }

    val filteredState by rememberFilteredWallet(
        preparedWalletState, currentTab, searchQuery, selectedCategoryFilter
    )
    val filteredItems = filteredState.items
    val initialRenderState = resolveMergedListRenderState(
        isReady = filteredState.isReady && walletStacks != null,
        itemCount = filteredItems.size,
    )

    LaunchedEffect(filteredItems, filteredState.isReady) {
        if (!filteredState.isReady) return@LaunchedEffect
        if (selectedIds.isEmpty()) return@LaunchedEffect
        val validIds = filteredItems.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
        if (selectedIds.isEmpty()) {
            isSelectionMode = false
        }
    }

    val exitSelection = {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    BackHandler(enabled = isSelectionMode, onBack = exitSelection)

    fun saveWalletStack(action: suspend () -> Unit, onSuccess: () -> Unit = {}) {
        if (isSavingStack) return
        isSavingStack = true
        scope.launch {
            try {
                action()
                onSuccess()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                android.widget.Toast.makeText(context, R.string.wallet_stack_save_error, android.widget.Toast.LENGTH_SHORT).show()
            } finally {
                isSavingStack = false
            }
        }
    }
    val currentExpandedStack = remember(expandedStackId, walletStacks, filteredItems) {
        walletStacks?.firstOrNull { it.id == expandedStackId }?.let { stack ->
            val cardsById = filteredItems.associateBy(WalletListItem::id)
            val members = stack.memberIds.mapNotNull(cardsById::get)
            if (members.size >= 2) WalletStackListEntry.Stack(stack, members) else null
        }
    }
    val expandedStackPreview = rememberWalletStackPreview(
        stackId = expandedStackId,
        entry = currentExpandedStack,
        originBounds = expandedStackId?.let { stackCoverBounds[it] },
        isReady = filteredState.isReady && walletStacks != null
    )
    val expandedStack = expandedStackPreview?.entry
    LaunchedEffect(expandedStackId, expandedStack, filteredState.isReady, walletStacks != null) {
        if (filteredState.isReady && walletStacks != null && expandedStack == null) expandedStackId = null
    }
    val selectAll = {
        selectedIds = if (selectedIds.size == filteredItems.size) {
            emptySet()
        } else {
            filteredItems.map { it.id }.toSet()
        }
    }
    val deleteSelected = {
        if (selectedIds.isNotEmpty()) {
            showBatchDeleteDialog = true
        }
    }
    val moveSelected = {
        if (selectedIds.isNotEmpty()) {
            showBatchMoveCategoryDialog = true
        }
    }
    val favoriteSelected = {
        val selectedItems = allItems.filter { it.id in selectedIds }
        if (selectedItems.isNotEmpty()) {
            val shouldFavorite = selectedItems.any { !it.isFavorite }
            selectedItems.forEach { item ->
                if (item.isFavorite == shouldFavorite) return@forEach
                when (item.itemType) {
                    ItemType.BANK_CARD -> bankCardViewModel.toggleFavorite(item.id)
                    ItemType.DOCUMENT -> documentViewModel.toggleFavorite(item.id)
                    ItemType.BILLING_ADDRESS -> billingAddressViewModel.toggleFavorite(item.id)
                    else -> Unit
                }
            }
        }
    }

    LaunchedEffect(isSelectionMode, selectedIds, filteredItems, walletStacks?.isNotEmpty()) {
        if (!isSelectionMode) showCreateStackDialog = false
        onStackActionChange(
            if (isSelectionMode && (selectedIds.size >= 2 ||
                    selectedIds.isNotEmpty() && !walletStacks.isNullOrEmpty())) {
                {
                    if (walletStacks.isNullOrEmpty()) {
                        val members = allWalletItems.filter { it.id in selectedIds }.map(WalletListItem::id)
                        saveWalletStack(
                            action = { walletStackRepository.create(members) },
                            onSuccess = { exitSelection() }
                        )
                    } else {
                        showCreateStackDialog = true
                    }
                }
            } else null
        )
        onBankCardSelectionModeChange(
            isSelectionMode,
            selectedIds.size,
            exitSelection,
            selectAll,
            deleteSelected,
            favoriteSelected,
            moveSelected
        )
        onSelectionModeChange(
            isSelectionMode,
            selectedIds.size,
            exitSelection,
            selectAll,
            moveSelected,
            deleteSelected
        )
    }

    val topBarTitle = when (val filter = selectedCategoryFilter) {
        UnifiedCategoryFilterSelection.All -> stringResource(R.string.nav_card_wallet)
        UnifiedCategoryFilterSelection.Local -> stringResource(R.string.filter_monica)
        UnifiedCategoryFilterSelection.Starred -> stringResource(R.string.filter_starred)
        UnifiedCategoryFilterSelection.Uncategorized -> stringResource(R.string.filter_uncategorized)
        UnifiedCategoryFilterSelection.LocalStarred ->
            "${stringResource(R.string.filter_monica)} · ${stringResource(R.string.filter_starred)}"
        UnifiedCategoryFilterSelection.LocalUncategorized ->
            "${stringResource(R.string.filter_monica)} · ${stringResource(R.string.filter_uncategorized)}"
        is UnifiedCategoryFilterSelection.Custom ->
            categories.find { it.id == filter.categoryId }?.name ?: stringResource(R.string.unknown_category)
        is UnifiedCategoryFilterSelection.KeePassDatabaseFilter ->
            keepassDatabases.find { it.id == filter.databaseId }?.name ?: stringResource(R.string.filter_keepass)
        is UnifiedCategoryFilterSelection.KeePassGroupFilter ->
            decodeKeePassPathForDisplay(filter.groupPath)
        is UnifiedCategoryFilterSelection.KeePassDatabaseStarredFilter -> {
            val name = keepassDatabases.find { it.id == filter.databaseId }?.name ?: stringResource(R.string.filter_keepass)
            "$name · ${stringResource(R.string.filter_starred)}"
        }
        is UnifiedCategoryFilterSelection.KeePassDatabaseUncategorizedFilter -> {
            val name = keepassDatabases.find { it.id == filter.databaseId }?.name ?: stringResource(R.string.filter_keepass)
            "$name · ${stringResource(R.string.filter_uncategorized)}"
        }
        is UnifiedCategoryFilterSelection.MdbxDatabaseFilter ->
            mdbxDatabases.find { it.id == filter.databaseId }?.name ?: "MDBX"
        is UnifiedCategoryFilterSelection.MdbxFolderFilter ->
            mdbxDatabases.find { it.id == filter.databaseId }?.name ?: "MDBX"
        is UnifiedCategoryFilterSelection.BitwardenVaultFilter ->
            stringResource(R.string.filter_bitwarden)
        is UnifiedCategoryFilterSelection.BitwardenFolderFilter ->
            stringResource(R.string.filter_bitwarden)
        is UnifiedCategoryFilterSelection.BitwardenVaultStarredFilter -> {
            "${stringResource(R.string.filter_bitwarden)} · ${stringResource(R.string.filter_starred)}"
        }
        is UnifiedCategoryFilterSelection.BitwardenVaultUncategorizedFilter -> {
            "${stringResource(R.string.filter_bitwarden)} · ${stringResource(R.string.filter_uncategorized)}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
    ) {
        ExpressiveTopBar(
            title = topBarTitle,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            isSearchExpanded = isSearchExpanded,
            onSearchExpandedChange = { expanded ->
                isSearchExpanded = expanded
                if (!expanded) {
                    searchQuery = ""
                }
            },
            searchHint = stringResource(R.string.topbar_search_hint),
            onActionPillBoundsChanged = { bounds -> categoryPillBoundsInWindow = bounds },
            actions = {
                if (appSettings.categorySelectionUiMode == takagi.ru.monica.data.CategorySelectionUiMode.CHIP_MENU) {
                    IconButton(onClick = { showCategoryFilterDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = stringResource(R.string.category)
                        )
                    }
                } else {
                    IconButton(onClick = { showCategoryFilterDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = stringResource(R.string.category)
                        )
                    }
                }
                IconButton(onClick = { isSearchExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.search)
                    )
                }
                Box {
                    IconButton(onClick = { showTopActionsMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.more_options)
                        )
                    }
                    if (appSettings.categorySelectionUiMode == takagi.ru.monica.data.CategorySelectionUiMode.CHIP_MENU) {
                        UnifiedCategoryFilterChipMenuDropdown(
                            expanded = showCategoryFilterDialog,
                            onDismissRequest = { showCategoryFilterDialog = false },
                            offset = UnifiedCategoryFilterChipMenuOffset
                        ) {
                            UnifiedCategoryFilterChipMenu(
                                visible = true,
                                onDismiss = { showCategoryFilterDialog = false },
                                selected = selectedCategoryFilter,
                                onSelect = { selection -> selectedCategoryFilter = selection },
                                categories = categories,
                                keepassDatabases = keepassDatabases,
                                mdbxDatabases = mdbxDatabases,
                                bitwardenVaults = bitwardenVaults,
                                getBitwardenFolders = { vaultId -> database.bitwardenFolderDao().getFoldersByVaultFlow(vaultId) },
                                getKeePassGroups = getKeePassGroups,
                                getMdbxFolders = passwordViewModel::getMdbxFolders,
                                refreshMdbxFolders = { passwordViewModel.refreshMdbxFolders(it) },
                                categoryEditMode = categoryMgmt.categoryEditMode,
                                onRequestCategoryAction = { categoryMgmt.categoryActionTarget = it },
                                onExternalFolderChanged = { target ->
                                    when (target) {
                                        is takagi.ru.monica.repository.ExternalFolderTarget.KeePass -> scope.launch {
                                            keepassBridge.listLegacyGroups(target.databaseId).getOrNull()?.let { groups ->
                                                keepassGroupFlows[target.databaseId]?.value = groups
                                            }
                                        }
                                        is takagi.ru.monica.repository.ExternalFolderTarget.Mdbx -> passwordViewModel.refreshMdbxFolders(target.databaseId)
                                        is takagi.ru.monica.repository.ExternalFolderTarget.Bitwarden -> Unit
                                    }
                                },
                                typeQuickFilters = cardWalletTypeQuickFilters(
                                    currentTab = currentTab,
                                    onTabSelected = { tab ->
                                        onTabSelected(tab)
                                        showCategoryFilterDialog = false
                                    }
                                ),
                                trailingContent = {
                                    CategoryManagementTrailingContent(
                                        state = categoryMgmt,
                                        categories = categories,
                                        keepassDatabases = keepassDatabases,
                                        bitwardenVaults = bitwardenVaults,
                                        getBitwardenFolders = { vaultId -> database.bitwardenFolderDao().getFoldersByVaultFlow(vaultId) },
                                        getKeePassGroups = getKeePassGroups,
                                        passwordViewModel = passwordViewModel,
                                        onDismissFilterSheet = { showCategoryFilterDialog = false }
                                    )
                                }
                            )
                        }
                    }
                    PasswordTopActionsDropdownMenu(
                        expanded = showTopActionsMenu,
                        showNearbySync = selectedCategoryFilter.showsNearbySyncMenu(),
                        onDismissRequest = { showTopActionsMenu = false }
                    ) {
                        DatabaseManagerMenuItem(selectedCategoryFilter.managerDatabase()) { showTopActionsMenu = false }

                            if (showStandaloneSettingsEntry) {
                                TopActionsMenuItem(
                                    text = { Text(stringResource(R.string.nav_settings)) },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = {
                                        showTopActionsMenu = false
                                        onOpenStandaloneSettings()
                                    }
                                )
                            }
                            // CHIP_MENU 模式下类型筛选已并入快捷筛选，避免重复入口
                            if (appSettings.categorySelectionUiMode != takagi.ru.monica.data.CategorySelectionUiMode.CHIP_MENU) {
                            TopActionsMenuItem(
                                text = { Text(stringResource(R.string.filter_all)) },
                                leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null) },
                                trailingIcon = {
                                    if (currentTab == CardWalletTab.ALL) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    showTopActionsMenu = false
                                    onTabSelected(CardWalletTab.ALL)
                                }
                            )
                            TopActionsMenuItem(
                                text = { Text(stringResource(R.string.nav_bank_cards_short)) },
                                leadingIcon = { Icon(Icons.Default.CreditCard, contentDescription = null) },
                                trailingIcon = {
                                    if (currentTab == CardWalletTab.BANK_CARDS) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    showTopActionsMenu = false
                                    onTabSelected(CardWalletTab.BANK_CARDS)
                                }
                            )
                            TopActionsMenuItem(
                                text = { Text(stringResource(R.string.nav_documents_short)) },
                                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                trailingIcon = {
                                    if (currentTab == CardWalletTab.DOCUMENTS) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    showTopActionsMenu = false
                                    onTabSelected(CardWalletTab.DOCUMENTS)
                                }
                            )
                            TopActionsMenuItem(
                                text = { Text(stringResource(R.string.billing_address)) },
                                leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                trailingIcon = {
                                    if (currentTab == CardWalletTab.BILLING_ADDRESSES) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    showTopActionsMenu = false
                                    onTabSelected(CardWalletTab.BILLING_ADDRESSES)
                                }
                            )
                            listOf(CardWalletTab.MEMBERSHIP_CARDS to R.string.wallet_membership_card,
                                CardWalletTab.REWARDS_CARDS to R.string.wallet_rewards_card,
                                CardWalletTab.TRAVEL_PASSES to R.string.wallet_travel_pass).forEach { (tab, label) ->
                                TopActionsMenuItem(text = { Text(stringResource(label)) },
                                    trailingIcon = { if (currentTab == tab) Icon(Icons.Default.Check, null) },
                                    onClick = { showTopActionsMenu = false; onTabSelected(tab) })
                            }
                            }
                            if (selectedBitwardenVaultId != null) {
                                TopActionsMenuItem(
                                    text = {
                                        Text(
                                            if (isTopBarSyncing) {
                                                "${stringResource(R.string.sync_status_syncing_short)}..."
                                            } else {
                                                stringResource(R.string.sync_bitwarden_database_menu)
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        if (isTopBarSyncing) {
                                            androidx.compose.material3.CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Default.Sync, contentDescription = null)
                                        }
                                    },
                                    enabled = !isTopBarSyncing,
                                    onClick = {
                                        if (isTopBarSyncing) return@TopActionsMenuItem
                                        val vaultId = selectedBitwardenVaultId ?: return@TopActionsMenuItem
                                        showTopActionsMenu = false
                                        bitwardenViewModel?.requestManualSync(vaultId)
                                    }
                                )
                            }
                            TopActionsMenuItem(
                                text = { Text(stringResource(R.string.timeline_trash_title)) },
                                leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                                onClick = {
                                    showTopActionsMenu = false
                                    exitSelection()
                                    onOpenTrash()
                                }
                            )
                        }
                    }
            }
        )

        val contentPullOffset = currentOffset.toInt()

        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                PullSearchHint(
                    currentOffset = currentOffset,
                    triggerDistance = searchTriggerDistance,
                    text = stringResource(
                        when {
                            pullAction.isBitwardenSyncing -> R.string.pull_syncing_bitwarden
                            pullAction.syncHintArmed -> R.string.pull_release_to_sync_bitwarden
                            else -> R.string.pull_release_to_search
                        }
                    ),
                )
                when {
                    initialRenderState == InitialListRenderState.Loading -> LoadingIndicator()
                    initialRenderState == InitialListRenderState.Empty -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, contentPullOffset) }
                                .pointerInput(isSearchExpanded) {
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { _, dragAmount -> pullAction.onVerticalDrag(dragAmount) },
                                        onDragEnd = pullAction.onDragEnd,
                                        onDragCancel = pullAction.onDragCancel,
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when (currentTab) {
                                CardWalletTab.BANK_CARDS -> EmptyState(
                                    icon = Icons.Default.CreditCard,
                                    title = stringResource(R.string.no_bank_cards_title),
                                    description = stringResource(R.string.no_bank_cards_description)
                                )

                                CardWalletTab.DOCUMENTS -> EmptyState(
                                    icon = Icons.Default.Description,
                                    title = stringResource(R.string.no_documents_title),
                                    description = stringResource(R.string.no_documents_description)
                                )

                                CardWalletTab.BILLING_ADDRESSES -> EmptyState(
                                    icon = Icons.Default.Home,
                                    title = stringResource(R.string.billing_address),
                                    description = stringResource(R.string.billing_address_empty)
                                )

                                CardWalletTab.MEMBERSHIP_CARDS, CardWalletTab.REWARDS_CARDS, CardWalletTab.TRAVEL_PASSES -> EmptyState(
                                    icon = Icons.Default.Badge,
                                    title = stringResource(when (currentTab) {
                                        CardWalletTab.MEMBERSHIP_CARDS -> R.string.wallet_membership_card
                                        CardWalletTab.REWARDS_CARDS -> R.string.wallet_rewards_card
                                        else -> R.string.wallet_travel_pass
                                    }), description = stringResource(R.string.no_documents_description))
                                CardWalletTab.ALL -> EmptyState(
                                    icon = Icons.Default.CreditCard,
                                    title = stringResource(R.string.nav_card_wallet),
                                    description = if (searchQuery.isBlank()) {
                                        stringResource(R.string.no_bank_cards_description)
                                    } else {
                                        stringResource(R.string.passkey_no_search_results_hint)
                                    }
                                )
                            }
                        }
                    }

                    else -> {
                        val walletFilterKey = CardWalletListFilterKey(
                            tab = currentTab,
                            query = searchQuery.trim(),
                            categoryFilter = selectedCategoryFilter
                        )
                        var localFilteredItems by remember { mutableStateOf(filteredItems) }
                        var appliedWalletFilterKey by remember {
                            mutableStateOf<CardWalletListFilterKey?>(null)
                        }
                        var walletIsDragging by remember { mutableStateOf(false) }
                        var pendingDragViewport by remember { mutableStateOf<Pair<Int, Int>?>(null) }
                        var walletDragBaseOrderIds by remember { mutableStateOf<List<Long>?>(null) }
                        var pendingWalletOrderIds by remember { mutableStateOf<List<Long>?>(null) }
                        val stackProjection by rememberWalletStackEntries(
                            localFilteredItems, walletStacks.orEmpty(),
                            showIndividualCards = searchQuery.isNotBlank(),
                            selectionMode = isSelectionMode
                        )
                        // Membership is prepared off-thread, but drag order must update in this frame.
                        val reduceMotion = !takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled.current
                        val reveals = rememberWalletReveals(expandedSelectionStackIds, isSelectionMode && !reduceMotion)
                        val transitioning = reveals.keys.toSet()
                        val transitionRowLimit = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / 48 + 2
                        val displayItems = remember(stackProjection.entries, localFilteredItems, expandedSelectionStackIds, transitioning, transitionRowLimit) {
                            if (stackProjection.selectionMode) {
                                prepareWalletSelectionEntries(stackProjection.entries, localFilteredItems, expandedSelectionStackIds,
                                    transitioning, transitionRowLimit)
                            } else orderWalletIndependentEntries(stackProjection.entries, localFilteredItems)
                        }
                        SideEffect {
                            pendingDragViewport?.let { (index, offset) ->
                                // Apply with the reordered rows. A request before composition can
                                // be consumed by the old projection and follow the old first key.
                                listState.requestScrollToItem(index, offset)
                                pendingDragViewport = null
                            }
                        }
                        val captureSelectionScrollAnchor = rememberWalletSelectionScrollAnchor(
                            listState, displayItems, isSelectionMode, stackProjection.selectionMode
                        )
                        // Lists are immutable snapshots. Use identity tokens as effect keys so
                        // scrolling does not repeatedly compare every wallet item by value.
                        val filteredItemsToken = System.identityHashCode(filteredItems)
                        val allWalletItemsToken = System.identityHashCode(allWalletItems)
                        val pendingWalletOrderToken = pendingWalletOrderIds?.let {
                            System.identityHashCode(it)
                        } ?: 0

                        val reorderableLazyListState = rememberReorderableLazyListState(
                            listState, scroller = rememberDirectReorderScroller(listState)
                        ) { from, to ->
                            if (isSelectionMode) {
                                val reordered = reorderWalletSelectionCards(
                                    localFilteredItems,
                                    displayItems.firstOrNull { it.key == from.key },
                                    displayItems.firstOrNull { it.key == to.key }?.let { target ->
                                        if (target is WalletStackListEntry.Single && target.selectionStackId != null) {
                                            displayItems.firstOrNull { it.key == "stack:${target.selectionStackId}" }
                                        } else target
                                    }
                                )
                                if (reordered !== localFilteredItems) {
                                    pendingDragViewport = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                                    localFilteredItems = reordered
                                }
                            }
                        }

                        LaunchedEffect(
                            filteredItemsToken,
                            allWalletItemsToken,
                            walletFilterKey,
                            walletIsDragging,
                            pendingWalletOrderToken
                        ) {
                            if (appliedWalletFilterKey != walletFilterKey) {
                                localFilteredItems = filteredItems
                                appliedWalletFilterKey = walletFilterKey
                                pendingWalletOrderIds = null
                                walletDragBaseOrderIds = null
                                return@LaunchedEffect
                            }
                            if (walletIsDragging) return@LaunchedEffect

                            val reconciledItems = pendingWalletOrderIds?.let { preferredOrder ->
                                orderItemsByIds(filteredItems, preferredOrder, WalletListItem::id)
                            } ?: filteredItems
                            if (reconciledItems != localFilteredItems) {
                                localFilteredItems = reconciledItems
                            }

                            val pendingOrderIds = pendingWalletOrderIds ?: return@LaunchedEffect
                            val persistedOrderIds = allWalletItems.map(WalletListItem::id)
                            val persistedSortOrders = allWalletItems.associate { walletItem ->
                                walletItem.id to walletItem.item.sortOrder
                            }
                            val writeBackFinished = persistedOrderIds == pendingOrderIds ||
                                pendingOrderIds.withIndex().all { (index, id) ->
                                    persistedSortOrders[id] == index
                                }
                            if (writeBackFinished) {
                                pendingWalletOrderIds = null
                            }
                        }

                        LaunchedEffect(reorderableLazyListState.isAnyItemDragging) {
                            if (reorderableLazyListState.isAnyItemDragging) {
                                if (!walletIsDragging) {
                                    walletDragBaseOrderIds = allWalletItems.map(WalletListItem::id)
                                    walletIsDragging = true
                                }
                            } else if (walletIsDragging) {
                                if (isSelectionMode) {
                                    val baseOrderIds = walletDragBaseOrderIds
                                        ?: allWalletItems.map(WalletListItem::id)
                                    val baseOrderIdSet = baseOrderIds.toSet()
                                    val stableBaseOrderIds = baseOrderIds + allWalletItems
                                        .map(WalletListItem::id)
                                        .filterNot { id -> id in baseOrderIdSet }
                                    val mergedIds = mergeVisibleWalletOrder(
                                        allItemIds = stableBaseOrderIds,
                                        reorderedVisibleItemIds = localFilteredItems.map(WalletListItem::id)
                                    )
                                    val currentItemsById = allWalletItems.associateBy(WalletListItem::id)
                                    val newOrders = mergedIds.mapIndexedNotNull { index, id ->
                                        val walletItem = currentItemsById[id] ?: return@mapIndexedNotNull null
                                        if (walletItem.item.sortOrder == index) null else id to index
                                    }
                                    if (newOrders.isNotEmpty()) {
                                        // 三种类型共用 SecureItemRepository；一次写入可避免
                                        // 多次 Flow 失效把刚完成的本地拖动顺序拉回旧状态。
                                        pendingWalletOrderIds = mergedIds
                                        val save = bankCardViewModel.updateSortOrders(newOrders)
                                        scope.launch {
                                            if (!save.await()) {
                                                if (pendingWalletOrderIds === mergedIds) pendingWalletOrderIds = null
                                                android.widget.Toast.makeText(context, R.string.save_failed, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                                walletDragBaseOrderIds = null
                                walletIsDragging = false
                            }
                        }

                        HighRefreshDuringMotion(reorderableLazyListState.isAnyItemDragging && !reduceMotion)
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, contentPullOffset) }
                                .then(pullAction.gestureModifier),
                            userScrollEnabled = expandedStackId == null,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            items(
                                displayItems,
                                key = { it.key },
                                contentType = {
                                    when (it) {
                                        is WalletStackListEntry.Stack -> "stack"
                                        is WalletStackListEntry.SelectionHeader -> "selection_header"
                                        is WalletStackListEntry.Single -> it.card.type
                                    }
                                }
                            ) { displayItem ->
                                if (displayItem is WalletStackListEntry.SelectionHeader) {
                                    val stack = displayItem.stack
                                    val header = if (stack != null) {
                                        displayItem.copy(stack = stack.copy(
                                            coverId = stackCoverOverrides[stack.id] ?: stack.coverId
                                        ))
                                    } else displayItem
                                    ReorderableItem(
                                        reorderableLazyListState,
                                        key = header.key,
                                        enabled = stack != null,
                                        animateItemModifier = if (reduceMotion) Modifier else Modifier.animateItem()
                                    ) { isDragging ->
                                        WalletSelectionSectionHeader(
                                            entry = header,
                                            selectedIds = selectedIds,
                                            onToggleSelection = {
                                                selectedIds = toggleWalletSelectionGroup(selectedIds, header)
                                                isSelectionMode = true
                                            },
                                            onManageStack = { managedStackId = stack?.id },
                                            onToggleExpanded = if (stack == null) null else {
                                                {
                                                    if (!reduceMotion) reveals.getOrPut(stack.id) {
                                                        Animatable(if (header.collapsed) 0f else 1f)
                                                    }
                                                    expandedSelectionStackIds = if (header.collapsed) {
                                                        expandedSelectionStackIds + stack.id
                                                    } else expandedSelectionStackIds - stack.id
                                                }
                                            },
                                            modifier = Modifier
                                                .padding(bottom = if (header.collapsed) 12.dp else 0.dp)
                                                .walletDragLift(isDragging, stack != null && !reduceMotion, RoundedCornerShape(24.dp))
                                                .then(if (stack != null) Modifier.longPressDraggableHandle() else Modifier)
                                        )
                                    }
                                    return@items
                                }
                                if (displayItem is WalletStackListEntry.Stack) {
                                    val coverId = stackCoverOverrides[displayItem.stack.id] ?: displayItem.stack.coverId
                                    val visibleStack = displayItem.copy(stack = displayItem.stack.copy(coverId = coverId))
                                    WalletStackCard(
                                        entry = visibleStack,
                                        onClick = {
                                            scope.launch {
                                                listState.stopScroll()
                                                focusedStackCardId = coverId
                                                animateStackEntrance = true
                                                hasOpenedStackDetail = false
                                                stackCoverRevealed = false
                                                expandedStackId = displayItem.stack.id
                                            }
                                        },
                                        onLongClick = {
                                            if (!isSelectionMode) {
                                                captureSelectionScrollAnchor(displayItem.key, visibleStack.cover.id)
                                            }
                                            selectedIds = displayItem.cards.map(WalletListItem::id).toSet()
                                            isSelectionMode = true
                                        },
                                        onManage = { managedStackId = displayItem.stack.id },
                                        // Keep the settled list coordinate while a card detail is covering the wallet.
                                        // During the detail transition the list is translated; recording
                                        // that transient window position makes the stack return a few
                                        // pixels down/right after the detail is dismissed.
                                        onCoverBounds = { bounds ->
                                            if (!isWalletDetailVisible) {
                                                stackCoverBounds[displayItem.stack.id] = bounds
                                            }
                                        },
                                        coverVisible = expandedStackId != displayItem.stack.id || stackCoverRevealed ||
                                            (isWalletDetailVisible && hasOpenedStackDetail),
                                        controlsVisible = expandedStackId != displayItem.stack.id ||
                                            (isWalletDetailVisible && hasOpenedStackDetail),
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                    return@items
                                }
                                val walletItem = (displayItem as WalletStackListEntry.Single).card
                                val item = walletItem.item
                                val canDrag = isSelectionMode && displayItem.selectionStackId == null
                                // Placement animation and drag z-index must belong to the lazy row.
                                ReorderableItem(
                                    reorderableLazyListState,
                                    key = displayItem.key,
                                    enabled = canDrag,
                                    animateItemModifier = if (reduceMotion) Modifier else Modifier.animateItem()
                                ) { isDragging ->
                                    val shape = if (walletItem.type == WalletListItemType.BANK_CARD)
                                        takagi.ru.monica.ui.components.BankCardShape else MonicaItemCardShape
                                    WalletSelectionCardFrame(entry = displayItem, modifier = Modifier
                                        .walletDragLift(isDragging, canDrag && !reduceMotion, shape)
                                        .testTag("wallet_card_${walletItem.id}")
                                        .walletMemberReveal(displayItem.selectionStackId?.let { reveals[it] })) {
                                        val isSelected = selectedIds.contains(walletItem.id)
                                        val toggleSelection = {
                                            if (!isSelectionMode) {
                                                captureSelectionScrollAnchor(displayItem.key, item.id)
                                            }
                                            val nextSelectedIds = when {
                                                !isSelectionMode -> setOf(item.id)
                                                isSelected -> selectedIds - item.id
                                                else -> selectedIds + item.id
                                            }
                                            selectedIds = nextSelectedIds
                                            isSelectionMode = true
                                        }
                                        val cardModifier = if (canDrag) {
                                            Modifier.longPressDraggableHandle()
                                        } else {
                                            Modifier
                                        }

                                        // Keep row spacing outside the swipe surface so its background
                                        // cannot show below the card face as an extra stacked layer.
                                        SwipeActions(
                                            onSwipeLeft = { itemToDelete = item },
                                            onSwipeRight = toggleSelection,
                                            isSwiped = isSelected,
                                            enabled = !isDragging,
                                            allowSwipeLeft = !isSelectionMode,
                                            allowSwipeRight = true,
                                            cardShape = shape,
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                        ) {
                                            when (walletItem.type) {
                                                WalletListItemType.BANK_CARD -> BankCardCard(
                                                    item = item,
                                                    useMatchedFace = true,
                                                    onClick = {
                                                        if (isSelectionMode) {
                                                            toggleSelection()
                                                        } else {
                                                            onCardClick(item.id)
                                                        }
                                                    },
                                                    onDelete = { itemToDelete = item },
                                                    onToggleFavorite = { id, _ -> bankCardViewModel.toggleFavorite(id) },
                                                    isSelectionMode = isSelectionMode,
                                                    isSelected = isSelected,
                                                    onLongClick = toggleSelection,
                                                    modifier = cardModifier,
                                                    cardData = walletItem.bankCardData
                                                )

                                                WalletListItemType.DOCUMENT -> DocumentCard(
                                                    item = item,
                                                    useMatchedFace = true,
                                                    onClick = {
                                                        if (isSelectionMode) {
                                                            toggleSelection()
                                                        } else {
                                                            onDocumentClick(item.id)
                                                        }
                                                    },
                                                    onDelete = { itemToDelete = item },
                                                    onToggleFavorite = { id, _ -> documentViewModel.toggleFavorite(id) },
                                                    isSelectionMode = isSelectionMode,
                                                    isSelected = isSelected,
                                                    onLongClick = toggleSelection,
                                                    modifier = cardModifier,
                                                    documentData = walletItem.documentData
                                                )

                                                WalletListItemType.BILLING_ADDRESS -> BillingAddressCard(
                                                    item = item,
                                                    useMatchedFace = true,
                                                    onClick = {
                                                        if (isSelectionMode) {
                                                            toggleSelection()
                                                        } else {
                                                            onBillingAddressClick(item.id)
                                                        }
                                                    },
                                                    onDelete = { itemToDelete = item },
                                                    onToggleFavorite = { id, _ -> billingAddressViewModel.toggleFavorite(id) },
                                                    isSelectionMode = isSelectionMode,
                                                    isSelected = isSelected,
                                                    onLongClick = toggleSelection,
                                                    modifier = cardModifier,
                                                    addressData = walletItem.billingAddressData
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item { Box(modifier = Modifier.height(80.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (expandedStack != null && !(isWalletDetailVisible && hasOpenedStackDetail)) {
        WalletStackBrowser(
            entry = expandedStack,
            layeredState = layeredStack,
            originBounds = expandedStackPreview?.originBounds,
            initialCardId = focusedStackCardId ?: expandedStack.cover.id,
            returningFromDetail = hasOpenedStackDetail && !isWalletDetailVisible,
            animatePaneOpen = onEditStackCard == null,
            detailContent = if (onEditStackCard == null) null else { card, back ->
                val edit: (Long) -> Unit = { onEditStackCard(card) }
                when (card.type) {
                    WalletListItemType.BANK_CARD -> BankCardDetailScreen(bankCardViewModel, card.id, back, edit)
                    WalletListItemType.DOCUMENT -> DocumentDetailScreen(documentViewModel, card.id, back, edit)
                    WalletListItemType.BILLING_ADDRESS -> BillingAddressDetailScreen(billingAddressViewModel, card.id, back, edit)
                }
            },
            animateEntrance = animateStackEntrance,
            loopEnabled = appSettings.walletStackLoopEnabled,
            reduceAnimations = appSettings.reduceAnimations,
            onOpened = { animateStackEntrance = false },
            onFocusedCardChanged = { focusedStackCardId = it },
            onCollapseStart = { cardId ->
                val stackId = expandedStack.stack.id
                stackCoverOverrides[stackId] = cardId
                scope.launch {
                    try {
                        walletStackRepository.setCover(stackId, cardId)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, R.string.wallet_stack_save_error, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRevealCover = { stackCoverRevealed = true },
            onDismiss = {
                expandedStackId = null
                stackCoverRevealed = false
            },
            onOpenCard = { card ->
                focusedStackCardId = card.id
                if (onEditStackCard != null) {
                    onStackDetailOpened(card)
                } else {
                    hasOpenedStackDetail = true
                    when (card.type) {
                        WalletListItemType.BANK_CARD -> onCardClick(card.id)
                        WalletListItemType.DOCUMENT -> onDocumentClick(card.id)
                        WalletListItemType.BILLING_ADDRESS -> onBillingAddressClick(card.id)
                    }
                }
            },
            onReorder = { ids ->
                walletStackRepository.reorderVisible(expandedStack.stack.id, ids)
            },
            onManage = { managedStackId = expandedStack.stack.id }
        )
    }
    if (showCreateStackDialog && isSelectionMode) {
        val selectedWalletIds = allWalletItems.filter { it.id in selectedIds }.map(WalletListItem::id)
        WalletStackCreateDialog(
            selectedCount = selectedWalletIds.size,
            stacks = walletStacks.orEmpty(),
            cardsById = remember(allWalletItems) { allWalletItems.associateBy(WalletListItem::id) },
            saving = isSavingStack,
            onCreate = {
                saveWalletStack(
                    action = { walletStackRepository.create(selectedWalletIds) },
                    onSuccess = { showCreateStackDialog = false; exitSelection() }
                )
            },
            onAdd = { stackId ->
                saveWalletStack(
                    action = { walletStackRepository.addMembers(stackId, selectedWalletIds) },
                    onSuccess = { showCreateStackDialog = false; exitSelection() }
                )
            },
            onDismiss = { showCreateStackDialog = false }
        )
    }
    walletStacks?.firstOrNull { it.id == managedStackId }?.let { stack ->
        WalletStackManageDialog(
            stack = stack,
            cardsById = remember(allWalletItems) { allWalletItems.associateBy(WalletListItem::id) },
            saving = isSavingStack,
            onSave = { ids ->
                saveWalletStack(
                    action = { walletStackRepository.updateStack(stack.id, ids) },
                    onSuccess = { managedStackId = null; stackCoverOverrides.remove(stack.id) }
                )
            },
            onDissolve = {
                saveWalletStack(
                    action = { walletStackRepository.dissolve(stack.id) },
                    onSuccess = {
                        managedStackId = null
                        if (expandedStackId == stack.id) expandedStackId = null
                        stackCoverOverrides.remove(stack.id)
                    }
                )
            },
            onDismiss = { managedStackId = null }
        )
    }

    itemToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = {
                Text(
                    stringResource(
                        when (item.itemType) {
                            ItemType.BANK_CARD -> R.string.delete_bank_card_title
                            ItemType.DOCUMENT -> R.string.delete_document_title
                            ItemType.BILLING_ADDRESS -> R.string.delete_billing_address_title
                            else -> R.string.delete
                        }
                    )
                )
            },
            text = {
                Text(
                    stringResource(
                        when (item.itemType) {
                            ItemType.BANK_CARD -> R.string.delete_bank_card_message
                            ItemType.DOCUMENT -> R.string.delete_document_message
                            ItemType.BILLING_ADDRESS -> R.string.delete_billing_address_list_message
                            else -> R.string.delete_bank_card_message
                        },
                        item.title
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    requestDeleteVerification(setOf(item.id))
                    itemToDelete = null
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showBatchDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text(stringResource(R.string.batch_delete_title)) },
            text = { Text(stringResource(R.string.batch_delete_message, selectedIds.size)) },
            confirmButton = {
                TextButton(onClick = {
                    requestDeleteVerification(selectedIds)
                    showBatchDeleteDialog = false
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showVerifyDialog) {
        val deletionIds = remember { verifyDeleteIds.toSet() }
        val skipIdentityVerification = appSettings.disablePasswordVerification
        val biometricAction = if (
            !skipIdentityVerification &&
            activity != null &&
            appSettings.biometricEnabled &&
            biometricHelper.isBiometricAvailable()
        ) {
            {
                biometricHelper.authenticate(
                    activity = activity,
                    title = screenStrings.get(R.string.verify_identity),
                    subtitle = screenStrings.get(R.string.verify_to_delete),
                    onSuccess = {
                        performDelete(verifyDeleteIds)
                        verifyDeleteIds = emptySet()
                        showVerifyDialog = false
                    },
                    onError = { error ->
                        android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_SHORT).show()
                    },
                    onFailed = {}
                )
            }
        } else {
            null
        }

        if (skipIdentityVerification) {
            M3IdentityVerifyDialog(
                title = stringResource(R.string.verify_identity),
                message = if (deletionIds.size > 1) {
                    stringResource(R.string.batch_delete_message, deletionIds.size)
                } else {
                    stringResource(R.string.verify_identity_to_delete)
                },
                passwordValue = "",
                onPasswordChange = {},
                onDismiss = {
                    showVerifyDialog = false
                    verifyDeleteIds = emptySet()
                },
                onConfirm = {
                    performDelete(deletionIds)
                    verifyDeleteIds = emptySet()
                    showVerifyDialog = false
                },
                confirmText = stringResource(R.string.delete),
                destructiveConfirm = true,
                requireIdentityVerification = false,
            )
        } else {
            SecondaryPasswordVerificationDialog(
                manager = securityManager,
                title = stringResource(R.string.verify_identity),
                message = if (deletionIds.size > 1) {
                    stringResource(R.string.batch_delete_message, deletionIds.size)
                } else {
                    stringResource(R.string.verify_identity_to_delete)
                },
                onDismiss = {
                    showVerifyDialog = false
                    verifyDeleteIds = emptySet()
                },
                onSuccess = {
                    performDelete(deletionIds)
                    verifyDeleteIds = emptySet()
                    showVerifyDialog = false
                },
                isRequestCurrent = { showVerifyDialog && verifyDeleteIds == deletionIds },
                confirmText = stringResource(R.string.delete),
                icon = Icons.Default.Warning,
                destructiveConfirm = true,
                onBiometricClick = biometricAction,
                biometricHintText = if (biometricAction == null) {
                    stringResource(R.string.biometric_not_available)
                } else null,
            )
        }
    }

    if (showBatchMoveCategoryDialog) {
        UnifiedMoveToCategoryBottomSheet(
            visible = true,
            onDismiss = { showBatchMoveCategoryDialog = false },
            initialSource = selectedCategoryFilter.toUnifiedMoveInitialSource(),
            categories = categories,
            keepassDatabases = keepassDatabases,
            mdbxDatabases = mdbxDatabases,
            bitwardenVaults = bitwardenVaults,
            getBitwardenFolders = { vaultId -> database.bitwardenFolderDao().getFoldersByVaultFlow(vaultId) },
            getKeePassGroups = getKeePassGroups,
            getMdbxFolders = passwordViewModel::getMdbxFolders,
            allowCopy = true,
            allowMove = allItems.filter { selectedIds.contains(it.id) }.none { it.isKeePassOwned() },
            onTargetSelected = ::performBatchMove
        )
    }

    CategoryManagementCreateDialog(
        state = categoryMgmt,
        currentFilter = selectedCategoryFilter,
        categories = categories,
        keepassDatabases = keepassDatabases,
        mdbxDatabases = mdbxDatabases,
        bitwardenVaults = bitwardenVaults,
        getKeePassGroups = getKeePassGroups,
        passwordViewModel = passwordViewModel,
        bitwardenRepository = bitwardenRepository,
        keepassBridge = keepassBridge,
        scope = scope
    )
}

private fun encodeCardWalletCategoryFilter(filter: UnifiedCategoryFilterSelection): SavedCategoryFilterState {
    return when (filter) {
        UnifiedCategoryFilterSelection.All -> SavedCategoryFilterState(type = "all")
        UnifiedCategoryFilterSelection.Local -> SavedCategoryFilterState(type = "local")
        UnifiedCategoryFilterSelection.Starred -> SavedCategoryFilterState(type = "starred")
        UnifiedCategoryFilterSelection.Uncategorized -> SavedCategoryFilterState(type = "uncategorized")
        UnifiedCategoryFilterSelection.LocalStarred -> SavedCategoryFilterState(type = "local_starred")
        UnifiedCategoryFilterSelection.LocalUncategorized -> SavedCategoryFilterState(type = "local_uncategorized")
        is UnifiedCategoryFilterSelection.Custom -> SavedCategoryFilterState(type = "custom", primaryId = filter.categoryId)
        is UnifiedCategoryFilterSelection.BitwardenVaultFilter -> SavedCategoryFilterState(type = "bitwarden_vault", primaryId = filter.vaultId)
        is UnifiedCategoryFilterSelection.BitwardenFolderFilter -> SavedCategoryFilterState(type = "bitwarden_folder", primaryId = filter.vaultId, text = filter.folderId)
        is UnifiedCategoryFilterSelection.BitwardenVaultStarredFilter -> SavedCategoryFilterState(type = "bitwarden_vault_starred", primaryId = filter.vaultId)
        is UnifiedCategoryFilterSelection.BitwardenVaultUncategorizedFilter -> SavedCategoryFilterState(type = "bitwarden_vault_uncategorized", primaryId = filter.vaultId)
        is UnifiedCategoryFilterSelection.KeePassDatabaseFilter -> SavedCategoryFilterState(type = "keepass_database", primaryId = filter.databaseId)
        is UnifiedCategoryFilterSelection.KeePassGroupFilter -> SavedCategoryFilterState(
            type = "keepass_group",
            primaryId = filter.databaseId,
            text = filter.groupPath,
            groupUuid = filter.groupUuid
        )
        is UnifiedCategoryFilterSelection.KeePassDatabaseStarredFilter -> SavedCategoryFilterState(type = "keepass_database_starred", primaryId = filter.databaseId)
        is UnifiedCategoryFilterSelection.KeePassDatabaseUncategorizedFilter -> SavedCategoryFilterState(type = "keepass_database_uncategorized", primaryId = filter.databaseId)
        is UnifiedCategoryFilterSelection.MdbxDatabaseFilter -> SavedCategoryFilterState(type = "mdbx_database", primaryId = filter.databaseId)
        else -> SavedCategoryFilterState(type = "all")
    }
}

private val cardWalletCategoryFilterSaver = listSaver<UnifiedCategoryFilterSelection, Any?>(
    save = { filter ->
        val state = encodeCardWalletCategoryFilter(filter)
        listOf(state.type, state.primaryId, state.secondaryId, state.text, state.groupUuid)
    },
    restore = { saved ->
        decodeCardWalletCategoryFilter(
            SavedCategoryFilterState(
                type = saved.getOrNull(0) as? String ?: "all",
                primaryId = saved.getOrNull(1) as? Long,
                secondaryId = saved.getOrNull(2) as? Long,
                text = saved.getOrNull(3) as? String,
                groupUuid = saved.getOrNull(4) as? String
            )
        )
    }
)

private fun decodeCardWalletCategoryFilter(state: SavedCategoryFilterState): UnifiedCategoryFilterSelection {
    return when (state.type) {
        "local" -> UnifiedCategoryFilterSelection.Local
        "starred" -> UnifiedCategoryFilterSelection.Starred
        "uncategorized" -> UnifiedCategoryFilterSelection.Uncategorized
        "local_starred" -> UnifiedCategoryFilterSelection.LocalStarred
        "local_uncategorized" -> UnifiedCategoryFilterSelection.LocalUncategorized
        "custom" -> state.primaryId?.let { UnifiedCategoryFilterSelection.Custom(it) } ?: UnifiedCategoryFilterSelection.All
        "bitwarden_vault" -> state.primaryId?.let { UnifiedCategoryFilterSelection.BitwardenVaultFilter(it) } ?: UnifiedCategoryFilterSelection.All
        "bitwarden_folder" -> {
            val vaultId = state.primaryId
            val folderId = state.text
            if (vaultId != null && !folderId.isNullOrBlank()) {
                UnifiedCategoryFilterSelection.BitwardenFolderFilter(vaultId, folderId)
            } else {
                UnifiedCategoryFilterSelection.All
            }
        }
        "bitwarden_vault_starred" -> state.primaryId?.let { UnifiedCategoryFilterSelection.BitwardenVaultStarredFilter(it) } ?: UnifiedCategoryFilterSelection.All
        "bitwarden_vault_uncategorized" -> state.primaryId?.let { UnifiedCategoryFilterSelection.BitwardenVaultUncategorizedFilter(it) } ?: UnifiedCategoryFilterSelection.All
        "keepass_database" -> state.primaryId?.let { UnifiedCategoryFilterSelection.KeePassDatabaseFilter(it) } ?: UnifiedCategoryFilterSelection.All
        "keepass_group" -> {
            val databaseId = state.primaryId
            val groupPath = state.text
            if (databaseId != null && !groupPath.isNullOrBlank()) {
                UnifiedCategoryFilterSelection.KeePassGroupFilter(databaseId, groupPath, state.groupUuid)
            } else {
                UnifiedCategoryFilterSelection.All
            }
        }
        "keepass_database_starred" -> state.primaryId?.let { UnifiedCategoryFilterSelection.KeePassDatabaseStarredFilter(it) } ?: UnifiedCategoryFilterSelection.All
        "keepass_database_uncategorized" -> state.primaryId?.let { UnifiedCategoryFilterSelection.KeePassDatabaseUncategorizedFilter(it) } ?: UnifiedCategoryFilterSelection.All
        "mdbx_database" -> state.primaryId?.let { UnifiedCategoryFilterSelection.MdbxDatabaseFilter(it) } ?: UnifiedCategoryFilterSelection.All
        else -> UnifiedCategoryFilterSelection.All
    }
}

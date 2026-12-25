package takagi.ru.monica.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.SaveableStateHolder
import takagi.ru.monica.ui.cardwallet.WalletListItem
import takagi.ru.monica.ui.screens.CardWalletScreen
import takagi.ru.monica.ui.screens.CardWalletTab
import takagi.ru.monica.ui.screens.TrashScreen
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.BillingAddressViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel

internal data class CardWalletContentState(
    val currentTab: CardWalletTab,
    val onTabSelected: (CardWalletTab) -> Unit,
    val showTrash: Boolean,
    val onOpenTrash: () -> Unit,
    val onTrashSelectionModeChange: (Boolean) -> Unit,
    val onCardClick: (Long) -> Unit,
    val onDocumentClick: (Long) -> Unit,
    val onBillingAddressClick: (Long) -> Unit,
    val onDocumentSelectionModeChange: (Boolean, Int, () -> Unit, () -> Unit, () -> Unit, () -> Unit) -> Unit,
    val onBankCardSelectionModeChange: (Boolean, Int, () -> Unit, () -> Unit, () -> Unit, () -> Unit, () -> Unit) -> Unit,
    val onStackActionChange: ((() -> Unit)?) -> Unit = {},
    val isDetailVisible: Boolean = false,
    val onStackDetailOpened: (WalletListItem) -> Unit = {},
    val onEditStackCard: ((WalletListItem) -> Unit)? = null,
    val onBitwardenScopeChanged: (Long?) -> Unit = {}
)

@Composable
internal fun CardWalletContent(
    saveableStateHolder: SaveableStateHolder,
    bankCardViewModel: BankCardViewModel,
    documentViewModel: DocumentViewModel,
    billingAddressViewModel: BillingAddressViewModel,
    passwordViewModel: takagi.ru.monica.viewmodel.PasswordViewModel,
    bitwardenViewModel: takagi.ru.monica.bitwarden.viewmodel.BitwardenViewModel? = null,
    state: CardWalletContentState,
    showStandaloneSettingsEntry: Boolean = false,
    onOpenStandaloneSettings: () -> Unit = {}
) {
    if (state.showTrash) {
        TrashScreen(
            showBackButton = true,
            showReturnFab = false,
            onTrashSelectionModeChange = state.onTrashSelectionModeChange
        )
        return
    }
    saveableStateHolder.SaveableStateProvider("card_wallet") {
        CardWalletScreen(
            bankCardViewModel = bankCardViewModel,
            documentViewModel = documentViewModel,
            billingAddressViewModel = billingAddressViewModel,
            passwordViewModel = passwordViewModel,
            bitwardenViewModel = bitwardenViewModel,
            currentTab = state.currentTab,
            onTabSelected = state.onTabSelected,
            onOpenTrash = state.onOpenTrash,
            onCardClick = state.onCardClick,
            onDocumentClick = state.onDocumentClick,
            onBillingAddressClick = state.onBillingAddressClick,
            onSelectionModeChange = state.onDocumentSelectionModeChange,
            onBankCardSelectionModeChange = state.onBankCardSelectionModeChange,
            onStackActionChange = state.onStackActionChange,
            isWalletDetailVisible = state.isDetailVisible,
            onStackDetailOpened = state.onStackDetailOpened,
            onEditStackCard = state.onEditStackCard,
            showStandaloneSettingsEntry = showStandaloneSettingsEntry,
            onOpenStandaloneSettings = onOpenStandaloneSettings,
            onBitwardenScopeChanged = state.onBitwardenScopeChanged
        )
    }
}

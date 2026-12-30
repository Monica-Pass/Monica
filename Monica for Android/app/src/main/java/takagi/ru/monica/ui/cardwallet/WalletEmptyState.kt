package takagi.ru.monica.ui.cardwallet

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import takagi.ru.monica.ui.common.state.ListEmptyState
import takagi.ru.monica.ui.common.state.resolveListEmptyState
import takagi.ru.monica.R
import takagi.ru.monica.ui.components.EmptyState
import takagi.ru.monica.ui.screens.CardWalletTab

internal enum class WalletEmptyIcon { SEARCH, FILTER, CREDIT_CARD, DESCRIPTION, HOME, BADGE }

internal data class WalletEmptySpec(
    val icon: WalletEmptyIcon,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int?,
)

internal fun resolveWalletEmptyState(
    tab: CardWalletTab,
    searchQuery: String,
    isFiltered: Boolean = false
): WalletEmptySpec {
    when (resolveListEmptyState(searchQuery, isFiltered)) {
        ListEmptyState.Search -> return WalletEmptySpec(
            WalletEmptyIcon.SEARCH, R.string.no_results, R.string.passkey_no_search_results_hint
        )
        ListEmptyState.Filtered -> return WalletEmptySpec(WalletEmptyIcon.FILTER, R.string.no_results, null)
        ListEmptyState.Empty -> Unit
    }
    return when (tab) {
        CardWalletTab.BANK_CARDS -> WalletEmptySpec(
            WalletEmptyIcon.CREDIT_CARD, R.string.no_bank_cards_title, R.string.no_bank_cards_description
        )
        CardWalletTab.DOCUMENTS -> WalletEmptySpec(
            WalletEmptyIcon.DESCRIPTION, R.string.no_documents_title, R.string.no_documents_description
        )
        CardWalletTab.BILLING_ADDRESSES -> WalletEmptySpec(
            WalletEmptyIcon.HOME, R.string.billing_address, R.string.billing_address_empty
        )
        CardWalletTab.MEMBERSHIP_CARDS -> WalletEmptySpec(
            WalletEmptyIcon.BADGE, R.string.wallet_membership_card, R.string.wallet_empty_description
        )
        CardWalletTab.REWARDS_CARDS -> WalletEmptySpec(
            WalletEmptyIcon.BADGE, R.string.wallet_rewards_card, R.string.wallet_empty_description
        )
        CardWalletTab.TRAVEL_PASSES -> WalletEmptySpec(
            WalletEmptyIcon.BADGE, R.string.wallet_travel_pass, R.string.wallet_empty_description
        )
        CardWalletTab.ALL -> WalletEmptySpec(
            WalletEmptyIcon.CREDIT_CARD, R.string.nav_card_wallet, R.string.wallet_empty_description
        )
    }
}

@Composable
internal fun WalletEmptyState(tab: CardWalletTab, searchQuery: String, filterLabel: String? = null) {
    val spec = resolveWalletEmptyState(tab, searchQuery, isFiltered = filterLabel != null)
    EmptyState(
        icon = when (spec.icon) {
            WalletEmptyIcon.SEARCH -> Icons.Default.Search
            WalletEmptyIcon.FILTER -> Icons.Default.FilterList
            WalletEmptyIcon.CREDIT_CARD -> Icons.Default.CreditCard
            WalletEmptyIcon.DESCRIPTION -> Icons.Default.Description
            WalletEmptyIcon.HOME -> Icons.Default.Home
            WalletEmptyIcon.BADGE -> Icons.Default.Badge
        },
        title = stringResource(spec.titleRes),
        description = spec.descriptionRes?.let { stringResource(it) } ?: filterLabel.orEmpty(),
    )
}

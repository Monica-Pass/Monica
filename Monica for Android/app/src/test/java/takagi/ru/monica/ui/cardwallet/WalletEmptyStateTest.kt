package takagi.ru.monica.ui.cardwallet

import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.ui.screens.CardWalletTab

class WalletEmptyStateTest {
    @Test fun noSearchResultsAreConsistentAcrossTabs() {
        val expected = WalletEmptySpec(
            WalletEmptyIcon.SEARCH, R.string.no_results, R.string.passkey_no_search_results_hint
        )
        CardWalletTab.entries.forEach { tab ->
            assertEquals(tab.name, expected, resolveWalletEmptyState(tab, "unmatched"))
            assertEquals(tab.name, expected, resolveWalletEmptyState(tab, "  unmatched  "))
        }
    }

    @Test fun clearingSearchInsideAFilterKeepsTheScopeInsteadOfOfferingToAddCards() {
        CardWalletTab.entries.forEach { tab ->
            assertEquals(resolveWalletEmptyState(tab, "missing"), resolveWalletEmptyState(tab, "missing", true))
            assertEquals(WalletEmptySpec(WalletEmptyIcon.FILTER, R.string.no_results, null),
                resolveWalletEmptyState(tab, "  ", true))
        }
    }

    @Test fun clearingQueryRestoresTheTabSpecificEmptyState() {
        val descriptions = mapOf(
            CardWalletTab.BANK_CARDS to R.string.no_bank_cards_description,
            CardWalletTab.DOCUMENTS to R.string.no_documents_description,
            CardWalletTab.BILLING_ADDRESSES to R.string.billing_address_empty,
            CardWalletTab.ALL to R.string.wallet_empty_description,
            CardWalletTab.MEMBERSHIP_CARDS to R.string.wallet_empty_description,
            CardWalletTab.REWARDS_CARDS to R.string.wallet_empty_description,
            CardWalletTab.TRAVEL_PASSES to R.string.wallet_empty_description,
        )
        descriptions.forEach { (tab, description) ->
            val empty = resolveWalletEmptyState(tab, "")
            assertEquals(tab.name, description, empty.descriptionRes)
            assertEquals(tab.name, empty, resolveWalletEmptyState(tab, "  "))
        }
    }
}

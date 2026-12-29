package takagi.ru.monica.ui.cardwallet

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.BankCardData
import takagi.ru.monica.data.model.DocumentData
import takagi.ru.monica.data.model.DocumentType
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SensitiveValueEncryptor
import takagi.ru.monica.ui.cardWalletTab
import takagi.ru.monica.ui.screens.CardWalletScreen
import takagi.ru.monica.ui.screens.CardWalletTab
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SavedCategoryFilterState
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.*

class WalletQuickFilterTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings by lazy { SettingsManager(context) }
    private val store = ViewModelStore()
    private var model by mutableStateOf<SettingsViewModel?>(null)

    private fun reopen() = compose.runOnIdle {
        model = SettingsViewModel(SettingsManager(context)).also { store.put("settings", it) }
    }

    private suspend fun choose(label: Int, tab: CardWalletTab) {
        compose.onNodeWithContentDescription(context.getString(R.string.category)).performClick()
        // The database selector can also contain an All chip above the type filters.
        compose.onAllNodes(hasText(context.getString(label)) and hasAnyAncestor(isPopup()))
            .onLast().performScrollTo().performClick()
        withTimeout(10_000) { settings.settingsFlow.first { it.lastCardWalletTab == tab.name } }
    }

    private fun expectRows(bank: Boolean, document: Boolean) {
        fun present(id: Long) = compose.onAllNodesWithTag("wallet_card_$id").fetchSemanticsNodes().isNotEmpty()
        compose.waitUntil(15_000) { present(910001) == bank && present(910002) == document }
    }

    private fun checkNoResultsAndRestoreRows(bank: Boolean, document: Boolean, emptyTitle: Int) {
        compose.onNodeWithContentDescription(context.getString(R.string.search)).performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("unmatched-wallet-fixture-299")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(context.getString(R.string.no_results)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.passkey_no_search_results_hint)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(emptyTitle)).assertDoesNotExist()
        expectRows(bank = false, document = false)
        compose.onNodeWithContentDescription(context.getString(R.string.clear_search)).performClick()
        expectRows(bank = bank, document = document)
        compose.onNodeWithText(context.getString(R.string.no_results)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.topbar_close_search)).performClick()
    }

    @Test fun typeFilterAndExplicitAllSurviveReopening() = runBlocking {
        check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready)
        val scope = SettingsManager.CategoryFilterScope.CARD_WALLET
        val priorCategory = settings.categoryFilterStateFlow(scope).first()
        val priorTab = settings.settingsFlow.first().lastCardWalletTab
        val expanded = settings.categoryMenuQuickFiltersExpandedFlow.first()
        val database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        try {
            settings.updateCategoryFilterState(scope, SavedCategoryFilterState(type = "local"))
            settings.updateCategoryMenuQuickFiltersExpanded(true)
            settings.updateLastCardWalletTab("UNKNOWN_TYPE")
            val dao = database.secureItemDao()
            dao.insertItem(SecureItem(
                id = 910001, itemType = ItemType.BANK_CARD, title = "Test bank",
                itemData = Json.encodeToString(BankCardData("4111111111111111", "Test", "09", "2030", bankName = "Bank"))
            ))
            dao.insertItem(SecureItem(
                id = 910002, itemType = ItemType.DOCUMENT, title = "Test document",
                itemData = Json.encodeToString(DocumentData(DocumentType.OTHER, "0001", "Test"))
            ))
            val repository = SecureItemRepository(dao)
            val strings = AppLocaleStringResolver(context)
            val encryptor = SensitiveValueEncryptor { it }
            val cards = BankCardViewModel(repository, strings = strings, sensitiveValueEncryptor = encryptor)
            val documents = DocumentViewModel(repository, strings = strings, sensitiveValueEncryptor = encryptor)
            val addresses = BillingAddressViewModel(repository)
            val passwords = PasswordViewModel(PasswordRepository(database.passwordEntryDao()), SecurityManager(context), strings = strings)
            store.put("cards", cards)
            store.put("documents", documents)
            store.put("addresses", addresses)
            store.put("passwords", passwords)
            compose.setContent {
                model?.let { current ->
                    key(current) {
                        val state by current.settings.collectAsState()
                        val loaded by current.settingsLoaded.collectAsState()
                        if (loaded) MaterialTheme {
                            CardWalletScreen(
                                cards, documents, addresses, passwords, {}, {}, {},
                                currentTab = state.cardWalletTab,
                                onTabSelected = { current.updateLastCardWalletTab(it.name) },
                                onSelectionModeChange = { _, _, _, _, _, _ -> },
                                onBankCardSelectionModeChange = { _, _, _, _, _, _, _ -> }
                            )
                        }
                    }
                }
            }
            reopen()
            expectRows(bank = true, document = true)
            choose(R.string.nav_bank_cards_short, CardWalletTab.BANK_CARDS)
            reopen()
            expectRows(bank = true, document = false)
            checkNoResultsAndRestoreRows(bank = true, document = false, emptyTitle = R.string.no_bank_cards_title)
            choose(R.string.nav_documents_short, CardWalletTab.DOCUMENTS)
            expectRows(bank = false, document = true)
            checkNoResultsAndRestoreRows(bank = false, document = true, emptyTitle = R.string.no_documents_title)
            choose(R.string.filter_all, CardWalletTab.ALL)
            reopen()
            expectRows(bank = true, document = true)
            assertEquals(SavedCategoryFilterState(type = "local"), settings.categoryFilterStateFlow(scope).first())
        } finally {
            compose.runOnIdle { model = null }
            compose.waitForIdle()
            compose.runOnIdle { store.clear() }
            database.close()
            settings.updateLastCardWalletTab(priorTab)
            settings.updateCategoryMenuQuickFiltersExpanded(expanded)
            settings.updateCategoryFilterState(scope, priorCategory)
        }
    }
}

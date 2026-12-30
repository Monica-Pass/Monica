package takagi.ru.monica.ui

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.model.TotpData
import takagi.ru.monica.repository.PasswordRepository
import takagi.ru.monica.repository.SecureItemRepository
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.utils.AppLocaleStringResolver
import takagi.ru.monica.utils.SavedCategoryFilterState
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.viewmodel.PasswordViewModel
import takagi.ru.monica.viewmodel.TotpCategoryFilter
import takagi.ru.monica.viewmodel.TotpViewModel

class TotpFilterNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Before fun prepareSecureStorage() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
    }

    @Test fun loadingSearchClearAndEmptyCategoryKeepTheOriginalAuthenticator(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val queries = Executors.newSingleThreadExecutor()
        val startQueries = CountDownLatch(1)
        // Hold the initial Room emission before any model can schedule a query.
        queries.execute { startQueries.await(30, TimeUnit.SECONDS) }
        val database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java)
            .setQueryExecutor(queries)
            .build()
        val passwords = PasswordRepository(database.passwordEntryDao())
        val items = SecureItemRepository(database.secureItemDao())
        val strings = AppLocaleStringResolver(context)
        val model = TotpViewModel(items, passwords, strings = strings,
            sensitiveValueEncryptor = takagi.ru.monica.security.SensitiveValueEncryptor { it })
        val passwordModel = PasswordViewModel(passwords, SecurityManager(context), items, strings = strings)
        val visible = mutableStateOf(true)
        val title = "Search fixture OTP"
        val empty = context.getString(R.string.no_authenticators_title)
        val noResults = context.getString(R.string.no_results)
        val hint = context.getString(R.string.passkey_no_search_results_hint)
        try {
            compose.setContent {
                if (visible.value) MonicaTheme {
                    TotpListContent(model, passwordModel,
                        AppSettings(biometricEnabled = false, disablePasswordVerification = true,
                            iconCardsEnabled = false, validatorVibrationEnabled = false),
                        onAuthenticatorLayoutModeChange = {}, onTotpClick = {},
                        onDeleteTotp = {}, onQuickScanTotp = {},
                        onSelectionModeChange = { _, _, _, _, _, _ -> })
                }
            }
            compose.onNodeWithText(context.getString(R.string.loading_default)).assertIsDisplayed()
            compose.onNodeWithText(empty).assertDoesNotExist()
            compose.onNodeWithText(noResults).assertDoesNotExist()
            startQueries.countDown()
            awaitText(empty)
            val dao = database.secureItemDao()
            val id = dao.insertItem(SecureItem(itemType = ItemType.TOTP, title = title,
                itemData = Json.encodeToString(TotpData(secret = "JBSWY3DPEHPK3PXP", issuer = title,
                    accountName = "fixture@filter.test"))))
            awaitText(title)
            val original = checkNotNull(dao.getItemById(id))
            compose.onNodeWithContentDescription(context.getString(R.string.search)).performClick()
            compose.waitForIdle()
            compose.onNode(hasSetTextAction()).performTextInput("unmatched-987")
            awaitText(hint)
            compose.onNodeWithText(noResults).assertIsDisplayed()
            compose.onNodeWithText(empty).assertDoesNotExist()
            compose.onNodeWithText(title).assertDoesNotExist()
            compose.onNodeWithContentDescription(context.getString(R.string.clear_search)).performClick()
            awaitText(title)
            compose.onNodeWithText(hint).assertDoesNotExist()
            compose.onNodeWithContentDescription(context.getString(R.string.topbar_close_search)).performClick()
            compose.runOnIdle { model.setCategoryFilter(TotpCategoryFilter.Starred) }
            awaitText(noResults)
            val resultsBottom = compose.onNodeWithText(noResults).fetchSemanticsNode().boundsInRoot.bottom
            compose.onAllNodesWithText(context.getString(R.string.filter_starred))
                .filterToOne(SemanticsMatcher("scope below empty title") { it.boundsInRoot.top >= resultsBottom })
                .assertIsDisplayed()
            compose.onNodeWithText(hint).assertDoesNotExist()
            compose.onNodeWithText(empty).assertDoesNotExist()
            compose.runOnIdle { model.setCategoryFilter(TotpCategoryFilter.All) }
            awaitText(title)
            assertEquals(original, dao.getItemById(id))
        } finally {
            startQueries.countDown()
            compose.runOnIdle { visible.value = false }
            model.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            passwordModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            database.close()
            queries.shutdown()
        }
    }

    @Test fun returningAndRecreatingAuthenticatorKeepDatabaseFilter(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = SettingsManager(context)
        val filterScope = SettingsManager.CategoryFilterScope.TOTP
        val previous = settings.categoryFilterStateFlow(filterScope).first()
        settings.updateCategoryFilterState(filterScope, SavedCategoryFilterState(type = "local"))
        val database = Room.inMemoryDatabaseBuilder(context, PasswordDatabase::class.java).build()
        val passwords = PasswordRepository(database.passwordEntryDao())
        val items = SecureItemRepository(database.secureItemDao())
        val models = mutableListOf<TotpViewModel>()
        fun newModel() = TotpViewModel(items, passwords, context = context,
            strings = AppLocaleStringResolver(context), sensitiveValueEncryptor = takagi.ru.monica.security.SensitiveValueEncryptor { it }).also { models += it }
        val model = mutableStateOf(newModel())
        val passwordModel = PasswordViewModel(passwords, SecurityManager(context), items,
            strings = AppLocaleStringResolver(context))
        val screen = mutableStateOf("list")
        val local = "Filter local OTP fixture"
        val remote = "Filter remote OTP fixture"
        try {
            listOf(local, remote).forEachIndexed { index, title ->
                database.secureItemDao().insertItem(SecureItem(itemType = ItemType.TOTP, title = title,
                    itemData = Json.encodeToString(TotpData(secret = "JBSWY3DPEHPK3PXP", issuer = title,
                        accountName = "fixture@filter.test")), bitwardenVaultId = if (index == 0) null else 909L,
                    bitwardenCipherId = if (index == 0) null else "remote-fixture-cipher",
                    syncStatus = if (index == 0) "NONE" else "SYNCED"))
            }
            withTimeout(10_000) { model.value.categoryFilter.first { it == TotpCategoryFilter.Local } }
            compose.setContent {
                MonicaTheme {
                    when (screen.value) {
                        "list" -> TotpListContent(model.value, passwordModel,
                            AppSettings(biometricEnabled = false, disablePasswordVerification = true,
                                iconCardsEnabled = false, validatorVibrationEnabled = false),
                            onAuthenticatorLayoutModeChange = {}, onTotpClick = { screen.value = "detail" },
                            onDeleteTotp = {}, onQuickScanTotp = {},
                            onSelectionModeChange = { _, _, _, _, _, _ -> })
                        "detail" -> Button(onClick = { screen.value = "list" }) { Text("Return to OTP fixture list") }
                    }
                }
            }
            repeat(3) {
                awaitText(local)
                compose.onNodeWithText(remote).assertDoesNotExist()
                val bounds = compose.onNode(hasText(local) and hasClickAction()).fetchSemanticsNode().boundsInRoot
                compose.onAllNodesWithContentDescription(context.getString(R.string.more_options))
                    .filterToOne(SemanticsMatcher("inside authenticator card") { bounds.contains(it.boundsInRoot.center) })
                    .performClick()
                compose.onNodeWithText(context.getString(R.string.edit)).performClick()
                awaitText("Return to OTP fixture list")
                compose.onNodeWithText("Return to OTP fixture list").performClick()
            }
            compose.runOnIdle { screen.value = "closed" }
            model.value.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            val recreated = newModel()
            withTimeout(10_000) { recreated.categoryFilter.first { it == TotpCategoryFilter.Local } }
            compose.runOnIdle { model.value = recreated; screen.value = "list" }
            awaitText(local)
            compose.onNodeWithText(remote).assertDoesNotExist()
            assertEquals("local", settings.categoryFilterStateFlow(filterScope).first().type)
        } finally {
            compose.runOnIdle { screen.value = "closed" }
            models.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
            passwordModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            database.close()
            settings.updateCategoryFilterState(filterScope, previous)
        }
    }

    private fun awaitText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
}

package takagi.ru.monica.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.MainActivity
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.SettingsManager

class AllCreateFlowInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntil(25_000) {
        compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }
    private val fab = hasTestTag("vault_add_fab")
    private fun unlockIfNeeded(password: String) {
        waitFor(fab or hasSetTextAction())
        if (compose.onAllNodes(fab).fetchSemanticsNodes().isEmpty()) {
            compose.onAllNodes(hasSetTextAction())[0].performTextInput(password)
            compose.onAllNodes(hasSetTextAction())[0].performImeAction()
        }
    }
    // The Activity uses Monica's language, while the instrumentation context uses the device language.
    private fun ActivityScenario<MainActivity>.screenLabel(id: Int): String {
        lateinit var value: String
        onActivity { value = it.getString(id) }
        return value
    }
    private fun ActivityScenario<MainActivity>.openItem(label: Int) {
        waitFor(fab)
        compose.onNode(fab).performClick()
        val action = hasText(screenLabel(label)) and hasClickAction()
        waitFor(action)
        compose.onAllNodes(action).onLast().performClick()
    }
    private fun ActivityScenario<MainActivity>.proposedLocation(name: String) = hasClickAction() and
        hasText(screenLabel(R.string.multi_storage_title)) and hasText(name, substring = true)

    @Test fun allFabSavesToTheChosenFolderAndReopensItForANote() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allCreateIsolated") == "true" && args.getString("isolatedPackage") == context.packageName)
        val password = requireNotNull(args.getString("testMasterPassword"))
        val auth = SecurityManager(context)
        if (!auth.isMasterPasswordSet()) check(auth.setMasterPassword(password))
        check(auth.unlockVaultWithPassword(password))
        val settings = SettingsManager(context)
        val db = PasswordDatabase.getDatabase(context)
        val marker = android.os.SystemClock.elapsedRealtime().toString()
        val folder = "QA folder $marker"
        val title = "QA created $marker"
        val folderId = runBlocking {
            settings.updateLanguage(Language.ENGLISH)
            settings.updateQuickSetupCompleted(true)
            settings.updateQuickSetupNavigation(listOf(BottomNavContentTab.VAULT_V2), listOf(BottomNavContentTab.VAULT_V2))
            settings.updateVaultOverviewEnabled(false)
            settings.setAllCreateDefaultDatabase(StorageTarget.MonicaLocal(null))
            db.categoryDao().insert(Category(name = folder))
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            unlockIfNeeded(password)
            scenario.openItem(R.string.item_type_password)
            waitFor(hasTestTag("password_editor_title"))
            // Change the proposed fixed local root only for this item.
            compose.onNodeWithText(scenario.screenLabel(R.string.multi_storage_title)).performScrollTo().performClick()
            compose.onNodeWithTag("storage_picker_list").performScrollToNode(hasText(folder))
            compose.onNode(hasText(folder) and hasAnyAncestor(hasTestTag("storage_picker_list"))).performClick()
            Espresso.pressBack()
            waitFor(scenario.proposedLocation(folder))
            scenario.recreate()
            waitFor(scenario.proposedLocation(folder))
            compose.onNodeWithTag("password_editor_title").performTextInput(title)
            compose.onNodeWithTag("password_editor_save").performClick()
            compose.waitUntil(20_000) {
                runBlocking { db.passwordEntryDao().getAllPasswordEntriesSync().any { it.title == title && it.categoryId == folderId } }
            }
            waitFor(fab)
            runBlocking {
                assertEquals(StorageTarget.MonicaLocal(null), settings.allCreateDefaultDatabaseFlow.first())
                settings.setAllCreateDefaultDatabase(null)
                assertEquals(StorageTarget.MonicaLocal(folderId), settings.allCreateLocationFlow(db).first())
            }
            for (label in listOf(R.string.v2_create_note, R.string.item_type_authenticator, R.string.add_button_action_card)) {
                scenario.openItem(label)
                waitFor(scenario.proposedLocation(folder))
                Espresso.pressBack()
            }
            val external = "QA default $marker"
            val vault = runBlocking {
                val id = db.bitwardenVaultDao().insert(takagi.ru.monica.data.bitwarden.BitwardenVault(
                    email = "qa-$marker@example.invalid", accountKey = "create-flow-$marker", displayName = external))
                StorageTarget.Bitwarden(id, null).also { settings.setAllCreateDefaultDatabase(it) }
            }
            scenario.openItem(R.string.v2_create_note)
            waitFor(scenario.proposedLocation(external))
            Espresso.pressBack()
            runBlocking {
                assertEquals(vault, settings.allCreateDefaultDatabaseFlow.first())
                settings.setAllCreateDefaultDatabase(null)
                assertEquals(StorageTarget.MonicaLocal(folderId), settings.allCreateLocationFlow(db).first())
                settings.setAllCreateDefaultDatabase(vault)
            }
        }
        // Simulate reopening the app with a specific folder selected and a different ALL default.
        runBlocking { settings.updateCategoryFilterState("vault_v2",
            takagi.ru.monica.utils.SavedCategoryFilterState(type = "custom", primaryId = folderId)) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            unlockIfNeeded(password)
            scenario.openItem(R.string.item_type_password)
            waitFor(scenario.proposedLocation(folder))
        }
    }
}

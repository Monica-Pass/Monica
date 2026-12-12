package takagi.ru.monica.ui.components

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.MainActivity
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.StorageTarget
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.utils.SettingsManager

/** Open the real editor/picker under MainActivity's production motion providers. */
class StoragePickerMainActivityMotionTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun waitFor(matcher: SemanticsMatcher) = compose.waitUntil(25_000) {
        compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }
    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("storageMotionCapture") != "true") return
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(context.cacheDir, "storage-motion-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }

    @Test fun addPasswordPickerExpandsAndCollapsesWithSharedTransitionsDisabled() = checkPicker(false)
    @Test fun addPasswordPickerHonorsReducedMotion() = checkPicker(true)

    private fun checkPicker(reduced: Boolean) {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allCreateIsolated") == "true" &&
            args.getString("isolatedPackage") == context.packageName && android.os.Process.myUid() / 100000 > 0)
        val password = requireNotNull(args.getString("testMasterPassword"))
        runBlocking { check(SecureStorageStartup.prepareWithRetry(context) is SecureStartupResult.Ready) }
        val auth = SecurityManager(context)
        if (!auth.isMasterPasswordSet()) check(auth.setMasterPassword(password))
        check(auth.unlockVaultWithPassword(password))
        val settings = SettingsManager(context)
        runBlocking {
            settings.updateLanguage(Language.ENGLISH)
            settings.updateQuickSetupCompleted(true)
            settings.updateQuickSetupNavigation(listOf(BottomNavContentTab.VAULT_V2), listOf(BottomNavContentTab.VAULT_V2))
            settings.updateVaultOverviewEnabled(false)
            settings.updateBiometricEnabled(false)
            if (args.getString("storageMotionCapture") == "true") settings.updateScreenshotProtectionEnabled(false)
            settings.updateReduceAnimations(reduced)
            settings.setAllCreateDefaultDatabase(StorageTarget.MonicaLocal(null))
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun label(id: Int): String {
                lateinit var value: String
                scenario.onActivity { value = it.getString(id) }
                return value
            }
            val fab = hasTestTag("vault_add_fab")
            waitFor(fab or hasSetTextAction())
            if (compose.onAllNodes(fab).fetchSemanticsNodes().isEmpty()) {
                compose.onAllNodes(hasSetTextAction())[0].performTextInput(password)
                compose.onAllNodes(hasSetTextAction())[0].performImeAction()
            }
            waitFor(fab)
            compose.onNode(fab).performClick()
            val action = hasText(label(R.string.item_type_password)) and hasClickAction()
            waitFor(action)
            compose.onAllNodes(action).onLast().performClick()
            waitFor(hasTestTag("password_editor_title"))
            compose.onNodeWithText(label(R.string.multi_storage_title)).performScrollTo().performClick()
            waitFor(hasTestTag("storage_picker_sources"))
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            val title = compose.onNodeWithText(label(R.string.vault_select_storage))
            val search = compose.onNodeWithTag("storage_picker_search")
            val source = compose.onNodeWithTag("storage_picker_sources")
            val foldersButton = compose.onNodeWithTag("storage_picker_folders")
            val folders = compose.onNodeWithTag("storage_picker_folder_viewport")
            val databases = compose.onNodeWithTag("storage_picker_database_viewport")
            val titleBounds = title.fetchSemanticsNode().boundsInRoot
            val searchBounds = search.fetchSemanticsNode().boundsInRoot
            val sourceBounds = source.fetchSemanticsNode().boundsInRoot
            val fullHeight = folders.fetchSemanticsNode().size.height
            fun stationaryHeader() {
                assertEquals(titleBounds, title.fetchSemanticsNode().boundsInRoot)
                assertEquals(searchBounds, search.fetchSemanticsNode().boundsInRoot)
                compose.onAllNodes(hasScrollToIndexAction() and hasTestTag("storage_picker_list")).assertCountEquals(1)
            }
            if (!reduced) capture("closed")
            compose.mainClock.autoAdvance = false
            try {
                source.performClick()
                compose.mainClock.advanceTimeBy(if (reduced) 16 else 48)
                stationaryHeader()
                val first = databases.fetchSemanticsNode().size.height
                assertEquals(sourceBounds, foldersButton.fetchSemanticsNode().boundsInRoot)
                if (reduced) {
                    assertEquals(fullHeight, first)
                    folders.assertDoesNotExist()
                } else {
                    assertTrue("Real editor must show an expansion frame, got $first / $fullHeight", first in 1 until fullHeight)
                    capture("opening")
                    compose.mainClock.advanceTimeBy(48)
                    val later = databases.fetchSemanticsNode().size.height
                    assertTrue("Expansion must progress: $first, $later, $fullHeight", later in first + 1 until fullHeight)
                    compose.mainClock.advanceTimeBy(1_000)
                    assertEquals(fullHeight, databases.fetchSemanticsNode().size.height)
                    folders.assertDoesNotExist()
                    capture("open")
                }
                foldersButton.performClick()
                compose.mainClock.advanceTimeBy(if (reduced) 16 else 48)
                stationaryHeader()
                assertEquals(sourceBounds, source.fetchSemanticsNode().boundsInRoot)
                if (!reduced) {
                    val returning = databases.fetchSemanticsNode().size.height
                    assertTrue("Real editor must show a collapse frame", returning in 1 until fullHeight)
                    capture("closing")
                    compose.mainClock.advanceTimeBy(48)
                    assertTrue(databases.fetchSemanticsNode().size.height < returning)
                    compose.mainClock.advanceTimeBy(1_000)
                }
                databases.assertDoesNotExist()
                assertEquals(fullHeight, folders.fetchSemanticsNode().size.height)
                stationaryHeader()
            } finally { compose.mainClock.autoAdvance = true }
            Espresso.pressBack()
            waitFor(hasTestTag("password_editor_title"))
            compose.onNodeWithTag("password_editor_title").assertExists()
        }
    }
}

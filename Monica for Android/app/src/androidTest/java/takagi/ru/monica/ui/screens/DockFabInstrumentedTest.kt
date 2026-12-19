package takagi.ru.monica.ui.screens

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.MainActivity
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.ui.main.navigation.shortLabelRes
import takagi.ru.monica.ui.main.navigation.toBottomNavItem

class DockFabInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.waitUntil(20_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        return compose.onAllNodes(matcher).onLast()
    }

    private fun tag(name: String) = await(hasTestTag(name))
    private fun tab(name: String) = await((hasText(name) or hasContentDescription(name)) and hasClickAction())

    private fun checkSearchPosition(
        scenario: ActivityScenario<MainActivity>,
        resting: Offset,
        endX: Float = resting.x,
    ) {
        var keyboardTop = 0
        var imeHeight = 0
        scenario.onActivity { activity ->
            val decor = activity.window.decorView
            imeHeight = WindowInsetsCompat.toWindowInsetsCompat(decor.rootWindowInsets)
                .getInsets(WindowInsetsCompat.Type.ime()).bottom
            keyboardTop = decor.height - imeHeight
        }
        if (InstrumentationRegistry.getArguments().getString("requireIme") == "true") {
            assertTrue("Expected a visible software keyboard", imeHeight > 0)
        }
        val button = tag("shortcut_SEARCH").fetchSemanticsNode()
        // The 40 dp face is inset 4 dp from the 48 dp touch target, which clears the IME by 12 dp.
        val gap = 16 * button.layoutInfo.density.density
        val expected = if (imeHeight > 0) minOf(resting.y, keyboardTop - gap - button.size.height) else resting.y
        assertEquals("Search at the trailing edge", if (expected < resting.y) endX else resting.x, button.positionInRoot.x, 1f)
        assertEquals("Search position with IME height $imeHeight", expected, button.positionInRoot.y, 2f)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        instrumentation.uiAutomation.waitForIdle(250, 3000)
        val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(context.filesDir, "dock-$name.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }

    @Test fun editRestoreAndNavigateOnDisposableInstall() {
        assumeTrue(context.packageName.endsWith(".localedebug") &&
            InstrumentationRegistry.getArguments().getString("isolatedPackage") == context.packageName)
        val manager = SettingsManager(context)
        val security = SecurityManager(context)
        runBlocking {
            assertTrue(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready)
            check(!security.isMasterPasswordSet())
            manager.updateQuickSetupCompleted(true)
            manager.updateLanguage(Language.CHINESE)
            manager.updateThemeMode(ThemeMode.DARK)
            manager.updateScreenshotProtectionEnabled(false)
            val backup = manager.exportPageAdjustmentSettings()
            manager.importPageAdjustmentSettings(backup.copy(
                bottomNavSettingsVersion = 1, dockShortcuts = null,
                bottomNavOrder = listOf("PASSKEY", "PASSWORDS", "AUTHENTICATOR"),
                bottomNavVisibilityPasskey = true, bottomNavVisibilityAuthenticator = false,
            ))
            val old = kotlinx.coroutines.withTimeout(5000) {
                manager.settingsFlow.first { it.dockLayout().dock.first() == DockEntry.AUTHENTICATOR }.dockLayout()
            }
            assertEquals(DockEntry.AUTHENTICATOR, old.dock.first())
            assertEquals(DockEntry.AUTHENTICATOR, old.owner(DockEntry.PASSKEY))
            manager.updateDockLayout(DockLayout())
            kotlinx.coroutines.withTimeout(5000) { manager.settingsFlow.first { it.dockLayout() == DockLayout() } }
        }
        val password = "DockUiFixture335"
        assertTrue(security.setMasterPassword(password))
        SecurityManager.clearRuntimeUnlockCache()
        SessionManager.markLocked()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            await(hasSetTextAction()).performTextInput(password)
            await(hasSetTextAction()).performImeAction()
            tab("设置").performClick()
            tab("Dock 与 FAB").performScrollTo()
            capture("settings")
            tab("Dock 与 FAB").performTouchInput { click(Offset(width * 0.2f, center.y)) }
            tag("slot_1").assertIsDisplayed()
            capture("editor")
            runBlocking { manager.updateOledPureBlackEnabled(true) }
            capture("editor-oled")
            runBlocking {
                manager.updateOledPureBlackEnabled(false)
                manager.updateThemeMode(ThemeMode.LIGHT)
            }
            capture("editor-light")
            runBlocking { manager.updateThemeMode(ThemeMode.DARK) }
            tag("slot_1").performClick()
            tag("choice_PASSKEY").performScrollTo()
            capture("picker")
            tag("choice_PASSKEY").performClick()
            tag("swap").performClick()
            tag("row_AUTHENTICATOR").performClick()
            tag("row_PASSWORDS").performClick()
            val first = tag("row_PASSWORDS")
            val rowHeight = first.fetchSemanticsNode().boundsInRoot.height
            first.performTouchInput {
                down(center)
                advanceEventTime(700)
                repeat(24) {
                    moveBy(Offset(0f, rowHeight / 20), delayMillis = 30)
                }
                up()
            }
            compose.waitForIdle()
            compose.onNodeWithTag("slot_0").assertDoesNotExist()
            capture("sorted")
            tag("row_PASSWORDS").performClick()
            tag("slot_0").assertIsDisplayed()
            fun layout() = runBlocking { manager.settingsFlow.first().dockLayout() }
            compose.waitUntil(5000) { layout().dock.first() == DockEntry.AUTHENTICATOR }
            assertEquals(listOf(DockEntry.PASSKEY, DockEntry.TOP), layout().slots(DockEntry.PASSWORDS))
            tag("slot_1").performClick()
            tag("choice_SEARCH").performClick()
            compose.waitUntil(5000) { layout().slots(DockEntry.PASSWORDS)[1] == DockEntry.SEARCH }
            val saved = layout()
            tag("reset").performClick()
            tag("confirm").assertIsDisplayed()
            Espresso.pressBack()
            compose.onNodeWithTag("confirm").assertDoesNotExist()
            assertEquals(saved, layout())
            Espresso.pressBack()
            tab("密码").performClick()
            tag("shortcut_PASSKEY").assertIsDisplayed()
            capture("home")
            val search = hasTestTag("shortcut_SEARCH")
            val resting = tag("shortcut_SEARCH").fetchSemanticsNode().positionInRoot
            fun fixedPositions() = listOf(
                tag("shortcut_PASSKEY"), await(hasContentDescription("添加")), tab("设置"),
            ).map { it.fetchSemanticsNode().positionInRoot }
            val fixed = fixedPositions()
            await(search and hasContentDescription("搜索")).performTouchInput { click() }
            await(hasSetTextAction()).performTextInput("fixture")
            await(search and hasContentDescription("关闭搜索")).assertIsDisplayed()
            capture("search")
            checkSearchPosition(scenario, resting)
            assertEquals(fixed, fixedPositions())
            tag("shortcut_SEARCH").performTouchInput { click() }
            await(search and hasContentDescription("搜索"))
            compose.waitUntil(5000) { tag("shortcut_SEARCH").fetchSemanticsNode().positionInRoot == resting }
            await(search and hasContentDescription("搜索")).performClick()
            await(hasSetTextAction()).assertTextEquals("")
            await(hasContentDescription("关闭搜索") and !search).performClick()
            await(search and hasContentDescription("搜索")).assertIsDisplayed()
            tag("shortcut_PASSKEY").performClick()
            await(hasText("通行密钥", substring = true))
            capture("passkeys")
            Espresso.pressBack()
            tag("shortcut_PASSKEY").assertIsDisplayed()
            runBlocking {
                val snapshot = manager.exportPageAdjustmentSettings()
                manager.updateDockLayout(DockLayout())
                manager.importPageAdjustmentSettings(snapshot)
                val restored = manager.exportPageAdjustmentSettings()
                assertEquals(snapshot.bottomNavOrder, restored.bottomNavOrder)
                assertEquals(snapshot.dockShortcuts, restored.dockShortcuts)
            }
            compose.waitUntil(5000) { layout() == saved }

            // Give each page the same shortcut and check that it follows the active bar.
            val otherPages = listOf(
                DockEntry.AUTHENTICATOR, DockEntry.PASSKEY, DockEntry.CARD_WALLET,
                DockEntry.NOTES, DockEntry.SEND, DockEntry.STEAM, DockEntry.VAULT_V2,
            )
            val navigationTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
            for (page in otherPages) {
                val pair = DockLayout(listOf(DockEntry.PASSWORDS, page)).assign(page, 0, DockEntry.SEARCH)
                runBlocking { manager.updateDockLayout(pair) }
                var label = ""
                scenario.onActivity { activity -> label = activity.getString(page.tab.toBottomNavItem().shortLabelRes()) }
                val destination = hasText(label) and navigationTab
                await(destination).performSemanticsAction(SemanticsActions.OnClick)
                await(destination and isSelected())
                val shortcut = await(search and hasContentDescription("搜索"))
                compose.waitForIdle()
                val slot = shortcut.fetchSemanticsNode().positionInRoot
                shortcut.performTouchInput { click() }
                await(search and hasContentDescription("关闭搜索")).assertIsDisplayed()
                await(hasSetTextAction()).assertIsDisplayed()
                capture(page.name.lowercase().replace('_', '-'))
                checkSearchPosition(scenario, slot, endX = resting.x)
                if (page == DockEntry.PASSKEY && Build.VERSION.SDK_INT >= 34) {
                    var message = ""
                    scenario.onActivity { message = it.getString(R.string.passkey_empty_message) }
                    val hint = compose.onNodeWithText(message).assertIsDisplayed().fetchSemanticsNode()
                    val close = tag("shortcut_SEARCH").fetchSemanticsNode()
                    assertTrue("Search covers passkey hint", hint.boundsInRoot.bottom <= close.boundsInRoot.top)
                }
                if (page == DockEntry.NOTES) {
                    Espresso.closeSoftKeyboard()
                    Espresso.pressBack()
                } else {
                    tag("shortcut_SEARCH").performTouchInput { click() }
                }
                await(search and hasContentDescription("搜索")).assertIsDisplayed()
                compose.waitUntil(5000) { tag("shortcut_SEARCH").fetchSemanticsNode().positionInRoot == slot }
                val passwords = hasText("密码") and navigationTab
                await(passwords).performSemanticsAction(SemanticsActions.OnClick)
                await(passwords and isSelected())
                compose.waitUntil(5000) { compose.onAllNodes(search).fetchSemanticsNodes().isEmpty() }
            }

            runBlocking { manager.updateDockLayout(saved) }
            await(search and hasContentDescription("搜索")).performClick()
            await(hasSetTextAction()).performTextInput("fixture-lock")
            await(hasText("fixture-lock")).assertIsDisplayed()
            SessionManager.markLocked()
            compose.waitUntil(5000) { compose.onAllNodes(search).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("fixture-lock").assertDoesNotExist()
            capture("locked")
        }
    }
}

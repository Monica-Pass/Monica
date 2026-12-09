package takagi.ru.monica.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.action.ViewActions
import androidx.test.espresso.matcher.RootMatchers
import androidx.test.espresso.matcher.ViewMatchers
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.MainActivity
import takagi.ru.monica.data.BottomNavContentTab
import takagi.ru.monica.data.Language
import takagi.ru.monica.data.ThemeMode
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.SettingsManager

class SupportAuthorNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun waitFor(matcher: SemanticsMatcher) {
        try {
            compose.waitUntil(25_000) {
                compose.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true)
            val hierarchy = roots.fetchSemanticsNodes(atLeastOneRootRequired = false).indices.joinToString("\n") {
                roots[it].printToString(maxDepth = 10)
            }
            throw AssertionError("Did not find $matcher in the disposable activity:\n$hierarchy", e)
        }
    }

    /** Real MainActivity and preferences; never configure a user's installed Monica. */
    @Test fun settingsAndSearchOpenPaymentMethodsWithoutOfferingOrChangingPlus() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue(InstrumentationRegistry.getArguments().getString("supportFreshInstall") == "true" &&
            context.packageName in setOf("takagi.ru.monica.pr201review", "takagi.ru.monica.modernformatfd"))
        val manager = SettingsManager(context)
        runBlocking { assertTrue(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready) }
        val security = SecurityManager(context)
        check(!security.isMasterPasswordSet()) { "This check requires a fresh disposable installation" }
        runBlocking {
            manager.updateQuickSetupCompleted(true)
            manager.updateLanguage(Language.CHINESE)
            manager.updateThemeMode(ThemeMode.LIGHT)
            manager.updateBiometricEnabled(false)
            manager.updateAutoLockMinutes(5)
            manager.updateAutoHideBottomNavWhenSingleTab(false)
            manager.updateVaultOverviewEnabled(false)
            BottomNavContentTab.entries.forEach { manager.updateBottomNavVisibility(it, it == BottomNavContentTab.PASSWORDS) }
            manager.updateReduceAnimations(true)
        }
        val password = "SupportScreenFixture334"
        assertTrue(security.setMasterPassword(password))
        SecurityManager.clearRuntimeUnlockCache()
        SessionManager.markLocked()
        fun isActive() = runBlocking { manager.settingsFlow.first().isPlusActivated }
        fun support(tag: String) = compose.onNodeWithTag("support_$tag")
        fun assertMethodsOnly() {
            val page = hasAnyAncestor(hasTestTag("support_screen_root"))
            compose.onAllNodes(page and hasClickAction()).assertCountEquals(7) // Back, amount, image and four channels.
            compose.onAllNodes(page and hasText("Plus", substring = true, ignoreCase = true),
                useUnmergedTree = true).assertCountEquals(0)
            compose.onNode(isDialog()).assertDoesNotExist()
        }
        fun openRow() {
            val row = hasText("支持作者") and hasClickAction()
            waitFor(row)
            compose.onNode(row).performScrollTo().performClick()
            waitFor(hasTestTag("support_qr_image_button") and hasClickAction())
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput(password)
            compose.onNode(hasSetTextAction()).performImeAction()
            val settingsTab = (hasContentDescription("设置") or hasText("设置")) and hasClickAction()
            waitFor(settingsTab)
            compose.onAllNodes(settingsTab).onLast().performClick()
            openRow()
            support("free_amount_switch").assertIsOff()
            compose.waitForIdle()
            captureSupportScreen("route", waitForQrFrame = true)
            assertMethodsOnly()
            assertFalse(isActive())
            support("back_button").performClick()
            waitFor(hasTestTag("settings_search_fab"))
            compose.onNodeWithTag("settings_search_fab").performClick()
            compose.onNodeWithTag("settings_search_input").performTextInput("打赏")
            val result = hasTestTag("settings_search_result_support_author_title")
            waitFor(result)
            compose.onNode(result).performClick()
            waitFor(hasTestTag("support_qr_image_button") and hasClickAction())
            support("free_amount_switch").performClick().assertIsOn()
            waitFor(hasTestTag("support_qr_image_button") and hasClickAction())
            support("qr_image_button").performClick()
            support("qr_zoom_image").assertIsDisplayed()
            // The zoom dialog owns focus; the activity underneath cannot receive Back.
            Espresso.onView(ViewMatchers.isRoot()).inRoot(RootMatchers.isDialog()).perform(ViewActions.pressBack())
            support("qr_zoom_image").assertDoesNotExist()
            support("free_amount_switch").assertIsOn()
            support("platform_liberapay").performScrollTo()
            assertMethodsOnly()
            captureSupportScreen("route-channels")
            assertFalse(isActive())
            Espresso.pressBack()
            waitFor(hasTestTag("settings_search_input"))
            val search = compose.onNodeWithTag("settings_search_input")
            search.assertTextContains("打赏")

            // The separate Plus/Payment destination retains its original confirmation flow.
            search.performTextReplacement("Monica Plus")
            val plusResult = hasTestTag("settings_search_result_monica_plus_title")
            waitFor(plusResult)
            compose.onNode(plusResult).performClick()
            waitFor(hasTestTag("plus_support"))
            compose.onNodeWithTag("plus_support").performScrollTo().performClick()
            val paid = hasText("我已付款，激活 Plus") and hasClickAction()
            waitFor(paid)
            compose.onNode(paid).performScrollTo().performClick()
            compose.onNodeWithText("取消").performClick()
            assertFalse(isActive())
            compose.onNode(paid).performScrollTo().performClick()
            compose.onNodeWithText("确认解锁").performClick()
            compose.waitUntil(10_000) { isActive() }
            waitFor(hasTestTag("plus_active_status"))
            Espresso.pressBack()
            waitFor(hasTestTag("settings_search_input"))
            search.performTextReplacement("打赏")
            waitFor(result)
            compose.onNode(result).performClick()
            waitFor(hasTestTag("support_qr_image_button") and hasClickAction())
            assertMethodsOnly()
            assertTrue(isActive())
        }
    }
}

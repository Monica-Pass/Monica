package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.WalletStack
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.DialogBackdropHost
import takagi.ru.monica.ui.theme.MonicaTheme

/** Synthetic titles only; these gestures exercise the production dialog and backdrop. */
class WalletStackManageDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var visible by mutableStateOf(true)
    private var saving by mutableStateOf(false)
    private var saved: List<Long>? = null
    private var dismissed = 0
    private var dissolved = 0
    private var count = 3
    private val restoration by lazy { StateRestorationTester(compose) }

    private fun show(dark: Boolean = false, large: Boolean = false, amoled: Boolean = false,
                     rtl: Boolean = false, short: Boolean = false, missing: Boolean = false) {
        val members = (1L..count.toLong()).toList()
        val cards = members.filterNot { missing && it == 2L }.associateWith { id ->
            WalletListItem(id, WalletListItemType.entries[((id - 1) % 3).toInt()],
                SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Demo card $id", itemData = "{}"))
        }
        restoration.setContent {
            val density = LocalDensity.current
            val config = android.content.res.Configuration(LocalConfiguration.current).apply {
                if (short) screenHeightDp = 360
            }
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, if (large) 1.8f else 1f),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalReduceAnimations provides large
            ) {
                MonicaTheme(darkTheme = dark, oledPureBlackEnabled = amoled) {
                    DialogBackdropHost {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(Color.White)
                            var x = 0f
                            while (x < size.width) { drawRect(Color.Black, Offset(x, 0f), Size(4f, size.height)); x += 8f }
                        }
                        if (visible) WalletStackManageDialog(WalletStack("synthetic", members), cards, saving,
                            onSave = { saved = it }, onDissolve = { dissolved++ },
                            onDismiss = { dismissed++; visible = false })
                    }
                }
            }
        }
    }
    private fun row(id: Long) = compose.onNodeWithTag("wallet_stack_member_$id")
    private fun list() = compose.onNodeWithTag("wallet_stack_members")
    private fun save() = compose.onNodeWithTag("wallet_stack_save").performClick()
    private fun capture(name: String) {
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.cacheDir, "stack-manage-$name.png").outputStream().use {
            compose.onNodeWithTag("wallet_stack_manage_dialog").captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private fun drag(from: Long, to: Long, handle: Boolean) {
        val moving = if (handle) compose.onNodeWithTag("wallet_stack_drag_$from", useUnmergedTree = true) else row(from)
        val distance = row(to).fetchSemanticsNode().boundsInRoot.center.y - moving.fetchSemanticsNode().boundsInRoot.center.y
        moving.performTouchInput {
            down(if (handle) center else centerLeft + Offset(32f, 0f))
            if (!handle) advanceEventTime(650)
            moveBy(Offset(0f, distance), 500)
        }
        compose.mainClock.advanceTimeBy(300)
        moving.performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test fun handleDragsBothWaysAndSaveReceivesExactOrder() {
        show()
        drag(1, 3, handle = true)
        save()
        compose.runOnIdle { assertEquals(listOf(2L, 3L, 1L), saved) }
        drag(1, 2, handle = true)
        save()
        compose.runOnIdle { assertEquals(listOf(1L, 2L, 3L), saved) }
        capture("light")
    }

    @Test fun longPressFollowsFingerAndCancelDiscardsDraft() {
        show()
        val before = row(1).fetchSemanticsNode().boundsInRoot.top
        row(1).performTouchInput { down(centerLeft + Offset(32f, 0f)); advanceEventTime(650); moveBy(Offset(0f, 24f), 180) }
        compose.mainClock.advanceTimeBy(220)
        assertTrue(row(1).fetchSemanticsNode().boundsInRoot.top > before + 12f)
        capture("lifted")
        row(1).performTouchInput { cancel() }
        drag(1, 3, handle = false)
        compose.onNodeWithTag("wallet_stack_cancel").performClick()
        compose.runOnIdle { assertNull(saved); assertEquals(1, dismissed); visible = true }
        save()
        compose.runOnIdle { assertEquals(listOf(1L, 2L, 3L), saved) }
    }

    @Test fun removalIsDraftOnlyAndUnavailableMemberIsPreserved() {
        show(missing = true)
        compose.onNodeWithTag("wallet_stack_remove_1", true).performClick()
        compose.runOnIdle { assertNull(saved) }
        save()
        compose.runOnIdle { assertEquals(listOf(2L, 3L), saved) }
        compose.onNodeWithTag("wallet_stack_remove_3", true).performClick()
        compose.onNodeWithTag("wallet_stack_single_hint").assertIsDisplayed()
        save()
        compose.runOnIdle { assertEquals(listOf(2L), saved) }
        compose.onNodeWithTag("wallet_stack_remove_2", true).performClick()
        save()
        compose.runOnIdle { assertEquals(emptyList<Long>(), saved) }
    }

    @Test fun savingBlocksActionsBackAndDragThenFailureKeepsDraftForRetry() {
        show()
        drag(1, 3, handle = true)
        compose.runOnIdle { saving = true }
        for (tag in listOf("save", "cancel", "dissolve", "remove_2"))
            compose.onNodeWithTag("wallet_stack_$tag", true).assertIsNotEnabled()
        assertTrue(row(2).fetchSemanticsNode().config[SemanticsActions.CustomActions].isEmpty())
        Espresso.pressBack()
        compose.onNodeWithTag("wallet_stack_manage_dialog").assertIsDisplayed()
        drag(2, 1, handle = true)
        compose.runOnIdle { saving = false; assertEquals(0, dismissed); assertEquals(0, dissolved); assertNull(saved) }
        save()
        compose.runOnIdle { assertEquals(listOf(2L, 3L, 1L), saved) }
    }

    @Test fun accessibilityMovesWithoutVisibleArrowButtonsAndRestoresDraft() {
        show()
        compose.onNodeWithContentDescription(compose.activity.getString(takagi.ru.monica.R.string.move_up)).assertDoesNotExist()
        val actions = row(2).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { assertEquals(2, actions.size); assertTrue(actions.first().action()) }
        compose.onNodeWithTag("wallet_stack_remove_3", true).performClick()
        restoration.emulateSavedInstanceStateRestore()
        save()
        compose.runOnIdle { assertEquals(listOf(2L, 1L), saved) }
    }

    @Test fun longListAutoScrollsWhileDraggingAndKeepsAllMembers() {
        count = 20
        show()
        val bottom = list().fetchSemanticsNode().boundsInRoot.bottom
        val moving = row(1)
        val distance = bottom - 12f - moving.fetchSemanticsNode().boundsInRoot.center.y
        moving.performTouchInput { down(centerLeft + Offset(32f, 0f)); advanceEventTime(650); moveBy(Offset(0f, 1f), 16) }
        compose.waitForIdle()
        moving.performTouchInput { moveBy(Offset(0f, distance - 1f), 500) }
        compose.mainClock.advanceTimeBy(32)
        moving.performTouchInput { moveBy(Offset(0f, 1f), 16) }
        try {
            compose.waitUntil(8_000) {
                // Await the terminal viewport: semantics synchronization can advance past
                // intermediate rows while the automatic scroll is still running.
                compose.onAllNodesWithTag("wallet_stack_member_20").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: ComposeTimeoutException) {
            val visibleIds = (1L..20L).filter { compose.onAllNodesWithTag("wallet_stack_member_$it").fetchSemanticsNodes().isNotEmpty() }
            capture("edge-timeout")
            moving.performTouchInput { cancel() }
            save()
            throw AssertionError("Edge drag timed out: visible=$visibleIds, saved=$saved, list=${list().fetchSemanticsNode().boundsInRoot}", error)
        }
        moving.performTouchInput { cancel() }
        save()
        compose.runOnIdle {
            val order = requireNotNull(saved)
            assertEquals((1L..20).toSet(), order.toSet()); assertEquals(20, order.size)
            assertEquals((2L..20).toList(), order.filterNot { it == 1L })
            assertTrue("Auto-scroll must move beyond initially visible rows", order.indexOf(1L) >= 8)
        }
    }

    @Test fun darkDialogDissolvesOnlyThroughExplicitAction() {
        show(dark = true)
        capture("dark")
        compose.onNodeWithTag("wallet_stack_dissolve").performClick()
        compose.runOnIdle { assertEquals(1, dissolved); assertNull(saved); assertEquals(0, dismissed) }
    }

    @Test fun amoledLargeRtlKeepsActionsReachableAndBackCancels() {
        show(dark = true, amoled = true, large = true, rtl = true)
        capture("amoled-large-rtl-top")
        list().performScrollToNode(hasTestTag("wallet_stack_dissolve"))
        compose.onNodeWithTag("wallet_stack_dissolve").assertIsDisplayed()
        compose.onNodeWithTag("wallet_stack_save").assertIsDisplayed()
        capture("amoled-large-rtl")
        Espresso.pressBack()
        compose.runOnIdle { assertEquals(1, dismissed); assertNull(saved) }
    }

    @Test fun shortHeightLargeTextScrollsContentWithoutHidingFooter() {
        show(large = true, short = true)
        val height = compose.onNodeWithTag("wallet_stack_manage_dialog").fetchSemanticsNode().size.height / compose.density.density
        assertTrue(height <= 329f)
        list().performScrollToNode(hasTestTag("wallet_stack_remove_3"))
        compose.onNodeWithTag("wallet_stack_remove_3", true).performClick()
        list().performScrollToNode(hasTestTag("wallet_stack_dissolve"))
        compose.onNodeWithTag("wallet_stack_dissolve").assertIsDisplayed()
        compose.onNodeWithTag("wallet_stack_save").assertIsDisplayed()
        capture("short-large")
        save()
        compose.runOnIdle { assertEquals(listOf(1L, 2L), saved) }
    }

    @Test fun backdropActuallyBlursAndRestoresOnDismissAndHostRemoval() {
        visible = false
        show()
        fun awaitGrid(blurred: Boolean) {
            compose.waitUntil(5_000) { val range = gridRange(); if (blurred) range in 0..25 else range > 180 }
        }
        awaitGrid(false)
        compose.runOnIdle { visible = true }
        awaitGrid(true)
        compose.onNodeWithTag("wallet_stack_cancel").performClick()
        awaitGrid(false)
        compose.runOnIdle { visible = true }
        awaitGrid(true)
        // Models the parent removing the protected wallet after lock/navigation.
        compose.runOnIdle { visible = false }
        compose.onNodeWithText("Demo card 1").assertDoesNotExist()
        awaitGrid(false)
    }

    private fun gridRange(): Int {
        val window = compose.activity.window
        val region = compose.runOnIdle { val x = window.decorView.width / 2; val y = window.decorView.height / 2; Rect(x - 32, y, x + 32, y + 1) }
        val row = Bitmap.createBitmap(64, 1, Bitmap.Config.ARGB_8888)
        try {
            val latch = CountDownLatch(1)
            var result = PixelCopy.ERROR_UNKNOWN
            PixelCopy.request(window, region, row, { result = it; latch.countDown() }, Handler(Looper.getMainLooper()))
            check(latch.await(2, TimeUnit.SECONDS) && result == PixelCopy.SUCCESS)
            val values = (0 until 64).map { android.graphics.Color.red(row.getPixel(it, 0)) }
            return values.max() - values.min()
        } finally { row.recycle() }
    }
}

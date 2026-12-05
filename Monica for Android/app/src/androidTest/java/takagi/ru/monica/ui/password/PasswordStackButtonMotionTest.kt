package takagi.ru.monica.ui.password

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

class PasswordStackButtonMotionTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entries = List(4) { PasswordEntry(id = it + 1L, title = "Synthetic group $it",
        username = "account-$it", password = "", website = "example.invalid/$it") }
    private var expanded by mutableStateOf(false)
    private var reduced by mutableStateOf(false)
    private var selecting by mutableStateOf(false)
    private var mounted by mutableStateOf(true)
    private var toggles = 0

    private fun show(largeRtl: Boolean = false) = ui.setContent {
        CompositionLocalProvider(
            LocalReduceAnimations provides true,
            LocalExpansionAnimationsEnabled provides !reduced,
            LocalLayoutDirection provides if (largeRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            LocalDensity provides Density(LocalDensity.current.density, if (largeRtl) 1.5f else 1f),
        ) {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        if (mounted) Box(Modifier.fillMaxWidth()) {
                            StackedPasswordGroup(entries, expanded, StackCardMode.AUTO,
                                onToggleExpand = { expanded = !expanded; toggles++ },
                                onPasswordClick = {}, onSwipeLeft = {}, onSwipeRight = {},
                                onGroupSwipeRight = {}, onToggleFavorite = {}, onToggleGroupCover = {},
                                isSelectionMode = selecting, selectedPasswords = emptySet(), onToggleSelection = {},
                                onOpenMultiPasswordDialog = {}, onLongClick = {}, enableSharedBounds = false)
                        }
                    }
                }
            }
        }
    }

    private fun button() = ui.onNodeWithTag("password_stack_toggle")
    private fun center(): Offset = button().getUnclippedBoundsInRoot().let {
        Offset((it.left.value + it.right.value) / 2f, (it.top.value + it.bottom.value) / 2f)
    }
    private fun capture(name: String) {
        context.cacheDir.resolve("password-stack-button-evidence").apply { mkdirs() }
            .resolve("$name.png").outputStream().use {
                ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
    }
    private fun assertBetween(point: Offset, a: Offset, b: Offset) {
        assertTrue("Intermediate vertical position: $a / $point / $b", point.y > minOf(a.y, b.y) && point.y < maxOf(a.y, b.y))
        assertTrue("Intermediate horizontal position", point.x >= minOf(a.x, b.x) && point.x <= maxOf(a.x, b.x))
    }

    @Test fun oneButtonMovesToCornerAndBackWithContinuousVisualFrames() {
        show()
        val closed = center()
        capture("closed")
        ui.mainClock.autoAdvance = false
        button().performClick()
        ui.mainClock.advanceTimeBy(48)
        capture("turn-1")
        ui.mainClock.advanceTimeBy(64)
        val middle = center()
        capture("turn-2")
        ui.onAllNodesWithTag("password_stack_toggle").assertCountEquals(1)
        ui.onAllNodesWithContentDescription(context.getString(R.string.expand)).assertCountEquals(0)
        ui.mainClock.advanceTimeBy(64)
        capture("turn-3")
        ui.mainClock.advanceTimeBy(800)
        val open = center()
        capture("open")
        assertTrue("Move up and towards the trailing corner", open.y < closed.y && open.x > closed.x)
        assertBetween(middle, closed, open)
        button().assertContentDescriptionEquals(context.getString(R.string.collapse)).performClick()
        ui.mainClock.advanceTimeBy(112)
        assertBetween(center(), closed, open)
        capture("close-mid")
        ui.mainClock.advanceTimeBy(800)
        assertEquals(closed, center())
        button().assertContentDescriptionEquals(context.getString(R.string.expand))
        ui.runOnIdle { assertEquals(2, toggles) }
    }

    @Test fun clickingTheMovingButtonReversesWithoutDuplicateTargets() {
        show()
        val closed = center()
        button().performClick()
        val open = center()
        button().performClick()
        ui.waitForIdle()
        assertEquals(closed, center())
        ui.mainClock.autoAdvance = false
        button().performClick()
        ui.mainClock.advanceTimeBy(112)
        ui.runOnIdle { assertEquals(3, toggles) }
        val before = center()
        button().performClick()
        ui.mainClock.advanceTimeByFrame()
        val after = center()
        ui.runOnIdle { assertEquals("A moving button must accept the reverse tap", 4, toggles) }
        assertBetween(after, closed, open)
        assertTrue("Reversal must retain its current position", (after - before).getDistance() < 4f)
        ui.onAllNodesWithTag("password_stack_toggle").assertCountEquals(1)
        ui.mainClock.advanceTimeBy(800)
        assertEquals(closed, center())
    }

    @Test fun reducedMotionSnapsPositionAndInterruptsAnActiveTurn() {
        reduced = true
        show()
        val closed = center()
        ui.mainClock.autoAdvance = false
        button().performClick()
        ui.mainClock.advanceTimeByFrame()
        val open = center()
        ui.mainClock.advanceTimeBy(800)
        assertEquals(open, center())
        button().performClick()
        ui.mainClock.advanceTimeByFrame()
        assertEquals(closed, center())
        ui.mainClock.advanceTimeBy(800)
        ui.runOnIdle { reduced = false }
        ui.mainClock.advanceTimeByFrame()
        button().performClick()
        ui.mainClock.advanceTimeBy(112)
        assertBetween(center(), closed, open)
        ui.runOnIdle { reduced = true }
        ui.mainClock.advanceTimeByFrame()
        assertEquals(open, center())
    }

    @Test fun largeRtlLayoutMovesToItsTrailingCornerAndKeepsAFullTouchTarget() {
        show(largeRtl = true)
        val closed = center()
        button().performClick()
        val open = center()
        assertTrue(open.x < closed.x && open.y < closed.y)
        button().getUnclippedBoundsInRoot().let {
            assertTrue((it.right - it.left).value >= 48f && (it.bottom - it.top).value >= 48f)
        }
        capture("large-rtl")
        button().performClick()
        assertEquals(closed, center())
    }

    @Test fun badgeMovesIntoTheCountHeaderWithoutDuplicateTitleSemantics() {
        show()
        fun badgeCenter() = ui.onNodeWithTag("password_stack_layers", useUnmergedTree = true)
            .getUnclippedBoundsInRoot().let { Offset((it.left.value + it.right.value) / 2f,
                (it.top.value + it.bottom.value) / 2f) }
        val closed = badgeCenter()
        ui.mainClock.autoAdvance = false
        button().performClick()
        ui.mainClock.advanceTimeBy(112)
        val middle = badgeCenter()
        ui.onAllNodesWithTag("password_stack_layers", useUnmergedTree = true).assertCountEquals(1)
        ui.onAllNodesWithText(context.getString(R.string.passwords_count, entries.size))
            .assertCountEquals(1)
        // Expanded body owns the title; its outgoing header has no second accessible copy.
        ui.onAllNodesWithText(entries.first().title).assertCountEquals(1)
        ui.mainClock.advanceTimeBy(800)
        val open = badgeCenter()
        assertTrue(open.x < closed.x && open.y < closed.y)
        assertBetween(middle, closed, open)
        button().performClick()
        ui.mainClock.advanceTimeBy(800)
        ui.onAllNodesWithText(context.getString(R.string.passwords_count, entries.size))
            .assertCountEquals(0)
        ui.onAllNodesWithText(entries.first().title).assertCountEquals(1)
    }

    @Test fun collapsedSelectionAndHostRemovalDoNotLeaveAnExtraButton() {
        selecting = true
        show()
        ui.onAllNodesWithTag("password_stack_toggle").assertCountEquals(0)
        ui.runOnIdle { selecting = false }
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        button().performClick()
        ui.mainClock.advanceTimeBy(80)
        ui.runOnIdle { mounted = false }
        ui.mainClock.advanceTimeByFrame()
        ui.onAllNodesWithTag("password_stack_toggle").assertCountEquals(0)
        entries.forEach { ui.onAllNodesWithText(it.title).assertCountEquals(0) }
    }
}

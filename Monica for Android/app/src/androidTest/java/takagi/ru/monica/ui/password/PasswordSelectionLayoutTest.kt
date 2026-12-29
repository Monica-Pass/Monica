package takagi.ru.monica.ui.password

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.PasswordCardDisplayMode
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

class PasswordSelectionLayoutTest {
    @get:Rule val ui = createComposeRule()
    private val single = PasswordEntry(id = 1, title = "Studio", username = "member", website = "", password = "")
    private val project = listOf(2L, 3L).map { single.copy(id = it, title = "Design project", passwordGroupId = "project") }
    private val stack = listOf(single.copy(id = 4, title = "Archive"), single.copy(id = 5, title = "Journal"))
    private val groups = listOf(stack, listOf(single), project)
    private var selecting by mutableStateOf(false)
    private var selected by mutableStateOf(emptySet<Long>())
    private var reduced by mutableStateOf(false)
    private var mode by mutableStateOf(PasswordCardDisplayMode.SHOW_ALL)
    private var opened = 0

    private fun show(rtl: Boolean = false) = ui.setContent {
        val density = LocalDensity.current.density
        CompositionLocalProvider(
            LocalReduceAnimations provides true,
            LocalExpansionAnimationsEnabled provides !reduced,
            LocalDensity provides Density(density, if (rtl) 1.5f else 1f),
            LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Column(Modifier.width(330.dp).background(MaterialTheme.colorScheme.background).padding(8.dp).testTag("list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEachIndexed { index, rows ->
                        val keys = rows.mapTo(mutableSetOf()) { it.id }
                        fun toggle() { selected = if (selected.containsAll(keys)) selected - keys else selected + keys }
                        Box(Modifier.testTag("row$index")) {
                            StackedPasswordGroup(rows, false, StackCardMode.AUTO, onToggleExpand = {}, onPasswordClick = {},
                                onSwipeLeft = {}, onSwipeRight = {}, onGroupSwipeRight = { selecting = true; toggle() },
                                onToggleFavorite = {}, isSelectionMode = selecting,
                                selectedPasswords = selected, onToggleSelection = { toggle() },
                                onOpenMultiPasswordDialog = { opened++ }, onLongClick = { selecting = true; toggle() },
                                passwordCardDisplayMode = mode, passwordCardDisplayFields = listOf(PasswordCardDisplayField.USERNAME),
                                enableSharedBounds = false)
                        }
                    }
                }
            }
        }
    }
    private fun bounds() = groups.indices.map { ui.onNodeWithTag("row$it").getUnclippedBoundsInRoot() }
    private fun capture(label: String) {
        if (InstrumentationRegistry.getArguments().getString("recordSelectionGeometry") == "true") {
            File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "selection-$label.png").outputStream().use {
                ui.onNodeWithTag("list").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test fun stableRowsAndAlignedControls() = checkMode(false)
    @Test fun stableRowsAndAlignedControlsInLargeRtl() = checkMode(true)
    private fun checkMode(rtl: Boolean) {
        show(rtl)
        val before = bounds()
        if (!rtl) capture("browse")
        ui.mainClock.autoAdvance = false
        ui.onNodeWithText("Design project").performSemanticsAction(SemanticsActions.OnLongClick)
        for (step in listOf(16L, 80L, 240L)) {
            ui.mainClock.advanceTimeBy(step)
            assertEquals("Mode change moved rows", before, bounds())
        }
        val checks = ui.onAllNodes(isToggleable(), useUnmergedTree = true)
        checks.assertCountEquals(3)
        // Semantic traversal order can vary with layout direction. Match each control to its own row.
        fun checkbox(index: Int) = ui.onNode(isToggleable() and hasAnyAncestor(hasTestTag("row$index")), useUnmergedTree = true)
        val boxes = groups.indices.map { checkbox(it).getUnclippedBoundsInRoot() }
        val centers = boxes.map { (it.left + it.right).value / 2 }
        assertTrue("Checkbox X centers (dp): $centers", centers.max() - centers.min() < 0.7f)
        for (i in 1..2) {
            val row = before[i]
            val box = boxes[i]
            val delta = ((box.top + box.bottom) - (row.top + row.bottom)).value / 2
            assertTrue("row $i: checkbox=$box, card=$row, center offset=$delta dp", kotlin.math.abs(delta) < 0.7f)
        }
        ui.runOnIdle { assertEquals(setOf(2L,3L), selected) }
        checkbox(2).performClick()
        ui.runOnIdle { assertTrue(selected.isEmpty()) }
        checkbox(2).performClick()
        ui.runOnIdle { assertEquals(setOf(2L,3L), selected) }
        ui.mainClock.advanceTimeBy(240)
        if (!rtl) capture("select")
        ui.runOnIdle { selecting = false; selected = emptySet() }
        ui.mainClock.advanceTimeBy(32)
        assertEquals(before, bounds())
        checks.assertCountEquals(0)
        ui.onNodeWithText("Design project").performClick()
        ui.runOnIdle { assertEquals(1, opened) }
        if (!rtl) {
            ui.mainClock.autoAdvance = true
            ui.onNodeWithTag("row2").performTouchInput { swipeRight() }
            ui.runOnIdle { assertTrue(selecting); assertEquals(setOf(2L, 3L), selected) }
            assertEquals("Swipe changed the resting bounds", before, bounds())
        }
    }

    @Test fun realHeightChangesHaveIntermediateFramesAndReducedMotionSnaps() {
        mode = PasswordCardDisplayMode.TITLE_ONLY
        show()
        val small = bounds()[2].height
        ui.mainClock.autoAdvance = false
        ui.runOnIdle { mode = PasswordCardDisplayMode.SHOW_ALL }
        ui.mainClock.advanceTimeBy(80)
        val mid = bounds()[2].height
        ui.mainClock.advanceTimeBy(240)
        val full = bounds()[2].height
        assertTrue("Expected real intermediate height: $small, $mid, $full", small < mid && mid < full)
        ui.runOnIdle { reduced = true; mode = PasswordCardDisplayMode.TITLE_ONLY }
        ui.mainClock.advanceTimeByFrame()
        assertEquals(small, bounds()[2].height)
    }
}

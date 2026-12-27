package takagi.ru.monica.ui.common.selection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

class SelectionActionSlotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rotatingGlyphLeavesOneStableActionEvenWhenReversed() {
        var selecting by mutableStateOf(false)
        var animate by mutableStateOf(true)
        var opened = 0
        var toggled = 0
        compose.setContent {
            CompositionLocalProvider(LocalExpansionAnimationsEnabled provides animate) {
                Box(Modifier.testTag("slot")) {
                    SelectionActionSlot(selecting, false, { toggled++ }, size = 32.dp) {
                        IconButton(onClick = { opened++ }) {
                            Box(Modifier.size(20.dp).background(Color.Red).testTag("glyph"))
                        }
                    }
                }
            }
        }
        val slot = compose.onNodeWithTag("slot")
        val initial = slot.getUnclippedBoundsInRoot()
        fun glyphWidth() = compose.onNodeWithTag("glyph", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.width
        val full = glyphWidth()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { selecting = true }
            compose.mainClock.advanceTimeBy(96)
            val mid = glyphWidth()
            assertTrue("Expected a shrinking glyph: $mid of $full", mid > 0f && mid < full)
            assertEquals(initial, slot.getUnclippedBoundsInRoot())
            compose.onAllNodes(isToggleable()).assertCountEquals(1)
            slot.performTouchInput { click() }
            compose.runOnIdle {
                assertEquals(1, toggled)
                assertEquals(0, opened)
                selecting = false
            }
            compose.mainClock.advanceTimeBy(600)
            compose.onAllNodes(isToggleable()).assertCountEquals(0)
            slot.performTouchInput { click() }
            compose.runOnIdle {
                assertEquals(1, opened)
                animate = false
                selecting = true
            }
            compose.mainClock.advanceTimeBy(48)
            compose.onNodeWithTag("glyph", useUnmergedTree = true).assertDoesNotExist()
            assertEquals(initial, slot.getUnclippedBoundsInRoot())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}

package takagi.ru.monica.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.DockEntry
import takagi.ru.monica.ui.dockfab.DockEditor
import takagi.ru.monica.ui.password.PasswordStackRows
import takagi.ru.monica.ui.screens.BlacklistScreen

class DesignInteractionTest {
    @get:Rule val ui = createComposeRule()

    @Test fun tappingTheSelectedDockRowCollapsesAndReopensItsSlots() {
        ui.setContent {
            MaterialTheme {
                DockEditor(
                    dock = listOf(DockEntry.PASSWORDS, DockEntry.AUTHENTICATOR),
                    selected = DockEntry.PASSWORDS, slots = listOf(null, null), unused = emptyList(),
                    autoHide = false, onSelect = {}, onSlot = {}, onSwap = {}, onReorder = { _, _ -> },
                    onAdd = {}, onHide = {}, onAutoHide = {}, onReset = {}, onBack = {},
                )
            }
        }
        ui.onNodeWithTag("swap").assertExists()
        ui.onNodeWithTag("row_PASSWORDS").performClick()
        ui.onNodeWithTag("swap").assertDoesNotExist()
        ui.onNodeWithTag("row_PASSWORDS").performClick()
        ui.onNodeWithTag("swap").assertExists()
    }

    @Test fun missingAppCanBeFoundByPackageAndRemovedFromBlacklist() {
        val missing = "test.monica.missing.application"
        var blocked by mutableStateOf(setOf(missing, "test.monica.other.application"))
        ui.setContent {
            MaterialTheme {
                BlacklistScreen(blocked, {}) { pkg, checked ->
                    blocked = if (checked) blocked + pkg else blocked - pkg
                }
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput("MISSING")
        ui.waitUntil(10_000) { ui.onAllNodesWithText(missing).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("test.monica.other.application").assertDoesNotExist()
        ui.onNodeWithText(missing).performClick()
        ui.runOnIdle { assertEquals(setOf("test.monica.other.application"), blocked) }
    }

    @Test fun onlySelectionModeReordersRowsAfterALongPress() {
        var choosing by mutableStateOf(false)
        var order by mutableStateOf(listOf(1, 2, 3))
        ui.setContent {
            MaterialTheme {
                PasswordStackRows(order, choosing, 4.dp, Modifier.fillMaxWidth(), { order = it }) { id, handle, _ ->
                    Box(handle.fillMaxWidth().height(72.dp).testTag("row_$id"))
                }
            }
        }
        fun moveFirst() {
            val first = ui.onNodeWithTag("row_1")
            val distance = ui.onNodeWithTag("row_2").fetchSemanticsNode().boundsInRoot.center.y -
                first.fetchSemanticsNode().boundsInRoot.center.y
            first.performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150)
                moveBy(Offset(0f, distance * 0.25f), delayMillis = 160)
            }
            ui.waitForIdle()
            first.performTouchInput { moveBy(Offset(0f, distance * 0.8f), delayMillis = 180) }
            ui.waitForIdle()
            first.performTouchInput { up() }
            ui.waitForIdle()
        }
        moveFirst()
        assertEquals(listOf(1, 2, 3), order)
        ui.runOnIdle { choosing = true }
        moveFirst()
        assertEquals(listOf(2, 1, 3), order)
    }
}

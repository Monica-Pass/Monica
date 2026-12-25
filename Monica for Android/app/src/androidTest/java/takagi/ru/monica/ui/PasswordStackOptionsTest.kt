package takagi.ru.monica.ui

import android.graphics.Bitmap
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordCardDisplayMode
import takagi.ru.monica.ui.password.StackCardMode
import java.io.File

class PasswordStackOptionsTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    private fun label(res: Int) = context.getString(res)
    private fun radioRow(res: Int) = ui.onNode(radio and hasText(label(res)))
    private fun header(res: Int) = ui.onNodeWithText(label(res))

    @Composable private fun Host(light: Boolean = false, content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = if (light) lightColorScheme() else darkColorScheme(), content = content)
    }

    private fun capture(name: String) {
        ui.waitForIdle()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(context.filesDir, "stack-options-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { bitmap.recycle() }
    }

    @Test fun overviewShowsCurrentChoicesAndOnlyTheOpenGroupOffersActions() {
        val changes = mutableListOf<String>()
        var open by mutableStateOf(true)
        var mode by mutableStateOf("smart")
        ui.setContent { Host { if (open) PasswordDisplayOptionsSheet(StackCardMode.AUTO, mode,
            PasswordCardDisplayMode.TITLE_ONLY, { open = false }, { changes += it.name },
            { mode = it; changes += it }, { changes += it.name }) } }
        listOf(R.string.stack_mode_auto, R.string.group_mode_smart, R.string.display_mode_title_only).forEach {
            header(it).assertIsDisplayed()
        }
        ui.onAllNodes(radio).assertCountEquals(0)
        capture("overview")
        header(R.string.stack_mode_menu_title).performClick()
        ui.onAllNodes(radio).assertCountEquals(2)
        radioRow(R.string.stack_mode_auto).assertIsSelected()
        header(R.string.password_card_display_mode_title).performScrollTo().performClick()
        ui.onAllNodes(radio).assertCountEquals(3)
        radioRow(R.string.display_mode_title_only).assertIsSelected()
        header(R.string.group_mode_menu_title).performScrollTo().performClick()
        ui.onAllNodes(radio).assertCountEquals(7)
        radioRow(R.string.group_mode_smart).assertIsSelected()
        radioRow(R.string.group_mode_account).performScrollTo().assertIsDisplayed().performClick()
        ui.waitUntil { !open }
        ui.runOnIdle { assertEquals(listOf("account"), changes); open = true }
        header(R.string.group_mode_account).assertIsDisplayed()
        header(R.string.group_mode_menu_title).performScrollTo().performClick()
        radioRow(R.string.group_mode_account).performScrollTo().assertIsSelected()
        capture("grouping")
        radioRow(R.string.group_mode_folder).performScrollTo().performClick()
        ui.waitUntil { !open }
        ui.runOnIdle { assertEquals(listOf("account", "folder"), changes) }
    }

    @Test fun batchDraftCanBeCancelledOrConfirmedAtLargeText() {
        var visible by mutableStateOf(true)
        var draft by mutableStateOf(ManualStackDialogMode.STACK)
        val applied = mutableListOf<ManualStackDialogMode>()
        ui.setContent { Host(light = true) {
            if (visible) PasswordStackModeDialog(9, draft, { draft = it }, { visible = false }, {
                applied += draft; visible = false
            })
        } }
        ui.onNodeWithText(context.getString(R.string.selected_items, 9)).assertIsDisplayed()
        ui.onAllNodes(radio).assertCountEquals(3)
        radioRow(R.string.batch_stack_mode_stack).assertIsSelected()
        capture("batch")
        radioRow(R.string.batch_stack_mode_never).performScrollTo().performClick().assertIsSelected()
        header(R.string.cancel).assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(emptyList<ManualStackDialogMode>(), applied); draft = ManualStackDialogMode.STACK; visible = true }
        radioRow(R.string.batch_stack_mode_auto).performScrollTo().performClick()
        header(R.string.confirm).assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(listOf(ManualStackDialogMode.AUTO_STACK), applied) }
    }
}

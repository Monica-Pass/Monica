package takagi.ru.monica.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.components.PasswordEntryPickerBottomSheet
import takagi.ru.monica.ui.screens.NativeCreateGroupDialog
import takagi.ru.monica.ui.screens.PasskeyListItem
import takagi.ru.monica.ui.theme.MonicaTheme

class EditorPanelsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun groupRetainsAdvancedSequenceAndRequiresAName() {
        var submitted: Pair<String?, String?>? = null
        compose.setContent {
            MonicaTheme {
                NativeCreateGroupDialog(emptyMap(), emptyMap(), {}) { update, done ->
                    submitted = update.name to update.defaultAutoTypeSequence
                    done(null)
                }
            }
        }
        compose.onNodeWithTag("group_create").assertIsNotEnabled()
        compose.onNodeWithTag("group_name").performTextInput(" Example ")
        val advanced = compose.onNodeWithTag("group_advanced")
        advanced.performScrollTo().performClick()
        val sequence = compose.onNodeWithTag("group_sequence")
        sequence.performScrollTo().performTextInput("{USERNAME}{TAB}")
        advanced.performScrollTo().performClick()
        sequence.assertDoesNotExist()
        advanced.performScrollTo().performClick()
        sequence.assertTextContains("{USERNAME}{TAB}")
        compose.onNodeWithTag("group_create").performClick()
        compose.runOnIdle { assertEquals("Example" to "{USERNAME}{TAB}", submitted) }
    }

    @Test fun passwordSourceFilterCanBeClearedAndSelectionReturnsOriginalEntry() {
        val local = PasswordEntry(id = 1, title = "Local example", website = "", username = "alpha", password = "")
        val other = local.copy(id = 2, title = "External example", username = "beta", keepassDatabaseId = 314)
        var picked: PasswordEntry? = null
        compose.setContent {
            MonicaTheme {
                PasswordEntryPickerBottomSheet(true, "Examples", listOf(local, other), onSelect = { picked = it }, onDismiss = {})
            }
        }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.filter_title)).performClick()
        compose.onNode(hasText(compose.activity.getString(R.string.filter_keepass)) and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText(local.title).assertDoesNotExist()
        compose.onNodeWithText(other.title).assertExists()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.clear)).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("ALPHA")
        compose.onNodeWithText(other.title).assertDoesNotExist()
        compose.onNodeWithText(local.title).performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertSame(local, picked) }
    }

    @Test fun passkeySelectionKeepsTheCardHeightAndWholeRowTarget() {
        val entry = PasskeyEntry(credentialId = "sample", rpId = "example.invalid", rpName = "Example",
            userId = "sample", userName = "sample", userDisplayName = "Sample", publicKey = "", privateKeyAlias = "")
        var selected by mutableStateOf(false)
        compose.setContent {
            MonicaTheme {
                PasskeyListItem(entry, null, "", isSelected = selected, selectionMode = selected,
                    onClick = {}, onToggleSelect = { selected = false }, modifier = Modifier.testTag("card"))
            }
        }
        val card = compose.onNodeWithTag("card")
        val height = card.fetchSemanticsNode().size.height
        compose.runOnIdle { selected = true }
        compose.waitForIdle()
        assertEquals(height, card.fetchSemanticsNode().size.height)
        compose.onNode(isSelected() and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(false, selected) }
        assertEquals(height, card.fetchSemanticsNode().size.height)
    }
}

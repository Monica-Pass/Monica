package takagi.ru.monica.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.suggestions.CommonInfoTestActivity

/**
 * Regression guard for the shared Monica text field.
 *
 * Material3's OutlinedTextField uses LocalTextStyle for its input text
 * (MaterialTheme.bodyLarge: 16sp with a 24sp line height). The package-local
 * wrapper used by Monica must keep that contract; TextStyle.Default silently
 * falls back to the platform 14sp default.
 */
@RunWith(AndroidJUnit4::class)
class OutlinedTextFieldTypographyTest {
    @get:Rule
    val compose = createAndroidComposeRule<CommonInfoTestActivity>()

    // Keep the content installed if a configuration change recreates the host.
    private fun show(content: @Composable () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            CommonInfoTestActivity.content = content
        }
        compose.waitForIdle()
    }

    @After
    fun clearContent() = show {}

    private fun assertBodyLarge(tag: String) {
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>()
            action(layouts)
            val layout = layouts.single()
            assertEquals("fontSize for $tag", 16f, layout.layoutInput.style.fontSize.value, 0.01f)
            assertEquals("lineHeight for $tag", 24f, layout.layoutInput.style.lineHeight.value, 0.01f)
        }
    }

    @Test
    fun stringOverloadInheritsMaterialBodyLarge() {
        show {
            MaterialTheme {
                OutlinedTextField(
                    value = "example",
                    onValueChange = {},
                    modifier = Modifier.testTag("string_field"),
                )
            }
        }
        assertBodyLarge("string_field")
    }

    @Test
    fun textFieldValueOverloadInheritsMaterialBodyLarge() {
        show {
            MaterialTheme {
                var value by remember { mutableStateOf(TextFieldValue("example")) }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.testTag("value_field"),
                )
            }
        }
        assertBodyLarge("value_field")
    }

    @Test
    fun filledFormBranchInheritsMaterialBodyLarge() {
        show {
            MaterialTheme {
                CompositionLocalProvider(LocalFilledEntryForm provides true) {
                    Column {
                        OutlinedTextField(
                            value = "example",
                            onValueChange = {},
                            modifier = Modifier.testTag("filled_field"),
                        )
                    }
                }
            }
        }
        assertBodyLarge("filled_field")
    }
}

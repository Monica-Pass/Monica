package takagi.ru.monica.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.suggestions.CommonInfoTestActivity

@RunWith(AndroidJUnit4::class)
class MonicaTextFieldStyleTest {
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

    @Test
    fun helperUsesMaterialBodyLargeWithoutOverridingDirection() {
        var captured: TextStyle? = null
        show {
            MaterialTheme {
                captured = monicaFieldTextStyle()
            }
        }
        val style = requireNotNull(captured)
        assertEquals(16f, style.fontSize.value, 0.01f)
        assertEquals(24f, style.lineHeight.value, 0.01f)
    }

    @Test
    fun helperKeepsLtrForProtocolFields() {
        var captured: TextStyle? = null
        show {
            MaterialTheme {
                captured = monicaFieldTextStyle(TextDirection.Ltr)
            }
        }
        val style = requireNotNull(captured)
        assertEquals(16f, style.fontSize.value, 0.01f)
        assertEquals(24f, style.lineHeight.value, 0.01f)
        assertEquals(TextDirection.Ltr, style.textDirection)
    }

    @Test
    fun masterPasswordFieldUsesBodyLargeMetrics() {
        show {
            MaterialTheme {
                MasterPasswordTextField(
                    value = "example",
                    onValueChange = {},
                    visible = true,
                    onVisibilityChange = {},
                    modifier = Modifier.testTag("master_field"),
                )
            }
        }
        compose.onNodeWithTag("master_field").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>()
            action(layouts)
            val layout = layouts.single()
            assertEquals(16f, layout.layoutInput.style.fontSize.value, 0.01f)
            assertEquals(24f, layout.layoutInput.style.lineHeight.value, 0.01f)
        }
    }
}

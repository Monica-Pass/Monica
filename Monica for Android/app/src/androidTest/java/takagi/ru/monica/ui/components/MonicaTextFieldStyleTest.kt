package takagi.ru.monica.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonicaTextFieldStyleTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun helperUsesMaterialBodyLargeWithoutOverridingDirection() {
        var captured: TextStyle? = null
        compose.setContent {
            MaterialTheme {
                captured = monicaFieldTextStyle()
            }
        }
        compose.waitForIdle()
        val style = requireNotNull(captured)
        assertEquals(16f, style.fontSize.value, 0.01f)
        assertEquals(24f, style.lineHeight.value, 0.01f)
    }

    @Test
    fun helperKeepsLtrForProtocolFields() {
        var captured: TextStyle? = null
        compose.setContent {
            MaterialTheme {
                captured = monicaFieldTextStyle(TextDirection.Ltr)
            }
        }
        compose.waitForIdle()
        val style = requireNotNull(captured)
        assertEquals(16f, style.fontSize.value, 0.01f)
        assertEquals(24f, style.lineHeight.value, 0.01f)
        assertEquals(TextDirection.Ltr, style.textDirection)
    }

    @Test
    fun masterPasswordFieldUsesBodyLargeMetrics() {
        compose.setContent {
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
        compose.waitForIdle()
        compose.onNodeWithTag("master_field").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val layouts = mutableListOf<TextLayoutResult>()
            action(layouts)
            val layout = layouts.single()
            assertEquals(16f, layout.layoutInput.style.fontSize.value, 0.01f)
            assertEquals(24f, layout.layoutInput.style.lineHeight.value, 0.01f)
        }
    }
}

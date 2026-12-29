package takagi.ru.monica.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R

class ItemEditorSaveFabTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val saveLabel get() = context.getString(R.string.save)

    @Test
    fun enabledStateShowsLabelAndInvokesSave() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                ItemEditorSaveFab(
                    canSave = true,
                    isSaving = false,
                    onClick = { clicks++ },
                    modifier = Modifier.testTag("test_editor_save"),
                )
            }
        }

        compose.onNodeWithTag("test_editor_save")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assert(hasContentDescription(saveLabel))

        compose.onNodeWithText(saveLabel, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("test_editor_save").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
        compose.onNodeWithContentDescription(saveLabel).assertExists()
    }

    @Test
    fun invalidStateExposesDisabledSemanticsAndBlocksClicks() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                ItemEditorSaveFab(
                    canSave = false,
                    isSaving = false,
                    onClick = { clicks++ },
                    modifier = Modifier.testTag("test_editor_save"),
                )
            }
        }

        compose.onNodeWithTag("test_editor_save")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assert(hasContentDescription(saveLabel))

        compose.onNodeWithText(saveLabel, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("test_editor_save").performTouchInput { click() }
        compose.runOnIdle { assertEquals(0, clicks) }
    }

    @Test
    fun savingStateExposesDisabledSemanticsKeepsLabelAndBlocksClicks() {
        var clicks = 0
        compose.mainClock.autoAdvance = false
        try {
            compose.setContent {
                MaterialTheme {
                    ItemEditorSaveFab(
                        canSave = true,
                        isSaving = true,
                        onClick = { clicks++ },
                        modifier = Modifier.testTag("test_editor_save"),
                    )
                }
            }
            compose.mainClock.advanceTimeByFrame()

            compose.onNodeWithTag("test_editor_save")
                .assertIsDisplayed()
                .assertIsNotEnabled()
                .assert(SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate
                ))
                .assert(hasContentDescription(saveLabel))

            compose.onNodeWithText(saveLabel, useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithTag("test_editor_save").performTouchInput { click() }
            compose.mainClock.advanceTimeByFrame()
            assertEquals(0, clicks)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun largeTextKeepsLabelVisibleAndActionable() {
        var clicks = 0
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    ItemEditorSaveFab(
                        canSave = true,
                        isSaving = false,
                        onClick = { clicks++ },
                        modifier = Modifier.testTag("test_editor_save"),
                    )
                }
            }
        }

        compose.onNodeWithTag("test_editor_save")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assert(hasContentDescription(saveLabel))

        compose.onNodeWithText(saveLabel, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("test_editor_save").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}

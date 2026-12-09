package takagi.ru.monica.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsSecurityPullCardMotionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tinyPullAndReverseFollowTheFingerWithoutAnInitialHeightJump() {
        verifyHeightAlongPull(width = 340.dp, fontScale = 1f)
    }

    @Test
    fun largeTextInANarrowColumnStillGrowsFromItsMeasuredRestingHeight() {
        verifyHeightAlongPull(width = 224.dp, fontScale = 2f)
    }

    private fun verifyHeightAlongPull(width: Dp, fontScale: Float) {
        val drag = mutableFloatStateOf(0f)
        var openRequests = 0
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                    Box(Modifier.width(width)) {
                        SecurityAnalysisPullCard(
                            pullOffset = drag.floatValue * 100f,
                            triggerDistance = 100f,
                            isArmed = drag.floatValue >= 1f,
                            onOpen = { openRequests++ },
                            modifier = Modifier.testTag("analysis_pull_test_card"),
                        )
                    }
                }
            }
        }
        val card = compose.onNodeWithTag("analysis_pull_test_card")
        fun heightAt(progress: Float): Float {
            compose.runOnIdle { drag.floatValue = progress }
            return card.fetchSemanticsNode().boundsInRoot.height
        }

        val collapsed = heightAt(0f)
        val expanded = heightAt(1f)
        assertTrue("The fixture must have an observable expansion", expanded > collapsed + 20f)
        heightAt(0f)
        val samples = listOf(0.005f, 0.012f, 0.025f, 0.10f, 0.18f, 0.25f, 0.5f, 0.75f, 1f)
        for (progress in samples + samples.asReversed() + 0f) {
            val actual = heightAt(progress)
            val expected = collapsed + (expanded - collapsed) * progress
            assertTrue(
                "width=$width, fontScale=$fontScale, progress=$progress: height $actual px " +
                    "jumps away from $expected px (rest=$collapsed, expanded=$expanded)",
                abs(actual - expected) <= 2f,
            )
        }
        compose.runOnIdle { assertEquals("Dragging the card does not invoke its click", 0, openRequests) }
        card.performClick()
        compose.runOnIdle { assertEquals(1, openRequests) }
    }
}

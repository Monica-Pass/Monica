package takagi.ru.monica.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

class NoteModeMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var preview by mutableStateOf(false)
    private var reduced by mutableStateOf(false)
    private var callbacks = 0

    private fun show(direction: LayoutDirection = LayoutDirection.Ltr, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(
                // MainActivity disables shared transitions; local mode switching must still animate.
                LocalReduceAnimations provides true,
                LocalExpansionAnimationsEnabled provides !reduced,
                LocalLayoutDirection provides direction,
                LocalDensity provides Density(LocalDensity.current.density, fontScale)
            ) {
                MaterialTheme(colorScheme = lightColorScheme(
                    primary = Color.Red, onPrimary = Color.Black,
                    surfaceContainerHighest = Color.Gray, onSurfaceVariant = Color.Black
                )) {
                    Box(Modifier.widthIn(max = 240.dp).testTag("mode-switch")) {
                        NoteModeSegmentedSwitch(preview, { preview = it; callbacks++ })
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun tabs() = compose.onAllNodes(
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    )

    /** Locate the rendered capsule, excluding all black labels and the gray track. */
    private fun capsuleCenter(): Float {
        val pixels = compose.onNodeWithTag("mode-switch").captureToImage().toPixelMap()
        var left = pixels.width
        var right = 0
        var count = 0
        for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
            val color = pixels[x, y]
            // Include red under the black ripple, but reject gray track and black text.
            if (color.red > 0.45f && color.red - color.green > 0.35f &&
                color.red - color.blue > 0.35f) {
                left = minOf(left, x)
                right = maxOf(right, x)
                count++
            }
        }
        assertTrue("Selected capsule remains visible", count > 100)
        return (left + right) / 2f
    }

    @Test fun selectionSlidesAndRapidReversalKeepsOneContinuousIndicator() {
        show()
        val start = capsuleCenter()
        tabs()[1].performClick()
        compose.mainClock.advanceTimeBy(64)
        val middle = capsuleCenter()
        assertTrue("Capsule must move before settling", middle > start + 3f)
        compose.mainClock.advanceTimeBy(1200)
        compose.waitForIdle()
        val end = capsuleCenter()
        assertTrue("Must render an intermediate position", middle < end - 3f)
        tabs()[1].assertIsSelected()
        assertEquals(1, callbacks)

        tabs()[0].performClick()
        compose.mainClock.advanceTimeBy(64)
        val returning = capsuleCenter()
        assertTrue(returning > start + 3f && returning < end - 3f)
        tabs()[1].performClick()
        compose.mainClock.advanceTimeByFrame()
        val reversed = capsuleCenter()
        assertTrue("Reversal must not teleport to its endpoint", reversed < end - 3f)
        compose.mainClock.advanceTimeBy(1200)
        assertEquals(end, capsuleCenter(), 1f)
        assertEquals(3, callbacks)
    }

    @Test fun largeTextRtlSlidesInTheReadingDirectionAndKeepsTouchTargets() {
        show(LayoutDirection.Rtl, 2f)
        tabs().assertCountEquals(2)
        tabs()[0].assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        tabs()[1].assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        val start = capsuleCenter()
        tabs()[1].performClick()
        compose.mainClock.advanceTimeBy(64)
        val middle = capsuleCenter()
        compose.mainClock.advanceTimeBy(1200)
        val end = capsuleCenter()
        assertTrue(end + 3f < middle && middle < start - 3f)
        tabs()[1].assertIsSelected()
        assertEquals(1, callbacks)
    }

    @Test fun reducedMotionChangesSelectionWithoutMovingAfterTheNextFrame() {
        reduced = true
        show()
        val start = capsuleCenter()
        tabs()[1].performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        val end = capsuleCenter()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(end, capsuleCenter(), 1f)
        assertTrue(end > start + 3f)
        tabs()[1].assertIsSelected()
        assertEquals(1, callbacks)
    }
}

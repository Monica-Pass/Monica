package takagi.ru.monica.ui

import android.animation.ValueAnimator
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.ui.gestures.SwipeActions
import takagi.ru.monica.ui.theme.MonicaTheme

class SwipeActionsDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val row get() = compose.onNodeWithTag("swipe-row")
    private val actions = mutableListOf<String>()
    private val widthFraction = mutableStateOf(1f)

    private fun show(direction: LayoutDirection = LayoutDirection.Ltr, toggleSelection: Boolean = false) {
        val selected = mutableStateOf(false)
        compose.setContent {
            MonicaTheme {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.padding(16.dp).fillMaxWidth(widthFraction.value)) {
                        SwipeActions(
                            onSwipeLeft = { actions.add("delete") },
                            onSwipeRight = {
                                actions.add("select")
                                if (toggleSelection) selected.value = !selected.value
                            },
                            isSwiped = selected.value,
                            allowSwipeLeft = !selected.value,
                            modifier = Modifier.testTag("swipe-row"),
                        ) {
                            Box(
                                Modifier.fillMaxWidth().height(80.dp).testTag("swipe-card")
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("demo.example.test")
                            }
                        }
                    }
                }
            }
        }
        row.assertIsDisplayed()
        assertSettled()
    }

    private fun displacement(): Float {
        val container = row.fetchSemanticsNode().layoutInfo
        val card = compose.onNodeWithTag("swipe-card").fetchSemanticsNode().layoutInfo
        return (card.coordinates.positionInRoot().x - container.coordinates.positionInRoot().x) / container.width
    }

    private fun drag(fraction: Float) {
        row.performTouchInput {
            down(center)
            repeat(8) { step ->
                moveTo(center + Offset(width * fraction * (step + 1) / 8f, 0f), delayMillis = 16)
            }
        }
        compose.waitForIdle()
    }

    private fun assertSettled(vararg expected: String) {
        compose.waitForIdle()
        assertEquals(0f, displacement(), 0.001f)
        compose.runOnIdle { assertEquals(expected.toList(), actions) }
    }

    @Test
    fun leftDragDeletesOnceAfterRebound() {
        show()
        drag(-0.42f)
        val opened = displacement()
        assertTrue("Expected resisted left drag, got $opened", opened in -0.39f..-0.20f)
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        captureOpenRow()

        compose.mainClock.autoAdvance = false
        try {
            row.performTouchInput { up() }
            if (ValueAnimator.areAnimatorsEnabled()) {
                compose.mainClock.advanceTimeBy(64)
                val returning = displacement()
                assertTrue("Expected rebound, got $returning", returning > opened && returning < 0f)
                compose.runOnIdle { assertTrue(actions.isEmpty()) }
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        assertSettled("delete")
    }

    @Test
    fun rightDragSelectsOnceOnRelease() {
        show()
        drag(0.42f)
        assertTrue(displacement() > 0.20f)
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        row.performTouchInput { up() }
        assertSettled("select")
    }

    @Test
    fun resizingCancelsAnArmedSwipeAndUsesTheNewThreshold() {
        show()
        drag(0.42f)
        assertTrue(displacement() > 0.20f)
        compose.runOnIdle { widthFraction.value = 0.5f }
        row.performTouchInput { up() }
        assertSettled()
        drag(0.36f)
        row.performTouchInput { up() }
        assertSettled("select")
    }

    @Test
    fun selectingAndDeselectingKeepReboundingWhenDeleteAvailabilityChanges() {
        show(toggleSelection = true)
        repeat(2) { index ->
            drag(0.42f)
            val opened = displacement()
            compose.mainClock.autoAdvance = false
            try {
                row.performTouchInput { up() }
                compose.mainClock.advanceTimeBy(64)
                compose.runOnIdle { assertEquals(index + 1, actions.size) }
                if (ValueAnimator.areAnimatorsEnabled()) {
                    val returning = displacement()
                    assertTrue("Expected rebound after selection, got $returning", returning > 0f && returning < opened)
                }
            } finally {
                compose.mainClock.autoAdvance = true
            }
            assertSettled(*Array(index + 1) { "select" })
        }
    }

    @Test
    fun shortDragAndRetreatFromThresholdReboundWithoutAction() {
        show()
        drag(0.14f)
        assertTrue(displacement() in 0.01f..0.19f)
        row.performTouchInput { up() }
        assertSettled()

        drag(-0.42f)
        assertTrue(displacement() < -0.20f)
        row.performTouchInput { moveTo(center - Offset(width * 0.12f, 0f), delayMillis = 120) }
        assertTrue(displacement() in -0.19f..-0.01f)
        row.performTouchInput { up() }
        assertSettled()
    }

    @Test
    fun cancelledArmedDragReboundsAndAllowsNextSwipe() {
        show()
        drag(-0.42f)
        assertTrue(displacement() < -0.20f)
        row.performTouchInput { cancel() }
        assertSettled()
        drag(0.42f)
        row.performTouchInput { up() }
        assertSettled("select")
    }

    @Test
    fun rtlReversesPhysicalDirectionsAndReboundsBothWays() {
        show(LayoutDirection.Rtl)
        drag(-0.42f)
        assertTrue(displacement() < -0.20f)
        row.performTouchInput { up() }
        assertSettled("select")
        drag(0.42f)
        assertTrue(displacement() > 0.20f)
        row.performTouchInput { up() }
        assertSettled("select", "delete")
    }

    private fun captureOpenRow() {
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = row.captureToImage().asAndroidBitmap()
        File(context.filesDir, "swipe.png").outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
    }
}

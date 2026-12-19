package takagi.ru.monica.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import takagi.ru.monica.ui.dockfab.aboveSearchKeyboard

@RunWith(AndroidJUnit4::class)
class SettingsSearchDockInsetsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun dockUsesEveryCurrentImeInsetThroughOpenCloseAndReopen() {
        val open = mutableStateOf(false)
        val progress = mutableFloatStateOf(0f)
        val hostBottom = mutableFloatStateOf(0f)
        val ime = TestBottomInset()
        val nav = TestBottomInset()
        var density = 0f
        compose.setContent {
            val currentDensity = LocalDensity.current
            density = currentDensity.density
            val padding = rememberSettingsSearchDockPadding(open.value, progress, hostBottom, ime, nav)
            Box(Modifier.size(300.dp, 420.dp).testTag("dock_test_viewport")) {
                Box(Modifier.fillMaxSize().padding(bottom = with(currentDensity) { hostBottom.floatValue.toDp() })) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(padding).size(40.dp).testTag("dock_test_card"))
                }
            }
        }
        val viewport = compose.onNodeWithTag("dock_test_viewport")
        val dock = compose.onNodeWithTag("dock_test_card")
        fun assertFrame(keyboardDp: Int, expectedObstructionDp: Int, marginDp: Int, label: String) {
            compose.runOnIdle { ime.bottom.intValue = (keyboardDp * density).toInt() }
            val gap = viewport.fetchSemanticsNode().boundsInRoot.bottom - dock.fetchSemanticsNode().boundsInRoot.bottom
            assertEquals(label, (expectedObstructionDp + marginDp) * density, gap, 2f)
        }
        compose.runOnIdle {
            hostBottom.floatValue = 70f * density
            nav.bottom.intValue = (24f * density).toInt()
        }
        assertFrame(180, 70, 16, "A closed dock ignores an unrelated keyboard")
        compose.runOnIdle { open.value = true; progress.floatValue = 1f }
        for (height in listOf(48, 91, 153, 208, 256, 232)) {
            assertFrame(height, maxOf(70, height), 12, "Opening or revising the IME height $height dp")
        }

        // Closing the pill shape may finish before the system keyboard disappears.
        compose.runOnIdle {
            // Some IMEs also change the system bars. Equal insets do not mean the IME is gone.
            nav.bottom.intValue = ime.bottom.intValue
            open.value = false
            progress.floatValue = 0f
        }
        compose.runOnIdle { nav.bottom.intValue = (24f * density).toInt() }
        assertFrame(190, 190, 16, "Still tracking the keyboard while the pill is already a FAB")
        compose.runOnIdle { open.value = true; progress.floatValue = 1f }
        assertFrame(218, 218, 12, "Opening again before the earlier hide completes")
        compose.runOnIdle { open.value = false; progress.floatValue = 0f }
        assertFrame(150, 150, 16, "Still tracking the second close")
        assertFrame(0, 70, 16, "The tab already accounts for the bottom navigation")
        assertFrame(180, 70, 16, "Track ownership ends once the search keyboard is hidden")

        compose.runOnIdle { hostBottom.floatValue = 0f }
        assertFrame(0, 24, 16, "The standalone screen accounts for the system navigation inset")
    }

    @Test
    fun sideShortcutSlidesWithKeyboardAndReversesMidway() {
        val ime = TestBottomInset()
        val source = TestBottomInset()
        val target = TestBottomInset()
        val open = mutableStateOf(true)
        compose.setContent {
            Box(Modifier.fillMaxSize().testTag("root")) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(end = 88.dp, bottom = 80.dp)
                        .aboveSearchKeyboard(open.value, 72.dp, ime, source, target)
                        .size(48.dp).testTag("side")
                )
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag("side").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        val side = compose.onNodeWithTag("side")
        val slot = side.fetchSemanticsNode()
        val start = slot.positionInRoot
        val density = slot.layoutInfo.density.density
        val root = compose.onNodeWithTag("root").fetchSemanticsNode()
        val clearance = root.size.height - start.y - slot.size.height - 12 * density
        val travel = 160 * density
        val height = (clearance + travel).toInt()
        fun checkFrame(progress: Float, closing: Boolean = false) {
            compose.runOnIdle {
                open.value = !closing
                source.bottom.intValue = if (closing) height else 0
                target.bottom.intValue = if (closing) 0 else height
                ime.bottom.intValue = (clearance + travel * progress).toInt()
            }
            val point = side.fetchSemanticsNode().positionInRoot
            assertEquals("Horizontal progress $progress", start.x + 72 * density * progress, point.x, 1.5f)
            assertEquals("Vertical progress $progress", start.y - travel * progress, point.y, 1.5f)
        }
        for (fraction in listOf(0f, 0.05f, 0.25f, 0.5f, 0.75f, 1f)) checkFrame(fraction)
        checkFrame(0.5f, closing = true)
        checkFrame(0.75f)
        checkFrame(1f)
        for (fraction in listOf(0.75f, 0.5f, 0.25f, 0f)) checkFrame(fraction, closing = true)
        compose.runOnIdle { ime.bottom.intValue = 0 }
        assertEquals(start, side.fetchSemanticsNode().positionInRoot)
    }

    private class TestBottomInset : WindowInsets {
        val bottom = mutableIntStateOf(0)
        override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int = 0
        override fun getTop(density: Density): Int = 0
        override fun getRight(density: Density, layoutDirection: LayoutDirection): Int = 0
        override fun getBottom(density: Density): Int = bottom.intValue
    }
}

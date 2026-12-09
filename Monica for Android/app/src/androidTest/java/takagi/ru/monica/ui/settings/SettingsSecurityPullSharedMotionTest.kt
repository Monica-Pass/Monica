package takagi.ru.monica.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsSecurityPullSharedMotionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun singleShieldAndTitleTravelThroughIntermediatePositionsAndRetrace() {
        verifyMotion(width = 340.dp, fontScale = 1f, direction = LayoutDirection.Ltr)
    }

    @Test
    fun sharedShieldAndTitleStayVisibleInANarrowRtlCardAtDoubleFontSize() {
        verifyMotion(width = 224.dp, fontScale = 2f, direction = LayoutDirection.Rtl)
    }

    @Test
    fun traditionalChineseTwoLineTitleClearsTheShieldThroughTheWholePull() {
        verifyMotion(224.dp, 2f, LayoutDirection.Rtl, "zh-Hant-TW")
    }

    private fun verifyMotion(width: Dp, fontScale: Float, direction: LayoutDirection, language: String? = null) {
        val progress = mutableFloatStateOf(0f)
        compose.setContent {
            MaterialTheme {
                val context = LocalContext.current
                val original = LocalResources.current
                val resources = remember(original, language) {
                    if (language == null) original else {
                        val config = android.content.res.Configuration(original.configuration)
                        config.setLocale(java.util.Locale.forLanguageTag(language))
                        context.createConfigurationContext(config).resources
                    }
                }
                CompositionLocalProvider(
                    LocalResources provides resources,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalLayoutDirection provides direction,
                ) {
                    Box(Modifier.width(width)) {
                        SecurityAnalysisPullCard(
                            pullOffset = progress.floatValue * 100f,
                            triggerDistance = 100f,
                            isArmed = progress.floatValue >= 1f,
                            onOpen = {},
                            modifier = Modifier.testTag("shared_motion_card"),
                        )
                    }
                }
            }
        }
        val ids = mutableMapOf<String, Int>()
        fun bounds(tag: String): Rect {
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(1)
            val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            assertEquals("$tag was replaced during the pull", ids.getOrPut(tag) { node.id }, node.id)
            return node.boundsInRoot.also {
                assertEquals("$tag clipped horizontally", node.size.width.toFloat(), it.width, 2f)
                assertEquals("$tag clipped vertically", node.size.height.toFloat(), it.height, 2f)
            }
        }
        fun frame(p: Float): Frame {
            compose.runOnIdle { progress.floatValue = p }
            val card = bounds("shared_motion_card")
            val emblem = bounds("settings_analysis_pull_emblem")
            val title = bounds("settings_analysis_pull_title")
            for ((name, b) in listOf("emblem" to emblem, "title" to title)) {
                assertTrue("$name should remain visible at progress=$p: $b", b.width > 0 && b.height > 0)
                assertTrue("$name has left the card at progress=$p: $b vs $card",
                    b.left >= card.left - 2f && b.right <= card.right + 2f &&
                        b.top >= card.top - 2f && b.bottom <= card.bottom + 2f)
            }
            val overlapWidth = minOf(emblem.right, title.right) - maxOf(emblem.left, title.left)
            val overlapHeight = minOf(emblem.bottom, title.bottom) - maxOf(emblem.top, title.top)
            assertTrue("Shield and title overlap at progress=$p: $emblem vs $title",
                overlapWidth <= 2f || overlapHeight <= 2f)
            return Frame(card, emblem, title)
        }
        val offsets = listOf(0f, 0.10f, 0.20f, 0.30f, 0.36f, 0.45f, 0.54f, 0.60f, 0.75f, 0.90f, 1f)
        val frames = offsets.map(::frame)
        val start = frames.first()
        val end = frames.last()
        val directionSign = if (direction == LayoutDirection.Ltr) 1 else -1
        assertTrue(directionSign * (end.emblem.center.x - start.emblem.center.x) > 20f)
        assertTrue(end.title.center.y - start.title.center.y > 20f)
        assertEquals("Expanded emblem is centered", end.card.center.x, end.emblem.center.x, 3f)
        assertEquals("Expanded title is centered", end.card.center.x, end.title.center.x, 3f)
        if (fontScale > 1f) {
            assertTrue("Long text can use the centered column at large fonts", end.title.width > end.card.width * 0.48f)
        }
        assertContinuousTravel("emblem x", frames.map { it.emblem.center.x })
        assertContinuousTravel("title y", frames.map { it.title.center.y })
        for ((p, expected) in offsets.zip(frames).asReversed()) {
            val actual = frame(p)
            assertNear("emblem at $p when reversing", expected.emblem.center, actual.emblem.center)
            assertNear("title at $p when reversing", expected.title.center, actual.title.center)
        }
    }

    private fun assertContinuousTravel(label: String, values: List<Float>) {
        val travel = values.last() - values.first()
        val relative = values.map { (it - values.first()) / travel }
        assertTrue("$label should pass through several intermediate positions: $relative",
            relative.count { it in 0.12f..0.88f } >= 3)
        assertTrue("$label jumped or reversed direction: $relative",
            relative.zipWithNext().all { (a, b) -> b - a in -0.04f..0.40f })
    }

    private fun assertNear(label: String, expected: Offset, actual: Offset) {
        assertTrue("$label expected $expected, got $actual",
            abs(expected.x - actual.x) <= 2f && abs(expected.y - actual.y) <= 2f)
    }

    private data class Frame(val card: Rect, val emblem: Rect, val title: Rect)
}

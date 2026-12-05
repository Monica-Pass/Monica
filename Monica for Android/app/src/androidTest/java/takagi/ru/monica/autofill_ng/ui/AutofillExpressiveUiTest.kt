package takagi.ru.monica.autofill_ng.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled

/** Raster-level motion and narrow RTL interaction checks using synthetic values only. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class AutofillExpressiveUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun polygonShowsIntermediateFrameAndReducedMotionSnaps() {
        var active by mutableStateOf(false)
        var reduced by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalReduceAnimations provides true,
                    LocalExpansionAnimationsEnabled provides !reduced,
                ) {
                    val shape = rememberAutofillPolygonShape(
                        from = MaterialShapes.Clover4Leaf,
                        to = MaterialShapes.Circle,
                        morphed = active,
                    )
                    Surface(color = Color.White, modifier = Modifier.size(120.dp).testTag("shape")) {
                        Surface(shape = shape, color = Color.Black, modifier = Modifier.size(120.dp)) {}
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        val initial = pixels(compose.onNodeWithTag("shape").captureToImage())
        compose.runOnIdle { active = true }
        compose.mainClock.advanceTimeBy(64)
        val middle = pixels(compose.onNodeWithTag("shape").captureToImage())
        compose.mainClock.advanceTimeBy(1200)
        val final = pixels(compose.onNodeWithTag("shape").captureToImage())
        assertFalse("Morph must draw an intermediate frame", initial.contentEquals(middle))
        assertFalse("Intermediate frame must differ from its destination", middle.contentEquals(final))
        compose.runOnIdle { reduced = true; active = false }
        compose.mainClock.advanceTimeByFrame()
        val snapped = pixels(compose.onNodeWithTag("shape").captureToImage())
        compose.mainClock.advanceTimeBy(300)
        assertArrayEquals("Reduced motion must not leave a running transition", snapped,
            pixels(compose.onNodeWithTag("shape").captureToImage()))
        assertFalse("Reduced motion still reaches the requested shape", final.contentEquals(snapped))
    }

    @Test fun ordinaryAccountBadgeRemainsReachableAtNarrowRtlLargeText() = accountRow(suggested = false)

    @Test fun suggestedAccountBadgeRemainsReachableAtNarrowRtlLargeText() = accountRow(suggested = true)

    private fun accountRow(suggested: Boolean) {
        val password = PasswordEntry(id = 42, website = "https://synthetic.invalid", title = "حساب تجريبي", username = "demo@example.test", password = "hidden-synthetic-secret")
        var action: PasswordItemAction? = null
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, 2f),
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                ) {
                    Box(Modifier.width(320.dp)) {
                        if (suggested) SuggestedPasswordListItem(password, credentialLabel = "حساب 7",
                            onAction = { action = it }, modifier = Modifier.testTag("row"))
                        else PasswordListItem(password, credentialLabel = "حساب 7", showDropdownMenu = true,
                            onAction = { action = it }, modifier = Modifier.testTag("row"))
                    }
                }
            }
        }
        compose.onNodeWithTag("row").assertHeightIsAtLeast(48.dp)
        val bounds = compose.onNodeWithTag("row").fetchSemanticsNode().boundsInRoot
        for (text in listOf(password.title, password.username, "حساب 7")) {
            val node = compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
            assertTrue("Text stays within its row", node.boundsInRoot.left >= bounds.left && node.boundsInRoot.right <= bounds.right)
        }
        compose.onNodeWithText(password.password).assertDoesNotExist()
        compose.onNodeWithTag("row").performClick()
        compose.onNodeWithTag("autofill_action_copy_username").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(PasswordItemAction.CopyUsername(password), action) }
    }

    private fun pixels(image: ImageBitmap): IntArray {
        val map = image.toPixelMap()
        return IntArray(image.width * image.height) { i ->
            if (map[i % image.width, i / image.width].red < 0.5f) 1 else 0
        }
    }
}

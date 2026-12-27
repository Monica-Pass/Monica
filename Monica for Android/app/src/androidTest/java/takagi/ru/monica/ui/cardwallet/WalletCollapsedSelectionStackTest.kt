package takagi.ru.monica.ui.cardwallet

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.BankCardData
import java.io.File

class WalletCollapsedSelectionStackTest {
    @get:Rule val compose = createComposeRule()
    @Test fun fullCoverMatchesNormalArtworkAndRetainsSelectionAndActions() = verify(false, 1f)
    @Test fun amoledLargeFontKeepsFullCoverAndReachableControls() = verify(true, 1.5f)

    @Test fun stackActionsResizeAtTheTrailingEdgeAndCanReverse() {
        var count by mutableStateOf<Int?>(null)
        var motion by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(
                takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides motion
            ) {
                Box(Modifier.width(320.dp), contentAlignment = androidx.compose.ui.Alignment.TopEnd) {
                    WalletStackActionGroup("motion", 5, count, {}, {}, enabled = true)
                }
            }
        }
        fun bounds() = compose.onNodeWithTag("wallet_stack_controls", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val normal = bounds()
        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { count = 1 }
            compose.mainClock.advanceTimeBy(80)
            val midway = bounds()
            compose.mainClock.advanceTimeBy(600)
            val full = bounds()
            assertTrue("Expected intermediate width: $normal, $midway, $full",
                normal.width < midway.width && midway.width < full.width)
            assertEquals(normal.right, midway.right)
            assertEquals(normal.right, full.right)
            compose.runOnIdle { count = null }
            compose.mainClock.advanceTimeBy(80)
            val closing = bounds()
            assertTrue(normal.width < closing.width && closing.width < full.width)
            compose.runOnIdle { count = 1 }
            compose.mainClock.advanceTimeBy(600)
            assertEquals(full, bounds())
            compose.runOnIdle { motion = false; count = null }
            compose.mainClock.advanceTimeBy(32)
            assertEquals(normal, bounds())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun manualDisclosureAnimatesBothDirectionsAndHonorsReducedMotion() {
        val cards = (1L..2L).map { id ->
            WalletListItem(id, WalletListItemType.BANK_CARD,
                SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Demo $id", itemData = "{}"))
        }
        val stack = WalletStack("motion", cards.map { it.id }, 1)
        var closed by mutableStateOf(true)
        var reduceMotion by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(
                takagi.ru.monica.ui.LocalReduceAnimations provides true,
                takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled provides !reduceMotion
            ) {
                Box(Modifier.width(320.dp).testTag("disclosure_size")) {
                    WalletSelectionSectionHeader(
                        WalletStackListEntry.SelectionHeader(stack, cards, closed), setOf(1), {}, {},
                        onToggleExpanded = { closed = !closed }
                    )
                }
            }
        }
        fun height() = compose.onNodeWithTag("disclosure_size").fetchSemanticsNode().boundsInRoot.height
        fun toggle() = compose.onNodeWithTag("wallet_selection_expand_motion").performClick()
        val cover = height()
        compose.mainClock.autoAdvance = false
        try {
            toggle()
            compose.mainClock.advanceTimeBy(112)
            val opening = height()
            compose.mainClock.advanceTimeBy(400)
            val header = height()
            assertTrue("Expected cover > opening frame > header: $cover, $opening, $header",
                opening in (header + 1f)..(cover - 1f))
            toggle()
            compose.mainClock.advanceTimeBy(112)
            assertTrue(height() in (header + 1f)..(cover - 1f))
            compose.mainClock.advanceTimeBy(400)
            assertEquals(cover, height(), 1f)
            compose.runOnIdle { reduceMotion = true }
            compose.mainClock.advanceTimeByFrame()
            toggle()
            compose.mainClock.advanceTimeByFrame()
            assertEquals(header, height(), 1f)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun verify(dark: Boolean, fontScale: Float) {
        val cards = (1L..2).map { id -> WalletListItem(id, WalletListItemType.BANK_CARD,
            SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Demo $id", itemData = "{}"),
            bankCardData = BankCardData(cardNumber = "4111111111111111", cardholderName = "DEMO", bankName = "Travel", expiryMonth = "09", expiryYear = "2030")) }
        val stack = WalletStack("fixture", listOf(1, 2), 2)
        val header = WalletStackListEntry.SelectionHeader(stack, cards, collapsed = true)
        var selection by mutableStateOf(false)
        var selected by mutableStateOf(setOf(1L))
        var expand = 0
        var manage = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme(background = Color.Black, surface = Color.Black) else lightColorScheme()) {
                    Surface(Modifier.fillMaxSize()) {
                        Box(Modifier.padding(16.dp)) {
                            if (selection) WalletSelectionSectionHeader(header, selected,
                                { selected = toggleWalletSelectionGroup(selected, header) }, { manage++ },
                                onToggleExpanded = { expand++ })
                            else WalletStackCard(WalletStackListEntry.Stack(stack, cards), {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        val normalFace = compose.onNodeWithTag("wallet_stack_cover", useUnmergedTree = true).captureToImage().asAndroidBitmap()
        val normalBounds = compose.onNodeWithTag("wallet_stack_cover", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { selection = true }
        val collapsed = compose.onNodeWithTag("wallet_selection_header_fixture")
        collapsed.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Indeterminate))
        val checkboxBounds = compose.onNodeWithTag("wallet_selection_checkbox_fixture", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val expandBounds = compose.onNodeWithTag("wallet_selection_expand_fixture").fetchSemanticsNode().boundsInRoot
        val manageBounds = compose.onNodeWithTag("wallet_selection_manage_fixture").fetchSemanticsNode().boundsInRoot
        val suffix = compose.onNodeWithText("1111", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val actions = compose.onNodeWithTag("wallet_stack_controls", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("Demo 2", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("The title needs its own line before the actions", title.bottom <= suffix.top && title.right <= actions.left)
        assertTrue("Stack actions overlap the card suffix: $actions, $suffix", suffix.right <= actions.left)
        assertTrue(manageBounds.right <= expandBounds.left)
        assertTrue(expandBounds.right <= checkboxBounds.left)
        val cover = compose.onNodeWithTag("wallet_stack_cover", useUnmergedTree = true)
        val face = cover.captureToImage().asAndroidBitmap()
        val bounds = cover.fetchSemanticsNode().boundsInRoot
        assertEquals(normalBounds.width, bounds.width, 0.5f)
        assertEquals(normalBounds.height, bounds.height, 0.5f)
        assertEquals("No space for exposed backplates", bounds.height, collapsed.fetchSemanticsNode().boundsInRoot.height, 0.5f)
        // Ignore the deliberately changed control capsule; the lower artwork must be identical.
        for (y in face.height / 2 until face.height - 8 step 4) for (x in 8 until face.width - 8 step 4) {
            assertEquals("Cover artwork changed at $x,$y", normalFace.getPixel(x, y), face.getPixel(x, y))
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "wallet-reorder-cover-${if (dark) "amoled-large" else "light"}.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithTag("wallet_selection_expand_fixture").assertIsDisplayed().performClick()
        compose.onNodeWithTag("wallet_selection_manage_fixture").assertIsDisplayed().performClick()
        assertEquals(1, expand); assertEquals(1, manage); assertEquals(setOf(1L), selected)
        collapsed.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        assertEquals(setOf(1L, 2L), selected)
        collapsed.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        assertTrue(selected.isEmpty())
    }
}

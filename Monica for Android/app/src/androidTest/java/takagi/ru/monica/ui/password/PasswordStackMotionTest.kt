package takagi.ru.monica.ui.password

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.vaultv2.VaultV2PasswordStackCard
import takagi.ru.monica.ui.vaultv2.buildVaultV2PasswordItems

class PasswordStackMotionTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    // A title-only cover exercises the shorter card from the reported stack-depth issue.
    private val entries = List(6) { PasswordEntry(id = it + 1L, title = "Synthetic stack $it",
        username = "account-$it", password = "", website = if (it == 0) "" else "example.invalid/$it") }
    private var expanded by mutableStateOf(false)
    private var reduced by mutableStateOf(false)
    private var mounted by mutableStateOf(true)
    private var selecting by mutableStateOf(false)
    private var selected by mutableStateOf(emptySet<Long>())
    private var opened: Long? = null
    private var groupSelections = 0

    private fun show(large: Boolean = false) = ui.setContent {
        // Match MainActivity: shared transitions disabled, local expansion follows the setting.
        CompositionLocalProvider(LocalReduceAnimations provides true,
            LocalExpansionAnimationsEnabled provides !reduced,
            LocalDensity provides Density(LocalDensity.current.density, if (large) 1.5f else 1f)) {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        if (mounted) Box(Modifier.fillMaxWidth().testTag("stack")) {
                            StackedPasswordGroup(entries, expanded, StackCardMode.AUTO,
                                onToggleExpand = { expanded = !expanded },
                                onPasswordClick = { opened = it.id }, onSwipeLeft = {}, onSwipeRight = {},
                                onGroupSwipeRight = {}, onToggleFavorite = {},
                                isSelectionMode = selecting, selectedPasswords = selected,
                                onToggleSelection = { selected = selected + it },
                                onOpenMultiPasswordDialog = {}, onLongClick = {}, enableSharedBounds = false)
                        }
                    }
                }
            }
        }
    }
    private fun height() = ui.onNodeWithTag("stack").getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
    private fun capture(name: String) {
        context.cacheDir.resolve("password-stack-evidence").apply { mkdirs() }
            .resolve("$name.png").outputStream().use {
                ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
    }

    @Test fun onlySelectionModeCanReorderAndChangeTheCollapsedCover() {
        var order by mutableStateOf(entries.take(3))
        expanded = true
        ui.setContent {
            MaterialTheme {
                StackedPasswordGroup(order, expanded, StackCardMode.AUTO,
                    onToggleExpand = { expanded = !expanded }, onPasswordClick = { opened = it.id },
                    onSwipeLeft = {}, onSwipeRight = {}, onGroupSwipeRight = {}, onToggleFavorite = {},
                    isSelectionMode = selecting, selectedPasswords = emptySet(), onToggleSelection = {},
                    onOpenMultiPasswordDialog = {}, onLongClick = {}, onReorder = { order = it })
            }
        }
        ui.onNodeWithContentDescription(context.getString(R.string.legacy_ui_cover)).assertDoesNotExist()
        val grip = ui.onNodeWithContentDescription(context.getString(R.string.entry_content_drag), useUnmergedTree = true)
        grip.assertDoesNotExist()
        fun move(cancelDrag: Boolean) {
            val second = ui.onNodeWithText(entries[1].title)
            val first = ui.onNodeWithText(entries[0].title)
            val distance = first.fetchSemanticsNode().boundsInRoot.center.y -
                second.fetchSemanticsNode().boundsInRoot.center.y
            second.performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150)
                moveBy(androidx.compose.ui.geometry.Offset(0f, distance * 0.3f), delayMillis = 100)
            }
            ui.waitForIdle()
            second.performTouchInput {
                moveBy(androidx.compose.ui.geometry.Offset(0f, distance * 0.8f), delayMillis = 160)
            }
            ui.waitForIdle()
            second.performTouchInput { if (cancelDrag) cancel() else up() }
            ui.waitForIdle()
        }
        move(cancelDrag = false)
        assertEquals(entries.take(3), order)
        ui.runOnIdle { selecting = true }
        move(cancelDrag = true)
        assertEquals(entries.take(3), order)
        move(cancelDrag = false)
        assertNull(opened)
        assertEquals(listOf(2L, 1L, 3L), order.map { it.id })
        ui.runOnIdle { selecting = false }
        grip.assertDoesNotExist()
        ui.onNodeWithContentDescription(context.getString(R.string.collapse)).performClick()
        ui.onNodeWithText(entries[1].title).assertIsDisplayed()
        ui.onNodeWithText(entries[0].title).assertDoesNotExist()
    }

    @Test fun expandCollapseAndReverseUseIntermediateHeights() {
        show()
        val small = height()
        capture("collapsed")
        ui.onNodeWithText(entries.first().title).performClick()
        val full = height()
        capture("expanded")
        assertTrue(full > small)
        ui.onNodeWithContentDescription(context.getString(R.string.collapse)).performClick()
        assertEquals(small, height(), 1f)
        ui.mainClock.autoAdvance = false
        ui.runOnIdle { expanded = true }
        ui.mainClock.advanceTimeBy(112)
        val middle = height()
        capture("expanding")
        assertTrue("Expected intermediate expansion: $small/$middle/$full", middle > small && middle < full)
        ui.runOnIdle { expanded = false }
        ui.mainClock.advanceTimeByFrame()
        val reversed = height()
        assertTrue("Reversal jumped to endpoint", reversed > small && reversed < full)
        ui.mainClock.advanceTimeBy(800)
        assertEquals(small, height(), 1f)
        ui.onNodeWithText(entries.last().title).assertDoesNotExist()
        ui.runOnIdle { expanded = true }
        ui.mainClock.advanceTimeBy(800)
        ui.runOnIdle { expanded = false }
        ui.mainClock.advanceTimeBy(112)
        val closing = height()
        capture("collapsing")
        assertTrue("Expected intermediate collapse: $small/$closing/$full", closing > small && closing < full)
        ui.mainClock.advanceTimeBy(800)
        assertEquals(small, height(), 1f)
    }

    @Test fun reducedMotionSnapsBothDirectionsAndCanInterruptMotion() {
        reduced = true
        show()
        val small = height()
        ui.mainClock.autoAdvance = false
        ui.runOnIdle { expanded = true }
        ui.mainClock.advanceTimeByFrame()
        val full = height()
        assertTrue(full > small)
        ui.mainClock.advanceTimeBy(800)
        assertEquals(full, height(), 1f)
        ui.runOnIdle { expanded = false }
        ui.mainClock.advanceTimeByFrame()
        assertEquals(small, height(), 1f)
        ui.mainClock.advanceTimeBy(800)
        // Changing the setting and then tapping a stack are separate UI events.
        ui.runOnIdle { reduced = false }
        ui.mainClock.advanceTimeByFrame()
        assertEquals(small, height(), 1f)
        ui.runOnIdle { expanded = true }
        ui.mainClock.advanceTimeBy(80)
        val middle = height()
        assertTrue("Re-enabled expansion must animate: $small/$middle/$full", middle > small && middle < full)
        ui.runOnIdle { reduced = true }
        ui.mainClock.advanceTimeByFrame()
        assertEquals(full, height(), 1f)
    }

    @Test fun removalDuringAnimationImmediatelyDropsSensitiveContent() {
        show()
        ui.mainClock.autoAdvance = false
        ui.runOnIdle { expanded = true }
        ui.mainClock.advanceTimeBy(80)
        ui.runOnIdle { mounted = false }
        ui.mainClock.advanceTimeByFrame()
        ui.onNodeWithTag("stack").assertDoesNotExist()
        entries.forEach { ui.onAllNodesWithText(it.title).assertCountEquals(0) }
    }

    @Test fun largeTextRetainsCardClickAndSelectionAfterExpansion() {
        show(large = true)
        ui.onNodeWithText(entries.first().title).performClick()
        capture("large-expanded")
        ui.onNodeWithText(entries[1].title).performScrollTo().performClick()
        ui.runOnIdle { assertEquals(entries[1].id, opened); selecting = true }
        ui.onNodeWithText(entries[1].title).performClick()
        ui.runOnIdle { assertEquals(setOf(entries[1].id), selected) }
    }

    private fun showManual() {
        val cards = entries.map { PasswordPageCardItemUi("password:${it.id}", it, PasswordPageContentType.PASSWORD) }
        ui.setContent {
            CompositionLocalProvider(LocalReduceAnimations provides true,
                LocalExpansionAnimationsEnabled provides !reduced) {
                MaterialTheme {
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            if (mounted) Box(Modifier.fillMaxWidth().testTag("stack")) {
                                PasswordManualStackGroup("synthetic", {}, cards, selecting, emptySet(),
                                    onCardClick = { opened = it.entry.id },
                                    onToggleCardSelection = { selected = selected + it.entry.id },
                                    onToggleGroupSelection = { groupSelections++ }, onRequestDelete = {}, onToggleFavorite = {},
                                    iconCardsEnabled = false, unmatchedIconHandlingStrategy = UnmatchedIconHandlingStrategy.DEFAULT_ICON,
                                    passwordCardDisplayMode = PasswordCardDisplayMode.SHOW_ALL,
                                    passwordCardDisplayFields = PasswordCardDisplayField.DEFAULT_ORDER,
                                    showAuthenticator = false, hideOtherContentWhenAuthenticator = false,
                                    totpTimeOffsetSeconds = 0, smoothAuthenticatorProgress = false)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test fun manualStackStillExpandsAndSelectsWholeGroup() {
        showManual()
        ui.runOnIdle { selecting = true }
        ui.onNodeWithText(entries.first().title).performClick()
        ui.runOnIdle { assertEquals(1, groupSelections); selecting = false }
        ui.onNodeWithText(entries.first().title).performClick()
        ui.onNodeWithText(entries[1].title).performScrollTo().performClick()
        ui.onNodeWithContentDescription(context.getString(R.string.entry_content_drag), useUnmergedTree = true)
            .assertDoesNotExist()
        capture("manual-expanded")
        ui.runOnIdle { assertEquals(entries[1].id, opened) }
    }

    @Test fun manualStackAnimatesWithSharedTransitionsDisabledAndHonorsPreferenceChange() {
        showManual()
        val small = height()
        ui.mainClock.autoAdvance = false
        ui.onNodeWithText(entries.first().title).performClick()
        ui.mainClock.advanceTimeBy(112)
        val middle = height()
        capture("manual-expanding")
        ui.runOnIdle { reduced = true }
        ui.mainClock.advanceTimeByFrame()
        val full = height()
        assertTrue("Manual stack must have intermediate height: $small/$middle/$full", middle > small && middle < full)
        ui.mainClock.advanceTimeBy(800)
        assertEquals(full, height(), 1f)
        ui.runOnIdle { mounted = false }
        ui.mainClock.advanceTimeByFrame()
        ui.onNodeWithTag("stack").assertDoesNotExist()
    }

    @Test fun overviewStackAnimatesExpansionAndCollapseWithMainScreenProviders() {
        val items = buildVaultV2PasswordItems(entries)
        val stack = items.first().copy(key = "stack:synthetic", stackedItems = items)
        val manager = SecurityManager(context)
        val selectedKeys = mutableStateListOf<String>()
        ui.setContent {
            CompositionLocalProvider(LocalReduceAnimations provides true,
                LocalExpansionAnimationsEnabled provides !reduced) {
                MaterialTheme {
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            if (mounted) Box(Modifier.fillMaxWidth().testTag("stack")) {
                                VaultV2PasswordStackCard(stack,
                                    AppSettings(iconCardsEnabled = false, passwordCardShowAuthenticator = false),
                                    manager, selectedKeys, onOpenItem = { opened = it.passwordEntry?.id },
                                    onRequestDeleteItems = {}, onFavoriteItem = {}, onReorderStack = {})
                            }
                        }
                    }
                }
            }
        }
        val small = height()
        ui.mainClock.autoAdvance = false
        ui.onNodeWithText(entries.first().title).performClick()
        ui.mainClock.advanceTimeBy(112)
        val opening = height()
        capture("overview-expanding")
        ui.mainClock.advanceTimeBy(800)
        val full = height()
        assertTrue("Overview expansion: $small/$opening/$full", opening > small && opening < full)
        ui.onNodeWithContentDescription(context.getString(R.string.collapse)).performClick()
        ui.mainClock.advanceTimeBy(112)
        val closing = height()
        capture("overview-collapsing")
        assertTrue("Overview collapse: $small/$closing/$full", closing > small && closing < full)
        ui.mainClock.advanceTimeBy(800)
        assertEquals(small, height(), 1f)
    }
}

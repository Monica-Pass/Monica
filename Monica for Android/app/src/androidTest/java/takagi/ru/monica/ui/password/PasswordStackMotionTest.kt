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

class PasswordStackMotionTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val entries = List(4) { PasswordEntry(id = it + 1L, title = "Synthetic stack $it",
        username = "account-$it", password = "", website = "example.invalid/$it") }
    private var expanded by mutableStateOf(false)
    private var reduced by mutableStateOf(false)
    private var mounted by mutableStateOf(true)
    private var selecting by mutableStateOf(false)
    private var selected by mutableStateOf(emptySet<Long>())
    private var opened: Long? = null

    private fun show(large: Boolean = false) = ui.setContent {
        CompositionLocalProvider(LocalReduceAnimations provides reduced,
            LocalDensity provides Density(LocalDensity.current.density, if (large) 1.5f else 1f)) {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        if (mounted) Box(Modifier.fillMaxWidth().testTag("stack")) {
                            StackedPasswordGroup(entries, expanded, StackCardMode.AUTO,
                                onToggleExpand = { expanded = !expanded },
                                onPasswordClick = { opened = it.id }, onSwipeLeft = {}, onSwipeRight = {},
                                onGroupSwipeRight = {}, onToggleFavorite = {}, onToggleGroupCover = {},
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
        ui.runOnIdle { reduced = false; expanded = true }
        ui.mainClock.advanceTimeBy(80)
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

    @Test fun manualStackStillExpandsAndSelectsWholeGroup() {
        val cards = entries.map { PasswordPageCardItemUi("password:${it.id}", it, PasswordPageContentType.PASSWORD) }
        var groupSelections = 0
        ui.setContent {
            MaterialTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        PasswordManualStackGroup("synthetic", cards, selecting, emptySet(),
                            onCardClick = { opened = it.entry.id }, onToggleCardSelection = { selected = selected + it.entry.id },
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
        ui.runOnIdle { selecting = true }
        ui.onNodeWithText(entries.first().title).performClick()
        ui.runOnIdle { assertEquals(1, groupSelections); selecting = false }
        ui.onNodeWithText(entries.first().title).performClick()
        ui.onNodeWithText(entries[1].title).performScrollTo().performClick()
        capture("manual-expanded")
        ui.runOnIdle { assertEquals(entries[1].id, opened) }
    }
}

package takagi.ru.monica.ui.components

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.ui.LocalReduceAnimations
import takagi.ru.monica.ui.theme.MonicaTheme

class PasswordQuickAccessInteractionTest {
    @get:Rule val ui = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun rows(n: Int = 6) = (1..n).map {
        PasswordQuickAccessItem(PasswordEntry(id = it.toLong(),
            title = if (it <= 2) "site$it.example.invalid" else "Demo $it",
            username = if (it == 1) "" else "demo.account.$it@example.invalid", password = "",
            website = "https://site$it.example.invalid/login"),
            openCount = it, lastOpenedAt = 1796100000000L - it * 60000L)
    }
    private fun shot(name: String) {
        ui.waitForIdle()
        // PixelCopy waits for the Compose surface; a raw screenshot can capture the opening window.
        ui.onNodeWithTag("quick_access_list").captureToImage().asAndroidBitmap().let { bitmap ->
            java.io.File(context.cacheDir, "quick-$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
    private fun mode(name: String) = ui.onNodeWithTag("quick_access_mode_$name").performScrollTo()

    @Test fun liveUpdatesAndModeSwitchShowCurrentRankingWithoutOutgoingRows() {
        var entries by mutableStateOf(rows(3))
        ui.setContent {
            CompositionLocalProvider(LocalReduceAnimations provides true) {
                MonicaTheme(darkTheme = false) {
                    PasswordQuickAccessSheet(true, rankRecentPasswordQuickAccessItems(entries),
                        rankFrequentPasswordQuickAccessItems(entries), false, {}, {})
                }
            }
        }
        ui.onNodeWithTag("quick_access_entry_1").assertExists()
        ui.onAllNodesWithText("site1.example.invalid", useUnmergedTree = true).assertCountEquals(1)
        ui.onNodeWithText("demo.account.2@example.invalid", useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithText("demo.account.2@example.invalid • site2.example.invalid", useUnmergedTree = true).assertDoesNotExist()
        shot("light-recent")
        mode("FREQUENT").performClick()
        ui.onNodeWithTag("quick_access_entry_1").assertDoesNotExist()
        ui.onNodeWithTag("quick_access_entry_3").assertIsDisplayed()
        ui.onNodeWithText("demo.account.3@example.invalid • site3.example.invalid", useUnmergedTree = true).assertIsDisplayed()
        ui.runOnIdle { entries = entries.map { if (it.entry.id == 1L) it.copy(openCount = 9) else it } }
        ui.onNodeWithTag("quick_access_entry_1").assertIsDisplayed()
            .assertTextContains(context.getString(R.string.password_quick_access_open_count, 9))
        val first = ui.onNodeWithTag("quick_access_entry_1").fetchSemanticsNode().positionInRoot.y
        val next = ui.onNodeWithTag("quick_access_entry_3").fetchSemanticsNode().positionInRoot.y
        assertTrue(first < next)
        shot("light-frequent")
    }

    @Test fun acceptedTapClosesAndNavigatesExactlyOnceAndHidingRemovesContent() {
        var visible by mutableStateOf(true)
        var opens = 0; var dismisses = 0; var opened = 0L
        ui.setContent { MonicaTheme { PasswordQuickAccessSheet(visible, rows(1), emptyList(), false,
            { opens++; opened = it }, { dismisses++ }) } }
        ui.onNodeWithTag("quick_access_entry_1").performClick().performClick()
        ui.runOnIdle { assertEquals(1, opens); assertEquals(1, dismisses); assertEquals(1L, opened); visible = false }
        ui.onNodeWithTag("quick_access_list").assertDoesNotExist()
    }

    @Test fun sixItemsRemainScrollableAndClickableWithVeryLargeText() {
        var opened = 0L
        ui.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                MonicaTheme(darkTheme = true) { PasswordQuickAccessSheet(true, rows(), rows().reversed(), false,
                    { opened = it }, {}) }
            }
        }
        shot("dark-large-top")
        ui.onNodeWithTag("quick_access_list").performScrollToKey(6L)
        ui.onNodeWithTag("quick_access_entry_6").assertIsDisplayed()
        shot("dark-large-bottom")
        ui.onNodeWithTag("quick_access_entry_6").performClick()
        ui.runOnIdle { assertEquals(6L, opened) }
    }

    @Test fun darkGroupedRowsAndBackDismissWithoutOpening() {
        var visible by mutableStateOf(true); var opened = false; var dismisses = 0
        ui.setContent { MonicaTheme(darkTheme = true) {
            PasswordQuickAccessSheet(visible, rows(), rankFrequentPasswordQuickAccessItems(rows()), false,
                { opened = true }, { dismisses++; visible = false })
        } }
        shot("dark-recent")
        mode("FREQUENT").performClick()
        shot("dark-frequent")
        pressBack()
        ui.waitForIdle()
        ui.runOnIdle { assertFalse(opened); assertEquals(1, dismisses) }
        ui.onNodeWithTag("quick_access_list").assertDoesNotExist()
    }

    @Test fun amoledRtlAndEmptyFrequentRemainReadableAtLargeText() {
        ui.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f),
                LocalLayoutDirection provides LayoutDirection.Rtl, LocalReduceAnimations provides true) {
                MonicaTheme(darkTheme = true, oledPureBlackEnabled = true) {
                    PasswordQuickAccessSheet(true, rows(1), emptyList(), false, {}, {})
                }
            }
        }
        ui.onNodeWithText("-").assertDoesNotExist()
        ui.onNodeWithTag("quick_access_entry_1").assertIsDisplayed()
        shot("amoled-rtl-large")
        mode("FREQUENT").performClick()
        ui.onNodeWithText(context.getString(R.string.password_quick_access_empty_frequent)).performScrollTo().assertIsDisplayed()
        shot("amoled-empty")
    }
}

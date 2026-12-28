package takagi.ru.monica.ui

import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.PasswordCardDisplayField
import takagi.ru.monica.data.PasswordCardDisplayMode
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.UnmatchedIconHandlingStrategy
import takagi.ru.monica.data.WalletStack
import takagi.ru.monica.ui.cardwallet.WalletCollapsedSelectionStack
import takagi.ru.monica.ui.cardwallet.WalletListItem
import takagi.ru.monica.ui.cardwallet.WalletListItemType
import takagi.ru.monica.ui.cardwallet.WalletStackListEntry
import takagi.ru.monica.ui.password.PasswordManualStackGroup
import takagi.ru.monica.ui.password.PasswordPageCardItemUi
import takagi.ru.monica.ui.password.StackCardMode
import takagi.ru.monica.ui.password.StackedPasswordGroup

class StackHapticsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun passwordCoverAndArrowGiveOneTapPerToggle() {
        val entries = List(2) { PasswordEntry(id = it + 1L, title = "Stack $it",
            username = "account-$it", password = "", website = "") }
        val requests = mutableListOf<Int>()
        var expanded by mutableStateOf(false)
        var enabled by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(
                LocalView provides rememberHapticRecorder(requests),
                LocalHapticFeedbackEnabled provides enabled,
                LocalHapticFeedbackStrength provides 1,
            ) {
                MaterialTheme {
                    StackedPasswordGroup(entries, expanded, StackCardMode.AUTO,
                        onToggleExpand = { expanded = !expanded }, onPasswordClick = {},
                        onSwipeLeft = {}, onSwipeRight = {}, onGroupSwipeRight = {}, onToggleFavorite = {},
                        isSelectionMode = false, selectedPasswords = emptySet(), onToggleSelection = {},
                        onOpenMultiPasswordDialog = {}, onLongClick = {}, enableSharedBounds = false)
                }
            }
        }
        fun checkState(open: Boolean, count: Int) = compose.runOnIdle {
            assertEquals(open, expanded)
            assertEquals(List(count) { HapticFeedbackConstants.CONTEXT_CLICK }, requests)
        }
        fun tapArrow() = compose.onNodeWithTag("password_stack_toggle").performTouchInput { click() }
        compose.onNodeWithText(entries.first().title).performTouchInput { click() }
        checkState(true, 1)
        tapArrow()
        checkState(false, 2)
        tapArrow()
        checkState(true, 3)
        compose.runOnIdle { expanded = false }
        checkState(false, 3)
        compose.runOnIdle { enabled = false }
        tapArrow()
        checkState(true, 3)
    }

    @Test fun manualPasswordStackGivesFeedbackOnlyWhenToggled() {
        val cards = List(2) {
            val entry = PasswordEntry(id = it + 1L, title = "Manual $it",
                username = "account-$it", password = "", website = "")
            PasswordPageCardItemUi("password:${entry.id}", entry, PasswordPageContentType.PASSWORD)
        }
        val requests = mutableListOf<Int>()
        var selecting by mutableStateOf(true)
        var selections = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalView provides rememberHapticRecorder(requests),
                LocalHapticFeedbackEnabled provides true,
                LocalHapticFeedbackStrength provides 1,
            ) {
                MaterialTheme {
                    PasswordManualStackGroup("manual", {}, cards, selecting, emptySet(),
                        onCardClick = {}, onToggleCardSelection = {}, onToggleGroupSelection = { selections++ },
                        onRequestDelete = {}, onToggleFavorite = {}, iconCardsEnabled = false,
                        unmatchedIconHandlingStrategy = UnmatchedIconHandlingStrategy.DEFAULT_ICON,
                        passwordCardDisplayMode = PasswordCardDisplayMode.SHOW_ALL,
                        passwordCardDisplayFields = PasswordCardDisplayField.DEFAULT_ORDER,
                        showAuthenticator = false, hideOtherContentWhenAuthenticator = false,
                        totpTimeOffsetSeconds = 0, smoothAuthenticatorProgress = false)
                }
            }
        }
        fun tapCover() = compose.onNodeWithText(cards.first().entry.title).performTouchInput { click() }
        tapCover()
        compose.runOnIdle {
            assertEquals(1, selections)
            assertEquals(emptyList<Int>(), requests)
            selecting = false
        }
        tapCover()
        compose.runOnIdle { assertEquals(listOf(HapticFeedbackConstants.CONTEXT_CLICK), requests) }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.collapse))
            .performTouchInput { click() }
        compose.runOnIdle { assertEquals(List(2) { HapticFeedbackConstants.CONTEXT_CLICK }, requests) }
    }

    @Test fun walletCoverAndSelectionArrowGiveOneTapWithoutTriggeringSelection() {
        val cards = (1L..2L).map { id ->
            WalletListItem(id, WalletListItemType.BANK_CARD,
                SecureItem(id = id, itemType = ItemType.BANK_CARD, title = "Demo $id", itemData = "{}"))
        }
        val stack = WalletStack("demo", cards.map { it.id }, 1)
        val requests = mutableListOf<Int>()
        val actions = mutableListOf<String>()
        var selecting by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(
                LocalView provides rememberHapticRecorder(requests),
                LocalHapticFeedbackEnabled provides true,
                LocalHapticFeedbackStrength provides 2,
            ) {
                MaterialTheme {
                    WalletCollapsedSelectionStack(
                        entry = WalletStackListEntry.SelectionHeader(stack, cards, collapsed = true),
                        selectedIds = emptySet(), onToggleSelection = { actions.add("select") },
                        onManageStack = {}, modifier = Modifier, selecting = selecting,
                        onOpen = { actions.add("open") }, onToggleExpanded = { actions.add("expand") },
                    )
                }
            }
        }
        compose.onNodeWithTag("wallet_stack_demo").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("open"), actions)
            assertEquals(listOf(HapticFeedbackConstants.LONG_PRESS), requests)
            selecting = true
        }
        compose.onNodeWithTag("wallet_selection_expand_demo").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf("open", "expand"), actions)
            assertEquals(List(2) { HapticFeedbackConstants.LONG_PRESS }, requests)
        }
    }
}

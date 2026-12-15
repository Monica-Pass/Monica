package takagi.ru.monica.notifications

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.accountsync.*
import takagi.ru.monica.ui.components.LoginApprovalSheet
import takagi.ru.monica.ui.theme.MonicaTheme

class LoginReviewEntryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun largeTextDockScrollsToSteamAndOpensTheMatchingReview() {
        val host = object : AccountSource {
            override val providers = emptyMap<Int, String>()
            override val navigate: (String) -> Unit = {}
            @Composable override fun accounts() = emptyList<SyncAccount>()
        }
        val browser = LoginRequestNotifications.Pending(LoginService.Bitwarden, "Browser", "test@example.invalid")
        val steam = LoginRequestNotifications.Pending(LoginService.Steam, "Steam Deck", "demo")
        val initiallyUnlocked = SessionManager.isUnlocked.value
        try {
            compose.runOnIdle { SessionManager.markUnlocked() }
            compose.setContent {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalAccounts provides host, LocalDensity provides Density(density, 1.5f)) {
                    MonicaTheme {
                        Box(Modifier.size(320.dp, 260.dp)) {
                            SyncDock(false, 0f, PaddingValues(0.dp)) {}
                        }
                        LoginRequestNotifications.Observe(browser, false) { Text("Browser review") }
                        LoginRequestNotifications.Observe(steam, false) { dismiss ->
                            LoginApprovalSheet(LoginService.Steam, dismiss) { Text("Steam review") }
                        }
                    }
                }
            }
            compose.onNodeWithTag("sync_dock").performTouchInput {
                swipe(center, center - Offset(0f, 210.dp.toPx()))
            }
            compose.onNodeWithTag("overview_review_login").assertIsDisplayed()
            compose.onNodeWithTag("overview_review_steam").performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("Steam review").assertIsDisplayed()
            compose.onNodeWithText("Browser review").assertDoesNotExist()
        } finally {
            compose.runOnIdle { if (!initiallyUnlocked) SessionManager.markLocked() }
        }
    }

    @Test fun pendingNoticeSurvivesDismissAndCanBeOpenedFromAccounts() {
        val host = object : AccountSource {
            override val providers = emptyMap<Int, String>()
            override val navigate: (String) -> Unit = {}
            @Composable override fun accounts() = emptyList<SyncAccount>()
        }
        var foreground by mutableStateOf(false)
        var active by mutableStateOf(true)
        val notice = LoginRequestNotifications.Pending(LoginService.Bitwarden, "Synthetic browser", "test@example.invalid")
        val initiallyUnlocked = SessionManager.isUnlocked.value
        try {
            compose.runOnIdle { SessionManager.markUnlocked() }
            compose.setContent {
                MonicaTheme {
                    CompositionLocalProvider(LocalAccounts provides host) {
                        AccountSyncScreen {}
                        if (active) LoginRequestNotifications.Observe(notice, foreground) { dismiss ->
                            LoginApprovalSheet(LoginService.Bitwarden, dismiss) { Text("Review fixture") }
                        }
                    }
                }
            }
            compose.onNodeWithTag("review_login").assertIsDisplayed()
            compose.onNodeWithTag("approval_sheet").assertDoesNotExist()
            compose.runOnIdle { foreground = true }
            compose.onNodeWithText("Review fixture").assertIsDisplayed()
            compose.runOnIdle { LoginRequestNotifications.close(checkNotNull(LoginRequestNotifications.review)) }
            compose.onNodeWithTag("approval_sheet").assertDoesNotExist()
            compose.onNodeWithTag("review_login").performClick()
            compose.onNodeWithText("Review fixture").assertIsDisplayed()
            compose.runOnIdle { active = false }
            compose.onNodeWithTag("review_login").assertDoesNotExist()
            compose.onNodeWithTag("approval_sheet").assertDoesNotExist()
        } finally {
            compose.runOnIdle { active = false; if (!initiallyUnlocked) SessionManager.markLocked() }
        }
    }
}

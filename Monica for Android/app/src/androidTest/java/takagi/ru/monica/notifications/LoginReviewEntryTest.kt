package takagi.ru.monica.notifications

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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

    private val host = object : AccountSource {
        override val providers = emptyMap<Int, String>()
        override val navigate: (String) -> Unit = {}
        @Composable override fun accounts() = emptyList<SyncAccount>()
    }

    private fun expandOverview() {
        compose.onNodeWithTag("sync_dock").performTouchInput {
            swipe(center, center - Offset(170.dp.toPx(), 0f))
        }
        compose.onNodeWithTag("sync_overview").assertIsDisplayed()
    }

    @Test fun bitwardenReviewCollapsesOverviewOnTapAndAutoOpen() {
        var autoOpen by mutableStateOf(false)
        val browser = LoginRequestNotifications.Pending(LoginService.Bitwarden, "Browser", "test@example.invalid")
        val initiallyUnlocked = SessionManager.isUnlocked.value
        try {
            compose.runOnIdle { SessionManager.markUnlocked() }
            compose.setContent {
                CompositionLocalProvider(LocalAccounts provides host) {
                    MonicaTheme {
                        Box { SyncDock(false, 0f, PaddingValues(0.dp), rememberScrollState()) {} }
                        LoginRequestNotifications.Observe(browser, autoOpen, requestId = if (autoOpen) "second" else "first") { dismiss ->
                            LoginApprovalSheet(LoginService.Bitwarden, dismiss) { Text("Browser review") }
                        }
                    }
                }
            }
            expandOverview()
            compose.onNodeWithTag("overview_review_login").assertIsDisplayed().performClick()
            compose.onNodeWithText("Browser review").assertIsDisplayed()
            compose.onNodeWithTag("sync_overview").assertDoesNotExist()
            compose.onNodeWithTag("approval_sheet_scrim").performClick()
            compose.onNodeWithTag("approval_sheet").assertDoesNotExist()
            compose.onNodeWithTag("sync_overview").assertDoesNotExist()
            compose.onNodeWithTag("sync_manage").assertIsDisplayed()

            expandOverview()
            compose.runOnIdle { autoOpen = true }
            compose.onNodeWithText("Browser review").assertIsDisplayed()
            compose.onNodeWithTag("sync_overview").assertDoesNotExist()
        } finally {
            compose.runOnIdle { if (!initiallyUnlocked) SessionManager.markLocked() }
        }
    }

    @Test fun largeTextDockScrollsToSteamAndOpensTheMatchingReview() {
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
                            SyncDock(false, 0f, PaddingValues(0.dp), rememberScrollState()) {}
                        }
                        LoginRequestNotifications.Observe(browser, false) { Text("Browser review") }
                        LoginRequestNotifications.Observe(steam, false) { dismiss ->
                            LoginApprovalSheet(LoginService.Steam, dismiss) { Text("Steam review") }
                        }
                    }
                }
            }
            expandOverview()
            compose.onNodeWithTag("overview_review_login").assertIsDisplayed()
            compose.onNodeWithTag("overview_review_steam").performScrollTo().assertIsDisplayed().performClick()
            compose.onNodeWithText("Steam review").assertIsDisplayed()
            compose.onNodeWithTag("sync_overview").assertDoesNotExist()
            compose.onNodeWithText("Browser review").assertDoesNotExist()
        } finally {
            compose.runOnIdle { if (!initiallyUnlocked) SessionManager.markLocked() }
        }
    }

    @Test fun pendingNoticeSurvivesDismissAndCanBeOpenedFromAccounts() {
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

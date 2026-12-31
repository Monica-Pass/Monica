package takagi.ru.monica.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.network.SteamApiException
import takagi.ru.monica.steam.network.SteamPendingLogin
import takagi.ru.monica.steam.ui.SteamScannedQrActionDialog
import takagi.ru.monica.steam.ui.SteamReviewStage
import takagi.ru.monica.ui.components.SteamReviewSurface
import takagi.ru.monica.ui.theme.MonicaTheme

class SteamApprovalDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
    private val events = mutableListOf<String>()
    private val login = SteamPendingLogin(
        clientId = 510948273615L,
        version = 1,
        deviceName = "Steam Deck · Gaming Mode",
        ip = "203.0.113.19",
        city = "中国 杭州",
        country = "",
        detectedAtMillis = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.DECEMBER, 13, 19, 7)
        }.timeInMillis,
    )

    @Test
    fun darkSteamReview() {
        showReview()
        compose.onNodeWithText("核对登录").assertIsDisplayed()
        compose.onNodeWithText(login.deviceName).assertIsDisplayed()
        compose.onNodeWithText("Monica Demo").assertIsDisplayed()
        compose.onNodeWithText("monica_guard_demo · 76561198000012345").assertIsDisplayed()
        compose.onNodeWithText(login.ip).assertIsDisplayed()
        compose.onNodeWithText(login.clientId.toString()).assertIsDisplayed()
        compose.onNodeWithTag("approval_steam_approve").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("approval_steam_deny").assertIsDisplayed().assertIsEnabled()
        val bitmap = compose.onNodeWithTag("approval_sheet").captureToImage().asAndroidBitmap()
        File(targetContext.filesDir, "steam.png").outputStream().use { output ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
        compose.runOnIdle { assertTrue(events.isEmpty()) }
    }

    @Test
    fun refreshAndCloseDoNotRespond() {
        showReview()
        compose.onNodeWithTag("approval_sheet_refresh").performClick()
        compose.onNodeWithTag("approval_sheet_close").performClick()
        compose.runOnIdle { assertEquals(listOf("refresh", "dismiss"), events) }
    }

    @Test
    fun approvalRequiresExplicitClick() {
        showReview()
        compose.runOnIdle { assertTrue(events.isEmpty()) }
        compose.onNodeWithTag("approval_steam_approve").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("approve"), events) }
    }

    @Test
    fun rememberDeviceRequiresOptIn() {
        showReview()
        compose.onNodeWithTag("steam_remember_device").performScrollTo().performClick()
        compose.onNodeWithTag("approval_steam_approve").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("remember"), events) }
    }

    @Test
    fun denyOnlyRejects() {
        showReview()
        compose.onNodeWithTag("approval_steam_deny").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("deny"), events) }
    }

    @Test
    fun busyReviewDisablesActionsAndAllowsBack() {
        showReview(busy = true)
        compose.onNodeWithTag("approval_sheet_refresh").assertIsNotEnabled()
        compose.onNodeWithTag("approval_steam_approve").assertIsNotEnabled()
        compose.onNodeWithTag("approval_steam_deny").assertIsNotEnabled()
        compose.onNodeWithTag("approval_sheet_back").performClick()
        compose.runOnIdle { assertEquals(listOf("dismiss"), events) }
    }

    @Test
    fun qrRetryDistinguishesTimeoutFromExpiredSessionWithoutApproving() {
        val account = SteamAccount(
            id = 1, steamId = "76561198000012345", accountName = "fixture", displayName = "Fixture",
            deviceId = "", sharedSecret = "c2VjcmV0", identitySecret = null, revocationCode = null,
            tokenGid = null, accessToken = "fixture", refreshToken = null, steamLoginSecure = null,
            rawSteamGuardJson = "{}", selected = true, sortOrder = 0, createdAt = 0, updatedAt = 0
        )
        val unlocked = SessionManager.isUnlocked.value
        try {
            SessionManager.markUnlocked()
            compose.setContent {
                MonicaTheme {
                    SteamScannedQrActionDialog(
                        account = account,
                        rawQr = "https://s.team/q/1/42",
                        busy = false,
                        loadQrLogin = {
                            events += "read"
                            if (events.size == 1) throw java.net.SocketTimeoutException()
                            throw SteamApiException("fixture", httpStatus = 401)
                        },
                        onDismiss = { events += "dismiss" },
                        onRespondQr = { _, _, _ -> events += "respond" }
                    )
                }
            }
            compose.onNodeWithText(targetContext.getString(R.string.steam_network_unverified)).assertIsDisplayed()
            compose.onNodeWithText(targetContext.getString(R.string.retry)).performClick()
            compose.onNodeWithText(targetContext.getString(R.string.steam_login_rebind_required)).assertIsDisplayed()
            compose.onNodeWithText(targetContext.getString(R.string.retry)).assertDoesNotExist()
            compose.runOnIdle { assertEquals(listOf("read", "read"), events) }
        } finally {
            if (!unlocked) SessionManager.markLocked()
        }
    }

    private fun showReview(busy: Boolean = false) {
        val configuration = Configuration(targetContext.resources.configuration).apply {
            setLocale(Locale.SIMPLIFIED_CHINESE)
        }
        val localized = targetContext.createConfigurationContext(configuration)
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides configuration,
                LocalContext provides localized,
                LocalResources provides localized.resources,
                LocalDensity provides Density(LocalDensity.current.density, 1f),
            ) {
                MonicaTheme(darkTheme = true) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        Box(contentAlignment = Alignment.BottomCenter) {
                            SteamReviewSurface(
                                modifier = Modifier.widthIn(max = 360.dp),
                                busy = busy,
                                onRefresh = { events += "refresh" },
                                onDismiss = { events += "dismiss" },
                            ) {
                                SteamReviewStage(
                                    login = login,
                                    displayName = "Monica Demo",
                                    accountName = "monica_guard_demo",
                                    steamId = "76561198000012345",
                                    busy = busy,
                                    onApprove = { events += if (it) "remember" else "approve" },
                                    onDeny = { events += "deny" },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

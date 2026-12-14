package takagi.ru.monica.lansync

import android.Manifest
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.screens.LanSyncScreen
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.util.PermissionTestSystemUi

internal fun grantLocalNetworkForSyncFixture() {
    if (Build.VERSION.SDK_INT < 37) return
    val runner = InstrumentationRegistry.getInstrumentation()
    runner.uiAutomation.grantRuntimePermission(runner.targetContext.packageName, Manifest.permission.ACCESS_LOCAL_NETWORK)
}

/** Run on a fresh test installation before the transport fixtures grant their own permissions. */
@SdkSuppress(minSdkVersion = 37)
class LocalNetworkPermissionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @After fun lock() = SessionManager.markLocked()

    @Test fun denialLeavesSettingsVisibleAndGrantDoesNotStartPairing() {
        val activity = compose.activity
        assertFalse("Use a fresh test profile without nearby access", hasLocalNetworkAccess(activity))
        SessionManager.markUnlocked()
        val coordinator = DeviceSyncCoordinator.get(activity)
        val automatic = coordinator.state.value.enabled
        val grant = activity.getString(R.string.grant_permission)
        PermissionTestSystemUi().use { system ->
            compose.setContent { MonicaTheme { LanSyncScreen({}, {}) } }
            compose.onNodeWithTag("local_network_permission").assertIsDisplayed()
            compose.onNodeWithText(activity.getString(R.string.device_sync_show_qr)).assertDoesNotExist()
            compose.onNodeWithText(grant).performScrollTo().performClick()
            system.click("permission_deny_button")
            val settings = activity.getString(R.string.permission_open_system_settings)
            compose.waitUntil(10_000) { compose.onAllNodesWithText(settings).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(settings).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(activity.getString(R.string.device_sync_automatic)).performScrollTo().assertIsDisplayed()
            assertFalse(hasLocalNetworkAccess(activity))
            assertFalse(coordinator.state.value.pairing)
            compose.onNodeWithText(grant).performScrollTo().performClick()
            system.click("permission_allow_button")
            compose.waitUntil(10_000) {
                hasLocalNetworkAccess(activity) && compose.onAllNodesWithTag("local_network_permission").fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithTag("local_network_permission").assertDoesNotExist()
            compose.onNodeWithText(activity.getString(R.string.device_sync_show_qr)).performScrollTo().assertIsDisplayed()
            assertEquals(automatic, coordinator.state.value.enabled)
            assertFalse(coordinator.state.value.pairing)
            assertFalse(coordinator.state.value.manualSync)
        }
    }
}

/** Run before LocalNetworkPermissionTest grants nearby access. No network request is made. */
@SdkSuppress(minSdkVersion = 37)
class LocalServerPermissionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun accountWithPublicBaseShowsPermissionForEachIndependentLanEndpoint() {
        assertFalse("Use a fresh test profile without nearby access", hasLocalNetworkAccess(compose.activity))
        val selected = mutableStateOf(-1)
        val public = "https://example.invalid"
        fun endpoint(index: Int) = if (selected.value == index) "https://nas.local" else public
        compose.setContent {
            MonicaTheme {
                takagi.ru.monica.bitwarden.ui.BitwardenAccountContent(
                    displayName = null, email = "fixture@example.invalid", serverUrl = public,
                    devices = emptyList(), busy = false, error = null, onWebSettings = {},
                    apiUrl = endpoint(0), identityUrl = endpoint(1), webVaultUrl = endpoint(2), notificationsUrl = endpoint(3),
                )
            }
        }
        val card = compose.onNodeWithTag("local_network_permission")
        card.assertDoesNotExist()
        for (index in 0..3) {
            compose.runOnIdle { selected.value = index }
            compose.onNodeWithTag("bitwarden_account_screen").performScrollToNode(hasTestTag("local_network_permission"))
            card.assertIsDisplayed()
            compose.runOnIdle { selected.value = -1 }
            card.assertDoesNotExist()
        }
    }
}

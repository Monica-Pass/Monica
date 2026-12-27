package takagi.ru.monica.lansync

import android.Manifest
import android.net.ConnectivityManager
import android.os.Build
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import okhttp3.Request
import takagi.ru.monica.bitwarden.api.BitwardenApiFactory
import takagi.ru.monica.ui.screens.LocalServerPermission
import takagi.ru.monica.webdav.WebDavCredentials
import takagi.ru.monica.webdav.WebDavGateway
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

    @Test fun realClientRouteEventsUpdateOnlyTheMatchingHostWithoutSendingRequests() {
        val context = compose.activity
        assertFalse(hasLocalNetworkAccess(context))
        val manager = context.getSystemService(ConnectivityManager::class.java)!!
        val routes = manager.getLinkProperties(manager.activeNetwork)!!.routes
        val direct = routes.first { !it.hasGateway() && it.destination.prefixLength in 1..127 &&
            it.destination.address is java.net.Inet6Address && !it.destination.address.isLinkLocalAddress }
        val local = InetAddress.getByAddress(direct.destination.address.address.apply { this[lastIndex] = 42 })
        val remote = InetAddress.getByName("2001:db8:ffff::42")
        assertTrue(isOnLink(local, routes))
        assertFalse(isOnLink(remote, routes))
        val endpoint = mutableStateOf("https://example.invalid")
        val url = "https://vault.example.invalid"
        compose.setContent { MonicaTheme { LocalServerPermission(endpoint.value) } }
        val card = compose.onNodeWithTag("local_network_permission")
        for (client in listOf(BitwardenApiFactory.createOkHttpClient(),
            WebDavGateway.buildHttpClient(WebDavCredentials.EMPTY, url))) {
            val call = client.newCall(Request.Builder().url(url).build())
            val listener = client.eventListenerFactory.create(call)
            fun observe(address: InetAddress, proxy: Proxy = Proxy.NO_PROXY) =
                listener.connectStart(call, InetSocketAddress(address, 443), proxy)
            observe(local)
            card.assertDoesNotExist()
            compose.runOnIdle { endpoint.value = url }
            card.assertIsDisplayed()
            observe(remote)
            card.assertDoesNotExist()
            observe(local, Proxy(Proxy.Type.HTTP, InetSocketAddress(local, 8080)))
            card.assertDoesNotExist()
            assertFalse(call.isExecuted())
            compose.runOnIdle { endpoint.value = "https://example.invalid" }
        }
    }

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

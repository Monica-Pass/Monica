package takagi.ru.monica.lansync

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.navigation.Screen
import takagi.ru.monica.navigation.nearbySyncDestinations
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.theme.MonicaTheme

class NearbySyncNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var nav: NavHostController
    private fun text(id: Int) = compose.activity.getString(id)
    @After fun lock() { SessionManager.markLocked() }
    private fun capture(name: String) {
        val runner = InstrumentationRegistry.getInstrumentation()
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        compose.waitForIdle()
        var bitmap = runner.uiAutomation.takeScreenshot()
        repeat(10) { if (bitmap == null) { Thread.sleep(200); bitmap = runner.uiAutomation.takeScreenshot() } }
        java.io.File(runner.targetContext.cacheDir, "nearby-$name.png").outputStream().use {
            requireNotNull(bitmap) { "Screenshot unavailable after display configuration change" }
                .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    @Test fun webRtcSettingsPairingCancellationAndLock() {
        SessionManager.markUnlocked()
        val coordinator = DeviceSyncCoordinator.get(compose.activity)
        compose.setContent { MonicaTheme {
            nav = rememberNavController()
            NavHost(nav, startDestination = Screen.SyncBackup.route) {
                composable(Screen.SyncBackup.route) {
                    takagi.ru.monica.ui.screens.SyncBackupScreen(onNavigateBack = {},
                        onNavigateToRtcSync = { nav.navigate(Screen.RtcSync.route) })
                }
                nearbySyncDestinations(nav)
            }
        } }
        compose.onNodeWithText(text(R.string.rtc_title)).performScrollTo().performClick()
        compose.waitUntil(15_000) { coordinator.state.value.rtcSettings != null }
        compose.runOnIdle { assertEquals(Screen.RtcSync.route, nav.currentDestination?.route) }
        val original = requireNotNull(coordinator.state.value.rtcSettings)
        check(!original.enabled && original.mode == "manual") { "Requires a fresh isolated application ID" }
        compose.onNodeWithText(text(R.string.rtc_manual), substring = true).performClick()
        compose.onNodeWithText(text(R.string.rtc_ws)).performClick()
        compose.onNodeWithText(text(R.string.rtc_token)).assertExists()
        compose.onNodeWithText(text(R.string.rtc_dav)).performClick()
        compose.onNodeWithText(text(R.string.webdav_reuse_backup)).assertExists()
        compose.onNodeWithText(text(R.string.rtc_manual)).performClick()
        compose.onNodeWithContentDescription(text(R.string.rtc_title)).performClick()
        compose.onNodeWithText(text(R.string.mdbx_test_connection), substring = true).performScrollTo().performClick()
        compose.waitUntil(30_000) {
            compose.onAllNodesWithText(text(R.string.mdbx_connection_success), substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.save)).performScrollTo().performClick()
        compose.waitUntil(10_000) { coordinator.state.value.rtcSettings?.enabled == true }
        repeat(2) { round ->
            compose.onNodeWithText(text(R.string.device_sync_show_qr)).performScrollTo().performClick()
            compose.waitUntil(30_000) { coordinator.state.value.rtcCode.isNotEmpty() || coordinator.state.value.error != null }
            assertNull(coordinator.state.value.error)
            assertTrue(coordinator.state.value.rtcCode.startsWith("MRTC1:P:"))
            if (round == 0) {
                compose.onNodeWithText(text(R.string.cancel)).performScrollTo().performClick()
                compose.waitUntil(10_000) { !coordinator.state.value.pairing && coordinator.state.value.rtcCode.isEmpty() }
            } else {
                SessionManager.markLocked()
                compose.waitUntil(10_000) { coordinator.state.value.rtcSettings == null && coordinator.state.value.rtcCode.isEmpty() }
                compose.onNodeWithText(text(R.string.copy)).assertDoesNotExist()
            }
        }
        SessionManager.markUnlocked()
        coordinator.configureRtc(original)
        compose.waitUntil(15_000) { coordinator.state.value.rtcSettings == original }
        compose.onNodeWithContentDescription(text(R.string.go_back)).performClick()
        compose.runOnIdle { assertEquals(Screen.SyncBackup.route, nav.currentDestination?.route) }
    }

    private fun open() {
        grantLocalNetworkForSyncFixture()
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(compose.activity.packageName, Manifest.permission.CAMERA)
        SessionManager.markUnlocked()
        compose.setContent { MonicaTheme {
            nav = rememberNavController()
            NavHost(nav, startDestination = "backup-fixture") {
                composable("backup-fixture") { Button({ nav.navigate(Screen.LanSync.route) }) { Text("Open nearby fixture") } }
                nearbySyncDestinations(nav)
            }
        } }
        compose.onNodeWithText("Open nearby fixture").performClick()
        compose.waitForIdle()
        capture("main")
    }
    @Test fun scannerToolbarAndSystemBackBothReturnToNearbyPage() {
        open()
        repeat(2) { index ->
            compose.onNodeWithText(text(R.string.lan_scan)).performScrollTo().performClick()
            compose.waitForIdle()
            compose.runOnIdle { assertEquals(Screen.LanSyncScanner.route, nav.currentDestination?.route) }
            capture("scanner")
            if (index == 0) compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            else compose.onNodeWithContentDescription(text(R.string.go_back)).performClick()
            compose.waitForIdle()
            compose.runOnIdle { assertEquals(Screen.LanSync.route, nav.currentDestination?.route) }
            compose.onNodeWithText(text(R.string.device_sync_show_qr)).performScrollTo().assertIsDisplayed()
        }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Open nearby fixture").assertIsDisplayed()
    }
    @Test fun packagedNativeGeneratesQrAndCopyableLinkAndSurvivesCancellation() {
        open()
        val coordinator = DeviceSyncCoordinator.get(compose.activity)
        repeat(3) {
            compose.onNodeWithText(text(R.string.device_sync_show_qr)).performScrollTo().performClick()
            compose.waitUntil(30_000) { coordinator.state.value.invitations.isNotEmpty() || coordinator.state.value.error != null }
            compose.runOnIdle { assertNull(coordinator.state.value.error) }
            compose.onNodeWithText(text(R.string.lan_copy_link)).performScrollTo()
            capture("qr")
            compose.onNodeWithText(text(R.string.lan_copy_link)).performClick()
            compose.runOnIdle {
                val clipboard = compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val value = clipboard.primaryClip?.getItemAt(0)?.text.toString()
                assertEquals(2, LanPairingInvitation.parse(value)?.version)
                clipboard.clearPrimaryClip()
            }
            compose.onNodeWithText(text(R.string.nearby_cancel_pairing)).performScrollTo().performClick()
            compose.waitUntil(10_000) { !coordinator.state.value.pairing }
        }
        // Cross Android's foreground-service start deadline after repeated start/cancel cycles.
        Thread.sleep(7_000)
        compose.onNodeWithText(text(R.string.device_sync_show_qr)).performScrollTo().assertIsDisplayed()
    }
}

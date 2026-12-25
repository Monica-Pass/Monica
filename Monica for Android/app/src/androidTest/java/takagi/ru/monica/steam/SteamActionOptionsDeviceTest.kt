package takagi.ru.monica.steam

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.DockEntry
import takagi.ru.monica.lansync.DeviceSyncPeerState
import takagi.ru.monica.lansync.DeviceSyncState
import takagi.ru.monica.security.SecureStartupResult
import takagi.ru.monica.security.SecureStorageStartup
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.data.SteamAccountRepository
import takagi.ru.monica.steam.data.SteamDatabase
import takagi.ru.monica.steam.network.SteamConfirmation
import takagi.ru.monica.steam.ui.SteamConfirmationDetailsDialog
import takagi.ru.monica.steam.ui.SteamInventoryFilters
import takagi.ru.monica.steam.ui.SteamScreen
import takagi.ru.monica.steam.ui.SteamSection
import takagi.ru.monica.steam.ui.SteamViewModel
import takagi.ru.monica.ui.dockfab.DockActionGroup
import takagi.ru.monica.ui.password.LocalNearbySyncMenu
import takagi.ru.monica.ui.password.NearbySyncMenuActions
import takagi.ru.monica.ui.theme.MonicaTheme

class SteamActionOptionsDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun communityMenusAllowAddingSyncingAndReturningToCodesWithoutASession() {
        val context = compose.activity.applicationContext
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("isolatedPackage") == context.packageName)
        runBlocking { check(SecureStorageStartup.prepareForEntry(context) is SecureStartupResult.Ready) }
        val database = Room.inMemoryDatabaseBuilder(context, SteamDatabase::class.java).build()
        val repository = SteamAccountRepository(database.steamAccountDao(), SecurityManager(context))
        val account = SteamAccount(
            id = 0, steamId = "", accountName = "menu_demo", displayName = "Menu Demo",
            deviceId = "", sharedSecret = "c2VjcmV0", identitySecret = null, revocationCode = null,
            tokenGid = null, accessToken = null, refreshToken = null, steamLoginSecure = null,
            rawSteamGuardJson = "{}", selected = false, sortOrder = 0, createdAt = 0, updatedAt = 0,
        )
        val paired = DeviceSyncState(peers = listOf(DeviceSyncPeerState("demo", "Tablet", "manual", 0)))
        var syncs = 0
        val sync = NearbySyncMenuActions(MutableStateFlow(paired), syncNow = { syncs++ }, openStatus = {})
        val more = compose.onNodeWithTag("steam_top_more")
        val rootMore = compose.onNodeWithContentDescription(context.getString(R.string.more_options))
        val menu = compose.onNodeWithTag("steam_section_menu")
        try {
            SessionManager.markUnlocked()
            runBlocking { repository.insertCopy(account, null) }
            val model = compose.runOnUiThread {
                val factory = viewModelFactory { initializer { SteamViewModel(context, repository) } }
                ViewModelProvider(compose.activity, factory)[SteamViewModel::class.java]
            }
            runBlocking { withTimeout(10_000) { model.uiState.first { it.accounts.isNotEmpty() } } }
            compose.setContent {
                MonicaTheme {
                    CompositionLocalProvider(LocalNearbySyncMenu provides sync) {
                        SteamScreen(showStandaloneSettingsEntry = false, onOpenStandaloneSettings = {})
                    }
                }
            }
            for (section in listOf(SteamSection.CONFIRMATIONS, SteamSection.INVENTORY, SteamSection.MARKET)) {
                rootMore.performClick()
                compose.onNodeWithTag("steam_section_${section.name}").performScrollTo().performClick()
                more.performClick()
                compose.onNodeWithTag("steam_top_refresh").assertIsNotEnabled()
                SteamSection.entries.forEach { compose.onNodeWithTag("steam_section_${it.name}").assertExists() }
                compose.onNodeWithTag("steam_section_${section.name}").performScrollTo().assertIsSelected()
                compose.onNodeWithTag("steam_section_check", useUnmergedTree = true).assertIsDisplayed()
                if (section == SteamSection.MARKET) {
                    val bitmap = menu.captureToImage().asAndroidBitmap()
                    File(context.cacheDir, "market-menu.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                compose.onNodeWithText(context.getString(R.string.steam_add_account_button)).performScrollTo().performClick()
                compose.onNodeWithText(context.getString(R.string.steam_add_account_title)).assertExists()
                compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
                more.performClick()
                compose.onNodeWithTag("nearby_sync_menu").performScrollTo().performClick()
                more.performClick()
                compose.onNodeWithTag("steam_section_CODE").performScrollTo().performClick()
                more.assertDoesNotExist()
                menu.assertDoesNotExist()
            }
            compose.runOnIdle { assertEquals(3, syncs) }
        } finally {
            compose.runOnUiThread {
                SessionManager.markLocked()
                compose.activity.viewModelStore.clear()
            }
            database.close()
        }
    }

    @Test fun bothInventoryFiltersCanBeSelected() {
        val trade = mutableStateOf(false)
        val market = mutableStateOf(false)
        compose.setContent {
            MonicaTheme { SteamInventoryFilters(trade.value, market.value, { trade.value = it }, { market.value = it }) }
        }
        compose.onNodeWithTag("sm_filter_trigger").performClick()
        val tradable = compose.onNodeWithText(compose.activity.getString(R.string.steam_inventory_tradable))
        val marketable = compose.onNodeWithText(compose.activity.getString(R.string.steam_inventory_marketable))
        tradable.performClick()
        marketable.performClick()
        tradable.assertIsOn()
        marketable.assertIsOn()
    }

    @Test fun steamRefreshUsesItsOwnShortcut() {
        val taps = mutableListOf<DockEntry>()
        compose.setContent {
            MonicaTheme { DockActionGroup(listOf(null, DockEntry.STEAM_REFRESH), { taps += it }) {} }
        }
        compose.onNodeWithTag("shortcut_STEAM_REFRESH").performClick()
        compose.runOnIdle { assertEquals(listOf(DockEntry.STEAM_REFRESH), taps) }
    }

    @Test fun reviewingAndClosingDoNotApproveOrReject() {
        val events = mutableListOf<String>()
        val item = SteamConfirmation("123", "fixture", "2", "Trade", "Synthetic item", "", 0, "Offer")
        compose.setContent {
            MonicaTheme {
                SteamConfirmationDetailsDialog("Demo", item, { "Trade details" }, { events += "close" }) {
                    events += if (it) "approve" else "reject"
                }
            }
        }
        compose.onNodeWithText("Trade details").assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.close)).performClick()
        compose.runOnIdle { assertEquals(listOf("close"), events) }
        compose.onNodeWithText(compose.activity.getString(R.string.steam_reject)).performClick()
        compose.runOnIdle { assertEquals(listOf("close", "reject"), events) }
    }
}

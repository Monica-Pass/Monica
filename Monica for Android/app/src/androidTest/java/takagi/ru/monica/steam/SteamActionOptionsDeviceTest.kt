package takagi.ru.monica.steam

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.DockEntry
import takagi.ru.monica.steam.network.SteamConfirmation
import takagi.ru.monica.steam.ui.SteamConfirmationDetailsDialog
import takagi.ru.monica.steam.ui.SteamInventoryFilters
import takagi.ru.monica.ui.dockfab.DockActionGroup
import takagi.ru.monica.ui.theme.MonicaTheme

class SteamActionOptionsDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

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

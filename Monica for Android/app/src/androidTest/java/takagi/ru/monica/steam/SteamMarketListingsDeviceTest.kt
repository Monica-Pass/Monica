package takagi.ru.monica.steam

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.market.SteamMarketService
import takagi.ru.monica.steam.network.SteamApiClient
import takagi.ru.monica.steam.ui.SteamInventoryMarketUiState
import takagi.ru.monica.steam.ui.SteamMarketListingsContent
import takagi.ru.monica.ui.common.pull.rememberPullToSearchState
import takagi.ru.monica.ui.theme.MonicaTheme

class SteamMarketListingsDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun cachedInventoryShowsRefreshFailureAndExteriorWithoutRetryLoop() {
        val item = takagi.ru.monica.steam.market.SteamInventoryItem(
            730, "2", "5", "7", "0", 1, "fixture", "Synthetic", "Rifle", "",
            true, true, false, null, "Field-Tested"
        )
        val stacks = listOf(takagi.ru.monica.steam.market.SteamInventoryItemStack(item, listOf("5")))
        val error = compose.activity.getString(R.string.steam_network_unverified)
        val state = SteamInventoryMarketUiState(inventoryStacks = stacks, inventoryError = error, inventoryHasMore = true)
        var loads = 0
        compose.setContent {
            MonicaTheme {
                takagi.ru.monica.steam.ui.SteamInventoryContent(
                    account, listOf(account), state, stacks, false,
                    rememberPullToSearchState(false, 100f, 200f) {}, emptySet(),
                    {}, {}, { loads++ }, {}, {}, {}, {}
                )
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.steam_inventory_stale, error)).assertIsDisplayed()
        compose.onNodeWithText("Field-Tested", substring = true).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, loads) }
    }

    private val account = SteamAccount(
        id = 1, steamId = "76561198000000001", accountName = "market_demo", displayName = "Monica Demo",
        deviceId = "", sharedSecret = "", identitySecret = null, revocationCode = null, tokenGid = null,
        accessToken = "fixture", refreshToken = null, steamLoginSecure = null, rawSteamGuardJson = "{}",
        selected = true, sortOrder = 0, createdAt = 0, updatedAt = 0
    )

    @Test
    fun activeListingQueryReachesMarketCardAndFailedPageDoesNotLoop() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            assertEquals("steamcommunity.com", request.url.host)
            assertEquals("/market/actions", request.url.encodedPath)
            assertEquals("queryAction", request.header("X-Valve-Request-Type"))
            assertEquals("QueryMyListings", request.url.queryParameter("q"))
            assertEquals("schinese", request.url.queryParameter("l"))
            val parameters = Json.parseToJsonElement(request.url.queryParameter("qp")!!)
            assertEquals(Json.parseToJsonElement("""[50,50,{"category":"active","bGetAllData":true}]"""), parameters)
            val body = """{"data":{"eResult":1,"cTotal":51,"rgItems":[{
                "listing":{"listingid":"1234","price":"150","fee":"22","asset":{"appid":753,"contextid":"6","id":"42"}},
                "description":{"name":"Summer Trading Card","market_hash_name":"Summer"}
            }]}}"""
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(body.toResponseBody()).build()
        }.build()
        val page = SteamMarketService(SteamApiClient(client)).fetchMyListings(account, "schinese", start = 50)
        val state = mutableStateOf(SteamInventoryMarketUiState(listings = page.items))
        var loads = 0
        compose.setContent {
            MonicaTheme {
                Surface {
                    SteamMarketListingsContent(
                        account, listOf(account), state.value, state.value.listings, false,
                        rememberPullToSearchState(false, 100f, 200f) {}, emptySet(),
                        onSelectAccount = {}, onLoadMore = { loads++ }, onToggleSelection = {},
                        onClearSelection = {}, onSelectAll = {}, onRequestCancelListings = {}
                    )
                }
            }
        }
        compose.onNodeWithText("Summer Trading Card").assertIsDisplayed()
        compose.onNodeWithText("1.72", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1.50", substring = true).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.steam_status_missing_session)).assertDoesNotExist()
        capture("market")
        val error = compose.activity.getString(R.string.steam_market_listings_load_failed)
        compose.runOnIdle { state.value = state.value.copy(listingsHasMore = true, listingsError = error) }
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.onNodeWithText("Summer Trading Card").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, loads) }
        capture("market-error")
        val empty = SteamMarketService.parseListingsPage(
            Json.parseToJsonElement("""{"data":{"eResult":1,"rgItems":[],"cTotal":0}}""").jsonObject, 0, 50
        )
        compose.runOnIdle { state.value = SteamInventoryMarketUiState(listings = empty.items) }
        compose.onNodeWithText(compose.activity.getString(R.string.steam_market_no_listings)).assertIsDisplayed()
    }

    private fun capture(name: String) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.filesDir, "$name.png").outputStream().use {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}

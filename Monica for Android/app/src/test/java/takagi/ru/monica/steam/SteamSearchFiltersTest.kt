package takagi.ru.monica.steam

import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.network.SteamConfirmation
import takagi.ru.monica.steam.market.SteamInventoryItem
import takagi.ru.monica.steam.market.SteamInventoryItemStack
import takagi.ru.monica.steam.market.SteamMarketListing
import takagi.ru.monica.steam.ui.filterSteamAccounts
import takagi.ru.monica.steam.ui.filterSteamConfirmations
import takagi.ru.monica.steam.ui.filterSteamInventoryStacks
import takagi.ru.monica.steam.ui.filterSteamMarketListings
import takagi.ru.monica.steam.ui.steamCommunityLanguage

class SteamSearchFiltersTest {

    private val account = SteamAccount(
        id = 1L,
        steamId = "76561198083722517",
        accountName = "sampleplayer1",
        displayName = "Example Steam",
        deviceId = "android:test",
        sharedSecret = "secret",
        identitySecret = "identity",
        revocationCode = null,
        tokenGid = null,
        accessToken = "token",
        refreshToken = null,
        steamLoginSecure = null,
        rawSteamGuardJson = "{}",
        selected = true,
        sortOrder = 0,
        createdAt = 0L,
        updatedAt = 0L
    )

    @Test
    fun accountSearchCoversNameDisplayNameAndSteamId() {
        val accounts = listOf(account)

        assertEquals(accounts, filterSteamAccounts(accounts, " SAMPLEPLAYER1 "))
        assertEquals(accounts, filterSteamAccounts(accounts, "example steam"))
        assertEquals(accounts, filterSteamAccounts(accounts, "722517"))
        assertEquals(emptyList<SteamAccount>(), filterSteamAccounts(accounts, "missing"))
    }

    @Test
    fun confirmationSearchCoversHeadlineSummaryAndType() {
        val confirmation = SteamConfirmation(
            id = "1",
            nonce = "nonce",
            type = "MarketSell",
            headline = "CS2 Market Listing",
            summary = "AK-47 item confirmation",
            imageUrl = "",
            creationTime = 0L
        )
        val confirmations = listOf(confirmation)

        assertEquals(confirmations, filterSteamConfirmations(confirmations, " market "))
        assertEquals(confirmations, filterSteamConfirmations(confirmations, "ak-47"))
        assertEquals(confirmations, filterSteamConfirmations(confirmations, "marketsell"))
        assertEquals(emptyList<SteamConfirmation>(), filterSteamConfirmations(confirmations, "trade only"))
    }

    @Test
    fun blankQueryReturnsOriginalLists() {
        assertEquals(listOf(account), filterSteamAccounts(listOf(account), "  "))
    }

    @Test
    fun inventoryAndListingsSearchStayInsideCurrentPage() {
        val item = SteamInventoryItem(
            appId = 730,
            contextId = "2",
            assetId = "asset",
            classId = "class",
            instanceId = "0",
            amount = 1,
            marketHashName = "AK-47 | Redline",
            name = "AK-47",
            type = "Rifle",
            iconUrl = "",
            marketable = true,
            tradable = true,
            commodity = false,
            publisherFeePercent = null
        )
        val stack = SteamInventoryItemStack(item, listOf(item.assetId))
        val listing = SteamMarketListing(
            listingId = "listing-555",
            appId = 730,
            contextId = "2",
            assetId = "asset",
            marketHashName = item.marketHashName,
            name = item.name,
            iconUrl = "",
            sellerReceives = 100,
            fee = 17,
            createdAt = 0L,
            active = true
        )

        assertEquals(listOf(stack), filterSteamInventoryStacks(listOf(stack), " rifle "))
        assertEquals(listOf(listing), filterSteamMarketListings(listOf(listing), "555"))
        assertEquals(emptyList<SteamInventoryItemStack>(), filterSteamInventoryStacks(listOf(stack), "card"))
    }

    @Test
    fun steamLanguageFollowsSupportedAppLocales() {
        assertEquals("schinese", steamCommunityLanguage("zh-CN"))
        assertEquals("tchinese", steamCommunityLanguage("zh-Hant"))
        assertEquals("japanese", steamCommunityLanguage("ja"))
        assertEquals("english", steamCommunityLanguage("de"))
    }
}

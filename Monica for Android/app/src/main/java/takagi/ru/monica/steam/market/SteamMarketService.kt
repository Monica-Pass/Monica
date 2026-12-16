package takagi.ru.monica.steam.market

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import takagi.ru.monica.steam.data.SteamAccount
import takagi.ru.monica.steam.network.SteamApiClient
import takagi.ru.monica.steam.network.SteamApiException

class SteamMarketService(
    private val api: SteamApiClient = SteamApiClient()
) {
    fun fetchPriceOverview(
        appId: Int,
        marketHashName: String,
        currency: Int
    ): SteamMarketPrice? {
        val payload = api.communityGetJson(
            path = "/market/priceoverview/",
            query = mapOf(
                "appid" to appId.toString(),
                "currency" to currency.toString(),
                "market_hash_name" to marketHashName
            )
        )
        return parsePriceOverview(payload)
    }

    fun fetchPriceHistory(
        account: SteamAccount,
        appId: Int,
        marketHashName: String,
        points: Int = 60
    ): List<SteamMarketHistoryPoint> {
        val sessionId = SteamInventoryService.newSessionId()
        val payload = api.communityGetJson(
            path = "/market/pricehistory/",
            query = mapOf(
                "appid" to appId.toString(),
                "market_hash_name" to marketHashName
            ),
            cookies = SteamInventoryService.marketCookies(account, sessionId)
        )
        if (!payload.boolValue("success")) return emptyList()
        val values = (payload["prices"] as? JsonArray).orEmpty().mapNotNull { rawPoint ->
            val point = rawPoint as? JsonArray ?: return@mapNotNull null
            val price = (point.getOrNull(1) as? JsonPrimitive)
                ?.contentOrNull
                ?.toDoubleOrNull()
                ?: return@mapNotNull null
            SteamMarketHistoryPoint(
                label = (point.getOrNull(0) as? JsonPrimitive)?.contentOrNull.orEmpty(),
                price = price,
                volume = (point.getOrNull(2) as? JsonPrimitive)
                    ?.contentOrNull
                    ?.replace(",", "")
                    ?.toIntOrNull()
            )
        }
        return values.takeLast(points.coerceAtLeast(1))
    }

    fun sell(
        account: SteamAccount,
        item: SteamInventoryItem,
        priceReceive: Int,
        assetId: String = item.assetId
    ): SteamMarketSellResult {
        val sessionId = SteamInventoryService.newSessionId()
        val payload = api.communityPostJson(
            path = "/market/sellitem/",
            form = mapOf(
                "sessionid" to listOf(sessionId),
                "appid" to listOf(item.appId.toString()),
                "contextid" to listOf(item.contextId),
                "assetid" to listOf(assetId),
                "amount" to listOf("1"),
                "price" to listOf(priceReceive.toString())
            ),
            cookies = SteamInventoryService.marketCookies(account, sessionId),
            referer = "https://steamcommunity.com/profiles/${account.steamId}/inventory/"
        )
        return SteamMarketSellResult(
            success = payload.boolValue("success"),
            requiresConfirmation = payload.boolValue("requires_confirmation") ||
                payload.boolValue("needs_mobile_confirmation"),
            message = payload.stringValue("message").takeIf { it.isNotBlank() }
        )
    }

    fun fetchMyListings(
        account: SteamAccount,
        language: String,
        start: Int = 0
    ): SteamMarketListingsPage {
        val offset = start.coerceAtLeast(0)
        val payload = api.marketQuery(
            query = "QueryMyListings",
            parameters = """[$offset,$PAGE_SIZE,{"bGetAllData":true,"category":"active"}]""",
            language = language,
            cookies = SteamInventoryService.marketCookies(account, SteamInventoryService.newSessionId())
        )
        return parseListingsPage(payload, start = offset, count = PAGE_SIZE)
    }

    fun cancelListing(account: SteamAccount, listingId: String): Boolean {
        val sessionId = SteamInventoryService.newSessionId()
        return runCatching {
            val payload = api.communityPostJson(
                path = "/market/removelisting/$listingId",
                form = mapOf("sessionid" to listOf(sessionId)),
                cookies = SteamInventoryService.marketCookies(account, sessionId),
                referer = "https://steamcommunity.com/market/"
            )
            isCancelSuccess(payload)
        }.getOrDefault(false)
    }

    companion object {
        private const val PAGE_SIZE = 50
        private const val ITEM_IMAGE_BASE =
            "https://community.fastly.steamstatic.com/economy/image/"

        fun parsePriceOverview(payload: JsonObject): SteamMarketPrice? {
            if (!payload.boolValue("success")) return null
            val volume = payload.stringValue("volume")
                .replace(",", "")
                .toIntOrNull()
            return SteamMarketPrice(
                lowestPrice = payload.stringValue("lowest_price").takeIf { it.isNotBlank() },
                medianPrice = payload.stringValue("median_price").takeIf { it.isNotBlank() },
                volume = volume
            )
        }

        fun parseListingsPage(
            payload: JsonObject,
            start: Int,
            count: Int
        ): SteamMarketListingsPage {
            val data = payload["data"] as? JsonObject
            if (data != null && data.intValue("eResult") != 1) {
                throw SteamApiException("QueryMyListings failed", data.intValue("eResult"))
            }
            if (data == null && !payload.boolValue("success")) invalidListings()
            val rows = (data?.get("rgItems") ?: data?.get("rgListings") ?: payload["listings"]) as? JsonArray
                ?: invalidListings()
            val rawTotal = data?.get("cTotal") ?: data?.get("cTotalListings") ?: payload["num_active_listings"]
            val total = (rawTotal as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.takeIf { it >= 0 }
                ?: invalidListings()
            if (rows.isEmpty() && start < total) invalidListings()
            val listings = rows.mapNotNull { raw ->
                val row = raw as? JsonObject ?: invalidListings()
                parseListing(row, activeQuery = data != null)
            }.distinctBy { it.listingId }
            // QueryMyListings uses fixed page offsets even when fewer rows are returned.
            val nextStart = start.coerceAtLeast(0) + if (data != null) count else rows.size
            return SteamMarketListingsPage(
                items = listings,
                totalActive = total,
                nextStart = nextStart,
                hasMore = rows.isNotEmpty() && nextStart < total
            )
        }

        private fun parseListing(row: JsonObject, activeQuery: Boolean): SteamMarketListing? {
            val listing = row["listing"] as? JsonObject ?: row
            if (("active" in listing || !activeQuery) && !listing.boolValue("active")) return null
            val id = listing.stringValue("listingid").takeIf { it.toULongOrNull() != null } ?: invalidListings()
            val asset = listing["asset"] as? JsonObject ?: row["asset"] as? JsonObject ?: invalidListings()
            val description = row["description"] as? JsonObject ?: asset
            val icon = description.stringValue("icon_url")
            val price = listing.stringValue("price").toIntOrNull() ?: invalidListings()
            val fee = listing.stringValue("fee").toIntOrNull()
                ?: (listing.intValue("steam_fee") + listing.intValue("publisher_fee"))
            return SteamMarketListing(
                listingId = id,
                appId = asset.intValue("appid"),
                contextId = asset.stringValue("contextid"),
                assetId = asset.stringValue("id").ifBlank { asset.stringValue("assetid") },
                marketHashName = description.stringValue("market_hash_name"),
                name = description.stringValue("name").ifBlank { description.stringValue("market_name") }
                    .ifBlank { description.stringValue("market_hash_name") },
                iconUrl = when {
                    icon.isBlank() -> ""
                    icon.startsWith("https://") -> icon
                    else -> ITEM_IMAGE_BASE + icon.removePrefix("/")
                },
                sellerReceives = price,
                fee = fee,
                createdAt = listing.stringValue("time_created").toLongOrNull() ?: 0L,
                active = true
            )
        }

        private fun invalidListings(): Nothing = throw SteamApiException("Invalid QueryMyListings response")

        fun isCancelSuccess(payload: JsonObject): Boolean {
            if (payload.boolValue("needauth") || payload.boolValue("needsauth")) return false
            val success = payload["success"] as? JsonPrimitive ?: return true
            return success.booleanOrNull == true
        }
    }
}

private fun JsonArray?.orEmpty(): JsonArray = this ?: JsonArray(emptyList())

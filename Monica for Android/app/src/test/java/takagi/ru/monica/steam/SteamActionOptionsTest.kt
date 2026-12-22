package takagi.ru.monica.steam

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import takagi.ru.monica.steam.market.SteamInventoryService
import takagi.ru.monica.steam.market.mergeSteamInventoryStacks
import takagi.ru.monica.steam.network.SteamProtoReader
import takagi.ru.monica.steam.network.SteamProtoWriter
import takagi.ru.monica.steam.network.writeLoginDecision
import takagi.ru.monica.steam.ui.filterSteamInventoryStacks

class SteamActionOptionsTest {
    @Test fun persistenceIsExplicitEvenWhenSteamDefaultsToRemembering() {
        for (approve in listOf(true, false)) {
            for (remember in listOf(true, false)) {
                val writer = SteamProtoWriter().apply { writeLoginDecision(approve, remember) }
                val fields = SteamProtoReader(writer.toByteArray()).parse()
                assertEquals(approve, fields[5]?.asBool)
                assertEquals(if (approve && remember) 1 else 0, fields[6]?.asInt)
            }
        }
    }

    @Test fun wearIsPerAssetAndFiltersIntersectWithSearch() {
        val payload = Json.parseToJsonElement("""{
            "assets":[
                {"appid":730,"assetid":"1","classid":"a"},
                {"appid":730,"assetid":"2","classid":"a"},
                {"appid":730,"assetid":"3","classid":"b","asset_properties":[{"propertyid":2,"float_value":2}]},
                {"appid":440,"assetid":"4","classid":"c","asset_properties":[{"propertyid":2,"float_value":0.4}]}
            ],
            "asset_properties":[
                {"assetid":"2","asset_properties":[{"propertyid":2,"float_value":"0.00123456789"}]},
                {"assetid":"1","properties":[{"propertyid":2,"float_value":0.75}]}
            ],
            "descriptions":[
                {"classid":"a","name":"Rifle","tradable":1,"marketable":1},
                {"classid":"b","name":"Knife","tradable":1,"tags":[{"category":"Exterior","name":"Worn"}]},
                {"classid":"c","name":"Hat","marketable":1}
            ]
        }""").jsonObject
        val items = SteamInventoryService.parseInventoryPage(payload).items
        assertEquals(listOf("0.75", "0.00123456789", null, null), items.map { it.wear })
        val stacks = mergeSteamInventoryStacks(emptyList(), items)
        assertEquals(4, stacks.size)
        assertEquals(3, filterSteamInventoryStacks(stacks, "", tradableOnly = true).size)
        assertEquals(3, filterSteamInventoryStacks(stacks, "", marketableOnly = true).size)
        assertEquals(2, filterSteamInventoryStacks(stacks, "rifle", true, true).size)
        assertEquals("2", filterSteamInventoryStacks(stacks, "1234", true, true).single().item.assetId)
        assertEquals("3", filterSteamInventoryStacks(stacks, "worn", true).single().item.assetId)
        assertEquals(0, filterSteamInventoryStacks(stacks, "worn", true, true).size)
    }
}

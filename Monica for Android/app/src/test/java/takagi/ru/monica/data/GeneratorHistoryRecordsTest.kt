package takagi.ru.monica.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class GeneratorHistoryRecordsTest {
    private fun row(id: Int, usage: String) = PasswordGenerationHistory("value-$id", id.toLong(),
        packageName = "generator", type = "PIN", id = "id-$id", usage = usage)

    @Test fun legacyBackupRemainsReadableWithoutInventingUsage() {
        val old = """[{"password":"old","timestamp":12,"packageName":"generator","type":"PIN"}]"""
        val record = Json.decodeFromString<List<PasswordGenerationHistory>>(old).single()
        assertEquals("LEGACY", record.usage)
        assertEquals("", record.id)
        assertTrue(HistoryFilterSettings().shouldShow(record))
        assertFalse(HistoryFilterSettings(usage = "GENERATED").shouldShow(record))
        assertFalse(HistoryFilterSettings(usage = "COPIED").shouldShow(record))
        assertEquals(record, Json.decodeFromString<PasswordGenerationHistory>(Json.encodeToString(record)))
    }

    @Test fun generationChurnCannotEvictCopiedOrUsedRecords() {
        val used = (200..249).map { row(it, if (it % 2 == 0) "USED" else "COPIED") }
        val generated = (1..70).map { row(it, "GENERATED") }
        val retained = GeneratorHistoryRecords.retain(generated + used)
        assertEquals(100, retained.size)
        assertEquals(generated.take(50) + used, retained)
    }

    @Test fun usageOnlyMovesForward() {
        assertEquals("COPIED", GeneratorHistoryRecords.promotedUsage("GENERATED", "COPIED"))
        assertEquals("USED", GeneratorHistoryRecords.promotedUsage("COPIED", "USED"))
        assertEquals("USED", GeneratorHistoryRecords.promotedUsage("USED", "COPIED"))
        assertEquals("COPIED", GeneratorHistoryRecords.promotedUsage("COPIED", "GENERATED"))
    }

    @Test fun matchingUsesIdentityAndDoesNotConfuseImportedTimestampCollisions() {
        val one = row(1, "GENERATED")
        assertTrue(GeneratorHistoryRecords.sameRecord(one, one.copy(usage = "USED")))
        assertFalse(GeneratorHistoryRecords.sameRecord(one, one.copy(id = "other")))
        val legacy = one.copy(id = "", usage = "LEGACY")
        assertTrue(GeneratorHistoryRecords.sameRecord(legacy, legacy.copy(usage = "COPIED")))
        assertFalse(GeneratorHistoryRecords.sameRecord(legacy, legacy.copy(password = "different")))
    }

    @Test fun typeAndUsageFiltersComposeAndUnknownLegacyEntriesStayInAll() {
        val only = HistoryFilterSettings.only("PIN").copy(usage = "GENERATED")
        assertTrue(only.shouldShow(row(1, "GENERATED")))
        assertFalse(only.shouldShow(row(1, "COPIED")))
        assertFalse(only.shouldShow(row(1, "GENERATED").copy(type = "SYMBOL")))
        assertTrue(HistoryFilterSettings().shouldShow(row(1, "FUTURE").copy(type = "FUTURE")))
        assertTrue(HistoryFilterSettings(usage = "USED").shouldShow(row(1, "LEGACY").copy(type = "AUTOFILL")))
    }

    @Test fun newHistoryRoundTripsIdentityUsageAndExactValue() {
        val original = row(1, "USED").copy(password = "  password\nwith spaces  ")
        assertEquals(original, Json.decodeFromString<PasswordGenerationHistory>(Json.encodeToString(original)))
    }
}

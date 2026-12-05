package takagi.ru.monica.repository

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class MdbxLosslessPatchTest {
    private fun json(value: String) = Json.parseToJsonElement(value)
    @Test fun preservesUnknownPrecisionAndUnchangedNullAndMissing() {
        val source = json("""{"number":900719925474099312345,"null":null,"known":{"value":"old","extra":1e100}}""")
        val before = json("""{"null":"","missing":"","known":{"value":"old"}}""")
        val after = json("""{"null":"","missing":"","known":{"value":"new"}}""")
        val result = MdbxLosslessPatch.apply(source, before, after)!!.jsonObject
        assertEquals(source.jsonObject["number"], result["number"])
        assertEquals(JsonNull, result["null"])
        assertFalse(result.containsKey("missing"))
        assertEquals(json("""{"value":"new","extra":1e100}"""), result["known"])
    }
    @Test fun reorderEditInsertDeleteRetainsMetadataOfSurvivingIdentity() {
        val source = json("""[{"id":"a","v":1,"extra":"a"},{"id":"b","v":2,"extra":"b"},{"id":"c","v":3,"extra":"c"}]""")
        val before = json("""[{"id":"a","v":1},{"id":"b","v":2},{"id":"c","v":3}]""")
        val after = json("""[{"id":"c","v":4},{"id":"a","v":1},{"id":"d","v":5}]""")
        // A new stable ID is distinct from the removed stable ID; extensions must not transfer.
        val result = MdbxLosslessPatch.apply(source, before, after)
        assertEquals(json("""[{"id":"c","v":4,"extra":"c"},{"id":"a","v":1,"extra":"a"},{"id":"d","v":5}]"""), result)
    }
    @Test fun stableIdMustNotFallBackToMatchingLabel() {
        val source = json("""[{"id":"a","label":"same","extra":42}]""")
        val before = json("""[{"id":"a","label":"same"}]""")
        val after = json("""[{"id":"b","label":"same"}]""")
        assertEquals(after, MdbxLosslessPatch.apply(source, before, after))
    }
    @Test fun ambiguousRenameOrDuplicateRejectsWithoutDroppingExtensions() {
        val source = json("""[{"label":"a","value":"old","extra":1}]""")
        val before = json("""[{"label":"a","value":"old"}]""")
        assertThrows(IllegalArgumentException::class.java) {
            MdbxLosslessPatch.apply(source, before, json("""[{"label":"b","value":"new"}]"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            MdbxLosslessPatch.apply(json("""[{"label":"a","extra":1},{"label":"a","extra":2}]"""),
                json("""[{"label":"a"},{"label":"a"}]"""), json("""[{"label":"a","value":"edited"}]"""))
        }
    }
    @Test fun noChangeReturnsOriginalIncludingUnexposedArrayData() {
        val source = json("""[{"label":"a","extra":1},{"label":"a","extra":2}]""")
        val before = json("""[{"label":"a"},{"label":"a"}]""")
        assertSame(source, MdbxLosslessPatch.apply(source, before, before))
    }
}

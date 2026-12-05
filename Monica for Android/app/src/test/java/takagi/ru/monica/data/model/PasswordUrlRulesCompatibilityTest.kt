package takagi.ru.monica.data.model

import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.data.CustomFieldDraft

class PasswordUrlRulesCompatibilityTest {
    private val rules = listOf(PasswordUrlRules.Rule("https://login.example.invalid/Case", PasswordUrlRules.Mode.HOST))
    private fun field(value: String = PasswordUrlRules.encode(rules, native = true), protected: Boolean = false) =
        CustomFieldDraft(title = PasswordUrlRules.FIELD, value = value, isProtected = protected)

    @Test fun identicalCopiesAreReadableWithoutDroppingRules() {
        val first = field()
        assertEquals(rules, PasswordUrlRules.read(listOf(first, first.copy(id = 9, isProtected = true))))
    }

    @Test fun whitespaceAndObjectKeyOrderDoNotMakeIdenticalCopiesConflict() {
        val reordered = """{ "urls": [{"mode":"HOST", "url":"https://login.example.invalid/Case"}], "native":true, "version":1 }"""
        assertEquals(rules, PasswordUrlRules.read(listOf(field(), field(reordered))))
    }

    @Test fun savingIdenticalCopiesRetainsProtectionAndOrdinaryDuplicateFields() {
        val ordinary = CustomFieldDraft(title = "Ordinary", value = "keep", isProtected = true)
        val originals = listOf(ordinary, field(), ordinary.copy(id = 11), field(protected = true))
        val saved = PasswordUrlRules.put(originals, rules, native = true)
        assertEquals(listOf(ordinary, ordinary.copy(id = 11)), saved.filter { it.title != PasswordUrlRules.FIELD })
        assertTrue(saved.single { it.title == PasswordUrlRules.FIELD }.isProtected)
        assertEquals(rules, PasswordUrlRules.read(saved))
    }

    @Test fun conflictingMalformedFutureOrNativeDisagreementStillRejectsSaving() {
        val variants = listOf(
            PasswordUrlRules.encode(rules.map { it.copy(mode = PasswordUrlRules.Mode.NEVER) }, true),
            PasswordUrlRules.encode(rules, false),
            "not-json",
            """{"version":2,"urls":[]}""",
            """{"version":1,"native":true,"urls":[],"future":7}"""
        )
        for (other in variants) {
            val fields = listOf(field(), field(other))
            assertNull(PasswordUrlRules.read(fields))
            assertThrows(IllegalArgumentException::class.java) { PasswordUrlRules.put(fields, rules) }
            assertEquals(other, fields.last().value)
        }
    }
}

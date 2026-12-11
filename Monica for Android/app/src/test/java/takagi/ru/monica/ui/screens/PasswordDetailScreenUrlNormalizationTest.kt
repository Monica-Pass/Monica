package takagi.ru.monica.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.model.PasswordUrlRules
import takagi.ru.monica.data.model.PasswordUrlRules.Mode
import takagi.ru.monica.data.model.PasswordUrlRules.Rule

class PasswordDetailScreenUrlNormalizationTest {
    private val first = "https://first.invalid"
    private val second = "https://second.invalid"
    private fun targets(flat: String, vararg fields: CustomField) =
        detailWebsites(detailWebsiteRules(flat, fields.toList())).map { it.browserUrl }
    private fun metadata(vararg rows: Rule) = CustomField(entryId = 1, title = PasswordUrlRules.FIELD,
        value = PasswordUrlRules.encode(rows.toList(), native = true))

    @Test fun legacyCommaListsAndBareHostsStillWork() {
        for (separator in listOf(",", "，", ", ", "， ")) {
            assertEquals(listOf(first, second), targets("first.invalid${separator}$first${separator}second.invalid"))
        }
        assertEquals(emptyList<String>(), targets("   ， , \r\n "))
        assertEquals(listOf("http://localhost:8080", "https://local.invalid:8081/p"),
            targets("http://localhost:8080, local.invalid:8081/p"))
    }

    @Test fun importedLineBreaksAndMixedLegacyListsProduceSeparateTargets() {
        for (newline in listOf("\n", "\r\n", "\r")) {
            assertEquals(listOf("$first/login", second, "https://third.invalid"),
                targets(" $first/login${newline}${newline}$second，third.invalid "))
        }
        assertEquals(listOf("$first/login", second), targets("$first/login,$second"))
    }

    @Test fun punctuationInAPathQueryOrFragmentIsPartOfTheSelectedUrl() {
        for (url in listOf("$first/name,last", "$first/a，b", "$first/?columns=a,b;c",
            "$first/#a,b", "$first/?redirect=$second/a,$first/b", "$first/a%2Cb")) {
            assertEquals(listOf(url, second), targets("$url, $second"))
        }
    }

    @Test fun orderedStructuredRowsWinAndAreNeverSplit() {
        val commaUrl = "$second/path,$first/login?columns=a,b"
        val rows = listOf(Rule(commaUrl, Mode.EXACT), Rule(first, Mode.HOST))
        val field = metadata(*rows.toTypedArray())
        assertEquals(rows, detailWebsiteRules("stale.invalid", listOf(field, field)))
        assertEquals(listOf(commaUrl, first), targets("stale.invalid", field))
        assertEquals(emptyList<String>(), targets("stale.invalid", metadata()))
    }

    @Test fun unknownConflictingAndProtectedMetadataDoNotSupplyLinks() {
        val field = metadata(Rule(second))
        for (fields in listOf(listOf(field.copy(value = "unknown")), listOf(field, metadata(Rule(first))),
            listOf(field.copy(isProtected = true)), listOf(field, field.copy(isProtected = true)))) {
            assertEquals(listOf(first), targets(first, *fields.toTypedArray()))
        }
    }

    @Test fun nonWebAndRegexRulesAreReadableWithoutABrowserAction() {
        val rules = listOf(Rule(first, Mode.REGEX), Rule("androidapp://org.example"),
            Rule("intent://example/#Intent;end"), Rule("mailto:name@example.invalid"),
            Rule("$first\n$second"), Rule("file:///example"), Rule("//first.invalid"))
        val rows = detailWebsites(rules)
        assertEquals(rules.map { it.url }, rows.map { it.label })
        rows.forEach { assertNull(it.browserUrl) }
        assertEquals(listOf("https://例子.invalid/资料?ids=a,b"), targets("例子.invalid/资料?ids=a,b"))
    }
}

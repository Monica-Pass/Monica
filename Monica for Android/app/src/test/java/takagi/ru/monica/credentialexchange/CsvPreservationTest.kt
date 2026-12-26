package takagi.ru.monica.credentialexchange

import java.io.StringReader
import java.io.StringWriter
import java.nio.charset.CharacterCodingException
import takagi.ru.monica.util.CsvRecordStream
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.util.CsvPasswordData
import takagi.ru.monica.util.CsvRecords

class CsvPreservationTest {
    @Test fun byteStreamRejectsMalformedOrTruncatedUtf8AndPreservesLiteralReplacementCharacter() {
        val prefix = "site," + "a".repeat(32762)
        val valid = prefix + "🔑\uFFFD"
        CsvRecordStream(CsvRecords.utf8Reader(valid.byteInputStream())).use {
            assertEquals(valid, it.read())
            assertNull(it.read())
        }
        for (suffix in listOf(byteArrayOf(0xc3.toByte(), 0x28), byteArrayOf(0xe2.toByte(), 0x82.toByte()))) {
            val input = (prefix.toByteArray() + suffix).inputStream()
            assertThrows(CharacterCodingException::class.java) {
                CsvRecordStream(CsvRecords.utf8Reader(input)).use { it.read() }
            }
        }
    }

    @Test fun legacyBackupAllowsPaddingOnlyOutsideQuotedFields() {
        val record = " \t\"Site\" ,  u  ,\"  p,\"\"w\"\"  \" \t,  ,\"a\r\nb\" "
        assertEquals(listOf("Site", "  u  ", "  p,\"w\"  ", "  ", "a\r\nb"),
            CsvRecords.fields(record, allowQuotePadding = true))
        assertThrows(IllegalArgumentException::class.java) { CsvRecords.fields(record) }
        for (invalid in listOf("\"p\" junk", "p \"word\"", "\"p\" \"word\"", "\"p\"\r")) {
            assertThrows(IllegalArgumentException::class.java) {
                CsvRecords.fields(invalid, allowQuotePadding = true)
            }
        }
    }

    @Test fun streamedRowsMatchOriginalAcrossCrLfQuoteAndSurrogateBoundaries() {
        val prefix = "x".repeat(32767)
        val data = listOf(prefix + "\r\n\n\rA\rB", prefix + "🔑,end", "\"" + prefix.drop(1) + "\"\"a\r\nb\"\n,",
            "\r\n\r\r\nend,", "", "a,\"b\n\nc\",d\r\n")
        for (text in data) {
            val control = StringReader(text).buffered()
            CsvRecordStream(StringReader(text).buffered()).use { input ->
                do {
                    val expected = CsvRecords.read(control)
                    assertEquals(expected, input.read())
                } while (expected != null)
            }
        }
    }

    @Test fun streamedWriterPreservesBareCrQuotesWhitespaceAndEmptyFields() {
        val fields = arrayOf("plain", "\r", "embedded\rline", "a\nb", "  ", "\"a,b\"", "", "")
        val output = StringWriter()
        output.buffered().use { CsvRecords.writeRow(it, *fields) }
        CsvRecordStream(StringReader(output.toString()).buffered()).use {
            assertEquals(fields.toList(), CsvRecords.fields(it.read()!!))
            assertNull(it.read())
        }
    }

    @Test fun streamRejectsUnfinishedQuotesAndOversizeRecords() {
        for (text in listOf("\"broken\r\n", "x".repeat(CsvRecords.MAX_RECORD_CHARS + 1))) {
            assertThrows(IllegalArgumentException::class.java) {
                CsvRecordStream(StringReader(text).buffered()).use { it.read() }
            }
        }
        val limit = "x".repeat(CsvRecords.MAX_RECORD_CHARS)
        CsvRecordStream(StringReader(limit + "\r\n").buffered()).use {
            assertEquals(limit, it.read())
            assertNull(it.read())
        }
    }

    @Test fun csvAndIntermediateFormatPreserveSpacesDelimitersUnicodeAndBothLineEndings() {
        val expected = listOf("  Alice;admin:1  ", " ;password:x,\"Y\"\r\n行二\n🔑  ", "https://example.com/a;b?q=x:y", "")
        val csv = expected.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" } + "\r\nnext,row\r\n"
        val input = StringReader(csv).buffered()
        val actual = CsvRecords.fields(CsvRecords.read(input)!!)
        assertEquals(expected, actual)
        assertEquals(listOf("next", "row"), CsvRecords.fields(CsvRecords.read(input)!!))
        assertNull(CsvRecords.read(input))
        val fields = CsvPasswordData.decode(CsvPasswordData.encode(actual[0], actual[1], actual[2]))
        assertEquals(expected[0], fields["username"])
        assertEquals(expected[1], fields["password"])
        assertEquals(expected[2], fields["website"])
    }

    @Test fun whitespaceOnlyPasswordAndTrailingEmptyFieldsAreKept() {
        assertEquals(listOf("a", "  ", "", ""), CsvRecords.fields("a,  ,,"))
        assertEquals("  ", CsvPasswordData.decode(CsvPasswordData.encode("", "  ", ""))["password"])
    }

    @Test fun brokenQuoteNeverBecomesAChangedPassword() {
        assertTrue(runCatching { CsvRecords.read(StringReader("a,\"broken\r\npassword").buffered()) }.isFailure)
        assertTrue(runCatching { CsvRecords.fields("a,\"password\"junk") }.isFailure)
        assertTrue(runCatching { CsvRecords.fields("a,pass\"word") }.isFailure)
    }

    @Test fun legacyMonicaFieldsKeepColonInUrlAndPassword() {
        val parsed = CsvPasswordData.decode("username: Alice ;password: secret:with:colon ;website:https://example.com")
        assertEquals(" Alice ", parsed["username"])
        assertEquals(" secret:with:colon ", parsed["password"])
        assertEquals("https://example.com", parsed["website"])
    }

    @Test fun malformedStructuredCredentialIsNotSilentlyTreatedAsLegacy() {
        assertTrue(runCatching { CsvPasswordData.decode("{\"password\":[]}") }.isFailure)
        assertTrue(runCatching { CsvPasswordData.decode("{\"password\":") }.isFailure)
    }
}

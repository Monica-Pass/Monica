package takagi.ru.monica.util

import takagi.ru.monica.localization.xmlTestStrings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.utils.LegacyMonicaCsvParseResult
import takagi.ru.monica.utils.LegacyMonicaSecureCsvRole
import takagi.ru.monica.utils.LegacyMonicaZipCsvRestoreParser
import java.io.File

class LegacyMonicaZipCsvRestoreParserTest {

    @Test
    fun cardsDocsCsvUsesDeterministicCardAndDocumentRestore() {
        val file = File.createTempFile("monica_cards_docs", ".csv")
        file.writeText(
            """
            ID,Type,Title,Data,Notes,IsFavorite,ImagePaths,CreatedAt,UpdatedAt,CategoryId
            1,NOTE,招商银行卡,"{""number"":""6222"",""expMonth"":""12"",""expYear"":""2030"",""code"":""123""}",,false,,1,1,
            2,NOTE,身份证,"{""issueDate"":""2020-01-01"",""issuingAuthority"":""公安局"",""firstName"":""Joy"",""lastName"":""Lin""}",,false,,1,1,
            """.trimIndent()
        )

        val result = LegacyMonicaZipCsvRestoreParser.parseSecureItems(
            file = file,
            role = LegacyMonicaSecureCsvRole.CARDS_DOCS_ONLY,
            strings = xmlTestStrings("en"),
        )

        assertEquals(listOf("BANK_CARD", "DOCUMENT"), result.items.map { it.itemType })
        assertTrue(result.failures.isEmpty())
        file.delete()
    }

    @Test
    fun notesCsvForcesItemsIntoNoteDomain() {
        val file = File.createTempFile("monica_notes", ".csv")
        file.writeText(
            """
            ID,Type,Title,Data,Notes,IsFavorite,ImagePaths,CreatedAt,UpdatedAt,CategoryId
            1,BANK_CARD,备忘,"{""content"":""hello""}",,false,,1,1,
            """.trimIndent()
        )

        val result = LegacyMonicaZipCsvRestoreParser.parseSecureItems(
            file = file,
            role = LegacyMonicaSecureCsvRole.NOTES_ONLY,
            strings = xmlTestStrings("en"),
        )

        assertEquals(1, result.items.size)
        assertEquals("NOTE", result.items.first().itemType)
        file.delete()
    }

    private fun parse(
        text: String,
        role: LegacyMonicaSecureCsvRole = LegacyMonicaSecureCsvRole.GENERIC_SECURE,
        suffix: ByteArray = byteArrayOf(),
    ): LegacyMonicaCsvParseResult {
        val file = File.createTempFile("legacy-secure", ".csv")
        return try {
            file.writeBytes(text.toByteArray() + suffix)
            LegacyMonicaZipCsvRestoreParser.parseSecureItems(file, role, xmlTestStrings("en"))
        } finally {
            file.delete()
        }
    }

    private val header = "ID,Type,Title,Data,Notes,IsFavorite,ImagePaths,CreatedAt,UpdatedAt"
    private val valid = "1,NOTE,First,text,,false,,1,1"

    @Test fun missingColumnsAreFailuresEvenWithOtherReadableRows() {
        for (role in LegacyMonicaSecureCsvRole.entries) {
            val row = valid.replace("NOTE", "BANK_CARD")
            val result = parse("$header\n$row\n2,NOTE,short\n$row", role)
            assertEquals(2, result.items.size)
            assertEquals(3, result.failures.single().record)
        }
    }

    @Test fun damagedRecordsCannotBeSilentlyRepaired() {
        for (bad in listOf(
            "2,NOTE,short",
            "2,NOTE,t,\"closed\"junk,,false,,1,1",
            "2,NOTE,t,text,,false,,1,1,\"unterminated",
            "2,NOTE,t,text,,false,,1,1,extra",
            "2,NOTE,t,text,,false,,1,broken",
            "2,UNKNOWN,t,{},,false,,1,1",
            ",,,,,,,,",
        )) {
            val result = parse("$header\n$valid\n$bad")
            assertEquals(listOf("First"), result.items.map { it.title })
            assertEquals(3, result.failures.single().record)
        }
        assertTrue(parse("$header,CategoryId\n$valid").failures.isNotEmpty())
        assertTrue(parse(header.replace("Notes", "Title") + "\n$valid").failures.isNotEmpty())
        assertTrue(parse("$valid\n2,NOTE,t,data,,false,,1,1", suffix = byteArrayOf(0xc3.toByte())).failures.isNotEmpty())
        assertTrue(parse("").failures.isNotEmpty())
    }

    @Test fun preservesOlderHeadersQuotedWhitespaceNewlinesAndEscapedQuotes() {
        val extra = ",CategoryId,KeePassDatabaseId,KeePassGroupPath,BitwardenVaultId,BitwardenFolderId"
        val row = "1,NOTE, \" First \" ,\"one,\"\"two\"\"\r\nthree\",\" note \",true,,1,2,7,8,Folder,9,abc"
        val result = parse("\uFEFF$header$extra\r\n$row\r\n")
        assertTrue(result.failures.isEmpty())
        val item = result.items.single()
        assertEquals(" First ", item.title)
        assertEquals("one,\"two\"\r\nthree", item.itemData)
        assertEquals(" note ", item.notes)
        assertEquals(7L, item.categoryId)
        assertEquals("First", parse(valid).items.single().title)
    }
}

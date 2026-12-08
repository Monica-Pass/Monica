package takagi.ru.monica.ui.password

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.domain.entrymapping.EntryFieldMappingRegistry
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.FieldOutcome
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport
import takagi.ru.monica.domain.entrymapping.Protection
import takagi.ru.monica.domain.entrymapping.VaultWriteMapping
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.ui.collectEntryMappingDegradationReport

/**
 * U7/R5 措辞约束与门摘要结构：降级呈现只能引用语义名称、字段名与条目标识，
 * 结构上不得携带字段值、密文或密钥材料；门形态为"计数优先 + 封顶条目标识列表"。
 */
class MappingDegradationSummaryTest {

    /** 值哨兵：夹具字段值若泄漏进摘要即测试失败（R5）。 */
    private companion object {
        const val SENTINEL_USERNAME = "SENTINEL-USERNAME-VALUE"
        const val SENTINEL_PASSWORD = "SENTINEL-PASSWORD-VALUE"
        const val SENTINEL_NOTES = "SENTINEL-NOTES-VALUE"
        const val SENTINEL_WEBSITE = "https://sentinel.example/secret-path"
        const val SENTINEL_FIELD_TITLE = "SENTINEL-FIELD-TITLE"
        const val SENTINEL_FIELD_VALUE = "SENTINEL-FIELD-VALUE"

        val localeDirectories = listOf(
            "values",
            "values-ar",
            "values-b+lzh",
            "values-b+zh+Hant",
            "values-b+zh+Hant+TW",
            "values-de",
            "values-es",
            "values-fr",
            "values-in",
            "values-it",
            "values-ja",
            "values-ko",
            "values-pl",
            "values-pt",
            "values-pt-rBR",
            "values-ru",
            "values-tr",
            "values-vi",
            "values-zh",
            "values-zh-rCN",
            "values-zh-rNY",
            "values-zh-rXB",
        )
    }

    /** 合成映射：自定义字段与历史走 Notice（其余角色全部进通道），注册于合成目标。 */
    private object NoticeTarget : VaultWriteTarget

    private val noticeMapping = object : VaultWriteMapping {
        override val target = NoticeTarget
        override val declarations = EntryFieldRole.entries.associateWith { role ->
            when (role) {
                EntryFieldRole.PASSWORD_HISTORY,
                EntryFieldRole.ICON,
                EntryFieldRole.CUSTOM_FIELD -> FieldOutcome.Notice

                else -> FieldOutcome.Channel("synthetic:$role", Protection.PLAINTEXT)
            }
        }
    }

    private val registry = EntryFieldMappingRegistry(listOf(noticeMapping))

    private fun sentinelEntry(
        id: Long,
        title: String,
        withCustomIcon: Boolean = true,
    ) = PasswordEntry(
        id = id,
        title = title,
        username = SENTINEL_USERNAME,
        password = SENTINEL_PASSWORD,
        website = SENTINEL_WEBSITE,
        notes = SENTINEL_NOTES,
        customIconType = if (withCustomIcon) "UPLOADED" else "NONE",
    )

    private fun reportOf(
        entries: List<PasswordEntry>,
        customFields: Map<Long, List<CustomField>> = emptyMap(),
        history: Map<Long, List<PasswordHistoryEntry>> = emptyMap(),
    ): MappingDegradationReport = collectEntryMappingDegradationReport(
        registry = registry,
        writeTarget = NoticeTarget,
        sources = entries,
        customFieldsBySource = customFields,
        historyBySource = history,
    )

    @Test
    fun `summary carries semantic names and entry identifiers but never field values`() {
        val entry = sentinelEntry(1L, "Bank portal entry")
        val report = reportOf(
            entries = listOf(entry),
            customFields = mapOf(
                1L to listOf(
                    CustomField(entryId = 1L, title = SENTINEL_FIELD_TITLE, value = SENTINEL_FIELD_VALUE),
                ),
            ),
            history = mapOf(
                1L to listOf(
                    PasswordHistoryEntry(entryId = 1L, password = SENTINEL_PASSWORD),
                    PasswordHistoryEntry(entryId = 1L, password = SENTINEL_PASSWORD),
                ),
            ),
        )
        assertFalse("fixture must actually produce degradations", report.isEmpty)

        val summary = buildMappingDegradationSummary(report)

        // 条目标识（标题）允许出现。
        assertTrue(
            summary.freeTextContent.contains("Bank portal entry"),
        )
        // 任何字段值/密文哨兵不得出现（R5）。
        listOf(
            SENTINEL_USERNAME,
            SENTINEL_PASSWORD,
            SENTINEL_NOTES,
            SENTINEL_WEBSITE,
            SENTINEL_FIELD_TITLE,
            SENTINEL_FIELD_VALUE,
        ).forEach { sentinel ->
            assertFalse(
                "summary must not carry field value: $sentinel",
                summary.freeTextContent.any { it.contains(sentinel) },
            )
        }
        // 计数行只含数量与语义名称资源，无自由文本。
        summary.roleCounts.forEach { roleCount ->
            assertTrue(roleCount.count > 0)
            assertNotEquals(0, roleCount.roleTitleRes)
        }
    }

    @Test
    fun `summary counts come first ordered by descending count`() {
        val entries = listOf(
            sentinelEntry(1L, "history-a", withCustomIcon = false),
            sentinelEntry(2L, "history-b", withCustomIcon = false),
            sentinelEntry(3L, "icon-a"),
        )
        val report = reportOf(
            entries = entries,
            history = mapOf(
                1L to listOf(PasswordHistoryEntry(entryId = 1L, password = "")),
                2L to listOf(PasswordHistoryEntry(entryId = 2L, password = "")),
            ),
        )

        val summary = buildMappingDegradationSummary(report)

        assertEquals(3, summary.roleCounts.sumOf { it.count })
        assertEquals("计数优先：最多的降级类型排在首位", 2, summary.roleCounts.first().count)
        assertEquals(
            entryFieldRoleTitleRes(EntryFieldRole.PASSWORD_HISTORY),
            summary.roleCounts.first().roleTitleRes,
        )
        assertTrue(summary.roleCounts[0].count >= summary.roleCounts[1].count)
    }

    @Test
    fun `entry detail list is capped with an overflow count`() {
        val entries = (1L..12L).map { index -> sentinelEntry(index, "entry-$index") }
        val report = reportOf(entries = entries)

        val summary = buildMappingDegradationSummary(report, entryLineCap = 8)

        assertEquals(8, summary.entryLines.size)
        assertEquals(4, summary.overflowCount)
        assertEquals(12, summary.degradedEntryCount)
        // 封顶内条目按标识保留原始顺序。
        assertEquals("entry-1", summary.entryLines.first().entryTitle)
        assertEquals("entry-8", summary.entryLines.last().entryTitle)
    }

    @Test
    fun `empty report yields an empty summary without entries`() {
        val summary = buildMappingDegradationSummary(MappingDegradationReport.EMPTY)
        assertTrue(summary.entryLines.isEmpty())
        assertEquals(0, summary.degradedEntryCount)
        assertEquals(0, summary.overflowCount)
    }

    @Test
    fun `every entry line pairs an identifier with a semantic role resource`() {
        val entry = sentinelEntry(1L, "Icon carrier")
        val report = reportOf(entries = listOf(entry))
        val summary = buildMappingDegradationSummary(report)

        assertEquals(1, summary.entryLines.size)
        val line = summary.entryLines.single()
        assertEquals("Icon carrier", line.entryTitle)
        assertEquals(entryFieldRoleTitleRes(EntryFieldRole.ICON), line.roleTitleRes)
    }

    @Test
    fun `new entry mapping strings exist in all twenty two values directories`() {
        val base = entryMappingStrings("values")
        assertTrue("base strings_entry_mapping.xml must exist", base.isNotEmpty())
        val expectedKeys = base.keys
        assertTrue("base must declare the gate strings", expectedKeys.contains("entry_mapping_degradation_dialog_title"))

        localeDirectories.forEach { directory ->
            val localized = entryMappingStrings(directory)
            assertEquals(
                "$directory/strings_entry_mapping.xml key set must match base",
                expectedKeys,
                localized.keys,
            )
            base.forEach { (name, sourceText) ->
                val localizedText = localized.getValue(name)
                assertTrue("$directory/$name must not be blank", localizedText.isNotBlank())
                assertEquals(
                    "$directory/$name format args must match base",
                    formatTokens(sourceText),
                    formatTokens(localizedText),
                )
            }
        }
    }

    @Test
    fun `count strings are plurals with every category populated in all twenty two values directories`() {
        val countStringNames = setOf(
            "entry_mapping_degradation_dialog_message",
            "entry_mapping_degradation_dialog_overflow",
            "entry_mapping_copy_degradation_summary",
            "entry_mapping_move_partial_source_outcome",
        )
        val base = entryMappingPlurals("values")
        assertEquals("base must declare the four count strings as plurals", countStringNames, base.keys)
        val baseMessage = base.getValue("entry_mapping_degradation_dialog_message")
        assertEquals("English needs singular, plural and many forms", setOf("one", "other", "many"), baseMessage.keys)
        assertTrue(
            "English singular must differ from plural (no \"1 entries\")",
            baseMessage.getValue("one") != baseMessage.getValue("other"),
        )

        localeDirectories.forEach { directory ->
            val localized = entryMappingPlurals(directory)
            assertEquals(
                "$directory/strings_entry_mapping.xml plurals key set must match base",
                base.keys,
                localized.keys,
            )
            localized.forEach { (name, items) ->
                assertTrue("$directory/$name must include other", items.containsKey("other"))
                items.forEach { (quantity, text) ->
                    assertTrue("$directory/$name/$quantity must not be blank", text.isNotBlank())
                    assertEquals(
                        "$directory/$name/$quantity format args",
                        if (name == "entry_mapping_move_partial_source_outcome") {
                            listOf("%1\$d", "%2\$d", "%3\$d")
                        } else {
                            listOf("%1\$d")
                        },
                        formatTokens(text),
                    )
                }
            }
        }
    }

    private fun entryMappingPlurals(directory: String): Map<String, Map<String, String>> {
        val file = resDirectory().resolve(directory).resolve("strings_entry_mapping.xml")
        assertTrue("Missing $directory/strings_entry_mapping.xml", file.isFile)
        val parser = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        val result = linkedMapOf<String, Map<String, String>>()
        val children = parser.parse(file).documentElement.childNodes
        for (index in 0 until children.length) {
            val element = children.item(index) as? Element ?: continue
            if (element.tagName != "plurals") continue
            val name = element.getAttribute("name")
            assertFalse("Duplicate $directory/$name", result.containsKey(name))
            val items = element.getElementsByTagName("item")
            val parts = linkedMapOf<String, String>()
            for (itemIndex in 0 until items.length) {
                val item = items.item(itemIndex) as Element
                val quantity = item.getAttribute("quantity")
                assertFalse("Duplicate $directory/$name/$quantity", parts.containsKey(quantity))
                parts[quantity] = item.textContent
            }
            result[name] = parts
        }
        return result
    }

    private fun entryMappingStrings(directory: String): Map<String, String> {
        val file = resDirectory().resolve(directory).resolve("strings_entry_mapping.xml")
        assertTrue("Missing $directory/strings_entry_mapping.xml", file.isFile)
        val parser = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        val result = linkedMapOf<String, String>()
        val children = parser.parse(file).documentElement.childNodes
        for (index in 0 until children.length) {
            val element = children.item(index) as? Element ?: continue
            if (element.tagName != "string") continue
            val name = element.getAttribute("name")
            assertFalse("Duplicate $directory/$name", result.containsKey(name))
            result[name] = element.textContent
        }
        return result
    }

    private fun resDirectory(): File {
        return generateSequence(File(System.getProperty("user.dir") ?: ".").canonicalFile) {
            it.parentFile
        }.map { File(it, "app/src/main/res") }.first { it.isDirectory }
    }

    private fun formatTokens(text: String): List<String> {
        return Regex("""%(?:\d+\$)?[sd]""").findAll(text).map { it.value }.sorted().toList()
    }
}

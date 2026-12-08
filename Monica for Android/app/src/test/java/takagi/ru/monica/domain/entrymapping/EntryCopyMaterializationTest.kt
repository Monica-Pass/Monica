package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.CustomField
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.repository.MdbxWriteMapping
import takagi.ru.monica.ui.collectEntryMappingDegradationReport

/**
 * U6 复制降级报告收集（纯函数）的物化语义：条目携带自定义字段行 + 历史行 + WIFI +
 * 图标复制到 MDBX 时，历史/图标走 Notice（进报告），自定义字段/WIFI 走通道（不进报告）；
 * DD 结局不进报告；出现集合为空时报告为空。记录只含 id/标题/角色/目标，不含值（R5）。
 */
class EntryCopyMaterializationTest {

    private val registry = EntryFieldMappingRegistry(
        listOf(MdbxWriteMapping, MonicaLocalWriteMapping)
    )

    private fun entryWithSideTables(id: Long, title: String) = PasswordEntry(
        id = id,
        title = title,
        website = "https://example.invalid",
        username = "user",
        password = "enc-cipher",
        wifiMetadata = """{"ssid":"home"}""",
        customIconType = "UPLOADED",
    )

    @Test
    fun `mdbx copy of entry with side tables reports history and icon as notice only`() {
        val entry = entryWithSideTables(id = 5L, title = "Web")
        val report = collectEntryMappingDegradationReport(
            registry = registry,
            writeTarget = MdbxTarget,
            sources = listOf(entry),
            customFieldsBySource = mapOf(
                5L to listOf(
                    CustomField(entryId = 5L, title = "pin", value = "1234", isProtected = true, sortOrder = 0),
                    CustomField(entryId = 5L, title = "", value = "", sortOrder = 1),
                )
            ),
            historyBySource = mapOf(
                5L to listOf(PasswordHistoryEntry(entryId = 5L, password = "old-enc"))
            ),
        )

        // MDBX 声明：PASSWORD_HISTORY 与 ICON 为 Notice（进报告）；
        // CUSTOM_FIELD（custom_fields 载荷键）与 WIFI_METADATA（wifi_metadata）为通道（不进报告）。
        // 记录顺序跟随角色出现集合的插入序（模型列序在前，侧表角色在后）。
        assertEquals(
            listOf(EntryFieldRole.ICON, EntryFieldRole.PASSWORD_HISTORY),
            report.degradations.map { it.role },
        )
        assertFalse(report.isEmpty)
        // 记录结构（R5）：只含条目 id/标题、角色与目标，不含任何字段值。
        assertEquals(
            listOf(
                MappingDegradation(5L, "Web", EntryFieldRole.ICON, MdbxTarget),
                MappingDegradation(5L, "Web", EntryFieldRole.PASSWORD_HISTORY, MdbxTarget),
            ),
            report.degradations,
        )
    }

    @Test
    fun `declared drop outcomes never enter the report`() {
        val entry = entryWithSideTables(id = 6L, title = "Local")
        // Monica 本地映射：ENTRY_UUID（新建标识为复制固有语义）为 DeclaredDrop；
        // modelRoles 恒含 ENTRY_UUID，但报告不得收录 DD（KTD-1 收录准则）。
        val report = collectEntryMappingDegradationReport(
            registry = registry,
            writeTarget = MonicaLocalTarget,
            sources = listOf(entry),
            customFieldsBySource = emptyMap(),
            historyBySource = mapOf(6L to listOf(PasswordHistoryEntry(entryId = 6L, password = "old-enc"))),
        )
        assertEquals(listOf<EntryFieldRole>(), report.degradations.map { it.role })
        assertTrue(report.isEmpty)
    }

    @Test
    fun `source-only history notice augments a channel target without duplicates`() {
        val entry = entryWithSideTables(id = 7L, title = "Native history")
        val history = mapOf(7L to listOf(PasswordHistoryEntry(entryId = 7L, password = "old-enc")))
        val localReport = collectEntryMappingDegradationReport(
            registry = registry,
            writeTarget = MonicaLocalTarget,
            sources = listOf(entry),
            customFieldsBySource = emptyMap(),
            historyBySource = history,
            additionalNoticeRolesByEntry = mapOf(7L to setOf(EntryFieldRole.PASSWORD_HISTORY)),
        )
        assertEquals(
            listOf(MappingDegradation(7L, "Native history", EntryFieldRole.PASSWORD_HISTORY, MonicaLocalTarget)),
            localReport.degradations,
        )

        val mdbxReport = collectEntryMappingDegradationReport(
            registry = registry,
            writeTarget = MdbxTarget,
            sources = listOf(entry),
            customFieldsBySource = emptyMap(),
            historyBySource = history,
            additionalNoticeRolesByEntry = mapOf(7L to setOf(EntryFieldRole.PASSWORD_HISTORY)),
        )
        assertEquals(1, mdbxReport.degradations.count { it.role == EntryFieldRole.PASSWORD_HISTORY })
    }

    @Test
    fun `empty side table presence yields empty report`() {
        val entry = PasswordEntry(id = 9L, title = "", website = "", username = "", password = "")
        // 出现集合仅剩恒定角色（SORT_ORDER/CATEGORY/ENTRY_UUID）——MDBX 皆为通道、
        // Monica 本地 ENTRY_UUID 为 DD，均不进报告；侧表出现集合为空。
        listOf(MdbxTarget, MonicaLocalTarget).forEach { target ->
            val report = collectEntryMappingDegradationReport(
                registry = registry,
                writeTarget = target,
                sources = listOf(entry),
                customFieldsBySource = mapOf(9L to emptyList()),
                historyBySource = mapOf(9L to emptyList()),
            )
            assertTrue("目标 $target 在空出现集合下报告必须为空", report.isEmpty)
        }
    }
}

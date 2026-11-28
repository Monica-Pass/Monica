package takagi.ru.monica.keepass

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * U3/AE1 守护：批量写入 KDBX 的自定义字段解析必须 id 键优先、位置通道兜底——
 * 复制副本 id 归零时多字段批量仍可逐条区分（不得回退整批丢弃）。
 */
class KeePassBatchFieldPositionGuardTest {

    private val serviceSource: String = sequenceOf(
        File("app/src/main/java/takagi/ru/monica/utils/KeePassKdbxService.kt"),
        File("src/main/java/takagi/ru/monica/utils/KeePassKdbxService.kt"),
    ).firstOrNull { it.isFile }?.readText()?.replace("\r\n", "\n")
        ?: error("KeePassKdbxService.kt 定位失败")

    @Test
    fun `batch writer resolves custom fields with id-key precedence and positional fallback`() {
        val anchor = serviceSource.indexOf("val customFields = customFieldsByEntryId[entry.id].orEmpty()")
        assertTrue("批量写入缺少自定义字段解析点", anchor >= 0)
        val window = serviceSource.substring(anchor, minOf(anchor + 400, serviceSource.length))
        assertTrue("必须保留 id 键优先语义", window.contains("customFieldsByEntryId[entry.id]"))
        assertTrue("必须保留位置对齐兜底通道", window.contains("customFieldsByPosition?.getOrNull(index)"))
        assertTrue("解析必须逐条目索引化（forEachIndexed）", serviceSource.contains("entries.forEachIndexed { index, entry ->"))
    }
}

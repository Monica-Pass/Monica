package takagi.ru.monica.keepass

import org.junit.Assert.assertFalse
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

    private val viewModelSource: String = sequenceOf(
        File("app/src/main/java/takagi/ru/monica/viewmodel/LocalKeePassViewModel.kt"),
        File("src/main/java/takagi/ru/monica/viewmodel/LocalKeePassViewModel.kt"),
    ).firstOrNull { it.isFile }?.readText()?.replace("\r\n", "\n")
        ?: error("LocalKeePassViewModel.kt 定位失败")

    private val targetLoaderSource: String = viewModelSource
        .substringAfter("private suspend fun loadPasswordCustomFieldsForTargets(")
        .substringBefore("private suspend fun copyPasswordAttachmentsToKdbx(")

    @Test
    fun `batch writer resolves custom fields with id-key precedence and positional fallback`() {
        val anchor = serviceSource.indexOf("val customFields = customFieldsByEntryId[entry.id].orEmpty()")
        assertTrue("批量写入缺少自定义字段解析点", anchor >= 0)
        val window = serviceSource.substring(anchor, minOf(anchor + 400, serviceSource.length))
        assertTrue("必须保留 id 键优先语义", window.contains("customFieldsByEntryId[entry.id]"))
        assertTrue("必须保留位置对齐兜底通道", window.contains("customFieldsByPosition?.getOrNull(index)"))
        assertTrue("解析必须逐条目索引化（forEachIndexed）", serviceSource.contains("entries.forEachIndexed { index, entry ->"))
    }

    @Test
    fun `target loader rejects size mismatch instead of silently dropping fields`() {
        assertTrue(
            "源/目标尺寸不匹配必须 fail fast",
            targetLoaderSource.contains("require(sources.size == targets.size)"),
        )
        assertFalse(
            "不得再把尺寸不匹配静默回退为空字段",
            targetLoaderSource.contains("if (sources.size != targets.size) return emptyMap()"),
        )
    }

    @Test
    fun `target loader rejects duplicate target ids before loading fields`() {
        assertTrue(
            "重复目标 id 必须显式 check",
            targetLoaderSource.contains("check(targetIds.add(target.id))"),
        )
        assertFalse(
            "不得再把重复目标 id 静默回退为空字段",
            targetLoaderSource.contains("if (fieldsByTargetId.containsKey(target.id)) return emptyMap()"),
        )
        assertTrue(
            "重复校验必须先于空字段早退，覆盖无字段条目",
            targetLoaderSource.indexOf("check(targetIds.add(target.id))") <
                targetLoaderSource.indexOf("if (sourceFields.isEmpty()) return emptyMap()"),
        )
    }

    @Test
    fun `target loader rekeys matching source target pairs one to one`() {
        assertTrue("必须按源/目标位置配对", targetLoaderSource.contains("sources.zip(targets).forEach"))
        assertTrue("必须使用源 id 装载字段", targetLoaderSource.contains("sourceFields[source.id]"))
        assertTrue("必须写到对应目标 id", targetLoaderSource.contains("fieldsByTargetId[target.id] = fields"))
    }
}

package takagi.ru.monica.keepass

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14/KTD-2 拼写守护：`keepass/KeePassWriteMapping.kt` 中出现的每个 KDBX 字段拼写字面量
 * 必须能在两个权威文件（[KeePassFieldRegistry] / [KeePassCompatibilityFieldNames]）中解析；
 * 非字段拼写的描述性通道键在本守护测试内显式登记——新增字面量要么落入权威集合，
 * 要么在此有意识地登记，不允许静默引入第二份手写拼写清单。
 *
 * 扫描实现取实用口径：正则抽取双引号字符串字面量（三个文件均不含三引号串与转义引号）。
 * 单测工作目录可能是仓库根（app/src/...）或模块目录（src/...），两者都探测。
 */
class KeePassWriteMappingSpellingGuardTest {

    private val keepassDir: File = sequenceOf(
        File("app/src/main/java/takagi/ru/monica/keepass"),
        File("src/main/java/takagi/ru/monica/keepass"),
    ).firstOrNull { it.isDirectory }
        ?: error("keepass 生产源码目录定位失败")

    /**
     * 描述性通道键与分隔符（非字段拼写）：通道键语义见 [KeePassWriteMapping] 的 KDoc，
     * 此处登记只允许"描述目标格式通道"的键，不允许出现字段拼写。
     */
    private val descriptiveChannelKeys = setOf(
        "KeePassTotpCodec otp fields",
        "user custom fields",
        "KDBX binaries",
        "target-scoped category",
        "KeePassCrossDatabaseTransfer.stablePasswordMoveUuid",
        "source-bound declaration",
        " + ",
    )

    @Test
    fun `mapping literals resolve against the two authority files`() {
        val mappingFile = File(keepassDir, "KeePassWriteMapping.kt")
        assertTrue("KeePassWriteMapping.kt 缺失", mappingFile.isFile)
        val authorityText = listOf("KeePassFieldRegistry.kt", "KeePassCompatibilityFieldNames.kt")
            .map { File(keepassDir, it) }
            .onEach { authority -> assertTrue("${authority.path} 缺失", authority.isFile) }
            .joinToString("\n") { it.readText() }
        val authoritySpellings = quotedLiterals(authorityText).toSet()

        val unknown = quotedLiterals(mappingFile.readText())
            .filterNot { it in authoritySpellings || it in descriptiveChannelKeys }
        assertTrue(
            "映射文件出现权威文件无法解析的字面量（R14 违规）:\n" + unknown.joinToString("\n"),
            unknown.isEmpty(),
        )
    }

    @Test
    fun `descriptive channel key registry stays in sync with the mapping file`() {
        val mappingLiterals = quotedLiterals(File(keepassDir, "KeePassWriteMapping.kt").readText())
        val stale = descriptiveChannelKeys.filterNot { it in mappingLiterals }
        assertTrue(
            "守护白名单含映射文件已不使用的登记项（请同步清理）:\n" + stale.joinToString("\n"),
            stale.isEmpty(),
        )
    }

    private fun quotedLiterals(text: String): List<String> =
        Regex("\"([^\"]*)\"").findAll(text).map { it.groupValues[1] }.toList()
}

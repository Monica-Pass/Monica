package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 词汇纯度守护（KTD-2）：`domain/entrymapping/` 生产源码不得出现任何
 * 格式专有拼写或格式包引用——各格式映射声明驻各自格式包，本包只承载公共模型词汇。
 *
 * 扫描仅覆盖生产源码集；测试源码中的映射测试文件合法包含格式拼写，不在范围。
 */
class DomainVocabularyPurityTest {

    // 单测工作目录可能是仓库根（app/src/...）或模块目录（src/...），两者都探测。
    private val productionDir: File = sequenceOf(
        File("app/src/main/java/takagi/ru/monica/domain/entrymapping"),
        File("src/main/java/takagi/ru/monica/domain/entrymapping"),
    ).firstOrNull { it.isDirectory }
        ?: error("domain/entrymapping 生产源码目录定位失败")

    private val forbiddenPatterns = listOf(
        // 格式包引用（domain 只依赖公共模型）
        "takagi.ru.monica.keepass",
        "takagi.ru.monica.repository",
        "takagi.ru.monica.bitwarden",
        "takagi.ru.monica.utils",
        // KDBX 字段拼写（KeePassCompatibilityFieldNames 家族）
        "MonicaPasskey", "MonicaWifiData", "MonicaSsh", "MonicaLocalId", "MonicaReplicaGroup",
        "MonicaCustomIcon", "SSO Provider", "MonicaLoginType", "\"Title\"", "\"UserName\"",
        // MDBX 载荷键
        "password_plain", "wifi_metadata", "sso_provider", "monica_password_encoding",
        "mdbx_folder_id", "monica_entry_id",
        // Bitwarden monica_* 键族
        "monica_",
    )

    @Test
    fun `production sources under domain entrymapping carry no format spellings`() {
        val violations = mutableListOf<String>()
        productionDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            forbiddenPatterns.forEach { pattern ->
                if (text.contains(pattern)) {
                    violations += "${file.name} 含格式拼写/引用: $pattern"
                }
            }
        }
        assertTrue(
            "domain/entrymapping 出现格式词汇（R14 纯度违规）:\n" + violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }
}

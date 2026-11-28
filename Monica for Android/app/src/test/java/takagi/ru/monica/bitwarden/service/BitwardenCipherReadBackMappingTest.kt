package takagi.ru.monica.bitwarden.service

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.CipherFieldApiData
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto

/**
 * U5（KTD-7）读回补键的契约测试：`cipherToPasswordEntry` 为 BitwardenSyncService 私有
 * 函数，服务构造依赖完整 Context/Room/Keystore，无法在 JVM 测试中实例化（见 U5 报告）。
 *
 * 本测试采取两层守护：
 * 1. 源码守护——直接断言 `cipherToPasswordEntry` 源码包含 WIFI/SSO 两键读回与 SSO
 *    loginType 分支的确切代码行（防漂移）。
 * 2. 行为镜像——按 `parsePasswordCustomFieldMap` 的解密-回退语义构建字段映射，再按
 *    `cipherToPasswordEntry` 的 monica_* 优先级行（含本轮新增两键与 SSO 分支）恢复
 *    条目投影，钉住恢复语义本身。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenCipherReadBackMappingTest {

    private val key = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { 13 }, ByteArray(32) { 14 })

    @After
    fun clearKey() {
        key.clear()
    }

    private fun enc(value: String) = BitwardenCrypto.encryptString(value, key)

    private fun field(name: String, value: String, type: Int = 0) =
        CipherFieldApiData(name = enc(name), value = enc(value), type = type)

    /** 镜像 BitwardenSyncService.parsePasswordCustomFieldMap（私有，R2 边界内不提取）。 */
    private fun parseCustomFieldMapMirror(
        fields: List<CipherFieldApiData>?
    ): Map<String, String> {
        if (fields.isNullOrEmpty()) return emptyMap()
        return buildMap {
            fields.forEach { field ->
                val name = decryptOrPlainMirror(field.name).orEmpty().trim()
                if (name.isBlank()) return@forEach
                put(name, decryptOrPlainMirror(field.value).orEmpty())
            }
        }
    }

    /** 与服务侧 decryptOrPlain 同口径：解密失败且形如密文串时丢弃，明文原样回退。 */
    private fun decryptOrPlainMirror(value: String?): String? {
        if (value.isNullOrBlank()) return null
        val decrypted = runCatching { BitwardenCrypto.decryptToString(value, key) }.getOrNull()
        if (decrypted != null) return decrypted
        if (CIPHER_STRING_PATTERN.matches(value)) return null
        return value
    }

    private val CIPHER_STRING_PATTERN =
        Regex("^[0-9]+\\.[A-Za-z0-9+/_=-]+\\|[A-Za-z0-9+/_=-]+(?:\\|[A-Za-z0-9+/_=-]+)?$")

    /**
     * 镜像 cipherToPasswordEntry 的 monica_* 消费优先级行（含 U5 新增 WIFI/SSO 读回）。
     * 与真实函数的一致性由本类的源码守护用例钉住。
     */
    private data class RestoredProjection(
        val appPackageName: String,
        val email: String,
        val wifiMetadata: String,
        val ssoProvider: String,
        val loginType: String
    )

    private fun restoreProjectionMirror(customFields: Map<String, String>): RestoredProjection {
        val sshKeyDataIsBlank = customFields["monica_ssh_public_key"].isNullOrBlank()
        return RestoredProjection(
            appPackageName = customFields["monica_app_package"]
                ?: customFields["appPackageName"]
                ?: "",
            email = customFields["monica_email"]
                ?: customFields["email"]
                ?: "",
            wifiMetadata = customFields["monica_wifi_data"] ?: "",
            ssoProvider = customFields["monica_sso_provider"] ?: "",
            loginType = when {
                customFields["monica_login_type"] == "SSO" -> "SSO"
                !sshKeyDataIsBlank -> "SSH_KEY"
                else -> "PASSWORD"
            }
        )
    }

    @Test
    fun `wifi field is restored into wifiMetadata`() {
        val restored = restoreProjectionMirror(
            parseCustomFieldMapMirror(listOf(field("monica_wifi_data", """{"ssid":"synthetic"}""")))
        )
        assertEquals("""{"ssid":"synthetic"}""", restored.wifiMetadata)
        assertEquals("PASSWORD", restored.loginType)
    }

    @Test
    fun `sso fields restore provider and login type`() {
        val restored = restoreProjectionMirror(
            parseCustomFieldMapMirror(
                listOf(
                    field("monica_login_type", "SSO"),
                    field("monica_sso_provider", "GOOGLE")
                )
            )
        )
        assertEquals("SSO", restored.loginType)
        assertEquals("GOOGLE", restored.ssoProvider)
    }

    @Test
    fun `missing sso and wifi keys restore empty defaults`() {
        val restored = restoreProjectionMirror(parseCustomFieldMapMirror(emptyList()))
        assertEquals("", restored.wifiMetadata)
        assertEquals("", restored.ssoProvider)
        assertEquals("PASSWORD", restored.loginType)
    }

    @Test
    fun `sso branch wins over ssh fallback and monica alias precedence holds`() {
        // monica_login_type=SSO 优先于 sshKeyData 启发式（monica_ssh_* 为非 SSH 分支兼容镜像时）。
        val sso = restoreProjectionMirror(
            parseCustomFieldMapMirror(
                listOf(
                    field("monica_login_type", "SSO"),
                    field("monica_sso_provider", "GOOGLE"),
                    field("monica_ssh_public_key", "ssh-ed25519 AAAA synthetic")
                )
            )
        )
        assertEquals("SSO", sso.loginType)

        // monica_* 别名优先于 legacy 别名（既有优先级保持）。
        val aliases = restoreProjectionMirror(
            parseCustomFieldMapMirror(
                listOf(
                    field("monica_email", "monica@example.test"),
                    field("email", "legacy@example.test"),
                    field("monica_app_package", "monica.pkg"),
                    field("appPackageName", "legacy.pkg")
                )
            )
        )
        assertEquals("monica@example.test", aliases.email)
        assertEquals("monica.pkg", aliases.appPackageName)
    }

    @Test
    fun `cipherToPasswordEntry source carries read-back keys and sso branch`() {
        val service = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/service/BitwardenSyncService.kt"
        )
        assertTrue(service.contains("wifiMetadata = customFields[\"monica_wifi_data\"] ?: \"\""))
        assertTrue(service.contains("ssoProvider = customFields[\"monica_sso_provider\"] ?: \"\""))
        assertTrue(service.contains("customFields[\"monica_login_type\"] == \"SSO\" -> \"SSO\""))
    }

    @Test
    fun `password request builders keep fido2 credentials empty`() {
        val service = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/service/BitwardenSyncService.kt"
        )
        assertEquals(
            "两个密码请求构建器均须显式传 fido2Credentials = emptyList()（DD，见 BitwardenWriteMapping）",
            2,
            Regex(Regex.escape("fido2Credentials = emptyList()")).findAll(service).count()
        )
    }

    private fun projectSource(relativePath: String): String = projectFile(relativePath).readText()

    private fun projectFile(relativePath: String): File {
        var directory = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (
            directory.parentFile != null &&
            !File(directory, "settings.gradle").exists() &&
            !File(directory, "settings.gradle.kts").exists()
        ) {
            directory = directory.parentFile!!.canonicalFile
        }
        return File(directory, relativePath)
    }
}

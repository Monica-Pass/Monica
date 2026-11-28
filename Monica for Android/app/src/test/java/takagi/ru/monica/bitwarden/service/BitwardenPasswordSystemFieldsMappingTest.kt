package takagi.ru.monica.bitwarden.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.LOGIN_TYPE_SSH_KEY
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.data.model.SshKeyDataCodec

/**
 * U5 提取后的 Bitwarden 密码条目系统字段纯构建函数对照测试（KTD-4/R12）：
 * 无需实例化 BitwardenSyncService，直接以条目夹具驱动顶层函数。
 *
 * 钉住的口径：
 * - SSH 早返回分支：monica_ssh_* 家族 + monica_login_type=SSH_KEY，私钥 TYPE_HIDDEN。
 * - 非 SSH 兼容分支：内容扩展家族 + monica_passkey_bindings + WIFI/SSO 通道 +
 *   type-1 兼容 SSH 家族（monica_ssh_private_key 对齐 TYPE_HIDDEN——R13 允许的
 *   保护位提升，本轮新预期行为）+ legacy address 镜像。
 */
class BitwardenPasswordSystemFieldsMappingTest {

    private val syntheticSshKeyData = SshKeyDataCodec.encode(
        SshKeyData(
            algorithm = "ED25519",
            keySize = 256,
            publicKeyOpenSsh = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5 synthetic",
            privateKeyOpenSsh = "-----BEGIN OPENSSH PRIVATE KEY----- synthetic -----END OPENSSH PRIVATE KEY-----",
            fingerprintSha256 = "SHA256:synthetic",
            comment = "synthetic",
            format = "OPENSSH"
        )
    )

    private fun fieldNamed(
        name: String,
        fields: List<PasswordPlainUploadField>
    ): PasswordPlainUploadField = fields.single { it.name == name }

    @Test
    fun `wifi entry emits monica_wifi_data as hidden field`() {
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = "WIFI",
            wifiMetadata = """{"ssid":"synthetic","password":"pw"}"""
        )

        val fields = buildPasswordSystemFields(entry)

        val wifi = fieldNamed("monica_wifi_data", fields)
        assertEquals("""{"ssid":"synthetic","password":"pw"}""", wifi.value)
        assertEquals(BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN, wifi.type)
    }

    @Test
    fun `blank wifi metadata emits no wifi field`() {
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = ""
        )

        val fields = buildPasswordSystemFields(entry)

        assertTrue(fields.none { it.name == "monica_wifi_data" })
    }

    @Test
    fun `sso entry emits login type and provider`() {
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = "SSO",
            ssoProvider = "GOOGLE"
        )

        val fields = buildPasswordSystemFields(entry)

        assertEquals("SSO", fieldNamed("monica_login_type", fields).value)
        assertEquals(
            BitwardenPasswordCustomFieldAdapter.TYPE_TEXT,
            fieldNamed("monica_login_type", fields).type
        )
        assertEquals("GOOGLE", fieldNamed("monica_sso_provider", fields).value)
    }

    @Test
    fun `sso entry with blank provider emits login type only`() {
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = "SSO",
            ssoProvider = ""
        )

        val fields = buildPasswordSystemFields(entry)

        assertEquals("SSO", fieldNamed("monica_login_type", fields).value)
        assertTrue(fields.none { it.name == "monica_sso_provider" })
    }

    @Test
    fun `ssh early return keeps family with hidden private key and login type`() {
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = LOGIN_TYPE_SSH_KEY,
            sshKeyData = syntheticSshKeyData,
            // 即使条目携带 WIFI/SSO 语义，SSH 早返回分支也不写这两组键（不与 SSH_KEY 双写）。
            wifiMetadata = """{"ssid":"synthetic"}""",
            ssoProvider = "GOOGLE"
        )

        val fields = buildPasswordSystemFields(entry)
        val names = fields.map { it.name }.toSet()

        assertEquals(
            setOf(
                "monica_ssh_algorithm",
                "monica_ssh_key_size",
                "monica_ssh_public_key",
                "monica_ssh_private_key",
                "monica_ssh_fingerprint",
                "monica_ssh_comment",
                "monica_ssh_format",
                "monica_login_type"
            ),
            names
        )
        assertEquals(LOGIN_TYPE_SSH_KEY, fieldNamed("monica_login_type", fields).value)
        assertEquals(
            BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN,
            fieldNamed("monica_ssh_private_key", fields).type
        )
        assertEquals("256", fieldNamed("monica_ssh_key_size", fields).value)
    }

    @Test
    fun `mixed compat branch aligns private key to hidden type`() {
        // 混合夹具：sshKeyData 非空 + loginType 非 SSH（经 LAN 同步/MDBX 解码可达的既有形态）。
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = "PASSWORD",
            sshKeyData = syntheticSshKeyData,
            email = "synthetic@example.test"
        )

        val fields = buildPasswordSystemFields(entry)

        assertEquals(
            BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN,
            fieldNamed("monica_ssh_private_key", fields).type
        )
        // 对齐仅作用于保护位：兼容分支其余字段与内容扩展家族保持现状。
        assertEquals(
            BitwardenPasswordCustomFieldAdapter.TYPE_TEXT,
            fieldNamed("monica_ssh_public_key", fields).type
        )
        assertEquals("synthetic@example.test", fieldNamed("monica_email", fields).value)
    }

    @Test
    fun `password entry emits content family passkey and legacy mirror`() {
        val entry = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            appPackageName = "takagi.ru.monica",
            appName = "Monica",
            email = "synthetic@example.test",
            phone = "+10000000000",
            addressLine = "1 Synthetic St",
            city = "SynCity",
            state = "SynState",
            zipCode = "00000",
            country = "SynLand",
            passkeyBindings = """[{"id":"synthetic"}]"""
        )

        val fields = buildPasswordSystemFields(entry)
        val names = fields.map { it.name }.toSet()

        assertEquals(
            setOf(
                "monica_app_package", "appPackageName",
                "monica_app_name", "appName",
                "monica_email", "email",
                "monica_phone", "phone",
                "monica_address_line", "monica_city", "monica_state", "monica_zip_code", "monica_country",
                "monica_passkey_bindings",
                "address"
            ),
            names
        )
        assertEquals("takagi.ru.monica", fieldNamed("monica_app_package", fields).value)
        assertEquals("""[{"id":"synthetic"}]""", fieldNamed("monica_passkey_bindings", fields).value)
        assertEquals(
            "1 Synthetic St, SynCity, SynState, 00000, SynLand",
            fieldNamed("address", fields).value
        )
        // 空值守卫：未填写的 WIFI/SSO 语义不产生字段。
        assertFalse(names.contains("monica_wifi_data"))
        assertFalse(names.contains("monica_login_type"))
        assertFalse(names.contains("monica_sso_provider"))
    }

    @Test
    fun `field type constants stay pinned`() {
        assertEquals(0, BitwardenPasswordCustomFieldAdapter.TYPE_TEXT)
        assertEquals(1, BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN)
    }
}

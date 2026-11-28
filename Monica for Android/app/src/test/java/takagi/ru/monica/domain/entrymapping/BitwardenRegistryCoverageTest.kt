package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.bitwarden.service.BitwardenWriteMapping
import takagi.ru.monica.bitwarden.service.buildPasswordSystemFields
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.data.model.SshKeyDataCodec

/**
 * R12 覆盖对照（U5，声明权威）：`buildPasswordSystemFields`（同包顶层纯函数）可产出
 * 的系统字段键集 ↔ Bitwarden 写出映射声明一一对应——
 * 1. 声明的字段级通道拼写 ⊆ 函数实际可产出键（以穷举分支夹具收获）；
 * 2. 函数实际产出的 monica_* 与 legacy 别名家族 ⊆ 声明通道（无未声明键）；
 * 3. 每个字段键的归属角色与通道保护位与台账一致；
 * 4. TYPE_HIDDEN 保护位提升的键（monica_ssh_private_key / monica_wifi_data）声明的
 *    通道保护位为 ENCRYPTED（KTD-4/R13 parity）。
 *
 * cipher 级通道（login.*、cipher name/notes、favorite flag 等）不经字段函数产出，
 * 不在本对照内（由 BitwardenWriteMappingTest 以描述性通道键钉住）。
 */
class BitwardenRegistryCoverageTest {

    private val mapping = BitwardenWriteMapping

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

    /** 字段键 → (归属角色, 声明通道保护位)：语义归位表 Bitwarden 列的字段级代码化台账。 */
    private val fieldLedger: Map<String, Pair<EntryFieldRole, Protection>> = mapOf(
        // 内容扩展家族（monica_* 系统键 + legacy 别名镜像）
        "monica_app_package" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "appPackageName" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_app_name" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "appName" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_email" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "email" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_phone" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "phone" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_address_line" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_city" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_state" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_zip_code" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "monica_country" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        "address" to (EntryFieldRole.CONTENT_EXTENSIONS to Protection.PLAINTEXT),
        // Passkey 绑定
        "monica_passkey_bindings" to (EntryFieldRole.PASSKEY_BINDING to Protection.ENCRYPTED),
        // WIFI / SSO（U5 通道补齐）
        "monica_wifi_data" to (EntryFieldRole.WIFI_METADATA to Protection.ENCRYPTED),
        "monica_login_type" to (EntryFieldRole.SSO_PROVIDER to Protection.PLAINTEXT),
        "monica_sso_provider" to (EntryFieldRole.SSO_PROVIDER to Protection.PLAINTEXT),
        // type-1 兼容分支 SSH 家族（type-5 原生走 sshKey 通道）
        "monica_ssh_algorithm" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
        "monica_ssh_key_size" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
        "monica_ssh_public_key" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
        "monica_ssh_private_key" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
        "monica_ssh_fingerprint" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
        "monica_ssh_comment" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
        "monica_ssh_format" to (EntryFieldRole.SSH_KEY to Protection.ENCRYPTED),
    )

    /** 穷举分支夹具收获函数实际可产出的键集（SSH 早返回 / 非 SSH 满载 / SSO）。 */
    private fun harvestedEmittedKeys(): Set<String> {
        val fullNonSsh = PasswordEntry(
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
            passkeyBindings = """[{"id":"synthetic"}]""",
            sshKeyData = syntheticSshKeyData,
            wifiMetadata = """{"ssid":"synthetic"}"""
        )
        val sso = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = "SSO",
            ssoProvider = "GOOGLE"
        )
        val ssh = PasswordEntry(
            title = "synthetic",
            website = "",
            username = "",
            password = "",
            loginType = "SSH_KEY",
            sshKeyData = syntheticSshKeyData
        )
        return (buildPasswordSystemFields(fullNonSsh) + buildPasswordSystemFields(sso) +
            buildPasswordSystemFields(ssh)).map { it.name }.toSet()
    }

    @Test
    fun `declared field channel keys match emitted system fields exactly`() {
        assertEquals(
            "声明键集与函数实际产出键集必须一一对应（R12）",
            fieldLedger.keys,
            harvestedEmittedKeys(),
        )
    }

    @Test
    fun `every ledger key resolves to a channel with the ledger protection`() {
        fieldLedger.forEach { (key, ledgerEntry) ->
            val (role, protection) = ledgerEntry
            val outcome = mapping.outcome(role)
            assertTrue(
                "键 $key 归属的 ${role.name} 必须是通道结局，实际 $outcome",
                outcome is FieldOutcome.Channel
            )
            assertEquals(
                "键 $key 的通道保护位必须与台账一致",
                protection,
                (outcome as FieldOutcome.Channel).protection
            )
            assertTrue(
                "键 $key 必须出现在 ${role.name} 的通道键中",
                key in outcome.fieldKey.split(" + ")
            )
        }
    }

    @Test
    fun `field scope channel segments resolve to emitted keys`() {
        val emitted = harvestedEmittedKeys()
        listOf(
            EntryFieldRole.CONTENT_EXTENSIONS,
            EntryFieldRole.PASSKEY_BINDING,
            EntryFieldRole.WIFI_METADATA,
            EntryFieldRole.SSO_PROVIDER,
            EntryFieldRole.SSH_KEY,
        ).forEach { role ->
            val outcome = mapping.outcome(role) as? FieldOutcome.Channel
                ?: error("角色 ${role.name} 应为字段级通道")
            val unresolvable = outcome.fieldKey.split(" + ").filterNot { it in emitted }
            assertTrue(
                "角色 ${role.name} 的通道键存在函数不产出的拼写段: $unresolvable",
                unresolvable.isEmpty()
            )
        }
    }

    @Test
    fun `hidden protection upgraded keys declare encrypted channels`() {
        // KTD-4/R13 parity：TYPE_HIDDEN 键（SSH 分支与兼容分支私钥、WIFI）的通道为 ENCRYPTED。
        listOf("monica_ssh_private_key", "monica_wifi_data").forEach { key ->
            val (role, protection) = fieldLedger.getValue(key)
            assertEquals(
                "键 $key 的通道保护位必须为 ENCRYPTED",
                Protection.ENCRYPTED,
                (mapping.outcome(role) as FieldOutcome.Channel).protection
            )
        }
    }
}

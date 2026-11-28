package takagi.ru.monica.bitwarden.service

import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.LOGIN_TYPE_SSH_KEY
import takagi.ru.monica.data.model.SshKeyDataCodec

/**
 * 密码条目上传前的系统级（monica_* 家族 + 兼容别名）明文字段清单。
 * 加密由 [BitwardenSyncService.buildEncryptedPasswordCustomFields] 统一执行，
 * 本清单只承载名称/值/字段类型三元组。
 */
internal data class PasswordPlainUploadField(
    val name: String,
    val value: String,
    val type: Int = BitwardenPasswordCustomFieldAdapter.TYPE_TEXT
)

/**
 * Bitwarden 密码条目的系统字段纯构建函数（U5 自 BitwardenSyncService 提取，服务与
 * 对照测试共用；无 Android 依赖，可直接 JVM 实例化条目夹具调用）。
 *
 * 行为口径（语义归位表 Bitwarden 列）：
 * - `loginType == SSH_KEY` 早返回分支：monica_ssh_* 家族 + monica_login_type=SSH_KEY。
 * - 非 SSH 分支：内容扩展家族、monica_passkey_bindings、WIFI（monica_wifi_data，
 *   TYPE_HIDDEN）、SSO（monica_login_type=SSO + monica_sso_provider）、type-1 兼容
 *   SSH 家族与 legacy address 镜像。兼容分支的 monica_ssh_private_key 与 SSH 早返回
 *   分支对齐为 TYPE_HIDDEN（KTD-4，R13 允许的保护位提升）。
 *
 * 各字段统一按值非空守卫写入；键集为 R12 覆盖对照的声明权威锚点。
 */
internal fun buildPasswordSystemFields(entry: PasswordEntry): List<PasswordPlainUploadField> {
    val fields = mutableListOf<PasswordPlainUploadField>()

    fun addField(
        name: String,
        value: String,
        type: Int = BitwardenPasswordCustomFieldAdapter.TYPE_TEXT
    ) {
        if (value.isNotBlank()) {
            fields += PasswordPlainUploadField(name = name, value = value, type = type)
        }
    }

    if (entry.loginType.equals(LOGIN_TYPE_SSH_KEY, ignoreCase = true)) {
        SshKeyDataCodec.decode(entry.sshKeyData)?.let { ssh ->
            addField("monica_ssh_algorithm", ssh.algorithm)
            addField("monica_ssh_key_size", ssh.keySize.takeIf { it > 0 }?.toString().orEmpty())
            addField("monica_ssh_public_key", ssh.publicKeyOpenSsh)
            addField(
                "monica_ssh_private_key",
                ssh.privateKeyOpenSsh,
                BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN
            )
            addField("monica_ssh_fingerprint", ssh.fingerprintSha256)
            addField("monica_ssh_comment", ssh.comment)
            addField("monica_ssh_format", ssh.format)
        }
        addField("monica_login_type", LOGIN_TYPE_SSH_KEY)
        return fields
    }

    addField("monica_app_package", entry.appPackageName)
    addField("appPackageName", entry.appPackageName)
    addField("monica_app_name", entry.appName)
    addField("appName", entry.appName)
    addField("monica_email", entry.email)
    addField("email", entry.email)
    addField("monica_phone", entry.phone)
    addField("phone", entry.phone)
    addField("monica_address_line", entry.addressLine)
    addField("monica_city", entry.city)
    addField("monica_state", entry.state)
    addField("monica_zip_code", entry.zipCode)
    addField("monica_country", entry.country)
    addField("monica_passkey_bindings", entry.passkeyBindings)
    // U5 通道补齐：WIFI 元数据随条目写出（TYPE_HIDDEN，语义归位表 Bitwarden 列）。
    addField("monica_wifi_data", entry.wifiMetadata, BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN)
    // U5 通道补齐：SSO 登录类型与提供方（SSH 分支已在早返回写 SSH_KEY，不会双写）。
    if (entry.isSsoLogin()) {
        addField("monica_login_type", "SSO")
        addField("monica_sso_provider", entry.ssoProvider)
    }
    SshKeyDataCodec.decode(entry.sshKeyData)?.let { ssh ->
        addField("monica_ssh_algorithm", ssh.algorithm)
        addField("monica_ssh_key_size", ssh.keySize.takeIf { it > 0 }?.toString().orEmpty())
        addField("monica_ssh_public_key", ssh.publicKeyOpenSsh)
        addField(
            "monica_ssh_private_key",
            ssh.privateKeyOpenSsh,
            // KTD-4：type-1 兼容分支私钥保护位与 SSH 早返回分支对齐为 TYPE_HIDDEN。
            BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN
        )
        addField("monica_ssh_fingerprint", ssh.fingerprintSha256)
        addField("monica_ssh_comment", ssh.comment)
        addField("monica_ssh_format", ssh.format)
    }

    val legacyAddress = listOf(entry.addressLine, entry.city, entry.state, entry.zipCode, entry.country)
        .filter { it.isNotBlank() }
        .joinToString(", ")
    addField("address", legacyAddress)
    return fields
}

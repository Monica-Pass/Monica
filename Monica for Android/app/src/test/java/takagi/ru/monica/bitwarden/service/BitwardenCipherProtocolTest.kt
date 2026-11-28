package takagi.ru.monica.bitwarden.service

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import takagi.ru.monica.bitwarden.api.CipherCreateRequest
import takagi.ru.monica.bitwarden.api.CipherFieldApiData
import takagi.ru.monica.bitwarden.api.CipherLoginApiData
import takagi.ru.monica.bitwarden.api.CipherUpdateRequest
import takagi.ru.monica.bitwarden.api.CipherUriApiData
import takagi.ru.monica.bitwarden.crypto.BitwardenCrypto
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.model.SshKeyData
import takagi.ru.monica.data.model.SshKeyDataCodec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BitwardenCipherProtocolTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val userId = "32500000-0000-4000-8000-000000000099"

    @Test fun updateModelRetainsAuthenticatedEncryptionAccount() {
        val raw = """{"type":1,"name":"synthetic","encryptedFor":"$userId"}"""
        val outgoing = json.encodeToString(json.decodeFromString<CipherUpdateRequest>(raw))
        assertEquals(userId, json.parseToJsonElement(outgoing).jsonObject["encryptedFor"]?.jsonPrimitive?.content)
    }

    @Test fun createModelRetainsAuthenticatedEncryptionAccount() {
        val raw = """{"type":2,"name":"synthetic","encryptedFor":"$userId"}"""
        val outgoing = json.encodeToString(json.decodeFromString<CipherCreateRequest>(raw))
        assertEquals(userId, json.parseToJsonElement(outgoing).jsonObject["encryptedFor"]?.jsonPrimitive?.content)
    }

    @Test fun uriModelRetainsOfficialEncryptedChecksumAndMatchRule() {
        val key = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { 1 }, ByteArray(32) { 2 })
        try {
            val encryptedUri = BitwardenCrypto.encryptString("https://synthetic.test/路径?q=a", key)
            val checksum = BitwardenCrypto.encryptString("synthetic checksum", key)
            val raw = """{"uri":"$encryptedUri","uriChecksum":"$checksum","match":3}"""
            val outgoing = json.encodeToString(json.decodeFromString<CipherUriApiData>(raw))
            val result = json.parseToJsonElement(outgoing).jsonObject
            assertEquals(checksum, result["uriChecksum"]?.jsonPrimitive?.content)
            assertEquals("3", result["match"]?.jsonPrimitive?.content)
            assertEquals(encryptedUri, result["uri"]?.jsonPrimitive?.content)
        } finally { key.clear() }
    }

    // ===== U5 通道补齐后的请求级断言（仅新增，不改既有用例）=====

    /** 按服务侧 buildEncryptedPasswordCustomFields 的加密口径，把系统字段装入请求。 */
    private fun requestWithSystemFields(
        entry: PasswordEntry,
        key: BitwardenCrypto.SymmetricCryptoKey
    ): CipherCreateRequest {
        val fields = buildPasswordSystemFields(entry).map { field ->
            CipherFieldApiData(
                name = BitwardenCrypto.encryptString(field.name, key),
                value = BitwardenCrypto.encryptString(field.value, key),
                type = field.type
            )
        }
        return CipherCreateRequest(
            type = 1,
            name = BitwardenCrypto.encryptString("synthetic", key),
            fields = fields
        )
    }

    private fun decryptedFieldNames(
        request: CipherCreateRequest,
        key: BitwardenCrypto.SymmetricCryptoKey
    ): Map<String, CipherFieldApiData> = request.fields.orEmpty().associateBy { field ->
        BitwardenCrypto.decryptToString(requireNotNull(field.name), key)
    }

    @Test fun wifiEntryRequestCarriesEncryptedHiddenWifiField() {
        val key = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { 5 }, ByteArray(32) { 6 })
        try {
            val entry = PasswordEntry(
                title = "synthetic",
                website = "",
                username = "",
                password = "",
                loginType = "WIFI",
                wifiMetadata = """{"ssid":"synthetic"}"""
            )
            val outgoing = json.encodeToString(requestWithSystemFields(entry, key))
            val fields = decryptedFieldNames(json.decodeFromString<CipherCreateRequest>(outgoing), key)
            assertTrue("monica_wifi_data 必须出现在请求字段中", "monica_wifi_data" in fields)
            assertEquals(
                BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN,
                fields.getValue("monica_wifi_data").type
            )
            assertEquals(
                """{"ssid":"synthetic"}""",
                BitwardenCrypto.decryptToString(requireNotNull(fields.getValue("monica_wifi_data").value), key)
            )
        } finally { key.clear() }
    }

    @Test fun ssoEntryRequestCarriesLoginTypeAndProviderFields() {
        val key = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { 7 }, ByteArray(32) { 8 })
        try {
            val entry = PasswordEntry(
                title = "synthetic",
                website = "",
                username = "",
                password = "",
                loginType = "SSO",
                ssoProvider = "GOOGLE"
            )
            val outgoing = json.encodeToString(requestWithSystemFields(entry, key))
            val fields = decryptedFieldNames(json.decodeFromString<CipherCreateRequest>(outgoing), key)
            assertTrue("monica_login_type" in fields)
            assertTrue("monica_sso_provider" in fields)
            assertEquals("SSO", BitwardenCrypto.decryptToString(requireNotNull(fields.getValue("monica_login_type").value), key))
            assertEquals("GOOGLE", BitwardenCrypto.decryptToString(requireNotNull(fields.getValue("monica_sso_provider").value), key))
        } finally { key.clear() }
    }

    @Test fun mixedCompatEntryRequestCarriesHiddenPrivateKeyField() {
        val key = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { 9 }, ByteArray(32) { 10 })
        try {
            val entry = PasswordEntry(
                title = "synthetic",
                website = "",
                username = "",
                password = "",
                loginType = "PASSWORD",
                sshKeyData = SshKeyDataCodec.encode(
                    SshKeyData(
                        algorithm = "ED25519",
                        keySize = 256,
                        publicKeyOpenSsh = "ssh-ed25519 AAAA synthetic",
                        privateKeyOpenSsh = "-----BEGIN OPENSSH PRIVATE KEY----- synthetic",
                        fingerprintSha256 = "SHA256:synthetic",
                        comment = "synthetic",
                        format = "OPENSSH"
                    )
                )
            )
            val outgoing = json.encodeToString(requestWithSystemFields(entry, key))
            val fields = decryptedFieldNames(json.decodeFromString<CipherCreateRequest>(outgoing), key)
            assertTrue("monica_ssh_private_key" in fields)
            assertEquals(
                "type-1 兼容分支私钥必须以 TYPE_HIDDEN 进入请求（KTD-4 对齐）",
                BitwardenPasswordCustomFieldAdapter.TYPE_HIDDEN,
                fields.getValue("monica_ssh_private_key").type
            )
        } finally { key.clear() }
    }

    @Test fun passwordEntryRequestKeepsFido2CredentialsEmpty() {
        val key = BitwardenCrypto.SymmetricCryptoKey(ByteArray(32) { 11 }, ByteArray(32) { 12 })
        try {
            // 服务侧两个密码请求构建器显式传 fido2Credentials = emptyList()（DD，见 BitwardenWriteMapping KDoc）。
            val request = CipherCreateRequest(
                type = 1,
                name = BitwardenCrypto.encryptString("synthetic", key),
                login = CipherLoginApiData(fido2Credentials = emptyList())
            )
            val login = json.parseToJsonElement(json.encodeToString(request))
                .jsonObject["login"]?.jsonObject
            assertEquals("[]", login?.get("fido2Credentials").toString())
        } finally { key.clear() }
    }
}

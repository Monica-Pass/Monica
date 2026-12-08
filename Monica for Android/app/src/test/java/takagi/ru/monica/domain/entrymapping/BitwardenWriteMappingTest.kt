package takagi.ru.monica.domain.entrymapping

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.bitwarden.service.BitwardenWriteMapping
import takagi.ru.monica.data.PasswordEntry

/**
 * Bitwarden 写出映射声明测试（U5，R1/R12）：全部 22 角色必须有结局；关键角色的
 * 结局类型/保护位与语义归位表 Bitwarden 列一致；fido2 留空为注册级 DD（无条目级
 * 槽位，以映射 KDoc 与请求构建器源码守护承载）。
 */
class BitwardenWriteMappingTest {

    private val mapping = BitwardenWriteMapping

    @Test
    fun `declarations cover all twenty two roles`() {
        assertEquals(EntryFieldRole.entries.toSet(), mapping.declarations.keys)
        assertEquals(BitwardenTarget, mapping.target)
    }

    @Test
    fun `outcome query resolves declared outcomes without fallback`() {
        assertEquals(
            FieldOutcome.Channel("monica_wifi_data", Protection.ENCRYPTED),
            mapping.outcome(EntryFieldRole.WIFI_METADATA)
        )
        assertEquals(
            FieldOutcome.Channel("monica_login_type + monica_sso_provider", Protection.PLAINTEXT),
            mapping.outcome(EntryFieldRole.SSO_PROVIDER)
        )
        assertEquals(
            FieldOutcome.Channel("login.password", Protection.ENCRYPTED),
            mapping.outcome(EntryFieldRole.PASSWORD)
        )
        assertEquals(
            FieldOutcome.Channel("login.totp", Protection.ENCRYPTED),
            mapping.outcome(EntryFieldRole.TOTP)
        )
        assertEquals(
            FieldOutcome.Channel("cipher passwordHistory", Protection.ENCRYPTED),
            mapping.outcome(EntryFieldRole.PASSWORD_HISTORY)
        )
    }

    @Test
    fun `attachment and password history are encrypted channels`() {
        val attachment = mapping.outcome(EntryFieldRole.ATTACHMENT)
        assertTrue(attachment is FieldOutcome.Channel)
        assertEquals(Protection.ENCRYPTED, (attachment as FieldOutcome.Channel).protection)

        val history = mapping.outcome(EntryFieldRole.PASSWORD_HISTORY)
        assertTrue(history is FieldOutcome.Channel)
        assertEquals(Protection.ENCRYPTED, (history as FieldOutcome.Channel).protection)
    }

    @Test
    fun `category and sort order are declared drops`() {
        assertEquals(FieldOutcome.DeclaredDrop, mapping.outcome(EntryFieldRole.CATEGORY))
        assertEquals(FieldOutcome.DeclaredDrop, mapping.outcome(EntryFieldRole.SORT_ORDER))
    }

    @Test
    fun `icon and link refs remain notices`() {
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.ICON))
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.LINK_REFS))
    }

    @Test
    fun `ordinary password entry produces an empty degradation report`() {
        val entry = PasswordEntry(
            id = 1L,
            title = "ordinary entry",
            website = "https://example.invalid",
            username = "synthetic-user",
            password = "synthetic-ciphertext",
        )
        val report = MappingDegradationReport.collect(
            mapping = mapping,
            target = BitwardenTarget,
            entries = listOf(entry.id to entry.title),
            presentRolesByEntry = mapOf(entry.id to EntryFieldPresence.modelRoles(entry)),
        )

        assertTrue("普通条目的 SORT_ORDER/CATEGORY 是 DD，不得产生恒提示", report.isEmpty)
    }

    @Test
    fun `entry uuid and bound relations are declared channels`() {
        assertEquals(
            FieldOutcome.Channel("server-assigned cipher uuid", Protection.PLAINTEXT),
            mapping.outcome(EntryFieldRole.ENTRY_UUID)
        )
        val boundRelations = mapping.outcome(EntryFieldRole.BOUND_RELATIONS)
        assertTrue(boundRelations is FieldOutcome.Channel)
        assertEquals(
            "source-bound relation",
            (boundRelations as FieldOutcome.Channel).fieldKey
        )
    }

    @Test
    fun `custom fields carry per field protection semantics`() {
        assertEquals(
            FieldOutcome.Channel("cipher fields", Protection.PROTECTED),
            mapping.outcome(EntryFieldRole.CUSTOM_FIELD)
        )
    }

    /**
     * fido2 声明守护（DD）：FieldOutcome 无条目级"既定决策"槽位，fido2 不映射为角色；
     * 其 DD 语义登记在映射 KDoc 与两个密码请求构建器（fido2Credentials = emptyList()）
     * 中，这里对两处源码做存在性守护，防止静默漂移。
     */
    @Test
    fun `fido2 emptiness is declared in mapping kdoc and request builders`() {
        val mappingSource = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/service/BitwardenWriteMapping.kt"
        )
        assertTrue(mappingSource.contains("fido2Credentials = emptyList()"))
        assertTrue(mappingSource.contains("monica_passkey_bindings"))
        assertTrue(mappingSource.contains("DD"))

        val serviceSource = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/service/BitwardenSyncService.kt"
        )
        assertEquals(
            "两个密码请求构建器均须显式传 fido2Credentials = emptyList()",
            2,
            Regex(Regex.escape("fido2Credentials = emptyList()")).findAll(serviceSource).count()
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

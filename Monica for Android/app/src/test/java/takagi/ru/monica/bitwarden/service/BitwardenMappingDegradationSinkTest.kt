package takagi.ru.monica.bitwarden.service

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.domain.entrymapping.BitwardenTarget
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradation

/**
 * U5 附件门禁降级记录挂点测试：记录结构上只含条目标识/标题/角色/目标四个分量，
 * 不含附件文件名或内容（R5）；挂点位于服务层 premium 门禁跳过分支内、行为保留。
 *
 * 完整跳过路径（CipherUploadProcessor.syncManagedCardFaceAttachment）依赖 Context/API
 * 与 vault 会话，无法在 JVM 测试驱动——挂点位置与无附件数据由源码守护钉住，
 * 集成呈现归 U7。
 */
class BitwardenMappingDegradationSinkTest {

    @Test
    fun `sink receives degradation record without attachment data`() {
        val records = mutableListOf<MappingDegradation>()
        var routedVaultId: Long? = null
        var routedPhase: SyncIssuePhase? = null
        val sink = BitwardenMappingDegradationSink { vaultId, phase, record ->
            routedVaultId = vaultId
            routedPhase = phase
            records += record
        }

        sink.onDegradation(
            7L,
            SyncIssuePhase.CREATE,
            MappingDegradation(
                entryId = 42L,
                entryTitle = "synthetic",
                role = EntryFieldRole.ATTACHMENT,
                target = BitwardenTarget
            )
        )

        assertEquals(7L, routedVaultId!!)
        assertEquals(SyncIssuePhase.CREATE, routedPhase)
        assertEquals(1, records.size)
        val record = records.single()
        assertEquals(42L, record.entryId)
        assertEquals("synthetic", record.entryTitle)
        assertEquals(EntryFieldRole.ATTACHMENT, record.role)
        assertEquals(BitwardenTarget, record.target)
    }

    @Test
    fun `degradation record structurally carries only identity fields`() {
        // 结构性保证：记录仅四个分量（entryId/entryTitle/role/target），无附件文件名/内容位。
        val constructor = MappingDegradation::class.java.constructors.single()
        assertEquals(4, constructor.parameterCount)
    }

    @Test
    fun `upload processor consults sink at premium skip without attachment data`() {
        val source = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/service/CipherUploadProcessor.kt"
        )
        assertTrue(
            "服务层挂点必须咨询降级汇",
            source.contains("degradationSink?.onDegradation")
        )
        val hook = source
            .substringAfter("degradationSink?.onDegradation")
            .substringBefore("return Result.failure")
        assertFalse(hook.contains("fileName"))
        assertFalse(hook.contains("imageAttachmentName"))
        assertTrue(hook.contains("EntryFieldRole.ATTACHMENT"))
    }

    @Test
    fun `sync service forwards its degradation sink to the upload processor`() {
        val source = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/service/BitwardenSyncService.kt"
        ).replace("\r\n", "\n")
        assertTrue(source.contains("degradationSink: BitwardenMappingDegradationSink? = null"))
        assertTrue(source.contains("transportIsActive,\n        degradationSink,"))
    }

    @Test
    fun `repository installs a real sync issue consumer by default`() {
        val source = projectSource(
            "app/src/main/java/takagi/ru/monica/bitwarden/repository/BitwardenRepository.kt"
        )
        assertTrue(source.contains("degradationSink: BitwardenMappingDegradationSink? = null"))
        assertTrue(source.contains("degradationSink ?: BitwardenMappingDegradationSink"))
        assertTrue(source.contains("syncIssues.recordDegradation(vaultId, phase, record)"))
        assertTrue(source.contains("degradationSink = mappingDegradationSink"))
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

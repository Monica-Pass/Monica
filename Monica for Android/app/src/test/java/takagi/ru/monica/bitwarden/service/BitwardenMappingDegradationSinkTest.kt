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
        val sink = BitwardenMappingDegradationSink { records += it }

        sink.onDegradation(
            MappingDegradation(
                entryId = 42L,
                entryTitle = "synthetic",
                role = EntryFieldRole.ATTACHMENT,
                target = BitwardenTarget
            )
        )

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
        // 评审 C1 核实：服务端上传路径的 sink 尚未接线（BitwardenSyncService 构造本
        // 处理器时未传 degradationSink）——守护注释与事实一致，接线另行跟踪。
        assertTrue(
            source.contains("sink 尚未接线")
        )
        val hook = source
            .substringAfter("degradationSink?.onDegradation")
            .substringBefore("return Result.failure")
        assertFalse(hook.contains("fileName"))
        assertFalse(hook.contains("imageAttachmentName"))
        assertTrue(hook.contains("EntryFieldRole.ATTACHMENT"))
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

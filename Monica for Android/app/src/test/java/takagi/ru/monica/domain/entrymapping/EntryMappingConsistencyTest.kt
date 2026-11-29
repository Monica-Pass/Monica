package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.bitwarden.service.BitwardenWriteMapping
import takagi.ru.monica.keepass.KeePassWriteMapping
import takagi.ru.monica.repository.MdbxWriteMapping

/**
 * R7 声明级一致性与 R13 保真底线（U6）。
 *
 * R7：复制与移动共用同一份注册声明——注册中心 API 没有 copy/move 轴，逐目标逐角色
 * 对同一映射对象查询两次结果一致，钉住"转换/降级派生不按流程分叉"；未来若引入
 * copy/move 双映射拆分，必须先推翻本测试的契约前提。语义边界（归位表注）：
 * "同一语义"限于源条目 Room 投影可表示的语义；KDBX 原库历史的移动硬失败守卫是
 * R13 保真底线的例外保留（复制走 Notice、移动硬失败守卫并存不是 R7 违反——
 * 守卫属流程层，不在字段结局声明内）。
 *
 * R13 底线钉位：Monica 本地自定义字段 PROTECTED 通道；MDBX ENTRY_UUID rebind 通道
 * （rebind 移动保持 Room 行 id）；KeePass ENTRY_UUID 确定性 UUID 通道。
 */
class EntryMappingConsistencyTest {

    private val registry = EntryFieldMappingRegistry(
        listOf(KeePassWriteMapping, MdbxWriteMapping, BitwardenWriteMapping, MonicaLocalWriteMapping)
    )

    @Test
    fun `production registry exposes exactly the four write targets`() {
        assertEquals(
            setOf(KeePassTarget, MdbxTarget, BitwardenTarget, MonicaLocalTarget),
            registry.registeredTargets,
        )
    }

    @Test
    fun `copy and move share one mapping object per target`() {
        registry.registeredTargets.forEach { target ->
            assertSame(
                "目标必须只解析到同一个映射对象（无 copy/move 拆分）",
                registry.requireMappingFor(target),
                registry.requireMappingFor(target),
            )
        }
    }

    @Test
    fun `every role resolves to the identical outcome on repeated queries for every target`() {
        registry.registeredTargets.forEach { target ->
            val mapping = registry.requireMappingFor(target)
            EntryFieldRole.entries.forEach { role ->
                assertEquals(
                    "目标 ${mapping.target} 角色 $role 的复制与移动必须共用同一结局声明（R7）",
                    mapping.outcome(role),
                    mapping.outcome(role),
                )
            }
        }
    }

    @Test
    fun `monica local custom field floor is a protected channel`() {
        val outcome = registry.requireMappingFor(MonicaLocalTarget).outcome(EntryFieldRole.CUSTOM_FIELD)
        assertEquals(
            FieldOutcome.Channel("room:custom_fields", Protection.PROTECTED),
            outcome,
        )
    }

    @Test
    fun `mdbx entry uuid declares the rebind channel keeping room identity`() {
        // rebind 移动保持 Room 行 id（movePasswordsToMdbxFoldersAwait 原行更新），
        // ENTRY_UUID 是通道而非降级——id/镜像标识随行保留（R13）。
        val outcome = registry.requireMappingFor(MdbxTarget).outcome(EntryFieldRole.ENTRY_UUID)
        assertEquals(
            FieldOutcome.Channel("monica_entry_id + room_id", Protection.PLAINTEXT),
            outcome,
        )
    }

    @Test
    fun `keepass entry uuid declares the deterministic move uuid channel`() {
        val outcome = registry.requireMappingFor(KeePassTarget).outcome(EntryFieldRole.ENTRY_UUID)
        assertTrue(outcome is FieldOutcome.Channel)
        assertEquals(
            "KeePassCrossDatabaseTransfer.stablePasswordMoveUuid",
            (outcome as FieldOutcome.Channel).fieldKey,
        )
    }
}

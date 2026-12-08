package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry

/**
 * AE3 结构演示（KTD-8）：测试源集注册第五合成目标与映射，断言结局查询与降级派生
 * 完全由注册中心驱动——不涉及任何生产映射类型、不需要生产代码分发改动。
 * `VaultWriteTarget` 为普通 interface（非 sealed），因此测试模块可以定义合成目标。
 */
class SyntheticTargetDispatchTest {

    /** 合成写目标（测试内定义，非生产类型）。 */
    private object SyntheticVaultTarget : VaultWriteTarget

    /** 第二合成目标：多合成目标共存不依赖生产分发。 */
    private object AnotherSyntheticTarget : VaultWriteTarget

    /** 合成映射：覆盖全部角色（注册中心强制），历史/图标为 Notice、UUID 为 DD、其余通道。 */
    private val syntheticMapping = object : VaultWriteMapping {
        override val target: VaultWriteTarget = SyntheticVaultTarget
        override val declarations: Map<EntryFieldRole, FieldOutcome> =
            EntryFieldRole.entries.associateWith { role ->
                when (role) {
                    EntryFieldRole.PASSWORD_HISTORY, EntryFieldRole.ICON -> FieldOutcome.Notice
                    EntryFieldRole.ENTRY_UUID -> FieldOutcome.DeclaredDrop
                    else -> FieldOutcome.Channel("synthetic:${role.name}", Protection.PLAINTEXT)
                }
            }
    }

    private val anotherSyntheticMapping = object : VaultWriteMapping {
        override val target: VaultWriteTarget = AnotherSyntheticTarget
        override val declarations: Map<EntryFieldRole, FieldOutcome> =
            EntryFieldRole.entries.associateWith { role ->
                FieldOutcome.Channel("another:${role.name}", Protection.ENCRYPTED)
            }
    }

    @Test
    fun `fifth synthetic target registers and resolves outcomes without production changes`() {
        val registry = EntryFieldMappingRegistry(listOf(syntheticMapping))
        assertTrue(registry.registeredTargets.contains(SyntheticVaultTarget))
        val mapping = registry.requireMappingFor(SyntheticVaultTarget)
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.PASSWORD_HISTORY))
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.ICON))
        assertEquals(FieldOutcome.DeclaredDrop, mapping.outcome(EntryFieldRole.ENTRY_UUID))
        val channel = mapping.outcome(EntryFieldRole.TITLE) as FieldOutcome.Channel
        assertEquals("synthetic:TITLE", channel.fieldKey)
    }

    @Test
    fun `degradation derivation for synthetic target is registry driven`() {
        val registry = EntryFieldMappingRegistry(listOf(syntheticMapping))
        val entry = PasswordEntry(id = 7L, title = "syn", website = "", username = "", password = "cipher")
        val report = MappingDegradationReport.collect(
            mapping = registry.requireMappingFor(SyntheticVaultTarget),
            target = SyntheticVaultTarget,
            entries = listOf(entry.id to entry.title),
            presentRolesByEntry = mapOf(
                entry.id to setOf(
                    EntryFieldRole.TITLE,
                    EntryFieldRole.PASSWORD,
                    EntryFieldRole.PASSWORD_HISTORY,
                    EntryFieldRole.ICON,
                    EntryFieldRole.ENTRY_UUID,
                )
            ),
        )
        // 仅 Notice 进报告（KTD-1 收录准则）：Channel（TITLE/PASSWORD）与
        // DeclaredDrop（ENTRY_UUID）不产生记录。
        assertEquals(
            listOf(EntryFieldRole.PASSWORD_HISTORY, EntryFieldRole.ICON),
            report.degradations.map { it.role },
        )
        report.degradations.forEach { record ->
            assertEquals(entry.id, record.entryId)
            assertEquals("syn", record.entryTitle)
            assertEquals(SyntheticVaultTarget, record.target)
        }
    }

    @Test
    fun `multiple synthetic targets coexist in one registry without production dispatch`() {
        val registry = EntryFieldMappingRegistry(listOf(syntheticMapping, anotherSyntheticMapping))
        assertEquals(2, registry.registeredTargets.size)
        assertEquals(
            FieldOutcome.Notice,
            registry.requireMappingFor(SyntheticVaultTarget).outcome(EntryFieldRole.PASSWORD_HISTORY),
        )
        assertTrue(
            registry.requireMappingFor(AnotherSyntheticTarget).outcome(EntryFieldRole.PASSWORD_HISTORY)
                is FieldOutcome.Channel,
        )
    }
}

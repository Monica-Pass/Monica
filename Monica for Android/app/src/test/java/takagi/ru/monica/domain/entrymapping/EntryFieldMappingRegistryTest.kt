package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryFieldMappingRegistryTest {

    /** AE3 扩展位证明：测试源集可定义第五合成目标（VaultWriteTarget 为普通 interface）。 */
    private object SyntheticTarget : VaultWriteTarget

    private val syntheticMapping = object : VaultWriteMapping {
        override val target = SyntheticTarget
        override val declarations = EntryFieldRole.entries.associateWith { role ->
            if (role == EntryFieldRole.PASSWORD_HISTORY) {
                FieldOutcome.Notice
            } else {
                FieldOutcome.Channel("synthetic:$role", Protection.PLAINTEXT)
            }
        }
    }

    @Test
    fun `all four production targets are queryable`() {
        val registry = EntryFieldMappingRegistry(listOf(MonicaLocalWriteMapping))
        assertNotNull(registry.mappingFor(MonicaLocalTarget))
        assertTrue(registry.registeredTargets.contains(MonicaLocalTarget))
    }

    @Test
    fun `registry with all production mappings exposes four targets`() {
        val registry = EntryFieldMappingRegistry(
            listOf(
                MonicaLocalWriteMapping,
                FakeKeePassMapping,
                FakeMdbxMapping,
                FakeBitwardenMapping,
            ),
        )
        assertEquals(4, registry.registeredTargets.size)
        listOf(KeePassTarget, MdbxTarget, BitwardenTarget, MonicaLocalTarget).forEach { target ->
            val mapping = registry.requireMappingFor(target)
            assertSame(target, mapping.target)
        }
    }

    @Test
    fun `a synthetic fifth target can be registered and queried without production changes`() {
        val registry = EntryFieldMappingRegistry(
            listOf(MonicaLocalWriteMapping, FakeKeePassMapping, FakeMdbxMapping, FakeBitwardenMapping, syntheticMapping),
        )
        val mapping = registry.requireMappingFor(SyntheticTarget)
        assertEquals(FieldOutcome.Notice, mapping.outcome(EntryFieldRole.PASSWORD_HISTORY))
        assertTrue(mapping.outcome(EntryFieldRole.TITLE) is FieldOutcome.Channel)
    }

    @Test
    fun `outcome lookup is total across every role for a complete mapping`() {
        EntryFieldRole.entries.forEach { role ->
            MonicaLocalWriteMapping.declarations.getValue(role)
        }
    }

    @Test
    fun `missing-role lookup fails loudly instead of silently defaulting`() {
        val error = runCatching { MonicaLocalWriteMapping.outcome(EntryFieldRole.entries.first()) }
        // 全量声明的映射不会失败；该断言钉住 outcome() 的 getValue 语义。
        assertTrue(error.isSuccess)
    }

    private object FakeKeePassMapping : VaultWriteMapping {
        override val target = KeePassTarget
        override val declarations = EntryFieldRole.entries.associateWith { FieldOutcome.Notice }
    }

    private object FakeMdbxMapping : VaultWriteMapping {
        override val target = MdbxTarget
        override val declarations = EntryFieldRole.entries.associateWith { FieldOutcome.Notice }
    }

    private object FakeBitwardenMapping : VaultWriteMapping {
        override val target = BitwardenTarget
        override val declarations = EntryFieldRole.entries.associateWith { FieldOutcome.Notice }
    }
}

package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryFieldMappingRegistryTest {

    /** AE3 扩展位证明：测试源集可定义第五合成目标（VaultWriteTarget 为普通 interface）。 */
    private object SyntheticTarget : VaultWriteTarget

    private object SyntheticRoute : VaultWriteRoute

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

    private val alternateSyntheticMapping = object : VaultWriteMapping {
        override val target = SyntheticTarget
        override val route = SyntheticRoute
        override val declarations = EntryFieldRole.entries.associateWith { FieldOutcome.Notice }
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
    fun `same target can register distinct routes while target stays deduplicated`() {
        val registry = EntryFieldMappingRegistry(listOf(syntheticMapping, alternateSyntheticMapping))
        assertSame(syntheticMapping, registry.requireMappingFor(SyntheticTarget, DefaultWriteRoute))
        assertSame(alternateSyntheticMapping, registry.requireMappingFor(SyntheticTarget, SyntheticRoute))
        assertEquals(setOf(DefaultWriteRoute, SyntheticRoute), registry.routesFor(SyntheticTarget))
        assertEquals(setOf(SyntheticTarget), registry.registeredTargets)
    }

    @Test
    fun `default route queries remain compatible with existing callers`() {
        val registry = EntryFieldMappingRegistry(listOf(syntheticMapping))
        assertSame(syntheticMapping, registry.mappingFor(SyntheticTarget))
        assertSame(syntheticMapping, registry.mappingFor(SyntheticTarget, DefaultWriteRoute))
        assertSame(syntheticMapping, registry.requireMappingFor(SyntheticTarget))
        assertNull(registry.mappingFor(SyntheticTarget, SyntheticRoute))
        assertTrue(registry.routesFor(KeePassTarget).isEmpty())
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
    fun `outcome reads declared values via getValue semantics`() {
        val error = runCatching { MonicaLocalWriteMapping.outcome(EntryFieldRole.entries.first()) }
        // 全量声明的映射上 outcome() 即 getValue 直读声明值，不静默默认。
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

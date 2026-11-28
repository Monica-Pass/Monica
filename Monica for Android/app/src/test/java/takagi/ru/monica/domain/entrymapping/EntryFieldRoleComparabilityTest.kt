package takagi.ru.monica.domain.entrymapping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryFieldRoleComparabilityTest {

    @Test
    fun `every role declares a complete comparability triple`() {
        EntryFieldRole.entries.forEach { role ->
            assertTrue("角色 ${role.name} 缺少可比类型", role.comparableType != null)
            assertTrue("角色 ${role.name} 缺少多重性", role.multiplicity != null)
        }
    }

    @Test
    fun `single-multiplicity roles are never declared ordered`() {
        EntryFieldRole.entries.forEach { role ->
            if (role.multiplicity == Multiplicity.SINGLE) {
                assertTrue("角色 ${role.name} 为单值却声明有序", !role.ordered)
            }
        }
    }

    @Test
    fun `role names are unique across the vocabulary`() {
        assertEquals(EntryFieldRole.entries.size, EntryFieldRole.entries.map { it.name }.toSet().size)
    }

    @Test
    fun `registration rejects a mapping that misses a role`() {
        val incomplete = object : VaultWriteMapping {
            override val target = MdbxTarget
            override val declarations = mapOf(
                EntryFieldRole.TITLE to FieldOutcome.Channel("x", Protection.PLAINTEXT),
            )
        }
        val error = runCatching { EntryFieldMappingRegistry(listOf(incomplete)) }
        assertTrue(error.isFailure)
        assertTrue(error.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `registration rejects duplicate targets`() {
        val error = runCatching {
            EntryFieldMappingRegistry(listOf(MonicaLocalWriteMapping, MonicaLocalWriteMapping))
        }
        assertTrue(error.isFailure)
        assertTrue(error.exceptionOrNull() is IllegalArgumentException)
    }
}

package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.MdbxNativeReference
import takagi.ru.monica.repository.PasswordMoveBindingRestoreFailureReason

class MdbxMoveArchiveRecoveryTest {

    @Test
    fun `archive restore continues after missing and failed rows`() = runBlocking {
        val attempted = mutableListOf<Long>()
        val rows = mapOf(
            1L to mdbxEntry(1L),
            3L to mdbxEntry(3L),
            4L to mdbxEntry(4L, archived = true),
        )

        val result = restorePasswordMoveArchivesBestEffort(
            ids = linkedSetOf(1L, 2L, 3L, 4L),
            expectedEntries = rows,
            load = { rows[it] },
            archive = { entry ->
                attempted += entry.id
                if (entry.id == 1L) error("synthetic archive failure")
            },
        )

        assertEquals(listOf(1L, 3L), attempted)
        assertEquals(listOf(3L, 4L), result.restoredEntryIds)
        assertEquals(
            mapOf(
                1L to PasswordMoveBindingRestoreFailureReason.WRITE_FAILED,
                2L to PasswordMoveBindingRestoreFailureReason.MISSING,
            ),
            result.failures.associate { it.entryId to it.reason },
        )
        assertTrue(!result.isComplete)
    }

    @Test
    fun `archive restore supports non mdbx sources without an expected database`() = runBlocking {
        var archived = false
        val original = mdbxEntry(1L).copy(mdbxDatabaseId = null)
        val result = restorePasswordMoveArchivesBestEffort(
            ids = setOf(1L),
            expectedEntries = mapOf(1L to original),
            load = { original },
            archive = { archived = true },
        )

        assertTrue(result.isComplete)
        assertEquals(listOf(1L), result.restoredEntryIds)
        assertTrue(archived)
    }

    @Test
    fun `archive restore does not modify a row moved to another mdbx database`() = runBlocking {
        var archived = false
        val original = mdbxEntry(1L)
        val result = restorePasswordMoveArchivesBestEffort(
            ids = setOf(1L),
            expectedEntries = mapOf(1L to original),
            load = { original.copy(mdbxDatabaseId = 8L) },
            archive = { archived = true },
        )

        assertTrue(!result.isComplete)
        assertEquals(
            PasswordMoveBindingRestoreFailureReason.CONFLICT,
            result.failures.single().reason,
        )
        assertTrue(!archived)
    }

    @Test
    fun `archive restore does not follow a replaced mdbx native object`() = runBlocking {
        var archived = false
        val original = mdbxEntry(1L).copy(
            replicaGroupId = "logical-1",
            mdbxNativeRef = nativeRef("object-a"),
        )
        val result = restorePasswordMoveArchivesBestEffort(
            ids = setOf(1L),
            expectedEntries = mapOf(1L to original),
            load = { original.copy(mdbxNativeRef = nativeRef("object-b")) },
            archive = { archived = true },
        )

        assertTrue(!result.isComplete)
        assertEquals(
            PasswordMoveBindingRestoreFailureReason.CONFLICT,
            result.failures.single().reason,
        )
        assertTrue(!archived)
    }

    @Test
    fun `archive restore does not follow a concurrent keepass ownership change`() = runBlocking {
        var archived = false
        val original = mdbxEntry(1L).copy(
            mdbxDatabaseId = null,
            keepassDatabaseId = 5L,
            keepassEntryUuid = "uuid-1",
        )
        val result = restorePasswordMoveArchivesBestEffort(
            ids = setOf(1L),
            expectedEntries = mapOf(1L to original),
            load = { original.copy(keepassDatabaseId = 6L, keepassEntryUuid = "uuid-2") },
            archive = { archived = true },
        )

        assertTrue(!result.isComplete)
        assertEquals(
            PasswordMoveBindingRestoreFailureReason.CONFLICT,
            result.failures.single().reason,
        )
        assertTrue(!archived)
    }

    @Test
    fun `archive restore rethrows cancellation and stops later rows`() = runBlocking {
        val cancelled = CancellationException("synthetic cancellation")
        val attempted = mutableListOf<Long>()

        val failure = runCatching {
            restorePasswordMoveArchivesBestEffort(
                ids = linkedSetOf(1L, 2L),
                expectedEntries = mapOf(1L to mdbxEntry(1L), 2L to mdbxEntry(2L)),
                load = { mdbxEntry(it) },
                archive = { entry ->
                    attempted += entry.id
                    throw cancelled
                },
            )
        }.exceptionOrNull()

        assertSame(cancelled, failure)
        assertEquals(listOf(1L), attempted)
    }

    private fun nativeRef(objectId: String) = MdbxNativeReference(
        databaseId = 7L,
        vaultId = "vault-7",
        objectId = objectId,
        collectionId = "folder",
        type = "login",
        schema = 1,
        revision = "revision-$objectId",
    ).encode()

    private fun mdbxEntry(id: Long, archived: Boolean = false) = PasswordEntry(
        id = id,
        title = "synthetic-$id",
        username = "synthetic-user",
        password = "synthetic-ciphertext",
        website = "example.invalid",
        mdbxDatabaseId = 7L,
        mdbxNativeRef = nativeRef("object-$id"),
        replicaGroupId = "logical-$id",
        isArchived = archived,
    )
}

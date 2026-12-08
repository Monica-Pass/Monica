package takagi.ru.monica.repository

import android.app.Application
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import java.lang.reflect.Proxy
import kotlinx.coroutines.CancellationException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = Application::class)
class PasswordMoveBindingTransactionTest {

    private lateinit var database: PasswordDatabase
    private lateinit var repository: PasswordRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            PasswordDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = PasswordRepository(database.passwordEntryDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entry(id: Long, categoryId: Long? = 1L) = PasswordEntry(
        id = id,
        title = "synthetic-$id",
        username = "synthetic-user",
        password = "synthetic-ciphertext",
        website = "example.invalid",
        notes = "synthetic-notes",
        categoryId = categoryId,
        keepassDatabaseId = 5L,
        keepassEntryUuid = "uuid-$id",
    )

    private fun moved(entry: PasswordEntry) = entry.copy(
        categoryId = 2L,
        keepassDatabaseId = null,
        keepassGroupPath = null,
        keepassEntryUuid = null,
        keepassGroupUuid = null,
    )

    private suspend fun rows() = database.passwordEntryDao().getAllPasswordEntriesSync()
        .associateBy(PasswordEntry::id)

    private suspend fun row(id: Long) = database.passwordEntryDao().getPasswordEntryById(id)

    @Test
    fun `strict forward move changes bindings atomically without touching content`() = runBlocking {
        val originals = listOf(entry(1L), entry(2L))
        database.passwordEntryDao().insertPasswordEntries(originals)
        val targets = originals.map(::moved)

        repository.updatePasswordMoveBindings(targets, originals)

        val current = rows()
        originals.forEach { original ->
            val updated = current.getValue(original.id)
            assertEquals(2L, updated.categoryId)
            assertNull(updated.keepassDatabaseId)
            assertNull(updated.keepassEntryUuid)
            assertEquals(original.title, updated.title)
            assertEquals(original.password, updated.password)
            assertEquals(original.notes, updated.notes)
        }
    }

    @Test
    fun `strict forward conflict rolls back earlier rows`() = runBlocking {
        val originals = listOf(entry(1L), entry(2L))
        database.passwordEntryDao().insertPasswordEntries(originals)
        database.passwordEntryDao().updateCategoryForPasswords(listOf(2L), 99L)

        val failure = runCatching {
            repository.updatePasswordMoveBindings(originals.map(::moved), originals)
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        val current = rows()
        assertEquals(1L, current.getValue(1L).categoryId)
        assertEquals(99L, current.getValue(2L).categoryId)
    }

    @Test
    fun `rollback skips missing and conflicting rows while restoring survivors`() = runBlocking {
        val originals = listOf(entry(1L), entry(2L), entry(3L))
        database.passwordEntryDao().insertPasswordEntries(originals)
        val targets = originals.map(::moved)
        repository.updatePasswordMoveBindings(targets, originals)
        database.passwordEntryDao().deletePasswordEntryById(2L)
        database.passwordEntryDao().updateCategoryForPasswords(listOf(3L), 99L)

        val result = repository.restorePasswordMoveBindingsBestEffort(originals, targets)

        assertFalse(result.isComplete)
        assertEquals(listOf(1L), result.restoredEntryIds)
        assertEquals(emptyList<Long>(), result.alreadyRestoredEntryIds)
        assertEquals(
            mapOf(
                2L to PasswordMoveBindingRestoreFailureReason.MISSING,
                3L to PasswordMoveBindingRestoreFailureReason.CONFLICT,
            ),
            result.failures.associate { it.entryId to it.reason },
        )
        val current = rows()
        assertEquals(1L, current.getValue(1L).categoryId)
        assertEquals(5L, current.getValue(1L).keepassDatabaseId)
        assertEquals(99L, current.getValue(3L).categoryId)
        assertFalse(2L in current)
    }

    @Test
    fun `rollback preserves concurrent content edits when bindings still match`() = runBlocking {
        val original = entry(1L)
        database.passwordEntryDao().insertPasswordEntries(listOf(original))
        val target = moved(original)
        repository.updatePasswordMoveBindings(listOf(target), listOf(original))
        val concurrentlyEdited = rows().getValue(1L).copy(
            title = "concurrent-title",
            password = "concurrent-ciphertext",
            notes = "concurrent-notes",
        )
        database.passwordEntryDao().updatePasswordEntry(concurrentlyEdited)

        val result = repository.restorePasswordMoveBindingsBestEffort(listOf(original), listOf(target))

        assertTrue(result.isComplete)
        assertEquals(listOf(1L), result.restoredEntryIds)
        val restored = rows().getValue(1L)
        assertEquals(1L, restored.categoryId)
        assertEquals(5L, restored.keepassDatabaseId)
        assertEquals("concurrent-title", restored.title)
        assertEquals("concurrent-ciphertext", restored.password)
        assertEquals("concurrent-notes", restored.notes)
    }

    @Test
    fun `rollback reports already restored and deleted rows without rewriting them`() = runBlocking {
        val originals = listOf(entry(1L), entry(2L))
        database.passwordEntryDao().insertPasswordEntries(originals)
        val targets = originals.map(::moved)
        database.passwordEntryDao().updatePasswordEntry(
            rows().getValue(2L).copy(isDeleted = true),
        )

        val result = repository.restorePasswordMoveBindingsBestEffort(originals, targets)

        assertEquals(listOf(1L), result.alreadyRestoredEntryIds)
        assertEquals(emptyList<Long>(), result.restoredEntryIds)
        assertEquals(
            listOf(2L to PasswordMoveBindingRestoreFailureReason.DELETED_OR_UNSUPPORTED),
            result.failures.map { it.entryId to it.reason },
        )
        assertTrue(requireNotNull(row(2L)).isDeleted)
    }

    @Test
    fun `native move counts the committed group when publication fails afterwards`() = runBlocking {
        val originals = listOf(mdbxEntry(1L), mdbxEntry(2L))
        database.passwordEntryDao().insertPasswordEntries(originals)
        val native = nativeMoveRepository { onCommitted ->
            onCommitted()
            error("synthetic post-commit publication failure")
        }
        val movingRepository = PasswordRepository(database.passwordEntryDao(), mdbxRepository = native)

        val failure = runCatching {
            movingRepository.moveMdbxPasswordsToFolder(originals, 7L, mapOf(1L to "next", 2L to "next"))
        }.exceptionOrNull()

        assertTrue(failure is MdbxPasswordFolderMovePartialException)
        failure as MdbxPasswordFolderMovePartialException
        assertEquals(2, failure.completed)
        assertEquals(2, failure.total)
        assertEquals(setOf(1L, 2L), failure.completedIds)
    }

    @Test
    fun `native move cancellation after commit keeps completed ids`() = runBlocking {
        val original = mdbxEntry(1L)
        database.passwordEntryDao().insertPasswordEntries(listOf(original))
        val cancelled = CancellationException("synthetic post-commit cancellation")
        val native = nativeMoveRepository { onCommitted ->
            onCommitted()
            throw cancelled
        }
        val movingRepository = PasswordRepository(database.passwordEntryDao(), mdbxRepository = native)

        val failure = runCatching {
            movingRepository.moveMdbxPasswordsToFolder(listOf(original), 7L, mapOf(1L to "next"))
        }.exceptionOrNull()

        assertTrue(failure is MdbxPasswordFolderMoveCancelledException)
        failure as MdbxPasswordFolderMoveCancelledException
        assertEquals(1, failure.completed)
        assertEquals(1, failure.total)
        assertEquals(setOf(1L), failure.completedIds)
        assertEquals(cancelled.message, failure.cause?.message)
    }

    private fun mdbxEntry(id: Long) = PasswordEntry(
        id = id,
        title = "synthetic-mdbx-$id",
        username = "synthetic-user",
        password = "synthetic-ciphertext",
        website = "example.invalid",
        mdbxDatabaseId = 7L,
        mdbxFolderId = "previous",
    )

    private fun nativeMoveRepository(move: (() -> Unit) -> Unit): MdbxRepository =
        Proxy.newProxyInstance(
            MdbxRepository::class.java.classLoader,
            arrayOf(MdbxRepository::class.java),
        ) { _, method, args ->
            check(method.name == "moveNativePasswordsToFolder") {
                "Unexpected native call: ${method.name}"
            }
            @Suppress("UNCHECKED_CAST")
            val onCommitted = requireNotNull(args).getOrNull(2) as () -> Unit
            move(onCommitted)
            Unit
        } as MdbxRepository
}

package takagi.ru.monica.repository

import android.app.Application
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry

/**
 * 复制到 MDBX 的路由（U6/KTD-5 在原生优先写入下的形态）：MDBX 行不进 Room 提交相位，
 * 物化挂点对这类行必须直接失败而不是被静默跳过；字段随草稿走
 * [PasswordRepository.insertNativeMdbxPasswordCopies]。
 *
 * 测试不绑定 MDBX 仓库（`mdbxRepository = null`）：原生路由必然在调用仓库处失败，
 * 由此把“走了哪条路由”与“是否写入 Room 行”区分开。原生提交本身需要 MDBX 运行时，
 * 不在 JVM 单测范围。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = Application::class)
class PasswordRepositoryNativeMdbxRouteTest {

    private lateinit var database: PasswordDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PasswordDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entry(id: Long = 0L, mdbxDatabaseId: Long? = 7L) = PasswordEntry(
        id = id,
        title = "synthetic copy",
        website = "example.invalid",
        username = "fixture",
        password = "synthetic-not-a-real-secret",
        mdbxDatabaseId = mdbxDatabaseId,
    )

    private fun repository() = PasswordRepository(database.passwordEntryDao(), mdbxRepository = null)

    private suspend fun roomRows() = database.passwordEntryDao().getAllPasswordEntriesSync()

    private val noFields: (PasswordEntry) -> List<CustomFieldDraft> = { emptyList() }

    @Test
    fun `materialization hook on a native mdbx row fails closed before anything is written`() = runBlocking {
        val repository = repository()
        val single = runCatching { repository.insertPasswordEntry(entry()) { error("hook must not run") } }
        val batch = runCatching { repository.insertPasswordEntries(listOf(entry())) { error("hook must not run") } }

        listOf("单条" to single, "批量" to batch).forEach { (label, result) ->
            val failure = result.exceptionOrNull()
            assertTrue("$label 形态必须拒绝带挂点的原生 MDBX 行", failure is IllegalStateException)
            assertTrue(
                "$label 形态必须指向显式携带字段的复制通道",
                failure?.message.orEmpty().contains("insertNativeMdbxPasswordCopies"),
            )
        }
        assertTrue("被拒绝的调用不得留下 Room 行", roomRows().isEmpty())
    }

    @Test
    fun `mdbx rows never enter the room commit phase`() = runBlocking {
        val repository = repository()

        // 没有绑定 MDBX 仓库：原生路由必然失败；若走了 Room 相位，这里会静默插入一行。
        assertTrue(runCatching { repository.insertPasswordEntries(listOf(entry())) }.isFailure)
        assertTrue(runCatching { repository.insertNativeMdbxPasswordCopies(listOf(entry()), noFields) }.isFailure)
        assertTrue("MDBX 行不得以 Room 行的形式落库", roomRows().isEmpty())
    }

    @Test
    fun `native copies require new rows bound to an mdbx database`() = runBlocking {
        val repository = repository()

        val existingRow = runCatching { repository.insertNativeMdbxPasswordCopies(listOf(entry(id = 5L)), noFields) }
        val unboundRow = runCatching {
            repository.insertNativeMdbxPasswordCopies(listOf(entry(mdbxDatabaseId = null)), noFields)
        }
        listOf("已有行" to existingRow, "未绑定 MDBX" to unboundRow).forEach { (label, result) ->
            assertTrue("$label 不属于原生复制", result.exceptionOrNull() is IllegalArgumentException)
        }
        // 空批次没有可写的行，也不是参数错误。
        assertEquals(emptyList<Long>(), repository.insertNativeMdbxPasswordCopies(emptyList(), noFields))
        assertTrue(roomRows().isEmpty())
    }

    @Test
    fun `a fully rejected copy surfaces the native failure instead of a zero count`() = runBlocking {
        val repository = repository()

        // 全部批次失败：必须原样上抛原生路由的失败（这里即“未绑定 MDBX 仓库”），
        // 调用方的失败提示才有内容可显示，而不是报成全 0 的计数。
        val failure = runCatching {
            repository.insertNativeMdbxPasswordCopies(listOf(entry(), entry()), noFields)
        }.exceptionOrNull()
        assertNotNull(failure)
        assertEquals("Required value was null.", failure?.message)
        assertTrue(roomRows().isEmpty())
    }

    @Test
    fun `copy batches follow the native editor row limit`() {
        val repositorySource = sourceFile("PasswordRepository.kt")
        val editorSource = sourceFile("MdbxPasswordEditor.kt")
        // 原生编辑器一次提交最多 256 行；复制按同一上限分批，超限的选择才不会被整批拒绝。
        assertTrue(repositorySource.contains("NATIVE_MDBX_EDITOR_ROW_LIMIT = 256"))
        assertTrue(editorSource.contains("rows.size + removedIds.size <= 256"))
        assertTrue(repositorySource.contains("chunked(NATIVE_MDBX_EDITOR_ROW_LIMIT)"))
    }

    private fun sourceFile(name: String): String = sequenceOf(
        File("app/src/main/java/takagi/ru/monica/repository/$name"),
        File("src/main/java/takagi/ru/monica/repository/$name"),
    ).firstOrNull { it.isFile }?.readText()?.replace("\r\n", "\n") ?: error("$name 定位失败")

    @Test
    fun `room bound rows keep the materialization hook inside the room commit phase`() = runBlocking {
        val repository = repository()
        val persisted = mutableListOf<Long>()

        val id = repository.insertPasswordEntry(entry(mdbxDatabaseId = null)) { persisted += it }
        val batchIds = repository.insertPasswordEntries(listOf(entry(mdbxDatabaseId = null))) { persisted += it }

        assertEquals(listOf(id), persisted.take(1))
        assertEquals(batchIds, persisted.drop(1))
        assertEquals(2, roomRows().size)
    }
}

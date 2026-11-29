package takagi.ru.monica.repository

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * KTD-5 相位守护：复制物化挂点必须严格位于 Room 行落库之后、镜像读取之前；
 * 镜像失败时物化行随 rollbackRoom 清除（CASCADE 语义由 DAO 外键保证，
 * 此处以提交序源码守护 + 提交/回滚顺序模拟双重钉住）。
 */
class PasswordMaterializationPhaseGuardTest {

    private val repositorySource: String = sequenceOf(
        File("app/src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"),
        File("src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"),
    ).firstOrNull { it.isFile }?.readText()?.replace("\r\n", "\n") ?: error("PasswordRepository.kt 定位失败")

    @Test
    fun `single insert invokes materialization hook inside roomCommit before mirrorCommit`() {
        val body = functionBodyAround("onEntryPersisted?.invoke(id)")
        assertHookPhase(body, "单条插入")
    }

    @Test
    fun `batch insert invokes materialization hook inside roomCommit before mirrorCommit`() {
        val body = functionBodyAround("onEntriesPersisted?.invoke(ids)")
        assertHookPhase(body, "批量插入")
    }

    @Test
    fun `materialization hooks ride commitRoomThenMirror only, never commitMirrorThenRoom flows`() {
        // commitMirrorThenRoom 语义：mirror 先于 Room——挂点若出现在该流会重新引入按新 id 读空的缺陷。
        listOf(
            "onEntryPersisted?.invoke(id)" to "单条插入",
            "onEntriesPersisted?.invoke(ids)" to "批量插入",
        ).forEach { (hook, label) ->
            val body = functionBodyAround(hook)
            assertTrue("$label 必须走 commitRoomThenMirror 相位", body.contains("commitRoomThenMirror("))
            assertTrue(
                "$label 的物化挂点不得出现在 commitMirrorThenRoom 流",
                !body.contains("commitMirrorThenRoom("),
            )
        }
    }

    @Test
    fun `materialization hook failure purges the inserted rows before propagating`() {
        // F1（评审）：挂点抛出视同镜像失败——先清除本相位刚落的行再上抛（零孤儿，KTD-5/R13）。
        listOf(
            "onEntryPersisted?.invoke(id)" to "deletePasswordEntryById(id)",
            "onEntriesPersisted?.invoke(ids)" to "deletePasswordEntryById(id)",
        ).forEach { (hook, purgeMarker) ->
            val body = functionBodyAround(hook)
            val invokeIndex = body.indexOf(hook)
            val catchIndex = body.indexOf("} catch (hookError: Throwable) {", invokeIndex)
            val purgeIndex = body.indexOf(purgeMarker, catchIndex)
            val throwIndex = body.indexOf("throw hookError", catchIndex)
            assertTrue("$hook 挂点必须带 hookError 捕获回滚", catchIndex > invokeIndex)
            assertTrue("$hook 挂点失败必须清除刚落的行", purgeIndex > catchIndex)
            assertTrue("$hook 挂点失败必须在清除后上抛", throwIndex > purgeIndex)
        }
    }

    @Test
    fun `mirror failure after materialization rolls back room purge`() = runBlocking {
        // commitRoomThenMirror 顺序模拟：roomCommit(含物化) → mirrorCommit 抛出 →
        // rollbackMirror → rollbackRoom。物化副作用由 rollbackRoom 一并清除（CASCADE）。
        val events = mutableListOf<String>()
        val materializedIds = mutableListOf<Long>()
        val error = runCatching {
            commitRoomThenMirror(
                roomCommit = {
                    events += "roomCommit"
                    materializedIds += 42L
                    events += "materialize"
                    42L to "persisted"
                },
                mirrorCommit = { _ ->
                    events += "mirrorCommit"
                    error("mirror write failed")
                },
                rollbackRoom = { (id, _) ->
                    events += "rollbackRoom"
                    materializedIds.remove(id)
                },
                rollbackMirror = { _ -> events += "rollbackMirror" },
            )
        }
        assertTrue(error.isFailure)
        assertEquals(
            listOf("roomCommit", "materialize", "mirrorCommit", "rollbackMirror", "rollbackRoom"),
            events,
        )
        assertTrue("镜像失败后物化行必须随 rollbackRoom 级联清除（零孤儿）", materializedIds.isEmpty())
    }

    private fun assertHookPhase(body: String, label: String) {
        val roomCommitIndex = body.indexOf("roomCommit = {")
        val hookIndex = body.indexOf("?.invoke(")
        val mirrorCommitIndex = body.indexOf("mirrorCommit = {")
        assertTrue("$label 缺少物化挂点", hookIndex >= 0)
        assertTrue("$label 挂点必须位于 roomCommit 相位内", roomCommitIndex >= 0 && hookIndex > roomCommitIndex)
        assertTrue("$label 挂点必须位于镜像写出之前", mirrorCommitIndex > hookIndex)
    }

    /** 以挂点为锚，截取其所在成员函数体（最近的 suspend fun 声明 → 下一成员声明）。 */
    private fun functionBodyAround(hook: String): String {
        val hookIndex = repositorySource.indexOf(hook)
        assertTrue("源码定位失败: 挂点 $hook 不存在", hookIndex >= 0)
        val start = repositorySource.lastIndexOf("suspend fun ", hookIndex)
        assertTrue("源码定位失败: 挂点前无函数声明", start >= 0)
        val nextMember = "\n    suspend fun "
        val end = repositorySource.indexOf(nextMember, hookIndex).let { if (it < 0) repositorySource.length else it }
        return repositorySource.substring(start, end)
    }
}

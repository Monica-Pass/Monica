package takagi.ru.monica.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分发源码守护（U6/AE3，KTD-8 证据边界）：
 * - `buildCopiedEntryForTarget` 只做目标路由（`when` + 模型列清理），转换保持注册中心侧，
 *   函数体内不得出现任何格式映射对象引用；
 * - 复制漏斗仍以 lambda 注入完成转换并经注册中心收集降级报告；回滚参数无默认空实现（R-G）；
 * - 混合漏斗 `executeMixedPasswordBatchMove` 的按目标移动函数分发点有意保留在注册中心
 *   之外（目标路由与按目标选移动函数属 KTD-8 证据边界，不视为新增格式转换分支）。
 */
class PasswordBatchDispatchGuardTest {

    @Test
    fun `copied entry builder keeps target routing only without format conversion branches`() {
        val body = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")
            .substringAfter("internal fun buildCopiedEntryForTarget(")
            .substringBefore("\ninternal fun buildMoveTargetLabel(")

        assertTrue("复制条目构建必须只按统一目标路由（when）分发", body.contains("when (target)"))
        // 转换语义归注册中心侧：构建函数体内不得引用任何格式映射对象或注册中心。
        assertFalse(body.contains("KeePassWriteMapping"))
        assertFalse(body.contains("MdbxWriteMapping"))
        assertFalse(body.contains("BitwardenWriteMapping"))
        assertFalse(body.contains("MonicaLocalWriteMapping"))
        assertFalse(body.contains("EntryFieldMappingRegistry"))
        assertFalse(body.contains("vaultWriteTargetFor("))
    }

    @Test
    fun `copy funnel delegates conversion via lambdas and collects degradations registry side`() {
        val source = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")

        // 漏斗内转换仍由调用方注入的 lambda 完成（KTD-8：注册中心不接管目标投影构建）。
        assertTrue(source.contains("val copiedEntries = selectedEntries.map { entry -> buildCopiedEntryForTarget(entry, target) }"))
        assertTrue(source.contains("val copiedEntry = buildCopiedEntryForTarget(entry, target)"))
        // 降级报告经注册中心派生（目标映射查询在报告收集器内完成，不在漏斗内做格式分发）。
        assertTrue(source.contains("collectPasswordMappingDegradationReport("))
        assertTrue(source.contains("vaultWriteTargetFor(groupTarget)"))
        // R-G 回滚必填：executePasswordBatchCopy 的回滚参数没有默认空实现。
        assertTrue(source.contains("rollbackCopiedEntry: suspend (Long) -> Unit,"))
        assertFalse(source.contains("rollbackCopiedEntry: suspend (Long) -> Unit = {}"))
    }

    @Test
    fun `mixed move funnel keeps the intentionally format branched dispatch points`() {
        // KTD-8 证据边界：按目标选移动函数的分发有意留在注册中心之外；
        // 本断言枚举这些既有分发点，防止被误读为"接入新格式零分发改动"的回归锚。
        val mixedSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveMixedSupport.kt"
        ).readText().replace("\r\n", "\n")

        assertTrue(mixedSource.contains("viewModel.movePasswordsToMdbxFoldersAwait("))
        assertTrue(mixedSource.contains("viewModel.movePasswordsToBitwardenFolderAwait("))
        assertTrue(mixedSource.contains("movePasswordEntriesToKdbx("))
    }

    @Test
    fun `copy funnel materializes side tables inside the room commit phase`() {
        // U6/KTD-5：Bitwarden 单条复制经挂点物化；MDBX 批量复制默认在 VM 侧物化。
        val moveSupportSource = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")
        val viewModelSource = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")

        assertTrue(moveSupportSource.contains("viewModel.materializeEntryCopySideTables(source.id, persistedId)"))
        assertTrue(viewModelSource.contains("internal suspend fun materializeEntryCopySideTables(sourceId: Long, targetId: Long)"))
        assertTrue(
            viewModelSource.contains(
                "suspend fun createMdbxPasswordEntriesBatchAlreadyEncrypted(entries: List<PasswordEntry>): List<Long>"
            )
        )
    }

    private fun projectFile(relativePath: String): File {
        val candidates = mutableListOf<File>()
        var directory: File? = File(System.getProperty("user.dir") ?: ".")
        while (directory != null) {
            candidates += File(directory, relativePath)
            directory = directory.parentFile
        }
        return candidates.firstOrNull(File::isFile)
            ?: error("Unable to find project file: $relativePath")
    }
}

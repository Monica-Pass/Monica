package takagi.ru.monica.ui.password

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradation
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport
import takagi.ru.monica.domain.entrymapping.MdbxTarget
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.repository.PasswordMoveBindingRestoreFailure
import takagi.ru.monica.repository.PasswordMoveBindingRestoreFailureReason
import takagi.ru.monica.repository.PasswordMoveBindingRestoreResult
import takagi.ru.monica.repository.MdbxNativeCommitStateUnknownException
import takagi.ru.monica.repository.hasSameMoveBinding
import takagi.ru.monica.ui.MixedPasswordBatchMoveResult
import takagi.ru.monica.ui.MixedPasswordBatchMoveSourceOutcome

/**
 * U7/R8 删源前确认门与按流回滚（R-B/R-C）：真实对象穿过门与回滚链，
 * 交互层（Compose dialog 布局）不在 JVM 单测范围——由纯函数门语义 + 源码守护覆盖。
 */
class MoveGateRollbackTest {

    private companion object {
        val degradeReport: MappingDegradationReport = MappingDegradationReport(
            listOf(
                MappingDegradation(1L, "entry-one", EntryFieldRole.PASSWORD_HISTORY, MdbxTarget),
            )
        )

        val emptyReport: MappingDegradationReport = MappingDegradationReport.EMPTY

        val secondDegradeReport: MappingDegradationReport = MappingDegradationReport(
            listOf(
                MappingDegradation(2L, "entry-two", EntryFieldRole.ICON, MdbxTarget),
            )
        )
    }

    private fun entry(id: Long, keepassDatabaseId: Long? = 5L, uuid: String? = "uuid-$id") =
        PasswordEntry(
            id = id,
            title = "entry-$id",
            username = "",
            password = "",
            website = "",
            notes = "",
            keepassDatabaseId = keepassDatabaseId,
            keepassEntryUuid = uuid,
        )

    @Test
    fun `result based batch paths preserve incomplete rollback warnings`() {
        val incomplete = PasswordMoveRollbackIncompleteException(
            PasswordMoveBindingRestoreResult(
                failures = listOf(
                    PasswordMoveBindingRestoreFailure(
                        1L,
                        PasswordMoveBindingRestoreFailureReason.CONFLICT,
                    ),
                ),
            ),
        )

        val failure = runCatching { throwIfPasswordMoveRollbackIncomplete(incomplete) }.exceptionOrNull()

        assertSame(incomplete, failure)
        throwIfPasswordMoveRollbackIncomplete(IllegalStateException("ordinary failure"))

        val primary = IllegalStateException("primary verification failure")
        primary.addSuppressed(incomplete)
        val propagated = runCatching { throwIfPasswordMoveRollbackIncomplete(primary) }.exceptionOrNull()
        assertSame(incomplete, propagated)

        val unknownPrimary = IllegalStateException("primary native failure")
        unknownPrimary.addSuppressed(MdbxNativeCommitStateUnknownException(IllegalStateException("receipt unavailable")))
        val unknown = runCatching { throwIfPasswordMoveRollbackIncomplete(unknownPrimary) }.exceptionOrNull()
        assertTrue(unknown is PasswordMoveSourceStateUnknownException)
    }

    // ---- 门语义（R8：确认前置；降级为空直达；dismissal 一律取消） ----

    @Test
    fun `empty degradation skips the dialog entirely`() = runBlocking {
        val gate = MappingDegradationGate(MutableStateFlow(0L))
        assertTrue(gate.awaitSourceDeleteConfirmation(emptyReport))
        assertNull("空降级不得挂起确认门", gate.prompt)
    }

    @Test
    fun `non-empty degradation suspends until the user resolves the prompt`() = runBlocking {
        val gate = MappingDegradationGate(MutableStateFlow(0L))
        coroutineScope {
            var resolved = false
            val job = launch {
                resolved = gate.awaitSourceDeleteConfirmation(degradeReport)
            }
            withPolling { gate.prompt != null }
            // 确认回调触发前：提示未决，流程不得继续（删源不发生）。
            assertFalse(resolved)
            assertEquals(1, gate.prompt!!.summary.degradedEntryCount)
            gate.prompt!!.response.complete(MappingTransferDecision.OMIT)
            job.join()
            assertTrue(resolved)
            assertNull("决策后提示必须清空", gate.prompt)
        }
    }

    @Test
    fun `concurrent non-empty reports cannot overwrite the active prompt`() = runBlocking {
        coroutineScope {
            val gate = MappingDegradationGate(MutableStateFlow(0L))
            var firstConfirmed = false
            var secondConfirmed = false
            val first = launch {
                firstConfirmed = gate.awaitSourceDeleteConfirmation(degradeReport)
            }
            withPolling { gate.prompt != null }
            val firstPrompt = requireNotNull(gate.prompt)

            // UNDISPATCHED makes the second call reach the gate before this assertion.
            val second = launch(start = CoroutineStart.UNDISPATCHED) {
                secondConfirmed = gate.awaitSourceDeleteConfirmation(secondDegradeReport)
            }
            assertSame("第二个报告不得覆盖首个提示", firstPrompt, gate.prompt)

            firstPrompt.response.complete(MappingTransferDecision.OMIT)
            first.join()
            withPolling { gate.prompt != null && gate.prompt !== firstPrompt }
            val secondPrompt = requireNotNull(gate.prompt)
            assertEquals("entry-two", secondPrompt.summary.entryLines.single().entryTitle)
            secondPrompt.response.complete(MappingTransferDecision.OMIT)
            second.join()

            assertTrue(firstConfirmed)
            assertTrue(secondConfirmed)
            assertNull("两个提示生命周期结束后必须清空", gate.prompt)
        }
    }

    @Test
    fun `dismiss routes and the cancel button share the same abort path`() = runBlocking {
        // onDismissRequest 与取消按钮都走 onDismiss = complete(false) 同一入口 ——
        // 断言结果一致：中止 + 提示清空。
        coroutineScope {
            val gate = MappingDegradationGate(MutableStateFlow(0L))
            var confirmed: Boolean? = null
            val job = launch { confirmed = gate.awaitSourceDeleteConfirmation(degradeReport) }
            withPolling { gate.prompt != null }
            gate.prompt!!.response.complete(MappingTransferDecision.CANCEL)
            job.join()
            assertEquals(false, confirmed)
            assertNull(gate.prompt)
        }
    }

    @Test
    fun `lock cancels an active and a queued review even without a Compose frame`() = runBlocking {
        val generation = MutableStateFlow(7L)
        val gate = MappingDegradationGate(generation)
        val first = async(start = CoroutineStart.UNDISPATCHED) { gate.review(degradeReport, true, true) }
        val prompt = requireNotNull(gate.prompt)
        val queued = async(start = CoroutineStart.UNDISPATCHED) { gate.review(secondDegradeReport, false, false) }
        generation.value++
        assertEquals(MappingTransferDecision.CANCEL, first.await())
        assertEquals(MappingTransferDecision.CANCEL, queued.await())
        assertFalse(prompt.response.complete(MappingTransferDecision.PRESERVE))
        assertNull(gate.prompt)
    }

    @Test
    fun `batch gate reuses approval for the same reported losses`() = runBlocking {
        var promptCount = 0
        val gate = PasswordMoveSourceDeleteGate { _ ->
            promptCount += 1
            true
        }
        assertTrue(gate.confirm(degradeReport))
        assertTrue("已展示且确认的相同降级不重复询问", gate.confirm(degradeReport))
        assertEquals(1, promptCount)
    }

    @Test
    fun `partial mixed result distinguishes deleted retained and delete failed sources`() {
        val partial = MixedPasswordBatchMoveResult(
            successCount = 2,
            failedCount = 1,
            blockedPasskeyCount = 0,
            copiedPasswordIds = emptyList(),
            sourceOutcome = MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCES_DELETED,
            sourceDeletedCount = 2,
            sourceRetainedCount = 1,
        )
        assertTrue(partial.terminatedEarly)
        assertEquals(2, partial.sourceDeletedCount)
        assertEquals(1, partial.sourceRetainedCount)

        val deleteFailed = partial.copy(
            sourceOutcome = MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCE_DELETE_FAILED,
        )
        assertTrue(deleteFailed.terminatedEarly)
        assertEquals(
            MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCE_DELETE_FAILED,
            deleteFailed.sourceOutcome,
        )
        assertFalse(partial.copy(sourceOutcome = MixedPasswordBatchMoveSourceOutcome.COMPLETED).terminatedEarly)
    }

    @Test
    fun `empty report never consumes the batch decision`() = runBlocking {
        var promptCount = 0
        val gate = PasswordMoveSourceDeleteGate { _ ->
            promptCount += 1
            true
        }
        assertTrue(gate.confirm(emptyReport))
        assertEquals(0, promptCount)
        // 后续出现非空降级时仍须确认（空报告不预免确认）。
        assertTrue(gate.confirm(degradeReport))
        assertEquals(1, promptCount)
    }

    @Test
    fun `denied confirmation aborts the batch`() = runBlocking {
        val gate = PasswordMoveSourceDeleteGate { false }
        assertFalse(gate.confirm(degradeReport))
    }

    @Test
    fun `missing gate with non-empty degradation counts as unconfirmed`() = runBlocking {
        val missingGate: PasswordMoveSourceDeleteGate? = null
        assertFalse(
            "R8 保守方向：门不可用且降级非空 → 视为未确认",
            missingGate.confirmSourceDeletionOrAbort(degradeReport),
        )
        val gate = PasswordMoveSourceDeleteGate { true }
        assertTrue(gate.confirmSourceDeletionOrAbort(degradeReport))
        assertTrue("降级为空直达删源", gate.confirmSourceDeletionOrAbort(emptyReport))
    }

    // ---- 回滚按流选择（R-B：copy 型清目标；rebind 型还原绑定、不排队 cipher 删除） ----

    @Test
    fun `rebind part cancellation restores originals and never rolls back as copies`() = runBlocking {
        val originals = listOf(entry(1L), entry(2L))
        var restoredWith: List<PasswordEntry>? = null
        rollbackPasswordMoveParts(
            parts = listOf(PasswordMovePartRollback.RebindingOriginals(originals)),
            rollbackCopiedTarget = { _ ->
                fail("rebind 型回滚严禁走删行回滚（Room 行即源本体，R-B）")
            },
            restoreRebindingOriginals = { restored -> restoredWith = restored },
        )
        assertEquals(originals, restoredWith)
    }

    @Test
    fun `copy part cancellation clears created targets only`() = runBlocking {
        val rolledBack = mutableListOf<Long>()
        rollbackPasswordMoveParts(
            parts = listOf(PasswordMovePartRollback.CopiedTargets(targetEntryIds = listOf(11L, 12L))),
            rollbackCopiedTarget = { targetId -> rolledBack += targetId },
            restoreRebindingOriginals = { _ ->
                fail("copy 型回滚不得触碰 rebind 还原通道")
            },
        )
        assertEquals(listOf(11L, 12L), rolledBack)
    }

    @Test
    fun `multi target split cancellation rolls each part back by its own flow type`() = runBlocking {
        val originals = listOf(entry(7L))
        val rolledBackTargets = mutableListOf<Long>()
        var restored = false
        rollbackPasswordMoveParts(
            parts = listOf(
                PasswordMovePartRollback.CopiedTargets(targetEntryIds = listOf(21L)),
                PasswordMovePartRollback.RebindingOriginals(originals),
            ),
            rollbackCopiedTarget = { targetId -> rolledBackTargets += targetId },
            restoreRebindingOriginals = { restored = true },
        )
        assertEquals(listOf(21L), rolledBackTargets)
        assertTrue(restored)
    }

    // ---- 删源收尾编排（R-C：再核验中止双保留；删源失败浮现） ----

    @Test
    fun `binding comparison ignores content but detects archive ownership and deletion`() {
        val original = PasswordEntry(
            id = 7L,
            title = "synthetic",
            website = "https://example.invalid",
            username = "synthetic-user",
            password = "synthetic-ciphertext",
            categoryId = 3L,
        )
        assertTrue(original.hasSameMoveBinding(original.copy(title = "concurrent edit", password = "new-ciphertext")))
        assertFalse(original.hasSameMoveBinding(original.copy(categoryId = 9L)))
        assertFalse(original.hasSameMoveBinding(original.copy(isArchived = true)))
        assertFalse(original.hasSameMoveBinding(original.copy(isDeleted = true)))
    }

    @Test
    fun `freshness failure after confirmation keeps rows restored and sources intact`() = runBlocking {
        var restored = false
        var deleted = false
        val outcome = finishRebindingPasswordMoveWithVerifiedSourceDelete(
            restoreOriginals = { restored = true; PasswordMoveBindingRestoreResult() },
            verifySourcesFreshForDeletion = { false },
            deleteSources = { deleted = true; true },
        )
        assertEquals(PasswordRebindingMoveOutcome.ABORTED_SOURCES_PRESERVED, outcome)
        assertTrue("再核验中止必须还原移动前绑定", restored)
        assertFalse("再核验中止不得删源（双保留）", deleted)
    }

    @Test
    fun `incomplete rollback never reports that all originals were preserved`() = runBlocking {
        val rollback = PasswordMoveBindingRestoreResult(
            restoredEntryIds = listOf(1L),
            failures = listOf(
                PasswordMoveBindingRestoreFailure(2L, PasswordMoveBindingRestoreFailureReason.CONFLICT),
            ),
        )
        try {
            finishRebindingPasswordMoveWithVerifiedSourceDelete(
                restoreOriginals = { rollback },
                verifySourcesFreshForDeletion = { false },
                deleteSources = { error("freshness failure must not delete sources") },
            )
            fail("Expected incomplete rollback failure")
        } catch (error: PasswordMoveRollbackIncompleteException) {
            assertSame(rollback, error.result)
            assertFalse(error.result.isComplete)
        }
    }

    @Test
    fun `verification failure keeps its primary error and attaches incomplete rollback`() = runBlocking {
        val primary = IllegalStateException("synthetic verification failure")
        val rollback = PasswordMoveBindingRestoreResult(
            failures = listOf(
                PasswordMoveBindingRestoreFailure(2L, PasswordMoveBindingRestoreFailureReason.MISSING),
            ),
        )
        try {
            finishRebindingPasswordMoveWithVerifiedSourceDelete(
                restoreOriginals = { rollback },
                verifySourcesFreshForDeletion = { throw primary },
                deleteSources = { error("verification failure must not delete sources") },
            )
            fail("Expected verification failure")
        } catch (error: IllegalStateException) {
            assertSame(primary, error)
            val suppressed = error.suppressed.single()
            assertTrue(suppressed is PasswordMoveRollbackIncompleteException)
            assertSame(rollback, (suppressed as PasswordMoveRollbackIncompleteException).result)
        }
    }

    @Test
    fun `verification cancellation keeps cancellation and attaches incomplete rollback`() = runBlocking {
        val primary = CancellationException("synthetic cancellation")
        val rollback = PasswordMoveBindingRestoreResult(
            failures = listOf(
                PasswordMoveBindingRestoreFailure(2L, PasswordMoveBindingRestoreFailureReason.WRITE_FAILED),
            ),
        )
        try {
            finishRebindingPasswordMoveWithVerifiedSourceDelete(
                restoreOriginals = { rollback },
                verifySourcesFreshForDeletion = { throw primary },
                deleteSources = { error("cancelled verification must not delete sources") },
            )
            fail("Expected cancellation")
        } catch (error: CancellationException) {
            assertSame(primary, error)
            val suppressed = error.suppressed.single()
            assertTrue(suppressed is PasswordMoveRollbackIncompleteException)
            assertSame(rollback, (suppressed as PasswordMoveRollbackIncompleteException).result)
        }
    }

    @Test
    fun `verification exception restores bindings before rethrow`() = runBlocking {
        var restored = false
        val failure = IllegalStateException("synthetic verification failure")
        try {
            finishRebindingPasswordMoveWithVerifiedSourceDelete(
                restoreOriginals = { restored = true; PasswordMoveBindingRestoreResult() },
                verifySourcesFreshForDeletion = { throw failure },
                deleteSources = { error("verification failure must not delete sources") },
            )
            fail("Expected verification failure")
        } catch (error: IllegalStateException) {
            assertSame(failure, error)
        }
        assertTrue("verification exception must restore the original binding", restored)
    }

    @Test
    fun `verification cancellation restores bindings before rethrow`() = runBlocking {
        var restored = false
        try {
            finishRebindingPasswordMoveWithVerifiedSourceDelete(
                restoreOriginals = { restored = true; PasswordMoveBindingRestoreResult() },
                verifySourcesFreshForDeletion = { throw CancellationException("synthetic cancellation") },
                deleteSources = { error("cancelled verification must not delete sources") },
            )
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            // Expected.
        }
        assertTrue("cancelled verification must restore the original binding", restored)
    }

    @Test
    fun `delete-source failure surfaces as a failed outcome without touching rows`() = runBlocking {
        var restored = false
        val outcome = finishRebindingPasswordMoveWithVerifiedSourceDelete(
            restoreOriginals = { restored = true; PasswordMoveBindingRestoreResult() },
            verifySourcesFreshForDeletion = { true },
            deleteSources = { false },
        )
        assertEquals(PasswordRebindingMoveOutcome.SOURCE_DELETE_FAILED, outcome)
        assertFalse("删源失败为 R-C 呈现路径，不得回滚目标（双保留）", restored)
    }

    @Test
    fun `verified deletion completes the move`() = runBlocking {
        val outcome = finishRebindingPasswordMoveWithVerifiedSourceDelete(
            restoreOriginals = { error("成功路径不得回滚") },
            verifySourcesFreshForDeletion = { true },
            deleteSources = { true },
        )
        assertEquals(PasswordRebindingMoveOutcome.SOURCE_DELETED, outcome)
    }

    // ---- 源码守护（载体边界 + 接线完整性，沿 PasswordBatchDispatchGuardTest 模式） ----

    @Test
    fun `batch transfer notification channel stays count only`() {
        // R5/载体：批量通知通道只接收计数与目标标签，不得接收降级报告或摘要内容。
        val helper = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchTransferNotificationHelper.kt"
        ).readText().replace("\r\n", "\n")
        assertFalse("通知助手不得引用降级模型", helper.contains("entrymapping"))
        assertFalse("通知助手不得引用降级报告", helper.contains("Degradation"))
        assertFalse("通知助手不得引用摘要构建", helper.contains("MappingDegradationSummary"))

        uiDirectoryFiles().forEach { file ->
            val source = file.readText().replace("\r\n", "\n")
            var index = source.indexOf("PasswordBatchTransferNotificationHelper.")
            while (index >= 0) {
                val statement = balancedCallSlice(source, index)
                listOf("Degradation", "degradation", "MappingDegradationSummary").forEach { banned ->
                    assertFalse(
                        "${file.name} 的通知调用不得携带降级内容: $banned",
                        statement.contains(banned),
                    )
                }
                index = source.indexOf("PasswordBatchTransferNotificationHelper.", index + statement.length)
            }
        }
    }

    @Test
    fun `all three move paths pre gate before dispatch`() {
        val moveSupport = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")
        val mixedSupport = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveMixedSupport.kt"
        ).readText().replace("\r\n", "\n")

        // 漏斗：多目标拆分批量在分发任何部分之前呈现单个门。
        assertTrue(
            "漏斗必须预置批量级确认门（R8/KTD-6）",
            mixedSupport.contains("confirmSourceDeletionOrAbort("),
        )
        assertTrue(
            "漏斗必须跨部分收集降级报告",
            mixedSupport.contains("collectPasswordMappingDegradationReport("),
        )
        // passwords-only 内联移动分支接门（门经 asSourceDeleteGate 工厂构造）。
        assertTrue(
            "passwords-only 内联移动分支必须接门",
            moveSupport.contains("asSourceDeleteGate()"),
        )
        assertTrue(
            "内联移动分支必须预置确认门",
            moveSupport.contains("confirmSourceDeletionOrAbort("),
        )
        // 附件拆分移动路径接门。
        assertTrue(
            "附件拆分移动路径必须预置确认门",
            moveSupport.contains("splitMoveReport"),
        )
        // 确认对话框渲染 + 复制汇总提示接入结果面。
        assertTrue(
            "宿主必须接入降级确认门对话框宿主（统一渲染 MappingDegradationConfirmDialog）",
            moveSupport.contains("MappingDegradationGateHost("),
        )
        assertTrue(
            "复制结果面必须呈现降级汇总",
            moveSupport.contains("entry_mapping_copy_degradation_summary"),
        )
    }

    @Test
    fun `view model move flows verify freshness surface delete failures and roll back rebinds`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")

        // R-C：删源失败不得被静默忽略——必须以类型化异常浮现到结果面。
        assertTrue(
            "deleteMovedKeePassPasswordSources 失败必须经 PasswordMoveSourceDeleteFailedException 浮现",
            viewModel.contains("PasswordMoveSourceDeleteFailedException"),
        )
        // R-C：确认解析后、删源前重新核验会话与逐条目新鲜度。
        assertTrue(
            "移动流必须包含删源前新鲜度再核验",
            viewModel.contains("passwordMoveSourcesFreshForDeletion"),
        )
        assertTrue(
            "再核验中止必须以类型化异常呈现（源保留）",
            viewModel.contains("PasswordMoveAbortedSourcesPreservedException"),
        )
        // R-B：rebind 型回滚只还原归属/分类列，不能整行覆盖确认期间的并发编辑。
        val repository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(
            "rebind 回滚必须走逐行尽力恢复，不得让单行冲突阻断其他行",
            viewModel.contains("restoreOriginals = { repository.restorePasswordMoveBindingsBestEffort(entries, targetEntries) }") &&
                viewModel.contains("repository.restorePasswordMoveBindingsBestEffort(keepassEntries, targetEntries)") &&
                repository.contains("internal suspend fun restorePasswordMoveBindingsBestEffort("),
        )
        assertTrue(
            "前向重绑仍必须在 Room 事务内按原绑定做严格 compare-and-set",
            repository.contains("current.hasSameMoveBinding(expected)") &&
                repository.contains("check(updatePasswordMoveBindingRow(entry) == 1)"),
        )
        assertTrue(
            "尽力恢复必须按行提交并记录缺失/冲突/写入失败",
            repository.contains("originals.forEach { original ->") &&
                repository.contains("PasswordMoveBindingRestoreFailureReason.CONFLICT") &&
                repository.contains("PasswordMoveBindingRestoreFailureReason.WRITE_FAILED"),
        )
        assertFalse(
            "rebind 回滚不得再写整行",
            viewModel.contains("restoreOriginals = { repository.updatePasswordEntries("),
        )
        // R8：rebind 移动流具备删源确认点。
        assertTrue(
            "移动流必须接 PasswordMoveSourceDeleteGate 确认点",
            viewModel.contains("sourceDeleteGate: PasswordMoveSourceDeleteGate?"),
        )
        // rebind 型移动流的三个删源点标签齐备（逐调用点按实际 receiver 形态钉住）。
        // 移到 MDBX 不再是 rebind 流：删源内嵌于上游的校验式可移植传输，见下一个用例。
        assertTrue(
            "deleteMovedKeePassPasswordSources 调用点缺失: category",
            viewModel.contains("deleteMovedKeePassPasswordSources(entries, \"category\")"),
        )
        assertTrue(
            "deleteMovedKeePassPasswordSources 调用点缺失: monica_local",
            viewModel.contains("deleteMovedKeePassPasswordSources(keepassEntries, \"monica_local\")"),
        )
        assertTrue(
            "deleteMovedKeePassPasswordSources 调用点缺失: bitwarden",
            viewModel.contains("deleteMovedKeePassPasswordSources(entries, \"bitwarden\")"),
        )
    }

    @Test
    fun `transfer based mdbx moves confirm before the portable transfer and surface a retained source`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val listTransfer = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxListTransfer.kt"
        ).readText().replace("\r\n", "\n")
        val portable = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerPortable.kt"
        ).readText().replace("\r\n", "\n")
        val manager = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerRepository.kt"
        ).readText().replace("\r\n", "\n")

        // 移到 MDBX：跨库部分的删源内嵌于传输，确认必须先于任何传输调用；同库改夹不入门。
        val toMdbx = viewModel.substringAfter("suspend fun movePasswordsToMdbxFoldersAwait(")
            .substringBefore("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
        val toMdbxGate = toMdbx.indexOf(
            "confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, crossStore, MdbxTarget, \"MDBX move\")"
        )
        val toMdbxTransfer = toMdbx.indexOf("transfer.transfer(")
        assertTrue("移到 MDBX 必须接确认门", toMdbxGate >= 0)
        assertTrue("确认门必须先于可移植传输", toMdbxTransfer > toMdbxGate)

        // MDBX 移出到 Monica 本地：同一传输，同样先确认。
        val toLocal = viewModel.substringAfter("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
            .substringBefore("private suspend fun movePasswordsToKeePassInternal(")
        val toLocalGate = toLocal.indexOf("confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, entries, MonicaLocalTarget,")
        val toLocalUnarchive = toLocal.indexOf("unarchivePasswordsAwait(")
        val toLocalTransfer = toLocal.indexOf("transfer.transfer(")
        assertTrue("MDBX 移出到本地必须接确认门", toLocalGate >= 0)
        assertTrue("确认门必须先于取消归档", toLocalUnarchive > toLocalGate)
        assertTrue("取消归档必须先于批量可移植传输", toLocalTransfer > toLocalUnarchive)
        assertTrue("归档恢复必须按来源数据库分组", toLocal.contains("groupBy { requireNotNull(it.mdbxDatabaseId) }"))
        assertTrue("失败/取消必须在 NonCancellable 上下文恢复归档", toLocal.contains("val rollback = withContext(NonCancellable)"))
        assertTrue("已删源条目不得重新归档", toLocal.contains("restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, committedIds, expectedEntries)"))

        // R-C 在传输路径上的形态：目标已写出并读回、仅删源失败 → 双保留，必须以类型化异常浮现。
        assertTrue(
            "可移植传输必须区分删源失败与删源后的发布失败",
            portable.contains("if (sourceCommitted) throw PortableTransferSourceCommittedException(failure)") &&
                portable.contains("throw PortableTransferSourceRetainedException(failure)"),
        )
        val destinationVerified = portable.indexOf("check(expectedAssets == actualAssets)")
        val sourceDelete = portable.indexOf("repo.mdbx.managerDeleteVerifiedSource(")
        val retained = portable.indexOf("throw PortableTransferSourceRetainedException(failure)")
        assertTrue(
            "“源已保留”标记只允许出现在目标写入与读回校验之后",
            destinationVerified >= 0 && sourceDelete > destinationVerified && retained > sourceDelete,
        )
        assertTrue(
            "数据库管理器必须把该标记带进失败报告",
            manager.contains("sourceRetainedAfterCopy = error is PortableTransferSourceRetainedException"),
        )
        assertTrue(
            "列表传输必须把该标记映射为 PasswordMoveSourceDeleteFailedException",
            listTransfer.contains("takeIf { it.sourceRetainedAfterCopy }") &&
                listTransfer.contains("throw takagi.ru.monica.ui.password.PasswordMoveSourceDeleteFailedException(it.reason)"),
        )
    }

    private suspend fun withPolling(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                fail("Timed out waiting for the gate prompt")
            }
            yield()
        }
    }

    private fun balancedCallSlice(source: String, start: Int): String {
        val open = source.indexOf('(', start)
        var depth = 0
        var index = open
        while (index < source.length) {
            when (source[index]) {
                '(' -> depth += 1
                ')' -> {
                    depth -= 1
                    if (depth == 0) return source.substring(start, index + 1)
                }
            }
            index += 1
        }
        return source.substring(start)
    }

    private fun uiDirectoryFiles(): List<File> {
        val directory = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).parentFile
        return directory.listFiles { file -> file.extension == "kt" }.orEmpty().toList()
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

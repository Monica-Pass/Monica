package takagi.ru.monica.ui.password

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import takagi.ru.monica.repository.MdbxPasswordFolderMoveCancelledException
import takagi.ru.monica.repository.requireNativeMdbxEditorWriteWithinLimit
import takagi.ru.monica.viewmodel.PasswordMovePartialSourcesException

/** Source-level guards for MDBX move preflight, binding closure, limits, and rollback wiring. */
class MdbxMoveSafetyRegressionGuardTest {

    @Test
    fun `mdbx list moves preflight the complete selection once before confirmation`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val listTransfer = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxListTransfer.kt"
        ).readText().replace("\r\n", "\n")

        val toMdbx = viewModel.substringAfter("suspend fun movePasswordsToMdbxFoldersAwait(")
            .substringBefore("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
        val toMdbxPreflight = toMdbx.indexOf("transfer.preflight(crossStore, target, folderIdsByPasswordId)")
        val toMdbxGate = toMdbx.indexOf("confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, crossStore")
        val toMdbxWrite = toMdbx.indexOf("repository.moveMdbxPasswordsToFolder(")
        assertTrue("MDBX 批量预检必须存在", toMdbxPreflight >= 0)
        assertTrue("MDBX 批量预检必须先于确认门", toMdbxGate > toMdbxPreflight)
        assertTrue("MDBX 确认门必须先于同库改夹写入", toMdbxWrite > toMdbxGate)
        assertTrue("MDBX 跨库部分必须按完整 source closure 批量传输", toMdbx.indexOf("transfer.transfer(crossStore, target, folderIdsByPasswordId,") > toMdbxGate)

        val toLocal = viewModel.substringAfter("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
            .substringBefore("private suspend fun movePasswordsToKeePassInternal(")
        val toLocalPreflight = toLocal.indexOf("transfer.preflight(entries, target,")
        val toLocalGate = toLocal.indexOf("confirmPasswordMoveSourceDeletionOrThrow(sourceDeleteGate, entries")
        assertTrue("MDBX 移出本地必须批量预检", toLocalPreflight >= 0)
        assertTrue("MDBX 移出本地预检必须先于确认门", toLocalGate > toLocalPreflight)
        assertTrue("MDBX 移出本地必须按完整 source closure 批量传输", toLocal.indexOf("transfer.transfer(transferEntries, target,") > toLocalGate)
        assertTrue(
            "批量预检必须按 source store 分组以保留绑定闭包",
            listTransfer.contains(".groupBy { it.second }") &&
                listTransfer.contains("values.map { it.third }.toSet(), copy, folderBySelectedId = selectedFolders"),
        )
    }

    @Test
    fun `native selection counts committed source deletion before finalization`() {
        val selection = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxManagerSelection.kt"
        ).readText().replace("\r\n", "\n")
        val flush = selection.substringAfter("suspend fun flush()")
            .substringBefore("if(!copy && source.database==target.database)")

        val copy = flush.indexOf("native.managerBatch.copy(")
        val copyConfirmed = flush.indexOf("copyConfirmed=true", copy)
        val delete = flush.indexOf("native.managerBatch.deleteAfterCopy(", copyConfirmed)
        val committed = flush.indexOf("afterSourceCommitted", delete)
        val deleted = flush.indexOf("sourceDeleted=true", committed)
        val counted = flush.indexOf("completed+=batch.size", deleted)
        val complete = flush.indexOf("native.managerBatch.complete(", counted)
        val finalized = flush.indexOf("finalized=true", complete)
        val copyCounted = flush.indexOf("if(copy && finalized) completed+=batch.size", finalized)
        assertTrue(
            "Source deletion must be counted by the commit callback before target finalization",
            copy >= 0 && copyConfirmed > copy && delete > copyConfirmed && committed > delete &&
                deleted > committed && counted > deleted && complete > counted && finalized > complete &&
                copyCounted > finalized,
        )
        assertTrue(
            "Only a confirmed copy whose source deletion did not commit may be marked source-retained",
            flush.contains("val sourceRetainedAfterCopy=!copy && copyConfirmed && !sourceDeleted"),
        )
        assertTrue(
            "Cancellation must still escape the batch flush",
            flush.contains("catch(cancelled: CancellationException) { throw cancelled }"),
        )
    }

    @Test
    fun `secure item list preflight groups complete source selections`() {
        val listTransfer = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxListTransfer.kt"
        ).readText().replace("\r\n", "\n")
        val preflight = listTransfer.substringAfter("suspend fun preflight(items: List<SecureItem>")
            .substringBefore("suspend fun password(")

        assertTrue("SecureItem preflight must reuse native source identity", preflight.contains("val (from, id) = itemIdentity(item)"))
        assertTrue("SecureItem preflight must group by source store", preflight.contains(".groupBy { it.second }"))
        assertTrue(
            "Each source preflight must receive the complete selected ID set and folder mapping",
            preflight.contains("values.map { it.third }.toSet(), copy, folderBySelectedId = selectedFolders") &&
                preflight.contains("val selectedFolders = values.associate { it.third to folder }"),
        )
        assertTrue("SecureItem preflight must aggregate failures without completion", preflight.contains("return DatabaseManagerReport(0, failures)"))
        assertFalse("SecureItem preflight must not fold cancellation into failures", preflight.contains("catch (error: Exception)"))
    }

    @Test
    fun `list transfer carries exact source deletion counts into partial failures`() {
        val listTransfer = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxListTransfer.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(listTransfer.contains("val progress = MdbxListTransferProgress(entries.size, sourceTotal, copy, target, onPasswordCommitted)"))
        assertTrue(listTransfer.contains("progress.onSourceCommitted(from, entryId)"))
        assertTrue(listTransfer.contains("progress.onReportCompleted(report.completed, committedInRequest)"))
        assertTrue(listTransfer.contains("sourceDeleted = progress.sourceDeleted, sourceTotal = sourceTotal"))
        assertTrue(listTransfer.contains("throw progress.cancelled(cancelled)"))
    }

    @Test
    fun `manager transfer repeats the same preflight under the transfer mutex`() {
        val manager = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerRepository.kt"
        ).readText().replace("\r\n", "\n")
        val transferStart = manager.indexOf("suspend fun transfer(")
        val lock = manager.indexOf("transferMutex.withLock", transferStart)
        val repeated = manager.indexOf("val preflight = preflightTransfer(source, target, selected, copy, expectedRevision, folderBySelectedId)", lock)
        val rejected = manager.indexOf("if (preflight.failures.isNotEmpty()) return@withContext preflight", repeated)
        val nativeBranch = manager.indexOf("transferMdbxSelection", rejected)
        assertTrue("transfer 锁内必须重复 preflight", lock >= 0 && repeated > lock)
        assertTrue("preflight 失败必须在任何 native 分支前返回", rejected > repeated && nativeBranch > rejected)

        val preflight = manager.substringAfter("internal suspend fun preflightTransfer(")
            .substringBefore("suspend fun transfer(")
        assertTrue("preflight 必须加载一次 portable snapshot", preflight.contains("DatabaseExportSnapshotLoader"))
        assertTrue("preflight 必须复用 schema/KeePass 检查", preflight.contains("managerPreflightPortable"))
        assertTrue("preflight 必须执行绑定闭包检查", preflight.contains("managerPreflightTransferBindings"))
        assertTrue(
            "blocker 必须零完成且标记源未因复制失败而保留",
            preflight.contains("DatabaseManagerReport(0, failures)") &&
                preflight.contains("sourceRetainedAfterCopy = false"),
        )
        assertTrue(
            "同库移动应在 snapshot 加载前早退",
            preflight.indexOf("source.database == target.database && !copy") < preflight.indexOf("DatabaseExportSnapshotLoader"),
        )
        assertTrue(
            "preflight 必须重抛取消而不是报告为 blocker",
            preflight.contains("catch (cancelled: CancellationException)") && preflight.contains("throw cancelled"),
        )
    }

    @Test
    fun `binding preflight covers descendants and fails closed on unreadable totp`() {
        val manager = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerRepository.kt"
        ).readText().replace("\r\n", "\n")
        val portable = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerPortable.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue("folder descendants 必须进入绑定闭包", manager.contains("roots.flatMap { databaseManagerDescendants(snapshot.nodes, it) }"))
        assertTrue("TOTP 必须从 snapshot.secureItems 解析", portable.contains("snapshot.secureItems.filter { it.itemType == ItemType.TOTP"))
        assertTrue(
            "不可读 TOTP 仅在选择含 password/TOTP 时 fail closed",
            portable.contains("hasUnreadableTotp = true") &&
                portable.contains("selectedPasswordKeys.isNotEmpty() || selectedTotpKeys.isNotEmpty()"),
        )
        assertTrue("Passkey 入向检查必须复用 DAO", portable.contains("getByBoundPasswordIds"))
        assertTrue("MDBX note Room id 绑定必须补检", portable.contains("bound_note_room_id"))
        assertTrue(
            "同格式闭包放行仅限 native MDBX/KeePass",
            portable.contains("nativeIdentityPreservingMove") &&
                portable.contains("setOf(ImportDestinationKind.MDBX, ImportDestinationKind.KEEPASS)"),
        )
    }

    @Test
    fun `bound note copy validation happens before the first chunk`() {
        val repository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"
        ).readText().replace("\r\n", "\n")
        val copyBody = repository.substringAfter("suspend fun insertNativeMdbxPasswordCopies(")
            .substringBefore("private suspend fun validateNativeMdbxBoundNoteCopies(")
        val validation = repository.substringAfter("private suspend fun validateNativeMdbxBoundNoteCopies(")
            .substringBefore("private suspend fun insertNativeMdbxEntries(")
        val validationCall = copyBody.indexOf("validateNativeMdbxBoundNoteCopies(entries)")
        val firstChunk = copyBody.indexOf(".chunked(NATIVE_MDBX_EDITOR_ROW_LIMIT)")
        assertTrue("bound note 预检必须位于分块前", validationCall >= 0 && firstChunk > validationCall)
        assertTrue("bound note 必须验证原生 NOTE", validation.contains("loadNativeSecureItem(note)"))
        assertTrue("bound note 错误不得泄漏值", validation.contains("no copy batch was started"))
    }

    @Test
    fun `native editor row limit accepts 256 and rejects 257 before writes`() {
        requireNativeMdbxEditorWriteWithinLimit(256, 0)
        requireNativeMdbxEditorWriteWithinLimit(255, 1)
        try {
            requireNativeMdbxEditorWriteWithinLimit(256, 1)
            fail("257 rows including removals must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected boundary.
        }
        val repository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"
        ).readText().replace("\r\n", "\n")
        val updateBody = repository.substringAfter("suspend fun updatePasswordEntries(entries: List<PasswordEntry>)")
            .substringBefore("internal suspend fun applyKeePassProjection(")
        val limitCheck = updateBody.indexOf("requireNativeMdbxEditorWriteWithinLimit(group.size, 0)")
        val firstWrite = updateBody.indexOf("if (entries.any { it.mdbxDatabaseId != null })")
        assertTrue("native group 上限检查必须先于任何写入", limitCheck >= 0 && firstWrite > limitCheck)

        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val projectSave = viewModel.substringAfter("private suspend fun saveProjectCredentials(")
            .substringBefore("private data class PasswordSaveAcrossTargetsResult(")
        val projectPreflight = projectSave.indexOf("destinations.filterIsInstance<StorageTarget.Mdbx>()")
        val destinationLoop = projectSave.indexOf("for (target in destinations)")
        assertTrue("project batch 必须在所有目标写入前预检 MDBX 行数", projectPreflight >= 0 && destinationLoop > projectPreflight)
        assertTrue("project batch 必须把 removed 计入 256 上限", projectSave.contains("requireNativeMdbxEditorWriteWithinLimit(rows.size, removed.size)"))
    }

    @Test
    fun `same vault mdbx moves use native move semantics and incremental rollback`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val dao = projectFile(
            "app/src/main/java/takagi/ru/monica/data/PasswordEntryDao.kt"
        ).readText().replace("\r\n", "\n")
        val mdbx = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/Mdbx2Repository.kt"
        ).readText().replace("\r\n", "\n")
        val repository = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/PasswordRepository.kt"
        ).readText().replace("\r\n", "\n")
        val mdbxMove = viewModel.substringAfter("suspend fun movePasswordsToMdbxFoldersAwait(")
            .substringBefore("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
        assertFalse("同库改夹不得走整行 updatePasswordEntries", viewModel.contains("repository.updatePasswordEntries(sameVault"))
        assertTrue("同库改夹必须走原生 move 仓库入口", viewModel.contains("repository.moveMdbxPasswordsToFolder("))
        assertTrue("同库改夹必须记录精确完成数", mdbxMove.contains("sameVaultCompleted = repository.moveMdbxPasswordsToFolder("))
        assertTrue(
            "同库分批失败必须携带已完成数量",
            repository.contains("MdbxPasswordFolderMovePartialException(completed, entries.size, completedIds.toSet(), error)"),
        )
        assertTrue(
            "同库取消必须携带已提交 ID，避免幸存条目被重新归档",
            repository.contains("MdbxPasswordFolderMoveCancelledException(completed, entries.size, completedIds.toSet(), cancelled)"),
        )
        assertTrue("原生组提交与 Room 记账必须在 NonCancellable 上下文完成", repository.contains("withContext(NonCancellable)"))
        val cancelledCatch = mdbxMove.indexOf("catch (cancelled: MdbxPasswordFolderMoveCancelledException)")
        val typedCatch = mdbxMove.indexOf("catch (error: MdbxPasswordFolderMovePartialException)")
        assertTrue("VM 必须优先接收同库取消完成计数", cancelledCatch >= 0 && typedCatch > cancelledCatch)
        assertTrue("同库-only 成功必须刷新原生投影", mdbxMove.contains("if (crossStore.isEmpty()) transfer.refreshAfterCommit(databaseId)"))
        val genericCatch = mdbxMove.indexOf("catch (error: Exception)", typedCatch)
        assertTrue("VM 必须覆盖同库部分失败与跨库普通失败", typedCatch >= 0 && genericCatch > typedCatch)
        val move = mdbx.substringAfter("override suspend fun moveNativePasswordsToFolder(")
            .substringBefore("private val passkeyEditor")
        assertTrue("同库改夹必须使用 MoveEntry manager 语义", move.contains("managerBatch.move(databaseId, values, folderId, onCommitted)"))
        assertTrue("同库改夹必须校验源 revision", move.contains("reference.revision == summary.revision"))
        assertFalse("同库改夹不得通过整行 editor save 实现", move.contains("passwordActions.save"))
        val bindingQuery = dao.substringAfter("SET categoryId = :categoryId,")
            .substringBefore("WHERE id = :id")
        assertFalse("增量绑定更新不得写标题", bindingQuery.contains("title ="))
        assertFalse("增量绑定更新不得写密码", bindingQuery.contains("password ="))
        assertFalse("增量绑定更新不得写备注", bindingQuery.contains("notes ="))
    }

    @Test
    fun `same vault cancellation remains cancellation and carries committed ids`() {
        val cause = kotlinx.coroutines.CancellationException("synthetic cancellation")
        val error = MdbxPasswordFolderMoveCancelledException(
            completed = 2,
            total = 3,
            completedIds = setOf(11L, 12L),
            cause = cause,
        )
        val asCancellation: kotlinx.coroutines.CancellationException = error
        assertSame(error, asCancellation)
        assertEquals(2, error.completed)
        assertEquals(3, error.total)
        assertEquals(setOf(11L, 12L), error.completedIds)
    }

    @Test
    fun `unarchive happens only after preflight and confirmation and rolls back on failure`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val mdbxMove = viewModel.substringAfter("suspend fun movePasswordsToMdbxFoldersAwait(")
            .substringBefore("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
        val confirmation = mdbxMove.indexOf("confirmPasswordMoveSourceDeletionOrThrow(")
        val unarchive = mdbxMove.indexOf("unarchivePasswordsAwait(")
        val restore = mdbxMove.indexOf("restoreMdbxMoveArchives(")
        assertTrue("MDBX 取消归档必须位于确认之后", confirmation >= 0 && unarchive > confirmation)
        assertTrue("失败/取消必须恢复未移动条目的归档状态", restore > unarchive)
        assertTrue(mdbxMove.contains("val rollback = withContext(NonCancellable)"))
        assertTrue(mdbxMove.contains("restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, completedIds, expectedEntries, archivedNonMdbxIds)"))
        assertTrue("归档恢复必须按每个来源数据库分组", mdbxMove.contains("groupBy { requireNotNull(it.mdbxDatabaseId) }"))
        assertTrue("非 MDBX 归档来源也必须恢复", mdbxMove.contains("val archivedNonMdbxIds"))
        assertTrue(mdbxMove.contains("transfer.refresh(databaseId)"))

        val toLocal = viewModel.substringAfter("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
            .substringBefore("private suspend fun movePasswordsToKeePassInternal(")
        val localConfirmation = toLocal.indexOf("confirmPasswordMoveSourceDeletionOrThrow(")
        val localUnarchive = toLocal.indexOf("unarchivePasswordsAwait(")
        val localTransfer = toLocal.indexOf("transfer.transfer(")
        assertTrue("MDBX 移出本地取消归档必须位于确认之后", localConfirmation >= 0 && localUnarchive > localConfirmation)
        assertTrue("MDBX 移出本地必须先取消归档再传输", localTransfer > localUnarchive)
        assertTrue("MDBX 移出本地必须按来源数据库恢复归档", toLocal.contains("groupBy { requireNotNull(it.mdbxDatabaseId) }"))
        assertTrue("MDBX 移出本地失败/取消必须 NonCancellable 恢复归档", toLocal.contains("val rollback = withContext(NonCancellable)"))
        assertTrue("MDBX 移出本地必须排除已提交删源的条目", toLocal.contains("restoreMdbxMoveArchivesByDatabase(transfer, archivedByDatabase, committedIds, expectedEntries)"))

        val support = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")
        val mixed = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveMixedSupport.kt"
        ).readText().replace("\r\n", "\n")
        val preflight = support.indexOf("viewModel.preflightMdbxFolderMoveAwait(")
        val inlineConfirmation = support.indexOf("sourceDeleteGate.confirmSourceDeletionOrAbort(inlineMoveReport)")
        assertTrue("内联汇总确认前必须先做 MDBX 预检", preflight >= 0 && inlineConfirmation > preflight)
        val preUnarchive = Regex("""unarchivePasswordsAwait\([^)]*\)\s+viewModel\.move(?:PasswordsTo(?:Mdbx|Bitwarden)|MdbxPasswordsToMonicaCategoryAwait)""")
        assertFalse("UI 不得在 VM 预检/确认前取消归档", preUnarchive.containsMatchIn(support))
        assertFalse("混合漏斗不得在 VM 预检/确认前取消归档", preUnarchive.containsMatchIn(mixed))
    }

    @Test
    fun `secure item batch preflights the whole selection before any move`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val batch = viewModel.substringAfter("private suspend fun transferSecureItemsToMdbx(")
            .substringBefore("private fun prepareSecureItemDataForMdbx(")
        val preflight = batch.indexOf("val preflight = transfer.preflight(transferable, target, folderId, copy)")
        val sameVaultWrite = batch.indexOf("secureRepository.updateItems(")
        val crossVaultTransfer = batch.indexOf("transfer.item(source, target, folderId, copy)")
        assertTrue("secure-item 批量移动必须先整批预检", preflight >= 0)
        assertTrue("整批预检必须先于同库写入", sameVaultWrite > preflight)
        assertTrue("整批预检必须先于首个跨库传输", crossVaultTransfer > preflight)
        assertTrue(batch.contains("MdbxSecureItemBatchResult(0, items.size)"))
    }

    @Test
    fun `cancellation is rethrown and bound totp documentation matches the new boundary`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val keepassMove = viewModel.substringAfter("suspend fun moveKeePassPasswordsToMonicaCategoryAwait(")
            .substringBefore("fun movePasswordsToKeePassDatabase(")
        assertTrue("KeePass move 不得吞掉取消", keepassMove.contains("catch (cancelled: CancellationException)"))
        assertTrue("KeePass move 必须重抛取消", keepassMove.contains("throw cancelled"))
        assertFalse("KeePass move 不得使用 runCatching 吞取消", keepassMove.contains("runCatching"))
        assertFalse("绑定 TOTP 文档不得再声称本轮不修复", viewModel.contains("本轮不修复"))
        assertTrue("绑定 TOTP 文档应说明 preflight 边界", viewModel.contains("DatabaseManagerRepository.preflightTransfer"))
    }

    @Test
    fun `native lost replies are reconciled through durable receipts`() {
        val journaled = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxJournaledNativeWrite.kt"
        ).readText().replace("\r\n", "\n")
        val batch = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/MdbxNativeManagerBatch.kt"
        ).readText().replace("\r\n", "\n")
        val native = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/Mdbx2Repository.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue("已存 receipt 必须回报完成 id", journaled.contains("if (pending.requestHash == requestHash) {\n                        notifyCommitted()"))
        assertTrue("空 plan 必须作为已完成 no-op 回报", journaled.contains("// The requested native state was already satisfied; this is a completed no-op.\n                notifyCommitted()"))
        assertTrue("丢回包必须核对 receipt", journaled.contains("vault.getOperationReceipt(pending.operationId) != null") && journaled.contains("if (committed) notifyCommitted()"))
        assertTrue("批量删源丢回包必须核对 receipt", batch.contains("vault.getOperationReceipt(operation)") && batch.contains("if (receipt == null) throw error"))
        assertTrue("portable 原生删源必须复用可恢复 journal", native.contains("journaledMdbxWrite(appContext, securityManager, sessions, databaseId, \"manager-delete\""))
        assertTrue("同库管理器移动必须复用可恢复 journal", native.contains("managerBatch.move(databaseId, listOf(value), folder, onSourceCommitted)"))
        assertTrue("receipt 无法核对时必须标记不确定", journaled.contains("throw MdbxNativeCommitStateUnknownException(error)") && batch.contains("throw MdbxNativeCommitStateUnknownException(error)"))
    }

    @Test
    fun `fully committed same vault bookkeeping failure does not abort remaining work`() {
        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val move = viewModel.substringAfter("suspend fun movePasswordsToMdbxFoldersAwait(")
            .substringBefore("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
        assertTrue(move.contains("if (error.completed == error.total)"))
        assertTrue(move.contains("transfer.transfer(crossStore, target, folderIdsByPasswordId,"))
        assertTrue("全量原生提交后只需尽力刷新投影", move.contains("transfer.refreshAfterCommit(databaseId)"))
    }

    @Test
    fun `post commit projection refresh reuses the authenticated security manager`() {
        val listTransfer = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxListTransfer.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue("投影刷新必须复用当前请求的 SecurityManager", listTransfer.contains("repo.security, backgroundOnly = true"))
        assertFalse("投影刷新不得新建未认证的 SecurityManager", listTransfer.contains("SecurityManager(app), backgroundOnly = true"))
    }

    @Test
    fun `portable transfer normalizes nested local ciphertext before native import`() {
        val portable = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerPortable.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue("迁移前必须递归解开本地多层密文", portable.contains("managerDecryptStoredSensitiveValue(repo, original.password)"))
        assertTrue("递归解密仅适用于本地 Room 来源", portable.contains("val normalizeLocalSensitiveValues = source.database.kind == ImportDestinationKind.LOCAL"))
        assertTrue("递归解密必须有上限", portable.contains("repeat(8)"))
        assertTrue("无法解开的本地密文必须拒绝迁移", portable.contains("Local ciphertext nesting exceeds portable transfer limit"))
    }

    @Test
    fun `database manager keeps committed transfer result when projection refresh fails`() {
        val manager = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerRepository.kt"
        ).readText().replace("\r\n", "\n")
        val screen = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/screens/DatabaseManagerScreen.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue("删源已提交的后续失败必须计为完成", manager.contains("if (error is PortableTransferSourceCommittedException)") && manager.contains("if (completed == completedBeforeRow) completed++"))
        assertTrue("管理器投影刷新失败不得覆盖 transfer report", screen.contains("Projection refresh failed") && screen.contains("report = repo.transfer("))
        assertTrue("管理器取消后必须保留已完成 report", screen.contains("DatabaseManagerTransferCancelledException") && screen.contains("report = cancelled.report"))
    }

    @Test
    fun `unknown native state is not folded into retained or failed counts`() {
        val manager = projectFile(
            "app/src/main/java/takagi/ru/monica/repository/DatabaseManagerRepository.kt"
        ).readText().replace("\r\n", "\n")
        val listTransfer = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/MdbxListTransfer.kt"
        ).readText().replace("\r\n", "\n")
        val mixed = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveMixedSupport.kt"
        ).readText().replace("\r\n", "\n")
        val support = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(manager.contains("catch (error: MdbxNativeCommitStateUnknownException)"))
        assertTrue(manager.contains("DatabaseManagerTransferReportedException"))
        assertTrue(listTransfer.contains("is MdbxNativeCommitStateUnknownException -> failure"))
        assertTrue(listTransfer.contains("DatabaseManagerTransferReportedException"))
        assertTrue(listTransfer.contains("uncertainIds.forEach(onPasswordUncertain)"))
        assertTrue(mixed.contains("throwIfPasswordMoveRollbackIncomplete(error)"))
        assertTrue(support.contains("findMdbxNativeCommitStateUnknown(error) != null"))
    }

    @Test
    fun `partial batch transfer keeps completed and source deletion counts separate`() {
        val error = PasswordMovePartialSourcesException(
            completed = 3,
            total = 5,
            sourceDeleteFailed = true,
            cause = IllegalStateException("synthetic failure"),
            sourceDeleted = 2,
            sourceTotal = 4,
        )
        assertEquals(3, error.completed)
        assertEquals(5, error.total)
        assertEquals(2, error.sourceDeleted)
        assertEquals(4, error.sourceTotal)
        assertTrue(error.sourceDeleteFailed)

        val mixed = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveMixedSupport.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(mixed.contains("catch (error: PasswordMovePartialSourcesException)"))
        assertTrue(mixed.contains("error.sourceDeleted"))
        assertTrue(mixed.contains("error.sourceTotal - error.sourceDeleted"))

        val support = projectFile(
            "app/src/main/java/takagi/ru/monica/ui/password/PasswordBatchMoveSupport.kt"
        ).readText().replace("\r\n", "\n")
        assertTrue(support.contains("catch (error: PasswordMovePartialSourcesException)"))
        assertTrue(support.contains("MixedPasswordBatchMoveResult("))

        val viewModel = projectFile(
            "app/src/main/java/takagi/ru/monica/viewmodel/PasswordViewModel.kt"
        ).readText().replace("\r\n", "\n")
        val mdbxMove = viewModel.substringAfter("suspend fun movePasswordsToMdbxFoldersAwait(")
            .substringBefore("suspend fun moveMdbxPasswordsToMonicaCategoryAwait(")
        assertTrue(mdbxMove.contains("error.completed + sameVaultCompleted"))
        assertTrue(mdbxMove.contains("sourceDeleted = error.sourceDeleted"))
        assertTrue(mdbxMove.contains("completed = sameVaultCompleted"))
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

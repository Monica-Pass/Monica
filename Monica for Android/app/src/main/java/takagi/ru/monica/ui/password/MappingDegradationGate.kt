package takagi.ru.monica.ui.password

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.FieldOutcome
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport
import takagi.ru.monica.domain.entrymapping.MonicaLocalTarget
import takagi.ru.monica.domain.entrymapping.VaultWriteTarget
import takagi.ru.monica.keepass.KeePassMonicaPasswordStore
import takagi.ru.monica.repository.MdbxNativeCommitStateUnknownException
import takagi.ru.monica.repository.PasswordMoveBindingRestoreResult
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.collectEntryMappingDegradationReport
import takagi.ru.monica.viewmodel.PasswordViewModel

/**
 * 删源前确认门（U7/KTD-6/R8）：共享门助手 = 报告计算 + 确认挂起 + 按流回滚。
 * 三条移动执行路径（漏斗、passwords-only 内联分支、附件拆分路径）与复制漏斗统一调用。
 */

/** 确认取消或删源前再核验中止：整批中止、源保留（R8/R-C 结果面文案锚点）。 */
class PasswordMoveAbortedSourcesPreservedException(message: String) : IllegalStateException(message)

/** 确认后删源失败：目标保留、源保留，必须呈现到结果面而非仅日志（R-C）。 */
class PasswordMoveSourceDeleteFailedException(message: String) : IllegalStateException(message)

/** 回滚无法恢复全部原始条目状态：不得继续呈现“源已完整保留”的中止文案。 */
internal class PasswordMoveRollbackIncompleteException(
    val result: PasswordMoveBindingRestoreResult,
) : IllegalStateException(
    "Move rollback incomplete; restored=${result.restoredEntryIds.size}, " +
        "alreadyRestored=${result.alreadyRestoredEntryIds.size}, failed=${result.failures.size}",
)

internal class PasswordMoveSourceStateUnknownException(
    cause: Throwable,
) : IllegalStateException(cause.message, cause)

/** Result-based batch paths must not downgrade this warning to an ordinary failed count. */
internal fun throwIfPasswordMoveRollbackIncomplete(error: Throwable?) {
    findPasswordMoveRollbackIncomplete(error)?.let { throw it }
    findMdbxNativeCommitStateUnknown(error)?.let {
        throw PasswordMoveSourceStateUnknownException(it)
    }
}

internal fun findPasswordMoveRollbackIncomplete(error: Throwable?): PasswordMoveRollbackIncompleteException? =
    findInThrowableChain(error) { it is PasswordMoveRollbackIncompleteException }
        as? PasswordMoveRollbackIncompleteException

internal fun findMdbxNativeCommitStateUnknown(error: Throwable?): MdbxNativeCommitStateUnknownException? =
    findInThrowableChain(error) { it is MdbxNativeCommitStateUnknownException }
        as? MdbxNativeCommitStateUnknownException

private fun findInThrowableChain(
    error: Throwable?,
    predicate: (Throwable) -> Boolean,
): Throwable? {
    val seen = mutableSetOf<Throwable>()
    fun visit(current: Throwable?): Throwable? {
        if (current == null || !seen.add(current)) return null
        if (predicate(current)) return current
        current.suppressed.forEach { suppressed ->
            visit(suppressed)?.let { return it }
        }
        return visit(current.cause)
    }
    return visit(error)
}

/** 门挂起提示（沿 `AttachmentAwareMovePrompt` 的 CompletableDeferred<Boolean> 模式）。 */
enum class MappingTransferDecision { CANCEL, OMIT, PRESERVE }

data class MappingDegradationGatePrompt(
    val summary: MappingDegradationSummary,
    val isCopy: Boolean,
    val canPreserve: Boolean,
    val response: CompletableDeferred<MappingTransferDecision>,
    val reviewingBoundNotes: Boolean = false,
)

/**
 * 组合宿主持有的确认门状态：宿主渲染 [MappingDegradationConfirmDialog]；
 * 执行流经 [awaitSourceDeleteConfirmation] 挂起。任何 dismissal 路由（返回键、
 * 点遮罩、取消按钮、宿主因自动锁定离开组合）一律 complete(false) = 中止。
 */
class MappingDegradationGate(private val lockGeneration: StateFlow<Long> = SessionManager.lockGeneration) {
    private val promptMutex = Mutex()

    var prompt by mutableStateOf<MappingDegradationGatePrompt?>(null)
        internal set

    /** 降级为空 → 不弹确认直达（返回 true）；否则挂起等待用户决策。 */
    suspend fun awaitSourceDeleteConfirmation(report: MappingDegradationReport): Boolean {
        if (report.isEmpty) return true
        return review(report, isCopy = false, canPreserve = false) == MappingTransferDecision.OMIT
    }

    internal suspend fun review(report: MappingDegradationReport, isCopy: Boolean, canPreserve: Boolean): MappingTransferDecision {
        require(!report.isEmpty)
        val generation = lockGeneration.value
        return promptMutex.withLock {
            if (generation != lockGeneration.value) return@withLock MappingTransferDecision.CANCEL
            val response = CompletableDeferred<MappingTransferDecision>()
            prompt = MappingDegradationGatePrompt(
                summary = buildMappingDegradationSummary(report),
                isCopy = isCopy,
                canPreserve = canPreserve,
                response = response,
                reviewingBoundNotes = report.reviewingBoundNotes,
            )
            try {
                // A lock can stop Compose frames before the dialog's onDispose is called.
                coroutineScope {
                    val revocation = launch(start = CoroutineStart.UNDISPATCHED) {
                        lockGeneration.first { it != generation }
                        response.complete(MappingTransferDecision.CANCEL)
                    }
                    try {
                        val decision = response.await()
                        check(decision != MappingTransferDecision.PRESERVE || canPreserve)
                        if (generation == lockGeneration.value) decision else MappingTransferDecision.CANCEL
                    } finally {
                        revocation.cancel()
                    }
                }
            } finally {
                prompt = null
            }
        }
    }
}

/** Reuse approval only for the exact entry/role/format scope already presented. */
class PasswordMoveSourceDeleteGate(
    private val reviewDecision: (suspend (MappingDegradationReport, Boolean, Boolean) -> MappingTransferDecision)? = null,
    private val confirmDecision: suspend (MappingDegradationReport) -> Boolean,
) {
    internal var reviewedNotes: takagi.ru.monica.repository.ReviewedBitwardenNotes? = null
    private val mutex = Mutex()
    private val approved = mutableSetOf<Triple<Long, EntryFieldRole, VaultWriteTarget>>()
    private var aborted = false

    internal suspend fun reviewBeforeWrite(report: MappingDegradationReport, isCopy: Boolean, canPreserve: Boolean): MappingTransferDecision {
        require(!report.isEmpty)
        return mutex.withLock {
            if (aborted) return@withLock MappingTransferDecision.CANCEL
            val result = reviewDecision?.invoke(report, isCopy, canPreserve)
                ?: if (confirmDecision(report)) MappingTransferDecision.OMIT else MappingTransferDecision.CANCEL
            when (result) {
                MappingTransferDecision.CANCEL -> aborted = true
                MappingTransferDecision.OMIT -> if (!isCopy) report.degradations.forEach {
                    approved += Triple(it.entryId, it.role, it.target)
                }
                MappingTransferDecision.PRESERVE -> {
                    check(canPreserve)
                    if (report.reviewingBoundNotes && !isCopy) report.degradations.forEach {
                        approved += Triple(it.entryId, it.role, it.target)
                    }
                }
            }
            result
        }
    }

    suspend fun confirm(report: MappingDegradationReport): Boolean = mutex.withLock {
        if (aborted) return@withLock false
        val pending = report.degradations.filter {
            Triple(it.entryId, it.role, it.target) !in approved
        }
        if (pending.isEmpty()) return@withLock true
        val confirmed = try {
            confirmDecision(MappingDegradationReport(pending))
        } catch (cancelled: CancellationException) {
            aborted = true
            throw cancelled
        }
        if (!confirmed) {
            aborted = true
            return@withLock false
        }
        pending.forEach { approved += Triple(it.entryId, it.role, it.target) }
        true
    }
}

/**
 * R8 判定：非空降级必须先经确认门；门缺失按保守方向视为未确认（调用方中止）。
 * 降级为空 → 直达删源。
 */
internal suspend fun PasswordMoveSourceDeleteGate?.confirmSourceDeletionOrAbort(
    report: MappingDegradationReport,
): Boolean = this?.confirm(report) ?: report.isEmpty

/**
 * 注册中心降级报告计算（U6 纯函数的 VM 装配）：侧表出现集合经 [PasswordViewModel]
 * 加载（自定义字段行 + 历史行，UI/VM 层不触 DAO 细节）。仅 Notice 结局收录、
 * 记录无值（R5）；复制漏斗与三条移动路径统一调用，保证同一语义同结局（R7）。
 *
 * 目标映射声明不含任何 Notice 结局且不存在源侧专有历史时，报告恒为空——提前返回
 * 空报告，避免为可判定为空的报告做逐条目侧表读取。KDBX 原库历史无法物化到
 * Monica 本地，即使本地映射的历史角色为通道，也按源侧实际历史补一条 Notice。
 */
suspend fun collectPasswordMappingDegradationReport(
    viewModel: PasswordViewModel,
    writeTarget: VaultWriteTarget,
    sources: List<PasswordEntry>,
): MappingDegradationReport {
    if (sources.isEmpty()) return MappingDegradationReport.EMPTY
    val mapping = viewModel.entryFieldMappingRegistry.requireMappingFor(writeTarget)
    val sourceOnlyHistoryNotice = writeTarget in setOf(MonicaLocalTarget, takagi.ru.monica.domain.entrymapping.BitwardenTarget) &&
        sources.any { KeePassMonicaPasswordStore.isUiId(it.id) }
    if (mapping.declarations.values.none { it is FieldOutcome.Notice } && !sourceOnlyHistoryNotice) {
        return MappingDegradationReport.EMPTY
    }
    val historyBySource = sources.associate { source ->
        source.id to viewModel.getPasswordHistoryRowsForMappingReport(source.id)
    }
    val additionalNoticeRolesByEntry = if (sourceOnlyHistoryNotice) {
        sources.associate { source ->
            source.id to if (KeePassMonicaPasswordStore.isUiId(source.id) &&
                !historyBySource[source.id].isNullOrEmpty()
            ) {
                setOf(EntryFieldRole.PASSWORD_HISTORY)
            } else {
                emptySet()
            }
        }
    } else {
        emptyMap()
    }
    return collectEntryMappingDegradationReport(
        registry = viewModel.entryFieldMappingRegistry,
        writeTarget = writeTarget,
        sources = sources,
        customFieldsBySource = viewModel.getCustomFieldsByEntryIds(sources.map(PasswordEntry::id)),
        historyBySource = historyBySource,
        additionalNoticeRolesByEntry = additionalNoticeRolesByEntry,
    )
}

/** 执行流持有的删源确认门与组合宿主门状态的桥接（宿主侧统一经此构造）。 */
fun MappingDegradationGate.asSourceDeleteGate(): PasswordMoveSourceDeleteGate =
    PasswordMoveSourceDeleteGate(reviewDecision = ::review) { report -> awaitSourceDeleteConfirmation(report) }

/** 降级确认门对话框宿主：三处宿主（Sheet/ListContent/VaultV2Pane）统一渲染。 */
@Composable
fun MappingDegradationGateHost(gate: MappingDegradationGate) {
    gate.prompt?.let { gatePrompt ->
        // onDismissRequest 与取消按钮都走 complete(false)，与宿主因自动锁定离开
        // 组合时的 DisposableEffect 兜底同一条取消/回滚路径（R8）。
        MappingDegradationConfirmDialog(
            prompt = gatePrompt,
            onConfirm = { decision -> gatePrompt.response.complete(decision) },
            onDismiss = { gatePrompt.response.complete(MappingTransferDecision.CANCEL) },
        )
    }
}

/** 结果面失败文案映射（R-C）：中止与删源失败呈现"源保留"类文案，其余浮现原始消息。 */
fun passwordMoveFailureDetail(context: Context, error: Exception): String {
    findPasswordMoveRollbackIncomplete(error)?.let {
        return context.getString(R.string.entry_mapping_move_rollback_incomplete)
    }
    if (error is PasswordMoveSourceStateUnknownException || findMdbxNativeCommitStateUnknown(error) != null) {
        return context.getString(R.string.entry_mapping_move_rollback_incomplete)
    }
    return when (error) {
        is PasswordMoveAbortedSourcesPreservedException ->
            context.getString(R.string.entry_mapping_move_aborted_sources_preserved)
        is PasswordMoveSourceDeleteFailedException ->
            context.getString(R.string.entry_mapping_move_source_delete_failed)
        else -> error.message ?: error::class.java.simpleName
    }
}

/** 取消/中止后的按流回滚记录（KTD-6：回滚按流选择，R-B）。 */
internal sealed interface PasswordMovePartRollback {
    /** copy 型部分：已建目标条目 id（`rollbackPasswordTransferTargetAwait` 通道）。 */
    data class CopiedTargets(val targetEntryIds: List<Long>) : PasswordMovePartRollback

    /**
     * rebind 型部分：移动前的原始 Room 行（逐行尽力恢复通道）。
     * rebind 流严禁走删行回滚——同 id 重写下 Room 行即源本体。
     */
    data class RebindingOriginals(val originals: List<PasswordEntry>) : PasswordMovePartRollback
}

/** 按各部分的流型执行回滚：copy 型清目标、rebind 型还原移动前绑定。 */
internal suspend fun rollbackPasswordMoveParts(
    parts: List<PasswordMovePartRollback>,
    rollbackCopiedTarget: suspend (Long) -> Unit,
    restoreRebindingOriginals: suspend (List<PasswordEntry>) -> Unit,
) {
    parts.forEach { part ->
        when (part) {
            is PasswordMovePartRollback.CopiedTargets ->
                part.targetEntryIds.forEach { targetId -> rollbackCopiedTarget(targetId) }

            is PasswordMovePartRollback.RebindingOriginals ->
                if (part.originals.isNotEmpty()) {
                    restoreRebindingOriginals(part.originals)
                }
        }
    }
}

/** rebind 型移动删源收尾的结局。 */
internal enum class PasswordRebindingMoveOutcome {
    /** 删源完成，移动闭环。 */
    SOURCE_DELETED,

    /** 删源前再核验失败且全部绑定已还原：源保留（双保留）。 */
    ABORTED_SOURCES_PRESERVED,

    /** 确认后删源执行失败：目标保留、源保留；调用方必须呈现到结果面（R-C）。 */
    SOURCE_DELETE_FAILED,
}

/**
 * rebind 型移动的删源收尾编排（R-C）：rebind 与目标侧迁移完成后调用——删源前重新
 * 核验（会话有效 + 逐条目新鲜度，既有先例 `check(store.get(source.id) == source)`），
 * 失败则还原移动前绑定并中止（双保留，绝不出现"源已删目标未建"）；删源失败返回
 * [PasswordRebindingMoveOutcome.SOURCE_DELETE_FAILED]（目标保留、源保留，不回滚目标）。
 */
internal suspend fun finishRebindingPasswordMoveWithVerifiedSourceDelete(
    restoreOriginals: suspend () -> PasswordMoveBindingRestoreResult,
    verifySourcesFreshForDeletion: suspend () -> Boolean,
    deleteSources: suspend () -> Boolean,
): PasswordRebindingMoveOutcome {
    val fresh = try {
        verifySourcesFreshForDeletion()
    } catch (cancelled: CancellationException) {
        restoreOriginalsAfterVerificationFailure(restoreOriginals)?.let(cancelled::addSuppressed)
        throw cancelled
    } catch (error: Exception) {
        restoreOriginalsAfterVerificationFailure(restoreOriginals)?.let(error::addSuppressed)
        throw error
    }
    if (!fresh) {
        val rollback = withContext(NonCancellable) { restoreOriginals() }
        if (!rollback.isComplete) throw PasswordMoveRollbackIncompleteException(rollback)
        return PasswordRebindingMoveOutcome.ABORTED_SOURCES_PRESERVED
    }
    return if (deleteSources()) {
        PasswordRebindingMoveOutcome.SOURCE_DELETED
    } else {
        PasswordRebindingMoveOutcome.SOURCE_DELETE_FAILED
    }
}

private suspend fun restoreOriginalsAfterVerificationFailure(
    restoreOriginals: suspend () -> PasswordMoveBindingRestoreResult,
): Throwable? = withContext(NonCancellable) {
    try {
        val rollback = restoreOriginals()
        if (rollback.isComplete) null else PasswordMoveRollbackIncompleteException(rollback)
    } catch (cancelled: CancellationException) {
        cancelled
    } catch (error: Exception) {
        error
    }
}

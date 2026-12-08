package takagi.ru.monica.ui

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.credentialexchange.ImportDestinationKind
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.domain.entrymapping.EntryFieldRole
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport
import takagi.ru.monica.repository.DatabaseManagerLocation
import takagi.ru.monica.repository.DatabaseManagerRepository
import takagi.ru.monica.repository.ReviewedKeePassHistoryTransfer
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.ui.password.MappingTransferDecision
import takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate
import takagi.ru.monica.ui.password.collectPasswordMappingDegradationReport
import takagi.ru.monica.utils.KeePassKdbxService
import takagi.ru.monica.viewmodel.PasswordViewModel

/** True only when the independent preservation writer has completed. OMIT alone may continue
 * into the original format-specific operation; copying never authorizes removing a source. */
internal suspend fun reviewPasswordTransferBeforeWrite(
    context: Context, viewModel: PasswordViewModel, gate: PasswordMoveSourceDeleteGate?,
    target: UnifiedMoveCategoryTarget, overrides: Map<Long, UnifiedMoveCategoryTarget>,
    entries: List<PasswordEntry>, action: UnifiedMoveAction, passwordOnly: Boolean,
): Boolean {
    if (resolvePasswordBatchMoveTargetRouting(target).isArchiveTarget || entries.isEmpty()) return false
    val copy = action == UnifiedMoveAction.COPY
    val groups = entries.groupBy { passwordBatchTargetForEntry(it, target, overrides) }
        .mapValues { (destination, rows) -> rows.filter { it.passwordBatchStorageKey() != destination.passwordBatchStorageKey() } }
        .filterValues { it.isNotEmpty() }
    suspend fun report() = groups.entries.fold(MappingDegradationReport.EMPTY) { result, (destination, rows) ->
        result + collectPasswordMappingDegradationReport(viewModel, vaultWriteTargetFor(destination), rows)
    }
    val reviewed = report()
    if (reviewed.isEmpty) return false
    fun abort(): Nothing = throw PasswordMoveAbortedSourcesPreservedException("Transfer cancelled; originals retained")
    gate ?: abort()
    check(reviewed.degradations.none { it.role in setOf(EntryFieldRole.LINK_REFS, EntryFieldRole.BOUND_RELATIONS, EntryFieldRole.PASSKEY_BINDING) }) {
        "Unresolved record bindings cannot be transferred independently"
    }
    val repo = DatabaseManagerRepository(context)
    val rows = groups.values.flatten()
    val targets = groups.keys
    suspend fun stamp() = withContext(Dispatchers.IO) {
        check(SessionManager.isUnlocked.value)
        buildList<Any?> {
            add(SessionManager.lockGeneration.value)
            add(SecurityManager.dataReadGeneration.value)
            for (row in rows) {
                add(requireNotNull(viewModel.getRawPasswordEntryById(row.id)))
                add(viewModel.getPasswordHistoryRowsForMappingReport(row.id))
                add(viewModel.getCustomFieldsByEntryIdSync(row.id))
            }
            val kp = rows.mapNotNull { it.keepassDatabaseId } + targets.mapNotNull { when (it) {
                is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> it.databaseId
                is UnifiedMoveCategoryTarget.KeePassGroupTarget -> it.databaseId
                else -> null
            } }
            for (id in kp.distinct()) {
                check(repo.kdbx.isDatabaseUnlocked(id))
                add(KeePassKdbxService.nativeLockVersions.value[id])
                add(repo.kdbx.currentNativeSourceRevision(id))
            }
            val mdbx = rows.mapNotNull { it.mdbxDatabaseId } + targets.mapNotNull { when (it) {
                is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> it.databaseId
                is UnifiedMoveCategoryTarget.MdbxFolderTarget -> it.databaseId
                else -> null
            } }
            for (id in mdbx.distinct()) add(repo.browse(DatabaseManagerLocation(ImportDestination(ImportDestinationKind.MDBX, id))).revision)
            val bw = rows.mapNotNull { it.bitwardenVaultId } + targets.mapNotNull { when (it) {
                is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> it.vaultId
                is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> it.vaultId
                else -> null
            } }
            if (bw.isNotEmpty()) {
                val accounts = BitwardenRepository.getInstance(context)
                for (id in bw.distinct()) {
                    check(accounts.isVaultUnlocked(id))
                    add(accounts.getVaultSessionGeneration(id))
                }
            }
        }
    }
    val before = stamp()
    val only = targets.singleOrNull()
    val kpId = when (only) {
        is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> only.databaseId
        is UnifiedMoveCategoryTarget.KeePassGroupTarget -> only.databaseId
        else -> null
    }
    val group = only as? UnifiedMoveCategoryTarget.KeePassGroupTarget
    val plan = if (kpId != null && passwordOnly && rows.size == entries.size &&
        reviewed.degradations.all { it.role == EntryFieldRole.PASSWORD_HISTORY }) {
        ReviewedKeePassHistoryTransfer.prepare(context, kpId, group?.groupPath, group?.groupUuid, rows, copy)
    } else null
    val decision = gate.reviewBeforeWrite(reviewed, copy, canPreserve = plan != null)
    if (decision == MappingTransferDecision.CANCEL) abort()
    currentCoroutineContext().ensureActive()
    if (before != stamp() || report() != reviewed) abort()
    plan?.requireCurrent()
    return when (decision) {
        MappingTransferDecision.PRESERVE -> { checkNotNull(plan).execute(); true }
        MappingTransferDecision.OMIT -> false
        MappingTransferDecision.CANCEL -> abort()
    }
}

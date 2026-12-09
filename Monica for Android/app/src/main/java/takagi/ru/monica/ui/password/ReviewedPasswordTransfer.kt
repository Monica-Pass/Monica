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
import takagi.ru.monica.repository.ReviewedBitwardenNotes
import takagi.ru.monica.R
import takagi.ru.monica.domain.entrymapping.BitwardenTarget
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

/** True only when the independent writer has finished. A reviewed Bitwarden note travels
 * through the normal transfer so folder, attachment and copy/move decisions still apply. */
internal suspend fun reviewPasswordTransferBeforeWrite(
    context: Context, viewModel: PasswordViewModel, gate: PasswordMoveSourceDeleteGate?,
    target: UnifiedMoveCategoryTarget, overrides: Map<Long, UnifiedMoveCategoryTarget>,
    entries: List<PasswordEntry>, action: UnifiedMoveAction, passwordOnly: Boolean,
    movingNoteIds: Set<Long> = emptySet(),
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
    val repo = DatabaseManagerRepository(context)
    val rows = groups.values.flatten()
    val targets = groups.keys
    val byId = rows.associateBy { it.id }
    val localSources = rows.all { it.isLocalOnlyEntry() }
    val noteLinks = reviewed.degradations.filter {
        val row = byId.getValue(it.entryId)
        it.role == EntryFieldRole.LINK_REFS && it.target == BitwardenTarget && localSources &&
            row.boundNoteId != null && row.boundNoteId !in movingNoteIds && row.ssoRefEntryId == null && row.passkeyBindings.isBlank()
    }
    val remaining = MappingDegradationReport(reviewed.degradations - noteLinks.toSet())
    if (remaining.degradations.any { it.role in setOf(EntryFieldRole.LINK_REFS, EntryFieldRole.BOUND_RELATIONS, EntryFieldRole.PASSKEY_BINDING) }) {
        throw takagi.ru.monica.bitwarden.service.VaultTransferBlocked(context, R.string.transfer_binding_unresolved)
    }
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
    if (noteLinks.isNotEmpty()) {
        val vault = when (target) {
            is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> target.vaultId
            is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.vaultId
            else -> abort()
        }
        val notes = ReviewedBitwardenNotes.prepare(context, vault, noteLinks.map { byId.getValue(it.entryId) })
        val choice = gate.reviewBeforeWrite(MappingDegradationReport(noteLinks, reviewingBoundNotes = true), copy, notes.canPreserve)
        if (choice == MappingTransferDecision.CANCEL) abort()
        if (before != stamp() || report() != reviewed) abort()
        notes.requireCurrent()
        notes.choose(choice == MappingTransferDecision.PRESERVE)
        gate.reviewedNotes = notes
        if (remaining.isEmpty) return false
    }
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
    val decision = gate.reviewBeforeWrite(remaining, copy, canPreserve = plan != null)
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

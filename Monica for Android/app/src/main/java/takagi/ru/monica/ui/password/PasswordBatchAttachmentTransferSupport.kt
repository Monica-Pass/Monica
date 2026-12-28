package takagi.ru.monica.ui

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import takagi.ru.monica.R
import takagi.ru.monica.attachments.ui.attachmentErrorMessage
import kotlinx.coroutines.withTimeoutOrNull
import takagi.ru.monica.attachments.AttachmentContainer
import takagi.ru.monica.attachments.facade.AttachmentFacade
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.sync.syncForUserVisibleRequest
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.viewmodel.PasswordViewModel

internal data class PreparedPasswordBatchAttachments(
    val countsByPasswordId: Map<Long, Int>
) {
    val totalAttachmentCount: Int
        get() = countsByPasswordId.values.sum()

    fun countFor(passwordId: Long): Int = countsByPasswordId[passwordId] ?: 0
}

internal class PasswordBatchAttachmentTransferException(
    val failedPasswordCount: Int,
    cause: Throwable? = null
) : IllegalStateException("$failedPasswordCount password attachment transfers failed", cause)

internal class BitwardenBatchCompletionException(
    val unconfirmed: Int,
    val deleteFailures: Int,
    val attachmentFailures: Int,
    cause: Throwable?,
) : IllegalStateException("Bitwarden batch incomplete", cause) {
    val failedPasswordCount = unconfirmed + deleteFailures + attachmentFailures

    fun detail(context: Context): String = buildList {
        if (unconfirmed > 0) add(context.getString(R.string.transfer_sync_before_return))
        if (deleteFailures > 0) add(context.getString(R.string.entry_mapping_move_source_delete_failed))
        if (attachmentFailures > 0) add(context.getString(R.string.password_batch_attachment_failure,
            attachmentFailures, attachmentErrorMessage(context, cause ?: this@BitwardenBatchCompletionException)))
    }.joinToString("\n")
}

internal class BitwardenTransferConflict(message: String) : IllegalStateException(message)

// A second batch must not pass the same preflight before the first has persisted its rows.
private val activeTargets = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

internal suspend fun reserveBitwardenTransfer(
    context: Context,
    vaultId: Long,
    entries: List<PasswordEntry>,
    target: UnifiedMoveCategoryTarget,
    overrides: Map<Long, UnifiedMoveCategoryTarget>,
    isCopy: Boolean,
    viewModel: PasswordViewModel,
    repository: BitwardenRepository,
): () -> Unit {
    if (!activeTargets.add(vaultId)) {
        throw BitwardenTransferConflict(context.getString(R.string.sync_status_syncing_short))
    }
    try {
        val incoming = entries.filter { isCopy || it.bitwardenVaultId != vaultId }.map { entry ->
            val destination = passwordBatchTargetForEntry(entry, target, overrides)
            val raw = checkNotNull(viewModel.getRawPasswordEntryById(entry.id)) { context.getString(R.string.transfer_binding_changed) }
            check(!raw.isDeleted && raw.bitwardenVaultId == entry.bitwardenVaultId && raw.bitwardenCipherId == entry.bitwardenCipherId) {
                context.getString(R.string.transfer_binding_changed)
            }
            raw.copy(bitwardenFolderId = (destination as? UnifiedMoveCategoryTarget.BitwardenFolderTarget)?.folderId)
        }
        if (repository.hasTransferCollision(vaultId, incoming)) {
            throw BitwardenTransferConflict(context.getString(R.string.already_in_vault))
        }
        return { activeTargets.remove(vaultId) }
    } catch (error: Throwable) {
        activeTargets.remove(vaultId)
        throw error
    }
}

internal suspend fun preparePasswordBatchAttachments(
    context: Context,
    entries: List<PasswordEntry>,
    bitwardenVaults: List<BitwardenVault>,
    viewModel: PasswordViewModel,
    skipPasswordIds: Set<Long> = emptySet()
): PreparedPasswordBatchAttachments {
    val facade = AttachmentContainer.facade(context)
    val vaultsById = bitwardenVaults.associateBy(BitwardenVault::id)
    val counts = buildMap {
        entries.forEach { entry ->
            if (entry.id in skipPasswordIds) return@forEach
            val bitwardenContext = entry.bitwardenVaultId
                ?.let(vaultsById::get)
                ?.let { vault ->
                    viewModel.getAttachmentBitwardenContext(vault, entry.bitwardenCipherId)
                }
            val keepassContext = if (
                entry.keepassDatabaseId != null &&
                !entry.keepassEntryUuid.isNullOrBlank()
            ) {
                AttachmentFacade.KeePassContext(
                    databaseId = entry.keepassDatabaseId,
                    entryUuid = entry.keepassEntryUuid
                )
            } else {
                null
            }
            put(
                entry.id,
                try {
                    facade.ensureAttachmentsReadyForTransfer(
                        passwordId = entry.id,
                        bitwardenContext = bitwardenContext,
                        keepassContext = keepassContext
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    throw PasswordBatchAttachmentTransferException(1, error)
                }
            )
        }
    }
    return PreparedPasswordBatchAttachments(counts)
}

internal suspend fun completePasswordBatchBitwardenAttachments(
    context: Context,
    idPairs: List<Pair<Long, Long>>,
    sourceEntries: List<PasswordEntry>,
    targetVault: BitwardenVault,
    preparedAttachments: PreparedPasswordBatchAttachments,
    isMove: Boolean,
    viewModel: PasswordViewModel,
    bitwardenRepository: BitwardenRepository
): Int {
    val sourcesById = sourceEntries.associateBy(PasswordEntry::id)
    val incoming = idPairs.filterNot { (sourceId, targetId) ->
        val source = sourcesById[sourceId]
        isMove && sourceId == targetId && source?.bitwardenVaultId == targetVault.id &&
            !source.bitwardenCipherId.isNullOrBlank()
    }
    if (incoming.isEmpty()) return 0

    // The coordinator reports vault-wide failures (including other items). Only a committed
    // binding for this target can acknowledge its create, even when the subsequent pull failed.
    val generation = bitwardenRepository.getVaultSessionGeneration(targetVault.id)
    fun current() = bitwardenRepository.isVaultUnlocked(targetVault.id) &&
        bitwardenRepository.getVaultSessionGeneration(targetVault.id) == generation
    try {
        bitwardenRepository.syncForUserVisibleRequest(targetVault.id, "password-batch-attachment-transfer")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // A lost response can follow a successful write. Check the stored acknowledgements below.
    }
    val targetIds = incoming.map { it.second }.distinct()
    var targets = bitwardenRepository.transferTargets(targetVault.id, targetIds)
    if (targets.size < targetIds.size && current()) {
        // A merged foreground request can finish before the owning sync. One deadline per batch.
        withTimeoutOrNull(15_000L) {
            while (targets.size < targetIds.size && current()) {
                delay(300L)
                targets = bitwardenRepository.transferTargets(targetVault.id, targetIds)
            }
        }
    }
    var unconfirmed = 0
    var deleteFailures = 0
    var attachmentFailures = 0
    var firstFailure: Throwable? = null
    var copiedAttachmentCount = 0
    val sourceVaultsNeedingDelete = linkedSetOf<Long>()
    val facade by lazy { AttachmentContainer.facade(context) }
    for ((sourceId, targetId) in incoming) {
        val sourceEntry = sourcesById[sourceId]
        val targetCipherId = targets[targetId]
        if (sourceEntry == null || targetCipherId == null || !current()) {
            // Leave pending rows intact. Their create receipt may already exist on the server.
            unconfirmed++
            continue
        }
        val expected = preparedAttachments.countFor(sourceId)
        if (expected > 0) try {
            val targetContext = viewModel.getAttachmentBitwardenContext(targetVault, targetCipherId)
                ?: error("Bitwarden attachment session is unavailable")
            val count = facade.copyAttachmentsToBitwardenEntry(
                sourcePasswordId = sourceId,
                targetPasswordId = targetId,
                targetContext = targetContext
            )
            check(count == expected) {
                "Bitwarden attachment copy is incomplete"
            }
            copiedAttachmentCount += count

            if (isMove && sourceId == targetId && sourceEntry.mdbxDatabaseId != null) {
                check(current() && bitwardenRepository.transferTargets(targetVault.id, listOf(targetId))[targetId] == targetCipherId)
                facade.removeAttachmentsFromMdbxSource(sourceEntry)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (firstFailure == null) firstFailure = error
            attachmentFailures++
            // Sync may have matched an existing remote login. Never trash a cipher on this evidence alone.
            continue
        }

        // A free-account split may have copied this item without attachments. Keep its source.
        if (!isMove || sourceId != targetId) continue
        val sourceVaultId = sourceEntry.bitwardenVaultId ?: continue
        val sourceCipherId = sourceEntry.bitwardenCipherId?.takeIf(String::isNotBlank) ?: continue
        if (sourceVaultId == targetVault.id) continue
        if (!current() || !bitwardenRepository.isVaultUnlocked(sourceVaultId) ||
            bitwardenRepository.transferTargets(targetVault.id, listOf(targetId))[targetId] != targetCipherId) {
            deleteFailures++
            continue
        }
        val queued = bitwardenRepository.queueTransferredCipherDelete(
            vaultId = sourceVaultId,
            cipherId = sourceCipherId,
            // This row now belongs to the destination. Do not cancel its pending operations.
            entryId = null,
            reviewedRevision = sourceEntry.bitwardenRevisionDate
        )
        if (queued.isSuccess) sourceVaultsNeedingDelete += sourceVaultId else deleteFailures++
    }
    sourceVaultsNeedingDelete.forEach(bitwardenRepository::requestLocalMutationSync)
    if (unconfirmed + deleteFailures + attachmentFailures > 0) {
        throw BitwardenBatchCompletionException(unconfirmed, deleteFailures, attachmentFailures, firstFailure)
    }
    return copiedAttachmentCount
}

internal suspend fun completePasswordBatchLocalOrKeePassAttachmentCopies(
    context: Context,
    idPairs: List<Pair<Long, Long>>,
    target: UnifiedMoveCategoryTarget,
    preparedAttachments: PreparedPasswordBatchAttachments,
    viewModel: PasswordViewModel
): Int {
    if (idPairs.isEmpty()) return 0
    val facade = AttachmentContainer.facade(context)
    var copiedAttachmentCount = 0
    var failedPasswordCount = 0
    var firstFailure: Throwable? = null
    idPairs.forEach { (sourceId, targetId) ->
        val expectedCount = preparedAttachments.countFor(sourceId)
        if (expectedCount <= 0) return@forEach
        val copiedCount = try {
            val count = when (target) {
                UnifiedMoveCategoryTarget.Uncategorized,
                is UnifiedMoveCategoryTarget.MonicaCategory,
                is UnifiedMoveCategoryTarget.MdbxDatabaseTarget,
                is UnifiedMoveCategoryTarget.MdbxFolderTarget ->
                    facade.cloneAttachmentsToNewParent(sourceId, targetId)

                is UnifiedMoveCategoryTarget.KeePassDatabaseTarget,
                is UnifiedMoveCategoryTarget.KeePassGroupTarget -> {
                    val targetEntry = viewModel.getPasswordEntryById(targetId)
                        ?: error("KeePass target password is missing")
                    val targetDatabaseId = targetEntry.keepassDatabaseId
                        ?: error("KeePass target database is missing")
                    val targetEntryUuid = targetEntry.keepassEntryUuid?.takeIf(String::isNotBlank)
                        ?: error("KeePass target entry is not ready")
                    facade.copyAttachmentsToKeePassEntry(
                        sourcePasswordId = sourceId,
                        targetPasswordId = targetId,
                        targetDatabaseId = targetDatabaseId,
                        targetEntryUuid = targetEntryUuid
                    )
                }

                is UnifiedMoveCategoryTarget.BitwardenVaultTarget,
                is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> 0
            }
            check(count == expectedCount) {
                "Attachment copy is incomplete for password $sourceId"
            }
            count
        } catch (error: Throwable) {
            runCatching { viewModel.rollbackPasswordTransferTargetAwait(targetId) }
            if (error is CancellationException) throw error
            if (firstFailure == null) firstFailure = error
            failedPasswordCount += 1
            return@forEach
        }
        copiedAttachmentCount += copiedCount
    }
    if (failedPasswordCount > 0) {
        throw PasswordBatchAttachmentTransferException(failedPasswordCount, firstFailure)
    }
    return copiedAttachmentCount
}

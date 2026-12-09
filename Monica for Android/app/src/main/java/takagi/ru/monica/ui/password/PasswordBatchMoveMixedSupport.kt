package takagi.ru.monica.ui

import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.LocalMdbxDatabase

import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.LocalKeePassDatabase
import takagi.ru.monica.data.PasskeyEntry
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordPageContentType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.data.bitwarden.BitwardenPendingOperation
import takagi.ru.monica.data.isKeePassOwned
import takagi.ru.monica.data.isLocalOnlyItem
import takagi.ru.monica.domain.entrymapping.MappingDegradationReport
import takagi.ru.monica.notes.domain.NoteContentCodec
import takagi.ru.monica.passkey.PasskeyPrivateKeyStore
import takagi.ru.monica.passkey.PasskeyBatchMoveExecutor
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.ui.components.UnifiedMoveAction
import takagi.ru.monica.ui.components.UnifiedMoveCategoryTarget
import takagi.ru.monica.util.TotpDataResolver
import takagi.ru.monica.viewmodel.PasswordViewModel
import takagi.ru.monica.viewmodel.BankCardViewModel
import takagi.ru.monica.viewmodel.BillingAddressViewModel
import takagi.ru.monica.viewmodel.DocumentViewModel
import takagi.ru.monica.viewmodel.NoteViewModel
import takagi.ru.monica.viewmodel.PasskeyViewModel
import takagi.ru.monica.viewmodel.TotpViewModel
import takagi.ru.monica.ui.password.PasswordAggregateListItemUi
import takagi.ru.monica.ui.password.PasswordAggregateWalletItemType
import takagi.ru.monica.ui.password.PasswordMoveAbortedSourcesPreservedException
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteFailedException
import takagi.ru.monica.viewmodel.PasswordMovePartialSourcesException
import takagi.ru.monica.ui.password.PasswordMoveRollbackIncompleteException
import takagi.ru.monica.ui.password.PasswordMoveSourceStateUnknownException
import takagi.ru.monica.ui.password.PasswordMoveSourceDeleteGate
import takagi.ru.monica.ui.password.collectPasswordMappingDegradationReport
import takagi.ru.monica.ui.password.confirmSourceDeletionOrAbort
import takagi.ru.monica.ui.password.throwIfPasswordMoveRollbackIncomplete

internal data class PasswordBatchAggregateSelection(
    val bankCards: List<SecureItem> = emptyList(),
    val documents: List<SecureItem> = emptyList(),
    val billingAddresses: List<SecureItem> = emptyList(),
    val notes: List<SecureItem> = emptyList(),
    val totpItems: List<SecureItem> = emptyList(),
    val passkeys: List<PasskeyEntry> = emptyList()
) {
    val hasKeePassOwned: Boolean
        get() = bankCards.any { it.isKeePassOwned() } ||
            documents.any { it.isKeePassOwned() } ||
            billingAddresses.any { it.isKeePassOwned() } ||
            notes.any { it.isKeePassOwned() } ||
            totpItems.any { it.isKeePassOwned() } ||
            passkeys.any { it.isKeePassOwned() }

    val hasItems: Boolean
        get() = bankCards.isNotEmpty() ||
            documents.isNotEmpty() ||
            billingAddresses.isNotEmpty() ||
            notes.isNotEmpty() ||
            totpItems.isNotEmpty() ||
            passkeys.isNotEmpty()

    val secureItems: List<SecureItem>
        get() = totpItems + notes + bankCards + documents + billingAddresses
}

internal data class PasswordBatchMoveViewModels(
    val totpViewModel: TotpViewModel? = null,
    val bankCardViewModel: BankCardViewModel? = null,
    val documentViewModel: DocumentViewModel? = null,
    val billingAddressViewModel: BillingAddressViewModel? = null,
    val noteViewModel: NoteViewModel? = null,
    val passkeyViewModel: PasskeyViewModel? = null,
)

internal fun PasswordListAggregateUiState.toPasswordBatchMoveViewModels():
    PasswordBatchMoveViewModels = PasswordBatchMoveViewModels(
        totpViewModel = totpViewModel,
        bankCardViewModel = bankCardViewModel,
        documentViewModel = documentViewModel,
        billingAddressViewModel = billingAddressViewModel,
        noteViewModel = noteViewModel,
        passkeyViewModel = passkeyViewModel,
    )

internal enum class MixedPasswordBatchMoveSourceOutcome {
    COMPLETED,
    ABORTED_SOURCES_PRESERVED,
    SOURCE_DELETE_FAILED,
    PARTIAL_SOURCES_DELETED,
    PARTIAL_SOURCE_DELETE_FAILED,
}

internal data class MixedPasswordBatchMoveResult(
    val successCount: Int,
    val failedCount: Int,
    val blockedPasskeyCount: Int,
    val copiedPasswordIds: List<Long>,
    val copiedPasswordIdPairs: List<Pair<Long, Long>> = emptyList(),
    val keepassFailureMessages: List<String> = emptyList(),
    val sourceOutcome: MixedPasswordBatchMoveSourceOutcome = MixedPasswordBatchMoveSourceOutcome.COMPLETED,
    val sourceDeletedCount: Int = 0,
    val sourceRetainedCount: Int = 0,
) {
    val terminatedEarly: Boolean
        get() = sourceOutcome != MixedPasswordBatchMoveSourceOutcome.COMPLETED
}

internal fun mixedPasswordBatchMoveSourceOutcomeText(
    context: Context,
    result: MixedPasswordBatchMoveResult,
): String? {
    if (!result.terminatedEarly) return null
    val total = (result.sourceDeletedCount + result.sourceRetainedCount).coerceAtLeast(0)
    if (total <= 0) return null
    return context.resources.getQuantityString(
        R.plurals.entry_mapping_move_partial_source_outcome,
        total,
        result.sourceDeletedCount,
        total,
        result.sourceRetainedCount,
    )
}

internal fun PasswordListAggregateUiState.resolveBatchAggregateSelection(
    selectedSupplementaryItems: List<PasswordAggregateListItemUi>
): PasswordBatchAggregateSelection {
    if (selectedSupplementaryItems.isEmpty()) {
        return PasswordBatchAggregateSelection()
    }

    val bankCardIds = selectedSupplementaryItems
        .filter {
            it.type == PasswordPageContentType.CARD_WALLET &&
                it.walletItemType == PasswordAggregateWalletItemType.BANK_CARD
        }
        .mapNotNullTo(linkedSetOf()) { it.secureItemId }
    val documentIds = selectedSupplementaryItems
        .filter {
            it.type == PasswordPageContentType.CARD_WALLET &&
                it.walletItemType == PasswordAggregateWalletItemType.DOCUMENT
        }
        .mapNotNullTo(linkedSetOf()) { it.secureItemId }
    val billingAddressIds = selectedSupplementaryItems
        .filter {
            it.type == PasswordPageContentType.CARD_WALLET &&
                it.walletItemType == PasswordAggregateWalletItemType.BILLING_ADDRESS
        }
        .mapNotNullTo(linkedSetOf()) { it.secureItemId }
    val noteIds = selectedSupplementaryItems
        .filter { it.type == PasswordPageContentType.NOTE }
        .mapNotNullTo(linkedSetOf()) { it.secureItemId }
    val totpIds = selectedSupplementaryItems
        .filter { it.type == PasswordPageContentType.AUTHENTICATOR }
        .mapNotNullTo(linkedSetOf()) { it.secureItemId }
    val passkeyIds = selectedSupplementaryItems
        .filter { it.type == PasswordPageContentType.PASSKEY }
        .mapNotNullTo(linkedSetOf()) { it.passkeyRecordId }

    return PasswordBatchAggregateSelection(
        bankCards = bankCards.filter { it.id in bankCardIds },
        documents = documents.filter { it.id in documentIds },
        billingAddresses = billingAddresses.filter { it.id in billingAddressIds },
        notes = notes.filter { it.id in noteIds },
        totpItems = totpItems.filter { it.id in totpIds },
        passkeys = passkeys.filter { it.id in passkeyIds }
    )
}

/** Also used by the password-only batch before folder creation and direct native writes. */
internal suspend fun requirePortableBitwardenBatchSources(
    context: Context,
    action: UnifiedMoveAction,
    target: UnifiedMoveCategoryTarget,
    selectedEntries: List<PasswordEntry>,
    aggregateSelection: PasswordBatchAggregateSelection,
    passwordTargetOverrides: Map<Long, UnifiedMoveCategoryTarget> = emptyMap()
) {
    fun vaultFor(value: UnifiedMoveCategoryTarget): Long? = when (value) {
        is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> value.vaultId
        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> value.vaultId
        else -> null
    }
    // Check every selected source before any target writes, including branches which create
    // notes or OTPs directly from their Room projections.
    selectedEntries.forEach { entry ->
        takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(context, entry,
            vaultFor(passwordTargetOverrides[entry.id] ?: target), copy = action == UnifiedMoveAction.COPY)
    }
    (aggregateSelection.notes + aggregateSelection.totpItems + aggregateSelection.bankCards +
        aggregateSelection.documents + aggregateSelection.billingAddresses).forEach { item ->
        takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(context, item,
            vaultFor(target), copy = action == UnifiedMoveAction.COPY)
    }
    aggregateSelection.passkeys.forEach { passkey ->
        takagi.ru.monica.bitwarden.service.BitwardenTransferGuard.requirePortable(context, passkey, vaultFor(target), copy = action == UnifiedMoveAction.COPY)
    }
    val destination = vaultFor(target) ?: return
    // Moving a note between folders of its own account retains its existing cipher and files.
    val notesToTransfer = aggregateSelection.notes.filter { action == UnifiedMoveAction.COPY || it.bitwardenVaultId != destination }
    if (notesToTransfer.isNotEmpty()) withContext(Dispatchers.IO) {
        val security = SecurityManager(context)
        val facade = takagi.ru.monica.attachments.AttachmentContainer.facade(context)
        for (note in notesToTransfer) {
            val paths = security.decryptDataIfMonicaCiphertext(note.imagePaths)
            val hasImages = paths.isNotBlank() && runCatching {
                kotlinx.serialization.json.Json.parseToJsonElement(paths)
            }.getOrNull() != kotlinx.serialization.json.JsonArray(emptyList())
            if (hasImages || facade.listBySecureItem(note.id).isNotEmpty() ||
                "monica-image://" in decodedBatchNote(note, security).content) {
                throw takagi.ru.monica.bitwarden.service.VaultTransferBlocked(context, R.string.transfer_note_files_blocked)
            }
        }
    }
}

private fun decodedBatchNote(item: SecureItem, security: SecurityManager) = NoteContentCodec.decode(
    itemData = security.decryptDataIfMonicaCiphertext(item.itemData),
    fallbackNotes = security.decryptDataIfMonicaCiphertext(item.notes)
)

internal suspend fun executeMixedPasswordBatchMove(
    context: Context,
    action: UnifiedMoveAction,
    target: UnifiedMoveCategoryTarget,
    selectedEntries: List<PasswordEntry>,
    aggregateSelection: PasswordBatchAggregateSelection,
    categories: List<Category>,
    keepassDatabases: List<LocalKeePassDatabase>,
    localKeePassViewModel: takagi.ru.monica.viewmodel.LocalKeePassViewModel,
    securityManager: SecurityManager,
    viewModel: PasswordViewModel,
    aggregateViewModels: PasswordBatchMoveViewModels,
    bitwardenRepository: BitwardenRepository,
    passwordTargetOverrides: Map<Long, UnifiedMoveCategoryTarget> = emptyMap(),
    onProgress: ((Int, Int) -> Unit)? = null,
    sourceDeleteGate: PasswordMoveSourceDeleteGate? = null,
    alreadyReviewed: Boolean = false,
    copyWithoutAttachments: Set<Long> = emptySet(),
    onCopyDegradations: (MappingDegradationReport) -> Unit = {}
): MixedPasswordBatchMoveResult {
    requirePortableBitwardenBatchSources(context, action, target, selectedEntries, aggregateSelection, passwordTargetOverrides)
    val reviewAction = if (shouldForceSupplementaryKeePassCopy(action, aggregateSelection.hasKeePassOwned, target))
        UnifiedMoveAction.COPY else resolvePasswordBatchMoveAction(action, selectedEntries, target).effectiveAction
    if (!alreadyReviewed && reviewPasswordTransferBeforeWrite(context, viewModel, sourceDeleteGate, target,
            passwordTargetOverrides, selectedEntries, reviewAction, passwordOnly = !aggregateSelection.hasItems,
            movingNoteIds = if (reviewAction == UnifiedMoveAction.MOVE) aggregateSelection.notes.map { it.id }.toSet() else emptySet())) {
        onProgress?.invoke(selectedEntries.size, selectedEntries.size)
        return MixedPasswordBatchMoveResult(selectedEntries.size, 0, 0, emptyList(),
            sourceDeletedCount = if (reviewAction == UnifiedMoveAction.MOVE) selectedEntries.size else 0,
            sourceRetainedCount = if (reviewAction == UnifiedMoveAction.COPY) selectedEntries.size else 0)
    }
    if (
        (passwordTargetOverrides.isNotEmpty() || copyWithoutAttachments.isNotEmpty()) &&
        target !is UnifiedMoveCategoryTarget.MdbxDatabaseTarget &&
        target !is UnifiedMoveCategoryTarget.MdbxFolderTarget
    ) {
        val passwordGroups = groupPasswordBatchEntriesByTarget(
            entries = selectedEntries,
            selectedTarget = target,
            targetOverrides = passwordTargetOverrides
        )
        // U7/R8：多目标拆分批量——跨全部部分收集报告后、任何源删除之前呈现单个门。
        if (action == UnifiedMoveAction.MOVE) {

            val combinedMoveReport = run {
                passwordGroups.fold(MappingDegradationReport.EMPTY) { acc, (partTarget, partEntries) ->
                    acc + collectPasswordMappingDegradationReport(
                        viewModel = viewModel,
                        writeTarget = vaultWriteTargetFor(partTarget),
                        sources = partEntries,
                    )
                }
            }
            if (!sourceDeleteGate.confirmSourceDeletionOrAbort(combinedMoveReport)) {
                throw PasswordMoveAbortedSourcesPreservedException(
                    "Split batch move cancelled before source deletion; originals preserved"
                )
            }
        }
        val totalCount = aggregateSelection.totalItemCount(selectedEntries.size)
        var completedCount = 0
        var successCount = 0
        var failedCount = 0
        var blockedPasskeyCount = 0
        val copiedPasswordIds = mutableListOf<Long>()
        val copiedPasswordIdPairs = mutableListOf<Pair<Long, Long>>()
        val keepassFailureMessages = mutableListOf<String>()
        var sourceDeletedCount = 0

        fun partialResult(
            outcome: MixedPasswordBatchMoveSourceOutcome,
            retainedCount: Int = totalCount - sourceDeletedCount.coerceIn(0, totalCount),
        ): MixedPasswordBatchMoveResult {
            val normalizedSuccess = successCount.coerceIn(0, totalCount)
            val normalizedDeleted = sourceDeletedCount.coerceIn(0, normalizedSuccess)
            return MixedPasswordBatchMoveResult(
                successCount = normalizedSuccess,
                failedCount = totalCount - normalizedSuccess,
                blockedPasskeyCount = blockedPasskeyCount,
                copiedPasswordIds = copiedPasswordIds,
                copiedPasswordIdPairs = copiedPasswordIdPairs,
                keepassFailureMessages = keepassFailureMessages.distinct(),
                sourceOutcome = outcome,
                sourceDeletedCount = normalizedDeleted,
                sourceRetainedCount = retainedCount.coerceAtLeast(0),
            )
        }

        suspend fun executePart(
            partTarget: UnifiedMoveCategoryTarget,
            partPasswords: List<PasswordEntry>,
            partAggregateSelection: PasswordBatchAggregateSelection,
            partAction: UnifiedMoveAction = reviewAction,
        ): MixedPasswordBatchMoveResult? {
            val partSize = partAggregateSelection.totalItemCount(partPasswords.size)
            if (partSize <= 0) return null
            val baseCompleted = completedCount
            val result = try {
                executeMixedPasswordBatchMove(
                    context = context,
                    action = partAction,
                    target = partTarget,
                    selectedEntries = partPasswords,
                    aggregateSelection = partAggregateSelection,
                    categories = categories,
                    keepassDatabases = keepassDatabases,
                    localKeePassViewModel = localKeePassViewModel,
                    securityManager = securityManager,
                    viewModel = viewModel,
                    aggregateViewModels = aggregateViewModels,
                    bitwardenRepository = bitwardenRepository,
                    passwordTargetOverrides = emptyMap(),
                    onProgress = { processed, _ ->
                        onProgress?.invoke(
                            (baseCompleted + processed).coerceAtMost(totalCount),
                            totalCount,
                        )
                    },
                    // 单决策门复用：各部分流内删源点不再重复弹门。
                    sourceDeleteGate = sourceDeleteGate,
                    alreadyReviewed = true,
                    onCopyDegradations = onCopyDegradations,
                )
            } catch (error: PasswordMoveRollbackIncompleteException) {
                throw error
            } catch (error: PasswordMoveSourceStateUnknownException) {
                throw error
            } catch (error: PasswordMoveAbortedSourcesPreservedException) {
                if (sourceDeletedCount <= 0) throw error
                error.message?.takeIf { it.isNotBlank() }?.let(keepassFailureMessages::add)
                return partialResult(MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCES_DELETED)
            } catch (error: PasswordMoveSourceDeleteFailedException) {
                if (sourceDeletedCount <= 0) throw error
                error.message?.takeIf { it.isNotBlank() }?.let(keepassFailureMessages::add)
                return partialResult(MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCE_DELETE_FAILED)
            } catch (error: PasswordMovePartialSourcesException) {
                throwIfPasswordMoveRollbackIncomplete(error)
                if (error.completed <= 0) throw error
                val partCompleted = error.completed.coerceIn(0, partSize)
                successCount += partCompleted
                sourceDeletedCount += error.sourceDeleted.coerceIn(0, partCompleted)
                error.message?.takeIf { it.isNotBlank() }?.let(keepassFailureMessages::add)
                return partialResult(
                    if (error.sourceDeleteFailed) MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCE_DELETE_FAILED
                    else MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCES_DELETED,
                    retainedCount = (error.sourceTotal - error.sourceDeleted).coerceAtLeast(0),
                )
            }
            completedCount += partSize
            successCount += result.successCount
            failedCount += result.failedCount
            blockedPasskeyCount += result.blockedPasskeyCount
            copiedPasswordIds += result.copiedPasswordIds
            copiedPasswordIdPairs += result.copiedPasswordIdPairs
            keepassFailureMessages += result.keepassFailureMessages
            sourceDeletedCount += result.sourceDeletedCount
            return if (result.terminatedEarly) partialResult(result.sourceOutcome, result.sourceRetainedCount) else null
        }

        passwordGroups.forEach { (partTarget, partPasswords) ->
            val (copies, remaining) = partPasswords.partition { it.id in copyWithoutAttachments }
            executePart(partTarget, copies, PasswordBatchAggregateSelection(), UnifiedMoveAction.COPY)?.let { return it }
            executePart(partTarget, remaining, PasswordBatchAggregateSelection())?.let { return it }
        }
        if (aggregateSelection.hasItems) {
            val partial = executePart(
                partTarget = target,
                partPasswords = emptyList(),
                partAggregateSelection = aggregateSelection,
            )
            if (partial != null) return partial
        }
        onProgress?.invoke(totalCount, totalCount)
        val normalizedDeleted = sourceDeletedCount.coerceIn(0, totalCount)
        return MixedPasswordBatchMoveResult(
            successCount = successCount,
            failedCount = failedCount,
            blockedPasskeyCount = blockedPasskeyCount,
            copiedPasswordIds = copiedPasswordIds,
            copiedPasswordIdPairs = copiedPasswordIdPairs,
            keepassFailureMessages = keepassFailureMessages.distinct(),
            sourceDeletedCount = normalizedDeleted,
            sourceRetainedCount = totalCount - normalizedDeleted,
        )
    }

    val passwordActionResolution = resolvePasswordBatchMoveAction(
        requestedAction = action,
        selectedEntries = selectedEntries,
        target = target
    )
    val forceSupplementaryCopy = shouldForceSupplementaryKeePassCopy(
        requestedAction = action,
        hasKeePassOwnedItems = aggregateSelection.hasKeePassOwned,
        target = target
    )
    if (passwordActionResolution.showKeepassCopyOnlyHint || forceSupplementaryCopy) {
        Toast.makeText(
            context,
            context.getString(R.string.keepass_copy_only_hint),
            Toast.LENGTH_SHORT
        ).show()
    }

    val effectiveAction = if (
        passwordActionResolution.effectiveAction == UnifiedMoveAction.COPY ||
        forceSupplementaryCopy
    ) {
        UnifiedMoveAction.COPY
    } else {
        action
    }

    // U7/R8：分发前的批量级确认门——本漏斗任何源删除（含原库直移 callee 的内嵌删源）
    // 之前完成；降级为空直达。取消 → 中止整批（此刻尚未执行任何变更，源保留）。
    if (effectiveAction == UnifiedMoveAction.MOVE) {

        val moveReport = run {
            collectPasswordMappingDegradationReport(
                viewModel = viewModel,
                writeTarget = vaultWriteTargetFor(target),
                sources = selectedEntries,
            )
        }
        if (!sourceDeleteGate.confirmSourceDeletionOrAbort(moveReport)) {
            throw PasswordMoveAbortedSourcesPreservedException(
                "Batch move cancelled before source deletion; originals preserved"
            )
        }
    }

    val targetRouting = resolvePasswordBatchMoveTargetRouting(target)
    val selectedIds = selectedEntries.map(PasswordEntry::id)
    val targetCategoryId = targetRouting.monicaCategoryId
    val targetKeepassDatabaseId = when (target) {
        is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> target.databaseId
        is UnifiedMoveCategoryTarget.KeePassGroupTarget -> target.databaseId
        else -> null
    }
    val targetKeepassGroupPath = when (target) {
        is UnifiedMoveCategoryTarget.KeePassGroupTarget -> target.groupPath
        else -> null
    }
    val targetMdbxDatabaseId = when (target) {
        is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> target.databaseId
        is UnifiedMoveCategoryTarget.MdbxFolderTarget -> target.databaseId
        else -> null
    }
    val targetMdbxFolderId = when (target) {
        is UnifiedMoveCategoryTarget.MdbxFolderTarget -> target.folderId
        else -> null
    }
    val targetBitwardenVaultId = when (target) {
        is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> target.vaultId
        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.vaultId
        else -> null
    }
    val targetBitwardenFolderId = when (target) {
        is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> ""
        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.folderId
        else -> null
    }
    val isMonicaLocalTarget = targetRouting.isMonicaCopyTarget

    var successCount = 0
    var failedCount = 0
    val keepassFailureMessages = mutableListOf<String>()
    var blockedPasskeyCount = 0
    val copiedPasswordIds = mutableListOf<Long>()
    val copiedPasswordIdPairs = mutableListOf<Pair<Long, Long>>()

    val totalCount = selectedEntries.size +
        aggregateSelection.bankCards.size +
        aggregateSelection.documents.size +
        aggregateSelection.billingAddresses.size +
        aggregateSelection.notes.size +
        aggregateSelection.totpItems.size +
        aggregateSelection.passkeys.size
    var processedCount = 0

    fun reportProgress(step: Int = 1) {
        if (totalCount <= 0 || step <= 0) return
        processedCount = (processedCount + step).coerceAtMost(totalCount)
        onProgress?.invoke(processedCount, totalCount)
    }

    if (totalCount > 0) {
        onProgress?.invoke(0, totalCount)
    }

    val sameVaultMdbxCount = when (target) {
        is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> selectedEntries.count { it.mdbxDatabaseId == target.databaseId }
        is UnifiedMoveCategoryTarget.MdbxFolderTarget -> selectedEntries.count { it.mdbxDatabaseId == target.databaseId }
        else -> 0
    }

    fun mixedResult(
        sourceOutcome: MixedPasswordBatchMoveSourceOutcome = MixedPasswordBatchMoveSourceOutcome.COMPLETED,
        sourceDeletedCount: Int = if (effectiveAction == UnifiedMoveAction.MOVE) {
            (successCount - sameVaultMdbxCount).coerceAtLeast(0)
        } else {
            0
        },
        sourceRetainedCount: Int = totalCount - sourceDeletedCount.coerceIn(0, totalCount),
        reportedFailedCount: Int = failedCount,
        reportedSuccessCount: Int = successCount,
    ): MixedPasswordBatchMoveResult {
        val normalizedSuccess = reportedSuccessCount.coerceIn(0, totalCount)
        val normalizedDeleted = sourceDeletedCount.coerceIn(0, normalizedSuccess)
        return MixedPasswordBatchMoveResult(
            successCount = normalizedSuccess,
            failedCount = reportedFailedCount,
            blockedPasskeyCount = blockedPasskeyCount,
            copiedPasswordIds = copiedPasswordIds,
            copiedPasswordIdPairs = copiedPasswordIdPairs,
            keepassFailureMessages = keepassFailureMessages.distinct(),
            sourceOutcome = sourceOutcome,
            sourceDeletedCount = normalizedDeleted,
            sourceRetainedCount = sourceRetainedCount.coerceAtLeast(0),
        )
    }

    // Preserve partial source outcomes if a later step aborts after earlier deletions.
    try {
    if (effectiveAction == UnifiedMoveAction.COPY) {
        if (targetRouting.isMonicaCopyTarget) {
            selectedEntries.forEach { entry ->
                val createdId = viewModel.copyPasswordToMonicaLocal(entry, targetCategoryId)
                if (createdId != null && createdId > 0) {
                    if (entry.bitwardenVaultId != null) takagi.ru.monica.repository.ReviewedBitwardenNotes.restoreReturnedLink(context, createdId)
                    copiedPasswordIds += createdId
                    copiedPasswordIdPairs += entry.id to createdId
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
            }
        } else if (target is UnifiedMoveCategoryTarget.MdbxDatabaseTarget || target is UnifiedMoveCategoryTarget.MdbxFolderTarget) {
            val copiedEntries = selectedEntries.map { entry ->
                viewModel.buildEncryptedPasswordCopy(
                    entry,
                    passwordBatchTargetForEntry(
                        entry = entry,
                        selectedTarget = target,
                        targetOverrides = passwordTargetOverrides
                    )
                )
            }
            // 源条目随副本按位传入：MDBX 复制在原生提交时定型载荷，字段只能取自源 id。
            val createdIds = viewModel.createMdbxPasswordEntriesBatchAlreadyEncrypted(
                entries = copiedEntries,
                sourceEntries = selectedEntries
            )
            val copiedCount = createdIds.count { it > 0 }
            val idPairs = createdIds.mapIndexedNotNull { index, createdId ->
                if (createdId > 0) {
                    selectedEntries.getOrNull(index)?.id?.let { sourceId -> sourceId to createdId }
                } else {
                    null
                }
            }
            copiedPasswordIds += createdIds.filter { it > 0 }
            copiedPasswordIdPairs += idPairs
            successCount += copiedCount
            failedCount += (selectedEntries.size - copiedCount).coerceAtLeast(0)
            if (idPairs.isNotEmpty()) {
                viewModel.copyBoundTotpsForPasswordCopies(idPairs)
            }
            reportProgress(selectedEntries.size)
        } else {
            selectedEntries.forEach { entry ->
                val createdId = viewModel.copyPasswordForBatch(entry, target, sourceDeleteGate)
                if (createdId != null && createdId > 0) {
                    copiedPasswordIds += createdId
                    copiedPasswordIdPairs += entry.id to createdId
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
            }
        }

        if (targetMdbxDatabaseId != null) {
            val batchResult = viewModel.copySecureItemsToMdbxBatch(
                items = aggregateSelection.secureItems,
                databaseId = targetMdbxDatabaseId,
                folderId = targetMdbxFolderId
            )
            successCount += batchResult.successCount
            failedCount += batchResult.failedCount
            reportProgress(aggregateSelection.secureItems.size)
        } else {
        aggregateSelection.totpItems.forEach { item ->
            val totpViewModel = aggregateViewModels.totpViewModel
            if (totpViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                if (totpViewModel.copyTotpToMonicaLocal(item, targetCategoryId) != null) {
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
                return@forEach
            }

            val totpData = TotpDataResolver.parseStoredItemData(
                itemData = item.itemData,
                fallbackIssuer = item.title,
                decryptIfNeeded = securityManager::decryptDataIfMonicaCiphertext
            )
            if (totpData == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            val detachedTotpData = totpData.copy(
                boundPasswordId = null,
                categoryId = null,
                keepassDatabaseId = null
            )
            val saved = committedSupplementaryCopy {
                totpViewModel.saveTotpItemAwait(
                    id = null,
                    title = item.title,
                    notes = item.notes,
                    totpData = detachedTotpData,
                    isFavorite = item.isFavorite,
                    categoryId = targetCategoryId,
                    keepassDatabaseId = targetKeepassDatabaseId,
                    keepassGroupPath = targetKeepassGroupPath,
                    mdbxDatabaseId = targetMdbxDatabaseId,
                    mdbxFolderId = targetMdbxFolderId,
                    bitwardenVaultId = targetBitwardenVaultId,
                    bitwardenFolderId = targetBitwardenFolderId
                )
            }
            if (saved) successCount++ else failedCount++
            reportProgress()
        }

        aggregateSelection.notes.forEach { item ->
            val noteViewModel = aggregateViewModels.noteViewModel
            if (noteViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                if (noteViewModel.copyNoteToMonicaLocal(item, targetCategoryId) != null) {
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
                return@forEach
            }

            val decodedNote = withContext(Dispatchers.IO) { decodedBatchNote(item, securityManager) }
            val saved = committedSupplementaryCopy {
                noteViewModel.addNoteAwait(
                    content = decodedNote.content,
                    title = item.title,
                    tags = decodedNote.tags,
                    customFields = decodedNote.customFields,
                    isMarkdown = decodedNote.isMarkdown,
                    isFavorite = item.isFavorite,
                    categoryId = targetCategoryId,
                    imagePaths = item.imagePaths,
                    keepassDatabaseId = targetKeepassDatabaseId,
                    keepassGroupPath = targetKeepassGroupPath,
                    mdbxDatabaseId = targetMdbxDatabaseId,
                    mdbxFolderId = targetMdbxFolderId,
                    bitwardenVaultId = targetBitwardenVaultId,
                    bitwardenFolderId = targetBitwardenFolderId
                )
            }
            if (saved) successCount++ else failedCount++
            reportProgress()
        }

        aggregateSelection.bankCards.forEach { item ->
            val bankCardViewModel = aggregateViewModels.bankCardViewModel
            if (bankCardViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                if (bankCardViewModel.copyCardToMonicaLocal(item, targetCategoryId) != null) {
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
                return@forEach
            }

            val cardData = bankCardViewModel.parseCardData(item.itemData)
            if (cardData == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            val copiedId = bankCardViewModel.copyCardToStorage(
                item = item,
                target = when {
                    targetBitwardenVaultId != null -> takagi.ru.monica.data.model.StorageTarget.Bitwarden(targetBitwardenVaultId, targetBitwardenFolderId)
                    targetKeepassDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.KeePass(targetKeepassDatabaseId, targetKeepassGroupPath)
                    targetMdbxDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.Mdbx(targetMdbxDatabaseId, targetMdbxFolderId)
                    else -> takagi.ru.monica.data.model.StorageTarget.MonicaLocal(targetCategoryId)
                }
            )
            if (copiedId != null) successCount++ else failedCount++
            reportProgress()
        }

        aggregateSelection.documents.forEach { item ->
            val documentViewModel = aggregateViewModels.documentViewModel
            if (documentViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                if (documentViewModel.copyDocumentToMonicaLocal(item, targetCategoryId) != null) {
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
                return@forEach
            }

            val documentData = documentViewModel.parseDocumentData(item.itemData)
            if (documentData == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            val copiedId = documentViewModel.copyDocumentToStorage(
                item = item,
                target = when {
                    targetBitwardenVaultId != null -> takagi.ru.monica.data.model.StorageTarget.Bitwarden(targetBitwardenVaultId, targetBitwardenFolderId)
                    targetKeepassDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.KeePass(targetKeepassDatabaseId, targetKeepassGroupPath)
                    targetMdbxDatabaseId != null -> takagi.ru.monica.data.model.StorageTarget.Mdbx(targetMdbxDatabaseId, targetMdbxFolderId)
                    else -> takagi.ru.monica.data.model.StorageTarget.MonicaLocal(targetCategoryId)
                }
            )
            if (copiedId != null) successCount++ else failedCount++
            reportProgress()
        }

        aggregateSelection.billingAddresses.forEach { item ->
            val billingAddressViewModel = aggregateViewModels.billingAddressViewModel
            if (billingAddressViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            val createdId = if (isMonicaLocalTarget) {
                billingAddressViewModel.copyAddressToMonicaLocal(item, targetCategoryId)
            } else {
                null
            }
            if (createdId != null) {
                successCount++
            } else {
                failedCount++
            }
            reportProgress()
        }
        }

    } else {

        val decryptedPasswordSnapshot = selectedEntries
            .mapNotNull { entry ->
                runCatching { securityManager.decryptData(entry.password) }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { plain -> entry.password to plain }
            }
            .toMap()
        var passwordProgressHandledByCallback = false
        when {
            target == UnifiedMoveCategoryTarget.Uncategorized -> {
                try {
                    val keepassEntries = selectedEntries.filter { it.isKeePassEntry() }
                    val bitwardenEntries = selectedEntries.filter { it.isBitwardenEntry() }
                    val mdbxEntries = selectedEntries.filter { it.isMdbxEntry() }
                    val localIds = selectedEntries.filter { it.isLocalOnlyEntry() }.map { it.id }

                    if (keepassEntries.isNotEmpty()) {
                        val keepassIds = keepassEntries.map { it.id }
                        val result = viewModel.moveKeePassPasswordsToMonicaCategoryAwait(
                            ids = keepassIds,
                            categoryId = null,
                            sourceDeleteGate = sourceDeleteGate
                        )
                        if (result.isSuccess) {
                            viewModel.unarchivePasswordsAwait(keepassIds)
                            successCount += keepassIds.size
                        } else {
                            failedCount += keepassEntries.size
                        }
                    }

                    bitwardenEntries.forEach { entry ->
                        val result = viewModel.moveBitwardenPasswordToMonicaLocal(entry, null)
                        if (result.isSuccess) {

                            successCount++
                        } else {
                            failedCount++
                        }
                    }

                    if (mdbxEntries.isNotEmpty()) {
                        viewModel.moveMdbxPasswordsToMonicaCategoryAwait(
                            entries = mdbxEntries,
                            categoryId = null,
                            sourceDeleteGate = sourceDeleteGate
                        )
                        successCount += mdbxEntries.size
                    }

                    if (localIds.isNotEmpty()) {
                        viewModel.movePasswordsToCategoryAwait(localIds, null)
                        viewModel.unarchivePasswordsAwait(localIds)
                        successCount += localIds.size
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PasswordMoveRollbackIncompleteException) {
                    throw error
                } catch (error: PasswordMoveSourceStateUnknownException) {
                    throw error
                } catch (error: PasswordMoveAbortedSourcesPreservedException) {
                    throw error
                } catch (error: PasswordMoveSourceDeleteFailedException) {
                    throw error
                } catch (error: PasswordMovePartialSourcesException) {
                    throw error
                } catch (_: Exception) {
                    failedCount += selectedEntries.size
                }
            }

            target is UnifiedMoveCategoryTarget.MonicaCategory -> {
                try {
                    val keepassEntries = selectedEntries.filter { it.isKeePassEntry() }
                    val bitwardenEntries = selectedEntries.filter { it.isBitwardenEntry() }
                    val mdbxEntries = selectedEntries.filter { it.isMdbxEntry() }
                    val localIds = selectedEntries.filter { it.isLocalOnlyEntry() }.map { it.id }

                    if (keepassEntries.isNotEmpty()) {
                        val keepassIds = keepassEntries.map { it.id }
                        val result = viewModel.moveKeePassPasswordsToMonicaCategoryAwait(
                            ids = keepassIds,
                            categoryId = target.categoryId,
                            sourceDeleteGate = sourceDeleteGate
                        )
                        if (result.isSuccess) {
                            viewModel.unarchivePasswordsAwait(keepassIds)
                            successCount += keepassIds.size
                        } else {
                            failedCount += keepassEntries.size
                        }
                    }

                    bitwardenEntries.forEach { entry ->
                        val result = viewModel.moveBitwardenPasswordToMonicaLocal(
                            entry = entry,
                            categoryId = target.categoryId
                        )
                        if (result.isSuccess) {

                            successCount++
                        } else {
                            failedCount++
                        }
                    }

                    if (mdbxEntries.isNotEmpty()) {
                        viewModel.moveMdbxPasswordsToMonicaCategoryAwait(
                            entries = mdbxEntries,
                            categoryId = target.categoryId,
                            sourceDeleteGate = sourceDeleteGate
                        )
                        successCount += mdbxEntries.size
                    }

                    if (localIds.isNotEmpty()) {
                        viewModel.movePasswordsToCategoryAwait(localIds, target.categoryId)
                        viewModel.unarchivePasswordsAwait(localIds)
                        successCount += localIds.size
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PasswordMoveRollbackIncompleteException) {
                    throw error
                } catch (error: PasswordMoveSourceStateUnknownException) {
                    throw error
                } catch (error: PasswordMoveAbortedSourcesPreservedException) {
                    throw error
                } catch (error: PasswordMoveSourceDeleteFailedException) {
                    throw error
                } catch (error: PasswordMovePartialSourcesException) {
                    throw error
                } catch (_: Exception) {
                    failedCount += selectedEntries.size
                }
            }

            target is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> {
                if (selectedIds.isNotEmpty()) {
                    viewModel.movePasswordsToBitwardenFolderAwait(selectedIds, target.vaultId, "", sourceDeleteGate)
                    successCount += selectedEntries.size
                }
            }

            target is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> {
                if (selectedIds.isNotEmpty()) {
                    viewModel.movePasswordsToBitwardenFolderAwait(selectedIds, target.vaultId, target.folderId, sourceDeleteGate)
                    successCount += selectedEntries.size
                }
            }

            target is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> {
                try {
                    val passwordProgressBase = processedCount
                    passwordProgressHandledByCallback = true
                    val result = localKeePassViewModel.movePasswordEntriesToKdbx(
                        databaseId = target.databaseId,
                        groupPath = null,
                        entries = selectedEntries,
                        decryptPassword = { encrypted ->
                            decryptedPasswordSnapshot[encrypted]
                                ?: securityManager.decryptData(encrypted)
                                ?: ""
                        },
                        onItemProcessed = { processed, total ->
                            val passwordTotal = selectedEntries.size.takeIf { it > 0 } ?: total
                            val normalizedProcessed = processed.coerceIn(0, passwordTotal)
                            val absoluteProcessed =
                                (passwordProgressBase + normalizedProcessed).coerceAtMost(totalCount)
                            processedCount = absoluteProcessed
                            onProgress?.invoke(absoluteProcessed, totalCount)
                        }
                    )
                    if (result.isSuccess) {
                        val summary = result.getOrThrow()
                        val succeededIds = summary.targetEntryUuidsByPasswordId.keys.toList()
                        if (succeededIds.isNotEmpty()) {
                            viewModel.unarchivePasswordsAwait(succeededIds.filterNot(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId))
                            viewModel.finalizePasswordsWrittenToKeePassAwait(
                                targetEntryUuidsByPasswordId = summary.targetEntryUuidsByPasswordId,
                                databaseId = target.databaseId,
                                groupPath = null
                            )
                        }
                        successCount += summary.successCount
                        failedCount += summary.failedCount
                        keepassFailureMessages += summary.failuresByPasswordId.values
                    } else {
                        val failure = result.exceptionOrNull()
                        throwIfPasswordMoveRollbackIncomplete(failure)
                        failedCount += selectedEntries.size
                        failure?.message?.let(keepassFailureMessages::add)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PasswordMoveRollbackIncompleteException) {
                    throw error
                } catch (error: PasswordMoveSourceStateUnknownException) {
                    throw error
                } catch (error: PasswordMoveAbortedSourcesPreservedException) {
                    throw error
                } catch (error: PasswordMoveSourceDeleteFailedException) {
                    throw error
                } catch (error: Exception) {
                    failedCount += selectedEntries.size
                    error.message?.let(keepassFailureMessages::add)
                }
            }

            target is UnifiedMoveCategoryTarget.KeePassGroupTarget -> {
                try {
                    val passwordProgressBase = processedCount
                    passwordProgressHandledByCallback = true
                    val result = localKeePassViewModel.movePasswordEntriesToKdbx(
                        databaseId = target.databaseId,
                        groupPath = target.groupPath,
                        groupUuid = target.groupUuid,
                        entries = selectedEntries,
                        decryptPassword = { encrypted ->
                            decryptedPasswordSnapshot[encrypted]
                                ?: securityManager.decryptData(encrypted)
                                ?: ""
                        },
                        onItemProcessed = { processed, total ->
                            val passwordTotal = selectedEntries.size.takeIf { it > 0 } ?: total
                            val normalizedProcessed = processed.coerceIn(0, passwordTotal)
                            val absoluteProcessed =
                                (passwordProgressBase + normalizedProcessed).coerceAtMost(totalCount)
                            processedCount = absoluteProcessed
                            onProgress?.invoke(absoluteProcessed, totalCount)
                        }
                    )
                    if (result.isSuccess) {
                        val summary = result.getOrThrow()
                        val succeededIds = summary.targetEntryUuidsByPasswordId.keys.toList()
                        if (succeededIds.isNotEmpty()) {
                            viewModel.unarchivePasswordsAwait(succeededIds.filterNot(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId))
                            viewModel.finalizePasswordsWrittenToKeePassAwait(
                                targetEntryUuidsByPasswordId = summary.targetEntryUuidsByPasswordId,
                                databaseId = target.databaseId,
                                groupPath = target.groupPath
                            )
                        }
                        successCount += summary.successCount
                        failedCount += summary.failedCount
                        keepassFailureMessages += summary.failuresByPasswordId.values
                    } else {
                        val failure = result.exceptionOrNull()
                        throwIfPasswordMoveRollbackIncomplete(failure)
                        failedCount += selectedEntries.size
                        failure?.message?.let(keepassFailureMessages::add)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PasswordMoveRollbackIncompleteException) {
                    throw error
                } catch (error: PasswordMoveSourceStateUnknownException) {
                    throw error
                } catch (error: PasswordMoveAbortedSourcesPreservedException) {
                    throw error
                } catch (error: PasswordMoveSourceDeleteFailedException) {
                    throw error
                } catch (error: Exception) {
                    failedCount += selectedEntries.size
                    error.message?.let(keepassFailureMessages::add)
                }
            }

            target is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> {
                if (selectedIds.isNotEmpty()) {
                    val folderIdsByPasswordId = selectedEntries.associate { entry ->
                        val resolvedTarget = passwordBatchTargetForEntry(
                            entry = entry,
                            selectedTarget = target,
                            targetOverrides = passwordTargetOverrides
                        )
                        val folderId = (resolvedTarget as? UnifiedMoveCategoryTarget.MdbxFolderTarget)
                            ?.folderId
                        entry.id to folderId
                    }
                    viewModel.movePasswordsToMdbxFoldersAwait(
                        databaseId = target.databaseId,
                        folderIdsByPasswordId = folderIdsByPasswordId,
                        sourceDeleteGate = sourceDeleteGate
                    )
                    successCount += selectedEntries.size
                }
            }

            target is UnifiedMoveCategoryTarget.MdbxFolderTarget -> {
                if (selectedIds.isNotEmpty()) {
                    val folderIdsByPasswordId = selectedEntries.associate { entry ->
                        val resolvedTarget = passwordBatchTargetForEntry(
                            entry = entry,
                            selectedTarget = target,
                            targetOverrides = passwordTargetOverrides
                        )
                        val folderId = (resolvedTarget as? UnifiedMoveCategoryTarget.MdbxFolderTarget)
                            ?.folderId
                            ?: target.folderId
                        entry.id to folderId
                    }
                    viewModel.movePasswordsToMdbxFoldersAwait(
                        databaseId = target.databaseId,
                        folderIdsByPasswordId = folderIdsByPasswordId,
                        sourceDeleteGate = sourceDeleteGate
                    )
                    successCount += selectedEntries.size
                }
            }
        }

        if (!passwordProgressHandledByCallback) {
            reportProgress(selectedEntries.size)
        }

        if (targetMdbxDatabaseId != null) {
            val batchResult = viewModel.moveSecureItemsToMdbxBatch(
                items = aggregateSelection.secureItems,
                databaseId = targetMdbxDatabaseId,
                folderId = targetMdbxFolderId
            )
            successCount += batchResult.successCount
            failedCount += batchResult.failedCount
            reportProgress(aggregateSelection.secureItems.size)
        } else {
        aggregateSelection.totpItems.forEach { item ->
            val totpViewModel = aggregateViewModels.totpViewModel
            if (totpViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                val moved = if (item.isLocalOnlyItem()) {
                    totpViewModel.moveTotpToStorage(
                        id = item.id,
                        categoryId = targetCategoryId,
                    )
                } else {
                    totpViewModel.moveTotpToMonicaLocal(item, targetCategoryId).isSuccess
                }
                if (moved) successCount++ else failedCount++
                reportProgress()
            }
        }

        aggregateSelection.notes.forEach { item ->
            val noteViewModel = aggregateViewModels.noteViewModel
            if (noteViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            val moved = if (isMonicaLocalTarget) {
                if (item.isLocalOnlyItem()) {
                    noteViewModel.moveNoteToStorage(
                        item = item,
                        categoryId = targetCategoryId,
                        keepassDatabaseId = null,
                        keepassGroupPath = null,
                        bitwardenVaultId = null,
                        bitwardenFolderId = null
                    )
                } else {
                    noteViewModel.moveNoteToMonicaLocal(item, targetCategoryId).isSuccess
                }
            } else {
                noteViewModel.moveNoteToStorage(
                    item = item,
                    categoryId = targetCategoryId,
                    keepassDatabaseId = targetKeepassDatabaseId,
                    keepassGroupPath = targetKeepassGroupPath,
                    bitwardenVaultId = targetBitwardenVaultId,
                    bitwardenFolderId = targetBitwardenFolderId,
                    mdbxDatabaseId = targetMdbxDatabaseId,
                    mdbxFolderId = targetMdbxFolderId
                )
            }
            if (moved) successCount++ else failedCount++
            reportProgress()
        }

        aggregateSelection.bankCards.forEach { item ->
            val bankCardViewModel = aggregateViewModels.bankCardViewModel
            if (bankCardViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                val moved = if (item.isLocalOnlyItem()) {
                    bankCardViewModel.moveCardToStorage(
                        id = item.id,
                        categoryId = targetCategoryId,
                        keepassDatabaseId = null,
                        keepassGroupPath = null,
                        bitwardenVaultId = null,
                        bitwardenFolderId = null
                    )
                } else {
                    bankCardViewModel.moveCardToMonicaLocal(item, targetCategoryId).isSuccess
                }
                if (moved) successCount++ else failedCount++
                reportProgress()
            } else {
                val moved = bankCardViewModel.moveCardToStorage(
                    id = item.id,
                    categoryId = targetCategoryId,
                    keepassDatabaseId = targetKeepassDatabaseId,
                    keepassGroupPath = targetKeepassGroupPath,
                    bitwardenVaultId = targetBitwardenVaultId,
                    bitwardenFolderId = targetBitwardenFolderId,
                    mdbxDatabaseId = targetMdbxDatabaseId,
                    mdbxFolderId = targetMdbxFolderId
                )
                if (moved) successCount++ else failedCount++
                reportProgress()
            }
        }

        aggregateSelection.documents.forEach { item ->
            val documentViewModel = aggregateViewModels.documentViewModel
            if (documentViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            if (isMonicaLocalTarget) {
                val moved = if (item.isLocalOnlyItem()) {
                    documentViewModel.moveDocumentToStorage(
                        id = item.id,
                        categoryId = targetCategoryId,
                        keepassDatabaseId = null,
                        keepassGroupPath = null,
                        bitwardenVaultId = null,
                        bitwardenFolderId = null
                    )
                } else {
                    documentViewModel.moveDocumentToMonicaLocal(item, targetCategoryId).isSuccess
                }
                if (moved) successCount++ else failedCount++
                reportProgress()
            } else {
                val moved = documentViewModel.moveDocumentToStorage(
                    id = item.id,
                    categoryId = targetCategoryId,
                    keepassDatabaseId = targetKeepassDatabaseId,
                    keepassGroupPath = targetKeepassGroupPath,
                    bitwardenVaultId = targetBitwardenVaultId,
                    bitwardenFolderId = targetBitwardenFolderId,
                    mdbxDatabaseId = targetMdbxDatabaseId,
                    mdbxFolderId = targetMdbxFolderId
                )
                if (moved) successCount++ else failedCount++
                reportProgress()
            }
        }

        aggregateSelection.billingAddresses.forEach { item ->
            val billingAddressViewModel = aggregateViewModels.billingAddressViewModel
            if (billingAddressViewModel == null) {
                failedCount++
                reportProgress()
                return@forEach
            }
            val moved = if (isMonicaLocalTarget) {
                billingAddressViewModel.moveAddressToStorage(
                    id = item.id,
                    categoryId = targetCategoryId,
                    mdbxDatabaseId = null,
                    mdbxFolderId = null
                )
            } else {
                false
            }
            if (moved) successCount++ else failedCount++
            reportProgress()
        }

        if (!isMonicaLocalTarget) {
            aggregateSelection.totpItems.forEach { item ->
                val totpViewModel = aggregateViewModels.totpViewModel
                if (totpViewModel == null) {
                    failedCount++
                    reportProgress()
                    return@forEach
                }
                val moved = totpViewModel.moveTotpToStorage(
                    id = item.id,
                    categoryId = targetCategoryId,
                    keepassDatabaseId = targetKeepassDatabaseId,
                    keepassGroupPath = targetKeepassGroupPath,
                    bitwardenVaultId = targetBitwardenVaultId,
                    bitwardenFolderId = targetBitwardenFolderId,
                    mdbxDatabaseId = targetMdbxDatabaseId,
                    mdbxFolderId = targetMdbxFolderId
                )
                if (moved) {
                    successCount++
                } else {
                    failedCount++
                }
                reportProgress()
            }
        }
        }
    }
    } catch (error: PasswordMoveRollbackIncompleteException) {
        throw error
    } catch (error: PasswordMoveSourceStateUnknownException) {
        throw error
    } catch (error: PasswordMoveAbortedSourcesPreservedException) {
        if (effectiveAction != UnifiedMoveAction.MOVE || successCount <= 0) throw error
        error.message?.takeIf { it.isNotBlank() }?.let(keepassFailureMessages::add)
        return mixedResult(
            sourceOutcome = MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCES_DELETED,
            sourceDeletedCount = successCount,
            reportedFailedCount = totalCount - successCount.coerceIn(0, totalCount),
        )
    } catch (error: PasswordMoveSourceDeleteFailedException) {
        if (effectiveAction != UnifiedMoveAction.MOVE || successCount <= 0) throw error
        error.message?.takeIf { it.isNotBlank() }?.let(keepassFailureMessages::add)
        return mixedResult(
            sourceOutcome = MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCE_DELETE_FAILED,
            sourceDeletedCount = successCount,
            reportedFailedCount = totalCount - successCount.coerceIn(0, totalCount),
        )
    } catch (error: PasswordMovePartialSourcesException) {
        throwIfPasswordMoveRollbackIncomplete(error)
        if (effectiveAction != UnifiedMoveAction.MOVE || error.completed <= 0) throw error
        val partialSuccess = (successCount + error.completed).coerceIn(0, totalCount)
        val partialDeleted = (successCount + error.sourceDeleted).coerceIn(0, partialSuccess)
        error.message?.takeIf { it.isNotBlank() }?.let(keepassFailureMessages::add)
        return mixedResult(
            sourceOutcome = if (error.sourceDeleteFailed) MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCE_DELETE_FAILED
            else MixedPasswordBatchMoveSourceOutcome.PARTIAL_SOURCES_DELETED,
            sourceDeletedCount = partialDeleted,
            sourceRetainedCount = (error.sourceTotal - error.sourceDeleted).coerceAtLeast(0),
            reportedFailedCount = totalCount - partialSuccess,
            reportedSuccessCount = partialSuccess,
        )
    }

    if (selectedEntries.isNotEmpty()) {
        val targetLabel = buildMoveTargetLabel(
            context = context,
            target = target,
            categories = categories,
            keepassDatabases = keepassDatabases
        )

    }

    val movablePasskeys = aggregateSelection.passkeys
        .filter { it.boundPasswordId == null && it.syncStatus != "REFERENCE" }
    val blockedPasskeysByType = aggregateSelection.passkeys.size - movablePasskeys.size
    if (blockedPasskeysByType > 0) {
        failedCount += blockedPasskeysByType
        reportProgress(blockedPasskeysByType)
    }
    for (passkey in movablePasskeys) {
        val mapped = applyPasswordPagePasskeyStorageTarget(passkey, target, bitwardenRepository, context)
        val result = mapped.fold(
            onSuccess = { updated -> aggregateViewModels.passkeyViewModel?.transferPasskey(
                updated, copy = effectiveAction == UnifiedMoveAction.COPY)
                ?: Result.failure(IllegalStateException("Passkey store unavailable")) },
            onFailure = { Result.failure(it) }
        )
        if (result.isSuccess) successCount++ else {
            failedCount++
            if (result.exceptionOrNull() is PasswordPagePasskeyBitwardenMoveBlockedException) blockedPasskeyCount++
        }
        reportProgress()
    }

    if (copiedPasswordIds.isNotEmpty()) {

    }

    // U7/R5：复制漏斗的汇总提示数据——按注册中心目标映射声明为实际复制成功的源条目
    // 收集降级报告（仅 Notice、无值），经 onCopyDegradations 呈现到结果面。
    val copyDegradations = if (effectiveAction == UnifiedMoveAction.COPY && copiedPasswordIdPairs.isNotEmpty()) {
        val copiedSourceIds = copiedPasswordIdPairs.map { it.first }.toSet()
        collectPasswordMappingDegradationReport(
            viewModel = viewModel,
            writeTarget = vaultWriteTargetFor(target),
            sources = selectedEntries.filter { it.id in copiedSourceIds },
        )
    } else {
        MappingDegradationReport.EMPTY
    }
    onCopyDegradations(copyDegradations)

    return mixedResult()
}

/** The editor starts a save in its own scope; a batch must wait for an actual destination ID. */
private suspend fun committedSupplementaryCopy(write: suspend () -> Long?): Boolean = try {
    write() != null
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    throwIfPasswordMoveRollbackIncomplete(error)
    false
}

private class PasswordPagePasskeyBitwardenMoveBlockedException :
    IllegalStateException("Passkey cannot be migrated to Bitwarden")

internal suspend fun applyPasswordPagePasskeyStorageTarget(
    passkey: PasskeyEntry,
    target: UnifiedMoveCategoryTarget,
    bitwardenRepository: BitwardenRepository,
    context: Context
): Result<PasskeyEntry> {
    val currentVaultId = passkey.bitwardenVaultId
    val currentCipherId = passkey.bitwardenCipherId
    val targetVaultId = when (target) {
        is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> target.vaultId
        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.vaultId
        else -> null
    }

    if (targetVaultId != null) {
        val canMoveToBitwarden = withContext(Dispatchers.IO) {
            isPasswordPagePasskeyMigratableToBitwarden(context, passkey)
        }
    if (!canMoveToBitwarden) {
            return Result.failure(PasswordPagePasskeyBitwardenMoveBlockedException())
        }
    }

    val moved = when (target) {
        UnifiedMoveCategoryTarget.Uncategorized -> passkey.copy(
            categoryId = null,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            mdbxDatabaseId = null,
            mdbxFolderId = null,
            bitwardenFolderId = null,
            bitwardenVaultId = null
        )

        is UnifiedMoveCategoryTarget.MonicaCategory -> passkey.copy(
            categoryId = target.categoryId,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            mdbxDatabaseId = null,
            mdbxFolderId = null,
            bitwardenFolderId = null,
            bitwardenVaultId = null
        )

        is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> passkey.copy(
            bitwardenVaultId = target.vaultId,
            bitwardenFolderId = null,
            keepassGroupPath = null,
            keepassDatabaseId = null,
            mdbxDatabaseId = null,
            mdbxFolderId = null
        )

        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> passkey.copy(
            bitwardenVaultId = target.vaultId,
            bitwardenFolderId = target.folderId,
            keepassGroupPath = null,
            keepassDatabaseId = null,
            mdbxDatabaseId = null,
            mdbxFolderId = null
        )

        is UnifiedMoveCategoryTarget.KeePassDatabaseTarget -> passkey.copy(
            keepassDatabaseId = target.databaseId,
            keepassGroupPath = null,
            mdbxDatabaseId = null,
            mdbxFolderId = null,
            bitwardenFolderId = null,
            bitwardenVaultId = null
        )

        is UnifiedMoveCategoryTarget.KeePassGroupTarget -> passkey.copy(
            keepassDatabaseId = target.databaseId,
            keepassGroupPath = target.groupPath,
            mdbxDatabaseId = null,
            mdbxFolderId = null,
            bitwardenFolderId = null,
            bitwardenVaultId = null
        )

        is UnifiedMoveCategoryTarget.MdbxDatabaseTarget -> passkey.copy(
            categoryId = null,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            mdbxDatabaseId = target.databaseId,
            mdbxFolderId = null,
            bitwardenFolderId = null,
            bitwardenVaultId = null,
            bitwardenCipherId = null
        )

        is UnifiedMoveCategoryTarget.MdbxFolderTarget -> passkey.copy(
            categoryId = null,
            keepassDatabaseId = null,
            keepassGroupPath = null,
            mdbxDatabaseId = target.databaseId,
            mdbxFolderId = target.folderId,
            bitwardenFolderId = null,
            bitwardenVaultId = null,
            bitwardenCipherId = null
        )
    }

    val keepExistingCipher =
        !currentCipherId.isNullOrBlank() &&
            currentVaultId != null &&
            currentVaultId == targetVaultId

    val resolvedSyncStatus = when {
        moved.syncStatus == "REFERENCE" -> "REFERENCE"
        targetVaultId == null -> "NONE"
        keepExistingCipher -> if (passkey.syncStatus == "SYNCED") "SYNCED" else "PENDING"
        else -> "PENDING"
    }
    val resolvedMode = when (target) {
        is UnifiedMoveCategoryTarget.BitwardenVaultTarget,
        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> PasskeyEntry.MODE_BW_COMPAT
        is UnifiedMoveCategoryTarget.KeePassDatabaseTarget,
        is UnifiedMoveCategoryTarget.KeePassGroupTarget -> PasskeyEntry.MODE_KEEPASS_COMPAT
        is UnifiedMoveCategoryTarget.MdbxDatabaseTarget,
        is UnifiedMoveCategoryTarget.MdbxFolderTarget -> passkey.passkeyMode
        else -> if (passkey.isKeePassCompatible()) {
            PasskeyEntry.MODE_KEEPASS_COMPAT
        } else {
            passkey.passkeyMode
        }
    }

    return Result.success(
        moved.copy(
            passkeyMode = resolvedMode,
            bitwardenCipherId = if (keepExistingCipher) currentCipherId else null,
            syncStatus = resolvedSyncStatus
        )
    )
}

private suspend fun queuePasswordPagePasskeyBitwardenDeleteAfterMove(
    source: PasskeyEntry,
    target: UnifiedMoveCategoryTarget,
    bitwardenRepository: BitwardenRepository
): Result<Unit> {
    val currentVaultId = source.bitwardenVaultId
    val currentCipherId = source.bitwardenCipherId
    val targetVaultId = when (target) {
        is UnifiedMoveCategoryTarget.BitwardenVaultTarget -> target.vaultId
        is UnifiedMoveCategoryTarget.BitwardenFolderTarget -> target.vaultId
        else -> null
    }
    val isLeavingCurrentCipher =
        currentVaultId != null &&
            !currentCipherId.isNullOrBlank() &&
            currentVaultId != targetVaultId
    if (!isLeavingCurrentCipher) return Result.success(Unit)

    return bitwardenRepository.queueCipherDelete(
        vaultId = currentVaultId,
        cipherId = currentCipherId!!,
        itemType = BitwardenPendingOperation.ITEM_TYPE_PASSKEY
    )
}

private fun isPasswordPagePasskeyMigratableToBitwarden(context: Context, passkey: PasskeyEntry): Boolean {
    if (passkey.passkeyMode != PasskeyEntry.MODE_BW_COMPAT) return false
    if (passkey.syncStatus == "REFERENCE") return false
    return PasskeyPrivateKeyStore.hasBitwardenCompatiblePrivateKey(context, passkey.privateKeyAlias)
}

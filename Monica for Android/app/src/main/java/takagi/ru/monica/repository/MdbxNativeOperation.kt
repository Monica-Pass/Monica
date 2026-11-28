package takagi.ru.monica.repository

import uniffi.mdbx_ffi.*
import java.util.UUID

/** Capture the revision before reading the data used to construct this intent. */
internal fun MdbxVault.commitNativeOperation(
    revision: MdbxVaultRevision,
    kind: String,
    commands: List<MdbxWriteCommand>,
    attachments: List<MdbxAttachmentBatchCommand> = emptyList(),
    operationId: String = UUID.randomUUID().toString(),
    limits: MdbxCompositeWriteOperationLimits = defaultCompositeWriteOperationLimits(),
    externalContent: Boolean = false,
): MdbxNativeWriteResult {
    val lease = MdbxSourceLease.active()
    lease?.beforeWrite()
    val branch = revision.branches.single { it.branchName == "main" }
    val outcome = if(externalContent) executeGuardedExternalNativeOperationReported(revision, branch.branchId, operationId, kind, commands, attachments, limits)
        else executeGuardedNativeOperationReported(revision, branch.branchId, operationId, kind, commands, attachments, limits)
    // NotApplied is scoped to this opened copy. A changed source cannot clear its journal.
    lease?.verifySource()
    return when (outcome) {
        is MdbxNativeWriteOutcome.Committed -> outcome.result
        is MdbxNativeWriteOutcome.NotApplied -> throw MdbxNativeWriteNotApplied(outcome.code)
        is MdbxNativeWriteOutcome.Unknown -> throw MdbxNativeWriteUncertain(outcome.code)
    }
}

/** One shared effective content budget for ordinary assets, copies and LAN materialization. */
internal fun mdbxExternalWriteLimits(maxBytes: ULong = 64uL * 1024uL * 1024uL) =
    defaultCompositeWriteOperationLimits().copy(attachmentLimits=defaultAttachmentBatchLimits().copy(
        maxPlaintextBytesPerCommand=maxBytes,maxPlaintextBytes=maxBytes))

/** Only issued from the SDK's checked rejection/rollback result; never from message matching. */
internal class MdbxNativeWriteNotApplied(val code: MdbxNativeWriteFailureCode) :
    IllegalStateException("MDBX write was not applied: $code")

internal class MdbxNativeWriteUncertain(val code: MdbxNativeWriteFailureCode) :
    IllegalStateException("MDBX write outcome requires recovery: $code")

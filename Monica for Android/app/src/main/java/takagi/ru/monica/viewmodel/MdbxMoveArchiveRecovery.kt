package takagi.ru.monica.viewmodel

import kotlinx.coroutines.CancellationException
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.repository.MdbxNativeReference
import takagi.ru.monica.repository.PasswordMoveBindingRestoreFailure
import takagi.ru.monica.repository.PasswordMoveBindingRestoreFailureReason
import takagi.ru.monica.repository.PasswordMoveBindingRestoreResult

/** Restore each remaining archive independently so one failed row cannot block the others. */
internal suspend fun restorePasswordMoveArchivesBestEffort(
    ids: Set<Long>,
    expectedEntries: Map<Long, PasswordEntry>,
    load: suspend (Long) -> PasswordEntry?,
    archive: suspend (PasswordEntry) -> Unit,
): PasswordMoveBindingRestoreResult {
    if (ids.isEmpty()) return PasswordMoveBindingRestoreResult()
    val restored = mutableListOf<Long>()
    val failures = mutableListOf<PasswordMoveBindingRestoreFailure>()
    ids.forEach { id ->
        try {
            val expected = expectedEntries[id]
            val current = load(id)
            when {
                expected == null || current == null -> failures += PasswordMoveBindingRestoreFailure(
                    id, PasswordMoveBindingRestoreFailureReason.MISSING,
                )
                current.isDeleted -> failures += PasswordMoveBindingRestoreFailure(
                    id, PasswordMoveBindingRestoreFailureReason.DELETED_OR_UNSUPPORTED,
                )
                !current.hasSameMoveOwnership(expected) -> failures += PasswordMoveBindingRestoreFailure(
                    id, PasswordMoveBindingRestoreFailureReason.CONFLICT,
                )
                current.isArchived -> restored += id
                else -> {
                    archive(current)
                    restored += id
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failures += PasswordMoveBindingRestoreFailure(
                id, PasswordMoveBindingRestoreFailureReason.WRITE_FAILED, error,
            )
        }
    }
    return PasswordMoveBindingRestoreResult(restored, emptyList(), failures)
}

private fun PasswordEntry.hasSameMoveOwnership(other: PasswordEntry): Boolean =
    keepassDatabaseId == other.keepassDatabaseId &&
        keepassEntryUuid == other.keepassEntryUuid &&
        mdbxDatabaseId == other.mdbxDatabaseId &&
        hasSameStableMdbxIdentity(other) &&
        bitwardenVaultId == other.bitwardenVaultId &&
        bitwardenCipherId == other.bitwardenCipherId

private fun PasswordEntry.hasSameStableMdbxIdentity(other: PasswordEntry): Boolean {
    if (mdbxDatabaseId == null) return true
    val expectedObjectId = MdbxNativeReference.decode(mdbxNativeRef)?.objectId
    val currentObjectId = MdbxNativeReference.decode(other.mdbxNativeRef)?.objectId
    return when {
        expectedObjectId != null && currentObjectId != null -> expectedObjectId == currentObjectId
        expectedObjectId != null -> expectedObjectId == other.replicaGroupId
        currentObjectId != null -> currentObjectId == replicaGroupId
        else -> replicaGroupId != null && replicaGroupId == other.replicaGroupId
    }
}

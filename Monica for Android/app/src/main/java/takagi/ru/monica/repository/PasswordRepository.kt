package takagi.ru.monica.repository

import takagi.ru.monica.data.explicitPasswordGroupId
import android.util.Log
import takagi.ru.monica.autofill_ng.AutofillScope
import takagi.ru.monica.autofill_ng.includesKeePass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import takagi.ru.monica.data.Category
import takagi.ru.monica.data.CategoryDao
import takagi.ru.monica.data.CustomFieldDraft
import takagi.ru.monica.data.PasskeyDao
import takagi.ru.monica.data.PasswordArchiveSyncMeta
import takagi.ru.monica.data.PasswordArchiveSyncMetaDao
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.PasswordEntryDao
import takagi.ru.monica.data.PasswordHistoryDao
import takagi.ru.monica.data.PasswordHistoryEntry
import takagi.ru.monica.data.SecureItemDao
import takagi.ru.monica.bitwarden.BitwardenMutationStateHelper
import takagi.ru.monica.repository.MdbxStoredFolderEntry
import takagi.ru.monica.data.bitwarden.BitwardenFolder
import takagi.ru.monica.data.bitwarden.BitwardenFolderDao
import takagi.ru.monica.data.bitwarden.BitwardenSyncRawEntryRecord
import takagi.ru.monica.data.bitwarden.BitwardenSyncRawEntryRecordDao
import takagi.ru.monica.data.model.isExternalSteamMaFileEntry
import java.util.Date
import java.util.Locale
import java.util.UUID

internal fun requireNativeMdbxEditorWriteWithinLimit(rowCount: Int, removedCount: Int) {
    require(rowCount >= 0 && removedCount >= 0 && rowCount.toLong() + removedCount <= 256L) {
        "MDBX native writes are limited to 256 rows including removals; split the batch before saving."
    }
}

internal class MdbxPasswordFolderMovePartialException(
    val completed: Int,
    val total: Int,
    val completedIds: Set<Long>,
    cause: Exception,
) : IllegalStateException(cause.message, cause)

internal class MdbxPasswordFolderMoveCancelledException(
    val completed: Int,
    val total: Int,
    val completedIds: Set<Long>,
    cause: CancellationException,
) : CancellationException(cause.message) {
    init { initCause(cause) }
}

internal enum class PasswordMoveBindingRestoreFailureReason {
    MISSING,
    DELETED_OR_UNSUPPORTED,
    CONFLICT,
    WRITE_FAILED,
}

internal data class PasswordMoveBindingRestoreFailure(
    val entryId: Long,
    val reason: PasswordMoveBindingRestoreFailureReason,
    val cause: Throwable? = null,
)

internal data class PasswordMoveBindingRestoreResult(
    val restoredEntryIds: List<Long> = emptyList(),
    val alreadyRestoredEntryIds: List<Long> = emptyList(),
    val failures: List<PasswordMoveBindingRestoreFailure> = emptyList(),
) {
    val isComplete: Boolean get() = failures.isEmpty()
}

private sealed interface PasswordMoveBindingRestoreStep {
    data object Restored : PasswordMoveBindingRestoreStep
    data object AlreadyRestored : PasswordMoveBindingRestoreStep
    data class Failed(val reason: PasswordMoveBindingRestoreFailureReason) : PasswordMoveBindingRestoreStep
}

internal fun PasswordEntry.hasSameMoveBinding(other: PasswordEntry): Boolean =
    categoryId == other.categoryId &&
        keepassDatabaseId == other.keepassDatabaseId && keepassGroupPath == other.keepassGroupPath &&
        keepassEntryUuid == other.keepassEntryUuid && keepassGroupUuid == other.keepassGroupUuid &&
        mdbxDatabaseId == other.mdbxDatabaseId && mdbxFolderId == other.mdbxFolderId &&
        bitwardenVaultId == other.bitwardenVaultId && bitwardenCipherId == other.bitwardenCipherId &&
        bitwardenFolderId == other.bitwardenFolderId && bitwardenRevisionDate == other.bitwardenRevisionDate &&
        bitwardenLocalModified == other.bitwardenLocalModified && replicaGroupId == other.replicaGroupId &&
        isArchived == other.isArchived && archivedAt == other.archivedAt && isDeleted == other.isDeleted

/**
 * Repository for password entries
 */
class PasswordRepository(
    private val passwordEntryDao: PasswordEntryDao,
    private val categoryDao: CategoryDao? = null,
    private val bitwardenFolderDao: BitwardenFolderDao? = null,
    private val secureItemDao: SecureItemDao? = null,
    private val passkeyDao: PasskeyDao? = null,
    private val passwordArchiveSyncMetaDao: PasswordArchiveSyncMetaDao? = null,
    private val passwordHistoryDao: PasswordHistoryDao? = null,
    private val bitwardenSyncRawEntryRecordDao: BitwardenSyncRawEntryRecordDao? = null,
    private val mdbxRepository: MdbxRepository? = null
) {
    /** The DAO owns the same Room transaction as the password's custom fields. Local writes only. */
    suspend fun <T> commitLocalPasswordSave(save: suspend () -> T): T {
        var result: Result<T>? = null
        passwordEntryDao.commitLocalPasswordSave { result = Result.success(save()) }
        return requireNotNull(result).getOrThrow()
    }

    internal var monicaKeePassStore: takagi.ru.monica.keepass.KeePassMonicaPasswordStore? = null
    private fun requireRoomIds(ids: List<Long>) {
        require(ids.none(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId)) { "Original KeePass ownership changes require verified copies" }
    }
    companion object {
        private const val TAG = "PasswordRepository"
        private const val NATIVE_MDBX_HOOK_UNSUPPORTED =
            "The materialization hook only applies to Room-committed rows; " +
                "copy native MDBX rows through insertNativeMdbxPasswordCopies"
        /** Mirrors the row limit `MdbxPasswordEditor.save` enforces per native commit. */
        private const val NATIVE_MDBX_EDITOR_ROW_LIMIT = 256
    }

    private fun Flow<List<PasswordEntry>>.withoutExternalSteamMaFileEntries(): Flow<List<PasswordEntry>> =
        map { entries -> entries.withoutExternalSteamMaFileEntries() }

    private fun Iterable<PasswordEntry>.withoutExternalSteamMaFileEntries(): List<PasswordEntry> =
        filterNot { it.isExternalSteamMaFileEntry() }
    
    internal suspend fun getAutofillSaveMatchEntries(
        scopes: Set<AutofillScope> = setOf(AutofillScope.All),
        targetPackage: String? = null, webTarget: Boolean = false,
    ): List<PasswordEntry> {
        val keepass = scopes.filterIsInstance<AutofillScope.KeePass>()
        val bitwarden = scopes.filterIsInstance<AutofillScope.Bitwarden>()
        // Delimited numeric IDs avoid SQLite's bind limit for large multi-selections.
        fun ids(values: List<Long>) = values.joinToString(",", prefix = ",", postfix = ",")
        val room = passwordEntryDao.getAutofillSaveMatchRows(
            AutofillScope.All in scopes, AutofillScope.Local in scopes,
            keepass.any { it.databaseId == null }, ids(keepass.mapNotNull { it.databaseId }),
            bitwarden.any { it.vaultId == null }, ids(bitwarden.mapNotNull { it.vaultId }),
            targetPackage, webTarget,
        ).map { it.toMatchEntry() }
            .withoutExternalSteamMaFileEntries()
        val native = monicaKeePassStore?.activeRows?.first() ?: return room
        return room.filterNot { it.keepassDatabaseId in native.keys } +
            native.filterKeys { scopes.includesKeePass(it) }.values.flatten().filterNot {
                it.isArchived || it.isDeleted || (targetPackage != null && it.appPackageName != targetPackage) ||
                    (webTarget && it.website.isEmpty())
            }
    }

    fun getAllPasswordEntries(): Flow<List<PasswordEntry>> {
        // Keep semantic behavior the same but avoid the legacy generated callable index path.
        val room = passwordEntryDao.getActiveEntries().withoutExternalSteamMaFileEntries()
        val native = monicaKeePassStore ?: return room
        return kotlinx.coroutines.flow.combine(room, native.activeRows) { entries, nativeRows ->
            if (nativeRows.isEmpty()) return@combine entries
            buildList(entries.size + nativeRows.values.sumOf { it.size }) {
                entries.filterNotTo(this) { it.keepassDatabaseId in nativeRows.keys }
                nativeRows.values.forEach { rows -> rows.filterNotTo(this) { it.isArchived || it.isDeleted } }
            }
        }
    }

    fun getActiveAuthenticatorEntries(): Flow<List<PasswordEntry>> =
        passwordEntryDao.getActiveAuthenticatorEntries().withoutExternalSteamMaFileEntries()

    /** Preserve the combined list's native-owner precedence without reading unrelated Room rows. */
    suspend fun getActiveSaveCandidates(originalIds: List<Long>, replicaGroupId: String): List<PasswordEntry> {
        val ids = originalIds.toHashSet()
        // Retain the existing transactional full read for unusually large forms rather
        // than split a logical snapshot across SQLite bind-limit-sized transactions.
        if (ids.size > 900) {
            return getAllPasswordEntries().first().filter { it.id in ids || it.replicaGroupId == replicaGroupId }
        }
        val roomIds = ids.filterNot(takagi.ru.monica.keepass.KeePassMonicaPasswordStore::isUiId)
        val room = passwordEntryDao.getActiveSaveCandidates(roomIds, replicaGroupId)
            .withoutExternalSteamMaFileEntries()
        val nativeRows = monicaKeePassStore?.activeRows?.first().orEmpty()
        return room.filterNot { it.keepassDatabaseId in nativeRows.keys } +
            nativeRows.values.asSequence().flatten().filter {
                !it.isArchived && !it.isDeleted && (it.id in ids || it.replicaGroupId == replicaGroupId)
            }.toList()
    }

    fun getActivePasswordTitles(): Flow<List<takagi.ru.monica.data.PasswordTitle>> =
        passwordEntryDao.getActivePasswordTitles()

    suspend fun getAllLocalPasswordEntries(): List<PasswordEntry> {
        return passwordEntryDao.getLocalBackupEntries().withoutExternalSteamMaFileEntries()
    }
    
    fun getPasswordEntriesByCategory(categoryId: Long): Flow<List<PasswordEntry>> {
        return passwordEntryDao.getPasswordEntriesByCategory(categoryId)
            .withoutExternalSteamMaFileEntries()
    }

    fun getUncategorizedPasswordEntries(): Flow<List<PasswordEntry>> {
        return passwordEntryDao.getUncategorizedPasswordEntries()
            .withoutExternalSteamMaFileEntries()
    }

    fun getPasswordEntriesByKeePassDatabase(databaseId: Long): Flow<List<PasswordEntry>> {
        monicaKeePassStore?.let { return it.rows(databaseId).map { rows -> rows.filterNot { row -> row.isArchived || row.isDeleted } } }
        return passwordEntryDao.getPasswordEntriesByKeePassDatabase(databaseId)
            .withoutExternalSteamMaFileEntries()
    }

    fun getPasswordEntriesByKeePassGroup(
        databaseId: Long,
        groupPath: String,
        groupUuid: String? = null
    ): Flow<List<PasswordEntry>> {
        monicaKeePassStore?.let { native ->
            val scope = takagi.ru.monica.keepass.KeePassPasswordNativeScope(databaseId, groupPath, groupUuid)
            return native.rows(databaseId).map { rows -> native.filterScope(rows, scope) }
        }
        return passwordEntryDao.getPasswordEntriesByKeePassGroup(databaseId, groupPath, groupUuid)
            .withoutExternalSteamMaFileEntries()
    }
    
    fun getPasswordEntriesByBitwardenVault(vaultId: Long): Flow<List<PasswordEntry>> {
        return passwordEntryDao.getByBitwardenVaultIdFlow(vaultId)
            .withoutExternalSteamMaFileEntries()
    }

    fun getPasswordEntriesByBitwardenFolder(vaultId: Long, folderId: String): Flow<List<PasswordEntry>> {
        return passwordEntryDao.getByBitwardenFolderIdFlow(vaultId, folderId)
            .withoutExternalSteamMaFileEntries()
    }
    
    fun getBitwardenFoldersByVaultId(vaultId: Long): Flow<List<BitwardenFolder>> {
        return bitwardenFolderDao?.getFoldersByVaultFlow(vaultId) ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    fun getFavoritePasswordEntries(): Flow<List<PasswordEntry>> {
        return passwordEntryDao.getFavoritePasswordEntries()
            .withoutExternalSteamMaFileEntries()
    }

    fun getArchivedEntries(): Flow<List<PasswordEntry>> {
        return passwordEntryDao.getArchivedEntries()
            .withoutExternalSteamMaFileEntries()
    }

    suspend fun getDeletedEntries(): List<PasswordEntry> =
        passwordEntryDao.getDeletedEntriesSync()

    // Category operations
    fun getAllCategories(): Flow<List<Category>> {
        return categoryDao?.getAllCategories() ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    suspend fun insertCategory(category: Category): Long {
        return categoryDao?.insert(category) ?: -1
    }

    suspend fun createMdbxFolder(
        databaseId: Long,
        name: String,
        parentFolderId: String? = "root"
    ): MdbxStoredFolderEntry? {
        return mdbxRepository?.createFolder(databaseId, name, parentFolderId)
    }

    suspend fun listMdbxFolders(databaseId: Long): List<MdbxStoredFolderEntry> {
        return mdbxRepository?.listFolders(databaseId).orEmpty()
    }

    suspend fun deleteMdbxFolder(databaseId: Long, folderId: String) {
        val repository = mdbxRepository
            ?: throw IllegalStateException("MDBX repository unavailable")
        repository.deleteFolder(databaseId, folderId)
    }

    suspend fun updateCategory(category: Category) {
        categoryDao?.update(category)
    }

    suspend fun deleteCategory(category: Category) {
        // Clear category references across all local data types first.
        passwordEntryDao.removeCategoryFromPasswords(category.id)
        secureItemDao?.removeCategoryFromItems(category.id)
        passkeyDao?.removeCategoryFromPasskeys(category.id)
        categoryDao?.delete(category)
    }
    
    suspend fun updateCategorySortOrder(id: Long, sortOrder: Int) {
        categoryDao?.updateSortOrder(id, sortOrder)
    }

    suspend fun getCategoryById(id: Long): Category? {
        return categoryDao?.getCategoryById(id)
    }

    suspend fun updateCategoryForPasswords(ids: List<Long>, categoryId: Long?) {
        requireRoomIds(ids)
        passwordEntryDao.updateCategoryForPasswords(ids, categoryId)
    }

    /** Strict forward rebind: compare-and-set inside one Room transaction. */
    suspend fun updatePasswordMoveBindings(entries: List<PasswordEntry>, expectedEntries: List<PasswordEntry>) {
        if (entries.isEmpty()) return
        requireRoomIds(entries.map { it.id })
        val expectedById = requireExpectedMoveBindings(entries, expectedEntries)
        commitLocalPasswordSave {
            entries.forEach { entry ->
                val expected = expectedById.getValue(entry.id)
                val current = requireNotNull(passwordEntryDao.getPasswordEntryById(entry.id)) {
                    "Password row disappeared before the move could update its binding"
                }
                check(!current.isDeleted && current.mdbxDatabaseId == null && entry.mdbxDatabaseId == null &&
                    current.hasSameMoveBinding(expected)) {
                    "Password binding changed during the move; reload before retrying"
                }
                check(updatePasswordMoveBindingRow(entry) == 1) {
                    "Password row disappeared before the move could update its binding"
                }
            }
        }
    }

    /**
     * Rollback is best-effort per row: a missing or concurrently changed row must not prevent
     * other surviving rows from recovering their original bindings. Credential content is never
     * written, and cancellation still escapes immediately.
     */
    internal suspend fun restorePasswordMoveBindingsBestEffort(
        originals: List<PasswordEntry>,
        expectedMovedEntries: List<PasswordEntry>,
    ): PasswordMoveBindingRestoreResult {
        if (originals.isEmpty()) return PasswordMoveBindingRestoreResult()
        requireRoomIds(originals.map { it.id })
        val expectedById = requireExpectedMoveBindings(originals, expectedMovedEntries)
        val restored = mutableListOf<Long>()
        val alreadyRestored = mutableListOf<Long>()
        val failures = mutableListOf<PasswordMoveBindingRestoreFailure>()
        originals.forEach { original ->
            val expected = expectedById.getValue(original.id)
            try {
                val step = commitLocalPasswordSave {
                    val current = passwordEntryDao.getPasswordEntryById(original.id)
                    when {
                        current == null -> PasswordMoveBindingRestoreStep.Failed(
                            PasswordMoveBindingRestoreFailureReason.MISSING,
                        )
                        current.isDeleted || current.mdbxDatabaseId != null || original.mdbxDatabaseId != null ->
                            PasswordMoveBindingRestoreStep.Failed(
                                PasswordMoveBindingRestoreFailureReason.DELETED_OR_UNSUPPORTED,
                            )
                        current.hasSameMoveBinding(original) -> PasswordMoveBindingRestoreStep.AlreadyRestored
                        !current.hasSameMoveBinding(expected) -> PasswordMoveBindingRestoreStep.Failed(
                            PasswordMoveBindingRestoreFailureReason.CONFLICT,
                        )
                        updatePasswordMoveBindingRow(original) != 1 -> PasswordMoveBindingRestoreStep.Failed(
                            PasswordMoveBindingRestoreFailureReason.MISSING,
                        )
                        else -> PasswordMoveBindingRestoreStep.Restored
                    }
                }
                when (step) {
                    PasswordMoveBindingRestoreStep.Restored -> restored += original.id
                    PasswordMoveBindingRestoreStep.AlreadyRestored -> alreadyRestored += original.id
                    is PasswordMoveBindingRestoreStep.Failed ->
                        failures += PasswordMoveBindingRestoreFailure(original.id, step.reason)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failures += PasswordMoveBindingRestoreFailure(
                    original.id,
                    PasswordMoveBindingRestoreFailureReason.WRITE_FAILED,
                    error,
                )
            }
        }
        return PasswordMoveBindingRestoreResult(restored, alreadyRestored, failures)
    }

    private fun requireExpectedMoveBindings(
        entries: List<PasswordEntry>,
        expectedEntries: List<PasswordEntry>,
    ): Map<Long, PasswordEntry> {
        require(entries.size == expectedEntries.size)
        val expectedById = expectedEntries.associateBy(PasswordEntry::id)
        require(expectedById.size == expectedEntries.size)
        require(entries.map(PasswordEntry::id).toSet() == expectedById.keys)
        return expectedById
    }

    private suspend fun updatePasswordMoveBindingRow(entry: PasswordEntry): Int =
        passwordEntryDao.updatePasswordMoveBinding(
            id = entry.id,
            categoryId = entry.categoryId,
            keepassDatabaseId = entry.keepassDatabaseId,
            keepassGroupPath = entry.keepassGroupPath,
            keepassEntryUuid = entry.keepassEntryUuid,
            keepassGroupUuid = entry.keepassGroupUuid,
            mdbxDatabaseId = entry.mdbxDatabaseId,
            mdbxFolderId = entry.mdbxFolderId,
            bitwardenVaultId = entry.bitwardenVaultId,
            bitwardenCipherId = entry.bitwardenCipherId,
            bitwardenFolderId = entry.bitwardenFolderId,
            bitwardenRevisionDate = entry.bitwardenRevisionDate,
            bitwardenLocalModified = entry.bitwardenLocalModified,
            replicaGroupId = entry.replicaGroupId,
            isArchived = entry.isArchived,
            archivedAt = entry.archivedAt,
        )

    suspend fun updateBoundNoteId(id: Long, noteId: Long?) {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) {
            updatePasswordEntry(requireNotNull(getPasswordEntryById(id)).copy(boundNoteId = noteId)); return
        }
        passwordEntryDao.updateBoundNoteId(id, noteId)
    }

    suspend fun clearBoundNoteReferences(noteId: Long) {
        passwordEntryDao.clearBoundNoteReferences(noteId)
    }

    suspend fun bindPasswordsToBitwardenFolder(ids: List<Long>, vaultId: Long, folderId: String) {
        passwordEntryDao.bindPasswordsToBitwardenFolder(ids, vaultId, folderId)
    }

    suspend fun clearPendingBitwardenBinding(ids: List<Long>) {
        passwordEntryDao.clearPendingBitwardenBinding(ids)
    }

    suspend fun bindCategoryToBitwarden(categoryId: Long, vaultId: Long, folderId: String) {
        passwordEntryDao.bindCategoryToBitwarden(categoryId, vaultId, folderId)
    }
    
    suspend fun updateKeePassDatabaseForPasswords(ids: List<Long>, databaseId: Long?) {
        requireRoomIds(ids)
        passwordEntryDao.updateKeePassDatabaseForPasswords(ids, databaseId)
    }

    suspend fun updateMdbxDatabaseForPasswords(ids: List<Long>, databaseId: Long?, folderId: String? = null) {
        val rows = getPasswordsByIds(ids)
        require(rows.all { it.mdbxDatabaseId == databaseId }) { "Use a verified copy for cross-vault moves" }
        updatePasswordEntries(rows.map { it.copy(mdbxFolderId = folderId) })
    }

    /** Same-vault folder moves patch only folder/category fields; they never rebind ownership. */
    suspend fun moveMdbxPasswordsToFolder(entries: List<PasswordEntry>, databaseId: Long,
        folderIdsByPasswordId: Map<Long, String?>): Int {
        if (entries.isEmpty()) return 0
        require(entries.all { it.id in folderIdsByPasswordId }) { "Destination folder selection is incomplete" }
        require(entries.all { it.mdbxDatabaseId == databaseId &&
            passwordEntryDao.getPasswordEntryById(it.id)?.mdbxDatabaseId == databaseId }) {
            "Use a verified copy for cross-vault moves"
        }
        val groups = entries.groupBy { folderIdsByPasswordId[it.id] }
        groups.values.forEach { requireNativeMdbxEditorWriteWithinLimit(it.size, 0) }
        var completed = 0
        val completedIds = linkedSetOf<Long>()
        try {
            groups.forEach { (folderId, group) ->
                currentCoroutineContext().ensureActive()
                // Once a native group starts, finish its commit and Room bookkeeping before
                // observing cancellation so completed IDs cannot be lost between the two writes.
                withContext(NonCancellable) {
                    var committedInGroup = 0
                    try {
                        requireNotNull(mdbxRepository).moveNativePasswordsToFolder(group, folderId) {
                            // The native receipt is durable before publication or Room bookkeeping.
                            // Record the whole group now so later failures cannot rearchive moved rows.
                            committedInGroup = group.size
                            completed += group.size
                            completedIds += group.map { it.id }
                        }
                    } catch (unknown: MdbxNativeCommitStateUnknownException) {
                        // The native state cannot be proven. Exclude these ids from archive
                        // restoration rather than risk changing an already-committed group.
                        completedIds += group.map { it.id }
                        throw unknown
                    }
                    // Already-present folder assignments are successful no-ops with no native receipt.
                    completed += group.size - committedInGroup
                    commitLocalPasswordSave {
                        passwordEntryDao.updateMdbxFolderForPasswords(group.map { it.id }, databaseId, folderId)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
        } catch (cancelled: CancellationException) {
            throw MdbxPasswordFolderMoveCancelledException(completed, entries.size, completedIds.toSet(), cancelled)
        } catch (error: Exception) {
            throw MdbxPasswordFolderMovePartialException(completed, entries.size, completedIds.toSet(), error)
        }
        return completed
    }

    suspend fun updateKeePassGroupForPasswords(ids: List<Long>, databaseId: Long, groupPath: String) {
        requireRoomIds(ids)
        passwordEntryDao.updateKeePassGroupForPasswords(ids, databaseId, groupPath)
    }

    suspend fun clearBitwardenBindingForPasswords(ids: List<Long>) {
        passwordEntryDao.clearBitwardenBindingForPasswords(ids)
    }
    
    fun searchPasswordEntries(query: String): Flow<List<PasswordEntry>> {
        return passwordEntryDao.searchPasswordEntries(query)
            .withoutExternalSteamMaFileEntries()
    }
    
    /** Room history ownership check; does not open or mutate the owning native vault. */
    internal suspend fun readPasswordHistoryOwner(id: Long): PasswordEntry? = passwordEntryDao.getPasswordEntryById(id)

    internal suspend fun readMdbxPasswordDetail(id: Long): PasswordDetailSnapshot? =
        getMdbxEditorIdentity(id)?.let { requireNotNull(mdbxRepository).readPasswordDetail(it) }
    internal suspend fun readMdbxPasswordDetailGroup(
        primary: PasswordDetailSnapshot,
        onVerifiedMembers: ((List<PasswordDetailSnapshot>) -> Unit)? = null,
    ): PasswordDetailGroupSnapshot =
        requireNotNull(mdbxRepository).readPasswordDetailGroup(primary, onVerifiedMembers)

    /** Identity-only lookup for an already authorized native editor; never expose this as content. */
    internal suspend fun getMdbxEditorIdentity(id: Long): PasswordEntry? =
        passwordEntryDao.getPasswordEntryById(id)?.takeIf {
            it.mdbxDatabaseId != null && it.keepassDatabaseId == null && it.bitwardenVaultId == null &&
                !MdbxUnknownEntry.isProjection(it)
        }

    suspend fun getPasswordEntryById(id: Long): PasswordEntry? {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) return monicaKeePassStore?.get(id)
        val row = passwordEntryDao.getPasswordEntryById(id) ?: return null
        return if (row.mdbxDatabaseId != null && !MdbxUnknownEntry.isProjection(row))
            requireNotNull(mdbxRepository).loadNativePassword(row) else row
    }

    suspend fun getPasswordEntryByKeePassUuid(databaseId: Long, entryUuid: String): PasswordEntry? {
        return passwordEntryDao.findByKeePassEntryUuid(databaseId, entryUuid)
    }
    
    suspend fun getPasswordsByIds(ids: List<Long>): List<PasswordEntry> {
        val nativeIds = ids.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it) }
        val rows = (ids - nativeIds.toSet()).distinct().chunked(800).flatMap { batch ->
            passwordEntryDao.getPasswordsByIds(batch)
        }.map { row ->
            if (row.mdbxDatabaseId != null && !MdbxUnknownEntry.isProjection(row))
                requireNotNull(mdbxRepository).loadNativePassword(row) else row
        }
        return rows + nativeIds.mapNotNull { monicaKeePassStore?.get(it) }
    }

    suspend fun getActivePasswordsByIds(ids: List<Long>): List<PasswordEntry> {
        return getPasswordsByIds(ids).filterNot { it.isDeleted || it.isArchived }
            .withoutExternalSteamMaFileEntries()
    }
    
    /**
     * 复制物化挂点（KTD-5）：在 Room 行落库之后、读取侧表字段的后续写出之前调用，
     * 供跨库复制把源条目的自定义字段行/历史行物化到新条目 id 上——使 cipher
     * 构建按新 id 读到真实数据。物化行随回滚级联清除
     * （CustomField/PasswordHistoryEntry 均为 ForeignKey.CASCADE）；挂点自身抛出时
     * 同样先清除刚落的行再上抛（零孤儿）。
     * 严格限定于 commitRoomThenMirror 相位，不暴露给 commitMirrorThenRoom 流。
     *
     * 原生 MDBX 行不经本相位：新 id 在原生提交之后才产生，载荷在提交时已定型，
     * 挂点无从触达。携带挂点的调用直接失败而不是静默跳过；这类行的复制走
     * [insertNativeMdbxPasswordCopies]。
     */
    suspend fun insertPasswordEntry(
        entry: PasswordEntry,
        onEntryPersisted: (suspend (persistedId: Long) -> Unit)? = null,
    ): Long {
        if (entry.mdbxDatabaseId != null) {
            require(entry.id == 0L)
            check(onEntryPersisted == null) { NATIVE_MDBX_HOOK_UNSUPPORTED }
            return requireNotNull(mdbxRepository).saveNativePasswords(listOf(entry)).single().id
        }
        require(!takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) { "KeePass UI identity cannot be persisted in Room" }
        entry.mdbxDatabaseId?.let { mdbxRepository?.requireRoomMirrorAllowed(it) }
        MdbxUnknownEntry.requireEditable(entry)
        val normalizedEntry = BitwardenMutationStateHelper.normalizePasswordInsert(entry)
        return commitRoomThenMirror(
            roomCommit = {
                val id = passwordEntryDao.insertPasswordEntry(normalizedEntry)
            val persistedEntry = normalizedEntry.copy(
                id = id,
                replicaGroupId = if (normalizedEntry.mdbxDatabaseId != null) {
                    normalizedEntry.copy(id = id).mdbxPasswordObjectId()
                } else {
                    normalizedEntry.replicaGroupId
                }
            )
            if (persistedEntry.replicaGroupId != normalizedEntry.replicaGroupId) {
                passwordEntryDao.updatePasswordEntry(persistedEntry)
            }
            try {
                onEntryPersisted?.invoke(id)
            } catch (hookError: Throwable) {
                // 挂点失败视同镜像失败（KTD-5/R13 零孤儿）：先清除本相位刚落的行再上抛，
                // 交由 commitRoomThenMirror 的失败语义接管（错误不被掩盖）。
                passwordEntryDao.deletePasswordEntryById(id)
                throw hookError
            }
            id to persistedEntry
            },
            mirrorCommit = { (_, persistedEntry) ->
                mdbxRepository?.upsertPassword(persistedEntry)
            },
            rollbackRoom = { (id, _) -> passwordEntryDao.deletePasswordEntryById(id) },
            rollbackMirror = { (_, persistedEntry) ->
                mdbxRepository?.deletePassword(persistedEntry)
            }
        ).first
    }

    suspend fun insertPasswordEntries(entries: List<PasswordEntry>): List<Long> =
        insertPasswordEntries(entries, onEntriesPersisted = null)

    /**
     * 批量复制物化挂点（KTD-5）：语义同 [insertPasswordEntry] 的
     * [onEntryPersisted]——在新 id 生成后回调，顺序与 [entries] 一致；
     * 提交失败时物化行随 rollbackRoom 级联清除。
     * 与单条形态一样不适用于原生 MDBX 行（见 [insertNativeMdbxPasswordCopies]）。
     */
    suspend fun insertPasswordEntries(
        entries: List<PasswordEntry>,
        onEntriesPersisted: (suspend (persistedIds: List<Long>) -> Unit)?,
    ): List<Long> {
        if (entries.any { it.mdbxDatabaseId != null }) {
            require(entries.all { it.id == 0L })
            check(onEntriesPersisted == null) { NATIVE_MDBX_HOOK_UNSUPPORTED }
            val ids = mutableMapOf<Int, Long>()
            entries.withIndex().groupBy { it.value.mdbxDatabaseId }.forEach { (databaseId, group) ->
                val saved = if (databaseId == null) insertPasswordEntries(group.map { it.value })
                    else insertNativeMdbxEntries(group.map { it.value })
                group.zip(saved).forEach { (entry, id) -> ids[entry.index] = id }
            }
            return entries.indices.map { ids.getValue(it) }
        }
        requireRoomIds(entries.map { it.id })
        entries.mapNotNull { it.mdbxDatabaseId }.distinct().forEach { mdbxRepository?.requireRoomMirrorAllowed(it) }
        entries.forEach(MdbxUnknownEntry::requireEditable)
        if (entries.isEmpty()) return emptyList()
        val normalizedEntries = entries.map(BitwardenMutationStateHelper::normalizePasswordInsert)
        return commitRoomThenMirror(
            roomCommit = {
                val ids = passwordEntryDao.insertPasswordEntries(normalizedEntries)
                val persistedEntries = normalizedEntries.mapIndexed { index, entry ->
                    val id = ids[index]
                    entry.copy(
                        id = id,
                        replicaGroupId = if (entry.mdbxDatabaseId != null) {
                            entry.copy(id = id).mdbxPasswordObjectId()
                        } else {
                            entry.replicaGroupId
                        }
                    )
                }
                val entriesNeedingReplicaUpdate = persistedEntries.filterIndexed { index, persistedEntry ->
                    persistedEntry.replicaGroupId != normalizedEntries[index].replicaGroupId
                }
                if (entriesNeedingReplicaUpdate.isNotEmpty()) {
                    passwordEntryDao.updatePasswordEntries(entriesNeedingReplicaUpdate)
                }
                try {
                    onEntriesPersisted?.invoke(ids)
                } catch (hookError: Throwable) {
                    // 挂点失败视同镜像失败（KTD-5/R13 零孤儿）：逐条清除本相位刚落的行再上抛。
                    ids.forEach { id -> passwordEntryDao.deletePasswordEntryById(id) }
                    throw hookError
                }
                ids to persistedEntries
            },
            mirrorCommit = { (_, persistedEntries) ->
                mdbxRepository?.upsertPasswords(persistedEntries.filter { it.mdbxDatabaseId != null })
            },
            rollbackRoom = { (ids, _) ->
                ids.forEach { id -> passwordEntryDao.deletePasswordEntryById(id) }
            },
            rollbackMirror = { (_, persistedEntries) ->
                mdbxRepository?.deletePasswords(persistedEntries.filter { it.mdbxDatabaseId != null })
            }
        ).first
    }

    /**
     * 原生 MDBX 批量复制（U6/KTD-5 在原生优先写入下的形态）：副本行没有编辑器基线，
     * 载荷又在原生提交时定型，所以源条目的自定义字段必须随草稿显式传入——
     * [newEntryFields] 按副本取对应源条目的字段。新行经原生编辑器提交写出，Room 投影
     * （含字段行）随后由原生状态重建。密码历史对 MDBX 是提示类结局，不随行物化。
     *
     * 原生编辑器一次提交有行数上限，超出即整批拒绝，因此按上限分批：批次内原子
     * （任一行被拒则该批不落任何行），批次之间互不回滚——复制不删源，已成功的批次保留。
     * 返回的 id 与 [entries] 按位对应，所在批次失败的位置为 0；全部失败时上抛首个失败。
     */
    suspend fun insertNativeMdbxPasswordCopies(
        entries: List<PasswordEntry>,
        newEntryFields: (PasswordEntry) -> List<CustomFieldDraft>,
    ): List<Long> {
        require(entries.all { it.id == 0L && it.mdbxDatabaseId != null }) {
            "Native MDBX copies require new rows bound to an MDBX database"
        }
        validateNativeMdbxBoundNoteCopies(entries)
        val ids = LongArray(entries.size)
        var firstFailure: Exception? = null
        entries.withIndex().chunked(NATIVE_MDBX_EDITOR_ROW_LIMIT).forEach { batch ->
            try {
                insertNativeMdbxEntries(batch.map { it.value }, newEntryFields).forEachIndexed { offset, id ->
                    ids[batch[offset].index] = id
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (firstFailure == null) firstFailure = failure
                Log.w(TAG, "MDBX copy batch of ${batch.size} rows was rejected: ${failure.javaClass.simpleName}")
            }
        }
        // 一行都没写出时保留调用方的失败呈现（原因随异常上抛），而不是报成“全部失败”的计数。
        if (ids.all { it == 0L }) firstFailure?.let { throw it }
        return ids.toList()
    }

    /** Resolve every bound note before the first copy chunk can commit. */
    private suspend fun validateNativeMdbxBoundNoteCopies(entries: List<PasswordEntry>) {
        val boundEntries = entries.filter { it.boundNoteId != null }
        if (boundEntries.isEmpty()) return
        val dao = requireNotNull(secureItemDao) { "Bound note validation is unavailable" }
        val notes = dao.getItemsByIds(boundEntries.mapNotNull { it.boundNoteId }.distinct()).associateBy { it.id }
        boundEntries.forEach { entry ->
            val note = requireNotNull(notes[entry.boundNoteId]) {
                "A bound note is unavailable in the target MDBX database; no copy batch was started."
            }
            check(note.itemType == takagi.ru.monica.data.ItemType.NOTE &&
                !note.isDeleted && note.mdbxDatabaseId == entry.mdbxDatabaseId) {
                "A bound note is unavailable in the target MDBX database; no copy batch was started."
            }
            val native = requireNotNull(mdbxRepository).loadNativeSecureItem(note)
            check(native.itemType == takagi.ru.monica.data.ItemType.NOTE && !native.isDeleted &&
                native.mdbxDatabaseId == entry.mdbxDatabaseId) {
                "A bound note is unavailable in the target MDBX database; no copy batch was started."
            }
        }
    }

    /** 原生 MDBX 新行：按库分组经原生编辑器提交，返回的 id 与 [entries] 按位对应。 */
    private suspend fun insertNativeMdbxEntries(
        entries: List<PasswordEntry>,
        newEntryFields: ((PasswordEntry) -> List<CustomFieldDraft>)? = null,
    ): List<Long> {
        require(entries.isNotEmpty() && entries.all { it.id == 0L && it.mdbxDatabaseId != null }) {
            "Native MDBX inserts require new rows bound to an MDBX database"
        }
        val ids = mutableMapOf<Int, Long>()
        entries.withIndex().groupBy { it.value.mdbxDatabaseId }.forEach { (databaseId, group) ->
            val saved = requireNotNull(mdbxRepository).saveNativePasswords(group.map { it.value }, newEntryFields)
            group.zip(saved).forEach { (entry, savedEntry) -> ids[entry.index] = savedEntry.id }
        }
        return entries.indices.map { ids.getValue(it) }
    }

    suspend fun updatePasswordEntry(entry: PasswordEntry) {
        val owner = passwordEntryDao.getPasswordEntryById(entry.id)
        if (entry.mdbxDatabaseId != null) {
            require(owner?.mdbxDatabaseId == entry.mdbxDatabaseId) { "Use a verified copy for cross-vault moves" }
            requireNotNull(mdbxRepository).saveNativePasswords(listOf(entry)); return
        }
        require(owner?.mdbxDatabaseId == null) { "Use a verified copy for cross-vault moves" }
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(entry.id)) {
            requireNotNull(monicaKeePassStore).save(requireNotNull(entry.keepassDatabaseId), listOf(entry), emptyMap())
            return
        }
        entry.mdbxDatabaseId?.let { mdbxRepository?.requireRoomMirrorAllowed(it) }
        MdbxUnknownEntry.requireEditable(entry)
        passwordEntryDao.getPasswordEntryById(entry.id)?.let(MdbxUnknownEntry::requireEditable)
        val existingEntry = if (entry.id != 0L) passwordEntryDao.getPasswordEntryById(entry.id) else null
        val normalizedEntry = BitwardenMutationStateHelper.normalizePasswordUpdate(existingEntry, entry).let { candidate ->
            if (candidate.mdbxDatabaseId != null) {
                candidate.copy(replicaGroupId = candidate.mdbxPasswordObjectId(),
                        passwordGroupId = candidate.explicitPasswordGroupId() ?: existingEntry?.explicitPasswordGroupId())
            } else {
                candidate
            }
        }
        commitMirrorThenRoom(
            mirrorCommit = {
                if (normalizedEntry.mdbxDatabaseId != null) {
                    mdbxRepository?.upsertPassword(normalizedEntry)
                }
                if (
                    existingEntry?.mdbxDatabaseId != null &&
                    existingEntry.mdbxDatabaseId != normalizedEntry.mdbxDatabaseId
                ) {
                    mdbxRepository?.deletePassword(existingEntry)
                }
            },
            roomCommit = { passwordEntryDao.updatePasswordEntry(normalizedEntry) },
            rollbackMirror = {
                if (normalizedEntry.mdbxDatabaseId != null) {
                    mdbxRepository?.deletePassword(normalizedEntry)
                }
                if (existingEntry?.mdbxDatabaseId != null) {
                    mdbxRepository?.upsertPassword(existingEntry)
                }
            }
        )
    }

    suspend fun updatePasswordEntries(entries: List<PasswordEntry>) {
        // Validate every native group before the first group can write.
        entries.filter { it.mdbxDatabaseId != null }.groupBy { it.mdbxDatabaseId }.values.forEach { group ->
            requireNativeMdbxEditorWriteWithinLimit(group.size, 0)
        }
        if (entries.any { it.mdbxDatabaseId != null }) {
            entries.groupBy { it.mdbxDatabaseId }.forEach { (databaseId, group) ->
                if (databaseId == null) updatePasswordEntries(group)
                else {
                    require(group.all { passwordEntryDao.getPasswordEntryById(it.id)?.mdbxDatabaseId == databaseId })
                    requireNotNull(mdbxRepository).saveNativePasswords(group)
                }
            }
            return
        }
        require(entries.all { passwordEntryDao.getPasswordEntryById(it.id)?.mdbxDatabaseId == null }) {
            "Use a verified copy for cross-vault moves"
        }
        val nativeEntries = entries.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }
        if (nativeEntries.isNotEmpty()) {
            check(nativeEntries.all { monicaKeePassStore?.databaseId(it.id) == it.keepassDatabaseId && it.mdbxDatabaseId == null && it.bitwardenVaultId == null }) {
                "Original KeePass ownership changes require verified copies"
            }
            nativeEntries.groupBy { requireNotNull(it.keepassDatabaseId) }.forEach { (databaseId, rows) ->
                requireNotNull(monicaKeePassStore).save(databaseId, rows, emptyMap())
            }
            updatePasswordEntries(entries - nativeEntries.toSet())
            return
        }
        entries.mapNotNull { it.mdbxDatabaseId }.distinct().forEach { mdbxRepository?.requireRoomMirrorAllowed(it) }
        entries.forEach(MdbxUnknownEntry::requireEditable)
        passwordEntryDao.getPasswordsByIds(entries.map { it.id }).forEach(MdbxUnknownEntry::requireEditable)
        if (entries.isEmpty()) return
        val existingEntriesById = passwordEntryDao
            .getPasswordsByIds(entries.map { it.id })
            .associateBy { it.id }
        val normalizedEntries = entries.map { entry ->
            val existingEntry = existingEntriesById[entry.id]
            BitwardenMutationStateHelper.normalizePasswordUpdate(existingEntry, entry).let { candidate ->
                if (candidate.mdbxDatabaseId != null) {
                    candidate.copy(replicaGroupId = candidate.mdbxPasswordObjectId(),
                        passwordGroupId = candidate.explicitPasswordGroupId() ?: existingEntry?.explicitPasswordGroupId())
                } else {
                    candidate
                }
            }
        }
        val previousMdbxEntries = normalizedEntries.mapNotNull { normalizedEntry ->
                val existingEntry = existingEntriesById[normalizedEntry.id]
                existingEntry?.takeIf {
                    it.mdbxDatabaseId != null &&
                        it.mdbxDatabaseId != normalizedEntry.mdbxDatabaseId
                }
            }
        val nextMdbxEntries = normalizedEntries.filter { it.mdbxDatabaseId != null }
        commitMirrorThenRoom(
            mirrorCommit = {
                mdbxRepository?.upsertPasswords(nextMdbxEntries)
                mdbxRepository?.deletePasswords(previousMdbxEntries)
            },
            roomCommit = { passwordEntryDao.updatePasswordEntries(normalizedEntries) },
            rollbackMirror = {
                mdbxRepository?.deletePasswords(nextMdbxEntries)
                mdbxRepository?.upsertPasswords(
                    existingEntriesById.values.filter { it.mdbxDatabaseId != null }
                )
            }
        )
    }

    internal suspend fun hasKeePassRows(databaseId: Long) = passwordEntryDao.hasKeePassRows(databaseId)

    internal suspend fun applyKeePassProjection(block: suspend () -> Unit) =
        passwordEntryDao.applyKeePassProjection(block)

    suspend fun updatePasswordUpdatedAt(id: Long, updatedAt: java.util.Date) {
        passwordEntryDao.updateUpdatedAt(id, updatedAt)
    }
    
    suspend fun deletePasswordEntry(entry: PasswordEntry) {
        if (entry.mdbxDatabaseId != null) { requireNotNull(mdbxRepository).deletePassword(entry); return }
        MdbxUnknownEntry.requireEditable(entry)
        passwordEntryDao.getPasswordEntryById(entry.id)?.let(MdbxUnknownEntry::requireEditable)
        commitMirrorThenRoom(
            mirrorCommit = { mdbxRepository?.deletePassword(entry) },
            roomCommit = { passwordEntryDao.deletePasswordEntry(entry) },
            rollbackMirror = { mdbxRepository?.upsertPassword(entry) }
        )
    }

    suspend fun deletePasswordEntries(entries: List<PasswordEntry>) {
        val nativeMdbx = entries.filter { it.mdbxDatabaseId != null }
        if (nativeMdbx.isNotEmpty()) {
            requireNotNull(mdbxRepository).deletePasswords(nativeMdbx)
            deletePasswordEntries(entries - nativeMdbx.toSet()); return
        }
        val native = entries.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.id) }
        if (native.isNotEmpty()) {
            requireNotNull(monicaKeePassStore).delete(native, false)
            deletePasswordEntries(entries - native.toSet())
            return
        }
        entries.forEach(MdbxUnknownEntry::requireEditable)
        passwordEntryDao.getPasswordsByIds(entries.map { it.id }).forEach(MdbxUnknownEntry::requireEditable)
        if (entries.isEmpty()) return
        val mdbxEntries = entries.filter { it.mdbxDatabaseId != null }
        commitMirrorThenRoom(
            mirrorCommit = { mdbxRepository?.deletePasswords(mdbxEntries) },
            roomCommit = { passwordEntryDao.deletePasswordEntries(entries) },
            rollbackMirror = { mdbxRepository?.upsertPasswords(mdbxEntries) }
        )
    }
    
    suspend fun deletePasswordEntryById(id: Long) {
        val native = passwordEntryDao.getPasswordEntryById(id)?.takeIf { it.mdbxDatabaseId != null }
        if (native != null) { deletePasswordEntry(requireNotNull(mdbxRepository).loadNativePassword(native)); return }
        passwordEntryDao.getPasswordEntryById(id)?.let(MdbxUnknownEntry::requireEditable)
        val entry = passwordEntryDao.getPasswordEntryById(id)
        commitMirrorThenRoom(
            mirrorCommit = { entry?.let { mdbxRepository?.deletePassword(it) } },
            roomCommit = { passwordEntryDao.deletePasswordEntryById(id) },
            rollbackMirror = { entry?.let { mdbxRepository?.upsertPassword(it) } }
        )
    }

    private suspend fun PasswordEntry.mdbxPasswordObjectId(): String {
        // A native UUID is an object identity only when the source confirms it;
        // old unrelated replica UUIDs still follow the legacy repair path.
        val nativeId = replicaGroupId?.takeIf {
            runCatching { UUID.fromString(it).toString() == it }.getOrDefault(false)
        }
        if (nativeId != null && mdbxDatabaseId != null && mdbxRepository != null) {
            val source = mdbxRepository.readStoredEntries(mdbxDatabaseId).firstOrNull { it.entryId == nativeId }
            if (source != null) {
                require(!source.deleted && source.entryType == "login") { "MDBX native password is unavailable" }
                return nativeId
            }
        }
        return replicaGroupId
            ?.takeIf { it.isMdbxPasswordObjectId() }
            ?: id.takeIf { it > 0 }?.let { "password:$it" }
            ?: "password:${UUID.randomUUID()}"
    }

    private fun String.isMdbxPasswordObjectId(): Boolean =
        startsWith("password:") && length > "password:".length

    suspend fun archivePasswordById(id: Long) {
        val row = getPasswordEntryById(id)
        if (row?.mdbxDatabaseId != null) { updatePasswordEntry(row.copy(isArchived = true)); return }
        passwordEntryDao.archiveById(id)
    }

    suspend fun archivePasswordsByIds(ids: List<Long>) {
        val native = passwordEntryDao.getPasswordsByIds(ids).filter { it.mdbxDatabaseId != null }
        if (native.isNotEmpty()) {
            updatePasswordEntries(native.map { requireNotNull(mdbxRepository).loadNativePassword(it).copy(isArchived = true) })
            archivePasswordsByIds(ids - native.map { it.id }.toSet()); return
        }
        if (ids.isEmpty()) return
        passwordEntryDao.archiveByIds(ids)
    }

    suspend fun unarchivePasswordById(id: Long) {
        val row = getPasswordEntryById(id)
        if (row?.mdbxDatabaseId != null) { updatePasswordEntry(row.copy(isArchived = false)); return }
        passwordEntryDao.unarchiveById(id)
    }

    suspend fun unarchivePasswordsByIds(ids: List<Long>) {
        val native = passwordEntryDao.getPasswordsByIds(ids).filter { it.mdbxDatabaseId != null }
        if (native.isNotEmpty()) {
            updatePasswordEntries(native.map { requireNotNull(mdbxRepository).loadNativePassword(it).copy(isArchived = false) })
            unarchivePasswordsByIds(ids - native.map { it.id }.toSet()); return
        }
        if (ids.isEmpty()) return
        passwordEntryDao.unarchiveByIds(ids)
    }

    suspend fun getArchiveSyncMeta(entryId: Long): PasswordArchiveSyncMeta? {
        return passwordArchiveSyncMetaDao?.getByEntryId(entryId)
    }

    suspend fun upsertArchiveSyncMeta(meta: PasswordArchiveSyncMeta) {
        passwordArchiveSyncMetaDao?.upsert(meta)
    }

    suspend fun deleteArchiveSyncMeta(entryId: Long) {
        passwordArchiveSyncMetaDao?.deleteByEntryId(entryId)
    }

    suspend fun deleteArchiveSyncMeta(entryIds: List<Long>) {
        if (entryIds.isEmpty()) return
        passwordArchiveSyncMetaDao?.deleteByEntryIds(entryIds)
    }

    fun getPasswordHistoryByEntryId(entryId: Long): Flow<List<PasswordHistoryEntry>> {
        return passwordHistoryDao?.getHistoryByEntryId(entryId) ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    fun getBitwardenSyncRawRecords(
        vaultId: Long,
        cipherId: String
    ): Flow<List<BitwardenSyncRawEntryRecord>> {
        if (cipherId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return bitwardenSyncRawEntryRecordDao?.getByCipherFlow(vaultId, cipherId)
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }

    suspend fun getPasswordHistoryByEntryIdSync(entryId: Long): List<PasswordHistoryEntry> {
        return passwordHistoryDao?.getHistoryByEntryIdSync(entryId) ?: emptyList()
    }

    suspend fun insertPasswordHistory(entry: PasswordHistoryEntry): Long {
        return passwordHistoryDao?.insert(entry) ?: -1L
    }

    suspend fun updatePasswordHistoryPassword(historyId: Long, password: String) {
        passwordHistoryDao?.updatePasswordById(historyId, password)
    }

    suspend fun trimPasswordHistory(entryId: Long, limit: Int) {
        passwordHistoryDao?.trimToLimit(entryId, limit)
    }

    suspend fun deletePasswordHistoryById(id: Long) {
        passwordHistoryDao?.deleteById(id)
    }

    suspend fun clearPasswordHistory(entryId: Long) {
        passwordHistoryDao?.deleteByEntryId(entryId)
    }
    
    suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        val existingEntry = getPasswordEntryById(id) ?: return
        updatePasswordEntry(
            existingEntry.copy(
                isFavorite = isFavorite,
                updatedAt = Date()
            )
        )
    }
    
    suspend fun updateGroupCoverStatus(id: Long, isGroupCover: Boolean) {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) {
            updatePasswordEntry(requireNotNull(getPasswordEntryById(id)).copy(isGroupCover = isGroupCover))
            return
        }
        passwordEntryDao.updateGroupCoverStatus(id, isGroupCover)
    }
    
    suspend fun setGroupCover(id: Long, website: String) {
        if (takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(id)) {
            updatePasswordEntry(requireNotNull(getPasswordEntryById(id)).copy(isGroupCover = true, website = website))
            return
        }
        passwordEntryDao.setGroupCover(id, website)
    }
    
    suspend fun updateSortOrders(items: List<Pair<Long, Int>>) {
        val mdbx = items.mapNotNull { (id, order) -> passwordEntryDao.getPasswordEntryById(id)?.takeIf { it.mdbxDatabaseId != null }?.let { it to order } }
        if (mdbx.isNotEmpty()) {
            updatePasswordEntries(mdbx.map { (row, order) -> requireNotNull(mdbxRepository).loadNativePassword(row).copy(sortOrder = order) })
            updateSortOrders(items.filterNot { pair -> mdbx.any { it.first.id == pair.first } }); return
        }
        if (items.isEmpty()) return
        val nativeItems = items.filter { takagi.ru.monica.keepass.KeePassMonicaPasswordStore.isUiId(it.first) }
        if (nativeItems.isNotEmpty()) {
            updatePasswordEntries(nativeItems.map { (id, order) -> requireNotNull(getPasswordEntryById(id)).copy(sortOrder = order) })
            updateSortOrders(items - nativeItems.toSet())
            return
        }
        val orderById = items.toMap()
        val previousEntries = passwordEntryDao.getPasswordsByIds(orderById.keys.toList())
        val reorderedEntries = previousEntries.mapNotNull { entry ->
            orderById[entry.id]?.let { sortOrder -> entry.copy(sortOrder = sortOrder) }
        }
        commitMirrorThenRoom(
            mirrorCommit = {
                mirrorSortOrderEntries(reorderedEntries)
            },
            roomCommit = { passwordEntryDao.updateSortOrders(items) },
            rollbackMirror = {
                mirrorSortOrderEntries(previousEntries)
            }
        )
    }

    private suspend fun mirrorSortOrderEntries(entries: List<PasswordEntry>) {
        val repository = mdbxRepository ?: return
        entries
            .filter { it.mdbxDatabaseId != null && !MdbxUnknownEntry.isProjection(it) }
            .groupBy { it.mdbxDatabaseId }
            .values
            .forEach { group ->
                try {
                    repository.upsertPasswords(group)
                } catch (error: MdbxVaultNotFoundException) {
                    Log.w(TAG, "Skipping sort mirror for removed MDBX database ${error.databaseId}")
                }
            }
    }
    
    suspend fun getPasswordEntriesCount(): Int {
        return passwordEntryDao.getPasswordEntriesCount()
    }

    /**
     * 获取本地密码条目数量（排除 KeePass 和 Bitwarden 的数据）
     */
    suspend fun getLocalEntriesCount(): Int {
        return passwordEntryDao.getLocalEntriesCount()
    }

    /**
     * 获取本地已删除密码条目数量（排除 KeePass 和 Bitwarden 的数据）
     */
    suspend fun getLocalDeletedEntriesCount(): Int {
        return passwordEntryDao.getLocalDeletedEntriesCount()
    }
    
    suspend fun deleteAllPasswordEntries() {
        passwordEntryDao.deleteAllPasswordEntries()
    }
    
    /**
     * 检查是否存在重复的密码条目
     */
    suspend fun isDuplicateEntry(title: String, username: String, website: String): Boolean {
        return passwordEntryDao.findDuplicateEntry(title, username, website) != null
    }

    /**
     * 获取重复的密码条目
     */
    suspend fun getDuplicateEntry(title: String, username: String, website: String): PasswordEntry? {
        return passwordEntryDao.findDuplicateEntry(title, username, website)
    }

    /**
     * 仅在 Monica 本地库范围内查重（排除 KeePass / Bitwarden）
     */
    suspend fun getLocalDuplicateEntry(title: String, username: String, website: String): PasswordEntry? {
        return passwordEntryDao.findLocalDuplicateByKey(
            title.lowercase(Locale.ROOT),
            username.lowercase(Locale.ROOT),
            website.lowercase(Locale.ROOT)
        )
    }

    suspend fun getDuplicateCandidates(title: String, username: String, website: String): List<PasswordEntry> {
        return passwordEntryDao.findActiveDuplicateCandidatesByKey(
            title.lowercase(Locale.ROOT),
            username.lowercase(Locale.ROOT),
            website.lowercase(Locale.ROOT)
        )
    }

    suspend fun getLocalDuplicateCandidates(title: String, username: String, website: String): List<PasswordEntry> {
        return passwordEntryDao.findLocalDuplicateCandidatesByKey(
            title.lowercase(Locale.ROOT),
            username.lowercase(Locale.ROOT),
            website.lowercase(Locale.ROOT)
        )
    }

    suspend fun getDuplicateEntryInKeePass(
        databaseId: Long,
        title: String,
        username: String,
        website: String,
        groupPath: String?
    ): PasswordEntry? {
        return passwordEntryDao.findDuplicateEntryInKeePass(databaseId, title, username, website, groupPath)
    }

    suspend fun getPasswordEntriesByKeePassDatabaseSync(databaseId: Long): List<PasswordEntry> {
        return passwordEntryDao.getPasswordEntriesByKeePassDatabaseSync(databaseId)
    }
    
    /**
     * 按包名和用户名查询密码(自动填充保存功能)
     */
    suspend fun findByPackageAndUsername(packageName: String, username: String): PasswordEntry? {
        return passwordEntryDao.findByPackageAndUsername(packageName, username)
            ?.takeUnless { it.isExternalSteamMaFileEntry() }
    }
    
    /**
     * 按网站和用户名查询密码(自动填充保存功能)
     */
    suspend fun findByDomainAndUsername(domain: String, username: String): PasswordEntry? {
        return passwordEntryDao.findByDomainAndUsername(domain, username)
            ?.takeUnless { it.isExternalSteamMaFileEntry() }
    }
    
    /**
     * 按包名查询所有密码
     */
    suspend fun findByPackageName(packageName: String): List<PasswordEntry> {
        return passwordEntryDao.findByPackageName(packageName)
            .withoutExternalSteamMaFileEntries()
    }
    
    /**
     * 按网站域名查询所有密码
     */
    suspend fun findByDomain(domain: String): List<PasswordEntry> {
        return passwordEntryDao.findByDomain(domain)
            .withoutExternalSteamMaFileEntries()
    }
    
    /**
     * 检查是否存在完全相同的密码
     */
    suspend fun findExactMatch(packageName: String, username: String, encryptedPassword: String): PasswordEntry? {
        return passwordEntryDao.findExactMatch(packageName, username, encryptedPassword)
            ?.takeUnless { it.isExternalSteamMaFileEntry() }
    }

    suspend fun updateAppAssociationByWebsite(website: String, packageName: String, appName: String) {
        val native = passwordEntryDao.getActiveMdbxEntriesByWebsite(website)
        updatePasswordEntries(native.map { requireNotNull(mdbxRepository).loadNativePassword(it).copy(appPackageName = packageName, appName = appName) })
        passwordEntryDao.updateAppAssociationByWebsite(website, packageName, appName)
    }

    suspend fun updateAppAssociationByTitle(title: String, packageName: String, appName: String) {
        val native = passwordEntryDao.getActiveMdbxEntriesByTitle(title)
        updatePasswordEntries(native.map { requireNotNull(mdbxRepository).loadNativePassword(it).copy(appPackageName = packageName, appName = appName) })
        passwordEntryDao.updateAppAssociationByTitle(title, packageName, appName)
    }

    /**
     * 更新绑定的验证器密钥
     */
    suspend fun clearLocalAccountAuthenticator(
        boundId: Long,
        matchesKey: (String) -> Boolean,
        retainsBinding: (takagi.ru.monica.data.SecureItem, Set<Long>) -> Boolean
    ): Boolean = passwordEntryDao.clearLocalAccountAuthenticator(boundId, matchesKey, retainsBinding)

    suspend fun updateAuthenticatorKey(id: Long, authenticatorKey: String) {
        val existing = getPasswordEntryById(id) ?: return
        updatePasswordEntry(
            existing.copy(
                authenticatorKey = authenticatorKey,
                updatedAt = Date()
            )
        )
    }

    /**
     * 更新绑定的通行密钥元数据
     */
    suspend fun updatePasskeyBindings(id: Long, passkeyBindings: String) {
        val existing = getPasswordEntryById(id) ?: return
        updatePasswordEntry(
            existing.copy(
                passkeyBindings = passkeyBindings,
                updatedAt = Date()
            )
        )
    }
}

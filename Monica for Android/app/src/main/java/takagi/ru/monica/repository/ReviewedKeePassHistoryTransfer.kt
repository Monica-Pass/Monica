package takagi.ru.monica.repository

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import takagi.ru.monica.credentialexchange.ImportDestination
import takagi.ru.monica.credentialexchange.ImportDestinationKind
import takagi.ru.monica.data.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.KeePassKdbxService
import java.util.Date
import java.util.UUID

/** An in-memory plan. It retains the original encrypted rows, never a persisted approval or key. */
internal class ReviewedKeePassHistoryTransfer private constructor(
    private val repo: DatabaseManagerRepository,
    private val databaseId: Long,
    private val group: UUID,
    private val targetRevision: String,
    private val localRevision: String,
    private val rows: List<PasswordEntry>,
    private val history: Map<Long, List<PasswordHistoryEntry>>,
    private val copy: Boolean,
    private val appGeneration: Long,
    private val keyGeneration: Long,
    private val vaultGeneration: Long,
) {
    private fun requireSession() {
        check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == appGeneration &&
            SecurityManager.dataReadGeneration.value == keyGeneration && repo.kdbx.isDatabaseUnlocked(databaseId) &&
            (KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L) == vaultGeneration &&
            !repo.kdbx.isDatabaseReadOnly(databaseId)) { "Unlock both vaults and review the transfer again" }
    }

    private suspend fun requireSources() {
        requireSession()
        check(managerLocalRevision(repo) == localRevision)
        for (row in rows) {
            check(repo.db.passwordEntryDao().getPasswordEntryById(row.id) == row &&
                repo.db.passwordHistoryDao().getHistoryByEntryIdSync(row.id) == history.getValue(row.id)) {
                "The source or its history changed; review the transfer again"
            }
        }
    }

    suspend fun requireCurrent() = withContext(Dispatchers.IO) {
        requireSources()
        check(repo.kdbx.currentNativeSourceRevision(databaseId).sha256 == targetRevision)
    }

    suspend fun execute() = withContext(Dispatchers.IO) {
        val caller = currentCoroutineContext()
        requireCurrent()
        val prepared = rows.map { row ->
            caller.ensureActive()
            requireSession()
            val draft = row.copy(id = 0, categoryId = null, keepassEntryUuid = UUID.randomUUID().toString(),
                password = managerDecryptStoredSensitiveValue(repo, row.password))
            val versions = history.getValue(row.id).asReversed().map { version ->
                val value = managerDecryptStoredSensitiveValue(repo, version.password)
                check(value.isNotEmpty() && !value.contains("{REF:", ignoreCase = true))
                value to version.lastUsedAt.time
            }
            check(!draft.password.contains("{REF:", ignoreCase = true))
            draft to versions
        }
        repo.kdbx.writeReviewedLocalHistory(databaseId, targetRevision, group, prepared,
            checkActive = { caller.ensureActive(); requireSession() },
            finishVerified = {
                // Keep the target mutation lock until the conditional local transaction commits.
                repo.db.withTransaction {
                    caller.ensureActive()
                    requireSources()
                    if (!copy) for (row in rows) {
                        repo.db.passwordEntryDao().updatePasswordEntry(row.copy(isDeleted = true, deletedAt = Date()))
                    }
                    caller.ensureActive()
                    requireSession()
                }
            })
    }

    companion object {
        // This writer supports only the exact independent data it can verify. Other roles and
        // origins keep their own storage adapters and never flow through this writer.
        private fun supported(row: PasswordEntry): Boolean =
            row.id > 0 && row == PasswordEntry(id = row.id, title = row.title, website = row.website,
                username = row.username, password = row.password, notes = row.notes, createdAt = row.createdAt,
                updatedAt = row.updatedAt, categoryId = row.categoryId, isFavorite = row.isFavorite,
                sortOrder = row.sortOrder) &&
                listOf(row.title, row.username, row.website, row.notes).none { it.contains("{REF:", true) }

        suspend fun prepare(context: Context, databaseId: Long, groupPath: String?, groupUuid: String?,
            entries: List<PasswordEntry>, copy: Boolean): ReviewedKeePassHistoryTransfer? = withContext(Dispatchers.IO) {
            if (entries.isEmpty() || entries.any { !supported(it) } || entries.map { it.id }.distinct().size != entries.size)
                return@withContext null
            val repo = DatabaseManagerRepository(context)
            val app = SessionManager.lockGeneration.value
            val key = SecurityManager.dataReadGeneration.value
            val vault = KeePassKdbxService.nativeLockVersions.value[databaseId] ?: 0L
            val registration = requireNotNull(repo.db.localKeePassDatabaseDao().getDatabaseById(databaseId))
            if (registration.isRemoteSource() || registration.resolvedActiveStorageLocation() != KeePassStorageLocation.INTERNAL)
                return@withContext null
            check(SessionManager.isUnlocked.value && repo.kdbx.isDatabaseUnlocked(databaseId) && !repo.kdbx.isDatabaseReadOnly(databaseId))
            val browser = repo.keepass.openNativeBrowser(databaseId).getOrThrow()
            val group = when {
                groupUuid != null -> browser.groups.single { it.identity.groupUuid.toString() == groupUuid }
                groupPath != null -> browser.groupsByLegacyPath[groupPath]?.singleOrNull() ?: error("Destination folder changed")
                else -> browser.rootGroup
            }
            check(!group.isInRecycleBin && (groupPath == null || group.legacyPath == groupPath))
            val ids = entries.map { it.id }
            if (ids.chunked(250).any { repo.db.customFieldDao().getFieldsByEntryIds(it).isNotEmpty() ||
                    repo.db.attachmentDao().getActiveByParents(it).isNotEmpty() }) return@withContext null
            // Binding and native portability failures are hard stops even when a user selects omit.
            val revision = managerLocalRevision(repo)
            val preflight = repo.preflightTransfer(DatabaseManagerLocation(ImportDestination.Local),
                DatabaseManagerLocation(ImportDestination(ImportDestinationKind.KEEPASS, databaseId),
                    group.identity.groupUuid.toString().takeUnless { group == browser.rootGroup }),
                ids.map { "password:$it" }.toSet(), copy, expectedRevision = revision)
            check(preflight.failures.isEmpty()) { "The selected records cannot be transferred independently" }
            val history = ids.associateWith { repo.db.passwordHistoryDao().getHistoryByEntryIdSync(it) }
            if (history.values.all { it.isEmpty() }) return@withContext null
            ReviewedKeePassHistoryTransfer(repo, databaseId, group.identity.groupUuid, browser.sourceRevision.sha256,
                revision, entries, history, copy, app, key, vault).also { it.requireCurrent() }
        }
    }
}

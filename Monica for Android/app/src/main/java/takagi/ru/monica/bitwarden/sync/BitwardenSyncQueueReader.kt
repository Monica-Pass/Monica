package takagi.ru.monica.bitwarden.sync

import androidx.room.withTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.navigation.Screen
import kotlinx.coroutines.flow.*
import takagi.ru.monica.bitwarden.BitwardenVaultIdentity
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.bitwarden.service.BitwardenSyncIssueReport
import takagi.ru.monica.bitwarden.service.SyncIssuePhase
import takagi.ru.monica.bitwarden.service.SyncIssueReason
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.bitwarden.BitwardenConflictSummary
import takagi.ru.monica.data.bitwarden.BitwardenSyncQueueRecord
import takagi.ru.monica.data.bitwarden.BitwardenVault
import takagi.ru.monica.security.SessionManager

internal data class BitwardenSyncQueueSnapshot(
    val vaultId: Long,
    val identity: String = "",
    val vaultGeneration: Long = -1,
    val lockGeneration: Long = -1,
    val locked: Boolean = true,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val items: List<BitwardenSyncQueueRecord> = emptyList(),
    val conflicts: List<BitwardenConflictSummary> = emptyList(),
) {
    val conflictCipherIds: Set<String> = conflicts.mapTo(mutableSetOf()) { it.bitwardenCipherId }
}

internal data class BitwardenSyncQueueSummary(val pending: Int = 0, val failed: Int = 0, val conflicts: Int = 0)

internal fun queueRowsWithConflicts(
    rows: List<BitwardenSyncQueueRecord>,
    conflicts: List<BitwardenConflictSummary>,
): List<BitwardenSyncQueueRecord> {
    if (conflicts.isEmpty()) return rows
    val byCipher = conflicts.associateBy { it.bitwardenCipherId }
    val shown = mutableSetOf<String>()
    return buildList {
        for (row in rows) {
            if (row.kind != "CIPHER" || row.itemId !in byCipher || row.operation != "UPDATE") add(row)
            else if (shown.add(row.itemId)) add(row.copy(status = "CONFLICT"))
        }
        for ((id, conflict) in byCipher) {
            if (id !in shown) add(BitwardenSyncQueueRecord("conflict:${conflict.id}", id,
                conflict.entryTitle, "CIPHER", "UPDATE", "CONFLICT"))
        }
    }
}

internal fun BitwardenVault.queueIdentity(): String = accountKey + "\u0000" +
    BitwardenVaultIdentity.buildAccountKey(serverUrl, userId, BitwardenVaultIdentity.resolveCanonicalEmail(this))

/** Pure revocation check also used at rendering/click time, after an asynchronous Room emission. */
internal fun BitwardenSyncQueueSnapshot.isCurrent(
    identity: String?, vaultGeneration: Long, lockGeneration: Long, unlocked: Boolean,
): Boolean = !locked && unlocked && this.identity == identity &&
    this.vaultGeneration == vaultGeneration && this.lockGeneration == lockGeneration

private fun BitwardenSyncIssueReport?.failedItems(): Set<Pair<String, String>> =
    this?.items.orEmpty().asSequence().filterNot { issue ->
        issue.savedConflict || (issue.phase == SyncIssuePhase.DOWNLOAD && issue.reason == SyncIssueReason.PARTIAL_CUSTOM_FIELDS)
    }.map { it.kind.name to it.itemId }.toSet()

internal fun summarizeBitwardenQueue(
    snapshots: Collection<BitwardenSyncQueueSnapshot>,
    reports: Map<Long, BitwardenSyncIssueReport>,
): BitwardenSyncQueueSummary {
    var pending = 0
    var failed = 0
    var conflicts = 0
    snapshots.filterNot { it.locked }.forEach { snapshot ->
        conflicts += snapshot.conflictCipherIds.size
        val failures = snapshot.items.filter { it.status == "FAILED" }
            .mapTo(mutableSetOf()) { it.kind to it.itemId }
        failures += reports[snapshot.vaultId].failedItems()
        pending += snapshot.items.asSequence().filter { it.status != "FAILED" && it.status != "CONFLICT" }
            .map { it.kind to it.itemId }.distinct().count { it !in failures }
        failed += failures.size
    }
    return BitwardenSyncQueueSummary(pending, failed, conflicts)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class BitwardenSyncQueueReader(
    private val database: PasswordDatabase,
    private val repository: BitwardenRepository,
    context: android.content.Context,
) {
    private val attachmentQueue = takagi.ru.monica.credentialexchange.BitwardenImportAttachmentQueue(context.applicationContext)

    private fun attachmentRows(vaultId: Long): Flow<List<BitwardenSyncQueueRecord>> =
        attachmentQueue.observePendingIds(vaultId).distinctUntilChanged().flatMapLatest { ids ->
            if (ids.isEmpty()) flowOf(emptyList())
            else combine(ids.sorted().chunked(400).map { batch -> database.attachmentDao().observeBitwardenPendingMetadata(vaultId, batch) }) { batches -> batches.flatMap { it } }
        }

    // Titles and project IDs are shared by sibling credentials. Resolve the actual cipher
    // at click time, including when the comparison snapshot itself cannot be opened.
    suspend fun itemRoute(vaultId: Long, cipherId: String, conflictId: Long?, edit: Boolean): String? = database.withTransaction {
        val conflict = conflictId?.let { id ->
            database.bitwardenConflictBackupDao().latestUnresolved(vaultId, cipherId)
                ?.takeIf { it.id == id } ?: return@withTransaction null
        }
        val passwords = database.passwordEntryDao().getAllByBitwardenCipherIdInVault(vaultId, cipherId)
        val item = database.secureItemDao().getByBitwardenCipherIdInVault(vaultId, cipherId)
        val entry = passwords.singleOrNull()
        if (entry != null && (conflict?.entryId != null || conflict == null && item == null)) {
            if (entry.isDeleted || conflict != null && conflict.entryId != entry.id) return@withTransaction null
            return@withTransaction when {
                !edit -> Screen.PasswordDetail.createRoute(entry.id)
                entry.isWifiEntry() -> Screen.AddEditWifi.createRoute(entry.id)
                entry.loginType.equals("ssh_key", true) -> Screen.AddEditSshKey.createRoute(entry.id)
                else -> Screen.AddEditPassword.createRoute(entry.id)
            }
        }
        if (item == null || item.isDeleted || conflict?.entryId != null || conflict == null && passwords.isNotEmpty()) {
            return@withTransaction null
        }
        when (item.itemType) {
            ItemType.NOTE -> if (edit) Screen.AddEditNote.createRoute(item.id) else Screen.NoteDetail.createRoute(item.id)
            ItemType.BANK_CARD -> if (edit) Screen.AddEditBankCard.createRoute(item.id) else "bank_card_detail/${item.id}"
            ItemType.DOCUMENT -> if (edit) Screen.AddEditDocument.createRoute(item.id) else Screen.DocumentDetail.createRoute(item.id)
            ItemType.TOTP -> Screen.AddEditTotp.createRoute(item.id)
            else -> null
        }
    }

    fun observeAll(): Flow<Map<Long, BitwardenSyncQueueSnapshot>> = repository.getAllVaultsFlow()
        .map { vaults -> vaults.map { it.id }.sorted() }.distinctUntilChanged()
        .flatMapLatest { ids ->
            if (ids.isEmpty()) flowOf(emptyMap())
            else combine(ids.map(::observe)) { snapshots -> snapshots.associateBy { it.vaultId } }
        }

    fun isCurrent(snapshot: BitwardenSyncQueueSnapshot, vault: BitwardenVault?): Boolean = snapshot.isCurrent(
        identity = vault?.queueIdentity(),
        vaultGeneration = repository.getVaultSessionGeneration(snapshot.vaultId),
        lockGeneration = SessionManager.lockGeneration.value,
        unlocked = SessionManager.isUnlocked.value && vault?.isLocked == false &&
            repository.isVaultUnlocked(snapshot.vaultId),
    )

    private fun observe(vaultId: Long): Flow<BitwardenSyncQueueSnapshot> = combine(
        database.bitwardenVaultDao().getVaultByIdFlow(vaultId),
        repository.getVaultSessionGenerationFlow(vaultId),
        SessionManager.isUnlocked,
        SessionManager.lockGeneration,
    ) { vault, generation, unlocked, lockGeneration ->
        BitwardenSyncQueueSnapshot(vaultId, vault?.queueIdentity().orEmpty(), generation, lockGeneration,
            locked = !unlocked || vault == null || vault.isLocked || !repository.isVaultUnlocked(vaultId))
    }.distinctUntilChanged().flatMapLatest { access ->
        if (access.locked) flowOf(access)
        else combine(
            database.bitwardenPendingOperationDao().observeQueueRecords(vaultId),
            attachmentRows(vaultId),
            database.bitwardenConflictBackupDao().observeConflictSummaries(vaultId),
        ) { ordinary, attachments, summaries ->
            val conflicts = summaries.map { it.copy(entryTitle = it.entryTitle.filterNot(Char::isISOControl).take(200)) }
            val rows = queueRowsWithConflicts((ordinary + attachments).distinctBy { it.queueKey }, conflicts)
            val sends = if (rows.any { it.kind == "SEND" }) repository.getSends(vaultId).associateBy { it.bitwardenSendId } else emptyMap()
            access.copy(conflicts = conflicts, items = rows.map { row ->
                row.copy(title = (if (row.kind == "SEND") sends[row.itemId]?.name else row.title)?.filterNot(Char::isISOControl)?.take(200),
                    itemId = row.itemId.filterNot(Char::isISOControl).take(256))
            })
        }.combine(repository.syncIssueReports.map { it[vaultId].failedItems() }.distinctUntilChanged()) { snapshot, failures ->
            // Re-read identity after Room finishes; an old account or lock epoch cannot publish names.
            val vault = database.bitwardenVaultDao().getVaultById(vaultId)
            if (!isCurrent(access, vault)) BitwardenSyncQueueSnapshot(vaultId)
            else if (failures.isEmpty()) snapshot
            else snapshot.copy(items = snapshot.items.map { row ->
                if (row.status == "PENDING" && (row.kind to row.itemId) in failures) row.copy(status = "FAILED") else row
            })
        }
            .onStart { emit(access.copy(loading = true)) }
            .catch { emit(access.copy(failed = true)) }
    }
}

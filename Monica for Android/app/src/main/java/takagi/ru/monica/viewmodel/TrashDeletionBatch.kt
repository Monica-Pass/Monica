package takagi.ru.monica.viewmodel

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import takagi.ru.monica.R
import takagi.ru.monica.bitwarden.repository.BitwardenRepository
import takagi.ru.monica.data.PasswordDatabase
import takagi.ru.monica.data.PasswordEntry
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.repository.KeePassCompatibilityBridge
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.utils.AppLocaleStringResolver

internal class TrashDeletionBatch(
    private val database: PasswordDatabase,
    private val bitwarden: BitwardenRepository,
    private val keepass: KeePassCompatibilityBridge,
    private val strings: AppLocaleStringResolver
) {
    private val passwordDao = database.passwordEntryDao()
    private val secureDao = database.secureItemDao()
    private val mutex = Mutex()

    suspend fun delete(passwords: List<PasswordEntry>, items: List<SecureItem>, generation: Long): Result<Unit> =
        mutex.withLock {
            val batch = Selection(generation)
            batch.removeSources(passwords.distinctBy { it.id }, items.distinctBy { it.id })
            batch.commit()
        }

    private class Source<T>(val row: T, val vaultId: Long?, val cipherId: String?, val fileId: Long?)

    private inner class Selection(private val generation: Long) {
        private val readyPasswords = mutableListOf<PasswordEntry>()
        private val readyItems = mutableListOf<SecureItem>()
        private var failure: Throwable? = null

        private suspend fun checkSession() {
            currentCoroutineContext().ensureActive()
            check(SessionManager.isUnlocked.value && SessionManager.lockGeneration.value == generation) {
                strings.get(R.string.ime_unlock_required)
            }
        }

        private fun failed(error: Throwable) {
            if (error is CancellationException) throw error
            if (failure == null) failure = error
        }

        // Read selected IDs only. Compare the complete snapshots so a restore or edit wins over a stale click.
        private suspend fun <T> current(
            selected: List<T>, id: (T) -> Long, load: suspend (List<Long>) -> List<T>
        ): List<T> {
            val rows = load(selected.map(id)).associateBy(id)
            val unchanged = selected.filter { rows[id(it)] == it }
            if (unchanged.size != selected.size) failed(IllegalStateException(strings.get(R.string.bw_login_changed)))
            return unchanged
        }

        suspend fun removeSources(passwords: List<PasswordEntry>, items: List<SecureItem>) {
            removeExternal(
                passwords.filter { it.isDeleted }.map {
                    Source(it, it.bitwardenVaultId, it.bitwardenCipherId, it.keepassDatabaseId)
                },
                PasswordEntry::id, passwordDao::getPasswordsByIds, keepass::deleteLegacyPasswordEntries, readyPasswords
            )
            removeExternal(
                items.filter { it.isDeleted }.map {
                    Source(it, it.bitwardenVaultId, it.bitwardenCipherId, it.keepassDatabaseId)
                },
                SecureItem::id, secureDao::getItemsByIds, keepass::deleteLegacySecureItems, readyItems
            )
        }

        private suspend fun <T> removeExternal(
            selected: List<Source<T>>,
            id: (T) -> Long,
            load: suspend (List<Long>) -> List<T>,
            deleteFile: suspend (Long, List<T>) -> Result<Int>,
            ready: MutableList<T>
        ) {
            val files = mutableMapOf<Long, MutableList<T>>()
            fun afterRemote(source: Source<T>) {
                val file = source.fileId
                if (file == null) ready += source.row else files.getOrPut(file) { mutableListOf() } += source.row
            }
            val (remote, others) = selected.partition { it.vaultId != null && !it.cipherId.isNullOrBlank() }
            others.forEach(::afterRemote)
            // An earlier request may be slow enough for a queued item to be restored.
            for (group in remote.chunked(REMOTE_CONCURRENCY)) {
                checkSession()
                val valid = current(group.map { it.row }, id, load).map(id).toSet()
                val requests = group.filter { id(it.row) in valid }
                val results = coroutineScope {
                    requests.map { source ->
                        async {
                            checkSession()
                            bitwarden.permanentDeleteCipher(checkNotNull(source.vaultId), checkNotNull(source.cipherId))
                        }
                    }.awaitAll()
                }
                results.forEachIndexed { index, result ->
                    result.fold({ afterRemote(requests[index]) }, ::failed)
                }
            }
            for ((file, targets) in files) {
                checkSession()
                val unchanged = targets.chunked(ROOM_BATCH_SIZE).all { chunk ->
                    current(chunk, id, load).size == chunk.size
                }
                if (!unchanged) continue
                checkSession()
                deleteFile(file, targets).fold({ count ->
                    if (count == targets.size) ready += targets
                    else failed(IllegalStateException(strings.get(R.string.keepass_delete_failed_reload)))
                }, ::failed)
            }
        }

        // Network and file writes finish before Room takes its write lock. Failed targets stay retryable.
        suspend fun commit(): Result<Unit> {
            if (readyPasswords.isNotEmpty() || readyItems.isNotEmpty()) database.withTransaction {
                for (chunk in readyPasswords.chunked(ROOM_BATCH_SIZE)) {
                    checkSession()
                    val rows = current(chunk, PasswordEntry::id, passwordDao::getPasswordsByIds)
                    passwordDao.deletePasswordEntries(rows.filter { it.isDeleted })
                }
                for (chunk in readyItems.chunked(ROOM_BATCH_SIZE)) {
                    checkSession()
                    val rows = current(chunk, SecureItem::id, secureDao::getItemsByIds)
                    val ids = rows.filter { it.isDeleted }.map { it.id }
                    if (ids.isNotEmpty()) secureDao.deleteItemsByIds(ids)
                }
                checkSession()
            }
            return failure?.let { Result.failure(it) } ?: Result.success(Unit)
        }
    }

    private companion object {
        const val ROOM_BATCH_SIZE = 500
        const val REMOTE_CONCURRENCY = 4
    }
}

package takagi.ru.monica.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.repository.*
import takagi.ru.monica.security.SecurityManager

/** List actions share the same verified native/portable transfer as the database manager. */
internal class MdbxListTransfer(context: Context) {
    private val app = context.applicationContext as Application
    private val repo = DatabaseManagerRepository(app)

    private suspend fun nativeId(databaseId: Long, logical: String, reference: String?): String {
        val ref = MdbxNativeReference.decode(reference)
        if (ref != null) { require(ref.databaseId == databaseId); return ref.objectId }
        // Legacy projections carry a logical identity; resolve it against the native source.
        return requireNotNull(MdbxNativeReference.decode(repo.mdbx.readStoredEntries(databaseId)
            .single { it.entryId == logical }.nativeRef)) { "Native source identity is unavailable" }.objectId
    }

    suspend fun password(source: PasswordEntry, target: ImportDestination, folder: String?, copy: Boolean = false) {
        val from = source(source.keepassDatabaseId, source.mdbxDatabaseId, source.bitwardenVaultId)
        val id = when (from.kind) {
            ImportDestinationKind.MDBX -> nativeId(from.databaseId, mdbxPasswordObjectId(source), source.mdbxNativeRef)
            ImportDestinationKind.KEEPASS -> requireNotNull(source.keepassEntryUuid)
            else -> "password:${source.id}"
        }
        transfer(from, target, id, folder, copy)
    }

    suspend fun item(source: SecureItem, target: ImportDestination, folder: String?, copy: Boolean) {
        val from = source(source.keepassDatabaseId, source.mdbxDatabaseId, source.bitwardenVaultId)
        val id = when (from.kind) {
            ImportDestinationKind.MDBX -> nativeId(from.databaseId, mdbxSecureItemObjectId(source), source.mdbxNativeRef)
            ImportDestinationKind.KEEPASS -> requireNotNull(source.keepassEntryUuid)
            else -> "item:${source.id}"
        }
        transfer(from, target, id, folder, copy)
    }

    private suspend fun transfer(from: ImportDestination, to: ImportDestination, id: String, folder: String?, copy: Boolean) {
        try {
            val report = repo.transfer(DatabaseManagerLocation(from), DatabaseManagerLocation(to, folder), setOf(id), copy)
            // A move whose copy succeeded but whose source removal failed leaves both copies in place.
            report.failures.singleOrNull()?.takeIf { it.sourceRetainedAfterCopy }?.let {
                throw takagi.ru.monica.ui.password.PasswordMoveSourceDeleteFailedException(it.reason)
            }
            check(report.completed == 1 && report.failures.isEmpty()) { report.failures.joinToString("\n") { it.reason } }
        } finally {
            // Projection is always rebuilt from native state, including partial success.
            // It cannot undo a native commit or publish stale Room contents.
            for (databaseId in listOfNotNull(from.mdbxId, to.mdbxId).distinct()) refresh(databaseId)
        }
    }

    private suspend fun refresh(databaseId: Long) {
        val store = ViewModelStore()
        try {
            val vm = withContext(Dispatchers.Main) {
                MdbxViewModel(app, repo.db.localMdbxDatabaseDao(), repo.db.mdbxRemoteSourceDao(), repo.db.passwordEntryDao(),
                    repo.db.secureItemDao(), repo.db.passkeyDao(), repo.db.attachmentDao(), repo.db.customFieldDao(),
                    SecurityManager(app), backgroundOnly = true).also { store.put("projection", it) }
            }
            vm.refreshManagerProjection(databaseId)
        } finally { withContext(Dispatchers.Main) { store.clear() } }
    }

    private fun source(keepass: Long?, mdbx: Long?, bitwarden: Long?): ImportDestination {
        require(listOfNotNull(keepass, mdbx, bitwarden).size <= 1) { "Ambiguous source ownership" }
        return when {
            mdbx != null -> ImportDestination(ImportDestinationKind.MDBX, mdbx)
            keepass != null -> ImportDestination(ImportDestinationKind.KEEPASS, keepass)
            bitwarden != null -> ImportDestination(ImportDestinationKind.BITWARDEN, bitwarden)
            else -> ImportDestination.Local
        }
    }
}

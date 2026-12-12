package takagi.ru.monica.repository

import takagi.ru.monica.bitwarden.BitwardenVaultLabels
import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import takagi.ru.monica.credentialexchange.*
import takagi.ru.monica.data.*
import takagi.ru.monica.keepass.*
import takagi.ru.monica.security.SecurityManager
import takagi.ru.monica.security.SessionManager
import takagi.ru.monica.transfer.DatabaseExportSnapshotLoader
import takagi.ru.monica.utils.KeePassKdbxService
import java.util.UUID

/** Operations are serialized; each pane owns only navigation state, never a writable database copy. */
internal class DatabaseManagerRepository(context: Context, databaseOverride: PasswordDatabase? = null) {
    val context = context.applicationContext
    val db = databaseOverride ?: PasswordDatabase.getDatabase(this.context)
    val security = SecurityManager(this.context)
    val mdbx = Mdbx2Repository(this.context, db.localMdbxDatabaseDao(), security,
        passwordEntryDao = db.passwordEntryDao(), secureItemDao = db.secureItemDao(), customFieldDao = db.customFieldDao())
    val kdbx = KeePassKdbxService(this.context, db.localKeePassDatabaseDao(), security)
    val keepass = KeePassWorkspaceRepository(kdbx)

    suspend fun stores(): List<DatabaseManagerStore> = withContext(Dispatchers.IO) {
        buildList {
            add(DatabaseManagerStore(ImportDestination.Local, "Monica"))
            db.localMdbxDatabaseDao().getAllDatabases().first().filter { it.engineTypeEnum == MdbxEngineType.RUST_MDBX2 }
                .forEach { add(DatabaseManagerStore(ImportDestination(ImportDestinationKind.MDBX, it.id), it.name, it.isUsable)) }
            db.localKeePassDatabaseDao().getAllDatabases().first().forEach {
                add(DatabaseManagerStore(ImportDestination(ImportDestinationKind.KEEPASS, it.id), it.name))
            }
        }
    }

    suspend fun browse(location: DatabaseManagerLocation): DatabaseManagerSnapshot = withContext(Dispatchers.IO) {
        check(SessionManager.isUnlocked.value)
        val source = location.database
        if (source.kind == ImportDestinationKind.MDBX) mdbx.requireRoomMirrorAllowed(source.databaseId)
        val title = stores().firstOrNull { it.key == source }?.title
            ?: source.bitwardenId?.let { db.bitwardenVaultDao().getVaultById(it)?.let { vault -> BitwardenVaultLabels.label(context, vault) } ?: "Bitwarden" }
            ?: error("Database unavailable")
        when (source.kind) {
            ImportDestinationKind.MDBX -> mdbx.nativeBrowser(source.databaseId).let {
                DatabaseManagerSnapshot(location, title, it.nodes, mdbx.getCurrentHeadCommitId(source.databaseId).orEmpty(),
                    mdbx.managerTree.hasPending(source.databaseId) || PasskeyMdbxTransfer(context).hasPending(source.databaseId))
            }
            ImportDestinationKind.KEEPASS -> {
                val native = keepass.openNativeBrowser(source.databaseId).getOrThrow()
                val root = native.rootGroup.identity.groupUuid.toString()
                val nodes = native.groups.filter { it.identity != native.rootGroup.identity }.map {
                    node(it.identity.groupUuid.toString(), it.parentGroup?.groupUuid?.toString()?.takeUnless { id -> id == root }, it.name, true)
                } + native.entries.map {
                    node(it.identity.entryUuid.toString(), it.parentGroup.groupUuid.toString().takeUnless { id -> id == root }, it.title, false, it.kind.name.lowercase())
                }
                // UUID collisions must not cause selecting one row to move a different occurrence.
                check(nodes.map { it.id }.distinct().size == nodes.size) { "Duplicate native identities require repair in KeePass before management." }
                DatabaseManagerSnapshot(location, title, nodes, native.sourceRevision.sha256)
            }
            ImportDestinationKind.LOCAL -> {
                val folders = localFolders()
                fun parent(id: Long?) = folders.parentForEntry(id)
                val nodes = folders.nodes +
                    db.passwordEntryDao().getAllPasswordEntriesSync().filter { source.contains(it) && !it.isDeleted }.map {
                        node("password:${it.id}", parent(it.categoryId), it.title, false, it.loginType.lowercase())
                    } + db.secureItemDao().getAllItemsIncludingArchived().first().filter { source.contains(it) && !it.isDeleted }.map {
                        node("item:${it.id}", parent(it.categoryId), it.title, false, it.itemType.name.lowercase())
                    } + db.passkeyDao().getAllPasskeysSync().filter(source::contains).map {
                        node("passkey:${it.id}", parent(it.categoryId), it.userDisplayName.ifBlank { it.rpName }, false, "passkey")
                    }
                DatabaseManagerSnapshot(location, title, nodes, managerLocalRevision(this@DatabaseManagerRepository))
            }
            ImportDestinationKind.BITWARDEN -> {
                // Used by the existing list transfer action. The manager does not expose
                // Bitwarden as an editable filesystem or invent native folder semantics.
                val data = takagi.ru.monica.transfer.DatabaseExportSnapshotLoader(context).forManager(source, BackupPreferences(includeImages = false))
                val nodes = data.passwords.filterNot { it.isDeleted }.map {
                    node("password:${it.id}", null, it.title, false, it.loginType.lowercase())
                } + data.secureItems.filterNot { it.isDeleted }.map {
                    node("item:${it.id}", null, it.title, false, it.itemType.name.lowercase())
                }
                DatabaseManagerSnapshot(location, title, nodes, MdbxOperationJournal.digest(listOf(data.passwords, data.secureItems, data.fields).toString()))
            }
        }
    }

    suspend fun resumeFolderTransfer(location: DatabaseManagerLocation) = transferMutex.withLock {
        require(location.database.kind == ImportDestinationKind.MDBX)
        val targetId = location.database.databaseId
        if (mdbx.managerTree.hasPending(targetId)) mdbx.managerTree.resume(targetId)
        PasskeyMdbxTransfer(context).resumePending(targetId)
    }

    suspend fun createFolder(location: DatabaseManagerLocation, name: String): String = withContext(Dispatchers.IO) {
        check(SessionManager.isUnlocked.value) { "The vault is locked." }
        if (location.database.kind == ImportDestinationKind.MDBX) mdbx.requireRoomMirrorAllowed(location.database.databaseId)
        require(name.isNotBlank() && name.length <= 512)
        when (location.database.kind) {
            ImportDestinationKind.MDBX -> mdbx.createFolder(location.database.databaseId, name, location.folderId).folderId
            ImportDestinationKind.KEEPASS -> {
                val native = keepass.openNativeBrowser(location.database.databaseId).getOrThrow()
                keepass.createNativeGroup(location.database.databaseId,
                    location.folderId?.let(UUID::fromString) ?: native.rootGroup.identity.groupUuid, name, native.sourceRevision.sha256)
                    .getOrThrow().identity.groupUuid.toString()
            }
            ImportDestinationKind.LOCAL -> db.withTransaction {
                check(SessionManager.isUnlocked.value) { "The vault is locked." }
                val folders = localFolders()
                val path = folders.nestedPath(location.folderId, name)
                folders.requireNewPath(path)
                "folder:${db.categoryDao().insert(Category(name = path))}"
            }
            else -> error("Unsupported database")
        }
    }

    suspend fun rename(location: DatabaseManagerLocation, row: MdbxStructureNode, name: String) = withContext(Dispatchers.IO) {
        check(SessionManager.isUnlocked.value) { "The vault is locked." }
        if (location.database.kind == ImportDestinationKind.MDBX) mdbx.requireRoomMirrorAllowed(location.database.databaseId)
        require(name.isNotBlank() && name.length <= 512)
        val id = location.database.databaseId
        when (location.database.kind) {
            ImportDestinationKind.MDBX -> if (row.type == MdbxStructureNodeType.FOLDER) mdbx.renameFolder(id, row.id, name)
                else mdbx.renameNativeObject(id, mdbx.nativeBrowser(id).objects.getValue(row.id), name)
            ImportDestinationKind.KEEPASS -> {
                val native = keepass.openNativeBrowser(id).getOrThrow()
                if (row.type == MdbxStructureNodeType.FOLDER) keepass.renameNativeGroup(id, UUID.fromString(row.id), name, native.sourceRevision.sha256).getOrThrow()
                else {
                    val entry = native.entries.single { it.identity.entryUuid.toString() == row.id }
                    val changes = entry.fields.map { KeePassFieldChange(it.name, if (it.name == "Title") name else it.rawValue, it.isProtected) }
                    keepass.replaceNativeEntryFields(id, UUID.fromString(row.id), changes, native.sourceRevision.sha256).getOrThrow()
                }
            }
            ImportDestinationKind.LOCAL -> db.withTransaction {
                if (row.type == MdbxStructureNodeType.FOLDER) {
                    rebaseLocalFolder(row, row.parentId, name)
                    return@withTransaction
                }
                val key = row.id.substringAfter(':').toLong()
                when (row.id.substringBefore(':')) {
                    "password" -> db.passwordEntryDao().updatePasswordEntry(requireNotNull(db.passwordEntryDao().getPasswordEntryById(key)).copy(title = name))
                    "item" -> db.secureItemDao().updateItem(requireNotNull(db.secureItemDao().getItemById(key)).copy(title = name))
                    else -> error("Use the entry detail page to rename this item.")
                }
            }
            else -> error("Unsupported database")
        }
        Unit
    }

    /**
     * Read-only safety gate for both list moves and the database manager. The selected
     * closure is resolved once so a blocker anywhere rejects the whole operation before
     * confirmation or the first destination write.
     */
    internal suspend fun preflightTransfer(source: DatabaseManagerLocation, target: DatabaseManagerLocation,
        selected: Set<String>, copy: Boolean, expectedRevision: String? = null,
        folderBySelectedId: Map<String, String?>? = null): DatabaseManagerReport =
        withContext(Dispatchers.IO) {
            val failures = mutableListOf<DatabaseManagerFailure>()
            try {
                check(SessionManager.isUnlocked.value)
                val snapshot = browse(source)
                check(expectedRevision == null || expectedRevision == snapshot.revision) {
                    "The source changed. Refresh and select again."
                }
                val destination = browse(target)
                val resolvedFolders = folderBySelectedId?.values?.distinct()
                    ?.associateWith { destination.resolveLocalFolderId(it) }
                val resolvedTarget = target.copy(folderId = if (folderBySelectedId == null) {
                    destination.resolveLocalFolderId(target.folderId)
                } else null)
                val foldersToValidate = resolvedFolders?.values ?: listOf(resolvedTarget.folderId)
                foldersToValidate.forEach { folderId ->
                    check(folderId == null || folderId in destination.index.folders) { "Destination folder missing" }
                }
                val roots = databaseManagerSelectionRoots(snapshot.nodes, selected)
                if (folderBySelectedId != null) {
                    check(roots.all { folderBySelectedId.containsKey(it.id) }) { "Destination folder selection is incomplete" }
                }
                if (roots.isEmpty()) return@withContext DatabaseManagerReport(0, emptyList())
                if (source.database == target.database && !copy) {
                    return@withContext DatabaseManagerReport(0, emptyList())
                }

                val nodes = roots.flatMap { databaseManagerDescendants(snapshot.nodes, it) }
                val leaves = nodes.filter { it.type == MdbxStructureNodeType.ENTRY }
                if (source.database.kind == ImportDestinationKind.KEEPASS && source.database != target.database) {
                    takagi.ru.monica.keepass.KeePassTransferReferences.requireTransfer(
                        keepass.openNativeBrowser(source.database.databaseId).getOrThrow(),
                        leaves.map { UUID.fromString(it.id) }.toSet(), !copy,
                        nodes.filter { it.type == MdbxStructureNodeType.FOLDER }.map { UUID.fromString(it.id) }.toSet())
                }
                val nativeSameFormat = source.database.kind == target.database.kind &&
                    source.database.kind in setOf(ImportDestinationKind.MDBX, ImportDestinationKind.KEEPASS)
                if (nativeSameFormat) {
                    leaves.forEach { managerPreflightNativeTransfer(this@DatabaseManagerRepository, source, resolvedTarget, it) }
                    managerPreflightNativeTransferBindings(this@DatabaseManagerRepository, source, nodes)
                } else {
                    leaves.forEach { managerPreflightPortable(this@DatabaseManagerRepository, source, it, resolvedTarget, copy) }
                    val portableSnapshot = DatabaseExportSnapshotLoader(this@DatabaseManagerRepository.context)
                        .forManager(source.database, BackupPreferences())
                    managerPreflightTransferBindings(this@DatabaseManagerRepository, source, resolvedTarget,
                        nodes, portableSnapshot, copy)
                }
                DatabaseManagerReport(0, emptyList())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failures += DatabaseManagerFailure("Transfer",
                    generateSequence<Throwable>(error) { it.cause }.take(5).mapNotNull { it.message }
                        .distinct().joinToString("\n").ifBlank { error.javaClass.simpleName },
                    sourceRetainedAfterCopy = false)
                DatabaseManagerReport(0, failures)
            }
        }

    suspend fun transfer(source: DatabaseManagerLocation, target: DatabaseManagerLocation, selected: Set<String>, copy: Boolean,
        expectedRevision: String? = null,
        onProgress: suspend (Int, Int) -> Unit = { _, _ -> },
        folderBySelectedId: Map<String, String?>? = null,
        onSourceCommitted: (String) -> Unit = {}): DatabaseManagerReport = transferMutex.withLock {
        withContext(Dispatchers.IO) {
            check(SessionManager.isUnlocked.value)
            // Confirmation can suspend while another writer changes the source. Repeat the
            // complete read-only gate after acquiring the same mutex used by all transfers.
            val preflight = preflightTransfer(source, target, selected, copy, expectedRevision, folderBySelectedId)
            if (preflight.failures.isNotEmpty()) return@withContext preflight
            val snapshot = browse(source)
            check(expectedRevision == null || expectedRevision == snapshot.revision) { "The source changed. Refresh and select again." }
            val destination = browse(target)
            val resolvedFolders = folderBySelectedId?.values?.distinct()
                ?.associateWith { destination.resolveLocalFolderId(it) }
            val resolvedTarget = target.copy(folderId = if (folderBySelectedId == null) {
                destination.resolveLocalFolderId(target.folderId)
            } else null)
            val foldersToValidate = resolvedFolders?.values ?: listOf(resolvedTarget.folderId)
            foldersToValidate.forEach { folderId ->
                check(folderId == null || folderId in destination.index.folders) { "Destination folder missing" }
            }
            val roots = databaseManagerSelectionRoots(snapshot.nodes, selected)
            if (folderBySelectedId != null) {
                check(roots.all { folderBySelectedId.containsKey(it.id) }) { "Destination folder selection is incomplete" }
            }
            if (folderBySelectedId == null && roots.isNotEmpty() && roots.all { it.type == MdbxStructureNodeType.ENTRY } &&
                source.database.kind == ImportDestinationKind.MDBX && target.database.kind == ImportDestinationKind.MDBX) {
                return@withContext transferMdbxSelection(this@DatabaseManagerRepository, source, resolvedTarget, snapshot, roots, copy, onProgress, onSourceCommitted)
            }
            val failures = mutableListOf<DatabaseManagerFailure>()
            var completed = 0
            val batch = DatabaseManagerTransferContext { sourceId ->
                completed++
                onSourceCommitted(sourceId)
            }
            try {
                roots.forEachIndexed { index, row ->
                    val rowTarget = resolvedTarget.copy(folderId = resolvedFolders?.get(folderBySelectedId?.get(row.id))
                        ?: resolvedTarget.folderId)
                    currentCoroutineContext().ensureActive()
                    if (!SessionManager.isUnlocked.value) {
                        failures += DatabaseManagerFailure(row.name, "The vault is locked. The source was retained.")
                        return@forEachIndexed
                    }
                    val completedBeforeRow = completed
                    try {
                        check(!(source.database == target.database && row.type == MdbxStructureNodeType.FOLDER &&
                            !snapshot.index.canMoveFolder(row.id, rowTarget.folderId))) { "A folder cannot be copied or moved into itself or its descendants." }
                        check(copy || source.database != target.database || snapshot.index.parent(row) != rowTarget.folderId) { "Already in the destination folder." }
                        val refreshed = browse(source)
                        check(refreshed.nodes.any { it.id == row.id && it.name == row.name && it.parentId == row.parentId }) {
                            "The source changed. Refresh and select again."
                        }
                        transferNode(source, rowTarget, refreshed, row, copy, batch)
                        if (completed == completedBeforeRow) completed++
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: MdbxNativeCommitStateUnknownException) {
                        val unknown = MdbxNativeCommitStateUnknownException(error, row.id)
                        if (completed > 0 || failures.isNotEmpty()) {
                            throw DatabaseManagerTransferReportedException(DatabaseManagerReport(completed, failures), unknown)
                        }
                        throw unknown
                    } catch (error: Exception) {
                        if (error is PortableTransferSourceCommittedException) {
                            // The source removal is durable; later publication/finalization cannot
                            // turn this row back into a failed or source-retained transfer.
                            if (completed == completedBeforeRow) completed++
                        } else {
                            failures += DatabaseManagerFailure(row.name,
                                generateSequence<Throwable>(error) { it.cause }.take(5).mapNotNull { it.message }.distinct().joinToString("\n"),
                                sourceRetainedAfterCopy = error is PortableTransferSourceRetainedException)
                        }
                    }
                    onProgress(index + 1, roots.size)
                }
            } catch (cancelled: CancellationException) {
                if (completed <= 0 && failures.isEmpty()) throw cancelled
                throw DatabaseManagerTransferCancelledException(DatabaseManagerReport(completed, failures), cancelled)
            }
            DatabaseManagerReport(completed, failures)
        }
    }

    private suspend fun transferNode(source: DatabaseManagerLocation, target: DatabaseManagerLocation,
        snapshot: DatabaseManagerSnapshot, row: MdbxStructureNode, copy: Boolean, batch: DatabaseManagerTransferContext) {
        currentCoroutineContext().ensureActive()
        check(SessionManager.isUnlocked.value) { "The vault is locked; source data was retained." }
        val from = source.database; val to = target.database
        val folder = row.type == MdbxStructureNodeType.FOLDER
        if (folder && !copy && from == to) {
            when (from.kind) {
                ImportDestinationKind.MDBX -> mdbx.moveFolder(from.databaseId, row.id, target.folderId)
                ImportDestinationKind.KEEPASS -> {
                    val native = keepass.openNativeBrowser(from.databaseId).getOrThrow()
                    keepass.moveNativeGroup(from.databaseId, UUID.fromString(row.id),
                        target.folderId?.let(UUID::fromString) ?: native.rootGroup.identity.groupUuid, native.sourceRevision.sha256).getOrThrow()
                }
                ImportDestinationKind.LOCAL -> rebaseLocalFolder(row, target.folderId, row.name)
                else -> error("Unsupported database")
            }
            return
        }
        if (folder && from.kind == ImportDestinationKind.MDBX && to.kind == ImportDestinationKind.MDBX) {
            mdbx.managerTree.transfer(from.databaseId, row.id, snapshot.revision,
                to.databaseId, target.folderId, copy)
            return
        }
        if (folder) {
            val descendants = databaseManagerDescendants(snapshot.nodes, row)
            if (to.kind == ImportDestinationKind.LOCAL) check(target.folderId == null && descendants.count { it.type == MdbxStructureNodeType.FOLDER } == 1) {
                "Nested folders cannot be represented by Monica local categories. Choose MDBX or KeePass."
            }
            if (from.kind == ImportDestinationKind.KEEPASS && to.kind != ImportDestinationKind.KEEPASS) {
                val native = keepass.openNativeBrowser(from.databaseId).getOrThrow()
                val groups = descendants.filter { it.type == MdbxStructureNodeType.FOLDER }.map { node -> native.groups.single { it.identity.groupUuid.toString() == node.id } }
                check(groups.all { it.notes.isBlank() && it.customData.isEmpty() && it.customIconUuid == null && it.tags.isEmpty() && it.defaultAutoTypeSequence.isNullOrEmpty() &&
                    !it.isInRecycleBin && it.times?.expires != true &&
                    it.enableAutoType == app.keemobile.kotpass.constants.GroupOverride.Inherit &&
                    it.enableSearching == app.keemobile.kotpass.constants.GroupOverride.Inherit }) {
                    "This folder contains KeePass-specific metadata. Move it within its original database to retain all properties."
                }
            }
            // Preflight every leaf before creating destination folders.
            val leaves = descendants.filter { it.type == MdbxStructureNodeType.ENTRY }
            if (from.kind != to.kind) leaves.forEach { managerPreflightPortable(this, source, it, target, copy) }
            val targetId = createFolder(target, row.name)
            if (from.kind == ImportDestinationKind.KEEPASS && to.kind == ImportDestinationKind.KEEPASS) {
                val group = keepass.openNativeBrowser(from.databaseId).getOrThrow().groups.single { it.identity.groupUuid.toString() == row.id }
                kdbx.copyManagerGroupProfile(to.databaseId, UUID.fromString(targetId), group).getOrThrow()
            }
            if (from.kind == ImportDestinationKind.MDBX && to.kind == ImportDestinationKind.MDBX) {
                mdbx.managerFolderProfile(from.databaseId, row.id)?.let { mdbx.managerSetFolderProfile(to.databaseId, targetId, it) }
            }
            val childTarget = target.copy(folderId = targetId)
            // Copy all children first. A partial failure leaves the original hierarchy untouched.
            snapshot.index.children(row.id).forEach { transferNode(source, childTarget, snapshot, it, true, batch) }
            if (!copy) {
                // Delete only after every descendant is copied. Source changes are checked by each backend.
                removeCopiedFolder(source, snapshot, row)
                batch.onSourceCommitted(row.id)
            }
            return
        }
        when {
            from.kind == ImportDestinationKind.MDBX && to.kind == ImportDestinationKind.MDBX -> {
                if (!copy && from == to) {
                    var sourceCommitted = false
                    try {
                        mdbx.managerMove(from.databaseId, mdbx.nativeBrowser(from.databaseId).objects.getValue(row.id),
                            target.folderId, onSourceCommitted = {
                                sourceCommitted = true
                                batch.onSourceCommitted(row.id)
                            })
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: MdbxNativeCommitStateUnknownException) {
                        throw error
                    } catch (error: Exception) {
                        if (sourceCommitted) throw PortableTransferSourceCommittedException(error)
                        throw error
                    }
                } else {
                    val capture = mdbx.managerCapture(from.databaseId, row.id).copy(retainIdentity = !copy)
                    try {
                        val ids = mdbx.managerBatch.copy(to.databaseId, listOf(capture), target.folderId, batch.passwordGroups)
                        if (!copy) {
                            var sourceCommitted = false
                            try {
                                mdbx.managerBatch.deleteAfterCopy(from.databaseId, to.databaseId,
                                    ids, listOf(capture), target.folderId, batch.passwordGroups,
                                    afterSourceCommitted = {
                                        sourceCommitted = true
                                        batch.onSourceCommitted(row.id)
                                    })
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: MdbxNativeCommitStateUnknownException) {
                                throw error
                            } catch (error: Exception) {
                                if (!sourceCommitted) throw PortableTransferSourceRetainedException(error)
                                throw PortableTransferSourceCommittedException(error)
                            }
                        }
                        mdbx.managerBatch.complete(to.databaseId, ids)
                    } finally { capture.clear() }
                }
            }
            from.kind == ImportDestinationKind.KEEPASS && to.kind == ImportDestinationKind.KEEPASS -> {
                val entry = keepass.openNativeBrowser(from.databaseId).getOrThrow().entries.single { it.identity.entryUuid.toString() == row.id }
                if (from != to) check(entry.fields.none { it.rawValue.contains("{REF:", true) } && entry.history.none { version -> version.fields.any { it.rawValue.contains("{REF:", true) } }) {
                    "This entry references other records. Transfer it within its current database to preserve these references."
                }
                val native = keepass.openNativeBrowser(to.databaseId).getOrThrow()
                val group = target.folderId?.let { key -> native.groups.single { it.identity.groupUuid.toString() == key } }
                check(group == null || native.groups.count { it.legacyPath == group.legacyPath } == 1) { "Ambiguous destination folder path; rename duplicate folders before transfer." }
                if (copy) kdbx.copyNativeEntry(from.databaseId, row.id, to.databaseId, group?.legacyPath).getOrThrow()
                else {
                    currentCoroutineContext().ensureActive()
                    withContext(NonCancellable) {
                        kdbx.moveNativeEntry(from.databaseId, row.id, to.databaseId, group?.legacyPath).getOrThrow()
                        batch.onSourceCommitted(row.id)
                    }
                }
            }
            from == ImportDestination.Local && to == from && !copy -> {
                currentCoroutineContext().ensureActive()
                withContext(NonCancellable) {
                    managerMoveLocal(this@DatabaseManagerRepository, row, target.folderId)
                    batch.onSourceCommitted(row.id)
                }
            }
            else -> managerTransferPortable(this, source, target, row, copy, batch)
        }
    }

    private suspend fun removeCopiedFolder(source: DatabaseManagerLocation, snapshot: DatabaseManagerSnapshot, folder: MdbxStructureNode) {
        check(SessionManager.isUnlocked.value) { "The vault is locked; both copies were retained." }
        when (source.database.kind) {
            ImportDestinationKind.MDBX -> mdbx.managerDeleteTree(source.database.databaseId, folder.id, snapshot.revision)
            ImportDestinationKind.KEEPASS -> keepass.deleteNativeGroup(source.database.databaseId, UUID.fromString(folder.id), snapshot.revision).getOrThrow()
            ImportDestinationKind.LOCAL -> db.withTransaction {
                check(managerLocalRevision(this@DatabaseManagerRepository) == snapshot.revision) { "The source changed; both copies were retained." }
                val categoryIds = localFolders().descendants(folder.id).map { it.id }.toSet()
                db.passwordEntryDao().getAllPasswordEntriesSync().filter { ImportDestination.Local.contains(it) && it.categoryId in categoryIds }.forEach {
                    db.passwordEntryDao().updatePasswordEntry(it.copy(isDeleted = true, deletedAt = java.util.Date()))
                }
                db.secureItemDao().getAllItemsIncludingArchived().first().filter { ImportDestination.Local.contains(it) && it.categoryId in categoryIds }.forEach {
                    db.secureItemDao().updateItem(it.copy(isDeleted = true, deletedAt = java.util.Date()))
                }
                // Keep the category while its recoverable items are in trash.
            }
            else -> error("Unsupported database")
        }
    }

    /** Confirmed selections are checked again inside each backend's atomic write. */
    suspend fun delete(location: DatabaseManagerLocation, selected: Set<String>, expectedRevision: String) = transferMutex.withLock {
        withContext(Dispatchers.IO) {
            check(SessionManager.isUnlocked.value) { "The vault is locked." }
            require(selected.isNotEmpty())
            val snapshot = browse(location)
            check(snapshot.revision == expectedRevision) { "The source changed. Refresh and select again." }
            val roots = databaseManagerSelectionRoots(snapshot.nodes, selected)
            when (location.database.kind) {
                ImportDestinationKind.LOCAL -> managerDeleteLocal(this@DatabaseManagerRepository, snapshot, roots)
                ImportDestinationKind.MDBX -> mdbx.managerDeleteSelection(location.database.databaseId, selected, expectedRevision)
                ImportDestinationKind.KEEPASS -> kdbx.deleteNativeManagerSelection(location.database.databaseId,
                    roots.filter { it.type == MdbxStructureNodeType.ENTRY }.map { UUID.fromString(it.id) }.toSet(),
                    roots.filter { it.type == MdbxStructureNodeType.FOLDER }.map { UUID.fromString(it.id) }.toSet(), expectedRevision).getOrThrow()
                else -> error("Unsupported database")
            }
        }
    }

    private fun node(id: String, parent: String?, title: String, folder: Boolean, type: String = "") =
        MdbxStructureNode(id, parent, title, if (folder) MdbxStructureNodeType.FOLDER else MdbxStructureNodeType.ENTRY,
            title, MdbxStructureNodeStatus.UNCHANGED, 0, type)

    companion object { private val transferMutex = Mutex() }
}

package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import takagi.ru.monica.data.MdbxSourceType
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.util.UUID

@Serializable
internal data class MdbxTreeNode(val sourceId: String, val parentId: String?, val folder: Boolean,
    val name: String, val sourceDigest: String, val targetId: String, val resultDigest: String? = null)

@Serializable
internal data class MdbxTreeIntent(val sourceDatabaseId: Long, val source: String, val sourceVaultId: String,
    val rootId: String, val targetParent: String?, val copy: Boolean, val nodes: List<MdbxTreeNode>,
    val groups: Map<String, String>)

/** A persisted operation group owns every child receipt until the complete target tree is verified. */
internal class MdbxNativeTreeTransfer(context: Context, security: SecurityManager,
    private val sessions: Mdbx2VaultSessionExecutor) {
    private val journal = MdbxOperationJournal(context, security, "manager-tree")

    suspend fun hasPending(targetId: Long): Boolean = journal.withLock(targetId) { journal.read(targetId)?.tree != null }

    suspend fun resume(targetId: Long) {
        val pending = journal.withLock(targetId) { checkNotNull(journal.read(targetId)) }
        val tree = checkNotNull(pending.tree)
        transfer(tree.sourceDatabaseId, tree.rootId, "", targetId, tree.targetParent, tree.copy,
            expectedOperation = pending.operationId)
    }

    suspend fun transfer(sourceId: Long, rootId: String, expectedHead: String, targetId: Long,
        targetParent: String?, copy: Boolean, afterStep: suspend (String) -> Unit = {}, expectedOperation: String? = null) {
        val sourceAuthorized = sessions.userWriteAuthorization(sourceId)
        val targetAuthorized = sessions.userWriteAuthorization(targetId)
        fun authorize() { sourceAuthorized(); targetAuthorized() }
        journal.withLock(0) { journal.withLock(targetId) {
            authorize()
            var pending = journal.read(targetId) ?: run {
                val operationId = UUID.randomUUID().toString()
                val targetVaultId = sessions.withNativeReadVault(targetId) { _, vault -> authorize(); vault.info().vaultId }
                val tree = sessions.withNativeReadVault(sourceId) { source, vault ->
                    authorize()
                    val revision = vault.getVaultRevision()
                    check(revision.branches.firstOrNull { it.branchName == "main" }?.headCommitId == expectedHead)
                    val browser = readMdbxNativeBrowser(vault)
                    val root = browser.nodes.single { it.id == rootId && it.type == MdbxStructureNodeType.FOLDER }
                    val nodes = databaseManagerDescendants(browser.nodes, root)
                    require(nodes.size <= 256) { "Folder transfer exceeds the supported operation budget; source retained" }
                    val groups = mutableMapOf<String, String>()
                    val assignedLabels = mutableSetOf<String>()
                    val manifest = nodes.map { node ->
                        val folder = node.type == MdbxStructureNodeType.FOLDER
                        val target = if (folder) identity(operationId, "folder:${node.id}") else {
                            val value = captureMdbxManagerObject(vault, node.id).copy(retainIdentity = !copy)
                            try {
                                assignedLabels += value.labels.map { it.labelId }
                                val group = (Json.parseToJsonElement(value.payload) as? JsonObject)
                                    ?.get("password_group_id")?.jsonPrimitive?.contentOrNull
                                group?.takeIf { it.isNotBlank() && it != "null" }?.let {
                                    groups[it] = identity(operationId, "group:$it")
                                }
                                managerCopyIdentity(targetVaultId, value, step(operationId, node.id, rootId))
                            } finally { value.clear() }
                        }
                        MdbxTreeNode(node.id, node.parentId, folder, node.name,
                            if (folder) folderDigest(vault, node.id) else mdbxManagerResultDigest(vault, node.id), target)
                    }
                    nodes.filter { it.type == MdbxStructureNodeType.FOLDER }.forEach { node ->
                        check(vault.listObjectLabels(node.id).filterNot { it.deleted }.all { it.labelId in assignedLabels }) {
                            "Unassigned collection metadata requires a native backup; source retained"
                        }
                    }
                    check(vault.getVaultRevision() == revision) { "Source changed during folder preparation" }
                    MdbxTreeIntent(sourceId, MdbxOperationJournal.source(source), revision.vaultId, rootId,
                        targetParent, copy, manifest, groups)
                }
                sessions.withNativeReadVault(targetId) { source, vault ->
                    authorize()
                    check(copy || source.sourceTypeEnum in setOf(MdbxSourceType.LOCAL_INTERNAL, MdbxSourceType.LOCAL_EXTERNAL)) {
                        "This destination requires confirmed remote publication; copy the folder and retain its source"
                    }
                    MdbxOperationJournal.Pending(MdbxOperationJournal.source(source), vault.info().vaultId,
                        MdbxOperationJournal.digest("tree-v1:$sourceId:$rootId:$targetId:$targetParent:$copy"), operationId,
                        tree.nodes.map { MdbxOperationJournal.Target(if (it.folder) "folder" else "object", 0, it.targetId) },
                        "tree-v1", "tree-v1", tree = tree)
                }.also { journal.write(targetId, it) }
            }
            check(expectedOperation == null || pending.operationId == expectedOperation) { "Folder recovery changed; refresh and retry" }
            var tree = checkNotNull(pending.tree)
            check(tree.sourceDatabaseId == sourceId && tree.rootId == rootId && tree.targetParent == targetParent && tree.copy == copy) {
                "An earlier folder transfer requires recovery; its operation group was retained"
            }
            val deleteOperation = identity(pending.operationId, "delete-source")
            val deletionCommitted = !copy && sessions.withMutatingVault(sourceId) { source, vault ->
                authorize(); verifySource(tree, source, vault)
                vault.getOperationReceipt(deleteOperation) != null
            }
            if (!deletionCommitted) {
                val ordered = tree.nodes.filter { it.folder }.sortedBy { depth(it, tree.nodes) } + tree.nodes.filterNot { it.folder }
                for (node in ordered) {
                    authorize()
                    val targetFolder = if (node.sourceId == rootId) targetParent else
                        tree.nodes.single { it.sourceId == node.parentId && it.folder }.targetId
                    val operation = step(pending.operationId, node.sourceId, rootId)
                    val result = if (node.folder) {
                        val profile = sessions.withNativeReadVault(sourceId) { source, vault ->
                            authorize(); verifySource(tree, source, vault)
                            check(folderDigest(vault, node.sourceId) == node.sourceDigest)
                            vault.getCollectionProfile(node.sourceId)
                        }
                        sessions.withMutatingVault(targetId) { _, vault ->
                            authorize(); MdbxSourceLease.active()!!.verifyPending(pending)
                            if (vault.getOperationReceipt(operation) == null) {
                                check(vault.getCollectionSummary(node.targetId) == null) { "Target folder identity already exists" }
                                val revision = vault.getVaultRevision()
                                authorize()
                                vault.commitNativeOperation(revision, "manager-tree-folder", listOf(
                                    MdbxWriteCommand.CreateProjectWithParent(node.targetId, node.name, targetFolder)), operationId = operation)
                            }
                            val current = checkNotNull(vault.getCollectionSummary(node.targetId))
                            check(!current.deleted && current.title == node.name && current.groupId == targetFolder)
                            if (profileDigest(vault.getCollectionProfile(node.targetId)) != profileDigest(profile)) {
                                check(node.resultDigest == null && current.headCommitId == vault.getOperationReceipt(operation)?.item?.commitId) {
                                    "Target folder profile changed; source retained"
                                }
                                val desired = checkNotNull(profile)
                                authorize(); MdbxSourceLease.active()!!.beforeWrite()
                                vault.setCollectionProfile(node.targetId, desired.collectionTypeId, desired.payload,
                                    desired.payloadSchemaVersion, desired.allowedObjectTypeIds, desired.requiredCapabilityIds)
                            }
                            folderDigest(vault, node.targetId).also { digest ->
                                check(node.resultDigest == null || node.resultDigest == digest) { "Target folder changed; source retained" }
                            }
                        }
                    } else {
                        val value = sessions.withNativeReadVault(sourceId) { source, vault ->
                            authorize(); verifySource(tree, source, vault)
                            check(mdbxManagerResultDigest(vault, node.sourceId) == node.sourceDigest)
                            captureMdbxManagerObject(vault, node.sourceId).copy(retainIdentity = !copy)
                        }
                        try {
                            sessions.withMutatingVault(targetId) { _, vault ->
                                authorize(); MdbxSourceLease.active()!!.verifyPending(pending)
                                val exists = vault.getOperationReceipt(operation) != null
                                val plan = prepareMdbxManagerCopy(vault, value, targetFolder, tree.groups.toMutableMap(),
                                    operation, verifyExisting = exists)
                                check(plan.id == node.targetId)
                                if (!exists) { authorize(); commitMdbxManagerCopy(vault, plan, operation) }
                                verifyMdbxManagerObject(vault, node.targetId, plan.expected, plan.target)
                                mdbxManagerResultDigest(vault, node.targetId).also { digest ->
                                    check(node.resultDigest == null || node.resultDigest == digest) { "Target entry changed; source retained" }
                                }
                            }
                        } finally { value.clear() }
                    }
                    // Persist progress only after the session has completed required publication.
                    tree = tree.copy(nodes = tree.nodes.map { if (it.sourceId == node.sourceId) it.copy(resultDigest = result) else it })
                    pending = pending.copy(tree = tree)
                    sessions.withNativeReadVault(targetId) { _, _ ->
                        authorize(); MdbxSourceLease.active()!!.verifyPending(pending); journal.write(targetId, pending)
                    }
                    afterStep(node.sourceId)
                }
            }
            afterStep("verify-target-tree")
            if (!copy) {
                sessions.withMutatingVault(sourceId) { source, vault ->
                    authorize(); verifySource(tree, source, vault)
                    val revision = vault.getVaultRevision()
                    val deleted = vault.getOperationReceipt(deleteOperation) != null
                    if (!deleted) verifyOriginalTree(vault, tree)
                    val sourceLease = checkNotNull(MdbxSourceLease.active())
                    sessions.withNativeReadVault(targetId) { _, target ->
                        authorize(); MdbxSourceLease.active()!!.verifyPending(pending); verifyTargetTree(target, tree)
                        // Keep the destination lease until the source tombstones are committed.
                        // Otherwise another local writer can change the verified target in between.
                        afterStep("target-verified")
                        withContext(sourceLease.context()) {
                            if (!deleted) {
                                val commands = tree.nodes.filterNot { it.folder }.map {
                                    MdbxWriteCommand.DeleteEntry(it.sourceId, checkNotNull(it.parentId))
                                } + tree.nodes.filter { it.folder }.sortedByDescending { depth(it, tree.nodes) }
                                    .map { MdbxWriteCommand.DeleteProject(it.sourceId) }
                                authorize(); sourceLease.beforeWrite()
                                vault.commitNativeOperation(revision, "manager-tree-move-source", commands, operationId = deleteOperation)
                            } else check(tree.nodes.all { if (it.folder) vault.getCollectionSummary(it.sourceId)?.deleted == true
                                else vault.getObjectSummary(it.sourceId)?.deleted == true }) { "Source deletion changed; recovery retained" }
                        }
                    }
                }
            }
            if (!copy) afterStep("source-deleted")
            journal.finish(sessions, targetId, pending.operationId, ::authorize) { _, vault, current ->
                verifyTargetTree(vault, checkNotNull(current.tree))
            }
        } }
    }

    private fun verifyOriginalTree(vault: MdbxVault, tree: MdbxTreeIntent) {
        val browser = readMdbxNativeBrowser(vault)
        val root = browser.nodes.single { it.id == tree.rootId }
        check(databaseManagerDescendants(browser.nodes, root).map { it.id }.toSet() == tree.nodes.map { it.sourceId }.toSet())
        verifyNoUnassignedLabels(vault, tree.nodes.map { it.sourceId to it.folder })
        tree.nodes.forEach { check((if (it.folder) folderDigest(vault, it.sourceId) else mdbxManagerResultDigest(vault, it.sourceId)) == it.sourceDigest) }
    }

    private fun verifyTargetTree(vault: MdbxVault, tree: MdbxTreeIntent) {
        val browser = readMdbxNativeBrowser(vault)
        val targetRoot = tree.nodes.single { it.sourceId == tree.rootId }.targetId
        val root = browser.nodes.single { it.id == targetRoot }
        check(databaseManagerDescendants(browser.nodes, root).map { it.id }.toSet() == tree.nodes.map { it.targetId }.toSet()) {
            "Target tree changed; source and recovery materials retained"
        }
        verifyNoUnassignedLabels(vault, tree.nodes.map { it.targetId to it.folder })
        tree.nodes.forEach { node ->
            check(node.resultDigest != null && node.resultDigest ==
                (if (node.folder) folderDigest(vault, node.targetId) else mdbxManagerResultDigest(vault, node.targetId))) {
                "Target content or attachment changed; source and recovery materials retained"
            }
        }
    }

    private fun verifyNoUnassignedLabels(vault: MdbxVault, nodes: List<Pair<String, Boolean>>) {
        val assigned = nodes.filterNot { it.second }.flatMap { vault.listObjectLabelAssignments(it.first) }
            .filterNot { it.deleted }.map { it.labelId }.toSet()
        nodes.filter { it.second }.forEach { (id, _) ->
            check(vault.listObjectLabels(id).filterNot { it.deleted }.all { it.labelId in assigned }) {
                "Folder labels changed; source and recovery materials retained"
            }
        }
    }

    private fun verifySource(tree: MdbxTreeIntent, source: takagi.ru.monica.data.LocalMdbxDatabase, vault: MdbxVault) {
        check(tree.source == MdbxOperationJournal.source(source) && tree.sourceVaultId == vault.info().vaultId) {
            "Folder transfer source changed; recovery retained"
        }
    }

    private fun folderDigest(vault: MdbxVault, id: String): String {
        val folder = checkNotNull(vault.getCollectionSummary(id)); check(!folder.deleted)
        check(folder.iconRef == null && !folder.favorite && !folder.archived &&
            vault.listAttachments(id, null).none { !it.deleted && it.entryId == null }) {
            "This folder has metadata requiring native backup; source retained"
        }
        return MdbxOperationJournal.digest(JsonArray(listOf(id, folder.groupId, folder.title,
            profileDigest(vault.getCollectionProfile(id))).map { it?.let(::JsonPrimitive) ?: JsonNull }).toString())
    }

    private fun profileDigest(profile: MdbxCollectionProfile?): String = profile?.let {
        MdbxOperationJournal.digest(JsonArray(listOf(JsonPrimitive(it.collectionTypeId), JsonPrimitive(it.payloadSchemaVersion.toString()),
            JsonPrimitive(takagi.ru.monica.data.NativeApiTokenAssets.digest(it.payload)),
            JsonArray(it.allowedObjectTypeIds.map(::JsonPrimitive)), JsonArray(it.requiredCapabilityIds.map(::JsonPrimitive)))).toString())
    }.orEmpty()

    private fun depth(node: MdbxTreeNode, nodes: List<MdbxTreeNode>): Int {
        val byId = nodes.associateBy { it.sourceId }; val seen = mutableSetOf<String>()
        var parent = node.parentId; var depth = 0
        while (parent in byId) { check(seen.add(checkNotNull(parent))); depth++; parent = byId.getValue(parent).parentId }
        return depth
    }
    private fun step(operation: String, source: String, root: String) = if (source == root) operation else identity(operation, "child:$source")
    private fun identity(operation: String, purpose: String) = UUID.nameUUIDFromBytes("tree-v1:$operation:$purpose".toByteArray()).toString()
}

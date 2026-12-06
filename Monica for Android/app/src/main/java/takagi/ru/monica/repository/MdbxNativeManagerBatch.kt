package takagi.ru.monica.repository

import android.content.Context
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import takagi.ru.monica.security.SecurityManager
import uniffi.mdbx_ffi.*
import java.util.UUID

/** Bounded user selections share one commit; attachments stay in the same transaction. */
internal class MdbxNativeManagerBatch(private val context: Context, private val security: SecurityManager,
    private val sessions: Mdbx2VaultSessionExecutor) {
    suspend fun copy(databaseId: Long, values: List<MdbxManagerObject>, folder: String?, groups: MutableMap<String,String>,
        requestedOperation: String? = null, beforeNative: suspend () -> Unit = {}, confirmed: suspend (MdbxOperationJournal.Pending) -> Unit = {}): List<String> {
        require(values.isNotEmpty() && values.size <= 128)
        val journal=MdbxOperationJournal(context,security,"manager-batch")
        val authorize=sessions.userWriteAuthorization(databaseId)
        return journal.withLock(databaseId) {
            authorize()
            sessions.flushExternalWorkingCopy(databaseId,onlyIfPending=true)
            val hash=MdbxOperationJournal.digest(values.map { value -> listOf(value.summary.toString(),value.payload,
                value.retainIdentity.toString(),value.assets.map { listOf(it.id,it.name,it.mime,
                    java.security.MessageDigest.getInstance("SHA-256").digest(it.content).contentToString()) }.toString(),
                value.labels.toString(),value.sourceIdentity,value.copyOperationIdentity.toString()) }.toString()+folder.orEmpty())
            val result=sessions.withMutatingVault(databaseId) { database,vault ->
                authorize(); requireMdbxAppReplicaAllowed(database)
                val revision=vault.getVaultRevision(); val source=MdbxOperationJournal.source(database)
                var previous=journal.readForWrite(databaseId)
                previous?.let { prior ->
                    check(prior.source==source && prior.vaultId==revision.vaultId)
                    if (vault.getOperationReceipt(prior.operationId)!=null) {
                        if(prior.requestHash==hash && (requestedOperation==null || requestedOperation==prior.operationId)) {
                            prior.targets.filter { it.kind.startsWith("group:") }.forEach { groups[it.kind.removePrefix("group:")]=it.objectId }
                            return@withMutatingVault prior.targets.filter { it.kind=="copy" }.map { it.objectId }
                        }
                        journal.complete(databaseId,prior.operationId); previous=null
                    } else check((requestedOperation==null || requestedOperation==prior.operationId) && prior.requestHash==hash && prior.revisionHash==MdbxOperationJournal.digest(revision.toString())) {
                        "An earlier copy is unresolved; recovery materials were retained"
                    }
                }
                val credentials = values.filter { it.summary.type == "passkey" }.map { value ->
                    val credential = requireNotNull(Json.parseToJsonElement(value.payload).jsonObject["credential_id"]?.jsonPrimitive?.contentOrNull)
                    takagi.ru.monica.passkey.PasskeyCredentialIdCodec.normalize(credential) ?: credential
                }
                require(credentials.distinct().size == credentials.size) { "The selection contains duplicate Passkeys; originals were retained" }
                val operationId=previous?.operationId ?: requestedOperation ?: UUID.randomUUID().toString()
                val alreadyCommitted=vault.getOperationReceipt(operationId)!=null
                previous?.targets?.filter { it.kind.startsWith("group:") }?.forEach { groups[it.kind.removePrefix("group:")]=it.objectId }
                val plans=values.mapIndexed { index,value -> prepareMdbxManagerCopy(vault,value,folder,groups,
                    childOperation(operationId,index),revision,verifyExisting=alreadyCommitted) }
                check(plans.map { it.id }.distinct().size==plans.size)
                val commands=plans.flatMap { it.commands }.distinct()
                val assets=plans.flatMap { it.assets }.distinct()
                val pending=previous ?: MdbxOperationJournal.Pending(source,revision.vaultId,hash,operationId,
                    plans.map { MdbxOperationJournal.Target("copy",0,it.id) }+groups.map { (key,value) ->
                        MdbxOperationJournal.Target("group:$key",0,value) },MdbxOperationJournal.digest(revision.toString()),hash)
                beforeNative()
                if(previous==null) {
                    if(alreadyCommitted) journal.write(databaseId,pending) else journal.writePrepared(databaseId,pending)
                }
                if(!alreadyCommitted) journal.commit(databaseId,pending,previous==null,authorize) {
                    vault.commitNativeOperation(revision,"manager-copy-selection",commands,assets,operationId,
                        mdbxExternalWriteLimits(), externalContent = true)
                }
                plans.forEach { verifyMdbxManagerObject(vault,it.id,it.expected,it.target) }
                authorize(); plans.map { it.id }
            }
            sessions.flushExternalWorkingCopy(databaseId,onlyIfPending=true); authorize()
            sessions.withNativeReadVault(databaseId) { _,vault ->
                val pending=checkNotNull(journal.read(databaseId))
                MdbxSourceLease.active()!!.verifyPending(pending)
                check(pending.targets.filter { it.kind=="copy" }.map { it.objectId }==result)
                values.forEachIndexed { index,value ->
                    val plan=prepareMdbxManagerCopy(vault,value,folder,groups,childOperation(pending.operationId,index),verifyExisting=true)
                    verifyMdbxManagerObject(vault,result[index],plan.expected,plan.target)
                }
                val digests=result.associateWith { mdbxManagerResultDigest(vault,it) }
                authorize()
                val verified=pending.copy(verifiedTargets=digests)
                journal.write(databaseId,verified)
                confirmed(verified)
            }
            result
        }
    }

    suspend fun complete(databaseId: Long, ids: List<String>) {
        val authorize=sessions.userWriteAuthorization(databaseId)
        val journal=MdbxOperationJournal(context,security,"manager-batch")
        journal.withLock(databaseId) {
            val pending=checkNotNull(journal.read(databaseId))
            check(pending.targets.filter { it.kind=="copy" }.map { it.objectId }==ids)
            journal.finish(sessions,databaseId,pending.operationId,authorize) { _,vault,current ->
                check(current.verifiedTargets.keys==ids.toSet()) { "Copy results require verification; recovery retained" }
                ids.forEach { check(current.verifiedTargets[it]==mdbxManagerResultDigest(vault,it)) {
                    "Copied result changed; recovery retained"
                } }
            }
        }
    }

    suspend fun verify(databaseId: Long, ids: List<String>, values: List<MdbxManagerObject>, folder: String?, groups: MutableMap<String,String>) {
        withVerifiedCopy(databaseId, ids, values, folder, groups) { _, _ -> }
    }

    /** The callback runs under the target writer lease, including Room projection/source removal. */
    suspend fun <T> withVerifiedCopy(databaseId: Long, ids: List<String>, values: List<MdbxManagerObject>,
        folder: String?, groups: MutableMap<String,String>,
        block: suspend (takagi.ru.monica.data.LocalMdbxDatabase, MdbxVault) -> T): T {
        val journal=MdbxOperationJournal(context,security,"manager-batch")
        val authorize=sessions.userWriteAuthorization(databaseId)
        return journal.withLock(databaseId) {
            val pending=requireNotNull(journal.readForWrite(databaseId))
            sessions.withNativeReadVault(databaseId) { database,vault ->
                authorize()
                verifyLocked(pending, vault, ids, values, folder, groups)
                block(database,vault).also { authorize() }
            }
        }
    }

    private fun verifyLocked(pending: MdbxOperationJournal.Pending, vault: MdbxVault, ids: List<String>,
        values: List<MdbxManagerObject>, folder: String?, groups: MutableMap<String,String>) {
        checkNotNull(MdbxSourceLease.active()).verifyPending(pending)
        check(vault.getOperationReceipt(pending.operationId) != null)
        check(pending.targets.filter { it.kind=="copy" }.map { it.objectId }==ids && ids.size==values.size)
        check(pending.verifiedTargets.keys==ids.toSet()) { "Copy confirmation is incomplete; source retained" }
        values.forEachIndexed { index,value ->
            val plan=prepareMdbxManagerCopy(vault,value,folder,groups,childOperation(pending.operationId,index),verifyExisting=true)
            verifyMdbxManagerObject(vault,ids[index],plan.expected,plan.target)
            check(pending.verifiedTargets[ids[index]]==mdbxManagerResultDigest(vault,ids[index])) {
                "The destination changed; source retained"
            }
        }
    }

    /** Verify and delete under both leases. A lost reply retries the same native deletion receipt. */
    suspend fun deleteAfterCopy(sourceId: Long, targetId: Long, ids: List<String>, values: List<MdbxManagerObject>,
        folder: String?, groups: MutableMap<String,String>, afterSourceCommitted: suspend () -> Unit = {},
        afterVerified: suspend () -> Unit = {}) {
        require(sourceId != targetId)
        val sourceAuthorized=sessions.userWriteAuthorization(sourceId)
        val targetAuthorized=sessions.userWriteAuthorization(targetId)
        fun authorize() { sourceAuthorized(); targetAuthorized() }
        val journal=MdbxOperationJournal(context,security,"manager-batch")
        // Shared with tree transfers; serializes nested leases across processes as well as coroutines.
        MdbxOperationJournal(context,security,"manager-tree").withLock(0) { journal.withLock(targetId) {
            val pending=checkNotNull(journal.read(targetId))
            sessions.withTransferVaults(sourceId,targetId) { source,vault,sourceLease,_,target,targetLease ->
                authorize(); requireMdbxAppReplicaAllowed(source)
                check(values.all { it.sourceIdentity==MdbxOperationJournal.source(source) }) {
                    "The source file changed; both copies were retained"
                }
                withContext(targetLease.context()) { verifyLocked(pending,target,ids,values,folder,groups) }
                afterVerified()
                authorize(); sourceLease.beforeWrite(); targetLease.verifyPending(pending)
                val operation=UUID.nameUUIDFromBytes("${pending.operationId}:delete:$sourceId".toByteArray()).toString()
                withContext(sourceLease.context()) {
                    currentCoroutineContext().ensureActive()
                    withContext(NonCancellable) {
                        var receipt = vault.getOperationReceipt(operation)
                        if (receipt == null) {
                            val revision = vault.getVaultRevision()
                            val commands = values.map { value ->
                                check(vault.getObjectSummary(value.summary.id)?.nativeBrowserSummary() == value.summary) {
                                    "The source changed; both copies were retained"
                                }
                                verifyMdbxManagerObject(vault, value.summary.id, value, value.summary.collectionId)
                                MdbxWriteCommand.DeleteEntry(value.summary.id, value.summary.collectionId)
                            }
                            authorize()
                            sourceLease.beforeWrite()
                            try {
                                vault.commitNativeOperation(revision, "manager-copy-delete-source", commands, operationId = operation)
                            } catch (error: Exception) {
                                if (error is MdbxNativeWriteNotApplied ||
                                    error is uniffi.mdbx_ffi.MdbxFfiException.RevisionConflict) {
                                    throw error
                                }
                                receipt = try {
                                    vault.getOperationReceipt(operation)
                                } catch (_: Exception) {
                                    throw MdbxNativeCommitStateUnknownException(error)
                                }
                                if (receipt == null) throw error
                            }
                        }
                        check(values.all { vault.getObjectSummary(it.summary.id)?.deleted == true }) {
                            "Source deletion changed; recovery retained"
                        }
                        afterSourceCommitted()
                    }
                }
            }
            sessions.flushExternalWorkingCopy(sourceId,onlyIfPending=true); authorize()
        } }
    }


    suspend fun delete(databaseId: Long, values: List<MdbxManagerObject>) {
        val hash=MdbxOperationJournal.digest(values.map { it.summary.toString()+it.payload }.toString())
        journaledMdbxWrite(context,security,sessions,databaseId,"manager-delete",values.first().summary.id,hash) { vault, _ ->
            MdbxNativeMutationPlan(values.map { value ->
                check(vault.getObjectSummary(value.summary.id)?.nativeBrowserSummary()==value.summary) { "The source changed; both copies were retained" }
                verifyMdbxManagerObject(vault,value.summary.id,value,value.summary.collectionId)
                MdbxWriteCommand.DeleteEntry(value.summary.id,value.summary.collectionId)
            })
        }
    }

    suspend fun move(databaseId: Long, values: List<MdbxNativeObjectSummary>, folder: String?,
        onCommitted: () -> Unit = {}) {
        require(values.isNotEmpty() && values.size<=256)
        val hash=MdbxOperationJournal.digest(values.toString()+folder.orEmpty())
        journaledMdbxWrite(context,security,sessions,databaseId,"manager-move",values.first().id,hash,
            onCommitted = onCommitted) { vault,revision ->
            val target=folder ?: Mdbx2VaultSessionExecutor.rootProjectId(revision.vaultId)
            val createRoot=folder==null && vault.getCollectionSummary(target)==null
            check(createRoot || vault.getCollectionSummary(target)?.deleted==false)
            val commands=buildList {
                if(createRoot) add(MdbxWriteCommand.CreateProject(target,Mdbx2VaultSessionExecutor.ROOT_PROJECT_TITLE))
                values.forEach { expected ->
                    val current=requireNotNull(vault.getObjectSummary(expected.id))
                    check(current.nativeBrowserSummary()==expected && !current.deleted) { "The source changed; refresh before moving" }
                    if(current.collectionId!=target) {
                        add(MdbxWriteCommand.MoveEntry(expected.id,current.collectionId,target))
                        if(expected.version==1u) {
                            val payload=readMdbxNativeObject(vault,expected.id).payload
                            val updated=managerPayloadInFolder(payload,folder)
                            if(updated!=payload) add(MdbxWriteCommand.UpdateEntry(expected.id,target,expected.type,expected.title,updated))
                        }
                    }
                }
            }
            MdbxNativeMutationPlan(commands)
        }
    }

    private fun childOperation(parent: String,index: Int)=UUID.nameUUIDFromBytes("$parent:copy:$index".toByteArray()).toString()
}
